package com.seerflix.tv.feature.iptv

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.VIDEO_ASPECT_RATIO
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

// ---- Buttons ----------------------------------------------------------------------------------------

/** Compact glass button for headers and hero bars. */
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
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    focused && primary -> colors.accent
                    focused -> TiviPalette.rowFocused
                    primary -> colors.accent.copy(alpha = 0.24f)
                    else -> TiviPalette.cardSurface
                }
            )
            .border(
                width = if (focused) 1.5.dp else 1.dp,
                color = when {
                    focused -> colors.accent
                    primary -> colors.accent.copy(alpha = 0.55f)
                    else -> TiviPalette.hairline
                },
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (focused || primary) TiviPalette.textPrimary else TiviPalette.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            label,
            color = if (focused || primary) TiviPalette.textPrimary else TiviPalette.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (focused || primary) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

// ---- Channel preview ------------------------------------------------------------------------------

/**
 * Small live picture of the focused channel in the hero / side panel. Reuses [IptvSharedPlayer]
 * so entering full-screen or pressing Back from [IptvPlayerScreen] keeps the live stream running
 * with zero re-buffering and a single active provider connection.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun ChannelPreviewPlayer(
    channel: IptvChannel,
    viewModel: IptvViewModel,
    stopped: Boolean,
    modifier: Modifier
) {
    val accent = SeerflixTokens.colors.accent
    val shared = viewModel.sharedPlayer
    val player = remember(shared) { shared.acquire() }
    var showingVideo by remember(channel.streamId) {
        mutableStateOf(shared.isPlayingLive(channel.streamId) && player.playbackState == Player.STATE_READY)
    }

    DisposableEffect(player, channel.streamId) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                showingVideo = shared.isPlayingLive(channel.streamId) && playbackState == Player.STATE_READY
            }
            override fun onPlayerError(error: PlaybackException) {
                showingVideo = false
            }
        }
        player.addListener(listener)
        showingVideo = shared.isPlayingLive(channel.streamId) && player.playbackState == Player.STATE_READY
        onDispose {
            player.removeListener(listener)
            // Intentionally keep the shared ExoPlayer alive so transitioning to/from
            // full-screen IptvPlayerScreen continues the stream with zero re-buffering.
        }
    }

    LaunchedEffect(channel.streamId, stopped) {
        if (stopped) return@LaunchedEffect
        // Already playing this exact live channel on the shared player (e.g. Back from full-screen):
        // keep streaming uninterrupted with zero re-buffering.
        if (shared.isPlayingLive(channel.streamId)) {
            player.playWhenReady = true
            showingVideo = player.playbackState == Player.STATE_READY
            return@LaunchedEffect
        }
        showingVideo = false
        // Only switch streams once focus rests on a channel, not for every row scrolled past.
        delay(PREVIEW_DELAY_MS)
        val (url, userAgent) = viewModel.previewStream(channel) ?: return@LaunchedEffect
        val isHls = url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
        shared.prepareStream(
            url = url,
            isHls = isHls,
            userAgent = userAgent,
            liveStreamId = channel.streamId
        )
        showingVideo = shared.isPlayingLive(channel.streamId) && player.playbackState == Player.STATE_READY
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .border(1.dp, TiviPalette.hairlineStrong, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
            },
            onRelease = { view ->
                if (view.player === player) view.player = null
            },
            modifier = Modifier.fillMaxSize()
        )
        if (!showingVideo) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.16f), TiviPalette.cardSurface, TiviPalette.canvasBottom)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                ChannelLogo(channel.logoUrl, size = 62.dp)
            }
        }
        if (showingVideo) {
            TechBadge(
                text = "LIVE",
                background = Color.Black.copy(alpha = 0.72f),
                textColor = TiviPalette.textPrimary,
                borderColor = TiviPalette.liveRed.copy(alpha = 0.6f),
                leadingDot = TiviPalette.liveRed,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            )
        }
        if (channel.number > 0) {
            TechBadge(
                text = "#${channel.number}",
                background = Color.Black.copy(alpha = 0.72f),
                textColor = TiviPalette.textSecondary,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            )
        }
    }
}

/** Stylized channel preview plate shown when live video preview is disabled. */
@Composable
internal fun ChannelPreviewPlate(
    channel: IptvChannel,
    modifier: Modifier = Modifier
) {
    val accent = SeerflixTokens.colors.accent
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.18f), TiviPalette.cardSurface, TiviPalette.canvasBottom)
                )
            )
            .border(1.dp, TiviPalette.hairlineStrong, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        ChannelLogo(channel.logoUrl, size = 64.dp)
        if (channel.number > 0) {
            TechBadge(
                text = "#${channel.number}",
                background = Color.Black.copy(alpha = 0.65f),
                textColor = TiviPalette.textSecondary,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            )
        }
        TechBadge(
            text = "LIVE",
            background = Color.Black.copy(alpha = 0.65f),
            textColor = TiviPalette.textSecondary,
            leadingDot = TiviPalette.liveRed,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
        )
    }
}

private const val PREVIEW_DELAY_MS = 900L

// ---- Catch-up -------------------------------------------------------------------------------------

/** Past shows of a catch-up channel, newest first, grouped by day, in a TiviMate right-side drawer. */
@Composable
internal fun CatchupDialog(state: IptvCatchupState, onPlay: (IptvProgramme) -> Unit, onDismiss: () -> Unit) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss, width = 520.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(state.channel.logoUrl, size = 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    S.iptvCatchup,
                    color = colors.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    state.channel.name,
                    color = TiviPalette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        val nowSec = System.currentTimeMillis() / MS_PER_SECOND
        // Panels that flag recorded shows: list only those. Others don't flag any: list the archive window.
        val shows = state.programmes.let { all ->
            if (all.any {
                    it.hasArchive
                }
            ) {
                all.filter { it.hasArchive || it.isOnAir(nowSec) }
            } else {
                all
            }
        }
        when {
            state.loading -> Text(S.iptvCatchupLoading, color = TiviPalette.textMuted, fontSize = 14.sp)
            state.failed -> Text(S.iptvCatchupFailed, color = TiviPalette.textSecondary, fontSize = 14.sp)
            shows.isEmpty() -> Text(S.iptvCatchupEmpty, color = TiviPalette.textSecondary, fontSize = 14.sp)
            else -> {
                LaunchedEffect(Unit) {
                    delay(FOCUS_SETTLE_MS)
                    runCatching { first.requestFocus() }
                }
                val today = S.iptvToday
                val yesterday = S.iptvYesterday
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f).focusGroup()) {
                    itemsIndexed(shows, key = { _, p -> p.startEpochSec }) { index, p ->
                        val day = dayLabel(p.startEpochSec, today, yesterday)
                        if (index == 0 || dayLabel(shows[index - 1].startEpochSec, today, yesterday) != day) {
                            Text(
                                day,
                                color = colors.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(
                                    start = 10.dp,
                                    top = if (index == 0) 0.dp else 12.dp,
                                    bottom = 4.dp
                                )
                            )
                        }
                        val onAir = p.isOnAir(nowSec)
                        ListRow(
                            selected = onAir,
                            modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                            onClick = { onPlay(p) },
                            verticalPadding = 8.dp
                        ) { focused ->
                            Text(
                                DateFormat.getTimeInstance(
                                    DateFormat.SHORT
                                ).format(Date(p.startEpochSec * MS_PER_SECOND)),
                                color = if (focused) TiviPalette.textPrimary else TiviPalette.textMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.width(66.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    p.title,
                                    color = TiviPalette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (focused || onAir) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                p.description?.let {
                                    Text(
                                        it,
                                        color = TiviPalette.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (onAir) {
                                Spacer(Modifier.width(8.dp))
                                TechBadge(
                                    text = S.iptvWatchFromStart,
                                    background = colors.accent.copy(alpha = 0.2f),
                                    textColor = TiviPalette.textPrimary,
                                    borderColor = colors.accent.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
        if (state.loading || state.failed || shows.isEmpty()) {
            LaunchedEffect(Unit) {
                delay(FOCUS_SETTLE_MS)
                runCatching { first.requestFocus() }
            }
            Spacer(Modifier.weight(1f))
            ActionButton(
                S.iptvClose,
                primary = true,
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                onClick = onDismiss
            )
        }
    }
}

private fun dayLabel(epochSec: Long, today: String, yesterday: String): String {
    val cal = Calendar.getInstance()
    val todayStart = cal.apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis / MS_PER_SECOND
    return when {
        epochSec >= todayStart -> today
        epochSec >= todayStart - 86_400 -> yesterday
        else -> DateFormat.getDateInstance(DateFormat.FULL).format(Date(epochSec * MS_PER_SECOND))
    }
}

// ---- Categories -----------------------------------------------------------------------------------

/** Hold OK on a provider category: move it to the top, or hide it (TiviMate right-side drawer). */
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
    SideDrawerDialog(onDismiss, width = 400.dp) {
        LaunchedEffect(Unit) {
            delay(FOCUS_SETTLE_MS)
            runCatching { first.requestFocus() }
        }
        Text(
            text = AppStrings.current.iptvGroupOptions.uppercase(),
            color = colors.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            entry.name,
            color = TiviPalette.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        ActionButton(
            if (pinned) S.iptvRemoveFromTop else S.iptvMoveToTop,
            primary = true,
            modifier = Modifier.fillMaxWidth().focusRequester(first)
        ) {
            onTogglePin()
            onDismiss()
        }
        ActionButton(S.iptvHideCategory, primary = false, modifier = Modifier.fillMaxWidth()) {
            onHide()
            onDismiss()
        }
        Spacer(Modifier.weight(1f))
        ActionButton(S.iptvCancel, primary = false, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

/** Brings hidden categories back (all sections) in a right-side drawer. */
@Composable
internal fun HiddenCategoriesDialog(hidden: Map<String, String>, onUnhide: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss, width = 460.dp) {
        LaunchedEffect(hidden.isEmpty()) {
            delay(FOCUS_SETTLE_MS)
            runCatching { first.requestFocus() }
        }
        Text(S.iptvHiddenTitle, color = TiviPalette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        if (hidden.isEmpty()) {
            Text(S.iptvHiddenEmpty, color = TiviPalette.textSecondary, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            ActionButton(
                S.iptvClose,
                primary = true,
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                onClick = onDismiss
            )
            return@SideDrawerDialog
        }
        Text(S.iptvHiddenHint, color = TiviPalette.textMuted, fontSize = 13.sp)
        val sectionNames = mapOf(
            IptvSection.LIVE.name to S.iptvSectionLive,
            IptvSection.MOVIES.name to S.iptvSectionMovies,
            IptvSection.SERIES.name to S.iptvSectionSeries
        )
        val entries = hidden.entries.sortedWith(compareBy({ it.key.substringBefore(':') }, { it.value.lowercase() }))
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f).focusGroup()) {
            itemsIndexed(entries, key = { _, e -> e.key }) { index, e ->
                ListRow(
                    selected = false,
                    modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                    onClick = { onUnhide(e.key) }
                ) { focused ->
                    Text(
                        e.value.ifBlank { e.key.substringAfter(':') },
                        color = TiviPalette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        sectionNames[e.key.substringBefore(':')].orEmpty(),
                        color = if (focused) colors.accent else TiviPalette.textMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }
        ActionButton(S.iptvClose, primary = false, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

// ---- Programme details ------------------------------------------------------------------------------

/** A show picked in the guide that isn't on now, shown in a TiviMate right-side drawer. */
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
    SideDrawerDialog(onDismiss, width = 460.dp) {
        LaunchedEffect(Unit) {
            delay(FOCUS_SETTLE_MS)
            runCatching { first.requestFocus() }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(channel.logoUrl, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    channel.name,
                    color = TiviPalette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    dayLabel(programme.startEpochSec, S.iptvToday, S.iptvYesterday) + " · " + timeRange(programme),
                    color = colors.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Text(programme.title, color = TiviPalette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        programme.description?.let {
            Text(
                it,
                color = TiviPalette.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.weight(1f))
        if (onWatchCatchup != null) {
            ActionButton(
                S.iptvWatchFromStart,
                primary = true,
                icon = Icons.Filled.History,
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                onClick = onWatchCatchup
            )
            ActionButton(
                S.iptvWatchNow,
                primary = false,
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier.fillMaxWidth(),
                onClick = onWatchChannel
            )
        } else {
            ActionButton(
                S.iptvWatchNow,
                primary = true,
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                onClick = onWatchChannel
            )
        }
        ActionButton(S.iptvClose, primary = false, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

// ---- Timeline guide (TiviMate Premium style) -------------------------------------------------------

private const val DP_PER_MINUTE = 4.2f
private val GUIDE_CHANNEL_COLUMN = 204.dp
private val GUIDE_ROW_HEIGHT = 56.dp

/**
 * TiviMate-style EPG grid: split-top hero with docked live preview + programme details on top,
 * full-width timeline ruler and programme grid below.
 */
@Composable
internal fun IptvGuide(
    state: IptvUiState,
    viewModel: IptvViewModel,
    firstResult: FocusRequester,
    groupsCollapsed: Boolean = false,
    onRequestGroups: () -> Unit = {},
    onWatch: (IptvChannel) -> Unit,
    onProgramme: (IptvChannel, IptvProgramme) -> Unit
) {
    val colors = SeerflixTokens.colors
    val guide by viewModel.guide.collectAsStateWithLifecycle()
    val previewStopped by viewModel.previewSuspended.collectAsStateWithLifecycle()
    var nowSec by remember { mutableStateOf(System.currentTimeMillis() / MS_PER_SECOND) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowSec = System.currentTimeMillis() / MS_PER_SECOND
        }
    }
    // Starts on the half hour before the last half hour, so the show on now is fully in view.
    val windowStart = remember { guideWindowStart(System.currentTimeMillis()) }
    val windowEnd = windowStart + GUIDE_SPAN_MIN * SECONDS_PER_MINUTE
    val timeScroll = rememberScrollState()
    val listState = rememberSaveable(state.itemsKey, saver = LazyListState.Saver) { LazyListState() }
    var focused by remember { mutableStateOf<Pair<IptvChannel, IptvProgramme?>?>(null) }
    val density = LocalDensity.current

    if (state.channels.isEmpty()) {
        EmptyBox(
            when (state.selectedCategoryId) {
                IptvVirtualCategory.FAVORITES -> S.iptvEmptyFavChannels
                IptvVirtualCategory.RECENT -> S.iptvEmptyRecentChannels
                else -> if (state.query.isNotBlank()) {
                    S.iptvNoChannelsMatch.format(
                        state.query.trim()
                    )
                } else {
                    S.iptvNoChannelsInCategory
                }
            }
        )
        return
    }

    val activeLiveId by viewModel.sharedPlayer.activeLiveStreamId.collectAsStateWithLifecycle()
    val firstChannel = state.channels.first()
    val playingChannel = remember(activeLiveId, state.channels) {
        activeLiveId?.let { id -> state.channels.firstOrNull { it.streamId == id } }
    }
    LaunchedEffect(playingChannel?.streamId) {
        if (playingChannel != null && focused?.first?.streamId != playingChannel.streamId) {
            focused = playingChannel to null
        }
    }
    val activeChannel = focused?.first ?: playingChannel ?: firstChannel
    val activeShows = guide[activeChannel.streamId].orEmpty()
    val activeProgramme = focused?.second ?: activeShows.firstOrNull { it.isOnAir(nowSec) }
    val nextProgramme = activeShows.firstOrNull { p ->
        val after = activeProgramme?.endEpochSec ?: nowSec
        p.startEpochSec >= after
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Signature TiviMate split-top hero: live preview window + programme details + clock.
        TiviMateGuideHero(
            channel = activeChannel,
            programme = activeProgramme,
            nextProgramme = nextProgramme,
            nowSec = nowSec,
            isFavorite = IptvRepository.favoriteKey(IptvSection.LIVE, activeChannel.streamId) in state.favorites,
            previewEnabled = state.previewEnabled,
            previewStopped = previewStopped,
            viewModel = viewModel
        )
        Spacer(Modifier.height(10.dp))

        // Time ruler header bar.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .background(TiviPalette.panelBg)
                .border(1.dp, TiviPalette.hairline, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(GUIDE_CHANNEL_COLUMN).padding(horizontal = 10.dp)
            ) {
                if (groupsCollapsed) {
                    Icon(
                        Icons.Filled.ChevronLeft,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                }
                Text(
                    S.iptvToday.uppercase(),
                    color = colors.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .horizontalScroll(timeScroll, enabled = false)
            ) {
                Box(modifier = Modifier.width((GUIDE_SPAN_MIN * DP_PER_MINUTE).dp).fillMaxHeight()) {
                    val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
                    for (slot in 0 until GUIDE_SPAN_MIN / GUIDE_SLOT_MINUTES) {
                        val x = (slot * 30 * DP_PER_MINUTE).dp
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
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.offset(x = x + 6.dp, y = 6.dp)
                        )
                    }
                    NowMarkerHeader(windowStart, nowSec)
                }
            }
        }

        // EPG rows.
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .focusGroup()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft && timeScroll.value <= 4) {
                        onRequestGroups()
                        true
                    } else {
                        false
                    }
                },
            contentPadding = PaddingValues(top = 3.dp, bottom = 24.dp)
        ) {
            itemsIndexed(state.channels, key = { _, item -> item.streamId }) { index, channel ->
                LaunchedEffect(channel.streamId, nowSec / SECONDS_PER_MINUTE) {
                    delay(250)
                    viewModel.requestGuide(channel)
                }
                val rowFocused = focused?.first?.streamId == channel.streamId
                val fav = IptvRepository.favoriteKey(IptvSection.LIVE, channel.streamId) in state.favorites
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(GUIDE_ROW_HEIGHT)
                        .padding(vertical = 2.dp)
                ) {
                    // Channel cell with left accent indicator on focus.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .width(GUIDE_CHANNEL_COLUMN)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (rowFocused) TiviPalette.rowFocused else TiviPalette.cardSurface)
                            .border(
                                1.dp,
                                if (rowFocused) colors.accent.copy(alpha = 0.65f) else TiviPalette.hairline,
                                RoundedCornerShape(6.dp)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(if (rowFocused) colors.accent else Color.Transparent)
                        )
                        Spacer(Modifier.width(7.dp))
                        if (channel.number > 0) {
                            Text(
                                channel.number.toString(),
                                color = if (rowFocused) colors.accent else TiviPalette.textMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(30.dp)
                            )
                        }
                        ChannelLogo(channel.logoUrl, size = 34.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            channel.name,
                            color = if (rowFocused) TiviPalette.textPrimary else TiviPalette.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (rowFocused) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (channel.hasArchive) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = S.iptvCatchup,
                                tint = TiviPalette.textMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        if (fav) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = S.iptvFavorite,
                                tint = TiviPalette.gold,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds().horizontalScroll(timeScroll)) {
                        Box(modifier = Modifier.width((GUIDE_SPAN_MIN * DP_PER_MINUTE).dp).fillMaxHeight()) {
                            val shows = guide[channel.streamId]?.filter {
                                it.endEpochSec > windowStart && it.startEpochSec < windowEnd
                            }
                            if (shows.isNullOrEmpty()) {
                                val x = with(density) { timeScroll.value.toDp() }
                                val visible =
                                    with(density) { timeScroll.viewportSize.toDp() }.takeIf { it > 0.dp } ?: 420.dp
                                GuideBlock(
                                    title = if (shows == null) S.iptvLoadingGuide else S.iptvGuideNoInfo,
                                    subtitle = null,
                                    onAir = false,
                                    past = false,
                                    archived = false,
                                    progress = null,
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
                                    val w = ((end - start) / 60f * DP_PER_MINUTE).dp.coerceAtLeast(8.dp)
                                    val onAir = p.isOnAir(nowSec)
                                    val isPast = p.endEpochSec <= nowSec
                                    GuideBlock(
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
                                                if (index == 0 && i == firstOnAir) {
                                                    Modifier.focusRequester(
                                                        firstResult
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        onFocus = { focused = channel to p },
                                        onClick = {
                                            if (p.isOnAir(
                                                    System.currentTimeMillis() / MS_PER_SECOND
                                                )
                                            ) {
                                                onWatch(channel)
                                            } else {
                                                onProgramme(channel, p)
                                            }
                                        },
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
private fun TiviMateGuideHero(
    channel: IptvChannel,
    programme: IptvProgramme?,
    nextProgramme: IptvProgramme?,
    nowSec: Long,
    isFavorite: Boolean,
    previewEnabled: Boolean,
    previewStopped: Boolean,
    viewModel: IptvViewModel
) {
    val colors = SeerflixTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(156.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(TiviPalette.panelBg, TiviPalette.cardSurface.copy(alpha = 0.92f))
                )
            )
            .border(1.dp, TiviPalette.hairline, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        // Left: 16:9 docked live preview window (signature TiviMate look).
        val previewMod = Modifier
            .fillMaxHeight()
            .aspectRatio(VIDEO_ASPECT_RATIO)
            .clip(RoundedCornerShape(10.dp))
        if (previewEnabled) {
            ChannelPreviewPlayer(
                channel = channel,
                viewModel = viewModel,
                stopped = previewStopped,
                modifier = previewMod
            )
        } else {
            ChannelPreviewPlate(channel = channel, modifier = previewMod)
        }
        Spacer(Modifier.width(16.dp))
        // Right: rich programme details + status badges + live clock.
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ChannelLogo(channel.logoUrl, size = 28.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    channel.name,
                    color = TiviPalette.textSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isFavorite) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = S.iptvFavorite,
                        tint = TiviPalette.gold,
                        modifier = Modifier.size(15.dp)
                    )
                }
                if (channel.hasArchive) {
                    Spacer(Modifier.width(8.dp))
                    TechBadge(
                        text = if (channel.archiveDays > 0) {
                            S.iptvCatchupDays.format(
                                channel.archiveDays
                            )
                        } else {
                            S.iptvCatchup
                        },
                        background = colors.accent.copy(alpha = 0.16f),
                        textColor = colors.accent,
                        borderColor = colors.accent.copy(alpha = 0.4f)
                    )
                }
                Spacer(Modifier.weight(1f))
                LiveClock(fontSize = 17.sp)
            }

            Column {
                Text(
                    programme?.title ?: S.iptvGuideNoInfo,
                    color = TiviPalette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (programme != null) {
                    Spacer(Modifier.height(4.dp))
                    val onAir = programme.isOnAir(nowSec)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            timeRange(programme),
                            color = if (onAir) colors.accent else TiviPalette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (onAir) {
                            remainingLabel(programme.endEpochSec, nowSec)?.let { rem ->
                                TechBadge(text = rem, textColor = TiviPalette.textSecondary)
                            }
                            ProgressBar(
                                programme.progress(nowSec),
                                Modifier.width(130.dp),
                                track = Color.White.copy(alpha = 0.14f),
                                height = 4.dp
                            )
                        } else {
                            TechBadge(
                                text = if (programme.endEpochSec <= nowSec) S.iptvCatchup else S.iptvLater,
                                textColor = TiviPalette.textSecondary
                            )
                        }
                    }
                }
            }

            Column {
                programme?.description?.let { desc ->
                    Text(
                        desc,
                        color = TiviPalette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (nextProgramme != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${S.iptvNext}: ${nextProgramme.title}  ·  ${timeRange(nextProgramme)}",
                        color = TiviPalette.textMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun NowMarkerHeader(windowStart: Long, nowSec: Long) {
    val colors = SeerflixTokens.colors
    val x = ((nowSec - windowStart) / 60f * DP_PER_MINUTE).dp
    Box(
        modifier = Modifier
            .offset(x = x - 3.dp, y = 10.dp)
            .size(8.dp)
            .clip(CircleShape)
            .background(colors.accent)
    )
}

@Composable
private fun NowLine(windowStart: Long, nowSec: Long) {
    val colors = SeerflixTokens.colors
    Box(
        modifier = Modifier
            .offset(x = ((nowSec - windowStart) / 60f * DP_PER_MINUTE).dp)
            .width(2.dp)
            .fillMaxHeight()
            .background(colors.accent.copy(alpha = 0.85f))
    )
}

@Composable
private fun GuideBlock(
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
                    isFocused -> TiviPalette.rowFocused
                    onAir -> TiviPalette.guideOnAir
                    past -> TiviPalette.guidePast
                    else -> TiviPalette.guideFuture
                }
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> colors.accent
                    onAir -> colors.accent.copy(alpha = 0.28f)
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
                        modifier = Modifier.size(12.dp)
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
                    fontSize = 13.sp,
                    fontWeight = if (onAir || isFocused) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            subtitle?.let {
                Text(
                    it,
                    color = if (isFocused) colors.accent else TiviPalette.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
        // Subtle bottom progress bar on currently airing programmes.
        if (progress != null && progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.08f))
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
