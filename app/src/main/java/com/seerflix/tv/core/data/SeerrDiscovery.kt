package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrMediaResultDto
import java.time.LocalDate
import java.util.concurrent.TimeUnit

private const val PAGE_LIMIT = 400
private const val KEYWORD_LIMIT = 500
private const val CACHE_MINUTES = 10L
private const val MOVIE_VOTES = 25
private const val TV_VOTES = 10
private const val STREAMING_VOTES = 10

internal data class DiscoveryLocale(val language: String, val region: String)

internal data class DiscoveryFilters(
    val genre: String? = null,
    val sortBy: String = "popularity.desc",
    val voteCountGte: Int? = null,
    val voteAverageGte: Double? = null,
    val withRuntimeLte: Int? = null,
    val keywords: String? = null,
    val excludeKeywords: String? = null
)

/** Only cache provider data. Profile-specific availability and parental filtering happen after lookup. */
internal class SeerrDiscovery(
    private val api: SeerrApi,
    private val clock: () -> Long = System::nanoTime
) {
    private data class Market(val region: String, val providers: String)

    private data class Page(
        val type: MediaType,
        val page: Int,
        val language: String,
        val today: LocalDate,
        val filters: DiscoveryFilters,
        val market: Market? = null
    )

    private class Cached(val fetched: Long, val items: List<SeerrMediaResultDto>)

    private val pages = BoundedCache<Page, Cached>(PAGE_LIMIT)
    private val keywords = BoundedCache<String, Int>(KEYWORD_LIMIT)
    private val ttl = TimeUnit.MINUTES.toNanos(CACHE_MINUTES)

    suspend fun keywordId(query: String): Int? {
        val key = query.trim().lowercase()
        if (key.isEmpty()) return null
        return keywords[key] ?: lookup(key)?.also { keywords[key] = it }
    }

    private suspend fun lookup(key: String): Int? = runCatchingCancellable {
        val matches = api.searchKeywords(query = key, page = 1).results
        matches.firstOrNull { it.name.trim().equals(key, ignoreCase = true) }?.id ?: matches.firstOrNull()?.id
    }.getOrNull() ?: SeasonalCatalogEngine.KNOWN_TMDB_KEYWORD_IDS[key]

    suspend fun streaming(
        service: StreamingService,
        type: MediaType,
        page: Int,
        today: LocalDate,
        locale: DiscoveryLocale
    ): List<SeerrMediaResultDto> {
        val filters = DiscoveryFilters(voteCountGte = STREAMING_VOTES)
        val market = Market(locale.region, service.providerIds)
        return load(Page(type, page, locale.language, today, filters, market))
    }

    suspend fun curated(
        type: MediaType,
        page: Int,
        today: LocalDate,
        language: String,
        filters: DiscoveryFilters
    ): List<SeerrMediaResultDto> = load(Page(type, page, language, today, filters))

    private suspend fun load(request: Page): List<SeerrMediaResultDto> {
        val cached = pages[request]
        if (cached != null && clock() - cached.fetched in 0 until ttl) return cached.items
        val items = runCatchingCancellable {
            if (request.type == MediaType.MOVIE) movies(request) else series(request)
        }.getOrDefault(emptyList())
        if (items.isNotEmpty()) pages[request] = Cached(clock(), items)
        return items
    }

    private suspend fun movies(request: Page): List<SeerrMediaResultDto> =
        api.getDiscoverMovies(
            page = request.page,
            language = request.language,
            sortBy = request.filters.sortBy,
            genre = request.filters.genre,
            primaryReleaseDateLte = request.today.toString(),
            voteAverageGte = request.filters.voteAverageGte,
            voteCountGte = request.filters.voteCountGte ?: MOVIE_VOTES,
            withRuntimeLte = request.filters.withRuntimeLte,
            keywords = request.filters.keywords,
            excludeKeywords = request.filters.excludeKeywords,
            watchRegion = request.market?.region,
            watchProviders = request.market?.providers
        ).results

    private suspend fun series(request: Page): List<SeerrMediaResultDto> =
        api.getDiscoverTv(
            page = request.page,
            language = request.language,
            sortBy = request.filters.sortBy,
            genre = request.filters.genre,
            firstAirDateLte = request.today.toString(),
            voteAverageGte = request.filters.voteAverageGte,
            voteCountGte = request.filters.voteCountGte ?: TV_VOTES,
            withRuntimeLte = request.filters.withRuntimeLte,
            keywords = request.filters.keywords,
            excludeKeywords = request.filters.excludeKeywords,
            watchRegion = request.market?.region,
            watchProviders = request.market?.providers
        ).results
}
