package com.seerflix.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * Horizontal gradient that runs from the logical start edge (left in LTR, right in RTL) to the
 * logical end edge, so text-backing scrims stay behind aligned hero/pause copy in RTL locales.
 */
@Composable
fun startToEndHorizontalGradient(vararg colorStops: Pair<Float, Color>): Brush {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    if (!isRtl) return Brush.horizontalGradient(colorStops = colorStops)
    val flipped = colorStops
        .map { (stop, color) -> (1f - stop).coerceIn(0f, 1f) to color }
        .sortedBy { it.first }
        .toTypedArray()
    return Brush.horizontalGradient(colorStops = flipped)
}

@Composable
fun startToEndHorizontalGradient(colors: List<Color>): Brush {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return Brush.horizontalGradient(colors = if (isRtl) colors.asReversed() else colors)
}
