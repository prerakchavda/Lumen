package com.seerflix.tv.feature.home

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTabLoaderTest {
    private val movie = UnifiedMediaItem(id = "1", title = "Movie", mediaType = MediaType.MOVIE)
    private val series = UnifiedMediaItem(id = "2", title = "Show", mediaType = MediaType.SERIES)

    @Test fun emptyAndSingleTypeListsNeverDuplicateTheMainRow() {
        assertTrue(savedRows(emptyList()).isEmpty())
        assertEquals(listOf(series), savedRows(listOf(series)).single().items)
        assertEquals(listOf(movie), savedRows(listOf(movie)).single().items)
    }

    @Test fun mixedListKeepsCombinedOrderThenShowsAndMovies() {
        val rows = savedRows(listOf(movie, series))
        assertEquals(listOf("my_list_page", "my_list_shows", "my_list_movies"), rows.map { it.id })
        assertEquals(listOf(movie, series), rows.first().items)
        assertEquals(listOf(series), rows[1].items)
        assertEquals(listOf(movie), rows.last().items)
    }
}
