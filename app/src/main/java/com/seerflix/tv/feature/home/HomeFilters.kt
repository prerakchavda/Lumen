package com.seerflix.tv.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.ui.components.tvFocusScale
import com.seerflix.tv.ui.theme.SeerflixTokens

@Composable
internal fun AvailabilityFilterBar(
    selectedFilter: AvailabilityFilter,
    isSeerrConfigured: Boolean = true,
    onSelectFilter: (AvailabilityFilter) -> Unit
) {
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = spec.contentStartPaddingDp.dp, end = 28.dp, top = 10.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val options = if (isSeerrConfigured) {
            AvailabilityFilter.entries
        } else {
            listOf(AvailabilityFilter.ALL, AvailabilityFilter.WATCH_NOW)
        }
        options.forEach { filter ->
            key(filter) {
                FilterChip(
                    label = filter.localized(strings),
                    selected = selectedFilter == filter,
                    onClick = { onSelectFilter(filter) }
                )
            }
        }
    }
}

/** One chip style for every filter on Home: white when focused, outlined when selected. */
@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    emphasized: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val colorAnimSpec = if (reduceMotion) snap<Color>() else tween(120, easing = FastOutSlowInEasing)
    val bg by animateColorAsState(
        targetValue = when {
            focused -> colors.white
            selected -> colors.surfaceElevated
            emphasized -> colors.accent
            else -> colors.surface
        },
        animationSpec = colorAnimSpec,
        label = "chipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (focused) colors.deepBlack else colors.white,
        animationSpec = colorAnimSpec,
        label = "chipFg"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .tvFocusScale(focusedScale = 1.04f, reduceMotion = reduceMotion)
            .clip(shape)
            .background(bg)
            .then(
                when {
                    focused -> Modifier
                    selected -> Modifier.border(1.5.dp, colors.white, shape)
                    else -> Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.5f), shape)
                }
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        } else if (selected && trailingIcon == null) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
        }
        // Constant FontWeight avoids horizontal layout shift across sibling filter chips on focus.
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        if (trailingIcon != null) {
            Spacer(Modifier.width(4.dp))
            Icon(imageVector = trailingIcon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GenreFilterBar(
    mediaType: MediaType?,
    selectedGenre: GenreFilterOption,
    onSelectGenre: (GenreFilterOption) -> Unit,
    bringIntoViewSpec: BringIntoViewSpec? = null,
    browseAllLabel: String? = null,
    onBrowseAll: (() -> Unit)? = null,
    onOpenLibraries: (() -> Unit)? = null,
    onOpenCollections: (() -> Unit)? = null,
    selectedFilter: AvailabilityFilter = AvailabilityFilter.ALL,
    isSeerrConfigured: Boolean = false,
    onSelectFilter: (AvailabilityFilter) -> Unit = {}
) {
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    var showCategoriesDialog by remember { mutableStateOf(false) }
    val isGenreActive = selectedGenre.id != GenreFilterOption.ALL_GENRES.first().id
    val categoriesLabel = if (isGenreActive) selectedGenre.localizedLabel(strings) else strings.homeCategories

    WithBringIntoViewSpec(bringIntoViewSpec) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = spec.contentStartPaddingDp.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "categories_picker", contentType = "action_chip") {
                FilterChip(
                    label = categoriesLabel,
                    selected = isGenreActive,
                    trailingIcon = Icons.Filled.KeyboardArrowDown,
                    onClick = { showCategoriesDialog = true }
                )
            }
            if (onBrowseAll != null && browseAllLabel != null) {
                item(key = "browse_all", contentType = "action_chip") {
                    FilterChip(
                        label = browseAllLabel,
                        selected = false,
                        emphasized = true,
                        icon = Icons.Filled.GridView,
                        onClick = onBrowseAll
                    )
                }
            }
            if (onOpenLibraries != null) {
                item(key = "libraries", contentType = "action_chip") {
                    FilterChip(
                        label = strings.actionLibraries,
                        selected = false,
                        icon = Icons.Filled.Folder,
                        onClick = onOpenLibraries
                    )
                }
            }
            if (onOpenCollections != null) {
                item(key = "collections", contentType = "action_chip") {
                    FilterChip(
                        label = strings.navCollections,
                        selected = false,
                        icon = Icons.Filled.VideoLibrary,
                        onClick = onOpenCollections
                    )
                }
            }
            // Availability is one chip that cycles All -> Watch Now -> Requestable, instead of its own row.
            item(key = "availability", contentType = "action_chip") {
                val options = if (isSeerrConfigured) {
                    AvailabilityFilter.entries
                } else {
                    listOf(AvailabilityFilter.ALL, AvailabilityFilter.WATCH_NOW)
                }
                FilterChip(
                    label = if (selectedFilter == AvailabilityFilter.ALL) {
                        strings.homeFilterAllTitles
                    } else {
                        selectedFilter.localized(
                            strings
                        )
                    },
                    selected = selectedFilter != AvailabilityFilter.ALL,
                    icon = Icons.Filled.FilterList,
                    onClick = {
                        val next = options[(options.indexOf(selectedFilter) + 1) % options.size]
                        onSelectFilter(next)
                    }
                )
            }
        }
    }

    if (showCategoriesDialog) {
        CategoriesPickerDialog(
            mediaType = mediaType,
            selectedGenre = selectedGenre,
            onSelect = { genre ->
                showCategoriesDialog = false
                onSelectGenre(genre)
            },
            onDismiss = { showCategoriesDialog = false }
        )
    }
}

/** Netflix-style translucent category picker overlay for Movies and TV Shows. */
@Composable
private fun CategoriesPickerDialog(
    mediaType: MediaType?,
    selectedGenre: GenreFilterOption,
    onSelect: (GenreFilterOption) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val categories = remember(mediaType) { GenreFilterOption.forMediaType(mediaType) }
    val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val selectedFocusRequester = remember { FocusRequester() }
    val selectedIndex = remember(categories, selectedGenre.id) {
        categories.indexOfFirst { it.id == selectedGenre.id }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 2).coerceAtLeast(0))

    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { selectedFocusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(420.dp)
                .heightIn(max = 520.dp)
                .clip(dialogShape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogShape)
                .padding(22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.homeCategoriesTitle,
                    color = colors.white,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (mediaType == MediaType.MOVIE) strings.navMovies else strings.navShows,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(categories, key = { _, g -> g.id }) { idx, genre ->
                    val isSelected = genre.id == selectedGenre.id
                    var focused by remember { mutableStateOf(false) }
                    val itemShape = RoundedCornerShape(8.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (idx == selectedIndex) Modifier.focusRequester(selectedFocusRequester) else Modifier
                            )
                            .clip(itemShape)
                            .background(
                                when {
                                    focused -> colors.white
                                    isSelected -> colors.surfaceElevated
                                    else -> Color.Transparent
                                }
                            )
                            .then(
                                if (isSelected && !focused) {
                                    Modifier.border(1.dp, colors.badgeBorder, itemShape)
                                } else {
                                    Modifier
                                }
                            )
                            .onFocusChanged { focused = it.isFocused || it.hasFocus }
                            .clickable { onSelect(genre) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = genre.localizedLabel(strings),
                            color = if (focused) colors.deepBlack else colors.white,
                            fontSize = 15.sp,
                            fontWeight = if (isSelected || focused) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = if (focused) colors.deepBlack else colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Re-provides the platform [BringIntoViewSpec] for horizontal rows nested in the Home list. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WithBringIntoViewSpec(spec: BringIntoViewSpec?, content: @Composable () -> Unit) {
    if (spec == null) {
        content()
    } else {
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
    }
}
