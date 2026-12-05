package com.seerflix.tv.core.player

/**
 * Runtime detection for the bundled Jellyfin Media3 FFmpeg audio decoder extension
 * (`org.jellyfin.media3:media3-ffmpeg-decoder`).
 *
 * Uses reflection so JVM unit tests (where Android native `.so` libraries cannot be loaded)
 * gracefully treat FFmpeg as unavailable unless explicitly overridden via
 * [availabilityOverrideForTesting].
 */
object FfmpegAudioSupport {
    /** Surround / lossless codecs the bundled FFmpeg audio extension can decode locally to PCM. */
    val SOFTWARE_SURROUND_CODECS: List<String> = listOf("ac3", "eac3", "dts", "dca", "truehd")

    /** Full set of audio codecs handled locally when software audio decoding is active. */
    val SOFTWARE_DECODABLE_CODECS: Set<String> = setOf(
        "aac", "mp3", "mp2", "opus", "flac", "vorbis", "ac3", "eac3", "dts", "dca", "truehd", "alac"
    )

    private val codecToMime: Map<String, String> = mapOf(
        "aac" to "audio/mp4a-latm",
        "mp3" to "audio/mpeg",
        "mp2" to "audio/mpeg-L2",
        "opus" to "audio/opus",
        "flac" to "audio/flac",
        "vorbis" to "audio/vorbis",
        "ac3" to "audio/ac3",
        "eac3" to "audio/eac3",
        "dts" to "audio/vnd.dts",
        "dca" to "audio/vnd.dts.hd",
        "truehd" to "audio/true-hd",
        "alac" to "audio/alac"
    )

    @Volatile
    internal var availabilityOverrideForTesting: Boolean? = null

    private val detectedAvailable: Boolean by lazy {
        runCatching {
            val clazz = Class.forName("androidx.media3.decoder.ffmpeg.FfmpegLibrary")
            val method = clazz.getMethod("isAvailable")
            method.invoke(null) as? Boolean == true
        }.getOrDefault(false)
    }

    private val supportsFormatMethod by lazy {
        runCatching {
            Class.forName("androidx.media3.decoder.ffmpeg.FfmpegLibrary")
                .getMethod("supportsFormat", String::class.java)
        }.getOrNull()
    }

    fun isAvailable(): Boolean = availabilityOverrideForTesting ?: detectedAvailable

    /** True when the bundled FFmpeg audio decoder reports runtime support for [mimeType]. */
    fun supportsMime(mimeType: String): Boolean {
        availabilityOverrideForTesting?.let { override ->
            return override && mimeType in codecToMime.values
        }
        if (!detectedAvailable) return false
        return runCatching {
            supportsFormatMethod?.invoke(null, mimeType) as? Boolean == true
        }.getOrDefault(false)
    }

    /** True when the bundled FFmpeg audio decoder can decode Jellyfin codec name [jellyfinCodec]. */
    fun supportsCodec(jellyfinCodec: String): Boolean {
        val key = jellyfinCodec.trim().lowercase()
        availabilityOverrideForTesting?.let { override ->
            return override && key in SOFTWARE_DECODABLE_CODECS
        }
        val mime = codecToMime[key] ?: return false
        return supportsMime(mime)
    }
}
