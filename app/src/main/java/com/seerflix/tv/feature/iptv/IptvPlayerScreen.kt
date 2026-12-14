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
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.seerflix.tv.core.iptv.BufferingWatchdog
import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val OSD_TIMEOUT_MS = 4_500L
private const val SAVE_EVERY_MS = 10_000L
/** Rapid channel presses only tune the last channel picked. */
private const val ZAP_SETTLE_MS = 450L

internal data class StreamTechInfo(
    val resolution: String? = null,
    val fps: String? = null,
    val audio: String? = null
)

@OptIn(UnstableApi::class)
private enum class DisplayAspectMode(val label: String, val resizeMode: Int) {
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
            } else null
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
    val player = remember(sharedPlayer) { sharedPlayer.acquire() }

    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var buffering by remember {
        mutableStateOf(player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE)
    }
    var positionMs by remember { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var durationMs by remember { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }
    var osdVisible by remember { mutableStateOf(true) }
    var osdNonce by remember { mutableIntStateOf(0) }
    var showChannelList by remember { mutableStateOf(false) }
    var showEpgOverlay by remember { mutableStateOf(false) }
    var showRecentBar by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    var showTracks by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(player.currentTracks) }
    var techInfo by remember {
        mutableStateOf(
            extractStreamTechInfo(
                player.currentTracks,
                StreamTechInfo(
                    resolution = player.videoSize.takeIf { it.height > 0 }?.let { resolutionBadge(it.width, it.height) }
                )
            )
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

    fun saveNow() {
        if (!currentState.isLive && player.playbackState == Player.STATE_READY && player.currentPosition > 0) viewModel.savePosition(player.currentPosition, player.duration.coerceAtLeast(0))
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                if (playbackState == Player.STATE_READY) durationMs = player.duration.coerceAtLeast(0)
                if (playbackState == Player.STATE_ENDED) {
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
                val cause = error.cause?.message ?: error.errorCodeName
                viewModel.onPlaybackError(cause, player.currentPosition,
                    transient = error.errorCode in 2000..2099 || error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT)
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
        onDispose {
            saveNow()
            player.removeListener(listener)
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

    // (Re)load whenever the view model hands over a new stream, reusing the live stream seamlessly when already playing.
    LaunchedEffect(state.stream?.token) {
        val stream = state.stream ?: return@LaunchedEffect
        val liveStreamId = if (stream.playable.kind == IptvSection.LIVE && !stream.playable.isCatchup) {
            stream.playable.id
        } else {
            null
        }
        val reloaded = sharedPlayer.prepareStream(
            url = stream.url,
            isHls = stream.isHls,
            userAgent = stream.userAgent,
            startPositionMs = stream.startPositionMs,
            liveStreamId = liveStreamId,
            forceReload = stream.forceReload
        )
        if (reloaded) {
            techInfo = StreamTechInfo()
            positionMs = stream.startPositionMs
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

    LaunchedEffect(isPlaying, state.stream?.token) {
        if (isPlaying) {
            delay(30_000L)
            viewModel.onStablePlayback()
        }
    }

    // Watch-time limit / bedtime: count time while playing.
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var last = android.os.SystemClock.elapsedRealtime()
        try {
            while (true) {
                delay(com.seerflix.tv.core.player.WatchTimeTracker.TICK_MS)
                val now = android.os.SystemClock.elapsedRealtime()
                viewModel.addWatchTime(now - last)
                last = now
            }
        } finally {
            viewModel.addWatchTime(android.os.SystemClock.elapsedRealtime() - last)
        }
    }

    // Position ticker + periodic resume save.
    LaunchedEffect(player) {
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
        val dur = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0, dur))
        positionMs = player.currentPosition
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
                            else -> { if (player.isPlaying) player.pause() else player.play(); showOsd() }
                        }
                        true
                    }
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
                        if (!live) { if (player.isPlaying) player.pause() else player.play() }
                        showOsd(); true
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
                        if (live) showChannelList = true
                        else seekBy(-seekStep(repeat))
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
                    Key.MediaNext -> { if (live) zap(+1) else viewModel.playNext(); true }
                    Key.MediaPrevious -> { if (live) zap(-1) else seekBy(-player.currentPosition); true }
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
                if (view.player === player) view.player = null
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
        val shownItem = state.queue.getOrNull(shownIndex)
        AnimatedVisibility(
            visible = osdVisible && shownItem != null && !anyOverlayOpen,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            if (shownItem == null) return@AnimatedVisibility
            if (shownItem.kind == IptvSection.LIVE) {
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

        // TiviMate-style translucent glass channel + group overlay.
        AnimatedVisibility(
            visible = showChannelList && state.isLive,
            enter = fadeIn() + slideInHorizontally { -it / 2 },
            exit = fadeOut() + slideOutHorizontally { -it / 2 },
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            ChannelListPanel(
                state = state,
                onRequestEpg = viewModel::requestChannelEpg,
                onSelectChannel = { index ->
                    showChannelList = false
                    pendingZapIndex = null
                    viewModel.playIndex(index)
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
                state = state,
                onRequestGuide = viewModel::requestGuideEpg,
                onSelectChannel = { index ->
                    showEpgOverlay = false
                    pendingZapIndex = null
                    viewModel.playIndex(index)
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

    if (showTracks) {
        TracksDialog(
            tracks = tracks,
            player = player,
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
    repeatCount > 20 -> 60_000L
    repeatCount > 6 -> 30_000L
    else -> 10_000L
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

@Composable
internal fun LiveBanner(
    number: Int,
    name: String,
    logoUrl: String?,
    programmes: List<com.seerflix.tv.core.iptv.IptvProgramme>,
    isFavorite: Boolean,
    techInfo: StreamTechInfo = StreamTechInfo(),
    hasRecents: Boolean = false
) {
    val colors = SeerflixTokens.colors
    val nowSec = System.currentTimeMillis() / 1000
    val now = programmes.firstOrNull { it.startEpochSec <= nowSec && it.endEpochSec > nowSec }
    val next = programmes.firstOrNull { it.startEpochSec >= (now?.endEpochSec ?: nowSec) }
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 24.dp)
            .clip(shape)
            .background(TiviPalette.panelGlass)
            .border(1.dp, TiviPalette.hairlineStrong, shape)
            .padding(horizontal = 24.dp, vertical = 18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (number > 0) {
                    Text(
                        number.toString(),
                        color = colors.accent,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(Modifier.width(16.dp))
                }
                ChannelLogo(logoUrl, size = 60.dp)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            name,
                            color = TiviPalette.textPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isFavorite) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Filled.Star, contentDescription = S.iptvFavorite, tint = TiviPalette.gold, modifier = Modifier.size(19.dp))
                        }
                    }
                    if (now != null) {
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                now.title,
                                color = TiviPalette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(timeRange(now), color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            remainingLabel(now.endEpochSec, nowSec)?.let { rem ->
                                TechBadge(text = rem, textColor = TiviPalette.textSecondary)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        ProgressBar(now.progress(nowSec), Modifier.width(440.dp), track = Color.White.copy(alpha = 0.14f), height = 4.dp)
                    }
                    if (next != null) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "${S.iptvNext}  ${timeRange(next)}  ·  ${next.title}",
                            color = TiviPalette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiveClock(fontSize = 22.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TechBadge(
                            text = "LIVE",
                            background = TiviPalette.liveRed.copy(alpha = 0.2f),
                            textColor = TiviPalette.textPrimary,
                            borderColor = TiviPalette.liveRed.copy(alpha = 0.55f),
                            leadingDot = TiviPalette.liveRed
                        )
                        techInfo.resolution?.let { TechBadge(text = it, textColor = TiviPalette.textPrimary) }
                        techInfo.fps?.let { TechBadge(text = it, textColor = TiviPalette.textSecondary) }
                        techInfo.audio?.let { TechBadge(text = it, textColor = TiviPalette.textSecondary) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
            Spacer(Modifier.height(8.dp))
            Text(
                buildString {
                    append("OK / ◀  Channels & EPG")
                    if (hasRecents) append("   ·   ▶  Recent Channels")
                    append("   ·   ▲ / ▼  Zap   ·   Guide / Menu  TV Guide & Options")
                },
                color = TiviPalette.textMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
internal fun VodOsd(title: String, subtitle: String?, positionMs: Long, durationMs: Long, isPlaying: Boolean, hasNext: Boolean) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 24.dp)
            .clip(shape)
            .background(TiviPalette.panelGlass)
            .border(1.dp, TiviPalette.hairlineStrong, shape)
            .padding(horizontal = 24.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = TiviPalette.textPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                subtitle?.let { Text(it, color = TiviPalette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            LiveClock(fontSize = 18.sp)
        }
        Spacer(Modifier.height(12.dp))
        val progress = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
        ProgressBar(progress, Modifier.fillMaxWidth(), track = Color.White.copy(alpha = 0.16f), height = 5.dp)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(formatDuration(positionMs), color = TiviPalette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                (if (isPlaying) "" else S.iptvPlayerPaused + " · ") + S.iptvPlayerVodHint + if (hasNext) " · " + S.iptvPlayerNextEpisode else "",
                color = TiviPalette.textMuted,
                fontSize = 12.sp
            )
            Spacer(Modifier.weight(1f))
            Text(if (durationMs > 0) "-" + formatDuration(durationMs - positionMs) else "", color = TiviPalette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * TiviMate-style translucent glass channel + group overlay over the live video stream.
 * Pressing Left from the channel list opens the Groups pane alongside it.
 */
@Composable
private fun ChannelListPanel(
    state: IptvPlayerState,
    onRequestEpg: (Long) -> Unit,
    onSelectChannel: (Int) -> Unit,
    onSelectGroup: (IptvCategory?) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenEpg: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var showGroups by remember { mutableStateOf(false) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (state.index - 4).coerceAtLeast(0))
    val currentFocus = remember { FocusRequester() }
    val groupsFocus = remember { FocusRequester() }
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowSec = System.currentTimeMillis() / 1000
        }
    }

    LaunchedEffect(state.queue, showGroups) {
        delay(50)
        if (showGroups) {
            runCatching { groupsFocus.requestFocus() }
        } else {
            runCatching { currentFocus.requestFocus() }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxHeight()
            .background(
                Brush.horizontalGradient(
                    listOf(TiviPalette.panelBg, TiviPalette.panelGlass, Color.Transparent)
                )
            )
    ) {
        // Optional left Groups column inside the player overlay.
        if (showGroups && state.liveGroups.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .width(220.dp)
                    .fillMaxHeight()
                    .background(TiviPalette.railBg)
                    .padding(vertical = 20.dp)
            ) {
                Text(
                    "GROUPS",
                    color = colors.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    item(key = "__all__") {
                        val selected = state.activeGroupId == null
                        ListRow(
                            selected = selected,
                            modifier = if (selected) Modifier.focusRequester(groupsFocus) else Modifier,
                            onClick = {
                                onSelectGroup(null)
                                showGroups = false
                            },
                            verticalPadding = 8.dp
                        ) { focused ->
                            Text(
                                "All Channels",
                                color = if (focused || selected) TiviPalette.textPrimary else TiviPalette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    items(state.liveGroups, key = { it.id }) { cat ->
                        val selected = state.activeGroupId == cat.id
                        ListRow(
                            selected = selected,
                            modifier = if (selected) Modifier.focusRequester(groupsFocus) else Modifier,
                            onClick = {
                                onSelectGroup(cat)
                                showGroups = false
                            },
                            verticalPadding = 8.dp
                        ) { focused ->
                            Text(
                                cat.name,
                                color = if (focused || selected) TiviPalette.textPrimary else TiviPalette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TiviPalette.hairlineStrong))
        }

        // Main glass channel list with live EPG titles and progress bars.
        Column(
            modifier = Modifier
                .width(460.dp)
                .fillMaxHeight()
                .background(TiviPalette.panelGlass)
                .padding(vertical = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                if (state.liveGroups.isNotEmpty() && !showGroups) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(2.dp))
                }
                Text(
                    state.activeGroupName ?: S.iptvSectionLive,
                    color = TiviPalette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TechBadge(text = "EPG", textColor = colors.accent, borderColor = colors.accent.copy(alpha = 0.45f))
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                TechBadge(text = state.queue.size.toString(), textColor = TiviPalette.textSecondary)
                Spacer(Modifier.width(10.dp))
                LiveClock(fontSize = 15.sp)
            }
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .focusGroup()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when {
                            event.key == Key.DirectionLeft && state.liveGroups.isNotEmpty() && !showGroups -> {
                                showGroups = true
                                true
                            }
                            event.key == Key.DirectionRight && !showGroups -> {
                                onOpenEpg()
                                true
                            }
                            else -> false
                        }
                    },
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                itemsIndexed(state.queue, key = { _, item -> item.id }) { index, item ->
                    val playing = index == state.index
                    val fav = IptvRepository.favoriteKey(IptvSection.LIVE, item.id) in state.favorites
                    val now = state.channelEpg[item.id]?.firstOrNull { it.startEpochSec <= nowSec && it.endEpochSec > nowSec }
                    LaunchedEffect(item.id, nowSec / 60L) {
                        delay(200)
                        onRequestEpg(item.id)
                    }
                    ListRow(
                        selected = playing,
                        modifier = if (playing) Modifier.focusRequester(currentFocus) else Modifier,
                        onClick = { onSelectChannel(index) },
                        onLongClick = if (playing) onToggleFavorite else null,
                        verticalPadding = 7.dp
                    ) { focused ->
                        Text(
                            if (item.channelNumber > 0) item.channelNumber.toString() else "",
                            color = if (focused || playing) colors.accent else TiviPalette.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(38.dp)
                        )
                        ChannelLogo(item.imageUrl, size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = TiviPalette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (playing || focused) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (now != null) {
                                Text(
                                    now.title,
                                    color = TiviPalette.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                ProgressBar(
                                    now.progress(nowSec),
                                    Modifier.width(140.dp),
                                    track = Color.White.copy(alpha = 0.14f),
                                    height = 2.5.dp
                                )
                            }
                        }
                        if (fav) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Filled.Star, contentDescription = S.iptvFavorite, tint = TiviPalette.gold, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TiviPalette.hairlineStrong))
    }
}

/**
 * Transparent in-player EPG timeline overlay sliding over full-screen video without leaving playback.
 * Top ~34% stays clear over the live stream; bottom ~66% renders a translucent glass channel x programme
 * timeline with live progress bars, catch-up archive support, and a collapsible left Groups pane.
 */
private const val OVERLAY_DP_PER_MINUTE = 4.0f
private const val OVERLAY_GUIDE_SPAN_MIN = 12 * 60
private val OVERLAY_CHANNEL_COLUMN = 216.dp
private val OVERLAY_ROW_HEIGHT = 54.dp

@Composable
private fun TransparentEpgOverlay(
    state: IptvPlayerState,
    onRequestGuide: (Long) -> Unit,
    onSelectChannel: (Int) -> Unit,
    onPlayCatchup: (IptvPlayable, IptvProgramme) -> Unit,
    onSelectGroup: (IptvCategory?) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var showGroups by remember { mutableStateOf(false) }
    BackHandler(enabled = showGroups) { showGroups = false }
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowSec = System.currentTimeMillis() / 1000
        }
    }
    val windowStart = remember { (System.currentTimeMillis() / 1000 / 1800) * 1800 - 1800 }
    val windowEnd = windowStart + OVERLAY_GUIDE_SPAN_MIN * 60L
    val timeScroll = rememberScrollState()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (state.index - 2).coerceAtLeast(0))
    val initialFocus = remember { FocusRequester() }
    val groupsFocus = remember { FocusRequester() }
    val density = LocalDensity.current

    var focused by remember(state.queue) {
        mutableStateOf<Pair<IptvPlayable, IptvProgramme?>?>(state.current?.let { it to state.programmes.firstOrNull { p -> p.isOnAir(nowSec) } })
    }

    LaunchedEffect(state.queue, showGroups) {
        delay(60)
        if (showGroups) {
            runCatching { groupsFocus.requestFocus() }
        } else {
            runCatching { initialFocus.requestFocus() }
        }
    }

    val activeChannel = focused?.first ?: state.current ?: state.queue.firstOrNull()
    val activeShows = activeChannel?.let { state.guideEpg[it.id] }.orEmpty()
    val activeProgramme = focused?.second ?: activeShows.firstOrNull { it.isOnAir(nowSec) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.28f to Color(0x2E060A12),
                    0.38f to Color(0x88070B14),
                    1.0f to Color(0xB8070B14)
                )
            )
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.66f)
                .background(TiviPalette.epgOverlayBg)
                .border(1.dp, TiviPalette.hairlineStrong)
        ) {
            // Optional left Groups column inside the translucent EPG overlay.
            if (showGroups && state.liveGroups.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .width(220.dp)
                        .fillMaxHeight()
                        .background(TiviPalette.railBg.copy(alpha = 0.90f))
                        .padding(vertical = 14.dp)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                                showGroups = false
                                true
                            } else {
                                false
                            }
                        }
                ) {
                    Text(
                        "GROUPS",
                        color = colors.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        item(key = "__epg_all__") {
                            val selected = state.activeGroupId == null
                            ListRow(
                                selected = selected,
                                modifier = if (selected) Modifier.focusRequester(groupsFocus) else Modifier,
                                onClick = {
                                    onSelectGroup(null)
                                    showGroups = false
                                },
                                verticalPadding = 8.dp
                            ) { isFocused ->
                                Text(
                                    "All Channels",
                                    color = if (isFocused || selected) TiviPalette.textPrimary else TiviPalette.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        items(state.liveGroups, key = { it.id }) { cat ->
                            val selected = state.activeGroupId == cat.id
                            ListRow(
                                selected = selected,
                                modifier = if (selected) Modifier.focusRequester(groupsFocus) else Modifier,
                                onClick = {
                                    onSelectGroup(cat)
                                    showGroups = false
                                },
                                verticalPadding = 8.dp
                            ) { isFocused ->
                                Text(
                                    cat.name,
                                    color = if (isFocused || selected) TiviPalette.textPrimary else TiviPalette.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TiviPalette.hairlineStrong))
            }

            // Main translucent EPG header + time ruler + channel rows.
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                // Focused programme summary header bar.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TiviPalette.epgOverlayHeader)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    if (activeChannel != null) {
                        ChannelLogo(activeChannel.imageUrl, size = 34.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (activeChannel.channelNumber > 0) {
                                    Text(
                                        "#${activeChannel.channelNumber}",
                                        color = colors.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    activeChannel.title,
                                    color = TiviPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "·",
                                    color = TiviPalette.textMuted,
                                    fontSize = 12.sp
                                )
                                Text(
                                    activeProgramme?.title ?: S.iptvGuideNoInfo,
                                    color = TiviPalette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            if (activeProgramme != null) {
                                Spacer(Modifier.height(3.dp))
                                val onAir = activeProgramme.isOnAir(nowSec)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        timeRange(activeProgramme),
                                        color = if (onAir) colors.accent else TiviPalette.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (onAir) {
                                        remainingLabel(activeProgramme.endEpochSec, nowSec)?.let { rem ->
                                            TechBadge(text = rem, textColor = TiviPalette.textSecondary)
                                        }
                                        ProgressBar(
                                            activeProgramme.progress(nowSec),
                                            Modifier.width(110.dp),
                                            track = Color.White.copy(alpha = 0.16f),
                                            height = 3.dp
                                        )
                                    } else {
                                        TechBadge(
                                            text = if (activeProgramme.endEpochSec <= nowSec) {
                                                if (activeChannel.hasArchive) S.iptvCatchup else S.iptvLater
                                            } else {
                                                S.iptvLater
                                            },
                                            textColor = if (activeProgramme.endEpochSec <= nowSec && activeChannel.hasArchive) {
                                                colors.accent
                                            } else {
                                                TiviPalette.textSecondary
                                            }
                                        )
                                    }
                                    activeProgramme.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                        Text(
                                            desc,
                                            color = TiviPalette.textMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        LiveClock(fontSize = 17.sp)
                        Text(
                            if (state.liveGroups.isNotEmpty()) "◀ Groups · OK Watch · Back Close" else "OK Watch · Back Close",
                            color = TiviPalette.textMuted,
                            fontSize = 10.sp
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))

                // Synced time ruler bar.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .background(TiviPalette.epgOverlayHeader.copy(alpha = 0.78f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.width(OVERLAY_CHANNEL_COLUMN).padding(horizontal = 12.dp)
                    ) {
                        if (state.liveGroups.isNotEmpty() && !showGroups) {
                            Icon(
                                Icons.Filled.ChevronLeft,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                        }
                        Text(
                            (state.activeGroupName ?: S.iptvToday).uppercase(),
                            color = colors.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clipToBounds()
                            .horizontalScroll(timeScroll, enabled = false)
                    ) {
                        Box(modifier = Modifier.width((OVERLAY_GUIDE_SPAN_MIN * OVERLAY_DP_PER_MINUTE).dp).fillMaxHeight()) {
                            val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
                            for (slot in 0 until OVERLAY_GUIDE_SPAN_MIN / 30) {
                                val x = (slot * 30 * OVERLAY_DP_PER_MINUTE).dp
                                Box(
                                    modifier = Modifier
                                        .offset(x = x)
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(TiviPalette.hairline)
                                )
                                Text(
                                    fmt.format(Date((windowStart + slot * 1800L) * 1000)),
                                    color = TiviPalette.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.offset(x = x + 6.dp, y = 5.dp)
                                )
                            }
                            // Now marker dot on the ruler.
                            val nowX = ((nowSec - windowStart) / 60f * OVERLAY_DP_PER_MINUTE).dp
                            Box(
                                modifier = Modifier
                                    .offset(x = nowX - 3.dp, y = 9.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent)
                            )
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))

                // Channel x Programme timeline rows.
                val focusTargetIndex = state.index.coerceIn(0, (state.queue.size - 1).coerceAtLeast(0))
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .focusGroup()
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.key == Key.DirectionLeft &&
                                timeScroll.value <= 4 &&
                                state.liveGroups.isNotEmpty() &&
                                !showGroups
                            ) {
                                showGroups = true
                                true
                            } else {
                                false
                            }
                        },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    itemsIndexed(state.queue, key = { _, ch -> ch.id }) { index, channel ->
                        LaunchedEffect(channel.id, nowSec / 60L) {
                            delay(200)
                            onRequestGuide(channel.id)
                        }
                        val playing = index == state.index
                        val rowFocused = focused?.first?.id == channel.id
                        val fav = IptvRepository.favoriteKey(IptvSection.LIVE, channel.id) in state.favorites
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(OVERLAY_ROW_HEIGHT)
                                .padding(vertical = 2.dp)
                        ) {
                            // Channel cell.
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .width(OVERLAY_CHANNEL_COLUMN - 8.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        when {
                                            rowFocused -> TiviPalette.epgBlockFocused
                                            playing -> colors.accent.copy(alpha = 0.22f)
                                            else -> TiviPalette.epgBlockFuture
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        when {
                                            rowFocused -> colors.accent.copy(alpha = 0.75f)
                                            playing -> colors.accent.copy(alpha = 0.45f)
                                            else -> TiviPalette.hairline
                                        },
                                        RoundedCornerShape(6.dp)
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(if (rowFocused || playing) colors.accent else Color.Transparent)
                                )
                                Spacer(Modifier.width(6.dp))
                                if (channel.channelNumber > 0) {
                                    Text(
                                        channel.channelNumber.toString(),
                                        color = if (rowFocused || playing) colors.accent else TiviPalette.textMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.width(30.dp)
                                    )
                                }
                                ChannelLogo(channel.imageUrl, size = 30.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    channel.title,
                                    color = if (rowFocused || playing) TiviPalette.textPrimary else TiviPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (rowFocused || playing) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (channel.hasArchive) {
                                    Icon(
                                        Icons.Filled.History,
                                        contentDescription = S.iptvCatchup,
                                        tint = TiviPalette.textMuted,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                if (fav) {
                                    Icon(
                                        Icons.Filled.Star,
                                        contentDescription = S.iptvFavorite,
                                        tint = TiviPalette.gold,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            // Timeline programmes cell.
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clipToBounds()
                                    .horizontalScroll(timeScroll)
                            ) {
                                Box(modifier = Modifier.width((OVERLAY_GUIDE_SPAN_MIN * OVERLAY_DP_PER_MINUTE).dp).fillMaxHeight()) {
                                    val shows = state.guideEpg[channel.id]?.filter {
                                        it.endEpochSec > windowStart && it.startEpochSec < windowEnd
                                    }
                                    if (shows.isNullOrEmpty()) {
                                        val x = with(density) { timeScroll.value.toDp() }
                                        val visible = with(density) { timeScroll.viewportSize.toDp() }.takeIf { it > 0.dp } ?: 420.dp
                                        OverlayGuideBlock(
                                            title = if (shows == null) S.iptvLoadingGuide else S.iptvGuideNoInfo,
                                            subtitle = null,
                                            onAir = playing,
                                            past = false,
                                            archived = false,
                                            progress = null,
                                            modifier = Modifier
                                                .offset(x = x)
                                                .width(visible)
                                                .then(if (index == focusTargetIndex) Modifier.focusRequester(initialFocus) else Modifier),
                                            onFocus = { focused = channel to null },
                                            onClick = {
                                                if (playing) onDismiss() else onSelectChannel(index)
                                            },
                                            onLongClick = { onToggleFavorite(channel.id) }
                                        )
                                    } else {
                                        val firstOnAir = shows.indexOfFirst { it.isOnAir(nowSec) }.coerceAtLeast(0)
                                        shows.forEachIndexed { i, p ->
                                            val start = maxOf(p.startEpochSec, windowStart)
                                            val end = minOf(p.endEpochSec, windowEnd)
                                            val x = ((start - windowStart) / 60f * OVERLAY_DP_PER_MINUTE).dp
                                            val w = ((end - start) / 60f * OVERLAY_DP_PER_MINUTE).dp.coerceAtLeast(10.dp)
                                            val onAir = p.isOnAir(nowSec)
                                            val isPast = p.endEpochSec <= nowSec
                                            OverlayGuideBlock(
                                                title = p.title,
                                                subtitle = timeRange(p),
                                                onAir = onAir,
                                                past = isPast,
                                                archived = isPast && channel.hasArchive,
                                                progress = if (onAir) p.progress(nowSec) else null,
                                                modifier = Modifier
                                                    .offset(x = x)
                                                    .width(w)
                                                    .then(
                                                        if (index == focusTargetIndex && i == firstOnAir) {
                                                            Modifier.focusRequester(initialFocus)
                                                        } else {
                                                            Modifier
                                                        }
                                                    ),
                                                onFocus = { focused = channel to p },
                                                onClick = {
                                                    val now = System.currentTimeMillis() / 1000
                                                    when {
                                                        p.endEpochSec <= now && channel.hasArchive -> onPlayCatchup(channel, p)
                                                        playing && p.isOnAir(now) -> onDismiss()
                                                        else -> onSelectChannel(index)
                                                    }
                                                },
                                                onLongClick = { onToggleFavorite(channel.id) }
                                            )
                                        }
                                    }
                                    // Vertical accent "Now" line.
                                    Box(
                                        modifier = Modifier
                                            .offset(x = ((nowSec - windowStart) / 60f * OVERLAY_DP_PER_MINUTE).dp)
                                            .width(2.dp)
                                            .fillMaxHeight()
                                            .background(colors.accent.copy(alpha = 0.85f))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayGuideBlock(
    title: String,
    subtitle: String?,
    onAir: Boolean,
    past: Boolean,
    archived: Boolean,
    progress: Float?,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = 1.5.dp)
            .clip(shape)
            .background(
                when {
                    isFocused -> TiviPalette.epgBlockFocused
                    onAir -> TiviPalette.epgBlockOnAir
                    past -> TiviPalette.epgBlockPast
                    else -> TiviPalette.epgBlockFuture
                }
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> colors.accent
                    onAir -> colors.accent.copy(alpha = 0.30f)
                    else -> TiviPalette.hairline
                },
                shape = shape
            )
            .onFocusChanged {
                if (it.isFocused && !isFocused) onFocus()
                isFocused = it.isFocused
            }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (archived) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        tint = if (isFocused) colors.accent else TiviPalette.textMuted,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    title,
                    color = when {
                        isFocused -> TiviPalette.textPrimary
                        past -> TiviPalette.textMuted
                        onAir -> TiviPalette.textPrimary
                        else -> TiviPalette.textSecondary
                    },
                    fontSize = 12.sp,
                    fontWeight = if (onAir || isFocused) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            subtitle?.let {
                Text(
                    it,
                    color = if (isFocused) colors.accent else TiviPalette.textMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
        if (progress != null && progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.10f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .background(colors.accent)
                )
            }
        }
    }
}

/** TiviMate-style horizontal Recent Channels strip at the bottom of the screen. */
@Composable
private fun RecentChannelsBar(
    channels: List<IptvPlayable>,
    currentId: Long?,
    onSelect: (IptvPlayable) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstFocus.requestFocus() }
    }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 24.dp)
            .clip(shape)
            .background(TiviPalette.panelGlass)
            .border(1.dp, TiviPalette.hairlineStrong, shape)
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.History, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("RECENT CHANNELS", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            LiveClock(fontSize = 15.sp)
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().focusGroup()
        ) {
            itemsIndexed(channels, key = { _, ch -> ch.id }) { index, ch ->
                val isCurrent = ch.id == currentId
                var focused by remember { mutableStateOf(false) }
                val cardShape = RoundedCornerShape(10.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .width(210.dp)
                        .clip(cardShape)
                        .background(
                            when {
                                focused -> TiviPalette.rowFocused
                                isCurrent -> colors.accent.copy(alpha = 0.2f)
                                else -> TiviPalette.cardSurface
                            }
                        )
                        .border(
                            if (focused) 1.5.dp else 1.dp,
                            if (focused || isCurrent) colors.accent else TiviPalette.hairline,
                            cardShape
                        )
                        .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .onFocusChanged { focused = it.isFocused }
                        .tvClickable(onClick = { onSelect(ch) })
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    ChannelLogo(ch.imageUrl, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (ch.channelNumber > 0) {
                            Text("#${ch.channelNumber}", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            ch.title,
                            color = TiviPalette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (focused || isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** TiviMate-style right-side quick options drawer inside the live player. */
@Composable
private fun PlayerOptionsDrawer(
    channelName: String,
    isFavorite: Boolean,
    aspectMode: DisplayAspectMode,
    hasRecents: Boolean,
    onOpenEpg: () -> Unit,
    onCycleAspect: () -> Unit,
    onOpenTracks: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenRecents: () -> Unit,
    onReload: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss = onDismiss, width = 400.dp) {
        LaunchedEffect(Unit) {
            delay(50)
            runCatching { first.requestFocus() }
        }
        Text("PLAYER OPTIONS", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(channelName, color = TiviPalette.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        ActionButton(
            label = "TV Guide (EPG)",
            primary = false,
            icon = Icons.Filled.GridView,
            modifier = Modifier.fillMaxWidth().focusRequester(first),
            onClick = onOpenEpg
        )
        ActionButton(
            label = "Display Mode: ${aspectMode.label}",
            primary = false,
            icon = Icons.Filled.AspectRatio,
            modifier = Modifier.fillMaxWidth(),
            onClick = onCycleAspect
        )
        ActionButton(
            label = "${S.iptvPlayerAudio} & ${S.iptvPlayerSubtitles}",
            primary = false,
            icon = Icons.Filled.Subtitles,
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpenTracks
        )
        ActionButton(
            label = if (isFavorite) S.iptvRemoveFavorite else S.iptvAddFavorite,
            primary = false,
            icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
            modifier = Modifier.fillMaxWidth(),
            onClick = onToggleFavorite
        )
        if (hasRecents) {
            ActionButton(
                label = "Recent Channels",
                primary = false,
                icon = Icons.Filled.History,
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpenRecents
            )
        }
        ActionButton(
            label = S.iptvRefresh,
            primary = false,
            icon = Icons.Filled.Refresh,
            modifier = Modifier.fillMaxWidth(),
            onClick = onReload
        )
        Spacer(Modifier.weight(1f))
        ActionButton(S.iptvClose, primary = true, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

/** Audio and subtitle picker built from the stream's own tracks, in a TiviMate right-side drawer. */
@OptIn(UnstableApi::class)
@Composable
private fun TracksDialog(tracks: Tracks, player: ExoPlayer, onDismiss: () -> Unit) {
    val colors = SeerflixTokens.colors
    val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val text = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val subtitlesOff = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) ||
        text.none { it.isSelected }
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss = onDismiss, width = 440.dp) {
        LaunchedEffect(Unit) {
            delay(50)
            runCatching { first.requestFocus() }
        }
        Text("TRACKS", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(S.iptvPlayerAudio, color = TiviPalette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (audio.isEmpty()) Text(S.iptvPlayerOneAudio, color = TiviPalette.textMuted, fontSize = 13.sp)
        audio.forEachIndexed { i, group ->
            for (t in 0 until group.length) {
                val format = group.getTrackFormat(t)
                TrackRow(
                    label = trackLabel(format.language, format.label, format.channelCount, i, S),
                    selected = group.isTrackSelected(t),
                    modifier = if (i == 0 && t == 0) Modifier.focusRequester(first) else Modifier
                ) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, t))
                        .build()
                    onDismiss()
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Spacer(Modifier.height(6.dp))
        Text(S.iptvPlayerSubtitles, color = TiviPalette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        TrackRow(
            label = S.iptvOff,
            selected = subtitlesOff,
            modifier = if (audio.isEmpty()) Modifier.focusRequester(first) else Modifier
        ) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            onDismiss()
        }
        text.forEachIndexed { i, group ->
            for (t in 0 until group.length) {
                val format = group.getTrackFormat(t)
                TrackRow(
                    label = trackLabel(format.language, format.label, 0, i, S),
                    selected = !subtitlesOff && group.isTrackSelected(t)
                ) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, t))
                        .build()
                    onDismiss()
                }
            }
        }
    }
}

private fun trackLabel(language: String?, label: String?, channels: Int, index: Int, strings: com.seerflix.tv.core.i18n.UiStrings): String {
    val lang = language?.takeIf { it.isNotBlank() && it != "und" }?.let { Locale.forLanguageTag(it).displayLanguage.ifBlank { it } }
    val ch = when (channels) {
        0, -1 -> null
        1 -> strings.iptvPlayerMono
        2 -> strings.iptvPlayerStereo
        6 -> "5.1"
        8 -> "7.1"
        else -> "${channels}ch"
    }
    return listOfNotNull(label?.takeIf { it.isNotBlank() } ?: lang, ch).joinToString(" · ").ifBlank { strings.iptvPlayerTrack.format(index + 1) }
}

@Composable
private fun TrackRow(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    focused -> TiviPalette.rowFocused
                    selected -> colors.accent.copy(alpha = 0.18f)
                    else -> Color.Transparent
                }
            )
            .border(if (focused) 1.5.dp else 0.dp, if (focused) colors.accent else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(label, color = TiviPalette.textPrimary, fontSize = 14.sp, fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        if (selected) Text("✓", color = colors.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
