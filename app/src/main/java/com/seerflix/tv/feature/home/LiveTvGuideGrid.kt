package com.seerflix.tv.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.data.LiveGame
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val FAVORITE_STAR_ARGB = 0xFFFFB300
private const val ENDED_CELL_ALPHA = 0.55f
private const val NOW_LINE_ALPHA = 0.85f
private const val RULER_BG_ALPHA = 0.7f
private const val FOCUSED_LOGO_BG_ALPHA = 0.08f
private const val LOGO_BG_ALPHA = 0.06f
private const val CURRENT_CELL_BG_ALPHA = 0.22f
private const val EMPTY_CELL_BG_ALPHA = 0.45f
private const val FOCUSED_SUB_ALPHA = 0.72f
private const val CURRENT_BORDER_ALPHA = 0.6f
private const val STRIPE_START_PADDING_DP = 9
private const val DEFAULT_START_PADDING_DP = 8
private val EPG_CHANNEL_COLUMN = 200.dp
private val EPG_ROW_HEIGHT = 52.dp
private val EPG_CELL_SHAPE = RoundedCornerShape(8.dp)

@Immutable
internal data class LiveTvGridState(
    val channels: List<LiveTvChannel>,
    val nowMs: Long,
    val windowStartMs: Long,
    val windowOffsetSlots: Int,
    val slotTimeFmt: DateTimeFormatter,
    val dayFmt: DateTimeFormatter,
    val filterLabel: String,
    val filterActive: Boolean,
    val reminderProgramIds: Set<String> = emptySet(),
    val liveScores: Map<String, LiveGame> = emptyMap()
)

@Immutable
internal data class LiveTvGridActions(
    val onShiftWindow: (Int) -> Unit,
    val onOpenFilters: () -> Unit,
    val onTuneChannel: (String) -> Unit,
    val onOpenChannelMenu: (LiveTvChannel, LiveTvProgram?) -> Unit,
    val onFocusTarget: (LiveTvChannel, LiveTvProgram?) -> Unit
)

@Immutable
private data class EpgProgramCellData(
    val cell: LiveTvEpgHelper.EpgCell,
    val nowMs: Long,
    val windowStartMs: Long,
    val timeFmt: DateTimeFormatter,
    val noProgramLabel: String,
    val reminded: Boolean = false,
    val score: LiveGame? = null
)

@Immutable
private data class EpgCellCallbacks(
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
    val onFocused: () -> Unit
)

@Immutable
private data class EpgRowNavigation(
    val cellIndex: Int,
    val lastIndex: Int,
    val windowOffsetSlots: Int,
    val maxOffset: Int,
    val step: Int,
    val onShiftWindow: (Int) -> Unit
)

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun LiveTvGuideGrid(
    state: LiveTvGridState,
    actions: LiveTvGridActions
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val timeSlots = remember(state.windowStartMs) { LiveTvEpgHelper.timeSlots(state.windowStartMs) }
    val nowFraction = LiveTvEpgHelper.nowLineFraction(state.windowStartMs, state.nowMs)
    val listState = rememberLazyListState()
    LaunchedEffect(state.filterLabel) { runCatching { listState.scrollToItem(0) } }

    Column(modifier = Modifier.fillMaxSize()) {
        LiveTvTimeRuler(
            state = state,
            timeSlots = timeSlots,
            nowFraction = nowFraction,
            onOpenFilters = actions.onOpenFilters
        )
        Spacer(Modifier.height(6.dp))

        if (state.channels.isEmpty()) {
            Text(
                text = strings.liveFilterEmpty,
                color = colors.textSecondary,
                fontSize = 15.sp,
                modifier = Modifier.padding(vertical = 24.dp)
            )
            return@Column
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(state.channels, key = { "grid_${it.id}" }, contentType = { "epg_row" }) { channel ->
                EpgChannelRow(
                    channel = channel,
                    state = state,
                    nowFraction = nowFraction,
                    noProgramLabel = strings.liveNoProgramData,
                    actions = actions
                )
            }
        }
    }
}

@Composable
private fun LiveTvTimeRuler(
    state: LiveTvGridState,
    timeSlots: List<Long>,
    nowFraction: Float?,
    onOpenFilters: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(state.nowMs).atZone(zone).toLocalDate()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.width(EPG_CHANNEL_COLUMN)) {
            LiveTvChipButton(
                label = "${state.filterLabel}  ▾",
                style = LiveTvChipStyle(selected = state.filterActive, icon = Icons.Filled.FilterList),
                onClick = onOpenFilters
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surfaceElevated.copy(alpha = RULER_BG_ALPHA))
                .epgNowLine(nowFraction, LiveRed)
        ) {
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                timeSlots.forEachIndexed { idx, slotMs ->
                    val instant = Instant.ofEpochMilli(slotMs)
                    val label = state.slotTimeFmt.format(instant)
                    val withDay = idx == 0 && state.windowOffsetSlots > 0 &&
                        instant.atZone(zone).toLocalDate() != today
                    Text(
                        text = if (withDay) "${state.dayFmt.format(instant)} $label" else label,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EpgChannelRow(
    channel: LiveTvChannel,
    state: LiveTvGridState,
    nowFraction: Float?,
    noProgramLabel: String,
    actions: LiveTvGridActions
) {
    val cells = remember(channel, state.windowStartMs, state.nowMs) {
        LiveTvEpgHelper.cellsForWindow(channel, state.windowStartMs, state.nowMs)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        EpgChannelCell(
            channel = channel,
            callbacks = EpgCellCallbacks(
                onClick = { actions.onTuneChannel(channel.id) },
                onLongClick = {
                    val (cur, nxt) = LiveTvEpgHelper.nowAndNext(channel, System.currentTimeMillis())
                    actions.onOpenChannelMenu(channel.copy(currentProgram = cur, nextProgram = nxt), cur)
                },
                onFocused = {
                    val current = LiveTvEpgHelper.nowAndNext(channel, System.currentTimeMillis()).first
                    actions.onFocusTarget(channel, current)
                }
            )
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .epgNowLine(nowFraction, LiveRed.copy(alpha = NOW_LINE_ALPHA)),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            cells.forEachIndexed { cellIdx, cell ->
                key(cell.program?.id ?: "gap_$cellIdx") {
                    val nav = EpgRowNavigation(
                        cellIndex = cellIdx,
                        lastIndex = cells.lastIndex,
                        windowOffsetSlots = state.windowOffsetSlots,
                        maxOffset = LiveTvEpgHelper.MAX_WINDOW_OFFSET_SLOTS,
                        step = LiveTvEpgHelper.SCROLL_SLOTS,
                        onShiftWindow = actions.onShiftWindow
                    )
                    val program = cell.program
                    val airing = program != null && state.nowMs >= program.startMs && state.nowMs < program.endMs
                    EpgProgramCell(
                        data = EpgProgramCellData(
                            cell = cell,
                            nowMs = state.nowMs,
                            windowStartMs = state.windowStartMs,
                            timeFmt = state.slotTimeFmt,
                            noProgramLabel = noProgramLabel,
                            reminded = program?.id?.let { it in state.reminderProgramIds } == true,
                            score = program?.id?.takeIf { cell.isCurrent }?.let { state.liveScores[it] }
                        ),
                        callbacks = EpgCellCallbacks(
                            onClick = {
                                if (program == null || airing) {
                                    actions.onTuneChannel(channel.id)
                                } else {
                                    actions.onOpenChannelMenu(channel, program)
                                }
                            },
                            onLongClick = { actions.onOpenChannelMenu(channel, program) },
                            onFocused = { actions.onFocusTarget(channel, program) }
                        ),
                        modifier = Modifier
                            .weight(cell.weightFraction)
                            .epgRowShiftKeyHandler(nav)
                    )
                }
            }
        }
    }
}

private fun Modifier.epgNowLine(nowFraction: Float?, color: Color): Modifier = drawWithCache {
    val line = 2.dp.toPx()
    onDrawWithContent {
        drawContent()
        if (nowFraction != null) {
            val x = size.width * nowFraction
            drawRect(
                color = color,
                topLeft = Offset(x - line / 2f, 0f),
                size = Size(line, size.height)
            )
        }
    }
}

private fun Modifier.epgRowShiftKeyHandler(nav: EpgRowNavigation): Modifier = onKeyEvent { event ->
    val isShiftRight = event.type == KeyEventType.KeyDown &&
        event.key == Key.DirectionRight &&
        nav.cellIndex == nav.lastIndex &&
        nav.windowOffsetSlots < nav.maxOffset
    val isShiftLeft = event.type == KeyEventType.KeyDown &&
        event.key == Key.DirectionLeft &&
        nav.cellIndex == 0 &&
        nav.windowOffsetSlots > 0
    when {
        isShiftRight -> {
            nav.onShiftWindow(nav.step)
            true
        }
        isShiftLeft -> {
            nav.onShiftWindow(-nav.step)
            true
        }
        else -> false
    }
}

@Composable
private fun EpgChannelCell(
    channel: LiveTvChannel,
    callbacks: EpgCellCallbacks
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) colors.white else colors.surface
    val borderWidth = if (focused) 2.dp else 1.dp
    val borderColor = if (focused) colors.accent else colors.badgeBorder
    val numberColor = if (focused) colors.deepBlack else colors.accent
    val nameColor = if (focused) colors.deepBlack else colors.white
    val logoBg = if (focused) {
        colors.deepBlack.copy(alpha = FOCUSED_LOGO_BG_ALPHA)
    } else {
        Color.White.copy(alpha = LOGO_BG_ALPHA)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(EPG_CHANNEL_COLUMN)
            .height(EPG_ROW_HEIGHT)
            .clip(EPG_CELL_SHAPE)
            .background(bg)
            .border(borderWidth, borderColor, EPG_CELL_SHAPE)
            .onFocusChanged {
                val nowFocused = it.isFocused || it.hasFocus
                if (nowFocused && !focused) callbacks.onFocused()
                focused = nowFocused
            }
            .tvClickable(onClick = callbacks.onClick, onLongClick = callbacks.onLongClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = channel.number.orEmpty(),
            color = numberColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            modifier = Modifier.width(34.dp)
        )
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 32.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(logoBg),
            contentAlignment = Alignment.Center
        ) {
            SizedAsyncImage(
                url = channel.logoUrl,
                contentDescription = channel.name,
                width = 42.dp,
                height = 28.dp,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 42.dp, height = 28.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = channel.name,
            color = nameColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            lineHeight = 14.sp,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (channel.isFavorite) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = Color(FAVORITE_STAR_ARGB),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpgProgramCell(
    data: EpgProgramCellData,
    callbacks: EpgCellCallbacks,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    var cellFocused by remember { mutableStateOf(false) }
    val cell = data.cell
    val program = cell.program
    val ended = program != null && program.endMs in 1..data.nowMs
    val categoryColor = liveCategoryColor(LiveTvEpgHelper.categoryOf(program))
    val background = when {
        cellFocused -> colors.white
        cell.isCurrent -> colors.accent.copy(alpha = CURRENT_CELL_BG_ALPHA)
        program != null -> colors.surface
        else -> colors.surface.copy(alpha = EMPTY_CELL_BG_ALPHA)
    }
    val borderColor = when {
        cellFocused -> colors.accent
        cell.isCurrent -> colors.accent.copy(alpha = CURRENT_BORDER_ALPHA)
        else -> colors.badgeBorder
    }

    Box(
        modifier = modifier
            .height(EPG_ROW_HEIGHT)
            .clip(EPG_CELL_SHAPE)
            .background(background)
            .border(if (cellFocused) 2.dp else 1.dp, borderColor, EPG_CELL_SHAPE)
            .onFocusChanged {
                val nowFocused = it.isFocused || it.hasFocus
                if (nowFocused && !cellFocused) callbacks.onFocused()
                cellFocused = nowFocused
            }
            .tvClickable(onClick = callbacks.onClick, onLongClick = callbacks.onLongClick)
            .graphicsLayer { alpha = if (ended && !cellFocused) ENDED_CELL_ALPHA else 1f }
    ) {
        if (categoryColor != null) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(categoryColor)
            )
        }
        EpgProgramCellLabels(
            data = data,
            cellFocused = cellFocused,
            hasCategoryStripe = categoryColor != null
        )
        if (cell.isCurrent && program != null && !cellFocused) {
            val fraction = (
                (data.nowMs - cell.startMs).toFloat() /
                    (cell.endMs - cell.startMs).coerceAtLeast(1L).toFloat()
                ).coerceIn(0f, 1f)
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .background(colors.accent)
            )
        }
    }
}

private data class EpgCellLabelStyle(
    val titleText: String,
    val titleColor: Color,
    val titleWeight: FontWeight,
    val iconTint: Color,
    val subtitle: String,
    val subtitleColor: Color,
    val startPaddingDp: Int
) {
    companion object {
        fun from(
            data: EpgProgramCellData,
            colors: com.seerflix.tv.ui.theme.SeerflixColors,
            cellFocused: Boolean,
            hasCategoryStripe: Boolean
        ): EpgCellLabelStyle {
            val program = data.cell.program
            val fg = if (cellFocused) colors.deepBlack else colors.white
            val subFg = if (cellFocused) colors.deepBlack.copy(alpha = FOCUSED_SUB_ALPHA) else colors.textSecondary
            val prefix = if (program != null && program.startMs < data.windowStartMs) "‹ " else ""
            return EpgCellLabelStyle(
                titleText = prefix + (program?.title ?: data.noProgramLabel),
                titleColor = if (program != null) fg else colors.textMuted,
                titleWeight = if (data.cell.isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                iconTint = if (cellFocused) colors.deepBlack else colors.accent,
                subtitle = programSubtitle(program, data.score, data.timeFmt),
                subtitleColor = if (data.score != null && !cellFocused) colors.white else subFg,
                startPaddingDp = if (hasCategoryStripe) {
                    STRIPE_START_PADDING_DP
                } else {
                    DEFAULT_START_PADDING_DP
                }
            )
        }
    }
}

@Composable
private fun EpgProgramCellLabels(
    data: EpgProgramCellData,
    cellFocused: Boolean,
    hasCategoryStripe: Boolean
) {
    val style = EpgCellLabelStyle.from(data, SeerflixTokens.colors, cellFocused, hasCategoryStripe)
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(start = style.startPaddingDp.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (data.reminded) {
                Icon(
                    Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = style.iconTint,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = style.titleText,
                color = style.titleColor,
                fontSize = 12.sp,
                fontWeight = style.titleWeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (style.subtitle.isNotBlank()) {
            Text(
                text = style.subtitle,
                color = style.subtitleColor,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun programSubtitle(
    program: LiveTvProgram?,
    score: LiveGame?,
    timeFmt: DateTimeFormatter
): String = when {
    program == null -> ""
    score != null -> listOf(score.scoreLine, score.detail).filter { it.isNotBlank() }.joinToString("  ·  ")
    else -> listOfNotNull(
        LiveTvEpgHelper.timeRangeLabel(program, timeFmt).takeIf { it.isNotBlank() },
        program.episodeTitle ?: program.seasonEpisodeLabel
    ).joinToString("  ·  ")
}
