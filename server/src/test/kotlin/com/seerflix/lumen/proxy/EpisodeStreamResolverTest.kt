package com.seerflix.lumen.proxy

import com.seerflix.lumen.proxy.release.Container
import com.seerflix.lumen.proxy.release.VideoCodec
import com.seerflix.lumen.proxy.sources.TorrentCandidate
import com.seerflix.lumen.proxy.sources.TorrentSource
import com.seerflix.lumen.proxy.sources.TorrentioSource
import com.seerflix.lumen.proxy.torbox.ClientCaps
import com.seerflix.lumen.proxy.torbox.EpisodeStreamResolver
import com.seerflix.lumen.proxy.torbox.ResolveOutcome
import com.seerflix.lumen.proxy.torbox.TorBoxClient
import com.seerflix.lumen.proxy.torbox.TorBoxException
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val KEY = "tb_secret_key"
private const val GB = 1L shl 30

private val H264_MKV = "a".repeat(40)
private val HEVC_MKV = "b".repeat(40)
private val UHD = "c".repeat(40)
private val REMUX = "d".repeat(40)
private val PACK = "e".repeat(40)
private val HUGE = "f".repeat(40)
private val H264_MP4 = "1".repeat(40)

private class FakeSource(private val items: List<TorrentCandidate>) : TorrentSource {
    override val name = "fake"
    override suspend fun findEpisode(imdbId: String, season: Int, episode: Int) = items
}

private fun cand(hash: String, title: String, size: Long? = null) = TorrentCandidate(hash, title, size, "fake")

/** Minimal stand-in for the TorBox API, recording every request. */
private class FakeTorBox(
    var cached: Map<String, String>,
    var account: MutableList<String> = mutableListOf(),
    var refuseAdd: Set<String> = emptySet(),
    var authFails: Boolean = false
) : Dispatcher() {
    val requests = CopyOnWriteArrayList<RecordedRequest>()
    private val ids = mutableMapOf<String, Int>()
    private val filesByHash = mutableMapOf<String, String>()

    fun register(hash: String, filesJson: String) { filesByHash[hash] = filesJson }
    private fun idFor(hash: String) = ids.getOrPut(hash) { 100 + ids.size }

    private fun torrentJson(hash: String) =
        """{"id":${idFor(hash)},"hash":"$hash","name":"rel-$hash","size":1,"download_present":true,"files":${filesByHash[hash] ?: "[]"}}"""

    override fun dispatch(request: RecordedRequest): MockResponse {
        requests += request
        if (authFails) return MockResponse().setResponseCode(401).setBody("""{"success":false,"detail":"bad token"}""")
        val path = request.requestUrl!!.encodedPath
        val url = request.requestUrl!!
        return when {
            path.endsWith("/torrents/mylist") -> {
                val id = url.queryParameter("id")?.toInt()
                val data = if (id != null) {
                    account.firstOrNull { idFor(it) == id }?.let(::torrentJson) ?: "null"
                } else "[" + account.joinToString(",") { torrentJson(it) } + "]"
                ok(data)
            }
            path.endsWith("/torrents/checkcached") -> {
                val body = request.body.clone().readUtf8()
                val hits = cached.filterKeys { body.contains(it) }
                ok("[" + hits.entries.joinToString(",") { (h, files) ->
                    """{"hash":"$h","name":"rel-$h","size":1,"files":$files}"""
                } + "]")
            }
            path.endsWith("/torrents/createtorrent") -> {
                val body = request.body.clone().readUtf8()
                val hash = Regex("btih:([0-9a-f]{40})").find(body)!!.groupValues[1]
                if (hash in refuseAdd || hash !in cached || !body.contains("add_only_if_cached")) {
                    MockResponse().setBody("""{"success":false,"error":"DOWNLOAD_NOT_CACHED","detail":"Not cached"}""")
                } else {
                    account += hash
                    ok("""{"torrent_id":${idFor(hash)},"hash":"$hash"}""")
                }
            }
            path.endsWith("/torrents/requestdl") -> MockResponse().setResponseCode(302)
                .setHeader("Location", "https://cdn.example/dl/${url.queryParameter("torrent_id")}/${url.queryParameter("file_id")}?sig=xyz")
            else -> MockResponse().setResponseCode(404)
        }
    }

    private fun ok(data: String) = MockResponse().setBody("""{"success":true,"detail":"ok","data":$data}""")
}

class EpisodeStreamResolverTest {
    private lateinit var server: MockWebServer
    private lateinit var torBox: FakeTorBox

    @BeforeTest
    fun setUp() {
        server = MockWebServer()
        torBox = FakeTorBox(cached = emptyMap())
        server.dispatcher = torBox
        server.start()
    }

    @AfterTest
    fun tearDown() = server.shutdown()

    private fun resolver(vararg items: TorrentCandidate) = EpisodeStreamResolver(
        torBox = TorBoxClient(KEY, server.url("/v1/api/").toString(), OkHttpClient()),
        sources = listOf(FakeSource(items.toList())),
        maxFileBytes = 8 * GB
    )

    private fun file(id: Int, name: String, size: Long) = """{"id":$id,"name":"$name","size":$size}"""
    private fun cachedFile(name: String, size: Long) = """{"name":"$name","size":$size}"""

    @Test
    fun picksCached1080pH264AndAddsOnlyIfCached() = runTest {
        torBox.cached = mapOf(
            HEVC_MKV to "[${cachedFile("Show.S01E02.1080p.x265.mkv", 1 * GB)}]",
            H264_MKV to "[${cachedFile("Show.S01E02.1080p.x264.mkv", 2 * GB)}]",
            UHD to "[${cachedFile("Show.S01E02.2160p.mkv", 6 * GB)}]"
        )
        torBox.register(H264_MKV, "[${file(0, "Show.S01E02.1080p.x264.mkv", 2 * GB)}]")

        val out = resolver(
            cand(UHD, "Show.S01E02.2160p.WEB.H265"),
            cand(HEVC_MKV, "Show.S01E02.1080p.WEB.x265"),
            cand(H264_MKV, "Show.S01E02.1080p.WEB.x264"),
            cand(REMUX, "Show.S01E02.1080p.BluRay.REMUX.AVC")
        ).resolve("tt1234567", 1, 2)

        val stream = assertIs<ResolveOutcome.Found>(out).stream
        assertEquals(H264_MKV, stream.infoHash)
        assertEquals(VideoCodec.H264, stream.videoCodec)
        assertEquals(Container.MKV, stream.container)
        assertEquals("https://cdn.example/dl/${stream.torrentId}/0?sig=xyz", stream.url)
        assertFalse(stream.reusedExisting)

        // 2160p and REMUX were never even sent to checkcached.
        val check = torBox.requests.first { it.path!!.contains("checkcached") }
        assertTrue(check.path!!.contains("format=list") && check.path!!.contains("list_files=true"))
        val checkedBody = check.body.clone().readUtf8()
        assertTrue(H264_MKV in checkedBody)
        assertFalse(UHD in checkedBody || REMUX in checkedBody)
        // Bearer auth everywhere; key only as requestdl's token, never in a CDN URL handed out.
        assertTrue(torBox.requests.all { it.getHeader("Authorization") == "Bearer $KEY" })
        assertFalse(stream.url.contains(KEY))
        val dl = torBox.requests.first { it.path!!.contains("requestdl") }
        assertEquals(KEY, dl.requestUrl!!.queryParameter("token"))
        assertEquals("true", dl.requestUrl!!.queryParameter("redirect"))
    }

    @Test
    fun hevcPreferredOnlyWhenNothingElse_orClientSupportsIt() = runTest {
        torBox.cached = mapOf(HEVC_MKV to "[${cachedFile("Show.S01E02.1080p.x265.mkv", 1 * GB)}]")
        torBox.register(HEVC_MKV, "[${file(3, "Show.S01E02.1080p.x265.mkv", 1 * GB)}]")
        val out = resolver(cand(HEVC_MKV, "Show.S01E02.1080p.WEB.x265")).resolve("tt1234567", 1, 2, ClientCaps(hevc = false))
        assertEquals(VideoCodec.HEVC, assertIs<ResolveOutcome.Found>(out).stream.videoCodec)
    }

    @Test
    fun mp4WinsOverMkvForSameCodec() = runTest {
        torBox.cached = mapOf(
            H264_MKV to "[${cachedFile("Show.S01E02.1080p.x264.mkv", 2 * GB)}]",
            H264_MP4 to "[${cachedFile("Show.S01E02.1080p.x264.mp4", 2 * GB)}]"
        )
        torBox.register(H264_MP4, "[${file(1, "Show.S01E02.1080p.x264.mp4", 2 * GB)}]")
        val out = resolver(
            cand(H264_MKV, "Show.S01E02.1080p.WEB.x264"),
            cand(H264_MP4, "Show.S01E02.1080p.WEB.x264")
        ).resolve("tt1234567", 1, 2)
        assertEquals(Container.MP4, assertIs<ResolveOutcome.Found>(out).stream.container)
    }

    @Test
    fun reusesTorrentAlreadyInAccount() = runTest {
        torBox.cached = mapOf(H264_MKV to "[${cachedFile("Show.S01E02.1080p.x264.mkv", 2 * GB)}]")
        torBox.account += H264_MKV
        torBox.register(H264_MKV, "[${file(0, "Show.S01E02.1080p.x264.mkv", 2 * GB)}]")

        val out = resolver(cand(H264_MKV, "Show.S01E02.1080p.WEB.x264")).resolve("tt1234567", 1, 2)
        assertTrue(assertIs<ResolveOutcome.Found>(out).stream.reusedExisting)
        assertTrue(torBox.requests.none { it.path!!.contains("createtorrent") })
    }

    @Test
    fun seasonPackPicksEpisodeFileAndSkipsOversizedFiles() = runTest {
        val packFiles = listOf(
            "Show.S01.1080p/Show.S01E01.1080p.x264.mkv" to 2 * GB,
            "Show.S01.1080p/Show.S01E02.1080p.x264.mkv" to 2 * GB,
            "Show.S01.1080p/Show.S01E03.1080p.x264.mkv" to 2 * GB
        )
        torBox.cached = mapOf(
            HUGE to "[${cachedFile("Show.S01E02.1080p.x264.mkv", 9 * GB)}]",
            PACK to packFiles.joinToString(",", "[", "]") { (n, s) -> cachedFile(n, s) }
        )
        torBox.register(PACK, packFiles.withIndex().joinToString(",", "[", "]") { (i, f) -> file(i + 10, f.first, f.second) })

        val out = resolver(
            cand(HUGE, "Show.S01E02.1080p.BluRay.x264"),
            cand(PACK, "Show.S01.1080p.WEB.x264")
        ).resolve("tt1234567", 1, 2)
        val stream = assertIs<ResolveOutcome.Found>(out).stream
        assertEquals(PACK, stream.infoHash)
        assertEquals(11, stream.fileId)
        assertEquals("Show.S01E02.1080p.x264.mkv", stream.fileName)
    }

    @Test
    fun fallsThroughWhenTorBoxRefusesTheAdd() = runTest {
        torBox.cached = mapOf(
            H264_MKV to "[${cachedFile("Show.S01E02.1080p.x264.mkv", 2 * GB)}]",
            HEVC_MKV to "[${cachedFile("Show.S01E02.1080p.x265.mkv", 1 * GB)}]"
        )
        torBox.refuseAdd = setOf(H264_MKV)
        torBox.register(HEVC_MKV, "[${file(4, "Show.S01E02.1080p.x265.mkv", 1 * GB)}]")
        val out = resolver(
            cand(H264_MKV, "Show.S01E02.1080p.WEB.x264"),
            cand(HEVC_MKV, "Show.S01E02.1080p.WEB.x265")
        ).resolve("tt1234567", 1, 2)
        assertEquals(HEVC_MKV, assertIs<ResolveOutcome.Found>(out).stream.infoHash)
    }

    @Test
    fun nothingCachedIsReportedAndNothingIsAdded() = runTest {
        torBox.cached = emptyMap()
        val out = resolver(cand(H264_MKV, "Show.S01E02.1080p.WEB.x264")).resolve("tt1234567", 1, 2)
        assertIs<ResolveOutcome.NotCached>(out)
        assertTrue(torBox.requests.none { it.path!!.contains("createtorrent") })
    }

    @Test
    fun noReleasesAtAll() = runTest {
        assertEquals(ResolveOutcome.NoReleases, resolver().resolve("tt1234567", 1, 2))
    }

    @Test
    fun badApiKeySurfacesAsTorBoxError() = runTest {
        torBox.authFails = true
        assertFailsWith<TorBoxException> {
            resolver(cand(H264_MKV, "Show.S01E02.1080p.WEB.x264")).resolve("tt1234567", 1, 2)
        }
    }

    @Test
    fun torrentioResponseIsParsed() = runTest {
        val torrentio = MockWebServer()
        torrentio.enqueue(
            MockResponse().setBody(
                """{"streams":[
                  {"name":"Torrentio\n1080p","title":"Show.S01.1080p.WEB.x264-GRP\nShow.S01E02.1080p.WEB.x264-GRP.mkv\n👤 42 💾 1.5 GB ⚙️ Site","infoHash":"${H264_MKV.uppercase()}","fileIdx":1},
                  {"name":"Torrentio\n4k","title":"Show.S01E02.2160p\n👤 9 💾 6 GB","infoHash":"$UHD"},
                  {"name":"Torrentio","title":"no hash"}
                ]}"""
            )
        )
        torrentio.start()
        try {
            val found = TorrentioSource(torrentio.url("/qualityfilter=480p").toString(), OkHttpClient())
                .findEpisode("tt1234567", 1, 2)
            assertEquals("/qualityfilter=480p/stream/series/tt1234567:1:2.json", torrentio.takeRequest().path)
            assertEquals(listOf(H264_MKV, UHD), found.map { it.infoHash })
            assertTrue(found[0].title.contains("Show.S01E02.1080p.WEB.x264-GRP.mkv"))
            assertFalse(found[0].title.contains("👤"))
            assertEquals((1.5 * GB).toLong(), found[0].sizeBytes)
        } finally {
            torrentio.shutdown()
        }
    }
}
