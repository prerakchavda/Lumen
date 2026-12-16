package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.UserProfile

/** Reloads preserve session choices. A new item starts from the viewer's preferences. */
internal fun PlayerUiState.withPlaybackProfile(
    profile: UserProfile,
    sameItem: Boolean,
    automaticNightMode: Boolean
): PlayerUiState = copy(
    autoplayNextEpisode = profile.autoplayNextEpisode,
    bingeLimitEpisodes = profile.bingeLimitEpisodes,
    subtitleSelectionMode = profile.subtitleSelectionMode,
    subtitleFontScale = profile.subtitleFontScale,
    subtitleBackgroundAlpha = profile.subtitleBackgroundAlpha,
    subtitleTextColor = profile.subtitleTextColor,
    subtitleEdgeStyle = profile.subtitleEdgeStyle,
    subtitlePosition = profile.subtitlePosition,
    autoSkipIntro = profile.autoSkipIntro,
    autoSkipRecap = profile.autoSkipRecap,
    nightModeEnabled = if (sameItem) nightModeEnabled else profile.nightModeEnabled || automaticNightMode,
    autoSkipCommercials = profile.autoSkipCommercials,
    preferAudioDescription = profile.preferAudioDescription,
    frameRateMatchMode = profile.frameRateMatchMode,
    audioPassthroughEnabled = profile.audioPassthroughEnabled,
    stereoDownmixEnabled = profile.stereoDownmixEnabled,
    assSubtitleMode = profile.assSubtitleMode,
    preferredAudioLang = if (sameItem) preferredAudioLang else profile.preferredAudioLang,
    preferredSubtitleLang = if (sameItem) preferredSubtitleLang else profile.preferredSubtitleLang,
    screensaverTimeoutMinutes = profile.screensaverTimeoutMinutes,
    recentLiveChannelIds = recentLiveChannelIds.ifEmpty { profile.recentLiveChannelIds },
    hiddenLiveChannelIds = profile.hiddenLiveChannelIds,
    showLiveScores = profile.showLiveScores
)
