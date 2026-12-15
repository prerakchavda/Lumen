package com.seerflix.tv.core.player

import android.util.LruCache
import androidx.compose.runtime.Immutable
import com.seerflix.tv.core.network.GeneralClient
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse

@Immutable
data class ResolvedPreviewStream(
    val videoUrl: String,
    val audioUrl: String? = null,
    val isYouTube: Boolean = false
)

@Singleton
class YouTubeTrailerResolver internal constructor(
    private val prefs: SessionPreferences,
    private val generalClient: OkHttpClient?,
    private val clock: () -> Long = System::currentTimeMillis
) {
    @Inject
    constructor(
        prefs: SessionPreferences,
        @GeneralClient generalClient: OkHttpClient
    ) : this(prefs = prefs, generalClient = generalClient, clock = System::currentTimeMillis)

    private data class CachedStream(val stream: ResolvedPreviewStream, val cachedAtMs: Long)

    private val cache = LruCache<String, CachedStream>(40)

    @Volatile
    private var initialized = false

    private val npOkHttp by lazy {
        (generalClient?.newBuilder() ?: OkHttpClient.Builder())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun ensureInit() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                NewPipe.init(OkHttpNewPipeDownloader(npOkHttp), Localization.DEFAULT)
                initialized = true
            }
        }
    }

    fun buildJellyfinTrailerUrl(localTrailerId: String): String? {
        // The trailer is served by the server that owns the title (ids are server scoped).
        val serverId = com.seerflix.tv.core.model.ServerScopedId.serverOf(localTrailerId)
        val base = prefs.resolvedUrlFor(serverId)
            .trim()
            .trimEnd('/')
            .takeIf { it.isNotBlank() } ?: return null
        val token = prefs.tokenFor(serverId).orEmpty()
        val rawId = com.seerflix.tv.core.model.ServerScopedId.rawOf(localTrailerId)
        return "$base/Videos/$rawId/stream?Static=true&api_key=$token"
    }

    /** Drops a cached stream so the next [resolvePreview] re-extracts it (e.g. after a 403 on an expired URL). */
    fun evict(youtubeKey: String?) {
        if (!youtubeKey.isNullOrBlank()) cache.remove(youtubeKey)
    }

    suspend fun resolvePreview(
        localTrailerId: String?,
        youtubeKey: String?,
        timeoutMs: Long = 7_000L
    ): ResolvedPreviewStream? {
        if (!localTrailerId.isNullOrBlank()) {
            buildJellyfinTrailerUrl(localTrailerId)?.let { url ->
                return ResolvedPreviewStream(videoUrl = url, isYouTube = false)
            }
        }
        if (youtubeKey.isNullOrBlank()) return null

        val now = clock()
        cache.get(youtubeKey)?.let { cached ->
            if (now - cached.cachedAtMs in 0L until CACHE_TTL_MS) return cached.stream
            cache.remove(youtubeKey)
        }

        // NewPipe extraction is blocking network I/O: run it interruptibly so the timeout (and caller
        // cancellation) actually stops it, and don't let runCatching swallow the CancellationException.
        return withTimeoutOrNull(timeoutMs) {
            try {
                runInterruptible(Dispatchers.IO) {
                    ensureInit()
                    val watchUrl = "https://www.youtube.com/watch?v=$youtubeKey"
                    val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)

                    // Prefer 480p-1080p muxed MP4 stream for low-latency hero previews; if YouTube
                    // only offers 360p muxed, fall through to 1080p adaptive video+audio instead.
                    val muxedHd = info.videoStreams
                        .filter { it.format?.mimeType?.contains("mp4", ignoreCase = true) == true }
                        .sortedByDescending { it.height }
                        .firstOrNull { it.height in 480..1080 && !it.content.isNullOrBlank() }

                    val resolved = if (muxedHd != null) {
                        ResolvedPreviewStream(videoUrl = muxedHd.content, isYouTube = true)
                    } else {
                        val videoOnly = info.videoOnlyStreams
                            .filter { it.height in 480..1080 && !it.content.isNullOrBlank() }
                            .maxByOrNull { it.height }
                        val audioOnly = info.audioStreams
                            .filter { !it.content.isNullOrBlank() }
                            .maxByOrNull { it.averageBitrate }
                        if (videoOnly != null) {
                            ResolvedPreviewStream(
                                videoUrl = videoOnly.content,
                                audioUrl = audioOnly?.content,
                                isYouTube = true
                            )
                        } else {
                            // Last resort: lower-res muxed stream if adaptive streams aren't present.
                            val fallbackMuxed = info.videoStreams.firstOrNull { !it.content.isNullOrBlank() }
                            fallbackMuxed?.let { ResolvedPreviewStream(videoUrl = it.content, isYouTube = true) }
                        }
                    }
                    resolved?.also { cache.put(youtubeKey, CachedStream(it, clock())) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    companion object {
        /** YouTube signed stream URLs expire after ~6 hours; refresh after 2 hours to avoid 403s. */
        internal const val CACHE_TTL_MS = 2L * 60 * 60 * 1000L
    }
}

private class OkHttpNewPipeDownloader(
    private val client: OkHttpClient
) : Downloader() {
    override fun execute(request: NpRequest): NpResponse {
        val builder = Request.Builder()
            .url(request.url())
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            )

        request.headers().forEach { (key, values) ->
            builder.removeHeader(key)
            values.forEach { value -> builder.addHeader(key, value) }
        }

        val dataToSend = request.dataToSend()
        when (request.httpMethod()) {
            "POST" -> builder.post((dataToSend ?: ByteArray(0)).toRequestBody())
            "HEAD" -> builder.head()
            else -> builder.get()
        }

        return client.newCall(builder.build()).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            val latestUrl = resp.request.url.toString()
            val headersMap = resp.headers.toMultimap()
            NpResponse(resp.code, resp.message, headersMap, bodyStr, latestUrl)
        }
    }
}
