package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.PlayMethod
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.RemoteSubtitleOption
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.SleepTimerOption
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.core.model.SyncPlayGroup
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.VideoResizeMode
import com.seerflix.tv.core.player.AssCue
import kotlinx.coroutines.flow.first

@androidx.compose.runtime.Immutable
data class LiveStreamStats(
    val playMethod: PlayMethod,
    val transcodeReasons: List<String> = emptyList(),
    val videoCodec: String? = null,
    val videoResolution: String? = null,
    val videoFps: Float? = null,
    val videoBitrateBps: Long? = null,
    val hdrFormat: String? = null,
    val audioCodec: String? = null,
    val audioBitrateBps: Long? = null,
    val videoDecoderName: String? = null,
    val audioDecoderName: String? = null,
    val bufferedDurationMs: Long = 0L,
    val droppedFrames: Int = 0
)

/**
 * The tracks playing when another version (file) of the title is picked: stream indexes are per
 * file, so the new version's matching streams are looked up by what these tracks are.
 */
data class VersionTrackMatch(
    val audio: TrackOption?,
    val subtitle: TrackOption?,
    /** The subtitle was burned in, and should be again on the new version. */
    val burnIn: Boolean
)

/** Route / preselection values for the player's track arguments. */
object PlayerTrackSelection {
    /** No explicit choice: the profile's defaults pick the track. */
    const val AUTO = -1
    /** Subtitles explicitly turned off (e.g. "Off" in the pre-playback picker). */
    const val SUBTITLE_OFF = -2
}

@androidx.compose.runtime.Immutable
data class PlayerUiState(
    val session: PlaybackSessionData? = null,
    val selectedSpeed: Float = 1.0f,
    val selectedQuality: QualityPreset = QualityPreset.AUTO,
    val selectedMediaSourceId: String? = null,
    val selectedAudioStreamIndex: Int? = null,
    val selectedSubtitleStreamIndex: Int? = null,
    /**
     * Subtitle to apply once when the new play session's tracks are known: a Jellyfin stream index,
     * [PlayerTrackSelection.SUBTITLE_OFF], or null for the profile's automatic selection.
     */
    val preselectedSubtitleStreamIndex: Int? = null,
    /** Jellyfin audio stream index explicitly asked for (picker / audio switch); applied to Direct Play once. */
    val requestedAudioStreamIndex: Int? = null,
    val subtitleFontScale: Float = 1.0f,
    val subtitleBackgroundAlpha: Float = 0.6f,
    val subtitleTextColor: com.seerflix.tv.core.model.SubtitleTextColor = com.seerflix.tv.core.model.SubtitleTextColor.WHITE,
    val subtitleEdgeStyle: com.seerflix.tv.core.model.SubtitleEdgeStyle = com.seerflix.tv.core.model.SubtitleEdgeStyle.OUTLINE,
    val subtitlePosition: com.seerflix.tv.core.model.SubtitlePosition = com.seerflix.tv.core.model.SubtitlePosition.BOTTOM,
    val subtitleOffsetMs: Long = 0L,
    val audioOffsetMs: Long = 0L,
    val videoResizeMode: VideoResizeMode = VideoResizeMode.FIT,
    val subtitleSelectionMode: SubtitleSelectionMode = SubtitleSelectionMode.DEFAULT,
    val autoSkipIntro: Boolean = false,
    val autoSkipRecap: Boolean = false,
    val nightModeEnabled: Boolean = false,
    val autoSkipCommercials: Boolean = false,
    val preferAudioDescription: Boolean = false,
    /** "More Like This" titles offered when a movie reaches its credits (see [loadPostPlay]). */
    val postPlayItems: List<com.seerflix.tv.core.model.UnifiedMediaItem> = emptyList(),
    /** The item [postPlayItems] were loaded for. */
    val postPlayForItemId: String? = null,
    val frameRateMatchMode: FrameRateMatchMode = FrameRateMatchMode.OFF,
    val audioPassthroughEnabled: Boolean = true,
    val stereoDownmixEnabled: Boolean = false,
    /** Maximum linear PCM channel count supported by the active HDMI / TV audio sink. */
    val sinkMaxPcmChannels: Int = 8,
    val assSubtitleMode: AssSubtitleMode = AssSubtitleMode.STYLED,
    val burnInSubtitleIndex: Int? = null,
    val activeAssCues: List<AssCue> = emptyList(),
    val activeAssSubtitleIndex: Int? = null,
    val showStreamInfo: Boolean = false,
    val autoplayNextEpisode: Boolean = true,
    val autoplayCancelled: Boolean = false,
    val bingeLimitEpisodes: Int = 0,
    val showStillWatchingPrompt: Boolean = false,
    /** The profile's daily watch time is used up or it's bedtime: [errorMessage] says which. */
    val watchTimeBlocked: Boolean = false,
    /** A parent profile has a PIN, so the time's-up screen can offer more time. */
    val watchTimeCanGrant: Boolean = false,
    val pendingStillWatchingNextId: String? = null,
    val pendingStillWatchingNextTitle: String? = null,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerEndMs: Long? = null,
    val preferredAudioLang: String? = null,
    val preferredSubtitleLang: String? = null,
    val remoteSubtitles: List<RemoteSubtitleOption> = emptyList(),
    val remoteSubtitlesLoading: Boolean = false,
    val remoteSubtitleLanguage: String = "eng",
    val downloadingSubtitleId: String? = null,
    val subtitleSearchMessage: String? = null,
    val drawerSeasons: List<SeasonSummary> = emptyList(),
    val drawerSelectedSeason: Int = 1,
    val drawerEpisodes: List<EpisodeSummary> = emptyList(),
    val drawerEpisodesLoading: Boolean = false,
    val syncPlayGroup: SyncPlayGroup? = null,
    val hasQueueNext: Boolean = false,
    val hasQueuePrevious: Boolean = false,
    val queuePositionLabel: String? = null,
    val queueNextTitle: String? = null,
    val liveTvChannels: List<com.seerflix.tv.core.model.LiveTvChannel> = emptyList(),
    /** Channel the info banner (logo, now / next, progress) is showing for, while it is up. */
    val channelBannerChannelId: String? = null,
    /** The channel watched before this one, for "Previous Channel" / the remote's Last key. */
    val previousLiveChannelId: String? = null,
    /** This profile's recently watched channels, newest first (the channel list's "Recent"). */
    val recentLiveChannelIds: List<String> = emptyList(),
    /** Channels this profile hid: skipped by surfing and left out of the in-player channel list. */
    val hiddenLiveChannelIds: List<String> = emptyList(),
    /** Scores of games on the channel being watched (and the previous one), by programme id. */
    val liveScores: Map<String, com.seerflix.tv.core.data.LiveGame> = emptyMap(),
    val showLiveScores: Boolean = true,
    val screensaverTimeoutMinutes: Int = 0,
    val screensaverSlides: List<com.seerflix.tv.core.model.ScreensaverSlide> = emptyList(),
    val cinemaIntroIndex: Int = 0,
    val cinemaIntroTotal: Int = 0,
    val feedbackMessage: String? = null,
    /** Source frame rate from Jellyfin metadata, so the display mode can be switched before the first frame. */
    val videoFrameRateHint: Float? = null,
    val canOpenTrailerExternally: Boolean = false,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)
