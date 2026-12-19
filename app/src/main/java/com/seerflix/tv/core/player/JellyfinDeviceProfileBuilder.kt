package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.network.JellyfinCodecProfileDto
import com.seerflix.tv.core.network.JellyfinDeviceProfileDto
import com.seerflix.tv.core.network.JellyfinDirectPlayProfileDto
import com.seerflix.tv.core.network.JellyfinPlaybackInfoResponse
import com.seerflix.tv.core.network.JellyfinProfileConditionDto
import com.seerflix.tv.core.network.JellyfinSubtitleProfileDto
import com.seerflix.tv.core.network.JellyfinTranscodingProfileDto
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class AudioProfileOptions(
    val passthroughEnabled: Boolean = true,
    val stereoDownmixEnabled: Boolean = false,
    val softwareDecodingEnabled: Boolean = false,
    val forceServerTranscode: Boolean = false
)

internal data class DeviceProfileRequest(
    val maxBitrateBps: Long? = null,
    val audio: AudioProfileOptions = AudioProfileOptions(),
    val assSubtitleMode: AssSubtitleMode = AssSubtitleMode.STYLED,
    val burnInSubtitleIndex: Int? = null,
    val capabilities: DeviceMediaCapabilities = DeviceMediaCapabilities.PERMISSIVE
)

private const val DEFAULT_MAX_BITRATE_BPS = 120_000_000L
private const val STEREO_CHANNELS = 2
private const val SURROUND_FALLBACK_CHANNELS = 6
private const val MAX_DIRECT_PCM_CHANNELS = 8
private const val HEVC_8_BIT_DEPTH = 8
private const val BIT_DEPTH_8 = "8"
private const val CONDITION_EQUALS_ANY = "EqualsAny"
private const val CONDITION_LESS_THAN_EQUAL = "LessThanEqual"
private const val PROP_AUDIO_CHANNELS = "AudioChannels"
private val BASE_AUDIO_CODECS = listOf("aac", "mp3", "opus", "flac", "vorbis")
private const val VIDEO_CONTAINERS = "mp4,m4v,mkv,webm,mov,ts"
private val TEXT_SUBTITLE_FORMATS = listOf("srt", "vtt", "subrip")
private val BITMAP_SUBTITLE_FORMATS = listOf("pgssub", "pgs", "dvdsub", "vobsub", "dvbsub")

internal object JellyfinDeviceProfileBuilder {

    fun transcodeAudioCodecs(stereoDownmixEnabled: Boolean, surroundAudio: List<String>): String =
        if (stereoDownmixEnabled) {
            "aac,mp3"
        } else {
            (listOf("aac") + surroundAudio.filter { it == "ac3" || it == "eac3" } + "mp3").joinToString(",")
        }

    fun hlsTranscodeCodecs(
        caps: DeviceMediaCapabilities,
        audio: AudioProfileOptions
    ): HlsCodecs {
        val surround = buildList {
            if (audioCodecAllowed("ac3", caps, audio)) add("ac3")
            if (audioCodecAllowed("eac3", caps, audio)) add("eac3")
        }
        val forceStereo = audio.stereoDownmixEnabled || audio.forceServerTranscode
        return HlsCodecs(
            video = if (caps.hevc) "h264,hevc" else "h264",
            audio = transcodeAudioCodecs(forceStereo, surround),
            hevcMaxBitDepth = if (caps.hevc && !caps.hevcMain10) HEVC_8_BIT_DEPTH else null
        )
    }

    fun buildDeviceProfile(request: DeviceProfileRequest): JellyfinDeviceProfileDto {
        val caps = request.capabilities
        val audio = request.audio
        val surroundAudio = surroundAudioCodecs(caps, audio)
        val forceStereo = audio.stereoDownmixEnabled || audio.forceServerTranscode
        val directAudioCodecs = if (forceStereo) {
            BASE_AUDIO_CODECS.joinToString(",")
        } else {
            (BASE_AUDIO_CODECS + surroundAudio).joinToString(",")
        }
        val transcodeAudio = transcodeAudioCodecs(forceStereo, surroundAudio)
        val maxAudioChannels = resolveMaxAudioChannels(caps, audio)
        val directVideo = listOfNotNull(
            "h264",
            "hevc".takeIf { caps.hevc },
            "vp9".takeIf { caps.vp9 },
            "av1".takeIf { caps.av1 }
        ).joinToString(",")
        val transcodeVideo = if (caps.hevc) "h264,hevc" else "h264"
        val fmp4Video = listOfNotNull(
            "hevc".takeIf { caps.hevc },
            "av1".takeIf { caps.av1 },
            "h264"
        ).joinToString(",")
        val assMethod = if (request.assSubtitleMode == AssSubtitleMode.BURN_IN && request.burnInSubtitleIndex != null) {
            "Encode"
        } else {
            "External"
        }
        val bitmapSubMethod = if (request.burnInSubtitleIndex != null) "Encode" else "Embed"
        val subtitles = listOf(
            JellyfinSubtitleProfileDto("ass", assMethod),
            JellyfinSubtitleProfileDto("ssa", assMethod)
        ) + TEXT_SUBTITLE_FORMATS.map { JellyfinSubtitleProfileDto(it, "External") } +
            BITMAP_SUBTITLE_FORMATS.map { JellyfinSubtitleProfileDto(it, bitmapSubMethod) }

        return JellyfinDeviceProfileDto(
            maxStreamingBitrate = request.maxBitrateBps ?: DEFAULT_MAX_BITRATE_BPS,
            directPlayProfiles = listOf(
                JellyfinDirectPlayProfileDto("Video", VIDEO_CONTAINERS, directVideo, directAudioCodecs)
            ),
            transcodingProfiles = listOf(
                JellyfinTranscodingProfileDto(
                    container = "ts",
                    type = "Video",
                    videoCodec = transcodeVideo,
                    audioCodec = transcodeAudio,
                    protocol = "hls",
                    maxAudioChannels = maxAudioChannels?.toString()
                ),
                JellyfinTranscodingProfileDto(
                    container = "mp4",
                    type = "Video",
                    videoCodec = fmp4Video,
                    audioCodec = transcodeAudio,
                    protocol = "hls",
                    maxAudioChannels = maxAudioChannels?.toString()
                )
            ),
            subtitleProfiles = subtitles,
            codecProfiles = buildCodecProfiles(caps, maxAudioChannels)
        )
    }

    private fun audioCodecAllowed(
        codec: String,
        caps: DeviceMediaCapabilities,
        audio: AudioProfileOptions
    ): Boolean {
        if (audio.forceServerTranscode) return false
        val passthrough = when (codec) {
            "ac3" -> caps.passthroughAc3
            "eac3" -> caps.passthroughEac3
            "dts" -> caps.passthroughDts
            "truehd" -> caps.passthroughTrueHd
            else -> false
        }
        val decoder = when (codec) {
            "ac3" -> caps.ac3Decoder
            "eac3" -> caps.eac3Decoder
            "dts" -> caps.dtsDecoder
            "truehd" -> caps.trueHdDecoder
            else -> false
        }
        val swOk = audio.softwareDecodingEnabled && if (FfmpegAudioSupport.isAvailable()) {
            FfmpegAudioSupport.supportsCodec(codec)
        } else {
            caps.softwareAudioDecoderAvailable && codec in FfmpegAudioSupport.SOFTWARE_DECODABLE_CODECS
        }
        return (audio.passthroughEnabled && passthrough) || decoder || swOk
    }

    private fun surroundAudioCodecs(
        caps: DeviceMediaCapabilities,
        audio: AudioProfileOptions
    ): List<String> = buildList {
        if (audioCodecAllowed("ac3", caps, audio)) add("ac3")
        if (audioCodecAllowed("eac3", caps, audio)) add("eac3")
        if (audioCodecAllowed("dts", caps, audio)) {
            add("dts")
            add("dca")
        }
        if (audioCodecAllowed("truehd", caps, audio)) add("truehd")
    }

    private fun resolveMaxAudioChannels(
        caps: DeviceMediaCapabilities,
        audio: AudioProfileOptions
    ): Int? {
        val swAnyActive = audio.softwareDecodingEnabled && !audio.forceServerTranscode &&
            (caps.softwareAudioDecoderAvailable || FfmpegAudioSupport.isAvailable())
        return when {
            audio.stereoDownmixEnabled -> STEREO_CHANNELS
            audio.forceServerTranscode -> caps.maxPcmChannels.coerceIn(STEREO_CHANNELS, SURROUND_FALLBACK_CHANNELS)
            !swAnyActive && !audio.passthroughEnabled && caps.maxPcmChannels < MAX_DIRECT_PCM_CHANNELS ->
                caps.maxPcmChannels.coerceAtLeast(STEREO_CHANNELS)
            else -> null
        }
    }

    private fun buildCodecProfiles(
        caps: DeviceMediaCapabilities,
        maxAudioChannels: Int?
    ): List<JellyfinCodecProfileDto> {
        val ranges = DeviceMediaCapabilities.allowedVideoRanges(caps)
        val sdrOnly = listOf("SDR")
        val sdrAndDoviSdr = listOf("SDR", "DOVIWithSDR")
        val videoSpecs = listOfNotNull(
            Triple("h264", sdrOnly, caps.h264High10),
            Triple("hevc", if (caps.hevcMain10) ranges else sdrAndDoviSdr, caps.hevcMain10).takeIf { caps.hevc },
            Triple(
                "vp9",
                if (caps.vp9Profile2) ranges.filterNot { it.startsWith("DOVI") } else sdrOnly,
                caps.vp9Profile2
            ).takeIf { caps.vp9 },
            Triple("av1", if (caps.av1Main10) ranges else sdrAndDoviSdr, caps.av1Main10).takeIf { caps.av1 }
        )
        val profiles = videoSpecs.map { (codec, allowed, tenBit) -> videoProfile(codec, allowed, tenBit, caps) }
        val audioProfile = maxAudioChannels?.let { maxCh ->
            JellyfinCodecProfileDto(
                type = "Audio",
                codec = null,
                conditions = listOf(
                    JellyfinProfileConditionDto(CONDITION_LESS_THAN_EQUAL, PROP_AUDIO_CHANNELS, maxCh.toString())
                )
            )
        }
        return profiles + listOfNotNull(audioProfile)
    }

    private fun videoProfile(
        codec: String,
        allowedRanges: List<String>,
        tenBit: Boolean,
        caps: DeviceMediaCapabilities
    ): JellyfinCodecProfileDto {
        val sizeConditions = caps.maxResolution[codec]?.let { (w, h) ->
            listOf(
                JellyfinProfileConditionDto(CONDITION_LESS_THAN_EQUAL, "Width", w.toString()),
                JellyfinProfileConditionDto(CONDITION_LESS_THAN_EQUAL, "Height", h.toString())
            )
        }.orEmpty()
        val bitDepth = if (tenBit) {
            emptyList()
        } else {
            listOf(JellyfinProfileConditionDto(CONDITION_LESS_THAN_EQUAL, "VideoBitDepth", BIT_DEPTH_8))
        }
        val range = JellyfinProfileConditionDto(CONDITION_EQUALS_ANY, "VideoRangeType", allowedRanges.joinToString("|"))
        return JellyfinCodecProfileDto(
            type = "Video",
            codec = codec,
            conditions = listOf(range) + bitDepth + sizeConditions
        )
    }

    fun pickDirectLiveSource(
        playback: JellyfinPlaybackInfoResponse,
        sourceId: String?
    ): JellyfinPlaybackManager.Companion.DirectLiveSource? {
        val ordered = if (sourceId != null) {
            playback.mediaSources.sortedByDescending { it.id == sourceId }
        } else {
            playback.mediaSources
        }
        return ordered.firstNotNullOfOrNull { src ->
            val raw = src.path?.trim().orEmpty()
            val url = raw.toHttpUrlOrNull()
            val protocolOk = src.protocol == null || src.protocol.equals("Http", ignoreCase = true)
            val lowerPath = url?.encodedPath?.lowercase().orEmpty()
            val serverHosted = lowerPath.contains("/livetv/livestreamfiles/") || lowerPath.contains("/videos/")
            if (url == null || !protocolOk || serverHosted) {
                null
            } else {
                val isHls = lowerPath.endsWith(".m3u8") || lowerPath.endsWith(".m3u") ||
                    src.container.equals("hls", ignoreCase = true)
                JellyfinPlaybackManager.Companion.DirectLiveSource(
                    url = raw,
                    isHls = isHls,
                    headers = src.requiredHttpHeaders.filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
                )
            }
        }
    }

    fun directPlaysUnsupportedAudio(
        playback: JellyfinPlaybackInfoResponse,
        mediaSourceId: String?,
        profile: JellyfinDeviceProfileDto,
        audioStreamIndex: Int? = null
    ): Boolean {
        val source = playback.mediaSources.firstOrNull { it.id == mediaSourceId }
            ?: playback.mediaSources.firstOrNull()
        val allowed = profile.directPlayProfiles
            .flatMap { it.audioCodec.split(',') }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
        val audio = source?.takeIf { it.supportsDirectPlay }?.mediaStreams
            ?.filter { it.type.equals("Audio", ignoreCase = true) }
            .orEmpty()
        val chosen = audioStreamIndex?.let { idx -> audio.firstOrNull { it.index == idx } }
            ?: audio.firstOrNull { it.isDefault }
            ?: audio.firstOrNull()
        val codec = chosen?.codec?.trim()?.lowercase()
        val result = when {
            allowed.isEmpty() || codec == null -> false
            codec !in allowed -> true
            else -> {
                val channels = chosen.channels
                val maxChannels = profile.codecProfiles
                    .filter { it.type.equals("Audio", ignoreCase = true) }
                    .filter {
                        it.codec.isNullOrBlank() ||
                            it.codec.split(',').any { c -> c.trim().equals(codec, ignoreCase = true) }
                    }
                    .flatMap { it.conditions }
                    .filter {
                        it.property.equals(PROP_AUDIO_CHANNELS, ignoreCase = true) &&
                            it.condition.equals(CONDITION_LESS_THAN_EQUAL, ignoreCase = true)
                    }
                    .mapNotNull { it.value.toIntOrNull() }
                    .minOrNull()
                channels != null && maxChannels != null && channels > maxChannels
            }
        }
        return result
    }
}
