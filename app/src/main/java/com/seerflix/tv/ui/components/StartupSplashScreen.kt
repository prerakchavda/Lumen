package com.seerflix.tv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.ui.theme.LocalAccessibilityPrefs
import com.seerflix.tv.ui.theme.SeerflixTokens

/**
 * Cinema-style animated splash screen shown during cold launch while [AppStartupPreloader] warms
 * DataStore, Coil, the library index, Home rows, and first-screen artwork in the background.
 *
 * All per-frame values are read exclusively inside [Canvas] and [graphicsLayer] so the intro
 * holds a locked 60 fps on low-end TV sticks with zero Compose recompositions.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun StartupSplashScreen(
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val accent = colors.accent
    val reduceMotion = LocalAccessibilityPrefs.current.reduceMotion

    val introProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            introProgress.snapTo(1f)
        } else {
            introProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = SPLASH_INTRO_ANIM_MS, easing = FastOutSlowInEasing)
            )
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "splashPulse")
    val shimmerPhase = if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    } else {
        pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "splashShimmer"
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusProperties { canFocus = false },
        contentAlignment = Alignment.Center
    ) {
        // Ambient radial cinema light bloom + subtle horizontal light flare.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val p = introProgress.value
            val cx = size.width / 2f
            val cy = size.height / 2f

            // Expanding soft glow behind the wordmark.
            val glowProgress = (p / 0.75f).coerceIn(0f, 1f)
            val glowRadius = (size.minDimension * (0.28f + 0.42f * glowProgress)).coerceAtLeast(1f)
            val glowAlpha = 0.28f * glowProgress
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to accent.copy(alpha = glowAlpha),
                        0.45f to accent.copy(alpha = glowAlpha * 0.35f),
                        1.0f to Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = Offset(cx, cy)
            )

            // Cinema aperture light-beam sweep across the center during the reveal.
            if (!reduceMotion && p > 0.05f && p < 0.92f) {
                val beamPhase = ((p - 0.05f) / 0.87f).coerceIn(0f, 1f)
                val beamAlpha = kotlin.math.sin(beamPhase * Math.PI).toFloat() * 0.32f
                val beamWidth = size.width * (0.25f + 0.55f * beamPhase)
                val beamHeight = 2.5.dp.toPx()
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            accent.copy(alpha = beamAlpha),
                            Color.White.copy(alpha = beamAlpha * 0.85f),
                            accent.copy(alpha = beamAlpha),
                            Color.Transparent
                        ),
                        startX = cx - beamWidth / 2f,
                        endX = cx + beamWidth / 2f
                    ),
                    topLeft = Offset(cx - beamWidth / 2f, cy + 36.dp.toPx()),
                    size = Size(beamWidth, beamHeight)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Wordmark: scale + alpha driven purely in graphicsLayer (0 recompositions).
            Text(
                text = "LUMEN",
                color = Color.White,
                fontSize = 54.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 12.sp,
                modifier = Modifier.graphicsLayer {
                    val p = introProgress.value
                    val textP = ((p - 0.08f) / 0.58f).coerceIn(0f, 1f)
                    alpha = textP
                    val s = 0.88f + 0.12f * textP
                    scaleX = s
                    scaleY = s
                }
            )

            Spacer(Modifier.height(22.dp))

            // Sleek accent progress rail beneath the wordmark.
            Canvas(
                modifier = Modifier
                    .width(148.dp)
                    .height(3.dp)
                    .graphicsLayer {
                        val p = introProgress.value
                        alpha = ((p - 0.25f) / 0.45f).coerceIn(0f, 1f)
                    }
            ) {
                val r = CornerRadius(size.height / 2f, size.height / 2f)
                // Subtle track
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    cornerRadius = r
                )
                // Moving luminous highlight pill
                val barWidth = size.width * 0.42f
                val travel = size.width + barWidth
                val left = shimmerPhase.value * travel - barWidth
                val clampedLeft = left.coerceIn(0f, size.width)
                val clampedRight = (left + barWidth).coerceIn(0f, size.width)
                val visibleWidth = (clampedRight - clampedLeft).coerceAtLeast(0f)
                if (visibleWidth > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.15f),
                                accent,
                                Color.White.copy(alpha = 0.85f),
                                accent,
                                accent.copy(alpha = 0.15f)
                            ),
                            startX = left,
                            endX = left + barWidth
                        ),
                        topLeft = Offset(clampedLeft, 0f),
                        size = Size(visibleWidth, size.height),
                        cornerRadius = r
                    )
                }
            }
        }
    }
}

/** Duration of the splash reveal choreography (matches the ~1.4-1.6s preload window). */
internal const val SPLASH_INTRO_ANIM_MS = 1350
internal const val SPLASH_MIN_DISPLAY_MS = 1400L
internal const val SPLASH_FADE_OUT_MS = 260
