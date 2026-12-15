package com.seerflix.tv.feature.iptv

import org.junit.Assert.assertEquals
import org.junit.Test

class GuideTimeTest {
    @Test
    fun firstSlotAdvancesAtTheHalfHour() {
        assertEquals(0L, guideWindowStart(3_599_999L))
        assertEquals(1_800L, guideWindowStart(3_600_000L))
        assertEquals(1_800L, guideWindowStart(5_399_999L))
        assertEquals(3_600L, guideWindowStart(5_400_000L))
    }
}
