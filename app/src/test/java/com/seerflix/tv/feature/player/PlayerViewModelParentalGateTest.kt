package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.ContentRatingLimit
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.WatchTimeGrantor
import com.seerflix.tv.core.player.WatchTimeTracker
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.movie
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.profile
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * What a profile may not watch must be refused by the player itself, whatever opened it (a deep
 * link, a remote command, the queue), and before the server is asked for a stream.
 */
internal class PlayerViewModelParentalGateTest : PlayerViewModelTestBase() {

    @Test
    fun `a restricted profile is refused a title above its rating and no stream is requested`() = playerTest {
        player.signIn(profile().copy(maxContentRating = ContentRatingLimit.PG_13))
        player.addItem(movie("heist", rating = "R"))

        player.open("heist")
        val state = player.settle()

        assertEquals(player.strings.detailsBlockedForProfile, state.errorMessage)
        assertNull(state.session)
        assertTrue(player.streamRequests("heist").isEmpty())
    }

    @Test
    fun `a restricted profile plays a title within its rating`() = playerTest {
        player.signIn(profile().copy(maxContentRating = ContentRatingLimit.PG_13))
        player.addItem(movie("family-night", rating = "PG"))

        player.open("family-night")
        val state = player.settle()

        assertNull(state.errorMessage)
        assertEquals("family-night", state.session?.itemId)
    }

    @Test
    fun `a restricted profile is refused a title the server cannot describe`() = playerTest {
        player.signIn(profile().copy(kidsMode = true))

        player.open("unknown-title")
        val state = player.settle()

        assertEquals(player.strings.detailsBlockedForProfile, state.errorMessage)
        assertNull(state.session)
        assertTrue(player.streamRequests("unknown-title").isEmpty())
    }

    @Test
    fun `an unrestricted profile plays an R rated title`() = playerTest {
        player.signIn(profile())
        player.addItem(movie("heist", rating = "R"))

        player.open("heist")
        val state = player.settle()

        assertNull(state.errorMessage)
        assertEquals("heist", state.session?.itemId)
    }

    @Test
    fun `a rating refusal of the next title keeps the server from being asked for its stream`() = playerTest {
        player.signIn(profile().copy(maxContentRating = ContentRatingLimit.PG))
        player.addItem(movie("cartoon", rating = "G"))
        player.addItem(movie("slasher", rating = "R"))
        player.open("cartoon")
        player.settle()

        val state = player.settle { player.viewModel.loadItem("slasher") }

        assertEquals(player.strings.detailsBlockedForProfile, state.errorMessage)
        assertTrue(player.streamRequests("slasher").isEmpty())
    }

    @Test
    fun `used up watch time blocks playback before the server is asked for anything`() = playerTest {
        player.signIn(outOfTime(profile()))
        player.addItem(movie("cartoon"))

        player.open("cartoon")
        val state = player.settle()

        assertTrue(state.watchTimeBlocked)
        assertTrue(state.errorMessage in blockMessages())
        assertNull(state.session)
        assertTrue(player.jellyfin.callsTo("getItemDetails").isEmpty())
        assertTrue(player.streamRequests("cartoon").isEmpty())
    }

    @Test
    fun `watch time left is announced when a title starts`() = playerTest {
        player.signIn(profile().copy(dailyWatchLimitMinutes = 60))
        player.addItem(movie("cartoon"))

        player.open("cartoon")
        // The message clears itself after a few (virtual) seconds, so it is read when it appears.
        val announced = player.viewModel.uiState.first { it.feedbackMessage != null }.feedbackMessage
        val state = player.settle()

        assertEquals(player.strings.watchTimeLeftToday.format("1 h"), announced)
        assertFalse(state.watchTimeBlocked)
        assertEquals("cartoon", state.session?.itemId)
    }

    @Test
    fun `watch time running out while playing blocks the player`() = playerTest {
        player.signIn(profile().copy(dailyWatchLimitMinutes = 1))
        player.addItem(movie("cartoon"))
        player.open("cartoon")
        player.settle()

        player.viewModel.addWatchTime(MS_PER_MINUTE)

        val state = player.viewModel.uiState.value
        assertTrue(state.watchTimeBlocked)
        assertTrue(state.autoplayCancelled)
        assertEquals(player.strings.watchLimitReached, state.errorMessage)
    }

    @Test
    fun `a wrong PIN on the time's up screen grants nothing and playback stays blocked`() = playerTest {
        player.signIn(parent(), outOfTime(profile("kid")))
        player.addItem(movie("cartoon"))
        player.open("cartoon")
        player.settle()

        val result = player.viewModel.grantMoreWatchTime("0000", minutes = 15, positionMs = 0L)

        assertEquals(WatchTimeGrantor.Result.WrongPin, result)
        val state = player.settle()
        assertTrue(state.watchTimeBlocked)
        assertTrue(player.streamRequests("cartoon").isEmpty())
    }

    @Test
    fun `a parent's PIN on the time's up screen starts playback`() = playerTest {
        player.signIn(parent(), outOfTime(profile("kid")))
        player.addItem(movie("cartoon"))
        player.open("cartoon")
        assertTrue(player.settle().watchTimeBlocked)

        val result = player.viewModel.grantMoreWatchTime(PARENT_PIN, minutes = 15, positionMs = 0L)
        val state = player.settle()

        assertEquals(WatchTimeGrantor.Result.Granted, result)
        assertFalse(state.watchTimeBlocked)
        assertNull(state.errorMessage)
        assertEquals("cartoon", state.session?.itemId)
    }

    @Test
    fun `without a profile nothing is requested and the player says so`() = playerTest {
        player.addItem(movie("cartoon"))

        player.open("cartoon")
        val state = player.settle()

        assertEquals(player.strings.playerNoProfile, state.errorMessage)
        assertTrue(player.streamRequests("cartoon").isEmpty())
    }

    @Test
    fun `a blank item id is refused without a load`() = playerTest {
        player.signIn(profile())

        player.open("")

        val state = player.viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(player.strings.playerInvalidItem, state.errorMessage)
    }

    /** Blocked whenever the test runs: the daily limit is used up, and past midnight it is bedtime. */
    private fun outOfTime(profile: UserProfile): UserProfile = profile.copy(
        dailyWatchLimitMinutes = LIMIT_MINUTES,
        bedtimeHour = BEDTIME_HOUR,
        watchTimeDay = WatchTimeRules.dayKey(LocalDateTime.now()),
        watchTimeTodayMs = LIMIT_MINUTES * MS_PER_MINUTE
    )

    private fun blockMessages(): Set<String> = WatchTimeRules.Block.entries
        .map { WatchTimeTracker.message(it, player.strings) }
        .toSet()

    private fun parent(): UserProfile = profile("parent").copy(pinHash = SessionPreferences.hashPin(PARENT_PIN))

    private companion object {
        const val PARENT_PIN = "4821"
        const val LIMIT_MINUTES = 30
        const val BEDTIME_HOUR = 22
    }
}
