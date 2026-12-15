package com.seerflix.tv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.HomeTabId
import com.seerflix.tv.core.model.JellyfinLibraryView
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.ui.theme.SeerflixTokens

/**
 * The dialog only lists the rows of the tab it was opened from. Rows saved in [savedOrder] that
 * the dialog didn't show keep their slots; the slots of the rows it did show are refilled in
 * the user's new order. Rows that were never saved go next to their neighbour in the dialog
 * (after the row above them, else before the row below), so where the user moved them sticks.
 */
internal fun mergeRowOrder(savedOrder: List<String>, editedOrder: List<String>): List<String> {
    if (savedOrder.isEmpty()) return editedOrder.distinct()
    val edited = editedOrder.distinct()
    val editedSet = edited.toSet()
    val saved = savedOrder.distinct()
    val savedSet = saved.toSet()
    val queue = ArrayDeque(edited.filter { it in savedSet })
    val merged = saved.map { id ->
        if (id in editedSet) queue.removeFirst() else id
    }.toMutableList()
    edited.forEachIndexed { index, id ->
        if (id in savedSet) return@forEachIndexed
        val before = (index - 1 downTo 0).map { edited[it] }.firstOrNull { it in merged }
        val after = (index + 1 until edited.size).map { edited[it] }.firstOrNull { it in merged }
        when {
            before != null -> merged.add(merged.indexOf(before) + 1, id)
            after != null -> merged.add(merged.indexOf(after), id)
            else -> merged.add(id)
        }
    }
    return merged
}

@Composable
internal fun CustomizeHomeDialog(
    profile: UserProfile,
    libraries: List<JellyfinLibraryView>,
    currentRows: List<CatalogRow>,
    onSave: (List<String>, List<String>, List<String>, HomeTabId) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)

    val pinnedLibs = remember(profile.id) {
        mutableStateListOf<String>().apply { addAll(profile.pinnedLibraryIds) }
    }
    val hiddenRows = remember(profile.id) {
        mutableStateListOf<String>().apply { addAll(profile.hiddenHomeRowIds) }
    }
    // Snapshot when the dialog opens: background row refreshes (watch state changed elsewhere,
    // library updates) must not reset the user's reordering mid-edit.
    val orderedRows = remember(profile.id) {
        val visible = currentRows.distinctBy { it.id }.map { it.id to it.title }
        // Hidden rows are filtered out of `currentRows` by the repository, so without this they
        // vanished from the dialog and could never be shown again.
        val visibleIds = visible.map { it.first }.toSet()
        val hiddenOnly = profile.hiddenHomeRowIds.distinct()
            .filterNot { it in visibleIds }
            .map { id ->
                id to id.split('_').joinToString(" ") { part -> part.replaceFirstChar { c -> c.uppercase() } }
            }
        val known = visible + hiddenOnly
        val base = if (profile.homeRowOrder.isNotEmpty()) {
            val map = known.toMap()
            profile.homeRowOrder.mapNotNull { id -> map[id]?.let { id to it } } +
                known.filterNot { it.first in profile.homeRowOrder }
        } else {
            known
        }
        mutableStateListOf<Pair<String, String>>().apply { addAll(base) }
    }
    var startupTab by remember(profile.id) { mutableStateOf(profile.defaultStartupTab) }
    val strings = AppStrings.current

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(680.dp)
                .clip(dialogShape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogShape)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.customizeTitle.format(profile.name),
                color = colors.white,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            if (libraries.isNotEmpty()) {
                Text(
                    text = strings.customizePinLibraries,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(libraries, key = { it.id }) { lib ->
                        val pinned = lib.id in pinnedLibs
                        var focused by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        pinned -> colors.accent
                                        focused -> colors.surfaceElevated
                                        else -> colors.surface
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (focused) colors.focusBorder else colors.badgeBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .onFocusChanged { focused = it.isFocused || it.hasFocus }
                                .clickable {
                                    if (pinned) pinnedLibs.remove(lib.id) else pinnedLibs.add(lib.id)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = (if (pinned) "✓ " else "+ ") + lib.name,
                                color = colors.white,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Text(
                text = strings.customizeStartupTab,
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(HomeTabId.entries) { tab ->
                    val selected = startupTab == tab
                    var focused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (selected) colors.white else if (focused) colors.surfaceElevated else colors.surface
                            )
                            .border(
                                1.dp,
                                if (focused) colors.focusBorder else colors.badgeBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .onFocusChanged { focused = it.isFocused || it.hasFocus }
                            .clickable { startupTab = tab }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = tab.toHomeTab().localizedLabel(strings),
                            color = if (selected) colors.deepBlack else colors.white,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (orderedRows.isNotEmpty()) {
                Text(
                    text = strings.customizeHideReorder,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(orderedRows, key = { _, item -> item.first }) { idx, (rowId, rowTitle) ->
                        val hidden = rowId in hiddenRows
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surface)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = localizedHomeRowTitle(rowId, rowTitle, strings),
                                color = if (hidden) colors.textMuted else colors.white,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            SmallIconAction(
                                icon = if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                label = if (hidden) strings.customizeShow else strings.customizeHide,
                                onClick = {
                                    if (hidden) hiddenRows.remove(rowId) else hiddenRows.add(rowId)
                                }
                            )
                            Spacer(Modifier.width(6.dp))
                            SmallIconAction(
                                icon = Icons.Filled.ArrowUpward,
                                label = strings.customizeUp,
                                enabled = idx > 0,
                                onClick = {
                                    val moved = orderedRows.removeAt(idx)
                                    orderedRows.add(idx - 1, moved)
                                }
                            )
                            Spacer(Modifier.width(6.dp))
                            SmallIconAction(
                                icon = Icons.Filled.ArrowDownward,
                                label = strings.customizeDown,
                                enabled = idx < orderedRows.lastIndex,
                                onClick = {
                                    val moved = orderedRows.removeAt(idx)
                                    orderedRows.add(idx + 1, moved)
                                }
                            )
                        }
                    }
                }
            }

            val saveLayoutFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                withFrameNanos { }
                runCatching { saveLayoutFocusRequester.requestFocus() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SmallTextButton(
                    text = strings.customizeSave,
                    isPrimary = true,
                    onClick = {
                        onSave(
                            pinnedLibs.toList(),
                            hiddenRows.toList(),
                            mergeRowOrder(profile.homeRowOrder, orderedRows.map { it.first }),
                            startupTab
                        )
                    },
                    modifier = Modifier.weight(1f).focusRequester(saveLayoutFocusRequester)
                )
                SmallTextButton(
                    text = strings.actionCancel,
                    isPrimary = false,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
