package com.seerflix.tv.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SeriesTrackChoiceTest {

    @Test
    fun `first pick is stored`() {
        val result = UserProfile.withSeriesTrackChoice(emptyList(), "s1", "jpn", null)
        assertEquals(listOf(SeriesTrackChoice("s1", audioLang = "jpn")), result)
    }

    @Test
    fun `a later subtitle pick keeps the stored audio`() {
        val start = listOf(SeriesTrackChoice("s1", audioLang = "jpn"))
        val result = UserProfile.withSeriesTrackChoice(start, "s1", null, "eng")
        assertEquals(SeriesTrackChoice("s1", audioLang = "jpn", subtitleLang = "eng"), result.single())
    }

    @Test
    fun `subtitles off is remembered`() {
        val start = listOf(SeriesTrackChoice("s1", subtitleLang = "eng"))
        val result = UserProfile.withSeriesTrackChoice(start, "s1", null, SeriesTrackChoice.SUBTITLES_OFF)
        assertEquals(SeriesTrackChoice.SUBTITLES_OFF, result.single().subtitleLang)
        assertNull(result.single().audioLang)
    }

    @Test
    fun `most recent series moves to the front`() {
        val start = listOf(SeriesTrackChoice("a", audioLang = "eng"), SeriesTrackChoice("b", audioLang = "fre"))
        val result = UserProfile.withSeriesTrackChoice(start, "b", "ger", null)
        assertEquals(listOf("b", "a"), result.map { it.seriesId })
        assertEquals("ger", result.first().audioLang)
    }

    @Test
    fun `list is trimmed to the limit`() {
        val start = (1..UserProfile.MAX_SERIES_TRACK_CHOICES).map { SeriesTrackChoice("s$it", audioLang = "eng") }
        val result = UserProfile.withSeriesTrackChoice(start, "new", "jpn", null)
        assertEquals(UserProfile.MAX_SERIES_TRACK_CHOICES, result.size)
        assertEquals("new", result.first().seriesId)
        assertEquals("s${UserProfile.MAX_SERIES_TRACK_CHOICES - 1}", result.last().seriesId)
    }

    @Test
    fun `nothing to store leaves the list alone`() {
        val start = listOf(SeriesTrackChoice("a", audioLang = "eng"))
        assertSame(start, UserProfile.withSeriesTrackChoice(start, "a", null, null))
        assertSame(start, UserProfile.withSeriesTrackChoice(start, "", "jpn", null))
    }

    @Test
    fun `speed is kept alongside languages`() {
        val start = listOf(SeriesTrackChoice("s1", audioLang = "jpn"))
        val result = UserProfile.withSeriesTrackChoice(start, "s1", null, null, speed = 1.25f)
        assertEquals(SeriesTrackChoice("s1", audioLang = "jpn", speed = 1.25f), result.single())
        val again = UserProfile.withSeriesTrackChoice(result, "s1", null, "eng")
        assertEquals(1.25f, again.single().speed)
    }
}
