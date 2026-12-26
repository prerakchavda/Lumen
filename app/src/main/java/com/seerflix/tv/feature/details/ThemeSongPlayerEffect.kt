package com.seerflix.tv.feature.details

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.seerflix.tv.ui.components.LocalScreensaverVisible
import okhttp3.OkHttpClient

private const val THEME_SONG_VOLUME = 0.25f

private class ThemeSongPlaybackState {
    var player: ExoPlayer? = null
    var finishedOnce: Boolean = false
}

@OptIn(UnstableApi::class)
@Composable
internal fun ThemeSongPlayerEffect(
    themeSongUrl: String?,
    mediaHttpClient: OkHttpClient,
    lifecycleOwner: LifecycleOwner
) {
    val context = LocalContext.current
    val screensaverVisible = LocalScreensaverVisible.current
    val isScreensaverVisible by rememberUpdatedState(screensaverVisible)
    val playbackState = remember { ThemeSongPlaybackState() }

    DisposableEffect(themeSongUrl, lifecycleOwner) {
        if (themeSongUrl.isNullOrBlank()) {
            onDispose { }
        } else {
            val dataSourceFactory = OkHttpDataSource.Factory(mediaHttpClient)
            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            playbackState.finishedOnce = false
            val shouldStart = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                !isScreensaverVisible
            val player = ExoPlayer.Builder(context)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
                .apply {
                    volume = THEME_SONG_VOLUME
                    // Played once per visit, like a title card: a looping song on a TV left on a
                    // Details page (or under the screensaver) gets old fast.
                    repeatMode = Player.REPEAT_MODE_OFF
                    setMediaItem(MediaItem.fromUri(themeSongUrl))
                    playWhenReady = shouldStart
                    prepare()
                }
            val playerListener = object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) {
                        playbackState.finishedOnce = true
                    }
                }
            }
            player.addListener(playerListener)
            playbackState.player = player

            val observer = LifecycleEventObserver { _, event ->
                handleThemeSongLifecycleEvent(
                    event = event,
                    player = player,
                    playbackState = playbackState,
                    screensaverVisible = isScreensaverVisible
                )
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                player.removeListener(playerListener)
                playbackState.player = null
                runCatching {
                    player.stop()
                    player.release()
                }
            }
        }
    }

    LaunchedEffect(screensaverVisible) {
        val player = playbackState.player ?: return@LaunchedEffect
        if (screensaverVisible) {
            runCatching { player.playWhenReady = false }
        } else if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            !playbackState.finishedOnce
        ) {
            resumeThemeSong(player)
        }
    }
}

private fun handleThemeSongLifecycleEvent(
    event: Lifecycle.Event,
    player: ExoPlayer,
    playbackState: ThemeSongPlaybackState,
    screensaverVisible: Boolean
) {
    when (event) {
        Lifecycle.Event.ON_RESUME -> {
            if (!screensaverVisible && !playbackState.finishedOnce) {
                resumeThemeSong(player)
            }
        }
        Lifecycle.Event.ON_PAUSE -> runCatching { player.playWhenReady = false }
        // Covered by the player or another screen: free the decoder and audio track.
        Lifecycle.Event.ON_STOP -> runCatching {
            if (player.playbackState == Player.STATE_ENDED) {
                playbackState.finishedOnce = true
            }
            player.playWhenReady = false
            player.stop()
        }
        else -> Unit
    }
}

private fun resumeThemeSong(player: ExoPlayer) {
    runCatching {
        if (player.playbackState == Player.STATE_IDLE) {
            player.prepare()
        }
        if (player.playbackState != Player.STATE_ENDED) {
            player.playWhenReady = true
        }
    }
}
