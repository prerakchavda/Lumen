package com.seerflix.tv.feature.iptv

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.player.BufferingWatchdog
import com.seerflix.tv.core.player.FAST_SEEK_STEP_MS
import com.seerflix.tv.core.player.MAX_SEEK_STEP_MS
import com.seerflix.tv.core.player.SEEK_STEP_MS
import com.seerflix.tv.core.player.StablePlaybackEffect
import com.seerflix.tv.core.player.WatchTimeEffect
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val OSD_TIMEOUT_MS = 4_500L
private const val SAVE_EVERY_MS = 10_000L

/** Rapid channel presses only tune the last channel picked. */
private const val ZAP_SETTLE_MS = 450L
private const val IO_ERROR_CODE_MIN = 2000
private const val IO_ERROR_CODE_MAX = 2099
private const val HTTP_CLIENT_ERROR_MIN = 400
private const val HTTP_CLIENT_ERROR_MAX = 499
private const val HTTP_SERVER_ERROR_MIN = 500
private const val HTTP_SERVER_ERROR_MAX = 599
private const val HTTP_BANDWIDTH_EXCEEDED = 509

internal data class StreamTechInfo(
    val resolution: String? = null,
    val fps: String? = null,
    val audio: String? = null
)

@OptIn(UnstableApi::class)
internal enum class DisplayAspectMode(val label: String, val resizeMode: Int) {
    FIT("Fit (Original)", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    ZOOM("Zoom (Fill)", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    STRETCH("Stretch (Full)", AspectRatioFrameLayout.RESIZE_MODE_FILL)
}

/**
 * TiviMate-inspired full-screen IPTV player.
 * Uses [IptvSharedPlayer] so entering from or pressing Back to [IptvScreen] keeps the live stream
 * uninterrupted with zero re-buffering.
 * Live: Up / Down (or CH+/CH-) zap channels, OK / Left opens the translucent channel & group overlay,
 * Guide (or Right from Channels, or Menu -> TV Guide) slides a translucent timeline EPG over video,
 * Right opens the recent channels strip (or info banner if none), Menu / Info opens the glass options drawer.
 * Movies / episodes: OK pauses, Left / Right seek (hold to go faster), Down opens audio & subtitles.
 */
@OptIn(UnstableApi::class)
@Composable
fun IptvPlayerScreen(
    onBack: () -> Unit,
    viewModel: IptvPlayerViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = SeerflixTokens.colors

    state.watchTimeBlockedMessage?.let { message ->
        com.seerflix.tv.ui.components.WatchTimeBlockedScreen(
            message = message,
            onBack = onBack,
            onGrant = if (state.watchTimeCanGrant) {
                { pin, minutes -> viewModel.grantMoreWatchTime(pin, minutes) }
            } else {
                null
            }
        )
        return
    }

    // An outage can outlast the bounded retries. Retry once when a default network returns.
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(state.error, state.stream?.token) {
        if (state.error == null || !viewModel.awaitingNetwork) return@LaunchedEffect
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return@LaunchedEffect
        if (manager.activeNetwork != null) return@LaunchedEffect
        while (manager.activeNetwork == null) delay(2_000L)
        if (viewModel.awaitingNetwork) viewModel.retry()
    }

    val sharedPlayer = viewModel.sharedPlayer
    val observedGeneration by sharedPlayer.generation.collectAsStateWithLifecycle()
    var resumedGeneration by remember { mutableIntStateOf(sharedPlayer.generation.value) }
    val playerGeneration = maxOf(observedGeneration, resumedGeneration)

    val lifecycleOwner = LocalLifecycleOwner.current
    var foreground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    val player = remember(sharedPlayer, playerGeneration, foreground) {
        if (foreground) sharedPlayer.acquire() else null
    }
    val currentPlayer by rememberUpdatedState(player)

    var isPlaying by remember { mutableStateOf(player?.isPlaying == true) }
    var buffering by remember {
        mutableStateOf(
            player == null ||
                player.playbackState == Player.STATE_BUFFERING ||
                player.playbackState == Player.STATE_IDLE
        )
    }
    var positionMs by remember { mutableLongStateOf(player?.currentPosition?.coerceAtLeast(0L) ?: 0L) }
    var durationMs by remember { mutableLongStateOf(player?.duration?.coerceAtLeast(0L) ?: 0L) }
    var osdVisible by remember { mutableStateOf(true) }
    var osdNonce by remember { mutableIntStateOf(0) }
    var showChannelList by remember { mutableStateOf(false) }
    var showEpgOverlay by remember { mutableStateOf(false) }
    var showRecentBar by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    var showTracks by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(player?.currentTracks ?: Tracks.EMPTY) }
    var techInfo by remember {
        mutableStateOf(
            player?.let { p ->
                extractStreamTechInfo(
                    p.currentTracks,
                    StreamTechInfo(
                        resolution = p.videoSize.takeIf { it.height > 0 }?.let { resolutionBadge(it.width, it.height) }
                    )
                )
            } ?: StreamTechInfo()
        )
    }
    var aspectMode by remember { mutableStateOf(DisplayAspectMode.FIT) }
    var pendingZapIndex by remember { mutableStateOf<Int?>(null) }
    // Number keys: digits typed so far, and "No channel N" after a miss.
    var typedNumber by remember { mutableStateOf("") }
    var numberMessage by remember { mutableStateOf<String?>(null) }
    val notFoundFormat = S.iptvChannelNotFound

    val currentState by rememberUpdatedState(state)

    fun showOsd() {
        osdVisible = true
        osdNonce++
        viewModel.refreshEpgIfStale()
    }

    var preparedToken by remember { mutableStateOf<Int?>(null) }
    var lastPreparedToken by remember { mutableStateOf<Int?>(null) }
    var lastPreparedPlayer by remember { mutableStateOf<ExoPlayer?>(null) }

    fun acceptsCallback() = viewModel.state.value.acceptsCallback(preparedToken)

    fun saveNow() {
        if (!acceptsCallback()) return
        val p = currentPlayer ?: return
        if (!currentState.isLive && p.playbackState == Player.STATE_READY && p.currentPosition > 0) {
            viewModel.savePosition(
                p.currentPosition,
                p.duration.coerceAtLeast(0)
            )
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    resumedGeneration = sharedPlayer.generation.value
                    foreground = true
                }
                Lifecycle.Event.ON_STOP -> {
                    saveNow()
                    foreground = false
                    isPlaying = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(player) {
        if (player == null) return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                if (playbackState == Player.STATE_READY) durationMs = player.duration.coerceAtLeast(0)
                if (playbackState == Player.STATE_ENDED && acceptsCallback()) {
                    if (currentState.isLive) {
                        viewModel.onPlaybackError(null, 0L)
                    } else {
                        val end = player.duration.takeIf { it > 0 } ?: player.currentPosition.coerceAtLeast(1L)
                        viewModel.savePosition(end, end)
                        if (!viewModel.playNext()) onBack()
                    }
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (!acceptsCallback()) return
                val cause = error.cause?.message ?: error.errorCodeName
                viewModel.onPlaybackError(
                    cause,
                    player.currentPosition,
                    transient = isTransientPlaybackError(error)
                )
            }
            override fun onTracksChanged(t: Tracks) {
                tracks = t
                techInfo = extractStreamTechInfo(t, techInfo)
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) {
                    techInfo = techInfo.copy(resolution = resolutionBadge(videoSize.width, videoSize.height))
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    DisposableEffect(sharedPlayer) {
        onDispose {
            saveNow()
            // Keep healthy live streams alive in IptvSharedPlayer so pressing Back shrinks straight
            // into TiviMateGuideHero / ChannelPreviewPlayer with zero re-buffering.
            val keepLive = currentState.isLive &&
                currentState.watchTimeBlockedMessage == null &&
                currentState.error == null
            if (!keepLive) {
                sharedPlayer.stop()
            }
        }
    }

    // Reuse the live stream when already playing; re-prepare when returning to a recreated ExoPlayer.
    LaunchedEffect(state.stream?.token, player, foreground) {
        if (!foreground || player == null) return@LaunchedEffect
        val stream = state.stream ?: return@LaunchedEffect
        val liveStreamId = if (stream.playable.kind == IptvSection.LIVE && !stream.playable.isCatchup) {
            stream.playable.id
        } else {
            null
        }
        val recreated = lastPreparedToken == stream.token && lastPreparedPlayer != null && lastPreparedPlayer !== player
        val startPositionMs = if (recreated) {
            if (liveStreamId != null) 0L else positionMs.takeIf { it > 0L } ?: stream.startPositionMs
        } else {
            stream.startPositionMs
        }
        preparedToken = stream.token
        lastPreparedToken = stream.token
        lastPreparedPlayer = player
        val reloaded = sharedPlayer.prepareStream(
            url = stream.url,
            isHls = stream.isHls,
            userAgent = stream.userAgent,
            startPositionMs = startPositionMs,
            liveStreamId = liveStreamId,
            forceReload = stream.forceReload || recreated
        )
        if (reloaded) {
            techInfo = StreamTechInfo()
            positionMs = startPositionMs
            durationMs = 0
            buffering = true
        } else {
            isPlaying = player.isPlaying
            buffering = player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE
            tracks = player.currentTracks
            techInfo = extractStreamTechInfo(
                player.currentTracks,
                StreamTechInfo(
                    resolution = player.videoSize.takeIf { it.height > 0 }?.let { resolutionBadge(it.width, it.height) }
                )
            )
        }
        showOsd()
    }

    StablePlaybackEffect(foreground && isPlaying, state.stream?.token, viewModel::onStablePlayback)
    WatchTimeEffect(foreground && isPlaying, viewModel::addWatchTime)

    // Position ticker + periodic resume save.
    LaunchedEffect(player, foreground) {
        if (!foreground || player == null) return@LaunchedEffect
        val watchdog = BufferingWatchdog()
        var sinceSave = 0L
        while (true) {
            delay(500)
            positionMs = player.currentPosition
            val session = currentState
            val waiting = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING &&
                session.stream?.playable == session.current && session.error == null &&
                session.watchTimeBlockedMessage == null
            if (watchdog.timedOut(session.stream?.token, waiting, android.os.SystemClock.elapsedRealtime())) {
                // Stop the stalled source before scheduling recovery so it cannot resume mid-backoff.
                player.stop()
                viewModel.onPlaybackError(null, positionMs)
                continue
            }
            if (player.duration > 0) durationMs = player.duration
            sinceSave += 500
            if (sinceSave >= SAVE_EVERY_MS && player.isPlaying) {
                sinceSave = 0
                saveNow()
            }
        }
    }

    val anyOverlayOpen = showChannelList || showEpgOverlay || showRecentBar || showOptions || showTracks

    // Auto-hide the OSD while playing.
    LaunchedEffect(osdVisible, osdNonce, isPlaying, anyOverlayOpen) {
        if (osdVisible && (isPlaying || state.isLive) && !anyOverlayOpen) {
            delay(OSD_TIMEOUT_MS)
            osdVisible = false
        }
    }

    // Zapping: settle on the last channel pressed before tuning.
    LaunchedEffect(pendingZapIndex) {
        val target = pendingZapIndex ?: return@LaunchedEffect
        delay(ZAP_SETTLE_MS)
        viewModel.playIndex(target)
        pendingZapIndex = null
    }

    LaunchedEffect(typedNumber) {
        if (typedNumber.isEmpty()) return@LaunchedEffect
        delay(1_500)
        val number = typedNumber.toIntOrNull()
        typedNumber = ""
        if (number == null) return@LaunchedEffect
        pendingZapIndex = null
        if (!viewModel.tuneNumber(number)) {
            numberMessage = notFoundFormat.format(number)
            delay(2_000)
            numberMessage = null
        }
    }

    BackHandler {
        when {
            typedNumber.isNotEmpty() -> typedNumber = ""
            showTracks -> showTracks = false
            showOptions -> showOptions = false
            showEpgOverlay -> showEpgOverlay = false
            showRecentBar -> showRecentBar = false
            showChannelList -> showChannelList = false
            osdVisible && !state.isLive && isPlaying -> osdVisible = false
            else -> onBack()
        }
    }

    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(anyOverlayOpen) {
        if (!anyOverlayOpen) runCatching { rootFocus.requestFocus() }
    }

    fun seekBy(deltaMs: Long) {
        val p = player ?: return
        val dur = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        p.seekTo((p.currentPosition + deltaMs).coerceIn(0, dur))
        positionMs = p.currentPosition
        showOsd()
    }

    fun zap(delta: Int) {
        val s = currentState
        if (s.queue.size < 2) return
        val base = pendingZapIndex ?: s.index
        pendingZapIndex = Math.floorMod(base + delta, s.queue.size)
        showOsd()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                if (anyOverlayOpen) return@onKeyEvent false
                val repeat = event.nativeKeyEvent.repeatCount
                val live = currentState.isLive
                val digit = digitKey(event.key)
                if (digit != null && currentState.current?.kind == IptvSection.LIVE) {
                    if (typedNumber.length < 5) typedNumber += digit
                    return@onKeyEvent true
                }
                when (event.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        when {
                            currentState.error != null -> viewModel.retry()
                            live -> showChannelList = true
                            else -> {
                                player?.let { if (it.playWhenReady) it.pause() else it.play() }
                                showOsd()
                            }
                        }
                        true
                    }
                    Key.MediaPlayPause -> {
                        if (!live) {
                            player?.let { if (it.playWhenReady) it.pause() else it.play() }
                        }
                        showOsd()
                        true
                    }
                    Key.MediaPlay -> {
                        if (!live) player?.play()
                        showOsd()
                        true
                    }
                    Key.MediaPause -> {
                        if (!live) player?.pause()
                        showOsd()
                        true
                    }
                    Key.DirectionUp, Key.ChannelUp -> {
                        if (live) zap(+1) else showOsd()
                        true
                    }
                    Key.DirectionDown, Key.ChannelDown -> {
                        if (live) {
                            zap(-1)
                        } else if (event.key == Key.DirectionDown) {
                            showTracks = true
                        }
                        true
                    }
                    Key.DirectionLeft, Key.MediaRewind -> {
                        if (live) {
                            showChannelList = true
                        } else {
                            seekBy(-seekStep(repeat))
                        }
                        true
                    }
                    Key.DirectionRight, Key.MediaFastForward -> {
                        if (live) {
                            if (currentState.recentChannels.size > 1) showRecentBar = true else showOsd()
                        } else {
                            seekBy(seekStep(repeat))
                        }
                        true
                    }
                    Key.Guide, Key.TvContentsMenu -> {
                        if (live) {
                            showEpgOverlay = true
                            true
                        } else {
                            false
                        }
                    }
                    Key.MediaNext -> {
                        if (live) zap(+1) else viewModel.playNext()
                        true
                    }
                    Key.MediaPrevious -> {
                        if (live) zap(-1) else player?.let { seekBy(-it.currentPosition) }
                        true
                    }
                    Key.Menu, Key.Info -> {
                        if (live) showOptions = true else showTracks = true
                        true
                    }
                    else -> false
                }
            }
            .focusRequester(rootFocus)
            .focusable()
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = aspectMode.resizeMode
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
                if (view.resizeMode != aspectMode.resizeMode) view.resizeMode = aspectMode.resizeMode
                view.keepScreenOn = isPlaying || buffering
            },
            onRelease = { view ->
                view.player = null
            },
            modifier = Modifier.fillMaxSize()
        )

        if (buffering && state.error == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(TiviPalette.panelGlass)
                    .border(1.dp, TiviPalette.hairline, RoundedCornerShape(16.dp))
            ) {
                CircularProgressIndicator(
                    color = colors.accent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        state.error?.let { error ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(TiviPalette.panelBg)
                    .border(1.dp, colors.accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(24.dp)
            ) {
                Text(error, color = TiviPalette.textPrimary, fontSize = 16.sp, modifier = Modifier.width(460.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    if (state.isLive) S.iptvPlayerRetryHintLive else S.iptvPlayerRetryHint,
                    color = TiviPalette.textSecondary,
                    fontSize = 13.sp
                )
            }
        }

        val shownIndex = pendingZapIndex ?: state.index
        val shownItem = pendingZapIndex?.let { state.queue.getOrNull(it) } ?: state.current
        AnimatedVisibility(
            visible = osdVisible && shownItem != null && !anyOverlayOpen,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            if (shownItem == null) return@AnimatedVisibility
            if (shownItem.kind == IptvSection.LIVE && !shownItem.isCatchup) {
                LiveBanner(
                    number = shownItem.channelNumber,
                    name = shownItem.title,
                    logoUrl = shownItem.imageUrl,
                    programmes = if (shownIndex == state.index) state.programmes else emptyList(),
                    isFavorite = shownIndex == state.index && viewModel.isFavorite(),
                    techInfo = if (shownIndex == state.index) techInfo else StreamTechInfo(),
                    hasRecents = state.recentChannels.size > 1
                )
            } else {
                VodOsd(
                    title = shownItem.title,
                    subtitle = shownItem.subtitle,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    hasNext = viewModel.hasNext()
                )
            }
        }

        // Number key tuning overlay.
        val numberOverlay = typedNumber.ifEmpty { null } ?: numberMessage
        if (numberOverlay != null) {
            Text(
                numberOverlay,
                color = TiviPalette.textPrimary,
                fontSize = if (typedNumber.isNotEmpty()) 44.sp else 18.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 36.dp, end = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TiviPalette.panelBg)
                    .border(1.5.dp, colors.accent, RoundedCornerShape(12.dp))
                    .padding(horizontal = 22.dp, vertical = 10.dp)
            )
        }

        val browserState = remember(state) { state.forChannelBrowser() }

        // TiviMate-style translucent glass channel + group overlay.
        AnimatedVisibility(
            visible = showChannelList && state.isLive,
            enter = fadeIn() + slideInHorizontally { -it / 2 },
            exit = fadeOut() + slideOutHorizontally { -it / 2 },
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            ChannelListPanel(
                state = browserState,
                onRequestEpg = viewModel::requestChannelEpg,
                onSelectChannel = { index ->
                    showChannelList = false
                    pendingZapIndex = null
                    viewModel.tuneFromBrowser(browserState.queue, index)
                },
                onSelectGroup = { group -> viewModel.selectGroup(group) },
                onToggleFavorite = viewModel::toggleFavorite,
                onOpenEpg = {
                    showChannelList = false
                    showEpgOverlay = true
                }
            )
        }

        // Transparent in-player EPG timeline overlay sliding over full-screen video without leaving playback.
        AnimatedVisibility(
            visible = showEpgOverlay && state.isLive,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.fillMaxSize()
        ) {
            TransparentEpgOverlay(
                state = browserState,
                actions = EpgOverlayActions(
                    onRequestGuide = viewModel::requestGuideEpg,
                    onSelectChannel = { index ->
                        showEpgOverlay = false
                        pendingZapIndex = null
                        viewModel.tuneFromBrowser(browserState.queue, index)
                    },
                    onPlayCatchup = { channel, programme ->
                        showEpgOverlay = false
                        pendingZapIndex = null
                        viewModel.playCatchupFromOverlay(channel, programme)
                    },
                    onSelectGroup = { group -> viewModel.selectGroup(group) },
                    onToggleFavorite = viewModel::toggleFavoriteFor,
                    onDismiss = { showEpgOverlay = false }
                )
            )
        }

        // TiviMate-style bottom Recent Channels history strip.
        AnimatedVisibility(
            visible = showRecentBar && state.isLive,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            RecentChannelsBar(
                channels = state.recentChannels,
                currentId = state.current?.id,
                onSelect = { playable ->
                    showRecentBar = false
                    pendingZapIndex = null
                    viewModel.playRecentChannel(playable)
                },
                onDismiss = { showRecentBar = false }
            )
        }
    }

    if (showOptions && state.isLive) {
        PlayerOptionsDrawer(
            channelName = state.current?.title.orEmpty(),
            isFavorite = viewModel.isFavorite(),
            aspectMode = aspectMode,
            hasRecents = state.recentChannels.size > 1,
            onOpenEpg = {
                showOptions = false
                showEpgOverlay = true
            },
            onCycleAspect = {
                val modes = DisplayAspectMode.entries
                aspectMode = modes[(aspectMode.ordinal + 1) % modes.size]
            },
            onOpenTracks = {
                showOptions = false
                showTracks = true
            },
            onToggleFavorite = { viewModel.toggleFavorite() },
            onOpenRecents = {
                showOptions = false
                showRecentBar = true
            },
            onReload = {
                showOptions = false
                viewModel.retry()
            },
            onDismiss = { showOptions = false }
        )
    }

    val activePlayer = player
    if (showTracks && activePlayer != null) {
        TracksDialog(
            tracks = tracks,
            player = activePlayer,
            onDismiss = { showTracks = false }
        )
    }
}

private fun digitKey(key: Key): Char? = when (key) {
    Key.Zero, Key.NumPad0 -> '0'
    Key.One, Key.NumPad1 -> '1'
    Key.Two, Key.NumPad2 -> '2'
    Key.Three, Key.NumPad3 -> '3'
    Key.Four, Key.NumPad4 -> '4'
    Key.Five, Key.NumPad5 -> '5'
    Key.Six, Key.NumPad6 -> '6'
    Key.Seven, Key.NumPad7 -> '7'
    Key.Eight, Key.NumPad8 -> '8'
    Key.Nine, Key.NumPad9 -> '9'
    else -> null
}

/** Hold to seek faster: 10 s, then 30 s, then a minute per step. */
private fun seekStep(repeatCount: Int): Long = when {
    repeatCount > 20 -> MAX_SEEK_STEP_MS
    repeatCount > 6 -> FAST_SEEK_STEP_MS
    else -> SEEK_STEP_MS
}

private fun resolutionBadge(width: Int, height: Int): String = when {
    height >= 2100 || width >= 3800 -> "4K"
    height >= 1400 -> "1440p"
    height >= 1000 -> "1080p"
    height >= 700 -> "720p"
    else -> "SD"
}

@OptIn(UnstableApi::class)
private fun extractStreamTechInfo(tracks: Tracks, current: StreamTechInfo): StreamTechInfo {
    var resolution = current.resolution
    var fps = current.fps
    var audio = current.audio
    tracks.groups.forEach { group ->
        for (i in 0 until group.length) {
            if (!group.isTrackSelected(i)) continue
            val fmt = group.getTrackFormat(i)
            if (group.type == C.TRACK_TYPE_VIDEO) {
                if (fmt.height > 0) resolution = resolutionBadge(fmt.width, fmt.height)
                if (fmt.frameRate > 1f) fps = "${fmt.frameRate.roundToInt()} FPS"
            } else if (group.type == C.TRACK_TYPE_AUDIO) {
                audio = when (fmt.channelCount) {
                    6 -> "5.1"
                    8 -> "7.1"
                    2 -> "STEREO"
                    1 -> "MONO"
                    else -> if (fmt.channelCount > 0) "${fmt.channelCount}ch" else audio
                }
            }
        }
    }
    return StreamTechInfo(resolution = resolution, fps = fps, audio = audio)
}

@OptIn(UnstableApi::class)
internal fun isTransientPlaybackError(error: PlaybackException): Boolean {
    val httpStatus = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
    return isTransientErrorCode(error.errorCode, httpStatus)
}

@OptIn(UnstableApi::class)
internal fun isTransientErrorCode(errorCode: Int, httpStatusCode: Int?): Boolean = when {
    errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
        httpStatusCode != null &&
            httpStatusCode !in HTTP_CLIENT_ERROR_MIN..HTTP_CLIENT_ERROR_MAX &&
            httpStatusCode != HTTP_BANDWIDTH_EXCEEDED &&
            httpStatusCode in HTTP_SERVER_ERROR_MIN..HTTP_SERVER_ERROR_MAX
    else -> errorCode in IO_ERROR_CODE_MIN..IO_ERROR_CODE_MAX || errorCode == PlaybackException.ERROR_CODE_TIMEOUT
}
