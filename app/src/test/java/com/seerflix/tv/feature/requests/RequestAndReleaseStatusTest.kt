package com.seerflix.tv.feature.requests

import com.seerflix.tv.core.data.UpcomingDateFormatter
import com.seerflix.tv.core.i18n.SupportedLanguages
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.DownloadProgressInfo
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.MediaRequestSummary
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RequestAndReleaseStatusTest {

    private val today = LocalDate.of(2026, 12, 5)
    private val strings = UiStrings()

    @Test
    fun `unreleased request is not shown under Downloading and says Not Released Yet`() {
        val unreleased = MediaRequestSummary(
            requestId = 1,
            tmdbId = 100,
            mediaType = MediaType.MOVIE,
            title = "Future Blockbuster",
            posterUrl = null,
            backdropUrl = null,
            is4k = false,
            requestStatus = 2,
            mediaStatus = AvailabilityTier.PROCESSING,
            requestedBy = "Prerak",
            createdAt = "2026-12-05",
            downloadProgress = null,
            releaseDate = "2027-05-12",
            isUnreleased = true
        )

        assertTrue(unreleased.isWaitingForRelease)
        assertFalse(unreleased.isActivelyDownloadingOrSearching)
        assertEquals(
            "Not Released Yet · May 12, 2027",
            unreleased.localizedStatusText(strings, today)
        )

        val state = RequestsUiState(allRequests = listOf(unreleased), isLoading = false)
        assertEquals(0, state.countFor(RequestFilter.DOWNLOADING))
        assertEquals(1, state.countFor(RequestFilter.PENDING))
        assertEquals(1, state.countFor(RequestFilter.ALL))
    }

    @Test
    fun `theatrical-only movie request shows In Theaters status instead of Downloading`() {
        val inTheaters = MediaRequestSummary(
            requestId = 2,
            tmdbId = 101,
            mediaType = MediaType.MOVIE,
            title = "Now Playing Film",
            posterUrl = null,
            backdropUrl = null,
            is4k = true,
            requestStatus = 2,
            mediaStatus = AvailabilityTier.PROCESSING,
            requestedBy = "Alex",
            createdAt = "2026-12-05",
            downloadProgress = null,
            releaseDate = "2026-11-25",
            homeReleaseDate = "2027-02-10",
            isUnreleased = false,
            isTheatricalOnly = true
        )

        assertTrue(inTheaters.isWaitingForRelease)
        assertFalse(inTheaters.isActivelyDownloadingOrSearching)
        assertEquals(
            "In Theaters · Streaming Feb 10, 2027",
            inTheaters.localizedStatusText(strings, today)
        )
    }

    @Test
    fun `released processing request without active download says Searching for Download`() {
        val searching = MediaRequestSummary(
            requestId = 3,
            tmdbId = 102,
            mediaType = MediaType.MOVIE,
            title = "Released Classic",
            posterUrl = null,
            backdropUrl = null,
            is4k = false,
            requestStatus = 2,
            mediaStatus = AvailabilityTier.PROCESSING,
            requestedBy = "Sam",
            createdAt = "2026-12-05",
            downloadProgress = null,
            releaseDate = "2024-03-01",
            isUnreleased = false,
            isTheatricalOnly = false
        )

        assertFalse(searching.isWaitingForRelease)
        assertTrue(searching.isActivelyDownloadingOrSearching)
        assertEquals("Searching for Download…", searching.localizedStatusText(strings, today))

        val state = RequestsUiState(allRequests = listOf(searching), isLoading = false)
        assertEquals(1, state.countFor(RequestFilter.DOWNLOADING))
        assertEquals(0, state.countFor(RequestFilter.PENDING))
    }

    @Test
    fun `active download always wins over release state`() {
        val dl = DownloadProgressInfo(
            is4k = true,
            status = "downloading",
            title = "Film.2026.2160p",
            sizeBytes = 10_000L,
            sizeLeftBytes = 4_000L,
            percentage = 60f,
            etaText = "~5m left",
            estimatedCompletionIso = null
        )
        val downloading = MediaRequestSummary(
            requestId = 4,
            tmdbId = 103,
            mediaType = MediaType.MOVIE,
            title = "Early Leak",
            posterUrl = null,
            backdropUrl = null,
            is4k = true,
            requestStatus = 2,
            mediaStatus = AvailabilityTier.PROCESSING,
            requestedBy = "Prerak",
            createdAt = "2026-12-05",
            downloadProgress = dl,
            releaseDate = "2026-12-20",
            isUnreleased = true
        )

        assertFalse(downloading.isWaitingForRelease)
        assertTrue(downloading.isActivelyDownloadingOrSearching)
        assertEquals("Downloading 4K · 60% · ~5m left", downloading.localizedStatusText(strings, today))
    }

    @Test
    fun `episode airDate distinguishes future unreleased episodes from missing aired episodes`() {
        val futureEp = EpisodeSummary(
            id = "ep_future",
            name = "Finale",
            overview = "",
            seasonNumber = 2,
            episodeNumber = 10,
            runtimeTicks = 0L,
            resumePositionTicks = 0L,
            stillUrl = null,
            isAvailableInJellyfin = false,
            isWatched = false,
            airDate = "2026-12-12"
        )
        val pastEp = futureEp.copy(id = "ep_past", airDate = "2026-11-01")
        val ownedFutureEp = futureEp.copy(id = "ep_owned", isAvailableInJellyfin = true)

        assertTrue(futureEp.isUnreleased(today))
        assertFalse(pastEp.isUnreleased(today))
        assertFalse(ownedFutureEp.isUnreleased(today))
    }

    @Test
    fun `formatReleaseDateLabel includes year for future years and handles relative dates`() {
        assertEquals("Today", UpcomingDateFormatter.formatReleaseDateLabel("2026-12-05", strings, today))
        assertEquals(
            "Tonight",
            UpcomingDateFormatter.formatReleaseDateLabel("2026-12-05", strings, today, isEpisode = true)
        )
        assertEquals("Tomorrow", UpcomingDateFormatter.formatReleaseDateLabel("2026-12-06", strings, today))
        assertEquals("In 7 days", UpcomingDateFormatter.formatReleaseDateLabel("2026-12-12", strings, today))
        assertEquals("Dec 25", UpcomingDateFormatter.formatReleaseDateLabel("2026-12-25", strings, today))
        assertEquals("May 12, 2027", UpcomingDateFormatter.formatReleaseDateLabel("2027-05-12", strings, today))
        assertNull(UpcomingDateFormatter.formatReleaseDateLabel("2026-12-04", strings, today))
    }

    @Test
    fun `UnifiedMediaItem detects unreleased and theatrical-only states`() {
        val upcoming = UnifiedMediaItem(
            id = "tmdb_MOVIE_1",
            tmdbId = 1,
            mediaType = MediaType.MOVIE,
            title = "Upcoming",
            releaseDate = "2027-01-15"
        )
        assertTrue(upcoming.isUnreleased(today))
        assertTrue(upcoming.isWaitingForRelease(today))

        val playable = upcoming.copy(jellyfinId = "jf-1")
        assertFalse(playable.isUnreleased(today))
        assertFalse(playable.isWaitingForRelease(today))
    }

    @Test
    fun `all supported languages format new request and release strings safely`() {
        for ((code, _) in SupportedLanguages) {
            val s = stringsForLanguage(code)
            assertTrue(s.requestsApproved.format("Dune: Part Two").contains("Dune: Part Two"))
            assertTrue(s.requestsDeclined.format("Dune: Part Two").contains("Dune: Part Two"))
            assertTrue(s.statusNotReleasedWithDate.format("May 12").contains("May 12"))
            assertTrue(s.statusAirsDate.format("Tomorrow").contains("Tomorrow"))
            assertTrue(s.detailsRequestIntroUnreleased.format("May 12").contains("May 12"))
        }
    }
}
