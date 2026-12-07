package com.seerflix.tv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val TV_FOCUS_SCALE_SPRING = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 420f
)

/**
 * Animates focus scale entirely in the graphics-layer phase via a [Modifier.Node], so moving
 * D-pad focus across cards triggers ZERO Compose recompositions and spawns coroutines only on
 * the two cards whose focus actually changed (instead of keeping one animation observer per card).
 */
fun Modifier.tvFocusScale(
    focusedScale: Float,
    reduceMotion: Boolean,
    durationMillis: Int = 150,
    onFocusStateChanged: ((Boolean) -> Unit)? = null
): Modifier = this.then(
    TvFocusScaleElement(
        focusedScale = focusedScale,
        reduceMotion = reduceMotion,
        durationMillis = durationMillis,
        onFocusStateChanged = onFocusStateChanged
    )
)

private class TvFocusScaleElement(
    private val focusedScale: Float,
    private val reduceMotion: Boolean,
    private val durationMillis: Int,
    private val onFocusStateChanged: ((Boolean) -> Unit)?
) : ModifierNodeElement<TvFocusScaleNode>() {
    override fun create(): TvFocusScaleNode = TvFocusScaleNode(
        focusedScale = focusedScale,
        reduceMotion = reduceMotion,
        durationMillis = durationMillis,
        onFocusStateChanged = onFocusStateChanged
    )

    override fun update(node: TvFocusScaleNode) {
        val motionChanged = node.reduceMotion != reduceMotion || node.focusedScale != focusedScale
        node.focusedScale = focusedScale
        node.reduceMotion = reduceMotion
        node.durationMillis = durationMillis
        node.onFocusStateChanged = onFocusStateChanged
        if (motionChanged && node.isAttached) {
            node.syncTarget(animate = false)
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tvFocusScale"
        properties["focusedScale"] = focusedScale
        properties["reduceMotion"] = reduceMotion
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TvFocusScaleElement) return false
        return focusedScale == other.focusedScale &&
            reduceMotion == other.reduceMotion &&
            durationMillis == other.durationMillis &&
            onFocusStateChanged === other.onFocusStateChanged
    }

    override fun hashCode(): Int {
        var result = focusedScale.hashCode()
        result = 31 * result + reduceMotion.hashCode()
        result = 31 * result + durationMillis
        result = 31 * result + System.identityHashCode(onFocusStateChanged)
        return result
    }
}

private class TvFocusScaleNode(
    var focusedScale: Float,
    var reduceMotion: Boolean,
    var durationMillis: Int,
    var onFocusStateChanged: ((Boolean) -> Unit)?
) : Modifier.Node(), FocusEventModifierNode, LayoutModifierNode {
    private val scaleAnim = Animatable(1f)
    private var isFocusedNow: Boolean = false
    private var animJob: Job? = null

    fun syncTarget(animate: Boolean) {
        val target = if (isFocusedNow && !reduceMotion) focusedScale else 1f
        if (scaleAnim.targetValue == target && (!animate || scaleAnim.value == target)) return
        animJob?.cancel()
        animJob = coroutineScope.launch {
            if (!animate || reduceMotion || durationMillis <= 0) {
                scaleAnim.snapTo(target)
            } else {
                scaleAnim.animateTo(
                    targetValue = target,
                    animationSpec = if (durationMillis == 150) {
                        TV_FOCUS_SCALE_SPRING
                    } else {
                        tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)
                    }
                )
            }
        }
    }

    override fun onFocusEvent(focusState: FocusState) {
        val nowFocused = focusState.isFocused || focusState.hasFocus
        if (nowFocused == isFocusedNow) return
        isFocusedNow = nowFocused
        onFocusStateChanged?.invoke(nowFocused)
        syncTarget(animate = true)
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        isFocusedNow = false
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            val z = if (isFocusedNow || scaleAnim.value > 1.001f) 1f else 0f
            placeable.placeWithLayer(0, 0, zIndex = z) {
                val s = scaleAnim.value
                if (s != 1f) {
                    scaleX = s
                    scaleY = s
                }
            }
        }
    }
}

/**
 * Draws a rounded focus/idle border in the draw phase only by reading [focusedState] inside
 * [drawWithContent], avoiding card-wide recomposition and modifier-chain churn on D-pad moves.
 */
fun Modifier.tvFocusBorder(
    focusedState: State<Boolean>,
    cornerRadius: Dp,
    focusedWidth: Dp,
    focusedColor: Color,
    unfocusedWidth: Dp = 1.dp,
    unfocusedColor: Color = Color(0x22FFFFFF),
    alwaysFocused: Boolean = false
): Modifier = drawWithContent {
    drawContent()
    val isFocused = alwaysFocused || focusedState.value
    val widthPx = (if (isFocused) focusedWidth else unfocusedWidth).toPx()
    if (widthPx <= 0f) return@drawWithContent
    val color = if (isFocused) focusedColor else unfocusedColor
    if (color.alpha <= 0f) return@drawWithContent
    val half = widthPx / 2f
    val radiusPx = (cornerRadius.toPx() - half).coerceAtLeast(0f)
    drawRoundRect(
        color = color,
        topLeft = Offset(half, half),
        size = Size(size.width - widthPx, size.height - widthPx),
        cornerRadius = CornerRadius(radiusPx, radiusPx),
        style = Stroke(width = widthPx)
    )
}
