package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate

private const val RELEASE_LOOKBACK_DAYS = 150L
private const val RELEASE_LOOKAHEAD_DAYS = 45L
private const val HOME_RELEASE_CANDIDATE_LIMIT = 28
private const val NEW_ON_DIGITAL_WINDOW_DAYS = 45L
private const val COMING_TO_HOME_WINDOW_DAYS = 90L
private const val CHART_MIN_VOTES = 10

internal data class HomeReleaseMovieRows(
    val newOnDigital: List<UnifiedMediaItem>,
    val comingToStreamingDvd: List<UnifiedMediaItem>
) {
    companion object {
        val EMPTY = HomeReleaseMovieRows(emptyList(), emptyList())
    }
}

internal class CatalogHomeReleases(
    private val context: DiscoveryChartsContext
) {
    private val bridge: CatalogLibraryBridge
        get() = context.bridge

    suspend fun loadHomeReleaseMovieRows(
        today: LocalDate,
        availabilityFilter: AvailabilityFilter
    ): HomeReleaseMovieRows = coroutineScope {
        val candidateStart = today.minusDays(RELEASE_LOOKBACK_DAYS).toString()
        val candidateEnd = today.plusDays(RELEASE_LOOKAHEAD_DAYS).toString()
        val candidates = (1..2).flatMap { page ->
            runCatchingCancellable {
                context.seerrApi.getDiscoverMovies(
                    page = page,
                    language = bridge.metaLang,
                    sortBy = "popularity.desc",
                    primaryReleaseDateGte = candidateStart,
                    primaryReleaseDateLte = candidateEnd,
                    voteCountGte = CHART_MIN_VOTES
                ).results
            }.getOrDefault(emptyList())
        }.distinctBy { it.id }.take(HOME_RELEASE_CANDIDATE_LIMIT)

        if (candidates.isEmpty()) return@coroutineScope HomeReleaseMovieRows.EMPTY

        val region = bridge.watchRegion
        val resolved = candidates.map { dto ->
            async {
                val details = context.charts.card(dto.id, MediaType.MOVIE, bridge.metaLang, region)?.movieDetails
                val release = details?.let { MovieReleaseClassifier.homeReleaseDate(it, region) }
                if (details != null && release != null) Triple(dto, details, release) else null
            }
        }.mapNotNull { it.await() }

        buildHomeReleaseRows(resolved, today, region, availabilityFilter)
    }

    private fun buildHomeReleaseRows(
        resolved: List<Triple<SeerrMediaResultDto, SeerrMovieDetailsDto, HomeReleaseDate>>,
        today: LocalDate,
        region: String,
        availabilityFilter: AvailabilityFilter
    ): HomeReleaseMovieRows {
        val newCutoff = today.minusDays(NEW_ON_DIGITAL_WINDOW_DAYS)
        val comingCutoff = today.plusDays(COMING_TO_HOME_WINDOW_DAYS)
        val newOnDigital = resolved
            .filter { (_, _, hr) -> !hr.date.isAfter(today) && !hr.date.isBefore(newCutoff) }
            .sortedWith(
                compareByDescending<Triple<SeerrMediaResultDto, SeerrMovieDetailsDto, HomeReleaseDate>> {
                    it.third.date
                }.thenByDescending { it.first.popularity ?: 0.0 }
            )
            .map { (dto, details, hr) ->
                val base = bridge.itemMapper.mapSeerrResult(dto, MediaType.MOVIE, today)
                base.copy(
                    releaseDate = hr.date.toString(),
                    upcomingBadgeLabel = null,
                    maturityRating = base.maturityRating ?: details.certification(region)
                )
            }
            .filter(availabilityFilter::matches)
            .take(CURATED_ROW_SIZE)
        val coming = resolved
            .filter { (_, _, hr) -> hr.date.isAfter(today) && !hr.date.isAfter(comingCutoff) }
            .sortedBy { it.third.date }
            .map { (dto, details, hr) ->
                val base = bridge.itemMapper.mapSeerrResult(dto, MediaType.MOVIE, today)
                base.copy(
                    releaseDate = hr.date.toString(),
                    upcomingBadgeLabel = MovieReleaseClassifier.formatUpcomingHomeBadge(hr, today),
                    maturityRating = base.maturityRating ?: details.certification(region)
                )
            }
            .filter(availabilityFilter::matches)
            .take(CURATED_ROW_SIZE)
        return HomeReleaseMovieRows(newOnDigital = newOnDigital, comingToStreamingDvd = coming)
    }

    suspend fun filterMoviesAvailableAtHome(
        items: List<UnifiedMediaItem>,
        today: LocalDate
    ): List<UnifiedMediaItem> {
        if (items.isEmpty()) return emptyList()
        val region = bridge.watchRegion
        return coroutineScope {
            items.map { item ->
                async {
                    val tmdbId = item.tmdbId
                    val shouldCheck = item.mediaType == MediaType.MOVIE && !item.isPlayable && tmdbId != null
                    val details = if (shouldCheck && tmdbId != null) {
                        context.charts.card(tmdbId, MediaType.MOVIE, bridge.metaLang, region)?.movieDetails
                    } else {
                        null
                    }
                    val ok = details == null ||
                        MovieReleaseClassifier.isAvailableAtHome(details, today, region, item.releaseDate)
                    if (ok) item else null
                }
            }.mapNotNull { it.await() }
        }
    }
}
