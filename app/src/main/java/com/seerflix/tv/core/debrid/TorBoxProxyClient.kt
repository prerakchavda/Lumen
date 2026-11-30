package com.seerflix.tv.core.debrid

import com.seerflix.tv.core.network.GeneralClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.DeviceCapabilityProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the Lumen TorBox proxy (server/ in this repo) runs, and the shared token it expects.
 * The TorBox API key itself never reaches the TV: it stays on the proxy.
 */
data class TorBoxProxySettings(val url: String = "", val token: String = "") {
    val isConfigured: Boolean get() = url.isNotBlank() && token.isNotBlank()
}

/** Mirrors the proxy's EpisodeStream JSON. */
@Serializable
data class TorBoxEpisodeStream(
    val url: String,
    val fileName: String = "",
    val sizeBytes: Long = 0L,
    val releaseName: String = "",
    val infoHash: String = "",
    val torrentId: Int = 0,
    val fileId: Int = 0,
    val resolution: Int? = null,
    val videoCodec: String = "UNKNOWN",
    val is10Bit: Boolean = false,
    val audio: String? = null,
    val container: String = "OTHER",
    val reusedExisting: Boolean = false
) {
    /** Short "1080p · H264 · AAC · MKV · 2.1 GB" line for the player. */
    fun summary(): String = listOfNotNull(
        resolution?.let { "${it}p" },
        videoCodec.takeIf { it != "UNKNOWN" }?.let { if (is10Bit) "$it 10-bit" else it },
        audio?.uppercase(),
        container.takeIf { it != "OTHER" },
        sizeBytes.takeIf { it > 0 }?.let { "%.1f GB".format(it / 1_073_741_824.0) }
    ).joinToString(" · ")
}

sealed interface TorBoxResolveResult {
    data class Ready(val stream: TorBoxEpisodeStream) : TorBoxResolveResult
    /** Releases exist but none is cached on TorBox in 1080p. */
    data object NotCached : TorBoxResolveResult
    data object NoReleases : TorBoxResolveResult
    data object NotConfigured : TorBoxResolveResult
    data object Unauthorized : TorBoxResolveResult
    data class Unreachable(val reason: String) : TorBoxResolveResult
    data class UpstreamError(val message: String) : TorBoxResolveResult
}

@Singleton
class TorBoxProxyClient @Inject constructor(
    private val prefs: SessionPreferences,
    @GeneralClient http: OkHttpClient,
    private val capabilities: DeviceCapabilityProvider
) {
    // Resolving runs indexer lookups and several TorBox calls on the proxy: allow it time.
    private val client = http.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .build()

    suspend fun resolveEpisode(imdbId: String, season: Int, episode: Int): TorBoxResolveResult {
        val settings = prefs.torBoxProxyFlow.first()
        if (!settings.isConfigured) return TorBoxResolveResult.NotConfigured
        val base = normalizeProxyUrl(settings.url) ?: return TorBoxResolveResult.NotConfigured
        val hevc = runCatching { capabilities.current().hevc }.getOrDefault(false)
        val url = base.toHttpUrlOrNull()!!.newBuilder()
            .addPathSegments("api/v1/torbox/episode-stream")
            .addQueryParameter("imdbId", imdbId)
            .addQueryParameter("season", season.toString())
            .addQueryParameter("episode", episode.toString())
            .addQueryParameter("hevc", hevc.toString())
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${settings.token}")
            .header("Accept", "application/json")
            .get()
            .build()
        return withContext(Dispatchers.IO) {
            try {
                client.newCall(request).execute().use { resp ->
                    parseResponse(resp.code, resp.body?.string().orEmpty())
                }
            } catch (e: IOException) {
                TorBoxResolveResult.Unreachable(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        @Serializable
        private data class ProxyResponse(
            val status: String = "",
            val message: String? = null,
            val stream: TorBoxEpisodeStream? = null
        )

        /** Maps the proxy's reply (see server/README.md) to a result. */
        fun parseResponse(httpCode: Int, body: String): TorBoxResolveResult {
            val parsed = runCatching { json.decodeFromString(ProxyResponse.serializer(), body) }.getOrNull()
            return when {
                httpCode == 401 || parsed?.status == "unauthorized" -> TorBoxResolveResult.Unauthorized
                parsed?.status == "ok" && parsed.stream != null && parsed.stream.url.startsWith("http") ->
                    TorBoxResolveResult.Ready(parsed.stream)
                parsed?.status == "not_cached" -> TorBoxResolveResult.NotCached
                parsed?.status == "no_releases" -> TorBoxResolveResult.NoReleases
                else -> TorBoxResolveResult.UpstreamError(parsed?.message ?: "HTTP $httpCode")
            }
        }

        /** "192.168.1.10:8787/" → "http://192.168.1.10:8787"; null when it isn't a usable URL. */
        fun normalizeProxyUrl(raw: String): String? {
            val trimmed = raw.trim()
            val hasScheme = trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)
            val withScheme = (if (hasScheme) trimmed else "http://$trimmed").trimEnd('/')
            if (withScheme.substringAfter("://").isBlank()) return null
            val parsed = withScheme.toHttpUrlOrNull() ?: return null
            if (parsed.host.isBlank()) return null
            return withScheme
        }
    }
}
