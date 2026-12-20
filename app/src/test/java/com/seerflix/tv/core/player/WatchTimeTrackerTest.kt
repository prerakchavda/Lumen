package com.seerflix.tv.core.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

/**
 * The tracker is what actually stops a child's playback, so it runs here against the real profile
 * store. Every rule is checked at a given time of day; only parent-granted extra time is compared
 * with the device clock, which the tracker reads itself.
 *
 * The tracker saves on Dispatchers.IO in a scope of its own, so saved time is awaited on the
 * profile store ([savedAfter]), bounded by the test's timeout.
 */
class WatchTimeTrackerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var prefs: SessionPreferences
    private lateinit var authRepository: AuthRepository

    @Before
    fun setUp() {
        prefs = SessionPreferences(File(tempFolder.root, "session.preferences_pb"), Json { ignoreUnknownKeys = true })
        authRepository = AuthRepository(
            prefs,
            FakeRetrofitApi("JellyfinApi").create(),
            FakeRetrofitApi("SeerrApi").create()
        )
    }

    private fun trackerTest(body: suspend TestScope.() -> Unit): TestResult =
        runTest(timeout = 30.seconds, testBody = body)

    @Test
    fun `a profile under its daily limit may watch and knows how long is left`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)

        val block = tracker.start(kid(limitMinutes = 30, usedMinutes = 10), AFTERNOON)

        assertNull(block)
        assertTrue(tracker.hasRules)
        assertEquals(20L, tracker.minutesLeftToday)
    }

    @Test
    fun `a used up daily limit blocks at the start`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)

        val block = tracker.start(kid(limitMinutes = 30, usedMinutes = 30), AFTERNOON)

        assertEquals(WatchTimeRules.Block.DAILY_LIMIT, block)
        assertEquals(0L, tracker.minutesLeftToday)
    }

    @Test
    fun `playback counts towards the limit and is stopped when the limit is reached`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)
        tracker.start(save(kid(limitMinutes = 30, usedMinutes = 29)), AFTERNOON)

        val halfway = tracker.add(HALF_MINUTE_MS, AFTERNOON)
        val atLimit = tracker.add(HALF_MINUTE_MS, AFTERNOON.plusSeconds(30))

        assertNull(halfway)
        assertEquals(WatchTimeRules.Block.DAILY_LIMIT, atLimit)
    }

    @Test
    fun `bedtime blocks from its hour through midnight until six in the morning`() = trackerTest {
        val profile = kid(bedtimeHour = 20)
        fun blockAt(hour: Int, minute: Int, nextDay: Boolean = false): WatchTimeRules.Block? {
            val day = if (nextDay) DAY.plusDays(1) else DAY
            return WatchTimeTracker(authRepository).start(profile, day.atTime(hour, minute))
        }

        assertNull(blockAt(19, 59))
        assertEquals(WatchTimeRules.Block.BEDTIME, blockAt(20, 0))
        assertEquals(WatchTimeRules.Block.BEDTIME, blockAt(23, 59))
        assertEquals(WatchTimeRules.Block.BEDTIME, blockAt(0, 0, nextDay = true))
        assertEquals(WatchTimeRules.Block.BEDTIME, blockAt(5, 59, nextDay = true))
        assertNull(blockAt(6, 0, nextDay = true))
    }

    @Test
    fun `playback that runs into bedtime is stopped`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)
        val beforeBed = DAY.atTime(19, 59, 50)
        tracker.start(save(kid(bedtimeHour = 20)), beforeBed)

        val stillAllowed = tracker.add(TICK_MS, beforeBed.plusSeconds(5))
        val bedtime = tracker.add(TICK_MS, beforeBed.plusSeconds(20))

        assertNull(stillAllowed)
        assertEquals(WatchTimeRules.Block.BEDTIME, bedtime)
    }

    @Test
    fun `bedtime wins over a daily limit that still has time left`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)

        val block = tracker.start(kid(limitMinutes = 120, bedtimeHour = 19), DAY.atTime(21, 0))

        assertEquals(WatchTimeRules.Block.BEDTIME, block)
    }

    @Test
    fun `watched time is saved and counted again by the next player`() = trackerTest {
        val profile = save(kid(limitMinutes = 30))
        val first = WatchTimeTracker(authRepository)
        first.start(profile, AFTERNOON)
        val afterFirst = savedAfter({ it.watchTimeTodayMs == MS_PER_MINUTE }) {
            first.add(MS_PER_MINUTE, AFTERNOON)
        }

        val second = WatchTimeTracker(authRepository)
        second.start(afterFirst, AFTERNOON.plusHours(1))
        val afterSecond = savedAfter({ it.watchTimeTodayMs == 3 * MS_PER_MINUTE }) {
            second.add(2 * MS_PER_MINUTE, AFTERNOON.plusHours(1))
        }

        assertEquals(DAY.toString(), afterSecond.watchTimeDay)
        assertEquals(27L, second.minutesLeftToday)
    }

    @Test
    fun `time under a minute is saved when the player closes`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)
        tracker.start(save(kid(limitMinutes = 30)), AFTERNOON)
        tracker.add(TICK_MS, AFTERNOON)

        val saved = savedAfter({ it.watchTimeTodayMs > 0L }) { tracker.flush() }

        assertEquals(TICK_MS, saved.watchTimeTodayMs)
        assertEquals(DAY.toString(), saved.watchTimeDay)
    }

    @Test
    fun `yesterday's watch time does not count today`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)

        val block = tracker.start(kid(limitMinutes = 30, usedMinutes = 30), AFTERNOON.plusDays(1))

        assertNull(block)
        assertEquals(30L, tracker.minutesLeftToday)
    }

    @Test
    fun `playing past midnight starts the new day's count and saves it under the new day`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)
        val lateEvening = DAY.atTime(23, 59, 30)
        tracker.start(save(kid(limitMinutes = 30, usedMinutes = 29)), lateEvening)

        var block: WatchTimeRules.Block? = null
        val saved = savedAfter({ it.watchTimeDay == DAY.plusDays(1).toString() }) {
            block = tracker.add(MS_PER_MINUTE, lateEvening.plusMinutes(1))
        }

        assertNull(block)
        assertEquals(29L, tracker.minutesLeftToday)
        assertEquals(MS_PER_MINUTE, saved.watchTimeTodayMs)
    }

    @Test
    fun `a profile without a limit or bedtime is never blocked`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)

        val atStart = tracker.start(kid(), DAY.atTime(23, 0))
        val afterHours = tracker.add(600 * MS_PER_MINUTE, DAY.atTime(23, 30))

        assertNull(atStart)
        assertNull(afterHours)
        assertFalse(tracker.hasRules)
        assertNull(tracker.minutesLeftToday)
        assertNull(tracker.takeEndingSoonWarning(DAY.atTime(23, 30)))
    }

    @Test
    fun `extra time from a parent lifts the limit and bedtime while it lasts`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)
        val outOfTime = kid(limitMinutes = 30, usedMinutes = 30, bedtimeHour = 20)
        val granted = outOfTime.copy(watchTimeBonusUntilMs = System.currentTimeMillis() + HOUR_MS)

        val atStart = tracker.start(save(granted), DAY.atTime(21, 0))
        val whilePlaying = tracker.add(MS_PER_MINUTE, DAY.atTime(21, 1))

        assertNull(atStart)
        assertNull(whilePlaying)
    }

    @Test
    fun `extra time that has run out no longer lifts the limit`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)
        val outOfTime = kid(limitMinutes = 30, usedMinutes = 30)
        val expired = outOfTime.copy(watchTimeBonusUntilMs = System.currentTimeMillis() - 1L)

        val block = tracker.start(expired, AFTERNOON)

        assertEquals(WatchTimeRules.Block.DAILY_LIMIT, block)
    }

    @Test
    fun `the ending-soon warning comes once, when five minutes or less are left`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)
        tracker.start(save(kid(limitMinutes = 30, usedMinutes = 24)), AFTERNOON)

        val sixLeft = tracker.takeEndingSoonWarning(AFTERNOON)
        tracker.add(MS_PER_MINUTE, AFTERNOON)
        val fiveLeft = tracker.takeEndingSoonWarning(AFTERNOON)
        val again = tracker.takeEndingSoonWarning(AFTERNOON)

        assertNull(sixLeft)
        assertEquals(5L, fiveLeft)
        assertNull(again)
    }

    @Test
    fun `the ending-soon warning counts down to bedtime when that comes first`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)
        val closeToBed = DAY.atTime(19, 57)
        tracker.start(kid(limitMinutes = 120, bedtimeHour = 20), closeToBed)

        assertEquals(4L, tracker.takeEndingSoonWarning(closeToBed))
    }

    @Test
    fun `new extra time from a parent is warned about again before it runs out`() = trackerTest {
        val tracker = WatchTimeTracker(authRepository)
        val outOfTime = kid(limitMinutes = 30, usedMinutes = 30)
        fun grantedMinutes(minutes: Int) =
            outOfTime.copy(watchTimeBonusUntilMs = System.currentTimeMillis() + minutes * MS_PER_MINUTE)
        tracker.start(grantedMinutes(3), AFTERNOON)
        val firstGrant = tracker.takeEndingSoonWarning(AFTERNOON)

        tracker.start(grantedMinutes(4), AFTERNOON)
        val secondGrant = tracker.takeEndingSoonWarning(AFTERNOON)

        assertEquals(3L, firstGrant)
        assertEquals(4L, secondGrant)
    }

    private fun kid(limitMinutes: Int = 0, usedMinutes: Int = 0, bedtimeHour: Int = -1) = UserProfile(
        id = KID_ID,
        name = "Kid",
        jellyfinUserId = "jf-kid",
        jellyfinToken = "placeholder",
        dailyWatchLimitMinutes = limitMinutes,
        bedtimeHour = bedtimeHour,
        watchTimeDay = DAY.toString(),
        watchTimeTodayMs = usedMinutes * MS_PER_MINUTE
    )

    /** Puts [profile] on the device, so watched time can be saved on it. */
    private suspend fun save(profile: UserProfile): UserProfile = prefs.upsertAndActivateProfile(profile)

    /**
     * Runs [action] and returns the kid's profile once the store holds one that [matches].
     *
     * The store is being watched before [action] runs: with DataStore 1.1.1 a reader that starts
     * while a write is in flight can miss that write for good.
     */
    private suspend fun TestScope.savedAfter(matches: (UserProfile) -> Boolean, action: () -> Unit): UserProfile {
        val watching = CompletableDeferred<Unit>()
        val saved = async {
            prefs.profilesFlow
                .onEach { watching.complete(Unit) }
                .first { profiles -> profiles.any { it.id == KID_ID && matches(it) } }
                .first { it.id == KID_ID }
        }
        watching.await()
        action()
        return saved.await()
    }

    private companion object {
        const val KID_ID = "kid"
        const val HOUR_MS = 60 * MS_PER_MINUTE
        const val HALF_MINUTE_MS = MS_PER_MINUTE / 2
        const val TICK_MS = WatchTimeTracker.TICK_MS
        val DAY: LocalDate = LocalDate.of(2026, 3, 14)
        val AFTERNOON: LocalDateTime = DAY.atTime(15, 0)
    }
}
