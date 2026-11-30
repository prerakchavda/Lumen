package com.seerflix.tv.feature.player

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.player.PlayerTuning
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

/**
 * Plays one TV episode from TorBox. The proxy resolves a cached 1080p file to a TorBox CDN URL,
 * which ExoPlayer streams directly (progressive HTTP, nothing written to disk). Media3's own
 * controller handles seeking / play-pause with the D-pad.
 */
@OptIn(UnstableApi::class)
@Composable
fun TorBoxPlayerScreen(
    onBack: () -> Unit,
    viewModel: TorBoxPlayerViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val strings = AppStrings.current
    val context = LocalContext.current

    val player = remember(context) {
        val upstream = OkHttpDataSource.Factory(viewModel.streamHttpClient)
        ExoPlayer.Builder(
            context,
            PlayerTuning.buildRenderersFactory(
                context = context,
                enableSoftwareAudioDecoding = viewModel.softwareAudioDecodingEnabled
            )
        )
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, upstream)))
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
            .apply { playWhenReady = true }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var lastPositionMs by remember { mutableStateOf(0L) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                lastPositionMs = player.currentPosition
                viewModel.onPlaybackError(error.errorCodeName)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Load a freshly resolved stream (also after Retry, which resolves a new CDN link).
    val ready = state as? TorBoxPlayerState.Ready
    LaunchedEffect(ready?.stream?.url) {
        val stream = ready?.stream ?: return@LaunchedEffect
        val item = MediaItem.Builder()
            .setUri(stream.url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(viewModel.title).build())
            .build()
        player.setMediaItem(item, ready.startPositionMs)
        player.prepare()
        player.play()
    }
    LaunchedEffect(state) {
        if (state !is TorBoxPlayerState.Ready) player.stop()
    }

    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (ready != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        useController = true
                        controllerShowTimeoutMs = 4_000
                        setShowNextButton(false)
                        setShowPreviousButton(false)
                        isFocusable = true
                        isFocusableInTouchMode = true
                        this.player = player
                        requestFocus()
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    // Keep the TV from sleeping mid-episode.
                    view.keepScreenOn = isPlaying
                },
                modifier = Modifier.fillMaxSize()
            )
            StreamInfoBadge(title = viewModel.title, detail = strings.torBoxSourceLine.format(ready.stream.summary()))
        }

        when (val s = state) {
            TorBoxPlayerState.Resolving -> ResolvingOverlay(title = viewModel.title, message = strings.torBoxFinding)
            is TorBoxPlayerState.Failed -> FailureOverlay(
                title = viewModel.title,
                message = failureTitle(s.failure, strings),
                hint = failureHint(s.failure, strings),
                strings = strings,
                onRetry = { viewModel.resolve(resumeAtMs = lastPositionMs) },
                onBack = onBack
            )
            is TorBoxPlayerState.Ready -> Unit
        }
    }
}

private fun failureTitle(f: TorBoxFailure, s: UiStrings): String = when (f) {
    TorBoxFailure.NotCached -> s.torBoxNotCached
    TorBoxFailure.NoReleases -> s.torBoxNoReleases
    TorBoxFailure.NotConfigured -> s.torBoxNotConfigured
    TorBoxFailure.Unauthorized -> s.torBoxUnauthorized
    TorBoxFailure.NoImdbId -> s.torBoxNoImdbId
    is TorBoxFailure.Unreachable -> s.torBoxUnreachable.format(f.detail)
    is TorBoxFailure.Upstream -> s.torBoxUpstreamError.format(f.detail)
    is TorBoxFailure.Playback -> s.torBoxPlaybackError.format(f.detail)
}

private fun failureHint(f: TorBoxFailure, s: UiStrings): String? = when (f) {
    TorBoxFailure.NotCached -> s.torBoxNotCachedHint
    else -> null
}

@Composable
private fun StreamInfoBadge(title: String, detail: String) {
    // Shown briefly when playback starts, so it's clear the stream comes from TorBox.
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(6_000L)
        visible = false
    }
    if (!visible) return
    Column(
        modifier = Modifier
            .padding(start = 48.dp, top = 36.dp)
            .background(Color(0xAA000000), RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(detail, color = Color(0xFFCCCCCC), fontSize = 13.sp)
    }
}

@Composable
private fun ResolvingOverlay(title: String, message: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            message,
            color = Color(0xFFBBBBBB),
            fontSize = 16.sp,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

@Composable
private fun FailureOverlay(
    title: String,
    message: String,
    hint: String?,
    strings: UiStrings,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50L)
        runCatching { retryFocus.requestFocus() }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = Color(0xFFBBBBBB), fontSize = 16.sp, textAlign = TextAlign.Center)
        Text(
            message,
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp).widthIn(max = 900.dp)
        )
        if (hint != null) {
            Text(
                hint,
                color = Color(0xFFBBBBBB),
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp).widthIn(max = 760.dp)
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(top = 28.dp)
        ) {
            OverlayButton(strings.commonRetry, onRetry, Modifier.focusRequester(retryFocus))
            OverlayButton(strings.commonGoBack, onBack)
        }
    }
}

@Composable
private fun OverlayButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    Box(
        modifier = modifier
            .background(if (focused) Color.White else Color(0x33FFFFFF), shape)
            .border(2.dp, if (focused) colors.focusBorder else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 12.dp)
    ) {
        Text(label, color = if (focused) Color.Black else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}
