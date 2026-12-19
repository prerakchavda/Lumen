package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate

private const val SEASONAL_TAG_LIMIT = 24
private const val SEASONAL_TV_KEYWORD_VOTES = 10
private const val SEASONAL_TV_FALLBACK_VOTES = 15
private const val MIN_SEASONAL_KEYWORD_RESULTS = 6
private const val MIN_SEASONAL_SECONDARY_ITEMS = 4

internal data class SeasonalRequest(
    val userId: String,
    val plan: SeasonalPlan,
    val filterType: MediaType?,
    val today: LocalDate,
    val availabilityFilter: AvailabilityFilter
)

internal data class SeasonalProfileContext(
    val activeProfile: UserProfile?,
    val affinity: Map<String, Double>,
    val taste: TasteData
)

internal class CatalogSeasonalRepository(
    private val bridge: CatalogLibraryBridge,
    private val charts: CatalogDiscoveryChartsRepository
) {
    suspend fun fetchSeasonalRows(
        request: SeasonalRequest,
        profile: SeasonalProfileContext
    ): List<CatalogRow> = coroutineScope {
        val applicableSpecs = request.plan.rows.filter { spec ->
            when (request.filterType) {
                MediaType.MOVIE -> spec.includeMovies
                MediaType.SERIES, MediaType.EPISODE -> spec.includeTv
                null -> spec.includeMovies || spec.includeTv
            }
        }
        if (applicableSpecs.isEmpty()) return@coroutineScope emptyList()

        val perRowDeferred = applicableSpecs.map { spec ->
            spec to async { fetchSeasonalRowItems(spec, request, profile) }
        }
        val shownInEarlier = HashSet<String>()
        val result = mutableListOf<CatalogRow>()
        perRowDeferred.forEachIndexed { idx, (spec, deferred) ->
            selectSeasonalItems(idx, deferred.await(), shownInEarlier)?.let { finalItems ->
                finalItems.forEach { shownInEarlier += DiscoveryEngine.identity(it) }
                result += CatalogRow(spec.id, spec.title, RowStyle.POSTER, finalItems.take(CURATED_ROW_SIZE))
            }
        }
        result
    }

    private fun selectSeasonalItems(
        index: Int,
        items: List<UnifiedMediaItem>,
        shownInEarlier: Set<String>
    ): List<UnifiedMediaItem>? {
        val finalItems = if (index == 0) {
            items
        } else {
            val distinct = items.filterNot { DiscoveryEngine.identity(it) in shownInEarlier }
            if (distinct.size >= MIN_SEASONAL_SECONDARY_ITEMS) distinct else items
        }
        return finalItems.takeIf { it.isNotEmpty() && (index == 0 || it.size >= MIN_SEASONAL_SECONDARY_ITEMS) }
    }

    private suspend fun fetchSeasonalRowItems(
        spec: SeasonalRowSpec,
        request: SeasonalRequest,
        profile: SeasonalProfileContext
    ): List<UnifiedMediaItem> = coroutineScope {
        val wantMovies = spec.includeMovies &&
            request.filterType != MediaType.SERIES &&
            request.filterType != MediaType.EPISODE
        val wantTv = spec.includeTv && request.filterType != MediaType.MOVIE
        val ownedDeferred = async { fetchOwnedItems(spec, wantMovies, wantTv, request, profile.activeProfile) }
        val discoveredDeferred = async { fetchDiscoveredItems(spec, wantMovies, wantTv, request) }

        SeasonalCatalogEngine.rankSeasonalItems(
            owned = ownedDeferred.await(),
            discovered = discoveredDeferred.await(),
            affinity = profile.affinity,
            taste = profile.taste,
            today = request.today,
            profileId = profile.activeProfile?.id ?: request.userId,
            rowId = spec.id,
            excludeGenreNames = spec.excludeGenreNames,
            limit = CURATED_ROW_SIZE
        )
    }

    private suspend fun fetchOwnedItems(
        spec: SeasonalRowSpec,
        wantMovies: Boolean,
        wantTv: Boolean,
        request: SeasonalRequest,
        activeProfile: UserProfile?
    ): List<UnifiedMediaItem> {
        if (request.availabilityFilter == AvailabilityFilter.REQUESTABLE) return emptyList()
        val titleMatches = SeasonalCatalogEngine.matchLibraryTitles(
            index = bridge.library.allLibraryItems,
            spec = spec,
            typeFilter = request.filterType,
            limit = CURATED_ROW_SIZE
        ).filter { ContentRatingHelper.isAllowed(it.officialRating, it.genres, activeProfile) }

        val tagMatches = if (spec.jellyfinTags.isNotEmpty()) {
            val includeTypes = when {
                wantMovies && wantTv -> "Movie,Series"
                wantMovies -> "Movie"
                else -> "Series"
            }
            val maxRating = activeProfile?.effectiveRatingLimit?.jellyfinMaxOfficialRating
            runCatchingCancellable {
                bridge.jellyfinApi.getLibraryItems(
                    userId = request.userId,
                    includeItemTypes = includeTypes,
                    sortBy = "CommunityRating,SortName",
                    sortOrder = "Descending",
                    limit = SEASONAL_TAG_LIMIT,
                    maxOfficialRating = maxRating,
                    tags = spec.jellyfinTags.joinToString("|")
                ).items
            }.getOrDefault(emptyList()).filter { dto ->
                val typeOk = (wantMovies && dto.type.equals("Movie", ignoreCase = true)) ||
                    (wantTv && dto.type.equals("Series", ignoreCase = true))
                typeOk && ContentRatingHelper.isAllowed(dto.officialRating, dto.genres, activeProfile)
            }
        } else {
            emptyList()
        }
        val combined = (tagMatches + titleMatches).distinctBy { it.id }.take(CURATED_ROW_SIZE)
        return if (combined.isEmpty()) {
            emptyList()
        } else {
            bridge.gateway.withOverviews(request.userId, combined)
                .map { bridge.itemMapper.mapJellyfinItem(it) }
                .filter(request.availabilityFilter::matches)
        }
    }

    private suspend fun fetchDiscoveredItems(
        spec: SeasonalRowSpec,
        wantMovies: Boolean,
        wantTv: Boolean,
        request: SeasonalRequest
    ): List<UnifiedMediaItem> = coroutineScope {
        if (!bridge.isSeerrEnabled) return@coroutineScope emptyList()
        val keywordIds = spec.keywordQueries
            .map { q -> async { charts.discoveryApi.keywordId(q) } }
            .mapNotNull { it.await() }
            .distinct()

        val (kwMovies, kwTv) = fetchKeywordResults(spec, keywordIds, wantMovies, wantTv, request)
        val movies = kwMovies.toMutableList()
        val tv = kwTv.toMutableList()
        val needsFallback = spec.keywordQueries.isEmpty() || movies.size + tv.size < MIN_SEASONAL_KEYWORD_RESULTS
        val hasFallbackFilter = spec.movieGenre != null || spec.tvGenre != null || spec.voteAverageGte != null
        if (needsFallback && hasFallbackFilter) {
            val (fbMovies, fbTv) = fetchFallbackResults(spec, wantMovies, wantTv, request)
            movies += fbMovies
            tv += fbTv
        }
        interleaveResults(movies, tv)
    }

    private suspend fun fetchKeywordResults(
        spec: SeasonalRowSpec,
        keywordIds: List<Int>,
        wantMovies: Boolean,
        wantTv: Boolean,
        request: SeasonalRequest
    ): Pair<List<UnifiedMediaItem>, List<UnifiedMediaItem>> = coroutineScope {
        val movieGenre = if (spec.combineGenreWithKeywords) spec.movieGenre else null
        val tvGenre = if (spec.combineGenreWithKeywords) spec.tvGenre else null
        val jobs = keywordIds.map { kwId ->
            val movieJob = if (wantMovies) {
                async {
                    charts.curatedTitles(
                        MediaType.MOVIE,
                        request.today,
                        request.availabilityFilter,
                        DiscoveryFilters(
                            genre = movieGenre,
                            sortBy = spec.sortBy,
                            voteCountGte = spec.voteCountGte,
                            voteAverageGte = spec.voteAverageGte,
                            keywords = kwId.toString()
                        )
                    )
                }
            } else {
                null
            }
            val tvJob = if (wantTv) {
                async {
                    charts.curatedTitles(
                        MediaType.SERIES,
                        request.today,
                        request.availabilityFilter,
                        DiscoveryFilters(
                            genre = tvGenre,
                            sortBy = spec.sortBy,
                            voteCountGte = (spec.voteCountGte / 2).coerceAtLeast(SEASONAL_TV_KEYWORD_VOTES),
                            voteAverageGte = spec.voteAverageGte,
                            keywords = kwId.toString()
                        )
                    )
                }
            } else {
                null
            }
            movieJob to tvJob
        }
        val movies = jobs.flatMap { it.first?.await().orEmpty() }
        val tv = jobs.flatMap { it.second?.await().orEmpty() }
        movies to tv
    }

    private suspend fun fetchFallbackResults(
        spec: SeasonalRowSpec,
        wantMovies: Boolean,
        wantTv: Boolean,
        request: SeasonalRequest
    ): Pair<List<UnifiedMediaItem>, List<UnifiedMediaItem>> = coroutineScope {
        val movieJob = if (wantMovies && (spec.movieGenre != null || spec.voteAverageGte != null)) {
            async {
                charts.curatedTitles(
                    MediaType.MOVIE,
                    request.today,
                    request.availabilityFilter,
                    DiscoveryFilters(
                        genre = spec.movieGenre,
                        sortBy = spec.sortBy,
                        voteCountGte = spec.voteCountGte,
                        voteAverageGte = spec.voteAverageGte
                    )
                )
            }
        } else {
            null
        }
        val tvJob = if (wantTv && (spec.tvGenre != null || spec.voteAverageGte != null)) {
            async {
                charts.curatedTitles(
                    MediaType.SERIES,
                    request.today,
                    request.availabilityFilter,
                    DiscoveryFilters(
                        genre = spec.tvGenre,
                        sortBy = spec.sortBy,
                        voteCountGte = (spec.voteCountGte / 2).coerceAtLeast(SEASONAL_TV_FALLBACK_VOTES),
                        voteAverageGte = spec.voteAverageGte
                    )
                )
            }
        } else {
            null
        }
        movieJob?.await().orEmpty() to tvJob?.await().orEmpty()
    }

    private fun interleaveResults(
        movies: List<UnifiedMediaItem>,
        tv: List<UnifiedMediaItem>
    ): List<UnifiedMediaItem> {
        val dedupMovies = movies.distinctBy { "${it.mediaType}_${it.tmdbId ?: it.id}" }
        val dedupTv = tv.distinctBy { "${it.mediaType}_${it.tmdbId ?: it.id}" }
        return when {
            dedupTv.isEmpty() -> dedupMovies
            dedupMovies.isEmpty() -> dedupTv
            else -> buildList {
                val maxLen = maxOf(dedupMovies.size, dedupTv.size)
                for (i in 0 until maxLen) {
                    if (i < dedupMovies.size) add(dedupMovies[i])
                    if (i < dedupTv.size) add(dedupTv[i])
                }
            }
        }
    }
}
