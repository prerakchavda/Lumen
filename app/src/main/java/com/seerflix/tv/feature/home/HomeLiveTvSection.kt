package com.seerflix.tv.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvFilter
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.VIDEO_ASPECT_RATIO
import com.seerflix.tv.ui.theme.NavLayoutStyle
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

/** The two pages of the Live TV tab. */
internal enum class LiveTvView { GUIDE, ON_NOW }

/** What the detail panel above the guide describes: the focused channel and programme. */
@androidx.compose.runtime.Immutable
internal data class LiveTvFocusTarget(
    val channel: LiveTvChannel,
    val program: com.seerflix.tv.core.model.LiveTvProgram?
)

private const val LIVE_RED_ARGB = 0xFFE53935
private const val SPORTS_CATEGORY_ARGB = 0xFF43A047
private const val MOVIE_CATEGORY_ARGB = 0xFFAB47BC
private const val NEWS_CATEGORY_ARGB = 0xFF1E88E5
private const val KIDS_CATEGORY_ARGB = 0xFFFFB300
private const val HERO_STAR_ARGB = 0xFFFFD54F
private const val CHANNEL_DIGIT_TIMEOUT_MS = 1_500L
private const val NOT_FOUND_OVERLAY_MS = 1_800L
private const val MAX_CHANNEL_DIGITS = 5
private const val PRIME_TIME_HOUR = 20
private const val TOMORROW_HOUR = 8
private const val MS_PER_HOUR = 3_600_000L
private const val HERO_SURFACE_ALPHA = 0.92f
private const val HERO_ART_TINT_ALPHA = 0.35f
private const val HERO_ART_BLEND_ALPHA = 0.9f
private const val HERO_ART_BLEND_STOP = 0.35f
private const val CHIP_ROUND_PERCENT = 50

internal val LIVE_HERO_HEIGHT = 128.dp
internal val LiveRed = Color(LIVE_RED_ARGB)

/** Category tint of a guide cell (sports green, movies purple, news blue, kids amber). */
internal fun liveCategoryColor(category: LiveTvEpgHelper.ProgramCategory): Color? =
    when (category) {
        LiveTvEpgHelper.ProgramCategory.SPORTS -> Color(SPORTS_CATEGORY_ARGB)
        LiveTvEpgHelper.ProgramCategory.MOVIE -> Color(MOVIE_CATEGORY_ARGB)
        LiveTvEpgHelper.ProgramCategory.NEWS -> Color(NEWS_CATEGORY_ARGB)
        LiveTvEpgHelper.ProgramCategory.KIDS -> Color(KIDS_CATEGORY_ARGB)
        LiveTvEpgHelper.ProgramCategory.OTHER -> null
    }

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun LiveTvGuideContent(
    entryFocusRequester: FocusRequester? = null,
    channels: List<LiveTvChannel>,
    onTuneChannel: (String) -> Unit,
    onOpenChannelMenu: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit = { _, _ -> },
    recentChannelIds: List<String> = emptyList(),
    hiddenChannelIds: List<String> = emptyList(),
    reminderProgramIds: Set<String> = emptySet(),
    onOpenMultiview: (() -> Unit)? = null,
    liveScores: Map<String, com.seerflix.tv.core.data.LiveGame> = emptyMap(),
    initialView: LiveTvView = LiveTvView.GUIDE
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val topPadding = when (spec.navStyle) {
        NavLayoutStyle.TOP_GLASS_PILL -> 92.dp
        NavLayoutStyle.TOP_TEXT_TABS -> NETFLIX_TOP_TABS_HEIGHT + 12.dp
        else -> 28.dp
    }

    if (channels.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Filled.LiveTv,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(strings.liveNoChannels, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = strings.liveNoChannelsHint,
                    color = colors.textSecondary,
                    fontSize = 14.sp
                )
            }
        }
        return
    }

    var view by rememberSaveable { mutableStateOf(initialView) }
    var selectedFilter by rememberSaveable { mutableStateOf(LiveTvFilter.ALL) }
    var selectedGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var showFilterPicker by remember { mutableStateOf(false) }
    // "Hidden channels" in the filter list: only the channels this profile hid, to bring them back.
    var showHidden by rememberSaveable { mutableStateOf(false) }
    if (showHidden && hiddenChannelIds.isEmpty()) showHidden = false
    var showSearch by remember { mutableStateOf(false) }
    var channelDigitBuffer by remember { mutableStateOf("") }
    var notFoundNumber by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(channelDigitBuffer, channels) {
        if (channelDigitBuffer.isEmpty()) return@LaunchedEffect
        delay(CHANNEL_DIGIT_TIMEOUT_MS)
        val num = channelDigitBuffer
        channelDigitBuffer = ""
        val match = LiveTvEpgHelper.channelForNumber(channels, num)
        if (match != null) onTuneChannel(match.id) else notFoundNumber = num
    }
    LaunchedEffect(notFoundNumber) {
        if (notFoundNumber != null) {
            delay(NOT_FOUND_OVERLAY_MS)
            notFoundNumber = null
        }
    }
    // "Now" moves on while the guide is open: tick every minute so the now-line, the current
    // programme highlight, the progress bars and the first window follow the clock.
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            delay(MS_PER_MINUTE - System.currentTimeMillis() % MS_PER_MINUTE)
            value = System.currentTimeMillis()
        }
    }
    // App language + the TV's 12/24-hour setting (not a hard-coded "HH:mm" / device locale).
    val slotTimeFmt = rememberLiveTvClockFormatter(strings.languageCode)
    val dayFmt = rememberLiveTvDayFormatter(strings.languageCode)
    val visibleChannels = remember(channels, hiddenChannelIds) {
        LiveTvEpgHelper.visibleChannels(channels, hiddenChannelIds)
    }
    val groups = remember(visibleChannels) { LiveTvEpgHelper.channelGroups(visibleChannels) }
    // Rows shown under the current filter stay until the filter changes: un-favouriting the
    // focused channel under "Favorites" must not pull the row (and focus) out from under the user.
    val shownUnderFilter = remember(selectedFilter, selectedGroup, showHidden) { mutableSetOf<String>() }
    val filteredChannels = remember(
        channels,
        visibleChannels,
        selectedFilter,
        selectedGroup,
        recentChannelIds,
        showHidden
    ) {
        val base = if (showHidden) {
            // Hiding / showing a channel here keeps its row until the filter changes (same as favourites).
            channels.filter { it.id in hiddenChannelIds || it.id in shownUnderFilter }
        } else if (selectedFilter == LiveTvFilter.RECENT) {
            // Most recently watched first, like a "last channels" list.
            LiveTvEpgHelper.recentChannels(visibleChannels, recentChannelIds) +
                channels.filter { it.id in shownUnderFilter && it.id !in recentChannelIds }
        } else {
            channels.filter {
                (
                    it.id !in hiddenChannelIds && selectedFilter.matches(it, recentChannelIds) &&
                        (selectedGroup == null || selectedGroup in it.groups)
                    ) || it.id in shownUnderFilter
            }
        }
        base.also { list -> list.forEach { shownUnderFilter += it.id } }
    }

    // The detail panel follows focus; until something is focused it shows the first channel.
    var focusTarget by remember { mutableStateOf<LiveTvFocusTarget?>(null) }
    val heroTarget = focusTarget?.let { t ->
        // Pick up favourite changes made since the target was focused.
        val fresh = channels.firstOrNull { it.id == t.channel.id } ?: t.channel
        val freshProgram = t.program?.let { p -> fresh.programs.firstOrNull { it.id == p.id } ?: p }
        LiveTvFocusTarget(fresh, freshProgram)
    } ?: filteredChannels.firstOrNull()?.let { ch ->
        LiveTvFocusTarget(ch, LiveTvEpgHelper.nowAndNext(ch, nowMs).first)
    }
    val onFocusTarget: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit = remember {
        val callback: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit = { ch, prog ->
            focusTarget = LiveTvFocusTarget(ch, prog)
        }
        callback
    }

    val baseWindowStartMs = LiveTvEpgHelper.floorToHalfHour(nowMs)
    var windowOffsetSlots by rememberSaveable { mutableStateOf(0) }
    val windowStartMs = baseWindowStartMs + windowOffsetSlots * LiveTvEpgHelper.HALF_HOUR_MS

    if (showFilterPicker) {
        LiveTvFilterPicker(
            state = LiveTvFilterState(
                selectedFilter = selectedFilter,
                selectedGroup = selectedGroup,
                groups = groups,
                hasRecent = recentChannelIds.isNotEmpty(),
                hiddenCount = hiddenChannelIds.size,
                showingHidden = showHidden
            ),
            actions = LiveTvFilterActions(
                onSelect = { filter, group ->
                    selectedFilter = filter
                    selectedGroup = group
                    showHidden = false
                    focusTarget = null
                    showFilterPicker = false
                },
                onSelectHidden = {
                    showHidden = true
                    selectedGroup = null
                    focusTarget = null
                    showFilterPicker = false
                },
                onDismiss = { showFilterPicker = false }
            )
        )
    }

    if (showSearch) {
        LiveTvSearchDialog(
            channels = visibleChannels,
            nowMs = nowMs,
            timeFmt = slotTimeFmt,
            dayFmt = dayFmt,
            reminderProgramIds = reminderProgramIds,
            onPick = { hit ->
                showSearch = false
                val prog = hit.program
                if (prog == null || prog.startMs <= System.currentTimeMillis()) {
                    onTuneChannel(hit.channel.id)
                } else {
                    onOpenChannelMenu(hit.channel, prog)
                }
            },
            onDismiss = { showSearch = false }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    val code = ev.nativeKeyEvent.keyCode
                    if (code in android.view.KeyEvent.KEYCODE_0..android.view.KeyEvent.KEYCODE_9) {
                        if (channelDigitBuffer.length < MAX_CHANNEL_DIGITS) {
                            channelDigitBuffer += (code - android.view.KeyEvent.KEYCODE_0).toString()
                        }
                        return@onKeyEvent true
                    }
                }
                false
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 36.dp, end = 36.dp, top = topPadding)
        ) {
            LiveTvTopBar(
                view = view,
                onSelectView = { v ->
                    view = v
                    focusTarget = null
                },
                showJumps = view == LiveTvView.GUIDE,
                windowOffsetSlots = windowOffsetSlots,
                onJump = { targetMs ->
                    windowOffsetSlots = if (targetMs == null) {
                        0
                    } else {
                        LiveTvEpgHelper.slotOffsetFor(baseWindowStartMs, targetMs)
                    }
                },
                nowMs = nowMs,
                clockFmt = slotTimeFmt,
                entryFocusRequester = entryFocusRequester,
                onOpenSearch = { showSearch = true },
                onOpenMultiview = onOpenMultiview
            )
            Spacer(Modifier.height(10.dp))
            if (heroTarget != null) {
                LiveTvHeroPanel(
                    target = heroTarget,
                    nowMs = nowMs,
                    timeFmt = slotTimeFmt,
                    dayFmt = dayFmt,
                    score = heroTarget.program?.id?.let { liveScores[it] },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(LIVE_HERO_HEIGHT)
                )
                Spacer(Modifier.height(10.dp))
            }
            when (view) {
                LiveTvView.GUIDE -> LiveTvGuideGrid(
                    state = LiveTvGridState(
                        channels = filteredChannels,
                        nowMs = nowMs,
                        windowStartMs = windowStartMs,
                        windowOffsetSlots = windowOffsetSlots,
                        slotTimeFmt = slotTimeFmt,
                        dayFmt = dayFmt,
                        filterLabel = when {
                            showHidden -> strings.liveFilterHidden.format(hiddenChannelIds.size)
                            else -> selectedGroup ?: liveFilterLabel(selectedFilter, strings)
                        },
                        filterActive = showHidden || selectedGroup != null || selectedFilter != LiveTvFilter.ALL,
                        reminderProgramIds = reminderProgramIds,
                        liveScores = liveScores
                    ),
                    actions = LiveTvGridActions(
                        onShiftWindow = { delta ->
                            windowOffsetSlots = (windowOffsetSlots + delta)
                                .coerceIn(0, LiveTvEpgHelper.MAX_WINDOW_OFFSET_SLOTS)
                        },
                        onOpenFilters = { showFilterPicker = true },
                        onTuneChannel = onTuneChannel,
                        onOpenChannelMenu = onOpenChannelMenu,
                        onFocusTarget = onFocusTarget
                    )
                )
                LiveTvView.ON_NOW -> LiveTvOnNowHub(
                    state = LiveTvOnNowState(
                        channels = visibleChannels,
                        nowMs = nowMs,
                        recentChannelIds = recentChannelIds,
                        timeFmt = slotTimeFmt,
                        liveScores = liveScores
                    ),
                    actions = LiveTvOnNowActions(
                        onTuneChannel = onTuneChannel,
                        onOpenChannelMenu = onOpenChannelMenu,
                        onFocusTarget = onFocusTarget
                    )
                )
            }
        }

        // Typed channel number, with the channel it will tune to (TiviMate-style).
        val typedPreview = remember(channelDigitBuffer, channels) {
            LiveTvEpgHelper.channelForNumber(channels, channelDigitBuffer, allowPrefix = true)
        }
        val numberOverlay = channelDigitBuffer.takeIf { it.isNotEmpty() }
        if (numberOverlay != null || notFoundNumber != null) {
            LiveTvNumberOverlay(
                digits = numberOverlay ?: notFoundNumber.orEmpty(),
                channel = if (numberOverlay != null) typedPreview else null,
                notFound = numberOverlay == null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = topPadding, end = 40.dp)
            )
        }
    }
}

@Composable
private fun LiveTvTopBar(
    view: LiveTvView,
    onSelectView: (LiveTvView) -> Unit,
    showJumps: Boolean,
    windowOffsetSlots: Int,
    onJump: (Long?) -> Unit,
    nowMs: Long,
    clockFmt: java.time.format.DateTimeFormatter,
    entryFocusRequester: FocusRequester?,
    onOpenSearch: () -> Unit = {},
    onOpenMultiview: (() -> Unit)? = null
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val views = listOf(
            LiveTvView.GUIDE to (strings.liveTabGuide to Icons.Filled.GridView),
            LiveTvView.ON_NOW to (strings.liveTabOnNow to Icons.Filled.LiveTv)
        )
        views.forEachIndexed { idx, (v, labelIcon) ->
            LiveTvChipButton(
                label = labelIcon.first,
                style = LiveTvChipStyle(selected = view == v, icon = labelIcon.second, large = true),
                onClick = { onSelectView(v) },
                modifier = if (idx == 0 && entryFocusRequester != null) {
                    Modifier.focusRequester(entryFocusRequester)
                } else {
                    Modifier
                }
            )
        }
        LiveTvChipButton(
            label = strings.liveSearch,
            style = LiveTvChipStyle(icon = Icons.Filled.Search, large = true),
            onClick = onOpenSearch
        )
        if (onOpenMultiview != null) {
            LiveTvChipButton(
                label = strings.liveMultiview,
                style = LiveTvChipStyle(icon = Icons.Filled.GridView, large = true),
                onClick = onOpenMultiview
            )
        }
        Spacer(Modifier.weight(1f))
        if (showJumps) {
            val primeTime = remember(nowMs / MS_PER_MINUTE) {
                LiveTvEpgHelper.nextLocalHour(nowMs, PRIME_TIME_HOUR)
            }
            val tomorrow = remember(nowMs / MS_PER_MINUTE) {
                LiveTvEpgHelper.tomorrowAt(nowMs, TOMORROW_HOUR)
            }
            val base = LiveTvEpgHelper.floorToHalfHour(nowMs)
            val primeSlot = LiveTvEpgHelper.slotOffsetFor(base, primeTime)
            val tomorrowSlot = LiveTvEpgHelper.slotOffsetFor(base, tomorrow)
            LiveTvChipButton(
                label = strings.liveGridNow,
                style = LiveTvChipStyle(selected = windowOffsetSlots == 0),
                onClick = { onJump(null) }
            )
            if (primeSlot > 0) {
                LiveTvChipButton(
                    label = strings.liveJumpPrimeTime,
                    style = LiveTvChipStyle(selected = windowOffsetSlots == primeSlot),
                    onClick = { onJump(primeTime) }
                )
            }
            LiveTvChipButton(
                label = strings.liveJumpTomorrow,
                style = LiveTvChipStyle(selected = windowOffsetSlots == tomorrowSlot),
                onClick = { onJump(tomorrow) }
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = clockFmt.format(java.time.Instant.ofEpochMilli(nowMs)),
            color = colors.white,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/** Large details of the focused programme above the guide (art, badges, time left, synopsis). */
@Composable
internal fun LiveTvHeroPanel(
    target: LiveTvFocusTarget,
    nowMs: Long,
    timeFmt: java.time.format.DateTimeFormatter,
    dayFmt: java.time.format.DateTimeFormatter,
    modifier: Modifier = Modifier,
    showHint: Boolean = true,
    score: com.seerflix.tv.core.data.LiveGame? = null
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val channel = target.channel
    val program = target.program
    val shape = RoundedCornerShape(SeerflixTokens.spec.cardCornerRadiusDp.dp.coerceAtLeast(8.dp))
    val category = LiveTvEpgHelper.categoryOf(program)
    val tint = liveCategoryColor(category) ?: colors.accent
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(colors.surfaceElevated, colors.surface.copy(alpha = HERO_SURFACE_ALPHA))
                )
            )
            .border(1.dp, colors.badgeBorder, shape)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SizedAsyncImage(
                    url = channel.logoUrl,
                    contentDescription = null,
                    width = 22.dp,
                    height = 22.dp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(22.dp)
                )
                if (!channel.number.isNullOrBlank()) {
                    Text(channel.number, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
                Text(
                    channel.name,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (channel.isFavorite) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = Color(HERO_STAR_ARGB),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Text(
                text = program?.title ?: strings.liveStream,
                color = colors.white,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (program != null) {
                    val airingNow = program.startMs in 1..nowMs && (program.endMs <= 0L || program.endMs > nowMs)
                    if (program.isLive && airingNow && score == null) LiveBadge(strings.liveBadgeLive, LiveRed)
                    if (score != null) com.seerflix.tv.ui.components.LiveScoreChip(score, fontSize = 12.sp)
                    if (program.isPremiere) LiveBadge(strings.liveBadgeNew, colors.accent)
                    if (category != LiveTvEpgHelper.ProgramCategory.OTHER) {
                        val label = when (category) {
                            LiveTvEpgHelper.ProgramCategory.SPORTS -> strings.liveFilterSports
                            LiveTvEpgHelper.ProgramCategory.MOVIE -> strings.liveFilterMovies
                            LiveTvEpgHelper.ProgramCategory.NEWS -> strings.liveFilterNews
                            else -> strings.liveFilterKids
                        }
                        LiveBadge(label, tint, outlined = true)
                    }
                    val meta = listOfNotNull(
                        listOfNotNull(
                            program.seasonEpisodeLabel,
                            program.episodeTitle
                        ).joinToString(" · ").takeIf { it.isNotBlank() },
                        program.productionYear?.takeIf { program.isMovie }?.toString(),
                        program.officialRating,
                        program.genres.take(2).joinToString(", ").takeIf { it.isNotBlank() }
                    ).joinToString("  •  ")
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (program != null && program.startMs > 0L && program.endMs > 0L) {
                val range = LiveTvEpgHelper.timeRangeLabel(program, timeFmt)
                val airingNow = nowMs >= program.startMs && nowMs < program.endMs
                val timing = when {
                    airingNow -> strings.liveMinutesLeft.format(
                        ((program.endMs - nowMs + MS_PER_MINUTE - 1) / MS_PER_MINUTE).toInt()
                    )
                    program.startMs > nowMs && program.startMs - nowMs < MS_PER_HOUR ->
                        strings.liveStartsIn.format(
                            ((program.startMs - nowMs + MS_PER_MINUTE - 1) / MS_PER_MINUTE).toInt()
                        )
                    program.startMs > nowMs -> {
                        val sameDay = java.time.Instant.ofEpochMilli(program.startMs)
                            .atZone(java.time.ZoneId.systemDefault()).toLocalDate() ==
                            java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        if (sameDay) null else dayFmt.format(java.time.Instant.ofEpochMilli(program.startMs))
                    }
                    else -> null
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        listOfNotNull(range, timing).joinToString("  •  "),
                        color = if (airingNow) colors.matchGreen else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    if (airingNow) {
                        LiveProgressBar(
                            fraction = program.progressFraction(nowMs),
                            color = colors.accent,
                            modifier = Modifier.width(140.dp)
                        )
                    }
                }
            }
            val overview = program?.overview?.takeIf { it.isNotBlank() }
            if (overview != null) {
                Text(
                    overview,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (showHint) {
                Text(strings.liveHintGuide, color = colors.textMuted, fontSize = 11.sp, maxLines = 1)
            }
        }
        // Artwork: the programme's still, or the channel logo on a category-tinted backdrop.
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(VIDEO_ASPECT_RATIO)
                .background(
                    Brush.linearGradient(listOf(tint.copy(alpha = HERO_ART_TINT_ALPHA), colors.deepBlack))
                ),
            contentAlignment = Alignment.Center
        ) {
            val art = program?.imageUrl
            var artFailed by remember(art) { mutableStateOf(false) }
            if (art != null && !artFailed) {
                SizedAsyncImage(
                    url = art,
                    contentDescription = null,
                    width = 228.dp,
                    height = LIVE_HERO_HEIGHT,
                    contentScale = if (program.imageIsLandscape) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                    keepPreviousWhileLoading = true,
                    onError = { artFailed = true }
                )
            } else {
                SizedAsyncImage(
                    url = channel.logoUrl,
                    contentDescription = channel.name,
                    width = 96.dp,
                    height = 64.dp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 96.dp, height = 64.dp)
                )
            }
            // Blend the art into the text side.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to colors.surface.copy(alpha = HERO_ART_BLEND_ALPHA),
                            HERO_ART_BLEND_STOP to Color.Transparent
                        )
                    )
            )
        }
    }
}

@Composable
internal fun LiveBadge(label: String, color: Color, outlined: Boolean = false) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .then(
                if (outlined) {
                    Modifier.border(1.dp, color, RoundedCornerShape(4.dp))
                } else {
                    Modifier.background(color)
                }
            )
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Text(
            label,
            color = if (outlined) color else Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
    }
}

@Composable
internal fun LiveProgressBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 4.dp
) {
    val colors = SeerflixTokens.colors
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(colors.badgeBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(color)
        )
    }
}

/**
 * Clock time in the app language that follows the TV's 12/24-hour setting (never a hard-coded
 * "HH:mm"), optionally after a date ([datePrefix] is a date skeleton such as "EEEdMMM").
 */
@Composable
internal fun rememberLiveTvClockFormatter(
    languageCode: String,
    datePrefix: String = ""
): java.time.format.DateTimeFormatter {
    val context = androidx.compose.ui.platform.LocalContext.current
    val use24Hour = android.text.format.DateFormat.is24HourFormat(context)
    return remember(languageCode, use24Hour, datePrefix) {
        val locale = java.util.Locale.forLanguageTag(languageCode)
        val skeleton = datePrefix + if (use24Hour) "Hm" else "hm"
        java.time.format.DateTimeFormatter
            .ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            .withZone(java.time.ZoneId.systemDefault())
    }
}

@Composable
internal fun rememberLiveTvDayFormatter(languageCode: String): java.time.format.DateTimeFormatter =
    remember(languageCode) {
        val locale = java.util.Locale.forLanguageTag(languageCode)
        java.time.format.DateTimeFormatter
            .ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)
            .withZone(java.time.ZoneId.systemDefault())
    }

@Immutable
internal data class LiveTvChipStyle(
    val selected: Boolean = false,
    val icon: ImageVector? = null,
    val large: Boolean = false
)

@Composable
internal fun LiveTvChipButton(
    label: String,
    modifier: Modifier = Modifier,
    style: LiveTvChipStyle = LiveTvChipStyle(),
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(CHIP_ROUND_PERCENT)
    var focused by remember { mutableStateOf(false) }
    val background = when {
        focused -> colors.white
        style.selected -> colors.accent
        else -> colors.surface
    }
    val borderWidth = if (focused) 2.dp else 1.dp
    val borderColor = if (focused) colors.accent else colors.badgeBorder
    val hPad = if (style.large) 16.dp else 12.dp
    val vPad = if (style.large) 7.dp else 6.dp
    val iconSize = if (style.large) 16.dp else 14.dp
    val fontSize = if (style.large) 14.sp else 12.sp
    val fg = if (focused) colors.deepBlack else colors.white
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(borderWidth, borderColor, shape)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = hPad, vertical = vPad)
    ) {
        if (style.icon != null) {
            Icon(
                imageVector = style.icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(iconSize)
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
