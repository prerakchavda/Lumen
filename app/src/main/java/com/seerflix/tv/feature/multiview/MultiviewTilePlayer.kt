package com.seerflix.tv.feature.multiview

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.view.ViewGroup
import androidx.annotation.OptIn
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.seerflix.tv.core.data.LiveGame
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.player.ChannelDownmixProcessor
import com.seerflix.tv.core.player.LiveRecovery
import com.seerflix.tv.core.player.PlayerTuning
import com.seerflix.tv.core.player.StablePlaybackEffect
import com.seerflix.tv.ui.components.LiveScoreChip
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

private const val STEREO_CHANNELS = 2
private const val STALL_POLL_MS = 5_000L
private const val STALL_MS = 20_000L
private const val LABEL_GRADIENT_ALPHA = 0.85f

internal data class MultiviewTileProps(
    val slot: MultiviewSlot,
    val channel: LiveTvChannel?,
    val liveScores: Map<String, LiveGame>,
    val nowMs: Long,
    val hasAudio: Boolean,
    val focusedForPreview: Boolean = false
)

internal data class MultiviewPlayerConfig(
    val mediaHttpClient: OkHttpClient?,
    val softwareAudioDecoding: Boolean,
    val isForeground: Boolean
)

internal data class MultiviewTileActions(
    val onStarted: () -> Unit,
    val onStablePlayback: () -> Unit,
    val onFailed: (everStarted: Boolean) -> Unit,
    val onFocused: () -> Unit,
    val onClick: () -> Unit
)

@Composable
internal fun MultiviewTile(
    props: MultiviewTileProps,
    config: MultiviewPlayerConfig,
    actions: MultiviewTileActions,
    modifier: Modifier = Modifier
) {
    val strings = AppStrings.current
    val shape = RoundedCornerShape(10.dp)
    val program = props.channel?.let { LiveTvEpgHelper.nowAndNext(it, props.nowMs).first }
    val httpClient = config.mediaHttpClient
    if (LocalInspectionMode.current || httpClient == null || !config.isForeground) {
        TileFrame(
            style = TileFrameStyle(props.focusedForPreview, shape, actions.onFocused, actions.onClick),
            modifier = modifier
        ) {
            SizedAsyncImage(
                url = program?.imageUrl ?: props.channel?.logoUrl,
                contentDescription = null,
                width = 480.dp,
                height = 270.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (props.slot.failed) {
                TileMessage(strings.liveMultiviewTileError, strings.liveMultiviewRetry)
            } else if (props.slot.loading) {
                TileMessage(strings.liveMultiviewLoading, null)
            }
            TileLabel(props.channel, program, props.hasAudio, program?.id?.let { props.liveScores[it] })
        }
        return
    }
    MultiviewTilePlayer(
        props = props,
        program = program,
        config = config,
        actions = actions,
        modifier = modifier
    )
}

private class TilePlaybackState(
    var started: Boolean = false,
    var isPlaying: Boolean = false,
    var reconnects: Int = 0,
    var bufferingSinceMs: Long = 0L
) {
    private fun canReconnect(session: PlaybackSessionData?): Boolean =
        session != null && LiveRecovery.decide(
            isDirectLive = session.isDirectLive,
            started = started,
            reconnects = reconnects,
            freshSessions = 0
        ) == LiveRecovery.Action.RECONNECT

    fun createListener(
        player: ExoPlayer,
        session: PlaybackSessionData?,
        callbacks: TileListenerCallbacks
    ): Player.Listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            callbacks.onPlaying(playing)
        }

        override fun onRenderedFirstFrame() {
            if (!started) {
                started = true
                callbacks.onStarted()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            bufferingSinceMs = if (playbackState == Player.STATE_BUFFERING) {
                SystemClock.elapsedRealtime()
            } else {
                0L
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (canReconnect(session)) {
                reconnects++
                player.seekToDefaultPosition()
                player.prepare()
            } else {
                callbacks.onFailed(started)
            }
        }
    }

    suspend fun monitorStall(
        player: ExoPlayer,
        session: PlaybackSessionData?,
        onFailed: (Boolean) -> Unit
    ) {
        while (true) {
            delay(STALL_POLL_MS)
            val since = bufferingSinceMs
            if (since > 0L && SystemClock.elapsedRealtime() - since > STALL_MS) {
                bufferingSinceMs = 0L
                if (canReconnect(session)) {
                    reconnects++
                    player.stop()
                    player.seekToDefaultPosition()
                    player.prepare()
                } else {
                    onFailed(started)
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun MultiviewTilePlayer(
    props: MultiviewTileProps,
    program: LiveTvProgram?,
    config: MultiviewPlayerConfig,
    actions: MultiviewTileActions,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(10.dp)
    val slot = props.slot
    val sessionId = slot.session?.playSessionId
    val mediaHttpClient = config.mediaHttpClient ?: return

    var focused by remember { mutableStateOf(false) }
    val player = remember { createTilePlayer(context, config.softwareAudioDecoding) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(props.hasAudio) { player.volume = if (props.hasAudio) 1f else 0f }

    var started by remember(sessionId) { mutableStateOf(false) }
    TilePlayerEffects(
        player = player,
        slot = slot,
        mediaHttpClient = mediaHttpClient,
        actions = actions,
        onStartedChanged = { started = it }
    )

    val borderWidth = if (focused) 3.dp else 1.dp
    val borderColor = if (focused) colors.accent else colors.badgeBorder
    Box(
        modifier = modifier.clip(shape).background(colors.surface)
            .border(borderWidth, borderColor, shape)
            .onFocusChanged {
                val f = it.isFocused || it.hasFocus
                if (f && !focused) actions.onFocused()
                focused = f
            }
            .tvClickable(onClick = actions.onClick)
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
            onRelease = { view -> view.player = null },
            modifier = Modifier.fillMaxSize().padding(borderWidth)
        )
        if (slot.failed) {
            TileMessage(strings.liveMultiviewTileError, strings.liveMultiviewRetry)
        } else if (slot.loading || !started) {
            TileMessage(strings.liveMultiviewLoading, null)
        }
        val score = program?.id?.let { props.liveScores[it] }
        TileLabel(props.channel, program, props.hasAudio, score)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun TilePlayerEffects(
    player: ExoPlayer,
    slot: MultiviewSlot,
    mediaHttpClient: OkHttpClient,
    actions: MultiviewTileActions,
    onStartedChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val sessionId = slot.session?.playSessionId
    val currentOnStarted by rememberUpdatedState(actions.onStarted)
    val currentOnStable by rememberUpdatedState(actions.onStablePlayback)
    val currentOnFailed by rememberUpdatedState(actions.onFailed)
    val playback = remember(sessionId) { TilePlaybackState() }
    var isPlaying by remember(sessionId) { mutableStateOf(false) }

    DisposableEffect(player, sessionId) {
        val listener = playback.createListener(
            player = player,
            session = slot.session,
            callbacks = TileListenerCallbacks(
                onPlaying = { isPlaying = it },
                onStarted = {
                    onStartedChanged(true)
                    currentOnStarted()
                },
                onFailed = currentOnFailed
            )
        )
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    StablePlaybackEffect(isPlaying, sessionId) {
        playback.reconnects = 0
        currentOnStable()
    }

    LaunchedEffect(player, sessionId) {
        playback.monitorStall(player, slot.session, currentOnFailed)
    }

    LaunchedEffect(sessionId) {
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
}

private data class TileListenerCallbacks(
    val onPlaying: (Boolean) -> Unit,
    val onStarted: () -> Unit,
    val onFailed: (Boolean) -> Unit
)

@OptIn(UnstableApi::class)
private fun createTilePlayer(context: Context, softwareAudioDecoding: Boolean): ExoPlayer =
    ExoPlayer.Builder(
        context,
        PlayerTuning.buildRenderersFactory(
            context = context,
            enableSoftwareAudioDecoding = softwareAudioDecoding,
            channelDownmixProcessor = ChannelDownmixProcessor(STEREO_CHANNELS),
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

private data class TileFrameStyle(
    val initiallyFocused: Boolean,
    val shape: RoundedCornerShape,
    val onFocused: () -> Unit,
    val onClick: () -> Unit
)

@Composable
private fun TileFrame(
    style: TileFrameStyle,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val highlighted = focused || style.initiallyFocused
    Box(
        modifier = modifier.clip(style.shape).background(colors.surface)
            .border(
                if (highlighted) 3.dp else 1.dp,
                if (highlighted) colors.accent else colors.badgeBorder,
                style.shape
            )
            .onFocusChanged {
                val f = it.isFocused || it.hasFocus
                if (f && !focused) style.onFocused()
                focused = f
            }
            .tvClickable(onClick = style.onClick),
        content = content
    )
}

@Composable
private fun BoxScope.TileLabel(
    channel: LiveTvChannel?,
    program: LiveTvProgram?,
    hasAudio: Boolean,
    score: LiveGame? = null
) {
    val colors = SeerflixTokens.colors
    val scrim = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = LABEL_GRADIENT_ALPHA)))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
            .background(scrim)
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
        if (score != null) LiveScoreChip(score, fontSize = 13.sp)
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
    context: Context,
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
            if (action != null) Text("OK · $action", color = colors.textMuted, fontSize = 12.sp)
        }
    }
}
