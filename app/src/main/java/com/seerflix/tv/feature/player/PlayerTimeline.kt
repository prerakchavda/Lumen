package com.seerflix.tv.feature.player

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.ChapterMarker
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.model.TrickplayInfo
import com.seerflix.tv.core.player.FAST_SEEK_STEP_MS
import com.seerflix.tv.core.player.LiveRecovery
import com.seerflix.tv.core.player.MAX_SEEK_STEP_MS
import com.seerflix.tv.core.player.SEEK_STEP_MS
import com.seerflix.tv.core.player.SkipSegment
import com.seerflix.tv.core.player.SkipSegmentType
import com.seerflix.tv.core.player.TrickplayThumbnailLoader
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

/**
 * Seek bar + trickplay preview. Reads the playback position through lambdas so only this
 * composable recomposes on position ticks / scrub steps.
 */
@Composable
internal fun OsdSeekBar(
    positionMs: () -> Long,
    durationMs: () -> Long,
    scrubPreviewMs: () -> Long?,
    trickplayInfo: TrickplayInfo?,
    trickplayLoader: TrickplayThumbnailLoader,
    chapters: List<ChapterMarker>,
    skipSegments: List<SkipSegment> = emptyList(),
    onScrub: (Long) -> Unit,
    onScrubFinished: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val duration = durationMs()
    val previewTargetMs = scrubPreviewMs()

    // Warm the trickplay sheet for the current position as soon as the OSD shows, so the first
    // scrub step already has a thumbnail.
    LaunchedEffect(trickplayInfo) {
        trickplayInfo?.cropForPosition(positionMs())?.let(trickplayLoader::prefetch)
    }

    // Seekbar Trickplay Thumbnail Preview
    if (previewTargetMs != null && duration > 0L) {
        val crop = trickplayInfo?.cropForPosition(previewTargetMs)
        val frac = (previewTargetMs.toFloat() / duration.toFloat()).coerceIn(0.05f, 0.95f)
        Row(modifier = Modifier.fillMaxWidth()) {
            if (frac > 0.06f) {
                Spacer(Modifier.weight(frac))
            }
            TrickplayPreviewCard(
                positionMs = previewTargetMs,
                crop = crop,
                loader = trickplayLoader
            )
            if (1f - frac > 0.06f) {
                Spacer(Modifier.weight(1f - frac))
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    val totalFloat = duration.coerceAtLeast(1L).toFloat()
    val accent = colors.accent
    var focused by remember { mutableStateOf(false) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                val native = event.nativeKeyEvent
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (duration <= 0L) return@onKeyEvent false
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            // Accelerates while the key is held: 10 s, then 30 s, then 60 s steps.
                            val stepMs = when {
                                native.repeatCount < 5 -> SEEK_STEP_MS
                                native.repeatCount < 15 -> FAST_SEEK_STEP_MS
                                else -> MAX_SEEK_STEP_MS
                            }
                            val direction = if (native.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1L else 1L
                            val base = scrubPreviewMs() ?: positionMs()
                            onScrub((base + direction * stepMs).coerceIn(0L, duration))
                        } else if (native.action == KeyEvent.ACTION_UP) {
                            onScrubFinished()
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (scrubPreviewMs() != null) {
                            if (native.action == KeyEvent.ACTION_UP) onScrubFinished()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
            .focusable()
    ) {
        // Lightweight seek bar (replaces Material3 Slider, whose vertical-bar thumb and gapped
        // track rendered as stray bars over the video): track, progress, chapter ticks, and a
        // round thumb only while focused. Position is read here (draw phase) so playback ticks
        // only redraw the bar instead of recomposing it.
        val barPosMs = scrubPreviewMs() ?: positionMs()
        val frac = (barPosMs.toFloat() / totalFloat).coerceIn(0f, 1f)
        val trackHeight = if (focused) 6.dp.toPx() else 4.dp.toPx()
        val centerY = size.height / 2f
        val radius = trackHeight / 2f
        drawRoundRect(
            color = Color(0x55FFFFFF),
            topLeft = Offset(0f, centerY - radius),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(radius, radius)
        )
        if (frac > 0f) {
            drawRoundRect(
                color = accent,
                topLeft = Offset(0f, centerY - radius),
                size = Size(size.width * frac, trackHeight),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
        if (duration > 0L) {
            // Skippable segments as bands over the track: commercials in amber, the rest in white.
            skipSegments.forEach { segment ->
                val startX = size.width * ((segment.startTicks / TICKS_PER_MS).toFloat() / totalFloat).coerceIn(0f, 1f)
                val endX = size.width * ((segment.endTicks / TICKS_PER_MS).toFloat() / totalFloat).coerceIn(0f, 1f)
                if (endX - startX >= 1f) {
                    drawRect(
                        color = if (segment.type == SkipSegmentType.COMMERCIAL) {
                            Color(
                                0xCCFFB300
                            )
                        } else {
                            Color(0x73FFFFFF)
                        },
                        topLeft = Offset(startX, centerY - radius),
                        size = Size(endX - startX, trackHeight)
                    )
                }
            }
            chapters.forEach { ch ->
                if (ch.startPositionMs > 0L && ch.startPositionMs < duration) {
                    val x = size.width * (ch.startPositionMs.toFloat() / totalFloat)
                    drawLine(
                        color = Color.White.copy(alpha = 0.85f),
                        start = Offset(x, centerY - radius),
                        end = Offset(x, centerY + radius),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }
        if (focused) {
            drawCircle(color = Color.White, radius = 8.dp.toPx(), center = Offset(size.width * frac, centerY))
        }
    }
}

/** The time of day in the OSD's top corner, in the TV's 12 / 24-hour setting. */
@Composable
internal fun OsdClock() {
    val context = LocalContext.current
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            delay(MS_PER_MINUTE - System.currentTimeMillis() % MS_PER_MINUTE)
            value = System.currentTimeMillis()
        }
    }
    Text(
        text = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(nowMs)),
        color = SeerflixTokens.colors.white,
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
internal fun OsdTimeText(
    isLiveTv: Boolean,
    positionMs: () -> Long,
    durationMs: () -> Long,
    behindLiveMs: () -> Long? = { null },
    speed: Float = 1f
) {
    val colors = SeerflixTokens.colors
    // Minute precision: recomposes when the minute changes, not on every position tick.
    val remainingMinuteMs = if (isLiveTv) {
        0L
    } else {
        val left = durationMs() - positionMs()
        if (left > 0L) (left / MS_PER_MINUTE + 1) * MS_PER_MINUTE else 0L
    }
    val endsAt = com.seerflix.tv.ui.components.rememberEndsAtLabel(remainingMinuteMs, speed)
    // Timeshifted live TV shows how far behind live it is ("-1:23").
    val behind = if (isLiveTv) behindLiveMs()?.takeIf { it >= LiveRecovery.AT_LIVE_TOLERANCE_MS } else null
    Text(
        text = when {
            behind != null -> "-${formatMs(behind)}"
            isLiveTv -> AppStrings.current.playerLive
            else -> "${formatMs(positionMs())} / ${formatMs(durationMs())}" + (endsAt?.let { "  ·  $it" } ?: "")
        },
        color = if (isLiveTv && behind == null) colors.accent else colors.textSecondary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold
    )
}

internal enum class PlayerSheet {
    CAPTIONS,
    AUDIO,
    CHAPTERS,
    PLAYBACK,
    CHANNELS
}
