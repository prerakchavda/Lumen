package com.seerflix.tv.feature.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/**
 * TiviMate-inspired deep midnight slate & translucent glass tokens for the IPTV experience.
 * Uses Lumen's active [SeerflixTokens.colors.accent] for focus highlights and live indicators
 * so the IPTV hub feels cohesive with the user's chosen preset while keeping a sleek broadcast-TV aesthetic.
 */
internal object TiviPalette {
    val canvasTop = Color(0xFF0D1320)
    val canvasBottom = Color(0xFF070A11)
    val railBg = Color(0xF20A0F1A)
    val panelBg = Color(0xE6101726)
    val panelGlass = Color(0xD90E1522)
    val cardSurface = Color(0xFF131C2C)
    val cardElevated = Color(0xFF1A2538)
    val rowFocused = Color(0xFF21314A)
    val guideOnAir = Color(0xFF182438)
    val guidePast = Color(0xFF0E1522)
    val guideFuture = Color(0xFF131B2A)
    val epgOverlayBg = Color(0xCC090F1B)
    val epgOverlayHeader = Color(0xD90D1524)
    val epgBlockOnAir = Color(0xB818263C)
    val epgBlockPast = Color(0x990D1420)
    val epgBlockFuture = Color(0xA6131D2E)
    val epgBlockFocused = Color(0xE6223552)
    val hairline = Color(0x1AFFFFFF)
    val hairlineStrong = Color(0x30FFFFFF)
    val logoPlate = Color(0xFF182234)
    val textPrimary = Color(0xFFF3F6FC)
    val textSecondary = Color(0xFF9FB0C8)
    val textMuted = Color(0xFF6B7D96)
    val liveRed = Color(0xFFEF4444)
    val gold = Color(0xFFF5B82E)
    val badgeBg = Color(0x22FFFFFF)

    val canvasBrush: Brush
        get() = Brush.verticalGradient(listOf(canvasTop, canvasBottom))
}

/** Live wall clock shown in the top-right corner of the guide and player overlays. */
@Composable
internal fun LiveClock(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 18.sp,
    color: Color = TiviPalette.textPrimary
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val text = remember(nowMs / 60_000L) {
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(nowMs))
    }
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
    )
}

/** Compact broadcast-style badge (LIVE, 4K, 60 FPS, 5.1, Catch-up, remaining time). */
@Composable
internal fun TechBadge(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = TiviPalette.badgeBg,
    textColor: Color = TiviPalette.textPrimary,
    borderColor: Color = TiviPalette.hairline,
    leadingDot: Color? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(5.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        if (leadingDot != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(leadingDot)
            )
        }
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * TiviMate-style translucent right-side drawer for programme details, catch-up,
 * category options, and player menus.
 */
@Composable
internal fun SideDrawerDialog(
    onDismiss: () -> Unit,
    width: Dp = 440.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val accent = SeerflixTokens.colors.accent
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
        ) {
            Row(modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    accent.copy(alpha = 0.65f),
                                    TiviPalette.hairlineStrong,
                                    accent.copy(alpha = 0.25f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .width(width)
                        .fillMaxHeight()
                        .background(TiviPalette.panelBg)
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        }
    }
}

/** Formats remaining minutes of an on-air programme, e.g. "42m left". */
internal fun remainingLabel(endEpochSec: Long, nowSec: Long): String? {
    val mins = ((endEpochSec - nowSec) / 60L).coerceAtLeast(0L)
    if (mins <= 0L) return null
    val h = mins / 60L
    val m = mins % 60L
    return if (h > 0L) "${h}h ${m}m left" else "${m}m left"
}
