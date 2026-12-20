package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.ENGLISH_SUBTITLE
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.GERMAN_AUDIO
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.TICKS_PER_SECOND
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.movie
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.profile
import com.seerflix.tv.feature.player.PlayerViewModelHarness.Companion.source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [PlayerViewModel.loadItem] end to end: which stream the server is asked for, where playback
 * starts, what a failed or overtaken load leaves behind.
 */
internal class PlayerViewModelLoadTest : PlayerViewModelTestBase() {

    @Test
    fun `a newer load overtakes one still waiting and the server is told to close the unused stream`() =
        playerTest {
            // Intros are looked up after the stream was prepared: the first load waits there.
            player.signIn(profile().copy(cinemaIntrosEnabled = true))
            player.addItem(movie("first", sources = listOf(source("first-file", liveStreamId = "live-first"))))
            player.addItem(movie("second", sources = listOf(source("second-file", liveStreamId = "live-second"))))
            val firstIntroLookup = player.holdIntroLookup("first")
            player.open("first")
            player.jellyfin.awaitCall("getIntros") { it[1] == "first" }

            val state = player.settle { player.viewModel.loadItem("second") }
            val closed = player.awaitLiveStreamClosed("live-first")
            // The overtaken lookup answering late changes nothing.
            firstIntroLookup.complete(Unit)
            player.close()

            assertEquals("first", closed.itemId)
            val playing = player.viewModel.uiState.value.session
            assertEquals("second", playing?.itemId)
            assertEquals(state.session?.playSessionId, playing?.playSessionId)
            // The stream that plays stays open: only its own stop report may close it.
            assertEquals("live-second", player.playbackManager.liveStreamIdOf(playing!!.playSessionId))
            assertEquals(1, player.jellyfin.callsTo("reportPlaybackStopped").size)
        }

    @Test
    fun `the picks made before opening go to the server with the first stream request`() = playerTest {
        player.signIn(profile())
        player.addItem(twoVersionMovie("feature"))

        player.open(
            "feature",
            "mediaSourceId" to "feature-extended",
            "audioIndex" to GERMAN_AUDIO.toString(),
            "subtitleIndex" to ENGLISH_SUBTITLE.toString()
        )
        val state = player.settle()

        val request = player.streamRequests("feature").last()
        assertEquals("feature-extended", request.mediaSourceId)
        assertEquals(GERMAN_AUDIO, request.audioStreamIndex)
        assertEquals(ENGLISH_SUBTITLE, request.subtitleStreamIndex)
        assertEquals("feature-extended", state.session?.mediaSourceId)
        assertEquals(GERMAN_AUDIO, state.selectedAudioStreamIndex)
        assertEquals(ENGLISH_SUBTITLE, state.preselectedSubtitleStreamIndex)
    }

    @Test
    fun `reloading the playing title asks for the same version, audio and burned-in subtitle`() = playerTest {
        player.signIn(profile())
        player.addItem(twoVersionMovie("feature"))
        player.open("feature", "mediaSourceId" to "feature-extended", "audioIndex" to GERMAN_AUDIO.toString())
        player.settle()
        player.viewModel.adjustSubtitleOffset(SUBTITLE_DELAY_MS)
        val delay = player.viewModel.uiState.value.subtitleOffsetMs
        player.settle { player.viewModel.selectBurnInSubtitleTrack(ENGLISH_SUBTITLE, POSITION_MS) }

        val state = player.settle { player.viewModel.selectQuality(QualityPreset.HD_720P, POSITION_MS) }

        val request = player.streamRequests("feature").last()
        assertEquals("feature-extended", request.mediaSourceId)
        assertEquals(GERMAN_AUDIO, request.audioStreamIndex)
        assertEquals(ENGLISH_SUBTITLE, request.subtitleStreamIndex)
        assertEquals(false, request.enableDirectPlay)
        assertEquals(QualityPreset.HD_720P, state.selectedQuality)
        assertEquals(ENGLISH_SUBTITLE, state.burnInSubtitleIndex)
        assertNotEquals(0L, delay)
        assertEquals(delay, state.subtitleOffsetMs)
        assertEquals(POSITION_MS * TICKS_PER_MS, state.session?.resumeTicks)
    }

    @Test
    fun `another title starts from its own defaults, without the previous title's picks or delay`() = playerTest {
        player.signIn(profile())
        player.addItem(twoVersionMovie("feature"))
        player.addItem(twoVersionMovie("sequel"))
        player.open("feature", "mediaSourceId" to "feature-extended", "audioIndex" to GERMAN_AUDIO.toString())
        player.settle()
        player.viewModel.adjustSubtitleOffset(SUBTITLE_DELAY_MS)
        player.settle { player.viewModel.selectBurnInSubtitleTrack(ENGLISH_SUBTITLE, POSITION_MS) }

        val state = player.settle { player.viewModel.loadItem("sequel") }

        val request = player.streamRequests("sequel").last()
        assertNull(request.mediaSourceId)
        assertNull(request.audioStreamIndex)
        assertNull(request.subtitleStreamIndex)
        assertNull(request.enableDirectPlay)
        assertEquals("sequel-theatrical", state.session?.mediaSourceId)
        assertNull(state.burnInSubtitleIndex)
        assertNull(state.requestedAudioStreamIndex)
        assertEquals(0L, state.subtitleOffsetMs)
    }

    @Test
    fun `a start position handed to the player wins over the server's resume point`() = playerTest {
        player.signIn(profile().copy(resumeRewindSeconds = REWIND_SECONDS))
        player.addItem(movie("feature", resumeSeconds = SAVED_SECONDS))

        player.open("feature", "startMs" to "90000")
        val state = player.settle()

        assertEquals(90 * TICKS_PER_SECOND, state.session?.resumeTicks)
    }

    @Test
    fun `starting over ignores the server's resume point`() = playerTest {
        player.signIn(profile().copy(resumeRewindSeconds = REWIND_SECONDS))
        player.addItem(movie("feature", resumeSeconds = SAVED_SECONDS))

        player.open("feature", "fromStart" to "true")
        val state = player.settle()

        assertEquals(0L, state.session?.resumeTicks)
    }

    @Test
    fun `a newly opened title resumes the profile's rewind before where it was left`() = playerTest {
        player.signIn(profile().copy(resumeRewindSeconds = REWIND_SECONDS))
        player.addItem(movie("feature", resumeSeconds = SAVED_SECONDS))

        player.open("feature")
        val state = player.settle()

        assertEquals((SAVED_SECONDS - REWIND_SECONDS) * TICKS_PER_SECOND, state.session?.resumeTicks)
    }

    @Test
    fun `a title left within the rewind time resumes where it was left, not before its start`() = playerTest {
        player.signIn(profile().copy(resumeRewindSeconds = REWIND_SECONDS))
        player.addItem(movie("feature", resumeSeconds = REWIND_SECONDS - 2L))

        player.open("feature")
        val state = player.settle()

        assertEquals((REWIND_SECONDS - 2L) * TICKS_PER_SECOND, state.session?.resumeTicks)
    }

    @Test
    fun `reloading the playing title does not rewind again`() = playerTest {
        player.signIn(profile().copy(resumeRewindSeconds = REWIND_SECONDS))
        player.addItem(movie("feature", resumeSeconds = SAVED_SECONDS))
        player.open("feature")
        val opened = player.settle()

        val reloaded = player.settle { player.viewModel.loadItem("feature") }

        assertNotEquals(opened.session?.playSessionId, reloaded.session?.playSessionId)
        assertEquals(SAVED_SECONDS * TICKS_PER_SECOND, reloaded.session?.resumeTicks)
    }

    @Test
    fun `a different title that cannot be prepared leaves an error and no session`() = playerTest {
        player.signIn(profile())
        player.addItem(movie("feature"))
        player.addItem(movie("sequel"))
        player.breakItem("sequel")
        player.open("feature")
        player.settle()

        val state = player.settle { player.viewModel.loadItem("sequel") }

        assertNotNull(state.errorMessage)
        assertNull(state.session)
    }

    @Test
    fun `retry after a failed title asks for that title, not the one played before it`() = playerTest {
        player.signIn(profile())
        player.addItem(movie("feature"))
        player.addItem(movie("sequel"))
        player.breakItem("sequel")
        player.open("feature")
        player.settle()
        player.settle { player.viewModel.loadItem("sequel") }
        player.repair("sequel")

        val state = player.settle { player.viewModel.retryPlayback() }

        assertNull(state.errorMessage)
        assertEquals("sequel", state.session?.itemId)
    }

    @Test
    fun `a failed reload of the playing title keeps its session and shows the error`() = playerTest {
        player.signIn(profile())
        player.addItem(movie("feature"))
        player.open("feature")
        val playing = player.settle()
        player.breakItem("feature")

        val state = player.settle { player.viewModel.loadItem("feature") }

        assertNotNull(state.errorMessage)
        assertEquals(playing.session, state.session)
    }

    private fun twoVersionMovie(id: String) =
        movie(id, sources = listOf(source("$id-theatrical"), source("$id-extended")))

    private companion object {
        const val TICKS_PER_MS = 10_000L
        const val POSITION_MS = 60_000L
        const val SUBTITLE_DELAY_MS = 250L
        const val SAVED_SECONDS = 600L
        const val REWIND_SECONDS = 10
    }
}
