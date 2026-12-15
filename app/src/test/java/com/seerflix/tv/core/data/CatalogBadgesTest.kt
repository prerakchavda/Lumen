package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class CatalogBadgesTest {
    private val show = UnifiedMediaItem(id = "show", tmdbId = 1, mediaType = MediaType.SERIES, title = "Show")
    private val playable = show.copy(jellyfinId = "library")
    private val badges = CatalogBadges(emptyList(), listOf(show), listOf(playable), listOf(playable))

    @Test
    fun newEpisodeWinsOverNewSeasonAndMatchesEitherProvider() {
        val byLibrary = playable.copy(tmdbId = null)
        val row = CatalogRow("new", "New", RowStyle.POSTER, listOf(show, byLibrary))
        val items = badges.decorate(listOf(row)).single().items
        assertEquals(show.copy(isTop10 = true, netflixBadgeLabel = "New Episode"), items.first())
        assertEquals(byLibrary.copy(netflixBadgeLabel = "New Episode"), items.last())
    }

    @Test
    fun sharedTmdbIdDoesNotRankOrLabelAMovieAsAShow() {
        val movie = show.copy(mediaType = MediaType.MOVIE)
        val row = CatalogRow("movies", "Movies", RowStyle.POSTER, listOf(movie))
        assertSame(movie, badges.decorate(listOf(row)).single().items.single())
    }

    @Test
    fun upcomingAndContinueWatchingKeepTheirLabels() {
        val upcoming = show.copy(upcomingBadgeLabel = "Tomorrow")
        val row = CatalogRow("new", "New", RowStyle.POSTER, listOf(upcoming))
        val watching = row.copy(style = RowStyle.CONTINUE_WATCHING)
        val result = badges.decorate(listOf(row, watching))
        assertEquals(upcoming.copy(isTop10 = true), result.first().items.single())
        assertSame(watching, result.last())
    }
}
