package com.seerflix.tv.feature.iptv

import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.iptv.IptvEpisode
import com.seerflix.tv.core.iptv.IptvMetadataRepository
import com.seerflix.tv.core.iptv.IptvMovie
import com.seerflix.tv.core.iptv.IptvMovieDetail
import com.seerflix.tv.core.iptv.IptvPersonalData
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.IptvSeries
import com.seerflix.tv.core.iptv.IptvSeriesDetail
import com.seerflix.tv.core.iptv.orderedEpisodes
import com.seerflix.tv.core.iptv.playable
import com.seerflix.tv.core.iptv.queueFor
import com.seerflix.tv.core.iptv.withIptvRow
import com.seerflix.tv.core.player.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val POSTER_CONCURRENCY = 3
private const val POSTER_SETTLE_DELAY_MS = 180L
private const val FALLBACK_POSTER_LIMIT = 256
private const val YEAR_PREFIX_LEN = 4

/** Coordinates IPTV movie/series details, TMDB enrichment, fallback posters, and VOD playback queuing. */
internal class IptvVodDetailCoordinator(
    private val repository: IptvRepository,
    private val metadata: IptvMetadataRepository,
    private val personal: IptvPersonalData,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<IptvUiState>,
    private val strings: () -> UiStrings
) {
    private val _fallbackPosters = MutableStateFlow<Map<String, String>>(emptyMap())
    val fallbackPosters: StateFlow<Map<String, String>> = _fallbackPosters.asStateFlow()

    private val posterSlots = Semaphore(POSTER_CONCURRENCY)
    private var posterEpoch = 0
    private var detailJob: Job? = null

    fun clear() {
        posterEpoch++
        detailJob?.cancel()
        _fallbackPosters.value = emptyMap()
    }

    fun openMovie(movie: IptvMovie) {
        detailJob?.cancel()
        state.update {
            it.copy(
                movieDetail = IptvMovieDetail(movie, null, null, null, null, null, null, null, null),
                detailLoading = true
            )
        }
        detailJob = scope.launch {
            val detail = runCatchingCancellable { repository.movieDetail(movie) }.getOrNull()
            state.update { s ->
                if (s.movieDetail?.movie?.streamId != movie.streamId) {
                    s
                } else {
                    s.copy(movieDetail = detail ?: s.movieDetail, detailLoading = false)
                }
            }
            val base = state.value.movieDetail?.takeIf { it.movie.streamId == movie.streamId } ?: return@launch
            val enriched = runCatchingCancellable { metadata.enrich(base) }.getOrNull() ?: return@launch
            if (enriched != base) {
                state.update { s ->
                    if (s.movieDetail?.movie?.streamId != movie.streamId) s else s.copy(movieDetail = enriched)
                }
            }
        }
    }

    fun openSeries(series: IptvSeries, focusEpisodeId: Long? = null) {
        detailJob?.cancel()
        state.update {
            it.copy(
                seriesDetail = IptvSeriesDetail(series, null, null, emptyMap()),
                selectedSeason = null,
                detailLoading = true
            )
        }
        detailJob = scope.launch {
            val detail = runCatchingCancellable { repository.seriesDetail(series) }.getOrNull()
            state.update { s ->
                if (s.seriesDetail?.series?.seriesId != series.seriesId) return@update s
                val d = detail ?: s.seriesDetail
                val lastWatched = s.resumeByKey.values.filter { it.seriesId == series.seriesId }
                    .maxByOrNull { it.updatedAtMs } ?: s.history.firstOrNull { it.seriesId == series.seriesId }
                val season = d.episodesBySeason.entries.firstOrNull { (_, eps) ->
                    eps.any { it.id == (focusEpisodeId ?: lastWatched?.id) }
                }?.key ?: d.seasons.firstOrNull()
                s.copy(seriesDetail = d, selectedSeason = season, detailLoading = false)
            }
            val enriched = detail?.let { runCatchingCancellable { metadata.enrich(it) }.getOrNull() } ?: return@launch
            if (enriched != detail) {
                state.update { s ->
                    if (s.seriesDetail?.series?.seriesId != series.seriesId) s else s.copy(seriesDetail = enriched)
                }
            }
        }
    }

    suspend fun openLinkedSeries(seriesId: Long) {
        val series = runCatchingCancellable { repository.findSeries(seriesId) }.getOrNull()
        if (series == null) {
            state.update { it.copy(error = strings().iptvErrGeneric) }
            return
        }
        openSeries(series)
    }

    suspend fun requestFallbackPoster(key: String, fetch: suspend () -> String?) {
        if (key in _fallbackPosters.value) return
        val epoch = posterEpoch
        delay(POSTER_SETTLE_DELAY_MS)
        posterSlots.withPermit {
            if (epoch != posterEpoch || key in _fallbackPosters.value) return@withPermit
            val url = try {
                fetch()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } ?: return@withPermit
            currentCoroutineContext().ensureActive()
            if (epoch == posterEpoch) {
                _fallbackPosters.update { it.withIptvRow(key, url, limit = FALLBACK_POSTER_LIMIT) }
            }
        }
    }

    fun playMovie(detail: IptvMovieDetail, resume: Boolean) {
        val m = detail.movie
        val playable = IptvPlayable(
            kind = IptvSection.MOVIES,
            id = m.streamId,
            title = m.name,
            subtitle = listOfNotNull(
                detail.releaseDate?.take(YEAR_PREFIX_LEN),
                detail.genre
            ).joinToString(" · ").ifBlank { null },
            imageUrl = m.posterUrl,
            containerExtension = m.containerExtension
        )
        val start = if (resume) personal.resumePositionMs(playable.resumeKey) else 0L
        repository.setQueue(listOf(playable), 0, start)
    }

    fun playEpisode(detail: IptvSeriesDetail, episode: IptvEpisode, resume: Boolean = true) {
        val season = detail.orderedEpisodes()
        val queue = season.map { it.playable(detail.series) }
        val index = season.indexOfFirst { it.id == episode.id }.coerceAtLeast(0)
        val key = queue.getOrNull(index)?.resumeKey
        val start = if (resume && key != null) personal.resumePositionMs(key) else 0L
        repository.setQueue(queue, index, start)
    }

    suspend fun prepareContinueEpisode(entry: IptvResumeEntry): Boolean {
        val (items, index) = withContext(Dispatchers.IO) { repository.queueFor(entry) }
        repository.setQueue(items, index, entry.positionMs)
        return true
    }
}
