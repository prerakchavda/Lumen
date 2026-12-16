package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.player.SubtitleTrackSelector

private const val CODEC_WEIGHT = 4
private const val LABEL_WEIGHT = 3

/**
 * The track of another version (file) of the same title that is the same as [wanted]: same
 * language and forced flag, then the closest codec / title / channels. Null when there is none
 * (the choice is then dropped instead of pointing at an unrelated stream).
 */
internal fun matchVersionTrack(wanted: TrackOption, candidates: List<TrackOption>): TrackOption? {
    val wantedLang = SubtitleTrackSelector.normalizeLanguage(wanted.language)
    return candidates
        .filter {
            SubtitleTrackSelector.normalizeLanguage(it.language) == wantedLang && it.isForced == wanted.isForced
        }
        .maxByOrNull { c ->
            var score = 0
            if (c.codec != null && c.codec.equals(wanted.codec, ignoreCase = true)) score += CODEC_WEIGHT
            if (c.label.equals(wanted.label, ignoreCase = true)) score += LABEL_WEIGHT
            if (c.channels != null && c.channels == wanted.channels) score += 2
            if (c.isHearingImpaired == wanted.isHearingImpaired) score += 2
            if (c.isExternal == wanted.isExternal) score += 1
            score
        }
}
