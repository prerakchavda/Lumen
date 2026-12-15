package com.seerflix.tv.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.ContinueWatchingCard
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.components.Top10PosterCard
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CatalogRowSection(
    row: CatalogRow,
    onItemFocus: (UnifiedMediaItem) -> Unit,
    onItemClick: (UnifiedMediaItem) -> Unit,
    onContinueWatchingOptions: (UnifiedMediaItem) -> Unit,
    onPosterOptions: (UnifiedMediaItem) -> Unit,
    restoreFocusKey: String? = null,
    restoreFocusRequester: FocusRequester? = null,
    onCardFocused: (String) -> Unit = {},
    rowBringIntoViewSpec: BringIntoViewSpec? = null,
    firstCardFocusRequester: FocusRequester? = null
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec

    @Suppress("UNUSED_PARAMETER")
    fun cardModifier(cardKey: String, index: Int): Modifier =
        focusRestoreModifier(cardKey, restoreFocusKey, restoreFocusRequester)
    val horizontalPad = spec.contentStartPaddingDp.dp
    // When the Home list prefetches this row ahead of a vertical scroll, compose a full screen
    // width of cards (default is 2), so the row doesn't compose 4-5 cards in the frame it scrolls in.
    val rowListState = rememberLazyListState(
        prefetchStrategy = remember { LazyListPrefetchStrategy(nestedPrefetchItemCount = ROW_NESTED_PREFETCH_COUNT) }
    )
    // The same title can legitimately be returned twice for a row (e.g. merged Jellyfin + Seerr
    // results); duplicate LazyRow keys crash with "Key ... was already used".
    val rowItems = remember(row.items) { row.items.distinctBy { it.id } }
    // Prefetch the next few off-screen cards in this row into Coil's memory cache after a short
    // debounce so fast D-pad Left/Right sweeps never contend with scroll frames on Main.
    val prefetchContext = androidx.compose.ui.platform.LocalContext.current
    val prefetchDensity = androidx.compose.ui.platform.LocalDensity.current.density
    LaunchedEffect(rowListState, rowItems, row.style, spec.preset) {
        if (rowItems.isEmpty()) return@LaunchedEffect
        snapshotFlow { rowListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collectLatest { lastVisibleIdx ->
                delay(80L)
                val start = (lastVisibleIdx + 1).coerceAtLeast(0)
                val end = (start + HORIZONTAL_PREFETCH_LOOKAHEAD).coerceAtMost(rowItems.size)
                withContext(Dispatchers.Default) {
                    for (i in start until end) {
                        prefetchRowCardArtwork(prefetchContext, prefetchDensity, spec, row.style, rowItems[i])
                    }
                }
            }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
    ) {
        val strings = AppStrings.current
        Text(
            text = localizedHomeRowTitle(row.id, row.title, strings),
            color = colors.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = horizontalPad, end = horizontalPad, bottom = 8.dp)
        )

        WithBringIntoViewSpec(rowBringIntoViewSpec) {
            LazyRow(
                state = rowListState,
                // Up/Down into a row you've visited lands on the card you left in it. The first row's
                // requester targets the row itself (not a card, whose node may be recycled), so
                // focusing it enters the row at its remembered card, or the first one.
                modifier = (
                    if (firstCardFocusRequester != null) {
                        Modifier.focusRequester(
                            firstCardFocusRequester
                        )
                    } else {
                        Modifier
                    }
                    )
                    .focusRestorer(),
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(if (spec.preset == UiPreset.APPLE_TV) 18.dp else 14.dp)
            ) {
                when (row.style) {
                    RowStyle.CONTINUE_WATCHING -> {
                        itemsIndexed(
                            items = rowItems,
                            key = { _, item -> "${row.id}_${item.id}" },
                            contentType = { _, _ -> "cw_card" }
                        ) { idx, item ->
                            val cardKey = "${row.id}_${item.id}"
                            ContinueWatchingCard(
                                item = item,
                                onFocus = {
                                    onCardFocused(cardKey)
                                    onItemFocus(item)
                                },
                                onClick = { onItemClick(item) },
                                onOptionsMenu = { onContinueWatchingOptions(item) },
                                modifier = cardModifier(cardKey, idx)
                            )
                        }
                    }
                    RowStyle.TOP_10 -> {
                        itemsIndexed(
                            items = rowItems,
                            key = { _, item -> "${row.id}_${item.id}" },
                            contentType = { _, _ -> "top10_card" }
                        ) { idx, item ->
                            val cardKey = "${row.id}_${item.id}"
                            Top10PosterCard(
                                rank = idx + 1,
                                item = item,
                                onFocus = {
                                    onCardFocused(cardKey)
                                    onItemFocus(item)
                                },
                                onClick = { onItemClick(item) },
                                onOptionsMenu = { onPosterOptions(item) },
                                modifier = cardModifier(cardKey, idx)
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = rowItems,
                            key = { _, item -> "${row.id}_${item.id}" },
                            contentType = { _, _ -> "poster_card" }
                        ) { idx, item ->
                            val cardKey = "${row.id}_${item.id}"
                            NetflixPosterCard(
                                item = item,
                                onFocus = {
                                    onCardFocused(cardKey)
                                    onItemFocus(item)
                                },
                                onClick = { onItemClick(item) },
                                onOptionsMenu = { onPosterOptions(item) },
                                modifier = cardModifier(cardKey, idx)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** ~one 1080p screen width of the narrowest (Netflix portrait) cards plus a partial one. */
internal const val ROW_NESTED_PREFETCH_COUNT = 7
private const val HORIZONTAL_PREFETCH_LOOKAHEAD = 5

/**
 * Pre-enqueues a row card's artwork into Coil's memory cache at the exact display-size pixel
 * dimensions [MediaCard] will request, so off-screen squares appear instantly when scrolled in.
 */
internal fun prefetchRowCardArtwork(
    context: android.content.Context,
    density: Float,
    spec: com.seerflix.tv.ui.theme.SeerflixUiSpec,
    style: RowStyle,
    item: UnifiedMediaItem
) {
    val (url, widthDp, heightDp) = when (style) {
        RowStyle.CONTINUE_WATCHING -> {
            val w = if (spec.preset == UiPreset.APPLE_TV) 228f else 212f
            Triple(item.backdropUrl ?: item.posterUrl, w, w * 9f / 16f)
        }
        RowStyle.TOP_10 -> when (spec.top10Style) {
            com.seerflix.tv.ui.theme.Top10Style.CORNER_PILL_BADGE ->
                Triple(item.backdropUrl ?: item.posterUrl, 232f, 232f * 9f / 16f)
            com.seerflix.tv.ui.theme.Top10Style.SAPPHIRE_BADGE ->
                Triple(item.posterUrl ?: item.backdropUrl, 146f, 219f)
            com.seerflix.tv.ui.theme.Top10Style.OUTLINED_NUMERAL ->
                Triple(
                    item.posterUrl ?: item.backdropUrl,
                    com.seerflix.tv.ui.components.TOP10_POSTER_WIDTH.value,
                    com.seerflix.tv.ui.components.TOP10_POSTER_HEIGHT.value
                )
        }
        else -> {
            if (spec.cardStyle == com.seerflix.tv.ui.theme.CardPresentationStyle.WIDESCREEN_16_9) {
                val w = com.seerflix.tv.ui.components.WIDESCREEN_CARD_WIDTH.value
                Triple(item.backdropUrl ?: item.posterUrl, w, w * 9f / 16f)
            } else {
                val w = if (spec.preset == UiPreset.DISNEY_PLUS) 142f else 136f
                Triple(item.posterUrl ?: item.backdropUrl, w, w * 1.5f)
            }
        }
    }
    com.seerflix.tv.ui.components.prefetchSizedImage(
        context = context,
        url = url,
        widthPx = kotlin.math.round(widthDp * density).toInt().coerceAtLeast(1),
        heightPx = kotlin.math.round(heightDp * density).toInt().coerceAtLeast(1)
    )
}
