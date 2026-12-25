package com.seerflix.tv.core.iptv

import com.seerflix.tv.core.data.BoundedCache
import com.seerflix.tv.core.data.MediaImageUrls
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrCreditsDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SeerrRelatedVideoDto
import com.seerflix.tv.core.network.SeerrSeasonDetailDto
import com.seerflix.tv.core.network.SeerrTvDetailsDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import retrofit2.HttpException
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

private const val SEARCH_CACHE_CAPACITY = 2_000
private const val MOVIE_CACHE_CAPACITY = 256
private const val TV_CACHE_CAPACITY = 128
private const val SEASON_CACHE_CAPACITY = 256
private const val POSTER_CACHE_CAPACITY = 4_000
private const val SEERR_CONCURRENCY = 3
private const val MAX_CAST_NAMES = 8
private const val HTTP_NOT_FOUND = 404

private sealed interface Lookup<out T> {
    data class Hit<T>(val value: T) : Lookup<T>
    data object Miss : Lookup<Nothing>
}

private sealed interface FetchOutcome<out T> {
    data class Found<T>(val value: T) : FetchOutcome<T>
    data object NotFound : FetchOutcome<Nothing>
    data object Failed : FetchOutcome<Nothing>
}

/**
 * Fills the gaps in a provider's movie / show data (plot, artwork, cast, genres, rating, episode
 * names and stills) from TMDB through the user's Seerr server. Uses the panel's TMDB id when it
 * sends one, else a title + year search that only accepts an unambiguous match. Provider data that
 * is there is kept; only missing fields are filled. Without Seerr nothing changes.
 */
@Singleton
class IptvMetadataRepository @Inject constructor(
    private val seerrApi: SeerrApi,
    private val prefs: SessionPreferences
) {
    private val lang: String get() = prefs.cachedMetadataLanguage.ifBlank { "en" }
    private val enabled: Boolean get() = prefs.isSeerrConfigured

    private val epoch = AtomicInteger(0)

    /** Title search results by "kind|query|year|lang"; [Lookup.Miss] = searched, nothing certain. */
    private val searchCache = BoundedCache<String, Lookup<Int>>(SEARCH_CACHE_CAPACITY)
    private val movieCache = BoundedCache<String, SeerrMovieDetailsDto>(MOVIE_CACHE_CAPACITY)
    private val tvCache = BoundedCache<String, SeerrTvDetailsDto>(TV_CACHE_CAPACITY)
    private val seasonCache = BoundedCache<String, SeerrSeasonDetailDto>(SEASON_CACHE_CAPACITY)

    /** Poster for a grid card by "movie:streamId" / "series:seriesId"; [Lookup.Miss] = none found. */
    private val posterCache = BoundedCache<String, Lookup<String>>(POSTER_CACHE_CAPACITY)

    /** Seerr is the user's own server: keep the burst from a scrolling grid small. */
    private val limiter = Semaphore(SEERR_CONCURRENCY)

    fun clear() {
        epoch.incrementAndGet()
        searchCache.clear()
        movieCache.clear()
        tvCache.clear()
        seasonCache.clear()
        posterCache.clear()
    }

    // ---- Ids ---------------------------------------------------------------------------------------

    suspend fun movieTmdbId(movie: IptvMovie): Int? =
        (movieIdOutcome(movie) as? FetchOutcome.Found)?.value

    suspend fun seriesTmdbId(series: IptvSeries): Int? =
        (seriesIdOutcome(series) as? FetchOutcome.Found)?.value

    private suspend fun movieIdOutcome(movie: IptvMovie): FetchOutcome<Int> =
        movie.tmdbId?.let { FetchOutcome.Found(it) } ?: searchIdOutcome(movie.name, null, isTv = false)

    private suspend fun seriesIdOutcome(series: IptvSeries): FetchOutcome<Int> =
        series.tmdbId?.let { FetchOutcome.Found(it) }
            ?: searchIdOutcome(series.name, IptvTitles.yearOf(series.releaseDate), isTv = true)

    private suspend fun searchIdOutcome(name: String, knownYear: Int?, isTv: Boolean): FetchOutcome<Int> {
        if (!enabled) return FetchOutcome.Failed
        val parsed = IptvTitles.parse(name)
        val kind = if (isTv) "tv" else "movie"
        val key = "$kind|${IptvTitles.normalize(parsed.title)}|${parsed.year ?: knownYear}|$lang"
        return when (val cached = searchCache[key]) {
            is Lookup.Hit -> FetchOutcome.Found(cached.value)
            Lookup.Miss -> FetchOutcome.NotFound
            null -> fetchAndCacheSearchId(key, parsed, knownYear, isTv)
        }
    }

    private suspend fun fetchAndCacheSearchId(
        key: String,
        parsed: IptvTitles.Parsed,
        knownYear: Int?,
        isTv: Boolean
    ): FetchOutcome<Int> {
        val currentEpoch = epoch.get()
        val outcome = fetchOutcome {
            val results = seerrApi.search(query = parsed.title, language = lang).results
            val found = pickMatch(results, parsed, knownYear, isTv)
            // "Wonder Woman 1984": the number was part of the title after all.
            found ?: if (parsed.yearMayBeTitle && parsed.year != null) {
                val whole = "${parsed.title} ${parsed.year}"
                pickMatch(
                    seerrApi.search(query = whole, language = lang).results,
                    IptvTitles.Parsed(whole, null),
                    knownYear,
                    isTv
                )
            } else {
                null
            }
        }
        return when (outcome) {
            is FetchOutcome.Found -> {
                val id = outcome.value
                if (epoch.get() == currentEpoch) {
                    searchCache[key] = if (id != null) Lookup.Hit(id) else Lookup.Miss
                }
                if (id != null) FetchOutcome.Found(id) else FetchOutcome.NotFound
            }
            FetchOutcome.NotFound -> {
                if (epoch.get() == currentEpoch) searchCache[key] = Lookup.Miss
                FetchOutcome.NotFound
            }
            FetchOutcome.Failed -> FetchOutcome.Failed
        }
    }

    // ---- Movies ------------------------------------------------------------------------------------

    suspend fun enrich(detail: IptvMovieDetail): IptvMovieDetail {
        if (!enabled) return detail
        val id = movieTmdbId(detail.movie) ?: return detail
        val dto = (movieDetailsOutcome(id) as? FetchOutcome.Found)?.value
            ?: return detail.copy(movie = detail.movie.copy(tmdbId = id))
        return mergeMovie(detail, dto)
    }

    private suspend fun movieDetailsOutcome(id: Int): FetchOutcome<SeerrMovieDetailsDto> {
        val key = "$id|$lang"
        movieCache[key]?.let { return FetchOutcome.Found(it) }
        val currentEpoch = epoch.get()
        return fetchOutcome { seerrApi.getMovieDetails(id, lang) }.also { outcome ->
            if (outcome is FetchOutcome.Found && epoch.get() == currentEpoch) {
                movieCache[key] = outcome.value
            }
        }
    }

    // ---- Series ------------------------------------------------------------------------------------

    suspend fun enrich(detail: IptvSeriesDetail): IptvSeriesDetail {
        if (!enabled) return detail
        val id = seriesTmdbId(detail.series) ?: return detail
        val dto = (tvDetailsOutcome(id) as? FetchOutcome.Found)?.value
            ?: return detail.copy(series = detail.series.copy(tmdbId = id))
        val seasons = coroutineScope {
            detail.seasons.filter { it >= 0 }.map { s -> async { s to seasonDetails(id, s) } }.awaitAll()
        }.mapNotNull { (s, d) -> d?.let { s to it } }.toMap()
        return mergeSeries(detail, dto, seasons)
    }

    private suspend fun tvDetailsOutcome(id: Int): FetchOutcome<SeerrTvDetailsDto> {
        val key = "$id|$lang"
        tvCache[key]?.let { return FetchOutcome.Found(it) }
        val currentEpoch = epoch.get()
        return fetchOutcome { seerrApi.getTvDetails(id, lang) }.also { outcome ->
            if (outcome is FetchOutcome.Found && epoch.get() == currentEpoch) {
                tvCache[key] = outcome.value
            }
        }
    }

    private suspend fun seasonDetails(id: Int, season: Int): SeerrSeasonDetailDto? {
        val key = "$id|$season|$lang"
        seasonCache[key]?.let { return it }
        val currentEpoch = epoch.get()
        val outcome = fetchOutcome { seerrApi.getTvSeasonDetails(id, season, lang) }
        return (outcome as? FetchOutcome.Found)?.value?.also {
            if (epoch.get() == currentEpoch) seasonCache[key] = it
        }
    }

    // ---- Grid posters ------------------------------------------------------------------------------

    /** Poster for a movie card whose provider poster is missing or broken. */
    suspend fun posterFor(movie: IptvMovie): String? = poster("movie:${movie.streamId}") {
        when (val idOutcome = movieIdOutcome(movie)) {
            is FetchOutcome.Found -> when (val details = movieDetailsOutcome(idOutcome.value)) {
                is FetchOutcome.Found -> FetchOutcome.Found(details.value.posterPath)
                FetchOutcome.NotFound -> FetchOutcome.NotFound
                FetchOutcome.Failed -> FetchOutcome.Failed
            }
            FetchOutcome.NotFound -> FetchOutcome.NotFound
            FetchOutcome.Failed -> FetchOutcome.Failed
        }
    }

    /** Poster for a show card whose provider cover is missing or broken. */
    suspend fun posterFor(series: IptvSeries): String? = poster("series:${series.seriesId}") {
        when (val idOutcome = seriesIdOutcome(series)) {
            is FetchOutcome.Found -> when (val details = tvDetailsOutcome(idOutcome.value)) {
                is FetchOutcome.Found -> FetchOutcome.Found(details.value.posterPath)
                FetchOutcome.NotFound -> FetchOutcome.NotFound
                FetchOutcome.Failed -> FetchOutcome.Failed
            }
            FetchOutcome.NotFound -> FetchOutcome.NotFound
            FetchOutcome.Failed -> FetchOutcome.Failed
        }
    }

    fun cachedPoster(key: String): String? = (posterCache[key] as? Lookup.Hit)?.value

    private suspend fun poster(key: String, path: suspend () -> FetchOutcome<String?>): String? {
        if (!enabled) return null
        return when (val cached = posterCache[key]) {
            is Lookup.Hit -> cached.value
            Lookup.Miss -> null
            null -> fetchAndCachePoster(key, path)
        }
    }

    private suspend fun fetchAndCachePoster(key: String, path: suspend () -> FetchOutcome<String?>): String? {
        val currentEpoch = epoch.get()
        return when (val outcome = path()) {
            is FetchOutcome.Found -> {
                val url = MediaImageUrls.tmdbPoster(outcome.value)
                if (epoch.get() == currentEpoch) {
                    posterCache[key] = if (url != null) Lookup.Hit(url) else Lookup.Miss
                }
                url
            }
            FetchOutcome.NotFound -> {
                if (epoch.get() == currentEpoch) posterCache[key] = Lookup.Miss
                null
            }
            FetchOutcome.Failed -> null
        }
    }

    private suspend fun <T> fetchOutcome(call: suspend () -> T): FetchOutcome<T> = try {
        FetchOutcome.Found(limiter.withPermit { call() })
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        if (e.code() == HTTP_NOT_FOUND) FetchOutcome.NotFound else FetchOutcome.Failed
    } catch (_: Exception) {
        FetchOutcome.Failed
    }

    companion object {
        /**
         * The search result that is certainly [parsed]: same media type and same title (or original
         * title); with a year, within a year of it; without one, the only result with that title.
         */
        internal fun pickMatch(
            results: List<SeerrMediaResultDto>,
            parsed: IptvTitles.Parsed,
            knownYear: Int?,
            isTv: Boolean
        ): Int? {
            val wanted = IptvTitles.normalize(parsed.title)
            if (wanted.isEmpty()) return null
            val year = parsed.year ?: knownYear
            val sameTitle = results.filter { r ->
                val type = r.mediaType ?: if (r.firstAirDate != null || r.name != null) "tv" else "movie"
                type == (if (isTv) "tv" else "movie") &&
                    listOfNotNull(
                        r.title,
                        r.name,
                        r.originalTitle,
                        r.originalName
                    ).any { IptvTitles.normalize(it) == wanted }
            }
            if (year != null) {
                return sameTitle.firstOrNull { r ->
                    val y = IptvTitles.yearOf(r.releaseDate ?: r.firstAirDate)
                    y != null && kotlin.math.abs(y - year) <= 1
                }?.id
            }
            return sameTitle.singleOrNull()?.id
        }

        internal fun mergeMovie(detail: IptvMovieDetail, dto: SeerrMovieDetailsDto): IptvMovieDetail {
            val m = detail.movie
            return detail.copy(
                movie = m.copy(
                    posterUrl = m.posterUrl ?: MediaImageUrls.tmdbPoster(dto.posterPath),
                    rating = m.rating ?: dto.voteAverage?.takeIf { it > 0 },
                    tmdbId = m.tmdbId ?: dto.id
                ),
                plot = detail.plot.meaningful() ?: dto.overview.meaningful(),
                genre = detail.genre.meaningful() ?: dto.genres.joinToString(", ") { it.name }.meaningful(),
                cast = detail.cast.meaningful() ?: castOf(dto.credits),
                releaseDate = detail.releaseDate.meaningful() ?: dto.releaseDate.meaningful(),
                durationSec = detail.durationSec ?: dto.runtime?.takeIf { it > 0 }?.let { it * SECONDS_PER_MINUTE },
                backdropUrl = detail.backdropUrl ?: MediaImageUrls.tmdbBackdrop(dto.backdropPath),
                youtubeTrailer = detail.youtubeTrailer.meaningful() ?: trailerOf(dto.relatedVideos)
            )
        }

        internal fun mergeSeries(
            detail: IptvSeriesDetail,
            dto: SeerrTvDetailsDto,
            seasons: Map<Int, SeerrSeasonDetailDto>
        ): IptvSeriesDetail {
            val s = detail.series
            val episodes = detail.episodesBySeason.mapValues { (season, list) ->
                val tmdbEpisodes = seasons[season]?.episodes.orEmpty().associateBy { it.episodeNumber }
                list.map { ep ->
                    val t = tmdbEpisodes[ep.episodeNumber] ?: return@map ep
                    ep.copy(
                        title = if (isPlaceholderEpisodeTitle(
                                ep.title,
                                s.name
                            )
                        ) {
                            t.name.meaningful() ?: ep.title
                        } else {
                            ep.title
                        },
                        plot = ep.plot.meaningful() ?: t.overview.meaningful(),
                        imageUrl = ep.imageUrl ?: MediaImageUrls.tmdbBackdrop(t.stillPath)
                    )
                }
            }
            return detail.copy(
                series = s.copy(
                    coverUrl = s.coverUrl ?: MediaImageUrls.tmdbPoster(dto.posterPath),
                    backdropUrl = s.backdropUrl ?: MediaImageUrls.tmdbBackdrop(dto.backdropPath),
                    plot = s.plot.meaningful() ?: dto.overview.meaningful(),
                    genre = s.genre.meaningful() ?: dto.genres.joinToString(", ") { it.name }.meaningful(),
                    releaseDate = s.releaseDate.meaningful() ?: dto.firstAirDate.meaningful(),
                    rating = s.rating ?: dto.voteAverage?.takeIf { it > 0 },
                    tmdbId = s.tmdbId ?: dto.id
                ),
                cast = detail.cast.meaningful() ?: castOf(dto.credits),
                episodesBySeason = episodes
            )
        }

        private val PLACEHOLDER_EPISODE = Regex("""(?i)^\s*(?:episode|ep\.?|e)\s*\d+\s*$""")
        private val SXXEYY_ONLY = Regex("""(?i)^(.*?)[\s\-–|:.]*s\d{1,2}\s*e\d{1,3}[\s\-–|:.]*$""")

        /** "Episode 3", "S01E03", "Show Name - S01E03" or just the show's name: no real episode title. */
        internal fun isPlaceholderEpisodeTitle(title: String, seriesName: String): Boolean {
            val t = title.trim()
            if (t.isEmpty() || PLACEHOLDER_EPISODE.matches(t)) return true
            val showNorm = IptvTitles.normalize(IptvTitles.parse(seriesName).title)
            if (IptvTitles.normalize(t) == showNorm) return true
            val m = SXXEYY_ONLY.find(t) ?: return false
            val before = IptvTitles.normalize(IptvTitles.parse(m.groupValues[1]).title)
            return before.isEmpty() || before == showNorm
        }

        private fun castOf(credits: SeerrCreditsDto?): String? =
            credits?.cast.orEmpty().take(MAX_CAST_NAMES).joinToString(", ") { it.name }.meaningful()

        private fun trailerOf(videos: List<SeerrRelatedVideoDto>): String? =
            videos.firstOrNull {
                it.site.equals("YouTube", true) && it.type.equals("Trailer", true) && !it.key.isNullOrBlank()
            }?.key

        private val EMPTY_VALUES = setOf("n/a", "na", "none", "null", "-", "0", "unknown", "no description")

        internal fun String?.meaningful(): String? = this?.trim()?.takeIf {
            it.isNotEmpty() && it.lowercase() !in EMPTY_VALUES
        }
    }
}
