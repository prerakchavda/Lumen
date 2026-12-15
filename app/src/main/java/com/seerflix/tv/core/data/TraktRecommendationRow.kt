package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** A request belongs to the calling screen. Cancellation stops child lookups and queued work. */
internal class TraktRecommendationRow(
    private val recommend: suspend (MediaType) -> List<Int>,
    private val owned: (MediaType, Int) -> UnifiedMediaItem?,
    private val discover: suspend (MediaType, Int) -> UnifiedMediaItem?
) {
    suspend fun load(filter: MediaType?): List<UnifiedMediaItem> = coroutineScope {
        val gate = Semaphore(MAX_METADATA_REQUESTS)
        candidates(filter).map { (type, id) ->
            async {
                owned(type, id) ?: gate.withPermit { discover(type, id) }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun candidates(filter: MediaType?): List<Pair<MediaType, Int>> = coroutineScope {
        val types = when (filter) {
            null -> listOf(MediaType.MOVIE, MediaType.SERIES)
            MediaType.MOVIE -> listOf(MediaType.MOVIE)
            else -> listOf(MediaType.SERIES)
        }
        val groups = types.map { type -> async { type to recommend(type) } }.awaitAll()
        // Interleave before resolving metadata so a slow provider cannot reorder the row.
        buildList {
            for (rank in 0 until groups.maxOf { it.second.size }) {
                for ((type, ids) in groups) {
                    if (size == ROW_LIMIT) return@buildList
                    ids.getOrNull(rank)?.let { add(type to it) }
                }
            }
        }
    }

    private companion object {
        const val ROW_LIMIT = 24
        const val MAX_METADATA_REQUESTS = 4
    }
}
