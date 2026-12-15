package com.seerflix.tv.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.theme.CardPresentationStyle
import com.seerflix.tv.ui.theme.SeerflixUiSpec
import com.seerflix.tv.ui.theme.Top10Style

internal const val VIDEO_ASPECT_RATIO = 16f / 9f
internal const val POSTER_HEIGHT_RATIO = 1.5f
internal val rankedLandscapeWidth = 232.dp
internal val rankedPosterWidth = 146.dp
internal val rankedPosterHeight = rankedPosterWidth * POSTER_HEIGHT_RATIO

internal fun posterWidth(preset: UiPreset): Dp = if (preset == UiPreset.DISNEY_PLUS) 142.dp else 136.dp

internal fun continueWatchingWidth(preset: UiPreset): Dp = if (preset == UiPreset.APPLE_TV) 228.dp else 212.dp

internal data class RowArtwork(val url: String?, val widthDp: Float, val heightDp: Float)

/** Startup and scroll prefetch must request the same image and size as the rendered card. */
internal fun rowArtwork(spec: SeerflixUiSpec, style: RowStyle, item: UnifiedMediaItem): RowArtwork {
    fun landscape(width: Dp) =
        RowArtwork(item.backdropUrl ?: item.posterUrl, width.value, width.value / VIDEO_ASPECT_RATIO)

    fun portrait(width: Dp, height: Dp = width * POSTER_HEIGHT_RATIO) =
        RowArtwork(item.posterUrl ?: item.backdropUrl, width.value, height.value)

    return when {
        style == RowStyle.CONTINUE_WATCHING -> landscape(continueWatchingWidth(spec.preset))
        style == RowStyle.TOP_10 -> when (spec.top10Style) {
            Top10Style.CORNER_PILL_BADGE -> landscape(rankedLandscapeWidth)
            Top10Style.SAPPHIRE_BADGE -> portrait(rankedPosterWidth, rankedPosterHeight)
            Top10Style.OUTLINED_NUMERAL -> portrait(TOP10_POSTER_WIDTH, TOP10_POSTER_HEIGHT)
        }
        spec.cardStyle == CardPresentationStyle.WIDESCREEN_16_9 -> landscape(WIDESCREEN_CARD_WIDTH)
        else -> portrait(posterWidth(spec.preset))
    }
}
