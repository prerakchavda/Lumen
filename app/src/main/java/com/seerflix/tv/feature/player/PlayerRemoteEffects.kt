package com.seerflix.tv.feature.player

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.media3.common.Player
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.player.SEEK_STEP_MS
import com.seerflix.tv.core.player.SyncPlayAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

private const val NOTICE_MS = 3_500L

internal class RemoteControls(
    val seekExact: (Long) -> Unit,
    val seekBy: (Long) -> Unit,
    val togglePlayPause: () -> Unit,
    val exit: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit
)

/** Keep collectors alive across recompositions, but invoke the latest screen callbacks. */
@Composable
internal fun PlayerRemoteEffects(
    player: Player,
    overlay: PlayerOverlayState,
    viewModel: PlayerViewModel,
    controls: RemoteControls
) {
    val current by rememberUpdatedState(controls)
    LaunchedEffect(player, viewModel) {
        // A later pause, seek or item change cancels any delayed unpause.
        viewModel.syncPlayActions.collectLatest { action ->
            when (action) {
                is SyncPlayAction.LoadItem -> loadGroupItem(action, player, viewModel, current)
                is SyncPlayAction.Command -> applyGroupCommand(action, player, overlay) { current }
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.syncPlayNotices.collectLatest { notice ->
            overlay.syncPlayNotice.value = notice
            delay(NOTICE_MS)
            overlay.syncPlayNotice.value = null
        }
    }
    LaunchedEffect(player, viewModel) {
        viewModel.remotePlaystate.collect { cmd ->
            when (cmd.command) {
                "Pause" -> if (player.playWhenReady) current.togglePlayPause()
                "Unpause" -> if (!player.playWhenReady) current.togglePlayPause()
                "PlayPause" -> current.togglePlayPause()
                "Stop" -> current.exit()
                "Seek" -> cmd.seekPositionTicks?.let { ticks ->
                    val target = ticks / TICKS_PER_MS
                    current.seekExact(target)
                    viewModel.notifySyncPlaySeek(target)
                    overlay.currentPosMs.longValue = target
                }
                "Rewind" -> current.seekBy(-SEEK_STEP_MS)
                "FastForward" -> current.seekBy(SEEK_STEP_MS)
                "NextTrack" -> current.next()
                "PreviousTrack" -> current.previous()
            }
            overlay.osdVisible.value = true
        }
    }
}

private fun loadGroupItem(
    action: SyncPlayAction.LoadItem,
    player: Player,
    viewModel: PlayerViewModel,
    controls: RemoteControls
) {
    val start = action.startPositionTicks / TICKS_PER_MS
    if (viewModel.isCurrentItem(action.itemId)) {
        player.pause()
        controls.seekExact(start)
        if (player.playbackState == Player.STATE_READY) {
            viewModel.reportSyncPlayState(ready = true, positionMs = start, isPlaying = false)
        }
    } else {
        viewModel.reportStopped(player.currentPosition.coerceAtLeast(0L))
        viewModel.loadItem(action.itemId, resumeOverrideMs = start, fromSyncPlay = true)
    }
}

private suspend fun applyGroupCommand(
    action: SyncPlayAction.Command,
    player: Player,
    overlay: PlayerOverlayState,
    controls: () -> RemoteControls
) {
    val position = action.positionTicks / TICKS_PER_MS
    when (action.command) {
        "Pause", "Unpause" -> {
            delay((action.atLocalMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            val start = action.command == "Unpause"
            if (!start) player.pause()
            val late = if (start) (SystemClock.elapsedRealtime() - action.atLocalMs).coerceAtLeast(0L) else 0L
            val target = position + late
            if (abs(player.currentPosition - target) > SYNCPLAY_DRIFT_TOLERANCE_MS) controls().seekExact(target)
            if (start) player.play()
        }
        "Seek" -> {
            player.pause()
            controls().seekExact(position)
            overlay.currentPosMs.longValue = position
        }
        "Stop" -> {
            player.pause()
            controls().exit()
        }
    }
    overlay.osdVisible.value = true
}
