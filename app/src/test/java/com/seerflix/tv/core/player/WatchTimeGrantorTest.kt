package com.seerflix.tv.core.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.PinAttemptThrottle
import com.seerflix.tv.core.model.ContentRatingLimit
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.flow.first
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
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

/**
 * "More time" on the time's-up screen: only the PIN of an unrestricted profile may lift a child's
 * limit, and guessing it is throttled like every other PIN prompt. Runs on the real profile store;
 * the lockout clock is [elapsedMs].
 */
class WatchTimeGrantorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var elapsedMs = 1_000_000L
    private lateinit var prefs: SessionPreferences
    private lateinit var grantor: WatchTimeGrantor

    @Before
    fun setUp() {
        prefs = SessionPreferences(File(tempFolder.root, "session.preferences_pb"), Json { ignoreUnknownKeys = true })
        val authRepository = AuthRepository(
            prefs,
            FakeRetrofitApi("JellyfinApi").create(),
            FakeRetrofitApi("SeerrApi").create()
        )
        grantor = WatchTimeGrantor(authRepository, PinAttemptThrottle(prefs) { elapsedMs })
    }

    private fun grantorTest(body: suspend TestScope.() -> Unit): TestResult =
        runTest(timeout = 30.seconds, testBody = body)

    @Test
    fun `a parent's PIN gives the blocked profile extra time counted from now`() = grantorTest {
        signIn(parent(), sibling(), kid())
        val before = System.currentTimeMillis()

        val result = grantor.grant(KID, PARENT_PIN, minutes = 15)

        val after = System.currentTimeMillis()
        assertEquals(WatchTimeGrantor.Result.Granted, result)
        val grantedUntil = stored(KID).watchTimeBonusUntilMs
        assertTrue(grantedUntil in (before + 15 * MS_PER_MINUTE)..(after + 15 * MS_PER_MINUTE))
        // The limit is still used up, but nothing blocks while the extra time lasts.
        assertNull(WatchTimeRules.block(stored(KID), LocalDateTime.now()))
        assertEquals(0L, stored(SIBLING).watchTimeBonusUntilMs)
    }

    @Test
    fun `a wrong PIN grants nothing`() = grantorTest {
        signIn(parent(), kid())

        val result = grantor.grant(KID, "0000", minutes = 15)

        assertEquals(WatchTimeGrantor.Result.WrongPin, result)
        assertEquals(0L, stored(KID).watchTimeBonusUntilMs)
    }

    @Test
    fun `the child's own PIN and a restricted sibling's PIN grant nothing`() = grantorTest {
        signIn(parent(), sibling(), kid())

        val ownPin = grantor.grant(KID, KID_PIN, minutes = 15)
        val siblingPin = grantor.grant(KID, SIBLING_PIN, minutes = 15)

        assertEquals(WatchTimeGrantor.Result.WrongPin, ownPin)
        assertEquals(WatchTimeGrantor.Result.WrongPin, siblingPin)
        assertEquals(0L, stored(KID).watchTimeBonusUntilMs)
    }

    @Test
    fun `a profile that is itself under a watch-time limit cannot grant time`() = grantorTest {
        signIn(profile("limited-adult", pin = PARENT_PIN).copy(dailyWatchLimitMinutes = 120), kid())

        assertFalse(grantor.canGrant(KID))
        assertEquals(WatchTimeGrantor.Result.WrongPin, grantor.grant(KID, PARENT_PIN, minutes = 15))
        assertEquals(0L, stored(KID).watchTimeBonusUntilMs)
    }

    @Test
    fun `without a PIN protected parent nothing can be granted, not even with an empty PIN`() = grantorTest {
        signIn(profile("adult", pin = null), kid())

        assertFalse(grantor.canGrant(KID))
        assertEquals(WatchTimeGrantor.Result.WrongPin, grantor.grant(KID, "", minutes = 15))
        assertEquals(0L, stored(KID).watchTimeBonusUntilMs)
    }

    @Test
    fun `granting is offered once an unrestricted profile has a PIN`() = grantorTest {
        signIn(parent(), kid())

        assertTrue(grantor.canGrant(KID))
        // A parent cannot grant itself time: there is nobody else to ask.
        assertFalse(grantor.canGrant(PARENT))
    }

    @Test
    fun `the fifth wrong PIN locks granting, and the right PIN is refused until the lockout ends`() = grantorTest {
        signIn(parent(), kid())
        val firstFour = List(PinAttemptThrottle.MAX_ATTEMPTS - 1) { grantor.grant(KID, "0000", minutes = 15) }

        val fifth = grantor.grant(KID, "0000", minutes = 15)
        val rightPinWhileLocked = grantor.grant(KID, PARENT_PIN, minutes = 15)
        val grantedWhileLocked = stored(KID).watchTimeBonusUntilMs
        elapsedMs += FIRST_LOCKOUT_MS
        val rightPinAfterwards = grantor.grant(KID, PARENT_PIN, minutes = 15)

        assertTrue(firstFour.all { it == WatchTimeGrantor.Result.WrongPin })
        assertEquals(WatchTimeGrantor.Result.LockedOut(FIRST_LOCKOUT_MS), fifth)
        assertEquals(WatchTimeGrantor.Result.LockedOut(FIRST_LOCKOUT_MS), rightPinWhileLocked)
        assertEquals(0L, grantedWhileLocked)
        assertEquals(WatchTimeGrantor.Result.Granted, rightPinAfterwards)
    }

    @Test
    fun `the lockout counts down on the time-since-boot clock`() = grantorTest {
        signIn(parent(), kid())
        repeat(PinAttemptThrottle.MAX_ATTEMPTS) { grantor.grant(KID, "0000", minutes = 15) }

        elapsedMs += 10_000L
        val result = grantor.grant(KID, PARENT_PIN, minutes = 15)

        assertEquals(WatchTimeGrantor.Result.LockedOut(FIRST_LOCKOUT_MS - 10_000L), result)
    }

    @Test
    fun `the right PIN clears earlier wrong attempts`() = grantorTest {
        signIn(parent(), kid())
        repeat(PinAttemptThrottle.MAX_ATTEMPTS - 1) { grantor.grant(KID, "0000", minutes = 15) }
        grantor.grant(KID, PARENT_PIN, minutes = 15)

        val wrongAgain = List(PinAttemptThrottle.MAX_ATTEMPTS - 1) { grantor.grant(KID, "0000", minutes = 15) }

        assertTrue(wrongAgain.all { it == WatchTimeGrantor.Result.WrongPin })
    }

    private suspend fun signIn(vararg profiles: UserProfile) {
        profiles.forEach { prefs.upsertAndActivateProfile(it) }
    }

    private suspend fun stored(id: String): UserProfile = prefs.profilesFlow.first().first { it.id == id }

    private fun parent() = profile(PARENT, pin = PARENT_PIN)

    private fun sibling() = profile(SIBLING, pin = SIBLING_PIN).copy(maxContentRating = ContentRatingLimit.PG_13)

    /** A child whose 30 minutes for today are used up. */
    private fun kid() = profile(KID, pin = KID_PIN).copy(
        kidsMode = true,
        dailyWatchLimitMinutes = 30,
        watchTimeDay = WatchTimeRules.dayKey(LocalDateTime.now()),
        watchTimeTodayMs = 30 * MS_PER_MINUTE
    )

    private fun profile(id: String, pin: String?) = UserProfile(
        id = id,
        name = id,
        jellyfinUserId = "jf-$id",
        jellyfinToken = "placeholder",
        pinHash = pin?.let(SessionPreferences::hashPin)
    )

    private companion object {
        const val PARENT = "parent"
        const val SIBLING = "sibling"
        const val KID = "kid"
        const val PARENT_PIN = "4821"
        const val SIBLING_PIN = "1111"
        const val KID_PIN = "2222"
        val FIRST_LOCKOUT_MS = PinAttemptThrottle.LOCKOUT_STEPS_MS.first()
    }
}
