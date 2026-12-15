package com.seerflix.tv.feature.player

import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.SleepTimerOption
import com.seerflix.tv.core.model.SubtitleEdgeStyle
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.model.VideoResizeMode
import com.seerflix.tv.core.player.LiveRecovery
import com.seerflix.tv.core.player.PlaybackReportState
import com.seerflix.tv.core.player.SEEK_STEP_MS
import com.seerflix.tv.core.player.SkipSegment
import com.seerflix.tv.core.player.SkipSegmentType
import com.seerflix.tv.core.player.TrickplayThumbnailLoader
import com.seerflix.tv.feature.settings.localized
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

internal data class PlayerOverlayPresentation(
    val useAssOverlay: Boolean,
    val activeSkipSegment: SkipSegment?,
    val showNextEpisode: Boolean,
    val showPostPlay: Boolean,
    val activeChapterName: String?,
    val skipSegmentsForBar: List<SkipSegment>
)

internal data class PlayerOverlayActions(
    val buildLiveReportState: () -> PlaybackReportState,
    val seekFast: (Long) -> Unit,
    val seekExact: (Long) -> Unit,
    val openExternalPlayer: () -> Unit,
    val exitPlayer: () -> Unit,
    val togglePlayPause: () -> Unit,
    val seekBy: (Long) -> Unit,
    val liveSeekBy: (Long) -> Unit,
    val goLive: () -> Unit,
    val onOpenMultiview: ((String) -> Unit)?
)

/** Draws the video surface and player overlays; playback lifecycle and input remain in PlayerScreen. */
@OptIn(UnstableApi::class)
@Composable
internal fun BoxScope.PlayerScreenContent(
    player: ExoPlayer,
    viewModel: PlayerViewModel,
    state: PlayerUiState,
    overlay: PlayerOverlayState,
    lastInteractionTick: MutableLongState,
    playPauseFocusRequester: FocusRequester,
    trickplayLoader: TrickplayThumbnailLoader,
    presentation: PlayerOverlayPresentation,
    actions: PlayerOverlayActions
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val context = LocalContext.current
    val session = state.session
    var isPlaying by overlay.isPlaying
    var currentPosMs by overlay.currentPosMs
    var durationMs by overlay.durationMs
    var osdVisible by overlay.osdVisible
    var activeSheet by overlay.activeSheet
    var showEpisodesDrawer by overlay.showEpisodesDrawer
    var showPausedScreensaver by overlay.showPausedScreensaver
    var showPauseInfo by overlay.showPauseInfo
    var focusedOsdActionLabel by overlay.focusedOsdActionLabel
    var tracksRevision by overlay.tracksRevision
    var scrubPreviewMs by overlay.scrubPreviewMs
    var liveStreamStats by overlay.liveStreamStats
    var autoSkipUndoPrompt by overlay.autoSkipUndoPrompt
    var subtitleOffsetHudText by overlay.subtitleOffsetHudText
    var audioOffsetHudText by overlay.audioOffsetHudText
    var sleepTimerHudText by overlay.sleepTimerHudText
    var syncPlayNotice by overlay.syncPlayNotice
    var channelNumberBuffer by overlay.channelNumberBuffer
    var liveBehindMs by overlay.liveBehindMs
    var playbackEnded by overlay.playbackEnded
    var postPlayDismissedFor by overlay.postPlayDismissedFor
    val useAssOverlay = presentation.useAssOverlay
    val activeSkipSegment = presentation.activeSkipSegment
    val showNextEpisode = presentation.showNextEpisode
    val showPostPlay = presentation.showPostPlay
    val activeChapterName = presentation.activeChapterName
    val skipSegmentsForBar = presentation.skipSegmentsForBar
    val buildLiveReportState = actions.buildLiveReportState
    val seekFast = actions.seekFast
    val seekExact = actions.seekExact
    val openExternalPlayer = actions.openExternalPlayer
    val exitPlayer = actions.exitPlayer
    val togglePlayPause = actions.togglePlayPause
    val seekBy = actions.seekBy
    val liveSeekBy = actions.liveSeekBy
    val goLive = actions.goLive
    val onOpenMultiview = actions.onOpenMultiview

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
                } else {
                    null
                }
            )
        }
        state.errorMessage != null -> {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            val errorRetryFocusRequester = remember { FocusRequester() }
            LaunchedEffect(state.errorMessage) {
                delay(FOCUS_SETTLE_MS)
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
                val target = com.seerflix.tv.core.data.LiveTvEpgHelper.channelForNumber(
                    state.liveTvChannels,
                    typed,
                    allowPrefix = true
                )
                if (target != null) {
                    "CH $typed  →  ${listOfNotNull(
                        target.number,
                        target.name
                    ).joinToString(" ")}"
                } else {
                    "CH $typed"
                }
            }
            (
                channelHud ?: subtitleOffsetHudText ?: audioOffsetHudText ?: sleepTimerHudText ?: syncPlayNotice
                    ?: state.feedbackMessage
                )?.let { hudText ->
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
                            val target = segment.endTicks / TICKS_PER_MS
                            seekExact(target)
                            viewModel.notifySyncPlaySeek(target)
                            currentPosMs = target
                        }
                    )
                }
                if (session?.isCinemaIntro == true) {
                    val badgeLabel = if (state.cinemaIntroTotal > 1) {
                        "${strings.playerCinemaIntroBadge} ${state.cinemaIntroIndex}/${state.cinemaIntroTotal}"
                    } else {
                        strings.playerCinemaIntroBadge
                    }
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
                            Text(
                                badgeLabel,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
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
            if (showNextEpisode && session != null && !showEpisodesDrawer && activeSheet == null &&
                !state.showStillWatchingPrompt
            ) {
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
                        previousChannel = state.previousLiveChannelId?.let { prevId ->
                            state.liveTvChannels.firstOrNull { it.id == prevId }
                        },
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
                            PlayerControlIcon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                strings.commonBack,
                                onClick = exitPlayer
                            )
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

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.sleepTimerOption != SleepTimerOption.OFF) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.surfaceElevated.copy(alpha = 0.85f))
                                        .border(1.dp, colors.badgeBorder, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    val timerText = state.sleepTimerEndMs?.let { end ->
                                        val minsLeft =
                                            ((end - System.currentTimeMillis()) / MS_PER_MINUTE).coerceAtLeast(1L)
                                        "${strings.playerSleepTimer}: " +
                                            "${strings.sleepTimerMinutesShort.format(minsLeft)}"
                                    } ?: "${strings.playerSleepTimer}: " +
                                        "${state.sleepTimerOption.localized(strings, state.session?.isLiveTv == true)}"
                                    Text(
                                        timerText,
                                        color = colors.white,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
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
                                    Icon(
                                        Icons.Filled.Groups,
                                        contentDescription = null,
                                        tint = colors.white,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${AppStrings.current.actionWatchTogether}: ${group.groupName} " +
                                            "(${group.participants.size})",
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
                        } else {
                            null
                        }
                        if (liveChannel != null) {
                            LiveChannelBanner(
                                channel = liveChannel,
                                previousChannel = state.previousLiveChannelId?.let { prevId ->
                                    state.liveTvChannels.firstOrNull { it.id == prevId }
                                },
                                embedded = true,
                                liveScores = state.liveScores,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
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
                        }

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
                                        onClick = { seekBy(-SEEK_STEP_MS) },
                                        onFocusChange = { if (it) focusedOsdActionLabel = null }
                                    )
                                    PlayerControlIcon(
                                        icon = Icons.Filled.Forward10,
                                        label = strings.playerForward10,
                                        onClick = { seekBy(SEEK_STEP_MS) },
                                        onFocusChange = { if (it) focusedOsdActionLabel = null }
                                    )
                                } else if (liveBehindMs != null) {
                                    // Timeshift: the stream has a seekable live window.
                                    PlayerControlIcon(
                                        icon = Icons.Filled.Replay10,
                                        label = strings.playerBack10,
                                        onClick = { liveSeekBy(-SEEK_STEP_MS) },
                                        onFocusChange = { if (it) focusedOsdActionLabel = null }
                                    )
                                    PlayerControlIcon(
                                        icon = Icons.Filled.Forward10,
                                        label = strings.playerForward10,
                                        onClick = { liveSeekBy(SEEK_STEP_MS) },
                                        onFocusChange = { if (it) focusedOsdActionLabel = null }
                                    )
                                    if ((liveBehindMs ?: 0L) >= LiveRecovery.AT_LIVE_TOLERANCE_MS) {
                                        PlayerControlIcon(
                                            icon = Icons.Filled.FastForward,
                                            label = strings.playerGoLive,
                                            onClick = goLive,
                                            onFocusChange = { focused ->
                                                if (focused) {
                                                    focusedOsdActionLabel = strings.playerGoLive
                                                } else if (focusedOsdActionLabel == strings.playerGoLive) {
                                                    focusedOsdActionLabel = null
                                                }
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
                                        if (focused) {
                                            focusedOsdActionLabel = strings.playerCaptions
                                        } else if (focusedOsdActionLabel == strings.playerCaptions) {
                                            focusedOsdActionLabel = null
                                        }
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
                                        Text(
                                            "${state.selectedSpeed}x",
                                            color = colors.white,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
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
                                            if (focused) {
                                                focusedOsdActionLabel = strings.playerChannels
                                            } else if (focusedOsdActionLabel == strings.playerChannels) {
                                                focusedOsdActionLabel = null
                                            }
                                        }
                                    )
                                    if (onOpenMultiview != null) {
                                        PlayerControlIcon(
                                            icon = Icons.Filled.GridView,
                                            label = strings.liveMultiview,
                                            onClick = { onOpenMultiview(session.itemId) },
                                            onFocusChange = { focused ->
                                                if (focused) {
                                                    focusedOsdActionLabel = strings.liveMultiview
                                                } else if (focusedOsdActionLabel == strings.liveMultiview) {
                                                    focusedOsdActionLabel = null
                                                }
                                            }
                                        )
                                    }
                                    if (state.previousLiveChannelId != null) {
                                        PlayerControlIcon(
                                            icon = Icons.Filled.History,
                                            label = strings.playerPreviousChannel,
                                            onClick = {
                                                viewModel.tunePreviousChannel(
                                                    player.currentPosition.coerceAtLeast(0L),
                                                    buildLiveReportState()
                                                )
                                            },
                                            onFocusChange = { focused ->
                                                if (focused) {
                                                    focusedOsdActionLabel = strings.playerPreviousChannel
                                                } else if (focusedOsdActionLabel == strings.playerPreviousChannel) {
                                                    focusedOsdActionLabel = null
                                                }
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
                                            if (focused) {
                                                focusedOsdActionLabel = strings.playerEpisodes
                                            } else if (focusedOsdActionLabel == strings.playerEpisodes) {
                                                focusedOsdActionLabel = null
                                            }
                                        }
                                    )
                                }
                                if (session?.isTrailer != true && session?.chapters.orEmpty().isNotEmpty()) {
                                    PlayerControlIcon(
                                        icon = Icons.Filled.Bookmarks,
                                        label = strings.playerChapters,
                                        onClick = { activeSheet = PlayerSheet.CHAPTERS },
                                        onFocusChange = { focused ->
                                            if (focused) {
                                                focusedOsdActionLabel = strings.playerChapters
                                            } else if (focusedOsdActionLabel == strings.playerChapters) {
                                                focusedOsdActionLabel = null
                                            }
                                        }
                                    )
                                }
                                PlayerControlIcon(
                                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                                    label = strings.playerAudio,
                                    onClick = { activeSheet = PlayerSheet.AUDIO },
                                    onFocusChange = { focused ->
                                        if (focused) {
                                            focusedOsdActionLabel = strings.playerAudio
                                        } else if (focusedOsdActionLabel == strings.playerAudio) {
                                            focusedOsdActionLabel = null
                                        }
                                    }
                                )
                                PlayerControlIcon(
                                    icon = Icons.Filled.Settings,
                                    label = strings.playerPlaybackSettings,
                                    onClick = { activeSheet = PlayerSheet.PLAYBACK },
                                    onFocusChange = { focused ->
                                        if (focused) {
                                            focusedOsdActionLabel = strings.playerPlaybackSettings
                                        } else if (focusedOsdActionLabel == strings.playerPlaybackSettings) {
                                            focusedOsdActionLabel = null
                                        }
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
                                            if (focused) {
                                                focusedOsdActionLabel = strings.playerPreviousTrack
                                            } else if (focusedOsdActionLabel == strings.playerPreviousTrack) {
                                                focusedOsdActionLabel = null
                                            }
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
                                            if (focused) {
                                                focusedOsdActionLabel = nextLabel
                                            } else if (focusedOsdActionLabel == nextLabel) focusedOsdActionLabel = null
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
                        state.liveTvChannels,
                        state.hiddenLiveChannelIds,
                        keepId = session?.itemId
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
