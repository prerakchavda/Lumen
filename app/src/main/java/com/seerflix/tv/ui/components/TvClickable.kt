package com.seerflix.tv.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val TV_LONG_PRESS_TIMEOUT_MS = 450L

internal enum class TvKeyAction {
    NONE,
    CONSUMED,
    CLICK,
    LONG_CLICK
}

/**
 * Pure state machine for Android TV D-pad OK/Enter short-press vs long-press (plus the Menu key).
 *
 * Compose Foundation 1.7's `combinedClickable` does not trigger `onLongClick` for hardware D-pad
 * keys — holding OK/Enter ignores `onLongClick` and fires `onClick` on release. This tracker:
 * - Fires [TvKeyAction.CLICK] on short tap (`ACTION_DOWN` -> `ACTION_UP` before timeout).
 * - Fires [TvKeyAction.LONG_CLICK] once when held past [longPressTimeoutMs] (either via the
 *   coroutine timer for HDMI-CEC/IR remotes that omit repeat events, or via key repeat /
 *   `isLongPress` on standard remotes) and consumes subsequent repeats and `ACTION_UP` so
 *   `onClick` never fires after a long-press.
 * - Fires [TvKeyAction.LONG_CLICK] immediately on `KEYCODE_MENU` (`ACTION_DOWN`, `repeatCount == 0`).
 * - Ignores stray `ACTION_UP` events that had no matching `ACTION_DOWN` on this element.
 */
internal class TvKeyLongPressTracker(
    private val longPressTimeoutMs: Long = TV_LONG_PRESS_TIMEOUT_MS
) {
    var isPressed: Boolean = false
        private set
    private var longPressTriggered: Boolean = false

    fun onKeyEvent(
        action: Int,
        keyCode: Int,
        repeatCount: Int,
        isLongPress: Boolean,
        isCanceled: Boolean,
        heldDurationMs: Long
    ): TvKeyAction {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            return if (action == KeyEvent.ACTION_DOWN && repeatCount == 0) {
                reset()
                TvKeyAction.LONG_CLICK
            } else {
                TvKeyAction.NONE
            }
        }
        if (!isConfirmKey(keyCode)) return TvKeyAction.NONE

        return when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (repeatCount == 0) {
                    isPressed = true
                    longPressTriggered = false
                    TvKeyAction.CONSUMED
                } else if (isPressed && !longPressTriggered && (isLongPress || heldDurationMs >= longPressTimeoutMs)) {
                    longPressTriggered = true
                    TvKeyAction.LONG_CLICK
                } else {
                    if (isPressed) TvKeyAction.CONSUMED else TvKeyAction.NONE
                }
            }
            KeyEvent.ACTION_UP -> {
                if (!isPressed) return TvKeyAction.NONE
                val shouldClick = !longPressTriggered && !isCanceled
                reset()
                if (shouldClick) TvKeyAction.CLICK else TvKeyAction.CONSUMED
            }
            else -> TvKeyAction.NONE
        }
    }

    fun onTimerFired(): TvKeyAction {
        if (!isPressed || longPressTriggered) return TvKeyAction.NONE
        longPressTriggered = true
        return TvKeyAction.LONG_CLICK
    }

    fun reset() {
        isPressed = false
        longPressTriggered = false
    }

    companion object {
        fun isConfirmKey(keyCode: Int): Boolean =
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
    }
}

/**
 * Click + reliable Android TV D-pad long-press modifier.
 *
 * When [onLongClick] is non-null, intercepts D-pad OK / Enter (and Menu) before
 * [combinedClickable] so holding OK reliably invokes [onLongClick] after [TV_LONG_PRESS_TIMEOUT_MS]
 * without triggering [onClick] on release, while keeping touch/mouse/accessibility [combinedClickable]
 * support intact.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tvClickable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
): Modifier {
    if (onLongClick == null) return clickable(onClick = onClick)
    return composed {
        val currentOnClick by rememberUpdatedState(onClick)
        val currentOnLongClick by rememberUpdatedState(onLongClick)
        val scope = rememberCoroutineScope()
        val tracker = remember { TvKeyLongPressTracker() }
        val timerHolder = remember { arrayOfNulls<Job>(1) }

        fun cancelPending() {
            timerHolder[0]?.cancel()
            timerHolder[0] = null
            tracker.reset()
        }

        DisposableEffect(Unit) {
            onDispose { cancelPending() }
        }

        this
            .onFocusChanged { if (!it.hasFocus) cancelPending() }
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                val heldMs = (native.eventTime - native.downTime).coerceAtLeast(0L)
                val action = tracker.onKeyEvent(
                    action = native.action,
                    keyCode = native.keyCode,
                    repeatCount = native.repeatCount,
                    isLongPress = native.isLongPress,
                    isCanceled = native.isCanceled,
                    heldDurationMs = heldMs
                )
                when (action) {
                    TvKeyAction.NONE -> false
                    TvKeyAction.CONSUMED -> {
                        if (native.action == KeyEvent.ACTION_DOWN && native.repeatCount == 0 && tracker.isPressed) {
                            timerHolder[0]?.cancel()
                            timerHolder[0] = scope.launch {
                                delay(TV_LONG_PRESS_TIMEOUT_MS)
                                if (tracker.onTimerFired() == TvKeyAction.LONG_CLICK) {
                                    currentOnLongClick()
                                }
                            }
                        } else if (native.action == KeyEvent.ACTION_UP) {
                            timerHolder[0]?.cancel()
                            timerHolder[0] = null
                        }
                        true
                    }
                    TvKeyAction.CLICK -> {
                        timerHolder[0]?.cancel()
                        timerHolder[0] = null
                        currentOnClick()
                        true
                    }
                    TvKeyAction.LONG_CLICK -> {
                        timerHolder[0]?.cancel()
                        timerHolder[0] = null
                        currentOnLongClick()
                        true
                    }
                }
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    }
}
