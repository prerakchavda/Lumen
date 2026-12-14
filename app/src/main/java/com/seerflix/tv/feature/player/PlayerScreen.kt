package com.seerflix.tv.feature.player

import com.seerflix.tv.ui.theme.focusRing
import androidx.compose.runtime.saveable.rememberSaveable
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Timeline
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaSession
import com.seerflix.tv.core.player.SyncPlayAction
import com.seerflix.tv.core.model.PlayMethod
import com.seerflix.tv.core.model.SeriesTrackChoice
import com.seerflix.tv.core.model.SleepTimerOption
import com.seerflix.tv.core.model.SubtitleEdgeStyle
import com.seerflix.tv.core.model.SubtitlePosition
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.core.model.SubtitleTextColor
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.VideoResizeMode
import com.seerflix.tv.feature.settings.localized
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import coil3.compose.AsyncImage
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.ChapterMarker
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.RemoteSubtitleOption
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.TrickplayCrop
import com.seerflix.tv.core.model.TrickplayInfo
import com.seerflix.tv.core.player.AssActiveCuesOverlay
import com.seerflix.tv.core.player.AssCue
import com.seerflix.tv.core.player.AssCueIndex
import com.seerflix.tv.core.player.AudioDelayProcessor
import com.seerflix.tv.core.player.ChannelDownmixProcessor
import com.seerflix.tv.core.player.NextPreviousCommandsListener
import com.seerflix.tv.core.player.NightModeProcessor
import com.seerflix.tv.core.player.withNextPrevious
import com.seerflix.tv.core.player.AudioDescriptionPicker
import com.seerflix.tv.core.player.LiveRecovery
import com.seerflix.tv.core.player.AutoSkipHelper
import com.seerflix.tv.core.player.FrameRateMatcher
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.OffsetSubtitleParserFactory
import com.seerflix.tv.core.player.PlaybackReportState
import com.seerflix.tv.core.player.PlayerTuning
import com.seerflix.tv.core.player.SkipSegment
import com.seerflix.tv.core.player.SkipSegmentType
import com.seerflix.tv.core.player.SubtitleTrackSelector
import com.seerflix.tv.core.player.TrickplayThumbnailLoader
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    /** Live TV: open Multiview starting with this channel. */
    onOpenMultiview: ((channelId: String) -> Unit)? = null,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { FrameRateMatcher.findActivity(context) }

    val subtitleOffsetUsRef = remember { AtomicLong(0L) }
    val audioDelayProcessor = remember { AudioDelayProcessor() }
    val nightModeProcessor = remember { NightModeProcessor() }
    val channelDownmixProcessor = remember {
        ChannelDownmixProcessor(
            initialMaxOutputChannels = if (state.stereoDownmixEnabled) 2 else state.sinkMaxPcmChannels
        )
    }
    // The audio sink (HDMI passthrough vs. local PCM decoding) is fixed when the renderers are
    // built, so toggling passthrough builds a new player; the VM reloads the item into it.
    val audioPassthroughForPlayer = state.audioPassthroughEnabled
    val player = remember(context, audioPassthroughForPlayer) {
        val subtitleParserFactory = OffsetSubtitleParserFactory { subtitleOffsetUsRef.get() }
        val upstreamFactory = OkHttpDataSource.Factory(viewModel.mediaHttpClient)
        val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, upstreamFactory))
            .setSubtitleParserFactory(subtitleParserFactory)
            .experimentalParseSubtitlesDuringExtraction(true)
        ExoPlayer.Builder(
            context,
            PlayerTuning.buildRenderersFactory(
                context = context,
                enableSoftwareAudioDecoding = viewModel.softwareAudioDecodingEnabled,
                audioDelayProcessor = audioDelayProcessor,
                nightModeProcessor = nightModeProcessor,
                channelDownmixProcessor = channelDownmixProcessor,
                audioPassthroughEnabled = audioPassthroughForPlayer
            )
        )
            .setMediaSourceFactory(mediaSourceFactory)
            // Faster start + a heap-bounded buffer so 4K remuxes can't OOM 2 GB sticks.
            .setLoadControl(PlayerTuning.buildLoadControl())
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                playWhenReady = true
            }
    }
    // For long-running effects that aren't restarted when the player is rebuilt.
    val currentPlayer by rememberUpdatedState(player)

    var isPlaying by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var osdVisible by remember { mutableStateOf(true) }
    var activeSheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var showEpisodesDrawer by remember { mutableStateOf(false) }
    var showPausedScreensaver by remember { mutableStateOf(false) }
    // Netflix-style "You're watching" screen a few seconds into a pause, with the controls hidden.
    var showPauseInfo by remember { mutableStateOf(false) }
    var focusedOsdActionLabel by remember { mutableStateOf<String?>(null) }
    var tracksRevision by remember { mutableIntStateOf(0) }
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    var detectedVideoFrameRate by remember { mutableFloatStateOf(0f) }
    var activeVideoDecoderName by remember { mutableStateOf<String?>(null) }
    var activeAudioDecoderName by remember { mutableStateOf<String?>(null) }
    var liveStreamStats by remember { mutableStateOf<LiveStreamStats?>(null) }
    var initialSubtitleAppliedForPlaySession by remember { mutableStateOf<String?>(null) }
    var initialAudioAppliedForPlaySession by remember { mutableStateOf<String?>(null) }
    // Item the "prefer audio description" switch already moved to its described track (transcodes
    // need a reload for that, so it happens once per item and never fights a manual pick).
    var audioDescriptionAppliedForItem by remember { mutableStateOf<String?>(null) }
    // Segments (intro, recap, commercial, preview) already auto-skipped, keyed by SkipSegment.key(),
    // so rewinding into one after an Undo plays it instead of skipping again.
    var skippedSegmentKeys by remember { mutableStateOf(emptySet<String>()) }
    var autoSkipUndoPrompt by remember { mutableStateOf<Pair<SkipSegmentType, Long>?>(null) }
    var subtitleOffsetHudText by remember { mutableStateOf<String?>(null) }
    var audioOffsetHudText by remember { mutableStateOf<String?>(null) }
    var sleepTimerHudText by remember { mutableStateOf<String?>(null) }
    var syncPlayNotice by remember { mutableStateOf<String?>(null) }
    var channelNumberBuffer by remember { mutableStateOf("") }
    var behindLiveWindowRetries by remember { mutableIntStateOf(0) }
    /** Live TV: this stream has played (so an error is a drop to reconnect, not a bad URL). */
    var liveStreamStarted by remember { mutableStateOf(false) }
    /** Live TV: reconnects since the stream last played; reset once it plays again. */
    var liveReconnects by remember { mutableIntStateOf(0) }
    /** Live TV: fresh sessions opened for [liveFreshSessionsChannel] since it last played. */
    var liveFreshSessions by remember { mutableIntStateOf(0) }
    var liveFreshSessionsChannel by remember { mutableStateOf<String?>(null) }
    /**
     * Live TV timeshift: how far playback is behind the live edge, or null when the stream has no
     * seekable live window (then there is no rewind, only pause).
     */
    var liveBehindMs by remember { mutableStateOf<Long?>(null) }
    /** Live TV: the viewer paused or rewound on purpose, so playing behind live is wanted. */
    var liveViewerTimeshifted by remember { mutableStateOf(false) }
    /** Live TV: the stream rebuffered since it was last at the live edge. */
    var liveRebufferedSinceLive by remember { mutableStateOf(false) }
    var transientIoRetries by remember { mutableIntStateOf(0) }
    var hasInitializedOffsetEffect by remember { mutableStateOf(false) }
    var hasInitializedAudioOffsetEffect by remember { mutableStateOf(false) }
    var hasInitializedSleepTimerEffect by remember { mutableStateOf(false) }
    // Set when the sleep timer itself ends playback: clearing it then is not a "cancelled".
    var sleepTimerJustFired by remember { mutableStateOf(false) }
    // The sleep timer paused playback: an item that finishes loading afterwards (next episode,
    // channel) must stay paused instead of starting. Cleared once playback is resumed.
    var sleepTimerHoldsPause by remember { mutableStateOf(false) }
    // Written on every remote key press but only read inside effects (never during composition), so
    // key presses / held D-pad repeats don't recompose the whole screen.
    val lastInteractionTick = remember { mutableLongStateOf(0L) }
    val playPauseFocusRequester = remember { FocusRequester() }
    val trickplayLoader = remember { TrickplayThumbnailLoader(viewModel.mediaHttpClient) }
    DisposableEffect(trickplayLoader) { onDispose { trickplayLoader.close() } }

    fun buildLiveReportState(): PlaybackReportState {
        val vol = (player.volume * 100f).toInt().coerceIn(0, 100)
        return PlaybackReportState(
            playMethod = state.session?.playMethod?.jellyfinValue,
            audioStreamIndex = state.selectedAudioStreamIndex ?: state.session?.activeAudioStreamIndex,
            subtitleStreamIndex = state.burnInSubtitleIndex ?: state.activeAssSubtitleIndex ?: state.selectedSubtitleStreamIndex,
            isMuted = player.volume <= 0.001f,
            volumeLevel = vol,
            playbackRate = state.selectedSpeed
        )
    }

    /** Live edge (default position) of a seekable live window; null when there is none. */
    fun liveEdgeMs(): Long? {
        if (!player.isCurrentMediaItemLive || !player.isCurrentMediaItemSeekable) return null
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return null
        val window = timeline.getWindow(player.currentMediaItemIndex, Timeline.Window())
        return window.defaultPositionMs.takeIf { it >= 0L }
    }

    /**
     * Live TV stream errored or stalled: reconnect, reopen, or fall back to Jellyfin (see
     * [LiveRecovery]). False when it should give up and show the error.
     */
    fun recoverLiveStream(live: PlaybackSessionData): Boolean {
        val pos = player.currentPosition.coerceAtLeast(0L)
        return when (LiveRecovery.decide(live.isDirectLive, liveStreamStarted, liveReconnects, liveFreshSessions)) {
            LiveRecovery.Action.RECONNECT -> {
                liveReconnects++
                liveViewerTimeshifted = false
                if (player.playbackState != Player.STATE_IDLE) player.stop()
                player.seekToDefaultPosition()
                player.prepare()
                true
            }
            LiveRecovery.Action.FRESH_SESSION -> {
                liveFreshSessions++
                player.stop()
                viewModel.reopenLiveStream(pos, buildLiveReportState())
                true
            }
            LiveRecovery.Action.FALLBACK_TO_SERVER -> {
                player.stop()
                viewModel.fallbackDirectLiveToServer(pos)
                true
            }
            LiveRecovery.Action.GIVE_UP -> false
        }
    }

    // Relative seeks (D-pad, ±10 s, scrubbing) snap to a nearby keyframe: no decode-and-drop up to
    // an exact frame, which is what makes seeking in 4K HEVC remuxes sluggish on weak SoCs.
    // Absolute targets (skip intro/recap end, chapters, undo) stay frame-exact.
    val seekFast: (Long) -> Unit = { target ->
        player.setSeekParameters(PlayerTuning.FAST_SEEK_PARAMETERS)
        player.seekTo(target.coerceAtLeast(0L))
    }
    val seekExact: (Long) -> Unit = { target ->
        player.setSeekParameters(SeekParameters.DEFAULT)
        player.seekTo(target.coerceAtLeast(0L))
    }
    // External players are started for a result: the position they return becomes the resume
    // point (reported by the VM) and where playback here continues.
    val externalPlayerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onExternalPlayerResult(result.data)?.let { resumeMs ->
            seekExact(resumeMs)
            currentPosMs = resumeMs
        }
    }
    val openExternalPlayer: () -> Unit = {
        viewModel.openInExternalPlayer(context, currentPosMs) { intent -> externalPlayerLauncher.launch(intent) }
    }
    val rootFocusRequester = remember { FocusRequester() }
    // Window display mode before we touched it, restored on exit / when matching is turned off.
    val originalDisplayModeId = remember(activity) { activity?.window?.attributes?.preferredDisplayModeId ?: 0 }

    // Guard against double navigation (e.g. Back pressed twice during the exit transition popping
    // the screen underneath the player as well).
    var hasExited by remember { mutableStateOf(false) }
    val exitPlayer: () -> Unit = {
        if (!hasExited) {
            hasExited = true
            onBack()
        }
    }

    val togglePlayPause: () -> Unit = {
        // playWhenReady (not isPlaying) so a press while buffering pauses instead of being a no-op.
        if (viewModel.isSyncPlayActive()) {
            // Watching together: ask the group; the server's timed command pauses/plays every TV.
            if (player.playWhenReady) viewModel.requestGroupPause() else viewModel.requestGroupUnpause()
        } else if (player.playWhenReady) {
            player.pause()
        } else {
            player.play()
        }
    }

    LaunchedEffect(osdVisible, showEpisodesDrawer, activeSheet, state.isLoading, state.errorMessage) {
        // The error screen focuses its own Retry button.
        if (showEpisodesDrawer || activeSheet != null || state.errorMessage != null) return@LaunchedEffect
        delay(60L)
        if (osdVisible) {
            runCatching { playPauseFocusRequester.requestFocus() }
        } else {
            // Keep focus on the player surface while the OSD is hidden so D-pad / media keys keep
            // reaching onPreviewKeyEvent instead of being lost (or moving focus to a floating pill).
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    // Leaving the app (Home / input switch / TV sleep) must not keep playing in the background,
    // and must flush a stop report so other devices immediately see the latest position instead of
    // leaving a stale paused session open on Jellyfin.
    val lifecycleOwner = LocalLifecycleOwner.current
    var isPlayerForeground by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isPlayerForeground = true
                Lifecycle.Event.ON_STOP -> {
                    isPlayerForeground = false
                    if (player.playWhenReady) {
                        player.pause()
                        osdVisible = true
                    }
                    viewModel.reportBackgroundStopped(
                        player.currentPosition.coerceAtLeast(0L),
                        buildLiveReportState()
                    )
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // True once the current item has played to its end (STATE_ENDED); cleared as soon as the
    // player leaves that state (next item buffering, seek back, retry).
    var playbackEnded by remember { mutableStateOf(false) }

    // The screen itself leaving composition (not the player being rebuilt for a passthrough
    // change): remember where we were in case this ViewModel's screen comes back.
    val latestPositionMs by rememberUpdatedState(currentPosMs)
    DisposableEffect(Unit) {
        onDispose { viewModel.onPlayerReleased(latestPositionMs) }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            // Pause / resume shows up right away in other Jellyfin apps (remote control, dashboard)
            // instead of at the next 10 s progress report.
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // The media setup keeps a sleep-timer pause, so a play here is the user's resume.
                if (playWhenReady) sleepTimerHoldsPause = false
                if (!playWhenReady && viewModel.uiState.value.session?.isLiveTv == true &&
                    reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM
                ) {
                    // Paused live TV resumes where it was paused (when the stream allows it).
                    liveViewerTimeshifted = true
                }
                viewModel.reportProgress(player.currentPosition.coerceAtLeast(0L), !playWhenReady, buildLiveReportState())
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                playbackEnded = playbackState == Player.STATE_ENDED
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        if (liveStreamStarted) liveRebufferedSinceLive = true
                        viewModel.reportSyncPlayState(
                            ready = false, positionMs = player.currentPosition, isPlaying = player.playWhenReady
                        )
                    }
                    Player.STATE_READY -> {
                        liveStreamStarted = true
                        liveReconnects = 0
                        liveFreshSessions = 0
                        viewModel.reportSyncPlayState(
                            ready = true, positionMs = player.currentPosition, isPlaying = player.playWhenReady
                        )
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                tracksRevision++
                val videoRate = tracks.groups
                    .filter { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
                    .firstNotNullOfOrNull { group ->
                        (0 until group.length)
                            .firstOrNull { group.isTrackSelected(it) }
                            ?.let { idx -> group.getTrackFormat(idx).frameRate }
                    } ?: 0f
                if (videoRate > 1f) {
                    detectedVideoFrameRate = videoRate
                }
                val activeSession = state.session
                // Stopping / replacing the stream reports empty tracks; that says nothing about
                // what the user had selected, so it must not overwrite the selection.
                if (activeSession != null && !activeSession.isTrailer && tracks.groups.isNotEmpty()) {
                    val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                    // Direct Play streams the whole file: the server can't pick the audio track, so
                    // the one asked for (pre-play picker, audio switch) is selected here, once per
                    // play session. Jellyfin's in-container audio streams and ExoPlayer's audio
                    // groups are both in container order.
                    val containerAudioTracks = activeSession.audioTracks.filter { !it.isExternal }
                    // "Prefer audio description": the described track in the main language, unless
                    // a track was picked explicitly.
                    val describedTrackIndex = if (state.preferAudioDescription && state.requestedAudioStreamIndex == null) {
                        AudioDescriptionPicker.pick(containerAudioTracks, state.preferredAudioLang)?.index
                    } else null
                    if (activeSession.isHls && describedTrackIndex != null &&
                        audioDescriptionAppliedForItem != activeSession.itemId &&
                        describedTrackIndex != (state.selectedAudioStreamIndex ?: activeSession.activeAudioStreamIndex)
                    ) {
                        audioDescriptionAppliedForItem = activeSession.itemId
                        viewModel.selectServerAudioTrack(describedTrackIndex, player.currentPosition.coerceAtLeast(0L))
                        return
                    }
                    if (!activeSession.isHls && audioGroups.isNotEmpty() &&
                        audioGroups.none { it.isSelected } &&
                        audioGroups.none { g -> (0 until g.length).any { g.isTrackSupported(it) } }
                    ) {
                        // DirectPlay container has audio, but neither HDMI passthrough nor any
                        // decoder (MediaCodec / FFmpeg) can play any track: let Jellyfin DirectStream
                        // the 4K HDR video untouched and transcode only the audio to AAC.
                        if (viewModel.fallbackToServerAudioTranscode(player.currentPosition.coerceAtLeast(0L))) {
                            return
                        }
                    }
                    if (!activeSession.isHls && audioGroups.isNotEmpty() &&
                        initialAudioAppliedForPlaySession != activeSession.playSessionId
                    ) {
                        initialAudioAppliedForPlaySession = activeSession.playSessionId
                        val requestedAudio = state.requestedAudioStreamIndex ?: describedTrackIndex
                        val ordinal = requestedAudio?.let { req -> containerAudioTracks.indexOfFirst { it.index == req } } ?: -1
                        // By ordinal only when both lists line up one-to-one; otherwise the ordinal
                        // could point elsewhere, so the group is matched by language / channels / codec.
                        val target = if (audioGroups.size == containerAudioTracks.size) {
                            audioGroups.getOrNull(ordinal)
                        } else {
                            containerAudioTracks.getOrNull(ordinal)?.let { wanted ->
                                matchAudioGroupByFormat(wanted, containerAudioTracks, audioGroups)
                            }
                        }
                        if (requestedAudio != null && target != null && !target.isSelected) {
                            if (target.isTrackSupported(0)) {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(target.mediaTrackGroup, 0))
                                    .build()
                            } else {
                                // Not decodable here: let the server convert that track instead.
                                viewModel.selectServerAudioTrack(requestedAudio, player.currentPosition.coerceAtLeast(0L), forceHls = true)
                                return
                            }
                        }
                    }
                    val selectedAudioGroup = audioGroups.firstOrNull { it.isSelected }
                    val selectedAudioFmt = selectedAudioGroup
                        ?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) } }
                    val selectedTextFmt = tracks.groups
                        .firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
                        ?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) } }
                    val matchedAudioIdx = if (activeSession.isHls) {
                        state.selectedAudioStreamIndex ?: activeSession.activeAudioStreamIndex
                    } else {
                        val selectedOrdinal = selectedAudioGroup?.let { audioGroups.indexOf(it) } ?: -1
                        val byOrdinal = if (audioGroups.size == containerAudioTracks.size) {
                            containerAudioTracks.getOrNull(selectedOrdinal)?.index
                        } else null
                        byOrdinal ?: selectedAudioFmt?.let { fmt ->
                            activeSession.audioTracks.firstOrNull {
                                SubtitleTrackSelector.languagesMatch(it.language, fmt.language) &&
                                    (fmt.label == null || it.label.contains(fmt.label!!, ignoreCase = true))
                            }?.index ?: activeSession.audioTracks.firstOrNull {
                                SubtitleTrackSelector.languagesMatch(it.language, fmt.language)
                            }?.index
                        } ?: activeSession.activeAudioStreamIndex
                    }
                    val matchedSubIdx = state.burnInSubtitleIndex
                        ?: state.activeAssSubtitleIndex
                        ?: selectedTextFmt?.let { fmt -> matchJellyfinSubtitleTrack(fmt, activeSession.subtitleTracks)?.index }
                    viewModel.updateActiveTrackIndexes(matchedAudioIdx, matchedSubIdx)

                    // Apply pre-playback picked subtitle or Jellyfin SubtitleSelectionMode once per playSession.
                    if (initialSubtitleAppliedForPlaySession != activeSession.playSessionId &&
                        state.burnInSubtitleIndex == null &&
                        activeSession.subtitleTracks.isNotEmpty()
                    ) {
                        initialSubtitleAppliedForPlaySession = activeSession.playSessionId
                        val preselectedIdx = viewModel.consumePreselectedSubtitle()
                        val activeAudioLang = selectedAudioFmt?.language
                            ?: activeSession.audioTracks.firstOrNull { it.index == matchedAudioIdx }?.language
                        val automatic = {
                            SubtitleTrackSelector.selectSubtitleTrack(
                                mode = state.subtitleSelectionMode,
                                preferredSubtitleLang = state.preferredSubtitleLang,
                                preferredAudioLang = state.preferredAudioLang,
                                activeAudioLang = activeAudioLang,
                                subtitleTracks = activeSession.subtitleTracks
                            )
                        }
                        val chosen = when {
                            // Explicitly off (picker "Off", or off before a same-item reload).
                            preselectedIdx == PlayerTrackSelection.SUBTITLE_OFF -> null
                            preselectedIdx != null ->
                                activeSession.subtitleTracks.firstOrNull { it.index == preselectedIdx } ?: automatic()
                            else -> automatic()
                        }
                        val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
                        if (chosen == null) {
                            if (state.activeAssSubtitleIndex == null) {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                    .build()
                            }
                        } else if (state.activeAssSubtitleIndex == null) {
                            val matchGroup = findTextGroupForTrack(chosen, textGroups)
                            if (matchGroup != null) {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(TrackSelectionOverride(matchGroup.mediaTrackGroup, 0))
                                    .build()
                            }
                        }
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val videoRate = player.videoFormat?.frameRate ?: 0f
                if (videoRate > 1f) {
                    detectedVideoFrameRate = videoRate
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val live = viewModel.uiState.value.session?.takeIf { it.isLiveTv }
                if (live != null && error.errorCode != PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    // A provider URL that never played switches to Jellyfin; a dropped stream is
                    // reconnected quietly at the live edge, like a dedicated IPTV player; a Jellyfin
                    // stream whose URL stays dead is reopened with a new session.
                    if (recoverLiveStream(live)) return
                    viewModel.onPlaybackError(error.message, player.currentPosition.coerceAtLeast(0L))
                    return
                }
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW &&
                    behindLiveWindowRetries < 3
                ) {
                    // Live TV fell out of the DVR window (e.g. paused too long): jump back to the
                    // live edge instead of failing.
                    behindLiveWindowRetries++
                    liveViewerTimeshifted = false
                    player.seekToDefaultPosition()
                    player.prepare()
                    return
                }
                val isTransientIo = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
                if (isTransientIo && transientIoRetries < 2) {
                    transientIoRetries++
                    player.prepare()
                    return
                }
                viewModel.onPlaybackError(error.message, player.currentPosition.coerceAtLeast(0L))
            }
        }
        val analyticsListener = object : AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                activeVideoDecoderName = decoderName
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                activeAudioDecoderName = decoderName
            }

            override fun onAudioSinkError(
                eventTime: AnalyticsListener.EventTime,
                audioSinkError: Exception
            ) {
                viewModel.fallbackToServerAudioTranscode(player.currentPosition.coerceAtLeast(0L))
            }

            override fun onAudioCodecError(
                eventTime: AnalyticsListener.EventTime,
                audioCodecError: Exception
            ) {
                viewModel.fallbackToServerAudioTranscode(player.currentPosition.coerceAtLeast(0L))
            }
        }
        player.addListener(listener)
        player.addAnalyticsListener(analyticsListener)
        onDispose {
            player.removeAnalyticsListener(analyticsListener)
            player.removeListener(listener)
            activity?.window?.let { win ->
                val params = win.attributes
                if (params.preferredDisplayModeId != originalDisplayModeId) {
                    params.preferredDisplayModeId = originalDisplayModeId
                    win.attributes = params
                }
            }
            viewModel.reportStopped(player.currentPosition.coerceAtLeast(0L), buildLiveReportState())
            player.release()
        }
    }

    // Media session: Google Assistant ("Hey Google, pause"), HDMI-CEC / Bluetooth remotes and the
    // system "Now playing" controls drive the player through it. Play/pause/seek coming from the
    // session go through the same SyncPlay routing as the on-screen controls.
    val mediaSession = remember(player) {
        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun play() {
                if (viewModel.isSyncPlayActive()) viewModel.requestGroupUnpause() else super.play()
            }

            override fun pause() {
                if (viewModel.isSyncPlayActive()) viewModel.requestGroupPause() else super.pause()
            }

            override fun seekTo(positionMs: Long) {
                super.seekTo(positionMs)
                viewModel.notifySyncPlaySeek(positionMs)
            }

            // Next / previous from Bluetooth headsets, HDMI-CEC remotes, the system "Now playing"
            // card and "Hey Google, next episode" go to Lumen's own queue / next episode, since the
            // ExoPlayer only ever holds the current item.
            override fun isCommandAvailable(command: Int): Boolean = when (command) {
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
                else -> super.isCommandAvailable(command)
            }

            override fun getAvailableCommands(): Player.Commands = withNextPrevious(super.getAvailableCommands())

            // Command-change events carry the wrapped ExoPlayer's commands; rewrite them so
            // connected controllers keep next / previous after the first change.
            private val wrappedListeners = java.util.IdentityHashMap<Player.Listener, Player.Listener>()

            override fun addListener(listener: Player.Listener) {
                val wrapped = NextPreviousCommandsListener(listener)
                synchronized(wrappedListeners) { wrappedListeners[listener] = wrapped }
                super.addListener(wrapped)
            }

            override fun removeListener(listener: Player.Listener) {
                val wrapped = synchronized(wrappedListeners) { wrappedListeners.remove(listener) } ?: listener
                super.removeListener(wrapped)
            }

            override fun seekToNext() {
                val s = viewModel.uiState.value.session ?: return
                // In Watch Together, changing title on one TV would split the group.
                if (s.isLiveTv || viewModel.isSyncPlayActive()) return
                if (s.isCinemaIntro) {
                    viewModel.skipCinemaIntros()
                    return
                }
                viewModel.playNextInQueueOrEpisode(currentPosMs = player.currentPosition.coerceAtLeast(0L))
            }

            override fun seekToNextMediaItem() = seekToNext()

            override fun seekToPrevious() {
                val s = viewModel.uiState.value.session ?: return
                if (s.isLiveTv || s.isCinemaIntro) return
                if (viewModel.isSyncPlayActive()) {
                    seekTo(0L) // restart only; seekTo tells the group
                    return
                }
                if (player.currentPosition > PREVIOUS_RESTARTS_AFTER_MS ||
                    !viewModel.playPreviousInQueue(currentPosMs = player.currentPosition.coerceAtLeast(0L))
                ) {
                    seekTo(0L)
                }
            }

            override fun seekToPreviousMediaItem() = seekToPrevious()
        }
        runCatching {
            MediaSession.Builder(context, sessionPlayer)
                .setId("lumen-player-${System.nanoTime()}")
                .build()
        }.getOrNull()
    }
    DisposableEffect(mediaSession) {
        onDispose { mediaSession?.release() }
    }

    // Apply live subtitle sync offset & re-parse buffered cues when user adjusts offset
    LaunchedEffect(player, state.subtitleOffsetMs) {
        subtitleOffsetUsRef.set(state.subtitleOffsetMs * 1000L)
        if (!hasInitializedOffsetEffect) {
            hasInitializedOffsetEffect = true
            return@LaunchedEffect
        }
        // Loading a new item resets the offset to 0 — nothing to re-apply and no HUD needed.
        if (state.isLoading) return@LaunchedEffect
        val sec = state.subtitleOffsetMs / 1000.0
        subtitleOffsetHudText = strings.playerSubtitleSyncHud.format(String.format(Locale.US, "%+.2fs", sec))
        val activeSession = state.session
        val assOverlayActive = state.assSubtitleMode == AssSubtitleMode.STYLED && state.activeAssCues.isNotEmpty()
        val textTrackSelected = player.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
        if (activeSession != null && !activeSession.isTrailer && !assOverlayActive && textTrackSelected) {
            // The offset is applied when cues are parsed, and a seek inside the buffer reuses the
            // already-parsed cues (side-loaded subtitle files are fully buffered), so a plain seekTo
            // never applied the new offset. Reload the current item in place (debounced so repeated
            // ±0.25s presses cause a single rebuffer).
            delay(SUBTITLE_OFFSET_RELOAD_DEBOUNCE_MS)
            if (!state.isLoading && state.session?.playSessionId == activeSession.playSessionId) {
                player.currentMediaItem?.let { item ->
                    player.setMediaItem(item, /* resetPosition = */ false)
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                }
            }
            delay(2500L - SUBTITLE_OFFSET_RELOAD_DEBOUNCE_MS)
        } else {
            delay(2500L)
        }
        subtitleOffsetHudText = null
    }

    // Night mode is applied live in the PCM chain (fades in/out, no reload).
    LaunchedEffect(state.nightModeEnabled) {
        nightModeProcessor.setEnabled(state.nightModeEnabled)
    }

    // Apply live PCM audio sync offset & show quick HUD badge
    LaunchedEffect(state.audioOffsetMs) {
        audioDelayProcessor.setDelayMs(state.audioOffsetMs)
        if (!hasInitializedAudioOffsetEffect) {
            hasInitializedAudioOffsetEffect = true
            return@LaunchedEffect
        }
        if (state.isLoading) return@LaunchedEffect
        val label = if (state.audioOffsetMs == 0L) "0ms" else String.format(Locale.US, "%+dms", state.audioOffsetMs)
        audioOffsetHudText = strings.playerAudioSyncHud.format(label)
        delay(2500L)
        audioOffsetHudText = null
    }

    // Sleep timer countdown & notification HUD
    LaunchedEffect(state.sleepTimerOption, state.sleepTimerEndMs) {
        if (!hasInitializedSleepTimerEffect) {
            hasInitializedSleepTimerEffect = true
            return@LaunchedEffect
        }
        val opt = state.sleepTimerOption
        if (opt == SleepTimerOption.OFF) {
            if (sleepTimerJustFired) {
                // Keep the "reached" HUD up instead of following it with "cancelled".
                sleepTimerJustFired = false
                delay(4000L)
                sleepTimerHudText = null
                return@LaunchedEffect
            }
            sleepTimerHudText = strings.sleepTimerHudCancelled
            delay(2200L)
            sleepTimerHudText = null
            return@LaunchedEffect
        }
        val label = opt.localized(strings, state.session?.isLiveTv == true)
        sleepTimerHudText = strings.sleepTimerHudSet.format(label)
        launch {
            delay(2500L)
            if (sleepTimerHudText == strings.sleepTimerHudSet.format(label)) {
                sleepTimerHudText = null
            }
        }
        val endMs = state.sleepTimerEndMs ?: return@LaunchedEffect
        val remaining = (endMs - System.currentTimeMillis()).coerceAtLeast(0L)
        delay(remaining)
        currentPlayer.pause()
        sleepTimerHoldsPause = true
        osdVisible = true
        // Falling asleep must not roll into the next episode once the countdown effect restarts.
        viewModel.cancelAutoplayNext()
        sleepTimerHudText = strings.sleepTimerHudTriggered
        sleepTimerJustFired = true
        viewModel.clearSleepTimer()
        delay(4000L)
        sleepTimerHudText = null
    }

    // Real "Stats for Nerds" sampler — only runs when the overlay is toggled on.
    LaunchedEffect(player, state.showStreamInfo, state.session?.playSessionId) {
        if (!state.showStreamInfo) {
            liveStreamStats = null
            return@LaunchedEffect
        }
        while (true) {
            val s = state.session
            if (s != null) {
                val vf = player.videoFormat
                val af = player.audioFormat
                val res = if (vf != null && vf.width > 0 && vf.height > 0) "${vf.width}x${vf.height}" else s.resolutionLabel
                val fps = vf?.frameRate?.takeIf { it > 1f } ?: detectedVideoFrameRate.takeIf { it > 1f } ?: s.videoFps
                val vCodec = vf?.sampleMimeType?.substringAfter('/')?.uppercase() ?: s.videoCodec
                val aCodec = af?.let { formatAudioTrackLabel(it, 0, strings) } ?: s.audioCodec
                val vBitrate = vf?.bitrate?.takeIf { it > 0 }?.toLong() ?: s.videoBitrate
                val aBitrate = af?.bitrate?.takeIf { it > 0 }?.toLong() ?: s.audioBitrate
                val bufferedMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
                val dropped = player.videoDecoderCounters?.droppedBufferCount ?: 0
                liveStreamStats = LiveStreamStats(
                    playMethod = s.playMethod,
                    transcodeReasons = s.transcodeReasons,
                    videoCodec = vCodec,
                    videoResolution = res,
                    videoFps = fps,
                    videoBitrateBps = vBitrate,
                    hdrFormat = s.hdrFormat,
                    audioCodec = aCodec,
                    audioBitrateBps = aBitrate,
                    videoDecoderName = activeVideoDecoderName,
                    audioDecoderName = activeAudioDecoderName,
                    bufferedDurationMs = bufferedMs,
                    droppedFrames = dropped
                )
            }
            delay(1000L)
        }
    }

    // Apply 24fps / frame-rate matching strategy & optional Display.Mode on TV.
    // Declared before the media-setup effect: with Jellyfin's frame-rate metadata the display mode
    // switch (an HDMI resync of 1-3 s on most TVs) is requested before prepare() and overlaps with
    // initial buffering, instead of blanking the screen right after the first frame.
    LaunchedEffect(player, state.frameRateMatchMode, state.session?.isTrailer, detectedVideoFrameRate, state.videoFrameRateHint) {
        val isTrailer = state.session?.isTrailer == true
        val mode = state.frameRateMatchMode
        val videoFrameRate = detectedVideoFrameRate.takeIf { it > 1f } ?: state.videoFrameRateHint ?: 0f

        val win = activity?.window
        if (isTrailer || mode != FrameRateMatchMode.ALWAYS) {
            player.videoChangeFrameRateStrategy = if (isTrailer || mode == FrameRateMatchMode.OFF) {
                C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
            } else {
                C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
            }
            if (win != null) {
                val params = win.attributes
                if (params.preferredDisplayModeId != originalDisplayModeId) {
                    params.preferredDisplayModeId = originalDisplayModeId
                    win.attributes = params
                }
            }
            return@LaunchedEffect
        }

        // In ALWAYS mode we drive the display mode directly via preferredDisplayModeId; disable
        // Media3's Surface.setFrameRate strategy when a display mode is matched so they don't fight.
        var matchedExplicitMode = false
        if (win != null && videoFrameRate > 1f) {
            @Suppress("DEPRECATION")
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                activity.windowManager.defaultDisplay
            }
            if (display != null) {
                val bestMode = FrameRateMatcher.findBestAndroidDisplayMode(display, videoFrameRate, mode)
                if (bestMode != null) {
                    matchedExplicitMode = true
                    if (win.attributes.preferredDisplayModeId != bestMode.modeId) {
                        val params = win.attributes
                        params.preferredDisplayModeId = bestMode.modeId
                        win.attributes = params
                    }
                }
            }
        }
        player.videoChangeFrameRateStrategy = if (matchedExplicitMode) {
            C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
        } else {
            C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
        }
    }

    // Keyed on playSessionId too: retry, audio/downmix toggles and subtitle downloads reload the
    // same item with an identical direct-play URL, and must still re-prepare the player (otherwise
    // a player left in the error state stays black).
    // Live TV stall watchdog: a stream that sits buffering (provider hiccup, dead connection that
    // never errors) is reopened at the live edge, as IPTV players do, instead of spinning forever.
    LaunchedEffect(player, state.session?.playSessionId, state.session?.isLiveTv) {
        if (state.session?.isLiveTv != true) return@LaunchedEffect
        var bufferingSinceMs = 0L
        while (true) {
            delay(1_000L)
            val stalled = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING
            if (!stalled) {
                bufferingSinceMs = 0L
                continue
            }
            val now = android.os.SystemClock.elapsedRealtime()
            if (bufferingSinceMs == 0L) bufferingSinceMs = now
            // Longer grace before the first frame: opening a channel can take a few seconds.
            val limit = if (liveStreamStarted) LIVE_STALL_MS else LIVE_FIRST_FRAME_STALL_MS
            if (now - bufferingSinceMs < limit) continue
            bufferingSinceMs = 0L
            // A reload (fresh session / fallback) is already under way.
            if (viewModel.uiState.value.isLoading) continue
            val live = viewModel.uiState.value.session ?: break
            if (!recoverLiveStream(live)) {
                // Out of attempts: show the error (Retry / Back) instead of spinning forever.
                val pos = player.currentPosition.coerceAtLeast(0L)
                player.stop()
                viewModel.onPlaybackError(null, pos)
                break
            }
        }
    }

    // Live TV timeshift and drift: tracks how far behind the live edge playback is (for the OSD
    // and rewind), and after a stall that left it well behind live — not on the viewer's
    // request — jumps back to the live edge. Speed correction can't catch up with audio
    // passthrough, and is slow anyway.
    LaunchedEffect(player, state.session?.playSessionId, state.session?.isLiveTv) {
        if (state.session?.isLiveTv != true) {
            liveBehindMs = null
            return@LaunchedEffect
        }
        while (true) {
            val behind = LiveRecovery.behindLiveMs(
                isSeekableLive = liveEdgeMs() != null,
                defaultPositionMs = liveEdgeMs() ?: -1L,
                positionMs = player.currentPosition
            )
            liveBehindMs = behind
            if (player.isPlaying && behind != null && behind < LiveRecovery.AT_LIVE_TOLERANCE_MS) {
                liveViewerTimeshifted = false
                liveRebufferedSinceLive = false
            } else if (player.isPlaying && liveRebufferedSinceLive &&
                LiveRecovery.shouldJumpToLiveAfterStall(behind, liveViewerTimeshifted)
            ) {
                liveRebufferedSinceLive = false
                player.seekToDefaultPosition()
            }
            delay(1_000L)
        }
    }

    LaunchedEffect(player, state.session?.itemId, state.session?.playSessionId, state.session?.streamUrl) {
        val session = state.session ?: return@LaunchedEffect
        // Back on screen after the player was released: a new play session is being loaded.
        if (viewModel.reloadAfterScreenReturn()) return@LaunchedEffect
        // A newer load already replaced this session before its stream was set up (e.g. channels
        // surfed faster than they load): it is reported stopped, so opening its stream now would
        // only start a server stream / tuner that nothing stops. The newer session runs this again.
        if (state.isLoading) return@LaunchedEffect
        behindLiveWindowRetries = 0
        transientIoRetries = 0
        liveStreamStarted = false
        liveReconnects = 0
        liveViewerTimeshifted = false
        liveRebufferedSinceLive = false
        // Fresh-session attempts count per channel (a reopen loads a new session of the same one).
        if (liveFreshSessionsChannel != session.itemId) {
            liveFreshSessionsChannel = session.itemId
            liveFreshSessions = 0
        }
        detectedVideoFrameRate = 0f
        activeVideoDecoderName = null
        activeAudioDecoderName = null
        initialSubtitleAppliedForPlaySession = null
        initialAudioAppliedForPlaySession = null
        autoSkipUndoPrompt = null
        // Update the PCM channel-downmix limit before preparing the new stream so multi-channel
        // FFmpeg PCM (e.g. 7.1 DTS-HD MA) is always folded to what this TV / ARC / AVR accepts.
        channelDownmixProcessor.setMaxOutputChannels(
            if (state.stereoDownmixEnabled) 2 else state.sinkMaxPcmChannels
        )
        // Drop the previous item's position so auto-skip / up-next don't evaluate the new item
        // against stale values before the progress loop catches up.
        currentPosMs = (session.resumeTicks / 10_000L).coerceAtLeast(0L)
        durationMs = 0L
        if (session.trailerAudioUrl != null) {
            val dsFactory = DefaultHttpDataSource.Factory()
                .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            val vSrc = ProgressiveMediaSource.Factory(dsFactory)
                .createMediaSource(MediaItem.fromUri(session.streamUrl))
            val aSrc = ProgressiveMediaSource.Factory(dsFactory)
                .createMediaSource(MediaItem.fromUri(session.trailerAudioUrl))
            player.setMediaSource(MergingMediaSource(vSrc, aSrc))
        } else {
            val mediaItemBuilder = MediaItem.Builder()
                .setUri(session.streamUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(session.title)
                        .setDisplayTitle(session.title)
                        .setSubtitle(session.subtitle)
                        .build()
                )
            if (session.isHls) {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            // Embedded text subtitles of a directly played MKV/MP4 are demuxed in-band by ExoPlayer;
            // side-loading them too delayed preparation until Jellyfin had extracted each one.
            val sourceContainer = session.mediaSources.firstOrNull { it.id == session.mediaSourceId }?.container
            val inBandSubtitleIndexes = session.subtitleTracks
                .filter {
                    JellyfinPlaybackManager.isInBandTextSubtitle(
                        container = sourceContainer,
                        codec = it.codec,
                        isExternal = it.isExternal,
                        isHls = session.isHls
                    )
                }
                .mapTo(HashSet()) { it.index }
            val subConfigs = session.externalSubtitleFiles.mapNotNull { ext ->
                if (ext.index in inBandSubtitleIndexes) return@mapNotNull null
                val isAss = ext.codec.equals("ass", ignoreCase = true) || ext.codec.equals("ssa", ignoreCase = true)
                if (isAss && state.assSubtitleMode != AssSubtitleMode.PLAIN) return@mapNotNull null
                val mimeType = when (ext.codec?.lowercase()) {
                    "vtt", "webvtt" -> MimeTypes.TEXT_VTT
                    "ass", "ssa" -> MimeTypes.TEXT_SSA
                    else -> MimeTypes.APPLICATION_SUBRIP
                }
                val flags = (if (ext.isForced) C.SELECTION_FLAG_FORCED else 0) or
                    (if (ext.isDefault) C.SELECTION_FLAG_DEFAULT else 0)
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(ext.url))
                    .setMimeType(mimeType)
                    .setLanguage(ext.language)
                    .setLabel(ext.title)
                    .setSelectionFlags(flags)
                    .build()
            }
            if (subConfigs.isNotEmpty()) {
                mediaItemBuilder.setSubtitleConfigurations(subConfigs)
            }
            if (session.isDirectLive) {
                // Straight from the provider / tuner: its own connection with the headers the
                // M3U tuner asks for, never the Jellyfin client's (no Jellyfin token leaves the app).
                val direct = OkHttpDataSource.Factory(viewModel.mediaHttpClient)
                    .setDefaultRequestProperties(session.directLiveHeaders)
                player.setMediaSource(
                    DefaultMediaSourceFactory(DefaultDataSource.Factory(context, direct))
                        .createMediaSource(mediaItemBuilder.build())
                )
            } else {
                player.setMediaItem(mediaItemBuilder.build())
            }
        }

        // Apply profile preferred audio & subtitle defaults. Track overrides belong to the previous
        // stream; the explicit picks for this one are applied again once its tracks are known.
        val paramsBuilder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        state.preferredAudioLang?.takeIf { it.isNotBlank() }?.let { lang ->
            paramsBuilder.setPreferredAudioLanguage(lang)
        }
        if (state.burnInSubtitleIndex != null ||
            state.preselectedSubtitleStreamIndex == PlayerTrackSelection.SUBTITLE_OFF ||
            (state.preselectedSubtitleStreamIndex == null &&
                (state.subtitleSelectionMode == SubtitleSelectionMode.NONE || state.preferredSubtitleLang == "off"))
        ) {
            paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            state.preferredSubtitleLang?.takeIf { it.isNotBlank() && it != "off" }?.let { subLang ->
                paramsBuilder.setPreferredTextLanguage(subLang)
            }
        }
        player.trackSelectionParameters = paramsBuilder.build()

        val resumeMs = (session.resumeTicks / 10_000L).coerceAtLeast(0L)
        if (resumeMs > 5_000L) {
            // Snap to a keyframe within ±3 s: a frame-exact resume decodes and drops everything
            // from the previous keyframe, which delays the first frame on 4K HEVC.
            seekFast(resumeMs)
        }
        player.prepare()
        if (viewModel.isSyncPlayActive()) {
            // The group starts playback for everyone once all members report Ready.
            player.pause()
        } else if (sleepTimerHoldsPause) {
            // The sleep timer fired while this item was loading: it stays paused.
            player.pause()
        } else {
            player.play()
        }
        viewModel.reportStart(resumeMs, buildLiveReportState())
    }

    LaunchedEffect(player, state.selectedSpeed) {
        player.setPlaybackSpeed(state.selectedSpeed)
    }

    // Track position & report progress to Jellyfin every 10s while actively playing in the
    // foreground. Pause/resume transitions report immediately in onPlayWhenReadyChanged, and
    // backgrounding sends a stop report — never keep pinging paused progress from an idle TV,
    // which would keep bumping an older episode's LastPlayedDate over another device's progress.
    LaunchedEffect(player, state.session?.itemId) {
        var lastReportAt = System.currentTimeMillis()
        while (true) {
            isPlaying = player.isPlaying
            currentPosMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.coerceAtLeast(0L)
            val now = System.currentTimeMillis()
            if (isPlayerForeground && player.isPlaying &&
                now - lastReportAt >= PROGRESS_REPORT_INTERVAL_MS && state.session != null
            ) {
                lastReportAt = now
                viewModel.reportProgress(currentPosMs, isPaused = false, buildLiveReportState())
            }
            // 4 Hz while the OSD (time label / seek bar) is on screen, 2 Hz otherwise.
            delay(if (osdVisible) 250L else 500L)
        }
    }

    // Stop the previous stream while the next one is resolved (next episode, version / quality /
    // audio switch, retry) so it doesn't keep downloading and decoding in the background,
    // competing with the new PlaybackInfo request and start-up buffering.
    LaunchedEffect(player, state.isLoading) {
        if (state.isLoading && player.playbackState != Player.STATE_IDLE) {
            player.stop()
        }
    }

    // Watch-time limit / bedtime: count time while playing; stop when the VM says time is up.
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var last = android.os.SystemClock.elapsedRealtime()
        try {
            while (true) {
                delay(15_000L)
                val now = android.os.SystemClock.elapsedRealtime()
                viewModel.addWatchTime(now - last)
                last = now
            }
        } finally {
            viewModel.addWatchTime(android.os.SystemClock.elapsedRealtime() - last)
        }
    }
    // Keyed on isPlaying too: a Play key / Assistant "play" behind the message is paused again.
    LaunchedEffect(player, state.watchTimeBlocked, isPlaying) {
        if (state.watchTimeBlocked && player.playWhenReady) player.pause()
    }

    // Pause playback if the "Are you still watching?" binge prompt opens.
    LaunchedEffect(player, state.showStillWatchingPrompt) {
        if (state.showStillWatchingPrompt && player.playWhenReady) {
            player.pause()
        }
    }

    // Live TV numeric remote entry (0-9): commit buffered channel number after 1.5 s.
    LaunchedEffect(player, channelNumberBuffer) {
        if (channelNumberBuffer.isEmpty()) return@LaunchedEffect
        delay(1500L)
        val number = channelNumberBuffer
        channelNumberBuffer = ""
        viewModel.tuneChannelByNumber(number, player.currentPosition.coerceAtLeast(0L), buildLiveReportState())
    }

    val useAssOverlay = state.assSubtitleMode == AssSubtitleMode.STYLED && state.activeAssCues.isNotEmpty()

    // Auto-hide Netflix OSD after 4.5s of no remote interaction
    val isScrubbing by remember { derivedStateOf { scrubPreviewMs != null } }
    LaunchedEffect(osdVisible, activeSheet, showEpisodesDrawer, isScrubbing, isPlaying) {
        if (osdVisible && activeSheet == null && !showEpisodesDrawer && !isScrubbing && isPlaying) {
            // Restarts the countdown on every key press without recomposing on each press.
            snapshotFlow { lastInteractionTick.longValue }.collectLatest {
                delay(4500L)
                osdVisible = false
            }
        }
    }

    // Seek-bar scrubbing only moves the preview; the actual (keyframe-snapped) seek is debounced so
    // holding the D-pad doesn't fire a seek — and a decoder flush — on every step.
    LaunchedEffect(player) {
        snapshotFlow { scrubPreviewMs }.collectLatest { target ->
            if (target != null) {
                delay(SCRUB_SEEK_DEBOUNCE_MS)
                seekFast(target)
            }
        }
    }

    val session = state.session

    // Loop-safe auto-skip of recaps, intros, commercials and previews. Evaluated on position updates
    // (not as a composition key), reading the latest session so markers that arrive after playback
    // started are honoured.
    LaunchedEffect(player, session?.itemId) {
        snapshotFlow { currentPosMs }.collect {
            val activeSession = state.session ?: return@collect
            // Only evaluate once the new item is actually loaded and ready; right after a session switch
            // currentPosMs can still hold the previous item's position.
            if (state.isLoading || player.playbackState != Player.STATE_READY) return@collect
            val liveTicks = player.currentPosition.coerceAtLeast(0L) * 10_000L
            val candidate = AutoSkipHelper.autoSkipCandidate(
                itemId = activeSession.itemId,
                segments = AutoSkipHelper.segmentsOf(activeSession),
                positionTicks = liveTicks,
                autoSkipIntro = state.autoSkipIntro,
                autoSkipRecap = state.autoSkipRecap,
                alreadySkipped = skippedSegmentKeys,
                autoSkipCommercials = state.autoSkipCommercials
            ) ?: return@collect
            skippedSegmentKeys = skippedSegmentKeys + candidate.key(activeSession.itemId)
            val startMs = candidate.startTicks / 10_000L
            val targetMs = candidate.endTicks / 10_000L
            seekExact(targetMs)
            // Watch Together: keep the group on the same frame as this TV.
            if (viewModel.isSyncPlayActive()) viewModel.notifySyncPlaySeek(targetMs)
            currentPosMs = targetMs
            autoSkipUndoPrompt = candidate.type to startMs
        }
    }

    LaunchedEffect(autoSkipUndoPrompt) {
        if (autoSkipUndoPrompt != null) {
            delay(4000L)
            autoSkipUndoPrompt = null
        }
    }

    // derivedStateOf: the screen only recomposes when these flip, not on every position tick.
    // Segment bands drawn on the seek bar (intro, recap, credits, commercials, previews).
    val skipSegmentsForBar = remember(session) { session?.let(AutoSkipHelper::segmentsOf).orEmpty() }

    // The segment offering a "Skip …" button right now (recap, intro, commercial, preview, or credits
    // when nothing plays next). derivedStateOf: recomposes only when the segment changes.
    // The segment list is built once per session (above), not on every position tick.
    val latestSkipSegments by rememberUpdatedState(skipSegmentsForBar)
    val activeSkipSegment by remember {
        derivedStateOf {
            val s = state.session ?: return@derivedStateOf null
            val hasUpNext = state.hasQueueNext || s.nextEpisodeId != null
            AutoSkipHelper.activeSkipSegment(latestSkipSegments, currentPosMs * 10_000L, hasUpNext)
        }
    }

    // nextEpisodeId arrives asynchronously after playback started; until then this stays false
    // (unless a queue — Play All / shuffle / playlist — has a next entry, which then wins).
    val showNextEpisode by remember {
        derivedStateOf {
            val s = state.session
            val pos = currentPosMs
            val dur = durationMs
            // Never on Live TV: a channel has no "end", and a live window's duration would trip the
            // last-25 s test and switch away from the channel.
            val hasNext = s != null && !s.isCinemaIntro && !s.isTrailer && !s.isLiveTv &&
                (state.hasQueueNext || s.nextEpisodeId != null)
            // Last 25 s, or the last fifth for short episodes (a fixed 25 s window with a 60 s
            // minimum never showed Up Next for short-form shows), or once playback has ended.
            s != null && hasNext && (
                (s.creditsStartTicks != null && pos * 10_000L >= s.creditsStartTicks) ||
                    (dur > 0L && pos >= dur - minOf(25_000L, dur / 5)) ||
                    playbackEnded
                )
        }
    }

    // Post-play for movies: from the credits (or the end, without credits markers) "More Like This"
    // offers titles the server has, instead of leaving the player on the last frame.
    var postPlayDismissedFor by remember { mutableStateOf<String?>(null) }
    val inPostPlayWindow by remember {
        derivedStateOf {
            val s = state.session ?: return@derivedStateOf false
            val isMovie = s.seriesId == null && !s.isTrailer && !s.isLiveTv && !s.isCinemaIntro &&
                s.nextEpisodeId == null && !state.hasQueueNext
            isMovie && (playbackEnded || (s.creditsStartTicks != null && currentPosMs * 10_000L >= s.creditsStartTicks))
        }
    }
    LaunchedEffect(inPostPlayWindow) {
        if (inPostPlayWindow) viewModel.loadPostPlay()
    }
    val showPostPlay = inPostPlayWindow && session != null &&
        state.postPlayForItemId == session.itemId && state.postPlayItems.isNotEmpty() &&
        postPlayDismissedFor != session.itemId && activeSheet == null && !showEpisodesDrawer &&
        !state.showStillWatchingPrompt && !state.isLoading &&
        // Starting another title on one TV would split a Watch Together group.
        !viewModel.isSyncPlayActive()
    val latestShowPostPlay by rememberUpdatedState(showPostPlay)
    LaunchedEffect(showPostPlay) {
        if (showPostPlay) osdVisible = false
    }

    val activeChapterName by remember {
        derivedStateOf { state.session?.chapters?.lastOrNull { it.startPositionMs <= currentPosMs }?.name }
    }

    // Reaching the end of the stream: roll straight into the next episode when autoplay is on
    // (after the outro/credits finish playing), otherwise leave the player instead of sitting
    // frozen on the last frame (movies, last episode, autoplay cancelled/off).
    LaunchedEffect(playbackEnded, state.isLoading) {
        if (!playbackEnded || state.isLoading) return@LaunchedEffect
        val s = state.session ?: return@LaunchedEffect
        if (s.isCinemaIntro) {
            viewModel.advanceCinemaIntro()
            return@LaunchedEffect
        }
        // A trailer ends by leaving: the (app-wide) play queue may still hold an earlier
        // Play All / Shuffle, and its next item has nothing to do with this trailer.
        if (s.isTrailer) {
            delay(800L)
            if (playbackEnded) exitPlayer()
            return@LaunchedEffect
        }
        if (state.sleepTimerOption == SleepTimerOption.END_OF_VIDEO) {
            currentPlayer.pause()
            sleepTimerHoldsPause = true
            osdVisible = true
            viewModel.cancelAutoplayNext()
            sleepTimerJustFired = true
            viewModel.clearSleepTimer()
            sleepTimerHudText = strings.sleepTimerHudTriggered
            delay(4000L)
            sleepTimerHudText = null
            return@LaunchedEffect
        }
        val hasQueueNext = state.hasQueueNext
        val nextId = s.nextEpisodeId
        if (hasQueueNext && !state.autoplayCancelled) {
            delay(400L)
            if (state.isLoading || state.showStillWatchingPrompt) return@LaunchedEffect
            viewModel.playNextInQueueOrEpisode(
                currentPosMs = durationMs.coerceAtLeast(currentPosMs),
                reportState = buildLiveReportState(),
                fromAutoplay = true
            )
        } else if (!hasQueueNext && nextId != null && state.autoplayNextEpisode && !state.autoplayCancelled) {
            delay(400L) // let an in-flight Up Next countdown win if it's about to fire
            if (state.isLoading || state.showStillWatchingPrompt) return@LaunchedEffect
            // Checks the "Still watching?" limit before the session is stopped / anything moves.
            viewModel.playNextInQueueOrEpisode(
                currentPosMs = durationMs.coerceAtLeast(currentPosMs),
                reportState = buildLiveReportState(),
                fromAutoplay = true
            )
        } else if (!hasQueueNext && nextId == null) {
            // Keep the Up Next card up when autoplay is off/cancelled but something comes next;
            // only leave automatically when there's nothing to go to next.
            delay(1500L)
            // A movie's "More Like This" may still be loading (no credits markers): give it a moment,
            // and stay on it once it's up.
            if (s.seriesId == null) {
                kotlinx.coroutines.withTimeoutOrNull(POST_PLAY_WAIT_MS) {
                    snapshotFlow { state.postPlayForItemId == s.itemId }.first { it }
                }
                if (latestShowPostPlay) return@LaunchedEffect
            }
            if (playbackEnded) exitPlayer()
        }
    }

    // Pause screen: after PAUSE_INFO_DELAY_MS paused with no key presses, the controls give way to
    // the title, episode and synopsis over a dimmed frame. Any key brings the controls back.
    LaunchedEffect(
        isPlaying, state.isLoading, activeSheet, showEpisodesDrawer, state.showStillWatchingPrompt,
        playbackEnded, session?.itemId
    ) {
        val s = state.session
        if (isPlaying || state.isLoading || activeSheet != null || showEpisodesDrawer ||
            state.showStillWatchingPrompt || playbackEnded || s == null ||
            s.isTrailer || s.isCinemaIntro || s.isLiveTv ||
            // Watch Together pauses while the group waits for everyone; that isn't the user's pause.
            viewModel.isSyncPlayActive()
        ) {
            showPauseInfo = false
            return@LaunchedEffect
        }
        snapshotFlow { lastInteractionTick.longValue }.collectLatest {
            showPauseInfo = false
            // isPlaying is also false while buffering: only a real pause (playWhenReady off) counts.
            while (true) {
                delay(PAUSE_INFO_DELAY_MS)
                if (scrubPreviewMs == null && !player.playWhenReady) {
                    showPauseInfo = true
                    osdVisible = false
                    break
                }
            }
        }
    }

    // OLED screensaver while paused: after screensaverTimeoutMinutes of inactivity, dim to rotating fanart.
    LaunchedEffect(isPlaying, state.isLoading, state.screensaverTimeoutMinutes, showPausedScreensaver) {
        if (isPlaying || state.isLoading || state.screensaverTimeoutMinutes <= 0) {
            showPausedScreensaver = false
            return@LaunchedEffect
        }
        if (showPausedScreensaver) return@LaunchedEffect
        val timeoutMs = state.screensaverTimeoutMinutes * 60_000L
        var lastTick = lastInteractionTick.longValue
        while (true) {
            delay(timeoutMs)
            if (lastInteractionTick.longValue == lastTick) {
                showPausedScreensaver = true
                return@LaunchedEffect
            }
            lastTick = lastInteractionTick.longValue
        }
    }

    // Back closes an open side sheet or episodes drawer, then hides the OSD, and only then leaves the player.
    val playerSurfaceActive = session != null && !state.isLoading && state.errorMessage == null
    BackHandler(enabled = !hasExited && (activeSheet != null || showEpisodesDrawer || (osdVisible && playerSurfaceActive))) {
        when {
            activeSheet != null -> activeSheet = null
            showEpisodesDrawer -> showEpisodesDrawer = false
            else -> osdVisible = false
        }
    }

    val seekBy: (Long) -> Unit = { deltaMs ->
        val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        seekFast(target)
        viewModel.notifySyncPlaySeek(target)
        currentPosMs = target
    }
    /** Live TV timeshift: rewind / forward within the live window, never past the live edge. */
    val liveSeekBy: (Long) -> Unit = { deltaMs ->
        liveEdgeMs()?.let { edge ->
            val target = LiveRecovery.timeshiftTarget(player.currentPosition, deltaMs, edge)
            liveViewerTimeshifted = edge - target >= LiveRecovery.AT_LIVE_TOLERANCE_MS
            seekFast(target)
            currentPosMs = target
            liveBehindMs = edge - target
        }
    }
    val goLive: () -> Unit = {
        liveViewerTimeshifted = false
        liveRebufferedSinceLive = false
        liveBehindMs = 0L
        player.seekToDefaultPosition()
        if (!player.playWhenReady) togglePlayPause()
    }

    // SyncPlay: the server's timed commands, applied at the same monotonic instant on every TV.
    LaunchedEffect(player) {
        // Only the latest timed command may run: a stale "Unpause" must not fire after a newer
        // "Seek"/"Pause" (this TV would play while the group waits for everyone to be ready).
        var pendingCommand: Job? = null
        viewModel.syncPlayActions.collect { action ->
            pendingCommand?.cancel()
            when (action) {
                is SyncPlayAction.LoadItem -> {
                    val startMs = action.startPositionTicks / 10_000L
                    if (viewModel.isCurrentItem(action.itemId)) {
                        player.pause()
                        seekExact(startMs)
                        if (player.playbackState == Player.STATE_READY) {
                            viewModel.reportSyncPlayState(ready = true, positionMs = startMs, isPlaying = false)
                        }
                    } else {
                        viewModel.reportStopped(player.currentPosition.coerceAtLeast(0L))
                        viewModel.loadItem(action.itemId, resumeOverrideMs = startMs, fromSyncPlay = true)
                    }
                }
                is SyncPlayAction.Command -> pendingCommand = launch {
                    val positionMs = action.positionTicks / 10_000L
                    val waitMs = action.atLocalMs - android.os.SystemClock.elapsedRealtime()
                    when (action.command) {
                        "Unpause" -> {
                            if (waitMs > 0) delay(waitMs)
                            // Late (network delay): start where the group already is.
                            val lateMs = (android.os.SystemClock.elapsedRealtime() - action.atLocalMs).coerceAtLeast(0L)
                            val target = positionMs + lateMs
                            if (kotlin.math.abs(player.currentPosition - target) > SYNCPLAY_DRIFT_TOLERANCE_MS) {
                                seekExact(target)
                            }
                            player.play()
                        }
                        "Pause" -> {
                            if (waitMs > 0) delay(waitMs)
                            player.pause()
                            if (kotlin.math.abs(player.currentPosition - positionMs) > SYNCPLAY_DRIFT_TOLERANCE_MS) {
                                seekExact(positionMs)
                            }
                        }
                        "Seek" -> {
                            player.pause()
                            seekExact(positionMs)
                            currentPosMs = positionMs
                        }
                        "Stop" -> {
                            player.pause()
                            exitPlayer()
                        }
                    }
                    osdVisible = true
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.syncPlayNotices.collect { notice -> syncPlayNotice = notice }
    }
    LaunchedEffect(syncPlayNotice) {
        if (syncPlayNotice != null) {
            delay(3500L)
            syncPlayNotice = null
        }
    }

    // Next item in the queue, or the next episode. Shared by the remote's Next key and Jellyfin remote control.
    fun skipToNextItem() {
        viewModel.playNextInQueueOrEpisode(
            currentPosMs = player.currentPosition.coerceAtLeast(0L),
            reportState = buildLiveReportState()
        )
    }

    // Like every TV player: a few seconds in, Previous restarts the title; at the start it goes to
    // the previous queue item (when there is one).
    fun skipToPreviousItem() {
        if (player.currentPosition > PREVIOUS_RESTARTS_AFTER_MS || !viewModel.playPreviousInQueue(
                currentPosMs = player.currentPosition.coerceAtLeast(0L),
                reportState = buildLiveReportState()
            )
        ) {
            seekExact(0L)
            viewModel.notifySyncPlaySeek(0L)
            currentPosMs = 0L
        }
    }

    // Remote control from another Jellyfin app (phone, web) while this TV is playing.
    LaunchedEffect(player) {
        viewModel.remotePlaystate.collect { cmd ->
            when (cmd.command) {
                "Pause" -> if (player.playWhenReady) togglePlayPause()
                "Unpause" -> if (!player.playWhenReady) togglePlayPause()
                "PlayPause" -> togglePlayPause()
                "Stop" -> exitPlayer()
                "Seek" -> cmd.seekPositionTicks?.let { ticks ->
                    val target = ticks / 10_000L
                    seekExact(target)
                    viewModel.notifySyncPlaySeek(target)
                    currentPosMs = target
                }
                "Rewind" -> seekBy(-10_000L)
                "FastForward" -> seekBy(10_000L)
                "NextTrack" -> skipToNextItem()
                "PreviousTrack" -> skipToPreviousItem()
            }
            osdVisible = true
        }
    }

    // OK with the controls hidden goes to the floating button on screen (Skip Intro / Recap /
    // pre-roll, Up Next "Play now", auto-skip Undo). Those buttons never hold focus while the
    // controls are hidden, and reaching them through the OSD usually lost to their countdowns.
    val hiddenOsdOkAction: (() -> Unit)? = when {
        session == null -> null
        session.isCinemaIntro -> { { viewModel.skipCinemaIntros() } }
        activeSkipSegment != null -> {
            {
                activeSkipSegment?.let { segment ->
                    val target = segment.endTicks / 10_000L
                    seekExact(target)
                    viewModel.notifySyncPlaySeek(target)
                    currentPosMs = target
                }
            }
        }
        showNextEpisode && !showEpisodesDrawer && activeSheet == null && !state.showStillWatchingPrompt -> {
            { viewModel.playNextInQueueOrEpisode(currentPosMs, buildLiveReportState()) }
        }
        autoSkipUndoPrompt != null -> {
            {
                autoSkipUndoPrompt?.let { (_, seekBackMs) ->
                    seekExact(seekBackMs)
                    viewModel.notifySyncPlaySeek(seekBackMs)
                    currentPosMs = seekBackMs
                }
                autoSkipUndoPrompt = null
            }
        }
        else -> null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    // Any remote interaction restarts the OSD auto-hide timer.
                    lastInteractionTick.longValue += 1
                    // Paused screensaver: the first key only wakes it (it never takes focus, so the
                    // key would otherwise click, seek or toggle hidden controls underneath).
                    if (showPausedScreensaver) {
                        showPausedScreensaver = false
                        val code = keyEvent.nativeKeyEvent.keyCode
                        if (code != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && code != KeyEvent.KEYCODE_MEDIA_PLAY) {
                            return@onPreviewKeyEvent true
                        }
                    }
                    // Pause screen: the first key brings the controls back (Back included, so it never
                    // leaves the player); play/pause keys also resume.
                    if (showPauseInfo) {
                        showPauseInfo = false
                        val code = keyEvent.nativeKeyEvent.keyCode
                        if (code != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && code != KeyEvent.KEYCODE_MEDIA_PLAY) {
                            osdVisible = true
                            return@onPreviewKeyEvent true
                        }
                    }
                    // Loading spinner / error screen: let the Retry/Back buttons get normal key handling.
                    if (!playerSurfaceActive) return@onPreviewKeyEvent false
                    // Post-play: the D-pad and OK move through and pick "More Like This" titles.
                    if (showPostPlay && keyEvent.nativeKeyEvent.keyCode in POST_PLAY_NAV_KEYS) {
                        return@onPreviewKeyEvent false
                    }
                    // "Still watching?" prompt: its buttons get OK / D-pad, and the paused video
                    // must not seek or toggle the OSD underneath it.
                    if (state.showStillWatchingPrompt) return@onPreviewKeyEvent false
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            togglePlayPause()
                            osdVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PLAY -> {
                            if (!player.playWhenReady) togglePlayPause()
                            osdVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            if (player.playWhenReady) togglePlayPause()
                            osdVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                        KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            val delta = if (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_REWIND) -10_000L else 10_000L
                            if (session?.isLiveTv != true) {
                                seekBy(delta)
                                osdVisible = true
                            } else if (liveBehindMs != null) {
                                liveSeekBy(delta)
                                osdVisible = true
                            }
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_NEXT -> {
                            if (session?.isCinemaIntro == true) {
                                viewModel.skipCinemaIntros()
                            } else if (session?.isLiveTv != true && !viewModel.isSyncPlayActive()) {
                                // In Watch Together, changing title on one TV would split the group.
                                skipToNextItem()
                            }
                            osdVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                            if (session?.isLiveTv != true && session?.isCinemaIntro != true) {
                                if (viewModel.isSyncPlayActive()) {
                                    seekExact(0L)
                                    viewModel.notifySyncPlaySeek(0L)
                                    currentPosMs = 0L
                                } else {
                                    skipToPreviousItem()
                                }
                            }
                            osdVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER -> {
                            if (activeSheet != null || showEpisodesDrawer) false
                            else if (!osdVisible && hiddenOsdOkAction != null) {
                                hiddenOsdOkAction()
                                true
                            } else if (!osdVisible) {
                                osdVisible = true
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_CHANNEL_UP -> {
                            if (session?.isLiveTv == true && activeSheet == null) {
                                viewModel.surfChannel(+1, player.currentPosition.coerceAtLeast(0L), buildLiveReportState())
                                osdVisible = true
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                            if (session?.isLiveTv == true && activeSheet == null) {
                                viewModel.surfChannel(-1, player.currentPosition.coerceAtLeast(0L), buildLiveReportState())
                                osdVisible = true
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_LAST_CHANNEL -> {
                            if (session?.isLiveTv == true && activeSheet == null) {
                                viewModel.tunePreviousChannel(player.currentPosition.coerceAtLeast(0L), buildLiveReportState())
                            } else false
                        }
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (activeSheet != null || showEpisodesDrawer) false
                            else if (!osdVisible && session?.isLiveTv == true && state.liveTvChannels.size > 1) {
                                val delta = if (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP) +1 else -1
                                viewModel.surfChannel(delta, player.currentPosition.coerceAtLeast(0L), buildLiveReportState())
                                true
                            } else if (!osdVisible) {
                                osdVisible = true
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (activeSheet != null || showEpisodesDrawer) false
                            else if (!osdVisible && session?.isLiveTv != true) {
                                seekBy(-10_000L)
                                osdVisible = true
                                true
                            } else if (!osdVisible && session?.isLiveTv == true) {
                                // What's on, without the full controls.
                                viewModel.showChannelBanner()
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_SPACE -> {
                            if (activeSheet != null || showEpisodesDrawer) false
                            else {
                                togglePlayPause()
                                osdVisible = true
                                true
                            }
                        }
                        KeyEvent.KEYCODE_CAPTIONS -> {
                            activeSheet = if (activeSheet == PlayerSheet.CAPTIONS) null else PlayerSheet.CAPTIONS
                            osdVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> {
                            activeSheet = if (activeSheet == PlayerSheet.AUDIO) null else PlayerSheet.AUDIO
                            osdVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_INFO -> {
                            viewModel.toggleStreamInfo()
                            true
                        }
                        KeyEvent.KEYCODE_GUIDE -> {
                            if (session?.isLiveTv == true && state.liveTvChannels.isNotEmpty()) {
                                activeSheet = if (activeSheet == PlayerSheet.CHANNELS) null else PlayerSheet.CHANNELS
                                osdVisible = true
                                true
                            } else false
                        }
                        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                            if (session?.isLiveTv == true && activeSheet == null && !showEpisodesDrawer) {
                                val digit = keyEvent.nativeKeyEvent.keyCode - KeyEvent.KEYCODE_0
                                if (channelNumberBuffer.length < 5) {
                                    channelNumberBuffer += digit.toString()
                                }
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (activeSheet != null || showEpisodesDrawer) false
                            else if (!osdVisible && session?.isLiveTv != true) {
                                seekBy(10_000L)
                                osdVisible = true
                                true
                            } else if (!osdVisible && session?.isLiveTv == true && state.liveTvChannels.isNotEmpty()) {
                                // The channel list slides in from the right.
                                viewModel.hideChannelBanner()
                                activeSheet = PlayerSheet.CHANNELS
                                true
                            } else false
                        }
                        else -> false
                    }
                } else false
            }
            .focusRequester(rootFocusRequester)
            .focusable()
    ) {
        // The video surface stays composed across loads (next episode, version/quality switch,
        // retry): the SurfaceView isn't torn down and re-created each time, and on first start the
        // surface already exists when the decoder is configured. Loading / error states cover it.
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    // Keys are handled by the Compose root; the view must never take focus.
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
                // Stop the TV screensaver / sleep timer from kicking in mid-movie.
                view.keepScreenOn = isPlaying
                view.resizeMode = when (state.videoResizeMode) {
                    VideoResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    VideoResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    VideoResizeMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
                view.subtitleView?.let { sv ->
                    sv.visibility = if (useAssOverlay) View.GONE else View.VISIBLE
                    sv.setApplyEmbeddedStyles(false)
                    sv.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * state.subtitleFontScale)
                    val alphaInt = (state.subtitleBackgroundAlpha * 255f).toInt().coerceIn(0, 255)
                    val bgArgb = android.graphics.Color.argb(alphaInt, 0, 0, 0)
                    sv.setBottomPaddingFraction(state.subtitlePosition.bottomFraction)
                    sv.setStyle(
                        CaptionStyleCompat(
                            state.subtitleTextColor.argb.toInt(),
                            bgArgb,
                            android.graphics.Color.TRANSPARENT,
                            when (state.subtitleEdgeStyle) {
                                SubtitleEdgeStyle.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
                                SubtitleEdgeStyle.DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
                                SubtitleEdgeStyle.RAISED -> CaptionStyleCompat.EDGE_TYPE_RAISED
                                SubtitleEdgeStyle.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
                            },
                            android.graphics.Color.BLACK,
                            null
                        )
                    )
                }
            },
            // Detach on disposal so the player doesn't keep a listener + surface reference to a dead view.
            onRelease = { view -> view.player = null },
            modifier = Modifier.fillMaxSize()
        )

        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                CircularProgressIndicator(
                    color = colors.accent,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            state.watchTimeBlocked && state.errorMessage != null -> {
                // Time's up / bedtime: only Back, or more time with a parent's PIN.
                com.seerflix.tv.ui.components.WatchTimeBlockedScreen(
                    message = state.errorMessage!!,
                    onBack = exitPlayer,
                    onGrant = if (state.watchTimeCanGrant) {
                        { pin, minutes -> viewModel.grantMoreWatchTime(pin, minutes, currentPosMs) }
                    } else null
                )
            }
            state.errorMessage != null -> {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                val errorRetryFocusRequester = remember { FocusRequester() }
                LaunchedEffect(state.errorMessage) {
                    delay(60L)
                    runCatching { errorRetryFocusRequester.requestFocus() }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(state.errorMessage!!, color = colors.accent, fontSize = 16.sp)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HeroPillButton(
                            text = strings.commonRetry,
                            icon = Icons.Filled.Refresh,
                            isPrimary = true,
                            onClick = { viewModel.retryPlayback(currentPosMs) },
                            modifier = Modifier.focusRequester(errorRetryFocusRequester)
                        )
                        if (state.canOpenTrailerExternally) {
                            HeroPillButton(
                                text = "YouTube",
                                icon = Icons.AutoMirrored.Filled.OpenInNew,
                                isPrimary = false,
                                onClick = { viewModel.openTrailerExternally(context) }
                            )
                        } else if (session != null && !session.isTrailer) {
                            HeroPillButton(
                                text = AppStrings.current.actionExternalPlayer,
                                icon = Icons.AutoMirrored.Filled.OpenInNew,
                                isPrimary = false,
                                onClick = openExternalPlayer
                            )
                        }
                        HeroPillButton(
                            text = strings.commonBack,
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            isPrimary = false,
                            onClick = exitPlayer
                        )
                    }
                }
            }
            else -> {

                if (useAssOverlay) {
                    AssOverlayHost(
                        player = player,
                        cues = state.activeAssCues,
                        // Same sign as the ExoPlayer path: a positive offset delays subtitles.
                        offsetMs = state.subtitleOffsetMs,
                        fontScale = state.subtitleFontScale,
                        backgroundAlpha = state.subtitleBackgroundAlpha,
                        textColor = state.subtitleTextColor,
                        edgeStyle = state.subtitleEdgeStyle,
                        position = state.subtitlePosition
                    )
                }

                // Stream Info ("Stats for Nerds") HUD Badge (top-right)
                if (state.showStreamInfo && session != null) {
                    StreamInfoOverlay(
                        session = session,
                        selectedQuality = state.selectedQuality,
                        playbackSpeed = state.selectedSpeed,
                        liveStatsProvider = { liveStreamStats },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 28.dp, end = 48.dp)
                    )
                }

                // Subtitle/Audio Offset, Sleep Timer, SyncPlay, Channel Number, or Feedback Quick HUD Badge (top-center)
                val channelHud = channelNumberBuffer.takeIf { it.isNotEmpty() }?.let { typed ->
                    val target = com.seerflix.tv.core.data.LiveTvEpgHelper.channelForNumber(state.liveTvChannels, typed, allowPrefix = true)
                    if (target != null) "CH $typed  →  ${listOfNotNull(target.number, target.name).joinToString(" ")}" else "CH $typed"
                }
                (channelHud ?: subtitleOffsetHudText ?: audioOffsetHudText ?: sleepTimerHudText ?: syncPlayNotice ?: state.feedbackMessage)?.let { hudText ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.navBarBackground)
                            .border(1.dp, colors.badgeBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = hudText,
                            color = colors.white,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Skip Recap / Skip Intro / Auto-Skip Undo Floating Pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 48.dp, bottom = if (osdVisible) 136.dp else 48.dp)
                ) {
                    autoSkipUndoPrompt?.let { (segmentType, seekBackMs) ->
                        HeroPillButton(
                            text = when (segmentType) {
                                SkipSegmentType.RECAP -> strings.playerSkippedRecapUndo
                                SkipSegmentType.INTRO -> strings.playerSkippedIntroUndo
                                SkipSegmentType.COMMERCIAL -> strings.playerSkippedCommercialUndo
                                SkipSegmentType.PREVIEW -> strings.playerSkippedPreviewUndo
                                // Credits are never auto-skipped; kept for exhaustiveness.
                                SkipSegmentType.CREDITS -> strings.playerSkipCredits
                            },
                            icon = Icons.AutoMirrored.Filled.Undo,
                            isPrimary = false,
                            onClick = {
                                seekExact(seekBackMs)
                                viewModel.notifySyncPlaySeek(seekBackMs)
                                currentPosMs = seekBackMs
                                autoSkipUndoPrompt = null
                            }
                        )
                    }
                    // Post-play has its own "Watch Credits"; don't stack a Skip Credits pill on it.
                    activeSkipSegment?.takeUnless { showPostPlay && it.type == SkipSegmentType.CREDITS }?.let { segment ->
                        HeroPillButton(
                            text = when (segment.type) {
                                SkipSegmentType.RECAP -> strings.playerSkipRecap
                                SkipSegmentType.INTRO -> strings.playerSkipIntro
                                SkipSegmentType.CREDITS -> strings.playerSkipCredits
                                SkipSegmentType.COMMERCIAL -> strings.playerSkipCommercial
                                SkipSegmentType.PREVIEW -> strings.playerSkipPreview
                            },
                            icon = Icons.Filled.SkipNext,
                            isPrimary = true,
                            onClick = {
                                val target = segment.endTicks / 10_000L
                                seekExact(target)
                                viewModel.notifySyncPlaySeek(target)
                                currentPosMs = target
                            }
                        )
                    }
                    if (session?.isCinemaIntro == true) {
                        val badgeLabel = if (state.cinemaIntroTotal > 1) {
                            "${strings.playerCinemaIntroBadge} ${state.cinemaIntroIndex}/${state.cinemaIntroTotal}"
                        } else strings.playerCinemaIntroBadge
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(badgeLabel, color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            HeroPillButton(
                                text = strings.playerSkipCinemaIntro,
                                icon = Icons.Filled.SkipNext,
                                isPrimary = true,
                                onClick = { viewModel.skipCinemaIntros() }
                            )
                        }
                    }
                }

                // Next Episode Overlay Card (stays quietly on screen while the outro plays;
                // auto-play only advances once the video finishes so the outro is never cut short)
                if (showNextEpisode && session != null && !showEpisodesDrawer && activeSheet == null && !state.showStillWatchingPrompt) {
                    // An active queue decides what comes next (and its title), not the series order.
                    val upNextTitle = if (state.hasQueueNext) state.queueNextTitle else session.nextEpisodeTitle
                    NextEpisodeOverlayCard(
                        nextEpisodeTitle = upNextTitle ?: strings.playerNextEpisode,
                        onPlayNow = {
                            viewModel.playNextInQueueOrEpisode(currentPosMs, buildLiveReportState())
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 48.dp, bottom = if (osdVisible) 136.dp else 48.dp)
                    )
                }

                // "Are you still watching?" binge limit prompt
                if (state.showStillWatchingPrompt) {
                    StillWatchingOverlay(
                        nextTitle = state.pendingStillWatchingNextTitle,
                        onContinue = {
                            viewModel.confirmStillWatching(player.currentPosition.coerceAtLeast(0L), buildLiveReportState())
                        },
                        onExit = {
                            viewModel.dismissStillWatching()
                            exitPlayer()
                        }
                    )
                }

                val captionsActive = remember(tracksRevision, state.activeAssSubtitleIndex, state.burnInSubtitleIndex) {
                    state.activeAssSubtitleIndex != null ||
                        state.burnInSubtitleIndex != null ||
                        player.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
                }

                // Channel info banner (on tune, surf, Left / Right) while the full OSD is hidden.
                val bannerChannel = state.channelBannerChannelId
                    ?.takeIf { session?.isLiveTv == true && it == session.itemId }
                    ?.let { id -> state.liveTvChannels.firstOrNull { it.id == id } }
                val lastBannerChannel = remember { arrayOfNulls<com.seerflix.tv.core.model.LiveTvChannel>(1) }
                if (bannerChannel != null) lastBannerChannel[0] = bannerChannel
                AnimatedVisibility(
                    visible = bannerChannel != null && !osdVisible && activeSheet == null && !showEpisodesDrawer,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 48.dp, vertical = 36.dp)
                ) {
                    (bannerChannel ?: lastBannerChannel[0])?.let { ch ->
                        LiveChannelBanner(
                            channel = ch,
                            previousChannel = state.previousLiveChannelId?.let { prevId -> state.liveTvChannels.firstOrNull { it.id == prevId } },
                            liveScores = state.liveScores,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // OSD Overlay
                AnimatedVisibility(
                    visible = osdVisible && !showEpisodesDrawer && activeSheet == null && !state.showStillWatchingPrompt,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Legibility scrims over bright video (only while the OSD is visible):
                        // one cheap vertical gradient each, no blur.
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(220.dp)
                                .background(OSD_TOP_SCRIM)
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(300.dp)
                                .background(OSD_BOTTOM_SCRIM)
                        )
                        // Title + SyncPlay / Sleep Timer badges
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 48.dp, vertical = 28.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PlayerControlIcon(Icons.AutoMirrored.Filled.ArrowBack, strings.commonBack, onClick = exitPlayer)
                                Spacer(Modifier.width(18.dp))
                                Column {
                                    Text(
                                        text = session?.title.orEmpty(),
                                        color = colors.white,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val subtitleParts = listOfNotNull(
                                        session?.subtitle,
                                        activeChapterName
                                    )
                                    if (subtitleParts.isNotEmpty()) {
                                        Text(
                                            text = subtitleParts.joinToString(" • "),
                                            color = colors.textSecondary,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (state.sleepTimerOption != SleepTimerOption.OFF) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(colors.surfaceElevated.copy(alpha = 0.85f))
                                            .border(1.dp, colors.badgeBorder, RoundedCornerShape(16.dp))
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        val timerText = state.sleepTimerEndMs?.let { end ->
                                            val minsLeft = ((end - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                                            "${strings.playerSleepTimer}: ${strings.sleepTimerMinutesShort.format(minsLeft)}"
                                        } ?: "${strings.playerSleepTimer}: ${state.sleepTimerOption.localized(strings, state.session?.isLiveTv == true)}"
                                        Text(timerText, color = colors.white, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                state.syncPlayGroup?.let { group ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(colors.accent.copy(alpha = 0.22f))
                                            .border(1.dp, colors.accent, RoundedCornerShape(16.dp))
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Filled.Groups, contentDescription = null, tint = colors.white, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "${AppStrings.current.actionWatchTogether}: ${group.groupName} (${group.participants.size})",
                                            color = colors.white,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                OsdClock()
                            }
                        }

                        // Bottom scrubber & transport buttons
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 48.dp, vertical = 28.dp)
                        ) {
                            val liveChannel = if (session?.isLiveTv == true) {
                                state.liveTvChannels.firstOrNull { it.id == session.itemId }
                            } else null
                            if (liveChannel != null) {
                                LiveChannelBanner(
                                    channel = liveChannel,
                                    previousChannel = state.previousLiveChannelId?.let { prevId -> state.liveTvChannels.firstOrNull { it.id == prevId } },
                                    embedded = true,
                                    liveScores = state.liveScores,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else
                            // Position-dependent parts live in their own composable so the 2 Hz
                            // position updates only recompose the seek bar, not the whole OSD.
                            OsdSeekBar(
                                positionMs = { currentPosMs },
                                durationMs = { durationMs },
                                scrubPreviewMs = { scrubPreviewMs },
                                trickplayInfo = session?.trickplayInfo,
                                trickplayLoader = trickplayLoader,
                                chapters = session?.chapters.orEmpty(),
                                skipSegments = skipSegmentsForBar,
                                onScrub = { targetMs -> scrubPreviewMs = targetMs },
                                onScrubFinished = {
                                    val target = scrubPreviewMs
                                    scrubPreviewMs = null
                                    if (target != null) {
                                        seekFast(target)
                                        currentPosMs = target
                                        viewModel.notifySyncPlaySeek(target)
                                    }
                                }
                            )

                            // Subtle action label above the right-side icons when focused on TV
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(22.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                focusedOsdActionLabel?.let { label ->
                                    Text(
                                        text = label,
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    PlayerControlIcon(
                                        icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        label = if (isPlaying) strings.playerPause else strings.actionPlay,
                                        onClick = togglePlayPause,
                                        onFocusChange = { if (it) focusedOsdActionLabel = null },
                                        modifier = Modifier.focusRequester(playPauseFocusRequester)
                                    )
                                    if (session?.isLiveTv != true) {
                                        PlayerControlIcon(
                                            icon = Icons.Filled.Replay10,
                                            label = strings.playerBack10,
                                            onClick = { seekBy(-10_000L) },
                                            onFocusChange = { if (it) focusedOsdActionLabel = null }
                                        )
                                        PlayerControlIcon(
                                            icon = Icons.Filled.Forward10,
                                            label = strings.playerForward10,
                                            onClick = { seekBy(10_000L) },
                                            onFocusChange = { if (it) focusedOsdActionLabel = null }
                                        )
                                    } else if (liveBehindMs != null) {
                                        // Timeshift: the stream has a seekable live window.
                                        PlayerControlIcon(
                                            icon = Icons.Filled.Replay10,
                                            label = strings.playerBack10,
                                            onClick = { liveSeekBy(-10_000L) },
                                            onFocusChange = { if (it) focusedOsdActionLabel = null }
                                        )
                                        PlayerControlIcon(
                                            icon = Icons.Filled.Forward10,
                                            label = strings.playerForward10,
                                            onClick = { liveSeekBy(10_000L) },
                                            onFocusChange = { if (it) focusedOsdActionLabel = null }
                                        )
                                        if ((liveBehindMs ?: 0L) >= LiveRecovery.AT_LIVE_TOLERANCE_MS) {
                                            PlayerControlIcon(
                                                icon = Icons.Filled.FastForward,
                                                label = strings.playerGoLive,
                                                onClick = goLive,
                                                onFocusChange = { focused ->
                                                    if (focused) focusedOsdActionLabel = strings.playerGoLive
                                                    else if (focusedOsdActionLabel == strings.playerGoLive) focusedOsdActionLabel = null
                                                }
                                            )
                                        }
                                    }
                                    PlayerControlIcon(
                                        icon = Icons.Filled.ClosedCaption,
                                        label = strings.playerCaptions,
                                        showActiveDot = captionsActive,
                                        onClick = { activeSheet = PlayerSheet.CAPTIONS },
                                        onFocusChange = { focused ->
                                            if (focused) focusedOsdActionLabel = strings.playerCaptions
                                            else if (focusedOsdActionLabel == strings.playerCaptions) focusedOsdActionLabel = null
                                        }
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    OsdTimeText(
                                        isLiveTv = session?.isLiveTv == true,
                                        positionMs = { currentPosMs },
                                        durationMs = { durationMs },
                                        behindLiveMs = { liveBehindMs },
                                        speed = state.selectedSpeed
                                    )
                                    if (state.selectedSpeed != 1.0f) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.surfaceElevated)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("${state.selectedSpeed}x", color = colors.white, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (session?.isLiveTv == true && state.liveTvChannels.isNotEmpty()) {
                                        PlayerControlIcon(
                                            icon = Icons.Filled.LiveTv,
                                            label = strings.playerChannels,
                                            onClick = { activeSheet = PlayerSheet.CHANNELS },
                                            onFocusChange = { focused ->
                                                if (focused) focusedOsdActionLabel = strings.playerChannels
                                                else if (focusedOsdActionLabel == strings.playerChannels) focusedOsdActionLabel = null
                                            }
                                        )
                                        if (onOpenMultiview != null && session != null) {
                                            PlayerControlIcon(
                                                icon = Icons.Filled.GridView,
                                                label = strings.liveMultiview,
                                                onClick = { onOpenMultiview(session.itemId) },
                                                onFocusChange = { focused ->
                                                    if (focused) focusedOsdActionLabel = strings.liveMultiview
                                                    else if (focusedOsdActionLabel == strings.liveMultiview) focusedOsdActionLabel = null
                                                }
                                            )
                                        }
                                        if (state.previousLiveChannelId != null) {
                                            PlayerControlIcon(
                                                icon = Icons.Filled.History,
                                                label = strings.playerPreviousChannel,
                                                onClick = {
                                                    viewModel.tunePreviousChannel(player.currentPosition.coerceAtLeast(0L), buildLiveReportState())
                                                },
                                                onFocusChange = { focused ->
                                                    if (focused) focusedOsdActionLabel = strings.playerPreviousChannel
                                                    else if (focusedOsdActionLabel == strings.playerPreviousChannel) focusedOsdActionLabel = null
                                                }
                                            )
                                        }
                                    }
                                    if (state.drawerSeasons.isNotEmpty() || !session?.seriesId.isNullOrBlank()) {
                                        PlayerControlIcon(
                                            icon = Icons.AutoMirrored.Filled.List,
                                            label = strings.playerEpisodes,
                                            onClick = {
                                                viewModel.ensureDrawerLoaded()
                                                showEpisodesDrawer = true
                                            },
                                            onFocusChange = { focused ->
                                                if (focused) focusedOsdActionLabel = strings.playerEpisodes
                                                else if (focusedOsdActionLabel == strings.playerEpisodes) focusedOsdActionLabel = null
                                            }
                                        )
                                    }
                                    if (session?.isTrailer != true && session?.chapters.orEmpty().isNotEmpty()) {
                                        PlayerControlIcon(
                                            icon = Icons.Filled.Bookmarks,
                                            label = strings.playerChapters,
                                            onClick = { activeSheet = PlayerSheet.CHAPTERS },
                                            onFocusChange = { focused ->
                                                if (focused) focusedOsdActionLabel = strings.playerChapters
                                                else if (focusedOsdActionLabel == strings.playerChapters) focusedOsdActionLabel = null
                                            }
                                        )
                                    }
                                    PlayerControlIcon(
                                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                                        label = strings.playerAudio,
                                        onClick = { activeSheet = PlayerSheet.AUDIO },
                                        onFocusChange = { focused ->
                                            if (focused) focusedOsdActionLabel = strings.playerAudio
                                            else if (focusedOsdActionLabel == strings.playerAudio) focusedOsdActionLabel = null
                                        }
                                    )
                                    PlayerControlIcon(
                                        icon = Icons.Filled.Settings,
                                        label = strings.playerPlaybackSettings,
                                        onClick = { activeSheet = PlayerSheet.PLAYBACK },
                                        onFocusChange = { focused ->
                                            if (focused) focusedOsdActionLabel = strings.playerPlaybackSettings
                                            else if (focusedOsdActionLabel == strings.playerPlaybackSettings) focusedOsdActionLabel = null
                                        }
                                    )
                                    if (state.hasQueuePrevious) {
                                        PlayerControlIcon(
                                            icon = Icons.Filled.SkipPrevious,
                                            label = strings.playerPreviousTrack,
                                            onClick = {
                                                viewModel.playPreviousInQueue(currentPosMs, buildLiveReportState())
                                            },
                                            onFocusChange = { focused ->
                                                if (focused) focusedOsdActionLabel = strings.playerPreviousTrack
                                                else if (focusedOsdActionLabel == strings.playerPreviousTrack) focusedOsdActionLabel = null
                                            }
                                        )
                                    }
                                    if (state.hasQueueNext || session?.nextEpisodeId != null) {
                                        val nextLabel = state.queuePositionLabel?.let {
                                            "${strings.playerNextEpisode} (${strings.playerQueuePosition.format(it)})"
                                        } ?: strings.playerNextEpisode
                                        PlayerControlIcon(
                                            icon = Icons.Filled.SkipNext,
                                            label = nextLabel,
                                            onClick = {
                                                viewModel.playNextInQueueOrEpisode(currentPosMs, buildLiveReportState())
                                            },
                                            onFocusChange = { focused ->
                                                if (focused) focusedOsdActionLabel = nextLabel
                                                else if (focusedOsdActionLabel == nextLabel) focusedOsdActionLabel = null
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // In-Player Episodes Drawer Overlay
                if (showEpisodesDrawer) {
                    EpisodesDrawerOverlay(
                        seriesTitle = session?.title.orEmpty(),
                        seasons = state.drawerSeasons,
                        selectedSeason = state.drawerSelectedSeason,
                        episodes = state.drawerEpisodes,
                        isLoading = state.drawerEpisodesLoading,
                        currentEpisodeId = session?.itemId,
                        onSelectSeason = viewModel::selectDrawerSeason,
                        onSelectEpisode = { ep ->
                            if (ep.isAvailableInJellyfin) {
                                showEpisodesDrawer = false
                                viewModel.reportStopped(currentPosMs, buildLiveReportState())
                                viewModel.loadItem(ep.id)
                            }
                        },
                        onClose = { showEpisodesDrawer = false }
                    )
                }

                // Dedicated Jellyfin-style Player Side Sheets (Captions, Audio, Chapters, Playback Settings)
                when (activeSheet) {
                    PlayerSheet.CAPTIONS -> CaptionsSideSheet(
                        player = player,
                        tracksRevision = tracksRevision,
                        session = session,
                        isTrailer = session?.isTrailer == true,
                        subtitleFontScale = state.subtitleFontScale,
                        subtitleBackgroundAlpha = state.subtitleBackgroundAlpha,
                        subtitleTextColor = state.subtitleTextColor,
                        subtitleEdgeStyle = state.subtitleEdgeStyle,
                        subtitlePosition = state.subtitlePosition,
                        subtitleOffsetMs = state.subtitleOffsetMs,
                        assSubtitleMode = state.assSubtitleMode,
                        activeAssSubtitleIndex = state.activeAssSubtitleIndex,
                        burnInSubtitleIndex = state.burnInSubtitleIndex,
                        remoteSubtitles = state.remoteSubtitles,
                        remoteSubtitlesLoading = state.remoteSubtitlesLoading,
                        remoteSubtitleLanguage = state.remoteSubtitleLanguage,
                        downloadingSubtitleId = state.downloadingSubtitleId,
                        subtitleSearchMessage = state.subtitleSearchMessage,
                        onSetSubtitleAppearance = viewModel::setSubtitleAppearance,
                        onSetSubtitleStyle = viewModel::setSubtitleStyle,
                        onAdjustSubtitleOffset = viewModel::adjustSubtitleOffset,
                        onResetSubtitleOffset = viewModel::resetSubtitleOffset,
                        onSelectAssMode = { mode -> viewModel.setAssSubtitleMode(mode, currentPosMs) },
                        onSelectExternalAssTrack = { ext ->
                            viewModel.selectExternalAssTrack(ext, currentPosMs)
                            if (ext != null) activeSheet = null
                        },
                        onSelectBurnInSubtitle = { idx ->
                            activeSheet = null
                            viewModel.selectBurnInSubtitleTrack(idx, currentPosMs)
                        },
                        onLeaveBurnInForTextTrack = { textIdx ->
                            activeSheet = null
                            viewModel.selectBurnInSubtitleTrack(null, currentPosMs, textSubtitleIndex = textIdx)
                        },
                        onPickSubtitleLanguage = { lang -> viewModel.rememberSeriesTrackPick(subtitleLang = lang) },
                        onSearchRemoteSubtitles = viewModel::searchRemoteSubtitles,
                        onDownloadRemoteSubtitle = { subId ->
                            activeSheet = null
                            viewModel.downloadRemoteSubtitle(subId, currentPosMs)
                        },
                        onClose = { activeSheet = null }
                    )
                    PlayerSheet.AUDIO -> AudioSideSheet(
                        player = player,
                        tracksRevision = tracksRevision,
                        session = session,
                        isTrailer = session?.isTrailer == true,
                        selectedAudioStreamIndex = state.selectedAudioStreamIndex,
                        audioOffsetMs = state.audioOffsetMs,
                        audioPassthroughEnabled = state.audioPassthroughEnabled,
                        stereoDownmixEnabled = state.stereoDownmixEnabled,
                        nightModeEnabled = state.nightModeEnabled,
                        onToggleNightMode = viewModel::toggleNightMode,
                        onSelectServerAudioTrack = { idx, forceHls ->
                            activeSheet = null
                            viewModel.selectServerAudioTrack(idx, currentPosMs, forceHls = forceHls)
                        },
                        onPickAudioLanguage = { lang -> viewModel.rememberSeriesTrackPick(audioLang = lang) },
                        onAdjustAudioOffset = viewModel::adjustAudioOffset,
                        onResetAudioOffset = viewModel::resetAudioOffset,
                        onToggleAudioPassthrough = {
                            activeSheet = null
                            viewModel.toggleAudioPassthrough(currentPosMs)
                        },
                        onToggleStereoDownmix = {
                            activeSheet = null
                            viewModel.toggleStereoDownmix(currentPosMs)
                        },
                        onClose = { activeSheet = null }
                    )
                    PlayerSheet.CHAPTERS -> ChaptersSideSheet(
                        chapters = session?.chapters.orEmpty(),
                        trickplayInfo = session?.trickplayInfo,
                        trickplayLoader = trickplayLoader,
                        positionMs = { currentPosMs },
                        onJumpToChapter = { chapter ->
                            activeSheet = null
                            seekExact(chapter.startPositionMs)
                            viewModel.notifySyncPlaySeek(chapter.startPositionMs)
                            currentPosMs = chapter.startPositionMs
                        },
                        onClose = { activeSheet = null }
                    )
                    PlayerSheet.PLAYBACK -> PlaybackSettingsSideSheet(
                        session = session,
                        isLiveTv = session?.isLiveTv == true,
                        isTrailer = session?.isTrailer == true,
                        selectedSpeed = state.selectedSpeed,
                        selectedQuality = state.selectedQuality,
                        selectedMediaSourceId = state.selectedMediaSourceId,
                        videoResizeMode = state.videoResizeMode,
                        sleepTimerOption = state.sleepTimerOption,
                        autoSkipIntro = state.autoSkipIntro,
                        autoSkipRecap = state.autoSkipRecap,
                        autoSkipCommercials = state.autoSkipCommercials,
                        frameRateMatchMode = state.frameRateMatchMode,
                        showStreamInfo = state.showStreamInfo,
                        onSelectSpeed = viewModel::setPlaybackSpeed,
                        onSelectQuality = { preset ->
                            activeSheet = null
                            viewModel.selectQuality(preset, currentPosMs)
                        },
                        onSwitchMediaSource = { sourceId ->
                            activeSheet = null
                            viewModel.switchMediaSource(sourceId, currentPosMs)
                        },
                        onSelectResizeMode = viewModel::setVideoResizeMode,
                        onSelectSleepTimer = viewModel::setSleepTimer,
                        onToggleAutoSkipIntro = viewModel::toggleAutoSkipIntro,
                        onToggleAutoSkipRecap = viewModel::toggleAutoSkipRecap,
                        onToggleAutoSkipCommercials = viewModel::toggleAutoSkipCommercials,
                        onSelectFrameRateMatchMode = viewModel::setFrameRateMatchMode,
                        onToggleStreamInfo = viewModel::toggleStreamInfo,
                        onOpenExternalPlayer = {
                            activeSheet = null
                            player.pause()
                            openExternalPlayer()
                        },
                        onClose = { activeSheet = null }
                    )
                    PlayerSheet.CHANNELS -> ChannelsSideSheet(
                        channels = com.seerflix.tv.core.data.LiveTvEpgHelper.visibleChannels(
                            state.liveTvChannels, state.hiddenLiveChannelIds, keepId = session?.itemId
                        ),
                        currentChannelId = session?.itemId,
                        recentChannelIds = state.recentLiveChannelIds,
                        onSelectChannel = { channel ->
                            activeSheet = null
                            viewModel.tuneChannel(channel, player.currentPosition.coerceAtLeast(0L), buildLiveReportState())
                        },
                        onClose = { activeSheet = null }
                    )
                    null -> {}
                }

                AnimatedVisibility(
                    visible = showPostPlay,
                    enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(400)),
                    exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(200))
                ) {
                    PostPlayOverlay(
                        items = state.postPlayItems,
                        ended = playbackEnded,
                        onPlay = { item ->
                            viewModel.playPostPlayItem(item, currentPosMs, buildLiveReportState())
                        },
                        onDismiss = {
                            if (playbackEnded) exitPlayer() else postPlayDismissedFor = session?.itemId
                        }
                    )
                }

                AnimatedVisibility(
                    visible = showPauseInfo && !showPausedScreensaver && session != null,
                    enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(600)),
                    exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(250))
                ) {
                    session?.let { PauseInfoOverlay(session = it) }
                }

                if (showPausedScreensaver) {
                    com.seerflix.tv.ui.components.ScreensaverOverlay(
                        slides = state.screensaverSlides,
                        onDismiss = {
                            lastInteractionTick.longValue += 1
                            showPausedScreensaver = false
                        }
                    )
                }
            }
        }
    }
}

private fun Modifier.wrapAlignEnd(): Modifier = this



/**
 * Seek bar + trickplay preview. Reads the playback position through lambdas so only this
 * composable recomposes on position ticks / scrub steps.
 */
@Composable
internal fun OsdSeekBar(
    positionMs: () -> Long,
    durationMs: () -> Long,
    scrubPreviewMs: () -> Long?,
    trickplayInfo: TrickplayInfo?,
    trickplayLoader: TrickplayThumbnailLoader,
    chapters: List<ChapterMarker>,
    skipSegments: List<SkipSegment> = emptyList(),
    onScrub: (Long) -> Unit,
    onScrubFinished: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val duration = durationMs()
    val previewTargetMs = scrubPreviewMs()

    // Warm the trickplay sheet for the current position as soon as the OSD shows, so the first
    // scrub step already has a thumbnail.
    LaunchedEffect(trickplayInfo) {
        trickplayInfo?.cropForPosition(positionMs())?.let(trickplayLoader::prefetch)
    }

    // Seekbar Trickplay Thumbnail Preview
    if (previewTargetMs != null && duration > 0L) {
        val crop = trickplayInfo?.cropForPosition(previewTargetMs)
        val frac = (previewTargetMs.toFloat() / duration.toFloat()).coerceIn(0.05f, 0.95f)
        Row(modifier = Modifier.fillMaxWidth()) {
            if (frac > 0.06f) {
                Spacer(Modifier.weight(frac))
            }
            TrickplayPreviewCard(
                positionMs = previewTargetMs,
                crop = crop,
                loader = trickplayLoader
            )
            if (1f - frac > 0.06f) {
                Spacer(Modifier.weight(1f - frac))
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    val totalFloat = duration.coerceAtLeast(1L).toFloat()
    val accent = colors.accent
    var focused by remember { mutableStateOf(false) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                val native = event.nativeKeyEvent
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (duration <= 0L) return@onKeyEvent false
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            // Accelerates while the key is held: 10 s, then 30 s, then 60 s steps.
                            val stepMs = when {
                                native.repeatCount < 5 -> 10_000L
                                native.repeatCount < 15 -> 30_000L
                                else -> 60_000L
                            }
                            val direction = if (native.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1L else 1L
                            val base = scrubPreviewMs() ?: positionMs()
                            onScrub((base + direction * stepMs).coerceIn(0L, duration))
                        } else if (native.action == KeyEvent.ACTION_UP) {
                            onScrubFinished()
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (scrubPreviewMs() != null) {
                            if (native.action == KeyEvent.ACTION_UP) onScrubFinished()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
            .focusable()
    ) {
        // Lightweight seek bar (replaces Material3 Slider, whose vertical-bar thumb and gapped
        // track rendered as stray bars over the video): track, progress, chapter ticks, and a
        // round thumb only while focused. Position is read here (draw phase) so playback ticks
        // only redraw the bar instead of recomposing it.
        val barPosMs = scrubPreviewMs() ?: positionMs()
        val frac = (barPosMs.toFloat() / totalFloat).coerceIn(0f, 1f)
        val trackHeight = if (focused) 6.dp.toPx() else 4.dp.toPx()
        val centerY = size.height / 2f
        val radius = trackHeight / 2f
        drawRoundRect(
            color = Color(0x55FFFFFF),
            topLeft = Offset(0f, centerY - radius),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(radius, radius)
        )
        if (frac > 0f) {
            drawRoundRect(
                color = accent,
                topLeft = Offset(0f, centerY - radius),
                size = Size(size.width * frac, trackHeight),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
        if (duration > 0L) {
            // Skippable segments as bands over the track: commercials in amber, the rest in white.
            skipSegments.forEach { segment ->
                val startX = size.width * ((segment.startTicks / 10_000L).toFloat() / totalFloat).coerceIn(0f, 1f)
                val endX = size.width * ((segment.endTicks / 10_000L).toFloat() / totalFloat).coerceIn(0f, 1f)
                if (endX - startX >= 1f) {
                    drawRect(
                        color = if (segment.type == SkipSegmentType.COMMERCIAL) Color(0xCCFFB300) else Color(0x73FFFFFF),
                        topLeft = Offset(startX, centerY - radius),
                        size = Size(endX - startX, trackHeight)
                    )
                }
            }
            chapters.forEach { ch ->
                if (ch.startPositionMs > 0L && ch.startPositionMs < duration) {
                    val x = size.width * (ch.startPositionMs.toFloat() / totalFloat)
                    drawLine(
                        color = Color.White.copy(alpha = 0.85f),
                        start = Offset(x, centerY - radius),
                        end = Offset(x, centerY + radius),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }
        if (focused) {
            drawCircle(color = Color.White, radius = 8.dp.toPx(), center = Offset(size.width * frac, centerY))
        }
    }
}

/** The time of day in the OSD's top corner, in the TV's 12 / 24-hour setting. */
@Composable
private fun OsdClock() {
    val context = LocalContext.current
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            value = System.currentTimeMillis()
        }
    }
    Text(
        text = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(nowMs)),
        color = SeerflixTokens.colors.white,
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun OsdTimeText(
    isLiveTv: Boolean,
    positionMs: () -> Long,
    durationMs: () -> Long,
    behindLiveMs: () -> Long? = { null },
    speed: Float = 1f
) {
    val colors = SeerflixTokens.colors
    // Minute precision: recomposes when the minute changes, not on every position tick.
    val remainingMinuteMs = if (isLiveTv) 0L else {
        val left = durationMs() - positionMs()
        if (left > 0L) (left / 60_000L + 1) * 60_000L else 0L
    }
    val endsAt = com.seerflix.tv.ui.components.rememberEndsAtLabel(remainingMinuteMs, speed)
    // Timeshifted live TV shows how far behind live it is ("-1:23").
    val behind = if (isLiveTv) behindLiveMs()?.takeIf { it >= LiveRecovery.AT_LIVE_TOLERANCE_MS } else null
    Text(
        text = when {
            behind != null -> "-${formatMs(behind)}"
            isLiveTv -> AppStrings.current.playerLive
            else -> "${formatMs(positionMs())} / ${formatMs(durationMs())}" + (endsAt?.let { "  ·  $it" } ?: "")
        },
        color = if (isLiveTv && behind == null) colors.accent else colors.textSecondary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold
    )
}


private enum class PlayerSheet {
    CAPTIONS,
    AUDIO,
    CHAPTERS,
    PLAYBACK,
    CHANNELS
}

@Composable
private fun ChannelsSideSheet(
    channels: List<com.seerflix.tv.core.model.LiveTvChannel>,
    currentChannelId: String?,
    recentChannelIds: List<String> = emptyList(),
    onSelectChannel: (com.seerflix.tv.core.model.LiveTvChannel) -> Unit,
    onClose: () -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    // All / Favorites / Recent, like a TiviMate channel-group switch.
    var filter by rememberSaveable { mutableStateOf(com.seerflix.tv.core.model.LiveTvFilter.ALL) }
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000L)
            value = System.currentTimeMillis()
        }
    }
    val shown = remember(channels, filter, recentChannelIds, nowMs) {
        val base = when (filter) {
            com.seerflix.tv.core.model.LiveTvFilter.RECENT ->
                com.seerflix.tv.core.data.LiveTvEpgHelper.recentChannels(channels, recentChannelIds)
            else -> channels.filter { filter.matches(it, recentChannelIds) }
        }
        base.map { ch ->
            val (cur, nxt) = com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(ch, nowMs)
            ch.copy(currentProgram = cur, nextProgram = nxt)
        }
    }
    val activeIdx = remember(shown, currentChannelId) {
        shown.indexOfFirst { it.id == currentChannelId }.coerceAtLeast(0)
    }
    val activeFocusRequester = remember { FocusRequester() }
    val closeFocusRequester = remember { FocusRequester() }
    val timeFmt = com.seerflix.tv.feature.home.rememberLiveTvClockFormatter(strings.languageCode)

    val channelListState = rememberLazyListState()
    LaunchedEffect(Unit) {
        if (shown.isNotEmpty()) runCatching { channelListState.scrollToItem(activeIdx) }
        delay(60L)
        if (shown.isNotEmpty()) {
            runCatching { activeFocusRequester.requestFocus() }
        } else {
            runCatching { closeFocusRequester.requestFocus() }
        }
    }

    PlayerSideSheet(
        title = strings.playerChannelsTitle,
        subtitle = channels.firstOrNull { it.id == currentChannelId }?.let { ch ->
            listOfNotNull(ch.number, ch.name).joinToString("  ")
        },
        icon = Icons.Filled.LiveTv,
        onClose = onClose,
        closeFocusRequester = closeFocusRequester,
        scrollable = false
    ) {
        val filters = buildList {
            add(com.seerflix.tv.core.model.LiveTvFilter.ALL to strings.liveFilterAll)
            if (channels.any { it.isFavorite }) add(com.seerflix.tv.core.model.LiveTvFilter.FAVORITES to strings.liveFilterFavorites)
            if (recentChannelIds.isNotEmpty()) add(com.seerflix.tv.core.model.LiveTvFilter.RECENT to strings.liveFilterRecent)
        }
        if (filters.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                filters.forEach { (f, label) ->
                    var chipFocused by remember { mutableStateOf(false) }
                    val selected = filter == f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                when {
                                    chipFocused -> colors.white
                                    selected -> colors.accent
                                    else -> colors.surface
                                }
                            )
                            .onFocusChanged { chipFocused = it.isFocused }
                            .clickable { filter = f }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = if (chipFocused) colors.deepBlack else colors.white, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            Text(if (channels.isEmpty()) strings.liveNoChannels else strings.liveFilterEmpty, color = colors.textSecondary, fontSize = 14.sp)
        } else {
            LazyColumn(
                state = channelListState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(shown.size, key = { idx -> shown[idx].id }) { idx ->
                    val ch = shown[idx]
                    ChannelSheetRow(
                        channel = ch,
                        isCurrent = ch.id == currentChannelId,
                        nowMs = nowMs,
                        timeFmt = timeFmt,
                        onClick = { onSelectChannel(ch) },
                        modifier = if (idx == activeIdx) Modifier.focusRequester(activeFocusRequester) else Modifier
                    )
                }
            }
        }
    }
}

/** One channel of the in-player list: number, logo, what's on with progress, and what's next. */
@Composable
private fun ChannelSheetRow(
    channel: com.seerflix.tv.core.model.LiveTvChannel,
    isCurrent: Boolean,
    nowMs: Long,
    timeFmt: java.time.format.DateTimeFormatter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val corner = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    val cur = channel.currentProgram
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(corner)
            .background(
                when {
                    focused -> colors.surfaceElevated
                    isCurrent -> colors.surfaceElevated.copy(alpha = 0.7f)
                    else -> colors.surface
                }
            )
            .then(
                if (focused) Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                else if (isCurrent) Modifier.border(1.dp, colors.accent.copy(alpha = 0.6f), corner)
                else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = channel.number.orEmpty(),
            color = colors.accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            modifier = Modifier.width(36.dp)
        )
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 32.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center
        ) {
            com.seerflix.tv.ui.components.SizedAsyncImage(
                url = channel.logoUrl,
                contentDescription = null,
                width = 44.dp,
                height = 28.dp,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.size(width = 44.dp, height = 28.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (channel.isFavorite) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFB300), modifier = Modifier.size(12.dp))
                }
                Text(
                    text = channel.name,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = cur?.title ?: strings.liveStream,
                color = colors.white,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (cur != null && cur.endMs > cur.startMs) {
                com.seerflix.tv.feature.home.LiveProgressBar(
                    fraction = cur.progressFraction(nowMs),
                    color = colors.accent,
                    modifier = Modifier.fillMaxWidth(0.85f),
                    height = 3.dp
                )
            }
            if (focused) {
                channel.nextProgram?.let { nxt ->
                    val at = if (nxt.startMs > 0L) timeFmt.format(java.time.Instant.ofEpochMilli(nxt.startMs)) else nxt.timeRangeLabel
                    Text(
                        strings.liveNextAt.format(nxt.title, at),
                        color = colors.textMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * TiviMate-style info banner: logo, number and name, what's on with time left and progress,
 * what's next, and the previous channel. [embedded] draws it without its own glass card (inside
 * the OSD, which already has a scrim).
 */
@Composable
internal fun LiveChannelBanner(
    channel: com.seerflix.tv.core.model.LiveTvChannel,
    previousChannel: com.seerflix.tv.core.model.LiveTvChannel?,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    liveScores: Map<String, com.seerflix.tv.core.data.LiveGame> = emptyMap()
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            delay(15_000L)
            value = System.currentTimeMillis()
        }
    }
    val timeFmt = com.seerflix.tv.feature.home.rememberLiveTvClockFormatter(strings.languageCode)
    val (cur, next) = remember(channel, nowMs / 60_000L) {
        com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(channel, nowMs)
    }
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .then(
                if (embedded) Modifier.padding(bottom = 6.dp)
                else Modifier
                    .clip(shape)
                    .background(Color(0xE6101010))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            )
    ) {
        Box(
            modifier = Modifier
                .size(width = 112.dp, height = 72.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            com.seerflix.tv.ui.components.SizedAsyncImage(
                url = channel.logoUrl,
                contentDescription = channel.name,
                width = 96.dp,
                height = 60.dp,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.size(width = 96.dp, height = 60.dp)
            )
        }
        Spacer(Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!channel.number.isNullOrBlank()) {
                    Text(channel.number, color = colors.accent, fontSize = 18.sp, fontWeight = FontWeight.Black)
                }
                Text(
                    channel.name,
                    color = colors.white,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (channel.isFavorite) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFB300), modifier = Modifier.size(15.dp))
                }
                val score = cur?.id?.let { liveScores[it] }
                if (score != null) {
                    com.seerflix.tv.ui.components.LiveScoreChip(score, fontSize = 14.sp)
                } else if (cur?.isLive == true) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFE53935))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(strings.liveBadgeLive, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            Text(
                text = listOfNotNull(cur?.title ?: strings.liveStream, cur?.episodeTitle ?: cur?.seasonEpisodeLabel)
                    .joinToString("  ·  "),
                color = colors.white,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (cur != null && cur.startMs > 0L && cur.endMs > cur.startMs) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        timeFmt.format(java.time.Instant.ofEpochMilli(cur.startMs)),
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    com.seerflix.tv.feature.home.LiveProgressBar(
                        fraction = cur.progressFraction(nowMs),
                        color = colors.accent,
                        modifier = Modifier.weight(1f),
                        height = 4.dp
                    )
                    Text(
                        timeFmt.format(java.time.Instant.ofEpochMilli(cur.endMs)),
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        strings.liveMinutesLeft.format(((cur.endMs - nowMs + 59_999L) / 60_000L).toInt().coerceAtLeast(0)),
                        color = colors.matchGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            val nextLine = next?.let { nxt ->
                val at = if (nxt.startMs > 0L) timeFmt.format(java.time.Instant.ofEpochMilli(nxt.startMs)) else nxt.timeRangeLabel
                strings.liveNextAt.format(nxt.title, at)
            }
            val prevLine = previousChannel?.let { prev ->
                "${strings.playerPreviousChannel}: ${listOfNotNull(prev.number, prev.name).joinToString(" ")}"
            }
            val footer = listOfNotNull(nextLine, prevLine).joinToString("     ")
            if (footer.isNotBlank()) {
                Text(footer, color = colors.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(18.dp))
        Text(
            timeFmt.format(java.time.Instant.ofEpochMilli(nowMs)),
            color = colors.white,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun PlayerControlIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showActiveDot: Boolean = false,
    onFocusChange: ((Boolean) -> Unit)? = null
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(if (focused) colors.white else colors.surface.copy(alpha = 0.72f))
            .then(if (focused) Modifier.border(2.dp, colors.accent, RoundedCornerShape(23.dp)) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                onFocusChange?.invoke(it.isFocused)
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (focused) colors.deepBlack else colors.white,
            modifier = Modifier.size(24.dp)
        )
        if (showActiveDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .size(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.accent)
            )
        }
    }
}

/**
 * Shared right-aligned Jellyfin-style side sheet. Leaves the left half of the screen clear with a
 * light scrim so live subtitle / caption style adjustments remain visible over the video.
 */
@Composable
private fun PlayerSideSheet(
    title: String,
    subtitle: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClose: () -> Unit,
    closeFocusRequester: FocusRequester = remember { FocusRequester() },
    scrollable: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x55000000))
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(460.dp)
                .fillMaxHeight()
                .background(colors.dialogSurface.copy(alpha = 0.96f))
                .border(1.dp, colors.badgeBorder)
                .padding(horizontal = 24.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = title,
                            color = colors.white,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                PlayerControlIcon(
                    icon = Icons.Filled.Close,
                    label = strings.commonClose,
                    onClick = onClose,
                    modifier = Modifier.focusRequester(closeFocusRequester)
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = colors.badgeBorder.copy(alpha = 0.6f))
            Spacer(Modifier.height(14.dp))

            if (scrollable) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            } else {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun SheetSectionHeader(title: String, showTopSpacer: Boolean = true) {
    val colors = SeerflixTokens.colors
    if (showTopSpacer) {
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = colors.badgeBorder.copy(alpha = 0.35f))
        Spacer(Modifier.height(4.dp))
    }
    Text(
        text = title,
        color = colors.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.5.sp
    )
}

@Composable
private fun CaptionsSideSheet(
    player: ExoPlayer,
    tracksRevision: Int,
    session: PlaybackSessionData?,
    isTrailer: Boolean,
    subtitleFontScale: Float,
    subtitleBackgroundAlpha: Float,
    subtitleTextColor: SubtitleTextColor,
    subtitleEdgeStyle: SubtitleEdgeStyle,
    subtitlePosition: SubtitlePosition,
    subtitleOffsetMs: Long,
    assSubtitleMode: AssSubtitleMode,
    activeAssSubtitleIndex: Int?,
    burnInSubtitleIndex: Int?,
    remoteSubtitles: List<RemoteSubtitleOption>,
    remoteSubtitlesLoading: Boolean,
    remoteSubtitleLanguage: String,
    downloadingSubtitleId: String?,
    subtitleSearchMessage: String?,
    onSetSubtitleAppearance: (Float, Float) -> Unit,
    onSetSubtitleStyle: (SubtitleTextColor?, SubtitleEdgeStyle?, SubtitlePosition?) -> Unit,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    onSelectAssMode: (AssSubtitleMode) -> Unit,
    onSelectExternalAssTrack: (ExternalSubtitleFile?) -> Unit,
    onSelectBurnInSubtitle: (Int?) -> Unit,
    /** Stop burning in and show this Jellyfin subtitle (null: automatic choice) instead. */
    onLeaveBurnInForTextTrack: (Int?) -> Unit,
    /** A subtitle language was picked by hand ("off" for none): remembered for the series. */
    onPickSubtitleLanguage: (String?) -> Unit,
    onSearchRemoteSubtitles: (String) -> Unit,
    onDownloadRemoteSubtitle: (String) -> Unit,
    onClose: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val firstFocusRequester = remember { FocusRequester() }

    val textGroups = remember(tracksRevision, player) {
        player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    }
    val selectedTextMime = textGroups
        .firstOrNull { it.isSelected }
        ?.let { group ->
            (0 until group.length)
                .firstOrNull { group.isTrackSelected(it) }
                ?.let { idx -> group.getTrackFormat(idx).sampleMimeType }
        }
    val isBitmapSubtitle = burnInSubtitleIndex != null ||
        selectedTextMime == MimeTypes.APPLICATION_PGS ||
        selectedTextMime == MimeTypes.APPLICATION_VOBSUB ||
        selectedTextMime == MimeTypes.APPLICATION_DVBSUBS
    val assExternalTracks = session?.externalSubtitleFiles.orEmpty().filter {
        it.codec.equals("ass", ignoreCase = true) ||
            it.codec.equals("ssa", ignoreCase = true) ||
            it.url.contains(".ass", ignoreCase = true) ||
            it.url.contains(".ssa", ignoreCase = true)
    }
    val bitmapSubtitleTracks = remember(session?.subtitleTracks) {
        session?.subtitleTracks.orEmpty().filter { JellyfinPlaybackManager.isImageBasedSubtitle(it.codec) }
    }
    val hasAnySubtitles = textGroups.isNotEmpty() || assExternalTracks.isNotEmpty() || (!isTrailer && bitmapSubtitleTracks.isNotEmpty())

    val activeCaptionLabel = remember(tracksRevision, activeAssSubtitleIndex, burnInSubtitleIndex, assExternalTracks, bitmapSubtitleTracks) {
        when {
            burnInSubtitleIndex != null -> {
                val bmp = bitmapSubtitleTracks.firstOrNull { it.index == burnInSubtitleIndex }
                listOfNotNull(
                    bmp?.language?.uppercase(),
                    bmp?.label?.takeIf { it.isNotBlank() },
                    strings.playerBurnInBadge
                ).distinct().joinToString(" • ").ifBlank { strings.playerBurnInBadge }
            }
            activeAssSubtitleIndex != null -> {
                val ext = assExternalTracks.firstOrNull { it.index == activeAssSubtitleIndex }
                listOfNotNull(ext?.language?.uppercase(), ext?.title?.takeIf { it.isNotBlank() })
                    .joinToString(" • ").ifBlank { strings.assStyled }
            }
            else -> textGroups.firstOrNull { it.isSelected }?.let { group ->
                val fmt = group.getTrackFormat(0)
                listOfNotNull(fmt.language?.uppercase(), fmt.label).joinToString(" • ").ifBlank { strings.settingsSubtitlesSection }
            } ?: strings.optionOff
        }
    }

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstFocusRequester.requestFocus() }
    }

    PlayerSideSheet(
        title = strings.playerCaptions,
        subtitle = activeCaptionLabel,
        icon = Icons.Filled.Subtitles,
        onClose = onClose,
        closeFocusRequester = if (isTrailer && !hasAnySubtitles) {
            firstFocusRequester
        } else {
            remember { FocusRequester() }
        }
    ) {
        SheetSectionHeader(strings.settingsSubtitlesSection, showTopSpacer = false)

        if (!hasAnySubtitles) {
            Text(
                text = strings.playerNoSubtitles,
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            TrackChoiceRow(
                label = strings.optionOff,
                selected = textGroups.none { it.isSelected } && activeAssSubtitleIndex == null && burnInSubtitleIndex == null,
                onClick = {
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                    onPickSubtitleLanguage(SeriesTrackChoice.SUBTITLES_OFF)
                    onSelectExternalAssTrack(null)
                    if (burnInSubtitleIndex != null) onSelectBurnInSubtitle(null)
                },
                modifier = Modifier.focusRequester(firstFocusRequester)
            )
            textGroups.forEachIndexed { idx, group ->
                val format = group.getTrackFormat(0)
                val isForced = (format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0
                val label = listOfNotNull(
                    format.language?.uppercase()?.takeIf { it != "UND" },
                    format.label?.takeIf { it.isNotBlank() },
                    if (isForced) strings.playerForcedBadge else null
                ).distinct().joinToString(" • ")
                    .ifBlank { strings.playerSubtitleTrackN.format(idx + 1) }
                TrackChoiceRow(
                    label = label,
                    selected = group.isSelected && activeAssSubtitleIndex == null && burnInSubtitleIndex == null,
                    onClick = {
                        player.trackSelectionParameters = player.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                            .build()
                        if (!isForced) onPickSubtitleLanguage(format.language)
                        // The styled ASS overlay hides ExoPlayer's SubtitleView; drop it so the
                        // chosen track is actually visible.
                        if (activeAssSubtitleIndex != null) onSelectExternalAssTrack(null)
                        // Leaving burn-in reloads the stream: carry this pick over to it.
                        if (burnInSubtitleIndex != null) {
                            onLeaveBurnInForTextTrack(
                                matchJellyfinSubtitleTrack(format, session?.subtitleTracks.orEmpty())?.index
                            )
                        }
                    }
                )
            }
        }

        // Image-based subtitles (PGS / VobSub / DVB) — surfaced in HLS and available for explicit server burn-in
        if (!isTrailer && bitmapSubtitleTracks.isNotEmpty()) {
            SheetSectionHeader(strings.playerBitmapBurnInSection)
            bitmapSubtitleTracks.forEach { track ->
                val label = listOfNotNull(
                    track.language?.uppercase()?.takeIf { it != "UND" },
                    track.label.takeIf { it.isNotBlank() },
                    track.codec?.uppercase(),
                    if (track.isForced) strings.playerForcedBadge else null,
                    strings.playerBurnInBadge
                ).distinct().joinToString(" • ")
                TrackChoiceRow(
                    label = label,
                    selected = burnInSubtitleIndex == track.index,
                    onClick = {
                        if (!track.isForced) onPickSubtitleLanguage(track.language)
                        onSelectBurnInSubtitle(track.index)
                    }
                )
            }
        }

        // ASS / SSA Anime & Styled Subtitle Engine
        if (!isTrailer && assExternalTracks.isNotEmpty()) {
            SheetSectionHeader(strings.playerAssEngine)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssSubtitleMode.entries.forEach { mode ->
                    SettingChip(
                        label = mode.localized(strings),
                        selected = assSubtitleMode == mode,
                        onClick = { onSelectAssMode(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            assExternalTracks.forEach { ext ->
                val label = listOfNotNull(
                    ext.language?.uppercase(),
                    ext.title.ifBlank { strings.playerAssTrackN.format(ext.index) },
                    ext.codec?.uppercase(),
                    if (ext.isForced) strings.playerForcedBadge else null
                ).distinct().joinToString(" • ")
                TrackChoiceRow(
                    label = label,
                    selected = activeAssSubtitleIndex == ext.index,
                    onClick = {
                        if (!ext.isForced) onPickSubtitleLanguage(ext.language)
                        onSelectExternalAssTrack(ext)
                    }
                )
            }
        }

        // Subtitle Timing Sync (±ms)
        if (!isTrailer) {
            val offsetSec = subtitleOffsetMs / 1000.0
            val offsetLabel = String.format(Locale.US, "%+.2fs", offsetSec)
            SheetSectionHeader(strings.playerSubtitleSync.format(offsetLabel))
            if (isBitmapSubtitle) {
                Text(
                    text = strings.playerSubtitleSyncBitmap,
                    color = Color(0xFFFFB74D),
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val syncModifier = if (!hasAnySubtitles) {
                    Modifier.weight(1f).focusRequester(firstFocusRequester)
                } else Modifier.weight(1f)
                SettingChip(label = "-0.5s", selected = false, onClick = { onAdjustSubtitleOffset(-500L) }, modifier = syncModifier)
                SettingChip(label = "-0.25s", selected = false, onClick = { onAdjustSubtitleOffset(-250L) }, modifier = Modifier.weight(1f))
                SettingChip(label = "0.0s", selected = subtitleOffsetMs == 0L, onClick = onResetSubtitleOffset, modifier = Modifier.weight(1f))
                SettingChip(label = "+0.25s", selected = false, onClick = { onAdjustSubtitleOffset(250L) }, modifier = Modifier.weight(1f))
                SettingChip(label = "+0.5s", selected = false, onClick = { onAdjustSubtitleOffset(500L) }, modifier = Modifier.weight(1f))
            }
        }

        // Live Caption Style Controls
        SheetSectionHeader(strings.playerCaptionStyle)

        Text(strings.playerSubtitleSize, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(strings.sizeSmall to 0.8f, strings.sizeMedium to 1.0f, strings.sizeLarge to 1.3f).forEach { (label, scale) ->
                SettingChip(
                    label = label,
                    selected = kotlin.math.abs(subtitleFontScale - scale) < 0.05f,
                    onClick = { onSetSubtitleAppearance(scale, subtitleBackgroundAlpha) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(strings.playerSubtitleBackground, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(strings.backgroundNone to 0f, "50%" to 0.5f, "80%" to 0.8f).forEach { (label, alpha) ->
                SettingChip(
                    label = label,
                    selected = kotlin.math.abs(subtitleBackgroundAlpha - alpha) < 0.05f,
                    onClick = { onSetSubtitleAppearance(subtitleFontScale, alpha) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(strings.settingsSubtitleColor, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SubtitleTextColor.entries.forEach { colorOption ->
                SettingChip(
                    label = colorOption.localized(strings),
                    selected = subtitleTextColor == colorOption,
                    onClick = { onSetSubtitleStyle(colorOption, null, null) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(strings.settingsSubtitleEdge, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SubtitleEdgeStyle.entries.forEach { edgeOption ->
                SettingChip(
                    label = edgeOption.localized(strings),
                    selected = subtitleEdgeStyle == edgeOption,
                    onClick = { onSetSubtitleStyle(null, edgeOption, null) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(strings.settingsSubtitlePosition, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubtitlePosition.entries.forEach { posOption ->
                SettingChip(
                    label = posOption.localized(strings),
                    selected = subtitlePosition == posOption,
                    onClick = { onSetSubtitleStyle(null, null, posOption) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // On-Demand Jellyfin Remote Subtitle Search / Download
        if (!isTrailer) {
            SheetSectionHeader(strings.playerSearchSubtitles)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("eng" to "EN", "spa" to "ES", "fra" to "FR", "jpn" to "JP").forEach { (code, label) ->
                    SettingChip(
                        label = label,
                        selected = remoteSubtitleLanguage == code,
                        onClick = { onSearchRemoteSubtitles(code) },
                        modifier = Modifier.weight(1f)
                    )
                }
                SettingChip(
                    label = if (remoteSubtitlesLoading) strings.playerSearching else strings.navSearch,
                    selected = false,
                    onClick = { onSearchRemoteSubtitles(remoteSubtitleLanguage) },
                    modifier = Modifier.weight(1.4f)
                )
            }
            subtitleSearchMessage?.let { msg ->
                Text(msg, color = colors.textSecondary, fontSize = 12.sp)
            }
            if (remoteSubtitles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    remoteSubtitles.take(5).forEach { sub ->
                        val details = listOfNotNull(
                            sub.format?.uppercase(),
                            sub.downloadCount?.let { strings.playerSubtitleDownloads.format(it) },
                            if (sub.communityRating != null) String.format(Locale.US, "★%.1f", sub.communityRating) else null
                        ).joinToString(" • ")
                        val label = if (details.isBlank()) sub.name else "${sub.name} ($details)"
                        TrackChoiceRow(
                            label = label,
                            selected = downloadingSubtitleId == sub.id,
                            onClick = { onDownloadRemoteSubtitle(sub.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioSideSheet(
    player: ExoPlayer,
    tracksRevision: Int,
    session: PlaybackSessionData?,
    isTrailer: Boolean,
    selectedAudioStreamIndex: Int?,
    audioOffsetMs: Long,
    audioPassthroughEnabled: Boolean,
    stereoDownmixEnabled: Boolean,
    nightModeEnabled: Boolean,
    onToggleNightMode: () -> Unit,
    onSelectServerAudioTrack: (Int, Boolean) -> Unit,
    /** An audio language was picked by hand: remembered for the series. */
    onPickAudioLanguage: (String?) -> Unit,
    onAdjustAudioOffset: (Long) -> Unit,
    onResetAudioOffset: () -> Unit,
    onToggleAudioPassthrough: () -> Unit,
    onToggleStereoDownmix: () -> Unit,
    onClose: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val firstFocusRequester = remember { FocusRequester() }

    val audioGroups = remember(tracksRevision, player) {
        player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    }
    val serverAudioTracks = session?.audioTracks.orEmpty()
    val useServerAudioList = !isTrailer && session?.isHls == true && serverAudioTracks.isNotEmpty()
    val activeServerAudioIndex = selectedAudioStreamIndex
        ?: session?.activeAudioStreamIndex
        ?: serverAudioTracks.firstOrNull { it.isDefault }?.index
        ?: serverAudioTracks.firstOrNull()?.index

    val activeAudioLabel = remember(tracksRevision, audioGroups, useServerAudioList, activeServerAudioIndex, serverAudioTracks) {
        if (useServerAudioList) {
            serverAudioTracks.firstOrNull { it.index == activeServerAudioIndex }?.let { formatServerAudioTrackLabel(it, strings) }
        } else {
            audioGroups.firstOrNull { it.isSelected }?.let { group ->
                formatAudioTrackLabel(group.getTrackFormat(0), 0, strings)
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstFocusRequester.requestFocus() }
    }

    val hasNoTracks = if (useServerAudioList) serverAudioTracks.isEmpty() else audioGroups.isEmpty()

    PlayerSideSheet(
        title = strings.playerAudio,
        subtitle = activeAudioLabel,
        icon = Icons.AutoMirrored.Filled.VolumeUp,
        onClose = onClose,
        closeFocusRequester = if (hasNoTracks && isTrailer) firstFocusRequester else remember { FocusRequester() }
    ) {
        SheetSectionHeader(strings.playerAudioTracks, showTopSpacer = false)
        if (useServerAudioList) {
            serverAudioTracks.forEachIndexed { idx, track ->
                TrackChoiceRow(
                    label = formatServerAudioTrackLabel(track, strings),
                    selected = track.index == activeServerAudioIndex,
                    onClick = {
                        if (track.index != activeServerAudioIndex) {
                            onPickAudioLanguage(track.language)
                            onSelectServerAudioTrack(track.index, false)
                        }
                    },
                    modifier = if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier
                )
            }
        } else if (audioGroups.isEmpty()) {
            Text(
                text = strings.playerNoAudioTracks,
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            audioGroups.forEachIndexed { idx, group ->
                val format = group.getTrackFormat(0)
                val label = formatAudioTrackLabel(format, idx, strings)
                val isSupportedLocally = group.isTrackSupported(0)
                TrackChoiceRow(
                    label = label,
                    selected = group.isSelected,
                    onClick = {
                        if (!group.isSelected) onPickAudioLanguage(format.language)
                        if (isSupportedLocally || isTrailer) {
                            player.trackSelectionParameters = player.trackSelectionParameters
                                .buildUpon()
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                                .build()
                        } else {
                            // Direct Play track cannot be decoded locally; fall back to server audio conversion.
                            val matchingServerTrack = serverAudioTracks.getOrNull(idx)
                                ?: serverAudioTracks.firstOrNull {
                                    SubtitleTrackSelector.normalizeLanguage(it.language) ==
                                        SubtitleTrackSelector.normalizeLanguage(format.language)
                                }
                            if (matchingServerTrack != null) {
                                onSelectServerAudioTrack(matchingServerTrack.index, true)
                            } else {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                                    .build()
                            }
                        }
                    },
                    modifier = if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier
                )
            }
        }

        if (!isTrailer) {
            // Audio Sync Offset (±ms)
            val audioOffsetLabel = String.format(Locale.US, "%+dms", audioOffsetMs)
            SheetSectionHeader(strings.playerAudioSync.format(audioOffsetLabel))
            Text(
                text = if (audioPassthroughEnabled) {
                    "${strings.playerAudioSyncHint} (PCM only — disabled during HDMI bitstream passthrough)"
                } else {
                    strings.playerAudioSyncHint
                },
                color = colors.textSecondary,
                fontSize = 11.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val offsetMod = if (hasNoTracks) Modifier.weight(1f).focusRequester(firstFocusRequester) else Modifier.weight(1f)
                SettingChip(label = "-250ms", selected = false, onClick = { onAdjustAudioOffset(-250L) }, modifier = offsetMod)
                SettingChip(label = "-50ms", selected = false, onClick = { onAdjustAudioOffset(-50L) }, modifier = Modifier.weight(1f))
                SettingChip(label = "0ms", selected = audioOffsetMs == 0L, onClick = onResetAudioOffset, modifier = Modifier.weight(1f))
                SettingChip(label = "+50ms", selected = false, onClick = { onAdjustAudioOffset(50L) }, modifier = Modifier.weight(1f))
                SettingChip(label = "+250ms", selected = false, onClick = { onAdjustAudioOffset(250L) }, modifier = Modifier.weight(1f))
            }

            SheetSectionHeader(strings.playerAudioRouting)
            TrackChoiceRow(
                label = strings.playerPassthrough,
                selected = audioPassthroughEnabled,
                onClick = onToggleAudioPassthrough
            )
            TrackChoiceRow(
                label = if (audioPassthroughEnabled) "${strings.playerDownmix} (PCM)" else strings.playerDownmix,
                selected = stereoDownmixEnabled,
                onClick = onToggleStereoDownmix
            )
            TrackChoiceRow(
                label = if (audioPassthroughEnabled) "${strings.playerNightMode} (PCM)" else strings.playerNightMode,
                selected = nightModeEnabled,
                onClick = onToggleNightMode
            )
            Text(
                text = if (audioPassthroughEnabled) {
                    "${strings.playerNightModeHint} (PCM only — turn off passthrough for bitstream tracks)"
                } else {
                    strings.playerNightModeHint
                },
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }
    }
}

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
private fun matchAudioGroupByFormat(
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
private fun matchJellyfinSubtitleTrack(fmt: androidx.media3.common.Format, tracks: List<TrackOption>): TrackOption? {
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
private fun findTextGroupForTrack(chosen: TrackOption, textGroups: List<Tracks.Group>): Tracks.Group? {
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

private fun formatServerAudioTrackLabel(track: TrackOption, strings: UiStrings): String {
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
private fun formatAudioTrackLabel(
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

@Composable
internal fun ChaptersSideSheet(
    chapters: List<ChapterMarker>,
    trickplayInfo: TrickplayInfo?,
    trickplayLoader: TrickplayThumbnailLoader,
    positionMs: () -> Long,
    onJumpToChapter: (ChapterMarker) -> Unit,
    onClose: () -> Unit
) {
    val strings = AppStrings.current
    // Position is read through derivedStateOf so the sheet (and the screen around it) only
    // recomposes when playback crosses a chapter boundary, not on every position tick.
    val activeIdx by remember(chapters) {
        derivedStateOf { chapters.indexOfLast { it.startPositionMs <= positionMs() }.coerceAtLeast(0) }
    }
    // Focus the playing chapter once when the sheet opens; don't pull focus back while the
    // user is scrolling and playback moves into the next chapter.
    val initialIdx = remember(chapters) { activeIdx }
    val activeChapterFocusRequester = remember { FocusRequester() }
    val closeFocusRequester = remember { FocusRequester() }
    val chapterListState = rememberLazyListState()

    LaunchedEffect(chapters.size) {
        if (chapters.isNotEmpty()) runCatching { chapterListState.scrollToItem(initialIdx) }
        delay(60L)
        if (chapters.isNotEmpty()) {
            runCatching { activeChapterFocusRequester.requestFocus() }
        } else {
            runCatching { closeFocusRequester.requestFocus() }
        }
    }

    PlayerSideSheet(
        title = strings.playerChaptersCount.format(chapters.size),
        subtitle = chapters.getOrNull(activeIdx)?.name,
        icon = Icons.Filled.Bookmarks,
        onClose = onClose,
        closeFocusRequester = closeFocusRequester,
        scrollable = false
    ) {
        LazyColumn(
            state = chapterListState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(chapters.size, key = { idx -> "${chapters[idx].startPositionMs}_$idx" }) { idx ->
                val chapter = chapters[idx]
                val isCurrent = idx == activeIdx
                ChapterRow(
                    chapter = chapter,
                    trickplayInfo = trickplayInfo,
                    trickplayLoader = trickplayLoader,
                    selected = isCurrent,
                    onClick = { onJumpToChapter(chapter) },
                    modifier = if (idx == initialIdx) Modifier.focusRequester(activeChapterFocusRequester) else Modifier
                )
            }
        }
    }
}

/**
 * A chapter with its thumbnail: the server's chapter image when there is one, otherwise the
 * trickplay frame at the chapter's start, otherwise just the time and name.
 */
@Composable
private fun ChapterRow(
    chapter: ChapterMarker,
    trickplayInfo: TrickplayInfo?,
    trickplayLoader: TrickplayThumbnailLoader,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    val crop = remember(chapter.startPositionMs, trickplayInfo) {
        if (chapter.imageUrl == null) trickplayInfo?.cropForPosition(chapter.startPositionMs) else null
    }
    var trickplayFrame by remember(crop) { mutableStateOf(crop?.let(trickplayLoader::peek)) }
    LaunchedEffect(crop) {
        if (crop != null && trickplayFrame == null) trickplayFrame = trickplayLoader.load(crop)
    }
    val hasThumb = chapter.imageUrl != null || crop != null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(corner)
            .background(
                when {
                    focused -> colors.surfaceElevated
                    selected -> colors.surfaceElevated.copy(alpha = 0.7f)
                    else -> colors.surface
                }
            )
            .then(
                if (focused) Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                else if (selected) Modifier.border(1.dp, colors.accent.copy(alpha = 0.6f), corner)
                else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasThumb) {
            Box(
                modifier = Modifier
                    .width(112.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black)
            ) {
                if (chapter.imageUrl != null) {
                    com.seerflix.tv.ui.components.SizedAsyncImage(
                        url = chapter.imageUrl,
                        contentDescription = null,
                        width = 112.dp,
                        height = 63.dp,
                        modifier = Modifier.fillMaxSize(),
                        maxRequestWidthPx = 320
                    )
                } else {
                    trickplayFrame?.let { frame ->
                        Image(
                            bitmap = frame,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = chapter.name,
                color = colors.white,
                fontSize = 13.sp,
                fontWeight = if (focused || selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatMs(chapter.startPositionMs),
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Text(AppStrings.current.commonActive, color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PlaybackSettingsSideSheet(
    session: PlaybackSessionData?,
    isTrailer: Boolean,
    isLiveTv: Boolean = false,
    selectedSpeed: Float,
    selectedQuality: QualityPreset,
    selectedMediaSourceId: String?,
    videoResizeMode: VideoResizeMode,
    sleepTimerOption: SleepTimerOption,
    autoSkipIntro: Boolean,
    autoSkipRecap: Boolean,
    autoSkipCommercials: Boolean,
    frameRateMatchMode: FrameRateMatchMode,
    showStreamInfo: Boolean,
    onSelectSpeed: (Float) -> Unit,
    onSelectQuality: (QualityPreset) -> Unit,
    onSwitchMediaSource: (String) -> Unit,
    onSelectResizeMode: (VideoResizeMode) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onToggleAutoSkipIntro: () -> Unit,
    onToggleAutoSkipRecap: () -> Unit,
    onToggleAutoSkipCommercials: () -> Unit,
    onSelectFrameRateMatchMode: (FrameRateMatchMode) -> Unit,
    onToggleStreamInfo: () -> Unit,
    onOpenExternalPlayer: () -> Unit,
    onClose: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val firstFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstFocusRequester.requestFocus() }
    }

    val summary = listOfNotNull(
        session?.resolutionLabel,
        selectedQuality.localized(strings),
        "${selectedSpeed}x"
    ).joinToString(" • ")

    PlayerSideSheet(
        title = strings.playerPlaybackSettings,
        subtitle = summary,
        icon = Icons.Filled.Settings,
        onClose = onClose
    ) {
        // Streaming Quality / Bitrate Cap
        if (!isTrailer) {
            SheetSectionHeader(strings.playerVideoQuality, showTopSpacer = false)
            QualityPreset.entries.forEachIndexed { idx, preset ->
                TrackChoiceRow(
                    label = preset.localized(strings),
                    selected = selectedQuality == preset,
                    onClick = { onSelectQuality(preset) },
                    modifier = if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier
                )
            }
        }

        // Versions & Editions (Multiple MediaSources)
        val sources = session?.mediaSources.orEmpty()
        if (!isTrailer && sources.size > 1) {
            SheetSectionHeader(strings.labelVersions)
            sources.forEach { src ->
                TrackChoiceRow(
                    label = src.displayLabel,
                    selected = src.id == (selectedMediaSourceId ?: session?.mediaSourceId),
                    onClick = { onSwitchMediaSource(src.id) }
                )
            }
        }

        // Aspect Ratio / Zoom Mode
        SheetSectionHeader(strings.playerAspectRatio, showTopSpacer = !isTrailer)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoResizeMode.entries.forEachIndexed { idx, mode ->
                SettingChip(
                    label = mode.localized(strings),
                    selected = videoResizeMode == mode,
                    onClick = { onSelectResizeMode(mode) },
                    modifier = if (isTrailer && idx == 0) {
                        Modifier.weight(1f).focusRequester(firstFocusRequester)
                    } else Modifier.weight(1f)
                )
            }
        }

        // Playback Speed
        SheetSectionHeader(strings.playerSpeed)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { spd ->
                SettingChip(
                    label = "${spd}x",
                    selected = selectedSpeed == spd,
                    onClick = { onSelectSpeed(spd) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Sleep Timer
        if (!isTrailer) {
            SheetSectionHeader(strings.playerSleepTimer)
            val sleepEntries = SleepTimerOption.entries
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sleepEntries.take(3).forEach { opt ->
                    SettingChip(
                        label = opt.localized(strings, isLiveTv),
                        selected = sleepTimerOption == opt,
                        onClick = { onSelectSleepTimer(opt) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sleepEntries.drop(3).forEach { opt ->
                    SettingChip(
                        label = opt.localized(strings, isLiveTv),
                        selected = sleepTimerOption == opt,
                        onClick = { onSelectSleepTimer(opt) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Display & Automation (Frame-Rate Matching & Auto-Skip)
        if (!isTrailer) {
            SheetSectionHeader(strings.playerAutomation)
            Text(strings.settingsFrameRateTitle, color = colors.textSecondary, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FrameRateMatchMode.entries.forEach { mode ->
                    SettingChip(
                        label = mode.localized(strings),
                        selected = frameRateMatchMode == mode,
                        onClick = { onSelectFrameRateMatchMode(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            TrackChoiceRow(
                label = strings.settingsAutoSkipIntroTitle,
                selected = autoSkipIntro,
                onClick = onToggleAutoSkipIntro
            )
            TrackChoiceRow(
                label = strings.settingsAutoSkipRecapTitle,
                selected = autoSkipRecap,
                onClick = onToggleAutoSkipRecap
            )
            TrackChoiceRow(
                label = strings.playerAutoSkipCommercials,
                selected = autoSkipCommercials,
                onClick = onToggleAutoSkipCommercials
            )
        }

        // Diagnostics & External Player
        SheetSectionHeader(strings.playerStreamInfo)
        TrackChoiceRow(
            label = strings.playerStreamInfo,
            selected = showStreamInfo,
            onClick = onToggleStreamInfo
        )
        if (!isTrailer) {
            TrackChoiceRow(
                label = strings.actionExternalPlayer,
                selected = false,
                onClick = onOpenExternalPlayer
            )
        }
    }
}

@Composable
private fun SettingChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(corner)
            .background(
                when {
                    selected -> colors.white
                    focused -> colors.surfaceElevated
                    else -> colors.surface
                }
            )
            .then(
                if (focused) Modifier.border(2.dp, colors.accent, corner)
                else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) colors.deepBlack else colors.white,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TrackChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(corner)
            .background(
                when {
                    focused -> colors.surfaceElevated
                    selected -> colors.surfaceElevated.copy(alpha = 0.7f)
                    else -> colors.surface
                }
            )
            .then(
                if (focused) Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                else if (selected) Modifier.border(1.dp, colors.accent.copy(alpha = 0.6f), corner)
                else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.white,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Text(AppStrings.current.commonActive, color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** A playing live stream stuck buffering this long is reopened. */
private const val LIVE_STALL_MS = 8_000L
/** Before the first frame: how long a channel may take to open before it counts as stuck. */
private const val LIVE_FIRST_FRAME_STALL_MS = 12_000L
private const val SUBTITLE_OFFSET_RELOAD_DEBOUNCE_MS = 800L
private const val SCRUB_SEEK_DEBOUNCE_MS = 300L
/** How long the end of a movie waits for its "More Like This" titles before leaving the player. */
private const val POST_PLAY_WAIT_MS = 4_000L
/** Keys the post-play row handles itself instead of the player's hidden-controls shortcuts. */
internal val POST_PLAY_NAV_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER
)
/** How long a pause lasts with no key presses before the "You're watching" screen appears. */
private const val PAUSE_INFO_DELAY_MS = 8_000L
/** Previous restarts the current title after this much playback, otherwise goes to the previous item. */
private const val PREVIOUS_RESTARTS_AFTER_MS = 5_000L
/** SyncPlay: skip a corrective seek when already this close to the group position. */
private const val SYNCPLAY_DRIFT_TOLERANCE_MS = 300L
internal const val ASS_TICK_MS = 100L
private const val PROGRESS_REPORT_INTERVAL_MS = 10_000L

private val OSD_TOP_SCRIM = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent))
private val OSD_BOTTOM_SCRIM = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))

internal fun QualityPreset.localized(s: UiStrings): String = when (this) {
    QualityPreset.AUTO -> s.qualityAuto
    else -> label
}

private fun AssSubtitleMode.localized(s: UiStrings): String = when (this) {
    AssSubtitleMode.STYLED -> s.assStyled
    AssSubtitleMode.BURN_IN -> s.assBurnIn
    AssSubtitleMode.PLAIN -> s.assPlain
}

private fun FrameRateMatchMode.localized(s: UiStrings): String = when (this) {
    FrameRateMatchMode.OFF -> s.optionOff
    FrameRateMatchMode.SEAMLESS_ONLY -> s.frameRateSeamless
    FrameRateMatchMode.ALWAYS -> s.frameRateAlways
}

private fun VideoResizeMode.localized(s: UiStrings): String = when (this) {
    VideoResizeMode.FIT -> s.resizeModeFit
    VideoResizeMode.FILL -> s.resizeModeFill
    VideoResizeMode.STRETCH -> s.resizeModeStretch
}

private fun SleepTimerOption.localized(s: UiStrings, isLiveTv: Boolean = false): String = when (this) {
    SleepTimerOption.OFF -> s.optionOff
    SleepTimerOption.MIN_15 -> s.sleepTimerMinutesShort.format(15)
    SleepTimerOption.MIN_30 -> s.sleepTimerMinutesShort.format(30)
    SleepTimerOption.MIN_45 -> s.sleepTimerMinutesShort.format(45)
    SleepTimerOption.MIN_60 -> s.sleepTimerMinutesShort.format(60)
    SleepTimerOption.END_OF_VIDEO -> if (isLiveTv) s.sleepTimerEndOfProgramme else s.sleepTimerEndOfVideo
}

internal fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

