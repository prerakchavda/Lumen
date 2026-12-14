package com.seerflix.tv.feature.player

import android.content.Context
import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.PlayMethod
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.RemoteSubtitleOption
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.SeriesTrackChoice
import com.seerflix.tv.core.model.WatchTimeRules
import java.time.LocalDateTime
import com.seerflix.tv.core.model.SleepTimerOption
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.core.model.SyncPlayGroup
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.VideoResizeMode
import com.seerflix.tv.core.network.MediaClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.AssCue
import com.seerflix.tv.core.player.AssSubtitleParser
import com.seerflix.tv.core.player.AudioDelayProcessor
import com.seerflix.tv.core.player.ExternalPlayerHelper
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.NextEpisodeInfo
import com.seerflix.tv.core.player.PlaybackQueueManager
import com.seerflix.tv.core.player.PlaybackReportState
import com.seerflix.tv.core.player.PlaybackSegments
import com.seerflix.tv.core.player.QueueEntry
import com.seerflix.tv.core.player.SubtitleTrackSelector
import com.seerflix.tv.core.player.SyncPlayAction
import com.seerflix.tv.core.player.SyncPlayManager
import com.seerflix.tv.core.network.JellyfinSocketClient
import com.seerflix.tv.core.network.ServerEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import com.seerflix.tv.core.player.YouTubeTrailerResolver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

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

@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val watchTimeGrantor: com.seerflix.tv.core.player.WatchTimeGrantor,
    private val playbackManager: JellyfinPlaybackManager,
    private val catalogRepository: UnifiedCatalogRepository,
    private val trailerResolver: YouTubeTrailerResolver,
    private val syncPlayManager: SyncPlayManager,
    private val playbackQueueManager: PlaybackQueueManager,
    private val prefs: SessionPreferences,
    socketClient: JellyfinSocketClient,
    // Dedicated player dispatcher sharing Jellyfin/Media's connection pool & TLS config.
    @com.seerflix.tv.core.network.PlayerClient val mediaHttpClient: OkHttpClient,
    private val traktAccount: com.seerflix.tv.core.data.TraktAccount,
    private val liveScoresRepository: com.seerflix.tv.core.data.LiveScoresRepository
) : ViewModel() {

    val softwareAudioDecodingEnabled: Boolean
        get() = prefs.cachedSoftwareAudioDecoding

    private val initialItemId: String = savedStateHandle.get<String>("itemId").orEmpty()
    private val initialMediaSourceId: String? = savedStateHandle.get<String>("mediaSourceId")?.takeIf { it.isNotBlank() }
    private val initialAudioStreamIndex: Int? = savedStateHandle.get<String>("audioIndex")?.toIntOrNull()?.takeIf { it >= 0 }
    /** A Jellyfin subtitle index, [PlayerTrackSelection.SUBTITLE_OFF], or null (automatic). */
    private val initialSubtitleSelection: Int? = savedStateHandle.get<String>("subtitleIndex")?.toIntOrNull()
        ?.takeIf { it >= 0 || it == PlayerTrackSelection.SUBTITLE_OFF }
    private val trailerYoutubeKey: String? = savedStateHandle.get<String>("youtubeKey")?.takeIf { it.isNotBlank() && it != "none" }
    private val localTrailerId: String? = savedStateHandle.get<String>("localTrailerId")?.takeIf { it.isNotBlank() && it != "none" }
    private val trailerTitle: String? = savedStateHandle.get<String>("title")?.takeIf { it.isNotBlank() }
    /** Start position handed over by "Play on" from another app or by a SyncPlay group. */
    private val initialStartMs: Long? = savedStateHandle.get<String>("startMs")?.toLongOrNull()?.takeIf { it >= 0L }
    private val startFromBeginning: Boolean = savedStateHandle.get<String>("fromStart") == "true"
    private val openedBySyncPlay: Boolean = savedStateHandle.get<String>("syncplay") == "true"

    /** Group commands for the player (only while in a SyncPlay group). */
    val syncPlayActions: SharedFlow<SyncPlayAction> = syncPlayManager.actions
    val syncPlayNotices: SharedFlow<String> = syncPlayManager.notices

    /** Remote-control commands from other Jellyfin apps that act on the player. */
    val remotePlaystate: Flow<ServerEvent.Playstate> = socketClient.events.filterIsInstance<ServerEvent.Playstate>()

    // Start from the active profile's passthrough setting: the player is keyed on it, so a
    // mismatched default would build (and immediately throw away) a second ExoPlayer.
    private val _uiState = MutableStateFlow(
        PlayerUiState(audioPassthroughEnabled = prefs.cachedAudioPassthroughEnabled)
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /** UI strings for the active profile's language, read when a message is produced. */
    private val strings: UiStrings
        get() = stringsForLanguage(prefs.cachedUiLanguage)

    private var activeUserId: String = ""
    private var activeSeriesTmdbId: Int? = null
    private var consecutiveAutoplayedEpisodes: Int = 0

    /** Watch-time limit / bedtime of the profile playing. */
    private val watchTime = com.seerflix.tv.core.player.WatchTimeTracker(authRepository)

    /** The in-flight item/trailer load; a newer load cancels it so a stale result can't win. */
    private var loadJob: Job? = null
    /** The item the last loadItem() asked for (differs from session.itemId while it loads or after it failed). */
    private var requestedItemId: String? = null
    /** True when onPlaybackError pinned a transcode quality; the next item starts at AUTO again. */
    private var qualityPinnedByError = false
    /** Item+source key that already fell back from silent/failed DirectPlay audio to server audio transcode. */
    private var audioTranscodeFallbackKey: String? = null
    private var assLoadJob: Job? = null

    /** Episodes-drawer data is not needed to start playback; it loads a few seconds later or on open. */
    private var drawerJob: Job? = null
    private var pendingDrawerRequest: Pair<String, String?>? = null
    private val cinemaIntroQueue = com.seerflix.tv.core.player.CinemaIntroQueue()
    /** Season loads of the episodes drawer; a newer pick cancels the previous request. */
    private var drawerSeasonJob: Job? = null
    /** Remote subtitle search / download for the current item; cancelled when another item loads. */
    private var remoteSubtitleSearchJob: Job? = null
    private var remoteSubtitleDownloadJob: Job? = null
    /** Timed clear of [PlayerUiState.feedbackMessage]. */
    private var feedbackJob: Job? = null
    /** Play session already reported as stopped: no further progress / stop reports for it. */
    private var stoppedPlaySessionId: String? = null

    /**
     * Where playback was when the player screen left composition while this ViewModel stayed in
     * the back stack (a remote "show details" command or a deep link pushed a screen on top).
     */
    private var releasedAtPositionMs: Long? = null
    private var releasedPlaySessionId: String? = null

    fun onPlayerReleased(positionMs: Long) {
        releasedAtPositionMs = positionMs
        releasedPlaySessionId = _uiState.value.session?.playSessionId
    }

    /**
     * Called when the player screen sets up a session. If the screen is coming back after its
     * player was released, the old play session has already been reported stopped and replaying
     * it would seek to its original start and never report progress again. Start a fresh play
     * session at the position we left instead; returns true when that reload was started.
     */
    fun reloadAfterScreenReturn(): Boolean {
        val positionMs = releasedAtPositionMs ?: return false
        val releasedSession = releasedPlaySessionId
        releasedAtPositionMs = null
        releasedPlaySessionId = null
        val session = _uiState.value.session ?: return false
        // Only the session that was playing when the screen left needs a fresh start.
        if (session.isTrailer || session.playSessionId != releasedSession) return false
        loadItem(
            session.itemId,
            resumeOverrideMs = if (session.isLiveTv) null else positionMs,
            isCinemaIntroClip = session.isCinemaIntro
        )
        return true
    }
    /** Play session handed to an external player (reporting restarts if playback resumes here). */
    private var externalHandoffPlaySessionId: String? = null
    /** Play session stopped when the app moved to the background (restarts only if explicitly unpaused). */
    private var backgroundStoppedPlaySessionId: String? = null
    /** Whether the last loadItem() asked to skip Cinema Intros / was an intro clip (for Retry). */
    private var requestedSkipCinemaIntros = false
    private var requestedIsCinemaIntroClip = false
    /** Timed hide of the channel info banner. */
    private var channelBannerJob: Job? = null
    /** Whether the current play session's subtitle pick has been applied to its tracks. */
    private var subtitlePickApplied = false
    /** The "now playing" entry this ViewModel published (a newer player may have replaced it). */
    private var ownNowPlaying: QueueEntry? = null

    init {
        // Live TV: the score of a game on the channel being watched (banner and controls).
        viewModelScope.launch {
            _uiState
                .map { st ->
                    val live = st.session?.takeIf { it.isLiveTv }?.itemId
                    if (live != null && st.showLiveScores && st.liveTvChannels.isNotEmpty()) {
                        listOfNotNull(live, st.previousLiveChannelId)
                    } else emptyList()
                }
                .distinctUntilChanged()
                .collectLatest { channelIds ->
                    if (channelIds.isEmpty()) {
                        if (_uiState.value.liveScores.isNotEmpty()) _uiState.update { it.copy(liveScores = emptyMap()) }
                        return@collectLatest
                    }
                    while (true) {
                        val now = System.currentTimeMillis()
                        val programs = _uiState.value.liveTvChannels
                            .filter { it.id in channelIds }
                            .mapNotNull { com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(it, now).first }
                        val scores = liveScoresRepository.scoresFor(programs, now)
                        _uiState.update { if (it.liveScores == scores) it else it.copy(liveScores = scores) }
                        delay(com.seerflix.tv.core.data.LiveScoresRepository.REFRESH_MS)
                    }
                }
        }
        viewModelScope.launch {
            syncPlayManager.activeGroup.collect { group ->
                _uiState.update { it.copy(syncPlayGroup = group) }
            }
        }
        // A trailer player has nothing to do with the app-wide play queue (an earlier Play All /
        // Shuffle may still be in it): no queue Next / Previous on trailers.
        val isTrailerPlayer = !trailerYoutubeKey.isNullOrBlank() || !localTrailerId.isNullOrBlank()
        if (!isTrailerPlayer) viewModelScope.launch {
            playbackQueueManager.state.collect { q ->
                _uiState.update {
                    it.copy(
                        hasQueueNext = q.hasNext,
                        hasQueuePrevious = q.hasPrevious,
                        queuePositionLabel = q.positionLabel,
                        queueNextTitle = q.nextEntry?.title
                    )
                }
            }
        }
        if (!trailerYoutubeKey.isNullOrBlank() || !localTrailerId.isNullOrBlank()) {
            loadTrailer(trailerTitle ?: strings.actionTrailer, localTrailerId, trailerYoutubeKey)
        } else {
            val effectiveStartMs = when {
                startFromBeginning -> 0L
                initialStartMs != null && initialStartMs > 0L -> initialStartMs
                else -> null
            }
            loadItem(
                initialItemId,
                mediaSourceIdOverride = initialMediaSourceId,
                audioStreamIndexOverride = initialAudioStreamIndex,
                resumeOverrideMs = effectiveStartMs,
                fromSyncPlay = openedBySyncPlay
            )
        }
    }

    fun loadTrailer(title: String, localTrailerId: String?, youtubeKey: String?) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    canOpenTrailerExternally = false,
                    subtitleOffsetMs = 0L,
                    activeAssCues = emptyList(),
                    videoFrameRateHint = null
                )
            }
            val resolved = trailerResolver.resolvePreview(
                localTrailerId = localTrailerId,
                youtubeKey = youtubeKey,
                timeoutMs = TRAILER_RESOLVE_TIMEOUT_MS
            )
            if (resolved == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = strings.playerTrailerResolveFailed,
                        canOpenTrailerExternally = !youtubeKey.isNullOrBlank()
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    session = PlaybackSessionData(
                        itemId = "trailer_${youtubeKey ?: localTrailerId ?: "clip"}",
                        title = title,
                        subtitle = strings.actionTrailer,
                        streamUrl = resolved.videoUrl,
                        isHls = false,
                        mediaSourceId = "trailer",
                        playSessionId = "trailer_${System.currentTimeMillis()}",
                        resumeTicks = 0L,
                        runtimeTicks = 0L,
                        isTrailer = true,
                        trailerAudioUrl = resolved.audioUrl
                    ),
                    canOpenTrailerExternally = false,
                    isLoading = false
                )
            }
        }
    }

    fun openTrailerExternally(context: Context): Boolean {
        val key = trailerYoutubeKey?.takeIf { it.isNotBlank() } ?: return false
        val uri = android.net.Uri.parse("https://www.youtube.com/watch?v=${android.net.Uri.encode(key)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** The audio track of [session] in [lang] (its default one first), or null when there is none. */
    private fun seriesAudioTrackIndex(session: PlaybackSessionData, lang: String): Int? {
        val active = session.audioTracks.firstOrNull { it.index == session.activeAudioStreamIndex }
        if (active != null && SubtitleTrackSelector.languagesMatch(active.language, lang)) return active.index
        val matches = session.audioTracks.filter { SubtitleTrackSelector.languagesMatch(it.language, lang) }
        return (matches.firstOrNull { it.isDefault } ?: matches.firstOrNull())?.index
    }

    /**
     * The subtitle to select on [session] for a remembered series language: off, a full (not
     * forced) track in [lang] when there is one, else null so the profile's defaults decide.
     */
    private fun seriesSubtitleSelection(session: PlaybackSessionData, lang: String): Int? {
        if (lang == SeriesTrackChoice.SUBTITLES_OFF) return PlayerTrackSelection.SUBTITLE_OFF
        return session.subtitleTracks
            .filter { SubtitleTrackSelector.languagesMatch(it.language, lang) }
            // Picture-based subtitles on a converted stream need burning in: not picked by memory.
            .filter { !session.isHls || !JellyfinPlaybackManager.isImageBasedSubtitle(it.codec) }
            .sortedWith(compareBy({ it.isForced }, { !it.isDefault }))
            .firstOrNull()?.index
    }

    /**
     * The user picked an audio or subtitle language in the player ([subtitleLang] may be
     * [SeriesTrackChoice.SUBTITLES_OFF]): later episodes of this series start with it.
     */
    fun rememberSeriesTrackPick(audioLang: String? = null, subtitleLang: String? = null, speed: Float? = null) {
        val session = _uiState.value.session ?: return
        val seriesId = session.seriesId?.takeIf { it.isNotBlank() } ?: return
        if (session.isTrailer || session.isLiveTv || session.isCinemaIntro) return
        val audio = SubtitleTrackSelector.normalizeLanguage(audioLang)
        val subtitle = if (subtitleLang == SeriesTrackChoice.SUBTITLES_OFF) {
            SeriesTrackChoice.SUBTITLES_OFF
        } else SubtitleTrackSelector.normalizeLanguage(subtitleLang)
        if (audio == null && subtitle == null && speed == null) return
        viewModelScope.launch {
            val profileId = authRepository.activeProfileFlow.first()?.id ?: return@launch
            authRepository.updateProfile(profileId) {
                it.copy(
                    seriesTrackChoices = com.seerflix.tv.core.model.UserProfile.withSeriesTrackChoice(
                        it.seriesTrackChoices, seriesId, audio, subtitle, speed
                    )
                )
            }
        }
    }

    fun loadItem(
        itemId: String,
        qualityOverride: QualityPreset = _uiState.value.selectedQuality,
        resumeOverrideMs: Long? = null,
        // KEEP_* = "carry the current choice over" — only ever for the SAME item. A different item
        // (next episode, drawer, remote, SyncPlay) starts from its own default version and no
        // burned-in subtitle: the previous episode's MediaSourceId / subtitle index don't exist on it.
        mediaSourceIdOverride: String? = KEEP_SOURCE,
        burnInSubtitleOverride: Int? = KEEP_BURN_IN,
        audioStreamIndexOverride: Int? = KEEP_AUDIO_INDEX,
        forceHls: Boolean = false,
        forceServerAudioTranscode: Boolean = false,
        /** True when the group asked for this item; otherwise a new item becomes the group's queue. */
        fromSyncPlay: Boolean = false,
        /**
         * True when triggered automatically by Up Next countdown / end-of-episode autoplay (counts
         * toward the "Still watching?" limit that [playNextInQueueOrEpisode] checks first).
         */
        isAutoplayAdvance: Boolean = false,
        skipCinemaIntros: Boolean = false,
        isCinemaIntroClip: Boolean = false,
        /**
         * Subtitle to select once the item plays: a Jellyfin stream index,
         * [PlayerTrackSelection.SUBTITLE_OFF] or null (profile defaults). KEEP_SUBTITLE carries the
         * current selection over on a same-item reload (quality / audio / version switch, …).
         */
        subtitleSelection: Int? = KEEP_SUBTITLE,
        /** After a remote subtitle download: the subtitle indexes that existed before it. */
        preselectNewSubtitleExcluding: Set<Int>? = null,
        /** Version switch: the previous version's tracks, to be found again on the new one. */
        versionTrackMatch: VersionTrackMatch? = null
    ) {
        if (itemId.isBlank()) {
            _uiState.update { it.copy(isLoading = false, errorMessage = strings.playerInvalidItem) }
            return
        }
        // A quality / audio / subtitle change while a cinema intro plays reloads the same clip:
        // it must stay an intro (not reported, skippable, and followed by the main feature).
        @Suppress("NAME_SHADOWING")
        val isCinemaIntroClip = isCinemaIntroClip ||
            _uiState.value.session?.let { it.itemId == itemId && it.isCinemaIntro } == true
        if (!isCinemaIntroClip && !skipCinemaIntros && _uiState.value.session?.itemId != itemId) {
            cinemaIntroQueue.clear()
        }
        val isSameItem = _uiState.value.session?.itemId == itemId
        if (!isSameItem) {
            audioTranscodeFallbackKey = null
            // The "Still watching?" limit itself is checked before the queue / session move on
            // (playNextInQueueOrEpisode), so declining it leaves both as they were.
            if (isAutoplayAdvance) consecutiveAutoplayedEpisodes++ else consecutiveAutoplayedEpisodes = 0
        }
        requestedItemId = itemId
        requestedSkipCinemaIntros = skipCinemaIntros
        requestedIsCinemaIntroClip = isCinemaIntroClip
        if (!isSameItem) {
            assLoadJob?.cancel()
            // A late search result / download must not act on the next item.
            remoteSubtitleSearchJob?.cancel()
            remoteSubtitleDownloadJob?.cancel()
            if (!isCinemaIntroClip) playbackQueueManager.syncToItem(itemId)
        }
        // Captured now: once the old stream is stopped its (empty) tracks no longer say what was on.
        val stateAtRequest = _uiState.value
        val keepAssOverlay = isSameItem && subtitleSelection == KEEP_SUBTITLE && preselectNewSubtitleExcluding == null &&
            stateAtRequest.activeAssSubtitleIndex != null && stateAtRequest.burnInSubtitleIndex == null
        val subtitleChoice: Int? = when {
            subtitleSelection != KEEP_SUBTITLE -> subtitleSelection
            isCinemaIntroClip -> null
            // The styled overlay stays; ExoPlayer's own text renderer stays off underneath it.
            keepAssOverlay -> PlayerTrackSelection.SUBTITLE_OFF
            isSameItem -> when {
                stateAtRequest.burnInSubtitleIndex != null -> null
                // Reloaded before the first pick was applied (e.g. a Direct Play error before any
                // tracks were reported): keep the pending pick / automatic choice, not "off".
                !subtitlePickApplied -> stateAtRequest.preselectedSubtitleStreamIndex
                else -> stateAtRequest.selectedSubtitleStreamIndex ?: PlayerTrackSelection.SUBTITLE_OFF
            }
            itemId == initialItemId -> initialSubtitleSelection
            else -> null
        }
        // A quality forced by a playback error applies to that item only.
        val quality = if (!isSameItem && qualityPinnedByError && qualityOverride == _uiState.value.selectedQuality) {
            qualityPinnedByError = false
            QualityPreset.AUTO
        } else qualityOverride
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    feedbackMessage = if (isSameItem) it.feedbackMessage else null,
                    autoplayCancelled = false,
                    showStillWatchingPrompt = false,
                    pendingStillWatchingNextId = null,
                    pendingStillWatchingNextTitle = null,
                    subtitleOffsetMs = if (isSameItem) it.subtitleOffsetMs else 0L,
                    audioOffsetMs = if (isSameItem) it.audioOffsetMs else 0L,
                    remoteSubtitles = if (isSameItem) it.remoteSubtitles else emptyList(),
                    remoteSubtitlesLoading = if (isSameItem) it.remoteSubtitlesLoading else false,
                    downloadingSubtitleId = if (isSameItem) it.downloadingSubtitleId else null,
                    subtitleSearchMessage = if (isSameItem) it.subtitleSearchMessage else null,
                    activeAssCues = if (keepAssOverlay) it.activeAssCues else emptyList(),
                    activeAssSubtitleIndex = if (keepAssOverlay) it.activeAssSubtitleIndex else null,
                    cinemaIntroIndex = if (isCinemaIntroClip) it.cinemaIntroIndex else 0,
                    cinemaIntroTotal = if (isCinemaIntroClip) it.cinemaIntroTotal else 0
                )
            }
            if (!keepAssOverlay) assLoadJob?.cancel()
            val profile = authRepository.activeProfileFlow.first()
            if (profile == null || profile.jellyfinUserId.isBlank()) {
                _uiState.update { it.copy(isLoading = false, errorMessage = strings.playerNoProfile) }
                return@launch
            }
            activeUserId = profile.jellyfinUserId
            if (blockedByWatchTimeRules(profile, announceTimeLeft = !isSameItem && !isCinemaIntroClip)) return@launch
            // Restricted profiles: check the rating before anything plays, whatever opened the player.
            if (!isCinemaIntroClip && !catalogRepository.isPlayableForProfile(itemId, profile)) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = strings.detailsBlockedForProfile)
                }
                return@launch
            }
            val keptSource = _uiState.value.selectedMediaSourceId
            val resolvedSourceId = when {
                mediaSourceIdOverride !== KEEP_SOURCE -> mediaSourceIdOverride
                isSameItem -> keptSource
                else -> initialMediaSourceId?.takeIf { itemId == initialItemId }
            }
            val resolvedBurnIn = when {
                burnInSubtitleOverride != KEEP_BURN_IN -> burnInSubtitleOverride
                isSameItem -> _uiState.value.burnInSubtitleIndex
                else -> null
            }
            val resolvedAudioIndex = when {
                audioStreamIndexOverride != KEEP_AUDIO_INDEX -> audioStreamIndexOverride
                isSameItem -> _uiState.value.selectedAudioStreamIndex
                else -> initialAudioStreamIndex?.takeIf { itemId == initialItemId }
            }
            // Only the picker's choice for the item the player was opened with goes to PlaybackInfo.
            val resolvedInitialSubIndex = if (!isSameItem && itemId == initialItemId) {
                initialSubtitleSelection?.takeIf { it >= 0 }
            } else null
            _uiState.update {
                it.copy(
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
                    nightModeEnabled = if (isSameItem) it.nightModeEnabled else {
                        nightModeOnByClock = profile.nightModeAuto && !profile.nightModeEnabled &&
                            WatchTimeRules.isNightModeHour(LocalDateTime.now())
                        profile.nightModeEnabled || nightModeOnByClock
                    },
                    autoSkipCommercials = profile.autoSkipCommercials,
                    preferAudioDescription = profile.preferAudioDescription,
                    frameRateMatchMode = profile.frameRateMatchMode,
                    audioPassthroughEnabled = profile.audioPassthroughEnabled,
                    stereoDownmixEnabled = profile.stereoDownmixEnabled,
                    assSubtitleMode = profile.assSubtitleMode,
                    // A same-item reload keeps what this session already chose (e.g. a downloaded
                    // subtitle's language); a different item starts from the profile again.
                    preferredAudioLang = if (isSameItem) it.preferredAudioLang else profile.preferredAudioLang,
                    preferredSubtitleLang = if (isSameItem) it.preferredSubtitleLang else profile.preferredSubtitleLang,
                    screensaverTimeoutMinutes = profile.screensaverTimeoutMinutes,
                    // This session's own list is newer than a profile read that may race its save.
                    recentLiveChannelIds = it.recentLiveChannelIds.ifEmpty { profile.recentLiveChannelIds },
                    hiddenLiveChannelIds = profile.hiddenLiveChannelIds,
                    showLiveScores = profile.showLiveScores
                )
            }
            if (profile.screensaverTimeoutMinutes > 0 && _uiState.value.screensaverSlides.isEmpty()) {
                launch(Dispatchers.IO) {
                    val slides = catalogRepository.loadScreensaverBackdrops(activeUserId, profile)
                    if (slides.isNotEmpty()) _uiState.update { it.copy(screensaverSlides = slides) }
                }
            }

            // A prepared play session that never becomes the playing one (a newer load cancelled
            // this one, e.g. channel surfing, or it was replaced by intros / a re-request) is
            // released, so a live stream the server opened for it doesn't keep its tuner.
            var preparedPlaySessionId: String? = null
            var preparedAdopted = false
            coroutineContext[Job]?.invokeOnCompletion {
                if (!preparedAdopted) preparedPlaySessionId?.let(playbackManager::releaseUnusedPlaySession)
            }
            // Returns as soon as PlaybackInfo is known; segments (skip intro/recap, credits) and the
            // next episode are fetched in this job and merged in when they arrive. Until then the
            // skip / up-next UI simply doesn't trigger.
            // Re-opening a title right after leaving it: the server may not have stored the
            // position from that session yet. Only matters when the server's resume point is used
            // (in-player reloads pass their own position, and other items have no pending stop).
            if (resumeOverrideMs == null && !isSameItem) playbackManager.awaitPendingStops(itemId)
            playbackManager.preparePlaybackWithExtras(
                extrasScope = this,
                userId = activeUserId,
                itemId = itemId,
                maxBitrateBps = quality.maxBitrateBps,
                mediaSourceId = resolvedSourceId,
                audioPassthroughEnabled = profile.audioPassthroughEnabled,
                stereoDownmixEnabled = profile.stereoDownmixEnabled,
                assSubtitleMode = profile.assSubtitleMode,
                burnInSubtitleIndex = resolvedBurnIn,
                audioStreamIndex = resolvedAudioIndex,
                subtitleStreamIndex = resolvedInitialSubIndex,
                softwareAudioDecodingEnabled = prefs.cachedSoftwareAudioDecoding,
                forceHls = forceHls,
                forceServerAudioTranscode = forceServerAudioTranscode
            )
                .onSuccess { prepared ->
                    preparedPlaySessionId = prepared.session.playSessionId
                    val previousSession = _uiState.value.session
                    var adjustedSession = if (resumeOverrideMs != null) {
                        prepared.session.copy(resumeTicks = resumeOverrideMs * 10_000L)
                    } else if (!isSameItem && profile.resumeRewindSeconds > 0 && !prepared.session.isLiveTv &&
                        !prepared.session.isTrailer &&
                        // Not back to 0: that would count as starting over (cinema intros, etc.).
                        prepared.session.resumeTicks > profile.resumeRewindSeconds * 10_000_000L
                    ) {
                        // Resuming from the saved position: start a few seconds earlier to pick the thread back up.
                        prepared.session.copy(
                            resumeTicks = (prepared.session.resumeTicks - profile.resumeRewindSeconds * 10_000_000L).coerceAtLeast(0L)
                        )
                    } else prepared.session
                    if (isCinemaIntroClip) {
                        adjustedSession = adjustedSession.copy(
                            isCinemaIntro = true,
                            resumeTicks = 0L
                        )
                    }

                    // Optional Jellyfin Cinema Intros: when starting a movie from the beginning,
                    // query /Users/{userId}/Items/{itemId}/Intros and play pre-rolls first.
                    // Not while watching together: the group plays one shared queue.
                    if (!isSameItem && !syncPlayManager.isActive && cinemaIntroQueue.shouldQueryIntros(
                            cinemaIntrosEnabled = profile.cinemaIntrosEnabled,
                            session = adjustedSession,
                            resumeOverrideMs = resumeOverrideMs,
                            fromSyncPlay = fromSyncPlay,
                            skipCinemaIntros = skipCinemaIntros,
                            isCinemaIntroClip = isCinemaIntroClip
                        )
                    ) {
                        // Pre-rolls follow the same rating restriction as everything else.
                        val introIds = playbackManager.loadCinemaIntros(activeUserId, itemId)
                            .filter { introId -> catalogRepository.isPlayableForProfile(introId, profile) }
                        if (introIds.isNotEmpty()) {
                            val step = cinemaIntroQueue.arm(
                                introIds = introIds,
                                main = com.seerflix.tv.core.player.CinemaIntroQueue.PendingMainItem(
                                    itemId = itemId,
                                    mediaSourceId = resolvedSourceId,
                                    audioStreamIndex = resolvedAudioIndex,
                                    subtitleStreamIndex = subtitleChoice,
                                    fromSyncPlay = fromSyncPlay
                                )
                            )
                            if (step is com.seerflix.tv.core.player.CinemaIntroQueue.NextStep.PlayIntro) {
                                val entry = QueueEntry(
                                    itemId = itemId,
                                    title = adjustedSession.title,
                                    mediaSourceId = resolvedSourceId
                                )
                                ownNowPlaying = entry
                                playbackQueueManager.nowPlaying = entry
                                _uiState.update {
                                    it.copy(
                                        cinemaIntroIndex = step.index,
                                        cinemaIntroTotal = step.total
                                    )
                                }
                                loadItem(
                                    itemId = step.introItemId,
                                    mediaSourceIdOverride = null,
                                    burnInSubtitleOverride = null,
                                    audioStreamIndexOverride = null,
                                    resumeOverrideMs = 0L,
                                    skipCinemaIntros = true,
                                    isCinemaIntroClip = true
                                )
                                return@onSuccess
                            }
                        }
                    }

                    // Version switch: stream indexes are per file, so the previous version's audio /
                    // subtitle is looked up again on this one by language, forced flag, codec, title.
                    val mappedAudio = versionTrackMatch?.audio?.let { matchVersionTrack(it, adjustedSession.audioTracks) }
                    val mappedSubtitle = versionTrackMatch?.subtitle?.let { matchVersionTrack(it, adjustedSession.subtitleTracks) }
                    if (versionTrackMatch != null) {
                        val burnIn = mappedSubtitle?.index?.takeIf { versionTrackMatch.burnIn }
                        val serverAudio = mappedAudio?.index?.takeIf {
                            adjustedSession.isHls && it != adjustedSession.activeAudioStreamIndex
                        }
                        // A burned-in subtitle and a server-converted audio track are part of the
                        // stream itself: ask for this version again with its own stream indexes.
                        if (burnIn != null || serverAudio != null) {
                            loadItem(
                                itemId = adjustedSession.itemId,
                                qualityOverride = quality,
                                resumeOverrideMs = resumeOverrideMs,
                                mediaSourceIdOverride = adjustedSession.mediaSourceId,
                                burnInSubtitleOverride = burnIn,
                                audioStreamIndexOverride = mappedAudio?.index,
                                forceHls = forceHls || serverAudio != null,
                                skipCinemaIntros = true,
                                subtitleSelection = if (burnIn != null) null else mappedSubtitle?.index ?: subtitleChoice
                            )
                            return@onSuccess
                        }
                    }
                    // Another episode of a series: start with the audio / subtitle language last
                    // picked for that series, unless something was asked for explicitly.
                    val seriesChoice = if (!isSameItem && versionTrackMatch == null && !isCinemaIntroClip &&
                        !adjustedSession.isTrailer && !adjustedSession.isLiveTv
                    ) {
                        adjustedSession.seriesId?.takeIf { it.isNotBlank() }?.let { sid ->
                            profile.seriesTrackChoices.firstOrNull { it.seriesId == sid }
                        }
                    } else null
                    val seriesAudioIndex = if (resolvedAudioIndex == null && mappedAudio == null) {
                        seriesChoice?.audioLang?.let { lang -> seriesAudioTrackIndex(adjustedSession, lang) }
                    } else null
                    if (adjustedSession.isHls && seriesAudioIndex != null &&
                        seriesAudioIndex != adjustedSession.activeAudioStreamIndex
                    ) {
                        // The server mixes the audio into the stream: ask for that track instead.
                        val autoplayCount = consecutiveAutoplayedEpisodes
                        loadItem(
                            itemId = adjustedSession.itemId,
                            qualityOverride = quality,
                            resumeOverrideMs = resumeOverrideMs,
                            mediaSourceIdOverride = adjustedSession.mediaSourceId,
                            burnInSubtitleOverride = resolvedBurnIn,
                            audioStreamIndexOverride = seriesAudioIndex,
                            forceHls = true,
                            skipCinemaIntros = true,
                            subtitleSelection = subtitleChoice
                        )
                        // Still the same episode as far as the "Still watching?" count goes.
                        consecutiveAutoplayedEpisodes = autoplayCount
                        return@onSuccess
                    }
                    // Explicit / carried-over audio pick, applied to Direct Play once its tracks are known.
                    val effectiveAudioIndex = resolvedAudioIndex ?: mappedAudio?.index ?: seriesAudioIndex

                    // Reloading the same item (quality / version / audio switch): keep the markers we
                    // already had until the fresh lookups complete.
                    if (previousSession != null && !previousSession.isTrailer && previousSession.itemId == adjustedSession.itemId) {
                        adjustedSession = PlaybackSegments.of(previousSession).applyTo(adjustedSession).copy(
                            nextEpisodeId = previousSession.nextEpisodeId,
                            nextEpisodeTitle = previousSession.nextEpisodeTitle
                        )
                    }
                    // After a remote subtitle download: select the stream that was just added.
                    val downloadedSubtitle = preselectNewSubtitleExcluding?.let { before ->
                        val added = adjustedSession.subtitleTracks.filter { it.index !in before }
                        added.firstOrNull { it.isExternal } ?: added.firstOrNull()
                    }
                    val effectiveSubtitleChoice = downloadedSubtitle?.index ?: mappedSubtitle?.index ?: subtitleChoice
                        ?: seriesChoice?.subtitleLang?.takeIf { resolvedBurnIn == null }
                            ?.let { lang -> seriesSubtitleSelection(adjustedSession, lang) }
                    // The episodes drawer belongs to the previous series: drop it before it can be opened.
                    if (!isSameItem && previousSession?.seriesId != adjustedSession.seriesId) {
                        drawerJob?.cancel()
                        drawerSeasonJob?.cancel()
                        pendingDrawerRequest = null
                        activeSeriesTmdbId = null
                    }
                    _uiState.update {
                        val seriesChanged = !isSameItem && previousSession?.seriesId != adjustedSession.seriesId
                        it.copy(
                            session = adjustedSession,
                            selectedQuality = quality,
                            selectedSpeed = seriesChoice?.speed?.takeIf { s -> s in 0.25f..4f } ?: it.selectedSpeed,
                            selectedMediaSourceId = adjustedSession.mediaSourceId,
                            selectedAudioStreamIndex = effectiveAudioIndex ?: adjustedSession.activeAudioStreamIndex,
                            requestedAudioStreamIndex = effectiveAudioIndex,
                            selectedSubtitleStreamIndex = resolvedBurnIn ?: effectiveSubtitleChoice?.takeIf { idx -> idx >= 0 },
                            preselectedSubtitleStreamIndex = effectiveSubtitleChoice,
                            burnInSubtitleIndex = resolvedBurnIn,
                            videoFrameRateHint = prepared.videoFrameRate,
                            sinkMaxPcmChannels = prepared.maxPcmChannels,
                            drawerSeasons = if (seriesChanged) emptyList() else it.drawerSeasons,
                            drawerEpisodes = if (seriesChanged) emptyList() else it.drawerEpisodes,
                            drawerEpisodesLoading = if (seriesChanged) false else it.drawerEpisodesLoading,
                            isLoading = false
                        )
                    }
                    preparedAdopted = true
                    // A new play session: its subtitle pick hasn't been applied to the tracks yet.
                    subtitlePickApplied = false
                    if (!isCinemaIntroClip) {
                        val entry = QueueEntry(
                            itemId = adjustedSession.itemId,
                            title = adjustedSession.title,
                            mediaSourceId = adjustedSession.mediaSourceId
                        )
                        ownNowPlaying = entry
                        playbackQueueManager.nowPlaying = entry
                    }
                    if (adjustedSession.isLiveTv && !isSameItem) {
                        // TiviMate-style info banner whenever a channel starts, and remember it.
                        showChannelBanner(adjustedSession.itemId)
                        rememberRecentChannel(profile.id, adjustedSession.itemId)
                    }
                    if (adjustedSession.isLiveTv && _uiState.value.liveTvChannels.isEmpty()) {
                        launch(Dispatchers.IO) {
                            val channels = catalogRepository.loadLiveTvChannelsAndPrograms(activeUserId)
                            if (channels.isNotEmpty()) {
                                _uiState.update { it.copy(liveTvChannels = channels) }
                            }
                        }
                    }
                    val playSessionId = adjustedSession.playSessionId
                    syncPlayManager.localPlayingItemId = SyncPlayManager.normalizeId(adjustedSession.itemId)
                    // Watch Together runs on the home server, which only knows its own items.
                    val onHomeServer = com.seerflix.tv.core.model.ServerScopedId.isHome(adjustedSession.itemId)
                    if (!isSameItem && !fromSyncPlay && !isCinemaIntroClip && syncPlayManager.isActive && onHomeServer) {
                        // Watching together: make this the group's item; the server then tells every
                        // member (us included) to load it and starts playback once all are ready.
                        launch {
                            syncPlayManager.startQueue(adjustedSession.itemId, adjustedSession.resumeTicks)
                        }
                    }
                    prepared.segments?.let { deferred ->
                        launch {
                            val segments = deferred.await() ?: return@launch
                            updateSessionIfCurrent(playSessionId) { segments.applyTo(it) }
                        }
                    }
                    prepared.nextEpisode?.let { deferred ->
                        launch {
                            val lookup = deferred.await() ?: return@launch
                            updateSessionIfCurrent(playSessionId) { it.withNextEpisode(lookup.next) }
                        }
                    }
                    if (!adjustedSession.seriesId.isNullOrBlank()) {
                        scheduleDrawerLoad(adjustedSession.seriesId, adjustedSession.seasonId)
                    }
                    if (profile.assSubtitleMode == AssSubtitleMode.STYLED && resolvedBurnIn == null && !keepAssOverlay) {
                        val selectedSub = when {
                            effectiveSubtitleChoice == PlayerTrackSelection.SUBTITLE_OFF -> null
                            effectiveSubtitleChoice != null ->
                                adjustedSession.subtitleTracks.firstOrNull { it.index == effectiveSubtitleChoice }
                            profile.subtitleSelectionMode == SubtitleSelectionMode.NONE ||
                                _uiState.value.preferredSubtitleLang == "off" -> null
                            else -> {
                                val activeAudio = adjustedSession.audioTracks.firstOrNull {
                                    it.index == (effectiveAudioIndex ?: adjustedSession.activeAudioStreamIndex)
                                } ?: adjustedSession.audioTracks.firstOrNull { it.isDefault } ?: adjustedSession.audioTracks.firstOrNull()
                                SubtitleTrackSelector.selectSubtitleTrack(
                                    mode = profile.subtitleSelectionMode,
                                    preferredSubtitleLang = _uiState.value.preferredSubtitleLang,
                                    preferredAudioLang = _uiState.value.preferredAudioLang,
                                    activeAudioLang = activeAudio?.language,
                                    subtitleTracks = adjustedSession.subtitleTracks
                                )
                            }
                        }
                        // Only the selected track itself goes to the styled overlay: an ASS overlay
                        // loaded for a different (e.g. SRT) selection would hide that subtitle.
                        if (selectedSub != null && isAssCodec(selectedSub.codec)) {
                            adjustedSession.externalSubtitleFiles.firstOrNull { it.index == selectedSub.index }?.let { ext ->
                                loadAssSubtitleFile(ext)
                            }
                        }
                    }
                }
                .onFailure { err ->
                    if (isCinemaIntroClip && executeCinemaIntroStep(cinemaIntroQueue.advance())) {
                        // A pre-roll that can't be played is skipped, not shown as an error.
                        return@onFailure
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            // A different item failed: drop the previous episode's session so the
                            // External Player button and Retry don't act on the old episode.
                            session = if (isSameItem) it.session else null,
                            errorMessage = UnifiedCatalogRepository.formatHttpError(err, strings.playerInitFailed)
                        )
                    }
                }
        }
    }

    /**
     * The track of another version (file) of the same title that is the same as [wanted]: same
     * language and forced flag, then the closest codec / title / channels. Null when there is none
     * (the choice is then dropped instead of pointing at an unrelated stream).
     */
    private fun matchVersionTrack(wanted: TrackOption, candidates: List<TrackOption>): TrackOption? {
        val wantedLang = SubtitleTrackSelector.normalizeLanguage(wanted.language)
        return candidates
            .filter { SubtitleTrackSelector.normalizeLanguage(it.language) == wantedLang && it.isForced == wanted.isForced }
            .maxByOrNull { c ->
                var score = 0
                if (c.codec != null && c.codec.equals(wanted.codec, ignoreCase = true)) score += 4
                if (c.label.equals(wanted.label, ignoreCase = true)) score += 3
                if (c.channels != null && c.channels == wanted.channels) score += 2
                if (c.isHearingImpaired == wanted.isHearingImpaired) score += 2
                if (c.isExternal == wanted.isExternal) score += 1
                score
            }
    }

    private fun isAssCodec(codec: String?): Boolean =
        codec.equals("ass", ignoreCase = true) || codec.equals("ssa", ignoreCase = true)

    /** Shows [message] in the player HUD and clears it after [durationMs] (unless replaced). */
    private fun showFeedback(message: String, durationMs: Long = FEEDBACK_MS) {
        feedbackJob?.cancel()
        _uiState.update { it.copy(feedbackMessage = message) }
        feedbackJob = viewModelScope.launch {
            delay(durationMs)
            _uiState.update { if (it.feedbackMessage == message) it.copy(feedbackMessage = null) else it }
        }
    }

    /** Applies late-arriving playback data only if [playSessionId] is still the active session. */
    private fun updateSessionIfCurrent(
        playSessionId: String,
        transform: (PlaybackSessionData) -> PlaybackSessionData
    ) {
        _uiState.update { state ->
            val current = state.session
            if (current != null && current.playSessionId == playSessionId) {
                state.copy(session = transform(current))
            } else {
                state
            }
        }
    }

    private fun PlaybackSessionData.withNextEpisode(next: NextEpisodeInfo?): PlaybackSessionData =
        copy(nextEpisodeId = next?.id, nextEpisodeTitle = next?.title)

    /**
     * Reads [profile]'s watch-time limit and bedtime. True when it can't watch right now; the
     * player then shows why instead of playing.
     */
    private fun blockedByWatchTimeRules(
        profile: com.seerflix.tv.core.model.UserProfile,
        announceTimeLeft: Boolean
    ): Boolean {
        val block = watchTime.start(profile)
        if (block == null) {
            if (_uiState.value.watchTimeBlocked) _uiState.update { it.copy(watchTimeBlocked = false) }
            val left = watchTime.minutesLeftToday
            if (announceTimeLeft && left != null) {
                showFeedback(strings.watchTimeLeftToday.format(WatchTimeRules.formatDuration(left, strings)), 6_000L)
            }
            return false
        }
        showWatchTimeBlock(block)
        return true
    }

    private fun showWatchTimeBlock(block: WatchTimeRules.Block) {
        cancelAutoplayNext()
        _uiState.update {
            it.copy(
                isLoading = false,
                errorMessage = com.seerflix.tv.core.player.WatchTimeTracker.message(block, strings),
                watchTimeBlocked = true
            )
        }
        val profileId = watchTime.currentProfileId ?: return
        viewModelScope.launch {
            val canGrant = runCatching { watchTimeGrantor.canGrant(profileId) }.getOrDefault(false)
            _uiState.update { it.copy(watchTimeCanGrant = canGrant) }
        }
    }

    /** A parent's PIN on the time's-up screen: [minutes] more, then playback picks up again. */
    suspend fun grantMoreWatchTime(pin: String, minutes: Int, positionMs: Long): com.seerflix.tv.core.player.WatchTimeGrantor.Result {
        val profileId = watchTime.currentProfileId ?: return com.seerflix.tv.core.player.WatchTimeGrantor.Result.WrongPin
        val result = watchTimeGrantor.grant(profileId, pin, minutes)
        if (result == com.seerflix.tv.core.player.WatchTimeGrantor.Result.Granted) retryPlayback(positionMs)
        return result
    }

    /** [elapsedMs] more of playback (from the player while it plays); stops once time is up. */
    fun addWatchTime(elapsedMs: Long) {
        val block = watchTime.add(elapsedMs)
        if (block == null) {
            watchTime.takeEndingSoonWarning()?.let { left ->
                showFeedback(strings.watchTimeEndingSoon.format(WatchTimeRules.formatDuration(left, strings)), 8_000L)
            }
            return
        }
        if (!_uiState.value.watchTimeBlocked) showWatchTimeBlock(block)
    }

    fun retryPlayback(currentPosMs: Long = 0L) {
        val currentSession = _uiState.value.session
        if (!trailerYoutubeKey.isNullOrBlank() || !localTrailerId.isNullOrBlank()) {
            // A cached YouTube stream URL may have expired (403) — resolve a fresh one.
            trailerResolver.evict(trailerYoutubeKey)
            loadTrailer(trailerTitle ?: strings.actionTrailer, localTrailerId, trailerYoutubeKey)
        } else {
            // A failed pre-roll is skipped (reloading it as a normal item would drop the intro
            // queue and report / mark the clip as played).
            if (requestedIsCinemaIntroClip && executeCinemaIntroStep(cinemaIntroQueue.advance())) return
            val retryId = requestedItemId ?: currentSession?.itemId ?: initialItemId
            // The failed session was reported as started once playback got going; stop it so its
            // server transcode doesn't keep running next to the retry's. (Not at 0: that would
            // wipe the resume point of a session that never really played.)
            if (currentPosMs > 0L && currentSession?.itemId == retryId) reportStopped(currentPosMs)
            loadItem(
                itemId = retryId,
                qualityOverride = _uiState.value.selectedQuality,
                resumeOverrideMs = currentPosMs.takeIf { it > 0L && currentSession?.itemId == retryId },
                // The movie after its intros: don't play the intros again.
                skipCinemaIntros = requestedSkipCinemaIntros && !requestedIsCinemaIntroClip
            )
        }
    }

    /**
     * Falls back from a DirectPlay stream whose audio could not be decoded or output by the HDMI
     * sink to a server-side audio-only HLS DirectStream (`-c:v copy` + AAC audio). Runs at most
     * once per item/media source so it can never loop.
     */
    fun fallbackToServerAudioTranscode(currentPosMs: Long): Boolean {
        val session = _uiState.value.session ?: return false
        if (session.isTrailer || session.isCinemaIntro) return false
        val key = "${session.itemId}|${session.mediaSourceId}"
        if (audioTranscodeFallbackKey == key) return false
        audioTranscodeFallbackKey = key
        reportStopped(currentPosMs)
        loadItem(
            itemId = session.itemId,
            resumeOverrideMs = currentPosMs.takeIf { it > 0L },
            forceHls = true,
            forceServerAudioTranscode = true
        )
        return true
    }

    /**
     * The channel's provider URL didn't play (or kept dropping): stream it through Jellyfin, for
     * this channel, from now on in this run.
     */
    fun fallbackDirectLiveToServer(currentPosMs: Long) {
        val session = _uiState.value.session ?: return
        if (!session.isDirectLive || _uiState.value.isLoading) return
        playbackManager.markDirectLiveFailed(session.itemId)
        reportStopped(currentPosMs)
        loadItem(
            itemId = session.itemId,
            resumeOverrideMs = 0L,
            skipCinemaIntros = true
        )
    }

    /**
     * A Jellyfin-relayed Live TV stream that stopped and didn't come back on its URL: the server
     * most likely ended the transcode / live stream. Closes this play session (freeing the tuner)
     * and opens the channel again with a new one.
     */
    fun reopenLiveStream(currentPosMs: Long, reportState: PlaybackReportState? = null) {
        val session = _uiState.value.session ?: return
        if (!session.isLiveTv || _uiState.value.isLoading) return
        reportStopped(currentPosMs, reportState)
        loadItem(
            itemId = session.itemId,
            resumeOverrideMs = 0L,
            skipCinemaIntros = true
        )
    }

    fun onPlaybackError(errorDetail: String?, currentPosMs: Long) {
        val currentState = _uiState.value
        val session = currentState.session ?: return
        if (session.isDirectLive) {
            fallbackDirectLiveToServer(currentPosMs)
            return
        }
        if (session.isCinemaIntro && executeCinemaIntroStep(cinemaIntroQueue.advance())) {
            // A pre-roll that fails to play is skipped: on to the next intro or the movie.
            return
        }
        if (!session.isTrailer && !session.isCinemaIntro && !session.isHls && currentState.selectedQuality == QualityPreset.AUTO) {
            val fallbackQuality = if (session.resolutionLabel?.contains("4K", ignoreCase = true) == true) {
                QualityPreset.UHD_4K
            } else {
                QualityPreset.HD_1080P
            }
            reportStopped(currentPosMs)
            qualityPinnedByError = true
            loadItem(
                itemId = session.itemId,
                qualityOverride = fallbackQuality,
                resumeOverrideMs = currentPosMs.takeIf { it > 0L }
            )
            showFeedback(strings.playerTranscodeFallback.format(fallbackQuality.label), 4000L)
        } else {
            val detail = errorDetail?.takeIf { it.isNotBlank() } ?: strings.playerStreamError
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = UnifiedCatalogRepository.formatHttpError(
                        IllegalStateException(detail),
                        strings.playerPlaybackError.format(detail)
                    )
                )
            }
        }
    }

    private fun autoLoadMatchingAssTrack(session: PlaybackSessionData, preferredLang: String?) {
        val assFiles = session.externalSubtitleFiles.filter {
            it.codec.equals("ass", ignoreCase = true) || it.codec.equals("ssa", ignoreCase = true)
        }
        if (assFiles.isEmpty()) return
        val lang = preferredLang?.takeIf { it.isNotBlank() }
        val preferredMatch = if (lang != null) {
            // A preferred language with no matching track: don't force a foreign-language track on.
            assFiles.firstOrNull { it.language?.equals(lang, ignoreCase = true) == true } ?: return
        } else {
            assFiles.firstOrNull() ?: return
        }
        loadAssSubtitleFile(preferredMatch)
    }

    private fun loadAssSubtitleFile(extFile: ExternalSubtitleFile) {
        assLoadJob?.cancel()
        assLoadJob = viewModelScope.launch {
            val cues = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder().url(extFile.url).build()
                    mediaHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use emptyList<AssCue>()
                        val body = resp.body ?: return@use emptyList<AssCue>()
                        val contentLen = body.contentLength()
                        if (contentLen > MAX_ASS_SUBTITLE_BYTES) return@use emptyList<AssCue>()
                        val buffer = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        var total = 0L
                        body.byteStream().use { input ->
                            while (true) {
                                val read = input.read(chunk)
                                if (read <= 0) break
                                total += read
                                if (total > MAX_ASS_SUBTITLE_BYTES) return@use emptyList<AssCue>()
                                buffer.write(chunk, 0, read)
                            }
                        }
                        AssSubtitleParser.parse(buffer.toString(Charsets.UTF_8.name()))
                    }
                }.getOrDefault(emptyList())
            }
            _uiState.update {
                it.copy(
                    activeAssCues = cues,
                    activeAssSubtitleIndex = if (cues.isNotEmpty()) extFile.index else null
                )
            }
        }
    }

    fun selectExternalAssTrack(extFile: ExternalSubtitleFile?, currentPosMs: Long) {
        val session = _uiState.value.session ?: return
        if (extFile == null) {
            assLoadJob?.cancel()
            val wasBurnIn = _uiState.value.burnInSubtitleIndex != null
            _uiState.update {
                it.copy(activeAssCues = emptyList(), activeAssSubtitleIndex = null, burnInSubtitleIndex = null)
            }
            if (wasBurnIn) {
                reportStopped(currentPosMs)
                loadItem(
                    session.itemId,
                    resumeOverrideMs = currentPosMs,
                    burnInSubtitleOverride = null,
                    subtitleSelection = PlayerTrackSelection.SUBTITLE_OFF
                )
            }
            return
        }
        if (_uiState.value.assSubtitleMode == AssSubtitleMode.BURN_IN) {
            reportStopped(currentPosMs)
            loadItem(session.itemId, resumeOverrideMs = currentPosMs, burnInSubtitleOverride = extFile.index)
        } else {
            loadAssSubtitleFile(extFile)
        }
    }

    fun setAssSubtitleMode(mode: AssSubtitleMode, currentPosMs: Long) {
        val session = _uiState.value.session
        // The styled track in use, so the new mode keeps showing the same subtitle.
        val previousAssIndex = _uiState.value.activeAssSubtitleIndex
        if (mode != AssSubtitleMode.STYLED) assLoadJob?.cancel()
        _uiState.update {
            it.copy(
                assSubtitleMode = mode,
                activeAssCues = if (mode != AssSubtitleMode.STYLED) emptyList() else it.activeAssCues,
                activeAssSubtitleIndex = if (mode != AssSubtitleMode.STYLED) null else it.activeAssSubtitleIndex
            )
        }
        viewModelScope.launch {
            authRepository.updatePlaybackPreferences(assSubtitleMode = mode)
            if (session == null || session.isTrailer) return@launch
            applyAssSubtitleMode(session, mode, currentPosMs, previousAssIndex)
        }
    }

    private fun applyAssSubtitleMode(
        session: PlaybackSessionData,
        mode: AssSubtitleMode,
        currentPosMs: Long,
        previousAssIndex: Int?
    ) {
        val firstAss = session.externalSubtitleFiles.firstOrNull { isAssCodec(it.codec) }
        val burnIn = _uiState.value.burnInSubtitleIndex
        when (mode) {
            AssSubtitleMode.BURN_IN -> {
                val idx = previousAssIndex ?: firstAss?.index
                if (idx != null) {
                    reportStopped(currentPosMs)
                    loadItem(session.itemId, resumeOverrideMs = currentPosMs, burnInSubtitleOverride = idx)
                }
            }
            AssSubtitleMode.STYLED -> {
                if (burnIn != null) {
                    reportStopped(currentPosMs)
                    // The burned-in track comes back as the styled overlay (if it is ASS/SSA).
                    loadItem(
                        session.itemId,
                        resumeOverrideMs = currentPosMs,
                        burnInSubtitleOverride = null,
                        subtitleSelection = burnIn
                    )
                } else {
                    autoLoadMatchingAssTrack(session, _uiState.value.preferredSubtitleLang)
                }
            }
            AssSubtitleMode.PLAIN -> {
                // ASS/SSA files are only side-loaded into ExoPlayer as plain text tracks when the
                // media item is built in PLAIN mode, so the item has to be reloaded for them to appear.
                if (burnIn != null || firstAss != null) {
                    reportStopped(currentPosMs)
                    val keepTrack = previousAssIndex ?: burnIn
                    loadItem(
                        session.itemId,
                        resumeOverrideMs = currentPosMs,
                        burnInSubtitleOverride = null,
                        subtitleSelection = keepTrack ?: KEEP_SUBTITLE
                    )
                }
            }
        }
    }

    fun switchMediaSource(mediaSourceId: String, currentPosMs: Long) {
        val state = _uiState.value
        val session = state.session ?: return
        if (session.isTrailer || mediaSourceId == session.mediaSourceId) return
        // A version that lives on another server is a different item there: from here on that
        // copy is what plays (and what progress is reported for).
        val otherCopyId = session.mediaSources.firstOrNull { it.id == mediaSourceId }?.itemId
        // Stream indexes belong to this version's file: the new version gets the same tracks by
        // what they are (loadItem maps them once its streams are known), never by index.
        val pickedSubtitleIndex = if (subtitlePickApplied) {
            state.selectedSubtitleStreamIndex
        } else {
            state.preselectedSubtitleStreamIndex?.takeIf { it >= 0 }
        }
        val currentSubtitleIndex = state.burnInSubtitleIndex ?: state.activeAssSubtitleIndex ?: pickedSubtitleIndex
        val subtitlesOff = currentSubtitleIndex == null &&
            (subtitlePickApplied || state.preselectedSubtitleStreamIndex == PlayerTrackSelection.SUBTITLE_OFF)
        // Audio only when it was picked (otherwise the new version's own default plays).
        val pickedAudioIndex = state.requestedAudioStreamIndex
            ?: state.selectedAudioStreamIndex?.takeIf { it != session.activeAudioStreamIndex }
        val trackMatch = VersionTrackMatch(
            audio = pickedAudioIndex?.let { idx -> session.audioTracks.firstOrNull { it.index == idx } },
            subtitle = currentSubtitleIndex?.let { idx -> session.subtitleTracks.firstOrNull { it.index == idx } },
            burnIn = state.burnInSubtitleIndex != null
        )
        reportStopped(currentPosMs)
        // Same title, so it keeps its place in the queue (loadItem would otherwise clear it).
        if (otherCopyId != null) playbackQueueManager.replaceCurrentItemId(otherCopyId, expectedCurrentId = session.itemId)
        loadItem(
            itemId = otherCopyId ?: session.itemId,
            mediaSourceIdOverride = mediaSourceId,
            resumeOverrideMs = currentPosMs,
            burnInSubtitleOverride = null,
            audioStreamIndexOverride = null,
            // Off stays off; no match on the new version falls back to the profile's choice.
            subtitleSelection = if (subtitlesOff) PlayerTrackSelection.SUBTITLE_OFF else null,
            skipCinemaIntros = true,
            versionTrackMatch = trackMatch
        )
    }

    fun toggleAudioPassthrough(currentPosMs: Long) {
        val next = !_uiState.value.audioPassthroughEnabled
        _uiState.update { it.copy(audioPassthroughEnabled = next) }
        viewModelScope.launch {
            authRepository.updatePlaybackPreferences(audioPassthroughEnabled = next)
            val session = _uiState.value.session
            if (session != null && !session.isTrailer) {
                reportStopped(currentPosMs)
                loadItem(session.itemId, resumeOverrideMs = currentPosMs)
            }
        }
    }

    fun toggleStereoDownmix(currentPosMs: Long) {
        val next = !_uiState.value.stereoDownmixEnabled
        _uiState.update { it.copy(stereoDownmixEnabled = next) }
        viewModelScope.launch {
            authRepository.updatePlaybackPreferences(stereoDownmixEnabled = next)
            val session = _uiState.value.session
            if (session != null && !session.isTrailer) {
                reportStopped(currentPosMs)
                loadItem(session.itemId, resumeOverrideMs = currentPosMs)
            }
        }
    }

    /**
     * Hands the current item to an external player. With [launchForResult] (an activity-result
     * launcher) the player is started for a result, so the position it returns
     * ([onExternalPlayerResult]) becomes the Jellyfin resume point instead of the hand-off point.
     */
    fun openInExternalPlayer(
        context: Context,
        currentPosMs: Long,
        launchForResult: ((Intent) -> Unit)? = null
    ) {
        val session = _uiState.value.session ?: return
        reportStopped(currentPosMs)
        val streamUrl = session.directPlayUrl ?: session.streamUrl
        val launched = if (launchForResult != null) {
            val intent = ExternalPlayerHelper.buildLaunchIntent(
                context = context,
                streamUrl = streamUrl,
                title = session.title,
                positionMs = currentPosMs,
                externalSubtitles = session.externalSubtitleFiles,
                chooserTitle = strings.playerOpenWithExternal,
                forResult = true
            )
            runCatching { launchForResult(intent) }.isSuccess
        } else {
            ExternalPlayerHelper.launchExternalPlayer(
                context = context,
                streamUrl = streamUrl,
                title = session.title,
                positionMs = currentPosMs,
                externalSubtitles = session.externalSubtitleFiles,
                chooserTitle = strings.playerOpenWithExternal
            )
        }
        if (!launched) {
            // Playback goes on here: report this session as playing again (the hand-off already
            // reported it stopped, after which the server-side reporting drops its progress).
            if (stoppedPlaySessionId == session.playSessionId) {
                stoppedPlaySessionId = null
                reportStart(currentPosMs)
            }
            showFeedback(strings.detailsNoExternalPlayer)
        } else {
            externalHandoffPlaySessionId = session.playSessionId
        }
    }

    /**
     * The external player closed. MX Player / Just Player return "position", VLC "extra_position":
     * that position is reported as the session's stop (the hand-off already reported one at the
     * hand-off point, which would otherwise stay the resume point) and returned so playback here
     * continues from it. Null when the player returned none (e.g. Kodi) — nothing changes then.
     */
    fun onExternalPlayerResult(data: Intent?): Long? {
        val session = _uiState.value.session ?: return null
        if (session.isLiveTv || externalHandoffPlaySessionId != session.playSessionId) return null
        val positionMs = ExternalPlayerHelper.resultPositionMs(data, runtimeMs = session.runtimeTicks / 10_000L)
            ?: return null
        if (!session.isTrailer && !session.isCinemaIntro) {
            playbackManager.reportStoppedDetached(session, positionMs * 10_000L, buildDefaultReportState(null))
        }
        return positionMs
    }

    /** In a SyncPlay group play/pause are requests to the group, applied when the server says so. */
    fun isSyncPlayActive(): Boolean = syncPlayManager.isActive

    fun requestGroupPause() {
        viewModelScope.launch { syncPlayManager.requestPause() }
    }

    fun requestGroupUnpause() {
        viewModelScope.launch { syncPlayManager.requestUnpause() }
    }

    fun notifySyncPlaySeek(positionMs: Long) {
        if (!syncPlayManager.isActive) return
        viewModelScope.launch { syncPlayManager.requestSeek(positionMs.coerceAtLeast(0L) * 10_000L) }
    }

    fun reportSyncPlayState(ready: Boolean, positionMs: Long, isPlaying: Boolean) {
        if (!syncPlayManager.isActive) return
        val ticks = positionMs.coerceAtLeast(0L) * 10_000L
        viewModelScope.launch {
            if (ready) syncPlayManager.reportReady(ticks, isPlaying) else syncPlayManager.reportBuffering(ticks, isPlaying)
        }
    }

    fun isCurrentItem(itemId: String): Boolean {
        val current = _uiState.value.session?.itemId ?: return false
        return SyncPlayManager.normalizeId(current) == SyncPlayManager.normalizeId(itemId)
    }

    override fun onCleared() {
        watchTime.flush()
        // Safety net: a live stream still open for the current session is closed (no-op when its
        // stop was already reported, which is the normal exit path).
        _uiState.value.session?.let { playbackManager.releaseUnusedPlaySession(it.playSessionId) }
        syncPlayManager.localPlayingItemId = null
        // The next player (remote Play Now) may already have published its own entry.
        if (playbackQueueManager.nowPlaying === ownNowPlaying) playbackQueueManager.nowPlaying = null
        super.onCleared()
    }

    /**
     * The drawer pulls full series details (seasons, possibly TMDB metadata); doing that while the
     * stream starts competes with it for network and CPU on low-end sticks, so it is deferred.
     */
    private fun scheduleDrawerLoad(seriesId: String, currentSeasonId: String?) {
        drawerJob?.cancel()
        pendingDrawerRequest = seriesId to currentSeasonId
        drawerJob = viewModelScope.launch {
            delay(DRAWER_PRELOAD_DELAY_MS)
            loadPendingDrawer()
        }
    }

    /** Loads the episodes drawer right away if it hasn't been loaded yet (called when it opens). */
    fun ensureDrawerLoaded() {
        if (pendingDrawerRequest == null) return
        drawerJob?.cancel()
        drawerJob = viewModelScope.launch { loadPendingDrawer() }
    }

    private suspend fun loadPendingDrawer() {
        val (seriesId, currentSeasonId) = pendingDrawerRequest ?: return
        pendingDrawerRequest = null
        _uiState.update { it.copy(drawerEpisodesLoading = true) }
        val details = catalogRepository.loadFullDetails(
            userId = activeUserId,
            tmdbId = null,
            jellyfinId = seriesId,
            mediaType = MediaType.SERIES
        ).getOrNull()
        // The queue / autoplay moved to another series while this loaded.
        if (_uiState.value.session?.seriesId != seriesId) return
        if (details == null) {
            _uiState.update { it.copy(drawerEpisodesLoading = false) }
            return
        }
        activeSeriesTmdbId = details.tmdbId
        val targetSeason = details.seasons.firstOrNull { it.jellyfinSeasonId == currentSeasonId }?.seasonNumber
            ?: details.seasons.firstOrNull()?.seasonNumber
            ?: 1
        _uiState.update {
            it.copy(
                drawerSeasons = details.seasons,
                drawerSelectedSeason = targetSeason
            )
        }
        selectDrawerSeason(targetSeason)
    }

    fun selectDrawerSeason(seasonNumber: Int) {
        val seriesId = _uiState.value.session?.seriesId ?: return
        val season = _uiState.value.drawerSeasons.firstOrNull { it.seasonNumber == seasonNumber }
        drawerSeasonJob?.cancel()
        drawerSeasonJob = viewModelScope.launch {
            _uiState.update { it.copy(drawerSelectedSeason = seasonNumber, drawerEpisodesLoading = true) }
            val eps = catalogRepository.loadSeasonEpisodes(
                userId = activeUserId,
                tmdbId = activeSeriesTmdbId,
                jellyfinSeriesId = seriesId,
                jellyfinSeasonId = season?.jellyfinSeasonId,
                seasonNumber = seasonNumber
            )
            // Another series started meanwhile: these episodes belong to the previous one.
            if (_uiState.value.session?.seriesId != seriesId) return@launch
            _uiState.update { it.copy(drawerEpisodes = eps, drawerEpisodesLoading = false) }
        }
    }

    fun selectQuality(preset: QualityPreset, currentPosMs: Long) {
        val session = _uiState.value.session ?: return
        if (session.isTrailer || preset == _uiState.value.selectedQuality) return
        reportStopped(currentPosMs)
        loadItem(session.itemId, qualityOverride = preset, resumeOverrideMs = currentPosMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        _uiState.update { it.copy(selectedSpeed = speed) }
        // Remembered per series, so a show watched at 1.25x starts at 1.25x next time.
        rememberSeriesTrackPick(speed = speed)
    }

    fun selectServerAudioTrack(audioStreamIndex: Int, currentPosMs: Long, forceHls: Boolean = false) {
        val session = _uiState.value.session ?: return
        if (session.isTrailer) return
        reportStopped(currentPosMs)
        loadItem(
            itemId = session.itemId,
            resumeOverrideMs = currentPosMs,
            audioStreamIndexOverride = audioStreamIndex,
            forceHls = forceHls || session.isHls
        )
    }

    /**
     * Burns [subtitleIndex] in on the server, or (null) stops burning in; [textSubtitleIndex] is
     * then the subtitle to show instead: a Jellyfin index, [PlayerTrackSelection.SUBTITLE_OFF], or
     * null for the profile's automatic choice.
     */
    fun selectBurnInSubtitleTrack(
        subtitleIndex: Int?,
        currentPosMs: Long,
        textSubtitleIndex: Int? = PlayerTrackSelection.SUBTITLE_OFF
    ) {
        val session = _uiState.value.session ?: return
        if (session.isTrailer) return
        assLoadJob?.cancel()
        _uiState.update { it.copy(activeAssCues = emptyList(), activeAssSubtitleIndex = null) }
        if (subtitleIndex == _uiState.value.burnInSubtitleIndex) return
        reportStopped(currentPosMs)
        loadItem(
            itemId = session.itemId,
            resumeOverrideMs = currentPosMs,
            burnInSubtitleOverride = subtitleIndex,
            subtitleSelection = if (subtitleIndex == null) textSubtitleIndex else KEEP_SUBTITLE
        )
    }

    fun updateActiveTrackIndexes(audioIndex: Int?, subtitleIndex: Int?) {
        _uiState.update {
            it.copy(
                selectedAudioStreamIndex = audioIndex ?: it.selectedAudioStreamIndex,
                selectedSubtitleStreamIndex = subtitleIndex
            )
        }
    }

    fun setVideoResizeMode(mode: VideoResizeMode) {
        _uiState.update { it.copy(videoResizeMode = mode) }
    }

    fun adjustAudioOffset(deltaMs: Long) {
        _uiState.update {
            val next = (it.audioOffsetMs + deltaMs).coerceIn(-AudioDelayProcessor.MAX_OFFSET_MS, AudioDelayProcessor.MAX_OFFSET_MS)
            it.copy(audioOffsetMs = next)
        }
    }

    fun resetAudioOffset() {
        _uiState.update { it.copy(audioOffsetMs = 0L) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        val nowMs = System.currentTimeMillis()
        val session = _uiState.value.session
        val endMs = if (option == SleepTimerOption.END_OF_VIDEO && session?.isLiveTv == true) {
            // Live TV never ends, so stop when the programme on now does (from the guide).
            _uiState.value.liveTvChannels.firstOrNull { it.id == session.itemId }
                ?.let { com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(it, nowMs).first }
                ?.endMs?.takeIf { it > nowMs }
        } else {
            option.minutes?.takeIf { it > 0 }?.let { mins -> nowMs + mins * 60_000L }
        }
        _uiState.update { it.copy(sleepTimerOption = option, sleepTimerEndMs = endMs) }
    }

    fun clearSleepTimer() {
        _uiState.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerEndMs = null) }
    }

    /**
     * "Still watching?" answered yes: only now does the queue move on and the current session get
     * reported stopped (at [currentPosMs]), then the held item plays.
     */
    fun confirmStillWatching(currentPosMs: Long, reportState: PlaybackReportState? = null) {
        val nextId = _uiState.value.pendingStillWatchingNextId
        consecutiveAutoplayedEpisodes = 0
        _uiState.update {
            it.copy(
                showStillWatchingPrompt = false,
                pendingStillWatchingNextId = null,
                pendingStillWatchingNextTitle = null
            )
        }
        if (nextId.isNullOrBlank()) return
        val upcoming = playbackQueueManager.state.value.nextEntry?.itemId ?: _uiState.value.session?.nextEpisodeId
        if (upcoming == nextId) {
            advanceToNext(currentPosMs, reportState, isAutoplayAdvance = false)
        } else {
            // The queue changed while the prompt was up: play what the prompt named.
            reportStopped(currentPosMs, reportState)
            loadItem(nextId)
        }
    }

    /**
     * "Still watching?" declined: nothing moved while it was up, so the held item is still next
     * in the queue (Up Next / Play Now) and the current session keeps reporting until exit.
     */
    fun dismissStillWatching() {
        _uiState.update {
            it.copy(
                showStillWatchingPrompt = false,
                pendingStillWatchingNextId = null,
                pendingStillWatchingNextTitle = null,
                autoplayCancelled = true
            )
        }
    }

    fun adjustSubtitleOffset(deltaMs: Long) {
        _uiState.update {
            val next = (it.subtitleOffsetMs + deltaMs).coerceIn(-60_000L, 60_000L)
            it.copy(subtitleOffsetMs = next)
        }
    }

    fun resetSubtitleOffset() {
        _uiState.update { it.copy(subtitleOffsetMs = 0L) }
    }

    fun toggleAutoSkipIntro() {
        val next = !_uiState.value.autoSkipIntro
        _uiState.update { it.copy(autoSkipIntro = next) }
        viewModelScope.launch {
            authRepository.updatePlaybackPreferences(autoSkipIntro = next)
        }
    }

    private var postPlayJob: Job? = null

    /**
     * Loads playable "More Like This" titles for the movie playing now, once per item. Only titles
     * the server has (and this profile may play) are offered; unwatched ones first.
     */
    fun loadPostPlay() {
        val session = _uiState.value.session ?: return
        if (_uiState.value.postPlayForItemId == session.itemId || postPlayJob?.isActive == true) return
        val itemId = session.itemId
        postPlayJob = viewModelScope.launch {
            val profile = authRepository.activeProfileFlow.first()
            val recommendations = com.seerflix.tv.core.player.runCatchingCancellable {
                catalogRepository.loadRecommendations(
                    userId = activeUserId,
                    tmdbId = null,
                    jellyfinId = itemId,
                    mediaType = MediaType.MOVIE,
                    activeProfile = profile
                )
            }.getOrDefault(emptyList())
            val playable = recommendations
                .filter { it.jellyfinId != null && it.jellyfinId != itemId && it.mediaType == MediaType.MOVIE && it.userLikes != false }
                .distinctBy { it.jellyfinId }
                .sortedBy { it.isWatched }
                .take(POST_PLAY_MAX_ITEMS)
            _uiState.update {
                if (it.session?.itemId == itemId) it.copy(postPlayItems = playable, postPlayForItemId = itemId) else it
            }
        }
    }

    /** Starts a "More Like This" title from the post-play screen. */
    fun playPostPlayItem(
        item: com.seerflix.tv.core.model.UnifiedMediaItem,
        currentPosMs: Long,
        reportState: PlaybackReportState? = null
    ) {
        val id = item.jellyfinId ?: return
        reportStopped(currentPosMs, reportState)
        loadItem(id)
    }

    fun toggleAutoSkipCommercials() {
        val next = !_uiState.value.autoSkipCommercials
        _uiState.update { it.copy(autoSkipCommercials = next) }
        viewModelScope.launch {
            val profile = authRepository.activeProfileFlow.first() ?: return@launch
            authRepository.updateProfile(profile.id) { it.copy(autoSkipCommercials = next) }
        }
    }

    /** Night mode is on only because of the automatic night-time setting (not saved as on). */
    private var nightModeOnByClock = false

    fun toggleNightMode() {
        val next = !_uiState.value.nightModeEnabled
        _uiState.update { it.copy(nightModeEnabled = next) }
        if (nightModeOnByClock) {
            // Switched off over the automatic setting: for this session only.
            nightModeOnByClock = false
            return
        }
        viewModelScope.launch {
            authRepository.updatePlaybackPreferences(nightModeEnabled = next)
        }
    }

    fun toggleAutoSkipRecap() {
        val next = !_uiState.value.autoSkipRecap
        _uiState.update { it.copy(autoSkipRecap = next) }
        viewModelScope.launch {
            authRepository.updatePlaybackPreferences(autoSkipRecap = next)
        }
    }

    fun setFrameRateMatchMode(mode: FrameRateMatchMode) {
        _uiState.update { it.copy(frameRateMatchMode = mode) }
        viewModelScope.launch {
            authRepository.updatePlaybackPreferences(frameRateMatchMode = mode)
        }
    }

    fun searchRemoteSubtitles(language: String = _uiState.value.remoteSubtitleLanguage) {
        val session = _uiState.value.session ?: return
        if (session.isTrailer) return
        remoteSubtitleSearchJob?.cancel()
        remoteSubtitleSearchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    remoteSubtitleLanguage = language,
                    remoteSubtitlesLoading = true,
                    subtitleSearchMessage = null
                )
            }
            val result = playbackManager.searchRemoteSubtitles(session.itemId, language)
            // The player moved on to another item meanwhile: these results are for the old one.
            if (_uiState.value.session?.itemId != session.itemId) return@launch
            result
                .onSuccess { results ->
                    _uiState.update {
                        it.copy(
                            remoteSubtitles = results,
                            remoteSubtitlesLoading = false,
                            subtitleSearchMessage = if (results.isEmpty()) strings.playerNoRemoteSubtitles.format(language) else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            remoteSubtitlesLoading = false,
                            subtitleSearchMessage = strings.playerSubtitleSearchFailed.format(err.message ?: strings.commonUnknownError)
                        )
                    }
                }
        }
    }

    fun downloadRemoteSubtitle(subtitleId: String, currentPosMs: Long) {
        val session = _uiState.value.session ?: return
        if (session.isTrailer) return
        val searchLang = _uiState.value.remoteSubtitleLanguage
        remoteSubtitleDownloadJob?.cancel()
        remoteSubtitleDownloadJob = viewModelScope.launch {
            _uiState.update { it.copy(downloadingSubtitleId = subtitleId, subtitleSearchMessage = null) }
            val result = playbackManager.downloadRemoteSubtitle(session.itemId, subtitleId)
            // Autoplay / the drawer moved on meanwhile: don't reload the old episode.
            val current = _uiState.value.session
            if (current == null || current.itemId != session.itemId) return@launch
            result
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            downloadingSubtitleId = null,
                            preferredSubtitleLang = searchLang,
                            subtitleSearchMessage = strings.playerSubtitleDownloaded
                        )
                    }
                    reportStopped(currentPosMs)
                    loadItem(
                        session.itemId,
                        resumeOverrideMs = currentPosMs,
                        preselectNewSubtitleExcluding = current.subtitleTracks.mapTo(HashSet()) { it.index }
                    )
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            downloadingSubtitleId = null,
                            subtitleSearchMessage = strings.playerSubtitleDownloadFailed.format(err.message ?: strings.commonUnknownError)
                        )
                    }
                }
        }
    }

    fun setSubtitleAppearance(fontScale: Float, bgAlpha: Float) {
        _uiState.update { it.copy(subtitleFontScale = fontScale, subtitleBackgroundAlpha = bgAlpha) }
        viewModelScope.launch {
            authRepository.updateSubtitleAppearance(fontScale, bgAlpha)
        }
    }

    fun setSubtitleStyle(
        textColor: com.seerflix.tv.core.model.SubtitleTextColor? = null,
        edgeStyle: com.seerflix.tv.core.model.SubtitleEdgeStyle? = null,
        position: com.seerflix.tv.core.model.SubtitlePosition? = null
    ) {
        _uiState.update {
            it.copy(
                subtitleTextColor = textColor ?: it.subtitleTextColor,
                subtitleEdgeStyle = edgeStyle ?: it.subtitleEdgeStyle,
                subtitlePosition = position ?: it.subtitlePosition
            )
        }
        viewModelScope.launch {
            authRepository.updateSubtitleStyle(textColor, edgeStyle, position)
        }
    }

    fun toggleStreamInfo() {
        _uiState.update { it.copy(showStreamInfo = !it.showStreamInfo) }
    }

    fun cancelAutoplayNext() {
        _uiState.update { it.copy(autoplayCancelled = true) }
    }

    fun consumePreselectedSubtitle(): Int? {
        subtitlePickApplied = true
        val idx = _uiState.value.preselectedSubtitleStreamIndex
        if (idx != null) {
            _uiState.update { it.copy(preselectedSubtitleStreamIndex = null) }
        }
        return idx
    }

    /**
     * Advances to the next queued item if a queue is active, otherwise falls back to the current
     * session's [PlaybackSessionData.nextEpisodeId]. Returns true if navigation was triggered.
     */
    fun playNextInQueueOrEpisode(
        currentPosMs: Long,
        reportState: PlaybackReportState? = null,
        fromAutoplay: Boolean = false
    ): Boolean {
        val session = _uiState.value.session
        val queueNext = playbackQueueManager.state.value.nextEntry
        val nextId = queueNext?.itemId ?: session?.nextEpisodeId ?: return false
        val bingeLimit = _uiState.value.bingeLimitEpisodes
        if (fromAutoplay && bingeLimit > 0 && nextId != session?.itemId &&
            consecutiveAutoplayedEpisodes + 1 >= bingeLimit
        ) {
            // Asked before anything moves on: until it is answered the queue stays on the current
            // entry and the current session keeps reporting (confirm advances, exit stops it).
            _uiState.update {
                it.copy(
                    showStillWatchingPrompt = true,
                    pendingStillWatchingNextId = nextId,
                    pendingStillWatchingNextTitle = queueNext?.title ?: session?.nextEpisodeTitle
                )
            }
            return true
        }
        return advanceToNext(currentPosMs, reportState, isAutoplayAdvance = fromAutoplay)
    }

    /** Moves the queue on (or to the next episode), stops the current session and loads the next item. */
    private fun advanceToNext(
        currentPosMs: Long,
        reportState: PlaybackReportState?,
        isAutoplayAdvance: Boolean
    ): Boolean {
        val nextQueue = playbackQueueManager.advanceNext()
        if (nextQueue != null) {
            reportStopped(currentPosMs, reportState)
            loadItem(
                itemId = nextQueue.itemId,
                mediaSourceIdOverride = nextQueue.mediaSourceId,
                resumeOverrideMs = nextQueue.startPositionMs.takeIf { it > 0L },
                isAutoplayAdvance = isAutoplayAdvance
            )
            return true
        }
        val nextEpId = _uiState.value.session?.nextEpisodeId ?: return false
        reportStopped(currentPosMs, reportState)
        loadItem(nextEpId, isAutoplayAdvance = isAutoplayAdvance)
        return true
    }

    /** Steps back to the previous item in the active queue. Returns true if handled. */
    fun playPreviousInQueue(
        currentPosMs: Long,
        reportState: PlaybackReportState? = null
    ): Boolean {
        val prevQueue = playbackQueueManager.stepPrevious() ?: return false
        reportStopped(currentPosMs, reportState)
        loadItem(
            itemId = prevQueue.itemId,
            mediaSourceIdOverride = prevQueue.mediaSourceId,
            resumeOverrideMs = prevQueue.startPositionMs.takeIf { it > 0L }
        )
        return true
    }

    /** Advances from a finished Cinema Intro clip to the next intro or the main movie. */
    fun advanceCinemaIntro(): Boolean {
        if (_uiState.value.session?.isCinemaIntro != true && !cinemaIntroQueue.hasPendingMain) return false
        return executeCinemaIntroStep(cinemaIntroQueue.advance())
    }

    /** Skips all remaining Cinema Intro clips and starts the main movie immediately. */
    fun skipCinemaIntros(): Boolean {
        if (_uiState.value.session?.isCinemaIntro != true && !cinemaIntroQueue.hasPendingMain) return false
        return executeCinemaIntroStep(cinemaIntroQueue.skipToMain())
    }

    private fun executeCinemaIntroStep(step: com.seerflix.tv.core.player.CinemaIntroQueue.NextStep): Boolean {
        return when (step) {
            is com.seerflix.tv.core.player.CinemaIntroQueue.NextStep.PlayIntro -> {
                _uiState.update { it.copy(cinemaIntroIndex = step.index, cinemaIntroTotal = step.total) }
                loadItem(
                    itemId = step.introItemId,
                    mediaSourceIdOverride = null,
                    burnInSubtitleOverride = null,
                    audioStreamIndexOverride = null,
                    resumeOverrideMs = 0L,
                    skipCinemaIntros = true,
                    isCinemaIntroClip = true
                )
                true
            }
            is com.seerflix.tv.core.player.CinemaIntroQueue.NextStep.PlayMain -> {
                _uiState.update { it.copy(cinemaIntroIndex = 0, cinemaIntroTotal = 0) }
                loadItem(
                    itemId = step.main.itemId,
                    mediaSourceIdOverride = step.main.mediaSourceId,
                    burnInSubtitleOverride = null,
                    audioStreamIndexOverride = step.main.audioStreamIndex,
                    resumeOverrideMs = 0L,
                    fromSyncPlay = step.main.fromSyncPlay,
                    skipCinemaIntros = true,
                    isCinemaIntroClip = false,
                    subtitleSelection = step.main.subtitleStreamIndex
                )
                true
            }
            com.seerflix.tv.core.player.CinemaIntroQueue.NextStep.None -> false
        }
    }

    /** Surfs to the next (+1) or previous (-1) Live TV channel in-place. */
    fun surfChannel(delta: Int, currentPosMs: Long, reportState: PlaybackReportState? = null): Boolean {
        val state = _uiState.value
        val session = state.session ?: return false
        if (!session.isLiveTv) return false
        val next = com.seerflix.tv.core.data.LiveTvEpgHelper.nextChannelId(
            channels = com.seerflix.tv.core.data.LiveTvEpgHelper.visibleChannels(
                state.liveTvChannels, state.hiddenLiveChannelIds, keepId = session.itemId
            ),
            currentChannelId = session.itemId,
            delta = delta
        ) ?: return false
        tuneChannel(next, currentPosMs, reportState)
        return true
    }

    fun tuneChannel(
        channel: com.seerflix.tv.core.model.LiveTvChannel,
        currentPosMs: Long,
        reportState: PlaybackReportState? = null
    ) {
        val current = _uiState.value.session
        if (current?.isLiveTv == true && current.itemId == channel.id) {
            // Already on it: just show what's on.
            showChannelBanner(channel.id)
            return
        }
        if (current?.isLiveTv == true) {
            _uiState.update { it.copy(previousLiveChannelId = current.itemId) }
        }
        // Ends the old channel's session so the server frees its tuner / live transcode.
        reportStopped(currentPosMs, reportState)
        loadItem(
            itemId = channel.id,
            mediaSourceIdOverride = null,
            burnInSubtitleOverride = null,
            audioStreamIndexOverride = null,
            resumeOverrideMs = 0L,
            skipCinemaIntros = true
        )
    }

    fun tuneChannelByNumber(
        number: String,
        currentPosMs: Long,
        reportState: PlaybackReportState? = null
    ): Boolean {
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return false
        val match = com.seerflix.tv.core.data.LiveTvEpgHelper.channelForNumber(_uiState.value.liveTvChannels, cleaned)
        if (match == null) {
            showFeedback(strings.liveNoChannelNumber.format(cleaned))
            return false
        }
        tuneChannel(match, currentPosMs, reportState)
        return true
    }

    /** Back to the channel watched before this one (the remote's Last / "Previous Channel"). */
    fun tunePreviousChannel(currentPosMs: Long, reportState: PlaybackReportState? = null): Boolean {
        val state = _uiState.value
        if (state.session?.isLiveTv != true) return false
        val previousId = state.previousLiveChannelId ?: return false
        val channel = state.liveTvChannels.firstOrNull { it.id == previousId }
            ?: com.seerflix.tv.core.model.LiveTvChannel(id = previousId, number = null, name = "", logoUrl = null)
        tuneChannel(channel, currentPosMs, reportState)
        return true
    }

    /** Shows the channel info banner for [channelId] for a few seconds. */
    fun showChannelBanner(channelId: String? = _uiState.value.session?.takeIf { it.isLiveTv }?.itemId) {
        if (channelId == null) return
        channelBannerJob?.cancel()
        _uiState.update { it.copy(channelBannerChannelId = channelId) }
        channelBannerJob = viewModelScope.launch {
            delay(CHANNEL_BANNER_MS)
            _uiState.update { if (it.channelBannerChannelId == channelId) it.copy(channelBannerChannelId = null) else it }
        }
    }

    fun hideChannelBanner() {
        channelBannerJob?.cancel()
        if (_uiState.value.channelBannerChannelId != null) _uiState.update { it.copy(channelBannerChannelId = null) }
    }

    private fun rememberRecentChannel(profileId: String, channelId: String) {
        _uiState.update {
            it.copy(recentLiveChannelIds = com.seerflix.tv.core.model.UserProfile.withRecentChannel(it.recentLiveChannelIds, channelId))
        }
        viewModelScope.launch {
            com.seerflix.tv.core.player.runCatchingCancellable {
                authRepository.updateProfile(profileId) { p ->
                    p.copy(recentLiveChannelIds = com.seerflix.tv.core.model.UserProfile.withRecentChannel(p.recentLiveChannelIds, channelId))
                }
            }
        }
    }

    private var lastTraktSessionId: String? = null
    private var lastTraktPaused: Boolean? = null

    private fun dispatchTraktScrobble(
        session: PlaybackSessionData,
        action: com.seerflix.tv.core.data.TraktAccount.ScrobbleAction,
        positionMs: Long
    ) {
        if (session.isTrailer || session.isCinemaIntro || session.isLiveTv) return
        if (!traktAccount.isAvailable) return
        val userId = activeUserId.takeIf { it.isNotBlank() } ?: return
        val tmdbId = (if (session.isEpisode) activeSeriesTmdbId else session.tmdbId)
            ?: session.tmdbId
            ?: return
        val runtimeMs = (session.runtimeTicks / 10_000L).coerceAtLeast(0L)
        if (runtimeMs <= 0L) return
        val progress = ((positionMs.coerceAtLeast(0L).toDouble() / runtimeMs.toDouble()) * 100.0)
            .toFloat()
            .coerceIn(0f, 100f)
        traktScrobbleScope.launch {
            traktAccount.scrobble(
                userId = userId,
                action = action,
                tmdbId = tmdbId,
                isEpisode = session.isEpisode,
                seasonNumber = session.seasonNumber,
                episodeNumber = session.episodeNumber,
                progressPercent = progress
            )
        }
    }

    private fun buildDefaultReportState(override: PlaybackReportState?): PlaybackReportState {
        val state = _uiState.value
        val session = state.session
        return PlaybackReportState(
            playMethod = override?.playMethod ?: session?.playMethod?.jellyfinValue,
            audioStreamIndex = override?.audioStreamIndex ?: state.selectedAudioStreamIndex ?: session?.activeAudioStreamIndex,
            subtitleStreamIndex = override?.subtitleStreamIndex ?: state.burnInSubtitleIndex ?: state.activeAssSubtitleIndex ?: state.selectedSubtitleStreamIndex,
            isMuted = override?.isMuted,
            volumeLevel = override?.volumeLevel,
            playbackRate = override?.playbackRate ?: state.selectedSpeed
        )
    }

    fun reportStart(positionMs: Long, reportState: PlaybackReportState? = null) {
        val session = _uiState.value.session ?: return
        if (session.isTrailer || session.isCinemaIntro) return
        // Already reported stopped (e.g. the next channel was tuned before this one's stream was
        // set up): a start now would bring it back on the server with nothing left to stop it.
        // An external-player hand-off resumed here clears this first (reportProgress).
        if (session.playSessionId == stoppedPlaySessionId) return
        val full = buildDefaultReportState(reportState)
        playbackManager.enqueueStart(session, positionMs * 10_000L, full)
        lastTraktSessionId = session.playSessionId
        lastTraktPaused = false
        dispatchTraktScrobble(session, com.seerflix.tv.core.data.TraktAccount.ScrobbleAction.START, positionMs)
    }

    fun reportProgress(positionMs: Long, isPaused: Boolean, reportState: PlaybackReportState? = null) {
        val state = _uiState.value
        val session = state.session ?: return
        // While a new item/version is loading the old session has already been reported as stopped;
        // a late progress report would resurrect it on the server. (The "Still watching?" prompt
        // doesn't stop the session: it keeps reporting, paused, while the prompt is up.)
        if (session.isTrailer || session.isCinemaIntro || state.isLoading || state.errorMessage != null) return
        if (session.playSessionId == stoppedPlaySessionId) {
            // Handed to an external player or stopped on backgrounding, then explicitly unpaused
            // here: start reporting this session again. Never resurrect a stopped session on pause.
            val canResume = externalHandoffPlaySessionId == session.playSessionId ||
                backgroundStoppedPlaySessionId == session.playSessionId
            if (!canResume || isPaused) return
            externalHandoffPlaySessionId = null
            backgroundStoppedPlaySessionId = null
            stoppedPlaySessionId = null
            reportStart(positionMs, reportState)
            return
        }
        val full = buildDefaultReportState(reportState)
        playbackManager.enqueueProgress(session, positionMs * 10_000L, isPaused, full)
        if (lastTraktSessionId == session.playSessionId && lastTraktPaused != isPaused) {
            lastTraktPaused = isPaused
            val action = if (isPaused) {
                com.seerflix.tv.core.data.TraktAccount.ScrobbleAction.PAUSE
            } else {
                com.seerflix.tv.core.data.TraktAccount.ScrobbleAction.START
            }
            dispatchTraktScrobble(session, action, positionMs)
        }
    }

    /**
     * Called when the player moves to the background (TV turned off, Home pressed, input switch):
     * flushes the current position with a stop report so other devices immediately see the latest
     * watch point and closes the active server session (including Live TV tuners/transcodes),
     * while allowing reporting to restart if the user later returns to this screen and explicitly
     * unpauses.
     */
    fun reportBackgroundStopped(positionMs: Long, reportState: PlaybackReportState? = null) {
        val session = _uiState.value.session ?: return
        if (session.isTrailer || session.isCinemaIntro) return
        if (session.playSessionId == stoppedPlaySessionId) return
        backgroundStoppedPlaySessionId = session.playSessionId
        reportStopped(positionMs, reportState)
    }

    fun reportStopped(positionMs: Long, reportState: PlaybackReportState? = null) {
        val session = _uiState.value.session ?: return
        if (session.isTrailer || session.isCinemaIntro) return
        // Once per play session (e.g. a channel change while the previous one is still loading).
        if (session.playSessionId == stoppedPlaySessionId) return
        stoppedPlaySessionId = session.playSessionId
        val full = buildDefaultReportState(reportState)
        // Not viewModelScope: this is called from the screen's onDispose right before the
        // ViewModel is cleared, which would cancel the request before it is sent.
        playbackManager.reportStoppedDetached(session, positionMs.coerceAtLeast(0L) * 10_000L, full)
        dispatchTraktScrobble(session, com.seerflix.tv.core.data.TraktAccount.ScrobbleAction.STOP, positionMs)
        lastTraktPaused = null
        catalogRepository.invalidateDetailsCache()
    }

    private companion object {
        val traktScrobbleScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
        )
        const val MAX_ASS_SUBTITLE_BYTES = 8L * 1024L * 1024L
        const val TRAILER_RESOLVE_TIMEOUT_MS = 15_000L
        const val DRAWER_PRELOAD_DELAY_MS = 6_000L
        /** Sentinel: keep the current version (same item only). Compared by identity. */
        val KEEP_SOURCE: String = String(charArrayOf('\u0000'))
        const val KEEP_BURN_IN = Int.MIN_VALUE
        const val KEEP_AUDIO_INDEX = Int.MIN_VALUE
        /** Sentinel: carry the current subtitle selection over (same item) / initial pick. */
        const val KEEP_SUBTITLE = Int.MIN_VALUE
        const val FEEDBACK_MS = 4_000L
        const val CHANNEL_BANNER_MS = 5_000L
    }
}

private const val POST_PLAY_MAX_ITEMS = 8
