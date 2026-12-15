package com.seerflix.tv.feature

import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaRequestSummary
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.SeerrIssueSummary
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.feature.library.LibraryDecade
import com.seerflix.tv.feature.library.LibraryUiState
import com.seerflix.tv.feature.requests.RequestFilter
import com.seerflix.tv.feature.requests.RequestsUiState
import com.seerflix.tv.feature.search.SearchAvailabilityFilter
import com.seerflix.tv.feature.search.SearchMediaFilter
import com.seerflix.tv.feature.search.SearchUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewModelsAndUiStateTest {

    @Test
    fun `stringsForLanguage returns cached singleton instances and proper equality by languageCode`() {
        val en1 = stringsForLanguage("en")
        val en2 = stringsForLanguage("EN")
        val es1 = stringsForLanguage("es")
        val es2 = stringsForLanguage("es")
        val fr = stringsForLanguage("fr")
        val de = stringsForLanguage("de")
        val ja = stringsForLanguage("ja")

        assertSame(en1, en2)
        assertSame(es1, es2)
        assertEquals(es1, es2)
        assertNotEquals(en1, es1)
        assertNotEquals(fr, de)
        assertNotEquals(de, ja)
        assertEquals("ja", ja.languageCode)
    }

    @Test
    fun `RequestsUiState memoizes filter counts including open issues and visibleRequests`() {
        val reqPending = MediaRequestSummary(
            requestId = 1, tmdbId = 10, mediaType = MediaType.MOVIE, title = "Dune 3",
            posterUrl = null, backdropUrl = null, is4k = false,
            requestStatus = 1,
            mediaStatus = AvailabilityTier.PENDING,
            requestedBy = "Alex",
            createdAt = "",
            downloadProgress = null
        )
        val reqReady = MediaRequestSummary(
            requestId = 2, tmdbId = 20, mediaType = MediaType.SERIES, title = "Severance",
            posterUrl = null, backdropUrl = null, is4k = true,
            requestStatus = 2,
            mediaStatus = AvailabilityTier.AVAILABLE,
            requestedBy = "Alex",
            createdAt = "",
            downloadProgress = null
        )
        val openIssue = SeerrIssueSummary(
            issueId = 100, tmdbId = 20, mediaType = MediaType.SERIES, title = "Severance",
            posterUrl = null, backdropUrl = null, issueType = SeerrIssueType.AUDIO,
            isResolved = false, message = "Audio out of sync", reportedBy = "Alex"
        )
        val resolvedIssue = openIssue.copy(issueId = 101, isResolved = true)

        val state = RequestsUiState(
            filter = RequestFilter.PENDING,
            allRequests = listOf(reqPending, reqReady),
            issues = listOf(openIssue, resolvedIssue),
            isLoading = false
        )

        assertEquals(2, state.countFor(RequestFilter.ALL))
        assertEquals(1, state.countFor(RequestFilter.PENDING))
        assertEquals(1, state.countFor(RequestFilter.AVAILABLE))
        assertEquals(1, state.countFor(RequestFilter.ISSUES))
        assertEquals(listOf(reqPending), state.visibleRequests)
    }

    @Test
    fun `LibraryUiState effectiveSortOrder and LibraryDecade ranges work as expected`() {
        val asc = LibraryUiState(sortAscending = true)
        val desc = LibraryUiState(sortAscending = false)
        assertEquals("Ascending", asc.effectiveSortOrder)
        assertEquals("Descending", desc.effectiveSortOrder)

        assertTrue(LibraryDecade.D2020S.jellyfinYears!!.contains("2025"))
        assertTrue(LibraryDecade.D1990S.jellyfinYears!!.contains("1999"))
        assertEquals(null, LibraryDecade.ALL.jellyfinYears)
    }

    @Test
    fun `SearchUiState filteredResults combines media type and availability filters`() {
        val inLibMovie = UnifiedMediaItem(
            id = "1",
            title = "Matrix",
            mediaType = MediaType.MOVIE,
            hdStatus = AvailabilityTier.AVAILABLE
        )
        val reqMovie = UnifiedMediaItem(id = "2", title = "Upcoming Film", mediaType = MediaType.MOVIE)
        val inLibShow = UnifiedMediaItem(
            id = "3",
            title = "The Bear",
            mediaType = MediaType.SERIES,
            uhdStatus = AvailabilityTier.AVAILABLE
        )
        val reqShow = UnifiedMediaItem(id = "4", title = "New Show", mediaType = MediaType.SERIES)

        val all = listOf(inLibMovie, reqMovie, inLibShow, reqShow)

        assertEquals(
            listOf(inLibMovie, reqMovie),
            SearchUiState(results = all, mediaFilter = SearchMediaFilter.MOVIES).filteredResults
        )
        assertEquals(
            listOf(inLibMovie, inLibShow),
            SearchUiState(results = all, availabilityFilter = SearchAvailabilityFilter.IN_LIBRARY).filteredResults
        )
        assertEquals(
            listOf(reqShow),
            SearchUiState(
                results = all,
                mediaFilter = SearchMediaFilter.TV_SHOWS,
                availabilityFilter = SearchAvailabilityFilter.REQUESTABLE
            ).filteredResults
        )
    }
}
