package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.SeriesTrackChoice
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.model.TICKS_PER_SECOND
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.SubtitleTrackSelector

/** "Carry the current choice over" markers for a reload of the item that is already playing. */
internal object PlayerLoadDefaults {
    /** Keep the current version (same item only). Compared by identity. */
    val KEEP_SOURCE: String = String(charArrayOf('\u0000'))
    const val KEEP_BURN_IN = Int.MIN_VALUE
    const val KEEP_AUDIO_INDEX = Int.MIN_VALUE

    /** Carry the current subtitle selection over (same item) / initial pick. */
    const val KEEP_SUBTITLE = Int.MIN_VALUE
}

/** A player control asking for the current item again at [positionMs] with different subtitles. */
internal data class PlayerSubtitleReload(
    val itemId: String,
    val positionMs: Long,
    val burnInSubtitle: Int? = PlayerLoadDefaults.KEEP_BURN_IN,
    val subtitleSelection: Int? = PlayerLoadDefaults.KEEP_SUBTITLE
)

internal fun isAssCodec(codec: String?): Boolean =
    codec.equals("ass", ignoreCase = true) || codec.equals("ssa", ignoreCase = true)

/** The audio track of [session] in [lang] (its default one first), or null when there is none. */
internal fun seriesAudioTrackIndex(session: PlaybackSessionData, lang: String): Int? {
    val active = session.audioTracks.firstOrNull { it.index == session.activeAudioStreamIndex }
    if (active != null && SubtitleTrackSelector.languagesMatch(active.language, lang)) return active.index
    val matches = session.audioTracks.filter { SubtitleTrackSelector.languagesMatch(it.language, lang) }
    return (matches.firstOrNull { it.isDefault } ?: matches.firstOrNull())?.index
}

/**
 * The subtitle to select on [session] for a remembered series language: off, a full (not
 * forced) track in [lang] when there is one, else null so the profile's defaults decide.
 */
internal fun seriesSubtitleSelection(session: PlaybackSessionData, lang: String): Int? {
    if (lang == SeriesTrackChoice.SUBTITLES_OFF) return PlayerTrackSelection.SUBTITLE_OFF
    return session.subtitleTracks
        .filter { SubtitleTrackSelector.languagesMatch(it.language, lang) }
        // Picture-based subtitles on a converted stream need burning in: not picked by memory.
        .filter { !session.isHls || !JellyfinPlaybackManager.isImageBasedSubtitle(it.codec) }
        .sortedWith(compareBy({ it.isForced }, { !it.isDefault }))
        .firstOrNull()?.index
}

/**
 * The series language / speed pick to store for [session], or null when there is nothing to
 * remember ([subtitleLang] may be [SeriesTrackChoice.SUBTITLES_OFF]).
 */
internal fun seriesTrackPick(
    session: PlaybackSessionData?,
    audioLang: String?,
    subtitleLang: String?,
    speed: Float?
): SeriesTrackChoice? {
    val seriesId = session?.seriesId?.takeIf { it.isNotBlank() }
    val isEpisode = session != null && !session.isTrailer && !session.isLiveTv && !session.isCinemaIntro
    val audio = SubtitleTrackSelector.normalizeLanguage(audioLang)
    val subtitle = if (subtitleLang == SeriesTrackChoice.SUBTITLES_OFF) {
        SeriesTrackChoice.SUBTITLES_OFF
    } else {
        SubtitleTrackSelector.normalizeLanguage(subtitleLang)
    }
    val hasPick = audio != null || subtitle != null || speed != null
    return if (seriesId != null && isEpisode && hasPick) {
        SeriesTrackChoice(seriesId = seriesId, audioLang = audio, subtitleLang = subtitle, speed = speed)
    } else {
        null
    }
}

/**
 * Where [prepared] starts: at [resumeOverrideMs] when one was asked for, a few seconds before the
 * saved position when a different title resumes, and always from the top for a cinema intro.
 */
internal fun sessionWithStartPosition(
    prepared: PlaybackSessionData,
    resumeOverrideMs: Long?,
    isSameItem: Boolean,
    rewindSeconds: Int,
    isCinemaIntroClip: Boolean
): PlaybackSessionData {
    val rewindTicks = rewindSeconds * TICKS_PER_SECOND
    val isFeature = !prepared.isLiveTv && !prepared.isTrailer
    // Not back to 0: that would count as starting over (cinema intros, etc.).
    val rewinds = !isSameItem && rewindSeconds > 0 && isFeature && prepared.resumeTicks > rewindTicks
    val positioned = when {
        resumeOverrideMs != null -> prepared.copy(resumeTicks = resumeOverrideMs * TICKS_PER_MS)
        // Resuming from the saved position: start a few seconds earlier to pick the thread back up.
        rewinds -> prepared.copy(resumeTicks = prepared.resumeTicks - rewindTicks)
        else -> prepared
    }
    return if (isCinemaIntroClip) positioned.copy(isCinemaIntro = true, resumeTicks = 0L) else positioned
}

/** What [switchVersionTracks] found playing on the version being left. */
internal data class VersionSwitchTracks(val match: VersionTrackMatch, val subtitlesOff: Boolean)

/**
 * The audio and subtitle playing on [session], to be found again on another version of the title.
 * Stream indexes belong to one file, so the tracks themselves are carried, never their indexes.
 */
internal fun switchVersionTracks(
    state: PlayerUiState,
    session: PlaybackSessionData,
    subtitlePickApplied: Boolean
): VersionSwitchTracks {
    val pickedSubtitleIndex = if (subtitlePickApplied) {
        state.selectedSubtitleStreamIndex
    } else {
        state.preselectedSubtitleStreamIndex?.takeIf { it >= 0 }
    }
    val currentSubtitleIndex = state.burnInSubtitleIndex ?: state.activeAssSubtitleIndex ?: pickedSubtitleIndex
    val pickedOff = subtitlePickApplied || state.preselectedSubtitleStreamIndex == PlayerTrackSelection.SUBTITLE_OFF
    // Audio only when it was picked (otherwise the new version's own default plays).
    val pickedAudioIndex = state.requestedAudioStreamIndex
        ?: state.selectedAudioStreamIndex?.takeIf { it != session.activeAudioStreamIndex }
    val match = VersionTrackMatch(
        audio = pickedAudioIndex?.let { idx -> session.audioTracks.firstOrNull { it.index == idx } },
        subtitle = currentSubtitleIndex?.let { idx -> session.subtitleTracks.firstOrNull { it.index == idx } },
        burnIn = state.burnInSubtitleIndex != null
    )
    return VersionSwitchTracks(match, subtitlesOff = currentSubtitleIndex == null && pickedOff)
}

/**
 * The subtitle track the styled (ASS/SSA) overlay should show when [session] starts: the explicit
 * [subtitleChoice] if there is one, otherwise what the profile's subtitle rules pick.
 */
internal fun startingSubtitleTrack(
    session: PlaybackSessionData,
    profile: UserProfile,
    state: PlayerUiState,
    subtitleChoice: Int?,
    audioIndex: Int?
): TrackOption? {
    val subtitlesDisabled = profile.subtitleSelectionMode == SubtitleSelectionMode.NONE ||
        state.preferredSubtitleLang == "off"
    return when {
        subtitleChoice == PlayerTrackSelection.SUBTITLE_OFF -> null
        subtitleChoice != null -> session.subtitleTracks.firstOrNull { it.index == subtitleChoice }
        subtitlesDisabled -> null
        else -> {
            val activeAudio = session.audioTracks.firstOrNull {
                it.index == (audioIndex ?: session.activeAudioStreamIndex)
            } ?: session.audioTracks.firstOrNull { it.isDefault } ?: session.audioTracks.firstOrNull()
            SubtitleTrackSelector.selectSubtitleTrack(
                mode = profile.subtitleSelectionMode,
                preferredSubtitleLang = state.preferredSubtitleLang,
                preferredAudioLang = state.preferredAudioLang,
                activeAudioLang = activeAudio?.language,
                subtitleTracks = session.subtitleTracks
            )
        }
    }
}

/** The transcode quality to retry with after Direct Play failed on [session]. */
internal fun errorFallbackQuality(session: PlaybackSessionData): QualityPreset =
    if (session.resolutionLabel?.contains("4K", ignoreCase = true) == true) {
        QualityPreset.UHD_4K
    } else {
        QualityPreset.HD_1080P
    }

/** Clears what belonged to the previous title when a load starts; a same-item reload keeps it. */
internal fun PlayerUiState.startingLoad(
    isSameItem: Boolean,
    keepAssOverlay: Boolean,
    isCinemaIntroClip: Boolean
): PlayerUiState {
    val title = if (isSameItem) this else withoutTitleState()
    val overlay = if (keepAssOverlay) title else title.copy(activeAssCues = emptyList(), activeAssSubtitleIndex = null)
    val intros = if (isCinemaIntroClip) overlay else overlay.copy(cinemaIntroIndex = 0, cinemaIntroTotal = 0)
    return intros.copy(
        isLoading = true,
        errorMessage = null,
        autoplayCancelled = false,
        showStillWatchingPrompt = false,
        pendingStillWatchingNextId = null,
        pendingStillWatchingNextTitle = null
    )
}

/** Sync offsets, HUD message and subtitle search belong to one title. */
private fun PlayerUiState.withoutTitleState(): PlayerUiState = copy(
    feedbackMessage = null,
    subtitleOffsetMs = 0L,
    audioOffsetMs = 0L,
    remoteSubtitles = emptyList(),
    remoteSubtitlesLoading = false,
    downloadingSubtitleId = null,
    subtitleSearchMessage = null
)
