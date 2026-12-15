package com.seerflix.tv.feature.player

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.seerflix.tv.core.player.NextPreviousCommandsListener
import com.seerflix.tv.core.player.withNextPrevious

/** Bridges system media-session controls to Lumen's queue and SyncPlay behavior. */
@OptIn(UnstableApi::class)
@Composable
internal fun BindPlayerMediaSession(player: ExoPlayer, viewModel: PlayerViewModel) {
    val context = LocalContext.current
    // Media session: Google Assistant ("Hey Google, pause"), HDMI-CEC / Bluetooth remotes and the
    // system "Now playing" controls drive the player through it. Play/pause/seek coming from the
    // session go through the same SyncPlay routing as the on-screen controls.
    val mediaSession = remember(player) {
        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun play() {
                if (viewModel.isSyncPlayActive()) viewModel.requestGroupUnpause() else super.play()
            }

            override fun pause() {
                if (viewModel.isSyncPlayActive()) viewModel.requestGroupPause() else super.pause()
            }

            override fun seekTo(positionMs: Long) {
                super.seekTo(positionMs)
                viewModel.notifySyncPlaySeek(positionMs)
            }

            // Next / previous from Bluetooth headsets, HDMI-CEC remotes, the system "Now playing"
            // card and "Hey Google, next episode" go to Lumen's own queue / next episode, since the
            // ExoPlayer only ever holds the current item.
            override fun isCommandAvailable(command: Int): Boolean = when (command) {
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
                else -> super.isCommandAvailable(command)
            }

            override fun getAvailableCommands(): Player.Commands = withNextPrevious(super.getAvailableCommands())

            // Command-change events carry the wrapped ExoPlayer's commands; rewrite them so
            // connected controllers keep next / previous after the first change.
            private val wrappedListeners = java.util.IdentityHashMap<Player.Listener, Player.Listener>()

            override fun addListener(listener: Player.Listener) {
                val wrapped = NextPreviousCommandsListener(listener)
                synchronized(wrappedListeners) { wrappedListeners[listener] = wrapped }
                super.addListener(wrapped)
            }

            override fun removeListener(listener: Player.Listener) {
                val wrapped = synchronized(wrappedListeners) { wrappedListeners.remove(listener) } ?: listener
                super.removeListener(wrapped)
            }

            override fun seekToNext() {
                val s = viewModel.uiState.value.session ?: return
                // In Watch Together, changing title on one TV would split the group.
                if (s.isLiveTv || viewModel.isSyncPlayActive()) return
                if (s.isCinemaIntro) {
                    viewModel.skipCinemaIntros()
                    return
                }
                viewModel.playNextInQueueOrEpisode(currentPosMs = player.currentPosition.coerceAtLeast(0L))
            }

            override fun seekToNextMediaItem() = seekToNext()

            override fun seekToPrevious() {
                val s = viewModel.uiState.value.session ?: return
                if (s.isLiveTv || s.isCinemaIntro) return
                if (viewModel.isSyncPlayActive()) {
                    seekTo(0L) // restart only; seekTo tells the group
                    return
                }
                if (player.currentPosition > PREVIOUS_RESTARTS_AFTER_MS ||
                    !viewModel.playPreviousInQueue(currentPosMs = player.currentPosition.coerceAtLeast(0L))
                ) {
                    seekTo(0L)
                }
            }

            override fun seekToPreviousMediaItem() = seekToPrevious()
        }
        runCatching {
            MediaSession.Builder(context, sessionPlayer)
                .setId("lumen-player-${System.nanoTime()}")
                .build()
        }.getOrNull()
    }
    DisposableEffect(mediaSession) {
        onDispose { mediaSession?.release() }
    }

}
