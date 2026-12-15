package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinAuthRequest
import com.seerflix.tv.core.network.JellyfinAuthResult
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.JellyfinMediaSegmentsResponse
import com.seerflix.tv.core.network.JellyfinPlaybackInfoRequest
import com.seerflix.tv.core.network.JellyfinPlaybackInfoResponse
import com.seerflix.tv.core.network.JellyfinPlaybackProgressRequest
import com.seerflix.tv.core.network.JellyfinPublicSystemInfo
import com.seerflix.tv.core.network.JellyfinQuickConnectAuthRequest
import com.seerflix.tv.core.network.JellyfinQuickConnectState
import com.seerflix.tv.core.network.JellyfinRemoteSubtitleDto
import com.seerflix.tv.core.network.JellyfinUpdateUserDataRequest
import com.seerflix.tv.core.network.JellyfinUserDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrArrServerDto
import com.seerflix.tv.core.network.SeerrBelongsToCollectionDto
import com.seerflix.tv.core.network.SeerrCollectionDetailsDto
import com.seerflix.tv.core.network.SeerrCreateRequestBody
import com.seerflix.tv.core.network.SeerrDiscoverPageDto
import com.seerflix.tv.core.network.SeerrJellyfinLoginRequest
import com.seerflix.tv.core.network.SeerrMediaInfoDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SeerrPersonCreditsDto
import com.seerflix.tv.core.network.SeerrPersonDetailsDto
import com.seerflix.tv.core.network.SeerrQuickConnectAuthRequest
import com.seerflix.tv.core.network.SeerrQuickConnectCheckResponse
import com.seerflix.tv.core.network.SeerrQuickConnectInitiateResponse
import com.seerflix.tv.core.network.SeerrRequestSummaryDto
import com.seerflix.tv.core.network.SeerrRequestsPageDto
import com.seerflix.tv.core.network.SeerrSeasonDetailDto
import com.seerflix.tv.core.network.SeerrStatusDto
import com.seerflix.tv.core.network.SeerrTvDetailsDto
import com.seerflix.tv.core.network.SeerrUserDto
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.TraktApi
import com.seerflix.tv.core.network.TraktIdsDto
import com.seerflix.tv.core.network.TraktTitleDto
import com.seerflix.tv.core.network.TraktWatchedMovieDto
import com.seerflix.tv.core.network.TraktWatchedShowDto
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class UnifiedCatalogRepositoryDiscoveryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var prefs: SessionPreferences
    private lateinit var jellyfinApi: FakeJellyfinApi
    private lateinit var seerrApi: FakeSeerrApi
    private lateinit var repository: UnifiedCatalogRepository

    private val fixedToday = LocalDate.of(2026, 4, 1)

    @Before
    fun setUp() {
        prefs = SessionPreferences(
            testFile = tempFolder.newFile("seerflix_test.preferences_pb"),
            json = Json { ignoreUnknownKeys = true }
        )
        kotlinx.coroutines.runBlocking {
            prefs.saveServerUrls(
                jellyfinUrl = "http://jf:8096",
                seerrUrl = "http://seerr:5055"
            )
        }
        jellyfinApi = FakeJellyfinApi()
        seerrApi = FakeSeerrApi()
        repository = UnifiedCatalogRepository(jellyfinApi, seerrApi, prefs)
    }

    @Test
    fun `top 10 movies out right now uses 90 day rolling window and filters unreleased future dates`() = runTest {
        seerrApi.discoverMoviesHandler = { page, sortBy, _, gte, lte, voteCount ->
            assertEquals("popularity.desc", sortBy)
            // Only assert the Top-10 window call (home-release candidate pool uses a wider 150-day window).
            if (gte == "2026-01-01" && lte == "2026-04-01") {
                assertEquals(10, voteCount)
                if (page == 1) {
                    SeerrDiscoverPageDto(
                        page = 1,
                        results = listOf(
                            movieResult(101, "Released Hit", releaseDate = "2026-03-10"),
                            movieResult(102, "Future Leak", releaseDate = "2026-04-15"),
                            movieResult(103, "Borderline Today", releaseDate = "2026-04-01")
                        )
                    )
                } else {
                    SeerrDiscoverPageDto()
                }
            } else {
                SeerrDiscoverPageDto()
            }
        }

        val rows = repository.loadHomeRows(
            userId = "u1",
            filterType = MediaType.MOVIE,
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )

        val topNow = rows.first { it.id == "top10_movies_now" }
        assertTrue(topNow.title.startsWith("Top 10 Movies"))
        assertEquals(RowStyle.TOP_10, topNow.style)
        assertEquals(listOf("Released Hit", "Borderline Today"), topNow.items.map { it.title })
    }

    @Test
    fun `top 10 tv airing now uses returning series and drops unpremiered or undated shows`() = runTest {
        seerrApi.upcomingTvHandler = { throw AssertionError("upcoming TV is premieres from today on, not airing now") }
        seerrApi.airingTvHandler = { page, lte, status ->
            assertEquals("2026-04-01", lte)
            assertEquals("0", status)
            if (page == 1) {
                SeerrDiscoverPageDto(
                    page = 1,
                    results = listOf(
                        tvResult(201, "Airing Show 1", firstAirDate = "2026-02-15"),
                        tvResult(202, "Not Premiered Yet", firstAirDate = "2026-05-01"),
                        tvResult(203, "Airing Show 2", firstAirDate = "2019-03-20"),
                        tvResult(299, "No Date", firstAirDate = "")
                    ) + (204..215).map { id -> tvResult(id, "Popular Series $id", firstAirDate = "2025-11-10") }
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }

        val rows = repository.loadHomeRows(
            userId = "u1",
            filterType = MediaType.SERIES,
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )

        val topTv = rows.first { it.id == "top10_tv_now" }
        assertEquals(RowStyle.TOP_10, topTv.style)
        assertEquals(10, topTv.items.size)
        assertFalse(topTv.items.any { it.title == "Not Premiered Yet" || it.title == "No Date" })
        assertEquals("Airing Show 1", topTv.items[0].title)
        assertEquals("Airing Show 2", topTv.items[1].title)
        assertEquals("Popular Series 204", topTv.items[2].title)
    }

    @Test
    fun `home hub reserves TOP_10 styling for headline charts and surfaces curated Netflix poster rows`() = runTest {
        seerrApi.discoverMoviesHandler = { page, _, _, _, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(results = listOf(movieResult(1, "Now Movie", "2026-03-01")))
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.airingTvHandler = { page, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(results = listOf(tvResult(2, "Airing Show", "2026-02-01")))
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.discoverTvHandler = { page, _, _, _, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(results = listOf(tvResult(300, "Award Show", "2025-07-01")))
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.trendingHandler = {
            SeerrDiscoverPageDto(results = listOf(movieResult(1, "Now Movie", "2026-03-01")))
        }

        val rows = repository.loadHomeRows(
            userId = "u1",
            filterType = null,
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )

        val rowIds = rows.map { it.id }
        assertTrue("top10_movies_now" in rowIds)
        assertTrue("top10_tv_now" in rowIds)
        assertTrue("gems_for_you" in rowIds)
        assertTrue("todays_top_picks" in rowIds)
        assertTrue("award_winning_tv" in rowIds)
        assertEquals(
            setOf("top10_movies_now", "top10_tv_now"),
            rows.filter { it.style == RowStyle.TOP_10 }.map { it.id }.toSet()
        )
        // Movie #1 is in Top 10 Movies, so it receives the cross-row TOP 10 ribbon in Today's Top Picks.
        val picksMovie = rows.first { it.id == "todays_top_picks" }.items.first { it.tmdbId == 1 }
        assertTrue(picksMovie.isTop10)
    }

    @Test
    fun `genre filter produces Top 10 and More rows with TOP_10 styling`() = runTest {
        val comedy = GenreFilterOption.ALL_GENRES.first { it.id == "comedy" }
        seerrApi.moviesByGenreHandler = { genreId, page ->
            assertEquals(35, genreId)
            if (page == 1) {
                SeerrDiscoverPageDto(
                    results = (1..14).map { idx ->
                        movieResult(idx, "Comedy Movie $idx", "2025-01-01")
                    }
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.tvByGenreHandler = { genreId, page ->
            assertEquals(35, genreId)
            if (page == 1) {
                SeerrDiscoverPageDto(
                    results = (101..105).map { idx ->
                        tvResult(idx, "Comedy Show $idx", "2025-01-01")
                    }
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }

        val rows = repository.loadHomeRows(
            userId = "u1",
            filterType = null,
            genreFilter = comedy,
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )

        val topComedyMovies = rows.first { it.id == "genre_top10_movies_comedy" }
        val moreComedyMovies = rows.first { it.id == "genre_more_movies_comedy" }
        val topComedyTv = rows.first { it.id == "genre_top10_tv_comedy" }

        assertEquals(RowStyle.TOP_10, topComedyMovies.style)
        assertEquals(10, topComedyMovies.items.size)
        assertEquals(RowStyle.POSTER, moreComedyMovies.style)
        assertEquals(4, moreComedyMovies.items.size)
        assertEquals(RowStyle.TOP_10, topComedyTv.style)
        assertEquals(5, topComedyTv.items.size)
    }

    @Test
    fun `availabilityFilter REQUESTABLE backfills across pages and excludes owned or pending items`() = runTest {
        jellyfinApi.libraryItems = listOf(
            JellyfinItemDto(id = "jf-owned", name = "Owned Movie", type = "Movie", providerIds = mapOf("Tmdb" to "1"))
        )
        seerrApi.discoverMoviesHandler = { page, _, _, _, _, _ ->
            when (page) {
                1 -> SeerrDiscoverPageDto(
                    page = 1,
                    results = listOf(
                        movieResult(1, "Owned Movie", "2026-03-01"),
                        movieResult(2, "Already Pending", "2026-03-02", hdStatusCode = 2),
                        movieResult(3, "Already Processing", "2026-03-03", hdStatusCode = 3),
                        movieResult(4, "Requestable P1 A", "2026-03-04"),
                        movieResult(5, "Requestable P1 B", "2026-03-05"),
                        movieResult(6, "Requestable P1 C", "2026-03-06")
                    )
                )
                2 -> SeerrDiscoverPageDto(
                    page = 2,
                    results = (7..15).map { id ->
                        movieResult(id, "Requestable P2 $id", "2026-03-10")
                    }
                )
                else -> SeerrDiscoverPageDto()
            }
        }

        val requestableRows = repository.loadHomeRows(
            userId = "u1",
            filterType = MediaType.MOVIE,
            availabilityFilter = AvailabilityFilter.REQUESTABLE,
            today = fixedToday
        )
        val topReq = requestableRows.first { it.id == "top10_movies_now" }
        assertEquals(10, topReq.items.size)
        assertTrue(topReq.items.all { !it.isPlayable && it.canRequestHd })
        assertFalse(topReq.items.any { it.tmdbId in setOf(1, 2, 3) })

        val watchNowRows = repository.loadHomeRows(
            userId = "u1",
            filterType = MediaType.MOVIE,
            availabilityFilter = AvailabilityFilter.WATCH_NOW,
            today = fixedToday
        )
        val topWatchNow = watchNowRows.first { it.id == "top10_movies_now" }
        assertEquals(listOf("Owned Movie"), topWatchNow.items.map { it.title })
        assertTrue(topWatchNow.items.all { it.isPlayable })
    }

    @Test
    fun `curated genre rows skip unreleased and undated blockbusters`() = runTest {
        seerrApi.moviesByGenreHandler = { genreId, page ->
            if (page == 1) {
                SeerrDiscoverPageDto(
                    results = listOf(
                        movieResult(900 + genreId, "Hyped Sequel (out in December)", "2026-12-18"),
                        movieResult(800 + genreId, "No Release Date", ""),
                        movieResult(700 + genreId, "Released Hit $genreId", "2025-06-01")
                    )
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }

        val rows = repository.loadHomeRows(
            userId = "u1",
            filterType = MediaType.MOVIE,
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )

        val action = rows.first { it.id == "movie_action_adventure" }
        assertEquals(RowStyle.POSTER, action.style)
        assertEquals(listOf("Released Hit 28"), action.items.map { it.title })
        val movieGenreCalls = seerrApi.genreDiscoverCalls.filter { it[0] == "movie" }
        assertTrue(movieGenreCalls.isNotEmpty())
        movieGenreCalls.forEach { call ->
            assertEquals("2026-04-01", call[2])
            assertTrue((call[3] as Int) >= 25)
        }
    }

    @Test
    fun `todays top picks and trending now leave unreleased titles to the coming soon rows`() = runTest {
        seerrApi.trendingHandler = {
            SeerrDiscoverPageDto(
                results = listOf(
                    movieResult(1, "Hyped Sequel", "2026-12-18"),
                    movieResult(2, "Out Now", "2026-03-01"),
                    tvResult(3, "Running Show", "2024-01-01")
                )
            )
        }

        val home = repository.loadHomeRows(
            userId = "u1",
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )
        assertEquals(
            listOf("Out Now", "Running Show"),
            home.first { it.id == "todays_top_picks" }.items.map { it.title }
        )

        val newAndPopular = repository.loadNewAndPopular(userId = "u1", today = fixedToday)
        val npTrending = newAndPopular.first { it.id == "np_trending" }
        assertEquals("Trending Now", npTrending.title)
        assertEquals(listOf("Out Now", "Running Show"), npTrending.items.map { it.title })
    }

    @Test
    fun `trakt chart drives top 10 movies in chart order and skips unreleased`() = runTest {
        val trakt = FakeTraktApi().apply {
            movies = (501..515).map { traktMovie(it) }
        }
        seerrApi.movieDetailsHandler = { id ->
            SeerrMovieDetailsDto(
                id = id,
                title = "Chart $id",
                releaseDate = if (id == 502) "2026-12-18" else "2026-02-01",
                posterPath = "/p$id.jpg"
            )
        }
        seerrApi.discoverMoviesHandler = { _, _, _, _, _, _ -> throw AssertionError("Seerr fallback not needed") }
        val repo = repositoryWithTrakt(trakt)

        val rows = repo.loadHomeRows(
            userId = "u1",
            filterType = MediaType.MOVIE,
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )

        val top = rows.first { it.id == "top10_movies_now" }
        assertEquals(listOf(501) + (503..511), top.items.map { it.tmdbId })
        assertEquals("2025-2026", trakt.lastMovieYears)
        // One parallel batch of 12 covers the row; the rest of the chart isn't looked up.
        assertEquals((501..512).toSet(), seerrApi.movieDetailsRequested.toSet())
    }

    @Test
    fun `trakt chart is topped up from seerr and seerr takes over when trakt fails`() = runTest {
        seerrApi.discoverMoviesHandler = { page, _, _, _, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(results = (601..615).map { movieResult(it, "Seerr $it", "2026-03-01") })
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.movieDetailsHandler = { id ->
            SeerrMovieDetailsDto(id = id, title = "Chart $id", releaseDate = "2026-02-01")
        }

        val partial = repositoryWithTrakt(FakeTraktApi().apply { movies = listOf(traktMovie(501), traktMovie(502)) })
        val topped = partial.loadHomeRows(userId = "u1", filterType = MediaType.MOVIE, today = fixedToday)
            .first { it.id == "top10_movies_now" }
        assertEquals(listOf(501, 502) + (601..608), topped.items.map { it.tmdbId })

        val failing = repositoryWithTrakt(FakeTraktApi().apply { fail = true })
        val fallback = failing.loadHomeRows(userId = "u1", filterType = MediaType.MOVIE, today = fixedToday)
            .first { it.id == "top10_movies_now" }
        assertEquals((601..610).toList(), fallback.items.map { it.tmdbId })
    }

    @Test
    fun `trakt shows chart asks for running shows only`() = runTest {
        val trakt = FakeTraktApi().apply { shows = (701..712).map { traktShow(it) } }
        seerrApi.tvDetailsHandler = { id -> SeerrTvDetailsDto(id = id, name = "Show $id", firstAirDate = "2024-09-01") }
        seerrApi.airingTvHandler = { _, _, _ -> throw AssertionError("Seerr fallback not needed") }

        val rows = repositoryWithTrakt(trakt).loadHomeRows(
            userId = "u1",
            filterType = MediaType.SERIES,
            today = fixedToday
        )

        assertEquals((701..710).toList(), rows.first { it.id == "top10_tv_now" }.items.map { it.tmdbId })
        assertEquals("returning series", trakt.lastShowStatus)
    }

    private fun repositoryWithTrakt(api: TraktApi) = UnifiedCatalogRepository(
        jellyfinApi,
        seerrApi,
        prefs,
        traktCharts = TraktCharts(api, { tempFolder.newFolder() }, Json { ignoreUnknownKeys = true })
    )

    private fun traktMovie(tmdb: Int) =
        TraktWatchedMovieDto(
            watcherCount = 1000 - tmdb,
            movie = TraktTitleDto("Trakt $tmdb", 2026, TraktIdsDto(tmdb = tmdb))
        )

    private fun traktShow(tmdb: Int) =
        TraktWatchedShowDto(
            watcherCount = 1000 - tmdb,
            show = TraktTitleDto("Trakt $tmdb", 2024, TraktIdsDto(tmdb = tmdb))
        )

    private class FakeTraktApi : TraktApi {
        override suspend fun deviceCode(body: com.seerflix.tv.core.network.TraktDeviceCodeRequest) =
            com.seerflix.tv.core.network.TraktDeviceCodeDto()
        override suspend fun deviceToken(body: com.seerflix.tv.core.network.TraktDeviceTokenRequest):
            retrofit2.Response<com.seerflix.tv.core.network.TraktTokenDto> = throw UnsupportedOperationException()
        override suspend fun refreshToken(body: com.seerflix.tv.core.network.TraktRefreshRequest) =
            com.seerflix.tv.core.network.TraktTokenDto()
        override suspend fun recommendedMovies(
            bearer: String,
            limit: Int,
            ignoreCollected: Boolean,
            ignoreWatchlisted: Boolean
        ) =
            emptyList<TraktTitleDto>()
        override suspend fun recommendedShows(
            bearer: String,
            limit: Int,
            ignoreCollected: Boolean,
            ignoreWatchlisted: Boolean
        ) =
            emptyList<TraktTitleDto>()
        var movies: List<TraktWatchedMovieDto> = emptyList()
        var shows: List<TraktWatchedShowDto> = emptyList()
        var fail = false
        var lastMovieYears: String? = null
        var lastShowStatus: String? = null

        override suspend fun watchedMovies(period: String, limit: Int, years: String?): List<TraktWatchedMovieDto> {
            if (fail) throw java.io.IOException("trakt down")
            lastMovieYears = years
            return movies
        }

        override suspend fun watchedShows(period: String, limit: Int, status: String?): List<TraktWatchedShowDto> {
            if (fail) throw java.io.IOException("trakt down")
            lastShowStatus = status
            return shows
        }
        override suspend fun scrobbleStart(
            bearer: String,
            body: com.seerflix.tv.core.network.TraktScrobbleRequest
        ) = Unit
        override suspend fun scrobblePause(
            bearer: String,
            body: com.seerflix.tv.core.network.TraktScrobbleRequest
        ) = Unit
        override suspend fun scrobbleStop(
            bearer: String,
            body: com.seerflix.tv.core.network.TraktScrobbleRequest
        ) = Unit
    }

    @Test
    fun `submitRequest auto resolves non-special TV seasons when seasons param is omitted`() = runTest {
        seerrApi.tvDetailsHandler = { tvId ->
            SeerrTvDetailsDto(
                id = tvId,
                name = "Severance",
                seasons = listOf(
                    SeerrSeasonDetailDto(seasonNumber = 0, name = "Specials"),
                    SeerrSeasonDetailDto(seasonNumber = 1, name = "Season 1"),
                    SeerrSeasonDetailDto(seasonNumber = 2, name = "Season 2")
                )
            )
        }

        val result = repository.submitRequest(
            tmdbId = 95396,
            mediaType = MediaType.SERIES,
            is4k = false,
            seasons = null
        )
        assertTrue(result.isSuccess)
        val captured = seerrApi.createdRequests.singleOrNull()
        assertNotNull(captured)
        assertEquals("tv", captured!!.mediaType)
        assertEquals(95396, captured.mediaId)
        assertFalse(captured.is4k)
        assertEquals(listOf(1, 2), captured.seasons)
    }

    @Test
    fun `submitRequest fails instead of requesting only season 1 when the season lookup fails`() = runTest {
        seerrApi.tvDetailsHandler = { throw java.io.IOException("seerr down") }

        val result = repository.submitRequest(
            tmdbId = 95396,
            mediaType = MediaType.SERIES,
            is4k = false,
            seasons = null
        )

        assertTrue(result.isFailure)
        assertTrue(seerrApi.createdRequests.isEmpty())
    }

    @Test
    fun `search keeps a library title whose TMDB id only matches a Seerr result of another type`() = runTest {
        seerrApi.searchHandler = { SeerrDiscoverPageDto(results = listOf(tvResult(100, "Show 100", "2020-01-01"))) }
        jellyfinApi.searchResults = listOf(
            JellyfinItemDto(id = "jf_movie", name = "Movie 100", type = "Movie", providerIds = mapOf("Tmdb" to "100")),
            JellyfinItemDto(id = "jf_show", name = "Show 100", type = "Series", providerIds = mapOf("Tmdb" to "100"))
        )

        val results = repository.searchUnified("u1", "100")

        assertEquals(listOf("SERIES_100", "MOVIE_100"), results.map { "${it.mediaType}_${it.tmdbId}" })
        assertEquals("jf_movie", results[1].jellyfinId)
    }

    @Test
    fun `cold search matches Seerr results to the library without an earlier index load`() = runTest {
        jellyfinApi.libraryItems = listOf(
            JellyfinItemDto(id = "jf_owned", name = "Owned", type = "Movie", providerIds = mapOf("Tmdb" to "555"))
        )
        seerrApi.searchHandler = { SeerrDiscoverPageDto(results = listOf(movieResult(555, "Owned", "2020-01-01"))) }

        val results = repository.searchUnified("u1", "owned")

        assertEquals(AvailabilityTier.AVAILABLE, results.single().hdStatus)
        assertEquals("jf_owned", results.single().jellyfinId)
    }

    @Test
    fun `episodes without their own rating are rated by their series for restricted profiles`() = runTest {
        jellyfinApi.libraryItems = listOf(
            JellyfinItemDto(
                id = "jf_bluey",
                name = "Bluey",
                type = "Series",
                officialRating = "TV-Y",
                genres = listOf("Kids")
            ),
            JellyfinItemDto(id = "jf_dark", name = "Dark Show", type = "Series", officialRating = "TV-MA")
        )
        jellyfinApi.nextUpItems = listOf(
            JellyfinItemDto(
                id = "ep1",
                name = "Ep 1",
                type = "Episode",
                seriesId = "jf_bluey",
                seriesName = "Bluey",
                parentIndexNumber = 1,
                indexNumber = 2
            ),
            JellyfinItemDto(
                id = "ep2",
                name = "Ep 2",
                type = "Episode",
                seriesId = "jf_dark",
                seriesName = "Dark Show",
                parentIndexNumber = 1,
                indexNumber = 2
            )
        )
        val kids = com.seerflix.tv.core.model.UserProfile(
            id = "u1",
            name = "Kids",
            jellyfinUserId = "u1",
            jellyfinToken = "tok",
            maxContentRating = com.seerflix.tv.core.model.ContentRatingLimit.PG
        )

        val (continueWatching, _) = repository.loadContinueWatchingAndNextUp("u1", kids)

        assertEquals(listOf("ep1"), continueWatching.map { it.jellyfinId })
        assertEquals("TV-Y", continueWatching.single().maturityRating)
    }

    @Test
    fun `season episodes keep Jellyfin-only episodes TMDB does not list`() = runTest {
        seerrApi.seasonDetailsHandler = { _, n ->
            SeerrSeasonDetailDto(
                seasonNumber = n,
                episodes = listOf(
                    com.seerflix.tv.core.network.SeerrEpisodeDto(episodeNumber = 1, seasonNumber = n, name = "One"),
                    com.seerflix.tv.core.network.SeerrEpisodeDto(episodeNumber = 2, seasonNumber = n, name = "Two")
                )
            )
        }
        jellyfinApi.episodesBySeason = mapOf(
            1 to listOf(
                JellyfinItemDto(id = "e1", name = "One", type = "Episode", parentIndexNumber = 1, indexNumber = 1),
                JellyfinItemDto(id = "e3", name = "Bonus", type = "Episode", parentIndexNumber = 1, indexNumber = 3)
            )
        )

        val episodes = repository.loadSeasonEpisodes(
            "u1",
            tmdbId = 7,
            jellyfinSeriesId = "series",
            jellyfinSeasonId = null,
            seasonNumber = 1
        )

        assertEquals(listOf(1, 2, 3), episodes.map { it.episodeNumber })
        assertEquals(listOf(true, false, true), episodes.map { it.isAvailableInJellyfin })
        assertEquals("e3", episodes[2].id)
    }

    @Test
    fun `loadBoxSetDetails merges Jellyfin BoxSet with missing Seerr saga entries in chronological order`() = runTest {
        jellyfinApi.libraryItems = listOf(
            JellyfinItemDto(
                id = "jf_jw1",
                name = "John Wick",
                type = "Movie",
                providerIds = mapOf("Tmdb" to "245891"),
                productionYear = 2014
            ),
            JellyfinItemDto(
                id = "jf_jw2",
                name = "John Wick: Chapter 2",
                type = "Movie",
                providerIds = mapOf("Tmdb" to "324552"),
                productionYear = 2017
            )
        )
        jellyfinApi.collectionItemsMap["box_jw"] = jellyfinApi.libraryItems
        seerrApi.movieDetailsHandler = { movieId ->
            SeerrMovieDetailsDto(
                id = movieId,
                title = "Movie $movieId",
                collection = SeerrBelongsToCollectionDto(id = 404609, name = "John Wick Collection")
            )
        }
        seerrApi.collectionDetailsHandler = { colId ->
            SeerrCollectionDetailsDto(
                id = colId,
                name = "John Wick Collection",
                parts = listOf(
                    movieResult(458156, "John Wick: Chapter 3 - Parabellum", "2019-05-15"),
                    movieResult(245891, "John Wick", "2014-10-22"),
                    movieResult(603692, "John Wick: Chapter 4", "2023-03-22"),
                    movieResult(324552, "John Wick: Chapter 2", "2017-02-08")
                )
            )
        }

        val summary = repository.loadBoxSetDetails("u1", "box_jw", "John Wick Collection")
        assertNotNull(summary)
        assertEquals(2, summary!!.ownedCount)
        assertEquals(4, summary.totalCount)
        assertEquals("2 of 4 in Library", summary.completionLabel)
        assertEquals(
            listOf("John Wick", "John Wick: Chapter 2", "John Wick: Chapter 3 - Parabellum", "John Wick: Chapter 4"),
            summary.items.map { it.title }
        )
        assertTrue(summary.items[0].isPlayable)
        assertTrue(summary.items[1].isPlayable)
        assertFalse(summary.items[2].isPlayable)
        assertTrue(summary.items[2].canRequestHd)
    }

    @Test
    fun `home rows include Ready to Watch reminder alert and New Episodes Coming This Week`() = runTest {
        prefs.toggleReminder("u1", tmdbId = 555, mediaType = MediaType.MOVIE)
        jellyfinApi.libraryItems = listOf(
            JellyfinItemDto(
                id = "jf_reminded",
                name = "Reminded Movie",
                type = "Movie",
                providerIds = mapOf("Tmdb" to "555")
            )
        )
        jellyfinApi.upcomingEpisodes = listOf(
            JellyfinItemDto(
                id = "ep_next",
                name = "The Finale",
                type = "Episode",
                seriesId = "jf_series_1",
                seriesName = "Severance",
                parentIndexNumber = 2,
                indexNumber = 10,
                // Midday UTC so the air date is Apr 2 in (almost) any JVM default time zone.
                premiereDate = "2026-04-02T12:00:00Z"
            )
        )

        val rows = repository.loadHomeRows(
            userId = "u1",
            filterType = null,
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )

        assertEquals("ready_to_watch", rows.first().id)
        assertEquals(listOf("Reminded Movie"), rows.first().items.map { it.title })
        assertEquals("Now in Library", rows.first().items.first().upcomingBadgeLabel)

        val airingRow = rows.first { it.id == "airing_this_week" }
        assertEquals("New Episodes Coming This Week", airingRow.title)
        assertEquals("S2 E10 • Tomorrow", airingRow.items.first().upcomingBadgeLabel)
    }

    private fun ownedMovie(id: String = "jf-owned", tmdb: Int = 1, overview: String? = "Owned overview") =
        JellyfinItemDto(
            id = id,
            name = "Owned Movie",
            type = "Movie",
            overview = overview,
            genres = listOf("Comedy"),
            officialRating = "PG",
            providerIds = mapOf("Tmdb" to tmdb.toString())
        )

    private fun repoWithStore(): Pair<UnifiedCatalogRepository, LibraryIndexStore> {
        val dir = java.io.File(tempFolder.root, "library_index")
        val store = LibraryIndexStore { dir }
        return UnifiedCatalogRepository(jellyfinApi, seerrApi, prefs, store) to store
    }

    @Test
    fun `library index pages past the first 1000 items even when the server omits the total`() = runTest {
        // 2500 owned movies; the oldest ones (last pages) must still be matched as owned.
        jellyfinApi.libraryItems = (1..2500).map { n -> ownedMovie(id = "jf-$n", tmdb = n) }
        val (repo, _) = repoWithStore()
        repo.refreshLibraryIndex("u1")
        assertEquals("jf-1", repo.findJellyfinIdForTmdb(1, MediaType.MOVIE))
        assertEquals("jf-1500", repo.findJellyfinIdForTmdb(1500, MediaType.MOVIE))
        assertEquals("jf-2500", repo.findJellyfinIdForTmdb(2500, MediaType.MOVIE))
    }

    @Test
    fun `library index is persisted and a cold start serves the disk copy without refetching`() = runTest {
        jellyfinApi.libraryItems = listOf(ownedMovie())
        val (first, _) = repoWithStore()
        first.refreshLibraryIndex("u1")
        assertEquals(1, jellyfinApi.indexFetchCount)
        // Trimmed payload: no Overview / MediaStreams / RemoteTrailers in the index fetch.
        assertFalse(jellyfinApi.lastIndexFields.orEmpty().contains("Overview"))

        // "Cold start": a new repository instance, server now unreachable for the index.
        jellyfinApi.failIndexFetch = true
        val (second, _) = repoWithStore()
        val rows = second.loadHomeRows(
            userId = "u1",
            filterType = MediaType.MOVIE,
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )
        assertNotNull(rows)
        assertEquals(1, jellyfinApi.indexFetchCount)
        assertEquals("jf-owned", second.findJellyfinIdForTmdb(1, MediaType.MOVIE))
    }

    @Test
    fun `stale disk copy is served immediately by loaders and refreshLibraryIndex revalidates it`() = runTest {
        val (_, store) = repoWithStore()
        store.write(
            userId = "u1",
            server = "http://jf:8096",
            fetchedAtMs = System.currentTimeMillis() - 3_600_000L,
            items = listOf(ownedMovie().toIndexEntry())
        )
        jellyfinApi.libraryItems = emptyList()
        val (repo, _) = repoWithStore()

        repo.loadHomeRows("u1", filterType = MediaType.MOVIE, today = fixedToday)
        // Served from disk; the background revalidation is deferred, so nothing blocked on it.
        assertEquals(0, jellyfinApi.indexFetchCount)
        assertEquals("jf-owned", repo.findJellyfinIdForTmdb(1, MediaType.MOVIE))

        // Pollers that need fresh data still block on a refetch of a stale copy.
        repo.refreshLibraryIndex("u1")
        assertEquals(1, jellyfinApi.indexFetchCount)
        assertEquals(null, repo.findJellyfinIdForTmdb(1, MediaType.MOVIE))
    }

    @Test
    fun `another user's index is never served after a profile switch even if the fetch fails`() = runTest {
        jellyfinApi.libraryItems = listOf(ownedMovie())
        val (repo, _) = repoWithStore()
        repo.refreshLibraryIndex("u1")
        assertEquals("jf-owned", repo.findJellyfinIdForTmdb(1, MediaType.MOVIE))

        jellyfinApi.failIndexFetch = true
        repo.loadHomeRows("u2", filterType = MediaType.MOVIE, today = fixedToday)
        assertEquals(null, repo.findJellyfinIdForTmdb(1, MediaType.MOVIE))
    }

    @Test
    fun `concurrent index requests share a single fetch and forceRefresh refetches`() = runTest {
        jellyfinApi.libraryItems = listOf(ownedMovie())
        jellyfinApi.indexFetchDelayMs = 200L
        val (repo, _) = repoWithStore()
        kotlinx.coroutines.coroutineScope {
            repeat(5) { launch { repo.refreshLibraryIndex("u1") } }
        }
        assertEquals(1, jellyfinApi.indexFetchCount)

        repo.refreshLibraryIndex("u1")
        assertEquals(1, jellyfinApi.indexFetchCount)
        repo.refreshLibraryIndex("u1", forceRefresh = true)
        assertEquals(2, jellyfinApi.indexFetchCount)
    }

    @Test
    fun `genre library row back-fills overviews that the trimmed index does not carry`() = runTest {
        jellyfinApi.libraryItems = listOf(ownedMovie(overview = "A very funny film"))
        val genre = GenreFilterOption(id = "comedy", label = "Comedy", movieGenreId = 35, tvGenreId = 35)
        val rows = repository.loadHomeRows(
            userId = "u1",
            filterType = MediaType.MOVIE,
            genreFilter = genre,
            availabilityFilter = AvailabilityFilter.ALL,
            today = fixedToday
        )
        val libraryRow = rows.first { it.id == "genre_library_comedy" }
        assertEquals(listOf("A very funny film"), libraryRow.items.map { it.overview })
        assertEquals(1, jellyfinApi.overviewBackfillCalls)
    }

    @Test
    fun `streaming service top 10 rows query watchProviders on New and Popular and rank combined movies and tv by popularity`() = runTest {
        seerrApi.streamingMoviesHandler = { providers, page ->
            if (page == 1 && providers == StreamingService.NETFLIX.providerIds) {
                SeerrDiscoverPageDto(
                    results = listOf(
                        movieResult(10, "Netflix Movie Hit", "2026-02-10", popularity = 250.0),
                        movieResult(11, "Netflix Unreleased Leak", "2026-06-01", popularity = 999.0)
                    )
                )
            } else if (page == 1 && providers == StreamingService.PRIME_VIDEO.providerIds) {
                SeerrDiscoverPageDto(
                    results = listOf(movieResult(20, "Prime Action", "2026-01-20", popularity = 180.0))
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.streamingTvHandler = { providers, page ->
            if (page == 1 && providers == StreamingService.NETFLIX.providerIds) {
                SeerrDiscoverPageDto(
                    results = listOf(
                        tvResult(12, "Netflix Series #1", "2025-11-01", popularity = 420.0),
                        tvResult(13, "Netflix Series #3", "2025-09-01", popularity = 120.0)
                    )
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }

        val npRows = repository.loadNewAndPopular(userId = "u1", today = fixedToday)
        val netflixRow = npRows.first { it.id == StreamingService.NETFLIX.newAndPopularRowId }
        assertEquals("Top 10 on Netflix", netflixRow.title)
        assertEquals(RowStyle.TOP_10, netflixRow.style)
        assertEquals(
            listOf("Netflix Series #1", "Netflix Movie Hit", "Netflix Series #3"),
            netflixRow.items.map { it.title }
        )

        val primeRow = npRows.first { it.id == StreamingService.PRIME_VIDEO.newAndPopularRowId }
        assertEquals("Top 10 on Prime Video", primeRow.title)
        assertEquals(listOf("Prime Action"), primeRow.items.map { it.title })
    }

    @Test
    fun `personalized continue watching, recently added badges, and seasonal rows match Netflix curation`() = runTest {
        val profile = com.seerflix.tv.core.model.UserProfile("p1", "Prerak", "u1", "tok")
        jellyfinApi.resumeItems = listOf(
            JellyfinItemDto(id = "jf-cw-1", name = "Severance", type = "Series", providerIds = mapOf("Tmdb" to "95396"))
        )
        jellyfinApi.latestItems = listOf(
            JellyfinItemDto(
                id = "jf-latest-m",
                name = "Fresh Movie",
                type = "Movie",
                providerIds = mapOf("Tmdb" to "88")
            ),
            JellyfinItemDto(
                id = "jf-latest-s",
                name = "Fresh Show",
                type = "Series",
                providerIds = mapOf("Tmdb" to "99")
            )
        )
        seerrApi.discoverMoviesHandler = { page, _, _, _, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(results = listOf(movieResult(88, "Fresh Movie", "2026-03-01")))
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.airingTvHandler = { page, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(results = listOf(tvResult(99, "Fresh Show", "2026-02-01")))
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.moviesByGenreHandler = { genreId, page ->
            if (page == 1 && genreId == 35) {
                SeerrDiscoverPageDto(results = listOf(movieResult(501, "Autumn Comedy", "2025-10-01")))
            } else {
                SeerrDiscoverPageDto()
            }
        }

        val november = LocalDate.of(2026, 11, 15)
        val rows = repository.loadHomeRows(
            userId = "u1",
            filterType = null,
            activeProfile = profile,
            today = november
        )

        val cw = rows.first { it.id == "continue_watching" }
        assertEquals("Continue Watching for Prerak", cw.title)

        val seasonal = rows.first { it.id == "seasonal_picks" }
        assertEquals("Cozy Autumn & Thanksgiving Picks", seasonal.title)

        val topMovie = rows.first { it.id == "top10_movies_now" }.items.first { it.tmdbId == 88 }
        assertEquals("Recently Added", topMovie.netflixBadgeLabel)

        val topShow = rows.first { it.id == "top10_tv_now" }.items.first { it.tmdbId == 99 }
        assertEquals("New Season", topShow.netflixBadgeLabel)
    }

    @Test
    fun `december promotes christmas keyword rows near top across home, movies, and tv shows and blends owned titles`() = runTest {
        val profile = com.seerflix.tv.core.model.UserProfile("p1", "Prerak", "u1", "tok")
        val dec6 = LocalDate.of(2026, 12, 6)

        jellyfinApi.libraryItems = listOf(
            JellyfinItemDto(
                id = "jf-elf",
                name = "Elf",
                type = "Movie",
                genres = listOf("Comedy", "Family"),
                providerIds = mapOf("Tmdb" to "10719")
            ),
            JellyfinItemDto(
                id = "jf-selfless",
                name = "Selfless",
                type = "Movie",
                genres = listOf("Sci-Fi"),
                providerIds = mapOf("Tmdb" to "99999")
            ),
            JellyfinItemDto(
                id = "jf-hawkeye",
                name = "Hawkeye",
                type = "Series",
                genres = listOf("Action"),
                providerIds = mapOf("Tmdb" to "88329")
            )
        )
        jellyfinApi.taggedItemsByTag = mapOf(
            "christmas" to listOf(
                JellyfinItemDto(
                    id = "jf-hawkeye",
                    name = "Hawkeye",
                    type = "Series",
                    genres = listOf("Action"),
                    providerIds = mapOf("Tmdb" to "88329")
                )
            )
        )
        seerrApi.keywordSearchHandler = { query ->
            when (query.lowercase()) {
                "christmas" -> com.seerflix.tv.core.network.SeerrKeywordSearchResponseDto(
                    results = listOf(com.seerflix.tv.core.network.SeerrKeywordDto(id = 207317, name = "christmas"))
                )
                "santa claus" -> com.seerflix.tv.core.network.SeerrKeywordSearchResponseDto(
                    results = listOf(com.seerflix.tv.core.network.SeerrKeywordDto(id = 1991, name = "santa claus"))
                )
                else -> com.seerflix.tv.core.network.SeerrKeywordSearchResponseDto()
            }
        }
        seerrApi.keywordMoviesHandler = { keywords, genre, page ->
            if (page != 1) {
                SeerrDiscoverPageDto()
            } else {
                when {
                    keywords == "207317" && genre == null -> SeerrDiscoverPageDto(
                        results = listOf(
                            movieResult(771, "Home Alone", "1990-11-16"),
                            movieResult(772, "The Polar Express", "2004-11-10"),
                            movieResult(773, "Klaus", "2019-11-08"),
                            movieResult(774, "The Grinch", "2018-11-08"),
                            movieResult(775, "A Christmas Story", "1983-11-18"),
                            movieResult(776, "Miracle on 34th Street", "1947-05-02")
                        )
                    )
                    keywords == "207317" && genre == "35" -> SeerrDiscoverPageDto(
                        results = listOf(
                            movieResult(781, "National Lampoon's Christmas Vacation", "1989-12-01"),
                            movieResult(782, "Love Actually", "2003-11-07"),
                            movieResult(783, "Spirited", "2022-11-11"),
                            movieResult(784, "Four Christmases", "2008-11-26"),
                            movieResult(785, "The Holiday", "2006-12-08"),
                            movieResult(786, "Last Christmas", "2019-11-07")
                        )
                    )
                    keywords == "207317" && genre == "10751" -> SeerrDiscoverPageDto(
                        results = listOf(
                            movieResult(791, "Arthur Christmas", "2011-11-11"),
                            movieResult(792, "The Santa Clause", "1994-11-11"),
                            movieResult(793, "Noelle", "2019-11-12"),
                            movieResult(794, "The Muppet Christmas Carol", "1992-12-11"),
                            movieResult(795, "Rudolph the Red-Nosed Reindeer", "1964-12-06"),
                            movieResult(796, "Frosty the Snowman", "1969-12-07")
                        )
                    )
                    else -> SeerrDiscoverPageDto()
                }
            }
        }
        seerrApi.keywordTvHandler = { keywords, _, page ->
            if (page == 1 && keywords == "207317") {
                SeerrDiscoverPageDto(
                    results = listOf(
                        tvResult(881, "Dash & Lily", "2020-11-10"),
                        tvResult(882, "The Santa Clauses", "2022-11-16"),
                        tvResult(883, "Home for Christmas", "2019-12-05")
                    )
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.trendingHandler = {
            SeerrDiscoverPageDto(results = listOf(movieResult(101, "Trending 1", "2026-10-01")))
        }
        seerrApi.discoverMoviesHandler = { page, _, _, _, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(results = listOf(movieResult(102, "Popular 1", "2026-10-01")))
            } else {
                SeerrDiscoverPageDto()
            }
        }

        val homeRows = repository.loadHomeRows(userId = "u1", filterType = null, activeProfile = profile, today = dec6)
        val leadIndex = homeRows.indexOfFirst { it.id == "seasonal_picks" }
        assertTrue(
            "Expected Christmas row near top of Home, got index=$leadIndex in ${homeRows.map { it.id }}",
            leadIndex in 0..3
        )
        val leadRow = homeRows[leadIndex]
        assertEquals("Christmas & Holiday Favorites", leadRow.title)
        assertTrue(
            "Owned Jellyfin Christmas movie Elf should be included",
            leadRow.items.any { it.jellyfinId == "jf-elf" }
        )
        assertTrue(
            "Tagged Jellyfin Christmas series Hawkeye should be included",
            leadRow.items.any { it.jellyfinId == "jf-hawkeye" }
        )
        assertTrue("TMDB keyword movie Home Alone should be included", leadRow.items.any { it.tmdbId == 771 })
        assertTrue(
            "Secondary Christmas rows should be present",
            homeRows.any { it.id == "seasonal_picks_2" } && homeRows.any { it.id == "seasonal_family" }
        )
        assertTrue(
            "Seerr discover must be queried with single numeric TMDB keyword ID 207317",
            seerrApi.keywordDiscoverCalls.any { it[1] == "207317" }
        )
        assertTrue(
            "Must never pass pipe-separated keyword strings to Seerr",
            seerrApi.keywordDiscoverCalls.none { (it[1] as? String)?.contains("|") == true }
        )

        val movieRows = repository.loadHomeRows(
            userId = "u1",
            filterType = MediaType.MOVIE,
            activeProfile = profile,
            today = dec6
        )
        val movieSeasonalIdx = movieRows.indexOfFirst { it.id == "seasonal_picks" }
        assertTrue("Movies tab should promote Christmas row near top", movieSeasonalIdx in 0..3)
        assertTrue(movieRows[movieSeasonalIdx].items.all { it.mediaType == MediaType.MOVIE })

        val tvRows = repository.loadHomeRows(
            userId = "u1",
            filterType = MediaType.SERIES,
            activeProfile = profile,
            today = dec6
        )
        val tvSeasonalIdx = tvRows.indexOfFirst { it.id == "seasonal_picks" }
        assertTrue("TV Shows tab should promote Christmas row near top", tvSeasonalIdx in 0..3)
        assertTrue(tvRows[tvSeasonalIdx].items.all { it.mediaType == MediaType.SERIES })
    }

    @Test
    fun `theater-only movies are excluded from Top 10 and Today's Top Picks while Digital and DVD rows surface home releases`() = runTest {
        seerrApi.discoverMoviesHandler = { page, _, _, _, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(
                    results = listOf(
                        movieResult(301, "In Theaters Only", "2026-03-20", popularity = 500.0),
                        movieResult(302, "Just Hit Digital", "2026-02-10", popularity = 300.0),
                        movieResult(303, "Coming to Digital Next Week", "2026-02-20", popularity = 400.0),
                        movieResult(304, "Coming to DVD Next Month", "2026-01-15", popularity = 200.0)
                    )
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.trendingHandler = {
            SeerrDiscoverPageDto(
                results = listOf(
                    movieResult(301, "In Theaters Only", "2026-03-20"),
                    movieResult(302, "Just Hit Digital", "2026-02-10")
                )
            )
        }
        seerrApi.movieDetailsHandler = { id ->
            when (id) {
                301 -> movieDetailsWithReleases(
                    301,
                    "In Theaters Only",
                    "2026-03-20",
                    listOf(3 to "2026-03-20T00:00:00.000Z")
                )
                302 -> movieDetailsWithReleases(
                    302, "Just Hit Digital", "2026-02-10",
                    listOf(3 to "2026-02-10T00:00:00.000Z", 4 to "2026-03-25T00:00:00.000Z")
                )
                303 -> movieDetailsWithReleases(
                    303, "Coming to Digital Next Week", "2026-02-20",
                    listOf(3 to "2026-02-20T00:00:00.000Z", 4 to "2026-04-08T00:00:00.000Z")
                )
                304 -> movieDetailsWithReleases(
                    304, "Coming to DVD Next Month", "2026-01-15",
                    listOf(3 to "2026-01-15T00:00:00.000Z", 5 to "2026-05-05T00:00:00.000Z")
                )
                else -> SeerrMovieDetailsDto(id = id, title = "Movie $id")
            }
        }

        val rows = repository.loadHomeRows(userId = "u1", filterType = MediaType.MOVIE, today = fixedToday)

        val top10 = rows.first { it.id == "top10_movies_now" }
        assertEquals(listOf("Just Hit Digital"), top10.items.map { it.title })

        val topPicks = rows.first { it.id == "todays_top_picks" }
        assertEquals(listOf("Just Hit Digital"), topPicks.items.map { it.title })

        val newDigital = rows.first { it.id == "new_on_digital" }
        assertEquals("New on Digital & Streaming", newDigital.title)
        assertEquals(listOf("Just Hit Digital"), newDigital.items.map { it.title })
        assertNull(newDigital.items.first().netflixBadgeLabel)

        val comingHome = rows.first { it.id == "coming_to_streaming_dvd" }
        assertEquals("Coming Soon to Streaming & DVD", comingHome.title)
        assertEquals(
            listOf("Coming to Digital Next Week", "Coming to DVD Next Month"),
            comingHome.items.map { it.title }
        )
        assertEquals("Digital • In 7 days", comingHome.items[0].upcomingBadgeLabel)
        assertEquals("DVD / Blu-ray • May 5", comingHome.items[1].upcomingBadgeLabel)
        assertFalse(comingHome.items.any { it.title == "In Theaters Only" })
    }

    @Test
    fun `recently added badges and rows only include titles on the user's Jellyfin server`() = runTest {
        jellyfinApi.latestItems = listOf(
            JellyfinItemDto(id = "jf-m1", name = "Server Movie", type = "Movie", providerIds = mapOf("Tmdb" to "601")),
            JellyfinItemDto(id = "jf-s1", name = "Server Show", type = "Series", providerIds = mapOf("Tmdb" to "701"))
        )
        jellyfinApi.libraryItems = jellyfinApi.latestItems

        seerrApi.discoverMoviesHandler = { page, _, _, _, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(
                    results = listOf(
                        movieResult(601, "Server Movie", "2026-03-10", popularity = 400.0),
                        movieResult(602, "Not On Server Digital Movie", "2026-03-15", popularity = 500.0)
                    )
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }
        seerrApi.movieDetailsHandler = { id ->
            when (id) {
                601 -> movieDetailsWithReleases(
                    601,
                    "Server Movie",
                    "2026-03-10",
                    listOf(4 to "2026-03-20T00:00:00.000Z")
                )
                602 -> movieDetailsWithReleases(
                    602,
                    "Not On Server Digital Movie",
                    "2026-03-15",
                    listOf(4 to "2026-03-22T00:00:00.000Z")
                )
                else -> SeerrMovieDetailsDto(id = id, title = "Movie $id")
            }
        }
        seerrApi.airingTvHandler = { page, _, _ ->
            if (page == 1) {
                SeerrDiscoverPageDto(
                    results = listOf(
                        tvResult(701, "Server Show", "2026-03-01"),
                        tvResult(702, "Not On Server Premiere", "2026-03-15")
                    )
                )
            } else {
                SeerrDiscoverPageDto()
            }
        }

        // Home: only the server movie gets "Recently Added"; the requestable digital movie does not.
        val homeRows = repository.loadHomeRows(userId = "u1", filterType = null, today = fixedToday)
        assertEquals("Movie,Series", jellyfinApi.lastLatestIncludeItemTypes)
        val homeDigital = homeRows.first { it.id == "new_on_digital" }
        assertEquals("Recently Added", homeDigital.items.first { it.tmdbId == 601 }.netflixBadgeLabel)
        assertNull(homeDigital.items.first { it.tmdbId == 602 }.netflixBadgeLabel)

        // New & Popular: same rule applies to np_new_on_digital.
        val npRows = repository.loadNewAndPopular(userId = "u1", today = fixedToday)
        val npDigital = npRows.first { it.id == "np_new_on_digital" }
        assertEquals("Recently Added", npDigital.items.first { it.tmdbId == 601 }.netflixBadgeLabel)
        assertNull(npDigital.items.first { it.tmdbId == 602 }.netflixBadgeLabel)

        // Movies tab requests Movie-only latest items.
        repository.loadHomeRows(userId = "u1", filterType = MediaType.MOVIE, today = fixedToday)
        assertEquals("Movie", jellyfinApi.lastLatestIncludeItemTypes)

        // TV Shows tab: "recently_added" ("New on Lumen") only contains server shows,
        // and non-server TV premieres do not get a "New Season" badge.
        val tvRows = repository.loadHomeRows(userId = "u1", filterType = MediaType.SERIES, today = fixedToday)
        assertEquals("Series", jellyfinApi.lastLatestIncludeItemTypes)
        val tvRecentlyAdded = tvRows.first { it.id == "recently_added" }
        assertEquals(listOf("Server Show"), tvRecentlyAdded.items.map { it.title })
        val topTv = tvRows.first { it.id == "top10_tv_now" }
        assertEquals("New Season", topTv.items.first { it.tmdbId == 701 }.netflixBadgeLabel)
        assertNull(topTv.items.first { it.tmdbId == 702 }.netflixBadgeLabel)
    }

    // ---- Personalized discovery (0.9.8) ----

    private fun ownedMovie(id: String, tmdb: Int, genres: List<String>, played: Boolean = false) = JellyfinItemDto(
        id = id,
        name = "Owned $tmdb",
        type = "Movie",
        genres = genres,
        communityRating = 7.5,
        providerIds = mapOf("Tmdb" to tmdb.toString()),
        userData = com.seerflix.tv.core.network.JellyfinUserDataDto(
            played = played,
            lastPlayedDate = if (played) "2026-03-30T20:00:00Z" else null
        )
    )

    @Test
    fun `top picks merge every watched title and ratings reshape Home`() = runTest {
        val first = ownedMovie("jf1", 1, listOf("Action"), played = true)
        val second = ownedMovie("jf2", 2, listOf("Action"), played = true)
        val ownedRec = ownedMovie("jf60", 60, listOf("Action"))
        jellyfinApi.libraryItems = listOf(first, second, ownedRec)
        jellyfinApi.playedItems = listOf(first, second)
        seerrApi.movieRecommendations = mapOf(
            1 to (listOf(50) + (10..15)).map { movieResult(it, "Rec $it", "2020-01-01") },
            2 to (listOf(50, 60) + (20..25)).map { movieResult(it, "Rec $it", "2020-01-01") }
        )
        val profile = com.seerflix.tv.core.model.UserProfile(
            id = "p1",
            name = "Alex",
            jellyfinUserId = "u1",
            jellyfinToken = "t"
        )

        val rows = repository.loadHomeRows(userId = "u1", activeProfile = profile, today = fixedToday)

        val picks = rows.first { it.id == "todays_top_picks" }
        assertEquals("Top Picks for Alex", picks.title)
        // Recommended by both watched titles: ranked first. Seeds are never recommended back.
        assertEquals(50, picks.items.first().tmdbId)
        assertFalse(picks.items.any { it.tmdbId == 1 || it.tmdbId == 2 })
        val because = rows.filter { it.id.startsWith("because_you_watched") }
        assertEquals(2, because.size)
        assertTrue(because.all { it.title.startsWith("Because you watched Owned ") })

        // Thumbs down: gone from every row. Thumbs up on an owned title is mirrored to Jellyfin.
        repository.rateTitle("u1", picks.items.first(), TasteRating.DISLIKE).getOrThrow()
        repository.rateTitle(
            "u1",
            movieResult(60, "Rec 60", "2020-01-01").let {
                com.seerflix.tv.core.model.UnifiedMediaItem(
                    id = "tmdb_60",
                    tmdbId = 60,
                    mediaType = MediaType.MOVIE,
                    title = "Rec 60"
                )
            },
            TasteRating.LIKE
        ).getOrThrow()
        assertEquals(true, jellyfinApi.ratedItems["jf60"])

        val after = repository.loadHomeRows(userId = "u1", activeProfile = profile, today = fixedToday)
        assertFalse(after.flatMap { it.items }.any { it.tmdbId == 50 })
        assertEquals(
            TasteRating.LIKE,
            repository.ratingFor(
                "u1",
                com.seerflix.tv.core.model.UnifiedMediaItem(
                    id = "jf60",
                    jellyfinId = "jf60",
                    mediaType = MediaType.MOVIE,
                    title = "x"
                )
            )
        )

        // "Not interested" hides a title too.
        val target = after.first { it.id == "todays_top_picks" }.items.first()
        repository.setNotInterested("u1", target, true).getOrThrow()
        val hidden = repository.loadHomeRows(userId = "u1", activeProfile = profile, today = fixedToday)
        assertFalse(hidden.filter { it.id != "my_list" }.flatMap { it.items }.any { it.id == target.id })
    }

    @Test
    fun `library rows surface unwatched titles from the index`() = runTest {
        jellyfinApi.libraryItems = (1..8).map { ownedMovie("jf$it", 100 + it, listOf("Drama")) }

        val rows = repository.loadHomeRows(userId = "u1", today = fixedToday)

        val unwatched = rows.first { it.id == "unwatched_in_library" }
        assertEquals(8, unwatched.items.size)
        assertTrue(unwatched.items.all { it.jellyfinId != null && !it.isWatched })
    }

    private fun movieDetailsWithReleases(
        id: Int,
        title: String,
        releaseDate: String,
        typedDates: List<Pair<Int, String>>
    ) = SeerrMovieDetailsDto(
        id = id,
        title = title,
        releaseDate = releaseDate,
        releases = com.seerflix.tv.core.network.SeerrReleasesDto(
            results = listOf(
                com.seerflix.tv.core.network.SeerrReleaseCountryDto(
                    countryCode = "US",
                    releaseDates = typedDates.map { (type, iso) ->
                        com.seerflix.tv.core.network.SeerrReleaseDateDto(releaseDate = iso, type = type)
                    }
                )
            )
        )
    )

    private fun movieResult(
        id: Int,
        title: String,
        releaseDate: String,
        hdStatusCode: Int? = null,
        popularity: Double? = null
    ) = SeerrMediaResultDto(
        id = id,
        mediaType = "movie",
        title = title,
        releaseDate = releaseDate,
        popularity = popularity,
        mediaInfo = hdStatusCode?.let { SeerrMediaInfoDto(status = it) }
    )

    private fun tvResult(
        id: Int,
        name: String,
        firstAirDate: String,
        hdStatusCode: Int? = null,
        popularity: Double? = null
    ) = SeerrMediaResultDto(
        id = id,
        mediaType = "tv",
        name = name,
        firstAirDate = firstAirDate,
        popularity = popularity,
        mediaInfo = hdStatusCode?.let { SeerrMediaInfoDto(status = it) }
    )

    private class FakeJellyfinApi : JellyfinApi {
        var libraryItems: List<JellyfinItemDto> = emptyList()

        @Volatile var indexFetchCount = 0

        @Volatile var overviewBackfillCalls = 0

        @Volatile var lastIndexFields: String? = null

        @Volatile var indexFetchDelayMs = 0L

        @Volatile var failIndexFetch = false
        var resumeItems: List<JellyfinItemDto> = emptyList()
        var latestItems: List<JellyfinItemDto> = emptyList()

        @Volatile var lastLatestIncludeItemTypes: String? = null
        var favoriteItems: List<JellyfinItemDto> = emptyList()
        var playedItems: List<JellyfinItemDto> = emptyList()
        var collections: List<JellyfinItemDto> = emptyList()
        val collectionItemsMap: MutableMap<String, List<JellyfinItemDto>> = mutableMapOf()
        var upcomingEpisodes: List<JellyfinItemDto> = emptyList()
        var searchResults: List<JellyfinItemDto> = emptyList()
        var nextUpItems: List<JellyfinItemDto> = emptyList()
        var episodesBySeason: Map<Int, List<JellyfinItemDto>> = emptyMap()
        var remoteSubtitles: List<JellyfinRemoteSubtitleDto> = emptyList()

        override suspend fun getPublicSystemInfo() = JellyfinPublicSystemInfo()
        override suspend fun getPublicUsers(): List<JellyfinUserDto> = emptyList()
        override suspend fun getUser(userId: String) = JellyfinUserDto(userId, "User")
        override suspend fun authenticateByName(body: JellyfinAuthRequest) =
            JellyfinAuthResult(JellyfinUserDto("u1", "User"), "tok")
        override suspend fun initiateQuickConnect() = JellyfinQuickConnectState("s", "c", false)
        override suspend fun checkQuickConnect(secret: String) = JellyfinQuickConnectState(secret, "c", false)
        override suspend fun authenticateWithQuickConnect(body: JellyfinQuickConnectAuthRequest) =
            JellyfinAuthResult(JellyfinUserDto("u1", "User"), "tok")

        override suspend fun getResumeItems(userId: String, limit: Int, fields: String, mediaTypes: String) =
            JellyfinItemsResponse(resumeItems, resumeItems.size)

        override suspend fun getLatestItems(
            userId: String,
            limit: Int,
            includeItemTypes: String,
            fields: String
        ): List<JellyfinItemDto> {
            lastLatestIncludeItemTypes = includeItemTypes
            return latestItems
        }

        override suspend fun getUserViews(userId: String) = JellyfinItemsResponse()

        var taggedItemsByTag: Map<String, List<JellyfinItemDto>> = emptyMap()

        override suspend fun getLibraryItems(
            userId: String,
            recursive: Boolean,
            includeItemTypes: String,
            fields: String,
            sortBy: String,
            sortOrder: String,
            limit: Int,
            parentId: String?,
            maxOfficialRating: String?,
            startIndex: Int?,
            ids: String?,
            enableImages: Boolean?,
            imageTypeLimit: Int?,
            enableImageTypes: String?,
            enableUserData: Boolean?,
            enableTotalRecordCount: Boolean?,
            tags: String?
        ): JellyfinItemsResponse {
            if (ids != null) {
                overviewBackfillCalls++
                val wanted = ids.split(",").toSet()
                val hits = libraryItems.filter { it.id in wanted }
                return JellyfinItemsResponse(hits, hits.size)
            }
            if (tags != null) {
                val allowedTypes = includeItemTypes.split(",").map { it.trim().lowercase() }.toSet()
                val hits = tags.split("|", ",")
                    .flatMap { tag -> taggedItemsByTag[tag.trim().lowercase()].orEmpty() }
                    .filter { it.type.lowercase() in allowedTypes }
                    .distinctBy { it.id }
                return JellyfinItemsResponse(hits, hits.size)
            }
            if (parentId == null) {
                indexFetchCount++
                lastIndexFields = fields
                if (indexFetchDelayMs > 0) kotlinx.coroutines.delay(indexFetchDelayMs)
                if (failIndexFetch) throw java.io.IOException("offline")
            }
            // Page like a real server. With EnableTotalRecordCount=false Jellyfin reports the
            // page size as TotalRecordCount, which once made the index stop after one page.
            val from = (startIndex ?: 0).coerceAtMost(libraryItems.size)
            val page = libraryItems.subList(from, (from + limit).coerceAtMost(libraryItems.size))
            val total = if (enableTotalRecordCount == false) page.size else libraryItems.size
            return JellyfinItemsResponse(page, total)
        }

        override suspend fun getFavoriteItems(
            userId: String,
            filters: String,
            recursive: Boolean,
            includeItemTypes: String,
            fields: String,
            limit: Int
        ) = JellyfinItemsResponse(favoriteItems, favoriteItems.size)

        override suspend fun getPlayedItems(
            userId: String,
            filters: String,
            recursive: Boolean,
            includeItemTypes: String,
            fields: String,
            sortBy: String,
            sortOrder: String,
            limit: Int
        ) = JellyfinItemsResponse(playedItems, playedItems.size)

        val ratedItems = mutableMapOf<String, Boolean?>()
        override suspend fun updateUserItemRating(
            userId: String,
            itemId: String,
            likes: Boolean
        ) { ratedItems[itemId] = likes }
        override suspend fun deleteUserItemRating(userId: String, itemId: String) { ratedItems[itemId] = null }
        var serverUsers: List<JellyfinUserDto> = emptyList()
        override suspend fun getUsers(): List<JellyfinUserDto> = serverUsers
        var playedByUser: Map<String, List<JellyfinItemDto>> = emptyMap()
        override suspend fun getRecentlyPlayedForUser(
            userToken: String?,
            userId: String,
            filters: String,
            recursive: Boolean,
            includeItemTypes: String,
            fields: String,
            sortBy: String,
            sortOrder: String,
            limit: Int,
            enableImages: Boolean,
            enableTotalRecordCount: Boolean
        ) = JellyfinItemsResponse(playedByUser[userId].orEmpty(), playedByUser[userId].orEmpty().size)
        override suspend fun addFavorite(userId: String, itemId: String) = Unit
        override suspend fun removeFavorite(userId: String, itemId: String) = Unit
        override suspend fun updateUserData(userId: String, itemId: String, body: JellyfinUpdateUserDataRequest) = Unit
        override suspend fun markPlayed(userId: String, itemId: String) = Unit
        override suspend fun markUnplayed(userId: String, itemId: String) = Unit
        override suspend fun searchItems(
            userId: String,
            searchTerm: String,
            recursive: Boolean,
            includeItemTypes: String,
            fields: String,
            limit: Int
        ) = JellyfinItemsResponse(searchResults, searchResults.size)
        override suspend fun getItemDetails(userId: String, itemId: String, fields: String) =
            libraryItems.first { it.id == itemId }
        override suspend fun getSpecialFeatures(itemId: String, userId: String): List<JellyfinItemDto> = emptyList()
        override suspend fun getSeasons(seriesId: String, userId: String, fields: String) = JellyfinItemsResponse()
        override suspend fun getEpisodes(
            seriesId: String,
            userId: String,
            seasonId: String?,
            fields: String,
            isMissing: Boolean?
        ) =
            JellyfinItemsResponse()
        override suspend fun getSimilarItems(itemId: String, userId: String, limit: Int, fields: String) =
            JellyfinItemsResponse()
        override suspend fun getLocalTrailers(itemId: String, userId: String): List<JellyfinItemDto> = emptyList()
        override suspend fun getPlaybackInfo(itemId: String, userId: String, body: JellyfinPlaybackInfoRequest) =
            JellyfinPlaybackInfoResponse()
        override suspend fun getMediaSegments(itemId: String) = JellyfinMediaSegmentsResponse()
        override suspend fun getCollections(
            userId: String,
            recursive: Boolean,
            includeItemTypes: String,
            fields: String,
            sortBy: String,
            sortOrder: String,
            limit: Int
        ) = JellyfinItemsResponse(collections, collections.size)
        override suspend fun getCollectionItems(
            userId: String,
            parentId: String,
            recursive: Boolean,
            fields: String,
            sortBy: String,
            sortOrder: String,
            limit: Int
        ) = JellyfinItemsResponse(collectionItemsMap[parentId].orEmpty(), collectionItemsMap[parentId]?.size ?: 0)
        override suspend fun getUpcomingEpisodes(userId: String, limit: Int, fields: String) =
            JellyfinItemsResponse(upcomingEpisodes, upcomingEpisodes.size)
        override suspend fun searchRemoteSubtitles(itemId: String, language: String) = remoteSubtitles
        override suspend fun downloadRemoteSubtitle(itemId: String, subtitleId: String) = Unit
        override suspend fun getLiveTvChannels(
            userId: String,
            fields: String,
            addCurrentProgram: Boolean,
            enableFavoriteSorting: Boolean?
        ) = JellyfinItemsResponse()
        override suspend fun getLiveTvPrograms(
            userId: String,
            hasAired: Boolean,
            limit: Int,
            startIndex: Int?,
            fields: String,
            minEndDate: String?,
            maxStartDate: String?,
            sortBy: String?,
            enableTotalRecordCount: Boolean?
        ) = JellyfinItemsResponse()
        override suspend fun getSyncPlayGroups(): List<com.seerflix.tv.core.network.JellyfinSyncPlayGroupDto> = emptyList()
        override suspend fun createSyncPlayGroup(
            body: com.seerflix.tv.core.network.JellyfinCreateSyncPlayRequest
        ) = Unit
        override suspend fun joinSyncPlayGroup(body: com.seerflix.tv.core.network.JellyfinJoinSyncPlayRequest) = Unit
        override suspend fun leaveSyncPlayGroup() = Unit

        // 0.7 endpoints (unused by these tests)
        override suspend fun postSessionCapabilities(
            body: com.seerflix.tv.core.network.JellyfinSessionCapabilitiesRequest
        ) = Unit
        override suspend fun getUtcTime() = com.seerflix.tv.core.network.JellyfinUtcTimeResponse()
        override suspend fun syncPlaySetNewQueue(
            body: com.seerflix.tv.core.network.JellyfinSyncPlayNewQueueRequest
        ) = Unit
        override suspend fun syncPlayReady(body: com.seerflix.tv.core.network.JellyfinSyncPlayBufferingRequest) = Unit
        override suspend fun syncPlayBuffering(
            body: com.seerflix.tv.core.network.JellyfinSyncPlayBufferingRequest
        ) = Unit
        override suspend fun syncPlayPing(body: com.seerflix.tv.core.network.JellyfinSyncPlayPingRequest) = Unit
        override suspend fun syncPlayStop() = Unit
        override suspend fun uploadClientLog(
            body: okhttp3.RequestBody
        ) = com.seerflix.tv.core.network.JellyfinClientLogResponse(
            "test.log"
        )
        override suspend fun browseItems(
            userId: String,
            parentId: String?,
            includeItemTypes: String,
            recursive: Boolean,
            sortBy: String,
            sortOrder: String,
            filters: String?,
            genres: String?,
            years: String?,
            nameStartsWith: String?,
            nameLessThan: String?,
            maxOfficialRating: String?,
            startIndex: Int,
            limit: Int,
            fields: String,
            imageTypeLimit: Int,
            enableImageTypes: String,
            enableTotalRecordCount: Boolean
        ) = com.seerflix.tv.core.network.JellyfinItemsResponse()
        override suspend fun getGenres(userId: String, parentId: String?, includeItemTypes: String, sortBy: String) =
            com.seerflix.tv.core.network.JellyfinItemsResponse()
        override suspend fun syncPlayPause() = Unit
        override suspend fun syncPlayUnpause() = Unit
        override suspend fun syncPlaySeek(body: com.seerflix.tv.core.network.JellyfinSeekSyncPlayRequest) = Unit
        override suspend fun reportPlaybackStart(body: JellyfinPlaybackProgressRequest) = Unit
        override suspend fun reportPlaybackProgress(body: JellyfinPlaybackProgressRequest) = Unit
        override suspend fun reportPlaybackStopped(body: JellyfinPlaybackProgressRequest) = Unit
        override suspend fun getEpisodesBySeasonNumber(
            seriesId: String,
            userId: String,
            season: Int?,
            fields: String?,
            enableImages: Boolean?,
            isMissing: Boolean?
        ) =
            episodesBySeason[season].orEmpty().let { JellyfinItemsResponse(it, it.size) }
        override suspend fun logout() = Unit
        override suspend fun getEpisodesLite(
            seriesId: String,
            userId: String,
            seasonId: String?,
            startItemId: String?,
            limit: Int?,
            fields: String?,
            enableImages: Boolean,
            isMissing: Boolean?
        ) = JellyfinItemsResponse()
        override suspend fun getResumeItemsLite(
            userId: String,
            parentId: String?,
            limit: Int,
            mediaTypes: String,
            enableImages: Boolean
        ) = JellyfinItemsResponse()
        override suspend fun getNextUp(
            userId: String,
            limit: Int,
            fields: String,
            enableRewatching: Boolean,
            disableFirstEpisode: Boolean,
            nextUpDateCutoff: String?,
            seriesId: String?
        ) =
            JellyfinItemsResponse(nextUpItems, nextUpItems.size)
        override suspend fun getPlaylists(
            userId: String,
            recursive: Boolean,
            includeItemTypes: String,
            fields: String,
            sortBy: String,
            sortOrder: String,
            limit: Int
        ) = JellyfinItemsResponse()
        override suspend fun getPlaylistItems(
            playlistId: String,
            userId: String,
            fields: String,
            limit: Int
        ) = JellyfinItemsResponse()
        override suspend fun createPlaylist(
            body: com.seerflix.tv.core.network.JellyfinCreatePlaylistRequest
        ) = com.seerflix.tv.core.network.JellyfinCreatePlaylistResponse(
            "pl-1"
        )
        override suspend fun addItemsToPlaylist(playlistId: String, ids: String, userId: String) = Unit
        override suspend fun removeItemsFromPlaylist(playlistId: String, entryIds: String) = Unit
        override suspend fun getPersons(searchTerm: String, limit: Int, fields: String) = JellyfinItemsResponse()
        override suspend fun getItemsByPerson(
            userId: String,
            personIds: String,
            recursive: Boolean,
            includeItemTypes: String,
            fields: String,
            sortBy: String,
            sortOrder: String,
            limit: Int
        ) = JellyfinItemsResponse()
        override suspend fun deleteItem(itemId: String) = Unit
        override suspend fun getIntros(userId: String, itemId: String) = JellyfinItemsResponse()
        override suspend fun getThemeSongs(
            itemId: String,
            userId: String,
            inheritFromParent: Boolean
        ) = JellyfinItemsResponse()
    }

    private class FakeSeerrApi : SeerrApi {
        var discoverMoviesHandler: (Int, String?, String?, String?, String?, Int?) -> SeerrDiscoverPageDto =
            { _, _, _, _, _, _ -> SeerrDiscoverPageDto() }
        var discoverTvHandler: (Int, String?, String?, String?, String?, Int?) -> SeerrDiscoverPageDto =
            { _, _, _, _, _, _ -> SeerrDiscoverPageDto() }
        var streamingMoviesHandler: (String, Int) -> SeerrDiscoverPageDto = { _, _ -> SeerrDiscoverPageDto() }
        var streamingTvHandler: (String, Int) -> SeerrDiscoverPageDto = { _, _ -> SeerrDiscoverPageDto() }
        var upcomingTvHandler: (Int) -> SeerrDiscoverPageDto = { SeerrDiscoverPageDto() }

        /** `/discover/tv` with a TMDB status (Top 10 TV Airing Now): (page, firstAirDateLte, status). */
        var airingTvHandler: (Int, String?, String?) -> SeerrDiscoverPageDto = { _, _, _ -> SeerrDiscoverPageDto() }
        var trendingHandler: () -> SeerrDiscoverPageDto = { SeerrDiscoverPageDto() }

        /** (type, genre, release-date upper bound, min votes) for every genre discover call. */
        val genreDiscoverCalls = mutableListOf<List<Any?>>()
        val movieDetailsRequested = mutableListOf<Int>()
        var moviesByGenreHandler: (Int, Int) -> SeerrDiscoverPageDto = { _, _ -> SeerrDiscoverPageDto() }
        var tvByGenreHandler: (Int, Int) -> SeerrDiscoverPageDto = { _, _ -> SeerrDiscoverPageDto() }
        var movieDetailsHandler: (Int) -> SeerrMovieDetailsDto = { id ->
            SeerrMovieDetailsDto(
                id = id,
                title = "Movie $id"
            )
        }
        var tvDetailsHandler: (Int) -> SeerrTvDetailsDto = { id -> SeerrTvDetailsDto(id = id, name = "Show $id") }
        var collectionDetailsHandler: (Int) -> SeerrCollectionDetailsDto = { id ->
            SeerrCollectionDetailsDto(
                id = id,
                name = "Collection $id"
            )
        }

        /** (type, keywords, genre, page) recorded for every keyword-scoped discover call. */
        val keywordDiscoverCalls = mutableListOf<List<Any?>>()
        var keywordMoviesHandler: (String, String?, Int) -> SeerrDiscoverPageDto = { _, _, _ -> SeerrDiscoverPageDto() }
        var keywordTvHandler: (String, String?, Int) -> SeerrDiscoverPageDto = { _, _, _ -> SeerrDiscoverPageDto() }
        var keywordSearchHandler: (String) -> com.seerflix.tv.core.network.SeerrKeywordSearchResponseDto =
            { com.seerflix.tv.core.network.SeerrKeywordSearchResponseDto() }
        val createdRequests = mutableListOf<SeerrCreateRequestBody>()
        var searchHandler: (String) -> SeerrDiscoverPageDto = { SeerrDiscoverPageDto() }
        var seasonDetailsHandler: (Int, Int) -> SeerrSeasonDetailDto = { _, n ->
            SeerrSeasonDetailDto(
                seasonNumber = n
            )
        }

        override suspend fun getStatus() = SeerrStatusDto()
        override suspend fun getMe() = SeerrUserDto(1)
        override suspend fun getMeFromSession() = SeerrUserDto(1)
        override suspend fun listUsers(take: Int, skip: Int) = com.seerflix.tv.core.network.SeerrUserListResponseDto()
        override suspend fun loginWithJellyfin(body: SeerrJellyfinLoginRequest) = SeerrUserDto(1)
        override suspend fun initiateQuickConnect() = SeerrQuickConnectInitiateResponse("c", "s")
        override suspend fun checkQuickConnect(secret: String) = SeerrQuickConnectCheckResponse(false)
        override suspend fun authenticateQuickConnect(body: SeerrQuickConnectAuthRequest) = SeerrUserDto(1)
        override suspend fun getTrending(page: Int, language: String) = trendingHandler()

        override suspend fun getDiscoverMovies(
            page: Int,
            language: String,
            sortBy: String?,
            genre: String?,
            primaryReleaseDateGte: String?,
            primaryReleaseDateLte: String?,
            voteAverageGte: Double?,
            voteCountGte: Int?,
            withRuntimeLte: Int?,
            watchRegion: String?,
            watchProviders: String?,
            keywords: String?,
            excludeKeywords: String?
        ) = when {
            watchProviders != null -> streamingMoviesHandler(watchProviders, page)
            keywords != null -> {
                keywordDiscoverCalls += listOf("movie", keywords, genre, page)
                keywordMoviesHandler(keywords, genre, page)
            }
            genre != null -> {
                genreDiscoverCalls += listOf("movie", genre, primaryReleaseDateLte, voteCountGte)
                genre.substringBefore(",").toIntOrNull()?.let { moviesByGenreHandler(it, page) }
                    ?: SeerrDiscoverPageDto()
            }
            else -> discoverMoviesHandler(
                page,
                sortBy,
                genre,
                primaryReleaseDateGte,
                primaryReleaseDateLte,
                voteCountGte
            )
        }

        override suspend fun getDiscoverTv(
            page: Int,
            language: String,
            sortBy: String?,
            genre: String?,
            firstAirDateGte: String?,
            firstAirDateLte: String?,
            voteAverageGte: Double?,
            voteCountGte: Int?,
            withRuntimeLte: Int?,
            status: String?,
            watchRegion: String?,
            watchProviders: String?,
            keywords: String?,
            excludeKeywords: String?
        ) = when {
            watchProviders != null -> streamingTvHandler(watchProviders, page)
            keywords != null -> {
                keywordDiscoverCalls += listOf("tv", keywords, genre, page)
                keywordTvHandler(keywords, genre, page)
            }
            genre != null -> {
                genreDiscoverCalls += listOf("tv", genre, firstAirDateLte, voteCountGte)
                genre.substringBefore(",").toIntOrNull()?.let { tvByGenreHandler(it, page) } ?: SeerrDiscoverPageDto()
            }
            status != null -> airingTvHandler(page, firstAirDateLte, status)
            else -> discoverTvHandler(page, sortBy, genre, firstAirDateGte, firstAirDateLte, voteCountGte)
        }

        override suspend fun getUpcomingMovies(page: Int, language: String) = SeerrDiscoverPageDto()
        override suspend fun getUpcomingTv(page: Int, language: String) = upcomingTvHandler(page)

        // The genre endpoints have no release-date bound; Top 10 rows must not use them.
        override suspend fun getMoviesByGenre(genreId: Int, page: Int, language: String): SeerrDiscoverPageDto =
            throw AssertionError("undated genre endpoint used")
        override suspend fun getTvByGenre(genreId: Int, page: Int, language: String): SeerrDiscoverPageDto =
            throw AssertionError("undated genre endpoint used")
        override suspend fun getMovieDetails(movieId: Int, language: String): SeerrMovieDetailsDto {
            movieDetailsRequested += movieId
            return movieDetailsHandler(movieId)
        }
        override suspend fun getTvDetails(tvId: Int, language: String) = tvDetailsHandler(tvId)
        override suspend fun getTvSeasonDetails(tvId: Int, seasonNumber: Int, language: String) =
            seasonDetailsHandler(tvId, seasonNumber)
        override suspend fun getCollectionDetails(collectionId: Int, language: String) =
            collectionDetailsHandler(collectionId)
        var movieRecommendations: Map<Int, List<SeerrMediaResultDto>> = emptyMap()
        override suspend fun getMovieRecommendations(movieId: Int, page: Int, language: String) =
            SeerrDiscoverPageDto(results = movieRecommendations[movieId].orEmpty())
        override suspend fun getTvRecommendations(tvId: Int, page: Int, language: String) = SeerrDiscoverPageDto()
        override suspend fun search(query: String, page: Int, language: String) = searchHandler(query)
        override suspend fun searchKeywords(query: String, page: Int) = keywordSearchHandler(query)
        override suspend fun getPersonDetails(personId: Int, language: String) =
            SeerrPersonDetailsDto(id = personId, name = "Person $personId")
        override suspend fun getPersonCredits(personId: Int, language: String) = SeerrPersonCreditsDto()
        override suspend fun createRequest(body: SeerrCreateRequestBody): SeerrRequestSummaryDto {
            createdRequests += body
            return SeerrRequestSummaryDto(id = 1, status = 1, is4k = body.is4k)
        }
        override suspend fun approveRequest(requestId: Int) = SeerrRequestSummaryDto(id = requestId, status = 2)
        override suspend fun declineRequest(requestId: Int) = SeerrRequestSummaryDto(id = requestId, status = 3)
        override suspend fun getRequests(take: Int, skip: Int, filter: String, sort: String) = SeerrRequestsPageDto()
        override suspend fun deleteRequest(requestId: Int) = Unit
        override suspend fun createIssue(body: com.seerflix.tv.core.network.SeerrCreateIssueBody) = Unit
        override suspend fun getIssues(take: Int, skip: Int, filter: String, sort: String) =
            com.seerflix.tv.core.network.SeerrIssuesPageDto()
        override suspend fun resolveIssue(issueId: Int) =
            com.seerflix.tv.core.network.SeerrIssueDto(id = issueId, status = 2)
        override suspend fun reopenIssue(issueId: Int) =
            com.seerflix.tv.core.network.SeerrIssueDto(id = issueId, status = 1)
        override suspend fun getRadarrServers(): List<SeerrArrServerDto> = emptyList()
        override suspend fun getRadarrServerDetails(
            serverId: Int
        ) = com.seerflix.tv.core.network.SeerrArrServerDetailsResponseDto()
        override suspend fun getSonarrServers(): List<SeerrArrServerDto> = emptyList()
        override suspend fun getSonarrServerDetails(
            serverId: Int
        ) = com.seerflix.tv.core.network.SeerrArrServerDetailsResponseDto()
    }
}
