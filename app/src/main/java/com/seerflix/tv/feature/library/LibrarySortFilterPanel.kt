package com.seerflix.tv.feature.library

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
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
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.ui.theme.SeerflixTokens

/** Right-hand panel with every sort and filter option in one scrolling list. */
@Composable
internal fun LibrarySortFilterPanel(
    state: LibraryUiState,
    sortOptions: List<Pair<LibrarySort, String>>,
    filterOptions: List<Pair<LibraryFilter, String>>,
    callbacks: SortFilterPanelCallbacks
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val firstFocus = remember { FocusRequester() }
    Dialog(
        onDismissRequest = callbacks.onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // A Dialog window wraps its content by default; make it a full-height sheet on the right.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(dialogWindow) {
            dialogWindow?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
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
                    strings.librarySortFilter,
                    color = colors.white,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .semantics { heading() }
                )
                SortFilterPanelList(
                    state = state,
                    sortOptions = sortOptions,
                    filterOptions = filterOptions,
                    firstFocus = firstFocus,
                    callbacks = callbacks
                )
            }
        }
    }
}

@Composable
private fun SortFilterPanelList(
    state: LibraryUiState,
    sortOptions: List<Pair<LibrarySort, String>>,
    filterOptions: List<Pair<LibraryFilter, String>>,
    firstFocus: FocusRequester,
    callbacks: SortFilterPanelCallbacks
) {
    val strings = AppStrings.current
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "h_sort") { PanelHeader(strings.librarySortBy) }
        items(sortOptions, key = { "s_${it.second}" }) { (sort, label) ->
            PanelOption(
                label = label,
                selected = sort == state.sort,
                onClick = { callbacks.onSelectSort(sort) },
                modifier = if (sort == state.sort) Modifier.focusRequester(firstFocus) else Modifier
            )
        }
        if (state.sort != LibrarySort.RANDOM) {
            item(key = "sort_order") {
                PanelOption(
                    label = if (state.sortAscending) "Order: Ascending ↑" else "Order: Descending ↓",
                    selected = false,
                    onClick = callbacks.onToggleSortOrder
                )
            }
        }
        item(key = "h_show") { PanelHeader(strings.libraryShow) }
        items(filterOptions, key = { "f_${it.second}" }) { (filter, label) ->
            PanelOption(label, filter == state.filter, { callbacks.onSelectFilter(filter) })
        }
        item(key = "h_year") { PanelHeader("Year") }
        items(LibraryDecade.entries, key = { "y_${it.name}" }) { decade ->
            PanelOption(decade.label, decade == state.decade, { callbacks.onSelectDecade(decade) })
        }
        if (state.genres.isNotEmpty()) {
            item(key = "h_genre") { PanelHeader(strings.libraryGenre) }
            item(key = "g_all") {
                PanelOption(
                    strings.libraryAllGenres,
                    state.genre == null,
                    { callbacks.onSelectGenre(null) }
                )
            }
            items(state.genres, key = { "g_$it" }) { genre ->
                PanelOption(genre, genre == state.genre, { callbacks.onSelectGenre(genre) })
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
            .background(if (focused) colors.white else Color.Transparent)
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
