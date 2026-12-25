package com.seerflix.tv.core.iptv

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class IptvRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private fun withRepo(
        handler: (okhttp3.Request) -> Response = { defaultResponse(it) },
        block: suspend CoroutineScope.(IptvRepository, IptvMetadataRepository, IptvDiskCache) -> Unit
    ) = runBlocking {
        val owner = SupervisorJob()
        try {
            val prefs = SessionPreferences(tmp.newFile("session_${System.nanoTime()}.preferences_pb"), json)
            prefs.saveServerUrls(jellyfinUrl = "http://jf.test", seerrUrl = "http://seerr.test")
            val ds = PreferenceDataStoreFactory.create(scope = CoroutineScope(owner + Dispatchers.IO)) {
                tmp.newFile("iptv_${System.nanoTime()}.preferences_pb")
            }
            val store = IptvStore(ds)
            val disk = IptvDiskCache(tmp.newFolder("disk_${System.nanoTime()}"), XtreamClient.LENIENT_JSON)
            val metadata = IptvMetadataRepository(fakeSeerr(), prefs)
            val http = OkHttpClient.Builder()
                .addInterceptor(Interceptor { handler(it.request()) })
                .build()
            val client = XtreamClient(http)
            val repo = IptvRepository(client, store, disk, prefs, metadata)
            block(repo, metadata, disk)
        } finally {
            owner.cancelAndJoin()
        }
    }

    @Test
    fun `provider switch invalidates caches, queue, disk, and metadata before emit`() = withRepo { repo, metadata, _ ->
        assertTrue(repo.signIn("http://a.test", "alice", "pw1", "").isSuccess)
        repo.channels(null)
        assertTrue(repo.hasFullList(IptvSection.LIVE))
        repo.setQueue(listOf(IptvPlayable(IptvSection.LIVE, 1, "News", channelNumber = 1)), 0, 5_000L)
        assertNotNull(metadata.posterFor(IptvMovie(1, "Film", null, "1", null, "mp4", null, tmdbId = 55)))
        assertNotNull(metadata.cachedPoster("movie:1"))

        val observed = CompletableDeferred<Boolean>()
        val collector = launch(Dispatchers.Unconfined) {
            repo.account.collect { acc ->
                if (acc?.username == "bob") {
                    val clean = !repo.hasFullList(IptvSection.LIVE) &&
                        repo.playQueue.value.items.isEmpty() &&
                        metadata.cachedPoster("movie:1") == null
                    observed.complete(clean)
                }
            }
        }
        assertTrue(repo.signIn("http://b.test", "bob", "pw2", "").isSuccess)
        assertTrue(observed.await())
        collector.cancel()
    }

    @Test
    fun `signOut invalidates caches, queue, and metadata before emitting null account`() = withRepo { repo, meta, _ ->
        assertTrue(repo.signIn("http://a.test", "alice", "pw1", "").isSuccess)
        repo.channels(null)
        repo.setQueue(listOf(IptvPlayable(IptvSection.LIVE, 1, "News", channelNumber = 1)), 0)
        assertNotNull(meta.posterFor(IptvMovie(2, "Other", null, "1", null, "mp4", null, tmdbId = 56)))

        val observed = CompletableDeferred<Boolean>()
        val collector = launch(Dispatchers.Unconfined) {
            var sawAccount = false
            repo.account.collect { acc ->
                if (acc != null) {
                    sawAccount = true
                } else if (sawAccount) {
                    observed.complete(
                        repo.playQueue.value.items.isEmpty() &&
                            meta.cachedPoster("movie:2") == null
                    )
                }
            }
        }
        repo.signOut()
        assertTrue(observed.await())
        assertFalse(repo.hasFullList(IptvSection.LIVE))
        collector.cancel()
    }

    @Test
    fun `findMovies fails closed when categories fail while hideAdult is true`() {
        var failCategories = true
        withRepo(
            handler = { req ->
                val action = req.url.queryParameter("action")
                if (action == "get_vod_categories" && failCategories) {
                    response(req, 500, "boom")
                } else {
                    val body = when (action) {
                        null -> """{"user_info":{"auth":1,"status":"Active"}}"""
                        "get_vod_categories" ->
                            """[
                            {"category_id":"1","category_name":"Action"},
                            {"category_id":"2","category_name":"XXX Adult"}
                            ]"""
                        "get_vod_streams" ->
                            """[
                            {"stream_id":10,"name":"Action Hero (2020)","category_id":"1","tmdb":100},
                            {"stream_id":11,"name":"Action Hero (2020)","category_id":"2","tmdb":100},
                            {"stream_id":12,"name":"Action Hero XXX (2020)","category_id":"1","tmdb":100}
                            ]"""
                        else -> "[]"
                    }
                    response(req, 200, body)
                }
            }
        ) { repo, _, _ ->
            assertTrue(repo.signIn("http://a.test", "alice", "pw", "").isSuccess)
            assertTrue(repo.findMovies(100, listOf("Action Hero"), 2020).isEmpty())

            failCategories = false
            repo.clearCaches(includeDisk = true)
            val filtered = repo.findMovies(100, listOf("Action Hero"), 2020)
            assertEquals(listOf(10L), filtered.map { it.streamId })

            repo.setHideAdult(false)
            val deadline = System.currentTimeMillis() + STATE_WAIT_MS
            while (repo.hideAdult.value && System.currentTimeMillis() < deadline) delay(POLL_MS)
            val all = repo.findMovies(100, listOf("Action Hero"), 2020)
            assertEquals(listOf(10L, 11L, 12L), all.map { it.streamId })
        }
    }

    @Test
    fun `findMovies rejects stale result when caches clear during fetch`() {
        val started = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        withRepo(
            handler = { req ->
                val action = req.url.queryParameter("action")
                if (action == "get_vod_streams") {
                    started.countDown()
                    proceed.await(LATCH_TIMEOUT_SEC, TimeUnit.SECONDS)
                    response(req, 200, """[{"stream_id":1,"name":"Film (2022)","category_id":"1","tmdb":77}]""")
                } else {
                    defaultResponse(req)
                }
            }
        ) { repo, _, _ ->
            assertTrue(repo.signIn("http://a.test", "alice", "pw", "").isSuccess)
            val job = async(Dispatchers.IO) {
                try {
                    repo.findMovies(77, listOf("Film"), 2022)
                    false
                } catch (_: CancellationException) {
                    true
                }
            }
            assertTrue(started.await(LATCH_TIMEOUT_SEC, TimeUnit.SECONDS))
            repo.clearCaches(includeDisk = false)
            proceed.countDown()
            assertTrue(job.await())
        }
    }

    @Test
    fun `setQueue exposes an atomic snapshot with clamped index and position`() = withRepo { repo, _, _ ->
        val a = IptvPlayable(IptvSection.MOVIES, 1, "A")
        val b = IptvPlayable(IptvSection.MOVIES, 2, "B")
        repo.setQueue(listOf(a, b), startIndex = 99, startPositionMs = 12_345L)
        val snap = repo.playQueue.value
        assertEquals(listOf(a, b), snap.items)
        assertEquals(1, snap.startIndex)
        assertEquals(12_345L, snap.startPositionMs)
        assertEquals(1, repo.queueStartIndex)
        assertEquals(12_345L, repo.queueStartPositionMs)
    }

    @Test
    fun `signIn propagates CancellationException instead of swallowing it`() {
        val started = CountDownLatch(1)
        withRepo(
            handler = { _ ->
                started.countDown()
                Thread.sleep(CANCEL_SLEEP_MS)
                throw IOException("aborted")
            }
        ) { repo, _, _ ->
            var cancelled = false
            val job = launch(Dispatchers.IO) {
                try {
                    repo.signIn("http://slow.test", "u", "p", "")
                } catch (_: CancellationException) {
                    cancelled = true
                }
            }
            assertTrue(started.await(LATCH_TIMEOUT_SEC, TimeUnit.SECONDS))
            job.cancel()
            job.join()
            assertTrue(cancelled)
        }
    }

    private fun defaultResponse(req: okhttp3.Request): Response {
        val body = when (req.url.queryParameter("action")) {
            null -> """{"user_info":{"auth":1,"status":"Active"}}"""
            "get_live_streams" -> """[{"stream_id":1,"num":1,"name":"News","category_id":"1"}]"""
            "get_vod_categories" -> """[{"category_id":"1","category_name":"Movies"}]"""
            else -> "[]"
        }
        return response(req, 200, body)
    }

    private fun response(req: okhttp3.Request, code: Int, body: String): Response = Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("status $code")
        .body(body.toResponseBody("application/json".toMediaType()))
        .build()

    private fun fakeSeerr(): SeerrApi = Proxy.newProxyInstance(
        SeerrApi::class.java.classLoader,
        arrayOf(SeerrApi::class.java)
    ) { _, method, args ->
        when (method.name) {
            "getMovieDetails" -> SeerrMovieDetailsDto(id = args[0] as Int, title = "M", posterPath = "/m.jpg")
            "toString" -> "FakeSeerrApi"
            else -> error("Unexpected SeerrApi.${method.name}")
        }
    } as SeerrApi

    private companion object {
        const val STATE_WAIT_MS = 2_000L
        const val POLL_MS = 10L
        const val LATCH_TIMEOUT_SEC = 5L
        const val CANCEL_SLEEP_MS = 2_000L
    }
}
