package com.seerflix.tv.core.iptv

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import org.junit.Assert.*
import org.junit.Test

class IptvProgressTest {
    private val first = IptvPlayable(IptvSection.SERIES, 5L, "Show", seriesId = 7L)
    private val second = first.copy(id = 6L)
    private val start = IptvProgress(emptyList(), emptyList())
    private val done = first.bookmark(92000L, 100000L, 1L)
    private val next = second.bookmark(0L, 0L, 2L)

    @Test fun queueCrossesSeasonGapsAndDeduplicatesEpisodes() {
        val series = IptvSeries(7L, "Show", null, null, null, null, null, null, null, null)
        fun episode(id: Long, season: Int, number: Int) =
            IptvEpisode(id, 7L, season, number, "Episode", null, null, null, "mp4")
        val a = episode(1L, 1, 1)
        val b = episode(2L, 1, 2)
        val c = episode(3L, 3, 1)
        val show = IptvSeriesDetail(series, null, null, mapOf(3 to listOf(c), 1 to listOf(b, a, b)))
        assertEquals(listOf(a, b, c), show.orderedEpisodes())
    }

    @Test fun completionKeepsHistoryAndQueuesNextOnce() {
        val progress = start.record(done, next).record(done, next)
        assertEquals(listOf(done), progress.history)
        assertEquals(listOf(next), progress.resume)
        assertEquals(progress, progress.record(next.copy(positionMs = 2000L)))
        assertTrue(progress.record(done, manual = false).history.isEmpty())
    }

    @Test fun retryPreservesDurationAndEarlierBookmark() {
        val partial = done.copy(positionMs = 70000L)
        val saved = start.record(partial)
        assertEquals(saved, saved.record(partial.copy(positionMs = 1000L)))
        assertEquals(100000L, saved.record(partial.copy(durationMs = 0L)).resume.single().durationMs)
        assertEquals(listOf(1000L, 3000L, 7000L, null), (0..3).map(::recoveryDelayMs))
    }

    @Test fun staleProgressCannotUndoNewerCompletion() {
        val completed = start.record(done.copy(updatedAtMs = 100L), next)
        assertEquals(completed, completed.record(done.copy(positionMs = 70000L, updatedAtMs = 99L)))
    }

    @Test fun mergingHomeTwiceDoesNotDuplicateIptvCards() {
        val firstMerge = mergeContinue(emptyList(), listOf(next), "Continue")
        assertEquals(firstMerge, mergeContinue(firstMerge, listOf(next), "Continue"))
    }

    @Test fun existingProgressInNextEpisodeSurvivesCompletion() {
        val partial = next.copy(positionMs = 61000L)
        assertEquals(listOf(partial), start.record(partial).record(done, next).resume)
    }

    @Test fun homeMergesWithoutLosingJellyfinOrDuplicatingShows() {
        val local = UnifiedMediaItem(id = "5", lastPlayedMs = 3L, title = "Movie", mediaType = MediaType.MOVIE)
        val row = CatalogRow("continue_watching", "Continue", RowStyle.CONTINUE_WATCHING, listOf(local))
        val merged = mergeContinue(listOf(row), listOf(done, next), "Continue").single()
        assertEquals(listOf("5", "xtream:series:6"), merged.items.map { it.id })
        assertTrue(merged.items.last().isNextUp)
        assertEquals(920000000L, mergeContinue(emptyList(), listOf(done), "Continue").single().items.single().resumePositionTicks)
        assertEquals(listOf(row), mergeContinue(listOf(row), emptyList(), "Continue"))
    }
}
