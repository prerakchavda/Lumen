package com.seerflix.lumen.proxy

import com.seerflix.lumen.proxy.sources.TorrentCandidate
import com.seerflix.lumen.proxy.sources.TorrentSource
import com.seerflix.lumen.proxy.torbox.EpisodeStreamResolver
import com.seerflix.lumen.proxy.torbox.TorBoxClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoutesTest {
    private val token = "0123456789abcdef-proxy-token"

    private fun withApp(torBox: MockWebServer, items: List<TorrentCandidate>, block: suspend io.ktor.server.testing.ApplicationTestBuilder.() -> Unit) =
        testApplication {
            val source = object : TorrentSource {
                override val name = "fake"
                override suspend fun findEpisode(imdbId: String, season: Int, episode: Int) = items
            }
            application {
                lumenProxyModule(
                    token,
                    EpisodeStreamResolver(TorBoxClient("tb_key", torBox.url("/v1/api/").toString(), OkHttpClient()), listOf(source), 8L shl 30)
                )
            }
            block()
        }

    @Test
    fun rejectsMissingOrWrongToken() {
        val tb = MockWebServer().apply { start() }
        withApp(tb, emptyList()) {
            assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/torbox/episode-stream?imdbId=tt1234567&season=1&episode=2").status)
            val wrong = client.get("/api/v1/torbox/episode-stream?imdbId=tt1234567&season=1&episode=2") { bearerAuth("nope") }
            assertEquals(HttpStatusCode.Unauthorized, wrong.status)
        }
        assertEquals(0, tb.requestCount)
        tb.shutdown()
    }

    @Test
    fun validatesParameters() {
        val tb = MockWebServer().apply { start() }
        withApp(tb, emptyList()) {
            val r = client.get("/api/v1/torbox/episode-stream?imdbId=1234&season=1&episode=2") { bearerAuth(token) }
            assertEquals(HttpStatusCode.BadRequest, r.status)
        }
        tb.shutdown()
    }

    @Test
    fun notCachedMessage() {
        val tb = MockWebServer().apply { start() }
        // mylist (account) and checkcached (nothing cached)
        repeat(2) { tb.enqueue(MockResponse().setBody("""{"success":true,"data":[]}""")) }
        withApp(tb, listOf(TorrentCandidate("a".repeat(40), "Show.S01E02.1080p.WEB.x264", null, "fake"))) {
            val r = client.get("/api/v1/torbox/episode-stream?imdbId=tt1234567&season=1&episode=2") { bearerAuth(token) }
            assertEquals(HttpStatusCode.NotFound, r.status)
            val body = r.bodyAsText()
            assertTrue(body.contains("\"status\":\"not_cached\""))
            assertTrue(body.contains("No cached 1080p stream found"))
        }
        tb.shutdown()
    }

    @Test
    fun upstreamErrorNeverLeaksKey() {
        val tb = MockWebServer().apply { start() }
        repeat(3) { tb.enqueue(MockResponse().setResponseCode(500).setBody("""{"success":false,"detail":"boom"}""")) }
        withApp(tb, listOf(TorrentCandidate("a".repeat(40), "Show.S01E02.1080p.WEB.x264", null, "fake"))) {
            val r = client.get("/api/v1/torbox/episode-stream?imdbId=tt1234567&season=1&episode=2") { bearerAuth(token) }
            assertEquals(HttpStatusCode.BadGateway, r.status)
            assertFalse(r.bodyAsText().contains("tb_key"))
        }
        tb.shutdown()
    }

    @Test
    fun configReadsDotEnvAndEnvOverrides() {
        val f = File.createTempFile("lumen", ".env").apply {
            writeText("TORBOX_API_KEY=from_file\nLUMEN_PROXY_TOKEN=\"$token\"\n# comment\nTORBOX_MAX_FILE_GB=4\n")
            deleteOnExit()
        }
        val cfg = ProxyConfig.load(env = mapOf("TORBOX_API_KEY" to "from_env"), dotEnv = f)
        assertEquals("from_env", cfg.torBoxApiKey)
        assertEquals(token, cfg.proxyToken)
        assertEquals(4L shl 30, cfg.maxFileBytes)
        assertEquals(listOf("torrentio"), cfg.sources)
    }
}
