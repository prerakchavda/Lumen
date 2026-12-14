package com.seerflix.tv.feature.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.input.key.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.HeroBillboard
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.TitleMetaLine
import com.seerflix.tv.ui.theme.SeerflixTokens
import okhttp3.OkHttpClient

/**
 * Isolated wrapper around [HeroBillboard] that collects [featuredStateFlow] locally so moving
 * D-pad focus between cards recomposes only the billboard, never the LazyColumn or any row.
 */
@Composable
internal fun HomeHeroSlot(
    featuredStateFlow: kotlinx.coroutines.flow.StateFlow<FeaturedHeroState>?,
    fallbackItem: UnifiedMediaItem?,
    fallbackPreviewStream: com.seerflix.tv.core.player.ResolvedPreviewStream?,
    fallbackIsMuted: Boolean,
    top10RankById: Map<String, Int>,
    primaryFocusRequester: FocusRequester,
    previewHttpClient: OkHttpClient?,
    onToggleMute: () -> Unit,
    onOpenCollection: (boxSetId: String, title: String, tmdbCollectionId: Int?) -> Unit,
    onPlayDirect: (String) -> Unit,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onToggleMyList: () -> Unit,
    onCardFocused: (String) -> Unit
) {
    val live = featuredStateFlow?.collectAsStateWithLifecycle()?.value
    val hero = live?.featuredItem ?: fallbackItem ?: return
    val previewStream = if (live != null) live.previewStream else fallbackPreviewStream
    val isMuted = live?.isPreviewMuted ?: fallbackIsMuted
    HeroBillboard(
        item = hero,
        top10Rank = top10RankById[hero.id],
        previewStream = previewStream,
        isMuted = isMuted,
        primaryFocusRequester = primaryFocusRequester,
        previewHttpClient = previewHttpClient,
        onToggleMute = onToggleMute,
        onPrimaryAction = {
            if (hero.boxSetId != null) {
                onOpenCollection(hero.boxSetId, hero.title, hero.collectionId)
            } else if (hero.isPlayable && hero.jellyfinId != null) {
                onPlayDirect(hero.jellyfinId)
            } else {
                onOpenDetails(hero)
            }
        },
        onMoreInfo = {
            if (hero.boxSetId != null) {
                onOpenCollection(hero.boxSetId, hero.title, hero.collectionId)
            } else {
                onOpenDetails(hero)
            }
        },
        onToggleMyList = onToggleMyList,
        // Remember the hero too, so Back from Details lands here (no card
        // requester matches this key, so restore falls back to the first row).
        modifier = Modifier.onFocusChanged { if (it.hasFocus) onCardFocused("hero_billboard") }
    )
}

/**
 * Isolated compact header overlay that observes both scroll state and [featuredStateFlow]
 * locally so scrolling or moving focus never recomposes [HomeMainCanvas].
 */
@Composable
internal fun HomeCompactHeaderOverlay(
    listState: LazyListState,
    hasHero: Boolean,
    heroScrollThresholdPx: Int,
    featuredStateFlow: kotlinx.coroutines.flow.StateFlow<FeaturedHeroState>?,
    fallbackFeaturedItem: UnifiedMediaItem?,
    topInset: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    val showCompactHeader by remember(listState, hasHero, heroScrollThresholdPx) {
        derivedStateOf {
            isHeroScrolledAway(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                hasHero = hasHero,
                thresholdPx = heroScrollThresholdPx
            )
        }
    }
    val liveItem = featuredStateFlow?.collectAsStateWithLifecycle()?.value?.featuredItem ?: fallbackFeaturedItem
    // Only bind/update the compact header item while visible so browsing the hero at the top
    // never triggers duplicate artwork decodes, and keep the subtree mounted once shown so
    // crossing the 40dp scroll threshold never tears down/recomposes mid-scroll.
    var lastShownItem by remember { mutableStateOf<UnifiedMediaItem?>(null) }
    val activeItem = if (showCompactHeader && liveItem != null) {
        liveItem
    } else {
        lastShownItem
    }
    SideEffect {
        if (showCompactHeader && liveItem != null && lastShownItem !== liveItem) {
            lastShownItem = liveItem
        }
    }
    val headerItem = activeItem ?: return
    val visible = showCompactHeader && liveItem != null
    val headerAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "compactHeaderAlpha"
    )
    CompactInfoHeader(
        item = headerItem,
        topInset = topInset,
        modifier = modifier.graphicsLayer {
            alpha = headerAlpha
            translationY = if (reduceMotion) 0f else (1f - headerAlpha) * -8f
        }
    )
}

/**
 * The banner, shrunk: title, one metadata line and a two-line synopsis of the focused title over a
 * faded backdrop. Not focusable — it only describes what is focused in the rows below.
 */
@Composable
private fun CompactInfoHeader(
    item: UnifiedMediaItem,
    topInset: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    // Covers the previous row's bottom while leaving clean clearance above the focused row's title.
    val height = topInset + COMPACT_HEADER_HEIGHT + 6.dp
    val bg = colors.background
    val horizontalScrim = com.seerflix.tv.ui.theme.startToEndHorizontalGradient(
        0.0f to bg,
        0.50f to bg,
        0.78f to bg.copy(alpha = 0.65f),
        1.0f to bg.copy(alpha = 0.15f)
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(bg)
    ) {
        SizedAsyncImage(
            url = item.backdropUrl ?: item.posterUrl,
            contentDescription = null,
            width = screenWidth * 0.55f,
            height = height,
            maxRequestWidthPx = 960,
            keepPreviousWhileLoading = true,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(screenWidth * 0.55f)
                .fillMaxHeight()
        )
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val bottom = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, bg),
                        startY = size.height * 0.55f,
                        endY = size.height
                    )
                    onDrawBehind {
                        drawRect(horizontalScrim)
                        drawRect(bottom)
                    }
                }
        )
        Column(
            modifier = Modifier
                .padding(start = spec.contentStartPaddingDp.dp, top = topInset + 14.dp)
                .fillMaxWidth(0.58f)
        ) {
            Text(
                text = item.title,
                color = colors.white,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            TitleMetaLine(item = item)
            if (item.overview.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = item.overview,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
