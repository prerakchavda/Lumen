package com.seerflix.tv.core.data

import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinUserDataDto
import com.seerflix.tv.core.network.SeerrEpisodeDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeMergerTest {
    private val merger = EpisodeMerger(42, 2) { "local/$it" }
    private val episode = JellyfinItemDto(
        id = "server:episode",
        indexNumber = 3,
        name = "Local",
        userData = JellyfinUserDataDto(playbackPositionTicks = 456L, played = true)
    )
    private val remote = SeerrEpisodeDto(episodeNumber = 3, seasonNumber = 2, name = "Remote", airDate = "2026-01-02")

    @Test
    fun matchingEpisodeKeepsPlaybackStateAndUsesMetadataAirDate() {
        val item = merger.merge(listOf(episode), listOf(remote)).single()
        assertEquals(episode.id, item.id)
        assertEquals("Local", item.name)
        assertEquals("local/server:episode", item.stillUrl)
        assertEquals(456L, item.resumePositionTicks)
        assertTrue(item.isAvailableInJellyfin)
        assertTrue(item.isWatched)
        assertEquals(remote.airDate, item.airDate)
    }

    @Test
    fun missingAndUnnumberedEpisodesRemainDistinct() {
        val extra = episode.copy(id = "extra", indexNumber = null)
        val future = remote.copy(episodeNumber = 4, stillPath = "/preview.jpg")
        val result = merger.merge(listOf(episode, extra), listOf(future, remote))
        assertEquals(listOf("extra", episode.id, "tmdb_42_s2_e4"), result.map { it.id })
        assertFalse(result.last().isAvailableInJellyfin)
        assertEquals("https://image.tmdb.org/t/p/w780/preview.jpg", result.last().stillUrl)
    }

    @Test
    fun singleProviderOrderIsPreserved() {
        val library = listOf(episode, episode.copy(indexNumber = 1))
        val metadata = listOf(remote, remote.copy(episodeNumber = 1))
        assertEquals(listOf(3, 1), merger.merge(library, emptyList()).map { it.episodeNumber })
        assertEquals(listOf(3, 1), merger.merge(emptyList(), metadata).map { it.episodeNumber })
    }
}
