package com.seerflix.tv.core.iptv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IptvDiskCacheTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val account = IptvAccount("http://line.example.com:8080", "user", "pass")
    private val other = IptvAccount("http://line.example.com:8080", "someone-else", "pass")
    private val serializer = ListSerializer(IptvChannel.serializer())
    private val channels = listOf(
        IptvChannel(1, 101, "News HD", "http://logo/1.png", "5", "news.uk", hasArchive = true, archiveDays = 3),
        IptvChannel(2, 102, "Café TV", null, null, null, hasArchive = false, archiveDays = 0)
    )

    @Test
    fun `saved list reads back the same`() {
        val cache = IptvDiskCache(tmp.root, XtreamClient.LENIENT_JSON)
        cache.write(account, "all_LIVE", serializer, channels)
        val (savedAt, read) = cache.read(account, "all_LIVE", serializer)!!
        assertEquals(channels, read)
        assertTrue(savedAt > 0)
        assertTrue(cache.exists(account, "all_LIVE"))
    }

    @Test
    fun `another login does not see this one's lists`() {
        val cache = IptvDiskCache(tmp.root, XtreamClient.LENIENT_JSON)
        cache.write(account, "all_LIVE", serializer, channels)
        assertNull(cache.read(other, "all_LIVE", serializer))
        assertFalse(cache.exists(other, "all_LIVE"))
    }

    @Test
    fun `unreadable file is dropped instead of failing`() {
        val cache = IptvDiskCache(tmp.root, XtreamClient.LENIENT_JSON)
        cache.write(account, "all_LIVE", serializer, channels)
        tmp.root.walkTopDown().filter { it.isFile }.forEach { it.writeText("{not json") }
        assertNull(cache.read(account, "all_LIVE", serializer))
        assertFalse(cache.exists(account, "all_LIVE"))
    }

    @Test
    fun `clear removes everything`() {
        val cache = IptvDiskCache(tmp.root, XtreamClient.LENIENT_JSON)
        cache.write(account, "all_LIVE", serializer, channels)
        cache.clear()
        assertNull(cache.read(account, "all_LIVE", serializer))
    }

    @Test
    fun `concurrent writes to the same key leave valid data and no temp files`() = runBlocking {
        val cache = IptvDiskCache(tmp.root, XtreamClient.LENIENT_JSON)
        val variants = (1..CONCURRENT_WRITERS).map { n ->
            listOf(channels.first().copy(streamId = n.toLong(), name = "Channel $n"))
        }
        variants.map { payload ->
            launch(Dispatchers.IO) {
                repeat(WRITES_PER_TASK) { cache.write(account, "all2_LIVE", serializer, payload) }
            }
        }.joinAll()
        val read = cache.read(account, "all2_LIVE", serializer)?.second
        assertTrue(read != null && read in variants)
        val leftovers = tmp.root.walkTopDown().filter { it.isFile && it.name.endsWith(".tmp") }.toList()
        assertTrue(leftovers.isEmpty())
    }

    @Test
    fun `concurrent clear does not allow stale writes to resurrect cleared entries`() = runBlocking {
        val cache = IptvDiskCache(tmp.root, XtreamClient.LENIENT_JSON)
        repeat(RACE_ROUNDS) { round ->
            val key = "all2_race_$round"
            val writer = launch(Dispatchers.IO) { cache.write(account, key, serializer, channels) }
            val clearer = launch(Dispatchers.IO) { cache.clear() }
            listOf(writer, clearer).joinAll()
            cache.clear()
            assertNull(cache.read(account, key, serializer))
            val leftovers = tmp.root.walkTopDown().filter { it.isFile && it.name.endsWith(".tmp") }.toList()
            assertTrue(leftovers.isEmpty())
        }
    }

    private companion object {
        const val CONCURRENT_WRITERS = 8
        const val WRITES_PER_TASK = 20
        const val RACE_ROUNDS = 40
    }
}
