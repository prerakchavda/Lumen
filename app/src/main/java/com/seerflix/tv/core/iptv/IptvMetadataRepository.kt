package com.seerflix.tv.core.iptv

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
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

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

    /** Title search results by "kind|query|year"; null = searched, nothing certain. */
    private val searchCache = Collections.synchronizedMap(LruMap<String, Int?>(2_000))
    private val movieCache = ConcurrentHashMap<String, SeerrMovieDetailsDto>()
    private val tvCache = ConcurrentHashMap<String, SeerrTvDetailsDto>()
    private val seasonCache = ConcurrentHashMap<String, SeerrSeasonDetailDto>()

    /** Poster for a grid card by "movie:streamId" / "series:seriesId"; null = none found. */
    private val posterCache = Collections.synchronizedMap(LruMap<String, String?>(4_000))

    /** Seerr is the user's own server: keep the burst from a scrolling grid small. */
    private val limiter = Semaphore(3)

    fun clear() {
        searchCache.clear()
        movieCache.clear()
        tvCache.clear()
        seasonCache.clear()
        posterCache.clear()
    }

    // ---- Ids ---------------------------------------------------------------------------------------

    suspend fun movieTmdbId(movie: IptvMovie): Int? = movie.tmdbId ?: searchId(movie.name, null, isTv = false)

    suspend fun seriesTmdbId(series: IptvSeries): Int? =
        series.tmdbId ?: searchId(series.name, IptvTitles.yearOf(series.releaseDate), isTv = true)

    private suspend fun searchId(name: String, knownYear: Int?, isTv: Boolean): Int? {
        if (!enabled) return null
        val parsed = IptvTitles.parse(name)
        val key = "${if (isTv) "tv" else "movie"}|${IptvTitles.normalize(
            parsed.title
        )}|${parsed.year ?: knownYear}|$lang"
        if (searchCache.containsKey(key)) return searchCache[key]
        val id = try {
            limiter.withPermit {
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
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null // Network trouble: don't remember a miss.
        }
        searchCache[key] = id
        return id
    }

    // ---- Movies ------------------------------------------------------------------------------------

    suspend fun enrich(detail: IptvMovieDetail): IptvMovieDetail {
        if (!enabled) return detail
        val id = movieTmdbId(detail.movie) ?: return detail
        val dto = movieDetails(id) ?: return detail.copy(movie = detail.movie.copy(tmdbId = id))
        return mergeMovie(detail, dto)
    }

    private suspend fun movieDetails(id: Int): SeerrMovieDetailsDto? {
        val key = "$id|$lang"
        movieCache[key]?.let { return it }
        return fetch { seerrApi.getMovieDetails(id, lang) }?.also { movieCache[key] = it }
    }

    // ---- Series ------------------------------------------------------------------------------------

    suspend fun enrich(detail: IptvSeriesDetail): IptvSeriesDetail {
        if (!enabled) return detail
        val id = seriesTmdbId(detail.series) ?: return detail
        val dto = tvDetails(id) ?: return detail.copy(series = detail.series.copy(tmdbId = id))
        val seasons = coroutineScope {
            detail.seasons.filter { it >= 0 }.map { s -> async { s to seasonDetails(id, s) } }.awaitAll()
        }.mapNotNull { (s, d) -> d?.let { s to it } }.toMap()
        return mergeSeries(detail, dto, seasons)
    }

    private suspend fun tvDetails(id: Int): SeerrTvDetailsDto? {
        val key = "$id|$lang"
        tvCache[key]?.let { return it }
        return fetch { seerrApi.getTvDetails(id, lang) }?.also { tvCache[key] = it }
    }

    private suspend fun seasonDetails(id: Int, season: Int): SeerrSeasonDetailDto? {
        val key = "$id|$season|$lang"
        seasonCache[key]?.let { return it }
        return fetch { seerrApi.getTvSeasonDetails(id, season, lang) }?.also { seasonCache[key] = it }
    }

    // ---- Grid posters ------------------------------------------------------------------------------

    /** Poster for a movie card whose provider poster is missing or broken. */
    suspend fun posterFor(movie: IptvMovie): String? = poster("movie:${movie.streamId}") {
        movieTmdbId(movie)?.let { movieDetails(it) }?.posterPath
    }

    /** Poster for a show card whose provider cover is missing or broken. */
    suspend fun posterFor(series: IptvSeries): String? = poster("series:${series.seriesId}") {
        seriesTmdbId(series)?.let { tvDetails(it) }?.posterPath
    }

    fun cachedPoster(key: String): String? = posterCache[key]

    private suspend fun poster(key: String, path: suspend () -> String?): String? {
        if (!enabled) return null
        if (posterCache.containsKey(key)) return posterCache[key]
        val url = MediaImageUrls.tmdbPoster(path())
        posterCache[key] = url
        return url
    }

    private suspend fun <T> fetch(call: suspend () -> T): T? = try {
        limiter.withPermit { call() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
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
            credits?.cast.orEmpty().take(8).joinToString(", ") { it.name }.meaningful()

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

/** Small access-ordered LRU map. */
private class LruMap<K, V>(private val max: Int) : LinkedHashMap<K, V>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > max
}
