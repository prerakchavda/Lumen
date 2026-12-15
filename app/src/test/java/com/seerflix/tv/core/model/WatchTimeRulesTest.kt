package com.seerflix.tv.core.model

import com.seerflix.tv.core.i18n.UiStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class WatchTimeRulesTest {
    private val evening = LocalDateTime.of(2026, 3, 10, 18, 30)
    private val profile = UserProfile(id = "p", name = "Kid", jellyfinUserId = "u", jellyfinToken = "t")

    @Test
    fun profileSettingsRetainTheExistingLimitAndBedtimeChoices() {
        assertEquals(listOf(0, 30, 60, 90, 120, 180), WatchTimeRules.LIMIT_CHOICES_MINUTES)
        assertEquals(listOf(-1, 19, 20, 21, 22), WatchTimeRules.BEDTIME_CHOICES)
    }

    @Test
    fun `bedtime covers the evening and the night until morning`() {
        assertFalse(WatchTimeRules.isBedtime(20, evening))
        assertTrue(WatchTimeRules.isBedtime(20, evening.withHour(20)))
        assertTrue(WatchTimeRules.isBedtime(20, evening.withHour(23)))
        assertTrue(WatchTimeRules.isBedtime(20, evening.withHour(2)))
        assertFalse(WatchTimeRules.isBedtime(20, evening.withHour(6)))
        assertFalse(WatchTimeRules.isBedtime(-1, evening.withHour(23)))
    }

    @Test
    fun `daily limit blocks once used up`() {
        assertNull(WatchTimeRules.block(60, -1, 59 * 60_000L, evening))
        assertEquals(WatchTimeRules.Block.DAILY_LIMIT, WatchTimeRules.block(60, -1, 60 * 60_000L, evening))
        assertNull(WatchTimeRules.block(0, -1, 10 * 60 * 60_000L, evening))
    }

    @Test
    fun `bedtime wins over the daily limit`() {
        assertEquals(WatchTimeRules.Block.BEDTIME, WatchTimeRules.block(60, 18, 90 * 60_000L, evening))
    }

    @Test
    fun `time counted on an earlier day starts over`() {
        val yesterday = profile.copy(watchTimeDay = "2026-03-09", watchTimeTodayMs = 99 * 60_000L)
        assertEquals(0L, WatchTimeRules.usedTodayMs(yesterday, evening))
        val updated = WatchTimeRules.withWatchTime(yesterday, 60_000L, evening)
        assertEquals("2026-03-10", updated.watchTimeDay)
        assertEquals(60_000L, updated.watchTimeTodayMs)
        assertEquals(2 * 60_000L, WatchTimeRules.withWatchTime(updated, 60_000L, evening).watchTimeTodayMs)
    }

    @Test
    fun `time saved late for the previous day is not charged to today`() {
        val today = profile.copy(watchTimeDay = "2026-03-10", watchTimeTodayMs = 5 * 60_000L)
        assertEquals(today, WatchTimeRules.withWatchTime(today, 60_000L, "2026-03-09"))
    }

    @Test
    fun `limits and bedtime need a parent to edit`() {
        assertFalse(profile.needsGuardianToEdit)
        assertTrue(profile.copy(dailyWatchLimitMinutes = 60).needsGuardianToEdit)
        assertTrue(profile.copy(bedtimeHour = 20).needsGuardianToEdit)
        assertFalse(profile.copy(bedtimeHour = 20).isRestricted)
    }

    @Test
    fun `minutes left rounds up and stops at zero`() {
        val limited = profile.copy(
            dailyWatchLimitMinutes = 30,
            watchTimeDay = "2026-03-10",
            watchTimeTodayMs = 10 * 60_000L + 1
        )
        assertEquals(20L, WatchTimeRules.minutesLeftToday(limited, evening))
        assertEquals(0L, WatchTimeRules.minutesLeftToday(limited.copy(watchTimeTodayMs = 40 * 60_000L), evening))
        assertNull(WatchTimeRules.minutesLeftToday(profile, evening))
    }

    @Test
    fun `minutes until watching stops takes the earlier of limit and bedtime`() {
        // 18:30, bedtime 19:00 (31 min incl. the current minute), 60 min limit with 50 used.
        assertEquals(10L, WatchTimeRules.minutesUntilBlock(60, 19, 50 * 60_000L, evening))
        assertEquals(31L, WatchTimeRules.minutesUntilBlock(120, 19, 0L, evening))
        assertNull(WatchTimeRules.minutesUntilBlock(0, -1, 0L, evening))
    }

    @Test
    fun `durations read naturally`() {
        val strings = UiStrings()
        assertEquals("30 min", WatchTimeRules.formatDuration(30, strings))
        assertEquals("1 h", WatchTimeRules.formatDuration(60, strings))
        assertEquals("1.5 h", WatchTimeRules.formatDuration(90, strings))
        assertEquals("2 h 15 min", WatchTimeRules.formatDuration(135, strings))
    }
}
