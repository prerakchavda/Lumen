package com.seerflix.tv.feature.home

import androidx.compose.runtime.Immutable
import com.seerflix.tv.core.data.AppUpdateInstallState
import com.seerflix.tv.core.model.AppUpdateInfo
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.HomeTabId
import com.seerflix.tv.core.model.JellyfinLibraryView
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.ReadyRequestAlert
import com.seerflix.tv.core.model.SyncPlayGroup
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.player.ResolvedPreviewStream
import kotlinx.coroutines.flow.first

enum class HomeTab(val label: String, val filter: MediaType?) {
    HOME("Home", null),
    SHOWS("TV Shows", MediaType.SERIES),
    MOVIES("Movies", MediaType.MOVIE),
    COLLECTIONS("Collections", null),
    LIVE_TV("Live TV", null),
    NEW_AND_POPULAR("New & Popular", null),
    MY_LIST("My List", null)
}

/** Tabs that show the All / Watch Now / Requestable filter (merged into their chip row). */
val HomeTab.showsAvailabilityFilter: Boolean
    get() = this == HomeTab.SHOWS || this == HomeTab.MOVIES || this == HomeTab.NEW_AND_POPULAR

fun HomeTabId.toHomeTab(): HomeTab = when (this) {
    HomeTabId.HOME -> HomeTab.HOME
    HomeTabId.SHOWS -> HomeTab.SHOWS
    HomeTabId.MOVIES -> HomeTab.MOVIES
    HomeTabId.COLLECTIONS -> HomeTab.COLLECTIONS
    HomeTabId.LIVE_TV -> HomeTab.LIVE_TV
    HomeTabId.NEW_AND_POPULAR -> HomeTab.NEW_AND_POPULAR
    HomeTabId.MY_LIST -> HomeTab.MY_LIST
}

fun HomeTab.toHomeTabId(): HomeTabId = when (this) {
    HomeTab.HOME -> HomeTabId.HOME
    HomeTab.SHOWS -> HomeTabId.SHOWS
    HomeTab.MOVIES -> HomeTabId.MOVIES
    HomeTab.COLLECTIONS -> HomeTabId.COLLECTIONS
    HomeTab.LIVE_TV -> HomeTabId.LIVE_TV
    HomeTab.NEW_AND_POPULAR -> HomeTabId.NEW_AND_POPULAR
    HomeTab.MY_LIST -> HomeTabId.MY_LIST
}

@Immutable
data class HomeUiState(
    val activeTab: HomeTab = HomeTab.HOME,
    val selectedGenre: GenreFilterOption = GenreFilterOption.ALL_GENRES.first(),
    val availabilityFilter: AvailabilityFilter = AvailabilityFilter.ALL,
    val profile: UserProfile? = null,
    val isSeerrConfigured: Boolean = true,
    val rows: List<CatalogRow> = emptyList(),
    val collections: List<CollectionSummary> = emptyList(),
    val liveTvChannels: List<LiveTvChannel> = emptyList(),
    /** Scores of games on now, by programme id (Live TV tab only). */
    val liveScores: Map<String, com.seerflix.tv.core.data.LiveGame> = emptyMap(),
    /** Channel whose programme details are open. */
    val liveTvMenuChannel: LiveTvChannel? = null,
    /** Specific EPG programme selected in the 2D time-grid (null = show current + next). */
    val liveTvMenuProgram: com.seerflix.tv.core.model.LiveTvProgram? = null,
    val libraryViews: List<JellyfinLibraryView> = emptyList(),
    val playlists: List<com.seerflix.tv.core.model.PlaylistSummary> = emptyList(),
    val activePlaylistDetails: com.seerflix.tv.core.model.PlaylistSummary? = null,
    val playlistDetailsLoading: Boolean = false,
    val showLibrariesDialog: Boolean = false,
    val readyAlerts: List<ReadyRequestAlert> = emptyList(),
    val syncPlayGroups: List<SyncPlayGroup> = emptyList(),
    val activeSyncPlayGroup: SyncPlayGroup? = null,
    val updateInfo: AppUpdateInfo? = null,
    val updateInstallState: AppUpdateInstallState = AppUpdateInstallState.Idle,
    val autoUpdateEnabled: Boolean = false,
    val activeCollectionDetails: CollectionSummary? = null,
    val collectionDetailsLoading: Boolean = false,
    val featuredItem: UnifiedMediaItem? = null,
    val previewStream: ResolvedPreviewStream? = null,
    val isPreviewMuted: Boolean = true,
    val activeDownloadCount: Int = 0,
    val has4kMovieServer: Boolean = true,
    val has4kTvServer: Boolean = true,
    val continueWatchingMenuTarget: UnifiedMediaItem? = null,
    val posterMenuTarget: UnifiedMediaItem? = null,
    val showAppearanceDialog: Boolean = false,
    val showCustomizeHomeDialog: Boolean = false,
    val showSyncPlayDialog: Boolean = false,
    val showUpdateDialog: Boolean = false,
    val actionFeedbackMessage: String? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

@Immutable
data class FeaturedHeroState(
    val featuredItem: UnifiedMediaItem? = null,
    val previewStream: ResolvedPreviewStream? = null,
    val isPreviewMuted: Boolean = true
)
