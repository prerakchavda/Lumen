package com.seerflix.tv.feature.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.seerflix.tv.core.data.UpcomingDateFormatter
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.player.QueueEntry
import com.seerflix.tv.ui.components.EXTENDED_FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@androidx.compose.runtime.Immutable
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
    val onRate: (com.seerflix.tv.core.data.TasteRating?) -> Unit = {},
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
    val context = LocalContext.current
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
        onSubmitRequest = { hd, uhd, seasons, hdSrv, hdProf, hdRoot, uhdSrv, uhdProf, uhdRoot ->
            viewModel.submitRequest(hd, uhd, seasons, hdSrv, hdProf, hdRoot, uhdSrv, uhdProf, uhdRoot)
        },
        onWatchTrailer = { key ->
            val cur = viewModel.uiState.value.item
            onPlayTrailer(cur?.title ?: strings.actionTrailer, key, cur?.localTrailerItemId)
        },
        onPlayTrailer = onPlayTrailer,
        onToggleMyList = viewModel::toggleMyList,
        onToggleReminder = viewModel::toggleReminder,
        onToggleWatched = viewModel::toggleWatched,
        onOpenExternalPlayer = { viewModel.openExternalPlayer(context) },
        onOpenReportIssue = viewModel::openReportIssueModal,
        onCloseReportIssue = viewModel::closeReportIssueModal,
        onSubmitIssue = viewModel::submitIssue,
        onRemoveFromContinueWatching = viewModel::removeFromContinueWatching,
        onSearchActor = onSearchActor,
        onRequestCollectionItem = { part -> viewModel.requestCollectionItem(part) },
        onRequestAllMissingInCollection = { viewModel.requestAllMissingInCollection() },
        extraActions = extraActions
    )
}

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
    val strings = AppStrings.current
    // Lives outside the LazyColumn so scrolling the header away and back (or the seed -> full data
    // swap) never re-runs the initial focus request and yanks focus back to Play.
    // Saveable: coming back from the player recreates this screen, and with a plain remember the
    // restored scroll position (often deep in the episode list) was left with nothing focused.
    val focusMemory = rememberSaveable(saver = DetailsFocusMemory.Saver) { DetailsFocusMemory() }
    // Re-entering the screen without an episode to return to: let the header focus Play again.
    // (Runs once per entry into composition, before the header's focus effect is launched.)

    @Suppress("UNUSED_VARIABLE")
    val focusMemoryPrepared = remember(focusMemory) {
        if (focusMemory.lastPlayedEpisodeId == null) focusMemory.initialFocusDone = false
        true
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
            state.isLoading -> {
                // No seed (deep link, Requests, restricted profile with an unrated card): a static
                // header skeleton instead of a spinner, so the page doesn't "pop" when data lands.
                DetailsLoadingSkeleton()
            }
            state.errorMessage != null || state.item == null -> {
                val errorBackFocusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    delay(FOCUS_SETTLE_MS)
                    runCatching { errorBackFocusRequester.requestFocus() }
                }
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(state.errorMessage ?: strings.detailsTitleNotFound, color = colors.accent, fontSize = 16.sp)
                    Spacer(Modifier.height(16.dp))
                    // A transient network error used to dead-end here with only "Go Back".
                    // (Parental-control blocks get only "Go Back"; retrying can't help.)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!state.isBlockedByParentalControls) {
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
                            icon = if (state.isBlockedByParentalControls) {
                                Icons.Filled.Lock
                            } else {
                                Icons.AutoMirrored.Filled.ArrowBack
                            },
                            isPrimary = state.isBlockedByParentalControls,
                            onClick = onBack,
                            modifier = if (state.isBlockedByParentalControls) {
                                Modifier.focusRequester(errorBackFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
            }
            else -> {
                val item = state.item!!
                val episodes = state.episodes
                val selectedSourceId = state.selectedMediaSourceId
                val hasPlayableEpisode = remember(episodes) { episodes.any { it.isAvailableInJellyfin } }
                val listState = rememberLazyListState()
                val returnEpisodeFocusRequester = remember { FocusRequester() }
                // Back from the player: land on the episode that was playing. If it can't take
                // focus (list changed, episodes still loading), go to the top so the header's
                // initial-focus effect puts the remote on Play instead of on nothing.
                LaunchedEffect(Unit) {
                    if (!focusMemory.initialFocusDone || focusMemory.lastPlayedEpisodeId == null) return@LaunchedEffect
                    repeat(10) {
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
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 56.dp)
                ) {
                    // Header Backdrop + Metadata + Actions + Live Download Progress
                    item(key = "details_header") {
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
                        DetailsHeaderSection(
                            item = item,
                            hasPlayableEpisode = hasPlayableEpisode,
                            isRefining = state.isRefining,
                            focusMemory = focusMemory,
                            isSeerrConfigured = state.isSeerrConfigured,
                            has4kServer = state.has4kServer,
                            canSubmitRequests = state.canSubmitRequests,
                            canDeleteItems = !state.isRestrictedProfile,
                            feedbackBanner = state.feedbackBanner,
                            feedbackIsError = state.feedbackIsError,
                            onBack = onBack,
                            onPlay = {
                                focusMemory.lastPlayedEpisodeId = null
                                resolvePlayTarget()?.let { (id, src) -> onPlayItem(id, src) }
                            },
                            onShuffleSeries = {
                                focusMemory.lastPlayedEpisodeId = null
                                extraActions.onShuffleSeries()
                            },
                            onPlayFromBeginning = {
                                focusMemory.lastPlayedEpisodeId = null
                                resolvePlayTarget()?.let { (id, src) ->
                                    extraActions.onPlayWithOptions(id, src, true, null, null)
                                }
                            },
                            onRequestClick = onOpenRequestModal,
                            onWatchTrailer = {
                                onPlayTrailer(
                                    "${item.title} • ${strings.actionTrailer}",
                                    item.youtubeTrailerKey,
                                    item.localTrailerItemId
                                )
                            },
                            onToggleMyList = onToggleMyList,
                            onToggleReminder = onToggleReminder,
                            onToggleWatched = onToggleWatched,
                            onOpenExternalPlayer = onOpenExternalPlayer,
                            onOpenReportIssue = onOpenReportIssue,
                            onRemoveFromContinueWatching = onRemoveFromContinueWatching,
                            onCancelRequest = onCancelRequest,
                            onOpenPlaylistDialog = extraActions.onOpenPlaylistDialog,
                            onOpenMediaInfo = extraActions.onOpenMediaInfo,
                            onOpenTrackPicker = {
                                // The picker lists the first version's streams; for another version
                                // its indexes would point into a different file, so play that
                                // version without the picker instead.
                                if (selectedSourceId == null ||
                                    selectedSourceId == item.mediaVersions.firstOrNull()?.id
                                ) {
                                    extraActions.onOpenTrackPicker()
                                } else {
                                    resolvePlayTarget()?.let { (id, src) -> onPlayItem(id, src) }
                                }
                            },
                            onOpenDeleteConfirm = extraActions.onOpenDeleteConfirm,
                            tasteRating = state.tasteRating,
                            onOpenRateMenu = extraActions.onOpenRateMenu,
                            iptvLink = state.iptvLink,
                            onPlayIptv = extraActions.onPlayIptv
                        )
                    }

                    // Seed only: seasons / cast / versions / recommendations aren't known yet.
                    if (state.isRefining) {
                        item(key = "refining_skeleton") {
                            DetailsSectionsSkeleton(isSeries = item.mediaType == MediaType.SERIES)
                        }
                    }

                    // Below the header, sections sit behind tabs instead of one long stacked page.
                    val sections = buildList {
                        if (item.mediaType == MediaType.SERIES && item.seasons.isNotEmpty()) {
                            add(
                                DetailsSection.EPISODES
                            )
                        }
                        if (item.mediaVersions.size > 1) add(DetailsSection.VERSIONS)
                        if (item.extras.isNotEmpty()) add(DetailsSection.EXTRAS)
                        if (item.relatedVideos.isNotEmpty()) add(DetailsSection.TRAILERS)
                        if (item.cast.isNotEmpty()) add(DetailsSection.CAST)
                        if ((state.collectionSaga?.items?.size ?: 0) > 1) add(DetailsSection.COLLECTION)
                        if (state.recommendations.isNotEmpty()) add(DetailsSection.MORE_LIKE_THIS)
                    }
                    val selected = sections.firstOrNull { it == focusMemory.section } ?: sections.firstOrNull()
                    if (!state.isRefining && sections.isNotEmpty()) {
                        item(key = "section_tabs") {
                            DetailsSectionTabs(
                                sections = sections,
                                selected = selected,
                                onSelect = { focusMemory.section = it }
                            )
                        }
                    }

                    when (selected) {
                        null -> Unit
                        DetailsSection.VERSIONS -> item(key = "media_versions") {
                            MediaVersionsSection(
                                versions = item.mediaVersions,
                                selectedId = selectedSourceId ?: item.mediaVersions.firstOrNull()?.id,
                                onSelectMediaSource = onSelectMediaSource
                            )
                        }
                        DetailsSection.EPISODES -> {
                            item(key = "seasons_bar") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Index-qualified key: Jellyfin-only seasons without an IndexNumber
                                    // all map to seasonNumber 1, and a duplicate key crashes the row.
                                    itemsIndexed(
                                        item.seasons,
                                        key = { idx, s -> "season_${idx}_${s.seasonNumber}" }
                                    ) { _, season ->
                                        SeasonTabChip(
                                            label = season.name,
                                            isSelected = state.selectedSeasonKey?.let {
                                                it == seasonSelectionKey(season)
                                            }
                                                ?: (season.seasonNumber == state.selectedSeasonNumber),
                                            isAvailable = season.isPlayable,
                                            onClick = { onSelectSeason(season) }
                                        )
                                    }
                                }
                            }

                            val playableSeasonEps = episodes.filter { it.isAvailableInJellyfin }
                            if (!state.episodesLoading && playableSeasonEps.isNotEmpty()) {
                                item(key = "season_actions") {
                                    val allWatched = playableSeasonEps.all { it.isWatched }
                                    val queueStrings = AppStrings.current
                                    val seasonQueue = remember(playableSeasonEps, queueStrings) {
                                        playableSeasonEps.map { ep ->
                                            QueueEntry(
                                                itemId = ep.id,
                                                title = queueStrings.episodeCodeTitle.format(
                                                    ep.seasonNumber,
                                                    ep.episodeNumber,
                                                    ep.name
                                                )
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.padding(horizontal = 48.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        HeroPillButton(
                                            text = strings.actionPlayAll,
                                            icon = Icons.Filled.PlayArrow,
                                            isPrimary = false,
                                            onClick = {
                                                focusMemory.lastPlayedEpisodeId = null
                                                extraActions.onPlayQueue(seasonQueue, false)
                                            }
                                        )
                                        HeroPillButton(
                                            text = strings.actionShuffle,
                                            icon = Icons.Filled.Shuffle,
                                            isPrimary = false,
                                            onClick = {
                                                focusMemory.lastPlayedEpisodeId = null
                                                extraActions.onPlayQueue(seasonQueue, true)
                                            }
                                        )
                                        HeroPillButton(
                                            text = if (allWatched) {
                                                strings.actionMarkSeasonUnwatched
                                            } else {
                                                strings.actionMarkSeasonWatched
                                            },
                                            icon = if (allWatched) {
                                                Icons.Filled.VisibilityOff
                                            } else {
                                                Icons.Filled.Visibility
                                            },
                                            isPrimary = false,
                                            onClick = extraActions.onToggleSeasonWatched
                                        )
                                    }
                                }
                            }

                            if (state.episodesLoading) {
                                // Static placeholders (no endlessly spinning indicator on a weak SoC).
                                items(EPISODE_SKELETON_KEYS, key = { it }) {
                                    EpisodeRowSkeleton(modifier = Modifier.padding(horizontal = 48.dp, vertical = 6.dp))
                                }
                            } else {
                                val activeSeason = state.selectedSeasonIn(item.seasons)
                                val activeSeasonStatus = when {
                                    activeSeason == null -> item.overallAvailability
                                    activeSeason.hdStatus != AvailabilityTier.UNKNOWN -> activeSeason.hdStatus
                                    activeSeason.uhdStatus != AvailabilityTier.UNKNOWN -> activeSeason.uhdStatus
                                    else -> item.overallAvailability
                                }
                                items(state.episodes, key = { it.id }) { ep ->
                                    EpisodeRowCard(
                                        episode = ep,
                                        seasonStatus = activeSeasonStatus,
                                        canRequest = state.isSeerrConfigured && state.canSubmitRequests,
                                        onClick = {
                                            if (ep.isAvailableInJellyfin) {
                                                focusMemory.lastPlayedEpisodeId = ep.id
                                                onPlayItem(ep.id, null)
                                            } else if (ep.isUnreleased() &&
                                                activeSeasonStatus.isRequestedOrDownloading
                                            ) {
                                                val dateLabel =
                                                    UpcomingDateFormatter.formatReleaseDateLabel(
                                                        ep.airDate,
                                                        strings,
                                                        isEpisode = true
                                                    )
                                                val msg = if (dateLabel != null) {
                                                    strings.detailsAlreadyRequestedAirs.format(dateLabel)
                                                } else {
                                                    strings.detailsAlreadyRequestedSoon
                                                }
                                                extraActions.onShowInfoBanner(msg)
                                            } else {
                                                onOpenRequestModal()
                                            }
                                        },
                                        onLongClick = if (ep.isAvailableInJellyfin) {
                                            { extraActions.onOpenEpisodeMenu(ep) }
                                        } else {
                                            null
                                        },
                                        modifier = Modifier
                                            .then(
                                                if (ep.id == focusMemory.lastPlayedEpisodeId) {
                                                    Modifier.focusRequester(returnEpisodeFocusRequester)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .padding(horizontal = 48.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        DetailsSection.EXTRAS -> item(key = "extras_and_specials") {
                            ExtrasSection(
                                extras = item.extras,
                                fallbackBackdropUrl = item.backdropUrl ?: item.posterUrl,
                                onPlayItem = onPlayItem
                            )
                        }
                        DetailsSection.TRAILERS -> item(key = "trailers_and_more") {
                            RelatedVideosSection(
                                videos = item.relatedVideos,
                                fallbackBackdropUrl = item.backdropUrl ?: item.posterUrl,
                                onPlayTrailer = onPlayTrailer
                            )
                        }
                        DetailsSection.CAST -> item(key = "cast_section") {
                            CastSection(
                                cast = item.cast,
                                onSearchPerson = extraActions.onSearchPerson
                            )
                        }
                        DetailsSection.COLLECTION -> state.collectionSaga?.let { saga ->
                            item(key = "collection_saga") {
                                val missingCount = remember(saga.items) {
                                    saga.items.count { !it.isPlayable && it.canRequestHd }
                                }
                                val sagaFirstFocusRequester = remember { FocusRequester() }
                                Column(modifier = Modifier.padding(top = 4.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 48.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Weighted so a long saga name ellipsizes instead of pushing the
                                        // completion badge and "Request Missing" button off-screen.
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.weight(1f, fill = false)
                                        ) {
                                            Text(
                                                text = strings.detailsPartOf.format(saga.name),
                                                color = colors.white,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(colors.secondaryButtonBg)
                                                    .border(1.dp, colors.badgeBorder, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = UpcomingDateFormatter.collectionCompletionLabel(
                                                        saga.ownedCount,
                                                        saga.totalCount,
                                                        AppStrings.current
                                                    ),
                                                    color = colors.matchGreen,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        if (missingCount > 0 && state.isSeerrConfigured && state.canSubmitRequests) {
                                            HeroPillButton(
                                                text = strings.detailsRequestMissing.format(missingCount),
                                                icon = Icons.Filled.Add,
                                                isPrimary = false,
                                                onClick = {
                                                    onRequestAllMissingInCollection()
                                                    // The button disappears once nothing is missing;
                                                    // move focus into the saga row rather than losing it.
                                                    runCatching { sagaFirstFocusRequester.requestFocus() }
                                                }
                                            )
                                        }
                                    }

                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 48.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        items(saga.items, key = { "saga_${it.id}" }) { part ->
                                            NetflixPosterCard(
                                                item = part,
                                                onFocus = {},
                                                onClick = { onOpenDetails(part) },
                                                onOptionsMenu = if (!part.isPlayable && part.canRequestHd &&
                                                    state.isSeerrConfigured &&
                                                    state.canSubmitRequests
                                                ) {
                                                    { onRequestCollectionItem(part) }
                                                } else {
                                                    null
                                                },
                                                modifier = if (part.id == saga.items.firstOrNull()?.id) {
                                                    Modifier.focusRequester(sagaFirstFocusRequester)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        DetailsSection.MORE_LIKE_THIS -> item(key = "more_like_this") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(state.recommendations, key = { it.id }) { rec ->
                                    NetflixPosterCard(
                                        item = rec,
                                        onFocus = {},
                                        onClick = { onOpenDetails(rec) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showRequestModal && state.item != null) {
        RequestQualityModal(
            item = state.item!!,
            has4kServer = state.has4kServer,
            arrServers = state.arrServers,
            arrServersLoading = state.arrServersLoading,
            isSubmitting = state.isSubmittingRequest,
            onDismiss = onCloseRequestModal,
            onSubmit = onSubmitRequest
        )
    }

    if (state.showReportIssueModal && state.item != null) {
        ReportIssueModal(
            title = state.item!!.title,
            isSubmitting = state.isReportingIssue,
            onDismiss = onCloseReportIssue,
            onSubmit = onSubmitIssue
        )
    }

    if (state.showRateMenu && state.item != null) {
        DetailsRateMenu(
            title = state.item.seriesName ?: state.item.title,
            current = state.tasteRating,
            onRate = extraActions.onRate,
            onNotInterested = extraActions.onNotInterested,
            onDismiss = extraActions.onDismissRateMenu
        )
    }
    if (state.showPlaylistDialog && state.item != null) {
        AddToPlaylistDialog(
            itemTitle = state.item!!.title,
            playlists = state.playlists,
            onSelectPlaylist = extraActions.onAddToPlaylist,
            onCreatePlaylist = extraActions.onCreatePlaylist,
            onDismiss = extraActions.onDismissPlaylistDialog
        )
    }

    if (state.showMediaInfoDialog && state.item != null) {
        MediaInfoDialog(
            item = state.item!!,
            onDismiss = extraActions.onDismissMediaInfo
        )
    }

    if (state.showTrackPickerDialog && state.item != null) {
        val currentItem = state.item!!
        TrackPickerDialog(
            title = currentItem.title,
            audioTracks = currentItem.availableAudioTracks,
            subtitleTracks = currentItem.availableSubtitleTracks,
            onPlayWithSelection = { audioIdx, subIdx ->
                extraActions.onDismissTrackPicker()
                val sourceId = if (currentItem.mediaType == MediaType.SERIES) null else state.selectedMediaSourceId
                val versionItemId = sourceId?.let { id ->
                    currentItem.mediaVersions.firstOrNull { it.id == id }?.itemId
                }
                // The listed streams are the first version's: their indexes only apply to it.
                val tracksMatchVersion = sourceId == null || sourceId == currentItem.mediaVersions.firstOrNull()?.id
                (versionItemId ?: currentItem.jellyfinId)?.let { id ->
                    extraActions.onPlayWithOptions(
                        id,
                        sourceId,
                        false,
                        audioIdx.takeIf { tracksMatchVersion },
                        subIdx.takeIf { tracksMatchVersion }
                    )
                }
            },
            onDismiss = extraActions.onDismissTrackPicker
        )
    }

    if (state.showDeleteConfirmDialog && state.item != null && state.item!!.canDelete) {
        DeleteConfirmDialog(
            title = state.item!!.title,
            onConfirmDelete = extraActions.onConfirmDelete,
            onDismiss = extraActions.onDismissDeleteConfirm
        )
    }

    state.episodeMenuTarget?.let { ep ->
        EpisodeActionDialog(
            episode = ep,
            onPlay = {
                extraActions.onDismissEpisodeMenu()
                onPlayItem(ep.id, null)
            },
            onPlayFromBeginning = {
                extraActions.onDismissEpisodeMenu()
                extraActions.onPlayWithOptions(ep.id, null, true, null, null)
            },
            onToggleWatched = { extraActions.onToggleEpisodeWatched(ep) },
            onDismiss = extraActions.onDismissEpisodeMenu
        )
    }
}

/** Holds which header action button currently has focus; deliberately not snapshot state. */
internal class ActionFocusTracker {
    var focusedKey: String? = null
}

/** Initial-focus bookkeeping for one Details screen. */
internal class DetailsFocusMemory {
    /** State so the Back button becomes focusable once the primary action has focus. */
    var initialFocusDone: Boolean by mutableStateOf(false)

    /** The user pressed a D-pad direction since the screen opened (not snapshot state). */
    var userMovedFocus: Boolean = false

    /** Selected section tab; state so switching tabs recomposes the list. */
    var section: DetailsSection? by mutableStateOf(null)

    /** The episode last started from the list, so Back from the player lands on it. */
    var lastPlayedEpisodeId: String? = null

    /** Bumped to make the header put focus on its primary action again. */
    var refocusHeaderRequests: Int by mutableStateOf(0)

    companion object {
        val Saver: androidx.compose.runtime.saveable.Saver<DetailsFocusMemory, Any> =
            androidx.compose.runtime.saveable.listSaver(
                save = { listOf(it.initialFocusDone, it.section?.name.orEmpty(), it.lastPlayedEpisodeId.orEmpty()) },
                restore = { saved ->
                    DetailsFocusMemory().apply {
                        initialFocusDone = saved[0] as Boolean
                        section = (saved[1] as String).takeIf { it.isNotEmpty() }
                            ?.let { name -> DetailsSection.entries.firstOrNull { it.name == name } }
                        lastPlayedEpisodeId = (saved[2] as String).takeIf { it.isNotEmpty() }
                    }
                }
            )
    }
}

private val DPAD_DIRECTION_KEYS = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)

internal enum class DetailsSection {
    EPISODES, VERSIONS, EXTRAS, TRAILERS, CAST, COLLECTION, MORE_LIKE_THIS
}

internal fun DetailsSection.label(s: UiStrings): String = when (this) {
    DetailsSection.EPISODES -> s.detailsTabEpisodes
    DetailsSection.VERSIONS -> s.labelVersions
    DetailsSection.EXTRAS -> s.labelExtras
    DetailsSection.TRAILERS -> s.detailsTrailersMore
    DetailsSection.CAST -> s.detailsCast
    DetailsSection.COLLECTION -> s.detailsTabCollection
    DetailsSection.MORE_LIKE_THIS -> s.detailsMoreLikeThis
}

/**
 * Tabs for the sections under the header. A tab is chosen as soon as it is focused, so moving
 * along the tabs previews each section and Down goes straight into it.
 */
@Composable
private fun DetailsSectionTabs(
    sections: List<DetailsSection>,
    selected: DetailsSection?,
    onSelect: (DetailsSection) -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    if (sections.size == 1) {
        // A single section needs no tabs: just its heading.
        Text(
            text = sections.first().label(strings),
            color = colors.white,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 48.dp, end = 48.dp, top = 14.dp)
        )
        return
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(start = 40.dp, end = 40.dp, top = 8.dp)
    ) {
        items(sections, key = { it.name }) { section ->
            var focused by remember { mutableStateOf(false) }
            val isSelected = section == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (focused) colors.white else Color.Transparent)
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) onSelect(section)
                    }
                    .clickable { onSelect(section) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = section.label(strings),
                    color = when {
                        focused -> colors.deepBlack
                        isSelected -> colors.white
                        else -> colors.textSecondary
                    },
                    fontSize = 16.sp,
                    fontWeight = if (isSelected || focused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (isSelected && !focused) colors.accent else Color.Transparent)
                )
            }
        }
    }
}
