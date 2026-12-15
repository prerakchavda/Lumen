package com.seerflix.tv.ui.components

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvKeyLongPressTrackerTest {

    @Test
    fun `short tap on OK fires CLICK on release`() {
        val tracker = TvKeyLongPressTracker(longPressTimeoutMs = 450L)

        assertEquals(
            TvKeyAction.CONSUMED,
            tracker.onKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0, false, false, 0L)
        )
        assertTrue(tracker.isPressed)

        assertEquals(
            TvKeyAction.CLICK,
            tracker.onKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0, false, false, 120L)
        )
        assertFalse(tracker.isPressed)
    }

    @Test
    fun `holding OK until timer fires triggers LONG_CLICK once and suppresses CLICK on release`() {
        val tracker = TvKeyLongPressTracker(longPressTimeoutMs = 450L)

        assertEquals(
            TvKeyAction.CONSUMED,
            tracker.onKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0, false, false, 0L)
        )
        assertEquals(TvKeyAction.LONG_CLICK, tracker.onTimerFired())
        // Subsequent repeat downs and the final key release must not re-fire long-click or click.
        assertEquals(
            TvKeyAction.CONSUMED,
            tracker.onKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 2, true, false, 520L)
        )
        assertEquals(
            TvKeyAction.CONSUMED,
            tracker.onKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0, false, false, 650L)
        )
        assertFalse(tracker.isPressed)
    }

    @Test
    fun `holding Enter with hardware repeat long-press fires LONG_CLICK once and suppresses timer and release`() {
        val tracker = TvKeyLongPressTracker(longPressTimeoutMs = 450L)

        assertEquals(
            TvKeyAction.CONSUMED,
            tracker.onKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0, false, false, 0L)
        )
        assertEquals(
            TvKeyAction.LONG_CLICK,
            tracker.onKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 1, true, false, 400L)
        )
        assertEquals(TvKeyAction.NONE, tracker.onTimerFired())
        assertEquals(
            TvKeyAction.CONSUMED,
            tracker.onKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0, false, false, 600L)
        )
    }

    @Test
    fun `menu key immediately triggers LONG_CLICK`() {
        val tracker = TvKeyLongPressTracker()
        assertEquals(
            TvKeyAction.LONG_CLICK,
            tracker.onKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU, 0, false, false, 0L)
        )
        assertEquals(
            TvKeyAction.NONE,
            tracker.onKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU, 1, false, false, 100L)
        )
    }

    @Test
    fun `stray ACTION_UP or canceled press never fires CLICK`() {
        val tracker = TvKeyLongPressTracker()
        assertEquals(
            TvKeyAction.NONE,
            tracker.onKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0, false, false, 50L)
        )

        tracker.onKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0, false, false, 0L)
        assertEquals(
            TvKeyAction.CONSUMED,
            tracker.onKeyEvent(
                KeyEvent.ACTION_UP,
                KeyEvent.KEYCODE_DPAD_CENTER,
                0,
                false,
                isCanceled = true,
                heldDurationMs = 100L
            )
        )
    }

    @Test
    fun `reset cancels pending timer on focus loss`() {
        val tracker = TvKeyLongPressTracker()
        tracker.onKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0, false, false, 0L)
        tracker.reset()
        assertEquals(TvKeyAction.NONE, tracker.onTimerFired())
        assertFalse(tracker.isPressed)
    }
}
