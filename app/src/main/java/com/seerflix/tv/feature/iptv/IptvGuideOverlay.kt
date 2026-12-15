package com.seerflix.tv.feature.iptv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/**
 * Transparent in-player EPG timeline overlay sliding over full-screen video without leaving playback.
 * Top ~34% stays clear over the live stream; bottom ~66% renders a translucent glass channel x programme
 * timeline with live progress bars, catch-up archive support, and a collapsible left Groups pane.
 */
private const val OVERLAY_DP_PER_MINUTE = 4.0f
private val OVERLAY_CHANNEL_COLUMN = 216.dp
private val OVERLAY_ROW_HEIGHT = 54.dp

@Composable
internal fun TransparentEpgOverlay(
    state: IptvPlayerState,
    onRequestGuide: (Long) -> Unit,
    onSelectChannel: (Int) -> Unit,
    onPlayCatchup: (IptvPlayable, IptvProgramme) -> Unit,
    onSelectGroup: (IptvCategory?) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var showGroups by remember { mutableStateOf(false) }
    BackHandler(enabled = showGroups) { showGroups = false }
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / MS_PER_SECOND) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowSec = System.currentTimeMillis() / MS_PER_SECOND
        }
    }
    val windowStart = remember { guideWindowStart(System.currentTimeMillis()) }
    val windowEnd = windowStart + GUIDE_SPAN_MIN * SECONDS_PER_MINUTE
    val timeScroll = rememberScrollState()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (state.index - 2).coerceAtLeast(0))
    val initialFocus = remember { FocusRequester() }
    val groupsFocus = remember { FocusRequester() }
    val density = LocalDensity.current

    var focused by remember(state.queue) {
        mutableStateOf<Pair<IptvPlayable, IptvProgramme?>?>(
            state.current?.let {
                it to state.programmes.firstOrNull { p -> p.isOnAir(nowSec) }
            }
        )
    }

    LaunchedEffect(state.queue, showGroups) {
        if (!showGroups && state.queue.isNotEmpty()) {
            val target = state.index.coerceAtLeast(0)
            if (listState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                listState.scrollToItem((target - 2).coerceAtLeast(0))
            }
        }
        delay(FOCUS_SETTLE_MS)
        if (showGroups) {
            runCatching { groupsFocus.requestFocus() }
        } else {
            runCatching { initialFocus.requestFocus() }
        }
    }

    val activeChannel = focused?.first ?: state.current ?: state.queue.firstOrNull()
    val activeShows = activeChannel?.let { state.guideEpg[it.id] }.orEmpty()
    val activeProgramme = focused?.second ?: activeShows.firstOrNull { it.isOnAir(nowSec) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.28f to Color(0x2E060A12),
                    0.38f to Color(0x88070B14),
                    1.0f to Color(0xB8070B14)
                )
            )
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.66f)
                .background(TiviPalette.epgOverlayBg)
                .border(1.dp, TiviPalette.hairlineStrong)
        ) {
            // Optional left Groups column inside the translucent EPG overlay.
            if (showGroups && state.liveGroups.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .width(220.dp)
                        .fillMaxHeight()
                        .background(TiviPalette.railBg.copy(alpha = 0.90f))
                        .padding(vertical = 14.dp)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                                showGroups = false
                                true
                            } else {
                                false
                            }
                        }
                ) {
                    Text(
                        "GROUPS",
                        color = colors.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        item(key = "__epg_all__") {
                            val selected = state.activeGroupId == null
                            ListRow(
                                selected = selected,
                                modifier = if (selected) Modifier.focusRequester(groupsFocus) else Modifier,
                                onClick = {
                                    onSelectGroup(null)
                                    showGroups = false
                                },
                                verticalPadding = 8.dp
                            ) { isFocused ->
                                Text(
                                    "All Channels",
                                    color = if (isFocused ||
                                        selected
                                    ) {
                                        TiviPalette.textPrimary
                                    } else {
                                        TiviPalette.textSecondary
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        items(state.liveGroups, key = { it.id }) { cat ->
                            val selected = state.activeGroupId == cat.id
                            ListRow(
                                selected = selected,
                                modifier = if (selected) Modifier.focusRequester(groupsFocus) else Modifier,
                                onClick = {
                                    onSelectGroup(cat)
                                    showGroups = false
                                },
                                verticalPadding = 8.dp
                            ) { isFocused ->
                                Text(
                                    cat.name,
                                    color = if (isFocused ||
                                        selected
                                    ) {
                                        TiviPalette.textPrimary
                                    } else {
                                        TiviPalette.textSecondary
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TiviPalette.hairlineStrong))
            }

            // Main translucent EPG header + time ruler + channel rows.
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                // Focused programme summary header bar.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TiviPalette.epgOverlayHeader)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    if (activeChannel != null) {
                        ChannelLogo(activeChannel.imageUrl, size = 34.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (activeChannel.channelNumber > 0) {
                                    Text(
                                        "#${activeChannel.channelNumber}",
                                        color = colors.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    activeChannel.title,
                                    color = TiviPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "·",
                                    color = TiviPalette.textMuted,
                                    fontSize = 12.sp
                                )
                                Text(
                                    activeProgramme?.title ?: S.iptvGuideNoInfo,
                                    color = TiviPalette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            if (activeProgramme != null) {
                                Spacer(Modifier.height(3.dp))
                                val onAir = activeProgramme.isOnAir(nowSec)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        timeRange(activeProgramme),
                                        color = if (onAir) colors.accent else TiviPalette.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (onAir) {
                                        remainingLabel(activeProgramme.endEpochSec, nowSec)?.let { rem ->
                                            TechBadge(text = rem, textColor = TiviPalette.textSecondary)
                                        }
                                        ProgressBar(
                                            activeProgramme.progress(nowSec),
                                            Modifier.width(110.dp),
                                            track = Color.White.copy(alpha = 0.16f),
                                            height = 3.dp
                                        )
                                    } else {
                                        TechBadge(
                                            text = if (activeProgramme.endEpochSec <= nowSec) {
                                                if (activeChannel.hasArchive) S.iptvCatchup else S.iptvLater
                                            } else {
                                                S.iptvLater
                                            },
                                            textColor = if (activeProgramme.endEpochSec <= nowSec &&
                                                activeChannel.hasArchive
                                            ) {
                                                colors.accent
                                            } else {
                                                TiviPalette.textSecondary
                                            }
                                        )
                                    }
                                    activeProgramme.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                        Text(
                                            desc,
                                            color = TiviPalette.textMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        LiveClock(fontSize = 17.sp)
                        Text(
                            if (state.liveGroups.isNotEmpty()) {
                                "◀ Groups · OK Watch · Back Close"
                            } else {
                                "OK Watch · Back Close"
                            },
                            color = TiviPalette.textMuted,
                            fontSize = 10.sp
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))

                // Synced time ruler bar.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .background(TiviPalette.epgOverlayHeader.copy(alpha = 0.78f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.width(OVERLAY_CHANNEL_COLUMN).padding(horizontal = 12.dp)
                    ) {
                        if (state.liveGroups.isNotEmpty() && !showGroups) {
                            Icon(
                                Icons.Filled.ChevronLeft,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                        }
                        Text(
                            (state.activeGroupName ?: S.iptvToday).uppercase(),
                            color = colors.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clipToBounds()
                            .horizontalScroll(timeScroll, enabled = false)
                    ) {
                        Box(
                            modifier = Modifier.width(
                                (GUIDE_SPAN_MIN * OVERLAY_DP_PER_MINUTE).dp
                            ).fillMaxHeight()
                        ) {
                            val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
                            for (slot in 0 until GUIDE_SPAN_MIN / GUIDE_SLOT_MINUTES) {
                                val x = (slot * 30 * OVERLAY_DP_PER_MINUTE).dp
                                Box(
                                    modifier = Modifier
                                        .offset(x = x)
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(TiviPalette.hairline)
                                )
                                Text(
                                    fmt.format(Date((windowStart + slot * GUIDE_SLOT_SECONDS) * MS_PER_SECOND)),
                                    color = TiviPalette.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.offset(x = x + 6.dp, y = 5.dp)
                                )
                            }
                            // Now marker dot on the ruler.
                            val nowX = ((nowSec - windowStart) / 60f * OVERLAY_DP_PER_MINUTE).dp
                            Box(
                                modifier = Modifier
                                    .offset(x = nowX - 3.dp, y = 9.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent)
                            )
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))

                // Channel x Programme timeline rows.
                val focusTargetIndex = state.index.coerceIn(0, (state.queue.size - 1).coerceAtLeast(0))
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .focusGroup()
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.key == Key.DirectionLeft &&
                                timeScroll.value <= 4 &&
                                state.liveGroups.isNotEmpty() &&
                                !showGroups
                            ) {
                                showGroups = true
                                true
                            } else {
                                false
                            }
                        },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    itemsIndexed(state.queue, key = { _, ch -> ch.id }) { index, channel ->
                        LaunchedEffect(channel.id, nowSec / SECONDS_PER_MINUTE) {
                            delay(200)
                            onRequestGuide(channel.id)
                        }
                        val playing = index == state.index
                        val rowFocused = focused?.first?.id == channel.id
                        val fav = IptvRepository.favoriteKey(IptvSection.LIVE, channel.id) in state.favorites
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(OVERLAY_ROW_HEIGHT)
                                .padding(vertical = 2.dp)
                        ) {
                            // Channel cell.
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .width(OVERLAY_CHANNEL_COLUMN - 8.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        when {
                                            rowFocused -> TiviPalette.epgBlockFocused
                                            playing -> colors.accent.copy(alpha = 0.22f)
                                            else -> TiviPalette.epgBlockFuture
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        when {
                                            rowFocused -> colors.accent.copy(alpha = 0.75f)
                                            playing -> colors.accent.copy(alpha = 0.45f)
                                            else -> TiviPalette.hairline
                                        },
                                        RoundedCornerShape(6.dp)
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(if (rowFocused || playing) colors.accent else Color.Transparent)
                                )
                                Spacer(Modifier.width(6.dp))
                                if (channel.channelNumber > 0) {
                                    Text(
                                        channel.channelNumber.toString(),
                                        color = if (rowFocused || playing) colors.accent else TiviPalette.textMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.width(30.dp)
                                    )
                                }
                                ChannelLogo(channel.imageUrl, size = 30.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    channel.title,
                                    color = if (rowFocused ||
                                        playing
                                    ) {
                                        TiviPalette.textPrimary
                                    } else {
                                        TiviPalette.textSecondary
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = if (rowFocused || playing) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (channel.hasArchive) {
                                    Icon(
                                        Icons.Filled.History,
                                        contentDescription = S.iptvCatchup,
                                        tint = TiviPalette.textMuted,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                if (fav) {
                                    Icon(
                                        Icons.Filled.Star,
                                        contentDescription = S.iptvFavorite,
                                        tint = TiviPalette.gold,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            // Timeline programmes cell.
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clipToBounds()
                                    .horizontalScroll(timeScroll)
                            ) {
                                Box(
                                    modifier = Modifier.width(
                                        (GUIDE_SPAN_MIN * OVERLAY_DP_PER_MINUTE).dp
                                    ).fillMaxHeight()
                                ) {
                                    val shows = state.guideEpg[channel.id]?.filter {
                                        it.endEpochSec > windowStart && it.startEpochSec < windowEnd
                                    }
                                    if (shows.isNullOrEmpty()) {
                                        val x = with(density) { timeScroll.value.toDp() }
                                        val visible =
                                            with(density) { timeScroll.viewportSize.toDp() }.takeIf { it > 0.dp }
                                                ?: 420.dp
                                        OverlayGuideBlock(
                                            title = if (shows == null) S.iptvLoadingGuide else S.iptvGuideNoInfo,
                                            subtitle = null,
                                            onAir = playing,
                                            past = false,
                                            archived = false,
                                            progress = null,
                                            modifier = Modifier
                                                .offset(x = x)
                                                .width(visible)
                                                .then(
                                                    if (index == focusTargetIndex) {
                                                        Modifier.focusRequester(
                                                            initialFocus
                                                        )
                                                    } else {
                                                        Modifier
                                                    }
                                                ),
                                            onFocus = { focused = channel to null },
                                            onClick = {
                                                if (playing) onDismiss() else onSelectChannel(index)
                                            },
                                            onLongClick = { onToggleFavorite(channel.id) }
                                        )
                                    } else {
                                        val firstOnAir = shows.indexOfFirst { it.isOnAir(nowSec) }.coerceAtLeast(0)
                                        shows.forEachIndexed { i, p ->
                                            val start = maxOf(p.startEpochSec, windowStart)
                                            val end = minOf(p.endEpochSec, windowEnd)
                                            val x = ((start - windowStart) / 60f * OVERLAY_DP_PER_MINUTE).dp
                                            val w = ((end - start) / 60f * OVERLAY_DP_PER_MINUTE).dp.coerceAtLeast(
                                                10.dp
                                            )
                                            val onAir = p.isOnAir(nowSec)
                                            val isPast = p.endEpochSec <= nowSec
                                            OverlayGuideBlock(
                                                title = p.title,
                                                subtitle = timeRange(p),
                                                onAir = onAir,
                                                past = isPast,
                                                archived = isPast && channel.hasArchive,
                                                progress = if (onAir) p.progress(nowSec) else null,
                                                modifier = Modifier
                                                    .offset(x = x)
                                                    .width(w)
                                                    .then(
                                                        if (index == focusTargetIndex && i == firstOnAir) {
                                                            Modifier.focusRequester(initialFocus)
                                                        } else {
                                                            Modifier
                                                        }
                                                    ),
                                                onFocus = { focused = channel to p },
                                                onClick = {
                                                    val now = System.currentTimeMillis() / MS_PER_SECOND
                                                    when {
                                                        p.endEpochSec <= now && channel.hasArchive -> onPlayCatchup(
                                                            channel,
                                                            p
                                                        )
                                                        playing && p.isOnAir(now) -> onDismiss()
                                                        else -> onSelectChannel(index)
                                                    }
                                                },
                                                onLongClick = { onToggleFavorite(channel.id) }
                                            )
                                        }
                                    }
                                    // Vertical accent "Now" line.
                                    Box(
                                        modifier = Modifier
                                            .offset(x = ((nowSec - windowStart) / 60f * OVERLAY_DP_PER_MINUTE).dp)
                                            .width(2.dp)
                                            .fillMaxHeight()
                                            .background(colors.accent.copy(alpha = 0.85f))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayGuideBlock(
    title: String,
    subtitle: String?,
    onAir: Boolean,
    past: Boolean,
    archived: Boolean,
    progress: Float?,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = 1.5.dp)
            .clip(shape)
            .background(
                when {
                    isFocused -> TiviPalette.epgBlockFocused
                    onAir -> TiviPalette.epgBlockOnAir
                    past -> TiviPalette.epgBlockPast
                    else -> TiviPalette.epgBlockFuture
                }
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> colors.accent
                    onAir -> colors.accent.copy(alpha = 0.30f)
                    else -> TiviPalette.hairline
                },
                shape = shape
            )
            .onFocusChanged {
                if (it.isFocused && !isFocused) onFocus()
                isFocused = it.isFocused
            }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (archived) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        tint = if (isFocused) colors.accent else TiviPalette.textMuted,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    title,
                    color = when {
                        isFocused -> TiviPalette.textPrimary
                        past -> TiviPalette.textMuted
                        onAir -> TiviPalette.textPrimary
                        else -> TiviPalette.textSecondary
                    },
                    fontSize = 12.sp,
                    fontWeight = if (onAir || isFocused) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            subtitle?.let {
                Text(
                    it,
                    color = if (isFocused) colors.accent else TiviPalette.textMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
        if (progress != null && progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.10f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .background(colors.accent)
                )
            }
        }
    }
}
