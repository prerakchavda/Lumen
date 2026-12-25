package com.seerflix.tv.feature.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

private const val HERO_SURFACE_ALPHA = 0.92f
private const val HERO_BADGE_ALPHA = 0.16f
private const val HERO_BADGE_BORDER_ALPHA = 0.40f
private const val HERO_TRACK_ALPHA = 0.14f

internal data class IptvGuideActions(
    val onRequestGroups: () -> Unit,
    val onWatch: (IptvChannel) -> Unit,
    val onProgramme: (IptvChannel, IptvProgramme) -> Unit
)

private data class GuideHeroState(
    val channel: IptvChannel,
    val programme: IptvProgramme?,
    val nextProgramme: IptvProgramme?,
    val nowSec: Long,
    val isFavorite: Boolean,
    val previewEnabled: Boolean,
    val previewStopped: Boolean
)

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
    actions: IptvGuideActions
) {
    val guide by viewModel.guide.collectAsStateWithLifecycle()
    val previewStopped by viewModel.previewSuspended.collectAsStateWithLifecycle()
    val (nowSec, windowStart) = rememberGuideClock()
    val listState = rememberSaveable(state.itemsKey, saver = LazyListState.Saver) { LazyListState() }
    var focused by remember { mutableStateOf<Pair<IptvChannel, IptvProgramme?>?>(null) }

    if (state.channels.isEmpty()) {
        EmptyBox(emptyGuideMessage(state))
        return
    }

    val activeLiveId by viewModel.sharedPlayer.activeLiveStreamId.collectAsStateWithLifecycle()
    val byId = remember(state.channels) { state.channels.associateBy { it.streamId } }
    val playingChannel = remember(activeLiveId, byId) { activeLiveId?.let { byId[it] } }
    LaunchedEffect(playingChannel?.streamId) {
        if (playingChannel != null && focused?.first?.streamId != playingChannel.streamId) {
            focused = playingChannel to null
        }
    }
    val activeChannel = focused?.first ?: playingChannel ?: state.channels.first()
    val activeShows = guide[activeChannel.streamId].orEmpty()
    val activeProgramme = focused?.second ?: activeShows.firstOrNull { it.isOnAir(nowSec) }
    val nextProgramme = activeShows.firstOrNull { it.startEpochSec >= (activeProgramme?.endEpochSec ?: nowSec) }
    val timelineChannels = remember(state.channels, state.favorites) {
        state.channels.map { ch ->
            TimelineChannel(
                id = ch.streamId,
                number = ch.number,
                name = ch.name,
                logoUrl = ch.logoUrl,
                hasArchive = ch.hasArchive,
                isFavorite = IptvRepository.favoriteKey(IptvSection.LIVE, ch.streamId) in state.favorites
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TiviMateGuideHero(
            hero = GuideHeroState(
                channel = activeChannel,
                programme = activeProgramme,
                nextProgramme = nextProgramme,
                nowSec = nowSec,
                isFavorite = IptvRepository.favoriteKey(IptvSection.LIVE, activeChannel.streamId) in state.favorites,
                previewEnabled = state.previewEnabled,
                previewStopped = previewStopped
            ),
            viewModel = viewModel
        )
        Spacer(Modifier.height(10.dp))
        IptvTimelineGrid(
            model = TimelineGridModel(
                channels = timelineChannels,
                guideByChannel = guide,
                nowSec = nowSec,
                windowStart = windowStart,
                focus = TimelineFocusState(
                    focusedChannelId = activeChannel.streamId,
                    playingChannelId = playingChannel?.streamId,
                    focusTargetIndex = 0,
                    canOpenGroups = true,
                    showGroupsChevron = groupsCollapsed,
                    rulerLabel = S.iptvToday.uppercase()
                ),
                variant = TimelineVariant.HUB
            ),
            listState = listState,
            initialFocus = firstResult,
            actions = TimelineGridActions(
                onRequestGuide = { id -> byId[id]?.let(viewModel::requestGuide) },
                onRequestGroups = actions.onRequestGroups,
                onFocus = { id, p -> byId[id]?.let { focused = it to p } },
                onClickProgramme = { id, p ->
                    val ch = byId[id] ?: return@TimelineGridActions
                    if (p == null || p.isOnAir(System.currentTimeMillis() / MS_PER_SECOND)) {
                        actions.onWatch(ch)
                    } else {
                        actions.onProgramme(ch, p)
                    }
                },
                onLongClickChannel = { id -> viewModel.toggleFavorite(IptvSection.LIVE, id) }
            ),
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun emptyGuideMessage(state: IptvUiState): String = when (state.selectedCategoryId) {
    IptvVirtualCategory.FAVORITES -> S.iptvEmptyFavChannels
    IptvVirtualCategory.RECENT -> S.iptvEmptyRecentChannels
    else -> if (state.query.isNotBlank()) {
        S.iptvNoChannelsMatch.format(state.query.trim())
    } else {
        S.iptvNoChannelsInCategory
    }
}

@Composable
private fun TiviMateGuideHero(hero: GuideHeroState, viewModel: IptvViewModel) {
    val heroShape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(156.dp).clip(heroShape)
            .background(
                Brush.horizontalGradient(
                    listOf(TiviPalette.panelBg, TiviPalette.cardSurface.copy(alpha = HERO_SURFACE_ALPHA))
                )
            )
            .border(1.dp, TiviPalette.hairline, heroShape).padding(12.dp)
    ) {
        val previewMod = Modifier.fillMaxHeight().aspectRatio(VIDEO_ASPECT_RATIO).clip(RoundedCornerShape(10.dp))
        if (hero.previewEnabled) {
            ChannelPreviewPlayer(hero.channel, viewModel, hero.previewStopped, previewMod)
        } else {
            ChannelPreviewPlate(hero.channel, previewMod)
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            GuideHeroHeader(hero.channel, hero.isFavorite)
            GuideHeroTitle(hero.programme, hero.nowSec)
            GuideHeroDescription(hero.programme, hero.nextProgramme)
        }
    }
}

@Composable
private fun GuideHeroHeader(channel: IptvChannel, isFavorite: Boolean) {
    val colors = SeerflixTokens.colors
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
            val archiveLabel = if (channel.archiveDays > 0) {
                S.iptvCatchupDays.format(channel.archiveDays)
            } else {
                S.iptvCatchup
            }
            Spacer(Modifier.width(8.dp))
            TechBadge(
                text = archiveLabel,
                background = colors.accent.copy(alpha = HERO_BADGE_ALPHA),
                textColor = colors.accent,
                borderColor = colors.accent.copy(alpha = HERO_BADGE_BORDER_ALPHA)
            )
        }
        Spacer(Modifier.weight(1f))
        LiveClock(fontSize = 17.sp)
    }
}

@Composable
private fun GuideHeroTitle(programme: IptvProgramme?, nowSec: Long) {
    val colors = SeerflixTokens.colors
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
                        track = Color.White.copy(alpha = HERO_TRACK_ALPHA),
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
}

@Composable
private fun GuideHeroDescription(programme: IptvProgramme?, nextProgramme: IptvProgramme?) {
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
