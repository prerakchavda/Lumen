package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.SeriesTrackChoice
import com.seerflix.tv.core.model.TICKS_PER_SECOND
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a load asks the server for, and what the player starts with once the server answers. */
class PlayerLoadRequestTest {

    private val reload = PlayerLoadFlags(isSameItem = true, isCinemaIntroClip = false, isInitialItem = true)
    private val firstOpen = PlayerLoadFlags(isSameItem = false, isCinemaIntroClip = false, isInitialItem = true)
    private val nextEpisode = PlayerLoadFlags(isSameItem = false, isCinemaIntroClip = false, isInitialItem = false)
    private val keepAll = PlayerStreamRequest(
        PlayerLoadDefaults.KEEP_SOURCE,
        PlayerLoadDefaults.KEEP_BURN_IN,
        PlayerLoadDefaults.KEEP_AUDIO_INDEX
    )
    private val picks = PlayerInitialPicks(sourceId = "picked", audioIndex = 2, subtitleSelection = 4)
    private val playing = PlayerUiState(
        selectedMediaSourceId = "current",
        burnInSubtitleIndex = 7,
        selectedAudioStreamIndex = 3
    )

    @Test
    fun `a reload keeps the version, burned-in subtitle and audio that are playing`() {
        val request = resolveStreamRequest(keepAll, reload, playing, picks)

        assertEquals(PlayerStreamRequest("current", 7, 3, null), request)
    }

    @Test
    fun `the title the player was opened with uses the picker's choices`() {
        val request = resolveStreamRequest(keepAll, firstOpen, playing, picks)

        assertEquals(PlayerStreamRequest("picked", null, 2, 4), request)
    }

    @Test
    fun `another title starts from its own defaults`() {
        val request = resolveStreamRequest(keepAll, nextEpisode, playing, picks)

        assertEquals(PlayerStreamRequest(null, null, null, null), request)
    }

    @Test
    fun `explicit choices win over what is playing, including an explicit none`() {
        val explicit = PlayerStreamRequest(sourceId = null, burnInSubtitle = null, audioIndex = 5)

        val request = resolveStreamRequest(explicit, reload, playing, picks)

        assertEquals(PlayerStreamRequest(null, null, 5, null), request)
    }

    @Test
    fun `subtitles off in the picker is not sent to the server as a stream index`() {
        val off = picks.copy(subtitleSelection = PlayerTrackSelection.SUBTITLE_OFF)

        assertNull(resolveStreamRequest(keepAll, firstOpen, playing, off).initialSubtitleIndex)
    }

    @Test
    fun `a reload carries the selected subtitle, or off when none was selected`() {
        val withSubtitle = PlayerUiState(selectedSubtitleStreamIndex = 6)

        assertEquals(6, carried(reload, withSubtitle, pickApplied = true))
        assertEquals(PlayerTrackSelection.SUBTITLE_OFF, carried(reload, PlayerUiState(), pickApplied = true))
    }

    @Test
    fun `a reload before the first pick was applied keeps the pending pick`() {
        val pending = PlayerUiState(preselectedSubtitleStreamIndex = 9, selectedSubtitleStreamIndex = null)

        assertEquals(9, carried(reload, pending, pickApplied = false))
    }

    @Test
    fun `a burned-in subtitle is carried by the stream, not by a subtitle choice`() {
        assertNull(carried(reload, PlayerUiState(burnInSubtitleIndex = 7), pickApplied = true))
    }

    @Test
    fun `an explicit subtitle wins, intros get none and other titles use the picker only when opened`() {
        val intro = PlayerLoadFlags(isSameItem = false, isCinemaIntroClip = true, isInitialItem = true)

        assertEquals(3, requestedSubtitleChoice(3, reload, false, null, INITIAL_SUBTITLE))
        assertNull(carried(intro, PlayerUiState()))
        assertEquals(INITIAL_SUBTITLE, carried(firstOpen, PlayerUiState()))
        assertNull(carried(nextEpisode, PlayerUiState()))
    }

    @Test
    fun `the styled overlay stays only on a plain reload that shows it`() {
        val overlay = PlayerUiState(activeAssSubtitleIndex = 2)
        val keep = PlayerLoadDefaults.KEEP_SUBTITLE

        assertTrue(keepsAssOverlay(true, keep, null, overlay))
        assertFalse(keepsAssOverlay(false, keep, null, overlay))
        assertFalse(keepsAssOverlay(true, 5, null, overlay))
        assertFalse(keepsAssOverlay(true, keep, setOf(1), overlay))
        assertFalse(keepsAssOverlay(true, keep, null, overlay.copy(burnInSubtitleIndex = 2)))
        assertFalse(keepsAssOverlay(true, keep, null, PlayerUiState()))
        assertEquals(
            PlayerTrackSelection.SUBTITLE_OFF,
            requestedSubtitleChoice(keep, reload, true, null, INITIAL_SUBTITLE)
        )
    }

    @Test
    fun `remembered series tracks apply to a new episode only`() {
        val choice = SeriesTrackChoice(seriesId = "show", audioLang = "jpn")
        val profile = profile(choice)
        val episode = session(seriesId = "show")

        assertEquals(choice, seriesTrackChoiceFor(episode, profile, nextEpisode, isVersionSwitch = false))
        assertNull(seriesTrackChoiceFor(episode, profile, reload, isVersionSwitch = false))
        assertNull(seriesTrackChoiceFor(episode, profile, nextEpisode, isVersionSwitch = true))
        assertNull(seriesTrackChoiceFor(session(seriesId = "other"), profile, nextEpisode, false))
        assertNull(seriesTrackChoiceFor(session(seriesId = null), profile, nextEpisode, false))
    }

    @Test
    fun `a downloaded subtitle is the track that was not there before, external first`() {
        val session = session(subtitleTracks = listOf(track(1), track(2), track(3, isExternal = true)))

        assertEquals(3, downloadedSubtitleTrack(session, setOf(1))?.index)
        assertEquals(2, downloadedSubtitleTrack(session, setOf(1, 3))?.index)
        assertNull(downloadedSubtitleTrack(session, setOf(1, 2, 3)))
        assertNull(downloadedSubtitleTrack(session, null))
    }

    @Test
    fun `a version switch finds the previous tracks again by language`() {
        val session = session(
            audioTracks = listOf(track(10, "eng"), track(11, "jpn")),
            subtitleTracks = listOf(track(20, "eng"))
        )
        val match = VersionTrackMatch(audio = track(1, "jpn"), subtitle = track(2, "fra"), burnIn = false)

        val mapped = match.mappedOnto(session)

        assertEquals(11, mapped.audio?.index)
        assertNull(mapped.subtitle)
        assertEquals(MappedVersionTracks(null, null), null.mappedOnto(session))
    }

    @Test
    fun `an adopted session shows its tracks and keeps the drawer of the same series`() {
        val before = PlayerUiState(isLoading = true, selectedSpeed = 1.5f, drawerEpisodesLoading = true)
        val selection = AdoptedSelection(QualityPreset.HD_1080P, audioIndex = null, subtitleChoice = 4, null, null)

        val state = before.withAdoptedSession(session(activeAudio = 8), selection, false, FRAME_RATE, 6)

        assertFalse(state.isLoading)
        assertEquals("source", state.selectedMediaSourceId)
        assertEquals(8, state.selectedAudioStreamIndex)
        assertNull(state.requestedAudioStreamIndex)
        assertEquals(4, state.selectedSubtitleStreamIndex)
        assertEquals(1.5f, state.selectedSpeed)
        assertEquals(FRAME_RATE, state.videoFrameRateHint)
        assertEquals(6, state.sinkMaxPcmChannels)
        assertTrue(state.drawerEpisodesLoading)
    }

    @Test
    fun `subtitles off is preselected but not shown as a selected stream, and a new series drops the drawer`() {
        val before = PlayerUiState(drawerEpisodesLoading = true)
        val off = PlayerTrackSelection.SUBTITLE_OFF
        val selection = AdoptedSelection(QualityPreset.AUTO, audioIndex = 2, subtitleChoice = off, null, speed = 2f)

        val state = before.withAdoptedSession(session(activeAudio = 8), selection, true, null, 8)

        assertNull(state.selectedSubtitleStreamIndex)
        assertEquals(off, state.preselectedSubtitleStreamIndex)
        assertEquals(2, state.selectedAudioStreamIndex)
        assertEquals(2, state.requestedAudioStreamIndex)
        assertEquals(2f, state.selectedSpeed)
        assertFalse(state.drawerEpisodesLoading)
    }

    private fun carried(flags: PlayerLoadFlags, state: PlayerUiState, pickApplied: Boolean = true) =
        requestedSubtitleChoice(
            PlayerLoadDefaults.KEEP_SUBTITLE,
            flags,
            false,
            carriedSubtitleChoice(state, pickApplied),
            INITIAL_SUBTITLE
        )

    private fun profile(choice: SeriesTrackChoice) = UserProfile(
        id = "p",
        name = "p",
        jellyfinUserId = "u",
        jellyfinToken = "t",
        seriesTrackChoices = listOf(choice)
    )

    private fun track(index: Int, language: String = "eng", isExternal: Boolean = false) =
        TrackOption(index, "Track $index", language, null, isExternal = isExternal)

    private fun session(
        seriesId: String? = null,
        audioTracks: List<TrackOption> = emptyList(),
        subtitleTracks: List<TrackOption> = emptyList(),
        activeAudio: Int? = null
    ) = PlaybackSessionData(
        itemId = "item",
        title = "Title",
        subtitle = null,
        streamUrl = "http://server/stream",
        isHls = false,
        mediaSourceId = "source",
        playSessionId = "play",
        resumeTicks = 0L,
        runtimeTicks = 3_600 * TICKS_PER_SECOND,
        seriesId = seriesId,
        audioTracks = audioTracks,
        subtitleTracks = subtitleTracks,
        activeAudioStreamIndex = activeAudio
    )

    private companion object {
        const val INITIAL_SUBTITLE = 12
        const val FRAME_RATE = 23.976f
    }
}
