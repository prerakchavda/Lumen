package com.seerflix.tv.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.TabularNumbers
import com.seerflix.tv.ui.components.TitleMetaLine
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing

private const val MAX_INFO_GENRES = 4
private const val BUTTON_BORDER_ALPHA = 0.5f
private const val SUMMARY_FOCUSED_ALPHA = 0.7f

@Immutable
internal data class SortFilterPanelCallbacks(
    val onToggleSortOrder: () -> Unit,
    val onSelectSort: (LibrarySort) -> Unit,
    val onSelectFilter: (LibraryFilter) -> Unit,
    val onSelectDecade: (LibraryDecade) -> Unit,
    val onSelectGenre: (String?) -> Unit,
    val onDismiss: () -> Unit
)

@Immutable
internal data class LibraryTopBarCallbacks(
    val onBack: () -> Unit,
    val onToggleFolderMode: () -> Unit,
    val onSurpriseMe: () -> Unit,
    val onOpenFilterPanel: () -> Unit
)

@Composable
internal fun LibraryTopBar(
    state: LibraryUiState,
    summary: String,
    filterButtonFocus: FocusRequester,
    callbacks: LibraryTopBarCallbacks
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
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
                        Modifier.border(focusRing(2.dp), colors.focusBorder, CircleShape)
                    } else {
                        Modifier
                    }
                )
                .onFocusChanged { backFocused = it.isFocused }
                .clickable(onClick = callbacks.onBack),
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
                onClick = callbacks.onToggleFolderMode
            )
            Spacer(Modifier.width(10.dp))
        }
        if (!state.folderMode) {
            SortFilterButton(
                label = strings.librarySurpriseMe,
                summary = state.surpriseMessage.orEmpty(),
                onClick = callbacks.onSurpriseMe,
                icon = Icons.Filled.Shuffle
            )
            Spacer(Modifier.width(10.dp))
        }
        SortFilterButton(
            label = strings.librarySortFilter,
            summary = summary,
            onClick = callbacks.onOpenFilterPanel,
            modifier = Modifier.focusRequester(filterButtonFocus)
        )
    }
}

/**
 * Compact non-focusable summary of the currently focused library item: title, metadata line
 * (rating, year, maturity rating, runtime, badges), and one-line synopsis/genres. Fixed height
 * keeps the grid steady as focus moves between items with and without descriptions.
 */
@Composable
internal fun LibraryFocusedInfoStrip(
    focusedItem: () -> UnifiedMediaItem?,
    fallbackItem: UnifiedMediaItem,
    modifier: Modifier = Modifier
) {
    val item = focusedItem() ?: fallbackItem
    val colors = SeerflixTokens.colors
    val detailLine = remember(item.overview, item.genres) {
        item.overview.takeIf { it.isNotBlank() }
            ?: item.genres.filter { it.isNotBlank() }.distinct().take(MAX_INFO_GENRES).joinToString(" • ")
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

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun LibraryLetterStrip(
    selectedLetter: String?,
    selectedLetterFocus: FocusRequester,
    onSelectLetter: (String?) -> Unit
) {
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
            selected = selectedLetter == null,
            onClick = { onSelectLetter(null) },
            modifier = if (selectedLetter == null) Modifier.focusRequester(selectedLetterFocus) else Modifier
        )
        LibraryViewModel.LETTERS.forEach { letter ->
            LetterButton(
                label = letter,
                selected = selectedLetter == letter,
                onClick = { onSelectLetter(letter) },
                modifier = if (selectedLetter == letter) Modifier.focusRequester(selectedLetterFocus) else Modifier
            )
        }
    }
}

@Composable
internal fun SortFilterButton(
    label: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Filled.Tune
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(22.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(shape)
            .background(if (focused) colors.white else colors.surface)
            .border(1.dp, if (focused) colors.white else colors.badgeBorder.copy(alpha = BUTTON_BORDER_ALPHA), shape)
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
                color = if (focused) colors.deepBlack.copy(alpha = SUMMARY_FOCUSED_ALPHA) else colors.textSecondary,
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
