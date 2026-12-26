package com.seerflix.tv.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

private const val LOAD_MORE_THRESHOLD = 18
private const val SURPRISE_MESSAGE_DURATION_MS = 3_000L

private data class LibraryFocusHandles(
    val gridState: LazyGridState,
    val filterButtonFocus: FocusRequester,
    val focusTargets: LibraryGridFocusTargets
)

@Composable
fun LibraryScreen(
    onBack: () -> Unit,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = AppStrings.current
    val gridState = rememberLazyGridState()
    val filterButtonFocus = remember { FocusRequester() }
    val selectedLetterFocus = remember { FocusRequester() }
    var showFilterPanel by remember { mutableStateOf(false) }
    var restoreFilterButtonFocus by remember { mutableStateOf(false) }
    var lastFocusedId by rememberSaveable { mutableStateOf<String?>(null) }
    val focusedItem = remember { mutableStateOf<UnifiedMediaItem?>(null) }
    val returnTargetId = remember { Snapshot.withoutReadObservation { lastFocusedId } }
    val focusTargets = rememberLibraryGridFocusTargets(returnTargetId)
    val focusHandles = remember(gridState, filterButtonFocus, focusTargets) {
        LibraryFocusHandles(gridState, filterButtonFocus, focusTargets)
    }

    BackHandler { if (!viewModel.navigateUpFolder()) onBack() }
    LaunchedEffect(state.items) {
        val current = focusedItem.value
        if (current == null || state.items.none { it.id == current.id }) {
            focusedItem.value = lastFocusedId?.let { id -> state.items.firstOrNull { it.id == id } }
                ?: state.items.firstOrNull()
        }
    }
    LibraryGridFocusEffects(
        state = state,
        handles = focusHandles,
        showFilterPanel = showFilterPanel,
        restoreFilterButtonFocus = restoreFilterButtonFocus,
        onFilterButtonFocusRestored = { restoreFilterButtonFocus = false }
    )
    state.surpriseMessage?.let {
        LaunchedEffect(it) {
            delay(SURPRISE_MESSAGE_DURATION_MS)
            viewModel.clearSurpriseMessage()
        }
    }

    val (sortLabels, filterLabels) = rememberLibraryOptionLabels(strings.languageCode, strings)
    val summary = remember(state, sortLabels, filterLabels) { buildLibrarySummary(state, sortLabels, filterLabels) }
    val topBarCallbacks = remember(viewModel, onBack, onOpenDetails) {
        LibraryTopBarCallbacks(
            onBack = { if (!viewModel.navigateUpFolder()) onBack() },
            onToggleFolderMode = viewModel::toggleFolderMode,
            onSurpriseMe = { viewModel.surpriseMe(onOpenDetails) },
            onOpenFilterPanel = { showFilterPanel = true }
        )
    }
    val gridCallbacks = remember(viewModel, onOpenDetails, state.items.size) {
        LibraryGridCallbacks(
            onItemFocused = { item, index ->
                lastFocusedId = item.id
                focusedItem.value = item
                if (index >= state.items.size - LOAD_MORE_THRESHOLD) viewModel.loadMore()
            },
            onItemClicked = { item ->
                if (item.isFolder && !item.jellyfinId.isNullOrBlank()) {
                    viewModel.enterFolder(item.jellyfinId, item.title)
                } else {
                    onOpenDetails(item)
                }
            },
            onRetry = viewModel::retry
        )
    }

    LibraryScreenScaffold(
        state = state,
        summary = summary,
        focusedItem = { focusedItem.value },
        handles = focusHandles,
        callbacks = LibraryScaffoldCallbacks(
            topBar = topBarCallbacks,
            grid = gridCallbacks,
            selectedLetterFocus = selectedLetterFocus,
            onSelectLetter = viewModel::setLetter
        )
    )

    if (showFilterPanel) {
        val panelCallbacks = remember(viewModel) {
            SortFilterPanelCallbacks(
                onToggleSortOrder = viewModel::toggleSortOrder,
                onSelectSort = viewModel::setSort,
                onSelectFilter = viewModel::setFilter,
                onSelectDecade = viewModel::setDecade,
                onSelectGenre = viewModel::setGenre,
                onDismiss = {
                    showFilterPanel = false
                    restoreFilterButtonFocus = true
                }
            )
        }
        LibrarySortFilterPanel(state, sortLabels, filterLabels, panelCallbacks)
    }
}

private data class LibraryScaffoldCallbacks(
    val topBar: LibraryTopBarCallbacks,
    val grid: LibraryGridCallbacks,
    val selectedLetterFocus: FocusRequester,
    val onSelectLetter: (String?) -> Unit
)

@Composable
private fun LibraryScreenScaffold(
    state: LibraryUiState,
    summary: String,
    focusedItem: () -> UnifiedMediaItem?,
    handles: LibraryFocusHandles,
    callbacks: LibraryScaffoldCallbacks
) {
    val colors = SeerflixTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(top = 24.dp)
    ) {
        LibraryTopBar(state, summary, handles.filterButtonFocus, callbacks.topBar)
        if (state.items.isNotEmpty()) {
            LibraryFocusedInfoStrip(
                focusedItem = focusedItem,
                fallbackItem = state.items.first(),
                modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 10.dp)
            )
        }
        Row(modifier = Modifier.fillMaxSize()) {
            LibraryGridBody(
                state = state,
                gridState = handles.gridState,
                focusTargets = handles.focusTargets,
                callbacks = callbacks.grid,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            LibraryLetterStrip(state.letter, callbacks.selectedLetterFocus, callbacks.onSelectLetter)
        }
    }
}

@Composable
private fun rememberLibraryOptionLabels(
    languageCode: String,
    strings: UiStrings
): Pair<List<Pair<LibrarySort, String>>, List<Pair<LibraryFilter, String>>> {
    val sortLabels = remember(languageCode) {
        listOf(
            LibrarySort.NAME to strings.sortName,
            LibrarySort.DATE_ADDED to strings.sortDateAdded,
            LibrarySort.RELEASED to strings.sortReleased,
            LibrarySort.RATING to strings.sortRating,
            LibrarySort.RANDOM to strings.sortRandom
        )
    }
    val filterLabels = remember(languageCode) {
        listOf(
            LibraryFilter.ALL to strings.libraryFilterAll,
            LibraryFilter.UNWATCHED to strings.libraryFilterUnwatched,
            LibraryFilter.WATCHED to strings.libraryFilterWatched,
            LibraryFilter.FAVORITES to strings.libraryFilterFavorites
        )
    }
    return sortLabels to filterLabels
}

private fun buildLibrarySummary(
    state: LibraryUiState,
    sortLabels: List<Pair<LibrarySort, String>>,
    filterLabels: List<Pair<LibraryFilter, String>>
): String {
    val sortText = sortLabels.firstOrNull { it.first == state.sort }?.second?.let { label ->
        if (state.sort == LibrarySort.RANDOM) label else "$label ${if (state.sortAscending) "↑" else "↓"}"
    }
    val filterText = filterLabels.firstOrNull { it.first == state.filter && it.first != LibraryFilter.ALL }?.second
    return listOfNotNull(
        sortText,
        filterText,
        state.decade.takeIf { it != LibraryDecade.ALL }?.label,
        state.genre,
        state.letter
    ).joinToString(" · ")
}

@Composable
private fun LibraryGridFocusEffects(
    state: LibraryUiState,
    handles: LibraryFocusHandles,
    showFilterPanel: Boolean,
    restoreFilterButtonFocus: Boolean,
    onFilterButtonFocusRestored: () -> Unit
) {
    var focusedFirstPage by rememberSaveable { mutableStateOf(false) }
    var handledGeneration by rememberSaveable { mutableStateOf(state.reloadGeneration) }

    LaunchedEffect(Unit) {
        val returning = focusedFirstPage
        if (returning && state.items.isEmpty()) focusedFirstPage = false
        delay(FOCUS_SETTLE_MS)
        focusEntryTarget(returning, focusedFirstPage, state.items, handles)
    }
    LaunchedEffect(state.items.isNotEmpty()) {
        if (state.items.isNotEmpty() && !focusedFirstPage) {
            focusedFirstPage = true
            delay(FOCUS_SETTLE_MS)
            runCatching { handles.focusTargets.firstItemFocus.requestFocus() }
        }
    }
    LaunchedEffect(showFilterPanel, restoreFilterButtonFocus) {
        if (!showFilterPanel && restoreFilterButtonFocus) {
            onFilterButtonFocusRestored()
            restoreFilterButtonFocusAfterDismiss(handles.filterButtonFocus)
        }
    }
    LaunchedEffect(state.reloadGeneration, state.items.isNotEmpty()) {
        if (state.items.isNotEmpty() && state.reloadGeneration != handledGeneration) {
            handledGeneration = state.reloadGeneration
            if (focusedFirstPage) refocusAfterReload(state, handles, showFilterPanel)
        }
    }
}

private suspend fun focusEntryTarget(
    returning: Boolean,
    focusedFirstPage: Boolean,
    items: List<UnifiedMediaItem>,
    handles: LibraryFocusHandles
) {
    if (!returning || items.isEmpty()) {
        if (!focusedFirstPage) runCatching { handles.filterButtonFocus.requestFocus() }
    } else {
        restoreReturnedCardFocus(items, handles)
    }
}

private suspend fun restoreFilterButtonFocusAfterDismiss(filterButtonFocus: FocusRequester) {
    withFrameNanos { }
    if (!runCatching { filterButtonFocus.requestFocus() }.getOrDefault(false)) {
        delay(FOCUS_SETTLE_MS)
        runCatching { filterButtonFocus.requestFocus() }
    }
}

private suspend fun restoreReturnedCardFocus(
    items: List<UnifiedMediaItem>,
    handles: LibraryFocusHandles
) {
    val index = items.indexOfFirst { it.id == handles.focusTargets.returnTargetId }
    if (index < 0) return
    if (handles.gridState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
        runCatching { handles.gridState.scrollToItem(index) }
        withFrameNanos { }
    }
    runCatching { handles.focusTargets.lastFocusedRequester.requestFocus() }
}

private suspend fun refocusAfterReload(
    state: LibraryUiState,
    handles: LibraryFocusHandles,
    showFilterPanel: Boolean
) {
    val targetIndex = state.focusTargetId?.let { id -> state.items.indexOfFirst { it.jellyfinId == id } } ?: -1
    runCatching { handles.gridState.scrollToItem(targetIndex.coerceAtLeast(0)) }
    if (!state.refocusGrid || showFilterPanel) return
    delay(FOCUS_SETTLE_MS)
    val target = if (targetIndex > 0) handles.focusTargets.restoreFocus else handles.focusTargets.firstItemFocus
    runCatching { target.requestFocus() }
}
