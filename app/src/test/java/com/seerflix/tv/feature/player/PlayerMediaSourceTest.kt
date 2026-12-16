package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.MediaSourceOption
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.core.model.TrackOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerMediaSourceTest {
    private val embedded = ExternalSubtitleFile(0, "Embedded", "eng", "srt", "file:///embedded.srt")
    private val external = ExternalSubtitleFile(1, "External", "eng", "srt", "file:///external.srt")
    private val styled = ExternalSubtitleFile(2, "Styled", "eng", "ass", "file:///styled.ass")
    private val session = PlaybackSessionData(
        itemId = "movie",
        title = "Movie",
        subtitle = null,
        streamUrl = "file:///movie.mkv",
        isHls = false,
        mediaSourceId = "version",
        playSessionId = "play",
        resumeTicks = 0L,
        runtimeTicks = 0L,
        mediaSources = listOf(MediaSourceOption("version", "Movie", "mkv")),
        subtitleTracks = listOf(
            TrackOption(0, "Embedded", "eng", "srt"),
            TrackOption(1, "External", "eng", "srt", isExternal = true)
        ),
        externalSubtitleFiles = listOf(embedded, external, styled)
    )

    @Test fun directPlayNeverDuplicatesInBandSubtitles() {
        assertEquals(listOf(external), session.sideLoadedSubtitles(AssSubtitleMode.STYLED))
        assertEquals(listOf(external, styled), session.sideLoadedSubtitles(AssSubtitleMode.PLAIN))
    }

    @Test fun hlsCanLoadExtractedSubtitles() {
        val hls = session.copy(isHls = true)
        assertEquals(listOf(embedded, external), hls.sideLoadedSubtitles(AssSubtitleMode.BURN_IN))
    }

    @Test fun explicitSelectionOverridesProfileButBurnInStillWins() {
        val off = PlayerUiState(subtitleSelectionMode = SubtitleSelectionMode.NONE)
        assertTrue(off.disableTextTracks())
        val selected = off.copy(preselectedSubtitleStreamIndex = 1)
        assertFalse(selected.disableTextTracks())
        assertTrue(selected.copy(burnInSubtitleIndex = 1).disableTextTracks())
    }
}
