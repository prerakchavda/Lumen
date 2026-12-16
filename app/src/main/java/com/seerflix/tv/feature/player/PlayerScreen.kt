package com.seerflix.tv.feature.player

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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.MICROS_PER_MS
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.SleepTimerOption
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.player.AudioDescriptionPicker
import com.seerflix.tv.core.player.AutoSkipHelper
import com.seerflix.tv.core.player.BufferingWatchdog
import com.seerflix.tv.core.player.FrameRateMatcher
import com.seerflix.tv.core.player.LiveRecovery
import com.seerflix.tv.core.player.PlaybackReportState
import com.seerflix.tv.core.player.PlayerTuning
import com.seerflix.tv.core.player.StablePlaybackEffect
import com.seerflix.tv.core.player.SubtitleTrackSelector
import com.seerflix.tv.core.player.TrickplayThumbnailLoader
import com.seerflix.tv.feature.settings.localized
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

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

    val engine = rememberPlaybackEngine(state, viewModel)
    val player = engine.player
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
        val vol = (player.volume * VOLUME_PERCENT_MAX).toInt().coerceIn(0, VOLUME_PERCENT_MAX)
        return PlaybackReportState(
            playMethod = state.session?.playMethod?.jellyfinValue,
            audioStreamIndex = state.selectedAudioStreamIndex ?: state.session?.activeAudioStreamIndex,
            subtitleStreamIndex = state.burnInSubtitleIndex ?: state.activeAssSubtitleIndex
                ?: state.selectedSubtitleStreamIndex,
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
        delay(FOCUS_SETTLE_MS)
        if (osdVisible) {
            runCatching { playPauseFocusRequester.requestFocus() }
        } else {
            // Keep focus on the player surface while the OSD is hidden so D-pad / media keys keep
            // reaching onPreviewKeyEvent instead of being lost (or moving focus to a floating pill).
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    PlayerLifecycleEffects(player, state, overlay, viewModel, ::buildLiveReportState)

    // True once the current item has played to its end (STATE_ENDED); cleared as soon as the
    // player leaves that state (next item buffering, seek back, retry).
    var playbackEnded by overlay.playbackEnded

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
                viewModel.reportProgress(
                    player.currentPosition.coerceAtLeast(0L),
                    !playWhenReady,
                    buildLiveReportState()
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                playbackEnded = playbackState == Player.STATE_ENDED
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        if (liveStreamStarted) liveRebufferedSinceLive = true
                        viewModel.reportSyncPlayState(
                            ready = false,
                            positionMs = player.currentPosition,
                            isPlaying = player.playWhenReady
                        )
                    }
                    Player.STATE_READY -> {
                        liveStreamStarted = true
                        viewModel.reportSyncPlayState(
                            ready = true,
                            positionMs = player.currentPosition,
                            isPlaying = player.playWhenReady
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
                    val describedTrackIndex = if (state.preferAudioDescription &&
                        state.requestedAudioStreamIndex == null
                    ) {
                        AudioDescriptionPicker.pick(containerAudioTracks, state.preferredAudioLang)?.index
                    } else {
                        null
                    }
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
                        val ordinal = requestedAudio?.let { req ->
                            containerAudioTracks.indexOfFirst { it.index == req }
                        }
                            ?: -1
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
                                viewModel.selectServerAudioTrack(
                                    requestedAudio,
                                    player.currentPosition.coerceAtLeast(0L),
                                    forceHls = true
                                )
                                return
                            }
                        }
                    }
                    val selectedAudioGroup = audioGroups.firstOrNull { it.isSelected }
                    val selectedAudioFmt = selectedAudioGroup
                        ?.let { g ->
                            (0 until g.length).firstOrNull {
                                g.isTrackSelected(
                                    it
                                )
                            }?.let { g.getTrackFormat(it) }
                        }
                    val selectedTextFmt = tracks.groups
                        .firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
                        ?.let { g ->
                            (0 until g.length).firstOrNull {
                                g.isTrackSelected(
                                    it
                                )
                            }?.let { g.getTrackFormat(it) }
                        }
                    val matchedAudioIdx = if (activeSession.isHls) {
                        state.selectedAudioStreamIndex ?: activeSession.activeAudioStreamIndex
                    } else {
                        val selectedOrdinal = selectedAudioGroup?.let { audioGroups.indexOf(it) } ?: -1
                        val byOrdinal = if (audioGroups.size == containerAudioTracks.size) {
                            containerAudioTracks.getOrNull(selectedOrdinal)?.index
                        } else {
                            null
                        }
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
                        ?: selectedTextFmt?.let { fmt ->
                            matchJellyfinSubtitleTrack(fmt, activeSession.subtitleTracks)?.index
                        }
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
                    behindLiveWindowRetries < MAX_LIVE_WINDOW_RETRIES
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
        engine.subtitleOffsetUsRef.set(state.subtitleOffsetMs * MICROS_PER_MS)
        if (!hasInitializedOffsetEffect) {
            hasInitializedOffsetEffect = true
            return@LaunchedEffect
        }
        // Loading a new item resets the offset to 0 — nothing to re-apply and no HUD needed.
        if (state.isLoading) return@LaunchedEffect
        val sec = state.subtitleOffsetMs / MS_PER_SECOND.toDouble()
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
                    player.setMediaItem(item, false)
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                }
            }
            delay(QUICK_HUD_MS - SUBTITLE_OFFSET_RELOAD_DEBOUNCE_MS)
        } else {
            delay(QUICK_HUD_MS)
        }
        subtitleOffsetHudText = null
    }

    // Night mode is applied live in the PCM chain (fades in/out, no reload).
    LaunchedEffect(state.nightModeEnabled) {
        engine.nightModeProcessor.setEnabled(state.nightModeEnabled)
    }

    // Apply live PCM audio sync offset & show quick HUD badge
    LaunchedEffect(state.audioOffsetMs) {
        engine.audioDelayProcessor.setDelayMs(state.audioOffsetMs)
        if (!hasInitializedAudioOffsetEffect) {
            hasInitializedAudioOffsetEffect = true
            return@LaunchedEffect
        }
        if (state.isLoading) return@LaunchedEffect
        val label = if (state.audioOffsetMs == 0L) "0ms" else String.format(Locale.US, "%+dms", state.audioOffsetMs)
        audioOffsetHudText = strings.playerAudioSyncHud.format(label)
        delay(QUICK_HUD_MS)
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
                delay(SLEEP_REACHED_HUD_MS)
                sleepTimerHudText = null
                return@LaunchedEffect
            }
            sleepTimerHudText = strings.sleepTimerHudCancelled
            delay(SLEEP_CANCEL_HUD_MS)
            sleepTimerHudText = null
            return@LaunchedEffect
        }
        val label = opt.localized(strings, state.session?.isLiveTv == true)
        sleepTimerHudText = strings.sleepTimerHudSet.format(label)
        launch {
            delay(QUICK_HUD_MS)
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
        delay(SLEEP_REACHED_HUD_MS)
        sleepTimerHudText = null
    }

    LaunchedEffect(player, state.showStreamInfo, state.session?.playSessionId) {
        overlay.liveStreamStats.value = null
        if (!state.showStreamInfo) return@LaunchedEffect
        val session = state.session ?: return@LaunchedEffect
        while (true) {
            overlay.liveStreamStats.value = player.sampleStreamStats(
                session,
                strings,
                detectedVideoFrameRate,
                activeVideoDecoderName,
                activeAudioDecoderName
            )
            delay(STATS_REFRESH_MS)
        }
    }

    // Apply 24fps / frame-rate matching strategy & optional Display.Mode on TV.
    // Declared before the media-setup effect: with Jellyfin's frame-rate metadata the display mode
    // switch (an HDMI resync of 1-3 s on most TVs) is requested before prepare() and overlaps with
    // initial buffering, instead of blanking the screen right after the first frame.
    LaunchedEffect(
        player,
        state.frameRateMatchMode,
        state.session?.isTrailer,
        detectedVideoFrameRate,
        state.videoFrameRateHint
    ) {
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
            delay(MS_PER_SECOND)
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
            delay(MS_PER_SECOND)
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
        engine.channelDownmixProcessor.setMaxOutputChannels(
            if (state.stereoDownmixEnabled) 2 else state.sinkMaxPcmChannels
        )
        // Drop the previous item's position so auto-skip / up-next don't evaluate the new item
        // against stale values before the progress loop catches up.
        currentPosMs = (session.resumeTicks / TICKS_PER_MS).coerceAtLeast(0L)
        durationMs = 0L
        player.bindPlaybackSource(context, viewModel.mediaHttpClient, session, state)

        val resumeMs = (session.resumeTicks / TICKS_PER_MS).coerceAtLeast(0L)
        if (resumeMs > RESUME_SNAP_THRESHOLD_MS) {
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

    val useAssOverlay = state.assSubtitleMode == AssSubtitleMode.STYLED && state.activeAssCues.isNotEmpty()

    // Auto-hide Netflix OSD after 4.5s of no remote interaction
    val isScrubbing by remember { derivedStateOf { scrubPreviewMs != null } }
    LaunchedEffect(osdVisible, activeSheet, showEpisodesDrawer, isScrubbing, isPlaying) {
        if (osdVisible && activeSheet == null && !showEpisodesDrawer && !isScrubbing && isPlaying) {
            // Restarts the countdown on every key press without recomposing on each press.
            snapshotFlow { lastInteractionTick.longValue }.collectLatest {
                delay(OSD_TIMEOUT_MS)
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
            val liveTicks = player.currentPosition.coerceAtLeast(0L) * TICKS_PER_MS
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
            val startMs = candidate.startTicks / TICKS_PER_MS
            val targetMs = candidate.endTicks / TICKS_PER_MS
            seekExact(targetMs)
            // Watch Together: keep the group on the same frame as this TV.
            if (viewModel.isSyncPlayActive()) viewModel.notifySyncPlaySeek(targetMs)
            currentPosMs = targetMs
            autoSkipUndoPrompt = candidate.type to startMs
        }
    }

    LaunchedEffect(autoSkipUndoPrompt) {
        if (autoSkipUndoPrompt != null) {
            delay(AUTO_SKIP_UNDO_MS)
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
            AutoSkipHelper.activeSkipSegment(latestSkipSegments, currentPosMs * TICKS_PER_MS, hasUpNext)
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
                (s.creditsStartTicks != null && pos * TICKS_PER_MS >= s.creditsStartTicks) ||
                    (dur > 0L && pos >= dur - minOf(UP_NEXT_WINDOW_MS, dur / UP_NEXT_DURATION_DIVISOR)) ||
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
            isMovie && (
                playbackEnded || (
                    s.creditsStartTicks != null &&
                        currentPosMs * TICKS_PER_MS >= s.creditsStartTicks
                    )
                )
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
            delay(TRAILER_EXIT_DELAY_MS)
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
            delay(SLEEP_REACHED_HUD_MS)
            sleepTimerHudText = null
            return@LaunchedEffect
        }
        val hasQueueNext = state.hasQueueNext
        val nextId = s.nextEpisodeId
        val canAdvance = hasQueueNext || (nextId != null && state.autoplayNextEpisode)
        if (canAdvance && !state.autoplayCancelled) {
            delay(AUTOPLAY_GRACE_MS) // let an in-flight Up Next countdown win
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
            delay(END_EXIT_DELAY_MS)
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
        isPlaying,
        state.isLoading,
        activeSheet,
        showEpisodesDrawer,
        state.showStillWatchingPrompt,
        playbackEnded,
        session?.itemId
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
        val timeoutMs = state.screensaverTimeoutMinutes * MS_PER_MINUTE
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
    BackHandler(
        enabled = !hasExited && (activeSheet != null || showEpisodesDrawer || (osdVisible && playerSurfaceActive))
    ) {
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

    val controls =
        RemoteControls(seekExact, seekBy, togglePlayPause, exitPlayer, ::skipToNextItem, ::skipToPreviousItem)
    PlayerRemoteEffects(player, overlay, viewModel, controls)
    val keyHandler = PlayerKeyHandler(player, overlay, viewModel, controls, liveSeekBy, ::buildLiveReportState)

    // OK with the controls hidden goes to the floating button on screen (Skip Intro / Recap /
    // pre-roll, Up Next "Play now", auto-skip Undo). Those buttons never hold focus while the
    // controls are hidden, and reaching them through the OSD usually lost to their countdowns.
    val hiddenOsdOkAction: (() -> Unit)? = when {
        session == null -> null
        session.isCinemaIntro -> { { viewModel.skipCinemaIntros() } }
        activeSkipSegment != null -> {
            {
                activeSkipSegment?.let { segment ->
                    val target = segment.endTicks / TICKS_PER_MS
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
                    keyHandler.handle(keyEvent.nativeKeyEvent.keyCode, state, hiddenOsdOkAction)
                } else {
                    false
                }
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
                useAssOverlay,
                activeSkipSegment,
                showNextEpisode,
                showPostPlay,
                activeChapterName,
                skipSegmentsForBar
            ),
            actions = PlayerOverlayActions(
                ::buildLiveReportState, seekFast, seekExact, openExternalPlayer,
                exitPlayer, togglePlayPause, seekBy, liveSeekBy, goLive, onOpenMultiview
            )
        )
    }
}
