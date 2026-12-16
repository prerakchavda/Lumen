package com.seerflix.tv.feature.player

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import com.seerflix.tv.core.player.PlaybackReportState
import com.seerflix.tv.core.player.WatchTimeEffect
import kotlinx.coroutines.delay

private const val VISIBLE_TICK_MS = 250L
private const val HIDDEN_TICK_MS = 500L
private const val CHANNEL_INPUT_MS = 1_500L

/** The observer follows the active engine. Leaving composition releases the screen session once. */
@Composable
internal fun PlayerLifecycleEffects(
    player: Player,
    state: PlayerUiState,
    overlay: PlayerOverlayState,
    viewModel: PlayerViewModel,
    reportState: () -> PlaybackReportState
) {
    val owner = LocalLifecycleOwner.current
    val report by rememberUpdatedState(reportState)
    var foreground by remember(owner) {
        mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(owner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> foreground = true
                Lifecycle.Event.ON_STOP -> {
                    foreground = false
                    if (player.playWhenReady) {
                        player.pause()
                        overlay.osdVisible.value = true
                    }
                    viewModel.reportBackgroundStopped(player.currentPosition.coerceAtLeast(0L), report())
                }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.onPlayerReleased(overlay.currentPosMs.longValue) }
    }

    if (foreground) PositionEffects(player, state.session?.itemId, overlay, viewModel, reportState)
    PlaybackPolicyEffects(player, state, overlay, viewModel, foreground)
    val number = overlay.channelNumberBuffer.value
    LaunchedEffect(player, number, foreground) {
        if (number.isEmpty() || !foreground) return@LaunchedEffect
        delay(CHANNEL_INPUT_MS)
        overlay.channelNumberBuffer.value = ""
        viewModel.tuneChannelByNumber(number, player.currentPosition.coerceAtLeast(0L), report())
    }
}

@Composable
private fun PositionEffects(
    player: Player,
    itemId: String?,
    overlay: PlayerOverlayState,
    viewModel: PlayerViewModel,
    reportState: () -> PlaybackReportState
) {
    val report by rememberUpdatedState(reportState)
    LaunchedEffect(player, itemId) {
        var lastReport = SystemClock.elapsedRealtime()
        while (true) {
            overlay.isPlaying.value = player.isPlaying
            overlay.currentPosMs.longValue = player.currentPosition.coerceAtLeast(0L)
            overlay.durationMs.longValue = player.duration.coerceAtLeast(0L)
            val now = SystemClock.elapsedRealtime()
            if (itemId != null && player.isPlaying && now - lastReport >= PROGRESS_REPORT_INTERVAL_MS) {
                lastReport = now
                viewModel.reportProgress(overlay.currentPosMs.longValue, false, report())
            }
            delay(if (overlay.osdVisible.value) VISIBLE_TICK_MS else HIDDEN_TICK_MS)
        }
    }
}

@Composable
private fun PlaybackPolicyEffects(
    player: Player,
    state: PlayerUiState,
    overlay: PlayerOverlayState,
    viewModel: PlayerViewModel,
    foreground: Boolean
) {
    val playing = overlay.isPlaying.value
    LaunchedEffect(player, state.selectedSpeed) { player.setPlaybackSpeed(state.selectedSpeed) }
    LaunchedEffect(player, state.isLoading) {
        if (state.isLoading && player.playbackState != Player.STATE_IDLE) player.stop()
    }
    WatchTimeEffect(foreground && playing, viewModel::addWatchTime)
    val blocked = !foreground || state.watchTimeBlocked || state.showStillWatchingPrompt
    LaunchedEffect(player, blocked, playing) {
        if (blocked && player.playWhenReady) player.pause()
    }
}
