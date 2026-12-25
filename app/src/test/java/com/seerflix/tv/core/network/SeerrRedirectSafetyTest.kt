package com.seerflix.tv.core.network

import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * A Seerr that redirects to its own second address (HTTP to HTTPS in the field, two local ports
 * here) must see the same identity on both hops: the admin API key may not appear on the second one
 * because the marker that forbids it was only read on the first.
 */
class SeerrRedirectSafetyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var prefs: SessionPreferences
    private lateinit var first: RecordingServer
    private lateinit var second: RecordingServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        prefs = SessionPreferences(File(tempFolder.root, "redirect.preferences_pb"), Json { ignoreUnknownKeys = true })
        second = RecordingServer { "HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n" }
        first = RecordingServer { "HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n" }
        client = NetworkModule.provideSeerrOkHttp(prefs)
    }

    @After
    fun tearDown() {
        first.close()
        second.close()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }

    @Test
    fun `a session-only call never gets the admin key on any hop`() {
        configure(redirectStatus = 302)

        call(Request.Builder().header(SEERR_SESSION_ONLY_HEADER, "1"))

        assertNoKey(first)
        assertNoKey(second)
    }

    @Test
    fun `a write by an unlinked Kids profile stays anonymous when the redirect turns it into a GET`() {
        configure(redirectStatus = 302, profile("kid").copy(kidsMode = true))

        call(Request.Builder().post("{}".toRequestBody()))

        assertEquals("POST", first.requests.single().method)
        assertEquals("GET", second.requests.single().method)
        assertNoKey(first)
        assertNoKey(second)
    }

    @Test
    fun `a linked profile keeps its own Seerr user on every hop`() {
        configure(redirectStatus = 307, profile("a").copy(seerrUserId = 7))

        call(Request.Builder().post("{}".toRequestBody()))

        listOf(first, second).forEach { server ->
            assertEquals(API_KEY, server.requests.single().headers["x-api-key"])
            assertEquals("7", server.requests.single().headers["x-api-user"])
        }
    }

    @Test
    fun `the key does not follow a redirect to a host that is not Seerr`() {
        configure(redirectStatus = 302, secondIsConfigured = false)

        call(Request.Builder().header(SEERR_SESSION_ONLY_HEADER, "0"))

        assertEquals(API_KEY, first.requests.single().headers["x-api-key"])
        assertNoKey(second)
    }

    private fun profile(id: String) =
        UserProfile(id = id, name = id, jellyfinUserId = "jf-$id", jellyfinToken = "token-$id")

    private fun configure(redirectStatus: Int, profile: UserProfile? = null, secondIsConfigured: Boolean = true) =
        runBlocking {
            prefs.saveServerUrls(
                jellyfinUrl = "http://jf.test",
                seerrUrl = if (secondIsConfigured) second.url else first.url,
                seerrLocalUrl = first.url,
                seerrApiKey = API_KEY
            )
            profile?.let { prefs.upsertAndActivateProfile(it) }
            first.respond = {
                "HTTP/1.1 $redirectStatus Moved\r\nLocation: ${second.url}/api/v1/request\r\n" +
                    "Content-Length: 0\r\nConnection: close\r\n\r\n"
            }
        }

    private fun call(request: Request.Builder) {
        client.newCall(request.url("http://seerr.local/api/v1/request").build()).execute().use {
            assertEquals(200, it.code)
        }
    }

    private fun assertNoKey(server: RecordingServer) {
        val headers = server.requests.single().headers
        assertNull(headers["x-api-key"])
        assertNull(headers["x-api-user"])
        assertNull("the internal marker must not leave the device", headers[SEERR_SESSION_ONLY_HEADER.lowercase()])
    }

    private class RecordedRequest(val method: String, val headers: Map<String, String>)

    private class RecordingServer(@Volatile var respond: () -> String) {
        private val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val url = "http://127.0.0.1:${socket.localPort}"
        val requests = CopyOnWriteArrayList<RecordedRequest>()

        init {
            thread(isDaemon = true) {
                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    client.use {
                        val reader = it.getInputStream().bufferedReader()
                        val method = reader.readLine().orEmpty().substringBefore(' ')
                        val headers = generateSequence { reader.readLine() }.takeWhile { line -> line.isNotEmpty() }
                            .associate { line ->
                                line.substringBefore(':').lowercase() to line.substringAfter(':').trim()
                            }
                        repeat(headers["content-length"]?.toInt() ?: 0) { reader.read() }
                        requests += RecordedRequest(method, headers)
                        it.getOutputStream().write(respond().toByteArray())
                    }
                }
            }
        }

        fun close() = socket.close()
    }

    private companion object {
        const val API_KEY = "admin-key"
    }
}
