package com.seerflix.tv.core.network

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Socket
import java.net.URI
import java.util.Collections
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors

/** The form a phone on the home network fills in for the TV. */
class SetupCompanionServerTest {
    private val received = Collections.synchronizedList(mutableListOf<CompanionFormResult>())
    private val server = SetupCompanionServer { "127.0.0.1" }

    @After
    fun tearDown() = server.close()

    @Test
    fun `a request without a Host header is refused`() {
        val form = start()

        assertStatus(403, send(form, "GET ${form.path} HTTP/1.1\r\n\r\n"))
        assertStatus(403, send(form, "GET ${form.path} HTTP/1.1\r\nHost: evil.example\r\n\r\n"))
        assertStatus(200, send(form, "GET ${form.path} HTTP/1.1\r\nHost: ${form.authority}\r\n\r\n"))
    }

    @Test
    fun `submissions racing each other are accepted once`() {
        val form = start()
        val barrier = CyclicBarrier(CLIENTS)
        val pool = Executors.newFixedThreadPool(CLIENTS)
        try {
            val answers = (1..CLIENTS).map { n ->
                pool.submit(
                    Callable {
                        Socket(form.host, form.port).use { socket ->
                            barrier.await()
                            socket.exchange(post(form, "jellyfinUrl=http%3A%2F%2Fjf$n"))
                        }
                    }
                )
            }.map { it.get() }

            assertEquals(1, answers.count { it.startsWith("HTTP/1.1 200") })
            assertEquals(1, received.size)
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `a submission is followed by a fresh form without the API key`() {
        val form = start()

        assertStatus(200, send(form, post(form, "jellyfinUrl=http%3A%2F%2Ftypo&seerrApiKey=fixture-key")))

        assertEquals("fixture-key", received.single().seerrApiKey)
        val next = URI(server.companionUrl!!)
        assertNotEquals(form, next)
        assertStatus(404, send(form, get(form)))
        val page = send(next, get(next))
        assertStatus(200, page)
        assertTrue(page.contains("http://typo"))
        assertFalse(page.contains("fixture-key"))
    }

    @Test
    fun `half a form is not submitted`() {
        val form = start()
        val wholeForm = post(form, "jellyfinUrl=http%3A%2F%2Fjf&seerrUrl=http%3A%2F%2Fseerr")

        // The phone stalls...
        assertStatus(400, send(form, wholeForm.dropLast(10)))
        // ...or hangs up.
        Socket(form.host, form.port).use { socket ->
            socket.getOutputStream().write(wholeForm.dropLast(10).toByteArray())
            socket.shutdownOutput()
            assertStatus(400, socket.getInputStream().bufferedReader().readText())
        }

        assertTrue(received.isEmpty())
        // The form is still good for a complete attempt.
        assertStatus(200, send(form, wholeForm))
        assertEquals("http://seerr", received.single().seerrUrl)
    }

    @Test
    fun `stopping takes the address away`() {
        start()
        server.stop()
        assertNull(server.companionUrl)
    }

    @Test
    fun `a TV without a network offers no form`() {
        assertNull(SetupCompanionServer { null }.start { received += it })
    }

    @Test
    fun `the home network is preferred over VPN, Wi-Fi Direct and mobile data`() {
        val names = listOf("tun0", "rmnet_data0", "p2p-wlan0-0", "br0", "wlan0", "eth0")

        assertEquals(
            listOf("wlan0", "eth0", "br0", "tun0", "rmnet_data0", "p2p-wlan0-0"),
            names.sortedBy { SetupCompanionServer.interfaceRank(it) }
        )
    }

    private fun start(): URI = URI(server.start { received += it }!!)

    private fun get(form: URI) = "GET ${form.path} HTTP/1.1\r\nHost: ${form.authority}\r\n\r\n"

    private fun post(form: URI, body: String) =
        "POST ${form.path}save HTTP/1.1\r\nHost: ${form.authority}\r\nContent-Length: ${body.length}\r\n\r\n$body"

    private fun send(form: URI, request: String): String =
        Socket(form.host, form.port).use { it.exchange(request) }

    private fun Socket.exchange(request: String): String {
        getOutputStream().write(request.toByteArray())
        return getInputStream().bufferedReader().readText()
    }

    private fun assertStatus(code: Int, response: String) =
        assertTrue("expected $code, got: ${response.lineSequence().first()}", response.startsWith("HTTP/1.1 $code"))

    private companion object {
        /** As many as the server handles at the same time. */
        const val CLIENTS = 4
    }
}
