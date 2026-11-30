package com.seerflix.lumen.proxy.sources

/** A release that might contain the episode. Hashes are lower-case hex BTIH. */
data class TorrentCandidate(
    val infoHash: String,
    /** Release name plus any file name hint the source gives (used for quality filtering). */
    val title: String,
    val sizeBytes: Long?,
    val source: String
)

/** Where episode releases come from. Implementations must not throw for "nothing found". */
interface TorrentSource {
    val name: String
    suspend fun findEpisode(imdbId: String, season: Int, episode: Int): List<TorrentCandidate>
}

private val HEX40 = Regex("^[0-9a-fA-F]{40}$")
private val BTIH = Regex("""(?i)urn:btih:([0-9a-z]{32,40})""")
private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

/** Normalizes a hex or base32 info hash (or a magnet containing one) to lower-case hex. */
fun normalizeInfoHash(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val value = BTIH.find(raw)?.groupValues?.get(1) ?: raw.trim()
    if (HEX40.matches(value)) return value.lowercase()
    if (value.length == 32) {
        var bits = 0
        var buffer = 0L
        val out = StringBuilder()
        for (c in value.uppercase()) {
            val v = BASE32.indexOf(c)
            if (v < 0) return null
            buffer = (buffer shl 5) or v.toLong()
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.append("%02x".format(((buffer shr bits) and 0xFF).toInt()))
            }
        }
        return out.toString().takeIf { it.length == 40 }
    }
    return null
}

fun magnetFor(infoHash: String, name: String?): String = buildString {
    append("magnet:?xt=urn:btih:").append(infoHash)
    if (!name.isNullOrBlank()) append("&dn=").append(java.net.URLEncoder.encode(name, Charsets.UTF_8))
}
