package com.seerflix.tv.feature.iptv

import android.net.Uri
import android.view.ViewGroup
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

// ---- Buttons ----------------------------------------------------------------------------------------

/** Compact button for side panels and headers. */
@Composable
internal fun SmallButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    focused -> colors.white
                    primary -> colors.accent
                    else -> colors.secondaryButtonBg
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (focused) colors.deepBlack else colors.white, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(label, color = if (focused) colors.deepBlack else colors.white, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

// ---- Channel preview ------------------------------------------------------------------------------

/**
 * Small live picture of the focused channel in the side panel. Starts once focus has rested on a
 * channel for a moment, and stops at once when [stopped] (the full player is opening and many
 * lines allow a single connection).
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun ChannelPreviewPlayer(channel: IptvChannel, viewModel: IptvViewModel, stopped: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val colors = SeerflixTokens.colors
    var showingVideo by remember { mutableStateOf(false) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply { playWhenReady = true }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                showingVideo = playbackState == Player.STATE_READY
            }
            override fun onPlayerError(error: PlaybackException) {
                showingVideo = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(channel.streamId, stopped) {
        player.stop()
        player.clearMediaItems()
        showingVideo = false
        if (stopped) return@LaunchedEffect
        // Only for the channel focus rests on, not every row scrolled past.
        delay(PREVIEW_DELAY_MS)
        val (url, userAgent) = viewModel.previewStream(channel) ?: return@LaunchedEffect
        val item = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply { if (url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        val http = OkHttpDataSource.Factory(viewModel.playerHttpClient).setUserAgent(userAgent)
        player.setMediaSource(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)).createMediaSource(item))
        player.prepare()
    }
    Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (!showingVideo) {
            Box(modifier = Modifier.fillMaxSize().background(colors.surfaceElevated), contentAlignment = Alignment.Center) {
                ChannelLogo(channel.logoUrl, size = 64.dp)
            }
        }
    }
}

private const val PREVIEW_DELAY_MS = 900L

// ---- Dialog frame ---------------------------------------------------------------------------------

@Composable
private fun PanelDialog(onDismiss: () -> Unit, width: androidx.compose.ui.unit.Dp = 520.dp, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val colors = SeerflixTokens.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .width(width)
                .heightIn(max = 480.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(14.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) { content() }
    }
}

// ---- Catch-up -------------------------------------------------------------------------------------

/** Past shows of a catch-up channel, newest first, grouped by day. */
@Composable
internal fun CatchupDialog(state: IptvCatchupState, onPlay: (IptvProgramme) -> Unit, onDismiss: () -> Unit) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    PanelDialog(onDismiss, width = 640.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(state.channel.logoUrl, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Text(S.iptvCatchupTitle.format(state.channel.name), color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val nowSec = System.currentTimeMillis() / 1000
        // Panels that flag recorded shows: list only those. Others don't flag any: list the archive window.
        val shows = state.programmes.let { all -> if (all.any { it.hasArchive }) all.filter { it.hasArchive || it.isOnAir(nowSec) } else all }
        when {
            state.loading -> Text(S.iptvCatchupLoading, color = colors.textMuted, fontSize = 14.sp)
            state.failed -> Text(S.iptvCatchupFailed, color = colors.textSecondary, fontSize = 14.sp)
            shows.isEmpty() -> Text(S.iptvCatchupEmpty, color = colors.textSecondary, fontSize = 14.sp)
            else -> {
                LaunchedEffect(Unit) {
                    delay(60)
                    runCatching { first.requestFocus() }
                }
                val today = S.iptvToday
                val yesterday = S.iptvYesterday
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f, fill = false).focusGroup()) {
                    itemsIndexed(shows, key = { _, p -> p.startEpochSec }) { index, p ->
                        val day = dayLabel(p.startEpochSec, today, yesterday)
                        if (index == 0 || dayLabel(shows[index - 1].startEpochSec, today, yesterday) != day) {
                            Text(
                                day,
                                color = colors.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 12.dp, top = if (index == 0) 0.dp else 10.dp, bottom = 4.dp)
                            )
                        }
                        val onAir = p.isOnAir(nowSec)
                        ListRow(
                            selected = false,
                            modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                            onClick = { onPlay(p) },
                            verticalPadding = 7.dp
                        ) { focused ->
                            Text(
                                DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(p.startEpochSec * 1000)),
                                color = if (focused) colors.deepBlack else colors.textMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.width(70.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    p.title,
                                    color = if (focused) colors.deepBlack else colors.white,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                p.description?.let {
                                    Text(it, color = if (focused) colors.deepBlack.copy(alpha = 0.7f) else colors.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (onAir) {
                                Spacer(Modifier.width(8.dp))
                                Text(S.iptvWatchFromStart, color = if (focused) colors.deepBlack else colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        if (state.loading || state.failed || shows.isEmpty()) {
            LaunchedEffect(Unit) {
                delay(60)
                runCatching { first.requestFocus() }
            }
            ActionButton(S.iptvClose, primary = true, modifier = Modifier.focusRequester(first), onClick = onDismiss)
        }
    }
}

private fun dayLabel(epochSec: Long, today: String, yesterday: String): String {
    val cal = Calendar.getInstance()
    val todayStart = cal.apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis / 1000
    return when {
        epochSec >= todayStart -> today
        epochSec >= todayStart - 86_400 -> yesterday
        else -> DateFormat.getDateInstance(DateFormat.FULL).format(Date(epochSec * 1000))
    }
}

// ---- Categories -----------------------------------------------------------------------------------

/** Hold OK on a provider category: move it to the top, or hide it. */
@Composable
internal fun CategoryMenuDialog(
    entry: IptvCategoryEntry,
    pinned: Boolean,
    onTogglePin: () -> Unit,
    onHide: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    PanelDialog(onDismiss, width = 440.dp) {
        LaunchedEffect(Unit) {
            delay(60)
            runCatching { first.requestFocus() }
        }
        Text(entry.name, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        ActionButton(if (pinned) S.iptvRemoveFromTop else S.iptvMoveToTop, primary = true, modifier = Modifier.fillMaxWidth().focusRequester(first)) {
            onTogglePin(); onDismiss()
        }
        ActionButton(S.iptvHideCategory, primary = false, modifier = Modifier.fillMaxWidth()) { onHide(); onDismiss() }
        ActionButton(S.iptvCancel, primary = false, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

/** Brings hidden categories back (all sections). */
@Composable
internal fun HiddenCategoriesDialog(hidden: Map<String, String>, onUnhide: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    PanelDialog(onDismiss) {
        LaunchedEffect(hidden.isEmpty()) {
            delay(60)
            runCatching { first.requestFocus() }
        }
        Text(S.iptvHiddenTitle, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (hidden.isEmpty()) {
            Text(S.iptvHiddenEmpty, color = colors.textSecondary, fontSize = 14.sp)
            ActionButton(S.iptvClose, primary = true, modifier = Modifier.focusRequester(first), onClick = onDismiss)
            return@PanelDialog
        }
        Text(S.iptvHiddenHint, color = colors.textMuted, fontSize = 13.sp)
        val sectionNames = mapOf(
            IptvSection.LIVE.name to S.iptvSectionLive,
            IptvSection.MOVIES.name to S.iptvSectionMovies,
            IptvSection.SERIES.name to S.iptvSectionSeries
        )
        val entries = hidden.entries.sortedWith(compareBy({ it.key.substringBefore(':') }, { it.value.lowercase() }))
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f, fill = false).focusGroup()) {
            itemsIndexed(entries, key = { _, e -> e.key }) { index, e ->
                ListRow(
                    selected = false,
                    modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                    onClick = { onUnhide(e.key) }
                ) { focused ->
                    Text(e.value.ifBlank { e.key.substringAfter(':') }, color = if (focused) colors.deepBlack else colors.white, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(sectionNames[e.key.substringBefore(':')].orEmpty(), color = if (focused) colors.deepBlack.copy(alpha = 0.6f) else colors.textMuted, fontSize = 12.sp)
                }
            }
        }
        ActionButton(S.iptvClose, primary = false, onClick = onDismiss)
    }
}

// ---- Programme details ------------------------------------------------------------------------------

/** A show picked in the guide that isn't on now. */
@Composable
internal fun ProgrammeDialog(
    channel: IptvChannel,
    programme: IptvProgramme,
    onWatchChannel: () -> Unit,
    onWatchCatchup: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    PanelDialog(onDismiss, width = 560.dp) {
        LaunchedEffect(Unit) {
            delay(60)
            runCatching { first.requestFocus() }
        }
        Text(channel.name, color = colors.textSecondary, fontSize = 13.sp)
        Text(programme.title, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            dayLabel(programme.startEpochSec, S.iptvToday, S.iptvYesterday) + " · " + timeRange(programme),
            color = colors.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        programme.description?.let {
            Text(it, color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onWatchCatchup != null) {
                ActionButton(S.iptvWatchFromStart, primary = true, modifier = Modifier.focusRequester(first), onClick = onWatchCatchup)
                ActionButton(S.iptvWatchNow, primary = false, onClick = onWatchChannel)
            } else {
                ActionButton(S.iptvWatchNow, primary = true, modifier = Modifier.focusRequester(first), onClick = onWatchChannel)
            }
            ActionButton(S.iptvClose, primary = false, onClick = onDismiss)
        }
    }
}

// ---- Timeline guide -------------------------------------------------------------------------------

private const val DP_PER_MINUTE = 3.6f
private const val GUIDE_SPAN_MIN = 12 * 60
private val GUIDE_CHANNEL_COLUMN = 176.dp
private val GUIDE_ROW_HEIGHT = 52.dp

/**
 * Live TV as a grid: channels down the side, time across. Every row scrolls together; moving focus
 * along a row scrolls time. OK on a show on now watches the channel; other shows open their details.
 */
@Composable
internal fun IptvGuide(
    state: IptvUiState,
    viewModel: IptvViewModel,
    firstResult: FocusRequester,
    onWatch: (IptvChannel) -> Unit,
    onProgramme: (IptvChannel, IptvProgramme) -> Unit
) {
    val colors = SeerflixTokens.colors
    val guide by viewModel.guide.collectAsStateWithLifecycle()
    var nowSec by remember { mutableStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowSec = System.currentTimeMillis() / 1000
        }
    }
    // Starts on the half hour before the last half hour, so the show on now is fully in view.
    val windowStart = remember { (System.currentTimeMillis() / 1000 / 1800) * 1800 - 1800 }
    val windowEnd = windowStart + GUIDE_SPAN_MIN * 60L
    val timeScroll = rememberScrollState()
    val listState = rememberSaveable(state.itemsKey, saver = LazyListState.Saver) { LazyListState() }
    var focused by remember { mutableStateOf<Pair<IptvChannel, IptvProgramme?>?>(null) }
    val density = LocalDensity.current

    if (state.channels.isEmpty()) {
        EmptyBox(
            when (state.selectedCategoryId) {
                IptvVirtualCategory.FAVORITES -> S.iptvEmptyFavChannels
                IptvVirtualCategory.RECENT -> S.iptvEmptyRecentChannels
                else -> if (state.query.isNotBlank()) S.iptvNoChannelsMatch.format(state.query.trim()) else S.iptvNoChannelsInCategory
            }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Before focus reaches the grid, show what's on the first channel.
        val firstChannel = state.channels.first()
        GuideInfo(focused ?: (firstChannel to guide[firstChannel.streamId]?.firstOrNull { it.isOnAir(nowSec) }), nowSec)
        Spacer(Modifier.height(6.dp))
        // Time ruler, moved by the same scroll as the rows.
        Row(modifier = Modifier.fillMaxWidth().height(22.dp)) {
            Spacer(Modifier.width(GUIDE_CHANNEL_COLUMN))
            Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds().horizontalScroll(timeScroll, enabled = false)) {
                Box(modifier = Modifier.width((GUIDE_SPAN_MIN * DP_PER_MINUTE).dp).fillMaxHeight()) {
                    val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
                    for (slot in 0 until GUIDE_SPAN_MIN / 30) {
                        Text(
                            fmt.format(Date((windowStart + slot * 1800L) * 1000)),
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.offset(x = (slot * 30 * DP_PER_MINUTE).dp + 4.dp)
                        )
                    }
                    NowLine(windowStart, nowSec)
                }
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().focusGroup(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            itemsIndexed(state.channels, key = { _, it -> it.streamId }) { index, channel ->
                LaunchedEffect(channel.streamId) {
                    delay(300)
                    viewModel.requestGuide(channel)
                }
                val rowFocused = focused?.first?.streamId == channel.streamId
                val fav = IptvRepository.favoriteKey(IptvSection.LIVE, channel.streamId) in state.favorites
                Row(modifier = Modifier.fillMaxWidth().height(GUIDE_ROW_HEIGHT).padding(vertical = 2.dp)) {
                    // Channel cell (not focusable: focus lives on the shows).
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .width(GUIDE_CHANNEL_COLUMN)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (rowFocused) colors.surfaceElevated else colors.surface)
                            .padding(horizontal = 8.dp)
                    ) {
                        Text(
                            if (channel.number > 0) channel.number.toString() else "",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.width(34.dp)
                        )
                        ChannelLogo(channel.logoUrl, size = 32.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            channel.name,
                            color = if (rowFocused) colors.white else colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (rowFocused) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (fav) Icon(Icons.Filled.Star, contentDescription = S.iptvFavorite, tint = colors.accent, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds().horizontalScroll(timeScroll)) {
                        Box(modifier = Modifier.width((GUIDE_SPAN_MIN * DP_PER_MINUTE).dp).fillMaxHeight()) {
                            val shows = guide[channel.streamId]?.filter { it.endEpochSec > windowStart && it.startEpochSec < windowEnd }
                            if (shows.isNullOrEmpty()) {
                                // One block where the view is now, so moving onto this row doesn't jump in time.
                                val x = with(density) { timeScroll.value.toDp() }
                                val visible = with(density) { timeScroll.viewportSize.toDp() }.takeIf { it > 0.dp } ?: 400.dp
                                GuideBlock(
                                    title = if (shows == null) S.iptvLoadingGuide else S.iptvGuideNoInfo,
                                    subtitle = null,
                                    onAir = false,
                                    archived = false,
                                    modifier = Modifier
                                        .offset(x = x)
                                        .width(visible)
                                        .then(if (index == 0) Modifier.focusRequester(firstResult) else Modifier),
                                    onFocus = { focused = channel to null },
                                    onClick = { onWatch(channel) },
                                    onLongClick = { viewModel.toggleFavorite(IptvSection.LIVE, channel.streamId) }
                                )
                            } else {
                                val firstOnAir = shows.indexOfFirst { it.isOnAir(nowSec) }.coerceAtLeast(0)
                                shows.forEachIndexed { i, p ->
                                    val start = maxOf(p.startEpochSec, windowStart)
                                    val end = minOf(p.endEpochSec, windowEnd)
                                    val x = ((start - windowStart) / 60f * DP_PER_MINUTE).dp
                                    val w = ((end - start) / 60f * DP_PER_MINUTE).dp.coerceAtLeast(6.dp)
                                    val onAir = p.isOnAir(nowSec)
                                    GuideBlock(
                                        title = p.title,
                                        subtitle = timeRange(p),
                                        onAir = onAir,
                                        archived = p.endEpochSec <= nowSec && channel.hasArchive,
                                        modifier = Modifier
                                            .offset(x = x)
                                            .width(w)
                                            .then(if (index == 0 && i == firstOnAir) Modifier.focusRequester(firstResult) else Modifier),
                                        onFocus = { focused = channel to p },
                                        onClick = { if (p.isOnAir(System.currentTimeMillis() / 1000)) onWatch(channel) else onProgramme(channel, p) },
                                        onLongClick = { viewModel.toggleFavorite(IptvSection.LIVE, channel.streamId) }
                                    )
                                }
                            }
                            NowLine(windowStart, nowSec)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NowLine(windowStart: Long, nowSec: Long) {
    val colors = SeerflixTokens.colors
    Box(
        modifier = Modifier
            .offset(x = ((nowSec - windowStart) / 60f * DP_PER_MINUTE).dp)
            .width(2.dp)
            .fillMaxHeight()
            .background(colors.accent)
    )
}

@Composable
private fun GuideBlock(
    title: String,
    subtitle: String?,
    onAir: Boolean,
    archived: Boolean,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var isFocused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(
                when {
                    isFocused -> colors.white
                    onAir -> colors.surfaceElevated
                    else -> colors.surface
                }
            )
            .onFocusChanged {
                if (it.isFocused && !isFocused) onFocus()
                isFocused = it.isFocused
            }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.align(Alignment.CenterStart)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (archived) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = if (isFocused) colors.deepBlack else colors.textMuted, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    title,
                    color = if (isFocused) colors.deepBlack else if (onAir) colors.white else colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (onAir || isFocused) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            subtitle?.let {
                Text(it, color = if (isFocused) colors.deepBlack.copy(alpha = 0.6f) else colors.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}

/** Top of the guide: the focused show. */
@Composable
private fun GuideInfo(focused: Pair<IptvChannel, IptvProgramme?>?, nowSec: Long) {
    val colors = SeerflixTokens.colors
    Column(modifier = Modifier.fillMaxWidth().height(74.dp)) {
        val (channel, p) = focused ?: return@Column
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(channel.name, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p != null) {
                Text(
                    "  ·  " + timeRange(p) + "  ·  " + when {
                        p.isOnAir(nowSec) -> S.iptvOnNow
                        p.endEpochSec <= nowSec -> S.iptvCatchup
                        else -> S.iptvLater
                    },
                    color = colors.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
        Text(p?.title ?: S.iptvGuideNoInfo, color = colors.white, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        p?.description?.let {
            Text(it, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
