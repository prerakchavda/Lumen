package com.seerflix.tv.feature.details

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.DetailsSeedCache
import com.seerflix.tv.core.data.TasteRating
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.data.runCatchingCancellable
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.iptv.IptvMovie
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.model.ArrServerOption
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.model.ContentRatingLimit
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.PlaylistSummary
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.MediaClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.QueueEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

@Immutable
data class DetailsUiState(
    val item: UnifiedMediaItem? = null,
    val recommendations: List<UnifiedMediaItem> = emptyList(),
    val collectionSaga: CollectionSummary? = null,
    val selectedSeasonNumber: Int = 1,
    /**
     * Which season is selected ([seasonSelectionKey]). Season numbers aren't unique: Jellyfin-only
     * seasons without an index number (e.g. "Specials") all map to season 1.
     */
    val selectedSeasonKey: String? = null,
    val episodes: List<EpisodeSummary> = emptyList(),
    val episodesLoading: Boolean = false,
    val has4kServer: Boolean = true,
    val selectedMediaSourceId: String? = null,
    val arrServers: List<ArrServerOption> = emptyList(),
    val arrServersLoading: Boolean = false,
    val showRequestModal: Boolean = false,
    val isSubmittingRequest: Boolean = false,
    val showReportIssueModal: Boolean = false,
    val isReportingIssue: Boolean = false,
    val isSeerrConfigured: Boolean = true,
    val canSubmitRequests: Boolean = true,
    /** Kids / rating-limited profiles never get destructive actions, whatever the Jellyfin account may do. */
    val isRestrictedProfile: Boolean = false,
    val feedbackBanner: String? = null,
    val feedbackIsError: Boolean = false,
    val isLoading: Boolean = true,
    /**
     * [item] is still the clicked card's data (seed from [DetailsSeedCache]) while the full load
     * runs. The screen renders it immediately but keeps state-dependent actions (request, My List,
     * watched, reminder, ...) as placeholders until the real availability data arrives.
     */
    val isRefining: Boolean = false,
    val errorMessage: String? = null,
    /** The active profile's parental limit disallows this title (search/cast/recs/deep link). */
    val isBlockedByParentalControls: Boolean = false,
    val playlists: List<PlaylistSummary> = emptyList(),
    val showPlaylistDialog: Boolean = false,
    val showMediaInfoDialog: Boolean = false,
    val showTrackPickerDialog: Boolean = false,
    val showDeleteConfirmDialog: Boolean = false,
    val episodeMenuTarget: EpisodeSummary? = null,
    val itemDeleted: Boolean = false,
    val themeSongUrl: String? = null,
    /** This profile's thumbs rating for the title (drives Top Picks / "Because you watched"). */
    val tasteRating: TasteRating? = null,
    val showRateMenu: Boolean = false,
    /** The title is on the user's IPTV provider (movies play from here, shows open their episodes). */
    val iptvLink: IptvDetailsLink? = null
)

/** An IPTV copy of the title on this page. */
@Immutable
data class IptvDetailsLink(
    val movie: IptvMovie? = null,
    val seriesId: Long? = null,
    /** Saved IPTV position of [movie]; 0 = not started. */
    val resumePositionMs: Long = 0L
)

/** Identifies a season uniquely (season numbers can repeat, see [DetailsUiState.selectedSeasonKey]). */
fun seasonSelectionKey(season: SeasonSummary): String =
    season.jellyfinSeasonId ?: "n${season.seasonNumber}"

/** The selected season among [seasons]: by key, falling back to the season number. */
fun DetailsUiState.selectedSeasonIn(seasons: List<SeasonSummary>): SeasonSummary? =
    selectedSeasonKey?.let { k -> seasons.firstOrNull { seasonSelectionKey(it) == k } }
        ?: seasons.firstOrNull { it.seasonNumber == selectedSeasonNumber }

@HiltViewModel
class DetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    private val playbackManager: JellyfinPlaybackManager,
    private val sessionPreferences: SessionPreferences,
    private val iptvRepository: IptvRepository,
    @com.seerflix.tv.core.network.MediaClient val mediaHttpClient: okhttp3.OkHttpClient
) : ViewModel() {

    private val tmdbIdArg: Int? = savedStateHandle.get<String>("tmdbId")?.toIntOrNull()?.takeIf { it > 0 }
    private val jellyfinIdArg: String? = savedStateHandle.get<String>(
        "jellyfinId"
    )?.takeIf { it.isNotBlank() && it != "none" }
    private val mediaTypeArg: MediaType = runCatching {
        MediaType.valueOf(savedStateHandle.get<String>("mediaType") ?: "MOVIE")
    }.getOrDefault(MediaType.MOVIE)

    private val _uiState = MutableStateFlow(DetailsUiState())
    val uiState: StateFlow<DetailsUiState> = _uiState.asStateFlow()

    /** UI strings for the active profile's language, read when a message is produced. */
    private val strings: UiStrings
        get() = stringsForLanguage(sessionPreferences.cachedUiLanguage)

    private val activeProfileRef = AtomicReference<UserProfile?>(null)
    private val activeProfile: UserProfile?
        get() = activeProfileRef.get()
    private val activeUserId: String
        get() = activeProfile?.jellyfinUserId.orEmpty()

    private val coordinatorHost = DetailsCoordinatorHost(
        scope = viewModelScope,
        uiState = _uiState,
        strings = { strings },
        activeProfile = { activeProfile }
    )
    private val requestCoordinator = DetailsRequestCoordinator(
        host = coordinatorHost,
        catalogRepository = catalogRepository,
        refreshStatusSilently = ::refreshStatusSilently,
        onAfterRequestCancelled = ::syncPollingAfterCancel
    )
    private val playbackActions = DetailsPlaybackActions(
        host = coordinatorHost,
        playbackManager = playbackManager,
        iptvRepository = iptvRepository
    )
    private val personalActions = DetailsPersonalActions(
        host = coordinatorHost,
        catalogRepository = catalogRepository,
        refreshStatusSilently = ::refreshStatusSilently
    )

    private var pollingJob: Job? = null

    /** The status refresh started on return from the player; cancelled when hidden again. */
    private var visibleRefreshJob: Job? = null
    private var seasonJob: Job? = null
    private var loadJob: Job? = null

    @Volatile private var isScreenVisible = true

    @Volatile private var hasBeenHidden = false

    init {
        loadAll()
        // The player's "stopped" report can land after this screen is back on top (the Details
        // entry is STARTED when the exit transition begins, before the player is disposed).
        viewModelScope.launch {
            playbackManager.stopReported.collect {
                if (isScreenVisible && !_uiState.value.isRefining && _uiState.value.item != null) {
                    scheduleReturnRefresh()
                }
            }
        }
    }

    private fun scheduleReturnRefresh() {
        visibleRefreshJob?.cancel()
        visibleRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            // Let the player register its "stopped" report, then wait for the server to store the
            // new resume position before reading it back.
            delay(RETURN_REFRESH_DELAY_MS)
            playbackManager.awaitPendingStops()
            refreshStatusSilently()
        }
    }

    /** Called by the screen when it becomes visible again (lifecycle STARTED). */
    fun onScreenVisible() {
        isScreenVisible = true
        // While the seed is showing, loadAll() is still running and starts polling itself.
        if (_uiState.value.isRefining) return
        val item = _uiState.value.item ?: return
        if (hasBeenHidden) {
            hasBeenHidden = false
            // Returning from the player: pick up new resume position / watched state.
            // Tracked: hidden/visible twice in a row must not run two refreshes that each start
            // a polling loop (one would be orphaned and poll under the player). Waits for the
            // player's "stopped" report so the new resume position is read back.
            scheduleReturnRefresh()
        } else {
            startLivePollingIfNeeded(item)
        }
    }

    /**
     * Called when the screen is covered (player, another Details page) or the app is backgrounded:
     * stop the 15s Seerr/Jellyfin polling instead of letting it run under the player.
     */
    @Synchronized
    fun onScreenHidden() {
        isScreenVisible = false
        hasBeenHidden = true
        visibleRefreshJob?.cancel()
        pollingJob?.cancel()
        pollingJob = null
    }

    fun loadAll() {
        loadJob?.cancel()
        seasonJob?.cancel()
        playbackActions.cancelIptv()
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                // Keep whatever is already on screen (e.g. a seed) instead of blanking it.
                it.copy(isLoading = it.item == null, errorMessage = null, isBlockedByParentalControls = false)
            }
            val profile = authRepository.activeProfileFlow.first()
            if (profile == null) {
                activeProfileRef.set(null)
                _uiState.update {
                    it.copy(
                        item = null,
                        isLoading = false,
                        isRefining = false,
                        errorMessage = strings.commonNoActiveProfile
                    )
                }
                return@launch
            }
            activeProfileRef.set(profile)
            val userId = profile.jellyfinUserId
            val seerrConfigured = sessionPreferences.isSeerrConfigured
            val resolvedType = if (mediaTypeArg == MediaType.EPISODE) MediaType.SERIES else mediaTypeArg

            // Instant render: paint the clicked card's data now; the full load merges in below.
            if (_uiState.value.item == null) {
                DetailsSeedCache.get(tmdbIdArg, jellyfinIdArg, mediaTypeArg)
                    ?.let(::seedForDisplay)
                    ?.takeIf { isSeedAllowed(it, profile) }
                    ?.let { seed ->
                        _uiState.update {
                            it.copy(
                                item = seed,
                                isLoading = false,
                                isRefining = true,
                                isSeerrConfigured = seerrConfigured,
                                canSubmitRequests = profile.canSubmitRequests,
                                isRestrictedProfile = profile.isRestricted
                            )
                        }
                    }
            }

            // Work that only needs the route args runs in parallel with loadFullDetails() instead
            // of waiting for it. (Exceptions are contained so they can't cancel the main load.)
            if (seerrConfigured) {
                launch {
                    val has4k = runCatchingCancellable {
                        catalogRepository.has4kServerConfigured(resolvedType)
                    }.getOrNull()
                    if (has4k != null) _uiState.update { it.copy(has4kServer = has4k) }
                }
            }
            val earlyRecs: Deferred<List<UnifiedMediaItem>>? =
                if (seerrConfigured && tmdbIdArg != null && mediaTypeArg != MediaType.EPISODE) {
                    async {
                        runCatchingCancellable {
                            catalogRepository.loadRecommendations(
                                userId = userId,
                                tmdbId = tmdbIdArg,
                                jellyfinId = jellyfinIdArg,
                                mediaType = mediaTypeArg,
                                activeProfile = profile
                            )
                        }.getOrDefault(emptyList())
                    }
                } else {
                    null
                }

            val result = catalogRepository.loadFullDetails(
                userId = userId,
                tmdbId = tmdbIdArg,
                jellyfinId = jellyfinIdArg,
                mediaType = mediaTypeArg
            )
            // loadFullDetails() runCatching-wraps CancellationException; don't show it as an error.
            ensureActive()

            result.onSuccess { loaded ->
                // Parental gate: Details can be reached from search, cast, recommendations, a saga
                // row or a deep link, none of which guarantee the rating was filtered upstream.
                if (!ContentRatingHelper.isAllowed(loaded, profile)) {
                    earlyRecs?.cancel()
                    _uiState.update {
                        it.copy(
                            item = null,
                            isLoading = false,
                            isRefining = false,
                            errorMessage = strings.detailsBlockedForProfile,
                            isBlockedByParentalControls = true
                        )
                    }
                    return@onSuccess
                }
                val item = loaded.sharingWith(_uiState.value.item)
                val defaultSeason = item.seasons.firstOrNull()?.seasonNumber ?: 1
                _uiState.update {
                    it.copy(
                        item = item,
                        selectedSeasonNumber = defaultSeason,
                        selectedSeasonKey = item.seasons.firstOrNull()?.let(::seasonSelectionKey),
                        selectedMediaSourceId = it.selectedMediaSourceId ?: item.mediaVersions.firstOrNull()?.id,
                        isSeerrConfigured = seerrConfigured,
                        canSubmitRequests = profile.canSubmitRequests,
                        isRestrictedProfile = profile.isRestricted,
                        isLoading = false,
                        isRefining = false
                    )
                }

                playbackActions.findOnIptv(item, profile)
                loadSecondarySections(userId, item, profile, earlyRecs)

                if (item.mediaType == MediaType.SERIES && item.seasons.isNotEmpty()) {
                    selectSeason(defaultSeason)
                }

                if (isScreenVisible) startLivePollingIfNeeded(item)
            }.onFailure { err ->
                earlyRecs?.cancel()
                _uiState.update {
                    it.copy(
                        // A seed alone can't back the state-dependent actions; show the Retry screen.
                        item = null,
                        isLoading = false,
                        isRefining = false,
                        errorMessage = UnifiedCatalogRepository.formatHttpError(err, strings.detailsLoadFailed)
                    )
                }
            }
        }
    }

    private fun kotlinx.coroutines.CoroutineScope.loadSecondarySections(
        userId: String,
        item: UnifiedMediaItem,
        profile: UserProfile,
        earlyRecs: Deferred<List<UnifiedMediaItem>>?
    ) {
        launch(Dispatchers.IO) {
            val rating = runCatchingCancellable { catalogRepository.ratingFor(userId, item) }.getOrNull()
            _uiState.update { if (it.item?.id == item.id) it.copy(tasteRating = rating) else it }
        }
        launch(Dispatchers.IO) {
            val early = runCatchingCancellable { earlyRecs?.await().orEmpty() }.getOrDefault(emptyList())
            val recs = early.ifEmpty {
                // Seerr had nothing (or the route lacked a TMDB id): fall back to the
                // resolved ids, which can include a Jellyfin id for "similar items".
                if (earlyRecs != null && item.jellyfinId == null) {
                    emptyList()
                } else {
                    runCatchingCancellable {
                        catalogRepository.loadRecommendations(
                            userId = userId,
                            tmdbId = item.tmdbId,
                            jellyfinId = item.jellyfinId,
                            mediaType = item.mediaType,
                            activeProfile = profile
                        )
                    }.getOrDefault(emptyList())
                }
            }
            // Row keys are item ids; a duplicate (TMDB recs do repeat) would crash the LazyRow.
            _uiState.update { it.copy(recommendations = recs.distinctBy { r -> r.id }) }
        }
        item.collectionId?.let { colId ->
            launch(Dispatchers.IO) {
                val saga = runCatchingCancellable {
                    catalogRepository.loadCollectionSaga(userId, colId, activeProfile = profile)
                }.getOrNull()
                _uiState.update {
                    it.copy(
                        collectionSaga = saga?.let { s ->
                            s.copy(items = s.items.distinctBy { p -> p.id })
                        }
                    )
                }
            }
        }
        if (profile.themeSongsEnabled && !item.jellyfinId.isNullOrBlank()) {
            launch(Dispatchers.IO) {
                val themeUrl = runCatchingCancellable {
                    catalogRepository.loadThemeSongUrl(userId, item.jellyfinId)
                }.getOrNull()
                if (!themeUrl.isNullOrBlank()) {
                    _uiState.update { it.copy(themeSongUrl = themeUrl) }
                }
            }
        }
    }

    /**
     * Shapes a clicked card for display while the full load runs. A Continue Watching episode card
     * opens its parent series, so present it as the series (series title; the episode's own
     * overview / TMDB id / runtime would be wrong for the series page).
     */
    private fun seedForDisplay(seed: UnifiedMediaItem): UnifiedMediaItem =
        if (seed.mediaType == MediaType.EPISODE) {
            seed.copy(
                mediaType = MediaType.SERIES,
                title = seed.seriesName?.takeIf { it.isNotBlank() } ?: seed.title.substringBefore(" • "),
                tmdbId = null,
                overview = "",
                tagline = null,
                episodeLabel = null,
                runtimeMinutes = null,
                runtimeTicks = 0L,
                relatedVideos = emptyList(),
                youtubeTrailerKey = null,
                localTrailerItemId = null
            )
        } else {
            seed
        }

    /**
     * The seed must never flash a title the profile can't see. With a rating limit in force, only
     * trust a seed whose rating (and, for Kids Mode, genres) is actually known; an unrated card
     * would otherwise count as PG. Unknown seeds wait for the authoritative full load.
     */
    private fun isSeedAllowed(seed: UnifiedMediaItem, profile: UserProfile): Boolean {
        if (profile.effectiveRatingLimit == ContentRatingLimit.ALL) return true
        if (seed.isAdult || seed.maturityRating.isNullOrBlank()) return false
        if (profile.kidsMode && seed.genres.isEmpty()) return false
        return ContentRatingHelper.isAllowed(seed, profile)
    }

    /**
     * Keeps the artwork that is already on screen (seed -> full, poll -> poll) so the backdrop
     * doesn't visibly swap to a different-but-equivalent URL, and reuses unchanged list instances
     * so the sections that take them can skip recomposition on a poll tick.
     */
    private fun UnifiedMediaItem.sharingWith(prev: UnifiedMediaItem?): UnifiedMediaItem {
        if (prev == null) return this
        val merged = copy(
            backdropUrl = prev.backdropUrl ?: backdropUrl,
            genres = genres.reuse(prev.genres),
            mediaBadges = mediaBadges.reuse(prev.mediaBadges),
            relatedVideos = relatedVideos.reuse(prev.relatedVideos),
            seasons = seasons.reuse(prev.seasons),
            cast = cast.reuse(prev.cast),
            mediaVersions = mediaVersions.reuse(prev.mediaVersions),
            extras = extras.reuse(prev.extras)
        )
        return if (merged == prev) prev else merged
    }

    private fun <T> List<T>.reuse(old: List<T>): List<T> = if (this == old) old else this

    fun selectMediaSource(mediaSourceId: String) {
        _uiState.update { it.copy(selectedMediaSourceId = mediaSourceId) }
    }

    fun selectSeason(season: SeasonSummary) = selectSeason(season.seasonNumber, seasonSelectionKey(season))

    fun selectSeason(seasonNumber: Int, seasonKey: String? = null) {
        val item = _uiState.value.item ?: return
        val season = seasonKey?.let { k -> item.seasons.firstOrNull { seasonSelectionKey(it) == k } }
            ?: item.seasons.firstOrNull { it.seasonNumber == seasonNumber }
        val key = season?.let(::seasonSelectionKey)
        // Flipping quickly through seasons used to race: a slow earlier season could land last
        // and show Season 1's episodes under the Season 3 tab. Cancel the previous load and
        // only accept results that still match the selected season.
        seasonJob?.cancel()
        _uiState.update {
            it.copy(
                selectedSeasonNumber = seasonNumber,
                selectedSeasonKey = key,
                episodesLoading = true
            )
        }
        val userId = activeUserId
        seasonJob = viewModelScope.launch(Dispatchers.IO) {
            val eps = runCatchingCancellable {
                catalogRepository.loadSeasonEpisodes(
                    userId = userId,
                    tmdbId = item.tmdbId,
                    jellyfinSeriesId = item.jellyfinId,
                    jellyfinSeasonId = season?.jellyfinSeasonId,
                    seasonNumber = seasonNumber
                )
            }.getOrDefault(emptyList())
            ensureActive()
            _uiState.update {
                if (it.selectedSeasonNumber != seasonNumber || it.selectedSeasonKey != key) {
                    it
                } else {
                    it.copy(episodes = eps.distinctBy { e -> e.id }, episodesLoading = false)
                }
            }
        }
    }

    fun openRequestModal() = requestCoordinator.openRequestModal()

    fun closeRequestModal() = requestCoordinator.closeRequestModal()

    fun submitRequest(
        requestHd: Boolean,
        request4k: Boolean,
        seasons: List<Int>?,
        hdServerId: Int? = null,
        hdProfileId: Int? = null,
        hdRootFolder: String? = null,
        uhdServerId: Int? = null,
        uhdProfileId: Int? = null,
        uhdRootFolder: String? = null
    ) = requestCoordinator.submitRequest(
        DetailsRequestSubmission(
            requestHd = requestHd,
            request4k = request4k,
            seasons = seasons,
            hdServerId = hdServerId,
            hdProfileId = hdProfileId,
            hdRootFolder = hdRootFolder,
            uhdServerId = uhdServerId,
            uhdProfileId = uhdProfileId,
            uhdRootFolder = uhdRootFolder
        )
    )

    fun shuffleSeries(onQueue: (List<QueueEntry>) -> Unit) = playbackActions.shuffleSeries(onQueue)

    fun showInfoBanner(message: String, isError: Boolean = false) {
        _uiState.update { it.copy(feedbackBanner = message, feedbackIsError = isError) }
    }

    fun cancelRequest(requestId: Int) = requestCoordinator.cancelRequest(requestId)

    fun openReportIssueModal() = requestCoordinator.openReportIssueModal()

    fun closeReportIssueModal() = requestCoordinator.closeReportIssueModal()

    fun submitIssue(issueType: SeerrIssueType, message: String) = requestCoordinator.submitIssue(issueType, message)

    fun toggleWatched() = personalActions.toggleWatched()

    suspend fun prepareIptvMovie(fromStart: Boolean): Boolean = playbackActions.prepareIptvMovie(fromStart)

    fun openExternalPlayer(context: Context) = playbackActions.openExternalPlayer(context)

    fun requestCollectionItem(part: UnifiedMediaItem, is4k: Boolean = false) =
        requestCoordinator.requestCollectionItem(part, is4k)

    fun requestAllMissingInCollection(is4k: Boolean = false) =
        requestCoordinator.requestAllMissingInCollection(is4k)

    fun toggleMyList() = personalActions.toggleMyList()

    fun openRateMenu() {
        if (_uiState.value.isRefining || _uiState.value.item == null) return
        _uiState.update { it.copy(showRateMenu = true) }
    }

    fun dismissRateMenu() {
        _uiState.update { it.copy(showRateMenu = false) }
    }

    /** Thumbs down / up / love (null clears); the same choice again also clears it. */
    fun rateTitle(rating: TasteRating?) = personalActions.submitTasteAction(rating, notInterested = false)

    fun markNotInterested() = personalActions.submitTasteAction(rating = null, notInterested = true)

    fun toggleReminder() = personalActions.toggleReminder()

    fun removeFromContinueWatching() = personalActions.removeFromContinueWatching()

    // ---- Phase 2: Playlists, Media Info, Pre-Playback Tracks, Delete & Season/Episode Watched ----

    fun openPlaylistDialog() = personalActions.openPlaylistDialog()

    fun dismissPlaylistDialog() {
        _uiState.update { it.copy(showPlaylistDialog = false) }
    }

    fun addToExistingPlaylist(playlistId: String, playlistName: String) =
        personalActions.saveToPlaylist(playlistId, playlistName)

    fun createAndAddToPlaylist(name: String) = personalActions.saveToPlaylist(playlistId = null, name = name)

    fun openMediaInfoDialog() {
        _uiState.update { it.copy(showMediaInfoDialog = true) }
    }

    fun dismissMediaInfoDialog() {
        _uiState.update { it.copy(showMediaInfoDialog = false) }
    }

    fun openTrackPickerDialog() {
        _uiState.update { it.copy(showTrackPickerDialog = true) }
    }

    fun dismissTrackPickerDialog() {
        _uiState.update { it.copy(showTrackPickerDialog = false) }
    }

    fun openDeleteConfirmDialog() {
        if (_uiState.value.item?.canDelete != true || activeProfile?.isRestricted == true) return
        _uiState.update { it.copy(showDeleteConfirmDialog = true) }
    }

    fun dismissDeleteConfirmDialog() {
        _uiState.update { it.copy(showDeleteConfirmDialog = false) }
    }

    fun confirmDeleteItem() = personalActions.confirmDeleteItem()

    fun openEpisodeMenu(episode: EpisodeSummary) {
        if (!episode.isAvailableInJellyfin) return
        _uiState.update { it.copy(episodeMenuTarget = episode) }
    }

    fun dismissEpisodeMenu() {
        _uiState.update { it.copy(episodeMenuTarget = null) }
    }

    fun toggleEpisodeWatched(episode: EpisodeSummary) = personalActions.toggleEpisodeWatched(episode)

    fun toggleCurrentSeasonWatched() = personalActions.toggleCurrentSeasonWatched()

    private fun hasActiveRequestOrDownload(item: UnifiedMediaItem): Boolean =
        item.hdStatus.isRequestedOrDownloading ||
            item.uhdStatus.isRequestedOrDownloading ||
            item.hdDownload != null ||
            item.uhdDownload != null

    @Synchronized
    private fun syncPollingAfterCancel(updatedItem: UnifiedMediaItem?) {
        if (updatedItem == null || !hasActiveRequestOrDownload(updatedItem)) {
            pollingJob?.cancel()
            pollingJob = null
        } else if (isScreenVisible && pollingJob?.isActive != true) {
            startLivePollingIfNeeded(updatedItem)
        }
    }

    // Called from Main and from IO (after a refresh): one polling loop at a time.
    @Synchronized
    private fun startLivePollingIfNeeded(initial: UnifiedMediaItem) {
        pollingJob?.cancel()
        // Only poll while something is actually requested/downloading. Previously any title not in
        // the library (`!isPlayable`) polled forever — rebuilding the Jellyfin library index and
        // re-fetching details every 15s just for viewing an unrequested movie.
        if (!isScreenVisible || !hasActiveRequestOrDownload(initial)) return

        pollingJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                refreshStatusSilently()
                val cur = _uiState.value.item ?: break
                if (!hasActiveRequestOrDownload(cur)) break
            }
        }
    }

    private suspend fun refreshStatusSilently() {
        val profile = activeProfile
        val userId = profile?.jellyfinUserId.orEmpty()
        if (userId.isBlank()) return
        // Pass the profile: without it the shared library index was rebuilt with no rating cap,
        // leaking unrestricted titles into a Kids profile's Home/Search lookups.
        catalogRepository.refreshLibraryIndex(userId, activeProfile = profile)
        val refreshed = catalogRepository.loadFullDetails(
            userId = userId,
            tmdbId = tmdbIdArg,
            jellyfinId = jellyfinIdArg,
            mediaType = mediaTypeArg,
            // Live download/request status: bypass the 120 s details cache.
            forceRefresh = true
        ).getOrNull() ?: return
        if (!ContentRatingHelper.isAllowed(refreshed, profile)) {
            pollingJob?.cancel()
            _uiState.update {
                it.copy(
                    item = null,
                    errorMessage = strings.detailsBlockedForProfile,
                    isBlockedByParentalControls = true
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                item = refreshed.sharingWith(it.item),
                // Keep the user's version choice if it still exists after the refresh.
                selectedMediaSourceId = it.selectedMediaSourceId
                    ?.takeIf { id ->
                        refreshed.mediaVersions.isEmpty() || refreshed.mediaVersions.any { v -> v.id == id }
                    }
                    ?: refreshed.mediaVersions.firstOrNull()?.id
            )
        }
        if (refreshed.mediaType == MediaType.SERIES) {
            val seasonNum = _uiState.value.selectedSeasonNumber
            val seasonKey = _uiState.value.selectedSeasonKey
            val season = _uiState.value.selectedSeasonIn(refreshed.seasons)
            val eps = runCatchingCancellable {
                catalogRepository.loadSeasonEpisodes(
                    userId = userId,
                    tmdbId = refreshed.tmdbId,
                    jellyfinSeriesId = refreshed.jellyfinId,
                    jellyfinSeasonId = season?.jellyfinSeasonId,
                    seasonNumber = seasonNum
                )
            }.getOrDefault(emptyList())
            // The user may have switched seasons while this was loading.
            _uiState.update {
                if (it.selectedSeasonNumber != seasonNum || it.selectedSeasonKey != seasonKey || it.episodesLoading) {
                    it
                } else {
                    val fresh = eps.distinctBy { e -> e.id }
                    // Unchanged list -> keep the old instance so the episode rows skip recomposition.
                    if (fresh == it.episodes) it else it.copy(episodes = fresh)
                }
            }
        }
        if (pollingJob?.isActive != true) {
            startLivePollingIfNeeded(refreshed)
        }
    }

    private companion object {
        const val RETURN_REFRESH_DELAY_MS = 500L
        const val POLL_INTERVAL_MS = 15_000L
    }
}
