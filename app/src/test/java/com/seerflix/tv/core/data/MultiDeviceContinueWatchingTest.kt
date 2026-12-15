package com.seerflix.tv.core.data

import com.seerflix.tv.core.network.CrossServerLinks
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinUserDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiDeviceContinueWatchingTest {

    private fun episode(
        id: String,
        seriesId: String = "series-1",
        season: Int,
        number: Int,
        positionTicks: Long = 0L,
        played: Boolean = false,
        lastPlayedDate: String? = null
    ) = JellyfinItemDto(
        id = id,
        name = "S${season}E$number",
        type = "Episode",
        seriesId = seriesId,
        parentIndexNumber = season,
        indexNumber = number,
        userData = JellyfinUserDataDto(
            playbackPositionTicks = positionTicks,
            played = played,
            lastPlayedDate = lastPlayedDate
        )
    )

    private fun movie(id: String, positionTicks: Long = 10_000_000L, lastPlayedDate: String? = null) =
        JellyfinItemDto(
            id = id,
            name = "Movie $id",
            type = "Movie",
            userData = JellyfinUserDataDto(
                playbackPositionTicks = positionTicks,
                played = false,
                lastPlayedDate = lastPlayedDate
            )
        )

    @Test
    fun `dedupes multiple in-progress episodes of the same show down to the most recently played one`() {
        val oldTvEp = episode(
            id = "ep-2",
            season = 1,
            number = 2,
            positionTicks = 12_000_000_000L,
            lastPlayedDate = "2026-12-01T20:00:00Z"
        )
        val newTvEp = episode(
            id = "ep-5",
            season = 1,
            number = 5,
            positionTicks = 8_000_000_000L,
            lastPlayedDate = "2026-12-03T21:00:00Z"
        )
        val otherMovie = movie("mov-1", lastPlayedDate = "2026-12-02T19:00:00Z")

        // Even if the older episode appears first, only the most recently played episode for the series survives.
        val (resume, nextUp) = CrossServerMerge.reconcileContinueWatchingAndNextUp(
            resumeItems = listOf(oldTvEp, otherMovie, newTvEp),
            nextUpItems = emptyList()
        )

        assertEquals(listOf("ep-5", "mov-1"), resume.map { it.id })
        assertTrue(nextUp.isEmpty())
    }

    @Test
    fun `drops stale unfinished earlier episode when same server Next Up has moved ahead`() {
        val staleOldTvEp = episode(
            id = "ep-2",
            season = 1,
            number = 2,
            positionTicks = 15_000_000_000L,
            played = false,
            lastPlayedDate = "2026-12-01T20:00:00Z"
        )
        val nextUpFromNewTv = episode(
            id = "ep-6",
            season = 1,
            number = 6
        )

        val (resume, nextUp) = CrossServerMerge.reconcileContinueWatchingAndNextUp(
            resumeItems = listOf(staleOldTvEp),
            nextUpItems = listOf(nextUpFromNewTv)
        )

        assertTrue(resume.isEmpty())
        assertEquals(listOf("ep-6"), nextUp.map { it.id })
    }

    @Test
    fun `keeps in-progress episode when Next Up points to the same episode`() {
        val currentEp = episode(
            id = "ep-4",
            season = 1,
            number = 4,
            positionTicks = 6_000_000_000L,
            played = false,
            lastPlayedDate = "2026-12-03T21:00:00Z"
        )
        val sameNextUp = episode(id = "ep-4", season = 1, number = 4)

        val (resume, nextUp) = CrossServerMerge.reconcileContinueWatchingAndNextUp(
            resumeItems = listOf(currentEp),
            nextUpItems = listOf(sameNextUp)
        )

        assertEquals(listOf("ep-4"), resume.map { it.id })
        assertTrue(nextUp.isEmpty())
    }

    @Test
    fun `keeps intentional rewatch of an already-played earlier episode`() {
        val rewatchEp = episode(
            id = "ep-2",
            season = 1,
            number = 2,
            positionTicks = 9_000_000_000L,
            played = true,
            lastPlayedDate = "2026-12-04T10:00:00Z"
        )
        val nextUpEp = episode(id = "ep-6", season = 1, number = 6)

        val (resume, nextUp) = CrossServerMerge.reconcileContinueWatchingAndNextUp(
            resumeItems = listOf(rewatchEp),
            nextUpItems = listOf(nextUpEp)
        )

        assertEquals(listOf("ep-2"), resume.map { it.id })
        assertTrue(nextUp.isEmpty())
    }

    @Test
    fun `does not drop home server resume episode when extra server Next Up is ahead`() {
        val links = CrossServerLinks(
            primaryOf = mapOf("s2~series-1" to "series-1"),
            copies = mapOf("series-1" to listOf("series-1", "s2~series-1"))
        )
        val homeResume = episode(
            id = "ep-4",
            seriesId = "series-1",
            season = 2,
            number = 4,
            positionTicks = 500_000L,
            played = false
        )
        val extraNextUp = episode(
            id = "s2~ep-5",
            seriesId = "s2~series-1",
            season = 2,
            number = 5
        )

        val (resume, nextUp) = CrossServerMerge.reconcileContinueWatchingAndNextUp(
            resumeItems = listOf(homeResume),
            nextUpItems = listOf(extraNextUp),
            links = links
        )

        assertEquals(listOf("ep-4"), resume.map { it.id })
        assertTrue(nextUp.isEmpty())
    }

    @Test
    fun `pickEpisodeToPlay chooses most recent in-progress episode over earlier unfinished one`() {
        val episodes = listOf(
            episode("ep-1", season = 1, number = 1, played = true, lastPlayedDate = "2026-12-01T18:00:00Z"),
            episode(
                "ep-2",
                season = 1,
                number = 2,
                positionTicks = 5_000_000L,
                lastPlayedDate = "2026-12-01T19:00:00Z"
            ),
            episode("ep-3", season = 1, number = 3, played = true, lastPlayedDate = "2026-12-02T19:00:00Z"),
            episode(
                "ep-4",
                season = 1,
                number = 4,
                positionTicks = 9_000_000L,
                lastPlayedDate = "2026-12-03T20:00:00Z"
            ),
            episode("ep-5", season = 1, number = 5)
        )

        assertEquals("ep-4", CrossServerMerge.pickEpisodeToPlay(episodes)?.id)
    }

    @Test
    fun `pickEpisodeToPlay advances past stale unfinished episode when a later episode was completed more recently`() {
        val episodes = listOf(
            episode("ep-1", season = 1, number = 1, played = true, lastPlayedDate = "2026-12-01T18:00:00Z"),
            episode(
                "ep-2",
                season = 1,
                number = 2,
                positionTicks = 12_000_000L,
                played = false,
                lastPlayedDate = "2026-12-01T19:00:00Z"
            ),
            episode("ep-3", season = 1, number = 3, played = true, lastPlayedDate = "2026-12-02T20:00:00Z"),
            episode("ep-4", season = 1, number = 4, played = true, lastPlayedDate = "2026-12-03T21:00:00Z"),
            episode("ep-5", season = 1, number = 5)
        )

        assertEquals("ep-5", CrossServerMerge.pickEpisodeToPlay(episodes)?.id)
    }
}
