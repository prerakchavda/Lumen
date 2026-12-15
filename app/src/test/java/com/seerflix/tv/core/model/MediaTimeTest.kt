package com.seerflix.tv.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaTimeTest {
    @Test
    fun jellyfinMinuteIsSixtySeconds() {
        assertEquals(600_000_000L, TICKS_PER_MINUTE)
        assertEquals(60_000L, TICKS_PER_MINUTE / TICKS_PER_MS)
    }

    @Test
    fun timeLabelsPreserveThePlayerAndIptvFormats() {
        assertEquals("0:00", formatPlaybackTime(-1_000L, padMinutes = false))
        assertEquals("1:01", formatPlaybackTime(61_999L, padMinutes = false))
        assertEquals("01:01", formatPlaybackTime(61_999L, padMinutes = true))
        assertEquals("1:00:01", formatPlaybackTime(3_601_000L, padMinutes = false))
    }
}
