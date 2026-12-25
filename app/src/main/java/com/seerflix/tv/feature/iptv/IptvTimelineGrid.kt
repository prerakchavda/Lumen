package com.seerflix.tv.feature.iptv

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

private const val GUIDE_TICK_MS = 30_000L
private const val HUB_GUIDE_FETCH_DELAY_MS = 250L
private const val OVERLAY_GUIDE_FETCH_DELAY_MS = 200L
private const val HUB_DP_PER_MINUTE = 4.2f
private const val OVERLAY_DP_PER_MINUTE = 4.0f
private const val MIN_BLOCK_DP_HUB = 8f
private const val MIN_BLOCK_DP_OVERLAY = 10f
private const val PLACEHOLDER_WIDTH_DP = 420f
private const val SCROLL_MARGIN_DP = 24f
private const val RULER_HEADER_ALPHA = 0.78f
private const val ON_AIR_BORDER_ALPHA = 0.30f
private const val PROGRESS_TRACK_ALPHA = 0.10f
private const val NOW_LINE_ALPHA = 0.85f
private const val CHANNEL_ACCENT_ALPHA = 0.65f
private const val OVERLAY_CHANNEL_ACCENT_ALPHA = 0.75f
private const val PLAYING_FILL_ALPHA = 0.22f
private const val PLAYING_BORDER_ALPHA = 0.45f

private val HUB_CHANNEL_COL = 204.dp
private val OVERLAY_CHANNEL_COL = 216.dp
private val HUB_ROW_HEIGHT = 56.dp
private val OVERLAY_ROW_HEIGHT = 54.dp
private val HUB_RULER_HEIGHT = 28.dp
private val OVERLAY_RULER_HEIGHT = 26.dp

internal enum class TimelineVariant { HUB, OVERLAY }

@Immutable
internal data class TimelineChannel(
    val id: Long,
    val number: Int,
    val name: String,
    val logoUrl: String?,
    val hasArchive: Boolean,
    val isFavorite: Boolean
)

internal data class TimelineFocusState(
    val focusedChannelId: Long?,
    val playingChannelId: Long?,
    val focusTargetIndex: Int,
    val canOpenGroups: Boolean,
    val showGroupsChevron: Boolean,
    val rulerLabel: String
)

internal data class TimelineGridModel(
    val channels: List<TimelineChannel>,
    val guideByChannel: Map<Long, List<IptvProgramme>>,
    val nowSec: Long,
    val windowStart: Long,
    val focus: TimelineFocusState,
    val variant: TimelineVariant
)

internal data class TimelineGridActions(
    val onRequestGuide: (Long) -> Unit,
    val onRequestGroups: () -> Unit,
    val onFocus: (Long, IptvProgramme?) -> Unit,
    val onClickProgramme: (Long, IptvProgramme?) -> Unit,
    val onLongClickChannel: (Long) -> Unit
)

internal data class TimelineScrollBounds(
    val viewportWidthPx: Int,
    val totalWidthPx: Int,
    val marginPx: Int = 0
)

private data class TimelineBlockData(
    val title: String,
    val subtitle: String?,
    val onAir: Boolean,
    val past: Boolean,
    val archived: Boolean,
    val progress: Float?
)

private data class TimelineBlockActions(
    val onFocus: () -> Unit,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit
)

private data class TrackLayout(
    val rowIndex: Int,
    val channel: TimelineChannel,
    val programmes: List<IptvProgramme>?,
    val scrollOffsetPx: Int,
    val viewportWidthPx: Int,
    val dpPerMin: Float,
    val initialFocus: FocusRequester,
    val onEnsureVisible: (Int, Int) -> Unit
)

private data class BlockColors(
    val bg: Color,
    val border: Color,
    val title: Color,
    val subtitle: Color,
    val titleSize: androidx.compose.ui.unit.TextUnit,
    val subtitleSize: androidx.compose.ui.unit.TextUnit,
    val iconSize: Dp,
    val titleWeight: FontWeight,
    val borderWidth: Dp
)

private data class ChannelCellColors(
    val width: Dp,
    val bg: Color,
    val border: Color,
    val stripe: Color,
    val text: Color,
    val num: Color,
    val leadGap: Dp,
    val logoSize: Dp,
    val textSize: androidx.compose.ui.unit.TextUnit,
    val textWeight: FontWeight,
    val iconSize: Dp
)

private data class RulerMetrics(
    val fontSize: androidx.compose.ui.unit.TextUnit,
    val textY: Dp,
    val dotY: Dp,
    val dotSize: Dp
)

private data class BlockPalette(
    val focusedBg: Color,
    val onAirBg: Color,
    val pastBg: Color,
    val futureBg: Color,
    val titleSize: androidx.compose.ui.unit.TextUnit,
    val subtitleSize: androidx.compose.ui.unit.TextUnit,
    val iconSize: Dp
)

private data class ChannelDimensions(
    val width: Dp,
    val leadGap: Dp,
    val logoSize: Dp,
    val textSize: androidx.compose.ui.unit.TextUnit,
    val iconSize: Dp,
    val focusBorderAlpha: Float,
    val focusedBg: Color,
    val idleBg: Color
)

private object TimelineStyling {
    private val HUB_BLOCK = BlockPalette(
        TiviPalette.rowFocused,
        TiviPalette.guideOnAir,
        TiviPalette.guidePast,
        TiviPalette.guideFuture,
        13.sp,
        11.sp,
        12.dp
    )
    private val OVERLAY_BLOCK = BlockPalette(
        TiviPalette.epgBlockFocused,
        TiviPalette.epgBlockOnAir,
        TiviPalette.epgBlockPast,
        TiviPalette.epgBlockFuture,
        12.sp,
        10.sp,
        11.dp
    )
    private val HUB_CHANNEL = ChannelDimensions(
        HUB_CHANNEL_COL,
        7.dp,
        34.dp,
        13.sp,
        13.dp,
        CHANNEL_ACCENT_ALPHA,
        TiviPalette.rowFocused,
        TiviPalette.cardSurface
    )
    private val OVERLAY_CHANNEL = ChannelDimensions(
        OVERLAY_CHANNEL_COL - 8.dp,
        6.dp,
        30.dp,
        12.sp,
        12.dp,
        OVERLAY_CHANNEL_ACCENT_ALPHA,
        TiviPalette.epgBlockFocused,
        TiviPalette.epgBlockFuture
    )

    fun rulerMetrics(isHub: Boolean): RulerMetrics = RulerMetrics(
        fontSize = if (isHub) 11.sp else 10.sp,
        textY = if (isHub) 6.dp else 5.dp,
        dotY = if (isHub) 10.dp else 9.dp,
        dotSize = if (isHub) 8.dp else 7.dp
    )

    fun channelColors(
        rowFocused: Boolean,
        playing: Boolean,
        isHub: Boolean,
        accent: Color
    ): ChannelCellColors {
        val dims = if (isHub) HUB_CHANNEL else OVERLAY_CHANNEL
        val overlayPlaying = !isHub && playing
        val active = rowFocused || overlayPlaying
        val bg = when {
            rowFocused -> dims.focusedBg
            overlayPlaying -> accent.copy(alpha = PLAYING_FILL_ALPHA)
            else -> dims.idleBg
        }
        val border = when {
            rowFocused -> accent.copy(alpha = dims.focusBorderAlpha)
            overlayPlaying -> accent.copy(alpha = PLAYING_BORDER_ALPHA)
            else -> TiviPalette.hairline
        }
        return ChannelCellColors(
            width = dims.width,
            bg = bg,
            border = border,
            stripe = if (active) accent else Color.Transparent,
            text = if (active) TiviPalette.textPrimary else TiviPalette.textSecondary,
            num = if (active) accent else TiviPalette.textMuted,
            leadGap = dims.leadGap,
            logoSize = dims.logoSize,
            textSize = dims.textSize,
            textWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            iconSize = dims.iconSize
        )
    }

    fun blockColors(
        data: TimelineBlockData,
        isFocused: Boolean,
        isHub: Boolean,
        accent: Color
    ): BlockColors {
        val palette = if (isHub) HUB_BLOCK else OVERLAY_BLOCK
        val bg = when {
            isFocused -> palette.focusedBg
            data.onAir -> palette.onAirBg
            data.past -> palette.pastBg
            else -> palette.futureBg
        }
        val border = when {
            isFocused -> accent
            data.onAir -> accent.copy(alpha = ON_AIR_BORDER_ALPHA)
            else -> TiviPalette.hairline
        }
        val title = when {
            isFocused || data.onAir -> TiviPalette.textPrimary
            data.past -> TiviPalette.textMuted
            else -> TiviPalette.textSecondary
        }
        return BlockColors(
            bg = bg,
            border = border,
            title = title,
            subtitle = if (isFocused) accent else TiviPalette.textMuted,
            titleSize = palette.titleSize,
            subtitleSize = palette.subtitleSize,
            iconSize = palette.iconSize,
            titleWeight = if (data.onAir || isFocused) FontWeight.SemiBold else FontWeight.Normal,
            borderWidth = if (isFocused) 2.dp else 1.dp
        )
    }

    fun nowOffsetDp(model: TimelineGridModel, dpPerMin: Float): Dp? {
        val windowEnd = model.windowStart + GUIDE_SPAN_MIN * SECONDS_PER_MINUTE
        return if (model.nowSec in model.windowStart..windowEnd) {
            ((model.nowSec - model.windowStart) / SECONDS_PER_MINUTE.toFloat() * dpPerMin).dp
        } else {
            null
        }
    }

    fun programmeBounds(p: IptvProgramme, model: TimelineGridModel, dpPerMin: Float): Pair<Dp, Dp> {
        val isHub = model.variant == TimelineVariant.HUB
        val windowEnd = model.windowStart + GUIDE_SPAN_MIN * SECONDS_PER_MINUTE
        val minBlockDp = if (isHub) MIN_BLOCK_DP_HUB else MIN_BLOCK_DP_OVERLAY
        val start = maxOf(p.startEpochSec, model.windowStart)
        val end = minOf(p.endEpochSec, windowEnd)
        val x = ((start - model.windowStart) / SECONDS_PER_MINUTE.toFloat() * dpPerMin).dp
        val w = ((end - start) / SECONDS_PER_MINUTE.toFloat() * dpPerMin).dp.coerceAtLeast(minBlockDp.dp)
        return x to w
    }

    fun leftToGroupsModifier(enabled: Boolean, onRequestGroups: () -> Unit): Modifier =
        if (!enabled) {
            Modifier
        } else {
            Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onRequestGroups()
                    true
                } else {
                    false
                }
            }
        }
}

/** Computes a bounded horizontal offset that keeps a newly focused block visible. */
internal fun computeTimelineScrollOffset(
    currentOffsetPx: Int,
    bounds: TimelineScrollBounds,
    blockStartPx: Int,
    blockEndPx: Int
): Int {
    if (bounds.viewportWidthPx <= 0) return currentOffsetPx.coerceAtLeast(0)
    val maxOffset = (bounds.totalWidthPx - bounds.viewportWidthPx).coerceAtLeast(0)
    val target = when {
        blockStartPx < currentOffsetPx + bounds.marginPx -> blockStartPx - bounds.marginPx
        blockEndPx > currentOffsetPx + bounds.viewportWidthPx - bounds.marginPx ->
            (blockEndPx + bounds.marginPx - bounds.viewportWidthPx).coerceAtMost(blockStartPx - bounds.marginPx)
        else -> currentOffsetPx
    }
    return target.coerceIn(0, maxOffset)
}

/** Ticks every 30s and refreshes windowStart across half-hour boundaries so NowLine never drifts off. */
@Composable
internal fun rememberGuideClock(): Pair<Long, Long> {
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / MS_PER_SECOND) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(GUIDE_TICK_MS)
            nowSec = System.currentTimeMillis() / MS_PER_SECOND
        }
    }
    val windowStart = remember(nowSec / GUIDE_SLOT_SECONDS) { guideWindowStart(nowSec * MS_PER_SECOND) }
    return nowSec to windowStart
}

/**
 * Shared EPG timeline grid used by both [IptvGuide] and [TransparentEpgOverlay].
 * Uses a single offset state instead of attaching one shared ScrollState to every LazyColumn row.
 */
@Composable
internal fun IptvTimelineGrid(
    model: TimelineGridModel,
    listState: LazyListState,
    initialFocus: FocusRequester,
    actions: TimelineGridActions,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val isHub = model.variant == TimelineVariant.HUB
    val dpPerMin = if (isHub) HUB_DP_PER_MINUTE else OVERLAY_DP_PER_MINUTE
    val totalWidthPx = with(density) { (GUIDE_SPAN_MIN * dpPerMin).dp.roundToPx() }
    val marginPx = with(density) { SCROLL_MARGIN_DP.dp.roundToPx() }
    val windowEnd = model.windowStart + GUIDE_SPAN_MIN * SECONDS_PER_MINUTE

    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var scrollOffsetPx by remember { mutableIntStateOf(0) }
    val animatedScrollPx by animateIntAsState(targetValue = scrollOffsetPx, label = "timelineScroll")
    var lastWindowStart by remember { mutableLongStateOf(model.windowStart) }

    LaunchedEffect(model.windowStart, viewportWidthPx) {
        if (model.windowStart != lastWindowStart) {
            val deltaSec = model.windowStart - lastWindowStart
            val deltaPx = (deltaSec / SECONDS_PER_MINUTE.toFloat() * dpPerMin * density.density).toInt()
            val maxOffset = (totalWidthPx - viewportWidthPx).coerceAtLeast(0)
            scrollOffsetPx = (scrollOffsetPx - deltaPx).coerceIn(0, maxOffset)
            lastWindowStart = model.windowStart
        }
    }

    val ensureVisible: (Int, Int) -> Unit = { startPx, endPx ->
        scrollOffsetPx = computeTimelineScrollOffset(
            currentOffsetPx = scrollOffsetPx,
            bounds = TimelineScrollBounds(viewportWidthPx, totalWidthPx, marginPx),
            blockStartPx = startPx,
            blockEndPx = endPx
        )
    }

    Column(modifier = modifier) {
        TimelineRulerHeader(model, animatedScrollPx, dpPerMin) { viewportWidthPx = it }
        if (!isHub) {
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        }
        val contentPadding = if (isHub) {
            PaddingValues(top = 3.dp, bottom = 24.dp)
        } else {
            PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        }
        val fetchDelay = if (isHub) HUB_GUIDE_FETCH_DELAY_MS else OVERLAY_GUIDE_FETCH_DELAY_MS
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
            contentPadding = contentPadding
        ) {
            itemsIndexed(model.channels, key = { _, ch -> ch.id }) { index, channel ->
                LaunchedEffect(channel.id, model.nowSec / SECONDS_PER_MINUTE) {
                    delay(fetchDelay)
                    actions.onRequestGuide(channel.id)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isHub) HUB_ROW_HEIGHT else OVERLAY_ROW_HEIGHT)
                        .padding(vertical = 2.dp)
                ) {
                    TimelineChannelCell(channel, model.focus, model.variant)
                    Spacer(Modifier.width(4.dp))
                    val track = TrackLayout(
                        rowIndex = index,
                        channel = channel,
                        programmes = model.guideByChannel[channel.id]?.filter {
                            it.endEpochSec > model.windowStart && it.startEpochSec < windowEnd
                        },
                        scrollOffsetPx = animatedScrollPx,
                        viewportWidthPx = viewportWidthPx,
                        dpPerMin = dpPerMin,
                        initialFocus = initialFocus,
                        onEnsureVisible = ensureVisible
                    )
                    TimelineProgrammeTrack(track, model, actions)
                }
            }
        }
    }
}

@Composable
private fun TimelineRulerHeader(
    model: TimelineGridModel,
    scrollOffsetPx: Int,
    dpPerMin: Float,
    onViewportMeasured: (Int) -> Unit
) {
    val colors = SeerflixTokens.colors
    val isHub = model.variant == TimelineVariant.HUB
    val channelWidth = if (isHub) HUB_CHANNEL_COL else OVERLAY_CHANNEL_COL
    val rulerMod = if (isHub) {
        val topShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
        Modifier.fillMaxWidth().height(HUB_RULER_HEIGHT).clip(topShape)
            .background(TiviPalette.panelBg).border(1.dp, TiviPalette.hairline, topShape)
    } else {
        Modifier.fillMaxWidth().height(OVERLAY_RULER_HEIGHT)
            .background(TiviPalette.epgOverlayHeader.copy(alpha = RULER_HEADER_ALPHA))
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = rulerMod) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.width(channelWidth).padding(horizontal = if (isHub) 10.dp else 12.dp)
        ) {
            if (model.focus.showGroupsChevron) {
                Icon(
                    Icons.Filled.ChevronLeft,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(if (isHub) 16.dp else 15.dp)
                )
                Spacer(Modifier.width(2.dp))
            }
            Text(
                model.focus.rulerLabel,
                color = colors.accent,
                fontSize = if (isHub) 11.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TimelineRulerTicks(model, scrollOffsetPx, dpPerMin, onViewportMeasured)
    }
}

@Composable
private fun RowScope.TimelineRulerTicks(
    model: TimelineGridModel,
    scrollOffsetPx: Int,
    dpPerMin: Float,
    onViewportMeasured: (Int) -> Unit
) {
    val colors = SeerflixTokens.colors
    val metrics = TimelineStyling.rulerMetrics(model.variant == TimelineVariant.HUB)
    Box(
        modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds()
            .onSizeChanged { onViewportMeasured(it.width) }
    ) {
        Box(
            modifier = Modifier
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .width((GUIDE_SPAN_MIN * dpPerMin).dp)
                .fillMaxHeight()
                .offset { IntOffset(-scrollOffsetPx, 0) }
        ) {
            val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
            for (slot in 0 until GUIDE_SPAN_MIN / GUIDE_SLOT_MINUTES) {
                val x = (slot * GUIDE_SLOT_MINUTES * dpPerMin).dp
                Box(Modifier.offset(x = x).width(1.dp).fillMaxHeight().background(TiviPalette.hairline))
                Text(
                    fmt.format(Date((model.windowStart + slot * GUIDE_SLOT_SECONDS) * MS_PER_SECOND)),
                    color = TiviPalette.textSecondary,
                    fontSize = metrics.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.offset(x = x + 6.dp, y = metrics.textY)
                )
            }
            TimelineStyling.nowOffsetDp(model, dpPerMin)?.let { nowX ->
                Box(
                    modifier = Modifier
                        .offset(x = nowX - 3.dp, y = metrics.dotY)
                        .size(metrics.dotSize)
                        .clip(CircleShape)
                        .background(colors.accent)
                )
            }
        }
    }
}

@Composable
private fun TimelineChannelCell(
    channel: TimelineChannel,
    focus: TimelineFocusState,
    variant: TimelineVariant
) {
    val colors = SeerflixTokens.colors
    val cell = TimelineStyling.channelColors(
        rowFocused = focus.focusedChannelId == channel.id,
        playing = focus.playingChannelId == channel.id,
        isHub = variant == TimelineVariant.HUB,
        accent = colors.accent
    )
    val shape = RoundedCornerShape(6.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.width(cell.width).fillMaxHeight().clip(shape)
            .background(cell.bg).border(1.dp, cell.border, shape)
    ) {
        Box(modifier = Modifier.width(3.dp).fillMaxHeight().background(cell.stripe))
        Spacer(Modifier.width(cell.leadGap))
        if (channel.number > 0) {
            Text(
                channel.number.toString(),
                color = cell.num,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(30.dp)
            )
        }
        ChannelLogo(channel.logoUrl, size = cell.logoSize)
        Spacer(Modifier.width(8.dp))
        Text(
            channel.name,
            color = cell.text,
            fontSize = cell.textSize,
            fontWeight = cell.textWeight,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (channel.hasArchive) {
            Icon(
                Icons.Filled.History,
                S.iptvCatchup,
                tint = TiviPalette.textMuted,
                modifier = Modifier.size(cell.iconSize)
            )
            Spacer(Modifier.width(4.dp))
        }
        if (channel.isFavorite) {
            Icon(Icons.Filled.Star, S.iptvFavorite, tint = TiviPalette.gold, modifier = Modifier.size(cell.iconSize))
        }
        Spacer(Modifier.width(6.dp))
    }
}

@Composable
private fun RowScope.TimelineProgrammeTrack(
    track: TrackLayout,
    model: TimelineGridModel,
    actions: TimelineGridActions
) {
    val colors = SeerflixTokens.colors
    val density = LocalDensity.current
    val leftToGroups = TimelineStyling.leftToGroupsModifier(model.focus.canOpenGroups, actions.onRequestGroups)

    Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
        Box(
            modifier = Modifier
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .width((GUIDE_SPAN_MIN * track.dpPerMin).dp)
                .fillMaxHeight()
                .offset { IntOffset(-track.scrollOffsetPx, 0) }
        ) {
            val programmes = track.programmes
            if (programmes.isNullOrEmpty()) {
                EmptyTrackBlock(track, model, density, leftToGroups, actions)
            } else {
                val firstOnAir = programmes.indexOfFirst { it.isOnAir(model.nowSec) }.coerceAtLeast(0)
                programmes.forEachIndexed { i, p ->
                    ProgrammeBlockItem(i, firstOnAir, p, track, Triple(model, leftToGroups, actions))
                }
            }
            TimelineStyling.nowOffsetDp(model, track.dpPerMin)?.let { nowX ->
                Box(
                    modifier = Modifier
                        .offset(x = nowX)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(colors.accent.copy(alpha = NOW_LINE_ALPHA))
                )
            }
        }
    }
}

@Composable
private fun EmptyTrackBlock(
    track: TrackLayout,
    model: TimelineGridModel,
    density: Density,
    leftToGroups: Modifier,
    actions: TimelineGridActions
) {
    val isHub = model.variant == TimelineVariant.HUB
    val x = with(density) { track.scrollOffsetPx.toDp() }
    val visible = with(density) { track.viewportWidthPx.toDp() }.takeIf { it > 0.dp } ?: PLACEHOLDER_WIDTH_DP.dp
    val focusMod = if (track.rowIndex == model.focus.focusTargetIndex) {
        Modifier.focusRequester(track.initialFocus)
    } else {
        Modifier
    }
    TimelineBlock(
        data = TimelineBlockData(
            title = if (track.programmes == null) S.iptvLoadingGuide else S.iptvGuideNoInfo,
            subtitle = null,
            onAir = !isHub && model.focus.playingChannelId == track.channel.id,
            past = false,
            archived = false,
            progress = null
        ),
        variant = model.variant,
        modifier = Modifier.offset(x = x).width(visible).then(leftToGroups).then(focusMod),
        actions = TimelineBlockActions(
            onFocus = { actions.onFocus(track.channel.id, null) },
            onClick = { actions.onClickProgramme(track.channel.id, null) },
            onLongClick = { actions.onLongClickChannel(track.channel.id) }
        )
    )
}

@Composable
private fun ProgrammeBlockItem(
    index: Int,
    firstOnAir: Int,
    programme: IptvProgramme,
    track: TrackLayout,
    env: Triple<TimelineGridModel, Modifier, TimelineGridActions>
) {
    val (model, leftToGroups, actions) = env
    val density = LocalDensity.current
    val (x, w) = TimelineStyling.programmeBounds(programme, model, track.dpPerMin)
    val startPx = with(density) { x.roundToPx() }
    val endPx = with(density) { (x + w).roundToPx() }
    val onAir = programme.isOnAir(model.nowSec)
    val isPast = programme.endEpochSec <= model.nowSec
    val focusReqMod = if (track.rowIndex == model.focus.focusTargetIndex && index == firstOnAir) {
        Modifier.focusRequester(track.initialFocus)
    } else {
        Modifier
    }
    TimelineBlock(
        data = TimelineBlockData(
            title = programme.title,
            subtitle = timeRange(programme),
            onAir = onAir,
            past = isPast,
            archived = isPast && track.channel.hasArchive,
            progress = if (onAir) programme.progress(model.nowSec) else null
        ),
        variant = model.variant,
        modifier = Modifier.offset(x = x).width(w)
            .then(if (index == 0) leftToGroups else Modifier)
            .then(focusReqMod),
        actions = TimelineBlockActions(
            onFocus = {
                track.onEnsureVisible(startPx, endPx)
                actions.onFocus(track.channel.id, programme)
            },
            onClick = { actions.onClickProgramme(track.channel.id, programme) },
            onLongClick = { actions.onLongClickChannel(track.channel.id) }
        )
    )
}

@Composable
private fun TimelineBlock(
    data: TimelineBlockData,
    variant: TimelineVariant,
    modifier: Modifier,
    actions: TimelineBlockActions
) {
    val colors = SeerflixTokens.colors
    var isFocused by remember { mutableStateOf(false) }
    val style = TimelineStyling.blockColors(data, isFocused, variant == TimelineVariant.HUB, colors.accent)
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier.fillMaxHeight().padding(horizontal = 1.5.dp).clip(shape)
            .background(style.bg)
            .border(width = style.borderWidth, color = style.border, shape = shape)
            .onFocusChanged {
                if (it.isFocused && !isFocused) actions.onFocus()
                isFocused = it.isFocused
            }
            .tvClickable(onClick = actions.onClick, onLongClick = actions.onLongClick)
    ) {
        Column(modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 10.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (data.archived) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        tint = style.subtitle,
                        modifier = Modifier.size(style.iconSize)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    data.title,
                    color = style.title,
                    fontSize = style.titleSize,
                    fontWeight = style.titleWeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            data.subtitle?.let {
                Text(
                    it,
                    color = style.subtitle,
                    fontSize = style.subtitleSize,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
        val progress = data.progress
        if (progress != null && progress > 0f) {
            Box(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.5.dp)
                    .background(Color.White.copy(alpha = PROGRESS_TRACK_ALPHA))
            ) {
                Box(
                    modifier = Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f))
                        .background(colors.accent)
                )
            }
        }
    }
}
