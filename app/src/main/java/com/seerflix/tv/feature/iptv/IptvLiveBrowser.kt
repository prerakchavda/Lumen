package com.seerflix.tv.feature.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.ui.components.VIDEO_ASPECT_RATIO
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal fun LiveContent(
    state: IptvUiState,
    viewModel: IptvViewModel,
    onPlay: () -> Unit,
    firstResult: FocusRequester
) {
    val colors = SeerflixTokens.colors
    val epg by viewModel.epg.collectAsStateWithLifecycle()
    val restore = LocalFocusRestore.current
    // Set as soon as playback is requested so the preview lets go of its connection first.
    val previewStopped by viewModel.previewSuspended.collectAsStateWithLifecycle()
    val watch: (IptvChannel) -> Unit = { channel ->
        restore.value = "live:${channel.streamId}"
        viewModel.playChannel(channel)
        onPlay()
    }
    val activeLiveId by viewModel.sharedPlayer.activeLiveStreamId.collectAsStateWithLifecycle()
    var focusedChannel by remember(state.channels) {
        mutableStateOf(
            activeLiveId?.let { id -> state.channels.firstOrNull { it.streamId == id } }
                ?: state.channels.firstOrNull()
        )
    }
    LaunchedEffect(activeLiveId, state.channels) {
        val playing = activeLiveId?.let { id -> state.channels.firstOrNull { it.streamId == id } }
        if (playing != null && focusedChannel?.streamId != playing.streamId) {
            focusedChannel = playing
        }
    }
    val listState = androidx.compose.runtime.saveable.rememberSaveable(
        state.itemsKey,
        saver = androidx.compose.foundation.lazy.LazyListState.Saver
    ) {
        androidx.compose.foundation.lazy.LazyListState()
    }
    var nowSec by remember { mutableStateOf(System.currentTimeMillis() / MS_PER_SECOND) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowSec = System.currentTimeMillis() / MS_PER_SECOND
        }
    }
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
    Row(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(12.dp))
                .background(TiviPalette.panelBg.copy(alpha = 0.65f))
                .border(1.dp, TiviPalette.hairline, RoundedCornerShape(12.dp))
                .focusRestorer()
                .focusGroup(),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            itemsIndexed(state.channels, key = { _, item -> item.streamId }) { index, channel ->
                val fav = IptvRepository.favoriteKey(IptvSection.LIVE, channel.streamId) in state.favorites
                val now = epg[channel.streamId]?.firstOrNull { it.endEpochSec > nowSec && it.startEpochSec <= nowSec }
                LaunchedEffect(channel.streamId) {
                    delay(400)
                    viewModel.requestRowEpg(channel)
                }
                ListRow(
                    selected = focusedChannel?.streamId == channel.streamId,
                    modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier,
                    restoreKey = "live:${channel.streamId}",
                    onClick = { watch(channel) },
                    onLongClick = { viewModel.toggleFavorite(IptvSection.LIVE, channel.streamId) },
                    onFocused = {
                        focusedChannel = channel
                        viewModel.onChannelFocused(channel)
                    },
                    verticalPadding = 7.dp
                ) { focused ->
                    Text(
                        text = if (channel.number > 0) channel.number.toString() else "",
                        color = if (focused) colors.accent else TiviPalette.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(40.dp)
                    )
                    ChannelLogo(channel.logoUrl, size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            channel.name,
                            color = TiviPalette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (now != null) {
                            Spacer(Modifier.height(1.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    now.title,
                                    color = if (focused) {
                                        TiviPalette.textPrimary.copy(
                                            alpha = 0.85f
                                        )
                                    } else {
                                        TiviPalette.textSecondary
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                remainingLabel(now.endEpochSec, nowSec)?.let { rem ->
                                    Spacer(Modifier.width(8.dp))
                                    Text(rem, color = TiviPalette.textMuted, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            ProgressBar(
                                now.progress(nowSec),
                                Modifier.width(160.dp),
                                track = Color.White.copy(alpha = 0.12f),
                                height = 3.dp
                            )
                        }
                    }
                    if (channel.hasArchive) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = S.iptvCatchup,
                            tint = if (focused) colors.accent else TiviPalette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    if (fav) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = S.iptvFavorite,
                            tint = TiviPalette.gold,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        ChannelPreview(
            channel = focusedChannel,
            programmes = focusedChannel?.let { ch -> epg[ch.streamId]?.filter { it.endEpochSec > nowSec } },
            isFavorite = focusedChannel?.let {
                IptvRepository.favoriteKey(IptvSection.LIVE, it.streamId) in state.favorites
            } == true,
            viewModel = viewModel,
            previewEnabled = state.previewEnabled,
            previewStopped = previewStopped,
            onWatch = watch,
            onCatchup = { viewModel.openCatchup(it) },
            modifier = Modifier.width(340.dp).fillMaxHeight()
        )
    }
}

@Composable
private fun ChannelPreview(
    channel: IptvChannel?,
    programmes: List<IptvProgramme>?,
    isFavorite: Boolean,
    viewModel: IptvViewModel,
    previewEnabled: Boolean,
    previewStopped: Boolean,
    onWatch: (IptvChannel) -> Unit,
    onCatchup: (IptvChannel) -> Unit,
    modifier: Modifier
) {
    val colors = SeerflixTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TiviPalette.panelBg)
            .border(1.dp, TiviPalette.hairline, RoundedCornerShape(12.dp))
            .focusGroup()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        if (channel == null) return@Column
        val previewMod = Modifier.fillMaxWidth().aspectRatio(VIDEO_ASPECT_RATIO).clip(RoundedCornerShape(10.dp))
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
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                channel.name,
                color = TiviPalette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isFavorite) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Filled.Star,
                    contentDescription = S.iptvFavorite,
                    tint = TiviPalette.gold,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        val tags = listOfNotNull(
            S.iptvCatchupDays.format(channel.archiveDays).takeIf { channel.hasArchive && channel.archiveDays > 0 }
        )
        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { tag ->
                    TechBadge(
                        text = tag,
                        background = colors.accent.copy(alpha = 0.16f),
                        textColor = colors.accent,
                        borderColor = colors.accent.copy(alpha = 0.4f)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton(S.iptvWatch, primary = true) { onWatch(channel) }
            if (channel.hasArchive) {
                SmallButton(
                    S.iptvCatchup,
                    primary = false,
                    icon = Icons.Filled.History
                ) { onCatchup(channel) }
            }
            SmallButton(
                if (isFavorite) S.iptvRemoveFavorite else S.iptvAddFavorite,
                primary = false,
                icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder
            ) { viewModel.toggleFavorite(IptvSection.LIVE, channel.streamId) }
        }
        Spacer(Modifier.height(14.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Spacer(Modifier.height(12.dp))
        when {
            programmes == null -> Text(S.iptvLoadingGuide, color = TiviPalette.textMuted, fontSize = 13.sp)
            programmes.isEmpty() -> Text(S.iptvNoGuide, color = TiviPalette.textMuted, fontSize = 13.sp)
            else -> {
                val nowSec = System.currentTimeMillis() / MS_PER_SECOND
                programmes.take(4).forEach { p ->
                    val onAir = p.isOnAir(nowSec)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (onAir) {
                            TechBadge(
                                text = S.iptvNow,
                                background = colors.accent.copy(alpha = 0.22f),
                                textColor = TiviPalette.textPrimary,
                                borderColor = colors.accent.copy(alpha = 0.5f)
                            )
                        }
                        Text(
                            timeRange(p),
                            color = if (onAir) colors.accent else TiviPalette.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (onAir) {
                            remainingLabel(p.endEpochSec, nowSec)?.let { rem ->
                                Text("· $rem", color = TiviPalette.textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        p.title,
                        color = if (onAir) TiviPalette.textPrimary else TiviPalette.textSecondary,
                        fontSize = if (onAir) 15.sp else 14.sp,
                        fontWeight = if (onAir) FontWeight.Bold else FontWeight.Medium
                    )
                    if (onAir) {
                        Spacer(Modifier.height(5.dp))
                        ProgressBar(
                            p.progress(nowSec),
                            Modifier.fillMaxWidth(),
                            track = Color.White.copy(alpha = 0.14f),
                            height = 4.dp
                        )
                        p.description?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                it,
                                color = TiviPalette.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

// ---- Movies / Series ---------------------------------------------------------------------------------
