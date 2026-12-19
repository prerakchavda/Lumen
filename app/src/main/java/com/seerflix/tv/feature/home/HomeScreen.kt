package com.seerflix.tv.feature.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.iptv.IPTV_CARD
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.mergeContinue
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.HomeTabId
import com.seerflix.tv.core.model.JellyfinLibraryView
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.ReadyRequestAlert
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.UiPresetPickerDialog
import com.seerflix.tv.ui.theme.NavLayoutStyle
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

@Composable
fun HomeScreen(
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onPlayDirect: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenRequests: () -> Unit,
    onSwitchProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLibrary: (MediaType) -> Unit = {},
    onOpenLibraryView: (JellyfinLibraryView) -> Unit = {},
    onPlayQueue: (List<com.seerflix.tv.core.player.QueueEntry>, Boolean) -> Unit = { _, _ -> },
    onOpenMultiview: () -> Unit = {},
    /** Opens the IPTV hub (the user's own Xtream Codes provider). */
    onOpenIptv: () -> Unit = {},
    /** An IPTV login is saved: show IPTV in the top bar. */
    showIptv: Boolean = false,
    bookmarks: List<IptvResumeEntry> = emptyList(),
    onResumeIptv: (IptvResumeEntry) -> Unit = {},
    onRemoveIptv: (String) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Back from the player/details: pick up new Continue Watching progress (no-op on first load).
    LifecycleResumeEffect(viewModel) {
        viewModel.onScreenResumed()
        onPauseOrDispose { viewModel.onScreenPaused() }
    }
    val extraActions =
        remember(viewModel, onOpenLibrary, onOpenLibraryView, onPlayQueue, onOpenMultiview, onOpenIptv, showIptv) {
            HomeExtraActions(
                onHeroVisibilityChanged = viewModel::setHeroVisible,
                onBrowseAll = onOpenLibrary,
                onOpenLibraryView = onOpenLibraryView,
                onOpenLibraries = viewModel::openLibrariesDialog,
                onDismissLibraries = viewModel::dismissLibrariesDialog,
                onOpenPlaylist = viewModel::openPlaylist,
                onDismissPlaylist = viewModel::dismissPlaylistDetails,
                onRemovePlaylistItem = viewModel::removePlaylistItem,
                onPlayQueue = onPlayQueue,
                onOpenLiveTvMenu = viewModel::openLiveTvMenu,
                onDismissLiveTvMenu = viewModel::dismissLiveTvMenu,
                onToggleLiveTvFavorite = viewModel::toggleLiveTvChannelFavorite,
                onToggleLiveTvHidden = viewModel::toggleLiveTvChannelHidden,
                onToggleLiveTvReminder = viewModel::toggleLiveTvReminder,
                onOpenMultiview = onOpenMultiview,
                onOpenIptv = onOpenIptv,
                showIptv = showIptv,
                onStartAppUpdate = viewModel::startAppUpdate,
                onCancelAppUpdate = viewModel::cancelAppUpdate,
                onResumeAppUpdateDialog = viewModel::onResumeAppUpdateDialog,
                onToggleAutoUpdate = viewModel::setAutoUpdateEnabled,
                onRateTitle = viewModel::ratePosterTitle,
                onNotInterested = viewModel::markPosterNotInterested,
                onRowItemOpened = viewModel::onRowItemOpened,
                onTabFocused = viewModel::onTabFocused
            )
        }
    val rowTitle = AppStrings.current.rowContinueWatching
    val profile = state.profile
    val includeIptv = showIptv && profile != null && !profile.isRestricted &&
        state.activeTab == HomeTab.HOME && "continue_watching" !in profile.hiddenHomeRowIds &&
        state.availabilityFilter == AvailabilityFilter.ALL &&
        state.selectedGenre.id == GenreFilterOption.ALL_GENRES.first().id
    val visibleRows = remember(state.rows, bookmarks, includeIptv, rowTitle) {
        if (includeIptv) mergeContinue(state.rows, bookmarks, rowTitle) else state.rows
    }
    HomeContent(
        state = if (visibleRows === state.rows) state else state.copy(rows = visibleRows),
        featuredStateFlow = viewModel.featuredState,
        onOpenDetails = { item ->
            if (item.id.startsWith(IPTV_CARD)) {
                bookmarks.firstOrNull { IPTV_CARD + it.key == item.id }?.let(onResumeIptv)
            } else {
                onOpenDetails(item)
            }
        },
        onPlayDirect = onPlayDirect,
        onOpenSearch = onOpenSearch,
        onOpenRequests = onOpenRequests,
        onSwitchProfile = onSwitchProfile,
        onOpenSettings = onOpenSettings,
        onSelectTab = viewModel::selectTab,
        onSelectGenre = viewModel::selectGenre,
        onSelectAvailabilityFilter = viewModel::selectAvailabilityFilter,
        onRefresh = viewModel::refresh,
        onTogglePreviewMute = viewModel::togglePreviewMute,
        onToggleFeaturedMyList = viewModel::toggleFeaturedMyList,
        onItemFocused = viewModel::onItemFocused,
        onOpenContinueWatchingOptions = viewModel::openContinueWatchingOptions,
        onDismissContinueWatchingOptions = viewModel::dismissContinueWatchingOptions,
        onRemoveFromContinueWatching = { item ->
            if (item.id.startsWith(IPTV_CARD)) {
                viewModel.dismissContinueWatchingOptions()
                onRemoveIptv(item.id.removePrefix(IPTV_CARD))
            } else {
                viewModel.removeFromContinueWatching(item)
            }
        },
        onOpenPosterOptions = viewModel::openPosterOptions,
        onDismissPosterOptions = viewModel::dismissPosterOptions,
        onQuickRequest = viewModel::quickRequestItem,
        onTogglePosterMyList = viewModel::togglePosterMyList,
        onTogglePosterWatched = viewModel::togglePosterWatched,
        onOpenCollection = viewModel::openCollection,
        onDismissCollectionDetails = viewModel::dismissCollectionDetails,
        onRequestCollectionItem = { item -> viewModel.requestCollectionItem(item) },
        onRequestAllMissingInCollection = { viewModel.requestAllMissingInCollection() },
        onOpenAppearance = viewModel::openAppearanceDialog,
        onDismissAppearance = viewModel::dismissAppearanceDialog,
        onSelectUiPreset = viewModel::selectUiPreset,
        onOpenCustomizeHome = viewModel::openCustomizeHomeDialog,
        onDismissCustomizeHome = viewModel::dismissCustomizeHomeDialog,
        onSaveHomeCustomization = viewModel::saveHomeCustomization,
        onOpenSyncPlay = viewModel::openSyncPlayDialog,
        onDismissSyncPlay = viewModel::dismissSyncPlayDialog,
        onCreateSyncPlay = viewModel::createSyncPlayGroup,
        onJoinSyncPlay = viewModel::joinSyncPlayGroup,
        onLeaveSyncPlay = viewModel::leaveSyncPlayGroup,
        onRefreshSyncPlay = viewModel::refreshSyncPlayGroups,
        onPlayReadyAlert = { alert ->
            val jfId = viewModel.resolveReadyAlertPlayId(alert)
            if (jfId != null) {
                viewModel.dismissReadyAlert(alert.requestId)
                onPlayDirect(jfId)
            } else {
                // Library index hasn't picked the title up yet: open Details instead of
                // silently ignoring the "Watch Now" press.
                onOpenDetails(
                    UnifiedMediaItem(
                        id = "tmdb_${alert.tmdbId}",
                        tmdbId = alert.tmdbId,
                        mediaType = alert.mediaType,
                        title = alert.title,
                        posterUrl = alert.posterUrl
                    )
                )
            }
        },
        onDismissReadyAlert = viewModel::dismissReadyAlert,
        onOpenUpdateDialog = viewModel::openUpdateDialog,
        onDismissUpdateDialog = viewModel::dismissUpdateDialog,
        previewHttpClient = viewModel.previewHttpClient,
        extraActions = extraActions
    )
}

/** Callbacks shared by library, playlist, queue, Live TV and update screens. */
@androidx.compose.runtime.Immutable
data class HomeExtraActions(
    val onBrowseAll: (MediaType) -> Unit = {},
    val onOpenLibraryView: (JellyfinLibraryView) -> Unit = {},
    val onOpenLibraries: () -> Unit = {},
    val onDismissLibraries: () -> Unit = {},
    val onOpenPlaylist: (com.seerflix.tv.core.model.PlaylistSummary) -> Unit = {},
    val onDismissPlaylist: () -> Unit = {},
    val onRemovePlaylistItem: (playlistId: String, entryId: String) -> Unit = { _, _ -> },
    val onPlayQueue: (entries: List<com.seerflix.tv.core.player.QueueEntry>, shuffle: Boolean) -> Unit = { _, _ -> },
    val onOpenLiveTvMenu: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit = { _, _ -> },
    val onDismissLiveTvMenu: () -> Unit = {},
    val onToggleLiveTvFavorite: (LiveTvChannel) -> Unit = {},
    val onToggleLiveTvHidden: (LiveTvChannel) -> Unit = {},
    val onToggleLiveTvReminder: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram) -> Unit = { _, _ -> },
    /** Opens Live TV Multiview (2–4 channels at once). */
    val onOpenMultiview: () -> Unit = {},
    /** Opens the IPTV hub; [showIptv] puts it in the top bar (a login is saved). */
    val onOpenIptv: () -> Unit = {},
    val showIptv: Boolean = false,
    val onStartAppUpdate: () -> Unit = {},
    val onCancelAppUpdate: () -> Unit = {},
    val onResumeAppUpdateDialog: () -> Unit = {},
    val onToggleAutoUpdate: (Boolean) -> Unit = {},
    /** Whether the hero billboard is on screen (trailer work is skipped while it isn't). */
    val onHeroVisibilityChanged: (Boolean) -> Unit = {},
    /** Thumbs down / up / love from the poster menu (null clears). */
    val onRateTitle: (UnifiedMediaItem, com.seerflix.tv.core.data.TasteRating?) -> Unit = { _, _ -> },
    val onNotInterested: (UnifiedMediaItem) -> Unit = {},
    /** A title was opened from this Home row (rows the profile uses move up). */
    val onRowItemOpened: (rowId: String) -> Unit = {},
    /** Focus highlighted a tab in the top bar: pre-warm its cached rows into RAM. */
    val onTabFocused: (HomeTab) -> Unit = {}
)

@Composable
fun HomeContent(
    state: HomeUiState,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onPlayDirect: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenRequests: () -> Unit,
    onSwitchProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectTab: (HomeTab) -> Unit,
    onRefresh: () -> Unit,
    onTogglePreviewMute: () -> Unit,
    onItemFocused: (UnifiedMediaItem) -> Unit,
    onSelectGenre: (GenreFilterOption) -> Unit = {},
    onSelectAvailabilityFilter: (AvailabilityFilter) -> Unit = {},
    onToggleFeaturedMyList: () -> Unit = {},
    onOpenContinueWatchingOptions: (UnifiedMediaItem) -> Unit = {},
    onDismissContinueWatchingOptions: () -> Unit = {},
    onRemoveFromContinueWatching: (UnifiedMediaItem) -> Unit = {},
    onOpenPosterOptions: (UnifiedMediaItem) -> Unit = {},
    onDismissPosterOptions: () -> Unit = {},
    onQuickRequest: (UnifiedMediaItem, Boolean) -> Unit = { _, _ -> },
    onTogglePosterMyList: (UnifiedMediaItem) -> Unit = {},
    onTogglePosterWatched: (UnifiedMediaItem) -> Unit = {},
    onOpenCollection: (boxSetId: String, title: String, tmdbCollectionId: Int?) -> Unit = { _, _, _ -> },
    onDismissCollectionDetails: () -> Unit = {},
    onRequestCollectionItem: (UnifiedMediaItem) -> Unit = {},
    onRequestAllMissingInCollection: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    onDismissAppearance: () -> Unit = {},
    onSelectUiPreset: (UiPreset) -> Unit = {},
    onOpenCustomizeHome: () -> Unit = {},
    onDismissCustomizeHome: () -> Unit = {},
    onSaveHomeCustomization: (List<String>, List<String>, List<String>, HomeTabId) -> Unit = { _, _, _, _ -> },
    onOpenSyncPlay: () -> Unit = {},
    onDismissSyncPlay: () -> Unit = {},
    onCreateSyncPlay: (String) -> Unit = {},
    onJoinSyncPlay: (String) -> Unit = {},
    onLeaveSyncPlay: () -> Unit = {},
    onRefreshSyncPlay: () -> Unit = {},
    onPlayReadyAlert: (ReadyRequestAlert) -> Unit = {},
    onDismissReadyAlert: (Int) -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onDismissUpdateDialog: () -> Unit = {},
    previewHttpClient: OkHttpClient? = null,
    extraActions: HomeExtraActions = HomeExtraActions(),
    featuredStateFlow: kotlinx.coroutines.flow.StateFlow<FeaturedHeroState>? = null
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    // Attached to the active tab in whichever nav (tabs / pill bar / header) the preset uses,
    // so Back from content can hand focus to the navigation before the app exits.
    val navFocusRequester = remember { FocusRequester() }
    val navScope = rememberCoroutineScope()
    // The Netflix tabs and the Apple TV bar float over the page, whose list starts at the top of
    // the screen behind them, so D-pad Down from the nav finds nothing "below" it on its own.
    val contentEntry = remember { HomeContentEntry() }
    // Netflix: the top tabs belong to the banner and fade out once you scroll into the rows.
    var heroAtTop by remember { mutableStateOf(true) }
    var topTabsFocused by remember { mutableStateOf(false) }
    var forceShowTopTabs by remember { mutableStateOf(false) }
    val showTopTabs = heroAtTop || topTabsFocused || forceShowTopTabs
    val onBackToNav: () -> Unit = remember(navFocusRequester, navScope) {
        {
            val focused = runCatching { navFocusRequester.requestFocus() }.getOrDefault(false)
            if (!focused) {
                // The Netflix tabs are hidden while scrolled into the rows: show them, then focus.
                forceShowTopTabs = true
                navScope.launch {
                    withFrameNanos { }
                    runCatching { navFocusRequester.requestFocus() }
                }
            }
        }
    }
    val canvasExtraActions = remember(extraActions, spec.navStyle) {
        if (spec.navStyle != NavLayoutStyle.TOP_TEXT_TABS) {
            extraActions
        } else {
            extraActions.copy(onHeroVisibilityChanged = { visible ->
                heroAtTop = visible
                extraActions.onHeroVisibilityChanged(visible)
            })
        }
    }

    val profileName = state.profile?.name ?: strings.homeProfileFallback
    // Blue dot on the profile entry when something in its menu needs attention.
    val profileHasAlert = state.updateInfo != null || state.activeSyncPlayGroup != null
    var showProfileMenu by remember { mutableStateOf(false) }

    // Cached: a new Brush every recomposition invalidates the full-screen background draw.
    val canvasBg = remember(spec.preset, colors) {
        when (spec.preset) {
            UiPreset.DISNEY_PLUS ->
                Brush.verticalGradient(listOf(colors.backgroundGlow.copy(alpha = 0.45f), colors.background))
            UiPreset.NETFLIX ->
                Brush.verticalGradient(
                    0.0f to colors.backgroundGlow.copy(alpha = 0.42f),
                    0.38f to colors.background,
                    1.0f to colors.background
                )
            else -> SolidColor(colors.background)
        }
    }

    // When content under focus disappears (a tab swaps in a spinner, the last Continue Watching
    // card is removed...) nothing on Home holds focus and the content Back handler is disabled,
    // so Back would close the app. Hand focus to the nav instead; Back from the nav still exits.
    var homeHasFocus by remember { mutableStateOf(true) }
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = !homeHasFocus) { onBackToNav() }
    }
    Box(modifier = Modifier.fillMaxSize().onFocusChanged { homeHasFocus = it.hasFocus }) {
        when (spec.navStyle) {
            NavLayoutStyle.TOP_TEXT_TABS -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(canvasBg)
                ) {
                    HomeMainCanvas(
                        state = state,
                        featuredStateFlow = featuredStateFlow,
                        onOpenDetails = onOpenDetails,
                        onPlayDirect = onPlayDirect,
                        onRefresh = onRefresh,
                        onTogglePreviewMute = onTogglePreviewMute,
                        onItemFocused = onItemFocused,
                        onSelectTab = onSelectTab,
                        onSelectGenre = onSelectGenre,
                        onSelectAvailabilityFilter = onSelectAvailabilityFilter,
                        onToggleFeaturedMyList = onToggleFeaturedMyList,
                        onOpenContinueWatchingOptions = onOpenContinueWatchingOptions,
                        onOpenPosterOptions = onOpenPosterOptions,
                        onOpenCollection = onOpenCollection,
                        onPlayReadyAlert = onPlayReadyAlert,
                        onDismissReadyAlert = onDismissReadyAlert,
                        onBackToNav = onBackToNav,
                        homeHasFocus = { homeHasFocus },
                        contentEntry = contentEntry,
                        extraActions = canvasExtraActions,
                        previewHttpClient = previewHttpClient,
                        modifier = Modifier.fillMaxSize()
                    )

                    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
                    val topTabsAlpha by animateFloatAsState(
                        targetValue = if (showTopTabs) 1f else 0f,
                        animationSpec = if (reduceMotion) snap() else tween(160, easing = FastOutSlowInEasing),
                        label = "netflixTopTabsAlpha"
                    )
                    // Keep mounted permanently so scrolling across the 40dp threshold never tears
                    // down and recomposes the tab bar mid-scroll.
                    NetflixTopTabBar(
                        activeTab = state.activeTab,
                        activeDownloadCount = state.activeDownloadCount,
                        isSeerrConfigured = state.isSeerrConfigured,
                        profileName = profileName,
                        profileHasAlert = profileHasAlert,
                        strings = strings,
                        activeTabFocusRequester = navFocusRequester,
                        onSelectTab = onSelectTab,
                        onTabFocused = extraActions.onTabFocused,
                        onOpenSearch = onOpenSearch,
                        onOpenRequests = onOpenRequests,
                        onOpenProfileMenu = { showProfileMenu = true },
                        onMoveDown = { contentEntry.focusContent() },
                        // Do NOT use focusProperties { canFocus = ... } here: it applies to the bar's
                        // focusGroup and makes the whole row a single focus target, so Up lands on
                        // the empty container and Left/Right can never reach the tabs.
                        enterable = showTopTabs,
                        hideLiveTv = state.profile?.isRestricted == true,
                        showIptv = extraActions.showIptv && state.profile?.isRestricted != true,
                        onOpenIptv = extraActions.onOpenIptv,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .graphicsLayer {
                                alpha = topTabsAlpha
                                translationY = if (reduceMotion) 0f else (1f - topTabsAlpha) * -10f
                            }
                            .onFocusChanged {
                                // Only a real focus exit drops the forced show; the bar's first
                                // (unfocused) callback must not hide it before Back hands it focus.
                                if (topTabsFocused && !it.hasFocus) forceShowTopTabs = false
                                topTabsFocused = it.hasFocus
                            }
                    )
                }
            }
            NavLayoutStyle.TOP_GLASS_PILL -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(canvasBg)
                ) {
                    HomeMainCanvas(
                        state = state,
                        featuredStateFlow = featuredStateFlow,
                        onOpenDetails = onOpenDetails,
                        onPlayDirect = onPlayDirect,
                        onRefresh = onRefresh,
                        onTogglePreviewMute = onTogglePreviewMute,
                        onItemFocused = onItemFocused,
                        onSelectTab = onSelectTab,
                        onSelectGenre = onSelectGenre,
                        onSelectAvailabilityFilter = onSelectAvailabilityFilter,
                        onToggleFeaturedMyList = onToggleFeaturedMyList,
                        onOpenContinueWatchingOptions = onOpenContinueWatchingOptions,
                        onOpenPosterOptions = onOpenPosterOptions,
                        onOpenCollection = onOpenCollection,
                        onPlayReadyAlert = onPlayReadyAlert,
                        onDismissReadyAlert = onDismissReadyAlert,
                        onBackToNav = onBackToNav,
                        homeHasFocus = { homeHasFocus },
                        contentEntry = contentEntry,
                        extraActions = extraActions,
                        previewHttpClient = previewHttpClient,
                        modifier = Modifier.fillMaxSize()
                    )

                    AppleTvTopGlassBar(
                        activeTab = state.activeTab,
                        activeDownloadCount = state.activeDownloadCount,
                        isSeerrConfigured = state.isSeerrConfigured,
                        profileName = profileName,
                        profileHasAlert = profileHasAlert,
                        strings = strings,
                        activeTabFocusRequester = navFocusRequester,
                        onSelectTab = onSelectTab,
                        onTabFocused = extraActions.onTabFocused,
                        onOpenSearch = onOpenSearch,
                        onOpenRequests = onOpenRequests,
                        onOpenProfileMenu = { showProfileMenu = true },
                        onMoveDown = { contentEntry.focusContent() },
                        hideLiveTv = state.profile?.isRestricted == true,
                        showIptv = extraActions.showIptv && state.profile?.isRestricted != true,
                        onOpenIptv = extraActions.onOpenIptv,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 18.dp, start = 16.dp, end = 16.dp)
                    )
                }
            }
            NavLayoutStyle.TOP_HEADER_BAR -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(canvasBg)
                ) {
                    DisneyTopHeaderBar(
                        activeTab = state.activeTab,
                        activeDownloadCount = state.activeDownloadCount,
                        isSeerrConfigured = state.isSeerrConfigured,
                        profileName = profileName,
                        profileHasAlert = profileHasAlert,
                        strings = strings,
                        activeTabFocusRequester = navFocusRequester,
                        onSelectTab = onSelectTab,
                        onTabFocused = extraActions.onTabFocused,
                        onOpenSearch = onOpenSearch,
                        onOpenRequests = onOpenRequests,
                        onOpenProfileMenu = { showProfileMenu = true },
                        hideLiveTv = state.profile?.isRestricted == true,
                        showIptv = extraActions.showIptv && state.profile?.isRestricted != true,
                        onOpenIptv = extraActions.onOpenIptv
                    )

                    HomeMainCanvas(
                        state = state,
                        featuredStateFlow = featuredStateFlow,
                        onOpenDetails = onOpenDetails,
                        onPlayDirect = onPlayDirect,
                        onRefresh = onRefresh,
                        onTogglePreviewMute = onTogglePreviewMute,
                        onItemFocused = onItemFocused,
                        onSelectTab = onSelectTab,
                        onSelectGenre = onSelectGenre,
                        onSelectAvailabilityFilter = onSelectAvailabilityFilter,
                        onToggleFeaturedMyList = onToggleFeaturedMyList,
                        onOpenContinueWatchingOptions = onOpenContinueWatchingOptions,
                        onOpenPosterOptions = onOpenPosterOptions,
                        onOpenCollection = onOpenCollection,
                        onPlayReadyAlert = onPlayReadyAlert,
                        onDismissReadyAlert = onDismissReadyAlert,
                        onBackToNav = onBackToNav,
                        homeHasFocus = { homeHasFocus },
                        contentEntry = contentEntry,
                        extraActions = extraActions,
                        previewHttpClient = previewHttpClient,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showProfileMenu) {
        ProfileMenuDialog(
            profileName = profileName,
            isKidsMode = state.profile?.kidsMode == true,
            activeSyncPlayName = state.activeSyncPlayGroup?.groupName,
            hasUpdate = state.updateInfo != null,
            onOpenLibraries = extraActions.onOpenLibraries,
            onOpenSettings = onOpenSettings,
            onSwitchProfile = onSwitchProfile,
            onOpenSyncPlay = onOpenSyncPlay,
            onOpenCustomizeHome = onOpenCustomizeHome,
            onOpenAppearance = onOpenAppearance,
            onOpenUpdate = onOpenUpdateDialog,
            onRefresh = onRefresh,
            onOpenIptv = extraActions.onOpenIptv.takeIf { state.profile?.isRestricted != true },
            onDismiss = { showProfileMenu = false }
        )
    }

    state.continueWatchingMenuTarget?.let { target ->
        ContinueWatchingOptionsDialog(
            item = target,
            onResume = {
                onDismissContinueWatchingOptions()
                if (target.id.startsWith(IPTV_CARD)) onOpenDetails(target) else target.jellyfinId?.let(onPlayDirect)
            },
            onViewDetails = {
                onDismissContinueWatchingOptions()
                onOpenDetails(target)
            },
            onRemove = { onRemoveFromContinueWatching(target) },
            onDismiss = onDismissContinueWatchingOptions
        )
    }

    state.posterMenuTarget?.let { target ->
        if (target.boxSetId == null) {
            val has4k = if (target.mediaType == MediaType.MOVIE) state.has4kMovieServer else state.has4kTvServer
            val canRequest = state.isSeerrConfigured && (state.profile?.canSubmitRequests != false)
            PosterOptionsDialog(
                item = target,
                has4kServer = has4k,
                canSubmitRequests = canRequest,
                isKidsLocked = state.isSeerrConfigured && state.profile?.canSubmitRequests == false,
                onPlay = {
                    onDismissPosterOptions()
                    target.jellyfinId?.let(onPlayDirect)
                },
                onRequestHd = { onQuickRequest(target, false) },
                onRequest4k = { onQuickRequest(target, true) },
                onToggleMyList = { onTogglePosterMyList(target) },
                onToggleWatched = { onTogglePosterWatched(target) },
                onViewDetails = {
                    onDismissPosterOptions()
                    onOpenDetails(target)
                },
                onRate = { rating -> extraActions.onRateTitle(target, rating) },
                onNotInterested = { extraActions.onNotInterested(target) },
                onDismiss = onDismissPosterOptions
            )
        }
    }

    state.activeCollectionDetails?.let { collection ->
        CollectionDetailsDialog(
            collection = collection,
            isLoading = state.collectionDetailsLoading,
            onPlayItem = { item ->
                onDismissCollectionDetails()
                item.jellyfinId?.let(onPlayDirect)
            },
            onPlayQueue = { entries, shuffle ->
                onDismissCollectionDetails()
                extraActions.onPlayQueue(entries, shuffle)
            },
            onOpenItemDetails = { item ->
                onDismissCollectionDetails()
                onOpenDetails(item)
            },
            onRequestItem = onRequestCollectionItem,
            onRequestAllMissing = onRequestAllMissingInCollection,
            onDismiss = onDismissCollectionDetails
        )
    }

    state.activePlaylistDetails?.let { playlist ->
        PlaylistDetailsDialog(
            playlist = playlist,
            isLoading = state.playlistDetailsLoading,
            onPlayItem = { item ->
                extraActions.onDismissPlaylist()
                item.jellyfinId?.let(onPlayDirect)
            },
            onPlayQueue = { entries, shuffle ->
                extraActions.onDismissPlaylist()
                extraActions.onPlayQueue(entries, shuffle)
            },
            onRemoveItem = { entryId ->
                extraActions.onRemovePlaylistItem(playlist.id, entryId)
            },
            onDismiss = extraActions.onDismissPlaylist
        )
    }

    if (state.showLibrariesDialog) {
        LibrariesPickerDialog(
            libraries = state.libraryViews,
            onSelectLibrary = { lib ->
                extraActions.onDismissLibraries()
                extraActions.onOpenLibraryView(lib)
            },
            onDismiss = extraActions.onDismissLibraries
        )
    }

    state.liveTvMenuChannel?.let { channel ->
        LiveTvProgramDialog(
            channel = channel,
            options = LiveTvProgramDialogOptions(
                selectedProgram = state.liveTvMenuProgram,
                isHidden = channel.id in state.profile?.hiddenLiveChannelIds.orEmpty(),
                reminderProgramIds = state.profile?.liveTvReminders.orEmpty().mapTo(HashSet()) { it.programId },
                liveScores = state.liveScores
            ),
            actions = LiveTvProgramDialogActions(
                onWatch = {
                    extraActions.onDismissLiveTvMenu()
                    onPlayDirect(channel.id)
                },
                onToggleFavorite = { extraActions.onToggleLiveTvFavorite(channel) },
                onToggleHidden = { extraActions.onToggleLiveTvHidden(channel) },
                onToggleReminder = { program -> extraActions.onToggleLiveTvReminder(channel, program) },
                onDismiss = extraActions.onDismissLiveTvMenu
            )
        )
    }

    if (state.showAppearanceDialog) {
        UiPresetPickerDialog(
            profileName = state.profile?.name ?: strings.homeProfileFallback,
            currentPreset = state.profile?.uiPreset ?: spec.preset,
            onSelectPreset = onSelectUiPreset,
            onDismiss = onDismissAppearance
        )
    }

    if (state.showCustomizeHomeDialog && state.profile != null) {
        CustomizeHomeDialog(
            profile = state.profile,
            libraries = state.libraryViews,
            currentRows = state.rows,
            onSave = onSaveHomeCustomization,
            onDismiss = onDismissCustomizeHome
        )
    }

    if (state.showSyncPlayDialog) {
        SyncPlayDialog(
            groups = state.syncPlayGroups,
            activeGroup = state.activeSyncPlayGroup,
            onCreateGroup = onCreateSyncPlay,
            onJoinGroup = onJoinSyncPlay,
            onLeaveGroup = onLeaveSyncPlay,
            onRefresh = onRefreshSyncPlay,
            onDismiss = onDismissSyncPlay
        )
    }

    if (state.showUpdateDialog && state.updateInfo != null) {
        com.seerflix.tv.ui.components.AppUpdateDialog(
            updateInfo = state.updateInfo,
            installState = state.updateInstallState,
            autoUpdateEnabled = state.autoUpdateEnabled,
            onToggleAutoUpdate = extraActions.onToggleAutoUpdate,
            onStartUpdate = extraActions.onStartAppUpdate,
            onCancelUpdate = extraActions.onCancelAppUpdate,
            onResume = extraActions.onResumeAppUpdateDialog,
            onDismiss = onDismissUpdateDialog
        )
    }
}
