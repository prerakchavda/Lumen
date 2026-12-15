package com.seerflix.tv.core.player

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Timeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class AssSubtitleLoaderTest {
    @Test
    fun `bounded reader accepts exact limit but rejects oversized bodies`() {
        val bytes = "test".toByteArray()
        assertEquals("test", readBoundedSubtitle(ByteArrayInputStream(bytes), -1, 4))
        assertNull(readBoundedSubtitle(ByteArrayInputStream(bytes), 4, 3))
        assertNull(readBoundedSubtitle(ByteArrayInputStream(bytes), -1, 3))
    }

    @Test
    fun `cancelling load cancels network call`() = runTest {
        lateinit var call: FakeCall
        val loader = AssSubtitleLoader(Call.Factory { request -> FakeCall(request).also { call = it } })
        val job = async(start = CoroutineStart.UNDISPATCHED) { loader.load("http://example.test/sub.ass") }
        job.cancelAndJoin()
        assertTrue(call.isCanceled())
        // A late cancellation callback must not resurrect the request or throw.
        call.callback.onFailure(call, IOException("cancelled"))
        assertTrue(job.isCancelled)
    }

    @Test
    fun `successful response parses subtitle cues`() = runTest {
        lateinit var call: FakeCall
        val loader = AssSubtitleLoader(Call.Factory { request -> FakeCall(request).also { call = it } })
        val result = async(start = CoroutineStart.UNDISPATCHED) { loader.load("http://example.test/sub.ass") }
        val body = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.00,0:00:05.00,Default,,0,0,0,,Hello
        """.trimIndent()
        call.callback.onResponse(
            call,
            Response.Builder()
                .request(call.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody())
                .build()
        )
        val cues = result.await()
        assertEquals(1, cues.size)
        assertEquals("Hello", cues.single().text)
    }

    private class FakeCall(private val originalRequest: Request) : Call {
        lateinit var callback: Callback
        private var cancelled = false
        override fun request(): Request = originalRequest
        override fun execute(): Response = error("Blocking execution must not be used")
        override fun enqueue(responseCallback: Callback) { callback = responseCallback }
        override fun cancel() { cancelled = true }
        override fun isExecuted(): Boolean = ::callback.isInitialized
        override fun isCanceled(): Boolean = cancelled
        override fun timeout(): Timeout = Timeout.NONE
        override fun clone(): Call = FakeCall(originalRequest)
    }
}
