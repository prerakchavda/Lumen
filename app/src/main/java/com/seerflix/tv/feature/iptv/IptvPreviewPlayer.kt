package com.seerflix.tv.feature.iptv

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

private const val PREVIEW_DELAY_MS = 900L

/**
 * Small live picture of the focused channel in the hero / side panel. Reuses [IptvSharedPlayer]
 * so entering full-screen or pressing Back from [IptvPlayerScreen] keeps the live stream running
 * with zero re-buffering and a single active provider connection.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun ChannelPreviewPlayer(
    channel: IptvChannel,
    viewModel: IptvViewModel,
    stopped: Boolean,
    modifier: Modifier
) {
    val shared = viewModel.sharedPlayer
    val (foreground, player) = rememberPreviewPlayer(shared)
    var showingVideo by remember(channel.streamId, player) {
        mutableStateOf(
            player != null && shared.isPlayingLive(channel.streamId) && player.playbackState == Player.STATE_READY
        )
    }
    LaunchedEffect(foreground) { if (!foreground) showingVideo = false }

    PreviewPlayerEffects(
        channel = channel,
        viewModel = viewModel,
        player = player,
        flags = PreviewPlaybackFlags(stopped = stopped, foreground = foreground),
        onShowingChanged = { showingVideo = it }
    )

    Box(
        modifier = modifier
            .background(Color.Black)
            .border(1.dp, TiviPalette.hairlineStrong, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    this.player = player
                }
            },
            update = { view -> if (view.player !== player) view.player = player },
            onRelease = { view -> view.player = null },
            modifier = Modifier.fillMaxSize()
        )
        if (!showingVideo) PreviewPlaceholder(channel)
        PreviewBadges(channel = channel, showingVideo = showingVideo)
    }
}

private data class PreviewPlaybackFlags(val stopped: Boolean, val foreground: Boolean)

@Composable
private fun rememberPreviewPlayer(shared: IptvSharedPlayer): Pair<Boolean, androidx.media3.common.Player?> {
    val observedGeneration by shared.generation.collectAsStateWithLifecycle()
    var resumedGeneration by remember { mutableIntStateOf(shared.generation.value) }
    val playerGeneration = maxOf(observedGeneration, resumedGeneration)
    val lifecycleOwner = LocalLifecycleOwner.current
    var foreground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                resumedGeneration = shared.generation.value
                foreground = true
            } else if (event == Lifecycle.Event.ON_STOP) {
                foreground = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val player = remember(shared, playerGeneration, foreground) {
        if (foreground) shared.acquire() else null
    }
    return foreground to player
}

@Composable
private fun PreviewPlayerEffects(
    channel: IptvChannel,
    viewModel: IptvViewModel,
    player: Player?,
    flags: PreviewPlaybackFlags,
    onShowingChanged: (Boolean) -> Unit
) {
    val shared = viewModel.sharedPlayer
    DisposableEffect(player, channel.streamId) {
        if (player == null) return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                onShowingChanged(shared.isPlayingLive(channel.streamId) && playbackState == Player.STATE_READY)
            }
            override fun onPlayerError(error: PlaybackException) {
                onShowingChanged(false)
            }
        }
        player.addListener(listener)
        onShowingChanged(shared.isPlayingLive(channel.streamId) && player.playbackState == Player.STATE_READY)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(channel.streamId, flags.stopped, player, flags.foreground) {
        if (flags.stopped || !flags.foreground || player == null) return@LaunchedEffect
        if (shared.isPlayingLive(channel.streamId)) {
            player.playWhenReady = true
            onShowingChanged(player.playbackState == Player.STATE_READY)
            return@LaunchedEffect
        }
        onShowingChanged(false)
        // Only switch streams once focus rests on a channel, not for every row scrolled past.
        delay(PREVIEW_DELAY_MS)
        val (url, userAgent) = viewModel.previewStream(channel) ?: return@LaunchedEffect
        val isHls = url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
        shared.prepareStream(url = url, isHls = isHls, userAgent = userAgent, liveStreamId = channel.streamId)
        onShowingChanged(shared.isPlayingLive(channel.streamId) && player.playbackState == Player.STATE_READY)
    }
}

@Composable
private fun PreviewPlaceholder(channel: IptvChannel) {
    val accent = SeerflixTokens.colors.accent
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.16f), TiviPalette.cardSurface, TiviPalette.canvasBottom)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        ChannelLogo(channel.logoUrl, size = 62.dp)
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PreviewBadges(channel: IptvChannel, showingVideo: Boolean) {
    if (showingVideo) {
        TechBadge(
            text = "LIVE",
            background = Color.Black.copy(alpha = 0.72f),
            textColor = TiviPalette.textPrimary,
            borderColor = TiviPalette.liveRed.copy(alpha = 0.6f),
            leadingDot = TiviPalette.liveRed,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
        )
    }
    if (channel.number > 0) {
        TechBadge(
            text = "#${channel.number}",
            background = Color.Black.copy(alpha = 0.72f),
            textColor = TiviPalette.textSecondary,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
        )
    }
}

/** Stylized channel preview plate shown when live video preview is disabled. */
@Composable
internal fun ChannelPreviewPlate(
    channel: IptvChannel,
    modifier: Modifier = Modifier
) {
    val accent = SeerflixTokens.colors.accent
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.18f), TiviPalette.cardSurface, TiviPalette.canvasBottom)
                )
            )
            .border(1.dp, TiviPalette.hairlineStrong, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        ChannelLogo(channel.logoUrl, size = 64.dp)
        if (channel.number > 0) {
            TechBadge(
                text = "#${channel.number}",
                background = Color.Black.copy(alpha = 0.65f),
                textColor = TiviPalette.textSecondary,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            )
        }
        TechBadge(
            text = "LIVE",
            background = Color.Black.copy(alpha = 0.65f),
            textColor = TiviPalette.textSecondary,
            leadingDot = TiviPalette.liveRed,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
        )
    }
}
