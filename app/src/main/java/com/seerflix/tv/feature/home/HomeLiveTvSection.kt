package com.seerflix.tv.feature.home

import com.seerflix.tv.ui.theme.focusRing
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.ExperimentalFoundationApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.seerflix.tv.core.data.AppUpdateInstallState
import com.seerflix.tv.core.data.StreamingService
import com.seerflix.tv.core.data.UpcomingDateFormatter
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AppUpdateInfo
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.HomeTabId
import com.seerflix.tv.core.model.JellyfinLibraryView
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.ScheduledRecording
import androidx.compose.material.icons.filled.GridView
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.ReadyRequestAlert
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.SyncPlayGroup
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.ui.components.ContinueWatchingCard
import com.seerflix.tv.ui.components.HeroBillboard
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.TabularNumbers
import com.seerflix.tv.ui.components.Top10PosterCard
import com.seerflix.tv.ui.components.TitleMetaLine
import com.seerflix.tv.ui.components.UiPresetPickerDialog
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.components.tvFocusBorder
import com.seerflix.tv.ui.components.tvFocusScale
import com.seerflix.tv.ui.theme.NavLayoutStyle
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient


@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun LiveTvGuideContent(
    entryFocusRequester: FocusRequester? = null,
    channels: List<LiveTvChannel>,
    recordings: List<UnifiedMediaItem>,
    onTuneChannel: (String) -> Unit,
    onOpenRecording: (UnifiedMediaItem) -> Unit,
    scheduled: List<ScheduledRecording> = emptyList(),
    dvrFeedback: String? = null,
    onOpenChannelMenu: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit = { _, _ -> },
    onToggleChannelFavorite: (LiveTvChannel) -> Unit = {},
    onCancelScheduled: (ScheduledRecording) -> Unit = {},
    onDeleteRecording: (String) -> Unit = {}
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val topPadding = when (spec.navStyle) {
        NavLayoutStyle.TOP_GLASS_PILL -> 92.dp
        NavLayoutStyle.TOP_TEXT_TABS -> NETFLIX_TOP_TABS_HEIGHT + 12.dp
        else -> 28.dp
    }
    val cardCorner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)

    if (channels.isEmpty() && recordings.isEmpty()) {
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

    var isGridMode by rememberSaveable { mutableStateOf(false) }
    var selectedFilter by rememberSaveable { mutableStateOf(com.seerflix.tv.core.model.LiveTvFilter.ALL) }
    var channelDigitBuffer by remember { mutableStateOf("") }
    var deleteRecordingTarget by remember { mutableStateOf<UnifiedMediaItem?>(null) }
    LaunchedEffect(channelDigitBuffer, channels) {
        if (channelDigitBuffer.isEmpty()) return@LaunchedEffect
        delay(1500L)
        val num = channelDigitBuffer
        channelDigitBuffer = ""
        val match = channels.firstOrNull { it.number.equals(num, ignoreCase = true) }
            ?: channels.firstOrNull { it.number?.trimStart('0')?.equals(num.trimStart('0'), ignoreCase = true) == true }
        if (match != null) onTuneChannel(match.id)
    }
    // "Now" moves on while the guide is open: tick every minute so the now-marker, the current
    // programme highlight and the first window follow the clock.
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(60_000L - System.currentTimeMillis() % 60_000L)
            value = System.currentTimeMillis()
        }
    }
    val baseWindowStartMs = com.seerflix.tv.core.data.LiveTvEpgHelper.floorToHalfHour(nowMs)
    var windowOffsetHours by rememberSaveable { mutableStateOf(0) }
    val windowStartMs = baseWindowStartMs + windowOffsetHours * 3_600_000L
    val timeSlots = remember(windowStartMs) { com.seerflix.tv.core.data.LiveTvEpgHelper.timeSlots(windowStartMs) }
    // App language + the TV's 12/24-hour setting (not a hard-coded "HH:mm" / device locale).
    // Also formats every programme's start-end and the scheduled recordings.
    val slotTimeFmt = rememberLiveTvClockFormatter(strings.languageCode)
    val recordingTimeFmt = rememberLiveTvClockFormatter(strings.languageCode, datePrefix = "EEEdMMM")
    val dayFmt = remember(strings.languageCode) {
        val locale = java.util.Locale.forLanguageTag(strings.languageCode)
        java.time.format.DateTimeFormatter
            .ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)
            .withZone(java.time.ZoneId.systemDefault())
    }
    // Rows shown under the current filter stay until the filter changes: un-favouriting the
    // focused channel under "Favorites" must not pull the row (and focus) out from under the user.
    val shownUnderFilter = remember(selectedFilter) { mutableSetOf<String>() }
    val filteredChannels = remember(channels, selectedFilter) {
        channels.filter { selectedFilter.matches(it) || it.id in shownUnderFilter }
            .also { list -> list.forEach { shownUnderFilter += it.id } }
    }

    deleteRecordingTarget?.let { target ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { deleteRecordingTarget = null }) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.dialogSurface)
                    .border(1.dp, colors.badgeBorder, RoundedCornerShape(12.dp))
                    .padding(24.dp)
            ) {
                Text(
                    text = strings.deleteConfirmTitle.format(target.title),
                    color = colors.white,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.deleteConfirmBody,
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveTvChipButton(
                        label = strings.actionDeleteItem,
                        selected = true,
                        onClick = {
                            target.jellyfinId?.let { onDeleteRecording(it) }
                            deleteRecordingTarget = null
                        }
                    )
                    LiveTvChipButton(
                        label = strings.actionCancel,
                        selected = false,
                        onClick = { deleteRecordingTarget = null }
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    val code = ev.nativeKeyEvent.keyCode
                    if (code in android.view.KeyEvent.KEYCODE_0..android.view.KeyEvent.KEYCODE_9) {
                        if (channelDigitBuffer.length < 5) {
                            channelDigitBuffer += (code - android.view.KeyEvent.KEYCODE_0).toString()
                        }
                        return@onKeyEvent true
                    }
                }
                false
            }
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .then(if (entryFocusRequester != null) Modifier.focusRequester(entryFocusRequester) else Modifier),
        contentPadding = PaddingValues(start = 36.dp, end = 36.dp, top = topPadding, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "live_tv_header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = strings.liveGuideTitle,
                            color = colors.white,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.liveChannelCount.format(filteredChannels.size),
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiveTvChipButton(
                            label = strings.liveViewList,
                            icon = Icons.Filled.ViewList,
                            selected = !isGridMode,
                            onClick = { isGridMode = false }
                        )
                        LiveTvChipButton(
                            label = strings.liveViewGrid,
                            icon = Icons.Filled.GridView,
                            selected = isGridMode,
                            onClick = { isGridMode = true }
                        )
                    }
                }
                // Category & Favorites filter chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(com.seerflix.tv.core.model.LiveTvFilter.entries, key = { it.name }) { filter ->
                        val label = when (filter) {
                            com.seerflix.tv.core.model.LiveTvFilter.ALL -> strings.liveFilterAll
                            com.seerflix.tv.core.model.LiveTvFilter.FAVORITES -> strings.liveFilterFavorites
                            com.seerflix.tv.core.model.LiveTvFilter.MOVIES -> strings.liveFilterMovies
                            com.seerflix.tv.core.model.LiveTvFilter.SPORTS -> strings.liveFilterSports
                            com.seerflix.tv.core.model.LiveTvFilter.NEWS -> strings.liveFilterNews
                            com.seerflix.tv.core.model.LiveTvFilter.KIDS -> strings.liveFilterKids
                        }
                        LiveTvChipButton(
                            label = label,
                            icon = if (filter == com.seerflix.tv.core.model.LiveTvFilter.FAVORITES) Icons.Filled.Star else null,
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter }
                        )
                    }
                }
            }
        }

        if (filteredChannels.isEmpty()) {
            item(key = "live_tv_filtered_empty") {
                Text(
                    text = strings.liveFilterEmpty,
                    color = colors.textSecondary,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        } else if (isGridMode) {
            // ---- 2D TIME-GRID EPG ----
            item(key = "epg_time_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = dayFmt.format(java.time.Instant.ofEpochMilli(windowStartMs)),
                            color = colors.white,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(185.dp)
                        )
                        LiveTvChipButton(
                            label = strings.liveGridEarlier,
                            selected = false,
                            onClick = { windowOffsetHours = (windowOffsetHours - 2).coerceAtLeast(0) }
                        )
                        LiveTvChipButton(
                            label = strings.liveGridNow,
                            selected = windowOffsetHours == 0,
                            onClick = { windowOffsetHours = 0 }
                        )
                        LiveTvChipButton(
                            label = strings.liveGridLater,
                            selected = false,
                            onClick = { windowOffsetHours = (windowOffsetHours + 2).coerceAtMost(32) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceElevated.copy(alpha = 0.7f))
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(Modifier.width(185.dp))
                        timeSlots.forEach { slotMs ->
                            Text(
                                text = slotTimeFmt.format(java.time.Instant.ofEpochMilli(slotMs)),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            items(filteredChannels, key = { "grid_${it.id}" }, contentType = { "epg_row" }) { ch ->
                val cells = remember(ch, windowStartMs, nowMs) {
                    com.seerflix.tv.core.data.LiveTvEpgHelper.cellsForWindow(ch, windowStartMs, nowMs)
                }
                var chFocused by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Sticky-style Channel header cell (OK = watch live, Long-OK = options/favorite)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .width(185.dp)
                            .height(64.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (chFocused) colors.surfaceElevated else colors.surface)
                            .border(
                                if (chFocused) 2.dp else 1.dp,
                                if (chFocused) colors.focusBorder else colors.badgeBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .onFocusChanged { chFocused = it.isFocused || it.hasFocus }
                            .tvClickable(
                                onClick = { onTuneChannel(ch.id) },
                                onLongClick = {
                                    val (cur, nxt) = com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(ch, System.currentTimeMillis())
                                    onOpenChannelMenu(ch.copy(currentProgram = cur, nextProgram = nxt), cur)
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        SizedAsyncImage(
                            url = ch.logoUrl,
                            contentDescription = ch.name,
                            width = 28.dp,
                            height = 28.dp,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!ch.number.isNullOrBlank()) {
                                    Text(
                                        text = ch.number,
                                        color = colors.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                if (ch.isFavorite) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD54F),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                            Text(
                                text = ch.name,
                                color = colors.white,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Proportional horizontal program cells for the 3-hour window
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        cells.forEachIndexed { cellIdx, cell ->
                            // Keyed by programme so focus / highlight stay with the programme when the
                            // window shifts; its own composable so a focus move recomposes one cell,
                            // not the whole channel row.
                            key(cell.program?.id ?: "gap_${cell.startMs}") {
                                EpgProgramCell(
                                    cell = cell,
                                    timeFmt = slotTimeFmt,
                                    noProgramLabel = strings.liveNoProgramData,
                                    recordingLabel = strings.dvrRecordingBadge,
                                    onClick = {
                                        val prog = cell.program
                                        if (prog != null) onOpenChannelMenu(ch, prog) else onTuneChannel(ch.id)
                                    },
                                    onLongClick = { onTuneChannel(ch.id) },
                                    modifier = Modifier
                                        .weight(cell.weightFraction)
                                        .onKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown) {
                                                if (ev.key == Key.DirectionRight && cellIdx == cells.lastIndex && windowOffsetHours < 32) {
                                                    windowOffsetHours = (windowOffsetHours + 2).coerceAtMost(32)
                                                    return@onKeyEvent true
                                                }
                                                if (ev.key == Key.DirectionLeft && cellIdx == 0 && windowOffsetHours > 0) {
                                                    windowOffsetHours = (windowOffsetHours - 2).coerceAtLeast(0)
                                                    return@onKeyEvent true
                                                }
                                            }
                                            false
                                        }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // ---- LIST VIEW ----
            items(filteredChannels, key = { it.id }, contentType = { "channel" }) { channel ->
                var focused by remember { mutableStateOf(false) }
                // "On now" / "Up next" follow the clock while the guide stays open.
                val ch = remember(channel, nowMs) {
                    val (cur, nxt) = com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(channel, nowMs)
                    if (cur == channel.currentProgram && nxt == channel.nextProgram) channel
                    else channel.copy(currentProgram = cur, nextProgram = nxt)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardCorner)
                        .background(if (focused) colors.surfaceElevated else colors.surface)
                        .border(
                            if (focused) 2.dp else 1.dp,
                            if (focused) colors.focusBorder else colors.badgeBorder,
                            cardCorner
                        )
                        .onFocusChanged { focused = it.isFocused || it.hasFocus }
                        // OK tunes in; holding OK opens record / cancel / favorite options.
                        .tvClickable(
                            onClick = { onTuneChannel(ch.id) },
                            onLongClick = { onOpenChannelMenu(ch, null) }
                        )
                        .padding(14.dp)
                ) {
                    // Channel number + logo + favorite indicator
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.width(196.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.accent.copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = ch.number?.ifBlank { "CH" } ?: "CH",
                                color = colors.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        SizedAsyncImage(
                            url = ch.logoUrl,
                            contentDescription = ch.name,
                            width = 38.dp,
                            height = 38.dp,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (ch.isFavorite) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD54F),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = ch.name,
                                    color = colors.white,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(18.dp))

                    // Now Playing & Progress
                    Column(modifier = Modifier.weight(1.2f)) {
                        val cur = ch.currentProgram
                        if (cur?.isRecording == true) RecBadge(strings.dvrRecordingBadge)
                        Text(
                            text = cur?.title ?: strings.liveStream,
                            color = colors.white,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val curRange = cur?.let { com.seerflix.tv.core.data.LiveTvEpgHelper.timeRangeLabel(it, slotTimeFmt) }
                        if (cur != null && !curRange.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = strings.liveOnNow.format(curRange),
                                color = colors.matchGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val progress = cur.progressFraction(nowMs)
                            if (progress > 0f) {
                                Spacer(Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.7f)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(colors.badgeBorder)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progress)
                                            .fillMaxHeight()
                                            .background(colors.accent)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(18.dp))

                    // Up Next
                    Column(modifier = Modifier.weight(0.9f)) {
                        ch.nextProgram?.let { nxt ->
                            if (nxt.isRecording) RecBadge(strings.dvrRecordingBadge)
                            Text(
                                text = strings.liveUpNext,
                                color = colors.textMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = nxt.title,
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val nxtRange = com.seerflix.tv.core.data.LiveTvEpgHelper.timeRangeLabel(nxt, slotTimeFmt)
                            if (nxtRange.isNotBlank()) {
                                Text(nxtRange, color = colors.textMuted, fontSize = 11.sp)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (focused) colors.primaryButtonBg else colors.secondaryButtonBg)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = strings.liveTuneIn,
                            color = if (focused) colors.primaryButtonFg else colors.white,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (dvrFeedback != null) {
            item(key = "dvr_feedback") {
                val text = when {
                    dvrFeedback == "single" -> strings.dvrRecordingSet
                    dvrFeedback == "series" -> strings.dvrSeriesSet
                    dvrFeedback == "cancelled" -> strings.dvrCancelled
                    else -> strings.dvrFailed.format(dvrFeedback.removePrefix("error:"))
                }
                Text(text, color = colors.matchGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }

        item(key = "dvr_scheduled_header") {
            Text(
                text = strings.dvrScheduled,
                color = colors.white,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
        if (scheduled.isEmpty()) {
            item(key = "dvr_scheduled_empty") {
                Text(strings.dvrNoneScheduled, color = colors.textSecondary, fontSize = 14.sp)
            }
        } else {
            items(scheduled, key = { "timer_${it.id}" }, contentType = { "timer" }) { rec ->
                var focused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardCorner)
                        .background(if (focused) colors.surfaceElevated else colors.surface)
                        .border(if (focused) 2.dp else 1.dp, if (focused) colors.focusBorder else colors.badgeBorder, cardCorner)
                        .onFocusChanged { focused = it.isFocused || it.hasFocus }
                        .clickable { onCancelScheduled(rec) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    RecBadge(strings.dvrRecordingBadge)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rec.title, color = colors.white, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = listOfNotNull(
                            (if (!rec.isSeriesRule && rec.startMs > 0L && rec.startMs != Long.MAX_VALUE) {
                                recordingTimeFmt.format(java.time.Instant.ofEpochMilli(rec.startMs))
                            } else rec.timeLabel).takeIf { it.isNotBlank() },
                            rec.channelName,
                            strings.dvrRecordSeries.takeIf { rec.isSeriesRule }
                        ).joinToString(" • ")
                        if (sub.isNotBlank()) Text(sub, color = colors.textSecondary, fontSize = 12.sp)
                    }
                    if (focused) {
                        Text(
                            if (rec.isSeriesRule) strings.dvrCancelSeries else strings.dvrCancelRecording,
                            color = colors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (recordings.isNotEmpty()) {
            item(key = "dvr_recordings_row") {
                CatalogRowSection(
                    row = CatalogRow(
                        id = "dvr_recordings",
                        title = strings.liveDvrRecordings,
                        style = RowStyle.POSTER,
                        items = recordings
                    ),
                    onItemFocus = {},
                    onItemClick = onOpenRecording,
                    onContinueWatchingOptions = {},
                    onPosterOptions = { rec ->
                        if (rec.jellyfinId != null) {
                            deleteRecordingTarget = rec
                        }
                    }
                )
            }
        }
    }
    if (channelDigitBuffer.isNotEmpty()) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = topPadding, end = 40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.navBarBackground)
                .border(1.dp, colors.accent, RoundedCornerShape(8.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "CH $channelDigitBuffer",
                color = colors.white,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
    }
}

/**
 * Clock time in the app language that follows the TV's 12/24-hour setting (never a hard-coded
 * "HH:mm"), optionally after a date ([datePrefix] is a date skeleton such as "EEEdMMM").
 */
@Composable
private fun rememberLiveTvClockFormatter(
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
private fun RecBadge(label: String) {
    Box(
        modifier = Modifier
            .padding(bottom = 3.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFFD32F2F))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun LiveTvChipButton(
    label: String,
    selected: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(50)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(shape)
            .background(
                when {
                    focused -> colors.white
                    selected -> colors.accent
                    else -> colors.surface
                }
            )
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) colors.accent else colors.badgeBorder,
                shape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (focused) colors.deepBlack else colors.white,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            color = if (focused) colors.deepBlack else colors.white,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private val DVR_PRE_PADDING_MINUTES = listOf(0, 2, 5, 10)
private val DVR_POST_PADDING_MINUTES = listOf(0, 5, 10, 15, 30)

/** Hold-OK / EPG program menu: watch live, favorite channel, and configure/schedule/cancel DVR timers. */
@Composable
internal fun LiveTvProgramDialog(
    channel: LiveTvChannel,
    selectedProgram: com.seerflix.tv.core.model.LiveTvProgram? = null,
    onWatch: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onRecord: (programId: String, series: Boolean, options: com.seerflix.tv.core.model.DvrTimerOptions) -> Unit,
    onCancel: (timerId: String) -> Unit,
    onCancelSeries: (seriesTimerId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val programTimeFmt = rememberLiveTvClockFormatter(strings.languageCode)
    val firstFocus = remember { FocusRequester() }
    // null = keep the server's recording defaults (Dashboard → Live TV).
    var prePaddingMin by remember { mutableStateOf<Int?>(null) }
    var postPaddingMin by remember { mutableStateOf<Int?>(null) }
    var recordNewOnly by remember { mutableStateOf<Boolean?>(null) }
    var recordAnyChannel by remember { mutableStateOf<Boolean?>(null) }
    fun toggleLabel(value: Boolean?) = when (value) {
        null -> strings.commonDefault
        true -> strings.optionOn
        false -> strings.optionOff
    }
    // Default → On → Off → Default
    fun nextToggle(value: Boolean?): Boolean? = when (value) {
        null -> true
        true -> false
        false -> null
    }

    val programs = remember(channel, selectedProgram) {
        if (selectedProgram != null) listOf(selectedProgram)
        else listOfNotNull(channel.currentProgram, channel.nextProgram)
    }
    val hasSeriesOption = remember(programs) { programs.any { it.isSeries && it.seriesTimerId.isNullOrBlank() } }
    val hasRecordableProgram = remember(programs) { programs.any { it.timerId.isNullOrBlank() || (it.isSeries && it.seriesTimerId.isNullOrBlank()) } }

    fun currentOptions() = com.seerflix.tv.core.model.DvrTimerOptions(
        prePaddingSeconds = prePaddingMin?.let { it * 60 },
        postPaddingSeconds = postPaddingMin?.let { it * 60 },
        recordNewOnly = recordNewOnly,
        recordAnyChannel = recordAnyChannel
    )

    Dialog(onDismissRequest = onDismiss) {
        // Inside the Dialog: requested from the parent, focus could fire before the dialog
        // window's content is attached and silently fail on slow sticks.
        LaunchedEffect(Unit) {
            repeat(5) {
                withFrameNanos { }
                if (runCatching { firstFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
        Column(
            modifier = Modifier
                .width(600.dp)
                .clip(RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(channel.name, color = colors.white, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (channel.isFavorite) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(18.dp))
                }
            }
            Text(strings.dvrProgramOptions, color = colors.textSecondary, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                DvrMenuButton(strings.dvrWatchLive, onWatch, Modifier.weight(1f).focusRequester(firstFocus))
                DvrMenuButton(
                    label = if (channel.isFavorite) strings.liveFavoriteRemove else strings.liveFavoriteAdd,
                    onClick = onToggleFavorite,
                    modifier = Modifier.weight(1f)
                )
            }

            if (hasRecordableProgram) {
                // Pre-padding selector
                Text(strings.dvrPrePadding, color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveTvChipButton(
                        label = strings.commonDefault,
                        selected = prePaddingMin == null,
                        onClick = { prePaddingMin = null }
                    )
                    DVR_PRE_PADDING_MINUTES.forEach { mins ->
                        LiveTvChipButton(
                            label = strings.dvrPaddingMinutes.format(mins),
                            selected = prePaddingMin == mins,
                            onClick = { prePaddingMin = mins }
                        )
                    }
                }
                // Post-padding selector
                Text(strings.dvrPostPadding, color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveTvChipButton(
                        label = strings.commonDefault,
                        selected = postPaddingMin == null,
                        onClick = { postPaddingMin = null }
                    )
                    DVR_POST_PADDING_MINUTES.forEach { mins ->
                        LiveTvChipButton(
                            label = strings.dvrPaddingMinutes.format(mins),
                            selected = postPaddingMin == mins,
                            onClick = { postPaddingMin = mins }
                        )
                    }
                }
                if (hasSeriesOption) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiveTvChipButton(
                            label = "${strings.dvrRecordNewOnly}: ${toggleLabel(recordNewOnly)}",
                            selected = recordNewOnly == true,
                            onClick = { recordNewOnly = nextToggle(recordNewOnly) }
                        )
                        LiveTvChipButton(
                            label = "${strings.dvrRecordAnyChannel}: ${toggleLabel(recordAnyChannel)}",
                            selected = recordAnyChannel == true,
                            onClick = { recordAnyChannel = nextToggle(recordAnyChannel) }
                        )
                    }
                }
            }

            programs.forEach { program ->
                val range = com.seerflix.tv.core.data.LiveTvEpgHelper.timeRangeLabel(program, programTimeFmt)
                Text(
                    "${program.title}${if (range.isNotBlank()) "  •  $range" else ""}",
                    color = colors.white,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp)
                )
                if (!program.overview.isNullOrBlank()) {
                    Text(
                        text = program.overview,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val timerId = program.timerId
                if (!timerId.isNullOrBlank()) {
                    DvrMenuButton(strings.dvrCancelRecording, { onCancel(timerId) })
                } else {
                    DvrMenuButton(strings.dvrRecord, { onRecord(program.id, false, currentOptions()) })
                }
                val seriesTimerId = program.seriesTimerId
                if (!seriesTimerId.isNullOrBlank()) {
                    DvrMenuButton(strings.dvrCancelSeries, { onCancelSeries(seriesTimerId) })
                } else if (program.isSeries) {
                    DvrMenuButton(strings.dvrRecordSeries, { onRecord(program.id, true, currentOptions()) })
                }
            }
        }
    }
}

@Composable
private fun DvrMenuButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.white else colors.secondaryButtonBg)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(label, color = if (focused) colors.deepBlack else colors.white, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

private val EpgCellShape = RoundedCornerShape(8.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpgProgramCell(
    cell: com.seerflix.tv.core.data.LiveTvEpgHelper.EpgCell,
    timeFmt: java.time.format.DateTimeFormatter,
    noProgramLabel: String,
    recordingLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    var cellFocused by remember { mutableStateOf(false) }
    val prog = cell.program
    val bg = when {
        cellFocused -> colors.white
        cell.isCurrent -> colors.accent.copy(alpha = 0.24f)
        prog != null -> colors.surface
        else -> colors.surface.copy(alpha = 0.45f)
    }
    val fg = if (cellFocused) colors.deepBlack else colors.white
    val subFg = if (cellFocused) colors.deepBlack.copy(alpha = 0.72f) else colors.textSecondary
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(64.dp)
            .clip(EpgCellShape)
            .background(bg)
            .border(
                if (cellFocused) 2.dp else 1.dp,
                when {
                    cellFocused -> colors.accent
                    cell.isCurrent -> colors.accent.copy(alpha = 0.65f)
                    else -> colors.badgeBorder
                },
                EpgCellShape
            )
            .onFocusChanged { cellFocused = it.isFocused || it.hasFocus }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (prog?.isRecording == true) RecBadge(recordingLabel)
            Text(
                text = prog?.title ?: noProgramLabel,
                color = if (prog != null) fg else colors.textMuted,
                fontSize = 12.sp,
                fontWeight = if (cell.isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val progRange = prog?.let { com.seerflix.tv.core.data.LiveTvEpgHelper.timeRangeLabel(it, timeFmt) }
        if (prog != null && !progRange.isNullOrBlank()) {
            Text(
                text = progRange,
                color = subFg,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
