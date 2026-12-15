package com.seerflix.tv.feature.multiview

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.player.LiveRecovery
import com.seerflix.tv.core.player.PlayerTuning
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

/**
 * Live TV Multiview: 2–4 channels in a grid. D-pad moves between tiles and the sound follows the
 * highlighted one; OK opens the tile's options (full screen, change channel, remove); the last
 * tile adds a channel until there are four. Back leaves and stops every stream.
 */
@Composable
fun MultiviewScreen(
    onBack: () -> Unit,
    onWatchFullScreen: (String) -> Unit,
    viewModel: MultiviewViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            delay(MS_PER_MINUTE - System.currentTimeMillis() % MS_PER_MINUTE)
            value = System.currentTimeMillis()
        }
    }
    state.watchTimeBlockedMessage?.let { message ->
        com.seerflix.tv.ui.components.WatchTimeBlockedScreen(message = message, onBack = onBack)
        return
    }
    MultiviewContent(
        state = state,
        nowMs = nowMs,
        mediaHttpClient = viewModel.mediaHttpClient,
        softwareAudioDecoding = viewModel.softwareAudioDecodingEnabled,
        onBack = onBack,
        onWatchFullScreen = onWatchFullScreen,
        onStarted = viewModel::onStarted,
        onFailed = viewModel::onFailed,
        onOpenPicker = viewModel::openPicker,
        onClosePicker = viewModel::closePicker,
        onPickChannel = viewModel::pickChannel,
        onRetry = viewModel::retry,
        onRemove = viewModel::removeSlot
    )
}

/** Multiview's layout, separate from the view-model (also rendered by the screenshot tests). */
@Composable
internal fun MultiviewContent(
    state: MultiviewUiState,
    nowMs: Long,
    mediaHttpClient: OkHttpClient?,
    softwareAudioDecoding: Boolean,
    onBack: () -> Unit,
    onWatchFullScreen: (String) -> Unit,
    onStarted: (Long) -> Unit,
    onFailed: (Long, Boolean) -> Unit,
    onOpenPicker: (Long?) -> Unit,
    onClosePicker: () -> Unit,
    onPickChannel: (String) -> Unit,
    onRetry: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    initialFocusedSlotId: Long? = null
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    // Tiles in the grid: the channels, then an "Add channel" tile while there is room.
    val showAddTile = state.canAdd && state.slots.isNotEmpty()
    val tileCount = state.slots.size + if (showAddTile) 1 else 0
    val (cols, rows) = LiveTvEpgHelper.multiviewGrid(tileCount)
    var focusedSlotId by remember { mutableStateOf(initialFocusedSlotId) }
    var menuSlotId by remember { mutableStateOf<Long?>(null) }
    val firstTileFocus = remember { FocusRequester() }
    // The sound plays from the highlighted tile, or the first one while the add tile has focus.
    val audioSlotId = focusedSlotId?.takeIf { id -> state.slots.any { it.slotId == id } }
        ?: state.slots.firstOrNull()?.slotId

    BackHandler(enabled = menuSlotId == null && !state.pickerOpen) { onBack() }

    LaunchedEffect(state.slots.isNotEmpty(), state.pickerOpen) {
        if (state.slots.isNotEmpty() && !state.pickerOpen && focusedSlotId == null) {
            repeat(5) {
                withFrameNanos { }
                if (runCatching { firstTileFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
    }
    // Leaving with nothing on screen (picker closed without choosing): nothing to show here.
    LaunchedEffect(state.slots.isEmpty(), state.pickerOpen) {
        if (state.slots.isEmpty() && !state.pickerOpen) onBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.liveMultiview, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    strings.liveMultiviewHint,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (r in 0 until rows) {
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (c in 0 until cols) {
                            val index = r * cols + c
                            val tileModifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                            when {
                                index < state.slots.size -> {
                                    val slot = state.slots[index]
                                    key(slot.slotId) {
                                        MultiviewTile(
                                            slot = slot,
                                            channel = state.channels.firstOrNull { it.id == slot.channelId },
                                            liveScores = state.liveScores,
                                            nowMs = nowMs,
                                            hasAudio = slot.slotId == audioSlotId,
                                            focusedForPreview = slot.slotId == initialFocusedSlotId,
                                            mediaHttpClient = mediaHttpClient,
                                            softwareAudioDecoding = softwareAudioDecoding,
                                            onStarted = { onStarted(slot.slotId) },
                                            onFailed = { started -> onFailed(slot.slotId, started) },
                                            onFocused = { focusedSlotId = slot.slotId },
                                            onClick = { menuSlotId = slot.slotId },
                                            modifier = if (index == 0) {
                                                tileModifier.focusRequester(
                                                    firstTileFocus
                                                )
                                            } else {
                                                tileModifier
                                            }
                                        )
                                    }
                                }
                                index == state.slots.size && showAddTile -> AddChannelTile(
                                    onClick = { onOpenPicker(null) },
                                    onFocused = { focusedSlotId = null },
                                    modifier = tileModifier
                                )
                                else -> Spacer(tileModifier)
                            }
                        }
                    }
                }
            }
        }
    }

    val menuSlot = state.slots.firstOrNull { it.slotId == menuSlotId }
    if (menuSlot != null) {
        TileMenu(
            failed = menuSlot.failed,
            canRemove = state.slots.size > 1,
            onFullScreen = {
                menuSlotId = null
                onWatchFullScreen(menuSlot.channelId)
            },
            onRetry = {
                menuSlotId = null
                onRetry(menuSlot.slotId)
            },
            onChange = {
                menuSlotId = null
                onOpenPicker(menuSlot.slotId)
            },
            onRemove = {
                menuSlotId = null
                focusedSlotId = null
                onRemove(menuSlot.slotId)
            },
            onDismiss = { menuSlotId = null }
        )
    } else if (menuSlotId != null) {
        menuSlotId = null
    }

    if (state.pickerOpen) {
        val inUse = state.slots.map { it.channelId }.toSet()
        ChannelPicker(
            channels = state.channels.filter { it.id !in inUse },
            loaded = state.channelsLoaded,
            nowMs = nowMs,
            onPick = onPickChannel,
            onDismiss = onClosePicker
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun MultiviewTile(
    slot: MultiviewSlot,
    channel: LiveTvChannel?,
    liveScores: Map<String, com.seerflix.tv.core.data.LiveGame> = emptyMap(),
    nowMs: Long,
    hasAudio: Boolean,
    focusedForPreview: Boolean = false,
    mediaHttpClient: OkHttpClient?,
    softwareAudioDecoding: Boolean,
    onStarted: () -> Unit,
    onFailed: (everStarted: Boolean) -> Unit,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(10.dp)
    val program = channel?.let { LiveTvEpgHelper.nowAndNext(it, nowMs).first }
    if (LocalInspectionMode.current || mediaHttpClient == null) {
        // Screenshot tests: the programme's artwork stands in for the video.
        TileFrame(focusedForPreview, shape, onFocused, onClick, modifier) {
            SizedAsyncImage(
                url = program?.imageUrl ?: channel?.logoUrl,
                contentDescription = null,
                width = 480.dp,
                height = 270.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (slot.failed) {
                TileMessage(strings.liveMultiviewTileError, strings.liveMultiviewRetry)
            } else if (slot.loading) TileMessage(strings.liveMultiviewLoading, null)
            TileLabel(channel, program, hasAudio, program?.id?.let { liveScores[it] })
        }
        return
    }
    var focused by remember { mutableStateOf(false) }
    val player = remember {
        ExoPlayer.Builder(
            context,
            PlayerTuning.buildRenderersFactory(
                context = context,
                enableSoftwareAudioDecoding = softwareAudioDecoding,
                audioPassthroughEnabled = false
            )
        )
            // Four players share the heap: each gets a quarter of the usual buffer budget.
            .setLoadControl(
                PlayerTuning.buildLoadControl(Runtime.getRuntime().maxMemory() / LiveTvEpgHelper.MULTIVIEW_MAX_TILES)
            )
            // Four players can't all hold audio focus; the screen decides who is heard.
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                /* handleAudioFocus = */
                false
            )
            .build()
            .apply { playWhenReady = true }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(hasAudio) { player.volume = if (hasAudio) 1f else 0f }

    val currentOnStarted by rememberUpdatedState(onStarted)
    val currentOnFailed by rememberUpdatedState(onFailed)
    var started by remember(slot.session?.playSessionId) { mutableStateOf(false) }
    var reconnects by remember(slot.session?.playSessionId) { mutableIntStateOf(0) }
    var bufferingSinceMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(player, slot.session?.playSessionId) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (!started) {
                    started = true
                    currentOnStarted()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                bufferingSinceMs = if (playbackState == Player.STATE_BUFFERING) System.currentTimeMillis() else 0L
                // Playing again: the next drop gets its full set of reconnects.
                if (playbackState == Player.STATE_READY) reconnects = 0
            }

            override fun onPlayerError(error: PlaybackException) {
                // A stream that was playing dropped: reconnect at the live edge, like the player
                // does. Anything else goes to the ViewModel (Jellyfin fallback / new session / error).
                if (started && reconnects < maxSameUrlReconnects(slot.session?.isDirectLive == true)) {
                    reconnects++
                    player.seekToDefaultPosition()
                    player.prepare()
                    return
                }
                currentOnFailed(started)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // A stream stuck buffering (provider stalled without an error) is reopened at the live edge.
    LaunchedEffect(player, slot.session?.playSessionId) {
        while (true) {
            delay(5_000L)
            val since = bufferingSinceMs
            if (since > 0L && System.currentTimeMillis() - since > STALL_MS) {
                bufferingSinceMs = 0L
                if (started && reconnects < maxSameUrlReconnects(slot.session?.isDirectLive == true)) {
                    reconnects++
                    player.stop()
                    player.seekToDefaultPosition()
                    player.prepare()
                } else {
                    currentOnFailed(started)
                }
            }
        }
    }

    LaunchedEffect(slot.session?.playSessionId) {
        val session = slot.session
        if (session == null) {
            player.stop()
            player.clearMediaItems()
            return@LaunchedEffect
        }
        setLiveSource(player, session, context, mediaHttpClient)
        player.prepare()
        player.play()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.surface)
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) colors.accent else colors.badgeBorder,
                shape
            )
            .onFocusChanged {
                val f = it.isFocused || it.hasFocus
                if (f && !focused) onFocused()
                focused = f
            }
            .tvClickable(onClick = onClick)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    keepScreenOn = true
                    this.player = player
                }
            },
            update = { view -> if (view.player !== player) view.player = player },
            modifier = Modifier
                .fillMaxSize()
                .padding(if (focused) 3.dp else 1.dp)
        )

        when {
            slot.failed -> TileMessage(strings.liveMultiviewTileError, strings.liveMultiviewRetry)
            slot.loading || !started -> TileMessage(strings.liveMultiviewLoading, null)
        }

        TileLabel(channel, program, hasAudio, program?.id?.let { liveScores[it] })
    }
}

@Composable
private fun TileFrame(
    initiallyFocused: Boolean,
    shape: RoundedCornerShape,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    // Screenshots can't move focus: draw the tile they mark as highlighted.
    val highlighted = focused || initiallyFocused
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.surface)
            .border(if (highlighted) 3.dp else 1.dp, if (highlighted) colors.accent else colors.badgeBorder, shape)
            .onFocusChanged {
                val f = it.isFocused || it.hasFocus
                if (f && !focused) onFocused()
                focused = f
            }
            .tvClickable(onClick = onClick),
        content = content
    )
}

/** Channel and what's on, over a gradient along the bottom of a tile. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.TileLabel(
    channel: LiveTvChannel?,
    program: com.seerflix.tv.core.model.LiveTvProgram?,
    hasAudio: Boolean,
    score: com.seerflix.tv.core.data.LiveGame? = null
) {
    val colors = SeerflixTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (channel?.logoUrl != null) {
            SizedAsyncImage(
                url = channel.logoUrl,
                contentDescription = null,
                width = 40.dp,
                height = 24.dp,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 40.dp, height = 24.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = listOfNotNull(
                    channel?.number?.takeIf { it.isNotBlank() },
                    channel?.name
                ).joinToString("  ").ifBlank { " " },
                color = colors.white,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (program != null) {
                Text(
                    text = program.title,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (score != null) {
            com.seerflix.tv.ui.components.LiveScoreChip(score, fontSize = 13.sp)
        }
        if (hasAudio) {
            Icon(
                Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(UnstableApi::class)
private fun setLiveSource(
    player: ExoPlayer,
    session: PlaybackSessionData,
    context: android.content.Context,
    mediaHttpClient: OkHttpClient
) {
    val item = MediaItem.Builder()
        .setUri(Uri.parse(session.streamUrl))
        .apply { if (session.isHls) setMimeType(MimeTypes.APPLICATION_M3U8) }
        .build()
    // Provider streams get the provider's headers, never the Jellyfin client's token.
    val http = OkHttpDataSource.Factory(mediaHttpClient)
    if (session.isDirectLive) http.setDefaultRequestProperties(session.directLiveHeaders)
    player.setMediaSource(
        DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)).createMediaSource(item)
    )
    // Subtitles stay off in the small tiles.
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        .build()
}

@Composable
private fun TileMessage(text: String, action: String?) {
    val colors = SeerflixTokens.colors
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.LiveTv,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(text, color = colors.textSecondary, fontSize = 14.sp)
            if (action != null) {
                Text("OK · $action", color = colors.textMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AddChannelTile(onClick: () -> Unit, onFocused: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (focused) colors.white else colors.surface.copy(alpha = 0.5f))
            .border(if (focused) 3.dp else 1.dp, if (focused) colors.accent else colors.badgeBorder, shape)
            .onFocusChanged {
                val f = it.isFocused || it.hasFocus
                if (f && !focused) onFocused()
                focused = f
            }
            .tvClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = if (focused) colors.deepBlack else colors.white,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                strings.liveMultiviewAddChannel,
                color = if (focused) colors.deepBlack else colors.white,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TileMenu(
    failed: Boolean,
    canRemove: Boolean,
    onFullScreen: () -> Unit,
    onRetry: () -> Unit,
    onChange: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            repeat(5) {
                withFrameNanos { }
                if (runCatching { firstFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
        Column(
            modifier = Modifier
                .width(380.dp)
                .clip(RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (failed) {
                MenuButton(strings.liveMultiviewRetry, onRetry, Modifier.focusRequester(firstFocus))
                MenuButton(strings.liveMultiviewFullScreen, onFullScreen)
            } else {
                MenuButton(strings.liveMultiviewFullScreen, onFullScreen, Modifier.focusRequester(firstFocus))
            }
            MenuButton(strings.liveMultiviewSwap, onChange)
            if (canRemove) MenuButton(strings.liveMultiviewRemove, onRemove)
        }
    }
}

@Composable
private fun MenuButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.white else colors.secondaryButtonBg)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        Text(
            label,
            color = if (focused) colors.deepBlack else colors.white,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ChannelPicker(
    channels: List<LiveTvChannel>,
    loaded: Boolean,
    nowMs: Long,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(channels.isNotEmpty()) {
            if (channels.isEmpty()) return@LaunchedEffect
            repeat(5) {
                withFrameNanos { }
                if (runCatching { firstFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
        Column(
            modifier = Modifier
                .width(620.dp)
                .clip(RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(strings.liveMultiviewPickTitle, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            when {
                !loaded -> Text(strings.liveMultiviewLoading, color = colors.textSecondary, fontSize = 15.sp)
                channels.isEmpty() -> Text(strings.liveNoChannels, color = colors.textSecondary, fontSize = 15.sp)
                else -> LazyColumn(
                    modifier = Modifier.heightIn(max = 470.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(channels, key = { it.id }) { ch ->
                        val isFirst = ch.id == channels.first().id
                        PickerRow(
                            channel = ch,
                            nowTitle = LiveTvEpgHelper.nowAndNext(ch, nowMs).first?.title,
                            onClick = { onPick(ch.id) },
                            modifier = if (isFirst) Modifier.focusRequester(firstFocus) else Modifier
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(channel: LiveTvChannel, nowTitle: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) colors.deepBlack else colors.white
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.white else colors.secondaryButtonBg)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            channel.number.orEmpty(),
            color = if (focused) colors.deepBlack.copy(alpha = 0.7f) else colors.textSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(44.dp)
        )
        Box(modifier = Modifier.width(56.dp), contentAlignment = Alignment.Center) {
            if (channel.logoUrl != null) {
                SizedAsyncImage(
                    url = channel.logoUrl,
                    contentDescription = null,
                    width = 52.dp,
                    height = 30.dp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 52.dp, height = 30.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                channel.name,
                color = fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (nowTitle != null) {
                Text(
                    nowTitle,
                    color = if (focused) colors.deepBlack.copy(alpha = 0.7f) else colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Same-URL reconnects before the tile's stream is handed back to the ViewModel. */
private fun maxSameUrlReconnects(isDirectLive: Boolean): Int =
    if (isDirectLive) LiveRecovery.DIRECT_MAX_RECONNECTS else LiveRecovery.SERVER_MAX_SAME_URL_RECONNECTS
private const val STALL_MS = 20_000L
