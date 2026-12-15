package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

class SeerrChartProvider @Inject constructor(private val seerrApi: SeerrApi) {
    internal class Card(
        val result: SeerrMediaResultDto,
        val rating: String?,
        val movieDetails: SeerrMovieDetailsDto? = null
    )

    private data class Key(val id: Int, val type: MediaType, val language: String, val region: String)

    private class Lookup(val card: Card?)
    private class Cached(val card: Card, val created: Long = System.nanoTime())

    private val cache = LinkedHashMap<Key, Cached>()
    private val pending = ConcurrentHashMap<Key, CompletableDeferred<Lookup?>>()

    // A cancelled owner releases its waiters to elect one replacement. Cancelling a waiter
    // never cancels the provider request. A completed lookup may itself contain no card.
    internal suspend fun card(id: Int, type: MediaType, language: String, region: String): Card? {
        val key = Key(id, type, language, region)
        while (true) {
            currentCoroutineContext().ensureActive()
            val mine = CompletableDeferred<Lookup?>()
            val owner = pending.putIfAbsent(key, mine)
            if (owner == null) return load(key, mine)
            val shared = owner.await()
            if (shared != null) return shared.card
        }
    }

    private suspend fun load(key: Key, mine: CompletableDeferred<Lookup?>): Card? {
        var outcome: Lookup? = null
        try {
            val cached = synchronized(cache) { cache[key] }
            val card = cached?.takeIf { System.nanoTime() - it.created < TTL_NANOS }?.card
                ?: runCatchingCancellable { fetch(key) }.getOrNull()?.also { remember(key, it) }
            outcome = Lookup(card)
            return card
        } finally {
            pending.remove(key, mine)
            mine.complete(outcome)
        }
    }

    private fun remember(key: Key, card: Card) {
        synchronized(cache) {
            cache.remove(key)
            cache[key] = Cached(card)
            if (cache.size > CAPACITY) cache.remove(cache.keys.first())
        }
    }

    private suspend fun fetch(key: Key): Card {
        return if (key.type == MediaType.MOVIE) {
            val d = seerrApi.getMovieDetails(key.id, language = key.language)
            Card(
                SeerrMediaResultDto(
                    id = d.id,
                    mediaType = "movie",
                    title = d.title,
                    overview = d.overview,
                    releaseDate = d.releaseDate,
                    posterPath = d.posterPath,
                    backdropPath = d.backdropPath,
                    voteAverage = d.voteAverage,
                    adult = d.adult,
                    mediaInfo = d.mediaInfo
                ),
                d.certification(key.region),
                d
            )
        } else {
            val d = seerrApi.getTvDetails(key.id, language = key.language)
            Card(
                SeerrMediaResultDto(
                    id = d.id,
                    mediaType = "tv",
                    name = d.name,
                    overview = d.overview,
                    firstAirDate = d.firstAirDate,
                    posterPath = d.posterPath,
                    backdropPath = d.backdropPath,
                    voteAverage = d.voteAverage,
                    mediaInfo = d.mediaInfo
                ),
                d.certification(key.region)
            )
        }
    }

    private companion object {
        const val CAPACITY = 400
        const val TTL_NANOS = 600_000_000_000L
    }
}
