package com.seerflix.lumen.proxy.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.slf4j.LoggerFactory

/**
 * Prowlarr search (GET /api/v1/search, type=tvsearch, TV categories) using Prowlarr's ID query
 * syntax: {ImdbId:tt…}{Season:N}{Episode:N}. Only results that expose an info hash or a magnet
 * link are usable: TorBox's cache check needs the hash, and .torrent downloads aren't fetched.
 */
class ProwlarrSource(
    baseUrl: String,
    private val apiKey: String,
    private val http: OkHttpClient
) : TorrentSource {
    override val name = "prowlarr"
    private val base = baseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val log = LoggerFactory.getLogger(ProwlarrSource::class.java)

    @Serializable
    private data class Release(
        val title: String? = null,
        val size: Long? = null,
        val infoHash: String? = null,
        val magnetUrl: String? = null,
        val guid: String? = null,
        val protocol: String? = null
    )

    override suspend fun findEpisode(imdbId: String, season: Int, episode: Int): List<TorrentCandidate> =
        withContext(Dispatchers.IO) {
            val url = "$base/api/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("query", "{ImdbId:$imdbId}{Season:$season}{Episode:$episode}")
                .addQueryParameter("type", "tvsearch")
                .addQueryParameter("categories", "5000")
                .addQueryParameter("limit", "100")
                .build()
            val req = Request.Builder().url(url).header("X-Api-Key", apiKey).get().build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        log.warn("Prowlarr answered HTTP {}", resp.code)
                        return@use emptyList()
                    }
                    json.decodeFromString<List<Release>>(resp.body?.string().orEmpty())
                        .filter { it.protocol == null || it.protocol.equals("torrent", ignoreCase = true) }
                        .mapNotNull { r ->
                            val hash = normalizeInfoHash(r.infoHash)
                                ?: r.magnetUrl?.takeIf { it.startsWith("magnet:") }?.let(::normalizeInfoHash)
                                ?: r.guid?.takeIf { it.startsWith("magnet:") }?.let(::normalizeInfoHash)
                                ?: return@mapNotNull null
                            TorrentCandidate(hash, r.title.orEmpty(), r.size, name)
                        }
                }
            }.getOrElse {
                log.warn("Prowlarr search failed: {}", it.message)
                emptyList()
            }
        }
}
