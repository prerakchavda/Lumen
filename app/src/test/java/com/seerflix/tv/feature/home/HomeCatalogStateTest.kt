package com.seerflix.tv.feature.home

import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.PlaylistSummary
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Home shows while a tab is entered, loaded from cache, refreshed and when a load fails. */
class HomeCatalogStateTest {
    private val dune = movie("dune")
    private val heat = movie("heat")
    private val trending = row("trending_now", dune)
    private val continueWatching = row("continue_watching", heat)
    private val saga = CollectionSummary(id = "saga", name = "Saga")
    private val mix = PlaylistSummary(id = "mix", name = "Mix")
    private val onMovies = HomeUiState(
        activeTab = HomeTab.MOVIES,
        rows = listOf(trending),
        featuredItem = dune,
        playlists = listOf(mix),
        isLoading = false,
        errorMessage = "old error"
    )

    @Test
    fun `cached rows go on screen without a spinner and clear the old error`() {
        val loading = onMovies.copy(isLoading = true)

        val state = loading.showingCached(request(HomeTab.SHOWS), listOf(continueWatching), heat)

        assertEquals(HomeTab.SHOWS, state.activeTab)
        assertEquals(listOf(continueWatching), state.rows)
        assertEquals(heat, state.featuredItem)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals(listOf(mix), state.playlists)
    }

    @Test
    fun `a tab snapshot brings its collections, and its playlists only on My List`() {
        val other = PlaylistSummary(id = "other", name = "Other")
        val snapshot = bundle(collections = listOf(saga), playlists = listOf(other))

        val shows = onMovies.showingCached(request(HomeTab.SHOWS), emptyList(), null, snapshot)
        val myList = onMovies.showingCached(request(HomeTab.MY_LIST), emptyList(), null, snapshot)

        assertEquals(listOf(saga), shows.collections)
        assertEquals(listOf(mix), shows.playlists)
        assertEquals(listOf(other), myList.playlists)
    }

    @Test
    fun `entering a tab keeps the page being left until the disk cache has answered`() {
        val state = onMovies.enteringTab(request(HomeTab.SHOWS), clearPreviousTab = false, deferSpinner = true)

        assertEquals(HomeTab.SHOWS, state.activeTab)
        assertEquals(listOf(trending), state.rows)
        assertEquals(dune, state.featuredItem)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    @Test
    fun `entering a tab that has no cache clears the previous page and shows the spinner`() {
        val state = onMovies.enteringTab(request(HomeTab.LIVE_TV), clearPreviousTab = true, deferSpinner = false)

        assertTrue(state.rows.isEmpty())
        assertNull(state.featuredItem)
        assertTrue(state.isLoading)
    }

    @Test
    fun `a disk cache miss shows the spinner and drops another tab's rows only`() {
        val sameTab = onMovies.awaitingNetwork(switchingFromOtherTab = false)
        val otherTab = onMovies.awaitingNetwork(switchingFromOtherTab = true)

        assertTrue(sameTab.isLoading)
        assertEquals(listOf(trending), sameTab.rows)
        assertTrue(otherTab.rows.isEmpty())
        assertNull(otherTab.featuredItem)
    }

    @Test
    fun `the hero stays through a refresh only while its title is still on the page`() {
        val fresh = bundle(rows = listOf(trending))

        assertTrue(keepsFeaturedOnSwap(true, "dune", fresh))
        assertFalse(keepsFeaturedOnSwap(true, "heat", fresh))
        assertFalse(keepsFeaturedOnSwap(false, "dune", fresh))
        assertFalse(keepsFeaturedOnSwap(true, null, fresh))
    }

    @Test
    fun `fresh rows replace the page and its hero`() {
        val fresh = bundle(rows = listOf(continueWatching), featured = heat)

        val replaced = onMovies.copy(isLoading = true).withFreshBundle(HomeTab.MOVIES, fresh, keepFeatured = false)
        val kept = onMovies.withFreshBundle(HomeTab.MOVIES, fresh, keepFeatured = true)

        assertEquals(listOf(continueWatching), replaced.rows)
        assertEquals(heat, replaced.featuredItem)
        assertFalse(replaced.isLoading)
        assertEquals(listOf(mix), replaced.playlists)
        assertEquals(dune, kept.featuredItem)
    }

    @Test
    fun `a refresh that brought the same content leaves the state untouched`() {
        val loaded = onMovies.copy(playlists = emptyList())
        val same = bundle(rows = listOf(trending), featured = dune)

        assertSame(loaded, loaded.withFreshBundle(HomeTab.MOVIES, same, keepFeatured = false))
    }

    @Test
    fun `a failed refresh of the visible tab keeps its rows`() {
        val state = onMovies.copy(isLoading = true).withLoadFailure("offline", keepsCurrentContent = true)

        assertEquals(listOf(trending), state.rows)
        assertEquals("offline", state.errorMessage)
        assertFalse(state.isLoading)
    }

    @Test
    fun `a failed load of another tab clears the stale page so the error shows`() {
        val state = onMovies.copy(collections = listOf(saga)).withLoadFailure("offline", keepsCurrentContent = false)

        assertTrue(state.rows.isEmpty())
        assertTrue(state.collections.isEmpty())
        assertNull(state.featuredItem)
        assertEquals("offline", state.errorMessage)
    }

    @Test
    fun `launcher channels use Continue Watching and Trending, else the first other row`() {
        val popular = row("popular", movie("alien"))

        val (continueItems, channelItems) = homeChannelItems(listOf(continueWatching, popular, trending))
        val (noContinue, fallback) = homeChannelItems(listOf(popular))

        assertEquals(listOf(heat), continueItems)
        assertEquals(listOf(dune), channelItems)
        assertTrue(noContinue.isEmpty())
        assertEquals(popular.items, fallback)
        assertTrue(homeChannelItems(listOf(continueWatching)).second.isEmpty())
    }

    private fun request(tab: HomeTab) =
        CatalogRequest(tab, GenreFilterOption.ALL_GENRES.first(), AvailabilityFilter.ALL)

    private fun bundle(
        rows: List<CatalogRow> = emptyList(),
        collections: List<CollectionSummary> = emptyList(),
        playlists: List<PlaylistSummary> = emptyList(),
        featured: UnifiedMediaItem? = null
    ) = CatalogLoadBundle(rows, collections, playlists, liveChannels = emptyList(), featured = featured)

    private fun movie(id: String) = UnifiedMediaItem(id = id, title = id, mediaType = MediaType.MOVIE)

    private fun row(id: String, vararg items: UnifiedMediaItem) =
        CatalogRow(id = id, title = id, style = RowStyle.POSTER, items = items.toList())
}
