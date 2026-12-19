package com.seerflix.tv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.data.LiveGame
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.ui.components.LiveScoreChip
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.VIDEO_ASPECT_RATIO
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import java.time.Instant
import java.time.format.DateTimeFormatter

private const val TILE_TINT_ALPHA = 0.45f
private const val SCRIM_ALPHA = 0.8f
private const val BADGE_BG_ALPHA = 0.6f
private const val CHANNEL_NAME_ALPHA = 0.85f

@Immutable
internal data class LiveTvOnNowState(
    val channels: List<LiveTvChannel>,
    val nowMs: Long,
    val recentChannelIds: List<String>,
    val timeFmt: DateTimeFormatter,
    val liveScores: Map<String, LiveGame> = emptyMap()
)

@Immutable
internal data class LiveTvOnNowActions(
    val onTuneChannel: (String) -> Unit,
    val onOpenChannelMenu: (LiveTvChannel, LiveTvProgram?) -> Unit,
    val onFocusTarget: (LiveTvChannel, LiveTvProgram?) -> Unit
)

@Immutable
private data class OnNowTileData(
    val channel: LiveTvChannel,
    val score: LiveGame? = null,
    val nowMs: Long,
    val timeFmt: DateTimeFormatter
)

@Immutable
private data class OnNowTileCallbacks(
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
    val onFocused: () -> Unit
)

@Composable
internal fun LiveTvOnNowHub(
    state: LiveTvOnNowState,
    actions: LiveTvOnNowActions
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val sections = remember(state.channels, state.nowMs, state.recentChannelIds) {
        LiveTvEpgHelper.onNowSections(state.channels, state.nowMs, state.recentChannelIds)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(sections, key = { it.first.name }, contentType = { "on_now_row" }) { (section, list) ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = onNowSectionTitle(section, strings),
                    color = colors.white,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 24.dp)
                ) {
                    items(list, key = { "${section.name}_${it.id}" }, contentType = { "on_now_tile" }) { channel ->
                        OnNowTile(
                            data = OnNowTileData(
                                channel = channel,
                                score = channel.currentProgram?.id?.let { state.liveScores[it] },
                                nowMs = state.nowMs,
                                timeFmt = state.timeFmt
                            ),
                            callbacks = OnNowTileCallbacks(
                                onClick = { actions.onTuneChannel(channel.id) },
                                onLongClick = { actions.onOpenChannelMenu(channel, channel.currentProgram) },
                                onFocused = { actions.onFocusTarget(channel, channel.currentProgram) }
                            )
                        )
                    }
                }
            }
        }
    }
}

private fun onNowSectionTitle(section: LiveTvEpgHelper.OnNowSection, strings: UiStrings): String = when (section) {
    LiveTvEpgHelper.OnNowSection.RECENT -> strings.liveSectionRecent
    LiveTvEpgHelper.OnNowSection.FAVORITES -> strings.liveSectionFavorites
    LiveTvEpgHelper.OnNowSection.SPORTS -> strings.liveSectionSports
    LiveTvEpgHelper.OnNowSection.MOVIES -> strings.liveSectionMovies
    LiveTvEpgHelper.OnNowSection.NEWS -> strings.liveSectionNews
    LiveTvEpgHelper.OnNowSection.KIDS -> strings.liveSectionKids
    LiveTvEpgHelper.OnNowSection.ALL -> strings.liveSectionAll
}

@Composable
private fun OnNowTile(
    data: OnNowTileData,
    callbacks: OnNowTileCallbacks
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.cardCornerRadiusDp.dp.coerceAtLeast(6.dp))
    var focused by remember { mutableStateOf(false) }
    val program = data.channel.currentProgram
    val tint = liveCategoryColor(LiveTvEpgHelper.categoryOf(program)) ?: colors.accent
    Column(
        modifier = Modifier
            .width(232.dp)
            .onFocusChanged {
                val nowFocused = it.isFocused || it.hasFocus
                if (nowFocused && !focused) callbacks.onFocused()
                focused = nowFocused
            }
            .tvClickable(onClick = callbacks.onClick, onLongClick = callbacks.onLongClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(VIDEO_ASPECT_RATIO)
                .clip(shape)
                .background(Brush.linearGradient(listOf(tint.copy(alpha = TILE_TINT_ALPHA), colors.deepBlack)))
                .border(if (focused) 3.dp else 1.dp, if (focused) colors.white else colors.badgeBorder, shape)
        ) {
            OnNowTileArtwork(channel = data.channel, program = program)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = SCRIM_ALPHA))
                        )
                    )
            )
            OnNowChannelBadge(channel = data.channel)
            OnNowStatusBadge(score = data.score, isLive = program?.isLive == true)
            if (program != null && program.endMs > program.startMs) {
                OnNowProgressFooter(program = program, nowMs = data.nowMs)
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
        OnNowNextLine(next = data.channel.nextProgram, timeFmt = data.timeFmt)
    }
}

@Composable
private fun BoxScope.OnNowTileArtwork(channel: LiveTvChannel, program: LiveTvProgram?) {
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
}

@Composable
private fun BoxScope.OnNowChannelBadge(channel: LiveTvChannel) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(7.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = BADGE_BG_ALPHA))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        if (!channel.number.isNullOrBlank()) {
            Text(channel.number, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
        }
        Text(
            channel.name,
            color = Color.White.copy(alpha = CHANNEL_NAME_ALPHA),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 150.dp)
        )
    }
}

@Composable
private fun BoxScope.OnNowStatusBadge(score: LiveGame?, isLive: Boolean) {
    val strings = AppStrings.current
    Row(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (score != null) {
            LiveScoreChip(score, fontSize = 10.sp, showDetail = false)
        } else if (isLive) {
            LiveBadge(strings.liveBadgeLive, LiveRed)
        }
    }
}

@Composable
private fun BoxScope.OnNowProgressFooter(program: LiveTvProgram, nowMs: Long) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val minutesLeft = ((program.endMs - nowMs + MS_PER_MINUTE - 1) / MS_PER_MINUTE).toInt().coerceAtLeast(0)
    Column(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            strings.liveMinutesLeft.format(minutesLeft),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        LiveProgressBar(
            program.progressFraction(nowMs),
            colors.accent,
            Modifier.fillMaxWidth(),
            height = 3.dp
        )
    }
}

@Composable
private fun OnNowNextLine(next: LiveTvProgram?, timeFmt: DateTimeFormatter) {
    if (next == null) return
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val at = if (next.startMs > 0L) {
        timeFmt.format(Instant.ofEpochMilli(next.startMs))
    } else {
        next.timeRangeLabel
    }
    Text(
        text = strings.liveNextAt.format(next.title, at),
        color = colors.textMuted,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
