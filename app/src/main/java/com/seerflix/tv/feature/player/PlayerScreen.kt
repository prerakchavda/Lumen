package com.seerflix.tv.feature.player

import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.FastForward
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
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
import androidx.media3.common.MediaMetadata
import com.seerflix.tv.core.player.SyncPlayAction
import com.seerflix.tv.core.model.SleepTimerOption
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.feature.settings.localized
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.player.AudioDelayProcessor
import com.seerflix.tv.core.player.ChannelDownmixProcessor
import com.seerflix.tv.core.player.NightModeProcessor
import com.seerflix.tv.core.player.AudioDescriptionPicker
import com.seerflix.tv.core.player.LiveRecovery
import com.seerflix.tv.core.player.BufferingWatchdog
import com.seerflix.tv.core.player.StablePlaybackEffect
import com.seerflix.tv.core.player.WatchTimeEffect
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

    val overlay = remember { PlayerOverlayState() }
    var isPlaying by overlay.isPlaying
    var currentPosMs by overlay.currentPosMs
    var durationMs by overlay.durationMs
    var osdVisible by overlay.osdVisible
    var activeSheet by overlay.activeSheet
    var showEpisodesDrawer by overlay.showEpisodesDrawer
    var showPausedScreensaver by overlay.showPausedScreensaver
    // Netflix-style "You're watching" screen a few seconds into a pause, with the controls hidden.
    var showPauseInfo by overlay.showPauseInfo
    var focusedOsdActionLabel by overlay.focusedOsdActionLabel
    var tracksRevision by overlay.tracksRevision
    var scrubPreviewMs by overlay.scrubPreviewMs
    var detectedVideoFrameRate by remember { mutableFloatStateOf(0f) }
    var activeVideoDecoderName by remember { mutableStateOf<String?>(null) }
    var activeAudioDecoderName by remember { mutableStateOf<String?>(null) }
    var liveStreamStats by overlay.liveStreamStats
    var initialSubtitleAppliedForPlaySession by remember { mutableStateOf<String?>(null) }
    var initialAudioAppliedForPlaySession by remember { mutableStateOf<String?>(null) }
    // Item the "prefer audio description" switch already moved to its described track (transcodes
    // need a reload for that, so it happens once per item and never fights a manual pick).
    var audioDescriptionAppliedForItem by remember { mutableStateOf<String?>(null) }
    // Segments (intro, recap, commercial, preview) already auto-skipped, keyed by SkipSegment.key(),
    // so rewinding into one after an Undo plays it instead of skipping again.
    var skippedSegmentKeys by remember { mutableStateOf(emptySet<String>()) }
    var autoSkipUndoPrompt by overlay.autoSkipUndoPrompt
    var subtitleOffsetHudText by overlay.subtitleOffsetHudText
    var audioOffsetHudText by overlay.audioOffsetHudText
    var sleepTimerHudText by overlay.sleepTimerHudText
    var syncPlayNotice by overlay.syncPlayNotice
    var channelNumberBuffer by overlay.channelNumberBuffer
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
    var liveBehindMs by overlay.liveBehindMs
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
    var playbackEnded by overlay.playbackEnded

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

    BindPlayerMediaSession(player, viewModel)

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
    StablePlaybackEffect(isPlaying, state.session?.playSessionId) {
        if (player.isPlaying) {
            liveReconnects = 0
            liveFreshSessions = 0
            transientIoRetries = 0
        }
    }

    LaunchedEffect(player, state.session?.playSessionId, state.session?.isLiveTv) {
        if (state.session?.isLiveTv != true) return@LaunchedEffect
        val watchdog = BufferingWatchdog()
        while (true) {
            delay(1_000L)
            val waiting = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING &&
                !viewModel.uiState.value.isLoading
            val limit = if (liveStreamStarted) LIVE_STALL_MS else LIVE_FIRST_FRAME_STALL_MS
            if (!watchdog.timedOut(liveReconnects, waiting, android.os.SystemClock.elapsedRealtime(), limit)) continue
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
    WatchTimeEffect(isPlaying, viewModel::addWatchTime)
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
    var postPlayDismissedFor by overlay.postPlayDismissedFor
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
        PlayerScreenContent(
            player = player,
            viewModel = viewModel,
            state = state,
            overlay = overlay,
            lastInteractionTick = lastInteractionTick,
            playPauseFocusRequester = playPauseFocusRequester,
            trickplayLoader = trickplayLoader,
            presentation = PlayerOverlayPresentation(
                useAssOverlay, activeSkipSegment, showNextEpisode,
                showPostPlay, activeChapterName, skipSegmentsForBar
            ),
            actions = PlayerOverlayActions(
                ::buildLiveReportState, seekFast, seekExact, openExternalPlayer,
                exitPlayer, togglePlayPause, seekBy, liveSeekBy, goLive, onOpenMultiview
            )
        )
    }
}
