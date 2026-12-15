package com.seerflix.tv.feature.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.ui.theme.SeerflixTokens

@Composable
internal fun LiveBanner(
    number: Int,
    name: String,
    logoUrl: String?,
    programmes: List<com.seerflix.tv.core.iptv.IptvProgramme>,
    isFavorite: Boolean,
    techInfo: StreamTechInfo = StreamTechInfo(),
    hasRecents: Boolean = false
) {
    val colors = SeerflixTokens.colors
    val nowSec = System.currentTimeMillis() / MS_PER_SECOND
    val now = programmes.firstOrNull { it.startEpochSec <= nowSec && it.endEpochSec > nowSec }
    val next = programmes.firstOrNull { it.startEpochSec >= (now?.endEpochSec ?: nowSec) }
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 24.dp)
            .clip(shape)
            .background(TiviPalette.panelGlass)
            .border(1.dp, TiviPalette.hairlineStrong, shape)
            .padding(horizontal = 24.dp, vertical = 18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (number > 0) {
                    Text(
                        number.toString(),
                        color = colors.accent,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(Modifier.width(16.dp))
                }
                ChannelLogo(logoUrl, size = 60.dp)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            name,
                            color = TiviPalette.textPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isFavorite) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = S.iptvFavorite,
                                tint = TiviPalette.gold,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (now != null) {
                        Spacer(Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                now.title,
                                color = TiviPalette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(timeRange(now), color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            remainingLabel(now.endEpochSec, nowSec)?.let { rem ->
                                TechBadge(text = rem, textColor = TiviPalette.textSecondary)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        ProgressBar(
                            now.progress(nowSec),
                            Modifier.width(440.dp),
                            track = Color.White.copy(alpha = 0.14f),
                            height = 4.dp
                        )
                    }
                    if (next != null) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "${S.iptvNext}  ${timeRange(next)}  ·  ${next.title}",
                            color = TiviPalette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiveClock(fontSize = 22.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TechBadge(
                            text = "LIVE",
                            background = TiviPalette.liveRed.copy(alpha = 0.2f),
                            textColor = TiviPalette.textPrimary,
                            borderColor = TiviPalette.liveRed.copy(alpha = 0.55f),
                            leadingDot = TiviPalette.liveRed
                        )
                        techInfo.resolution?.let { TechBadge(text = it, textColor = TiviPalette.textPrimary) }
                        techInfo.fps?.let { TechBadge(text = it, textColor = TiviPalette.textSecondary) }
                        techInfo.audio?.let { TechBadge(text = it, textColor = TiviPalette.textSecondary) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
            Spacer(Modifier.height(8.dp))
            Text(
                buildString {
                    append("OK / ◀  Channels & EPG")
                    if (hasRecents) append("   ·   ▶  Recent Channels")
                    append("   ·   ▲ / ▼  Zap   ·   Guide / Menu  TV Guide & Options")
                },
                color = TiviPalette.textMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
internal fun VodOsd(
    title: String,
    subtitle: String?,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    hasNext: Boolean
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 24.dp)
            .clip(shape)
            .background(TiviPalette.panelGlass)
            .border(1.dp, TiviPalette.hairlineStrong, shape)
            .padding(horizontal = 24.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    color = TiviPalette.textPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                subtitle?.let {
                    Text(
                        it,
                        color = TiviPalette.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            LiveClock(fontSize = 18.sp)
        }
        Spacer(Modifier.height(12.dp))
        val progress = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
        ProgressBar(progress, Modifier.fillMaxWidth(), track = Color.White.copy(alpha = 0.16f), height = 5.dp)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                formatDuration(positionMs),
                color = TiviPalette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            Text(
                (if (isPlaying) "" else S.iptvPlayerPaused + " · ") +
                    S.iptvPlayerVodHint + if (hasNext) " · " + S.iptvPlayerNextEpisode else "",
                color = TiviPalette.textMuted,
                fontSize = 12.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (durationMs > 0) "-" + formatDuration(durationMs - positionMs) else "",
                color = TiviPalette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
