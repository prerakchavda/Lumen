package com.seerflix.tv.feature.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.ChapterMarker
import com.seerflix.tv.core.model.TrickplayInfo
import com.seerflix.tv.core.player.TrickplayThumbnailLoader
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.VIDEO_ASPECT_RATIO
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import kotlinx.coroutines.delay

@Composable
internal fun ChaptersSideSheet(
    chapters: List<ChapterMarker>,
    trickplayInfo: TrickplayInfo?,
    trickplayLoader: TrickplayThumbnailLoader,
    positionMs: () -> Long,
    onJumpToChapter: (ChapterMarker) -> Unit,
    onClose: () -> Unit
) {
    val strings = AppStrings.current
    // Position is read through derivedStateOf so the sheet (and the screen around it) only
    // recomposes when playback crosses a chapter boundary, not on every position tick.
    val activeIdx by remember(chapters) {
        derivedStateOf { chapters.indexOfLast { it.startPositionMs <= positionMs() }.coerceAtLeast(0) }
    }
    // Focus the playing chapter once when the sheet opens; don't pull focus back while the
    // user is scrolling and playback moves into the next chapter.
    val initialIdx = remember(chapters) { activeIdx }
    val activeChapterFocusRequester = remember { FocusRequester() }
    val closeFocusRequester = remember { FocusRequester() }
    val chapterListState = rememberLazyListState()

    LaunchedEffect(chapters.size) {
        if (chapters.isNotEmpty()) runCatching { chapterListState.scrollToItem(initialIdx) }
        delay(FOCUS_SETTLE_MS)
        if (chapters.isNotEmpty()) {
            runCatching { activeChapterFocusRequester.requestFocus() }
        } else {
            runCatching { closeFocusRequester.requestFocus() }
        }
    }

    PlayerSideSheet(
        title = strings.playerChaptersCount.format(chapters.size),
        subtitle = chapters.getOrNull(activeIdx)?.name,
        icon = Icons.Filled.Bookmarks,
        onClose = onClose,
        closeFocusRequester = closeFocusRequester,
        scrollable = false
    ) {
        LazyColumn(
            state = chapterListState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(chapters.size, key = { idx -> "${chapters[idx].startPositionMs}_$idx" }) { idx ->
                val chapter = chapters[idx]
                val isCurrent = idx == activeIdx
                ChapterRow(
                    chapter = chapter,
                    trickplayInfo = trickplayInfo,
                    trickplayLoader = trickplayLoader,
                    selected = isCurrent,
                    onClick = { onJumpToChapter(chapter) },
                    modifier = if (idx == initialIdx) Modifier.focusRequester(activeChapterFocusRequester) else Modifier
                )
            }
        }
    }
}

/**
 * A chapter with its thumbnail: the server's chapter image when there is one, otherwise the
 * trickplay frame at the chapter's start, otherwise just the time and name.
 */
@Composable
private fun ChapterRow(
    chapter: ChapterMarker,
    trickplayInfo: TrickplayInfo?,
    trickplayLoader: TrickplayThumbnailLoader,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    val crop = remember(chapter.startPositionMs, trickplayInfo) {
        if (chapter.imageUrl == null) trickplayInfo?.cropForPosition(chapter.startPositionMs) else null
    }
    var trickplayFrame by remember(crop) { mutableStateOf(crop?.let(trickplayLoader::peek)) }
    LaunchedEffect(crop) {
        if (crop != null && trickplayFrame == null) trickplayFrame = trickplayLoader.load(crop)
    }
    val hasThumb = chapter.imageUrl != null || crop != null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(corner)
            .background(
                when {
                    focused -> colors.surfaceElevated
                    selected -> colors.surfaceElevated.copy(alpha = 0.7f)
                    else -> colors.surface
                }
            )
            .then(
                if (focused) {
                    Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                } else if (selected) {
                    Modifier.border(1.dp, colors.accent.copy(alpha = 0.6f), corner)
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasThumb) {
            Box(
                modifier = Modifier
                    .width(112.dp)
                    .aspectRatio(VIDEO_ASPECT_RATIO)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black)
            ) {
                if (chapter.imageUrl != null) {
                    com.seerflix.tv.ui.components.SizedAsyncImage(
                        url = chapter.imageUrl,
                        contentDescription = null,
                        width = 112.dp,
                        height = 63.dp,
                        modifier = Modifier.fillMaxSize(),
                        maxRequestWidthPx = 320
                    )
                } else {
                    trickplayFrame?.let { frame ->
                        Image(
                            bitmap = frame,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = chapter.name,
                color = colors.white,
                fontSize = 13.sp,
                fontWeight = if (focused || selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatMs(chapter.startPositionMs),
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Text(AppStrings.current.commonActive, color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}
