package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CatalogPagingTest {
    private fun movie(id: Int) = UnifiedMediaItem(
        id = id.toString(),
        mediaType = MediaType.MOVIE,
        title = "Movie $id",
        jellyfinId = "local_$id"
    )

    @Test
    fun chartFiltersBeforeDeduplicationAndStopsAtTen() = runTest {
        val pages = mutableListOf<Int>()
        val result = fetchTop10Matching(AvailabilityFilter.WATCH_NOW) { page ->
            pages.add(page)
            if (page == 1) listOf(movie(1).copy(jellyfinId = null), movie(2)) else (1..15).map(::movie)
        }
        assertEquals(listOf(1, 2), pages)
        assertEquals(listOf(2, 1) + (3..10), result.map { it.id.toInt() })
    }

    @Test
    fun genrePoolKeepsFullLastPageAndCuratedRowsAreCapped() = runTest {
        val items = (1..25).map(::movie)
        assertEquals(items, fetchGenrePool(AvailabilityFilter.ALL) { items })
        assertEquals(items.take(20), fetchCuratedPool(AvailabilityFilter.ALL) { items })
    }

    @Test
    fun filteredRowsRespectPageLimitsAndStopOnEmptyPages() = runTest {
        val filter = AvailabilityFilter.WATCH_NOW
        assertEquals(2, fetchCuratedPool(filter) { listOf(movie(it)) }.size)
        assertEquals(3, fetchGenrePool(filter) { listOf(movie(it)) }.size)
        assertEquals(1, fetchGenrePool(AvailabilityFilter.ALL) { listOf(movie(it)) }.size)
        val emptyChart = fetchTop10Matching(filter) {
            check(it == 1)
            emptyList()
        }
        assertTrue(emptyChart.isEmpty())
    }

    @Test
    fun releaseCutoffAcceptsTimestampsButRejectsIncompleteDates() {
        val cutoff = LocalDate.of(2026, 12, 15)
        assertTrue(isReleasedOnOrBefore("2026-12-15T23:59:00Z", cutoff))
        assertFalse(isReleasedOnOrBefore("2026-12-16", cutoff))
        assertFalse(isReleasedOnOrBefore("2026-12", cutoff))
        assertFalse(isReleasedOnOrBefore(null, cutoff))
    }
}
