package com.seerflix.tv.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AppUpdateChecker
import com.seerflix.tv.core.data.AppUpdateInstallState
import com.seerflix.tv.core.data.AppUpdateInstaller
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.HomeContentCache
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.AppUpdateInfo
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.HomeTabId
import com.seerflix.tv.core.model.JellyfinLibraryView
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.ReadyRequestAlert
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.ServerConfig
import com.seerflix.tv.core.model.SyncPlayGroup
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.MediaClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.ResolvedPreviewStream
import com.seerflix.tv.core.player.SyncPlayManager
import com.seerflix.tv.core.network.JellyfinSocketClient
import com.seerflix.tv.core.network.ServerEvent
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterIsInstance
import com.seerflix.tv.core.player.YouTubeTrailerResolver
import com.seerflix.tv.core.tv.TvChannelSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject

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
    val liveTvRecordings: List<UnifiedMediaItem> = emptyList(),
    val liveTvScheduled: List<com.seerflix.tv.core.model.ScheduledRecording> = emptyList(),
    /** Channel being moved in the guide (its menu's "Move channel"), or null. */
    val liveTvMovingChannelId: String? = null,
    /** Device-wide Live TV settings (catch-up reach). */
    val liveTvSettings: com.seerflix.tv.core.model.LiveTvSettings = com.seerflix.tv.core.model.LiveTvSettings(),
    /** Channel whose programme options (details / record / reminder) are open. */
    val liveTvMenuChannel: LiveTvChannel? = null,
    /** Specific EPG programme selected in the 2D time-grid (null = show current + next). */
    val liveTvMenuProgram: com.seerflix.tv.core.model.LiveTvProgram? = null,
    /** "single" / "series" / "cancelled" / "error:<msg>" after a DVR change, shown briefly. */
    val dvrFeedback: String? = null,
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

    @Volatile private var focusPreviewJob: Job? = null
    /** The item the hero is showing or about to show (the target of [focusPreviewJob]). */
    @Volatile private var focusTargetId: String? = null
    /** False while Home is scrolled into the rows (the hero, and so its trailer, is off screen). */
    @Volatile private var heroVisible = true

    fun setHeroVisible(visible: Boolean) {
        if (heroVisible == visible) return
        heroVisible = visible
        if (visible) {
            // Back at the top: resolve the trailer that was skipped while scrolled away.
            val featured = _featuredState.value.featuredItem ?: _uiState.value.featuredItem ?: return
            val state = _uiState.value
            if (_featuredState.value.previewStream == null && state.profile?.let { it.autoplayPreviews && !it.reduceMotion } == true) {
                onItemFocused(featured, force = true)
            }
        }
    }
    private var feedbackJob: Job? = null
    private var catalogJob: Job? = null
    private var collectionJob: Job? = null
    private var auxiliaryJob: Job? = null
    private var appUpdateJob: Job? = null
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
    private val tabSnapshots = java.util.concurrent.ConcurrentHashMap<TabViewKey, TabSnapshot>()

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

    /** Version we already auto-triggered during this session so dismissing "Later" won't re-nag. */
    private var autoUpdateTriggeredForVersion: String? = null

    /** True when an auto-update APK finished downloading while Home was hidden; prompt on return. */
    private var pendingAutoUpdateReady = false

    init {
        viewModelScope.launch {
            prefs.liveTvSettingsFlow.collect { settings ->
                _uiState.update { if (it.liveTvSettings == settings) it else it.copy(liveTvSettings = settings) }
            }
        }
        // Live scores while the Live TV tab is on screen (and the profile wants them).
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                _uiState.map { st ->
                    st.activeTab == HomeTab.LIVE_TV && st.profile?.showLiveScores != false && st.liveTvChannels.isNotEmpty()
                }.distinctUntilChanged(),
                screenVisibleFlow
            ) { liveTab, visible -> liveTab && visible }
                .distinctUntilChanged()
                .collectLatest { active ->
                    if (!active) {
                        if (_uiState.value.liveScores.isNotEmpty() && _uiState.value.profile?.showLiveScores == false) {
                            _uiState.update { it.copy(liveScores = emptyMap()) }
                        }
                        return@collectLatest
                    }
                    while (true) {
                        val now = System.currentTimeMillis()
                        val onNow = _uiState.value.liveTvChannels.mapNotNull {
                            com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(it, now).first
                        }
                        val scores = liveScoresRepository.scoresFor(onNow, now)
                        _uiState.update { if (it.liveScores == scores) it else it.copy(liveScores = scores) }
                        delay(com.seerflix.tv.core.data.LiveScoresRepository.REFRESH_MS)
                    }
                }
        }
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
                        featuredItem = if (!featuredGone) state.featuredItem
                            else rows.firstOrNull()?.items?.firstOrNull(),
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
                if (active.isRestricted && (previous == null || previous.id != active.id ||
                        previous.effectiveRatingLimit != active.effectiveRatingLimit || previous.kidsMode != active.kidsMode)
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
        viewModelScope.launch {
            syncPlayManager.availableGroups.collect { groups ->
                _uiState.update { it.copy(syncPlayGroups = groups) }
            }
        }
        viewModelScope.launch {
            syncPlayManager.activeGroup.collect { active ->
                _uiState.update { it.copy(activeSyncPlayGroup = active) }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val initialProfile = authRepository.activeProfileFlow.first()
            val initialConfig = prefs.serverConfigFlow.first()
            latestServerConfig = initialConfig
            val rawStartTab = initialProfile?.defaultStartupTab?.toHomeTab() ?: HomeTab.HOME
            val startTab = if (initialProfile?.isRestricted == true &&
                (rawStartTab == HomeTab.LIVE_TV || rawStartTab == HomeTab.COLLECTIONS)
            ) HomeTab.HOME else rawStartTab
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
                            liveRecordings = emptyList(),
                            liveScheduled = emptyList(),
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
        viewModelScope.launch {
            prefs.autoUpdateEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(autoUpdateEnabled = enabled) }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            // Defer update network check until Home has settled so it doesn't compete with launch.
            delay(4_500L)
            val upd = runCatching { appUpdateChecker.checkForUpdate() }.getOrNull()
            if (upd != null) {
                _uiState.update { it.copy(updateInfo = upd) }
                val autoEnabled = runCatching { prefs.autoUpdateEnabledFlow.first() }.getOrDefault(false)
                if (autoEnabled && !upd.downloadUrl.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        maybeTriggerAutoUpdate(upd)
                    }
                }
            } else {
                // Up to date (e.g. right after installing an update): reclaim cached APK space.
                runCatching { appUpdateInstaller.cleanupCachedApks() }
            }
        }
    }

    fun openAppearanceDialog() {
        _uiState.update { it.copy(showAppearanceDialog = true) }
    }

    fun dismissAppearanceDialog() {
        _uiState.update { it.copy(showAppearanceDialog = false) }
    }

    fun selectUiPreset(preset: UiPreset) {
        _uiState.update { it.copy(showAppearanceDialog = false) }
        viewModelScope.launch(Dispatchers.IO) {
            authRepository.updateActiveUiPreset(preset)
            showActionFeedback(strings.homePresetSwitched.format(preset.displayName))
        }
    }

    fun openCustomizeHomeDialog() {
        _uiState.update { it.copy(showCustomizeHomeDialog = true) }
        val userId = _uiState.value.profile?.jellyfinUserId ?: return
        if (_uiState.value.libraryViews.isEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                val views = catalogRepository.loadUserLibraryViews(userId)
                _uiState.update { it.copy(libraryViews = views) }
            }
        }
    }

    fun dismissCustomizeHomeDialog() {
        _uiState.update { it.copy(showCustomizeHomeDialog = false) }
    }

    fun openLibrariesDialog() {
        _uiState.update { it.copy(showLibrariesDialog = true) }
        val userId = _uiState.value.profile?.jellyfinUserId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val views = catalogRepository.loadUserLibraryViews(userId)
            _uiState.update { it.copy(libraryViews = views) }
        }
    }

    fun dismissLibrariesDialog() {
        _uiState.update { it.copy(showLibrariesDialog = false) }
    }

    private var playlistJob: Job? = null

    fun openPlaylist(playlist: com.seerflix.tv.core.model.PlaylistSummary) {
        val profile = _uiState.value.profile ?: return
        playlistJob?.cancel()
        _uiState.update { it.copy(activePlaylistDetails = playlist, playlistDetailsLoading = true) }
        playlistJob = viewModelScope.launch(Dispatchers.IO) {
            val items = catalogRepository.loadPlaylistItems(profile.jellyfinUserId, playlist.id, profile)
            _uiState.update {
                it.copy(
                    activePlaylistDetails = playlist.copy(items = items, itemCount = items.size),
                    playlistDetailsLoading = false
                )
            }
        }
    }

    fun dismissPlaylistDetails() {
        playlistJob?.cancel()
        _uiState.update { it.copy(activePlaylistDetails = null, playlistDetailsLoading = false) }
    }

    fun removePlaylistItem(playlistId: String, entryId: String) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.removeFromPlaylist(profile.jellyfinUserId, playlistId, listOf(entryId))
                .onSuccess {
                    // Read and write inside update{}: two removals finishing together must not
                    // bring the first removed item back.
                    _uiState.update { s ->
                        val active = s.activePlaylistDetails?.takeIf { it.id == playlistId } ?: return@update s
                        val updatedItems = active.items.filterNot { it.playlistItemId == entryId }
                        s.copy(
                            activePlaylistDetails = active.copy(items = updatedItems, itemCount = updatedItems.size),
                            playlists = s.playlists.map {
                                if (it.id == playlistId) it.copy(itemCount = updatedItems.size) else it
                            }
                        )
                    }
                    showActionFeedback(strings.playlistRemovedFeedback)
                }
        }
    }

    fun saveHomeCustomization(
        pinnedLibraryIds: List<String>,
        hiddenRowIds: List<String>,
        rowOrder: List<String>,
        defaultStartupTab: HomeTabId
    ) {
        val current = _uiState.value.profile ?: return
        _uiState.update { it.copy(showCustomizeHomeDialog = false) }
        viewModelScope.launch(Dispatchers.IO) {
            authRepository.updateProfile(current.id) {
                it.copy(
                    pinnedLibraryIds = pinnedLibraryIds,
                    hiddenHomeRowIds = hiddenRowIds,
                    homeRowOrder = rowOrder,
                    defaultStartupTab = defaultStartupTab
                )
            }
            showActionFeedback(strings.homeLayoutSaved)
            // The active-profile collector reloads the rows when the layout actually changed.
        }
    }

    fun openSyncPlayDialog() {
        _uiState.update { it.copy(showSyncPlayDialog = true) }
        refreshSyncPlayGroups()
    }

    fun dismissSyncPlayDialog() {
        _uiState.update { it.copy(showSyncPlayDialog = false) }
    }

    fun refreshSyncPlayGroups() {
        viewModelScope.launch(Dispatchers.IO) {
            syncPlayManager.refreshGroups()
        }
    }

    fun createSyncPlayGroup(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            syncPlayManager.createGroup(name)
                .onSuccess { grp ->
                    showActionFeedback(strings.syncPlayStarted.format(grp?.groupName ?: name))
                }
                .onFailure { err ->
                    val s = strings
                    showActionFeedback(s.syncPlayUnavailable.format(err.message ?: s.syncPlayCheckJellyfin))
                }
        }
    }

    fun joinSyncPlayGroup(groupId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            syncPlayManager.joinGroup(groupId)
                .onSuccess { grp ->
                    val s = strings
                    showActionFeedback(s.syncPlayJoined.format(grp?.groupName ?: s.syncPlayRoomFallback))
                }
                .onFailure { err ->
                    val s = strings
                    showActionFeedback(s.syncPlayJoinFailed.format(err.message ?: s.commonError))
                }
        }
    }

    fun leaveSyncPlayGroup() {
        viewModelScope.launch(Dispatchers.IO) {
            syncPlayManager.leaveGroup()
                .onSuccess { showActionFeedback(strings.syncPlayLeft) }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val s = strings
                    showActionFeedback(s.syncPlayLeaveFailed.format(err.message ?: s.commonError))
                }
        }
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAutoUpdateEnabled(enabled)
        }
    }

    private fun maybeTriggerAutoUpdate(upd: AppUpdateInfo) {
        if (autoUpdateTriggeredForVersion == upd.latestVersion) return
        if (_uiState.value.profile?.isRestricted == true) return
        autoUpdateTriggeredForVersion = upd.latestVersion
        if (isScreenVisible) {
            _uiState.update { it.copy(showUpdateDialog = true) }
            startAppUpdate(silentBackground = false)
        } else {
            // User already navigated away (e.g. straight into a video): silently pre-download
            // the APK so it's ready to install the moment they return to Home.
            startAppUpdate(silentBackground = true)
        }
    }

    fun openUpdateDialog() {
        pendingAutoUpdateReady = false
        _uiState.update { it.copy(showUpdateDialog = true) }
    }

    fun dismissUpdateDialog() {
        pendingAutoUpdateReady = false
        val currentState = _uiState.value.updateInstallState
        if (currentState is AppUpdateInstallState.Downloading) {
            appUpdateJob?.cancel()
            appUpdateJob = null
        }
        _uiState.update {
            it.copy(
                showUpdateDialog = false,
                updateInstallState = when (currentState) {
                    is AppUpdateInstallState.Downloading,
                    is AppUpdateInstallState.Failed -> AppUpdateInstallState.Idle
                    else -> currentState
                }
            )
        }
    }

    fun startAppUpdate() = startAppUpdate(silentBackground = false)

    private fun startAppUpdate(silentBackground: Boolean) {
        val currentState = _uiState.value.updateInstallState
        if (currentState is AppUpdateInstallState.Downloading) return

        val existingPath = when (currentState) {
            is AppUpdateInstallState.ReadyToInstall -> currentState.apkPath
            is AppUpdateInstallState.NeedsInstallPermission -> currentState.apkPath
            else -> null
        }
        if (existingPath != null && File(existingPath).isFile) {
            if (silentBackground && !isScreenVisible) {
                pendingAutoUpdateReady = true
            } else {
                triggerInstallOrPermission(existingPath)
            }
            return
        }

        val info = _uiState.value.updateInfo ?: return
        appUpdateJob?.cancel()
        _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.Downloading(0L, -1L)) }
        appUpdateJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val apkFile = appUpdateInstaller.downloadApk(info) { bytesRead, totalBytes ->
                    _uiState.update {
                        it.copy(
                            updateInstallState = AppUpdateInstallState.Downloading(
                                bytesRead = bytesRead,
                                totalBytes = totalBytes
                            )
                        )
                    }
                }
                withContext(Dispatchers.Main) {
                    val canPromptNow = isScreenVisible &&
                        (!silentBackground || (_uiState.value.autoUpdateEnabled && _uiState.value.profile?.isRestricted != true))
                    if (canPromptNow) {
                        if (!_uiState.value.showUpdateDialog) {
                            _uiState.update { it.copy(showUpdateDialog = true) }
                        }
                        triggerInstallOrPermission(apkFile.absolutePath)
                    } else {
                        // Don't interrupt playback on another screen; keep cached APK ready for Home.
                        _uiState.update {
                            it.copy(updateInstallState = AppUpdateInstallState.ReadyToInstall(apkFile.absolutePath))
                        }
                        if (_uiState.value.autoUpdateEnabled) {
                            pendingAutoUpdateReady = true
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        updateInstallState = if (silentBackground && !it.showUpdateDialog) {
                            AppUpdateInstallState.Idle
                        } else {
                            AppUpdateInstallState.Failed(
                                e.message?.takeIf { msg -> msg.isNotBlank() } ?: strings.updateDownloadFailed
                            )
                        }
                    )
                }
            }
        }
    }

    fun cancelAppUpdate() {
        pendingAutoUpdateReady = false
        appUpdateJob?.cancel()
        appUpdateJob = null
        _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.Idle) }
    }

    fun onResumeAppUpdateDialog() {
        val state = _uiState.value.updateInstallState
        if (state is AppUpdateInstallState.NeedsInstallPermission &&
            appUpdateInstaller.canRequestPackageInstalls()
        ) {
            triggerInstallOrPermission(state.apkPath)
        }
    }

    private fun triggerInstallOrPermission(apkPath: String) {
        if (appUpdateInstaller.canRequestPackageInstalls()) {
            if (appUpdateInstaller.launchInstaller(apkPath)) {
                _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.ReadyToInstall(apkPath)) }
            } else {
                _uiState.update {
                    it.copy(updateInstallState = AppUpdateInstallState.Failed(strings.updateInstallerUnavailable))
                }
            }
            return
        }
        if (appUpdateInstaller.openUnknownAppSourcesSettings()) {
            _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.NeedsInstallPermission(apkPath)) }
        } else if (appUpdateInstaller.launchInstaller(apkPath)) {
            // Some Android TV / Fire TV boxes omit ACTION_MANAGE_UNKNOWN_APP_SOURCES and prompt
            // for unknown-sources permission inline when the package installer launches.
            _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.ReadyToInstall(apkPath)) }
        } else {
            _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.NeedsInstallPermission(apkPath)) }
        }
    }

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
        val effectiveTab = if (state.profile?.isRestricted == true &&
            (tab == HomeTab.LIVE_TV || tab == HomeTab.COLLECTIONS)
        ) HomeTab.HOME else tab
        if (state.activeTab == effectiveTab) {
            // Re-selecting the tab that is already loading: don't restart the same request.
            if (state.isLoading && catalogJob?.isActive == true) return
            val alreadyLoaded = lastLoadedTab == effectiveTab && when (effectiveTab) {
                HomeTab.COLLECTIONS -> state.collections.isNotEmpty()
                HomeTab.LIVE_TV -> state.liveTvChannels.isNotEmpty() || state.liveTvRecordings.isNotEmpty()
                else -> state.rows.isNotEmpty()
            }
            if (alreadyLoaded) return
        }
        // Home / My List have no filter bar any more, so they always show everything; otherwise a
        // "Requestable" picked on Movies would silently keep filtering Home with no visible control.
        val filter = if (effectiveTab.showsAvailabilityFilter) state.availabilityFilter else AvailabilityFilter.ALL
        loadCatalog(effectiveTab, GenreFilterOption.ALL_GENRES.first(), filter)
    }

    fun deleteLiveTvRecording(itemId: String) {
        val userId = _uiState.value.profile?.jellyfinUserId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val result = catalogRepository.deleteItem(userId, itemId)
            if (result.isSuccess) {
                _uiState.update { state ->
                    state.copy(liveTvRecordings = state.liveTvRecordings.filterNot { it.jellyfinId == itemId })
                }
                showActionFeedback(strings.deleteSuccessFeedback)
            } else {
                showActionFeedback(result.exceptionOrNull()?.message ?: strings.deleteFailed)
            }
        }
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

    // ---- DVR ----

    fun openLiveTvMenu(channel: LiveTvChannel, program: com.seerflix.tv.core.model.LiveTvProgram? = null) {
        _uiState.update { it.copy(liveTvMenuChannel = channel, liveTvMenuProgram = program) }
    }

    fun dismissLiveTvMenu() {
        _uiState.update { it.copy(liveTvMenuChannel = null, liveTvMenuProgram = null) }
    }

    /** Hides [channel] from the guide, On Now and surfing for this profile (or shows it again). */
    fun toggleLiveTvChannelHidden(channel: LiveTvChannel) {
        val profile = _uiState.value.profile ?: return
        val hide = channel.id !in profile.hiddenLiveChannelIds
        val transform: (UserProfile) -> UserProfile = { p ->
            p.copy(
                hiddenLiveChannelIds = if (hide) (p.hiddenLiveChannelIds - channel.id) + channel.id
                else p.hiddenLiveChannelIds - channel.id
            )
        }
        _uiState.update { it.copy(profile = it.profile?.let(transform), liveTvMenuChannel = null, liveTvMenuProgram = null) }
        viewModelScope.launch(Dispatchers.IO) {
            com.seerflix.tv.core.player.runCatchingCancellable { authRepository.updateProfile(profile.id, transform) }
        }
    }

    /**
     * Changes this profile's Live TV arrangement (order, groups, merged duplicates, guide
     * offsets). Applied on screen at once, saved in the background.
     */
    fun updateLiveTvLayout(transform: (com.seerflix.tv.core.model.LiveTvLayout) -> com.seerflix.tv.core.model.LiveTvLayout) {
        val profile = _uiState.value.profile ?: return
        val apply: (UserProfile) -> UserProfile = { p -> p.copy(liveTvLayout = transform(p.liveTvLayout)) }
        _uiState.update { it.copy(profile = it.profile?.let(apply)) }
        viewModelScope.launch(Dispatchers.IO) {
            com.seerflix.tv.core.player.runCatchingCancellable { authRepository.updateProfile(profile.id, apply) }
        }
    }

    /** Starts moving [channel] in the guide (Up / Down move it, OK / Back end). */
    fun startMovingLiveTvChannel(channel: LiveTvChannel) {
        _uiState.update { it.copy(liveTvMovingChannelId = channel.id, liveTvMenuChannel = null, liveTvMenuProgram = null) }
    }

    fun finishMovingLiveTvChannel() {
        _uiState.update { it.copy(liveTvMovingChannelId = null) }
    }

    /** Sets (or clears) a reminder for an upcoming [program] on [channel]. */
    fun toggleLiveTvReminder(channel: LiveTvChannel, program: com.seerflix.tv.core.model.LiveTvProgram) {
        val profile = _uiState.value.profile ?: return
        val now = System.currentTimeMillis()
        val exists = profile.liveTvReminders.any { it.programId == program.id }
        if (!exists && program.startMs <= now) return
        val reminder = com.seerflix.tv.core.model.LiveTvReminder(
            programId = program.id,
            channelId = channel.id,
            title = program.title,
            channelName = channel.name,
            channelNumber = channel.number,
            startMs = program.startMs,
            endMs = program.endMs
        )
        val transform: (UserProfile) -> UserProfile = { p ->
            p.copy(
                liveTvReminders = if (exists) p.liveTvReminders.filterNot { it.programId == program.id }
                else UserProfile.withReminder(p.liveTvReminders, reminder, now)
            )
        }
        _uiState.update { it.copy(profile = it.profile?.let(transform)) }
        if (!exists) {
            val locale = java.util.Locale.forLanguageTag(strings.languageCode)
            val zone = java.time.ZoneId.systemDefault()
            val at = java.time.Instant.ofEpochMilli(program.startMs)
            val day = java.time.format.DateTimeFormatter.ofPattern("EEE", locale).withZone(zone).format(at)
            val time = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
                .withLocale(locale).withZone(zone).format(at)
            showActionFeedback(strings.liveReminderSet.format("$day $time"))
        }
        viewModelScope.launch(Dispatchers.IO) {
            com.seerflix.tv.core.player.runCatchingCancellable { authRepository.updateProfile(profile.id, transform) }
        }
    }

    fun toggleLiveTvChannelFavorite(channel: LiveTvChannel) {
        val userId = _uiState.value.profile?.jellyfinUserId?.takeIf { it.isNotBlank() } ?: return
        val newFav = !channel.isFavorite
        fun applyFavorite(favorite: Boolean) = _uiState.update { state ->
            // Not re-sorted here: the focused row would jump elsewhere in the guide. The server's
            // favourites-first order applies on the next load.
            // A merged channel: adding marks the entry's own channel, removing clears every copy.
            val ids = if (newFav) setOf(channel.id) else channel.allIds.toSet()
            val updatedChannels = state.liveTvChannels.map {
                if (it.id in ids) it.copy(isFavorite = favorite) else it
            }
            val updatedMenu = state.liveTvMenuChannel?.let {
                if (it.id == channel.id) it.copy(isFavorite = favorite) else it
            }
            state.copy(liveTvChannels = updatedChannels, liveTvMenuChannel = updatedMenu)
        }
        applyFavorite(newFav)
        viewModelScope.launch(Dispatchers.IO) {
            val ids = if (newFav) listOf(channel.id) else channel.allIds
            ids.forEach { id ->
                catalogRepository.toggleLiveTvChannelFavorite(userId, id, newFav)
                    .onFailure { if (id == channel.id) applyFavorite(!newFav) }
            }
        }
    }

    /** Record one programme, or with [series] every airing of it, applying [options]. */
    fun recordProgram(
        programId: String,
        series: Boolean,
        options: com.seerflix.tv.core.model.DvrTimerOptions = com.seerflix.tv.core.model.DvrTimerOptions()
    ) = changeRecording(
        successMessage = if (series) "series" else "single"
    ) { catalogRepository.scheduleRecording(programId, series, options) }

    fun cancelRecording(timerId: String) = changeRecording("cancelled") { catalogRepository.cancelRecording(timerId) }

    fun cancelSeriesRecording(seriesTimerId: String) =
        changeRecording("cancelled") { catalogRepository.cancelSeriesRecording(seriesTimerId) }

    private var dvrFeedbackClearJob: Job? = null

    private fun changeRecording(successMessage: String, action: suspend () -> Unit) {
        _uiState.update { it.copy(liveTvMenuChannel = null, liveTvMenuProgram = null) }
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { action() }
            _uiState.update { it.copy(dvrFeedback = if (result.isSuccess) successMessage else "error:${result.exceptionOrNull()?.message.orEmpty()}") }
            // Pick up the new REC badges / scheduled list without a spinner.
            if (_uiState.value.activeTab == HomeTab.LIVE_TV) refreshInBackground()
            // A newer message restarts the timer instead of being cleared by the older one.
            dvrFeedbackClearJob?.cancel()
            dvrFeedbackClearJob = viewModelScope.launch {
                delay(3500L)
                _uiState.update { it.copy(dvrFeedback = null) }
            }
        }
    }

    fun onScreenResumed() {
        isScreenVisible = true
        if (pendingAutoUpdateReady &&
            _uiState.value.autoUpdateEnabled &&
            _uiState.value.profile?.isRestricted != true
        ) {
            val ready = _uiState.value.updateInstallState as? AppUpdateInstallState.ReadyToInstall
            if (ready != null && File(ready.apkPath).isFile) {
                pendingAutoUpdateReady = false
                _uiState.update { it.copy(showUpdateDialog = true) }
                triggerInstallOrPermission(ready.apkPath)
            } else {
                pendingAutoUpdateReady = false
            }
        }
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
        ) return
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
                if (s.activeTab != tab || s.isLoading || lastLoadedTab != tab ||
                    catalogGeneration != startGeneration ||
                    s.availabilityFilter != AvailabilityFilter.ALL ||
                    s.selectedGenre.id != GenreFilterOption.ALL_GENRES.first().id
                ) return@update s
                val updated = s.rows.toMutableList()
                val cwIdx = updated.indexOfFirst { it.id == "continue_watching" }
                when {
                    cwIdx >= 0 && (cwItems.isEmpty() || "continue_watching" in hiddenRows) -> updated.removeAt(cwIdx)
                    cwIdx >= 0 -> updated[cwIdx] = updated[cwIdx].copy(title = cwTitle, items = cwItems)
                    cwItems.isNotEmpty() && "continue_watching" !in hiddenRows -> {
                        val insertAt = if (updated.firstOrNull()?.id == "ready_to_watch") 1 else 0
                        updated.add(
                            insertAt,
                            CatalogRow(
                                id = "continue_watching",
                                title = cwTitle,
                                style = RowStyle.CONTINUE_WATCHING,
                                items = cwItems
                            )
                        )
                    }
                }
                val nuIdx = updated.indexOfFirst { it.id == "next_up" }
                when {
                    nuIdx >= 0 && (nextUpItems.isEmpty() || "next_up" in hiddenRows) -> updated.removeAt(nuIdx)
                    nuIdx >= 0 -> updated[nuIdx] = updated[nuIdx].copy(items = nextUpItems)
                    nextUpItems.isNotEmpty() && "next_up" !in hiddenRows -> {
                        val afterCw = updated.indexOfFirst { it.id == "continue_watching" }
                        val insertAt = if (afterCw >= 0) afterCw + 1 else if (updated.firstOrNull()?.id == "ready_to_watch") 1 else 0
                        updated.add(
                            insertAt,
                            CatalogRow(
                                id = "next_up",
                                title = "Next Up",
                                style = RowStyle.CONTINUE_WATCHING,
                                items = nextUpItems
                            )
                        )
                    }
                }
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
                if (updated == s.rows) {
                    s
                } else {
                    updatedRowsForCache = updated
                    s.copy(rows = updated)
                }
            }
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

    fun toggleFeaturedMyList() {
        val featured = _featuredState.value.featuredItem ?: _uiState.value.featuredItem ?: return
        toggleMyListForItem(featured)
    }

    fun togglePosterMyList(item: UnifiedMediaItem) {
        _uiState.update { it.copy(posterMenuTarget = null) }
        toggleMyListForItem(item)
    }

    fun togglePosterWatched(item: UnifiedMediaItem) {
        val profile = _uiState.value.profile ?: return
        val jfId = item.jellyfinId ?: return
        val nextWatched = !item.isWatched
        _uiState.update { it.copy(posterMenuTarget = null) }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.markWatched(profile.jellyfinUserId, jfId, nextWatched)
                .onSuccess {
                    _featuredState.update { fs ->
                        if (fs.featuredItem?.id == item.id) fs.copy(featuredItem = fs.featuredItem.copy(isWatched = nextWatched))
                        else fs
                    }
                    _uiState.update { state ->
                        val updatedFeatured = if (state.featuredItem?.id == item.id) {
                            state.featuredItem.copy(isWatched = nextWatched)
                        } else state.featuredItem
                        val updatedRows = state.rows.map { row ->
                            row.copy(
                                items = row.items.map {
                                    if (it.id == item.id) it.copy(isWatched = nextWatched) else it
                                }
                            )
                        }
                        state.copy(featuredItem = updatedFeatured, rows = updatedRows)
                    }
                    val s = strings
                    showActionFeedback(
                        if (nextWatched) s.homeMarkedWatched.format(item.title)
                        else s.homeMarkedUnwatched.format(item.title)
                    )
                }
                .onFailure { err ->
                    val s = strings
                    showActionFeedback(s.watchedUpdateFailed.format(err.message ?: s.commonError))
                }
        }
    }

    private fun toggleMyListForItem(target: UnifiedMediaItem) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.toggleMyList(profile.jellyfinUserId, target)
                .onSuccess { inList ->
                    _featuredState.update { fs ->
                        if (fs.featuredItem?.id == target.id) fs.copy(featuredItem = fs.featuredItem.copy(isInMyList = inList))
                        else fs
                    }
                    _uiState.update { state ->
                        val updatedFeatured = if (state.featuredItem?.id == target.id) {
                            state.featuredItem.copy(isInMyList = inList)
                        } else state.featuredItem

                        val updatedRows = state.rows.map { row ->
                            if (row.id == "my_list" || row.id == "my_list_page") {
                                val nextItems = if (inList) {
                                    (listOf(target.copy(isInMyList = true)) + row.items).distinctBy { it.id }
                                } else {
                                    row.items.filterNot { it.id == target.id }
                                }
                                row.copy(items = nextItems)
                            } else if (!inList && (row.id == "my_list_shows" || row.id == "my_list_movies")) {
                                // My List tab split rows must also drop the removed title.
                                row.copy(items = row.items.filterNot { it.id == target.id })
                            } else {
                                row.copy(
                                    items = row.items.map {
                                        if (it.id == target.id) it.copy(isInMyList = inList) else it
                                    }
                                )
                            }
                        }.filter { it.items.isNotEmpty() }

                        state.copy(featuredItem = updatedFeatured, rows = updatedRows)
                    }
                    val s = strings
                    showActionFeedback(
                        if (inList) s.homeAddedToMyList.format(target.title)
                        else s.homeRemovedFromMyList.format(target.title)
                    )
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val s = strings
                    showActionFeedback(s.myListUpdateFailed.format(err.message ?: s.commonError))
                }
        }
    }

    // ---- Ratings & "Not interested" (0.9.8) ----

    fun ratePosterTitle(item: UnifiedMediaItem, rating: com.seerflix.tv.core.data.TasteRating?) {
        val profile = _uiState.value.profile ?: return
        _uiState.update { it.copy(posterMenuTarget = null) }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.rateTitle(profile.jellyfinUserId, item, rating)
                .onSuccess {
                    if (rating == com.seerflix.tv.core.data.TasteRating.DISLIKE) removeFromDiscoveryRows(item)
                    val s = strings
                    val title = item.seriesName ?: item.title
                    showActionFeedback(
                        when (rating) {
                            com.seerflix.tv.core.data.TasteRating.LIKE -> s.rateSavedLike.format(title)
                            com.seerflix.tv.core.data.TasteRating.LOVE -> s.rateSavedLove.format(title)
                            com.seerflix.tv.core.data.TasteRating.DISLIKE -> s.rateSavedDislike.format(title)
                            null -> s.rateCleared
                        }
                    )
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val s = strings
                    showActionFeedback(s.rateFailed.format(err.message ?: s.commonError))
                }
        }
    }

    fun markPosterNotInterested(item: UnifiedMediaItem) {
        val profile = _uiState.value.profile ?: return
        _uiState.update { it.copy(posterMenuTarget = null) }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.setNotInterested(profile.jellyfinUserId, item, true)
                .onSuccess {
                    removeFromDiscoveryRows(item)
                    showActionFeedback(strings.notInterestedFeedback.format(item.seriesName ?: item.title))
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val s = strings
                    showActionFeedback(s.rateFailed.format(err.message ?: s.commonError))
                }
        }
    }

    fun onRowItemOpened(rowId: String) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch(Dispatchers.IO) { catalogRepository.recordRowOpen(profile.jellyfinUserId, rowId) }
    }

    /** Takes a title out of every discovery row on screen (personal rows like My List keep it). */
    private fun removeFromDiscoveryRows(item: UnifiedMediaItem) {
        val key = com.seerflix.tv.core.data.DiscoveryEngine.identity(item)
        val keep = setOf("continue_watching", "next_up", "my_list", "my_list_page", "my_list_shows", "my_list_movies", "watch_it_again")
        _uiState.update { state ->
            state.copy(
                rows = state.rows.map { row ->
                    if (row.id in keep) row
                    else row.copy(items = row.items.filterNot { com.seerflix.tv.core.data.DiscoveryEngine.identity(it) == key })
                }.filter { it.items.isNotEmpty() }
            )
        }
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

    fun quickRequestItem(item: UnifiedMediaItem, is4k: Boolean) {
        val tmdbId = item.tmdbId ?: return
        _uiState.update { it.copy(posterMenuTarget = null) }
        val profile = _uiState.value.profile
        if (!_uiState.value.isSeerrConfigured) {
            showActionFeedback(strings.requestNeedsSeerr)
            return
        }
        if (profile != null && !profile.canSubmitRequests) {
            showActionFeedback(strings.requestsLockedKids)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val seasons = if (item.mediaType == MediaType.SERIES) {
                item.seasons.map { it.seasonNumber }.filter { it > 0 }.ifEmpty { null }
            } else null

            catalogRepository.submitRequest(
                tmdbId = tmdbId,
                mediaType = item.mediaType,
                is4k = is4k,
                seasons = seasons
            ).onSuccess {
                val applyStatus: (UnifiedMediaItem) -> UnifiedMediaItem = { current ->
                    if (current.id == item.id || (current.tmdbId == tmdbId && current.mediaType == item.mediaType)) {
                        if (is4k) current.copy(uhdStatus = AvailabilityTier.PENDING)
                        else current.copy(hdStatus = AvailabilityTier.PENDING)
                    } else current
                }
                _featuredState.update { fs -> fs.copy(featuredItem = fs.featuredItem?.let(applyStatus)) }
                _uiState.update { state ->
                    state.copy(
                        featuredItem = state.featuredItem?.let(applyStatus),
                        rows = state.rows.map { row -> row.copy(items = row.items.map(applyStatus)) },
                        activeDownloadCount = state.activeDownloadCount + 1
                    )
                }
                showActionFeedback(strings.requestedTitleQualityFeedback.format(item.title, if (is4k) "4K" else "HD"))
            }.onFailure { err ->
                val s = strings
                showActionFeedback(s.requestFailed.format(err.message ?: s.commonUnknownError))
            }
        }
    }

    private fun showActionFeedback(message: String) {
        feedbackJob?.cancel()
        _uiState.update { it.copy(actionFeedbackMessage = message) }
        feedbackJob = viewModelScope.launch {
            delay(3500L)
            _uiState.update { it.copy(actionFeedbackMessage = null) }
        }
    }

    fun removeFromContinueWatching(item: UnifiedMediaItem) {
        val profile = _uiState.value.profile ?: return
        val jfId = item.jellyfinId ?: return
        _uiState.update { it.copy(continueWatchingMenuTarget = null) }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.removeFromContinueWatching(profile.jellyfinUserId, jfId)
                .onSuccess {
                    _uiState.update { state ->
                        val nextRows = state.rows.mapNotNull { row ->
                            if (row.id == "continue_watching") {
                                val filtered = row.items.filterNot { it.id == item.id }
                                if (filtered.isEmpty()) null else row.copy(items = filtered)
                            } else row
                        }
                        state.copy(rows = nextRows)
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val s = strings
                    showActionFeedback(s.homeContinueRemoveFailed.format(err.message ?: s.commonError))
                }
        }
    }

    fun openCollection(boxSetId: String, title: String, tmdbCollectionId: Int? = null) {
        val profile = _uiState.value.profile ?: return
        _uiState.update {
            it.copy(
                activeCollectionDetails = CollectionSummary(
                    id = boxSetId,
                    tmdbCollectionId = tmdbCollectionId,
                    name = title
                ),
                collectionDetailsLoading = true
            )
        }
        collectionJob?.cancel()
        collectionJob = viewModelScope.launch(Dispatchers.IO) {
            val details = try {
                catalogRepository.loadBoxSetDetails(
                    userId = profile.jellyfinUserId,
                    boxSetId = boxSetId,
                    fallbackTitle = title,
                    tmdbCollectionIdHint = tmdbCollectionId
                )?.let { col ->
                    // Same parental filter as every row: a collection can mix ratings.
                    val allowed = ContentRatingHelper.filterForProfile(col.items, profile)
                    col.copy(items = allowed, ownedCount = allowed.count { it.isPlayable }, totalCount = col.totalCount?.let { allowed.size })
                }
            } catch (e: CancellationException) {
                ensureActive() // rethrow if the dialog was dismissed / superseded
                null
            } catch (e: Exception) {
                // Never leave the dialog spinning forever (or crash the app) on a network error.
                null
            }
            _uiState.update { state ->
                if (state.activeCollectionDetails?.id != boxSetId) state
                else state.copy(
                    activeCollectionDetails = details ?: state.activeCollectionDetails,
                    collectionDetailsLoading = false
                )
            }
        }
    }

    fun dismissCollectionDetails() {
        collectionJob?.cancel()
        _uiState.update { it.copy(activeCollectionDetails = null, collectionDetailsLoading = false) }
    }

    fun requestCollectionItem(item: UnifiedMediaItem, is4k: Boolean = false) {
        val tmdbId = item.tmdbId ?: return
        val profile = _uiState.value.profile
        if (!_uiState.value.isSeerrConfigured) {
            showActionFeedback(strings.requestNeedsSeerr)
            return
        }
        if (profile != null && !profile.canSubmitRequests) {
            showActionFeedback(strings.requestsLockedKids)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.submitRequest(tmdbId = tmdbId, mediaType = item.mediaType, is4k = is4k)
                .onSuccess {
                    _uiState.update { state ->
                        val updatedCol = state.activeCollectionDetails?.let { col ->
                            col.copy(
                                items = col.items.map { part ->
                                    if (part.tmdbId == tmdbId) {
                                        if (is4k) part.copy(uhdStatus = AvailabilityTier.PENDING)
                                        else part.copy(hdStatus = AvailabilityTier.PENDING)
                                    } else part
                                }
                            )
                        }
                        state.copy(
                            activeCollectionDetails = updatedCol,
                            activeDownloadCount = state.activeDownloadCount + 1
                        )
                    }
                    showActionFeedback(strings.requestedTitleFeedback.format(item.title))
                }
                .onFailure { err ->
                    val s = strings
                    showActionFeedback(s.requestFailed.format(err.message ?: s.commonUnknownError))
                }
        }
    }

    private var requestAllJob: Job? = null

    fun requestAllMissingInCollection(is4k: Boolean = false) {
        val profile = _uiState.value.profile
        if (!_uiState.value.isSeerrConfigured) {
            showActionFeedback(strings.requestNeedsSeerr)
            return
        }
        if (profile != null && !profile.canSubmitRequests) {
            showActionFeedback(strings.requestsLockedKids)
            return
        }
        val col = _uiState.value.activeCollectionDetails ?: return
        val missing = col.items.filter { !it.isPlayable && it.canRequestHd && it.tmdbId != null }
        if (missing.isEmpty()) return
        // A second OK while the batch runs would request every title again.
        if (requestAllJob?.isActive == true) return
        requestAllJob = viewModelScope.launch(Dispatchers.IO) {
            var count = 0
            val requestedTmdbIds = mutableSetOf<Int>()
            missing.forEach { part ->
                val tmdb = part.tmdbId ?: return@forEach
                catalogRepository.submitRequest(tmdbId = tmdb, mediaType = part.mediaType, is4k = is4k)
                    .onSuccess {
                        count++
                        requestedTmdbIds += tmdb
                    }
            }
            if (requestedTmdbIds.isNotEmpty()) {
                _uiState.update { state ->
                    val updatedCol = state.activeCollectionDetails?.let { cur ->
                        cur.copy(
                            items = cur.items.map { part ->
                                if (part.tmdbId in requestedTmdbIds) {
                                    if (is4k) part.copy(uhdStatus = AvailabilityTier.PENDING)
                                    else part.copy(hdStatus = AvailabilityTier.PENDING)
                                } else part
                            }
                        )
                    }
                    state.copy(
                        activeCollectionDetails = updatedCol,
                        activeDownloadCount = state.activeDownloadCount + count
                    )
                }
            }
            val s = strings
            showActionFeedback(
                when {
                    count == 1 -> s.requestedMissingInOne.format(col.name)
                    count > 1 -> s.requestedMissingInMany.format(count, col.name)
                    else -> s.requestsSubmitFailed
                }
            )
        }
    }

    fun onItemFocused(item: UnifiedMediaItem, force: Boolean = false) {
        if (!force) {
            if (focusTargetId == item.id) return
            if (_featuredState.value.featuredItem?.id == item.id) {
                // Back on the featured card (A -> B -> A) before B's delayed switch fired:
                // cancel it, or the hero would change to B while A is focused.
                focusPreviewJob?.cancel()
                focusTargetId = item.id
                return
            }
        }
        focusTargetId = item.id
        focusPreviewJob?.cancel()
        focusPreviewJob = viewModelScope.launch(Dispatchers.IO) {
            if (!force) {
                delay(160L)
            }
            // Only update _featuredState so Home rows, nav bar, and LazyColumn never recompose on focus moves.
            _featuredState.update { it.copy(featuredItem = item, previewStream = null) }

            if (item.boxSetId != null) return@launch
            val profile = _uiState.value.profile ?: return@launch

            val needsMetadataEnrichment = item.overview.isBlank() ||
                (item.backdropUrl == null && item.posterUrl == null)
            val needsTrailerEnrichment = heroVisible && profile.autoplayPreviews && !profile.reduceMotion &&
                item.youtubeTrailerKey == null &&
                item.localTrailerItemId == null

            // Extra dwell before firing network detail enrichment so rapid D-pad scanning never
            // spams HTTP requests or GC allocations on titles the user only passed through.
            if (!force && (needsMetadataEnrichment || needsTrailerEnrichment)) {
                delay(320L)
            }

            val mergedFeatured: UnifiedMediaItem? = if (needsMetadataEnrichment || needsTrailerEnrichment) {
                val enriched = catalogRepository.loadFullDetails(
                    userId = profile.jellyfinUserId,
                    tmdbId = item.tmdbId,
                    jellyfinId = item.jellyfinId,
                    mediaType = item.mediaType
                ).getOrNull()

                enriched?.copy(
                    id = item.id,
                    jellyfinId = if (item.mediaType == MediaType.EPISODE && !item.jellyfinId.isNullOrBlank()) {
                        item.jellyfinId
                    } else {
                        enriched.jellyfinId ?: item.jellyfinId
                    },
                    episodeLabel = item.episodeLabel ?: enriched.episodeLabel,
                    resumePositionTicks = if (item.resumePositionTicks > 0L) item.resumePositionTicks else enriched.resumePositionTicks
                )?.also { merged ->
                    _featuredState.update { state ->
                        if (state.featuredItem?.id == item.id) {
                            state.copy(featuredItem = merged)
                        } else state
                    }
                }
            } else {
                item
            }

            if (!profile.autoplayPreviews || profile.reduceMotion || !heroVisible) return@launch

            delay(1400L)
            if (!heroVisible) return@launch
            val target = mergedFeatured ?: item
            val stream = trailerResolver.resolvePreview(
                localTrailerId = target.localTrailerItemId,
                youtubeKey = target.youtubeTrailerKey
            )
            if (stream != null) {
                _featuredState.update { state ->
                    if (state.featuredItem?.id == item.id) {
                        state.copy(previewStream = stream)
                    } else state
                }
            }
        }
    }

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
        val cacheKey = homeCacheKeyFor(profile, tab, genre, filter, config) ?: return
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
            delay(1_800L)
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
                val key = homeCacheKeyFor(profile, tab, defaultGenre, AvailabilityFilter.ALL, config) ?: return@forEach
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
        // Main-confined: it is also called from IO (init, Customize Home, DVR changes), and the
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
        val currentProfile = currentState.profile
        val currentSignature = currentProfile?.homeContentSignature()

        // Snapshot in-place edits (My List, watched, removed CW) of the page being left NOW so
        // switching away and back preserves every edit instantaneously.
        val editedContent = displayedContent?.let { (key, original) ->
            currentState.rows.takeIf { it !== original && it.isNotEmpty() }?.let { key to it }
        }
        if (editedContent != null && lastLoadedTab != null && currentSignature != null) {
            val prevKey = TabViewKey(currentState.activeTab, currentState.selectedGenre.id, currentState.availabilityFilter)
            tabSnapshots[prevKey]?.let { prevSnap ->
                tabSnapshots[prevKey] = prevSnap.copy(
                    bundle = prevSnap.bundle.copy(rows = editedContent.second)
                )
            }
        }

        val viewKey = TabViewKey(tab, genre.id, availabilityFilter)
        if (forceRefresh) {
            tabSnapshots.remove(viewKey)
        }

        // Fast Path 1 (0 ms on Main): in-memory per-tab snapshot for the active profile.
        var showingCachedOnEntry = false
        val nowMs = android.os.SystemClock.elapsedRealtime()
        if (!forceRefresh && !background && currentProfile != null && currentSignature != null) {
            val snapshot = tabSnapshots[viewKey]?.takeIf { it.profileSignature == currentSignature }
            if (snapshot != null && snapshot.bundle.hasContentFor(tab)) {
                val filteredRows = snapshot.bundle.rows.withoutDeleted()
                val featured = snapshot.bundle.featured?.takeUnless { it.isDeletedBy(catalogRepository.deletedItemIds.value) }
                    ?: pickInitialFeatured(filteredRows)
                lastLoadedTab = tab
                displayedContent = snapshot.cacheKey?.let { it to filteredRows }
                _featuredState.update { it.copy(featuredItem = featured, previewStream = null) }
                _uiState.update {
                    it.copy(
                        activeTab = tab,
                        selectedGenre = genre,
                        availabilityFilter = availabilityFilter,
                        rows = filteredRows,
                        collections = snapshot.bundle.collections,
                        playlists = if (tab == HomeTab.MY_LIST) snapshot.bundle.playlists else it.playlists,
                        liveTvChannels = snapshot.bundle.liveChannels,
                        liveTvRecordings = snapshot.bundle.liveRecordings,
                        liveTvScheduled = snapshot.bundle.liveScheduled,
                        featuredItem = featured,
                        isLoading = false,
                        errorMessage = null,
                        previewStream = null
                    )
                }
                if (featured != null) onItemFocused(featured, force = true)
                showingCachedOnEntry = true

                // Persist edits from the previous tab asynchronously.
                if (editedContent != null) {
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { homeContentCache.write(editedContent.first, editedContent.second, currentJellyfinBase()) }
                    }
                }

                // If this tab was freshly loaded from the network recently, we're done!
                // Zero network churn, zero post-switch row jump.
                val freshTtlMs = if (tab == HomeTab.LIVE_TV) LIVE_TV_STALE_MS else TAB_FRESH_TTL_MS
                if (snapshot.networkLoadedAtMs > 0L && (nowMs - snapshot.networkLoadedAtMs) in 0 until freshTtlMs) {
                    lastNetworkLoadAtMs = snapshot.networkLoadedAtMs
                    return
                }
            } else {
                // Fast Path 2 (0 ms on Main): RAM-only lookup in HomeContentCache (e.g. warmed
                // during startup or when focusing the tab in the top bar).
                val cfg = latestServerConfig
                val ramKey = if (cfg != null) homeCacheKeyFor(currentProfile, tab, genre, availabilityFilter, cfg) else null
                val ramRows = ramKey?.let { homeContentCache.peekMemory(it, currentJellyfinBase()) }
                    ?.withoutDeleted()
                    ?.takeIf { it.isNotEmpty() }
                if (ramRows != null) {
                    val ramFeatured = pickInitialFeatured(ramRows)
                    lastLoadedTab = tab
                    displayedContent = ramKey to ramRows
                    _featuredState.update { it.copy(featuredItem = ramFeatured, previewStream = null) }
                    _uiState.update {
                        it.copy(
                            activeTab = tab,
                            selectedGenre = genre,
                            availabilityFilter = availabilityFilter,
                            rows = ramRows,
                            featuredItem = ramFeatured,
                            isLoading = false,
                            errorMessage = null,
                            previewStream = null
                        )
                    }
                    if (ramFeatured != null) onItemFocused(ramFeatured, force = true)
                    showingCachedOnEntry = true
                }
            }
        }

        // Switching tabs without a RAM hit: update activeTab immediately so the top bar responds
        // on Frame 0. For row-based tabs we check disk cache (~15 ms) BEFORE flashing a spinner;
        // only Collections/Live TV or true cache misses clear the previous tab and show a spinner.
        val isRowTab = tab != HomeTab.COLLECTIONS && tab != HomeTab.LIVE_TV
        val deferClearForDiskCache = !showingCachedOnEntry && !background && !forceRefresh && isRowTab
        val clearPreviousTab = !showingCachedOnEntry && !background && !deferClearForDiskCache &&
            lastLoadedTab != null && lastLoadedTab != tab
        if (clearPreviousTab) lastLoadedTab = null

        if (!showingCachedOnEntry && !background) {
            if (clearPreviousTab) {
                _featuredState.update { it.copy(featuredItem = null, previewStream = null) }
            } else {
                _featuredState.update { it.copy(previewStream = null) }
            }
            _uiState.update {
                it.copy(
                    activeTab = tab,
                    selectedGenre = genre,
                    availabilityFilter = availabilityFilter,
                    rows = if (clearPreviousTab) emptyList() else it.rows,
                    featuredItem = if (clearPreviousTab) null else it.featuredItem,
                    isLoading = if (deferClearForDiskCache) it.isLoading else true,
                    errorMessage = null,
                    previewStream = null
                )
            }
        }

        catalogJob = viewModelScope.launch(Dispatchers.IO) {
            val profile = currentProfile ?: authRepository.activeProfileFlow.first()
            if (profile == null) {
                _uiState.update { it.copy(isLoading = false, errorMessage = strings.commonNoActiveProfile) }
                return@launch
            }
            val serverConfig = latestServerConfig ?: prefs.serverConfigFlow.first().also { latestServerConfig = it }
            if (currentState.profile != profile || currentState.isSeerrConfigured != prefs.isSeerrConfigured) {
                _uiState.update { it.copy(profile = profile, isSeerrConfigured = prefs.isSeerrConfigured) }
            }

            // Download badge / 4K capability / library views: never block the rows on them.
            refreshAuxiliaryState(profile)

            // Stale-while-revalidate: paint the last good content for this exact view right away
            // (no spinner), then swap in the fresh rows below. A user-initiated Refresh skips it.
            val cacheKey = homeCacheKeyFor(profile, tab, genre, availabilityFilter, serverConfig)
            editedContent?.let { (key, rows) ->
                if (displayedContent?.first == key) displayedContent = key to rows
                runCatching { homeContentCache.write(key, rows, currentJellyfinBase()) }
            }
            var showingCachedContent = showingCachedOnEntry
            if (!showingCachedContent && cacheKey != null && !forceRefresh && !background) {
                val cachedRows = try {
                    homeContentCache.read(cacheKey, currentJellyfinBase())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                    ?.withoutDeleted()
                ensureActive()
                if (!cachedRows.isNullOrEmpty() && generation == catalogGeneration) {
                    val cachedFeatured = pickInitialFeatured(cachedRows)
                    lastLoadedTab = tab
                    displayedContent = cacheKey to cachedRows
                    _featuredState.update { it.copy(featuredItem = cachedFeatured, previewStream = null) }
                    _uiState.update {
                        it.copy(rows = cachedRows, featuredItem = cachedFeatured, isLoading = false)
                    }
                    showingCachedContent = true
                    if (cachedFeatured != null) onItemFocused(cachedFeatured, force = true)
                } else if (deferClearForDiskCache && generation == catalogGeneration) {
                    // Disk cache also missed: now clear the previous tab's content and show spinner.
                    val switchingFromOther = lastLoadedTab != null && lastLoadedTab != tab
                    if (switchingFromOther) lastLoadedTab = null
                    if (switchingFromOther) {
                        _featuredState.update { it.copy(featuredItem = null, previewStream = null) }
                    }
                    _uiState.update {
                        it.copy(
                            rows = if (switchingFromOther) emptyList() else it.rows,
                            featuredItem = if (switchingFromOther) null else it.featuredItem,
                            isLoading = true
                        )
                    }
                }
            }

            val result: Result<CatalogLoadBundle> = try {
                Result.success(coroutineScope {
                    val collectionsDeferred = async {
                        // Collections carry no rating of their own, so restricted profiles don't get
                        // the hub at all (an adult saga's poster and name would otherwise show).
                        if (tab == HomeTab.COLLECTIONS && !profile.isRestricted) {
                            catalogRepository.loadBoxSetCollections(profile.jellyfinUserId)
                        } else emptyList()
                    }
                    val liveTvChannelsDeferred = async {
                        if (tab == HomeTab.LIVE_TV && !profile.isRestricted) {
                            catalogRepository.loadLiveTvChannelsAndPrograms(
                                profile.jellyfinUserId,
                                pastHours = prefs.liveTvSettings().let { if (it.catchupMode == com.seerflix.tv.core.model.CatchupMode.OFF) 0 else it.catchupDays * 24 }
                            )
                        } else emptyList()
                    }
                    val liveTvScheduledDeferred = async {
                        if (tab == HomeTab.LIVE_TV && !profile.isRestricted) catalogRepository.loadScheduledRecordings() else emptyList()
                    }
                    val liveTvRecordingsDeferred = async {
                        if (tab == HomeTab.LIVE_TV && !profile.isRestricted) {
                            // Recordings are library items like any other: same rating rules.
                            com.seerflix.tv.core.model.ContentRatingHelper.filterForProfile(
                                catalogRepository.loadLiveTvRecordings(profile.jellyfinUserId),
                                profile
                            )
                        } else emptyList()
                    }
                    val playlistsDeferred = async {
                        if (tab == HomeTab.MY_LIST) {
                            catalogRepository.loadPlaylists(profile.jellyfinUserId)
                        } else emptyList()
                    }
                    val rowsDeferred = async {
                        when (tab) {
                            HomeTab.COLLECTIONS, HomeTab.LIVE_TV -> emptyList()
                            HomeTab.NEW_AND_POPULAR -> catalogRepository.loadNewAndPopular(
                                userId = profile.jellyfinUserId,
                                availabilityFilter = availabilityFilter,
                                activeProfile = profile,
                                forceRefresh = forceRefresh
                            )
                            HomeTab.MY_LIST -> {
                                val listItems = catalogRepository.loadMyList(profile.jellyfinUserId)
                                if (listItems.isEmpty()) {
                                    emptyList()
                                } else {
                                    val movies = listItems.filter { it.mediaType == MediaType.MOVIE }
                                    val shows = listItems.filter { it.mediaType != MediaType.MOVIE }
                                    buildList {
                                        add(
                                            CatalogRow(
                                                id = "my_list_page",
                                                title = "My List",
                                                style = RowStyle.POSTER,
                                                items = listItems
                                            )
                                        )
                                        if (shows.isNotEmpty() && movies.isNotEmpty()) {
                                            add(CatalogRow("my_list_shows", "Saved TV Shows", RowStyle.POSTER, shows))
                                            add(CatalogRow("my_list_movies", "Saved Movies", RowStyle.POSTER, movies))
                                        }
                                    }
                                }
                            }
                            HomeTab.HOME, HomeTab.SHOWS, HomeTab.MOVIES -> {
                                val activeGenre = if (genre.movieGenreId == null && genre.tvGenreId == null) null else genre
                                catalogRepository.loadHomeRows(
                                    userId = profile.jellyfinUserId,
                                    filterType = tab.filter,
                                    genreFilter = activeGenre,
                                    availabilityFilter = availabilityFilter,
                                    activeProfile = profile,
                                    forceRefresh = forceRefresh
                                )
                            }
                        }
                    }

                    // The library index can lag a deletion: never bring a deleted title back.
                    val rows = rowsDeferred.await().withoutDeleted()
                    CatalogLoadBundle(
                        rows = rows,
                        collections = collectionsDeferred.await(),
                        playlists = playlistsDeferred.await(),
                        liveChannels = liveTvChannelsDeferred.await(),
                        liveRecordings = liveTvRecordingsDeferred.await(),
                        liveScheduled = liveTvScheduledDeferred.await(),
                        featured = pickInitialFeatured(rows)
                    )
                })
            } catch (e: CancellationException) {
                // Superseded by a newer load (or ViewModel cleared): rethrow, never surface as an
                // error. A stray CancellationException from a child (e.g. a timeout) while this job
                // is still active is a real failure and must not leave isLoading stuck at true.
                ensureActive()
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(e)
            }
            ensureActive()
            if (generation != catalogGeneration) return@launch

            result.onSuccess { bundle ->
                val completedAtMs = android.os.SystemClock.elapsedRealtime()
                lastLoadedTab = tab
                lastNetworkLoadAtMs = completedAtMs
                tabSnapshots[viewKey] = TabSnapshot(
                    bundle = bundle,
                    cacheKey = cacheKey,
                    profileSignature = profile.homeContentSignature(),
                    networkLoadedAtMs = completedAtMs
                )
                // Background swap over cached content: keep the hero (and its enrichment / preview)
                // when the title the user is looking at is still on the page, so nothing jumps.
                val currentFeaturedId = _featuredState.value.featuredItem?.id ?: _uiState.value.featuredItem?.id
                val keepFeatured = (showingCachedContent || background) && currentFeaturedId != null &&
                    bundle.rows.any { row -> row.items.any { it.id == currentFeaturedId } }
                if (!keepFeatured) {
                    _featuredState.update { it.copy(featuredItem = bundle.featured, previewStream = null) }
                }
                _uiState.update { state ->
                    val nextPlaylists = if (tab == HomeTab.MY_LIST) bundle.playlists else state.playlists
                    val nextFeatured = if (keepFeatured) state.featuredItem else bundle.featured
                    // Avoid triggering a full UI recomposition when revalidation returned identical data.
                    if (!state.isLoading &&
                        state.rows == bundle.rows &&
                        state.collections == bundle.collections &&
                        state.playlists == nextPlaylists &&
                        state.liveTvChannels == bundle.liveChannels &&
                        state.liveTvRecordings == bundle.liveRecordings &&
                        state.liveTvScheduled == bundle.liveScheduled &&
                        state.featuredItem == nextFeatured
                    ) {
                        state
                    } else {
                        state.copy(
                            rows = bundle.rows,
                            collections = bundle.collections,
                            playlists = nextPlaylists,
                            liveTvChannels = bundle.liveChannels,
                            liveTvRecordings = bundle.liveRecordings,
                            liveTvScheduled = bundle.liveScheduled,
                            featuredItem = nextFeatured,
                            isLoading = false
                        )
                    }
                }
                displayedContent = cacheKey?.let { it to bundle.rows }
                if (!keepFeatured && bundle.featured != null) {
                    onItemFocused(bundle.featured, force = true)
                }
                if (cacheKey != null && bundle.rows.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        runCatching { homeContentCache.write(cacheKey, bundle.rows, currentJellyfinBase()) }
                    }
                }
                if (tab == HomeTab.HOME && availabilityFilter == AvailabilityFilter.ALL) {
                    launch(Dispatchers.IO) {
                        val continueItems = bundle.rows.firstOrNull { it.id == "continue_watching" }?.items.orEmpty()
                        val channelItems = bundle.rows.firstOrNull { it.id == "trending_now" }?.items
                            ?: bundle.rows.firstOrNull { it.id != "continue_watching" }?.items.orEmpty()
                        tvChannelSyncManager.syncHomeChannels(
                            continueItems,
                            channelItems,
                            profileLocked = _uiState.value.profile?.hasPin == true,
                            keepReadyPromotion = readyPromotionFilter()
                        )
                    }
                }
            }.onFailure { err ->
                val message = UnifiedCatalogRepository.formatHttpError(err, strings.homeLoadFailed)
                val keepsCurrentContent = lastLoadedTab == tab
                if (!keepsCurrentContent) {
                    _featuredState.update { it.copy(featuredItem = null, previewStream = null) }
                }
                _uiState.update {
                    if (keepsCurrentContent) {
                        // Refresh of the visible tab failed: keep what's on screen.
                        it.copy(isLoading = false, errorMessage = message)
                    } else {
                        // The content on screen belongs to another tab; clear it so the
                        // error + Retry state is shown instead of mislabelled stale rows.
                        displayedContent = null
                        it.copy(
                            isLoading = false,
                            errorMessage = message,
                            rows = emptyList(),
                            collections = emptyList(),
                            liveTvChannels = emptyList(),
                            liveTvRecordings = emptyList(),
                            featuredItem = null,
                            previewStream = null
                        )
                    }
                }
                if (keepsCurrentContent && !background) {
                    // The full-screen error UI only appears when nothing is loaded, so tell the
                    // user a background refresh failed instead of failing silently.
                    showActionFeedback(message)
                }
            }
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
                        } else _uiState.value.libraryViews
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

    private fun pickInitialFeatured(rows: List<CatalogRow>): UnifiedMediaItem? =
        rows.firstOrNull { it.id != "continue_watching" }?.items?.firstOrNull()
            ?: rows.firstOrNull()?.items?.firstOrNull()

    private fun currentJellyfinBase(): String =
        prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }

    /** Only the row-based tabs are cached; Collections / Live TV load as before. */
    private fun homeCacheKeyFor(
        profile: UserProfile,
        tab: HomeTab,
        genre: GenreFilterOption,
        availabilityFilter: AvailabilityFilter,
        serverConfig: ServerConfig
    ): HomeContentCache.Key? {
        if (tab == HomeTab.COLLECTIONS || tab == HomeTab.LIVE_TV) return null
        return HomeContentCache.keyFor(
            profile = profile,
            tab = tab.name,
            genreId = genre.id,
            availability = availabilityFilter.name,
            seerrConfigured = serverConfig.isSeerrConfigured,
            // The extra servers this profile is signed in to are part of what Home shows.
            jellyfinServer = serverConfig.jellyfinUrl.ifBlank { serverConfig.jellyfinLocalUrl } +
                prefs.extraServers.filter { prefs.userIdFor(it.id) != null }.joinToString("") { "+${it.id}" },
            seerrServer = serverConfig.seerrUrl.ifBlank { serverConfig.seerrLocalUrl },
            metadataLanguage = profile.metadataLanguage.ifBlank { "en" },
            seasonKey = com.seerflix.tv.core.data.SeasonalCatalogEngine.activePlan(java.time.LocalDate.now()).seasonKey
        )
    }

    private data class CatalogLoadBundle(
        val rows: List<CatalogRow>,
        val collections: List<CollectionSummary>,
        val playlists: List<com.seerflix.tv.core.model.PlaylistSummary> = emptyList(),
        val liveChannels: List<LiveTvChannel>,
        val liveRecordings: List<UnifiedMediaItem>,
        val liveScheduled: List<com.seerflix.tv.core.model.ScheduledRecording> = emptyList(),
        val featured: UnifiedMediaItem?
    ) {
        fun hasContentFor(tab: HomeTab): Boolean = when (tab) {
            HomeTab.COLLECTIONS -> collections.isNotEmpty()
            HomeTab.LIVE_TV -> liveChannels.isNotEmpty() || liveRecordings.isNotEmpty()
            HomeTab.MY_LIST -> rows.isNotEmpty() || playlists.isNotEmpty()
            else -> rows.isNotEmpty()
        }
    }
}

private const val LIBRARY_CHANGE_DEBOUNCE_MS = 8_000L
private const val USER_DATA_DEBOUNCE_MS = 3_000L
private const val LIVE_TV_STALE_MS = 5 * 60_000L
private const val TAB_FRESH_TTL_MS = 3 * 60_000L

/** The profile fields that change what Home shows. */
private fun UserProfile.homeContentSignature(): List<Any?> = listOf(
    id, jellyfinUserId, effectiveRatingLimit, kidsMode, allowKidsRequests, hiddenHomeRowIds, homeRowOrder,
    pinnedLibraryIds, mergeNextUpIntoContinueWatching, metadataLanguage
)
