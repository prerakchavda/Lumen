package com.seerflix.tv.core.iptv

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class XtreamClientTest {

    private val seenUserAgents = mutableListOf<String>()

    /** action -> JSON body; null action = the login call. */
    private val responses = mutableMapOf<String?, String>()

    /** A fake Xtream panel: answers player_api.php calls from [responses], checking the login. */
    private val fakePanel = Interceptor { chain ->
        val req = chain.request()
        seenUserAgents += req.header("User-Agent").orEmpty()
        val ok = req.url.encodedPath == "/player_api.php" &&
            req.url.queryParameter("username") == "user" && req.url.queryParameter("password") == "p@ss word"
        val body = if (!ok) """{"user_info":{"auth":0}}""" else responses[req.url.queryParameter("action")] ?: "[]"
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private val client = XtreamClient(OkHttpClient.Builder().addInterceptor(fakePanel).build())
    private val account = IptvAccount("http://panel.test:8080", "user", "p@ss word", userAgent = "TestUA/1")

    @Test
    fun `login reads subscription details with string-typed numbers`() = runBlocking {
        responses[null] = """
            {"user_info":{"auth":1,"status":"Active","exp_date":"1767225600","max_connections":"2",
             "active_cons":"1","allowed_output_formats":["m3u8","ts"]},"server_info":{"url":"x"}}
        """
        val info = client.authenticate(account)
        assertEquals("Active", info.status)
        assertEquals(1767225600L, info.expiresAtEpochSec)
        assertEquals(2, info.maxConnections)
        assertEquals(listOf("m3u8", "ts"), info.allowedOutputFormats)
        assertEquals("TestUA/1", seenUserAgents.last())
    }

    @Test(expected = IptvAuthException::class)
    fun `wrong password is an auth error`() = runBlocking<Unit> {
        client.authenticate(account.copy(password = "nope"))
    }

    @Test(expected = IptvAuthException::class)
    fun `expired line is an auth error`() = runBlocking<Unit> {
        responses[null] = """{"user_info":{"auth":1,"status":"Expired","exp_date":null}}"""
        client.authenticate(account)
    }

    @Test
    fun `live streams tolerate mixed types and skip broken rows`() = runBlocking {
        responses["get_live_streams"] = """
            [
              {"num":1,"name":"News HD","stream_id":"101","stream_icon":"http://img/news.png","category_id":"5","tv_archive":1,"tv_archive_duration":"3"},
              {"num":"2","name":"Sports","stream_id":102,"stream_icon":"","category_id":5,"tv_archive":"0"},
              {"name":"broken, no id"},
              "not an object"
            ]
        """
        val channels = client.liveStreams(account)
        assertEquals(2, channels.size)
        assertEquals(101L, channels[0].streamId)
        assertTrue(channels[0].hasArchive)
        assertEquals(3, channels[0].archiveDays)
        assertEquals("5", channels[1].categoryId)
        assertNull(channels[1].logoUrl)
        assertFalse(channels[1].hasArchive)
    }

    @Test
    fun `lists sent as an object keyed by index are read too`() = runBlocking {
        responses["get_vod_streams"] = """
            {"0":{"stream_id":7,"name":"Film","container_extension":"mkv","rating":"7.4","added":"1700000000"},
             "1":{"stream_id":"8","name":"Other","rating":"","rating_5based":4}}
        """
        val movies = client.vodStreams(account)
        assertEquals(listOf(7L, 8L), movies.map { it.streamId })
        assertEquals("mkv", movies[0].containerExtension)
        assertEquals(7.4, movies[0].rating!!, 0.001)
        assertEquals(8.0, movies[1].rating!!, 0.001)
        assertEquals("mp4", movies[1].containerExtension)
    }

    @Test
    fun `empty or error answers give an empty list`() = runBlocking {
        responses["get_series"] = """{"user_info":{"auth":1}}"""
        assertTrue(client.series(account).isEmpty())
        responses["get_series"] = ""
        assertTrue(client.series(account).isEmpty())
    }

    @Test
    fun `series info handles episodes as a map or as nested arrays`() = runBlocking {
        val show = IptvSeries(9, "Show", null, "1", null, null, null, null, null, null)
        responses["get_series_info"] = """
            {"info":{"plot":"A plot","backdrop_path":["http://img/bd.jpg"]},
             "episodes":{"2":[{"id":"22","episode_num":1,"title":"S2E1","container_extension":"mkv","season":2}],
                         "1":[{"id":"12","episode_num":"2","title":"S1E2","info":{"duration":"00:45:00"}},
                              {"id":"11","episode_num":"1","title":"S1E1","season":"1"}]}}
        """
        val detail = client.seriesInfo(account, show)
        assertEquals(listOf(1, 2), detail.seasons)
        assertEquals(listOf(11L, 12L), detail.episodesBySeason[1]!!.map { it.id })
        assertEquals(2700L, detail.episodesBySeason[1]!![1].durationSec)
        assertEquals("A plot", detail.series.plot)
        assertEquals("http://img/bd.jpg", detail.series.backdropUrl)

        responses["get_series_info"] = """{"episodes":[[{"id":5,"episode_num":1,"season":1,"title":"x"}]]}"""
        val nested = client.seriesInfo(account, show.copy(seriesId = 10))
        assertEquals(listOf(5L), nested.episodesBySeason[1]!!.map { it.id })
    }

    @Test
    fun `short epg decodes base64 titles`() = runBlocking {
        fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())
        responses["get_short_epg"] = """
            {"epg_listings":[
              {"title":"${b64("Evening News")}","description":"${b64("Headlines")}","start_timestamp":"1700003600","stop_timestamp":"1700007200"},
              {"title":"Plain Title","start":"2023-11-14 22:13:20","end":"2023-11-14 23:00:00"}
            ]}
        """
        val epg = client.shortEpg(account, 101)
        assertEquals("Plain Title", epg[0].title)
        assertEquals(1700000000L, epg[0].startEpochSec)
        assertEquals("Evening News", epg[1].title)
        assertEquals("Headlines", epg[1].description)
    }

    @Test
    fun `server addresses are normalised`() {
        assertEquals("http://line.tv:8080", XtreamClient.normalizeServerUrl("line.tv:8080"))
        assertEquals("http://line.tv:8080", XtreamClient.normalizeServerUrl(" http://line.tv:8080/ "))
        assertEquals(
            "https://line.tv",
            XtreamClient.normalizeServerUrl("https://line.tv/player_api.php?username=a&password=b")
        )
        assertEquals(
            "http://line.tv/sub",
            XtreamClient.normalizeServerUrl("http://line.tv/sub/get.php?username=a&password=b&type=m3u_plus")
        )
        assertNull(XtreamClient.normalizeServerUrl(""))
        assertEquals(
            "a" to "b",
            XtreamClient.credentialsFromUrl("http://line.tv/get.php?username=a&password=b&type=m3u")
        )
        assertNull(XtreamClient.credentialsFromUrl("http://line.tv:8080"))
    }

    @Test
    fun `stream urls escape credentials and pick a live format`() {
        val acc = IptvAccount("http://line.tv:8080", "us er", "p/w")
        assertEquals("http://line.tv:8080/live/us%20er/p%2Fw/101.ts", XtreamClient.liveStreamUrl(acc, 101, "ts"))
        assertEquals("http://line.tv:8080/movie/us%20er/p%2Fw/7.mkv", XtreamClient.movieStreamUrl(acc, 7, "mkv"))
        assertEquals("http://line.tv:8080/series/us%20er/p%2Fw/22.mp4", XtreamClient.episodeStreamUrl(acc, 22, ""))
        val info = { formats: List<String> -> IptvAccountInfo("Active", null, null, null, formats) }
        assertEquals("ts", XtreamClient.preferredLiveFormat(null))
        assertEquals("ts", XtreamClient.preferredLiveFormat(info(listOf("m3u8", "ts"))))
        assertEquals("m3u8", XtreamClient.preferredLiveFormat(info(listOf("m3u8"))))
    }

    @Test
    fun `durations and adult categories`() {
        assertEquals(6730L, XtreamClient.parseDuration("01:52:10"))
        assertEquals(6720L, XtreamClient.parseDuration("112 min"))
        assertNull(XtreamClient.parseDuration("n/a"))
        assertTrue(isAdultCategoryName("XXX | Adult"))
        assertTrue(isAdultCategoryName("FOR ADULTS 18+"))
        assertFalse(isAdultCategoryName("UK | Entertainment"))
        assertFalse(isAdultCategoryName("Kids 4-8"))
    }

    @Test
    fun `decodeObjects and getObject strip UTF-8 BOM and long leading whitespace`() = runBlocking {
        val bom = "\uFEFF"
        val padding = " \n\t ".repeat(WHITESPACE_REPEATS)
        responses[null] = """$bom$padding{"user_info":{"auth":1,"status":"Active"}}"""
        assertEquals("Active", client.authenticate(account).status)

        responses["get_live_streams"] = """$bom$padding[{"stream_id":11,"name":"BOM Array"}]"""
        assertEquals(listOf(11L), client.liveStreams(account).map { it.streamId })

        responses["get_live_streams"] = """$bom$padding{"0":{"stream_id":12,"name":"BOM Map"}}"""
        assertEquals(listOf(12L), client.liveStreams(account).map { it.streamId })
    }

    @Test
    fun `cancelling coroutine cancels the blocking OkHttp call`() = runBlocking {
        val started = CountDownLatch(1)
        val callCancelled = CountDownLatch(1)
        val blockingClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val call = chain.call()
                started.countDown()
                val deadline = System.currentTimeMillis() + CANCEL_WAIT_MS
                while (!call.isCanceled() && System.currentTimeMillis() < deadline) {
                    Thread.sleep(CANCEL_POLL_MS)
                }
                if (call.isCanceled()) callCancelled.countDown()
                throw IOException("Canceled")
            }
            .build()
        val cancellingXtream = XtreamClient(blockingClient)
        var threwCancellation = false
        val job = launch(Dispatchers.IO) {
            try {
                cancellingXtream.liveStreams(account)
            } catch (_: CancellationException) {
                threwCancellation = true
            }
        }
        assertTrue(started.await(LATCH_TIMEOUT_SEC, TimeUnit.SECONDS))
        delay(CANCEL_DELAY_MS)
        job.cancel()
        job.join()
        assertTrue(threwCancellation)
        assertTrue(callCancelled.await(LATCH_TIMEOUT_SEC, TimeUnit.SECONDS))
    }

    private companion object {
        const val WHITESPACE_REPEATS = 40
        const val CANCEL_WAIT_MS = 5_000L
        const val CANCEL_POLL_MS = 10L
        const val CANCEL_DELAY_MS = 30L
        const val LATCH_TIMEOUT_SEC = 5L
    }
}
