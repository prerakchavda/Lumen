package com.seerflix.tv.core.player

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.resume

/**
 * Loads ASS/SSA without blocking a coroutine thread. Cancelling playback cancels the underlying
 * OkHttp call, including a slow or stalled response body.
 */
internal class AssSubtitleLoader(
    private val calls: Call.Factory,
    private val maxBytes: Long = DEFAULT_MAX_BYTES
) {
    init {
        require(maxBytes > 0)
    }

    suspend fun load(url: String): List<AssCue> = runCatchingCancellable {
        val request = Request.Builder().url(url).build()
        suspendCancellableCoroutine { continuation ->
            val call = calls.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resume(emptyList())
                }

                override fun onResponse(call: Call, response: Response) {
                    val cues = response.use {
                        if (!it.isSuccessful) return@use emptyList()
                        val body = it.body ?: return@use emptyList()
                        if (!continuation.isActive) return@use emptyList()
                        runCatching {
                            val text = body.byteStream().use { input ->
                                readBoundedSubtitle(input, body.contentLength(), maxBytes)
                            } ?: return@runCatching emptyList()
                            AssSubtitleParser.parse(text)
                        }.getOrDefault(emptyList())
                    }
                    continuation.resume(cues)
                }
            })
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val DEFAULT_MAX_BYTES = 8L * 1024L * 1024L
    }
}

/** The server's length header is only a hint: enforce the limit on actual bytes as well. */
internal fun readBoundedSubtitle(input: InputStream, declaredBytes: Long, maxBytes: Long): String? {
    require(maxBytes > 0)
    if (declaredBytes > maxBytes) return null
    val buffer = ByteArrayOutputStream()
    val chunk = ByteArray(8192)
    var total = 0L
    while (true) {
        val read = input.read(chunk)
        if (read < 0) break
        if (read == 0) continue
        total += read
        if (total > maxBytes) return null
        buffer.write(chunk, 0, read)
    }
    return buffer.toString(Charsets.UTF_8.name())
}
