package com.seerflix.tv.feature.iptv

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.player.PlayerTuning
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.util.Locale

private const val OSD_TIMEOUT_MS = 4_000L
private const val SAVE_EVERY_MS = 10_000L
/** Rapid channel presses only tune the last channel picked. */
private const val ZAP_SETTLE_MS = 450L

/**
 * Plays IPTV streams. Live: Up / Down (or CH+/CH-) zap through the list the channel was opened
 * from, OK / Left opens the channel list, Right shows the info banner. Movies / episodes: OK
 * pauses, Left / Right seek (hold to go faster), Down opens audio & subtitles, episodes roll on
 * to the next one. Menu opens audio & subtitles in both.
 */
@OptIn(UnstableApi::class)
@Composable
fun IptvPlayerScreen(
    onBack: () -> Unit,
    viewModel: IptvPlayerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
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

    val player = remember {
        ExoPlayer.Builder(context, PlayerTuning.buildRenderersFactory(context = context))
            .setLoadControl(PlayerTuning.buildLoadControl())
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .build()
            .apply { playWhenReady = true }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var osdVisible by remember { mutableStateOf(true) }
    var osdNonce by remember { mutableIntStateOf(0) }
    var showChannelList by remember { mutableStateOf(false) }
    var showTracks by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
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
        if (!currentState.isLive && player.currentPosition > 0) viewModel.savePosition(player.currentPosition, player.duration.coerceAtLeast(0))
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                if (playbackState == Player.STATE_READY) durationMs = player.duration.coerceAtLeast(0)
                if (playbackState == Player.STATE_ENDED) {
                    if (currentState.isLive) {
                        // The provider closed the live connection: tune in again.
                        viewModel.retry()
                    } else {
                        viewModel.savePosition(player.duration, player.duration)
                        if (!viewModel.playNext()) onBack()
                    }
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                val cause = error.cause?.message ?: error.errorCodeName
                viewModel.onPlaybackError(cause, player.currentPosition)
            }
            override fun onTracksChanged(t: Tracks) { tracks = t }
        }
        player.addListener(listener)
        onDispose {
            saveNow()
            player.removeListener(listener)
            player.release()
        }
    }

    // (Re)load whenever the view model hands over a new stream.
    LaunchedEffect(state.stream?.token) {
        val stream = state.stream ?: return@LaunchedEffect
        val item = MediaItem.Builder()
            .setUri(Uri.parse(stream.url))
            .apply { if (stream.isHls) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        val http = OkHttpDataSource.Factory(viewModel.httpClient).setUserAgent(stream.userAgent)
        val source = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)).createMediaSource(item)
        player.setMediaSource(source, /* resetPosition = */ true)
        if (stream.startPositionMs > 0) player.seekTo(stream.startPositionMs)
        player.prepare()
        player.playWhenReady = true
        positionMs = stream.startPositionMs
        durationMs = 0
        showOsd()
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
        var sinceSave = 0L
        while (true) {
            delay(500)
            positionMs = player.currentPosition
            if (player.duration > 0) durationMs = player.duration
            sinceSave += 500
            if (sinceSave >= SAVE_EVERY_MS && player.isPlaying) {
                sinceSave = 0
                saveNow()
            }
        }
    }

    // Auto-hide the OSD while playing.
    LaunchedEffect(osdVisible, osdNonce, isPlaying, showChannelList, showTracks) {
        if (osdVisible && (isPlaying || state.isLive) && !showChannelList && !showTracks) {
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
            showChannelList -> showChannelList = false
            osdVisible && !state.isLive && isPlaying -> osdVisible = false
            else -> onBack()
        }
    }

    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(showChannelList, showTracks) {
        if (!showChannelList && !showTracks) runCatching { rootFocus.requestFocus() }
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
                // The channel list has focus: its rows handle D-pad / OK themselves.
                if (showChannelList || showTracks) return@onKeyEvent false
                val repeat = event.nativeKeyEvent.repeatCount
                val live = currentState.isLive
                // Number keys tune a channel (live, or from a catch-up recording of a channel).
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
                        if (live) showOsd() else seekBy(seekStep(repeat))
                        true
                    }
                    Key.MediaNext -> { if (live) zap(+1) else viewModel.playNext(); true }
                    Key.MediaPrevious -> { if (live) zap(-1) else seekBy(-player.currentPosition); true }
                    Key.Menu, Key.Info -> { showTracks = true; true }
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
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
                view.keepScreenOn = isPlaying || buffering
            },
            modifier = Modifier.fillMaxSize()
        )

        if (buffering && state.error == null) {
            CircularProgressIndicator(
                color = colors.accent,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center).size(42.dp)
            )
        }

        state.error?.let { error ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(24.dp)
            ) {
                Text(error, color = colors.white, fontSize = 16.sp, modifier = Modifier.width(460.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    if (state.isLive) S.iptvPlayerRetryHintLive else S.iptvPlayerRetryHint,
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            }
        }

        val shownIndex = pendingZapIndex ?: state.index
        val shownItem = state.queue.getOrNull(shownIndex)
        AnimatedVisibility(
            visible = osdVisible && shownItem != null && !showChannelList,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            if (shownItem == null) return@AnimatedVisibility
            if (shownItem.kind == IptvSection.LIVE) {
                LiveBanner(
                    number = shownItem.channelNumber,
                    name = shownItem.title,
                    logoUrl = shownItem.imageUrl,
                    // Guide data belongs to the tuned channel; don't show it on one we're zapping past.
                    programmes = if (shownIndex == state.index) state.programmes else emptyList(),
                    isFavorite = shownIndex == state.index && viewModel.isFavorite()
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

        val numberOverlay = typedNumber.ifEmpty { null } ?: numberMessage
        if (numberOverlay != null) {
            Text(
                numberOverlay,
                color = colors.white,
                fontSize = if (typedNumber.isNotEmpty()) 44.sp else 18.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 40.dp, end = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }

        if (showChannelList && state.isLive) {
            ChannelListPanel(
                state = state,
                onSelect = { index ->
                    showChannelList = false
                    pendingZapIndex = null
                    viewModel.playIndex(index)
                },
                onToggleFavorite = viewModel::toggleFavorite,
                modifier = Modifier.align(Alignment.CenterStart)
            )
        }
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

@Composable
internal fun LiveBanner(
    number: Int,
    name: String,
    logoUrl: String?,
    programmes: List<com.seerflix.tv.core.iptv.IptvProgramme>,
    isFavorite: Boolean
) {
    val colors = SeerflixTokens.colors
    val nowSec = System.currentTimeMillis() / 1000
    val now = programmes.firstOrNull { it.startEpochSec <= nowSec && it.endEpochSec > nowSec }
    val next = programmes.firstOrNull { it.startEpochSec >= (now?.endEpochSec ?: nowSec) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))))
            .padding(horizontal = 48.dp, vertical = 28.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (number > 0) {
                Text(number.toString(), color = colors.white, fontSize = 34.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(18.dp))
            }
            ChannelLogo(logoUrl, size = 64.dp)
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = colors.white, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (isFavorite) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Filled.Star, contentDescription = S.iptvFavorite, tint = colors.accent, modifier = Modifier.size(20.dp))
                    }
                }
                if (now != null) {
                    Text("${timeRange(now)}   ${now.title}", color = colors.textPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    ProgressBar(now.progress(nowSec), Modifier.width(420.dp))
                }
                if (next != null) {
                    Spacer(Modifier.height(5.dp))
                    Text("${S.iptvNext}  ${timeRange(next)}   ${next.title}", color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (now == null && next == null) {
                    Text(S.iptvPlayerLiveHint, color = colors.textSecondary, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
internal fun VodOsd(title: String, subtitle: String?, positionMs: Long, durationMs: Long, isPlaying: Boolean, hasNext: Boolean) {
    val colors = SeerflixTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))))
            .padding(horizontal = 48.dp, vertical = 28.dp)
    ) {
        Text(title, color = colors.white, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        subtitle?.let { Text(it, color = colors.textSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Spacer(Modifier.height(12.dp))
        val progress = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
        ProgressBar(progress, Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(formatDuration(positionMs), color = colors.textPrimary, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(
                (if (isPlaying) "" else S.iptvPlayerPaused + " · ") + S.iptvPlayerVodHint + if (hasNext) " · " + S.iptvPlayerNextEpisode else "",
                color = colors.textMuted,
                fontSize = 12.sp
            )
            Spacer(Modifier.weight(1f))
            Text(if (durationMs > 0) "-" + formatDuration(durationMs - positionMs) else "", color = colors.textPrimary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ChannelListPanel(
    state: IptvPlayerState,
    onSelect: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier
) {
    val colors = SeerflixTokens.colors
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (state.index - 4).coerceAtLeast(0))
    val currentFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50)
        runCatching { currentFocus.requestFocus() }
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .width(420.dp)
            .fillMaxHeight()
            .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.75f)))),
        contentPadding = PaddingValues(vertical = 24.dp)
    ) {
        itemsIndexed(state.queue, key = { _, item -> item.id }) { index, item ->
            var focused by remember { mutableStateOf(false) }
            val playing = index == state.index
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 1.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (focused) colors.white else if (playing) colors.accent.copy(alpha = 0.25f) else Color.Transparent)
                    .onFocusChanged { focused = it.isFocused }
                    .then(if (playing) Modifier.focusRequester(currentFocus) else Modifier)
                    .tvClickable(onClick = { onSelect(index) }, onLongClick = if (playing) onToggleFavorite else null)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    if (item.channelNumber > 0) item.channelNumber.toString() else "",
                    color = if (focused) colors.deepBlack else colors.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.width(40.dp)
                )
                ChannelLogo(item.imageUrl, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    item.title,
                    color = if (focused) colors.deepBlack else colors.white,
                    fontSize = 15.sp,
                    fontWeight = if (playing) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Audio and subtitle picker built from the stream's own tracks. */
@OptIn(UnstableApi::class)
@Composable
private fun TracksDialog(tracks: Tracks, player: ExoPlayer, onDismiss: () -> Unit) {
    val colors = SeerflixTokens.colors
    val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val text = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val subtitlesOff = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) ||
        text.none { it.isSelected }
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            delay(50)
            runCatching { first.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(480.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.dialogSurface)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(S.iptvPlayerAudio, color = colors.white, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (audio.isEmpty()) Text(S.iptvPlayerOneAudio, color = colors.textMuted, fontSize = 13.sp)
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
            Spacer(Modifier.height(8.dp))
            Text(S.iptvPlayerSubtitles, color = colors.white, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) colors.white else if (selected) colors.accent.copy(alpha = 0.2f) else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(label, color = if (focused) colors.deepBlack else colors.white, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (selected) Text("✓", color = if (focused) colors.deepBlack else colors.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
