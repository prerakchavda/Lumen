package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.SeriesTrackChoice
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.UserProfile

/** How a load relates to what is already playing and to the title the player was opened with. */
internal data class PlayerLoadFlags(
    val isSameItem: Boolean,
    val isCinemaIntroClip: Boolean,
    val isInitialItem: Boolean
)

/** The version, burned-in subtitle and audio track a load asks the server for. */
internal data class PlayerStreamRequest(
    val sourceId: String?,
    val burnInSubtitle: Int?,
    val audioIndex: Int?,
    /** The picker's subtitle for the title the player was opened with; goes to PlaybackInfo. */
    val initialSubtitleIndex: Int? = null
)

/** What the screen that opened the player picked for its title. */
internal data class PlayerInitialPicks(
    val sourceId: String?,
    val audioIndex: Int?,
    val subtitleSelection: Int?
)

/**
 * True when a same-item reload leaves the styled (ASS/SSA) overlay as it is: nothing asked for a
 * different subtitle and the overlay, not a burned-in track, is what shows.
 */
internal fun keepsAssOverlay(
    isSameItem: Boolean,
    subtitleSelection: Int?,
    preselectNewSubtitleExcluding: Set<Int>?,
    state: PlayerUiState
): Boolean {
    val nothingAsked = subtitleSelection == PlayerLoadDefaults.KEEP_SUBTITLE && preselectNewSubtitleExcluding == null
    val overlayShows = state.activeAssSubtitleIndex != null && state.burnInSubtitleIndex == null
    return isSameItem && nothingAsked && overlayShows
}

/** The subtitle a same-item reload carries over from [state]. */
internal fun carriedSubtitleChoice(state: PlayerUiState, subtitlePickApplied: Boolean): Int? = when {
    state.burnInSubtitleIndex != null -> null
    // Reloaded before the first pick was applied (e.g. a Direct Play error before any
    // tracks were reported): keep the pending pick / automatic choice, not "off".
    !subtitlePickApplied -> state.preselectedSubtitleStreamIndex
    else -> state.selectedSubtitleStreamIndex ?: PlayerTrackSelection.SUBTITLE_OFF
}

/**
 * The subtitle a load starts with: a stream index, [PlayerTrackSelection.SUBTITLE_OFF] or null
 * (profile defaults). [subtitleSelection] wins unless it is KEEP_SUBTITLE; [carried] is what a
 * same-item reload keeps ([carriedSubtitleChoice]).
 */
internal fun requestedSubtitleChoice(
    subtitleSelection: Int?,
    flags: PlayerLoadFlags,
    keepAssOverlay: Boolean,
    carried: Int?,
    initialSubtitleSelection: Int?
): Int? = when {
    subtitleSelection != PlayerLoadDefaults.KEEP_SUBTITLE -> subtitleSelection
    flags.isCinemaIntroClip -> null
    // The styled overlay stays; ExoPlayer's own text renderer stays off underneath it.
    keepAssOverlay -> PlayerTrackSelection.SUBTITLE_OFF
    flags.isSameItem -> carried
    flags.isInitialItem -> initialSubtitleSelection
    else -> null
}

/**
 * Settles the KEEP_* markers of [overrides]: a same-item reload keeps what [state] has, the title
 * the player was opened with uses [initial], and any other title starts from its own defaults.
 */
internal fun resolveStreamRequest(
    overrides: PlayerStreamRequest,
    flags: PlayerLoadFlags,
    state: PlayerUiState,
    initial: PlayerInitialPicks
): PlayerStreamRequest {
    val sourceId = when {
        overrides.sourceId !== PlayerLoadDefaults.KEEP_SOURCE -> overrides.sourceId
        flags.isSameItem -> state.selectedMediaSourceId
        else -> initial.sourceId?.takeIf { flags.isInitialItem }
    }
    val burnIn = when {
        overrides.burnInSubtitle != PlayerLoadDefaults.KEEP_BURN_IN -> overrides.burnInSubtitle
        flags.isSameItem -> state.burnInSubtitleIndex
        else -> null
    }
    val audioIndex = when {
        overrides.audioIndex != PlayerLoadDefaults.KEEP_AUDIO_INDEX -> overrides.audioIndex
        flags.isSameItem -> state.selectedAudioStreamIndex
        else -> initial.audioIndex?.takeIf { flags.isInitialItem }
    }
    // Only the picker's choice for the item the player was opened with goes to PlaybackInfo.
    val initialSubtitle = if (!flags.isSameItem && flags.isInitialItem) {
        initial.subtitleSelection?.takeIf { it >= 0 }
    } else {
        null
    }
    return PlayerStreamRequest(sourceId, burnIn, audioIndex, initialSubtitle)
}

/** The previous version's tracks found again on the version that was just prepared. */
internal data class MappedVersionTracks(val audio: TrackOption?, val subtitle: TrackOption?)

/**
 * Version switch: stream indexes are per file, so the previous version's audio / subtitle is
 * looked up again on [session] by language, forced flag, codec, title.
 */
internal fun VersionTrackMatch?.mappedOnto(session: PlaybackSessionData): MappedVersionTracks = MappedVersionTracks(
    audio = this?.audio?.let { matchVersionTrack(it, session.audioTracks) },
    subtitle = this?.subtitle?.let { matchVersionTrack(it, session.subtitleTracks) }
)

/**
 * Another episode of a series starts with the audio / subtitle language last picked for that
 * series, unless this load is a reload, a version switch, an intro, a trailer or live TV.
 */
internal fun seriesTrackChoiceFor(
    session: PlaybackSessionData,
    profile: UserProfile,
    flags: PlayerLoadFlags,
    isVersionSwitch: Boolean
): SeriesTrackChoice? {
    val isNewTitle = !flags.isSameItem && !isVersionSwitch && !flags.isCinemaIntroClip
    val isEpisodeLike = !session.isTrailer && !session.isLiveTv
    val seriesId = session.seriesId?.takeIf { it.isNotBlank() && isNewTitle && isEpisodeLike }
    return seriesId?.let { sid -> profile.seriesTrackChoices.firstOrNull { it.seriesId == sid } }
}

/** After a remote subtitle download: the stream that was just added to [session]. */
internal fun downloadedSubtitleTrack(session: PlaybackSessionData, indexesBefore: Set<Int>?): TrackOption? {
    val added = indexesBefore?.let { before -> session.subtitleTracks.filter { it.index !in before } }.orEmpty()
    return added.firstOrNull { it.isExternal } ?: added.firstOrNull()
}

/** The tracks, speed and quality the adopted session starts with. */
internal data class AdoptedSelection(
    val quality: QualityPreset,
    val audioIndex: Int?,
    val subtitleChoice: Int?,
    val burnInSubtitle: Int?,
    val speed: Float?
)

/** [session] becomes the playing one; a different series also drops the episodes drawer. */
internal fun PlayerUiState.withAdoptedSession(
    session: PlaybackSessionData,
    selection: AdoptedSelection,
    seriesChanged: Boolean,
    videoFrameRate: Float?,
    maxPcmChannels: Int
): PlayerUiState = copy(
    session = session,
    selectedQuality = selection.quality,
    selectedSpeed = selection.speed ?: selectedSpeed,
    selectedMediaSourceId = session.mediaSourceId,
    selectedAudioStreamIndex = selection.audioIndex ?: session.activeAudioStreamIndex,
    requestedAudioStreamIndex = selection.audioIndex,
    selectedSubtitleStreamIndex = selection.burnInSubtitle ?: selection.subtitleChoice?.takeIf { it >= 0 },
    preselectedSubtitleStreamIndex = selection.subtitleChoice,
    burnInSubtitleIndex = selection.burnInSubtitle,
    videoFrameRateHint = videoFrameRate,
    sinkMaxPcmChannels = maxPcmChannels,
    drawerSeasons = if (seriesChanged) emptyList() else drawerSeasons,
    drawerEpisodes = if (seriesChanged) emptyList() else drawerEpisodes,
    drawerEpisodesLoading = if (seriesChanged) false else drawerEpisodesLoading,
    isLoading = false
)

/** One load once its "keep the current choice" arguments are settled. */
internal data class PlayerLoadPlan(
    val itemId: String,
    val flags: PlayerLoadFlags,
    val profile: UserProfile,
    val streams: PlayerStreamRequest,
    val quality: QualityPreset,
    val resumeOverrideMs: Long?,
    val forceHls: Boolean,
    /** True when the group asked for this item; otherwise a new item becomes the group's queue. */
    val fromSyncPlay: Boolean,
    val skipCinemaIntros: Boolean,
    val subtitleChoice: Int?,
    val keepAssOverlay: Boolean,
    val versionTrackMatch: VersionTrackMatch?,
    val preselectNewSubtitleExcluding: Set<Int>?
)

/** The play session the server prepared for a load, until the player adopts it. */
internal class PendingPlaySession {
    var id: String? = null
    var adopted = false
}
