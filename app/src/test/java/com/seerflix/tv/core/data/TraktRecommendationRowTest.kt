package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class TraktRecommendationRowTest {
    private fun card(type: MediaType, id: Int) =
        UnifiedMediaItem(id = "$type$id", mediaType = type, title = "Title $id")

    @Test
    fun ownedTitlesAvoidMetadataRequestsAndKeepTraktOrder() = runTest {
        val fetched = mutableListOf<Int>()
        val row = TraktRecommendationRow(
            recommend = { if (it == MediaType.MOVIE) listOf(1, 3, 4) else listOf(2) },
            owned = { type, id -> if (id == 2) card(type, id) else null },
            discover = { type, id ->
                fetched.add(id)
                delay(10L - id)
                card(type, id)
            }
        )
        assertEquals(listOf("MOVIE1", "SERIES2", "MOVIE3", "MOVIE4"), row.load(null).map { it.id })
        assertEquals(setOf(1, 3, 4), fetched.toSet())
    }

    @Test
    fun cancellationStopsInFlightAndQueuedRequests() = runTest {
        val full = CompletableDeferred<Unit>()
        var started = 0
        var stopped = 0
        val row = TraktRecommendationRow(
            recommend = { (1..50).toList() },
            owned = { _, _ -> null },
            discover = { _, _ ->
                if (++started == 4) full.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    stopped++
                }
            }
        )
        val loading = launch { row.load(MediaType.MOVIE) }
        full.await()
        loading.cancelAndJoin()
        assertEquals(4, started)
        assertEquals(started, stopped)
    }
}
