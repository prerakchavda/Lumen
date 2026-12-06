package com.seerflix.tv.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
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

private class TvLongPressKeyElement(
    private val onClick: () -> Unit,
    private val onLongClick: () -> Unit
) : ModifierNodeElement<TvLongPressKeyNode>() {
    override fun create(): TvLongPressKeyNode = TvLongPressKeyNode(onClick, onLongClick)

    override fun update(node: TvLongPressKeyNode) {
        node.onClick = onClick
        node.onLongClick = onLongClick
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tvLongPressKey"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TvLongPressKeyElement) return false
        return onClick === other.onClick && onLongClick === other.onLongClick
    }

    override fun hashCode(): Int = 31 * System.identityHashCode(onClick) + System.identityHashCode(onLongClick)
}

private class TvLongPressKeyNode(
    var onClick: () -> Unit,
    var onLongClick: () -> Unit
) : Modifier.Node(), KeyInputModifierNode, FocusEventModifierNode {
    private val tracker = TvKeyLongPressTracker()
    private var timerJob: Job? = null

    private fun cancelPending() {
        timerJob?.cancel()
        timerJob = null
        tracker.reset()
    }

    override fun onDetach() {
        cancelPending()
    }

    override fun onFocusEvent(focusState: FocusState) {
        if (!focusState.hasFocus) cancelPending()
    }

    override fun onPreKeyEvent(event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        val native = event.nativeKeyEvent
        val heldMs = (native.eventTime - native.downTime).coerceAtLeast(0L)
        val action = tracker.onKeyEvent(
            action = native.action,
            keyCode = native.keyCode,
            repeatCount = native.repeatCount,
            isLongPress = native.isLongPress,
            isCanceled = native.isCanceled,
            heldDurationMs = heldMs
        )
        return when (action) {
            TvKeyAction.NONE -> false
            TvKeyAction.CONSUMED -> {
                if (native.action == KeyEvent.ACTION_DOWN && native.repeatCount == 0 && tracker.isPressed) {
                    timerJob?.cancel()
                    timerJob = coroutineScope.launch {
                        delay(TV_LONG_PRESS_TIMEOUT_MS)
                        if (tracker.onTimerFired() == TvKeyAction.LONG_CLICK) {
                            onLongClick()
                        }
                    }
                } else if (native.action == KeyEvent.ACTION_UP) {
                    timerJob?.cancel()
                    timerJob = null
                }
                true
            }
            TvKeyAction.CLICK -> {
                timerJob?.cancel()
                timerJob = null
                onClick()
                true
            }
            TvKeyAction.LONG_CLICK -> {
                timerJob?.cancel()
                timerJob = null
                onLongClick()
                true
            }
        }
    }

    override fun onKeyEvent(event: androidx.compose.ui.input.key.KeyEvent): Boolean = false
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
    return this
        .then(TvLongPressKeyElement(onClick = onClick, onLongClick = onLongClick))
        .combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        )
}
