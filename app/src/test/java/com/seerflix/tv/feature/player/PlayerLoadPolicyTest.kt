package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.SeriesTrackChoice
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.model.TICKS_PER_SECOND
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLoadPolicyTest {

    @Test
    fun `a resumed title starts a few seconds before its saved position`() {
        val saved = session(resumeTicks = 600 * TICKS_PER_SECOND)

        val started = start(saved)

        assertEquals(595 * TICKS_PER_SECOND, started.resumeTicks)
    }

    @Test
    fun `rewind never moves a resume point back to the start`() {
        val saved = session(resumeTicks = 3 * TICKS_PER_SECOND)

        val started = start(saved)

        assertEquals(saved.resumeTicks, started.resumeTicks)
    }

    @Test
    fun `reloads, live TV and explicit positions are not rewound`() {
        val saved = session(resumeTicks = 600 * TICKS_PER_SECOND)

        val reload = start(saved, isSameItem = true)
        val live = start(saved.copy(isLiveTv = true))
        val explicit = start(saved, resumeOverrideMs = 42_000L)

        assertEquals(saved.resumeTicks, reload.resumeTicks)
        assertEquals(saved.resumeTicks, live.resumeTicks)
        assertEquals(42_000L * TICKS_PER_MS, explicit.resumeTicks)
    }

    @Test
    fun `a cinema intro always plays from the top and is marked as one`() {
        val intro = start(
            session(resumeTicks = 600 * TICKS_PER_SECOND),
            resumeOverrideMs = 90_000L,
            isCinemaIntroClip = true
        )

        assertTrue(intro.isCinemaIntro)
        assertEquals(0L, intro.resumeTicks)
    }

    @Test
    fun `remembered series audio prefers the active then the default track of that language`() {
        val tracks = listOf(
            track(1, "eng", isDefault = true),
            track(2, "jpn"),
            track(3, "jpn", isDefault = true)
        )

        assertEquals(3, seriesAudioTrackIndex(session(audioTracks = tracks, activeAudio = 1), "jpn"))
        assertEquals(2, seriesAudioTrackIndex(session(audioTracks = tracks, activeAudio = 2), "jpn"))
        assertNull(seriesAudioTrackIndex(session(audioTracks = tracks, activeAudio = 1), "fra"))
    }

    @Test
    fun `remembered series subtitles prefer full tracks and skip image subtitles on converted streams`() {
        val tracks = listOf(
            track(4, "eng", isForced = true),
            track(5, "eng"),
            track(6, "spa", codec = "pgssub")
        )

        assertEquals(5, seriesSubtitleSelection(session(subtitleTracks = tracks), "eng"))
        assertEquals(6, seriesSubtitleSelection(session(subtitleTracks = tracks), "spa"))
        assertNull(seriesSubtitleSelection(session(subtitleTracks = tracks).copy(isHls = true), "spa"))
        assertEquals(
            PlayerTrackSelection.SUBTITLE_OFF,
            seriesSubtitleSelection(session(subtitleTracks = tracks), SeriesTrackChoice.SUBTITLES_OFF)
        )
    }

    @Test
    fun `series picks are remembered for episodes only`() {
        val episode = session(seriesId = "show")

        assertEquals(
            SeriesTrackChoice("show", audioLang = "jpn", subtitleLang = SeriesTrackChoice.SUBTITLES_OFF),
            seriesTrackPick(episode, "jpn", SeriesTrackChoice.SUBTITLES_OFF, null)
        )
        assertEquals(1.25f, seriesTrackPick(episode, null, null, 1.25f)?.speed)
        assertNull(seriesTrackPick(episode, null, null, null))
        assertNull(seriesTrackPick(session(seriesId = null), "jpn", null, null))
        assertNull(seriesTrackPick(episode.copy(isLiveTv = true), "jpn", null, null))
        assertNull(seriesTrackPick(episode.copy(isCinemaIntro = true), "jpn", null, null))
        assertNull(seriesTrackPick(null, "jpn", null, null))
    }

    @Test
    fun `a version switch carries the picked tracks, not their indexes`() {
        val audio = listOf(track(1, "eng", isDefault = true), track(2, "jpn"))
        val subtitles = listOf(track(5, "eng"))
        val playing = session(audioTracks = audio, subtitleTracks = subtitles, activeAudio = 1)

        val picked = switchVersionTracks(
            PlayerUiState(selectedAudioStreamIndex = 2, selectedSubtitleStreamIndex = 5),
            playing,
            subtitlePickApplied = true
        )
        assertEquals(audio[1], picked.match.audio)
        assertEquals(subtitles[0], picked.match.subtitle)
        assertFalse(picked.match.burnIn)
        assertFalse(picked.subtitlesOff)

        // Nothing picked: the new version plays its own default audio, and "off" stays off.
        val defaults = switchVersionTracks(
            PlayerUiState(selectedAudioStreamIndex = 1),
            playing,
            subtitlePickApplied = true
        )
        assertNull(defaults.match.audio)
        assertNull(defaults.match.subtitle)
        assertTrue(defaults.subtitlesOff)

        val burnedIn = switchVersionTracks(PlayerUiState(burnInSubtitleIndex = 5), playing, subtitlePickApplied = false)
        assertEquals(subtitles[0], burnedIn.match.subtitle)
        assertTrue(burnedIn.match.burnIn)
        assertFalse(burnedIn.subtitlesOff)
    }

    @Test
    fun `the starting subtitle follows the explicit choice before the profile rules`() {
        val subtitles = listOf(track(5, "eng"), track(6, "spa"))
        val playing = session(subtitleTracks = subtitles)
        val profile = profile(SubtitleSelectionMode.NONE)

        assertEquals(subtitles[1], startingSubtitleTrack(playing, profile, PlayerUiState(), 6, null))
        assertNull(startingSubtitleTrack(playing, profile, PlayerUiState(), PlayerTrackSelection.SUBTITLE_OFF, null))
        assertNull(startingSubtitleTrack(playing, profile, PlayerUiState(), null, null))
        assertNull(
            startingSubtitleTrack(
                playing,
                profile(SubtitleSelectionMode.ALWAYS),
                PlayerUiState(preferredSubtitleLang = "off"),
                null,
                null
            )
        )
    }

    @Test
    fun `a new title starts clean and a reload keeps its sync offsets and overlay`() {
        val playing = PlayerUiState(
            subtitleOffsetMs = 250L,
            audioOffsetMs = -100L,
            feedbackMessage = "Switched to 1080p",
            activeAssSubtitleIndex = 4,
            cinemaIntroIndex = 1,
            cinemaIntroTotal = 2,
            errorMessage = "Stream error",
            showStillWatchingPrompt = true
        )

        val reload = playing.startingLoad(isSameItem = true, keepAssOverlay = true, isCinemaIntroClip = true)
        assertTrue(reload.isLoading)
        assertNull(reload.errorMessage)
        assertFalse(reload.showStillWatchingPrompt)
        assertEquals(250L, reload.subtitleOffsetMs)
        assertEquals(-100L, reload.audioOffsetMs)
        assertEquals("Switched to 1080p", reload.feedbackMessage)
        assertEquals(4, reload.activeAssSubtitleIndex)
        assertEquals(2, reload.cinemaIntroTotal)

        val next = playing.startingLoad(isSameItem = false, keepAssOverlay = false, isCinemaIntroClip = false)
        assertEquals(0L, next.subtitleOffsetMs)
        assertEquals(0L, next.audioOffsetMs)
        assertNull(next.feedbackMessage)
        assertNull(next.activeAssSubtitleIndex)
        assertEquals(0, next.cinemaIntroIndex)
        assertEquals(0, next.cinemaIntroTotal)
    }

    @Test
    fun `a failed 4K Direct Play retries at 4K and anything else at 1080p`() {
        assertEquals(QualityPreset.UHD_4K, errorFallbackQuality(session().copy(resolutionLabel = "4K HDR")))
        assertEquals(QualityPreset.HD_1080P, errorFallbackQuality(session().copy(resolutionLabel = "1080p")))
        assertEquals(QualityPreset.HD_1080P, errorFallbackQuality(session()))
    }

    @Test
    fun `ASS and SSA are the styled subtitle codecs`() {
        assertTrue(isAssCodec("ASS"))
        assertTrue(isAssCodec("ssa"))
        assertFalse(isAssCodec("srt"))
        assertFalse(isAssCodec(null))
    }

    private fun start(
        prepared: PlaybackSessionData,
        resumeOverrideMs: Long? = null,
        isSameItem: Boolean = false,
        isCinemaIntroClip: Boolean = false
    ) = sessionWithStartPosition(prepared, resumeOverrideMs, isSameItem, REWIND_SECONDS, isCinemaIntroClip)

    private fun profile(mode: SubtitleSelectionMode) = UserProfile(
        id = "p",
        name = "p",
        jellyfinUserId = "u",
        jellyfinToken = "t",
        subtitleSelectionMode = mode
    )

    private fun track(
        index: Int,
        language: String,
        isDefault: Boolean = false,
        isForced: Boolean = false,
        codec: String? = null
    ) = TrackOption(index, "Track $index", language, codec, isDefault = isDefault, isForced = isForced)

    private fun session(
        resumeTicks: Long = 0L,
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
        resumeTicks = resumeTicks,
        runtimeTicks = 3_600 * TICKS_PER_SECOND,
        seriesId = seriesId,
        audioTracks = audioTracks,
        subtitleTracks = subtitleTracks,
        activeAudioStreamIndex = activeAudio
    )

    private companion object {
        const val REWIND_SECONDS = 5
    }
}
