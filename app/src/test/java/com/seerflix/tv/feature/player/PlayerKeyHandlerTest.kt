package com.seerflix.tv.feature.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerKeyHandlerTest {
    @Test fun overlaysRetainAllArrowsDuringLiveAndOnDemandPlayback() {
        for (horizontal in listOf(true, false)) {
            for (forward in listOf(true, false)) {
                for (live in listOf(true, false)) {
                    assertEquals(ArrowAction.PASS, arrowAction(horizontal, forward, true, live, 2))
                }
            }
        }
    }

    @Test fun horizontalArrowsOnlySeekOnDemand() {
        assertEquals(ArrowAction.SEEK, arrowAction(true, true, false, false, 0))
        assertEquals(ArrowAction.BANNER, arrowAction(true, false, false, true, 1))
        assertEquals(ArrowAction.GUIDE, arrowAction(true, true, false, true, 1))
        assertEquals(ArrowAction.PASS, arrowAction(true, true, false, true, 0))
    }

    @Test fun verticalArrowsRequireMultipleChannelsToSurf() {
        assertEquals(ArrowAction.REVEAL, arrowAction(false, false, false, true, 1))
        assertEquals(ArrowAction.REVEAL, arrowAction(false, true, false, false, 2))
        assertEquals(ArrowAction.SURF, arrowAction(false, true, false, true, 2))
    }
}
