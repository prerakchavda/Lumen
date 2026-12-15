package com.seerflix.tv.feature.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.PlaybackSessionData

internal const val STATS_REFRESH_MS = 1_000L

/** Prefer the active tracks over server metadata when adaptive playback changes quality. */
@OptIn(UnstableApi::class)
internal fun ExoPlayer.sampleStreamStats(
    session: PlaybackSessionData,
    strings: UiStrings,
    detectedFrameRate: Float,
    videoDecoder: String?,
    audioDecoder: String?
): LiveStreamStats {
    val video = videoFormat
    val audio = audioFormat
    val resolution = video?.takeIf { it.width > 0 && it.height > 0 }?.let { "${it.width}x${it.height}" }
    val fps = video?.frameRate?.takeIf { it > 1f } ?: detectedFrameRate.takeIf { it > 1f }
    return LiveStreamStats(
        playMethod = session.playMethod,
        transcodeReasons = session.transcodeReasons,
        videoCodec = video?.sampleMimeType?.substringAfter('/')?.uppercase() ?: session.videoCodec,
        videoResolution = resolution ?: session.resolutionLabel,
        videoFps = fps ?: session.videoFps,
        videoBitrateBps = video?.bitrate?.takeIf { it > 0 }?.toLong() ?: session.videoBitrate,
        hdrFormat = session.hdrFormat,
        audioCodec = audio?.let { formatAudioTrackLabel(it, 0, strings) } ?: session.audioCodec,
        audioBitrateBps = audio?.bitrate?.takeIf { it > 0 }?.toLong() ?: session.audioBitrate,
        videoDecoderName = videoDecoder,
        audioDecoderName = audioDecoder,
        bufferedDurationMs = (bufferedPosition - currentPosition).coerceAtLeast(0L),
        droppedFrames = videoDecoderCounters?.droppedBufferCount ?: 0
    )
}
