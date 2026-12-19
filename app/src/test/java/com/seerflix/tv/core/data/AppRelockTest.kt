package com.seerflix.tv.core.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRelockTest {

    private fun locks(
        hasPin: Boolean = true,
        unlocked: Boolean = true,
        awayMs: Long = AppRelock.GRACE_MS,
        handoff: Boolean = false
    ) = AppRelock.locksOnReturn(hasPin, unlocked, awayMs, handoff)

    @Test
    fun `a PIN profile left in the background is locked when the app comes back`() {
        assertTrue(locks())
        assertTrue(locks(awayMs = 8 * 60 * 60_000L))
    }

    @Test
    fun `a short trip away, a profile without a PIN and the picker itself do not lock`() {
        assertFalse(locks(awayMs = AppRelock.GRACE_MS - 1))
        assertFalse(locks(hasPin = false))
        assertFalse(locks(unlocked = false))
    }

    @Test
    fun `coming back from a screen Lumen opened does not lock, but only that once`() {
        AppRelock.consumeHandoff()
        AppRelock.expectReturn()
        assertFalse(locks(handoff = AppRelock.consumeHandoff()))
        assertTrue(locks(handoff = AppRelock.consumeHandoff()))
    }
}
