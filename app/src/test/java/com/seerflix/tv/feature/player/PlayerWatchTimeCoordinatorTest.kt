package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.PinAttemptThrottle
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.FakeRetrofitApi
import com.seerflix.tv.core.player.WatchTimeGrantor
import com.seerflix.tv.core.player.WatchTimeTracker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

/**
 * What the player shows for a profile's watch-time rules. The coordinator reads the device clock
 * itself, so the profiles here are blocked (or not) at any time of day; the rules at given times
 * are covered by WatchTimeTrackerTest.
 */
class PlayerWatchTimeCoordinatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val strings = stringsForLanguage("en")
    private val uiState = MutableStateFlow(PlayerUiState())
    private val feedback = mutableListOf<String>()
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

    private fun coordinatorTest(body: suspend TestScope.(PlayerWatchTimeCoordinator) -> Unit): TestResult =
        runTest(timeout = 30.seconds) {
            val coordinator = PlayerWatchTimeCoordinator(
                scope = backgroundScope,
                uiStateFlow = uiState,
                authRepository = authRepository,
                grantor = WatchTimeGrantor(authRepository, PinAttemptThrottle(prefs) { 0L }),
                strings = { strings },
                showFeedback = { message, _ -> feedback += message }
            )
            body(coordinator)
        }

    @Test
    fun `used up watch time blocks, stops autoplay and offers the parent's PIN`() = coordinatorTest { coordinator ->
        signIn(parent())
        val kid = signIn(outOfTime(kid()))

        val blocked = coordinator.blocksPlayback(kid, announceTimeLeft = true)

        assertTrue(blocked)
        val state = uiState.first { it.watchTimeCanGrant }
        assertTrue(state.watchTimeBlocked)
        assertTrue(state.autoplayCancelled)
        assertFalse(state.isLoading)
        assertTrue(state.errorMessage in blockMessages())
        assertTrue(feedback.isEmpty())
    }

    @Test
    fun `time left today is announced when a title starts, and not on a reload`() = coordinatorTest { coordinator ->
        val kid = signIn(kid().copy(dailyWatchLimitMinutes = 90))

        val blockedAtStart = coordinator.blocksPlayback(kid, announceTimeLeft = true)
        val blockedOnReload = coordinator.blocksPlayback(kid, announceTimeLeft = false)

        assertFalse(blockedAtStart)
        assertFalse(blockedOnReload)
        assertFalse(uiState.value.watchTimeBlocked)
        assertEquals(listOf(strings.watchTimeLeftToday.format("1.5 h")), feedback)
    }

    @Test
    fun `a profile without a daily limit gets no announcement`() = coordinatorTest { coordinator ->
        val adult = signIn(parent())

        val blocked = coordinator.blocksPlayback(adult, announceTimeLeft = true)

        assertFalse(blocked)
        assertTrue(feedback.isEmpty())
    }

    @Test
    fun `counted playback reaching the limit shows the block`() = coordinatorTest { coordinator ->
        val kid = signIn(kid().copy(dailyWatchLimitMinutes = 1))
        coordinator.blocksPlayback(kid, announceTimeLeft = false)

        coordinator.add(MS_PER_MINUTE)

        val state = uiState.value
        assertTrue(state.watchTimeBlocked)
        assertTrue(state.autoplayCancelled)
        assertEquals(strings.watchLimitReached, state.errorMessage)
    }

    @Test
    fun `the last minutes are announced once`() = coordinatorTest { coordinator ->
        val kid = signIn(kid().copy(dailyWatchLimitMinutes = 5))
        coordinator.blocksPlayback(kid, announceTimeLeft = false)

        coordinator.add(WatchTimeTracker.TICK_MS)
        coordinator.add(WatchTimeTracker.TICK_MS)

        assertFalse(uiState.value.watchTimeBlocked)
        assertEquals(listOf(strings.watchTimeEndingSoon.format("5 min")), feedback)
    }

    @Test
    fun `a parent's PIN lifts the block for the profile that was blocked`() = coordinatorTest { coordinator ->
        signIn(parent())
        val kid = signIn(outOfTime(kid()))
        coordinator.blocksPlayback(kid, announceTimeLeft = false)

        val result = coordinator.grant(PARENT_PIN, minutes = 15)
        val granted = prefs.profilesFlow.first().first { it.id == kid.id }
        val blockedAfterwards = coordinator.blocksPlayback(granted, announceTimeLeft = false)

        assertEquals(WatchTimeGrantor.Result.Granted, result)
        assertFalse(blockedAfterwards)
        assertFalse(uiState.value.watchTimeBlocked)
    }

    @Test
    fun `a wrong PIN leaves the profile blocked`() = coordinatorTest { coordinator ->
        signIn(parent())
        val kid = signIn(outOfTime(kid()))
        coordinator.blocksPlayback(kid, announceTimeLeft = false)

        val result = coordinator.grant("0000", minutes = 15)
        val unchanged = prefs.profilesFlow.first().first { it.id == kid.id }

        assertEquals(WatchTimeGrantor.Result.WrongPin, result)
        assertTrue(coordinator.blocksPlayback(unchanged, announceTimeLeft = false))
        assertTrue(uiState.value.watchTimeBlocked)
    }

    @Test
    fun `a PIN entered before any profile started watching grants nothing`() = coordinatorTest { coordinator ->
        signIn(parent())
        signIn(outOfTime(kid()))

        val result = coordinator.grant(PARENT_PIN, minutes = 15)

        assertEquals(WatchTimeGrantor.Result.WrongPin, result)
        assertEquals(0L, prefs.profilesFlow.first().first { it.id == "kid" }.watchTimeBonusUntilMs)
    }

    @Test
    fun `leaving the player saves the time counted since the last save`() = coordinatorTest { coordinator ->
        val kid = signIn(kid().copy(dailyWatchLimitMinutes = 90))
        coordinator.blocksPlayback(kid, announceTimeLeft = false)
        coordinator.add(WatchTimeTracker.TICK_MS)
        // Watching before the save starts: a DataStore 1.1.1 reader that starts during a write can miss it.
        val watching = CompletableDeferred<Unit>()
        val saved = async {
            prefs.profilesFlow.onEach { watching.complete(Unit) }
                .first { profiles -> profiles.any { it.watchTimeTodayMs > 0L } }
        }
        watching.await()

        coordinator.flush()

        assertEquals(WatchTimeTracker.TICK_MS, saved.await().first { it.id == kid.id }.watchTimeTodayMs)
    }

    private suspend fun signIn(profile: UserProfile): UserProfile = prefs.upsertAndActivateProfile(profile)

    private fun kid() = UserProfile(id = "kid", name = "Kid", jellyfinUserId = "jf-kid", jellyfinToken = "placeholder")

    private fun parent() = UserProfile(
        id = "parent",
        name = "Parent",
        jellyfinUserId = "jf-parent",
        jellyfinToken = "placeholder",
        pinHash = SessionPreferences.hashPin(PARENT_PIN)
    )

    /** Blocked whenever the test runs: the daily limit is used up, and past midnight it is bedtime. */
    private fun outOfTime(profile: UserProfile): UserProfile = profile.copy(
        dailyWatchLimitMinutes = LIMIT_MINUTES,
        bedtimeHour = BEDTIME_HOUR,
        watchTimeDay = WatchTimeRules.dayKey(LocalDateTime.now()),
        watchTimeTodayMs = LIMIT_MINUTES * MS_PER_MINUTE
    )

    private fun blockMessages(): Set<String> =
        WatchTimeRules.Block.entries.map { WatchTimeTracker.message(it, strings) }.toSet()

    private companion object {
        const val PARENT_PIN = "4821"
        const val LIMIT_MINUTES = 30
        const val BEDTIME_HOUR = 22
    }
}
