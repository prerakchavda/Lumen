package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.HomeContentCache
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.UnifiedMediaItem
import java.io.IOException

/** One catalog load: the page asked for and how it was asked. */
internal data class CatalogRequest(
    val tab: HomeTab,
    val genre: GenreFilterOption,
    val availabilityFilter: AvailabilityFilter,
    val forceRefresh: Boolean = false,
    /** Server-pushed refresh: keep the current page on screen until the new rows arrive. */
    val background: Boolean = false
)

/** What a tab switch found to show at once, before anything is fetched. */
internal enum class CachedEntry {
    /** Nothing cached: the tab is announced and loaded. */
    NONE,

    /** Cached content is on screen and is refreshed behind it. */
    SHOWN,

    /** Cached content is on screen and recent enough that nothing is fetched. */
    FRESH
}

/**
 * Cached content for [request] goes on screen without a spinner. [bundle] is the tab's last
 * snapshot when there is one; rows from the content cache alone leave the rest as it was.
 */
internal fun HomeUiState.showingCached(
    request: CatalogRequest,
    rows: List<CatalogRow>,
    featured: UnifiedMediaItem?,
    bundle: CatalogLoadBundle? = null
): HomeUiState = copy(
    activeTab = request.tab,
    selectedGenre = request.genre,
    availabilityFilter = request.availabilityFilter,
    rows = rows,
    collections = bundle?.collections ?: collections,
    playlists = bundle?.playlists?.takeIf { request.tab == HomeTab.MY_LIST } ?: playlists,
    liveTvChannels = bundle?.liveChannels ?: liveTvChannels,
    featuredItem = featured,
    isLoading = false,
    errorMessage = null,
    previewStream = null
)

/**
 * The top bar follows [request] on the first frame. [clearPreviousTab] drops the page being left;
 * [deferSpinner] leaves the spinner alone while the disk cache is still being checked.
 */
internal fun HomeUiState.enteringTab(
    request: CatalogRequest,
    clearPreviousTab: Boolean,
    deferSpinner: Boolean
): HomeUiState = copy(
    activeTab = request.tab,
    selectedGenre = request.genre,
    availabilityFilter = request.availabilityFilter,
    rows = if (clearPreviousTab) emptyList() else rows,
    featuredItem = if (clearPreviousTab) null else featuredItem,
    isLoading = if (deferSpinner) isLoading else true,
    errorMessage = null,
    previewStream = null
)

/** The disk cache also missed: show the spinner, and drop the page of another tab. */
internal fun HomeUiState.awaitingNetwork(switchingFromOtherTab: Boolean): HomeUiState = copy(
    rows = if (switchingFromOtherTab) emptyList() else rows,
    featuredItem = if (switchingFromOtherTab) null else featuredItem,
    isLoading = true
)

/**
 * A swap over content that is already on screen keeps the hero when the title the user is
 * looking at is still on the page, so nothing jumps.
 */
internal fun keepsFeaturedOnSwap(swapsOverContent: Boolean, featuredId: String?, bundle: CatalogLoadBundle): Boolean =
    swapsOverContent && featuredId != null && bundle.rows.any { row -> row.items.any { it.id == featuredId } }

/**
 * The repository answers a failed request with an empty row, so a reload that returns nothing at
 * all over the same content already on screen is an unreachable server, not an emptied library.
 */
internal fun Result<CatalogLoadBundle>.failingWhenEmptied(
    cacheKey: HomeContentCache.Key?,
    shown: Pair<HomeContentCache.Key, List<CatalogRow>>?
): Result<CatalogLoadBundle> {
    val emptied = getOrNull()?.rows?.isEmpty() == true &&
        shown != null && shown.first == cacheKey && shown.second.isNotEmpty()
    return if (emptied) Result.failure(IOException()) else this
}

/** Fresh content for [tab]. Returns this same state when revalidation brought identical data. */
internal fun HomeUiState.withFreshBundle(tab: HomeTab, bundle: CatalogLoadBundle, keepFeatured: Boolean): HomeUiState {
    val next = copy(
        rows = bundle.rows,
        collections = bundle.collections,
        playlists = if (tab == HomeTab.MY_LIST) bundle.playlists else playlists,
        liveTvChannels = bundle.liveChannels,
        featuredItem = if (keepFeatured) featuredItem else bundle.featured,
        isLoading = false
    )
    // Avoid triggering a full UI recomposition when nothing changed.
    return if (next == this) this else next
}

/**
 * A failed load. A refresh of the visible tab keeps what is on screen; content that belongs to
 * another tab is cleared so the error + Retry state shows instead of mislabelled stale rows.
 */
internal fun HomeUiState.withLoadFailure(message: String, keepsCurrentContent: Boolean): HomeUiState =
    if (keepsCurrentContent) {
        copy(isLoading = false, errorMessage = message)
    } else {
        copy(
            isLoading = false,
            errorMessage = message,
            rows = emptyList(),
            collections = emptyList(),
            liveTvChannels = emptyList(),
            featuredItem = null,
            previewStream = null
        )
    }

/** The rows the launcher's home channels are built from: Continue Watching and one discovery row. */
internal fun homeChannelItems(rows: List<CatalogRow>): Pair<List<UnifiedMediaItem>, List<UnifiedMediaItem>> {
    val continueItems = rows.firstOrNull { it.id == "continue_watching" }?.items.orEmpty()
    val channelItems = rows.firstOrNull { it.id == "trending_now" }?.items
        ?: rows.firstOrNull { it.id != "continue_watching" }?.items.orEmpty()
    return continueItems to channelItems
}
