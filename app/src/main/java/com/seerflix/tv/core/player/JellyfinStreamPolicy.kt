package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.PlayMethod
import com.seerflix.tv.core.model.TrickplayInfo
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinMediaSourceDto

/** Pure stream URL construction and playback metadata classification, independent of I/O. */
internal object JellyfinStreamPolicy {
    fun resolveRelativeJellyfinUrl(base: String, rawPath: String, token: String): String {
        val cleanBase = base.trim().trimEnd('/')
        val fullUrl = if (rawPath.startsWith("http://", ignoreCase = true) ||
            rawPath.startsWith("https://", ignoreCase = true)
        ) {
            rawPath
        } else {
            "$cleanBase/${rawPath.trimStart('/')}"
        }
        return if (token.isNotBlank() && !fullUrl.contains("api_key=", ignoreCase = true)) {
            val sep = if ('?' in fullUrl) "&" else "?"
            "${fullUrl}${sep}api_key=$token"
        } else {
            fullUrl
        }
    }

    private fun appendQueryParamIfMissing(url: String, name: String, value: String): String {
        if (value.isBlank() || url.contains("$name=", ignoreCase = true)) return url
        val sep = if ('?' in url) "&" else "?"
        return "$url$sep$name=$value"
    }

    /** Replaces an existing query parameter value (case-insensitive) or appends it when missing. */
    private fun upsertQueryParam(url: String, name: String, value: String): String {
        if (value.isBlank()) return url
        val regex = Regex("([?&])${Regex.escape(name)}=[^&]*", RegexOption.IGNORE_CASE)
        return if (regex.containsMatchIn(url)) {
            regex.replaceFirst(url, "$1$name=$value")
        } else {
            val sep = if ('?' in url) "&" else "?"
            "$url$sep$name=$value"
        }
    }

    fun buildStreamUrl(
        base: String,
        token: String,
        itemId: String,
        source: JellyfinMediaSourceDto,
        playSessionId: String,
        maxBitrateBps: Long?,
        stereoDownmix: Boolean = false,
        burnInSubtitleIndex: Int? = null,
        audioStreamIndex: Int? = null,
        forceHls: Boolean = false,
        hlsCodecs: HlsCodecs = HlsCodecs.DEFAULT,
        /** Live TV channel: the session (and its live stream) must be identifiable from the URL. */
        isLiveTv: Boolean = false,
        /** Stable client DeviceId required by Jellyfin's HLS master playlist endpoint when no auth header is sent. */
        deviceId: String = ""
    ): Pair<String, Boolean> {
        val cleanBase = base.trim().trimEnd('/')
        val codecParams = hlsCodecs.queryParams
        val liveStreamId = source.liveStreamId?.takeIf { it.isNotBlank() }
        val liveStreamParam = liveStreamId?.let { "&LiveStreamId=$it" }.orEmpty()
        val deviceIdParam = deviceId.takeIf { it.isNotBlank() }?.let { "&DeviceId=$it" }.orEmpty()
        val resolvedAudioIdx = audioStreamIndex ?: source.defaultAudioStreamIndex
        val audioIdxParam = resolvedAudioIdx?.let { "&AudioStreamIndex=$it" }.orEmpty()
        val audioParam = if (stereoDownmix) "&MaxAudioChannels=2&TranscodingMaxAudioChannels=2" else ""
        val bitrateParam = maxBitrateBps?.let { "&MaxStreamingBitrate=$it" }.orEmpty()
        val hasTranscodingUrl = !source.transcodingUrl.isNullOrBlank()

        fun resolveServerTranscodingUrl(): String {
            var url = resolveRelativeJellyfinUrl(cleanBase, source.transcodingUrl!!, token)
            url = appendQueryParamIfMissing(url, "DeviceId", deviceId)
            if (audioStreamIndex != null) {
                url = upsertQueryParam(url, "AudioStreamIndex", audioStreamIndex.toString())
            }
            if (liveStreamId != null) {
                url = appendQueryParamIfMissing(url, "LiveStreamId", liveStreamId)
            }
            if (burnInSubtitleIndex != null) {
                url = upsertQueryParam(url, "SubtitleStreamIndex", burnInSubtitleIndex.toString())
                url = upsertQueryParam(url, "SubtitleMethod", "Encode")
            }
            if (maxBitrateBps != null) {
                url = upsertQueryParam(url, "MaxStreamingBitrate", maxBitrateBps.toString())
            }
            if (stereoDownmix) {
                url = upsertQueryParam(url, "MaxAudioChannels", "2")
                url = upsertQueryParam(url, "TranscodingMaxAudioChannels", "2")
            }
            return url
        }

        fun buildFallbackHlsUrl(includeBitrateDefault: Boolean, includeCodecs: Boolean): String {
            val brParam = if (includeBitrateDefault) {
                "&MaxStreamingBitrate=${maxBitrateBps ?: 120_000_000L}"
            } else {
                bitrateParam
            }
            val subParam = burnInSubtitleIndex?.let { "&SubtitleStreamIndex=$it&SubtitleMethod=Encode" }.orEmpty()
            val codecs = if (includeCodecs) codecParams else ""
            return "$cleanBase/Videos/$itemId/master.m3u8?MediaSourceId=${source.id}&PlaySessionId=$playSessionId" +
                "$deviceIdParam&SegmentContainer=ts&BreakOnNonKeyFrames=true&MinSegments=2" +
                "$audioIdxParam$subParam$brParam$audioParam$liveStreamParam$codecs&api_key=$token"
        }

        fun buildStaticDirectPlayUrl(): String {
            // A direct-streamed channel names its play session (and live stream), so the
            // server can tie the connection to the session that is later reported stopped.
            val sessionParams = if (isLiveTv || liveStreamParam.isNotEmpty()) {
                "&PlaySessionId=$playSessionId$liveStreamParam"
            } else {
                ""
            }
            return "$cleanBase/Videos/$itemId/stream?Static=true" +
                "&MediaSourceId=${source.id}$sessionParams&api_key=$token"
        }

        // Always prefer Jellyfin's server-generated TranscodingUrl whenever HLS/transcoding is
        // requested: PlaybackInfo already received our DeviceProfile, MaxAudioChannels,
        // bitrate cap, and subtitle burn-in settings, and the server URL carries all required
        // HLS parameters (DeviceId, SegmentContainer, VideoBitrate, AudioBitrate, codec flags)
        // so Jellyfin DirectStreams 4K HDR video (-c:v copy) + transcodes only audio cleanly.
        if (burnInSubtitleIndex != null) {
            return if (hasTranscodingUrl) {
                resolveServerTranscodingUrl() to true
            } else {
                buildFallbackHlsUrl(includeBitrateDefault = false, includeCodecs = true) to true
            }
        }
        if (maxBitrateBps != null || forceHls) {
            return if (hasTranscodingUrl) {
                resolveServerTranscodingUrl() to true
            } else {
                buildFallbackHlsUrl(includeBitrateDefault = true, includeCodecs = true) to true
            }
        }
        if (stereoDownmix) {
            if (hasTranscodingUrl) return resolveServerTranscodingUrl() to true
            // Native stereo track approved for DirectPlay by PlaybackInfo needs no transcode.
            val audioStreams = source.mediaStreams.filter { it.type.equals("Audio", ignoreCase = true) }
            val activeAudio = resolvedAudioIdx?.let { idx -> audioStreams.firstOrNull { it.index == idx } }
                ?: audioStreams.firstOrNull { it.isDefault }
                ?: audioStreams.firstOrNull()
            val alreadyStereo = source.supportsDirectPlay && (activeAudio?.channels in 1..2)
            return if (alreadyStereo) {
                buildStaticDirectPlayUrl() to false
            } else {
                buildFallbackHlsUrl(includeBitrateDefault = true, includeCodecs = true) to true
            }
        }
        // DirectStream-only sources need the server's remux/transcode URL: serving the raw file
        // (Static=true) for a container/codec the device profile rejected fails in ExoPlayer.
        return if (source.supportsDirectPlay) {
            buildStaticDirectPlayUrl() to false
        } else if (hasTranscodingUrl) {
            resolveServerTranscodingUrl() to true
        } else {
            buildFallbackHlsUrl(includeBitrateDefault = false, includeCodecs = true) to true
        }
    }

    /**
     * Determines the actual Jellyfin [PlayMethod] (`DirectPlay`, `DirectStream`, `Transcode`)
     * and human-readable transcode reasons from the media source and stream URL.
     */
    fun resolvePlayMethodAndReasons(
        isHls: Boolean,
        source: JellyfinMediaSourceDto,
        streamUrl: String,
        maxBitrateBps: Long? = null,
        stereoDownmix: Boolean = false,
        burnInSubtitleIndex: Int? = null
    ): Pair<PlayMethod, List<String>> {
        if (!isHls) return PlayMethod.DIRECT_PLAY to emptyList()
        val reasons = mutableListOf<String>()
        val query = streamUrl.substringAfter('?', "")
        if (query.isNotBlank()) {
            query.split('&').forEach { part ->
                val (k, v) = part.split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                if (k.equals("TranscodeReasons", ignoreCase = true) && v.isNotBlank()) {
                    v.split(',', ';')
                        .map { it.replace("%2C", ",", ignoreCase = true).trim() }
                        .flatMap { it.split(',') }
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { reasons += it }
                }
            }
        }
        if (burnInSubtitleIndex != null && reasons.none { it.contains("Subtitle", ignoreCase = true) }) {
            reasons += "SubtitleCodecNotSupported"
        }
        if (maxBitrateBps != null && reasons.none { it.contains("Bitrate", ignoreCase = true) }) {
            reasons += "ContainerBitrateExceedsLimit"
        }
        if (stereoDownmix && reasons.none { it.contains("Audio", ignoreCase = true) }) {
            reasons += "AudioChannelsNotSupported"
        }
        val distinctReasons = reasons.distinct()
        val isRemuxOnly = burnInSubtitleIndex == null &&
            maxBitrateBps == null &&
            !stereoDownmix &&
            source.supportsDirectStream &&
            !streamUrl.contains("VideoBitrate=", ignoreCase = true) &&
            (distinctReasons.isEmpty() || distinctReasons.all { it.contains("Container", ignoreCase = true) })
        val method = if (isRemuxOnly) PlayMethod.DIRECT_STREAM else PlayMethod.TRANSCODE
        return method to distinctReasons
    }

    fun extractTrickplayInfo(
        item: JellyfinItemDto,
        mediaSourceId: String,
        base: String,
        token: String
    ): TrickplayInfo? {
        if (item.trickplay.isEmpty() || base.isBlank()) return null
        val byWidth = item.trickplay[mediaSourceId] ?: item.trickplay.values.firstOrNull() ?: return null
        val chosen = byWidth["320"] ?: byWidth.values.minByOrNull { kotlin.math.abs(it.width - 320) } ?: return null
        if (chosen.thumbnailCount <= 0 || chosen.width <= 0 || chosen.height <= 0) return null
        val template = "$base/Videos/${item.id}/Trickplay/${chosen.width}/{tileIndex}.jpg" +
            "?mediaSourceId=$mediaSourceId&api_key=$token"
        return TrickplayInfo(
            width = chosen.width,
            height = chosen.height,
            tileWidth = chosen.tileWidth.coerceAtLeast(1),
            tileHeight = chosen.tileHeight.coerceAtLeast(1),
            thumbnailCount = chosen.thumbnailCount,
            intervalMs = chosen.interval.coerceAtLeast(1000),
            baseUrlTemplate = template
        )
    }
}
