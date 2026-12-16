package com.seerflix.tv.core.player

import com.seerflix.tv.core.network.JellyfinMediaSourceDto
import com.seerflix.tv.core.network.JellyfinMediaStreamDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaSourceLabelsTest {
    @Test fun croppedMovieAndSurroundTracksKeepTheirLabels() {
        val source = JellyfinMediaSourceDto(
            id = "version",
            container = "mkv",
            mediaStreams = listOf(
                JellyfinMediaStreamDto(0, "Video", "hevc", width = 3840, height = 1608),
                JellyfinMediaStreamDto(1, "Audio", "eac3", channels = 6)
            )
        )
        val option = source.asMediaSourceOption()
        assertEquals("4K", option.resolutionLabel)
        assertEquals("EAC3 5.1", option.audioSummary)
        assertEquals("MKV", option.name)
    }

    @Test fun unknownTracksHaveNoInventedLabels() {
        val option = JellyfinMediaSourceDto(id = "unlabeled").asMediaSourceOption()
        assertEquals("unlabeled", option.name)
        assertNull(option.resolutionLabel)
        assertNull(option.audioSummary)
    }
}
