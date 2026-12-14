package com.seerflix.tv.core.iptv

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
}
