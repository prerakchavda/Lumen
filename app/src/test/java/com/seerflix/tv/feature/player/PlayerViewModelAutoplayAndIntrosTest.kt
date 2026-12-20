package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.ContentRatingLimit
import com.seerflix.tv.core.model.SeriesTrackChoice
import com.seerflix.tv.core.player.QueueEntry
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.GERMAN_AUDIO
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.converted
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.episode
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.movie
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.profile
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The "Still watching?" count across loads, and cinema intros played ahead of a movie. */
internal class PlayerViewModelAutoplayAndIntrosTest : PlayerViewModelTestBase() {

    @Test
    fun `the autoplay that reaches the binge limit asks whether anyone is still watching`() = playerTest {
        player.signIn(profile().copy(bingeLimitEpisodes = 3))
        queueMovies("m1", "m2", "m3", "m4")
        player.open("m1")
        player.settle()
        assertEquals("m2", autoplayNext().session?.itemId)
        assertEquals("m3", autoplayNext().session?.itemId)

        val state = autoplayNext()

        assertTrue(state.showStillWatchingPrompt)
        assertEquals("m4", state.pendingStillWatchingNextId)
        // Nothing moved while the question is up.
        assertEquals("m3", state.session?.itemId)
        assertTrue(player.streamRequests("m4").isEmpty())
    }

    @Test
    fun `a title started by hand resets the still-watching count`() = playerTest {
        player.signIn(profile().copy(bingeLimitEpisodes = 2))
        queueMovies("m1", "m2", "m3", "m4")
        player.open("m1")
        player.settle()
        assertEquals("m2", autoplayNext().session?.itemId)
        val byHand = player.settle { player.viewModel.playNextInQueueOrEpisode(0L, fromAutoplay = false) }
        assertEquals("m3", byHand.session?.itemId)

        val state = autoplayNext()

        assertFalse(state.showStillWatchingPrompt)
        assertEquals("m4", state.session?.itemId)
    }

    @Test
    fun `asking again for the series' remembered audio does not reset the still-watching count`() = playerTest {
        player.signIn(
            profile().copy(
                bingeLimitEpisodes = 2,
                seriesTrackChoices = listOf(SeriesTrackChoice(seriesId = "show", audioLang = "ger"))
            )
        )
        // Converted streams have one audio track mixed in, so German has to be asked for.
        listOf("e1", "e2", "e3").forEach { id ->
            player.addItem(episode(id, seriesId = "show", source = source("$id-file").converted(id)))
        }
        player.queue.setQueue(listOf(QueueEntry("e1"), QueueEntry("e2"), QueueEntry("e3")))
        player.open("e1")
        player.settle()

        val second = autoplayNext()
        val third = autoplayNext()

        assertEquals("e2", second.session?.itemId)
        assertEquals(GERMAN_AUDIO, second.session?.activeAudioStreamIndex)
        assertEquals(listOf(null, GERMAN_AUDIO), player.streamRequests("e2").map { it.audioStreamIndex })
        assertTrue(third.showStillWatchingPrompt)
        assertEquals("e2", third.session?.itemId)
    }

    @Test
    fun `cinema intros play in order before the movie, which then starts from the beginning`() = playerTest {
        player.signIn(profile().copy(cinemaIntrosEnabled = true))
        player.addItem(movie("feature"))
        player.setIntros("feature", listOf("intro-1", "intro-2"))

        player.open("feature")
        val first = player.settle()
        val second = player.settle { player.viewModel.advanceCinemaIntro() }
        val main = player.settle { player.viewModel.advanceCinemaIntro() }

        assertEquals("intro-1", first.session?.itemId)
        assertTrue(first.session!!.isCinemaIntro)
        assertEquals(1 to 2, first.cinemaIntroIndex to first.cinemaIntroTotal)
        assertEquals("intro-2", second.session?.itemId)
        assertEquals(2 to 2, second.cinemaIntroIndex to second.cinemaIntroTotal)
        assertEquals("feature", main.session?.itemId)
        assertFalse(main.session!!.isCinemaIntro)
        assertEquals(0L, main.session.resumeTicks)
        assertEquals(0, main.cinemaIntroTotal)
        // The movie after its intros is not asked for intros again.
        assertEquals(1, player.jellyfin.callsTo("getIntros").size)
    }

    @Test
    fun `the stream prepared for the movie is closed on the server while its intros play`() = playerTest {
        player.signIn(profile().copy(cinemaIntrosEnabled = true))
        player.addItem(movie("feature", sources = listOf(source("feature-file", liveStreamId = "live-feature"))))
        player.setIntros("feature", listOf("intro-1"))

        player.open("feature")
        val state = player.settle()
        val closed = player.awaitLiveStreamClosed("live-feature")

        assertEquals("intro-1", state.session?.itemId)
        assertEquals("feature", closed.itemId)
    }

    @Test
    fun `an intro that cannot be prepared is skipped without an error`() = playerTest {
        player.signIn(profile().copy(cinemaIntrosEnabled = true))
        player.addItem(movie("feature"))
        player.setIntros("feature", listOf("intro-1", "intro-2"))
        player.breakItem("intro-1")

        player.open("feature")
        val state = player.settle()

        assertNull(state.errorMessage)
        assertEquals("intro-2", state.session?.itemId)
        assertEquals(2 to 2, state.cinemaIntroIndex to state.cinemaIntroTotal)
    }

    @Test
    fun `when no intro can be prepared the movie plays`() = playerTest {
        player.signIn(profile().copy(cinemaIntrosEnabled = true))
        player.addItem(movie("feature"))
        player.setIntros("feature", listOf("intro-1", "intro-2"))
        player.breakItem("intro-1")
        player.breakItem("intro-2")

        player.open("feature")
        val state = player.settle()

        assertNull(state.errorMessage)
        assertEquals("feature", state.session?.itemId)
        assertFalse(state.session!!.isCinemaIntro)
        assertEquals(0, state.cinemaIntroTotal)
    }

    @Test
    fun `skipping the intros goes straight to the movie`() = playerTest {
        player.signIn(profile().copy(cinemaIntrosEnabled = true))
        player.addItem(movie("feature"))
        player.setIntros("feature", listOf("intro-1", "intro-2"))
        player.open("feature")
        player.settle()

        val state = player.settle { player.viewModel.skipCinemaIntros() }

        assertEquals("feature", state.session?.itemId)
        assertTrue(player.streamRequests("intro-2").isEmpty())
    }

    @Test
    fun `a movie that resumes is not preceded by intros`() = playerTest {
        player.signIn(profile().copy(cinemaIntrosEnabled = true, resumeRewindSeconds = 0))
        player.addItem(movie("feature", resumeSeconds = 600L))
        player.setIntros("feature", listOf("intro-1"))

        player.open("feature")
        val state = player.settle()

        assertEquals("feature", state.session?.itemId)
        assertTrue(player.jellyfin.callsTo("getIntros").isEmpty())
    }

    @Test
    fun `intros above a restricted profile's rating are left out`() = playerTest {
        player.signIn(profile().copy(cinemaIntrosEnabled = true, maxContentRating = ContentRatingLimit.PG_13))
        player.addItem(movie("feature", rating = "PG"))
        player.setIntros("feature", listOf("trailer-r", "trailer-pg"))
        player.addItem(movie("trailer-r", rating = "R"))
        player.addItem(movie("trailer-pg", rating = "PG"))

        player.open("feature")
        val state = player.settle()

        assertEquals("trailer-pg", state.session?.itemId)
        assertEquals(1 to 1, state.cinemaIntroIndex to state.cinemaIntroTotal)
        assertTrue(player.streamRequests("trailer-r").isEmpty())
    }

    private fun queueMovies(vararg ids: String) {
        ids.forEach { player.addItem(movie(it)) }
        player.queue.setQueue(ids.map { QueueEntry(it) })
    }

    /** What the player does when a title ends and the next one starts on its own. */
    private suspend fun autoplayNext(): PlayerUiState =
        player.settle { player.viewModel.playNextInQueueOrEpisode(0L, fromAutoplay = true) }
}
