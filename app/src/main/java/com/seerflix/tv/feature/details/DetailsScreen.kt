package com.seerflix.tv.feature.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.seerflix.tv.core.data.TasteRating
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.player.QueueEntry
import com.seerflix.tv.ui.components.EXTENDED_FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val RETURN_EPISODE_FOCUS_ATTEMPTS = 10
private val DPAD_DIRECTION_KEYS = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)

@Immutable
data class DetailsExtraActions(
    val onPlayWithOptions:
    (
        itemId: String,
        mediaSourceId: String?,
        fromStart: Boolean,
        audioIndex: Int?,
        subtitleIndex: Int?
    ) -> Unit = { _, _, _, _, _ -> },
    val onPlayQueue: (entries: List<QueueEntry>, shuffle: Boolean) -> Unit = { _, _ -> },
    /** Series: every episode, shuffled. */
    val onShuffleSeries: () -> Unit = {},
    val onSearchPerson: (name: String, personId: Int?, jellyfinPersonId: String?) -> Unit = { _, _, _ -> },
    val onOpenPlaylistDialog: () -> Unit = {},
    val onDismissPlaylistDialog: () -> Unit = {},
    val onAddToPlaylist: (playlistId: String, playlistName: String) -> Unit = { _, _ -> },
    val onCreatePlaylist: (name: String) -> Unit = {},
    val onOpenMediaInfo: () -> Unit = {},
    val onDismissMediaInfo: () -> Unit = {},
    val onOpenTrackPicker: () -> Unit = {},
    val onDismissTrackPicker: () -> Unit = {},
    val onOpenDeleteConfirm: () -> Unit = {},
    val onDismissDeleteConfirm: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onOpenEpisodeMenu: (EpisodeSummary) -> Unit = {},
    val onDismissEpisodeMenu: () -> Unit = {},
    val onToggleEpisodeWatched: (EpisodeSummary) -> Unit = {},
    val onToggleSeasonWatched: () -> Unit = {},
    val onOpenRateMenu: () -> Unit = {},
    val onDismissRateMenu: () -> Unit = {},
    val onRate: (TasteRating?) -> Unit = {},
    val onNotInterested: () -> Unit = {},
    val onShowInfoBanner: (String) -> Unit = {},
    /** Plays / opens the title's IPTV copy ([DetailsUiState.iptvLink]); the flag is "from start". */
    val onPlayIptv: (fromStart: Boolean) -> Unit = {}
)

@Composable
fun DetailsScreen(
    onBack: () -> Unit,
    onPlayItem: (String, String?) -> Unit,
    onPlayTrailer: (title: String, youtubeKey: String?, localTrailerId: String?) -> Unit,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onSearchActor: (name: String, personId: Int?) -> Unit,
    onPlayWithOptions:
    (
        itemId: String,
        mediaSourceId: String?,
        fromStart: Boolean,
        audioIndex: Int?,
        subtitleIndex: Int?
    ) -> Unit = { id, src, _, _, _ ->
        onPlayItem(id, src)
    },
    onPlayQueue: (List<QueueEntry>, Boolean) -> Unit = { _, _ -> },
    onSearchPerson: (name: String, personId: Int?, jellyfinPersonId: String?) -> Unit = { name, pid, _ ->
        onSearchActor(name, pid)
    },
    /** The IPTV player, after [DetailsViewModel.prepareIptvMovie] queued the movie. */
    onPlayIptv: () -> Unit = {},
    /** One IPTV show's episodes. */
    onOpenIptvSeries: (seriesId: Long) -> Unit = {},
    viewModel: DetailsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val iptvScope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext
    val strings = AppStrings.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(state.itemDeleted) {
        if (state.itemDeleted) onBack()
    }
    LaunchedEffect(lifecycleOwner, viewModel) {
        // Pause the 15s request/download polling while the player (or anything else) covers this
        // screen, and refresh resume/watched state when coming back.
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.onScreenVisible()
            try {
                awaitCancellation()
            } finally {
                viewModel.onScreenHidden()
            }
        }
    }

    ThemeSongPlayerEffect(
        themeSongUrl = state.themeSongUrl,
        mediaHttpClient = viewModel.mediaHttpClient,
        lifecycleOwner = lifecycleOwner
    )

    val extraActions = remember(
        viewModel,
        onPlayWithOptions,
        onPlayQueue,
        onSearchPerson,
        onPlayIptv,
        onOpenIptvSeries
    ) {
        DetailsExtraActions(
            onPlayIptv = { fromStart ->
                val link = viewModel.uiState.value.iptvLink
                val seriesId = link?.seriesId
                if (seriesId != null) {
                    onOpenIptvSeries(seriesId)
                } else if (link?.movie != null) {
                    iptvScope.launch { if (viewModel.prepareIptvMovie(fromStart)) onPlayIptv() }
                }
            },
            onPlayWithOptions = onPlayWithOptions,
            onPlayQueue = onPlayQueue,
            onShuffleSeries = { viewModel.shuffleSeries { queue -> onPlayQueue(queue, true) } },
            onSearchPerson = onSearchPerson,
            onOpenPlaylistDialog = viewModel::openPlaylistDialog,
            onDismissPlaylistDialog = viewModel::dismissPlaylistDialog,
            onAddToPlaylist = viewModel::addToExistingPlaylist,
            onCreatePlaylist = viewModel::createAndAddToPlaylist,
            onOpenMediaInfo = viewModel::openMediaInfoDialog,
            onDismissMediaInfo = viewModel::dismissMediaInfoDialog,
            onOpenTrackPicker = viewModel::openTrackPickerDialog,
            onDismissTrackPicker = viewModel::dismissTrackPickerDialog,
            onOpenDeleteConfirm = viewModel::openDeleteConfirmDialog,
            onDismissDeleteConfirm = viewModel::dismissDeleteConfirmDialog,
            onConfirmDelete = viewModel::confirmDeleteItem,
            onOpenEpisodeMenu = viewModel::openEpisodeMenu,
            onDismissEpisodeMenu = viewModel::dismissEpisodeMenu,
            onToggleEpisodeWatched = viewModel::toggleEpisodeWatched,
            onToggleSeasonWatched = viewModel::toggleCurrentSeasonWatched,
            onOpenRateMenu = viewModel::openRateMenu,
            onDismissRateMenu = viewModel::dismissRateMenu,
            onRate = viewModel::rateTitle,
            onNotInterested = viewModel::markNotInterested,
            onShowInfoBanner = { msg -> viewModel.showInfoBanner(msg) }
        )
    }

    val onSubmitRequest = remember(viewModel) {
        {
                hd: Boolean,
                uhd: Boolean,
                seasons: List<Int>?,
                hdSrv: Int?,
                hdProf: Int?,
                hdRoot: String?,
                uhdSrv: Int?,
                uhdProf: Int?,
                uhdRoot: String? ->
            viewModel.submitRequest(hd, uhd, seasons, hdSrv, hdProf, hdRoot, uhdSrv, uhdProf, uhdRoot)
        }
    }
    val onWatchTrailer: (String) -> Unit = remember(viewModel, onPlayTrailer, strings) {
        fun(key: String) {
            val cur = viewModel.uiState.value.item
            onPlayTrailer(cur?.title ?: strings.actionTrailer, key, cur?.localTrailerItemId)
        }
    }
    val onOpenExternalPlayer: () -> Unit = remember(viewModel, appContext) {
        fun() { viewModel.openExternalPlayer(appContext) }
    }
    val onRequestCollectionItem: (UnifiedMediaItem) -> Unit = remember(viewModel) {
        fun(part: UnifiedMediaItem) { viewModel.requestCollectionItem(part) }
    }
    val onRequestAllMissing: () -> Unit = remember(viewModel) {
        fun() { viewModel.requestAllMissingInCollection() }
    }

    DetailsContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::loadAll,
        onPlayItem = onPlayItem,
        onOpenDetails = onOpenDetails,
        onOpenRequestModal = viewModel::openRequestModal,
        onCloseRequestModal = viewModel::closeRequestModal,
        onCancelRequest = viewModel::cancelRequest,
        onSelectSeason = viewModel::selectSeason,
        onSelectMediaSource = viewModel::selectMediaSource,
        onSubmitRequest = onSubmitRequest,
        onWatchTrailer = onWatchTrailer,
        onPlayTrailer = onPlayTrailer,
        onToggleMyList = viewModel::toggleMyList,
        onToggleReminder = viewModel::toggleReminder,
        onToggleWatched = viewModel::toggleWatched,
        onOpenExternalPlayer = onOpenExternalPlayer,
        onOpenReportIssue = viewModel::openReportIssueModal,
        onCloseReportIssue = viewModel::closeReportIssueModal,
        onSubmitIssue = viewModel::submitIssue,
        onRemoveFromContinueWatching = viewModel::removeFromContinueWatching,
        onSearchActor = onSearchActor,
        onRequestCollectionItem = onRequestCollectionItem,
        onRequestAllMissingInCollection = onRequestAllMissing,
        extraActions = extraActions
    )
}

@Immutable
internal data class DetailsDialogCallbacks(
    val onPlayItem: (String, String?) -> Unit,
    val onCloseRequestModal: () -> Unit,
    val onSubmitRequest: (
        requestHd: Boolean,
        request4k: Boolean,
        seasons: List<Int>?,
        hdServerId: Int?,
        hdProfileId: Int?,
        hdRootFolder: String?,
        uhdServerId: Int?,
        uhdProfileId: Int?,
        uhdRootFolder: String?
    ) -> Unit,
    val onCloseReportIssue: () -> Unit,
    val onSubmitIssue: (SeerrIssueType, String) -> Unit,
    val extraActions: DetailsExtraActions
)

@Immutable
private data class DetailsLoadedCallbacks(
    val onBack: () -> Unit,
    val onPlayItem: (String, String?) -> Unit,
    val onOpenDetails: (UnifiedMediaItem) -> Unit,
    val onOpenRequestModal: () -> Unit,
    val onCancelRequest: (Int) -> Unit,
    val onSelectSeason: (SeasonSummary) -> Unit,
    val onSelectMediaSource: (String) -> Unit,
    val onPlayTrailer: (title: String, youtubeKey: String?, localTrailerId: String?) -> Unit,
    val onToggleMyList: () -> Unit,
    val onToggleReminder: () -> Unit,
    val onToggleWatched: () -> Unit,
    val onOpenExternalPlayer: () -> Unit,
    val onOpenReportIssue: () -> Unit,
    val onRemoveFromContinueWatching: () -> Unit,
    val onRequestCollectionItem: (UnifiedMediaItem) -> Unit,
    val onRequestAllMissingInCollection: () -> Unit,
    val extraActions: DetailsExtraActions
)

@Composable
fun DetailsContent(
    state: DetailsUiState,
    onBack: () -> Unit,
    onPlayItem: (String, String?) -> Unit,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onOpenRequestModal: () -> Unit,
    onCloseRequestModal: () -> Unit,
    onCancelRequest: (Int) -> Unit,
    onSelectSeason: (SeasonSummary) -> Unit,
    onSelectMediaSource: (String) -> Unit = {},
    onSubmitRequest: (
        requestHd: Boolean,
        request4k: Boolean,
        seasons: List<Int>?,
        hdServerId: Int?,
        hdProfileId: Int?,
        hdRootFolder: String?,
        uhdServerId: Int?,
        uhdProfileId: Int?,
        uhdRootFolder: String?
    ) -> Unit = { hd, uhd, seasons, _, _, _, _, _, _ -> },
    onWatchTrailer: (String) -> Unit,
    onPlayTrailer: (title: String, youtubeKey: String?, localTrailerId: String?) -> Unit = { _, k, _ ->
        k?.let(
            onWatchTrailer
        )
    },
    onToggleMyList: () -> Unit = {},
    onToggleReminder: () -> Unit = {},
    onToggleWatched: () -> Unit = {},
    onOpenExternalPlayer: () -> Unit = {},
    onOpenReportIssue: () -> Unit = {},
    onCloseReportIssue: () -> Unit = {},
    onSubmitIssue: (SeerrIssueType, String) -> Unit = { _, _ -> },
    onRemoveFromContinueWatching: () -> Unit = {},
    onSearchActor: (name: String, personId: Int?) -> Unit = { _, _ -> },
    onRequestCollectionItem: (UnifiedMediaItem) -> Unit = {},
    onRequestAllMissingInCollection: () -> Unit = {},
    onRetry: () -> Unit = {},
    extraActions: DetailsExtraActions = DetailsExtraActions(
        onPlayWithOptions = { id, src, _, _, _ -> onPlayItem(id, src) },
        onSearchPerson = { name, pid, _ -> onSearchActor(name, pid) }
    )
) {
    val colors = SeerflixTokens.colors
    // Lives outside the LazyColumn so scrolling the header away and back (or the seed -> full data
    // swap) never re-runs the initial focus request and yanks focus back to Play.
    // Saveable: coming back from the player recreates this screen, and with a plain remember the
    // restored scroll position (often deep in the episode list) was left with nothing focused.
    val focusMemory = rememberSaveable(saver = DetailsFocusMemory.Saver) { DetailsFocusMemory() }
    val loadedCallbacks = remember(
        onBack,
        onPlayItem,
        onOpenDetails,
        onOpenRequestModal,
        onCancelRequest,
        onSelectSeason,
        onSelectMediaSource,
        onPlayTrailer,
        onToggleMyList,
        onToggleReminder,
        onToggleWatched,
        onOpenExternalPlayer,
        onOpenReportIssue,
        onRemoveFromContinueWatching,
        onRequestCollectionItem,
        onRequestAllMissingInCollection,
        extraActions
    ) {
        DetailsLoadedCallbacks(
            onBack = onBack,
            onPlayItem = onPlayItem,
            onOpenDetails = onOpenDetails,
            onOpenRequestModal = onOpenRequestModal,
            onCancelRequest = onCancelRequest,
            onSelectSeason = onSelectSeason,
            onSelectMediaSource = onSelectMediaSource,
            onPlayTrailer = onPlayTrailer,
            onToggleMyList = onToggleMyList,
            onToggleReminder = onToggleReminder,
            onToggleWatched = onToggleWatched,
            onOpenExternalPlayer = onOpenExternalPlayer,
            onOpenReportIssue = onOpenReportIssue,
            onRemoveFromContinueWatching = onRemoveFromContinueWatching,
            onRequestCollectionItem = onRequestCollectionItem,
            onRequestAllMissingInCollection = onRequestAllMissingInCollection,
            extraActions = extraActions
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .onPreviewKeyEvent { event ->
                // Only directional keys count as the user choosing where focus goes; OK pressed
                // before Play is attached must not cancel the initial focus.
                if (event.type == KeyEventType.KeyDown && event.key in DPAD_DIRECTION_KEYS) {
                    focusMemory.userMovedFocus = true
                }
                false
            }
    ) {
        when {
            state.isLoading -> DetailsLoadingSkeleton()
            state.errorMessage != null || state.item == null -> DetailsErrorState(
                errorMessage = state.errorMessage,
                isBlockedByParentalControls = state.isBlockedByParentalControls,
                onRetry = onRetry,
                onBack = onBack,
                modifier = Modifier.align(Alignment.Center)
            )
            else -> DetailsLoadedContent(
                state = state,
                item = state.item,
                focusMemory = focusMemory,
                callbacks = loadedCallbacks
            )
        }
    }

    val dialogCallbacks = remember(
        onPlayItem,
        onCloseRequestModal,
        onSubmitRequest,
        onCloseReportIssue,
        onSubmitIssue,
        extraActions
    ) {
        DetailsDialogCallbacks(
            onPlayItem = onPlayItem,
            onCloseRequestModal = onCloseRequestModal,
            onSubmitRequest = onSubmitRequest,
            onCloseReportIssue = onCloseReportIssue,
            onSubmitIssue = onSubmitIssue,
            extraActions = extraActions
        )
    }
    DetailsDialogHost(state = state, callbacks = dialogCallbacks)
}

@Composable
private fun DetailsLoadedContent(
    state: DetailsUiState,
    item: UnifiedMediaItem,
    focusMemory: DetailsFocusMemory,
    callbacks: DetailsLoadedCallbacks
) {
    val episodes = state.episodes
    val playableSeasonEps = remember(episodes) { episodes.filter { it.isAvailableInJellyfin } }
    val listState = rememberLazyListState()
    val returnEpisodeFocusRequester = remember { FocusRequester() }

    ReturnEpisodeFocusEffect(
        focusMemory = focusMemory,
        listState = listState,
        returnEpisodeFocusRequester = returnEpisodeFocusRequester
    )

    val headerConfig = remember(state, item, playableSeasonEps.isNotEmpty()) {
        DetailsHeaderActionConfig(
            item = item,
            hasPlayableEpisode = playableSeasonEps.isNotEmpty(),
            isRefining = state.isRefining,
            isSeerrConfigured = state.isSeerrConfigured,
            has4kServer = state.has4kServer,
            canSubmitRequests = state.canSubmitRequests,
            canDeleteItems = !state.isRestrictedProfile,
            tasteRating = state.tasteRating,
            iptvLink = state.iptvLink,
            feedbackBanner = state.feedbackBanner,
            feedbackIsError = state.feedbackIsError
        )
    }
    val headerCallbacks = rememberHeaderActionCallbacks(
        item = item,
        episodes = episodes,
        selectedSourceId = state.selectedMediaSourceId,
        focusMemory = focusMemory,
        callbacks = callbacks
    )
    val sections = remember(item, state.collectionSaga, state.recommendations) {
        availableDetailsSections(item, state)
    }
    val selected = sections.firstOrNull { it == focusMemory.section } ?: sections.firstOrNull()
    val onSelectSection: (DetailsSection) -> Unit = remember(focusMemory) {
        fun(section: DetailsSection) { focusMemory.section = section }
    }
    val episodesCallbacks = remember(callbacks) {
        DetailsEpisodesCallbacks(
            onSelectSeason = callbacks.onSelectSeason,
            onPlayItem = callbacks.onPlayItem,
            onOpenRequestModal = callbacks.onOpenRequestModal,
            extraActions = callbacks.extraActions
        )
    }
    val episodesParams = DetailsEpisodesParams(
        state = state,
        item = item,
        playableSeasonEps = playableSeasonEps,
        focusMemory = focusMemory,
        returnEpisodeFocusRequester = returnEpisodeFocusRequester
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 56.dp)
    ) {
        item(key = "details_header") {
            DetailsHeaderSection(
                config = headerConfig,
                focusMemory = focusMemory,
                onBack = callbacks.onBack,
                callbacks = headerCallbacks
            )
        }
        if (state.isRefining) {
            item(key = "refining_skeleton") {
                DetailsSectionsSkeleton(isSeries = item.mediaType == MediaType.SERIES)
            }
        }
        if (!state.isRefining && sections.isNotEmpty()) {
            item(key = "section_tabs") {
                DetailsSectionTabs(
                    sections = sections,
                    selected = selected,
                    onSelect = onSelectSection
                )
            }
        }
        detailsSelectedSectionContent(
            selected = selected,
            episodesParams = episodesParams,
            episodesCallbacks = episodesCallbacks,
            callbacks = callbacks
        )
    }
}

private fun availableDetailsSections(
    item: UnifiedMediaItem,
    state: DetailsUiState
): List<DetailsSection> = buildList {
    if (item.mediaType == MediaType.SERIES && item.seasons.isNotEmpty()) add(DetailsSection.EPISODES)
    if (item.mediaVersions.size > 1) add(DetailsSection.VERSIONS)
    if (item.extras.isNotEmpty()) add(DetailsSection.EXTRAS)
    if (item.relatedVideos.isNotEmpty()) add(DetailsSection.TRAILERS)
    if (item.cast.isNotEmpty()) add(DetailsSection.CAST)
    if ((state.collectionSaga?.items?.size ?: 0) > 1) add(DetailsSection.COLLECTION)
    if (state.recommendations.isNotEmpty()) add(DetailsSection.MORE_LIKE_THIS)
}

@Composable
private fun rememberHeaderActionCallbacks(
    item: UnifiedMediaItem,
    episodes: List<EpisodeSummary>,
    selectedSourceId: String?,
    focusMemory: DetailsFocusMemory,
    callbacks: DetailsLoadedCallbacks
): DetailsHeaderActionCallbacks {
    val strings = AppStrings.current
    return remember(item, episodes, selectedSourceId, focusMemory, strings, callbacks) {
        val resolvePlayTarget: () -> Pair<String, String?>? = {
            val playableId = if (item.mediaType == MediaType.SERIES) {
                item.jellyfinId ?: episodes.firstOrNull { it.isAvailableInJellyfin }?.id
            } else {
                item.jellyfinId
            }
            val sourceId = if (item.mediaType == MediaType.SERIES) null else selectedSourceId
            val versionItemId = sourceId?.let { id ->
                item.mediaVersions.firstOrNull { it.id == id }?.itemId
            }
            (versionItemId ?: playableId)?.let { id -> id to sourceId }
        }
        DetailsHeaderActionCallbacks(
            onPlay = {
                focusMemory.lastPlayedEpisodeId = null
                resolvePlayTarget()?.let { (id, src) -> callbacks.onPlayItem(id, src) }
            },
            onShuffleSeries = {
                focusMemory.lastPlayedEpisodeId = null
                callbacks.extraActions.onShuffleSeries()
            },
            onPlayFromBeginning = {
                focusMemory.lastPlayedEpisodeId = null
                resolvePlayTarget()?.let { (id, src) ->
                    callbacks.extraActions.onPlayWithOptions(id, src, true, null, null)
                }
            },
            onRequestClick = callbacks.onOpenRequestModal,
            onWatchTrailer = {
                callbacks.onPlayTrailer(
                    "${item.title} • ${strings.actionTrailer}",
                    item.youtubeTrailerKey,
                    item.localTrailerItemId
                )
            },
            onToggleMyList = callbacks.onToggleMyList,
            onToggleReminder = callbacks.onToggleReminder,
            onToggleWatched = callbacks.onToggleWatched,
            onOpenExternalPlayer = callbacks.onOpenExternalPlayer,
            onOpenReportIssue = callbacks.onOpenReportIssue,
            onRemoveFromContinueWatching = callbacks.onRemoveFromContinueWatching,
            onCancelRequest = callbacks.onCancelRequest,
            onOpenPlaylistDialog = callbacks.extraActions.onOpenPlaylistDialog,
            onOpenMediaInfo = callbacks.extraActions.onOpenMediaInfo,
            onOpenTrackPicker = {
                // The picker lists the first version's streams; for another version
                // its indexes would point into a different file, so play that
                // version without the picker instead.
                if (selectedSourceId == null || selectedSourceId == item.mediaVersions.firstOrNull()?.id) {
                    callbacks.extraActions.onOpenTrackPicker()
                } else {
                    resolvePlayTarget()?.let { (id, src) -> callbacks.onPlayItem(id, src) }
                }
            },
            onOpenDeleteConfirm = callbacks.extraActions.onOpenDeleteConfirm,
            onOpenRateMenu = callbacks.extraActions.onOpenRateMenu,
            onPlayIptv = callbacks.extraActions.onPlayIptv
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.detailsSelectedSectionContent(
    selected: DetailsSection?,
    episodesParams: DetailsEpisodesParams,
    episodesCallbacks: DetailsEpisodesCallbacks,
    callbacks: DetailsLoadedCallbacks
) {
    val state = episodesParams.state
    val item = episodesParams.item
    when (selected) {
        null -> Unit
        DetailsSection.VERSIONS -> item(key = "media_versions") {
            MediaVersionsSection(
                versions = item.mediaVersions,
                selectedId = state.selectedMediaSourceId ?: item.mediaVersions.firstOrNull()?.id,
                onSelectMediaSource = callbacks.onSelectMediaSource
            )
        }
        DetailsSection.EPISODES -> detailsEpisodesSection(
            params = episodesParams,
            callbacks = episodesCallbacks
        )
        DetailsSection.EXTRAS -> item(key = "extras_and_specials") {
            ExtrasSection(
                extras = item.extras,
                fallbackBackdropUrl = item.backdropUrl ?: item.posterUrl,
                onPlayItem = callbacks.onPlayItem
            )
        }
        DetailsSection.TRAILERS -> item(key = "trailers_and_more") {
            RelatedVideosSection(
                videos = item.relatedVideos,
                fallbackBackdropUrl = item.backdropUrl ?: item.posterUrl,
                onPlayTrailer = callbacks.onPlayTrailer
            )
        }
        DetailsSection.CAST -> item(key = "cast_section") {
            CastSection(
                cast = item.cast,
                onSearchPerson = callbacks.extraActions.onSearchPerson
            )
        }
        DetailsSection.COLLECTION -> state.collectionSaga?.let { saga ->
            item(key = "collection_saga") {
                DetailsCollectionSection(
                    saga = saga,
                    canRequest = state.isSeerrConfigured && state.canSubmitRequests,
                    onOpenDetails = callbacks.onOpenDetails,
                    onRequestCollectionItem = callbacks.onRequestCollectionItem,
                    onRequestAllMissing = callbacks.onRequestAllMissingInCollection
                )
            }
        }
        DetailsSection.MORE_LIKE_THIS -> item(key = "more_like_this") {
            DetailsMoreLikeThisSection(
                recommendations = state.recommendations,
                onOpenDetails = callbacks.onOpenDetails
            )
        }
    }
}

@Composable
private fun ReturnEpisodeFocusEffect(
    focusMemory: DetailsFocusMemory,
    listState: LazyListState,
    returnEpisodeFocusRequester: FocusRequester
) {
    // Back from the player: land on the episode that was playing. If it can't take
    // focus (list changed, episodes still loading), go to the top so the header's
    // initial-focus effect puts the remote on Play instead of on nothing.
    LaunchedEffect(Unit) {
        if (!focusMemory.initialFocusDone || focusMemory.lastPlayedEpisodeId == null) return@LaunchedEffect
        repeat(RETURN_EPISODE_FOCUS_ATTEMPTS) {
            delay(EXTENDED_FOCUS_SETTLE_MS)
            if (runCatching { returnEpisodeFocusRequester.requestFocus() }.getOrDefault(false)) {
                // Kept: coming back again (from a cast member, a related title) lands
                // here too. Playing from the header clears it.
                return@LaunchedEffect
            }
        }
        focusMemory.lastPlayedEpisodeId = null
        focusMemory.initialFocusDone = false
        runCatching { listState.scrollToItem(0) }
        focusMemory.refocusHeaderRequests++
    }
}

@Composable
private fun DetailsErrorState(
    errorMessage: String?,
    isBlockedByParentalControls: Boolean,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val errorBackFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { errorBackFocusRequester.requestFocus() }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(errorMessage ?: strings.detailsTitleNotFound, color = colors.accent, fontSize = 16.sp)
        Spacer(Modifier.height(16.dp))
        // A transient network error used to dead-end here with only "Go Back".
        // (Parental-control blocks get only "Go Back"; retrying can't help.)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!isBlockedByParentalControls) {
                HeroPillButton(
                    text = strings.commonRetry,
                    icon = Icons.Filled.Refresh,
                    isPrimary = true,
                    onClick = onRetry,
                    modifier = Modifier.focusRequester(errorBackFocusRequester)
                )
            }
            HeroPillButton(
                text = strings.commonGoBack,
                icon = if (isBlockedByParentalControls) {
                    Icons.Filled.Lock
                } else {
                    Icons.AutoMirrored.Filled.ArrowBack
                },
                isPrimary = isBlockedByParentalControls,
                onClick = onBack,
                modifier = if (isBlockedByParentalControls) {
                    Modifier.focusRequester(errorBackFocusRequester)
                } else {
                    Modifier
                }
            )
        }
    }
}
