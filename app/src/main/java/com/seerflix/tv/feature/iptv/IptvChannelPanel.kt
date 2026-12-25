package com.seerflix.tv.feature.iptv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

/**
 * TiviMate-style translucent glass channel + group overlay over the live video stream.
 * Pressing Left from the channel list opens the Groups pane alongside it.
 */
@Composable
internal fun ChannelListPanel(
    state: IptvPlayerState,
    onRequestEpg: (Long) -> Unit,
    onSelectChannel: (Int) -> Unit,
    onSelectGroup: (IptvCategory?) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenEpg: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var showGroups by remember { mutableStateOf(false) }
    BackHandler(enabled = showGroups) { showGroups = false }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (state.index - 4).coerceAtLeast(0))
    val groupsListState = rememberLazyListState()
    val currentFocus = remember { FocusRequester() }
    val groupsFocus = remember { FocusRequester() }
    val activeGroupIndex = state.activeGroupId?.let { id -> state.liveGroups.indexOfFirst { it.id == id } } ?: -1
    val focusGroupItemIndex = if (activeGroupIndex >= 0) activeGroupIndex + 1 else 0
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / MS_PER_SECOND) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowSec = System.currentTimeMillis() / MS_PER_SECOND
        }
    }

    LaunchedEffect(state.queue, showGroups, focusGroupItemIndex) {
        if (showGroups && state.liveGroups.isNotEmpty()) {
            if (groupsListState.layoutInfo.visibleItemsInfo.none { it.index == focusGroupItemIndex }) {
                groupsListState.scrollToItem((focusGroupItemIndex - 2).coerceAtLeast(0))
            }
            delay(FOCUS_SETTLE_MS)
            runCatching { groupsFocus.requestFocus() }
        } else if (!showGroups && state.queue.isNotEmpty()) {
            val target = state.index.coerceAtLeast(0)
            if (listState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                listState.scrollToItem((target - 2).coerceAtLeast(0))
            }
            delay(FOCUS_SETTLE_MS)
            runCatching { currentFocus.requestFocus() }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxHeight()
            .background(
                Brush.horizontalGradient(
                    listOf(TiviPalette.panelBg, TiviPalette.panelGlass, Color.Transparent)
                )
            )
    ) {
        // Optional left Groups column inside the player overlay.
        if (showGroups && state.liveGroups.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .width(220.dp)
                    .fillMaxHeight()
                    .background(TiviPalette.railBg)
                    .padding(vertical = 20.dp)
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
                    state = groupsListState,
                    modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    item(key = "__all__") {
                        val selected = state.activeGroupId == null
                        ListRow(
                            selected = selected,
                            modifier = if (focusGroupItemIndex == 0) Modifier.focusRequester(groupsFocus) else Modifier,
                            onClick = {
                                onSelectGroup(null)
                                showGroups = false
                            },
                            verticalPadding = 8.dp
                        ) { focused ->
                            Text(
                                "All Channels",
                                color = if (focused || selected) TiviPalette.textPrimary else TiviPalette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    itemsIndexed(state.liveGroups, key = { _, cat -> cat.id }) { idx, cat ->
                        val selected = state.activeGroupId == cat.id
                        ListRow(
                            selected = selected,
                            modifier = if (focusGroupItemIndex == idx + 1) {
                                Modifier.focusRequester(groupsFocus)
                            } else {
                                Modifier
                            },
                            onClick = {
                                onSelectGroup(cat)
                                showGroups = false
                            },
                            verticalPadding = 8.dp
                        ) { focused ->
                            Text(
                                cat.name,
                                color = if (focused || selected) TiviPalette.textPrimary else TiviPalette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TiviPalette.hairlineStrong))
        }

        // Main glass channel list with live EPG titles and progress bars.
        Column(
            modifier = Modifier
                .width(460.dp)
                .fillMaxHeight()
                .background(TiviPalette.panelGlass)
                .padding(vertical = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                if (state.liveGroups.isNotEmpty() && !showGroups) {
                    Icon(
                        Icons.Filled.ChevronLeft,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                }
                Text(
                    state.activeGroupName ?: S.iptvSectionLive,
                    color = TiviPalette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TechBadge(text = "EPG", textColor = colors.accent, borderColor = colors.accent.copy(alpha = 0.45f))
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                TechBadge(text = state.queue.size.toString(), textColor = TiviPalette.textSecondary)
                Spacer(Modifier.width(10.dp))
                LiveClock(fontSize = 15.sp)
            }
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .focusGroup()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when {
                            event.key == Key.DirectionLeft && state.liveGroups.isNotEmpty() && !showGroups -> {
                                showGroups = true
                                true
                            }
                            event.key == Key.DirectionRight && !showGroups -> {
                                onOpenEpg()
                                true
                            }
                            else -> false
                        }
                    },
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                itemsIndexed(state.queue, key = { _, item -> item.id }) { index, item ->
                    val playing = index == state.index
                    val fav = IptvRepository.favoriteKey(IptvSection.LIVE, item.id) in state.favorites
                    val now = state.channelEpg[item.id]?.firstOrNull {
                        it.startEpochSec <= nowSec && it.endEpochSec > nowSec
                    }
                    LaunchedEffect(item.id, nowSec / SECONDS_PER_MINUTE) {
                        delay(200)
                        onRequestEpg(item.id)
                    }
                    ListRow(
                        selected = playing,
                        modifier = if (index == state.index.coerceAtLeast(0)) {
                            Modifier.focusRequester(
                                currentFocus
                            )
                        } else {
                            Modifier
                        },
                        onClick = { onSelectChannel(index) },
                        onLongClick = if (playing) onToggleFavorite else null,
                        verticalPadding = 7.dp
                    ) { focused ->
                        Text(
                            if (item.channelNumber > 0) item.channelNumber.toString() else "",
                            color = if (focused || playing) colors.accent else TiviPalette.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(38.dp)
                        )
                        ChannelLogo(item.imageUrl, size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = TiviPalette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (playing || focused) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (now != null) {
                                Text(
                                    now.title,
                                    color = TiviPalette.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                ProgressBar(
                                    now.progress(nowSec),
                                    Modifier.width(140.dp),
                                    track = Color.White.copy(alpha = 0.14f),
                                    height = 2.5.dp
                                )
                            }
                        }
                        if (fav) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = S.iptvFavorite,
                                tint = TiviPalette.gold,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TiviPalette.hairlineStrong))
    }
}
