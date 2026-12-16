package com.seerflix.tv.feature.player

import android.view.KeyEvent
import androidx.media3.common.Player
import com.seerflix.tv.core.player.PlaybackReportState
import com.seerflix.tv.core.player.SEEK_STEP_MS

private const val MAX_CHANNEL_DIGITS = 5

internal enum class ArrowAction { PASS, SEEK, BANNER, GUIDE, SURF, REVEAL }

/** Focused overlays receive D-pad events before the underlying video. */
internal fun arrowAction(
    horizontal: Boolean,
    forward: Boolean,
    controlsVisible: Boolean,
    live: Boolean,
    channelCount: Int
): ArrowAction = when {
    controlsVisible -> ArrowAction.PASS
    !horizontal -> if (live && channelCount > 1) ArrowAction.SURF else ArrowAction.REVEAL
    !live -> ArrowAction.SEEK
    !forward -> ArrowAction.BANNER
    channelCount > 0 -> ArrowAction.GUIDE
    else -> ArrowAction.PASS
}

internal class PlayerKeyHandler(
    private val player: Player,
    private val overlay: PlayerOverlayState,
    private val model: PlayerViewModel,
    private val controls: RemoteControls,
    private val liveSeek: (Long) -> Unit,
    private val report: () -> PlaybackReportState
) {
    private val panelOpen get() = overlay.activeSheet.value != null || overlay.showEpisodesDrawer.value
    private val position get() = player.currentPosition.coerceAtLeast(0L)

    fun handle(code: Int, state: PlayerUiState, hiddenAction: (() -> Unit)?): Boolean {
        val live = state.session?.isLiveTv == true
        return when (code) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> select(hiddenAction)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> arrow(code, live, state.liveTvChannels.size)
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_LAST_CHANNEL ->
                channel(code, live)
            KeyEvent.KEYCODE_CAPTIONS -> overlay.toggleSheet(PlayerSheet.CAPTIONS)
            KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> overlay.toggleSheet(PlayerSheet.AUDIO)
            KeyEvent.KEYCODE_INFO -> {
                model.toggleStreamInfo()
                true
            }
            KeyEvent.KEYCODE_GUIDE ->
                live && state.liveTvChannels.isNotEmpty() && overlay.toggleSheet(PlayerSheet.CHANNELS)
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> live && digit(code - KeyEvent.KEYCODE_0)
            else -> transport(code, live, state.session?.isCinemaIntro == true)
        }
    }

    private fun select(action: (() -> Unit)?): Boolean {
        if (panelOpen || overlay.osdVisible.value) return false
        if (action != null) action() else overlay.reveal()
        return true
    }

    private fun digit(number: Int): Boolean {
        if (panelOpen) return false
        val buffer = overlay.channelNumberBuffer
        if (buffer.value.length < MAX_CHANNEL_DIGITS) buffer.value += number.toString()
        return true
    }

    private fun channel(code: Int, live: Boolean): Boolean {
        if (!live || overlay.activeSheet.value != null) return false
        return if (code == KeyEvent.KEYCODE_LAST_CHANNEL) {
            model.tunePreviousChannel(position, report())
        } else {
            model.surfChannel(if (code == KeyEvent.KEYCODE_CHANNEL_UP) 1 else -1, position, report())
            overlay.reveal()
        }
    }

    private fun arrow(code: Int, live: Boolean, count: Int): Boolean {
        val horizontal = code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
        val forward = code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_UP
        val visible = panelOpen || overlay.osdVisible.value
        when (arrowAction(horizontal, forward, visible, live, count)) {
            ArrowAction.PASS -> return false
            ArrowAction.SEEK -> {
                controls.seekBy(if (forward) SEEK_STEP_MS else -SEEK_STEP_MS)
                overlay.reveal()
            }
            ArrowAction.BANNER -> model.showChannelBanner()
            ArrowAction.GUIDE -> {
                model.hideChannelBanner()
                overlay.activeSheet.value = PlayerSheet.CHANNELS
            }
            ArrowAction.SURF -> model.surfChannel(if (forward) 1 else -1, position, report())
            ArrowAction.REVEAL -> overlay.reveal()
        }
        return true
    }

    private fun transport(code: Int, live: Boolean, intro: Boolean): Boolean {
        if (code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD || code == KeyEvent.KEYCODE_MEDIA_REWIND) {
            seek(code, live)
            return true
        }
        val handled = when (code) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> controls.togglePlayPause()
            KeyEvent.KEYCODE_MEDIA_PLAY -> if (!player.playWhenReady) controls.togglePlayPause() else Unit
            KeyEvent.KEYCODE_MEDIA_PAUSE -> if (player.playWhenReady) controls.togglePlayPause() else Unit
            KeyEvent.KEYCODE_SPACE -> if (!panelOpen) controls.togglePlayPause() else null
            KeyEvent.KEYCODE_MEDIA_NEXT -> next(live, intro)
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> previous(live, intro)
            else -> null
        }
        return handled != null && overlay.reveal()
    }

    private fun seek(code: Int, live: Boolean) {
        val delta = if (code == KeyEvent.KEYCODE_MEDIA_REWIND) -SEEK_STEP_MS else SEEK_STEP_MS
        if (!live) {
            controls.seekBy(delta)
            overlay.reveal()
        } else if (overlay.liveBehindMs.value != null) {
            liveSeek(delta)
            overlay.reveal()
        }
    }

    private fun next(live: Boolean, intro: Boolean) {
        if (intro) {
            model.skipCinemaIntros()
        } else if (!live && !model.isSyncPlayActive()) {
            controls.next()
        }
    }

    private fun previous(live: Boolean, intro: Boolean) {
        if (live || intro) return
        if (model.isSyncPlayActive()) {
            controls.seekExact(0L)
            model.notifySyncPlaySeek(0L)
            overlay.currentPosMs.longValue = 0L
        } else {
            controls.previous()
        }
    }
}

private fun PlayerOverlayState.reveal(): Boolean {
    osdVisible.value = true
    return true
}

private fun PlayerOverlayState.toggleSheet(sheet: PlayerSheet): Boolean {
    activeSheet.value = if (activeSheet.value == sheet) null else sheet
    return reveal()
}
