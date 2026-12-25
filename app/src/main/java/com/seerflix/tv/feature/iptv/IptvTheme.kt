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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.seerflix.tv.core.model.MINUTES_PER_HOUR
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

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
    val text = remember(nowMs / MS_PER_MINUTE) {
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
    val mins = ((endEpochSec - nowSec) / SECONDS_PER_MINUTE).coerceAtLeast(0L)
    if (mins <= 0L) return null
    val h = mins / MINUTES_PER_HOUR
    val m = mins % MINUTES_PER_HOUR
    return if (h > 0L) "${h}h ${m}m left" else "${m}m left"
}

/** Compact glass button for headers and hero bars. */
@Composable
internal fun SmallButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val emphasized = focused || primary
    val bgColor = when {
        focused && primary -> colors.accent
        focused -> TiviPalette.rowFocused
        primary -> colors.accent.copy(alpha = 0.24f)
        else -> TiviPalette.cardSurface
    }
    val borderColor = when {
        focused -> colors.accent
        primary -> colors.accent.copy(alpha = 0.55f)
        else -> TiviPalette.hairline
    }
    val contentColor = if (emphasized) TiviPalette.textPrimary else TiviPalette.textSecondary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(width = if (focused) 1.5.dp else 1.dp, color = borderColor, shape = shape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            label,
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
