package com.seerflix.tv.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

@Immutable
internal data class LibraryGridFocusTargets(
    val firstItemFocus: FocusRequester,
    val restoreFocus: FocusRequester,
    val lastFocusedRequester: FocusRequester,
    val returnTargetId: String?
)

@Immutable
internal data class LibraryGridCallbacks(
    val onItemFocused: (UnifiedMediaItem, Int) -> Unit,
    val onItemClicked: (UnifiedMediaItem) -> Unit,
    val onRetry: () -> Unit
)

@Composable
internal fun rememberLibraryGridFocusTargets(returnTargetId: String?): LibraryGridFocusTargets {
    val firstItemFocus = remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }
    val lastFocusedRequester = remember { FocusRequester() }
    return remember(firstItemFocus, restoreFocus, lastFocusedRequester, returnTargetId) {
        LibraryGridFocusTargets(firstItemFocus, restoreFocus, lastFocusedRequester, returnTargetId)
    }
}

@Composable
internal fun LibraryGridBody(
    state: LibraryUiState,
    gridState: LazyGridState,
    focusTargets: LibraryGridFocusTargets,
    callbacks: LibraryGridCallbacks,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    Box(modifier = modifier) {
        when {
            state.isLoading -> CircularProgressIndicator(
                color = colors.accent,
                modifier = Modifier.align(Alignment.Center)
            )
            state.errorMessage != null -> LibraryGridErrorState(
                message = state.errorMessage,
                onRetry = callbacks.onRetry,
                modifier = Modifier.align(Alignment.Center)
            )
            state.items.isEmpty() -> Text(
                strings.libraryEmpty,
                color = colors.textSecondary,
                fontSize = 16.sp,
                modifier = Modifier.align(Alignment.Center)
            )
            else -> LibraryPosterGrid(
                state = state,
                gridState = gridState,
                focusTargets = focusTargets,
                callbacks = callbacks
            )
        }
    }
}

@Composable
private fun LibraryGridErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { retryFocus.requestFocus() }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(message, color = colors.textSecondary, fontSize = 16.sp)
        Spacer(Modifier.height(14.dp))
        SortFilterButton(
            label = strings.commonRetry,
            summary = "",
            onClick = onRetry,
            modifier = Modifier.focusRequester(retryFocus)
        )
    }
}

@Composable
private fun LibraryPosterGrid(
    state: LibraryUiState,
    gridState: LazyGridState,
    focusTargets: LibraryGridFocusTargets,
    callbacks: LibraryGridCallbacks
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    LazyVerticalGrid(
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
                onFocus = { callbacks.onItemFocused(item, index) },
                onClick = { callbacks.onItemClicked(item) },
                forcePortrait = true,
                modifier = posterCardFocusModifier(index, item, state.focusTargetId, focusTargets)
            )
        }
        if (state.loadMoreFailed) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "load_more_failed") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    SortFilterButton(
                        label = strings.commonRetry,
                        summary = "",
                        onClick = callbacks.onRetry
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

private fun posterCardFocusModifier(
    index: Int,
    item: UnifiedMediaItem,
    focusTargetId: String?,
    focusTargets: LibraryGridFocusTargets
): Modifier {
    val primary = when {
        index == 0 -> Modifier.focusRequester(focusTargets.firstItemFocus)
        focusTargetId != null && item.jellyfinId == focusTargetId -> Modifier.focusRequester(focusTargets.restoreFocus)
        else -> Modifier
    }
    return if (focusTargets.returnTargetId != null && item.id == focusTargets.returnTargetId) {
        primary.focusRequester(focusTargets.lastFocusedRequester)
    } else {
        primary
    }
}
