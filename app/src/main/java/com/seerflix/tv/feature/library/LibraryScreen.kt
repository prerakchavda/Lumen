package com.seerflix.tv.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.components.TabularNumbers
import com.seerflix.tv.ui.components.TitleMetaLine
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LibraryScreen(
    onBack: () -> Unit,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val gridState = rememberLazyGridState()
    val firstItemFocus = remember { FocusRequester() }
    val filterButtonFocus = remember { FocusRequester() }
    val selectedLetterFocus = remember { FocusRequester() }
    var showFilterPanel by remember { mutableStateOf(false) }
    BackHandler {
        if (!viewModel.navigateUpFolder()) onBack()
    }

    // Land in the grid as soon as the first page is in; until then the Sort & Filter button holds focus.
    // Saveable (like the card id below) so coming back from Details is told apart from a first visit.
    var focusedFirstPage by rememberSaveable { mutableStateOf(false) }
    var lastFocusedId by rememberSaveable { mutableStateOf<String?>(null) }
    // Held as raw State and read inside LibraryFocusedInfoStrip so focus moves don't recompose the grid.
    val focusedItem = remember { mutableStateOf<UnifiedMediaItem?>(null) }
    // Keep the top info strip populated on initial load or after sort/filter/folder reloads.
    LaunchedEffect(state.items) {
        val current = focusedItem.value
        if (current == null || state.items.none { it.id == current.id }) {
            focusedItem.value = lastFocusedId?.let { id -> state.items.firstOrNull { it.id == id } }
                ?: state.items.firstOrNull()
        }
    }
    // Read once and unobserved: every focus move writes lastFocusedId and must not recompose all cards.
    val returnTargetId = remember { Snapshot.withoutReadObservation { lastFocusedId } }
    val lastFocusedRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Read before the delay: the effect below flips it as soon as the first page is in.
        val returning = focusedFirstPage
        if (returning && state.items.isEmpty()) {
            // Restored after process death: the grid reloads, so treat it as a first visit.
            focusedFirstPage = false
        }
        delay(FOCUS_SETTLE_MS)
        if (!returning || state.items.isEmpty()) {
            if (!focusedFirstPage) runCatching { filterButtonFocus.requestFocus() }
            return@LaunchedEffect
        }
        // Back from Details: return to the card that was opened, not to the top of the page.
        val index = state.items.indexOfFirst { it.id == returnTargetId }
        if (index < 0) return@LaunchedEffect
        if (gridState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            runCatching { gridState.scrollToItem(index) }
            withFrameNanos { }
        }
        runCatching { lastFocusedRequester.requestFocus() }
    }
    LaunchedEffect(state.items.isNotEmpty()) {
        if (state.items.isNotEmpty() && !focusedFirstPage) {
            focusedFirstPage = true
            delay(FOCUS_SETTLE_MS)
            runCatching { firstItemFocus.requestFocus() }
        }
    }
    // A full reload (into / out of a folder, new sort or filter) empties the grid, which drops the
    // focused card: once the new first page is in, start at the top (or on the folder we came
    // back out of) and put focus there instead of leaving it nowhere.
    val restoreFocus = remember { FocusRequester() }
    var handledGeneration by rememberSaveable { mutableStateOf(state.reloadGeneration) }
    LaunchedEffect(state.reloadGeneration, state.items.isNotEmpty()) {
        if (state.items.isEmpty() || state.reloadGeneration == handledGeneration) return@LaunchedEffect
        handledGeneration = state.reloadGeneration
        if (!focusedFirstPage) return@LaunchedEffect
        val targetIndex = state.focusTargetId?.let { id -> state.items.indexOfFirst { it.jellyfinId == id } } ?: -1
        runCatching { gridState.scrollToItem(targetIndex.coerceAtLeast(0)) }
        if (!state.refocusGrid || showFilterPanel) return@LaunchedEffect
        delay(FOCUS_SETTLE_MS)
        runCatching { if (targetIndex > 0) restoreFocus.requestFocus() else firstItemFocus.requestFocus() }
    }

    val sortLabels = remember(strings.languageCode) {
        listOf(
            LibrarySort.NAME to strings.sortName,
            LibrarySort.DATE_ADDED to strings.sortDateAdded,
            LibrarySort.RELEASED to strings.sortReleased,
            LibrarySort.RATING to strings.sortRating,
            LibrarySort.RANDOM to strings.sortRandom
        )
    }
    val filterLabels = remember(strings.languageCode) {
        listOf(
            LibraryFilter.ALL to strings.libraryFilterAll,
            LibraryFilter.UNWATCHED to strings.libraryFilterUnwatched,
            LibraryFilter.WATCHED to strings.libraryFilterWatched,
            LibraryFilter.FAVORITES to strings.libraryFilterFavorites
        )
    }
    // What the button says: the current sort, plus every filter that is narrowing the grid.
    val summary = listOfNotNull(
        sortLabels.firstOrNull { it.first == state.sort }?.second?.let { label ->
            if (state.sort == LibrarySort.RANDOM) {
                label
            } else {
                "$label ${if (state.sortAscending) "↑" else "↓"}"
            }
        },
        filterLabels.firstOrNull { it.first == state.filter && it.first != LibraryFilter.ALL }?.second,
        state.decade.takeIf { it != LibraryDecade.ALL }?.label,
        state.genre,
        state.letter
    ).joinToString(" · ")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(top = 24.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 48.dp, end = 48.dp)
        ) {
            var backFocused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (backFocused) colors.surfaceElevated else colors.surface)
                    .then(
                        if (backFocused) {
                            Modifier.border(com.seerflix.tv.ui.theme.focusRing(2.dp), colors.focusBorder, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .onFocusChanged { backFocused = it.isFocused }
                    .clickable {
                        if (!viewModel.navigateUpFolder()) onBack()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.commonBack,
                    tint = colors.white
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = state.displayTitle,
                color = colors.textPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 520.dp)
            )
            Spacer(Modifier.width(14.dp))
            if (!state.isLoading) {
                Text(
                    strings.libraryTitleCount.format(state.totalCount),
                    color = colors.textSecondary,
                    fontSize = 15.sp,
                    style = TabularNumbers
                )
            }
            Spacer(Modifier.weight(1f))
            if (state.canToggleFolderMode) {
                SortFilterButton(
                    label = if (state.folderMode) strings.libraryFolderView else strings.libraryGridView,
                    summary = "",
                    onClick = viewModel::toggleFolderMode
                )
                Spacer(Modifier.width(10.dp))
            }
            if (!state.folderMode) {
                SortFilterButton(
                    label = strings.librarySurpriseMe,
                    summary = state.surpriseMessage.orEmpty(),
                    onClick = { viewModel.surpriseMe(onOpenDetails) },
                    icon = Icons.Filled.Shuffle
                )
                Spacer(Modifier.width(10.dp))
            }
            SortFilterButton(
                label = strings.librarySortFilter,
                summary = summary,
                onClick = { showFilterPanel = true },
                modifier = Modifier.focusRequester(filterButtonFocus)
            )
        }
        state.surpriseMessage?.let {
            LaunchedEffect(it) {
                delay(3_000L)
                viewModel.clearSurpriseMessage()
            }
        }

        if (state.items.isNotEmpty()) {
            LibraryFocusedInfoStrip(
                focusedItem = { focusedItem.value },
                fallbackItem = state.items.first(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, end = 48.dp, top = 10.dp)
            )
        }

        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when {
                    state.isLoading -> CircularProgressIndicator(
                        color = colors.accent,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    state.errorMessage != null -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Text(state.errorMessage.orEmpty(), color = colors.textSecondary, fontSize = 16.sp)
                        Spacer(Modifier.height(14.dp))
                        val retryFocus = remember { FocusRequester() }
                        LaunchedEffect(Unit) {
                            delay(FOCUS_SETTLE_MS)
                            runCatching { retryFocus.requestFocus() }
                        }
                        SortFilterButton(
                            label = strings.commonRetry,
                            summary = "",
                            onClick = viewModel::retry,
                            modifier = Modifier.focusRequester(retryFocus)
                        )
                    }
                    state.items.isEmpty() -> Text(
                        strings.libraryEmpty,
                        color = colors.textSecondary,
                        fontSize = 16.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    else -> LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 128.dp),
                        contentPadding = PaddingValues(start = 48.dp, end = 12.dp, top = 12.dp, bottom = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            state.items,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "poster" }
                        ) { index, item ->
                            NetflixPosterCard(
                                item = item,
                                onFocus = {
                                    lastFocusedId = item.id
                                    focusedItem.value = item
                                    if (index >= state.items.size - LOAD_MORE_THRESHOLD) viewModel.loadMore()
                                },
                                onClick = {
                                    if (item.isFolder && !item.jellyfinId.isNullOrBlank()) {
                                        viewModel.enterFolder(item.jellyfinId, item.title)
                                    } else {
                                        onOpenDetails(item)
                                    }
                                },
                                forcePortrait = true,
                                modifier = when {
                                    index == 0 -> Modifier.focusRequester(firstItemFocus)
                                    state.focusTargetId != null &&
                                        item.jellyfinId == state.focusTargetId -> Modifier.focusRequester(
                                        restoreFocus
                                    )
                                    else -> Modifier
                                }.then(
                                    if (returnTargetId != null && item.id == returnTargetId) {
                                        Modifier.focusRequester(
                                            lastFocusedRequester
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                            )
                        }
                        if (state.loadMoreFailed) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "load_more_failed") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    SortFilterButton(
                                        label = strings.commonRetry,
                                        summary = "",
                                        onClick = viewModel::retry
                                    )
                                }
                            }
                        }
                        if (state.isLoadingMore) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "loading_more") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = colors.accent)
                                }
                            }
                        }
                    }
                }
            }

            // A-Z strip: press Right from the grid's last column. Entering it lands on the
            // current letter; picking one narrows the grid to titles starting with it.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .width(40.dp)
                    .fillMaxHeight()
                    .padding(top = 12.dp, bottom = 16.dp, end = 8.dp)
                    .focusProperties { enter = { selectedLetterFocus } }
                    .focusGroup()
            ) {
                LetterButton(
                    label = "•",
                    selected = state.letter == null,
                    onClick = { viewModel.setLetter(null) },
                    modifier = if (state.letter == null) Modifier.focusRequester(selectedLetterFocus) else Modifier
                )
                LibraryViewModel.LETTERS.forEach { letter ->
                    LetterButton(
                        label = letter,
                        selected = state.letter == letter,
                        onClick = { viewModel.setLetter(letter) },
                        modifier = if (state.letter == letter) {
                            Modifier.focusRequester(
                                selectedLetterFocus
                            )
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }

    if (showFilterPanel) {
        SortFilterPanel(
            title = strings.librarySortFilter,
            sortHeader = strings.librarySortBy,
            showHeader = strings.libraryShow,
            genreHeader = strings.libraryGenre,
            sortOptions = sortLabels,
            selectedSort = state.sort,
            sortAscending = state.sortAscending,
            showSortOrder = state.sort != LibrarySort.RANDOM,
            onToggleSortOrder = viewModel::toggleSortOrder,
            onSelectSort = viewModel::setSort,
            filterOptions = filterLabels,
            selectedFilter = state.filter,
            onSelectFilter = viewModel::setFilter,
            selectedDecade = state.decade,
            onSelectDecade = viewModel::setDecade,
            allGenresLabel = strings.libraryAllGenres,
            genres = state.genres,
            selectedGenre = state.genre,
            onSelectGenre = viewModel::setGenre,
            onDismiss = {
                showFilterPanel = false
                runCatching { filterButtonFocus.requestFocus() }
            }
        )
    }
}

private const val LOAD_MORE_THRESHOLD = 18

/**
 * Compact non-focusable summary of the currently focused library item: title, metadata line
 * (rating, year, maturity rating, runtime, badges), and one-line synopsis/genres. Fixed height
 * keeps the grid steady as focus moves between items with and without descriptions.
 */
@Composable
private fun LibraryFocusedInfoStrip(
    focusedItem: () -> UnifiedMediaItem?,
    fallbackItem: UnifiedMediaItem,
    modifier: Modifier = Modifier
) {
    val item = focusedItem() ?: fallbackItem
    val colors = SeerflixTokens.colors
    val detailLine = remember(item.overview, item.genres) {
        item.overview.takeIf { it.isNotBlank() }
            ?: item.genres.filter { it.isNotBlank() }.distinct().take(4).joinToString(" • ")
    }
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = modifier.height(54.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = item.title,
                color = colors.white,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!item.isFolder) {
                TitleMetaLine(item = item, fontSize = 12.sp)
            }
        }
        if (detailLine.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = detailLine,
                color = colors.textSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SortFilterButton(
    label: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Filled.Tune
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(22.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(shape)
            .background(if (focused) colors.white else colors.surface)
            .border(1.dp, if (focused) colors.white else colors.badgeBorder.copy(alpha = 0.5f), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        val fg = if (focused) colors.deepBlack else colors.white
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (summary.isNotEmpty()) {
            Spacer(Modifier.width(10.dp))
            Text(
                summary,
                color = if (focused) colors.deepBlack.copy(alpha = 0.7f) else colors.textSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 260.dp)
            )
        }
    }
}

@Composable
private fun LetterButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 28.dp, height = 15.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(
                when {
                    focused -> colors.white
                    selected -> colors.surfaceElevated
                    else -> colors.background
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = when {
                focused -> colors.deepBlack
                selected -> colors.white
                else -> colors.textMuted
            },
            fontSize = 10.sp,
            fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

/** Right-hand panel with every sort and filter option in one scrolling list. */
@Composable
private fun <S, F> SortFilterPanel(
    title: String,
    sortHeader: String,
    showHeader: String,
    genreHeader: String,
    sortOptions: List<Pair<S, String>>,
    selectedSort: S,
    sortAscending: Boolean = true,
    showSortOrder: Boolean = true,
    onToggleSortOrder: () -> Unit = {},
    onSelectSort: (S) -> Unit,
    filterOptions: List<Pair<F, String>>,
    selectedFilter: F,
    onSelectFilter: (F) -> Unit,
    selectedDecade: LibraryDecade = LibraryDecade.ALL,
    onSelectDecade: (LibraryDecade) -> Unit = {},
    allGenresLabel: String,
    genres: List<String>,
    selectedGenre: String?,
    onSelectGenre: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val firstFocus = remember { FocusRequester() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // A Dialog window wraps its content by default; make it a full-height sheet on the right.
        val dialogWindow =
            (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(dialogWindow) {
            dialogWindow?.setLayout(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(340.dp)
                    .fillMaxHeight()
                    .background(colors.dialogSurface)
                    .padding(top = 28.dp)
            ) {
                Text(
                    title,
                    color = colors.white,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .semantics { heading() }
                )
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "h_sort") { PanelHeader(sortHeader) }
                    items(sortOptions, key = { "s_${it.second}" }) { (sort, label) ->
                        PanelOption(
                            label = label,
                            selected = sort == selectedSort,
                            onClick = { onSelectSort(sort) },
                            modifier = if (sort == selectedSort) Modifier.focusRequester(firstFocus) else Modifier
                        )
                    }
                    if (showSortOrder) {
                        item(key = "sort_order") {
                            PanelOption(
                                label = if (sortAscending) "Order: Ascending ↑" else "Order: Descending ↓",
                                selected = false,
                                onClick = onToggleSortOrder
                            )
                        }
                    }
                    item(key = "h_show") { PanelHeader(showHeader) }
                    items(filterOptions, key = { "f_${it.second}" }) { (filter, label) ->
                        PanelOption(label, filter == selectedFilter, { onSelectFilter(filter) })
                    }
                    item(key = "h_year") { PanelHeader("Year") }
                    items(LibraryDecade.entries, key = { "y_${it.name}" }) { decade ->
                        PanelOption(decade.label, decade == selectedDecade, { onSelectDecade(decade) })
                    }
                    if (genres.isNotEmpty()) {
                        item(key = "h_genre") { PanelHeader(genreHeader) }
                        item(key = "g_all") {
                            PanelOption(allGenresLabel, selectedGenre == null, { onSelectGenre(null) })
                        }
                        items(genres, key = { "g_$it" }) { genre ->
                            PanelOption(genre, genre == selectedGenre, { onSelectGenre(genre) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelHeader(text: String) {
    val colors = SeerflixTokens.colors
    Text(
        text.uppercase(),
        color = colors.textMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        modifier = Modifier
            .padding(start = 8.dp, top = 16.dp, bottom = 6.dp)
            .semantics { heading() }
    )
}

@Composable
private fun PanelOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(8.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .clip(shape)
            .background(if (focused) colors.white else androidx.compose.ui.graphics.Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
    ) {
        val fg = if (focused) colors.deepBlack else colors.white
        Text(
            label,
            color = fg,
            fontSize = 15.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = if (focused) colors.deepBlack else colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
