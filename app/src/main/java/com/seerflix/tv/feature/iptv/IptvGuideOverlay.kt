package com.seerflix.tv.feature.iptv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

private const val OVERLAY_HEIGHT_FRACTION = 0.66f
private const val SCRIM_STOP_TOP = 0.28f
private const val SCRIM_STOP_MID = 0.38f
private const val SCRIM_COLOR_TOP = 0x2E060A12
private const val SCRIM_COLOR_MID = 0x88070B14
private const val SCRIM_COLOR_BOTTOM = 0xB8070B14
private const val GROUPS_BG_ALPHA = 0.90f
private const val TRACK_ALPHA = 0.16f

internal data class EpgOverlayActions(
    val onRequestGuide: (Long) -> Unit,
    val onSelectChannel: (Int) -> Unit,
    val onPlayCatchup: (IptvPlayable, IptvProgramme) -> Unit,
    val onSelectGroup: (IptvCategory?) -> Unit,
    val onToggleFavorite: (Long) -> Unit,
    val onDismiss: () -> Unit
)

/**
 * Transparent in-player EPG timeline overlay sliding over full-screen video without leaving playback.
 * Delegates the timeline grid, scrolling, and D-pad Left handling to [IptvTimelineGrid].
 */
@Composable
internal fun TransparentEpgOverlay(
    state: IptvPlayerState,
    actions: EpgOverlayActions
) {
    var showGroups by remember { mutableStateOf(false) }
    BackHandler(enabled = showGroups) { showGroups = false }
    val (nowSec, windowStart) = rememberGuideClock()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (state.index - 2).coerceAtLeast(0))
    val groupsListState = rememberLazyListState()
    val initialFocus = remember { FocusRequester() }
    val groupsFocus = remember { FocusRequester() }
    val activeGroupIndex = state.activeGroupId?.let { id -> state.liveGroups.indexOfFirst { it.id == id } } ?: -1
    val focusGroupItemIndex = if (activeGroupIndex >= 0) activeGroupIndex + 1 else 0

    var focused by remember(state.queue) {
        mutableStateOf<Pair<IptvPlayable, IptvProgramme?>?>(
            state.current?.let { it to state.programmes.firstOrNull { p -> p.isOnAir(nowSec) } }
        )
    }

    OverlayFocusEffect(
        state = state,
        showGroups = showGroups,
        focusGroupItemIndex = focusGroupItemIndex,
        listStates = listState to groupsListState,
        requesters = initialFocus to groupsFocus
    )

    val byId = remember(state.queue) { state.queue.withIndex().associate { it.value.id to it } }
    val activeChannel = focused?.first ?: state.current ?: state.queue.firstOrNull()
    val activeProgramme = focused?.second
        ?: activeChannel?.let { state.guideEpg[it.id] }?.firstOrNull { it.isOnAir(nowSec) }
    val timelineChannels = remember(state.queue, state.favorites) {
        state.queue.map { ch ->
            TimelineChannel(
                id = ch.id,
                number = ch.channelNumber,
                name = ch.title,
                logoUrl = ch.imageUrl,
                hasArchive = ch.hasArchive,
                isFavorite = IptvRepository.favoriteKey(IptvSection.LIVE, ch.id) in state.favorites
            )
        }
    }

    val scrim = Brush.verticalGradient(
        0.0f to Color.Transparent,
        SCRIM_STOP_TOP to Color(SCRIM_COLOR_TOP),
        SCRIM_STOP_MID to Color(SCRIM_COLOR_MID),
        1.0f to Color(SCRIM_COLOR_BOTTOM)
    )
    Box(modifier = Modifier.fillMaxSize().background(scrim)) {
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .fillMaxHeight(OVERLAY_HEIGHT_FRACTION)
                .background(TiviPalette.epgOverlayBg)
                .border(1.dp, TiviPalette.hairlineStrong)
        ) {
            if (showGroups && state.liveGroups.isNotEmpty()) {
                OverlayGroupsPane(
                    pane = OverlayGroupsState(
                        groups = state.liveGroups,
                        activeGroupId = state.activeGroupId,
                        focusGroupItemIndex = focusGroupItemIndex,
                        listState = groupsListState,
                        groupsFocus = groupsFocus
                    ),
                    onSelectGroup = { cat ->
                        actions.onSelectGroup(cat)
                        showGroups = false
                    },
                    onCloseGroups = { showGroups = false }
                )
            }
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                OverlaySummaryHeader(
                    activeChannel = activeChannel,
                    activeProgramme = activeProgramme,
                    nowSec = nowSec,
                    hasGroups = state.liveGroups.isNotEmpty()
                )
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
                IptvTimelineGrid(
                    model = overlayTimelineModel(
                        state = state,
                        channels = timelineChannels,
                        focusedChannelId = activeChannel?.id,
                        clock = nowSec to windowStart,
                        showGroups = showGroups
                    ),
                    listState = listState,
                    initialFocus = initialFocus,
                    actions = overlayGridActions(state, byId, actions, { showGroups = true }) { id, p ->
                        byId[id]?.let { focused = it.value to p }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun OverlayFocusEffect(
    state: IptvPlayerState,
    showGroups: Boolean,
    focusGroupItemIndex: Int,
    listStates: Pair<
        androidx.compose.foundation.lazy.LazyListState,
        androidx.compose.foundation.lazy.LazyListState
        >,
    requesters: Pair<FocusRequester, FocusRequester>
) {
    val (listState, groupsListState) = listStates
    val (initialFocus, groupsFocus) = requesters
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
            runCatching { initialFocus.requestFocus() }
        }
    }
}

@Composable
private fun overlayTimelineModel(
    state: IptvPlayerState,
    channels: List<TimelineChannel>,
    focusedChannelId: Long?,
    clock: Pair<Long, Long>,
    showGroups: Boolean
): TimelineGridModel {
    val canOpenGroups = state.liveGroups.isNotEmpty() && !showGroups
    return TimelineGridModel(
        channels = channels,
        guideByChannel = state.guideEpg,
        nowSec = clock.first,
        windowStart = clock.second,
        focus = TimelineFocusState(
            focusedChannelId = focusedChannelId,
            playingChannelId = state.current?.id,
            focusTargetIndex = state.index.coerceIn(0, (state.queue.size - 1).coerceAtLeast(0)),
            canOpenGroups = canOpenGroups,
            showGroupsChevron = canOpenGroups,
            rulerLabel = (state.activeGroupName ?: S.iptvToday).uppercase()
        ),
        variant = TimelineVariant.OVERLAY
    )
}

private fun overlayGridActions(
    state: IptvPlayerState,
    byId: Map<Long, IndexedValue<IptvPlayable>>,
    actions: EpgOverlayActions,
    onRequestGroups: () -> Unit,
    onFocus: (Long, IptvProgramme?) -> Unit
): TimelineGridActions = TimelineGridActions(
    onRequestGuide = actions.onRequestGuide,
    onRequestGroups = onRequestGroups,
    onFocus = onFocus,
    onClickProgramme = { id, p ->
        val indexed = byId[id] ?: return@TimelineGridActions
        val playing = indexed.index == state.index
        val now = System.currentTimeMillis() / MS_PER_SECOND
        when {
            p != null && p.endEpochSec <= now && indexed.value.hasArchive ->
                actions.onPlayCatchup(indexed.value, p)
            playing && (p == null || p.isOnAir(now)) -> actions.onDismiss()
            else -> actions.onSelectChannel(indexed.index)
        }
    },
    onLongClickChannel = actions.onToggleFavorite
)

private data class OverlayGroupsState(
    val groups: List<IptvCategory>,
    val activeGroupId: String?,
    val focusGroupItemIndex: Int,
    val listState: androidx.compose.foundation.lazy.LazyListState,
    val groupsFocus: FocusRequester
)

@Composable
private fun OverlayGroupsPane(
    pane: OverlayGroupsState,
    onSelectGroup: (IptvCategory?) -> Unit,
    onCloseGroups: () -> Unit
) {
    val groups = pane.groups
    val activeGroupId = pane.activeGroupId
    val focusGroupItemIndex = pane.focusGroupItemIndex
    val listState = pane.listState
    val groupsFocus = pane.groupsFocus
    val colors = SeerflixTokens.colors
    Column(
        modifier = Modifier.width(220.dp).fillMaxHeight()
            .background(TiviPalette.railBg.copy(alpha = GROUPS_BG_ALPHA))
            .padding(vertical = 14.dp)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                    onCloseGroups()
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
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            item(key = "__epg_all__") {
                val selected = activeGroupId == null
                GroupOptionRow("All Channels", selected, focusGroupItemIndex == 0, groupsFocus) {
                    onSelectGroup(null)
                }
            }
            itemsIndexed(groups, key = { _, cat -> cat.id }) { idx, cat ->
                GroupOptionRow(cat.name, activeGroupId == cat.id, focusGroupItemIndex == idx + 1, groupsFocus) {
                    onSelectGroup(cat)
                }
            }
        }
    }
    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TiviPalette.hairlineStrong))
}

@Composable
private fun GroupOptionRow(
    label: String,
    selected: Boolean,
    requestFocus: Boolean,
    groupsFocus: FocusRequester,
    onClick: () -> Unit
) {
    ListRow(
        selected = selected,
        modifier = if (requestFocus) Modifier.focusRequester(groupsFocus) else Modifier,
        onClick = onClick,
        verticalPadding = 8.dp
    ) { isFocused ->
        Text(
            label,
            color = if (isFocused || selected) TiviPalette.textPrimary else TiviPalette.textSecondary,
            fontSize = 13.sp,
            fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OverlaySummaryHeader(
    activeChannel: IptvPlayable?,
    activeProgramme: IptvProgramme?,
    nowSec: Long,
    hasGroups: Boolean
) {
    val colors = SeerflixTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().background(TiviPalette.epgOverlayHeader)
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
                    Text("·", color = TiviPalette.textMuted, fontSize = 12.sp)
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
                    OverlayProgrammeMeta(activeChannel, activeProgramme, nowSec)
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LiveClock(fontSize = 17.sp)
            Text(
                if (hasGroups) "◀ Groups · OK Watch · Back Close" else "OK Watch · Back Close",
                color = TiviPalette.textMuted,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun OverlayProgrammeMeta(
    activeChannel: IptvPlayable,
    activeProgramme: IptvProgramme,
    nowSec: Long
) {
    val colors = SeerflixTokens.colors
    Spacer(Modifier.height(3.dp))
    val onAir = activeProgramme.isOnAir(nowSec)
    val isPastArchive = !onAir && activeProgramme.endEpochSec <= nowSec && activeChannel.hasArchive
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                track = Color.White.copy(alpha = TRACK_ALPHA),
                height = 3.dp
            )
        } else {
            TechBadge(
                text = if (isPastArchive) S.iptvCatchup else S.iptvLater,
                textColor = if (isPastArchive) colors.accent else TiviPalette.textSecondary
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
