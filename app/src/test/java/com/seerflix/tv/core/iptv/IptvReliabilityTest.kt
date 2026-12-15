package com.seerflix.tv.core.iptv

import com.seerflix.tv.core.data.BoundedCache
import com.seerflix.tv.core.player.BufferingWatchdog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class IptvReliabilityTest {
    private val shows = listOf(IptvProgramme("News", null, 100L, 160L))

    @Test fun nowNextExpiresWhenTheProgrammeEndsButTimelineRetainsThePast() {
        val caches = IptvCaches()
        caches.nowNext.put(1, 100, shows)
        caches.guide.put(1, 100, shows)
        assertSame(shows, caches.nowNext.fresh(1, 159))
        assertNull(caches.nowNext.fresh(1, 160))
        assertSame(shows, caches.guide.fresh(1, 160))
        assertNull(caches.guide.fresh(1, 1000))
    }

    @Test fun emptyListingsExpireAndClockRollbackInvalidatesEntries() {
        val cache = ProgrammeCache(2, 120)
        cache.put(1, 100, emptyList())
        assertNull(cache.fresh(1, 99))
        assertTrue(cache.fresh(1, 219)!!.isEmpty())
        assertNull(cache.fresh(1, 220))
    }

    @Test fun readingAnEntryProtectsItFromEviction() {
        val cache = BoundedCache<Long, String>(2)
        cache[1] = "one"
        cache[2] = "two"
        assertEquals("one", cache[1])
        cache[3] = "three"
        assertNull(cache[2])
        assertEquals("one", cache[1])
        assertEquals("three", cache[3])
    }

    @Test fun rowUpdatesPreservePreviousSnapshotsAndBoundRetainedChannels() {
        val old = mapOf(1L to "a", 2L to "b")
        val updated = old.withIptvRow(1, "new", 2).withIptvRow(3, "c", 2)
        assertEquals(mapOf(1L to "new", 3L to "c"), updated)
        assertEquals("a", old[1L])
        assertEquals("b", old[2L])
    }

    @Test fun continuousBufferingTriggersOnceAtThreshold() {
        val timer = BufferingWatchdog()
        assertFalse(timer.timedOut(1, true, 100))
        assertFalse(timer.timedOut(1, true, 30_099))
        assertTrue(timer.timedOut(1, true, 30_100))
        assertFalse(timer.timedOut(1, true, 65_000))
    }

    @Test fun switchingStreamsPausingAndRecoveryResetTheTimer() {
        val timer = BufferingWatchdog(10)
        assertFalse(timer.timedOut(1, true, 0))
        assertFalse(timer.timedOut(2, true, 10))
        assertFalse(timer.timedOut(2, false, 21))
        assertFalse(timer.timedOut(2, true, 40))
        assertTrue(timer.timedOut(2, true, 50))
        assertFalse(timer.timedOut(null, true, 61))
        assertFalse(timer.timedOut(2, true, 80))
        assertTrue(timer.timedOut(2, true, 90))
    }

    @Test fun freshLiveAttemptRearmsWithoutNeedingAnIdleSample() {
        val timer = BufferingWatchdog()
        assertFalse(timer.timedOut(0, true, 1_000, 12_000))
        assertTrue(timer.timedOut(0, true, 13_000, 12_000))
        assertFalse(timer.timedOut(1, true, 14_000, 8_000))
        assertTrue(timer.timedOut(1, true, 22_000, 8_000))
    }
}
