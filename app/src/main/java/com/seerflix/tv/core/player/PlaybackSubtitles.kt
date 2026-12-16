package com.seerflix.tv.core.player

internal object PlaybackSubtitles {
    private val IN_BAND_TEXT_SUBTITLE_CODECS_MKV = setOf(
        "srt",
        "subrip",
        "ass",
        "ssa",
        "webvtt",
        "vtt"
    )
    private val IN_BAND_TEXT_SUBTITLE_CODECS_MP4 = setOf("mov_text", "tx3g", "webvtt", "wvtt")

    /**
     * True when an embedded text subtitle is demuxed by ExoPlayer from the directly played
     * container itself, so it must NOT also be side-loaded: every side-loaded subtitle is an
     * extra HTTP request on the critical path (the player only becomes prepared once each one
     * has responded, and Jellyfin first extracts embedded subtitles from the whole file) and
     * it duplicated the in-band track in the subtitle menu.
     */
    fun isInBandTextSubtitle(
        container: String?,
        codec: String?,
        isExternal: Boolean,
        isHls: Boolean
    ): Boolean {
        if (isHls || isExternal) return false
        val normalizedCodec = codec?.trim()?.lowercase().orEmpty()
        val containers = container.orEmpty().lowercase().split(',').map { it.trim() }.toSet()
        return when {
            containers.any { it == "mkv" || it == "matroska" || it == "webm" } ->
                normalizedCodec in IN_BAND_TEXT_SUBTITLE_CODECS_MKV
            containers.any { it == "mp4" || it == "m4v" || it == "mov" } ->
                normalizedCodec in IN_BAND_TEXT_SUBTITLE_CODECS_MP4
            else -> false
        }
    }

    fun normalizeSubtitleFormat(codec: String?): String = when (codec?.lowercase()) {
        "subrip", "srt" -> "srt"
        "ass" -> "ass"
        "ssa" -> "ssa"
        "vtt", "webvtt" -> "vtt"
        else -> "srt"
    }

    private val IMAGE_SUBTITLE_CODECS = setOf(
        "pgs", "pgssub", "hdmv_pgs_subtitle", "dvdsub", "dvd_subtitle", "vobsub",
        "dvbsub", "dvb_subtitle", "xsub"
    )

    fun isImageBasedSubtitle(codec: String?): Boolean {
        val normalized = codec?.trim()?.lowercase() ?: return false
        return normalized in IMAGE_SUBTITLE_CODECS
    }
}
