package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.feature.home.HomeTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartupHomeHandoffTest {

    private fun sampleData(
        profileId: String = "p1",
        tab: HomeTab = HomeTab.HOME
    ): AppStartupPreloader.PreloadedHomeData {
        val item = UnifiedMediaItem(
            id = "tmdb_MOVIE_1",
            tmdbId = 1,
            mediaType = MediaType.MOVIE,
            title = "Dune"
        )
        return AppStartupPreloader.PreloadedHomeData(
            profileId = profileId,
            tab = tab,
            cacheKey = null,
            rows = listOf(CatalogRow("trending", "Trending", RowStyle.POSTER, listOf(item))),
            featured = item,
            fromNetwork = false
        )
    }

    @Test
    fun `peek returns preloaded data without consuming it`() {
        val handoff = StartupHomeHandoff()
        val data = sampleData()
        handoff.put(data)

        assertEquals(data, handoff.peek())
        assertEquals(data, handoff.peek())
    }

    @Test
    fun `consume matches profile and tab once then clears`() {
        val handoff = StartupHomeHandoff()
        val data = sampleData(profileId = "p1", tab = HomeTab.HOME)
        handoff.put(data)

        assertEquals(data, handoff.consume("p1", HomeTab.HOME))
        assertNull(handoff.peek())
        assertNull(handoff.consume("p1", HomeTab.HOME))
    }

    @Test
    fun `consume with different profile or tab returns null without dropping entry`() {
        val handoff = StartupHomeHandoff()
        val data = sampleData(profileId = "p1", tab = HomeTab.MOVIES)
        handoff.put(data)

        assertNull(handoff.consume("p2", HomeTab.MOVIES))
        assertNull(handoff.consume("p1", HomeTab.HOME))
        assertEquals(data, handoff.consume("p1", HomeTab.MOVIES))
    }
}
