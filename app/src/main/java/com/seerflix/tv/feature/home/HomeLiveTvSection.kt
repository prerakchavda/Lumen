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


/** The three pages of the Live TV tab. */
internal enum class LiveTvView { GUIDE, ON_NOW, RECORDINGS }

/** What the detail panel above the guide describes: the focused channel and programme. */
@androidx.compose.runtime.Immutable
internal data class LiveTvFocusTarget(
    val channel: LiveTvChannel,
    val program: com.seerflix.tv.core.model.LiveTvProgram?
)

private val EPG_CHANNEL_COLUMN = 200.dp
private val EPG_ROW_HEIGHT = 52.dp
private val LIVE_HERO_HEIGHT = 128.dp
private val LiveRed = Color(0xFFE53935)

/** Category tint of a guide cell (sports green, movies purple, news blue, kids amber). */
internal fun liveCategoryColor(category: com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory): Color? =
    when (category) {
        com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory.SPORTS -> Color(0xFF43A047)
        com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory.MOVIE -> Color(0xFFAB47BC)
        com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory.NEWS -> Color(0xFF1E88E5)
        com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory.KIDS -> Color(0xFFFFB300)
        com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory.OTHER -> null
    }

private fun liveFilterLabel(filter: com.seerflix.tv.core.model.LiveTvFilter, strings: UiStrings): String = when (filter) {
    com.seerflix.tv.core.model.LiveTvFilter.ALL -> strings.liveFilterAll
    com.seerflix.tv.core.model.LiveTvFilter.FAVORITES -> strings.liveFilterFavorites
    com.seerflix.tv.core.model.LiveTvFilter.RECENT -> strings.liveFilterRecent
    com.seerflix.tv.core.model.LiveTvFilter.MOVIES -> strings.liveFilterMovies
    com.seerflix.tv.core.model.LiveTvFilter.SPORTS -> strings.liveFilterSports
    com.seerflix.tv.core.model.LiveTvFilter.NEWS -> strings.liveFilterNews
    com.seerflix.tv.core.model.LiveTvFilter.KIDS -> strings.liveFilterKids
}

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
    onDeleteRecording: (String) -> Unit = {},
    recentChannelIds: List<String> = emptyList(),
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

    if (channels.isEmpty() && recordings.isEmpty() && scheduled.isEmpty()) {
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

    var view by rememberSaveable { mutableStateOf(if (channels.isEmpty()) LiveTvView.RECORDINGS else initialView) }
    var selectedFilter by rememberSaveable { mutableStateOf(com.seerflix.tv.core.model.LiveTvFilter.ALL) }
    var selectedGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var showFilterPicker by remember { mutableStateOf(false) }
    var channelDigitBuffer by remember { mutableStateOf("") }
    var notFoundNumber by remember { mutableStateOf<String?>(null) }
    var deleteRecordingTarget by remember { mutableStateOf<UnifiedMediaItem?>(null) }
    LaunchedEffect(channelDigitBuffer, channels) {
        if (channelDigitBuffer.isEmpty()) return@LaunchedEffect
        delay(1500L)
        val num = channelDigitBuffer
        channelDigitBuffer = ""
        val match = com.seerflix.tv.core.data.LiveTvEpgHelper.channelForNumber(channels, num)
        if (match != null) onTuneChannel(match.id) else notFoundNumber = num
    }
    LaunchedEffect(notFoundNumber) {
        if (notFoundNumber != null) {
            delay(1800L)
            notFoundNumber = null
        }
    }
    // "Now" moves on while the guide is open: tick every minute so the now-line, the current
    // programme highlight, the progress bars and the first window follow the clock.
    val nowMs by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            value = System.currentTimeMillis()
        }
    }
    // App language + the TV's 12/24-hour setting (not a hard-coded "HH:mm" / device locale).
    val slotTimeFmt = rememberLiveTvClockFormatter(strings.languageCode)
    val recordingTimeFmt = rememberLiveTvClockFormatter(strings.languageCode, datePrefix = "EEEdMMM")
    val dayFmt = remember(strings.languageCode) {
        val locale = java.util.Locale.forLanguageTag(strings.languageCode)
        java.time.format.DateTimeFormatter
            .ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)
            .withZone(java.time.ZoneId.systemDefault())
    }
    val groups = remember(channels) { com.seerflix.tv.core.data.LiveTvEpgHelper.channelGroups(channels) }
    // Rows shown under the current filter stay until the filter changes: un-favouriting the
    // focused channel under "Favorites" must not pull the row (and focus) out from under the user.
    val shownUnderFilter = remember(selectedFilter, selectedGroup) { mutableSetOf<String>() }
    val filteredChannels = remember(channels, selectedFilter, selectedGroup, recentChannelIds) {
        val base = if (selectedFilter == com.seerflix.tv.core.model.LiveTvFilter.RECENT) {
            // Most recently watched first, like a "last channels" list.
            com.seerflix.tv.core.data.LiveTvEpgHelper.recentChannels(channels, recentChannelIds) +
                channels.filter { it.id in shownUnderFilter && it.id !in recentChannelIds }
        } else {
            channels.filter {
                (selectedFilter.matches(it, recentChannelIds) &&
                    (selectedGroup == null || selectedGroup in it.groups)) || it.id in shownUnderFilter
            }
        }
        base.also { list -> list.forEach { shownUnderFilter += it.id } }
    }

    // The detail panel follows focus; until something is focused it shows the first channel.
    var focusTarget by remember { mutableStateOf<LiveTvFocusTarget?>(null) }
    val heroTarget = focusTarget?.let { t ->
        // Pick up favourite / recording changes made since the target was focused.
        val fresh = channels.firstOrNull { it.id == t.channel.id } ?: t.channel
        val freshProgram = t.program?.let { p -> fresh.programs.firstOrNull { it.id == p.id } ?: p }
        LiveTvFocusTarget(fresh, freshProgram)
    } ?: filteredChannels.firstOrNull()?.let { ch ->
        LiveTvFocusTarget(ch, com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(ch, nowMs).first)
    }
    val onFocusTarget: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit = remember {
        { ch, prog -> focusTarget = LiveTvFocusTarget(ch, prog) }
    }

    val baseWindowStartMs = com.seerflix.tv.core.data.LiveTvEpgHelper.floorToHalfHour(nowMs)
    var windowOffsetSlots by rememberSaveable { mutableStateOf(0) }
    val windowStartMs = baseWindowStartMs + windowOffsetSlots * com.seerflix.tv.core.data.LiveTvEpgHelper.HALF_HOUR_MS

    deleteRecordingTarget?.let { target ->
        Dialog(onDismissRequest = { deleteRecordingTarget = null }) {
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

    if (showFilterPicker) {
        LiveTvFilterPicker(
            selectedFilter = selectedFilter,
            selectedGroup = selectedGroup,
            groups = groups,
            hasRecent = recentChannelIds.isNotEmpty(),
            onSelect = { filter, group ->
                selectedFilter = filter
                selectedGroup = group
                focusTarget = null
                showFilterPicker = false
            },
            onDismiss = { showFilterPicker = false }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && view != LiveTvView.RECORDINGS) {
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
                hasChannels = channels.isNotEmpty(),
                showJumps = view == LiveTvView.GUIDE,
                windowOffsetSlots = windowOffsetSlots,
                onJump = { targetMs ->
                    windowOffsetSlots = if (targetMs == null) 0
                    else com.seerflix.tv.core.data.LiveTvEpgHelper.slotOffsetFor(baseWindowStartMs, targetMs)
                },
                nowMs = nowMs,
                clockFmt = slotTimeFmt,
                entryFocusRequester = entryFocusRequester
            )
            Spacer(Modifier.height(10.dp))
            if (view != LiveTvView.RECORDINGS && heroTarget != null) {
                LiveTvHeroPanel(
                    target = heroTarget,
                    nowMs = nowMs,
                    timeFmt = slotTimeFmt,
                    dayFmt = dayFmt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(LIVE_HERO_HEIGHT)
                )
                Spacer(Modifier.height(10.dp))
            }
            when (view) {
                LiveTvView.GUIDE -> LiveTvGuideGrid(
                    channels = filteredChannels,
                    nowMs = nowMs,
                    windowStartMs = windowStartMs,
                    windowOffsetSlots = windowOffsetSlots,
                    onShiftWindow = { delta ->
                        windowOffsetSlots = (windowOffsetSlots + delta)
                            .coerceIn(0, com.seerflix.tv.core.data.LiveTvEpgHelper.MAX_WINDOW_OFFSET_SLOTS)
                    },
                    slotTimeFmt = slotTimeFmt,
                    dayFmt = dayFmt,
                    filterLabel = selectedGroup ?: liveFilterLabel(selectedFilter, strings),
                    filterActive = selectedGroup != null || selectedFilter != com.seerflix.tv.core.model.LiveTvFilter.ALL,
                    onOpenFilters = { showFilterPicker = true },
                    onTuneChannel = onTuneChannel,
                    onOpenChannelMenu = onOpenChannelMenu,
                    onFocusTarget = onFocusTarget
                )
                LiveTvView.ON_NOW -> LiveTvOnNowHub(
                    channels = channels,
                    nowMs = nowMs,
                    recentChannelIds = recentChannelIds,
                    timeFmt = slotTimeFmt,
                    onTuneChannel = onTuneChannel,
                    onOpenChannelMenu = onOpenChannelMenu,
                    onFocusTarget = onFocusTarget
                )
                LiveTvView.RECORDINGS -> LiveTvRecordingsPage(
                    scheduled = scheduled,
                    recordings = recordings,
                    recordingTimeFmt = recordingTimeFmt,
                    onCancelScheduled = onCancelScheduled,
                    onOpenRecording = onOpenRecording,
                    onDeleteRecording = { deleteRecordingTarget = it }
                )
            }
        }

        // Typed channel number, with the channel it will tune to (TiviMate-style).
        val typedPreview = remember(channelDigitBuffer, channels) {
            com.seerflix.tv.core.data.LiveTvEpgHelper.channelForNumber(channels, channelDigitBuffer, allowPrefix = true)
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

        if (dvrFeedback != null) {
            val text = when {
                dvrFeedback == "single" -> strings.dvrRecordingSet
                dvrFeedback == "series" -> strings.dvrSeriesSet
                dvrFeedback == "cancelled" -> strings.dvrCancelled
                else -> strings.dvrFailed.format(dvrFeedback.removePrefix("error:"))
            }
            val isError = dvrFeedback.startsWith("error:")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.dialogSurface)
                    .border(1.dp, if (isError) LiveRed else colors.matchGreen, RoundedCornerShape(50))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isError) LiveRed else colors.matchGreen)
                )
                Text(text, color = colors.white, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LiveTvTopBar(
    view: LiveTvView,
    onSelectView: (LiveTvView) -> Unit,
    hasChannels: Boolean,
    showJumps: Boolean,
    windowOffsetSlots: Int,
    onJump: (Long?) -> Unit,
    nowMs: Long,
    clockFmt: java.time.format.DateTimeFormatter,
    entryFocusRequester: FocusRequester?
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val views = buildList {
            if (hasChannels) {
                add(LiveTvView.GUIDE to (strings.liveTabGuide to Icons.Filled.GridView))
                add(LiveTvView.ON_NOW to (strings.liveTabOnNow to Icons.Filled.LiveTv))
            }
            add(LiveTvView.RECORDINGS to (strings.liveTabRecordings to Icons.Filled.VideoLibrary))
        }
        views.forEachIndexed { idx, (v, labelIcon) ->
            LiveTvChipButton(
                label = labelIcon.first,
                icon = labelIcon.second,
                selected = view == v,
                onClick = { onSelectView(v) },
                modifier = if (idx == 0 && entryFocusRequester != null) Modifier.focusRequester(entryFocusRequester) else Modifier,
                large = true
            )
        }
        Spacer(Modifier.weight(1f))
        if (showJumps) {
            val primeTime = remember(nowMs / 60_000L) { com.seerflix.tv.core.data.LiveTvEpgHelper.nextLocalHour(nowMs, 20) }
            val tomorrow = remember(nowMs / 60_000L) { com.seerflix.tv.core.data.LiveTvEpgHelper.tomorrowAt(nowMs, 8) }
            val base = com.seerflix.tv.core.data.LiveTvEpgHelper.floorToHalfHour(nowMs)
            val primeSlot = com.seerflix.tv.core.data.LiveTvEpgHelper.slotOffsetFor(base, primeTime)
            val tomorrowSlot = com.seerflix.tv.core.data.LiveTvEpgHelper.slotOffsetFor(base, tomorrow)
            LiveTvChipButton(
                label = strings.liveGridNow,
                selected = windowOffsetSlots == 0,
                onClick = { onJump(null) }
            )
            if (primeSlot > 0) {
                LiveTvChipButton(
                    label = strings.liveJumpPrimeTime,
                    selected = windowOffsetSlots == primeSlot,
                    onClick = { onJump(primeTime) }
                )
            }
            LiveTvChipButton(
                label = strings.liveJumpTomorrow,
                selected = windowOffsetSlots == tomorrowSlot,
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
    showHint: Boolean = true
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val channel = target.channel
    val program = target.program
    val shape = RoundedCornerShape(SeerflixTokens.spec.cardCornerRadiusDp.dp.coerceAtLeast(8.dp))
    val category = com.seerflix.tv.core.data.LiveTvEpgHelper.categoryOf(program)
    val tint = liveCategoryColor(category) ?: colors.accent
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(colors.surfaceElevated, colors.surface.copy(alpha = 0.92f))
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
                    Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(13.dp))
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
                    if (program.isLive && airingNow) LiveBadge(strings.liveBadgeLive, LiveRed)
                    if (program.isPremiere) LiveBadge(strings.liveBadgeNew, colors.accent)
                    if (program.isRecording) LiveBadge(strings.dvrRecordingBadge, Color(0xFFD32F2F))
                    if (category != com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory.OTHER) {
                        val label = when (category) {
                            com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory.SPORTS -> strings.liveFilterSports
                            com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory.MOVIE -> strings.liveFilterMovies
                            com.seerflix.tv.core.data.LiveTvEpgHelper.ProgramCategory.NEWS -> strings.liveFilterNews
                            else -> strings.liveFilterKids
                        }
                        LiveBadge(label, tint, outlined = true)
                    }
                    val meta = listOfNotNull(
                        listOfNotNull(program.seasonEpisodeLabel, program.episodeTitle).joinToString(" · ").takeIf { it.isNotBlank() },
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
                val range = com.seerflix.tv.core.data.LiveTvEpgHelper.timeRangeLabel(program, timeFmt)
                val airingNow = nowMs >= program.startMs && nowMs < program.endMs
                val timing = when {
                    airingNow -> strings.liveMinutesLeft.format(((program.endMs - nowMs + 59_999L) / 60_000L).toInt())
                    program.startMs > nowMs && program.startMs - nowMs < 3_600_000L ->
                        strings.liveStartsIn.format(((program.startMs - nowMs + 59_999L) / 60_000L).toInt())
                    program.startMs > nowMs -> {
                        val sameDay = java.time.Instant.ofEpochMilli(program.startMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate() ==
                            java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        if (sameDay) null else dayFmt.format(java.time.Instant.ofEpochMilli(program.startMs))
                    }
                    else -> null
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                .aspectRatio(16f / 9f)
                .background(
                    Brush.linearGradient(listOf(tint.copy(alpha = 0.35f), colors.deepBlack))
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
                            0f to colors.surface.copy(alpha = 0.9f),
                            0.35f to Color.Transparent
                        )
                    )
            )
        }
    }
}

@Composable
private fun LiveBadge(label: String, color: Color, outlined: Boolean = false) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .then(
                if (outlined) Modifier.border(1.dp, color, RoundedCornerShape(4.dp))
                else Modifier.background(color)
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
internal fun LiveProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 4.dp) {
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

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun LiveTvGuideGrid(
    channels: List<LiveTvChannel>,
    nowMs: Long,
    windowStartMs: Long,
    windowOffsetSlots: Int,
    onShiftWindow: (Int) -> Unit,
    slotTimeFmt: java.time.format.DateTimeFormatter,
    dayFmt: java.time.format.DateTimeFormatter,
    filterLabel: String,
    filterActive: Boolean,
    onOpenFilters: () -> Unit,
    onTuneChannel: (String) -> Unit,
    onOpenChannelMenu: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit,
    onFocusTarget: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val timeSlots = remember(windowStartMs) { com.seerflix.tv.core.data.LiveTvEpgHelper.timeSlots(windowStartMs) }
    val nowFraction = com.seerflix.tv.core.data.LiveTvEpgHelper.nowLineFraction(windowStartMs, nowMs)
    val maxOffset = com.seerflix.tv.core.data.LiveTvEpgHelper.MAX_WINDOW_OFFSET_SLOTS
    val step = com.seerflix.tv.core.data.LiveTvEpgHelper.SCROLL_SLOTS
    val listState = rememberLazyListState()
    LaunchedEffect(filterLabel) { runCatching { listState.scrollToItem(0) } }

    Column(modifier = Modifier.fillMaxSize()) {
        // Time ruler: filter button over the channel column, then the half-hour marks.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.width(EPG_CHANNEL_COLUMN)) {
                LiveTvChipButton(
                    label = "$filterLabel  ▾",
                    icon = Icons.Filled.FilterList,
                    selected = filterActive,
                    onClick = onOpenFilters
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceElevated.copy(alpha = 0.7f))
                    .drawWithCache {
                        val line = 2.dp.toPx()
                        onDrawWithContent {
                            drawContent()
                            if (nowFraction != null) {
                                val x = size.width * nowFraction
                                drawRect(
                                    color = LiveRed,
                                    topLeft = androidx.compose.ui.geometry.Offset(x - line / 2f, 0f),
                                    size = androidx.compose.ui.geometry.Size(line, size.height)
                                )
                            }
                        }
                    }
            ) {
                Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    timeSlots.forEachIndexed { idx, slotMs ->
                        val label = slotTimeFmt.format(java.time.Instant.ofEpochMilli(slotMs))
                        // The first mark also names the day when the window isn't today.
                        val withDay = idx == 0 && windowOffsetSlots > 0 &&
                            java.time.Instant.ofEpochMilli(slotMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate() !=
                            java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        Text(
                            text = if (withDay) "${dayFmt.format(java.time.Instant.ofEpochMilli(slotMs))} $label" else label,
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
        Spacer(Modifier.height(6.dp))

        if (channels.isEmpty()) {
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
            items(channels, key = { "grid_${it.id}" }, contentType = { "epg_row" }) { ch ->
                val cells = remember(ch, windowStartMs, nowMs) {
                    com.seerflix.tv.core.data.LiveTvEpgHelper.cellsForWindow(ch, windowStartMs, nowMs)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EpgChannelCell(
                        channel = ch,
                        onClick = { onTuneChannel(ch.id) },
                        onLongClick = {
                            val (cur, nxt) = com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(ch, System.currentTimeMillis())
                            onOpenChannelMenu(ch.copy(currentProgram = cur, nextProgram = nxt), cur)
                        },
                        onFocused = {
                            onFocusTarget(ch, com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(ch, System.currentTimeMillis()).first)
                        }
                    )

                    // Proportional programme cells for the 3-hour window, with the now-line over them.
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .drawWithCache {
                                val line = 2.dp.toPx()
                                onDrawWithContent {
                                    drawContent()
                                    if (nowFraction != null) {
                                        val x = size.width * nowFraction
                                        drawRect(
                                            color = LiveRed.copy(alpha = 0.85f),
                                            topLeft = androidx.compose.ui.geometry.Offset(x - line / 2f, 0f),
                                            size = androidx.compose.ui.geometry.Size(line, size.height)
                                        )
                                    }
                                }
                            },
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        cells.forEachIndexed { cellIdx, cell ->
                            // Keyed by programme so focus / highlight stay with the programme when the
                            // window shifts; its own composable so a focus move recomposes one cell,
                            // not the whole channel row.
                            // Gaps are keyed by position, so a row without guide data keeps focus too.
                            key(cell.program?.id ?: "gap_$cellIdx") {
                                EpgProgramCell(
                                    cell = cell,
                                    nowMs = nowMs,
                                    windowStartMs = windowStartMs,
                                    timeFmt = slotTimeFmt,
                                    noProgramLabel = strings.liveNoProgramData,
                                    onClick = {
                                        val prog = cell.program
                                        val airing = prog != null && nowMs >= prog.startMs && nowMs < prog.endMs
                                        // OK on what's on now watches it; on a later show it opens record options.
                                        if (prog == null || airing) onTuneChannel(ch.id) else onOpenChannelMenu(ch, prog)
                                    },
                                    onLongClick = { onOpenChannelMenu(ch, cell.program) },
                                    onFocused = { onFocusTarget(ch, cell.program) },
                                    modifier = Modifier
                                        .weight(cell.weightFraction)
                                        .onKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown) {
                                                if (ev.key == Key.DirectionRight && cellIdx == cells.lastIndex && windowOffsetSlots < maxOffset) {
                                                    onShiftWindow(step)
                                                    return@onKeyEvent true
                                                }
                                                if (ev.key == Key.DirectionLeft && cellIdx == 0 && windowOffsetSlots > 0) {
                                                    onShiftWindow(-step)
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
        }
    }
}

@Composable
private fun EpgChannelCell(
    channel: LiveTvChannel,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocused: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(EPG_CHANNEL_COLUMN)
            .height(EPG_ROW_HEIGHT)
            .clip(shape)
            .background(if (focused) colors.white else colors.surface)
            .border(if (focused) 2.dp else 1.dp, if (focused) colors.accent else colors.badgeBorder, shape)
            .onFocusChanged {
                val f = it.isFocused || it.hasFocus
                if (f && !focused) onFocused()
                focused = f
            }
            // OK = watch live, hold OK = options / favourite.
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = channel.number?.takeIf { it.isNotBlank() } ?: "",
            color = if (focused) colors.deepBlack else colors.accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            modifier = Modifier.width(34.dp)
        )
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 32.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (focused) colors.deepBlack.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.06f)),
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
            color = if (focused) colors.deepBlack else colors.white,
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
                tint = Color(0xFFFFB300),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

/** "What's on" hub: rows of live tiles (recent, favourites, by category, every channel). */
@Composable
private fun LiveTvOnNowHub(
    channels: List<LiveTvChannel>,
    nowMs: Long,
    recentChannelIds: List<String>,
    timeFmt: java.time.format.DateTimeFormatter,
    onTuneChannel: (String) -> Unit,
    onOpenChannelMenu: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit,
    onFocusTarget: (LiveTvChannel, com.seerflix.tv.core.model.LiveTvProgram?) -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val sections = remember(channels, nowMs, recentChannelIds) {
        com.seerflix.tv.core.data.LiveTvEpgHelper.onNowSections(channels, nowMs, recentChannelIds)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(sections, key = { it.first.name }, contentType = { "on_now_row" }) { (section, list) ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = when (section) {
                        com.seerflix.tv.core.data.LiveTvEpgHelper.OnNowSection.RECENT -> strings.liveSectionRecent
                        com.seerflix.tv.core.data.LiveTvEpgHelper.OnNowSection.FAVORITES -> strings.liveSectionFavorites
                        com.seerflix.tv.core.data.LiveTvEpgHelper.OnNowSection.SPORTS -> strings.liveSectionSports
                        com.seerflix.tv.core.data.LiveTvEpgHelper.OnNowSection.MOVIES -> strings.liveSectionMovies
                        com.seerflix.tv.core.data.LiveTvEpgHelper.OnNowSection.NEWS -> strings.liveSectionNews
                        com.seerflix.tv.core.data.LiveTvEpgHelper.OnNowSection.KIDS -> strings.liveSectionKids
                        com.seerflix.tv.core.data.LiveTvEpgHelper.OnNowSection.ALL -> strings.liveSectionAll
                    },
                    color = colors.white,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 24.dp)
                ) {
                    items(list, key = { "${section.name}_${it.id}" }, contentType = { "on_now_tile" }) { ch ->
                        OnNowTile(
                            channel = ch,
                            nowMs = nowMs,
                            timeFmt = timeFmt,
                            onClick = { onTuneChannel(ch.id) },
                            onLongClick = { onOpenChannelMenu(ch, ch.currentProgram) },
                            onFocused = { onFocusTarget(ch, ch.currentProgram) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnNowTile(
    channel: LiveTvChannel,
    nowMs: Long,
    timeFmt: java.time.format.DateTimeFormatter,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocused: () -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.cardCornerRadiusDp.dp.coerceAtLeast(6.dp))
    var focused by remember { mutableStateOf(false) }
    val program = channel.currentProgram
    val tint = liveCategoryColor(com.seerflix.tv.core.data.LiveTvEpgHelper.categoryOf(program)) ?: colors.accent
    Column(
        modifier = Modifier
            .width(232.dp)
            .onFocusChanged {
                val f = it.isFocused || it.hasFocus
                if (f && !focused) onFocused()
                focused = f
            }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(shape)
                .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.45f), colors.deepBlack)))
                .border(if (focused) 3.dp else 1.dp, if (focused) colors.white else colors.badgeBorder, shape)
        ) {
            val art = program?.imageUrl?.takeIf { program.imageIsLandscape }
            var artFailed by remember(art) { mutableStateOf(false) }
            if (art != null && !artFailed) {
                SizedAsyncImage(
                    url = art,
                    contentDescription = null,
                    width = 232.dp,
                    height = 130.dp,
                    modifier = Modifier.fillMaxSize(),
                    onError = { artFailed = true }
                )
            } else {
                SizedAsyncImage(
                    url = channel.logoUrl,
                    contentDescription = channel.name,
                    width = 110.dp,
                    height = 62.dp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(width = 110.dp, height = 62.dp)
                )
            }
            // Bottom scrim for the progress bar.
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                if (!channel.number.isNullOrBlank()) {
                    Text(channel.number, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                Text(
                    channel.name,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp)
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (program?.isRecording == true) LiveBadge(strings.dvrRecordingBadge, Color(0xFFD32F2F))
                if (program?.isLive == true) LiveBadge(strings.liveBadgeLive, LiveRed)
            }
            if (program != null && program.endMs > program.startMs) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        strings.liveMinutesLeft.format(((program.endMs - nowMs + 59_999L) / 60_000L).toInt().coerceAtLeast(0)),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    LiveProgressBar(program.progressFraction(nowMs), colors.accent, Modifier.fillMaxWidth(), height = 3.dp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = program?.title ?: strings.liveStream,
            color = if (focused) colors.white else colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val next = channel.nextProgram
        if (next != null) {
            val at = if (next.startMs > 0L) timeFmt.format(java.time.Instant.ofEpochMilli(next.startMs)) else next.timeRangeLabel
            Text(
                text = strings.liveNextAt.format(next.title, at),
                color = colors.textMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LiveTvRecordingsPage(
    scheduled: List<ScheduledRecording>,
    recordings: List<UnifiedMediaItem>,
    recordingTimeFmt: java.time.format.DateTimeFormatter,
    onCancelScheduled: (ScheduledRecording) -> Unit,
    onOpenRecording: (UnifiedMediaItem) -> Unit,
    onDeleteRecording: (UnifiedMediaItem) -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val cardCorner = RoundedCornerShape(SeerflixTokens.spec.cardCornerRadiusDp.dp)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "dvr_recordings_header") {
            Text(strings.liveDvrRecordings, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (recordings.isEmpty()) {
            item(key = "dvr_recordings_empty") {
                Text(strings.liveRecordingsEmpty, color = colors.textSecondary, fontSize = 14.sp)
            }
        } else {
            item(key = "dvr_recordings_row") {
                CatalogRowSection(
                    row = CatalogRow(
                        id = "dvr_recordings",
                        title = "",
                        style = RowStyle.POSTER,
                        items = recordings
                    ),
                    onItemFocus = {},
                    onItemClick = onOpenRecording,
                    onContinueWatchingOptions = {},
                    onPosterOptions = { rec -> if (rec.jellyfinId != null) onDeleteRecording(rec) }
                )
            }
        }
        item(key = "dvr_scheduled_header") {
            Text(
                text = strings.dvrScheduled,
                color = colors.white,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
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
    }
}

@Composable
private fun LiveTvFilterPicker(
    selectedFilter: com.seerflix.tv.core.model.LiveTvFilter,
    selectedGroup: String?,
    groups: List<String>,
    hasRecent: Boolean,
    onSelect: (com.seerflix.tv.core.model.LiveTvFilter, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            repeat(5) {
                withFrameNanos { }
                if (runCatching { firstFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
        Column(
            modifier = Modifier
                .width(420.dp)
                .heightIn(max = 480.dp)
                .clip(RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val filters = com.seerflix.tv.core.model.LiveTvFilter.entries
                .filter { it != com.seerflix.tv.core.model.LiveTvFilter.RECENT || hasRecent }
            // Focus starts on the current choice (or the first entry if it is no longer offered).
            val focusKey = selectedGroup?.takeIf { it in groups }?.let { "g:$it" }
                ?: selectedFilter.takeIf { it in filters }?.let { "f:${it.name}" }
                ?: "f:${filters.first().name}"
            filters.forEach { filter ->
                val isSelected = selectedGroup == null && selectedFilter == filter
                DvrMenuButton(
                    label = (if (isSelected) "✓  " else "") + liveFilterLabel(filter, strings),
                    onClick = { onSelect(filter, null) },
                    modifier = if (focusKey == "f:${filter.name}") Modifier.focusRequester(firstFocus) else Modifier
                )
            }
            if (groups.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                groups.forEach { group ->
                    val isSelected = selectedGroup == group
                    DvrMenuButton(
                        label = (if (isSelected) "✓  " else "") + group,
                        onClick = { onSelect(com.seerflix.tv.core.model.LiveTvFilter.ALL, group) },
                        modifier = if (focusKey == "g:$group") Modifier.focusRequester(firstFocus) else Modifier
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTvNumberOverlay(
    digits: String,
    channel: LiveTvChannel?,
    notFound: Boolean,
    modifier: Modifier = Modifier
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.navBarBackground)
            .border(1.dp, if (notFound) LiveRed else colors.accent, RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (notFound) {
            Text(strings.liveNoChannelNumber.format(digits), color = colors.white, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        } else {
            Text("CH $digits", color = colors.white, fontSize = 22.sp, fontWeight = FontWeight.Black)
            if (channel != null) {
                SizedAsyncImage(
                    url = channel.logoUrl,
                    contentDescription = null,
                    width = 36.dp,
                    height = 24.dp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 36.dp, height = 24.dp)
                )
                Column {
                    Text(
                        listOfNotNull(channel.number, channel.name).joinToString("  "),
                        color = colors.white,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    channel.currentProgram?.title?.let {
                        Text(it, color = colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                    }
                }
            }
        }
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
    modifier: Modifier = Modifier,
    large: Boolean = false,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(50)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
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
            .padding(horizontal = if (large) 16.dp else 12.dp, vertical = if (large) 7.dp else 6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (focused) colors.deepBlack else colors.white,
                modifier = Modifier.size(if (large) 16.dp else 14.dp)
            )
        }
        Text(
            text = label,
            color = if (focused) colors.deepBlack else colors.white,
            fontSize = if (large) 14.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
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
    val dayFmt = remember(strings.languageCode) {
        val locale = java.util.Locale.forLanguageTag(strings.languageCode)
        java.time.format.DateTimeFormatter
            .ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)
            .withZone(java.time.ZoneId.systemDefault())
    }
    val firstFocus = remember { FocusRequester() }
    // null = keep the server's recording defaults (Dashboard → Live TV).
    var prePaddingMin by remember { mutableStateOf<Int?>(null) }
    var postPaddingMin by remember { mutableStateOf<Int?>(null) }
    var recordNewOnly by remember { mutableStateOf<Boolean?>(null) }
    var recordAnyChannel by remember { mutableStateOf<Boolean?>(null) }
    var showRecordingOptions by remember { mutableStateOf(false) }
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
    val nowMs = remember { System.currentTimeMillis() }
    // A later programme can't be watched yet: its primary action is to record it.
    val headline = programs.firstOrNull()
    val isFuture = headline != null && headline.startMs > nowMs

    fun currentOptions() = com.seerflix.tv.core.model.DvrTimerOptions(
        prePaddingSeconds = prePaddingMin?.let { it * 60 },
        postPaddingSeconds = postPaddingMin?.let { it * 60 },
        recordNewOnly = recordNewOnly,
        recordAnyChannel = recordAnyChannel
    )

    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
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
                .width(640.dp)
                .clip(RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiveTvHeroPanel(
                target = LiveTvFocusTarget(channel, headline),
                nowMs = nowMs,
                timeFmt = programTimeFmt,
                dayFmt = dayFmt,
                showHint = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(LIVE_HERO_HEIGHT)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (!isFuture) {
                    DvrMenuButton(
                        strings.dvrWatchLive,
                        onWatch,
                        Modifier.weight(1f).focusRequester(firstFocus),
                        icon = Icons.Filled.PlayArrow,
                        primary = true
                    )
                }
                DvrMenuButton(
                    label = if (channel.isFavorite) strings.liveFavoriteRemove else strings.liveFavoriteAdd,
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .weight(1f)
                        .then(if (isFuture) Modifier.focusRequester(firstFocus) else Modifier),
                    icon = Icons.Filled.Star
                )
            }

            programs.forEachIndexed { idx, program ->
                if (selectedProgram == null) {
                    // Hold-OK on a channel: on-now and up-next, each with its own record buttons.
                    val range = com.seerflix.tv.core.data.LiveTvEpgHelper.timeRangeLabel(program, programTimeFmt)
                    Text(
                        text = (if (idx == 0) "" else "${strings.liveUpNext}  ") +
                            "${program.title}${if (range.isNotBlank()) "  •  $range" else ""}",
                        color = if (idx == 0) colors.white else colors.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    val timerId = program.timerId
                    if (!timerId.isNullOrBlank()) {
                        DvrMenuButton(strings.dvrCancelRecording, { onCancel(timerId) }, Modifier.weight(1f))
                    } else {
                        DvrMenuButton(
                            strings.dvrRecord,
                            { onRecord(program.id, false, currentOptions()) },
                            Modifier.weight(1f),
                            recordDot = true
                        )
                    }
                    val seriesTimerId = program.seriesTimerId
                    if (!seriesTimerId.isNullOrBlank()) {
                        DvrMenuButton(strings.dvrCancelSeries, { onCancelSeries(seriesTimerId) }, Modifier.weight(1f))
                    } else if (program.isSeries) {
                        DvrMenuButton(
                            strings.dvrRecordSeries,
                            { onRecord(program.id, true, currentOptions()) },
                            Modifier.weight(1f),
                            recordDot = true
                        )
                    }
                }
            }

            if (hasRecordableProgram) {
                DvrMenuButton(
                    label = "${strings.dvrPrePadding} / ${strings.dvrPostPadding}  ${if (showRecordingOptions) "▴" else "▾"}",
                    onClick = { showRecordingOptions = !showRecordingOptions },
                    subtle = true
                )
            }
            if (hasRecordableProgram && showRecordingOptions) {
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
        }
    }
}

@Composable
private fun DvrMenuButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    recordDot: Boolean = false,
    primary: Boolean = false,
    subtle: Boolean = false
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    focused -> colors.white
                    primary -> colors.primaryButtonBg.copy(alpha = 0.9f)
                    subtle -> Color.Transparent
                    else -> colors.secondaryButtonBg
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (subtle) 6.dp else 10.dp)
    ) {
        val fg = when {
            focused -> colors.deepBlack
            primary -> colors.primaryButtonFg
            subtle -> colors.textSecondary
            else -> colors.white
        }
        if (recordDot) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE53935))
            )
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        }
        Text(label, color = fg, fontSize = if (subtle) 13.sp else 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val EpgCellShape = RoundedCornerShape(8.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpgProgramCell(
    cell: com.seerflix.tv.core.data.LiveTvEpgHelper.EpgCell,
    nowMs: Long,
    windowStartMs: Long,
    timeFmt: java.time.format.DateTimeFormatter,
    noProgramLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    var cellFocused by remember { mutableStateOf(false) }
    val prog = cell.program
    val ended = prog != null && prog.endMs in 1..nowMs
    val categoryColor = liveCategoryColor(com.seerflix.tv.core.data.LiveTvEpgHelper.categoryOf(prog))
    val bg = when {
        cellFocused -> colors.white
        cell.isCurrent -> colors.accent.copy(alpha = 0.22f)
        prog != null -> colors.surface
        else -> colors.surface.copy(alpha = 0.45f)
    }
    val fg = if (cellFocused) colors.deepBlack else colors.white
    val subFg = if (cellFocused) colors.deepBlack.copy(alpha = 0.72f) else colors.textSecondary
    // Started before the visible window: "‹" like a cut-off programme in a printed guide.
    val continued = prog != null && prog.startMs < windowStartMs
    Box(
        modifier = modifier
            .height(EPG_ROW_HEIGHT)
            .clip(EpgCellShape)
            .background(bg)
            .border(
                if (cellFocused) 2.dp else 1.dp,
                when {
                    cellFocused -> colors.accent
                    cell.isCurrent -> colors.accent.copy(alpha = 0.6f)
                    else -> colors.badgeBorder
                },
                EpgCellShape
            )
            .onFocusChanged {
                val f = it.isFocused || it.hasFocus
                if (f && !cellFocused) onFocused()
                cellFocused = f
            }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
            .graphicsLayer { alpha = if (ended && !cellFocused) 0.55f else 1f }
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
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = if (categoryColor != null) 9.dp else 8.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (prog?.isRecording == true) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE53935))
                    )
                }
                Text(
                    text = (if (continued) "‹ " else "") + (prog?.title ?: noProgramLabel),
                    color = if (prog != null) fg else colors.textMuted,
                    fontSize = 12.sp,
                    fontWeight = if (cell.isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (prog != null) {
                val sub = listOfNotNull(
                    com.seerflix.tv.core.data.LiveTvEpgHelper.timeRangeLabel(prog, timeFmt).takeIf { it.isNotBlank() },
                    prog.episodeTitle ?: prog.seasonEpisodeLabel
                ).joinToString("  ·  ")
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        color = subFg,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (cell.isCurrent && prog != null && !cellFocused) {
            // Thin progress line along the bottom of what is on now.
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(
                        ((nowMs - cell.startMs).toFloat() / (cell.endMs - cell.startMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    )
                    .height(2.dp)
                    .background(colors.accent)
            )
        }
    }
}
