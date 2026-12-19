package com.seerflix.tv.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AppUpdateChecker
import com.seerflix.tv.core.data.AppUpdateInstaller
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.HomeContentCache
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.data.homeCacheKeyFor
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.HomeTabId
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.ReadyRequestAlert
import com.seerflix.tv.core.model.ServerConfig
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinSocketClient
import com.seerflix.tv.core.network.MediaClient
import com.seerflix.tv.core.network.ServerEvent
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.SyncPlayManager
import com.seerflix.tv.core.player.YouTubeTrailerResolver
import com.seerflix.tv.core.tv.TvChannelSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    private val trailerResolver: YouTubeTrailerResolver,
    private val tvChannelSyncManager: TvChannelSyncManager,
    private val syncPlayManager: SyncPlayManager,
    private val appUpdateChecker: AppUpdateChecker,
    private val appUpdateInstaller: AppUpdateInstaller,
    private val playbackManager: com.seerflix.tv.core.player.JellyfinPlaybackManager,
    private val prefs: SessionPreferences,
    /** Honours the self-signed-certificate toggle; used by the hero trailer preview player. */
    @MediaClient val previewHttpClient: OkHttpClient,
    /** Last good rows per (profile, tab, genre, filter): painted instantly, then revalidated. */
    private val homeContentCache: HomeContentCache,
    /** Warmed startup rows from the splash screen so frame 0 renders with zero spinner. */
    private val startupPreloader: com.seerflix.tv.core.data.AppStartupPreloader,
    private val liveScoresRepository: com.seerflix.tv.core.data.LiveScoresRepository,
    socketClient: JellyfinSocketClient
) : ViewModel() {

    private val initialPreload = startupPreloader.peekPreloadedHome()

    private val _uiState = MutableStateFlow(
        if (initialPreload != null && initialPreload.rows.isNotEmpty()) {
            HomeUiState(
                activeTab = initialPreload.tab,
                rows = initialPreload.rows,
                featuredItem = initialPreload.featured,
                isLoading = false
            )
        } else {
            HomeUiState()
        }
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /**
     * Dedicated flow for the focused hero billboard / compact info header so moving D-pad focus
     * between cards never recomposes the Home rows, nav bar, or LazyColumn.
     */
    private val _featuredState = MutableStateFlow(
        FeaturedHeroState(featuredItem = initialPreload?.featured)
    )
    val featuredState: StateFlow<FeaturedHeroState> = _featuredState.asStateFlow()

    /** UI strings for the active profile's language, read when a message is produced. */
    private val strings: UiStrings
        get() = stringsForLanguage(prefs.cachedUiLanguage)

    private var feedbackJob: Job? = null
    private var catalogJob: Job? = null
    private val tabLoader = HomeTabLoader(catalogRepository) { it.withoutDeleted() }
    private val syncPlay =
        HomeSyncPlayCoordinator(viewModelScope, _uiState, syncPlayManager, { strings }, ::showActionFeedback)
    private val liveActions = HomeLiveActions(
        viewModelScope,
        _uiState,
        authRepository,
        catalogRepository,
        { strings },
        ::showActionFeedback
    )

    private val collections = HomeCollectionCoordinator(
        viewModelScope,
        _uiState,
        catalogRepository,
        { strings },
        ::showActionFeedback
    )
    private val posterActions = HomePosterActions(
        viewModelScope,
        _uiState,
        _featuredState,
        catalogRepository,
        { strings },
        ::showActionFeedback
    )
    private val dialogs = HomeLibraryDialogs(
        viewModelScope,
        _uiState,
        authRepository,
        catalogRepository,
        { strings },
        ::showActionFeedback
    )
    private var auxiliaryJob: Job? = null
    private var warmTabsJob: Job? = null

    /** Cached latest [ServerConfig] so tab switches can build cache keys synchronously on Main. */
    @Volatile
    private var latestServerConfig: ServerConfig? = null

    private data class TabViewKey(
        val tab: HomeTab,
        val genreId: String,
        val availability: AvailabilityFilter
    )

    private data class TabSnapshot(
        val bundle: CatalogLoadBundle,
        val cacheKey: HomeContentCache.Key?,
        val profileSignature: List<Any?>,
        val networkLoadedAtMs: Long
    )

    /**
     * In-memory per-tab snapshots (rows, collections, playlists, Live TV, featured item) so
     * switching between tabs is a 0 ms same-frame swap with zero spinner flash and zero redundant
     * network re-fetches while data is still fresh.
     */
    /** A load in flight: its request plus what was on screen when it was asked for. */
    private data class CatalogLoad(
        val request: CatalogRequest,
        val generation: Int,
        val stateAtRequest: HomeUiState,
        val editedContent: Pair<HomeContentCache.Key, List<CatalogRow>>?,
        val showingCachedOnEntry: Boolean
    )

    /** What the network returned for a load, and whether cached content is already on screen. */
    private data class LoadedCatalog(
        val bundle: CatalogLoadBundle,
        val cacheKey: HomeContentCache.Key?,
        val profile: UserProfile,
        val overCachedContent: Boolean
    )

    private val tabSnapshots = com.seerflix.tv.core.data.BoundedCache<TabViewKey, TabSnapshot>(SNAPSHOT_LIMIT)

    /**
     * Cache key of the row content currently in [HomeUiState.rows] plus the rows as they were
     * loaded. In-place edits (My List, watched, Continue Watching) produce a different list, which
     * is written back when the user leaves that view so its cached copy doesn't resurrect them.
     */
    @Volatile
    private var displayedContent: Pair<HomeContentCache.Key, List<CatalogRow>>? =
        initialPreload?.cacheKey?.let { it to initialPreload.rows }

    /** Monotonic token so a superseded catalog load can never overwrite a newer one. */
    @Volatile
    private var catalogGeneration = 0

    /** Tab whose content is currently held in [HomeUiState.rows]/collections/live TV. */
    @Volatile
    private var lastLoadedTab: HomeTab? = initialPreload?.tab

    /** When the current tab's data last came from the network ([android.os.SystemClock.elapsedRealtime]). */
    private var lastNetworkLoadAtMs: Long =
        if (initialPreload?.fromNetwork == true) android.os.SystemClock.elapsedRealtime() else 0L

    /** True while Home is the screen on top (resumed). */
    @Volatile
    private var isScreenVisible = false
        set(value) {
            field = value
            screenVisibleFlow.value = value
        }
    private val screenVisibleFlow = MutableStateFlow(false)

    /** The server reported a library change while Home was hidden: refresh when it comes back. */
    @Volatile
    private var pendingLibraryRefresh = false

    private val heroPreview =
        HomeHeroPreviewCoordinator(viewModelScope, _uiState, _featuredState, catalogRepository, trailerResolver)
    private val updates =
        HomeUpdateCoordinator(viewModelScope, _uiState, prefs, appUpdateChecker, appUpdateInstaller) { isScreenVisible }

    init {
        viewModelScope.launchHomeLiveScores(_uiState, screenVisibleFlow, liveScoresRepository)
        // A title deleted from its Details page disappears from Home right away.
        viewModelScope.launch {
            catalogRepository.deletedItemIds.collect { deleted ->
                if (deleted.isEmpty()) return@collect
                tabSnapshots.clear()
                val before = _featuredState.value.featuredItem ?: _uiState.value.featuredItem
                val after = _uiState.updateAndGet { state ->
                    val rows = state.rows.withoutDeleted()
                    val featuredGone = before?.isDeletedBy(deleted) == true
                    state.copy(
                        rows = rows,
                        featuredItem = if (!featuredGone) {
                            state.featuredItem
                        } else {
                            rows.firstOrNull()?.items?.firstOrNull()
                        },
                        // The deleted title's trailer must not keep playing under the new hero.
                        previewStream = if (featuredGone) null else state.previewStream
                    )
                }.let { updated ->
                    val featuredGone = before?.isDeletedBy(deleted) == true
                    val nextFeatured = if (!featuredGone) before else updated.rows.firstOrNull()?.items?.firstOrNull()
                    if (featuredGone) {
                        _featuredState.update { it.copy(featuredItem = nextFeatured, previewStream = null) }
                    }
                    nextFeatured
                }
                if (after != null && after.id != before?.id) onItemFocused(after, force = true)
            }
        }
        // Live updates pushed by the server: new / removed titles (debounced, a library scan
        // sends bursts) and watch state changed on another device.
        viewModelScope.launch {
            socketClient.events
                .filterIsInstance<ServerEvent.LibraryChanged>()
                .debounce(LIBRARY_CHANGE_DEBOUNCE_MS)
                .collect {
                    tabSnapshots.clear()
                    if (isScreenVisible) refreshInBackground() else pendingLibraryRefresh = true
                }
        }
        // Another server was added, removed or signed in to: its titles join / leave the rows.
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(prefs.serversFlow, authRepository.activeProfileFlow) { servers, profile ->
                servers.filter { !it.isHome && profile?.serverCredentials?.containsKey(it.id) == true }.map { it.id }
            }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    tabSnapshots.clear()
                    if (isScreenVisible) refreshInBackground() else pendingLibraryRefresh = true
                }
        }
        viewModelScope.launch {
            socketClient.events
                .filterIsInstance<ServerEvent.UserDataChanged>()
                .debounce(USER_DATA_DEBOUNCE_MS)
                .collect {
                    catalogRepository.invalidateDetailsCache()
                    if (isScreenVisible) refreshContinueWatching()
                }
        }
        viewModelScope.launch {
            authRepository.activeProfileFlow.collect { active ->
                if (active == null) return@collect
                val previous = _uiState.value.profile
                _uiState.update { it.copy(profile = active) }
                // The launcher's Watch Next row is shared by every profile: "Ready" promotions made
                // while an adult profile was active must not stay there for this one.
                if (active.isRestricted && (
                        previous == null || previous.id != active.id ||
                            previous.effectiveRatingLimit != active.effectiveRatingLimit ||
                            previous.kidsMode != active.kidsMode
                        )
                ) {
                    // removeReadyPromotions() swallows provider errors itself.
                    viewModelScope.launch {
                        tvChannelSyncManager.removeReadyPromotions { jfId ->
                            catalogRepository.isLibraryTitleAllowed(jfId, active)
                        }
                    }
                }
                // Home stays on the back stack while the profile is edited (Manage Profiles,
                // Settings): a new rating limit / Kids mode / row layout / language must not keep
                // showing rows built under the old rules.
                if (previous != null && previous.homeContentSignature() != active.homeContentSignature()) {
                    tabSnapshots.clear()
                    val ratingChanged = previous.effectiveRatingLimit != active.effectiveRatingLimit ||
                        previous.kidsMode != active.kidsMode || previous.id != active.id
                    if (ratingChanged) {
                        heroPreview.reset()
                        continueWatchingJob?.cancel()
                        lastLoadedTab = null
                        displayedContent = null
                        _featuredState.update { it.copy(featuredItem = null, previewStream = null) }
                        _uiState.update { it.copy(rows = emptyList(), featuredItem = null, previewStream = null) }
                    }
                    val s = _uiState.value
                    loadCatalog(s.activeTab, s.selectedGenre, s.availabilityFilter)
                }
            }
        }
        viewModelScope.launch {
            prefs.serverConfigFlow.collect { cfg ->
                latestServerConfig = cfg
                _uiState.update { it.copy(isSeerrConfigured = cfg.isSeerrConfigured) }
            }
        }
        viewModelScope.launch {
            prefs.readyAlertsFlow.collect { alerts ->
                // Alerts are stored per device, not per profile, and carry no rating: a Kids /
                // rating-limited profile would see (and could play) an adult's fulfilled request.
                _uiState.update { it.copy(readyAlerts = if (it.profile?.isRestricted == true) emptyList() else alerts) }
            }
        }
        syncPlay.observe()
        viewModelScope.launch(Dispatchers.IO) {
            val initialProfile = authRepository.activeProfileFlow.first()
            val initialConfig = prefs.serverConfigFlow.first()
            latestServerConfig = initialConfig
            val rawStartTab = initialProfile?.defaultStartupTab?.toHomeTab() ?: HomeTab.HOME
            val startTab = tabAllowedFor(initialProfile, rawStartTab)
            val preloaded = initialProfile?.let { startupPreloader.consumePreloadedHome(it.id, startTab) }
            if (preloaded != null && preloaded.rows.isNotEmpty()) {
                val filteredRows = preloaded.rows.withoutDeleted()
                val featured = preloaded.featured
                lastLoadedTab = startTab
                displayedContent = preloaded.cacheKey?.let { it to filteredRows }
                tabSnapshots[TabViewKey(startTab, GenreFilterOption.ALL_GENRES.first().id, AvailabilityFilter.ALL)] =
                    TabSnapshot(
                        bundle = CatalogLoadBundle(
                            rows = filteredRows,
                            collections = emptyList(),
                            playlists = emptyList(),
                            liveChannels = emptyList(),
                            featured = featured
                        ),
                        cacheKey = preloaded.cacheKey,
                        profileSignature = initialProfile.homeContentSignature(),
                        networkLoadedAtMs = if (preloaded.fromNetwork) android.os.SystemClock.elapsedRealtime() else 0L
                    )
                _featuredState.update { it.copy(featuredItem = featured, previewStream = null) }
                _uiState.update {
                    it.copy(
                        activeTab = startTab,
                        profile = initialProfile,
                        isSeerrConfigured = prefs.isSeerrConfigured,
                        rows = filteredRows,
                        featuredItem = featured,
                        isLoading = false
                    )
                }
                if (featured != null) onItemFocused(featured, force = true)
                refreshAuxiliaryState(initialProfile)
                scheduleWarmOtherTabs(initialProfile, initialConfig, excludeTab = startTab)
                if (!preloaded.fromNetwork) {
                    // Cached rows are already painted; revalidate quietly in the background.
                    loadCatalog(
                        tab = startTab,
                        genre = GenreFilterOption.ALL_GENRES.first(),
                        availabilityFilter = AvailabilityFilter.ALL,
                        forceRefresh = false,
                        background = true
                    )
                }
            } else {
                loadCatalog(startTab, GenreFilterOption.ALL_GENRES.first(), AvailabilityFilter.ALL)
                if (initialProfile != null) {
                    scheduleWarmOtherTabs(initialProfile, initialConfig, excludeTab = startTab)
                }
            }
        }
        updates.start()
    }

    fun openAppearanceDialog() {
        _uiState.update { it.copy(showAppearanceDialog = true) }
    }

    fun dismissAppearanceDialog() {
        _uiState.update { it.copy(showAppearanceDialog = false) }
    }

    fun selectUiPreset(preset: UiPreset) = dialogs.selectUiPreset(preset)
    fun openCustomizeHomeDialog() = dialogs.openCustomizeHome()

    fun dismissCustomizeHomeDialog() {
        _uiState.update { it.copy(showCustomizeHomeDialog = false) }
    }

    fun openLibrariesDialog() = dialogs.openLibraries()

    fun dismissLibrariesDialog() {
        _uiState.update { it.copy(showLibrariesDialog = false) }
    }

    fun openPlaylist(playlist: com.seerflix.tv.core.model.PlaylistSummary) = dialogs.openPlaylist(playlist)
    fun dismissPlaylistDetails() = dialogs.dismissPlaylist()
    fun removePlaylistItem(playlistId: String, entryId: String) = dialogs.removePlaylistItem(playlistId, entryId)

    fun saveHomeCustomization(
        pinnedLibraryIds: List<String>,
        hiddenRowIds: List<String>,
        rowOrder: List<String>,
        defaultStartupTab: HomeTabId
    ) = dialogs.saveCustomization(pinnedLibraryIds, hiddenRowIds, rowOrder, defaultStartupTab)

    fun openSyncPlayDialog() = syncPlay.openSyncPlayDialog()
    fun dismissSyncPlayDialog() = syncPlay.dismissSyncPlayDialog()
    fun refreshSyncPlayGroups() = syncPlay.refreshSyncPlayGroups()
    fun createSyncPlayGroup(name: String) = syncPlay.createSyncPlayGroup(name)
    fun joinSyncPlayGroup(groupId: String) = syncPlay.joinSyncPlayGroup(groupId)
    fun leaveSyncPlayGroup() = syncPlay.leaveSyncPlayGroup()

    fun setAutoUpdateEnabled(enabled: Boolean) = updates.setAutoUpdateEnabled(enabled)
    fun openUpdateDialog() = updates.openUpdateDialog()
    fun dismissUpdateDialog() = updates.dismissUpdateDialog()
    fun startAppUpdate() = updates.startAppUpdate()
    fun cancelAppUpdate() = updates.cancelAppUpdate()
    fun onResumeAppUpdateDialog() = updates.onResumeAppUpdateDialog()

    fun setHeroVisible(visible: Boolean) = heroPreview.setHeroVisible(visible)
    fun onItemFocused(item: UnifiedMediaItem, force: Boolean = false) = heroPreview.onItemFocused(item, force)

    fun dismissReadyAlert(requestId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            prefs.dismissReadyAlert(requestId)
        }
    }

    fun resolveReadyAlertPlayId(alert: ReadyRequestAlert): String? {
        return alert.jellyfinId ?: catalogRepository.findJellyfinIdForTmdb(alert.tmdbId, alert.mediaType)
    }

    fun selectTab(tab: HomeTab) {
        val state = _uiState.value
        val effectiveTab = tabAllowedFor(state.profile, tab)
        if (state.activeTab == effectiveTab) {
            // Re-selecting the tab that is already loading: don't restart the same request.
            if (state.isLoading && catalogJob?.isActive == true) return
            val alreadyLoaded = lastLoadedTab == effectiveTab && when (effectiveTab) {
                HomeTab.COLLECTIONS -> state.collections.isNotEmpty()
                HomeTab.LIVE_TV -> state.liveTvChannels.isNotEmpty()
                else -> state.rows.isNotEmpty()
            }
            if (alreadyLoaded) return
        }
        // Home / My List have no filter bar any more, so they always show everything; otherwise a
        // "Requestable" picked on Movies would silently keep filtering Home with no visible control.
        val filter = if (effectiveTab.showsAvailabilityFilter) state.availabilityFilter else AvailabilityFilter.ALL
        loadCatalog(effectiveTab, GenreFilterOption.ALL_GENRES.first(), filter)
    }

    fun selectGenre(genre: GenreFilterOption) {
        val currentTab = _uiState.value.activeTab
        if (currentTab != HomeTab.SHOWS && currentTab != HomeTab.MOVIES) return
        if (_uiState.value.selectedGenre.id == genre.id) return
        loadCatalog(currentTab, genre, _uiState.value.availabilityFilter)
    }

    fun selectAvailabilityFilter(filter: AvailabilityFilter) {
        if (_uiState.value.availabilityFilter == filter) return
        loadCatalog(_uiState.value.activeTab, _uiState.value.selectedGenre, filter)
    }

    fun refresh() {
        loadCatalog(
            tab = _uiState.value.activeTab,
            genre = _uiState.value.selectedGenre,
            availabilityFilter = _uiState.value.availabilityFilter,
            forceRefresh = true
        )
    }

    private var continueWatchingJob: Job? = null

    // ---- Live TV ----

    fun openLiveTvMenu(channel: LiveTvChannel, program: com.seerflix.tv.core.model.LiveTvProgram? = null) =
        liveActions.openLiveTvMenu(channel, program)
    fun dismissLiveTvMenu() = liveActions.dismissLiveTvMenu()
    fun toggleLiveTvChannelHidden(channel: LiveTvChannel) = liveActions.toggleLiveTvChannelHidden(channel)
    fun toggleLiveTvReminder(channel: LiveTvChannel, program: com.seerflix.tv.core.model.LiveTvProgram) =
        liveActions.toggleLiveTvReminder(channel, program)
    fun toggleLiveTvChannelFavorite(channel: LiveTvChannel) = liveActions.toggleLiveTvChannelFavorite(channel)

    fun onScreenResumed() {
        isScreenVisible = true
        updates.onScreenResumed()
        // While Home was paused/backgrounded (or the TV was asleep), the WebSocket was closed and
        // may have missed UserDataChanged events from other devices: drop stale Details cache.
        catalogRepository.invalidateDetailsCache()
        val liveTvStale = _uiState.value.activeTab == HomeTab.LIVE_TV &&
            android.os.SystemClock.elapsedRealtime() - lastNetworkLoadAtMs > LIVE_TV_STALE_MS
        if (pendingLibraryRefresh || liveTvStale) {
            // Live TV: "On now" / the guide move on while the user is watching a channel.
            pendingLibraryRefresh = false
            refreshInBackground()
        } else {
            refreshContinueWatching()
            refreshRequestBadgeCount()
        }
    }

    private var badgeRefreshJob: Job? = null

    /** Keeps the top-bar Requests badge in sync when returning from Details or Requests. */
    private fun refreshRequestBadgeCount() {
        if (!prefs.isSeerrConfigured || _uiState.value.isLoading) return
        if (badgeRefreshJob?.isActive == true) return
        badgeRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            val count = runCatching { catalogRepository.loadActiveDownloadCount() }.getOrNull() ?: return@launch
            _uiState.update { if (it.activeDownloadCount == count) it else it.copy(activeDownloadCount = count) }
        }
    }

    fun onScreenPaused() {
        isScreenVisible = false
    }

    /** Fresh rows swapped in under the user: no spinner, hero and focus stay where they are. */
    private fun refreshInBackground() {
        val state = _uiState.value
        if (state.isLoading || catalogJob?.isActive == true || lastLoadedTab != state.activeTab) return
        loadCatalog(
            tab = state.activeTab,
            genre = state.selectedGenre,
            availabilityFilter = state.availabilityFilter,
            forceRefresh = true,
            background = true
        )
    }

    /**
     * Called whenever Home becomes visible again (e.g. back from the player or waking up after
     * watching on another device) or on `ServerEvent.UserDataChanged`. Swaps Continue Watching /
     * Next Up in place so focus and the rest of the page stay put.
     */
    fun refreshContinueWatching() {
        val state = _uiState.value
        val tab = state.activeTab
        if ((tab != HomeTab.HOME && tab != HomeTab.MOVIES && tab != HomeTab.SHOWS) ||
            state.availabilityFilter != AvailabilityFilter.ALL ||
            // A genre page has no Continue Watching row; don't inject an unfiltered one.
            state.selectedGenre.id != GenreFilterOption.ALL_GENRES.first().id
        ) {
            return
        }
        if (lastLoadedTab != tab || state.isLoading || catalogJob?.isActive == true) return
        val profile = state.profile ?: return
        val startGeneration = catalogGeneration
        // Cancel any older refresh in flight so a newer resume / UserDataChanged always wins.
        continueWatchingJob?.cancel()
        continueWatchingJob = viewModelScope.launch(Dispatchers.IO) {
            playbackManager.awaitPendingStops()
            val (allCw, allNextUp) = try {
                catalogRepository.loadContinueWatchingAndNextUp(profile.jellyfinUserId, profile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch
            }
            ensureActive()
            if (_uiState.value.profile?.id != profile.id || catalogGeneration != startGeneration) return@launch
            val cwItems = when (tab) {
                HomeTab.MOVIES -> allCw.filter { it.mediaType == MediaType.MOVIE }
                HomeTab.SHOWS -> allCw.filter { it.mediaType != MediaType.MOVIE }
                else -> allCw
            }
            val nextUpItems = if (tab == HomeTab.MOVIES) emptyList() else allNextUp
            val cwStrings = strings
            val cwTitle = profile.name.trim().takeIf { it.isNotEmpty() }
                ?.let { cwStrings.homeContinueWatchingFor.format(it) }
                ?: cwStrings.rowContinueWatching
            val hiddenRows = profile.hiddenHomeRowIds.toSet()
            val freshWatching = cwItems + nextUpItems
            var updatedRowsForCache: List<CatalogRow>? = null
            _uiState.update { s ->
                // The page may have changed to a filtered / genre view (or another tab) meanwhile.
                if (s.profile?.id != profile.id || s.activeTab != tab || s.isLoading || lastLoadedTab != tab ||
                    catalogGeneration != startGeneration ||
                    s.availabilityFilter != AvailabilityFilter.ALL ||
                    s.selectedGenre.id != GenreFilterOption.ALL_GENRES.first().id
                ) {
                    return@update s
                }
                val updated = s.rows.withViewingProgress(
                    cwItems, nextUpItems, hiddenRows, cwTitle, cwStrings.rowNextUp
                )
                // If the featured banner/header was showing an older episode of a series that just
                // moved ahead on another device, swap it to the fresh episode too.
                val liveFeatured = _featuredState.value.featuredItem ?: s.featuredItem
                val updatedFeatured = liveFeatured?.let { current ->
                    if (current.mediaType == MediaType.EPISODE && !current.seriesJellyfinId.isNullOrBlank()) {
                        freshWatching.firstOrNull {
                            it.seriesJellyfinId == current.seriesJellyfinId
                        } ?: current
                    } else {
                        freshWatching.firstOrNull { it.id == current.id } ?: current
                    }
                }
                if (updatedFeatured != liveFeatured) {
                    _featuredState.update { it.copy(featuredItem = updatedFeatured) }
                }
                if (updated === s.rows) {
                    s
                } else {
                    updatedRowsForCache = updated
                    s.copy(rows = updated)
                }
            }
            ensureActive()
            if (_uiState.value.profile?.id != profile.id || catalogGeneration != startGeneration) return@launch
            updatedRowsForCache?.let { rowsToCache ->
                displayedContent?.first?.let { cacheKey ->
                    displayedContent = cacheKey to rowsToCache
                    runCatching { homeContentCache.write(cacheKey, rowsToCache, currentJellyfinBase()) }
                }
            }
            // The launcher's Watch Next row: new progress / the next episode right after playback,
            // not only on the next full Home load.
            // (Same source as a full Home load: nothing while the user has hidden the row.)
            tvChannelSyncManager.syncWatchNextOnly(
                if ("continue_watching" in hiddenRows) emptyList() else allCw,
                profileLocked = profile.hasPin,
                keepReadyPromotion = readyPromotionFilter()
            )
        }
    }

    fun togglePreviewMute() {
        _featuredState.update { it.copy(isPreviewMuted = !it.isPreviewMuted) }
    }

    fun toggleFeaturedMyList() = posterActions.toggleFeaturedMyList()

    fun togglePosterMyList(item: UnifiedMediaItem) {
        _uiState.update { it.copy(posterMenuTarget = null) }
        posterActions.toggleMyList(item)
    }

    fun togglePosterWatched(item: UnifiedMediaItem) = posterActions.toggleWatched(item)

    // ---- Ratings & "Not interested" (0.9.8) ----

    fun ratePosterTitle(item: UnifiedMediaItem, rating: com.seerflix.tv.core.data.TasteRating?) =
        posterActions.rate(item, rating)

    fun markPosterNotInterested(item: UnifiedMediaItem) = posterActions.markNotInterested(item)

    fun onRowItemOpened(rowId: String) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch(Dispatchers.IO) { catalogRepository.recordRowOpen(profile.jellyfinUserId, rowId) }
    }

    fun openContinueWatchingOptions(item: UnifiedMediaItem) {
        _uiState.update { it.copy(continueWatchingMenuTarget = item) }
    }

    fun dismissContinueWatchingOptions() {
        _uiState.update { it.copy(continueWatchingMenuTarget = null) }
    }

    fun openPosterOptions(item: UnifiedMediaItem) {
        _uiState.update { it.copy(posterMenuTarget = item) }
    }

    fun dismissPosterOptions() {
        _uiState.update { it.copy(posterMenuTarget = null) }
    }

    fun dismissActionFeedback() {
        feedbackJob?.cancel()
        _uiState.update { it.copy(actionFeedbackMessage = null) }
    }

    fun quickRequestItem(item: UnifiedMediaItem, is4k: Boolean) = posterActions.quickRequest(item, is4k)

    private fun showActionFeedback(message: String) {
        feedbackJob?.cancel()
        _uiState.update { it.copy(actionFeedbackMessage = message) }
        feedbackJob = viewModelScope.launch {
            delay(ACTION_BANNER_MS)
            _uiState.update { it.copy(actionFeedbackMessage = null) }
        }
    }

    fun removeFromContinueWatching(item: UnifiedMediaItem) = posterActions.removeFromContinueWatching(item)

    fun openCollection(boxSetId: String, title: String, tmdbCollectionId: Int? = null) =
        collections.openCollection(boxSetId, title, tmdbCollectionId)

    fun dismissCollectionDetails() = collections.dismissCollectionDetails()

    fun requestCollectionItem(item: UnifiedMediaItem, is4k: Boolean = false) =
        collections.requestCollectionItem(item, is4k)

    fun requestAllMissingInCollection(is4k: Boolean = false) = collections.requestAllMissingInCollection(is4k)

    /**
     * Called when D-pad focus highlights a tab in the top navigation bar (before OK is pressed).
     * Quietly warms that tab's disk cache into RAM so pressing OK swaps instantaneously on Frame 0.
     */
    fun onTabFocused(tab: HomeTab) {
        if (tab == _uiState.value.activeTab || tab == HomeTab.COLLECTIONS || tab == HomeTab.LIVE_TV) return
        val profile = _uiState.value.profile ?: return
        val config = latestServerConfig ?: return
        val filter = if (tab.showsAvailabilityFilter) _uiState.value.availabilityFilter else AvailabilityFilter.ALL
        val genre = GenreFilterOption.ALL_GENRES.first()
        val viewKey = TabViewKey(tab, genre.id, filter)
        if (tabSnapshots.containsKey(viewKey)) return
        val cacheKey = prefs.homeCacheKeyFor(profile, tab, genre, filter, config) ?: return
        if (homeContentCache.peekMemory(cacheKey, currentJellyfinBase()) != null) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { homeContentCache.read(cacheKey, currentJellyfinBase()) }
        }
    }

    /**
     * After startup settles, warms disk-cached rows for the other top-level tabs into
     * [HomeContentCache]'s RAM LRU (zero network calls) so first tab switches are 0 ms RAM hits.
     */
    private fun scheduleWarmOtherTabs(profile: UserProfile, config: ServerConfig, excludeTab: HomeTab) {
        warmTabsJob?.cancel()
        warmTabsJob = viewModelScope.launch(Dispatchers.IO) {
            delay(WARM_TABS_DELAY_MS)
            val defaultGenre = GenreFilterOption.ALL_GENRES.first()
            val tabsToWarm = listOf(
                HomeTab.HOME,
                HomeTab.NEW_AND_POPULAR,
                HomeTab.SHOWS,
                HomeTab.MOVIES,
                HomeTab.MY_LIST
            ).filter { it != excludeTab }
            val jfBase = currentJellyfinBase()
            tabsToWarm.forEach { tab ->
                val key = prefs.homeCacheKeyFor(profile, tab, defaultGenre, AvailabilityFilter.ALL, config)
                    ?: return@forEach
                runCatching { homeContentCache.read(key, jfBase) }
            }
        }
    }

    private fun loadCatalog(
        tab: HomeTab,
        genre: GenreFilterOption,
        availabilityFilter: AvailabilityFilter,
        forceRefresh: Boolean = false,
        /** Server-pushed refresh: keep the current page on screen until the new rows arrive. */
        background: Boolean = false
    ) {
        // Main-confined: it is also called from IO (init, Customize Home), and the
        // job / generation bookkeeping below must not interleave with a tab press on Main.
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                loadCatalog(tab, genre, availabilityFilter, forceRefresh, background)
            }
            return
        }
        // Cancel any in-flight load so rapid tab/filter switching can't race and let a stale
        // (slower) response overwrite the rows of the tab the user actually selected.
        catalogJob?.cancel()
        // A Continue Watching refresh in flight belongs to the page being left.
        continueWatchingJob?.cancel()
        val generation = ++catalogGeneration
        val currentState = _uiState.value
        val request = CatalogRequest(tab, genre, availabilityFilter, forceRefresh, background)
        val editedContent = snapshotEdits(currentState)
        if (forceRefresh) tabSnapshots.remove(request.viewKey())

        val entry = showCachedOnEntry(request, currentState.profile, editedContent)
        // Freshly loaded from the network recently: zero network churn, zero post-switch row jump.
        if (entry == CachedEntry.FRESH) return
        val showingCachedOnEntry = entry == CachedEntry.SHOWN
        val deferClearForDiskCache = announceTab(request, showingCachedOnEntry)
        val load = CatalogLoad(request, generation, currentState, editedContent, showingCachedOnEntry)
        catalogJob = viewModelScope.launch(Dispatchers.IO) { fetchCatalog(this, load, deferClearForDiskCache) }
    }

    private fun CatalogRequest.viewKey() = TabViewKey(tab, genre.id, availabilityFilter)

    /**
     * Snapshot in-place edits (My List, watched, removed CW) of the page being left NOW so
     * switching away and back preserves every edit instantaneously.
     */
    private fun snapshotEdits(currentState: HomeUiState): Pair<HomeContentCache.Key, List<CatalogRow>>? {
        val editedContent = displayedContent?.let { (key, original) ->
            currentState.rows.takeIf { it !== original && it.isNotEmpty() }?.let { key to it }
        }
        val signature = currentState.profile?.homeContentSignature()
        if (editedContent != null && lastLoadedTab != null && signature != null) {
            val prevKey =
                TabViewKey(currentState.activeTab, currentState.selectedGenre.id, currentState.availabilityFilter)
            tabSnapshots[prevKey]?.let { prevSnap ->
                tabSnapshots[prevKey] = prevSnap.copy(
                    bundle = prevSnap.bundle.copy(rows = editedContent.second)
                )
            }
        }
        return editedContent
    }

    /** Fast paths (0 ms on Main): the tab's in-memory snapshot, else rows held by the content cache. */
    private fun showCachedOnEntry(
        request: CatalogRequest,
        profile: UserProfile?,
        editedContent: Pair<HomeContentCache.Key, List<CatalogRow>>?
    ): CachedEntry {
        val signature = profile?.homeContentSignature()
        val usesCache = !request.forceRefresh && !request.background
        if (!usesCache || profile == null || signature == null) return CachedEntry.NONE
        val snapshot = tabSnapshots[request.viewKey()]
            ?.takeIf { it.profileSignature == signature && it.bundle.hasContentFor(request.tab) }
        return if (snapshot != null) {
            showSnapshot(request, snapshot, editedContent)
        } else {
            showMemoryCache(request, profile)
        }
    }

    /** Fast Path 1: in-memory per-tab snapshot for the active profile. */
    private fun showSnapshot(
        request: CatalogRequest,
        snapshot: TabSnapshot,
        editedContent: Pair<HomeContentCache.Key, List<CatalogRow>>?
    ): CachedEntry {
        val tab = request.tab
        val filteredRows = snapshot.bundle.rows.withoutDeleted()
        val featured = snapshot.bundle.featured?.takeUnless {
            it.isDeletedBy(catalogRepository.deletedItemIds.value)
        }
            ?: pickInitialFeatured(filteredRows)
        lastLoadedTab = tab
        displayedContent = snapshot.cacheKey?.let { it to filteredRows }
        _featuredState.update { it.copy(featuredItem = featured, previewStream = null) }
        _uiState.update { it.showingCached(request, filteredRows, featured, snapshot.bundle) }
        if (featured != null) onItemFocused(featured, force = true)

        // Persist edits from the previous tab asynchronously.
        if (editedContent != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    homeContentCache.write(editedContent.first, editedContent.second, currentJellyfinBase())
                }
            }
        }

        val freshTtlMs = if (tab == HomeTab.LIVE_TV) LIVE_TV_STALE_MS else TAB_FRESH_TTL_MS
        val ageMs = android.os.SystemClock.elapsedRealtime() - snapshot.networkLoadedAtMs
        val isFresh = snapshot.networkLoadedAtMs > 0L && ageMs in 0 until freshTtlMs
        if (isFresh) lastNetworkLoadAtMs = snapshot.networkLoadedAtMs
        return if (isFresh) CachedEntry.FRESH else CachedEntry.SHOWN
    }

    /**
     * Fast Path 2: RAM-only lookup in HomeContentCache (e.g. warmed during startup or when
     * focusing the tab in the top bar).
     */
    private fun showMemoryCache(request: CatalogRequest, profile: UserProfile): CachedEntry {
        val ramKey = latestServerConfig?.let { cfg ->
            prefs.homeCacheKeyFor(profile, request.tab, request.genre, request.availabilityFilter, cfg)
        }
        val ramRows = ramKey?.let { homeContentCache.peekMemory(it, currentJellyfinBase()) }
            ?.withoutDeleted()
            ?.takeIf { it.isNotEmpty() }
        if (ramKey == null || ramRows == null) return CachedEntry.NONE
        val ramFeatured = pickInitialFeatured(ramRows)
        lastLoadedTab = request.tab
        displayedContent = ramKey to ramRows
        _featuredState.update { it.copy(featuredItem = ramFeatured, previewStream = null) }
        _uiState.update { it.showingCached(request, ramRows, ramFeatured) }
        if (ramFeatured != null) onItemFocused(ramFeatured, force = true)
        return CachedEntry.SHOWN
    }

    /**
     * Switching tabs without a RAM hit: update activeTab immediately so the top bar responds on
     * Frame 0. For row-based tabs we check disk cache (~15 ms) BEFORE flashing a spinner; only
     * Collections/Live TV or true cache misses clear the previous tab and show a spinner.
     * Returns true when clearing the previous tab waits for that disk cache check.
     */
    private fun announceTab(request: CatalogRequest, showingCachedOnEntry: Boolean): Boolean {
        val tab = request.tab
        val entersUncached = !showingCachedOnEntry && !request.background
        val isRowTab = tab != HomeTab.COLLECTIONS && tab != HomeTab.LIVE_TV
        val deferClearForDiskCache = entersUncached && !request.forceRefresh && isRowTab
        val clearPreviousTab = entersUncached && !deferClearForDiskCache &&
            lastLoadedTab != null && lastLoadedTab != tab
        if (clearPreviousTab) lastLoadedTab = null
        if (entersUncached) {
            _featuredState.update {
                it.copy(featuredItem = if (clearPreviousTab) null else it.featuredItem, previewStream = null)
            }
            _uiState.update { it.enteringTab(request, clearPreviousTab, deferClearForDiskCache) }
        }
        return deferClearForDiskCache
    }

    private suspend fun fetchCatalog(scope: CoroutineScope, load: CatalogLoad, deferClearForDiskCache: Boolean) {
        val request = load.request
        val stateAtRequest = load.stateAtRequest
        val profile = stateAtRequest.profile ?: authRepository.activeProfileFlow.first()
        if (profile == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = strings.commonNoActiveProfile) }
            return
        }
        val serverConfig = latestServerConfig ?: prefs.serverConfigFlow.first().also { latestServerConfig = it }
        if (stateAtRequest.profile != profile || stateAtRequest.isSeerrConfigured != prefs.isSeerrConfigured) {
            _uiState.update { it.copy(profile = profile, isSeerrConfigured = prefs.isSeerrConfigured) }
        }

        // Download badge / 4K capability / library views: never block the rows on them.
        refreshAuxiliaryState(profile)

        // Stale-while-revalidate: paint the last good content for this exact view right away
        // (no spinner), then swap in the fresh rows below. A user-initiated Refresh skips it.
        val cacheKey =
            prefs.homeCacheKeyFor(profile, request.tab, request.genre, request.availabilityFilter, serverConfig)
        load.editedContent?.let { (key, rows) ->
            if (displayedContent?.first == key) displayedContent = key to rows
            runCatching { homeContentCache.write(key, rows, currentJellyfinBase()) }
        }
        val showingCachedContent = load.showingCachedOnEntry ||
            showDiskCache(scope, load, cacheKey, deferClearForDiskCache)

        val result: Result<CatalogLoadBundle> = try {
            Result.success(
                tabLoader.load(request.tab, profile, request.genre, request.availabilityFilter, request.forceRefresh)
            )
        } catch (e: CancellationException) {
            // Superseded by a newer load (or ViewModel cleared): rethrow, never surface as an
            // error. A stray CancellationException from a child (e.g. a timeout) while this job
            // is still active is a real failure and must not leave isLoading stuck at true.
            scope.ensureActive()
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
        scope.ensureActive()
        if (load.generation != catalogGeneration) return

        result.onSuccess { bundle ->
            showFreshBundle(scope, request, LoadedCatalog(bundle, cacheKey, profile, showingCachedContent))
        }.onFailure { err -> showLoadFailure(request, err) }
    }

    /** Paints the disk cache's rows for this view, or the spinner when it has none. True when rows were shown. */
    private suspend fun showDiskCache(
        scope: CoroutineScope,
        load: CatalogLoad,
        cacheKey: HomeContentCache.Key?,
        deferClearForDiskCache: Boolean
    ): Boolean {
        val request = load.request
        if (cacheKey == null || request.forceRefresh || request.background) return false
        val cachedRows = try {
            homeContentCache.read(cacheKey, currentJellyfinBase())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
            ?.withoutDeleted()
        scope.ensureActive()
        val isCurrent = load.generation == catalogGeneration
        val shows = !cachedRows.isNullOrEmpty() && isCurrent
        if (shows) {
            val cachedFeatured = pickInitialFeatured(cachedRows.orEmpty())
            lastLoadedTab = request.tab
            displayedContent = cacheKey to cachedRows.orEmpty()
            _featuredState.update { it.copy(featuredItem = cachedFeatured, previewStream = null) }
            _uiState.update {
                it.copy(rows = cachedRows.orEmpty(), featuredItem = cachedFeatured, isLoading = false)
            }
            if (cachedFeatured != null) onItemFocused(cachedFeatured, force = true)
        } else if (deferClearForDiskCache && isCurrent) {
            // Disk cache also missed: now clear the previous tab's content and show spinner.
            val switchingFromOther = lastLoadedTab != null && lastLoadedTab != request.tab
            if (switchingFromOther) {
                lastLoadedTab = null
                _featuredState.update { it.copy(featuredItem = null, previewStream = null) }
            }
            _uiState.update { it.awaitingNetwork(switchingFromOther) }
        }
        return shows
    }

    private fun showFreshBundle(scope: CoroutineScope, request: CatalogRequest, loaded: LoadedCatalog) {
        val tab = request.tab
        val bundle = loaded.bundle
        val cacheKey = loaded.cacheKey
        val completedAtMs = android.os.SystemClock.elapsedRealtime()
        lastLoadedTab = tab
        lastNetworkLoadAtMs = completedAtMs
        tabSnapshots[request.viewKey()] = TabSnapshot(
            bundle = bundle,
            cacheKey = cacheKey,
            profileSignature = loaded.profile.homeContentSignature(),
            networkLoadedAtMs = completedAtMs
        )
        // Background swap over cached content: keep the hero (and its enrichment / preview)
        // when the title the user is looking at is still on the page, so nothing jumps.
        val currentFeaturedId = _featuredState.value.featuredItem?.id ?: _uiState.value.featuredItem?.id
        val keepFeatured =
            keepsFeaturedOnSwap(loaded.overCachedContent || request.background, currentFeaturedId, bundle)
        if (!keepFeatured) {
            _featuredState.update { it.copy(featuredItem = bundle.featured, previewStream = null) }
        }
        _uiState.update { it.withFreshBundle(tab, bundle, keepFeatured) }
        displayedContent = cacheKey?.let { it to bundle.rows }
        if (!keepFeatured && bundle.featured != null) {
            onItemFocused(bundle.featured, force = true)
        }
        if (cacheKey != null && bundle.rows.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                runCatching { homeContentCache.write(cacheKey, bundle.rows, currentJellyfinBase()) }
            }
        }
        if (tab == HomeTab.HOME && request.availabilityFilter == AvailabilityFilter.ALL) {
            scope.launch(Dispatchers.IO) {
                val (continueItems, channelItems) = homeChannelItems(bundle.rows)
                tvChannelSyncManager.syncHomeChannels(
                    continueItems,
                    channelItems,
                    profileLocked = _uiState.value.profile?.hasPin == true,
                    keepReadyPromotion = readyPromotionFilter()
                )
            }
        }
    }

    private fun showLoadFailure(request: CatalogRequest, err: Throwable) {
        val message = UnifiedCatalogRepository.formatHttpError(err, strings.homeLoadFailed)
        val keepsCurrentContent = lastLoadedTab == request.tab
        if (!keepsCurrentContent) {
            _featuredState.update { it.copy(featuredItem = null, previewStream = null) }
            displayedContent = null
        }
        _uiState.update { it.withLoadFailure(message, keepsCurrentContent) }
        if (keepsCurrentContent && !request.background) {
            // The full-screen error UI only appears when nothing is loaded, so tell the
            // user a background refresh failed instead of failing silently.
            showActionFeedback(message)
        }
    }

    /**
     * Nav-badge download count, 4K-server capability and library views. Loaded beside the rows
     * instead of gating them (the old request-hub load did up to 50 Seerr detail calls first).
     */
    private fun refreshAuxiliaryState(profile: UserProfile) {
        if (auxiliaryJob?.isActive == true) return
        auxiliaryJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                coroutineScope {
                    val downloadsDeferred = async {
                        if (prefs.isSeerrConfigured) catalogRepository.loadActiveDownloadCount() else 0
                    }
                    val has4kMovieDeferred = async { catalogRepository.has4kServerConfigured(MediaType.MOVIE) }
                    val has4kTvDeferred = async { catalogRepository.has4kServerConfigured(MediaType.SERIES) }
                    val libraryViewsDeferred = async {
                        if (_uiState.value.libraryViews.isEmpty()) {
                            catalogRepository.loadUserLibraryViews(profile.jellyfinUserId)
                        } else {
                            _uiState.value.libraryViews
                        }
                    }
                    val downloads = downloadsDeferred.await()
                    val has4kMovie = has4kMovieDeferred.await()
                    val has4kTv = has4kTvDeferred.await()
                    val views = libraryViewsDeferred.await()
                    _uiState.update {
                        it.copy(
                            activeDownloadCount = downloads,
                            has4kMovieServer = has4kMovie,
                            has4kTvServer = has4kTv,
                            libraryViews = views
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Leave the previous values in place.
            }
        }
    }

    /** Drops titles deleted this session (cached rows and a lagging index would show them). */
    private fun List<CatalogRow>.withoutDeleted(): List<CatalogRow> {
        val deleted = catalogRepository.deletedItemIds.value
        if (deleted.isEmpty()) return this
        return map { row ->
            val kept = row.items.filterNot { it.isDeletedBy(deleted) }
            if (kept.size == row.items.size) row else row.copy(items = kept)
        }.filter { it.items.isNotEmpty() }
    }

    /** The title itself was deleted, or the series it is an episode of (Continue Watching / Next Up). */
    private fun UnifiedMediaItem.isDeletedBy(deleted: Set<String>): Boolean =
        jellyfinId in deleted || (seriesId != null && seriesId in deleted)

    /** Launcher "Ready" promotions the active profile may see (Watch Next is shared by every profile). */
    private fun readyPromotionFilter(): (String) -> Boolean {
        val profile = _uiState.value.profile
        return { jfId -> catalogRepository.isLibraryTitleAllowed(jfId, profile) }
    }

    private fun currentJellyfinBase(): String =
        prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }
}

private const val SNAPSHOT_LIMIT = 12
private const val ACTION_BANNER_MS = 3_500L
private const val WARM_TABS_DELAY_MS = 1_800L
private const val LIBRARY_CHANGE_DEBOUNCE_MS = 8_000L
private const val USER_DATA_DEBOUNCE_MS = 3_000L
private const val LIVE_TV_STALE_MS = 5 * MS_PER_MINUTE
private const val TAB_FRESH_TTL_MS = 3 * MS_PER_MINUTE
