package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.network.JellyfinItemDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeasonalCatalogEngineTest {

    @Test
    fun `Canadian Thanksgiving cache identity follows the exact seven day row window`() {
        val holiday = SeasonalCatalogEngine.caThanksgiving(2026)
        for (offset in -7L..1L) {
            val plan = SeasonalCatalogEngine.activePlan(holiday.plusDays(offset), " ca ")
            val visible = offset in -6L..0L
            assertEquals(visible, plan.rows.any { it.id == "seasonal_picks_ca_thanksgiving" })
            assertEquals(if (visible) "halloween_ca_thanksgiving" else "halloween", plan.seasonKey)
        }
    }

    @Test
    fun `floating holiday dates are computed accurately`() {
        assertEquals(LocalDate.of(2026, 11, 26), SeasonalCatalogEngine.usThanksgiving(2026))
        assertEquals(LocalDate.of(2025, 11, 27), SeasonalCatalogEngine.usThanksgiving(2025))
        assertEquals(LocalDate.of(2026, 10, 12), SeasonalCatalogEngine.caThanksgiving(2026))
        assertEquals(LocalDate.of(2026, 4, 5), SeasonalCatalogEngine.westernEaster(2026))
        assertEquals(LocalDate.of(2027, 3, 28), SeasonalCatalogEngine.westernEaster(2027))
        assertEquals(LocalDate.of(2026, 5, 10), SeasonalCatalogEngine.mothersDay(2026))
        assertEquals(LocalDate.of(2026, 6, 21), SeasonalCatalogEngine.fathersDay(2026))
    }

    @Test
    fun `christmas window begins day after US thanksgiving and lasts through dec 26`() {
        // US Thanksgiving 2026 is Nov 26 -> still Thanksgiving
        val thanksgiving = SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 11, 26))
        assertEquals("thanksgiving", thanksgiving.seasonKey)
        assertTrue(thanksgiving.promoteNearTop)
        assertEquals("Cozy Autumn & Thanksgiving Picks", thanksgiving.rows.first().title)

        // Day after Thanksgiving (Nov 27), Dec 6, and Dec 26 -> Christmas & Holiday Season
        for (date in listOf(LocalDate.of(2026, 11, 27), LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 26))) {
            val plan = SeasonalCatalogEngine.activePlan(date)
            assertEquals("christmas", plan.seasonKey)
            assertTrue(plan.promoteNearTop)
            assertEquals(3, plan.rows.size)
            assertEquals("Christmas & Holiday Favorites", plan.rows[0].title)
            assertEquals("Holiday Comedies & Romance", plan.rows[1].title)
            assertEquals("Holiday Classics for the Whole Family", plan.rows[2].title)
            assertTrue("christmas" in plan.rows[0].keywordQueries)
        }

        // Dec 27 switches to New Year's
        val dec27 = SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 12, 27))
        assertEquals("new_years", dec27.seasonKey)
        assertEquals("Ring in the New Year", dec27.rows.first().title)
    }

    @Test
    fun `year-round holidays and seasons resolve cleanly across calendar dates`() {
        assertEquals("new_years", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 1, 2)).seasonKey)
        assertEquals("winter_awards", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 1, 15)).seasonKey)

        val valentines = SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 2, 14))
        assertEquals("valentines", valentines.seasonKey)
        assertTrue(valentines.promoteNearTop)
        assertEquals("Valentine's Day & Date Night", valentines.rows.first().title)

        assertEquals("awards_season", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 2, 25)).seasonKey)

        val stPatricks = SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 3, 17))
        assertEquals("st_patricks", stPatricks.seasonKey)
        assertTrue(stPatricks.promoteNearTop)

        val easter = SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 4, 2))
        assertEquals("easter", easter.seasonKey)
        assertTrue(easter.promoteNearTop)

        assertEquals("spring", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 4, 20)).seasonKey)
        assertEquals("mothers_day", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 5, 10)).seasonKey)
        assertEquals("fathers_day", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 6, 21)).seasonKey)
        assertEquals("july4", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 7, 4), region = "US").seasonKey)
        assertEquals("summer", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 7, 4), region = "GB").seasonKey)
        assertEquals("summer", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 8, 12)).seasonKey)
        assertEquals("early_autumn", SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 9, 14)).seasonKey)

        val halloweenUs = SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 10, 10), region = "US")
        assertEquals("halloween", halloweenUs.seasonKey)
        assertEquals(3, halloweenUs.rows.size)

        val halloweenCa = SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 10, 10), region = "CA")
        assertEquals("halloween_ca_thanksgiving", halloweenCa.seasonKey)
        assertTrue(halloweenCa.rows.any { it.id == "seasonal_picks_ca_thanksgiving" })
    }

    @Test
    fun `matchLibraryTitles uses word boundaries and honors excluded genres`() {
        val christmasFamilySpec = SeasonalCatalogEngine.activePlan(LocalDate.of(2026, 12, 6)).rows[2]
        val index = listOf(
            JellyfinItemDto(
                id = "1",
                name = "Elf",
                type = "Movie",
                genres = listOf("Comedy", "Family"),
                communityRating = 7.1
            ),
            JellyfinItemDto(
                id = "2",
                name = "Selfless",
                type = "Movie",
                genres = listOf("Sci-Fi"),
                communityRating = 7.5
            ),
            JellyfinItemDto(
                id = "3",
                name = "Black Christmas",
                type = "Movie",
                genres = listOf("Horror"),
                communityRating = 7.0
            ),
            JellyfinItemDto(
                id = "4",
                name = "The Polar Express",
                type = "Movie",
                genres = listOf("Animation", "Family"),
                communityRating = 6.9
            ),
            JellyfinItemDto(
                id = "5",
                name = "A Charlie Brown Christmas",
                type = "Series",
                genres = listOf("Animation", "Family"),
                communityRating = 8.2
            )
        )

        val movieMatches = SeasonalCatalogEngine.matchLibraryTitles(index, christmasFamilySpec, MediaType.MOVIE)
        assertEquals(listOf("Elf", "The Polar Express"), movieMatches.map { it.name })
        assertFalse(movieMatches.any { it.name == "Selfless" })
        assertFalse(movieMatches.any { it.name == "Black Christmas" })

        val tvMatches = SeasonalCatalogEngine.matchLibraryTitles(index, christmasFamilySpec, MediaType.SERIES)
        assertEquals(listOf("A Charlie Brown Christmas"), tvMatches.map { it.name })
    }

    @Test
    fun `rankSeasonalItems deduplicates, boosts owned items, filters disliked and rotates daily`() {
        val ownedElf = UnifiedMediaItem(
            id = "tmdb_MOVIE_10719",
            tmdbId = 10719,
            jellyfinId = "jf-elf",
            mediaType = MediaType.MOVIE,
            title = "Elf",
            genres = listOf("Comedy", "Family"),
            voteAverage = 7.2,
            hdStatus = AvailabilityTier.AVAILABLE
        )
        val discoveredElf = ownedElf.copy(jellyfinId = null, hdStatus = AvailabilityTier.UNKNOWN)
        val dislikedMovie = UnifiedMediaItem(
            id = "tmdb_MOVIE_99",
            tmdbId = 99,
            mediaType = MediaType.MOVIE,
            title = "Bad Holiday Movie",
            genres = listOf("Comedy"),
            voteAverage = 5.0
        )
        val horrorMovie = UnifiedMediaItem(
            id = "tmdb_MOVIE_100",
            tmdbId = 100,
            mediaType = MediaType.MOVIE,
            title = "Krampus Horror",
            genres = listOf("Horror"),
            voteAverage = 6.5
        )
        val extraCandidates = (1..12).map { i ->
            UnifiedMediaItem(
                id = "tmdb_MOVIE_${200 + i}",
                tmdbId = 200 + i,
                mediaType = MediaType.MOVIE,
                title = "Christmas Movie $i",
                genres = listOf("Comedy"),
                voteAverage = 7.0
            )
        }
        val taste = TasteData(
            ratings = listOf(
                TasteEntry(
                    mediaType = MediaType.MOVIE,
                    tmdbId = 99,
                    title = "Bad Holiday Movie",
                    rating = TasteRating.DISLIKE
                )
            )
        )

        val day1RunA = SeasonalCatalogEngine.rankSeasonalItems(
            owned = listOf(ownedElf),
            discovered = listOf(discoveredElf, dislikedMovie, horrorMovie) + extraCandidates,
            affinity = mapOf("comedy" to 0.5),
            taste = taste,
            today = LocalDate.of(2026, 12, 6),
            profileId = "p1",
            rowId = "seasonal_picks",
            excludeGenreNames = setOf("horror")
        )
        val day1RunB = SeasonalCatalogEngine.rankSeasonalItems(
            owned = listOf(ownedElf),
            discovered = listOf(discoveredElf, dislikedMovie, horrorMovie) + extraCandidates,
            affinity = mapOf("comedy" to 0.5),
            taste = taste,
            today = LocalDate.of(2026, 12, 6),
            profileId = "p1",
            rowId = "seasonal_picks",
            excludeGenreNames = setOf("horror")
        )
        val day2 = SeasonalCatalogEngine.rankSeasonalItems(
            owned = listOf(ownedElf),
            discovered = listOf(discoveredElf, dislikedMovie, horrorMovie) + extraCandidates,
            affinity = mapOf("comedy" to 0.5),
            taste = taste,
            today = LocalDate.of(2026, 12, 7),
            profileId = "p1",
            rowId = "seasonal_picks",
            excludeGenreNames = setOf("horror")
        )

        // Deterministic within the same day
        assertEquals(day1RunA.map { it.id }, day1RunB.map { it.id })
        // Owned Elf wins deduplication and keeps playable copy at #1
        assertEquals(1, day1RunA.count { it.tmdbId == 10719 })
        assertEquals("jf-elf", day1RunA.first { it.tmdbId == 10719 }.jellyfinId)
        assertEquals(10719, day1RunA.first().tmdbId)
        // Disliked and excluded-genre items dropped
        assertFalse(day1RunA.any { it.tmdbId == 99 })
        assertFalse(day1RunA.any { it.tmdbId == 100 })
        // Order rotates subtly across days
        assertNotEquals(day1RunA.map { it.id }, day2.map { it.id })
    }

    @Test
    fun minimumRotationSeedKeepsThePinnedPrefixAndEveryItem() {
        val items = (1..10).map { UnifiedMediaItem(id = "m$it", mediaType = MediaType.MOVIE, title = "Movie $it") }
        val rowId = "polygenelubricants"
        assertEquals(Int.MIN_VALUE, rowId.hashCode())
        val result = SeasonalCatalogEngine.applyDailyFreshness(items, LocalDate.ofEpochDay(0), "", rowId)
        assertEquals(items.take(3), result.take(3))
        assertEquals(items.size, result.size)
        assertEquals(items.toSet(), result.toSet())
    }

    @Test
    fun `applyDailyFreshness keeps pinned top items stable while rotating the tail`() {
        val items = (1..10).map { i ->
            UnifiedMediaItem(id = "m$i", mediaType = MediaType.MOVIE, title = "Movie $i")
        }
        val d1 = SeasonalCatalogEngine.applyDailyFreshness(
            items,
            LocalDate.of(2026, 12, 6),
            "p1",
            "gems_for_you",
            pinnedPrefix = 3
        )
        val d1Repeat = SeasonalCatalogEngine.applyDailyFreshness(
            items,
            LocalDate.of(2026, 12, 6),
            "p1",
            "gems_for_you",
            pinnedPrefix = 3
        )
        val d2 = SeasonalCatalogEngine.applyDailyFreshness(
            items,
            LocalDate.of(2026, 12, 7),
            "p1",
            "gems_for_you",
            pinnedPrefix = 3
        )

        assertEquals(d1.map { it.id }, d1Repeat.map { it.id })
        assertEquals(listOf("m1", "m2", "m3"), d1.take(3).map { it.id })
        assertEquals(listOf("m1", "m2", "m3"), d2.take(3).map { it.id })
        assertNotEquals(d1.drop(3).map { it.id }, d2.drop(3).map { it.id })
    }
}
