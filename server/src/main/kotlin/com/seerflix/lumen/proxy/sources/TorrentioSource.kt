package com.seerflix.lumen.proxy.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.slf4j.LoggerFactory

/**
 * Torrentio (Stremio addon) lookup by IMDb id: GET {base}/stream/series/{imdb}:{s}:{e}.json.
 * [baseUrl] may include Torrentio config segments (e.g. ".../qualityfilter=4k,480p").
 */
class TorrentioSource(
    baseUrl: String,
    private val http: OkHttpClient
) : TorrentSource {
    override val name = "torrentio"
    private val base = baseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val log = LoggerFactory.getLogger(TorrentioSource::class.java)

    @Serializable
    private data class StreamsResponse(val streams: List<Stream> = emptyList())

    @Serializable
    private data class Stream(
        val name: String? = null,
        val title: String? = null,
        val description: String? = null,
        val infoHash: String? = null,
        val behaviorHints: BehaviorHints? = null
    )

    @Serializable
    private data class BehaviorHints(val filename: String? = null, val videoSize: Long? = null)

    override suspend fun findEpisode(imdbId: String, season: Int, episode: Int): List<TorrentCandidate> =
        withContext(Dispatchers.IO) {
            val url = "$base/stream/series/$imdbId:$season:$episode.json"
            val req = Request.Builder().url(url).header("Accept", "application/json").get().build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        log.warn("Torrentio answered HTTP {}", resp.code)
                        return@use emptyList()
                    }
                    val body = json.decodeFromString(StreamsResponse.serializer(), resp.body?.string().orEmpty())
                    body.streams.mapNotNull { s ->
                        val hash = normalizeInfoHash(s.infoHash) ?: return@mapNotNull null
                        val text = s.title ?: s.description ?: ""
                        // Line 1 is the release; a pack adds the episode file on line 2; the stats
                        // line (seeders / size / site) follows.
                        val lines = text.lines().filter { it.isNotBlank() && !it.contains("👤") }
                        val title = (lines + listOfNotNull(s.behaviorHints?.filename, s.name?.replace('\n', ' ')))
                            .joinToString(" | ")
                        TorrentCandidate(
                            infoHash = hash,
                            title = title,
                            sizeBytes = s.behaviorHints?.videoSize ?: parseSize(text),
                            source = name
                        )
                    }
                }
            }.getOrElse {
                log.warn("Torrentio lookup failed: {}", it.message)
                emptyList()
            }
        }

    private fun parseSize(text: String): Long? {
        val m = Regex("""💾\s*([\d.]+)\s*(GB|MB|TB)""", RegexOption.IGNORE_CASE).find(text) ?: return null
        val v = m.groupValues[1].toDoubleOrNull() ?: return null
        val mult = when (m.groupValues[2].uppercase()) {
            "TB" -> 1L shl 40
            "GB" -> 1L shl 30
            else -> 1L shl 20
        }
        return (v * mult).toLong()
    }
}
