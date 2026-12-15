package com.seerflix.tv.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import kotlinx.coroutines.delay

@Composable
internal fun ChannelsSideSheet(
    channels: List<com.seerflix.tv.core.model.LiveTvChannel>,
    currentChannelId: String?,
    recentChannelIds: List<String> = emptyList(),
    onSelectChannel: (com.seerflix.tv.core.model.LiveTvChannel) -> Unit,
    onClose: () -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    // All / Favorites / Recent, like a TiviMate channel-group switch.
    var filter by rememberSaveable { mutableStateOf(com.seerflix.tv.core.model.LiveTvFilter.ALL) }
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000L)
            value = System.currentTimeMillis()
        }
    }
    val shown = remember(channels, filter, recentChannelIds, nowMs) {
        val base = when (filter) {
            com.seerflix.tv.core.model.LiveTvFilter.RECENT ->
                com.seerflix.tv.core.data.LiveTvEpgHelper.recentChannels(channels, recentChannelIds)
            else -> channels.filter { filter.matches(it, recentChannelIds) }
        }
        base.map { ch ->
            val (cur, nxt) = com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(ch, nowMs)
            ch.copy(currentProgram = cur, nextProgram = nxt)
        }
    }
    val activeIdx = remember(shown, currentChannelId) {
        shown.indexOfFirst { it.id == currentChannelId }.coerceAtLeast(0)
    }
    val activeFocusRequester = remember { FocusRequester() }
    val closeFocusRequester = remember { FocusRequester() }
    val timeFmt = com.seerflix.tv.feature.home.rememberLiveTvClockFormatter(strings.languageCode)

    val channelListState = rememberLazyListState()
    LaunchedEffect(Unit) {
        if (shown.isNotEmpty()) runCatching { channelListState.scrollToItem(activeIdx) }
        delay(FOCUS_SETTLE_MS)
        if (shown.isNotEmpty()) {
            runCatching { activeFocusRequester.requestFocus() }
        } else {
            runCatching { closeFocusRequester.requestFocus() }
        }
    }

    PlayerSideSheet(
        title = strings.playerChannelsTitle,
        subtitle = channels.firstOrNull { it.id == currentChannelId }?.let { ch ->
            listOfNotNull(ch.number, ch.name).joinToString("  ")
        },
        icon = Icons.Filled.LiveTv,
        onClose = onClose,
        closeFocusRequester = closeFocusRequester,
        scrollable = false
    ) {
        val filters = buildList {
            add(com.seerflix.tv.core.model.LiveTvFilter.ALL to strings.liveFilterAll)
            if (channels.any {
                    it.isFavorite
                }
            ) {
                add(com.seerflix.tv.core.model.LiveTvFilter.FAVORITES to strings.liveFilterFavorites)
            }
            if (recentChannelIds.isNotEmpty()) {
                add(
                    com.seerflix.tv.core.model.LiveTvFilter.RECENT to strings.liveFilterRecent
                )
            }
        }
        if (filters.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                filters.forEach { (f, label) ->
                    var chipFocused by remember { mutableStateOf(false) }
                    val selected = filter == f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                when {
                                    chipFocused -> colors.white
                                    selected -> colors.accent
                                    else -> colors.surface
                                }
                            )
                            .onFocusChanged { chipFocused = it.isFocused }
                            .clickable { filter = f }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            label,
                            color = if (chipFocused) colors.deepBlack else colors.white,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            Text(
                if (channels.isEmpty()) strings.liveNoChannels else strings.liveFilterEmpty,
                color = colors.textSecondary,
                fontSize = 14.sp
            )
        } else {
            LazyColumn(
                state = channelListState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(shown.size, key = { idx -> shown[idx].id }) { idx ->
                    val ch = shown[idx]
                    ChannelSheetRow(
                        channel = ch,
                        isCurrent = ch.id == currentChannelId,
                        nowMs = nowMs,
                        timeFmt = timeFmt,
                        onClick = { onSelectChannel(ch) },
                        modifier = if (idx == activeIdx) Modifier.focusRequester(activeFocusRequester) else Modifier
                    )
                }
            }
        }
    }
}

/** One channel of the in-player list: number, logo, what's on with progress, and what's next. */
@Composable
private fun ChannelSheetRow(
    channel: com.seerflix.tv.core.model.LiveTvChannel,
    isCurrent: Boolean,
    nowMs: Long,
    timeFmt: java.time.format.DateTimeFormatter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val corner = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    val cur = channel.currentProgram
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(corner)
            .background(
                when {
                    focused -> colors.surfaceElevated
                    isCurrent -> colors.surfaceElevated.copy(alpha = 0.7f)
                    else -> colors.surface
                }
            )
            .then(
                if (focused) {
                    Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                } else if (isCurrent) {
                    Modifier.border(1.dp, colors.accent.copy(alpha = 0.6f), corner)
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = channel.number.orEmpty(),
            color = colors.accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            modifier = Modifier.width(36.dp)
        )
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 32.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center
        ) {
            com.seerflix.tv.ui.components.SizedAsyncImage(
                url = channel.logoUrl,
                contentDescription = null,
                width = 44.dp,
                height = 28.dp,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.size(width = 44.dp, height = 28.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (channel.isFavorite) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = Color(0xFFFFB300),
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = channel.name,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = cur?.title ?: strings.liveStream,
                color = colors.white,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (cur != null && cur.endMs > cur.startMs) {
                com.seerflix.tv.feature.home.LiveProgressBar(
                    fraction = cur.progressFraction(nowMs),
                    color = colors.accent,
                    modifier = Modifier.fillMaxWidth(0.85f),
                    height = 3.dp
                )
            }
            if (focused) {
                channel.nextProgram?.let { nxt ->
                    val at = if (nxt.startMs > 0L) {
                        timeFmt.format(
                            java.time.Instant.ofEpochMilli(nxt.startMs)
                        )
                    } else {
                        nxt.timeRangeLabel
                    }
                    Text(
                        strings.liveNextAt.format(nxt.title, at),
                        color = colors.textMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * TiviMate-style info banner: logo, number and name, what's on with time left and progress,
 * what's next, and the previous channel. [embedded] draws it without its own glass card (inside
 * the OSD, which already has a scrim).
 */
@Composable
internal fun LiveChannelBanner(
    channel: com.seerflix.tv.core.model.LiveTvChannel,
    previousChannel: com.seerflix.tv.core.model.LiveTvChannel?,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    liveScores: Map<String, com.seerflix.tv.core.data.LiveGame> = emptyMap()
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            delay(15_000L)
            value = System.currentTimeMillis()
        }
    }
    val timeFmt = com.seerflix.tv.feature.home.rememberLiveTvClockFormatter(strings.languageCode)
    val (cur, next) = remember(channel, nowMs / MS_PER_MINUTE) {
        com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(channel, nowMs)
    }
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .then(
                if (embedded) {
                    Modifier.padding(bottom = 6.dp)
                } else {
                    Modifier
                        .clip(shape)
                        .background(Color(0xE6101010))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                }
            )
    ) {
        Box(
            modifier = Modifier
                .size(width = 112.dp, height = 72.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            com.seerflix.tv.ui.components.SizedAsyncImage(
                url = channel.logoUrl,
                contentDescription = channel.name,
                width = 96.dp,
                height = 60.dp,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.size(width = 96.dp, height = 60.dp)
            )
        }
        Spacer(Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!channel.number.isNullOrBlank()) {
                    Text(channel.number, color = colors.accent, fontSize = 18.sp, fontWeight = FontWeight.Black)
                }
                Text(
                    channel.name,
                    color = colors.white,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (channel.isFavorite) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = Color(0xFFFFB300),
                        modifier = Modifier.size(15.dp)
                    )
                }
                val score = cur?.id?.let { liveScores[it] }
                if (score != null) {
                    com.seerflix.tv.ui.components.LiveScoreChip(score, fontSize = 14.sp)
                } else if (cur?.isLive == true) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFE53935))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            strings.liveBadgeLive,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
            Text(
                text = listOfNotNull(cur?.title ?: strings.liveStream, cur?.episodeTitle ?: cur?.seasonEpisodeLabel)
                    .joinToString("  ·  "),
                color = colors.white,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (cur != null && cur.startMs > 0L && cur.endMs > cur.startMs) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        timeFmt.format(java.time.Instant.ofEpochMilli(cur.startMs)),
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    com.seerflix.tv.feature.home.LiveProgressBar(
                        fraction = cur.progressFraction(nowMs),
                        color = colors.accent,
                        modifier = Modifier.weight(1f),
                        height = 4.dp
                    )
                    Text(
                        timeFmt.format(java.time.Instant.ofEpochMilli(cur.endMs)),
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        strings.liveMinutesLeft.format(
                            ((cur.endMs - nowMs + MS_PER_MINUTE - 1) / MS_PER_MINUTE).toInt().coerceAtLeast(0)
                        ),
                        color = colors.matchGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            val nextLine = next?.let { nxt ->
                val at = if (nxt.startMs > 0L) {
                    timeFmt.format(
                        java.time.Instant.ofEpochMilli(nxt.startMs)
                    )
                } else {
                    nxt.timeRangeLabel
                }
                strings.liveNextAt.format(nxt.title, at)
            }
            val prevLine = previousChannel?.let { prev ->
                "${strings.playerPreviousChannel}: ${listOfNotNull(prev.number, prev.name).joinToString(" ")}"
            }
            val footer = listOfNotNull(nextLine, prevLine).joinToString("     ")
            if (footer.isNotBlank()) {
                Text(footer, color = colors.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(18.dp))
        Text(
            timeFmt.format(java.time.Instant.ofEpochMilli(nowMs)),
            color = colors.white,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
