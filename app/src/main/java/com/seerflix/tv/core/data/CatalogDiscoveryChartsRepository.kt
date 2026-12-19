package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate
import java.util.Locale

private const val MOVIE_CHART_DAYS = 90L
private const val CHART_BATCH = 12
private const val CHART_MAX_BATCHES = 3
private const val TMDB_STATUS_RETURNING = "0"
private const val GENRE_MIN_VOTES_MOVIE = 25
private const val GENRE_MIN_VOTES_TV = 10
private const val CHART_MIN_VOTES = 10
private const val GEM_MOVIE_VOTES = 200
private const val GEM_MOVIE_RATING = 7.6
private const val GEM_TV_VOTES = 150
private const val GEM_TV_RATING = 7.7

internal class CatalogLibraryBridge(
    val jellyfinApi: JellyfinApi,
    val gateway: JellyfinCatalogGateway,
    val library: JellyfinLibraryIndexRepository,
    val itemMapper: CatalogItemMapper,
    val prefs: SessionPreferences
) {
    val isSeerrEnabled: Boolean
        get() = prefs.isSeerrConfigured

    val metaLang: String
        get() = prefs.cachedMetadataLanguage.ifBlank { "en" }

    val watchRegion: String
        get() = Locale.getDefault().country
            .takeIf { it.length == 2 && it.all(Char::isLetter) }
            ?.uppercase(Locale.US)
            ?: "US"
}

internal class DiscoveryChartsContext(
    val seerrApi: SeerrApi,
    val charts: SeerrChartProvider,
    val traktCharts: TraktCharts?,
    val bridge: CatalogLibraryBridge
)

internal class CatalogDiscoveryChartsRepository(
    private val context: DiscoveryChartsContext
) {
    val discoveryApi = SeerrDiscovery(context.seerrApi)
    val homeReleases = CatalogHomeReleases(context)

    private val bridge: CatalogLibraryBridge
        get() = context.bridge

    private val seerrApi: SeerrApi
        get() = context.seerrApi

    suspend fun fetchTop10MoviesOutNow(
        today: LocalDate,
        availabilityFilter: AvailabilityFilter
    ): List<UnifiedMediaItem> {
        val chart = context.traktCharts?.movies(today)
        val fromChart = if (!chart.isNullOrEmpty()) {
            resolveChart(chart, MediaType.MOVIE, today, availabilityFilter)
        } else {
            emptyList()
        }
        if (fromChart.size >= TOP_N) return fromChart

        val windowStart = today.minusDays(MOVIE_CHART_DAYS).toString()
        val windowEnd = today.toString()
        val windowed = fetchTop10Matching(availabilityFilter) { page ->
            val raw = runCatchingCancellable {
                seerrApi.getDiscoverMovies(
                    page = page,
                    language = bridge.metaLang,
                    sortBy = "popularity.desc",
                    primaryReleaseDateGte = windowStart,
                    primaryReleaseDateLte = windowEnd,
                    voteCountGte = CHART_MIN_VOTES
                ).results
            }.getOrDefault(emptyList())
                .filter { isReleasedOnOrBefore(it.releaseDate, today) }
                .map { bridge.itemMapper.mapSeerrResult(it, MediaType.MOVIE, today) }
            homeReleases.filterMoviesAvailableAtHome(raw, today)
        }
        val fallback = windowed.ifEmpty {
            fetchTop10Matching(availabilityFilter) { page ->
                val raw = runCatchingCancellable {
                    seerrApi.getDiscoverMovies(page = page, language = bridge.metaLang).results
                }.getOrDefault(emptyList())
                    .filter { isReleasedOnOrBefore(it.releaseDate, today) }
                    .map { bridge.itemMapper.mapSeerrResult(it, MediaType.MOVIE, today) }
                homeReleases.filterMoviesAvailableAtHome(raw, today)
            }
        }
        return if (fromChart.isEmpty()) {
            fallback
        } else {
            (fromChart + fallback).distinctBy { "${it.mediaType}_${it.tmdbId}" }.take(TOP_N)
        }
    }

    suspend fun fetchTop10TvAiringNow(
        today: LocalDate,
        availabilityFilter: AvailabilityFilter
    ): List<UnifiedMediaItem> {
        val chart = context.traktCharts?.shows()
        val fromChart = if (!chart.isNullOrEmpty()) {
            resolveChart(chart, MediaType.SERIES, today, availabilityFilter)
        } else {
            emptyList()
        }
        if (fromChart.size >= TOP_N) return fromChart

        val fallback = fetchTop10Matching(availabilityFilter) { page ->
            runCatchingCancellable {
                seerrApi.getDiscoverTv(
                    page = page,
                    language = bridge.metaLang,
                    sortBy = "popularity.desc",
                    firstAirDateLte = today.toString(),
                    status = TMDB_STATUS_RETURNING
                ).results
            }.getOrDefault(emptyList())
                .filter { isReleasedOnOrBefore(it.firstAirDate, today) }
                .map { bridge.itemMapper.mapSeerrResult(it, MediaType.SERIES, today) }
        }
        return if (fromChart.isEmpty()) {
            fallback
        } else {
            (fromChart + fallback).distinctBy { "${it.mediaType}_${it.tmdbId}" }.take(TOP_N)
        }
    }

    suspend fun fetchTop10ForStreamingService(
        service: StreamingService,
        filterType: MediaType?,
        today: LocalDate,
        availabilityFilter: AvailabilityFilter
    ): List<UnifiedMediaItem> {
        val locale = DiscoveryLocale(bridge.metaLang, bridge.watchRegion)
        if (filterType == MediaType.MOVIE || filterType == MediaType.SERIES) {
            return fetchTop10Matching(availabilityFilter) { page ->
                discoveryApi.streaming(service, filterType, page, today, locale)
                    .filter {
                        val date = if (filterType == MediaType.MOVIE) it.releaseDate else it.firstAirDate
                        isReleasedOnOrBefore(date, today)
                    }
                    .map { bridge.itemMapper.mapSeerrResult(it, filterType, today) }
            }
        }
        return fetchCombinedStreamingTop10(service, today, locale, availabilityFilter)
    }

    private suspend fun fetchCombinedStreamingTop10(
        service: StreamingService,
        today: LocalDate,
        locale: DiscoveryLocale,
        availabilityFilter: AvailabilityFilter
    ): List<UnifiedMediaItem> = coroutineScope {
        val maxPages = if (availabilityFilter == AvailabilityFilter.ALL) 1 else 2
        val moviesDeferred = async {
            (1..maxPages).flatMap { page ->
                discoveryApi.streaming(service, MediaType.MOVIE, page, today, locale)
            }
                .filter { isReleasedOnOrBefore(it.releaseDate, today) }
                .map { dto -> dto.popularity to bridge.itemMapper.mapSeerrResult(dto, MediaType.MOVIE, today) }
                .filter { (_, item) -> availabilityFilter.matches(item) }
        }
        val tvDeferred = async {
            (1..maxPages).flatMap { page ->
                discoveryApi.streaming(service, MediaType.SERIES, page, today, locale)
            }
                .filter { isReleasedOnOrBefore(it.firstAirDate, today) }
                .map { dto -> dto.popularity to bridge.itemMapper.mapSeerrResult(dto, MediaType.SERIES, today) }
                .filter { (_, item) -> availabilityFilter.matches(item) }
        }
        val movies = moviesDeferred.await()
        val tv = tvDeferred.await()
        val hasPopularity = (movies + tv).any { it.first != null }
        val merged = if (hasPopularity) {
            (movies + tv).sortedByDescending { it.first ?: 0.0 }.map { it.second }
        } else {
            (0 until maxOf(movies.size, tv.size)).flatMap { idx ->
                listOfNotNull(tv.getOrNull(idx)?.second, movies.getOrNull(idx)?.second)
            }
        }
        merged.distinctBy { "${it.mediaType}_${it.tmdbId}_${it.id}" }.take(TOP_N)
    }

    private suspend fun resolveChart(
        chart: List<ChartEntry>,
        type: MediaType,
        today: LocalDate,
        availabilityFilter: AvailabilityFilter
    ): List<UnifiedMediaItem> {
        val collected = mutableListOf<UnifiedMediaItem>()
        val region = bridge.watchRegion
        for (batch in chart.distinctBy { it.tmdbId }.chunked(CHART_BATCH).take(CHART_MAX_BATCHES)) {
            val resolved = coroutineScope {
                batch.map { entry -> async { chartCardWithDetails(entry.tmdbId, type, today) } }.map { it.await() }
            }
            resolved.asSequence()
                .filterNotNull()
                .filter { (card, movieDetails) ->
                    if (type == MediaType.MOVIE && !card.isPlayable && movieDetails != null) {
                        MovieReleaseClassifier.isAvailableAtHome(movieDetails, today, region, card.releaseDate)
                    } else {
                        isReleasedOnOrBefore(card.releaseDate, today)
                    }
                }
                .map { it.first }
                .filter(availabilityFilter::matches)
                .forEach { if (collected.size < TOP_N) collected += it }
            if (collected.size >= TOP_N) break
        }
        return collected
    }

    suspend fun chartCardWithDetails(
        tmdbId: Int,
        type: MediaType,
        today: LocalDate
    ): Pair<UnifiedMediaItem, SeerrMovieDetailsDto?>? {
        val entry = context.charts.card(tmdbId, type, bridge.metaLang, bridge.watchRegion) ?: return null
        val card = bridge.itemMapper.mapSeerrResult(entry.result, type, today)
        val ratedCard = if (card.maturityRating == null && entry.rating != null) {
            card.copy(maturityRating = entry.rating)
        } else {
            card
        }
        return ratedCard to entry.movieDetails
    }

    suspend fun curatedTitles(
        type: MediaType,
        today: LocalDate,
        availabilityFilter: AvailabilityFilter,
        filters: DiscoveryFilters
    ): List<UnifiedMediaItem> {
        val language = bridge.metaLang
        return fetchCuratedPool(availabilityFilter) { page ->
            discoveryApi.curated(type, page, today, language, filters)
                .filter {
                    val date = if (type == MediaType.MOVIE) it.releaseDate else it.firstAirDate
                    isReleasedOnOrBefore(date, today)
                }
                .map { bridge.itemMapper.mapSeerrResult(it, type, today) }
        }
    }

    suspend fun fetchGemsForYou(
        today: LocalDate,
        availabilityFilter: AvailabilityFilter
    ): List<UnifiedMediaItem> = coroutineScope {
        val moviesDeferred = async {
            curatedTitles(
                MediaType.MOVIE,
                today,
                availabilityFilter,
                DiscoveryFilters(
                    sortBy = "vote_average.desc",
                    voteCountGte = GEM_MOVIE_VOTES,
                    voteAverageGte = GEM_MOVIE_RATING
                )
            )
        }
        val tvDeferred = async {
            curatedTitles(
                MediaType.SERIES,
                today,
                availabilityFilter,
                DiscoveryFilters(
                    sortBy = "vote_average.desc",
                    voteCountGte = GEM_TV_VOTES,
                    voteAverageGte = GEM_TV_RATING
                )
            )
        }
        val movies = moviesDeferred.await()
        val tv = tvDeferred.await()
        buildList {
            val maxLen = maxOf(movies.size, tv.size)
            for (i in 0 until maxLen) {
                if (i < tv.size) add(tv[i])
                if (i < movies.size) add(movies[i])
            }
        }.distinctBy { "${it.mediaType}_${it.tmdbId ?: it.id}" }.take(CURATED_ROW_SIZE)
    }

    suspend fun discoverReleasedByGenre(
        type: MediaType,
        genreId: Int,
        page: Int,
        today: LocalDate
    ): List<UnifiedMediaItem> = runCatchingCancellable {
        if (type == MediaType.MOVIE) {
            seerrApi.getDiscoverMovies(
                page = page,
                language = bridge.metaLang,
                sortBy = "popularity.desc",
                genre = genreId.toString(),
                primaryReleaseDateLte = today.toString(),
                voteCountGte = GENRE_MIN_VOTES_MOVIE
            ).results
                .filter { isReleasedOnOrBefore(it.releaseDate, today) }
                .map { bridge.itemMapper.mapSeerrResult(it, MediaType.MOVIE, today) }
        } else {
            seerrApi.getDiscoverTv(
                page = page,
                language = bridge.metaLang,
                sortBy = "popularity.desc",
                genre = genreId.toString(),
                firstAirDateLte = today.toString(),
                voteCountGte = GENRE_MIN_VOTES_TV
            ).results
                .filter { isReleasedOnOrBefore(it.firstAirDate, today) }
                .map { bridge.itemMapper.mapSeerrResult(it, MediaType.SERIES, today) }
        }
    }.getOrDefault(emptyList())
}
