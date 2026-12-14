package com.seerflix.tv.feature.player

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.player.SubtitleTrackSelector
import kotlinx.coroutines.flow.first

private fun isForcedTextFormat(fmt: androidx.media3.common.Format): Boolean =
    (fmt.selectionFlags and C.SELECTION_FLAG_FORCED) != 0 || fmt.label.orEmpty().contains("forced", ignoreCase = true)

private fun trackLabelMatches(track: TrackOption, fmt: androidx.media3.common.Format): Boolean {
    val label = fmt.label?.takeIf { it.isNotBlank() } ?: return false
    return track.label.contains(label, ignoreCase = true)
}

/** True when ExoPlayer's [mimeType] is the codec Jellyfin calls [jellyfinCodec]. */
@OptIn(UnstableApi::class)
private fun audioCodecMatches(jellyfinCodec: String?, mimeType: String?): Boolean {
    val codec = jellyfinCodec?.trim()?.lowercase() ?: return false
    val mime = mimeType?.lowercase() ?: return false
    return when (codec) {
        "aac" -> mime == MimeTypes.AUDIO_AAC
        "ac3" -> mime == MimeTypes.AUDIO_AC3
        "eac3" -> mime == MimeTypes.AUDIO_E_AC3 || mime == MimeTypes.AUDIO_E_AC3_JOC
        "dts", "dca" -> mime.startsWith("audio/vnd.dts")
        "truehd" -> mime == MimeTypes.AUDIO_TRUEHD
        "flac" -> mime == MimeTypes.AUDIO_FLAC
        "opus" -> mime == MimeTypes.AUDIO_OPUS
        "mp3" -> mime == MimeTypes.AUDIO_MPEG
        "mp2" -> mime == MimeTypes.AUDIO_MPEG_L2
        "vorbis" -> mime == MimeTypes.AUDIO_VORBIS
        else -> codec.startsWith("pcm") && mime == MimeTypes.AUDIO_RAW
    }
}

/**
 * The ExoPlayer audio group for Jellyfin's [wanted] track when the two track lists don't line up
 * (e.g. a stream ExoPlayer doesn't expose): same language, then the closest channel count / codec.
 * Among equally good groups, the one in the same position among that language's tracks.
 */
internal fun matchAudioGroupByFormat(
    wanted: TrackOption,
    containerTracks: List<TrackOption>,
    groups: List<Tracks.Group>
): Tracks.Group? {
    val wantedLang = SubtitleTrackSelector.normalizeLanguage(wanted.language)
    val candidates = groups.filter { group ->
        group.length > 0 && SubtitleTrackSelector.normalizeLanguage(group.getTrackFormat(0).language) == wantedLang
    }
    if (candidates.isEmpty()) return null
    fun score(group: Tracks.Group): Int {
        val fmt = group.getTrackFormat(0)
        var score = 0
        if (wanted.channels != null && fmt.channelCount == wanted.channels) score += 2
        if (audioCodecMatches(wanted.codec, fmt.sampleMimeType)) score += 1
        return score
    }
    val best = candidates.maxOf { score(it) }
    val bestGroups = candidates.filter { score(it) == best }
    if (bestGroups.size == 1) return bestGroups.first()
    val sameLanguageTracks = containerTracks.filter { SubtitleTrackSelector.normalizeLanguage(it.language) == wantedLang }
    val positionInLanguage = sameLanguageTracks.indexOfFirst { it.index == wanted.index }
    return candidates.getOrNull(positionInLanguage)?.takeIf { it in bestGroups } ?: bestGroups.first()
}

/**
 * The Jellyfin subtitle stream an ExoPlayer text format belongs to: same language, then the same
 * forced flag and label, so a forced track isn't mistaken for the full one (or the other way round).
 */
internal fun matchJellyfinSubtitleTrack(fmt: androidx.media3.common.Format, tracks: List<TrackOption>): TrackOption? {
    val forced = isForcedTextFormat(fmt)
    val sameLang = tracks.filter { SubtitleTrackSelector.languagesMatch(it.language, fmt.language) }
    return sameLang.firstOrNull { it.isForced == forced && trackLabelMatches(it, fmt) }
        ?: sameLang.firstOrNull { trackLabelMatches(it, fmt) }
        ?: sameLang.firstOrNull { it.isForced == forced }
        ?: sameLang.firstOrNull()
        ?: tracks.firstOrNull { trackLabelMatches(it, fmt) }
}

/**
 * The text group to select for the Jellyfin subtitle [chosen]. Matching by language alone could
 * pick a forced-only group listed before the full track, so forced flag and label come first.
 */
internal fun findTextGroupForTrack(chosen: TrackOption, textGroups: List<Tracks.Group>): Tracks.Group? {
    val sameLang = textGroups.filter {
        SubtitleTrackSelector.languagesMatch(it.getTrackFormat(0).language, chosen.language)
    }
    val sameForced = sameLang.filter { isForcedTextFormat(it.getTrackFormat(0)) == chosen.isForced }
    return sameForced.firstOrNull { trackLabelMatches(chosen, it.getTrackFormat(0)) }
        ?: sameForced.firstOrNull()
        ?: sameLang.firstOrNull { trackLabelMatches(chosen, it.getTrackFormat(0)) }
        ?: sameLang.firstOrNull()
        ?: textGroups.firstOrNull { trackLabelMatches(chosen, it.getTrackFormat(0)) }
}

internal fun formatServerAudioTrackLabel(track: TrackOption, strings: UiStrings): String {
    val channels = when (track.channels) {
        8 -> "7.1"
        6 -> "5.1"
        2 -> "2.0"
        1 -> "1.0"
        else -> null
    }
    return listOfNotNull(
        track.language?.uppercase()?.takeIf { it != "UND" },
        track.label.takeIf { it.isNotBlank() },
        channels,
        track.codec?.uppercase()
    ).distinct().joinToString(" • ").ifBlank { strings.playerAudioTrackN.format(track.index + 1) }
}

@OptIn(UnstableApi::class)
internal fun formatAudioTrackLabel(
    format: androidx.media3.common.Format,
    index: Int,
    strings: UiStrings
): String {
    val channels = when (format.channelCount) {
        8 -> "7.1"
        6 -> "5.1"
        2 -> "2.0"
        1 -> "1.0"
        else -> null
    }
    val codec = when (format.sampleMimeType) {
        MimeTypes.AUDIO_E_AC3_JOC -> "Atmos"
        MimeTypes.AUDIO_E_AC3 -> "EAC3"
        MimeTypes.AUDIO_AC3 -> "AC3"
        MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_X -> "DTS"
        MimeTypes.AUDIO_AAC -> "AAC"
        MimeTypes.AUDIO_OPUS -> "Opus"
        MimeTypes.AUDIO_FLAC -> "FLAC"
        else -> null
    }
    return listOfNotNull(
        format.language?.uppercase()?.takeIf { it != "UND" },
        format.label?.takeIf { it.isNotBlank() },
        channels,
        codec
    ).distinct().joinToString(" • ").ifBlank { strings.playerAudioTrackN.format(index + 1) }
}
