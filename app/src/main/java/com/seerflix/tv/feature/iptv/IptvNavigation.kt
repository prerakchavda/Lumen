package com.seerflix.tv.feature.iptv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.iptv.IptvLiveView
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.IptvSort
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens

@Composable
internal fun TiviMateNavRail(
    state: IptvUiState,
    expanded: Boolean,
    sectionFocus: FocusRequester,
    onRailFocusChanged: (Boolean) -> Unit,
    onSelectSection: (IptvSection) -> Unit,
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit,
    onAccount: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val railWidth by animateDpAsState(
        targetValue = if (expanded) 192.dp else 64.dp,
        animationSpec = tween(durationMillis = 160),
        label = "railWidth"
    )
    val hasWarning = subscriptionWarningText(state) != null

    Row(
        modifier = Modifier
            .width(railWidth)
            .fillMaxHeight()
            .background(TiviPalette.railBg)
            .onFocusChanged { onRailFocusChanged(it.hasFocus) }
            .focusGroup()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 18.dp, horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Brand header.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.accent.copy(alpha = 0.2f))
                        .border(1.dp, colors.accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                ) {
                    Icon(
                        Icons.Filled.LiveTv,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (expanded) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        S.iptvTitle,
                        color = TiviPalette.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            NavRailItem(
                icon = Icons.Filled.Search,
                label = when (state.section) {
                    IptvSection.LIVE -> S.iptvSearchChannels
                    IptvSection.MOVIES -> S.iptvSearchMovies
                    IptvSection.SERIES -> S.iptvSearchSeries
                },
                selected = state.query.isNotEmpty(),
                expanded = expanded,
                onClick = onOpenSearch
            )

            Spacer(
                Modifier.fillMaxWidth().padding(
                    horizontal = 6.dp,
                    vertical = 2.dp
                ).height(1.dp).background(TiviPalette.hairline)
            )

            IptvSection.entries.forEach { section ->
                val icon = when (section) {
                    IptvSection.LIVE -> Icons.Filled.Tv
                    IptvSection.MOVIES -> Icons.Filled.Movie
                    IptvSection.SERIES -> Icons.Filled.VideoLibrary
                }
                val label = when (section) {
                    IptvSection.LIVE -> S.iptvSectionLive
                    IptvSection.MOVIES -> S.iptvSectionMovies
                    IptvSection.SERIES -> S.iptvSectionSeries
                }
                NavRailItem(
                    icon = icon,
                    label = label,
                    selected = state.section == section,
                    expanded = expanded,
                    modifier = if (state.section == section) Modifier.focusRequester(sectionFocus) else Modifier,
                    onClick = { onSelectSection(section) }
                )
            }

            Spacer(Modifier.weight(1f))
            Spacer(
                Modifier.fillMaxWidth().padding(
                    horizontal = 6.dp,
                    vertical = 2.dp
                ).height(1.dp).background(TiviPalette.hairline)
            )

            NavRailItem(
                icon = Icons.Filled.Refresh,
                label = S.iptvRefresh,
                selected = false,
                expanded = expanded,
                onClick = onRefresh
            )
            NavRailItem(
                icon = Icons.Filled.Settings,
                label = S.iptvAccount,
                selected = false,
                expanded = expanded,
                badgeDot = hasWarning,
                onClick = onAccount
            )
        }
        // Subtle right hairline border separating the rail from groups/guide.
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TiviPalette.hairline))
    }
}

@Composable
private fun NavRailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    badgeDot: Boolean = false,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(
                when {
                    focused -> TiviPalette.rowFocused
                    selected -> colors.accent.copy(alpha = 0.16f)
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) colors.accent else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Box {
            Icon(
                icon,
                contentDescription = label,
                tint = when {
                    focused -> TiviPalette.textPrimary
                    selected -> colors.accent
                    else -> TiviPalette.textSecondary
                },
                modifier = Modifier.size(20.dp)
            )
            if (badgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(TiviPalette.liveRed)
                )
            }
        }
        if (expanded) {
            Spacer(Modifier.width(12.dp))
            Text(
                label,
                color = when {
                    focused -> TiviPalette.textPrimary
                    selected -> colors.accent
                    else -> TiviPalette.textSecondary
                },
                fontSize = 14.sp,
                fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal const val NUMBER_SETTLE_MS = 1_500L

internal fun digitOf(key: Key): Char? = when (key) {
    Key.Zero, Key.NumPad0 -> '0'
    Key.One, Key.NumPad1 -> '1'
    Key.Two, Key.NumPad2 -> '2'
    Key.Three, Key.NumPad3 -> '3'
    Key.Four, Key.NumPad4 -> '4'
    Key.Five, Key.NumPad5 -> '5'
    Key.Six, Key.NumPad6 -> '6'
    Key.Seven, Key.NumPad7 -> '7'
    Key.Eight, Key.NumPad8 -> '8'
    Key.Nine, Key.NumPad9 -> '9'
    else -> null
}

@Composable
private fun subscriptionWarningText(state: IptvUiState): String? {
    val info = state.accountInfo ?: return null
    val nowSec = System.currentTimeMillis() / MS_PER_SECOND
    return info.expiresAtEpochSec?.let { exp ->
        val zone = java.time.ZoneId.systemDefault()
        val days = java.time.temporal.ChronoUnit.DAYS.between(
            java.time.LocalDate.now(zone),
            java.time.Instant.ofEpochSecond(exp).atZone(zone).toLocalDate()
        ).toInt()
        when {
            exp <= nowSec -> null
            days >= 7 -> null
            days <= 0 -> S.iptvExpiresToday
            days == 1 -> S.iptvExpiresTomorrow
            else -> S.iptvExpiresInDays.format(days)
        }
    } ?: info.maxConnections?.takeIf { max -> max > 0 && (info.activeConnections ?: 0) >= max }?.let {
        S.iptvConnectionsFull.format(it)
    }
}

/** Next to the title: the line is about to run out, or every connection is in use. */
@Composable
private fun SubscriptionWarning(state: IptvUiState) {
    val colors = SeerflixTokens.colors
    val text = subscriptionWarningText(state) ?: return
    Spacer(Modifier.width(10.dp))
    TechBadge(
        text = text,
        background = colors.accent.copy(alpha = 0.22f),
        textColor = TiviPalette.textPrimary,
        borderColor = colors.accent.copy(alpha = 0.6f)
    )
}

internal fun isEmpty(state: IptvUiState): Boolean = when (state.section) {
    IptvSection.LIVE -> state.channels.isEmpty()
    IptvSection.MOVIES -> state.movies.isEmpty()
    IptvSection.SERIES -> state.series.isEmpty() && state.continueEpisodes.isEmpty()
}

internal fun loadingLabel(state: IptvUiState, strings: UiStrings): String? = when {
    !state.loadingFullList -> null
    state.query.isNotBlank() -> strings.iptvLoadingFullListSearch
    else -> strings.iptvLoadingFullList
}

private fun itemCount(state: IptvUiState): Int = when (state.section) {
    IptvSection.LIVE -> state.channels.size
    IptvSection.MOVIES -> state.movies.size
    IptvSection.SERIES -> if (state.selectedCategoryId == IptvVirtualCategory.CONTINUE && state.query.isBlank()) {
        state.continueEpisodes.size
    } else {
        state.series.size
    }
}

/** Sleek TiviMate header bar above the list / guide: active group, count, inline search, view toggles, and clock. */
@Composable
internal fun ContentHeader(
    state: IptvUiState,
    viewModel: IptvViewModel,
    busy: Boolean,
    searchOpen: Boolean,
    searchFocus: FocusRequester,
    onSearchSubmit: () -> Unit,
    onClearSearch: () -> Unit,
    onSearchEditingChanged: (Boolean) -> Unit
) {
    val colors = SeerflixTokens.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(36.dp).focusGroup()
        ) {
            Text(
                if (state.query.isNotBlank()) {
                    S.iptvResultsFor.format(state.query.trim())
                } else {
                    state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name.orEmpty()
                },
                color = TiviPalette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.2f, fill = false)
            )
            if (state.itemsKey == state.listKey && state.error == null) {
                Spacer(Modifier.width(8.dp))
                TechBadge(
                    text = java.text.NumberFormat.getIntegerInstance().format(itemCount(state)),
                    textColor = TiviPalette.textSecondary
                )
            }
            SubscriptionWarning(state)
            if (busy) {
                Spacer(Modifier.width(10.dp))
                CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.weight(1f))
            if (state.section == IptvSection.LIVE) {
                SmallButton(
                    label = S.iptvViewList,
                    primary = !state.showGuide,
                    icon = Icons.AutoMirrored.Filled.ViewList
                ) { viewModel.setLiveView(IptvLiveView.LIST) }
                Spacer(Modifier.width(6.dp))
                SmallButton(
                    label = S.iptvViewGuide,
                    primary = state.showGuide,
                    icon = Icons.Filled.GridView
                ) { viewModel.setLiveView(IptvLiveView.GUIDE) }
                Spacer(Modifier.width(6.dp))
                SmallButton(
                    label = if (state.previewEnabled) "Preview" else "Preview Off",
                    primary = state.previewEnabled,
                    icon = if (state.previewEnabled) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                ) { viewModel.setPreviewEnabled(!state.previewEnabled) }
            }
            if (state.sortApplies && !state.showGuide) {
                Spacer(Modifier.width(6.dp))
                SmallButton(
                    sortLabel(state.sort),
                    primary = false,
                    icon = Icons.AutoMirrored.Filled.Sort,
                    onClick = viewModel::cycleSort
                )
            }
            if (!state.showGuide) {
                Spacer(Modifier.width(14.dp))
                LiveClock(fontSize = 16.sp)
            }
        }
        AnimatedVisibility(visible = searchOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                SearchField(
                    value = state.query,
                    onValueChange = viewModel::updateQuery,
                    placeholder = when (state.section) {
                        IptvSection.LIVE -> S.iptvSearchChannels
                        IptvSection.MOVIES -> S.iptvSearchMovies
                        IptvSection.SERIES -> S.iptvSearchSeries
                    },
                    onSearch = onSearchSubmit,
                    focusRequester = searchFocus,
                    onEditingChanged = onSearchEditingChanged,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconPill(Icons.Filled.Close, S.iptvClearSearch, onClick = onClearSearch)
            }
        }
    }
}

@Composable
private fun sortLabel(sort: IptvSort): String = when (sort) {
    IptvSort.DEFAULT -> S.iptvSortDefault
    IptvSort.NAME -> S.iptvSortName
    IptvSort.NUMBER -> S.iptvSortNumber
    IptvSort.ADDED -> S.iptvSortAdded
    IptvSort.RATING -> S.iptvSortRating
}

@Composable
internal fun CategoryList(
    state: IptvUiState,
    viewModel: IptvViewModel,
    groupsFocus: FocusRequester,
    onCategoryFocused: () -> Unit,
    modifier: Modifier
) {
    val colors = SeerflixTokens.colors
    var menuFor by remember { mutableStateOf<IptvCategoryEntry?>(null) }
    menuFor?.let { entry ->
        val pinned = viewModel.isCategoryPinned(entry.id)
        CategoryMenuDialog(
            entry = entry,
            pinned = pinned,
            onTogglePin = { viewModel.setCategoryPinned(entry.id, !pinned) },
            onHide = { viewModel.hideCategory(entry) },
            onDismiss = { menuFor = null }
        )
    }
    val countFormat = remember { java.text.NumberFormat.getIntegerInstance() }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TiviPalette.panelBg)
            .border(1.dp, TiviPalette.hairline, RoundedCornerShape(12.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                when (state.section) {
                    IptvSection.LIVE -> S.iptvSectionLive
                    IptvSection.MOVIES -> S.iptvSectionMovies
                    IptvSection.SERIES -> S.iptvSectionSeries
                }.uppercase(),
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                state.categories.size.toString(),
                color = TiviPalette.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            items(state.categories, key = { it.id }) { cat ->
                val selected = cat.id == state.selectedCategoryId && state.query.isBlank()
                val pinned = !cat.virtual && IptvRepository.categoryKey(state.section, cat.id) in state.pinnedCategories
                ListRow(
                    selected = selected,
                    modifier = if (selected) Modifier.focusRequester(groupsFocus) else Modifier,
                    onClick = { viewModel.selectCategory(cat.id) },
                    onLongClick = if (cat.virtual) null else ({ menuFor = cat }),
                    onFocused = onCategoryFocused,
                    verticalPadding = 8.dp
                ) { focused ->
                    Text(
                        text = cat.name,
                        color = when {
                            focused -> TiviPalette.textPrimary
                            selected -> colors.accent
                            cat.virtual -> TiviPalette.textPrimary
                            else -> TiviPalette.textSecondary
                        },
                        fontSize = 13.sp,
                        fontWeight = if (cat.virtual || selected || focused) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (pinned) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = null,
                            tint = if (focused) colors.accent else TiviPalette.textMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    state.categoryCounts[cat.id]?.let { n ->
                        Text(
                            countFormat.format(n),
                            color = if (focused) TiviPalette.textSecondary else TiviPalette.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }
                if (cat.id == IptvVirtualCategory.ALL) {
                    Spacer(
                        Modifier.fillMaxWidth().padding(
                            horizontal = 12.dp,
                            vertical = 5.dp
                        ).height(1.dp).background(TiviPalette.hairline)
                    )
                }
            }
        }
        // Subtle footer hint.
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Text(
            (
                if (state.section == IptvSection.SERIES && state.selectedCategoryId == IptvVirtualCategory.CONTINUE &&
                    state.query.isBlank()
                ) {
                    S.iptvHoldToRemove
                } else {
                    S.iptvHoldToFavorite
                }
                ) + "\n" + S.iptvCategoryHint,
            color = TiviPalette.textMuted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

// ---- Live -------------------------------------------------------------------------------------------
