package com.seerflix.tv.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.seerflix.tv.core.data.UpcomingDateFormatter
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.JellyfinLibraryView
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.VIDEO_ASPECT_RATIO
import com.seerflix.tv.ui.components.tvFocusBorder
import com.seerflix.tv.ui.theme.NavLayoutStyle
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing

@Composable
internal fun CollectionsHubContent(
    collections: List<CollectionSummary>,
    onOpenCollection: (CollectionSummary) -> Unit,
    firstCardFocusRequester: FocusRequester? = null
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val spec = SeerflixTokens.spec
    val topPadding = when (spec.navStyle) {
        NavLayoutStyle.TOP_GLASS_PILL -> 92.dp
        NavLayoutStyle.TOP_TEXT_TABS -> NETFLIX_TOP_TABS_HEIGHT + 12.dp
        else -> 28.dp
    }
    val cardCorner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)

    if (collections.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Filled.VideoLibrary,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(strings.homeNoCollections, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = strings.homeNoCollectionsHint,
                    color = colors.textSecondary,
                    fontSize = 14.sp
                )
            }
        }
        return
    }

    val rows = remember(collections) { collections.chunked(4) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 36.dp, end = 36.dp, top = topPadding, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item(key = "collections_header", contentType = "header") {
            Column {
                Text(
                    text = strings.navCollections,
                    color = colors.white,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.homeCollectionsSubtitle,
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            }
        }

        itemsIndexed(
            rows,
            key = { idx, chunk -> chunk.firstOrNull()?.id ?: idx },
            contentType = { _, _ -> "collection_row" }
        ) { rowIndex, chunk ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                chunk.forEachIndexed { colIndex, col ->
                    CollectionHubCard(
                        col = col,
                        cardCorner = cardCorner,
                        cornerRadiusDp = spec.cardCornerRadiusDp.dp,
                        onClick = { onOpenCollection(col) },
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (rowIndex == 0 && colIndex == 0 && firstCardFocusRequester != null) {
                                    Modifier.focusRequester(firstCardFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
                repeat(4 - chunk.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CollectionHubCard(
    col: CollectionSummary,
    cardCorner: RoundedCornerShape,
    cornerRadiusDp: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val focusRingWidth = focusRing(2.dp)
    val focusedState = remember { mutableStateOf(false) }
    val innerCorner = remember(spec.cardCornerRadiusDp) {
        RoundedCornerShape((spec.cardCornerRadiusDp - 2).coerceAtLeast(4).dp)
    }
    Column(
        modifier = modifier
            .clip(cardCorner)
            .background(colors.surface)
            .tvFocusBorder(
                focusedState = focusedState,
                cornerRadius = cornerRadiusDp,
                focusedWidth = focusRingWidth,
                focusedColor = colors.focusBorder,
                unfocusedWidth = 1.dp,
                unfocusedColor = colors.badgeBorder
            )
            .onFocusChanged { focusedState.value = it.isFocused || it.hasFocus }
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(VIDEO_ASPECT_RATIO)
                .clip(innerCorner)
                .background(colors.surfaceElevated)
        ) {
            SizedAsyncImage(
                url = col.backdropUrl ?: col.posterUrl,
                contentDescription = col.name,
                // ~quarter of the canvas width; exact size isn't needed for Crop.
                width = 240.dp,
                height = 135.dp,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.navBarBackground)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = UpcomingDateFormatter.collectionCompletionLabel(
                        col.ownedCount,
                        col.totalCount,
                        AppStrings.current
                    ),
                    color = colors.white,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = col.name,
            color = colors.white,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlaylistsRowSection(
    playlists: List<com.seerflix.tv.core.model.PlaylistSummary>,
    rowBringIntoViewSpec: BringIntoViewSpec?,
    onOpenPlaylist: (com.seerflix.tv.core.model.PlaylistSummary) -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val corner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)
    val horizontalPad = spec.contentStartPaddingDp.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
    ) {
        Text(
            text = strings.playlistsSectionTitle,
            color = colors.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = horizontalPad, end = horizontalPad, bottom = 8.dp)
        )
        WithBringIntoViewSpec(rowBringIntoViewSpec) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(playlists, key = { it.id }) { pl ->
                    var focused by remember { mutableStateOf(false) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .width(240.dp)
                            .clip(corner)
                            .background(if (focused) colors.surfaceElevated else colors.surface)
                            .border(
                                if (focused) 2.dp else 1.dp,
                                if (focused) colors.focusBorder else colors.badgeBorder,
                                corner
                            )
                            .onFocusChanged { focused = it.isFocused || it.hasFocus }
                            .clickable { onOpenPlaylist(pl) }
                            .padding(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.accent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                color = colors.white,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = strings.playlistItemCount.format(pl.itemCount),
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlaylistDetailsDialog(
    playlist: com.seerflix.tv.core.model.PlaylistSummary,
    isLoading: Boolean,
    onPlayItem: (UnifiedMediaItem) -> Unit,
    onPlayQueue: (List<com.seerflix.tv.core.player.QueueEntry>, Boolean) -> Unit,
    onRemoveItem: (entryId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val dialogCorner = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val closeFocusRequester = remember { FocusRequester() }
    val playableEntries = remember(playlist.items) {
        playlist.items.mapNotNull { item ->
            item.jellyfinId?.let { com.seerflix.tv.core.player.QueueEntry(itemId = it, title = item.title) }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { closeFocusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(680.dp)
                .clip(dialogCorner)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogCorner)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        color = colors.white,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = strings.playlistItemCount.format(playlist.items.size.coerceAtLeast(playlist.itemCount)),
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (playableEntries.isNotEmpty()) {
                        SmallTextButton(
                            text = strings.actionPlayAll,
                            isPrimary = true,
                            onClick = { onPlayQueue(playableEntries, false) }
                        )
                        SmallTextButton(
                            text = strings.actionShuffle,
                            isPrimary = false,
                            onClick = { onPlayQueue(playableEntries, true) }
                        )
                    }
                    var closeFocused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .focusRequester(closeFocusRequester)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (closeFocused) colors.secondaryButtonFocusedBg else colors.secondaryButtonBg)
                            .then(
                                if (closeFocused) {
                                    Modifier.border(
                                        focusRing(2.dp),
                                        colors.focusBorder,
                                        CircleShape
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .onFocusChanged { closeFocused = it.isFocused || it.hasFocus }
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = strings.commonClose,
                            tint = colors.white,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (isLoading && playlist.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent)
                }
            } else if (playlist.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Text(strings.playlistsEmpty, color = colors.textSecondary, fontSize = 14.sp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        playlist.items,
                        key = { idx, item -> "${item.playlistItemId ?: item.id}_$idx" }
                    ) { _, item ->
                        var rowFocused by remember { mutableStateOf(false) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (rowFocused) colors.surfaceElevated else colors.surface)
                                .border(
                                    if (rowFocused) 2.dp else 1.dp,
                                    if (rowFocused) colors.focusBorder else colors.badgeBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .onFocusChanged { rowFocused = it.isFocused || it.hasFocus }
                                .clickable { onPlayItem(item) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = colors.white,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = listOfNotNull(item.releaseYear, item.formattedRuntime).joinToString(" · ")
                                if (sub.isNotBlank()) {
                                    Text(sub, color = colors.textSecondary, fontSize = 11.sp)
                                }
                            }
                            item.playlistItemId?.takeIf { it.isNotBlank() }?.let { entryId ->
                                Spacer(Modifier.width(8.dp))
                                SmallIconAction(
                                    icon = Icons.Filled.DeleteOutline,
                                    label = strings.actionRemoveFromPlaylist,
                                    onClick = { onRemoveItem(entryId) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LibrariesPickerDialog(
    libraries: List<JellyfinLibraryView>,
    onSelectLibrary: (JellyfinLibraryView) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(libraries.isNotEmpty()) {
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(460.dp)
                .clip(dialogShape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogShape)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.librariesDialogTitle,
                color = colors.white,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            if (libraries.isEmpty()) {
                Text(strings.librariesEmpty, color = colors.textSecondary, fontSize = 14.sp)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(libraries, key = { _, lib -> lib.id }) { idx, lib ->
                        val icon = when (lib.collectionType?.lowercase()) {
                            "movies" -> Icons.Filled.Movie
                            "tvshows" -> Icons.Filled.Tv
                            else -> Icons.Filled.Folder
                        }
                        ContextActionRow(
                            icon = icon,
                            label = lib.displayName,
                            onClick = { onSelectLibrary(lib) },
                            modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CollectionDetailsDialog(
    collection: CollectionSummary,
    isLoading: Boolean,
    onPlayItem: (UnifiedMediaItem) -> Unit,
    onPlayQueue: (List<com.seerflix.tv.core.player.QueueEntry>, Boolean) -> Unit = { _, _ -> },
    onOpenItemDetails: (UnifiedMediaItem) -> Unit,
    onRequestItem: (UnifiedMediaItem) -> Unit,
    onRequestAllMissing: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val dialogCorner = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val buttonCorner = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
    val parts = remember(collection.items) { collection.items.distinctBy { it.id } }
    val playableEntries = remember(parts) {
        parts.mapNotNull { item ->
            item.jellyfinId?.let { com.seerflix.tv.core.player.QueueEntry(itemId = it, title = item.title) }
        }
    }
    val missingCount = remember(parts) {
        parts.count { !it.isPlayable && it.canRequestHd }
    }
    val closeFocusRequester = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        // Without an initial focus target the dialog opened with nothing focused.
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { closeFocusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(680.dp)
                .clip(dialogCorner)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogCorner)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = collection.name,
                        color = colors.white,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = UpcomingDateFormatter.collectionCompletionLabel(
                            collection.ownedCount,
                            collection.totalCount,
                            AppStrings.current
                        ),
                        color = colors.matchGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (playableEntries.size > 1) {
                        SmallTextButton(
                            text = strings.actionPlayAll,
                            isPrimary = true,
                            onClick = { onPlayQueue(playableEntries, false) }
                        )
                        SmallTextButton(
                            text = strings.actionShuffle,
                            isPrimary = false,
                            onClick = { onPlayQueue(playableEntries, true) }
                        )
                    }
                    if (missingCount > 0) {
                        var reqAllFocused by remember { mutableStateOf(false) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(buttonCorner)
                                .background(if (reqAllFocused) colors.accent else colors.accentDark)
                                .then(
                                    if (reqAllFocused) {
                                        Modifier.border(
                                            focusRing(2.dp),
                                            colors.focusBorder,
                                            buttonCorner
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .onFocusChanged { reqAllFocused = it.isFocused || it.hasFocus }
                                .clickable(onClick = onRequestAllMissing)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Filled.CloudDownload,
                                contentDescription = null,
                                tint = colors.white,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                strings.detailsRequestMissing.format(missingCount),
                                color = colors.white,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    var closeFocused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .focusRequester(closeFocusRequester)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (closeFocused) colors.secondaryButtonFocusedBg else colors.secondaryButtonBg)
                            .then(
                                if (closeFocused) {
                                    Modifier.border(
                                        focusRing(2.dp),
                                        colors.focusBorder,
                                        CircleShape
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .onFocusChanged { closeFocused = it.isFocused || it.hasFocus }
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = strings.commonClose,
                            tint = colors.white,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (collection.overview.isNotBlank()) {
                Text(
                    text = collection.overview,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isLoading && parts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.accent)
                }
            } else if (parts.isEmpty()) {
                // Load finished (or failed) with nothing to list: say so instead of a blank box.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.homeCollectionEmpty,
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(parts, key = { it.id }) { part ->
                        var rowFocused by remember { mutableStateOf(false) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (rowFocused) colors.surfaceElevated else colors.surface)
                                .then(
                                    if (rowFocused) {
                                        Modifier.border(
                                            focusRing(2.dp),
                                            colors.focusBorder,
                                            RoundedCornerShape(8.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .onFocusChanged { rowFocused = it.isFocused || it.hasFocus }
                                .clickable {
                                    when {
                                        part.isPlayable -> onPlayItem(part)
                                        part.canRequestHd -> onRequestItem(part)
                                        else -> onOpenItemDetails(part)
                                    }
                                }
                                .padding(10.dp)
                        ) {
                            SizedAsyncImage(
                                url = part.posterUrl ?: part.backdropUrl,
                                contentDescription = part.title,
                                width = 56.dp,
                                height = 84.dp,
                                modifier = Modifier
                                    .width(56.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.surfaceElevated)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = part.title,
                                    color = colors.white,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOfNotNull(
                                        part.releaseYear,
                                        when {
                                            part.isPlayable -> strings.commonInLibrary
                                            part.activeDownload != null -> part.activeDownload!!.label
                                            part.isUnreleased() -> strings.statusNotReleasedYet
                                            part.isTheatricalOnly -> strings.statusInTheaters
                                            part.overallAvailability == AvailabilityTier.PROCESSING ->
                                                strings.statusSearchingForDownload
                                            part.overallAvailability == AvailabilityTier.PENDING ->
                                                strings.commonRequested
                                            part.canRequestHd -> strings.homeMissingFromLibrary
                                            else -> null
                                        }
                                    ).joinToString(" • "),
                                    color = if (part.isPlayable) colors.matchGreen else colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            val actionLabel = when {
                                part.isPlayable -> strings.actionPlay
                                part.overallAvailability.isRequestedOrDownloading -> strings.commonRequested
                                part.canRequestHd -> "+ " + strings.actionRequestMore
                                else -> strings.homeDetails
                            }
                            Box(
                                modifier = Modifier
                                    .clip(buttonCorner)
                                    .background(
                                        when {
                                            part.isPlayable -> colors.primaryButtonBg
                                            part.canRequestHd -> colors.accent
                                            else -> colors.secondaryButtonBg
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = actionLabel,
                                    color = if (part.isPlayable) colors.primaryButtonFg else colors.white,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
