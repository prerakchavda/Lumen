package com.seerflix.tv.core.network

import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.player.FakeRetrofitApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Which changes make the live connection to the server start over. */
class JellyfinSocketClientTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }
    private val connections = LinkedBlockingQueue<Call>()
    private lateinit var prefs: SessionPreferences
    private lateinit var client: JellyfinSocketClient

    @Before
    fun setUp() = runBlocking {
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
        prefs.saveServerUrls(jellyfinUrl = "http://old", seerrUrl = "")
        prefs.upsertAndActivateProfile(UserProfile("u1", "Alex", "u1", "token"))
        // Handshakes that never finish: each one is held open until it is given up.
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            connections += chain.call()
            while (!chain.call().isCanceled()) Thread.sleep(POLL_MS)
            throw IOException("Canceled")
        }.build()
        client = JellyfinSocketClient(http, prefs, FakeRetrofitApi("Jellyfin").create<JellyfinApi>(), json)
    }

    @After
    fun tearDown() = client.stop()

    @Test
    fun `a new server address reconnects although the token is the same`() = runBlocking {
        client.start()
        val first = nextConnection()!!

        client.start()
        assertNull("nothing changed", nextConnection(SETTLE_MS))

        prefs.saveServerUrls(jellyfinUrl = "http://new", seerrUrl = "")
        client.start()
        val second = nextConnection()!!
        assertTrue(first.isCanceled())
        assertFalse(second.isCanceled())
        assertEquals(SocketState.CONNECTING, client.state.value)
    }

    @Test
    fun `signing out closes the connection`() = runBlocking {
        client.start()
        val connection = nextConnection()!!

        prefs.setActiveProfile(null)
        client.start()

        assertTrue(connection.isCanceled())
        assertEquals(SocketState.DISCONNECTED, client.state.value)
        assertNull(nextConnection(SETTLE_MS))
    }

    private fun nextConnection(timeoutMs: Long = TIMEOUT_MS): Call? =
        connections.poll(timeoutMs, TimeUnit.MILLISECONDS)

    private companion object {
        const val POLL_MS = 10L
        const val SETTLE_MS = 200L
        const val TIMEOUT_MS = 10_000L
    }
}
