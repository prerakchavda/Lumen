package com.seerflix.tv.feature.home

import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRowEditsTest {
    private val dune = movie("dune", tmdbId = 1)
    private val heat = movie("heat", tmdbId = 2)

    @Test
    fun `restricted profiles are sent Home from Live TV and Collections`() {
        val kid = profile(kidsMode = true)

        assertEquals(HomeTab.HOME, tabAllowedFor(kid, HomeTab.LIVE_TV))
        assertEquals(HomeTab.HOME, tabAllowedFor(kid, HomeTab.COLLECTIONS))
        assertEquals(HomeTab.MOVIES, tabAllowedFor(kid, HomeTab.MOVIES))
        assertEquals(HomeTab.LIVE_TV, tabAllowedFor(profile(kidsMode = false), HomeTab.LIVE_TV))
        assertEquals(HomeTab.COLLECTIONS, tabAllowedFor(null, HomeTab.COLLECTIONS))
    }

    @Test
    fun `adding to My List puts the title first once and flags its other copies`() {
        val rows = listOf(row("my_list", heat), row("trending", dune, heat))

        val result = rows.withMyListChange(dune, inList = true)

        assertEquals(listOf("dune", "heat"), result[0].items.map { it.id })
        assertTrue(result[0].items.first().isInMyList)
        assertTrue(result[1].items.first { it.id == "dune" }.isInMyList)
        assertEquals(result, result.withMyListChange(dune, inList = true))
    }

    @Test
    fun `removing from My List drops the title and any My List row it emptied`() {
        val listed = dune.copy(isInMyList = true)
        val rows = listOf(row("my_list", listed), row("my_list_movies", listed, heat), row("trending", listed))

        val result = rows.withMyListChange(listed, inList = false)

        assertEquals(listOf("my_list_movies", "trending"), result.map { it.id })
        assertEquals(listOf("heat"), result[0].items.map { it.id })
        assertFalse(result[1].items.single().isInMyList)
    }

    @Test
    fun `a dismissed title leaves discovery rows but stays in personal ones`() {
        // Another copy of the same title, as a different library item.
        val duneCopy = dune.copy(id = "dune-4k")
        val rows = listOf(row("continue_watching", dune), row("trending", duneCopy, heat), row("because", dune))

        val result = rows.withoutDiscoveryTitle(dune)

        assertEquals(listOf("continue_watching", "trending"), result.map { it.id })
        assertEquals(listOf("heat"), result[1].items.map { it.id })
    }

    @Test
    fun `removing the last Continue Watching title removes the row`() {
        val rows = listOf(row("continue_watching", dune, heat), row("trending", dune))

        val one = rows.withoutContinueWatching("dune")
        assertEquals(listOf("heat"), one[0].items.map { it.id })
        assertSame(rows[1], one[1])

        assertEquals(listOf("trending"), one.withoutContinueWatching("heat").map { it.id })
    }

    @Test
    fun `a request marks every copy of the title pending in the requested quality only`() {
        val sameTitle = dune.copy(id = "dune-other")
        val show = dune.copy(id = "show", mediaType = MediaType.SERIES)

        val hd = pendingRequestMarker(dune, is4k = false)
        assertEquals(AvailabilityTier.PENDING, hd(dune).hdStatus)
        assertEquals(dune.uhdStatus, hd(dune).uhdStatus)
        assertEquals(AvailabilityTier.PENDING, hd(sameTitle).hdStatus)
        assertSame(heat, hd(heat))
        // A movie and a series can share a TMDB id.
        assertSame(show, hd(show))

        val uhd = pendingRequestMarker(dune, is4k = true)
        assertEquals(AvailabilityTier.PENDING, uhd(dune).uhdStatus)
        assertEquals(dune.hdStatus, uhd(dune).hdStatus)
    }

    @Test
    fun `mapItem changes only the named title and ifId only the matching one`() {
        val rows = listOf(row("trending", dune, heat))

        val watched = rows.mapItem("dune") { it.copy(isWatched = true) }

        assertTrue(watched[0].items[0].isWatched)
        assertFalse(watched[0].items[1].isWatched)
        assertTrue(dune.ifId("dune") { it.copy(isWatched = true) }?.isWatched == true)
        assertSame(heat, heat.ifId("dune") { it.copy(isWatched = true) })
        assertEquals(null, null.ifId("dune") { it })
    }

    private fun movie(id: String, tmdbId: Int) =
        UnifiedMediaItem(id = id, title = id, mediaType = MediaType.MOVIE, tmdbId = tmdbId)

    private fun row(id: String, vararg items: UnifiedMediaItem) =
        CatalogRow(id = id, title = id, style = RowStyle.POSTER, items = items.toList())

    private fun profile(kidsMode: Boolean) = UserProfile(
        id = "p",
        name = "p",
        jellyfinUserId = "u",
        jellyfinToken = "t",
        kidsMode = kidsMode
    )
}
