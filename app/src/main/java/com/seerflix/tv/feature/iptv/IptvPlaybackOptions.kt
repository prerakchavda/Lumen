package com.seerflix.tv.feature.iptv

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Subtitles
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.util.Locale

/** TiviMate-style horizontal Recent Channels strip at the bottom of the screen. */
@Composable
internal fun RecentChannelsBar(
    channels: List<IptvPlayable>,
    currentId: Long?,
    onSelect: (IptvPlayable) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { firstFocus.requestFocus() }
    }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp, vertical = 24.dp)
            .clip(shape)
            .background(TiviPalette.panelGlass)
            .border(1.dp, TiviPalette.hairlineStrong, shape)
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.History, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = AppStrings.current.iptvRecentChannels.uppercase(),
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            LiveClock(fontSize = 15.sp)
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().focusGroup()
        ) {
            itemsIndexed(channels, key = { _, ch -> ch.id }) { index, ch ->
                val isCurrent = ch.id == currentId
                var focused by remember { mutableStateOf(false) }
                val cardShape = RoundedCornerShape(10.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .width(210.dp)
                        .clip(cardShape)
                        .background(
                            when {
                                focused -> TiviPalette.rowFocused
                                isCurrent -> colors.accent.copy(alpha = 0.2f)
                                else -> TiviPalette.cardSurface
                            }
                        )
                        .border(
                            if (focused) 1.5.dp else 1.dp,
                            if (focused || isCurrent) colors.accent else TiviPalette.hairline,
                            cardShape
                        )
                        .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .onFocusChanged { focused = it.isFocused }
                        .tvClickable(onClick = { onSelect(ch) })
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    ChannelLogo(ch.imageUrl, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (ch.channelNumber > 0) {
                            Text(
                                "#${ch.channelNumber}",
                                color = colors.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            ch.title,
                            color = TiviPalette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (focused || isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** TiviMate-style right-side quick options drawer inside the live player. */
@Composable
internal fun PlayerOptionsDrawer(
    channelName: String,
    isFavorite: Boolean,
    aspectMode: DisplayAspectMode,
    hasRecents: Boolean,
    onOpenEpg: () -> Unit,
    onCycleAspect: () -> Unit,
    onOpenTracks: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenRecents: () -> Unit,
    onReload: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss = onDismiss, width = 400.dp) {
        LaunchedEffect(Unit) {
            delay(50)
            runCatching { first.requestFocus() }
        }
        Text(
            text = AppStrings.current.iptvPlayerOptions.uppercase(),
            color = colors.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            channelName,
            color = TiviPalette.textPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        ActionButton(
            label = AppStrings.current.iptvTvGuideEpg,
            primary = false,
            icon = Icons.Filled.GridView,
            modifier = Modifier.fillMaxWidth().focusRequester(first),
            onClick = onOpenEpg
        )
        ActionButton(
            label = AppStrings.current.iptvDisplayMode.format(aspectMode.label),
            primary = false,
            icon = Icons.Filled.AspectRatio,
            modifier = Modifier.fillMaxWidth(),
            onClick = onCycleAspect
        )
        ActionButton(
            label = "${S.iptvPlayerAudio} & ${S.iptvPlayerSubtitles}",
            primary = false,
            icon = Icons.Filled.Subtitles,
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpenTracks
        )
        ActionButton(
            label = if (isFavorite) S.iptvRemoveFavorite else S.iptvAddFavorite,
            primary = false,
            icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
            modifier = Modifier.fillMaxWidth(),
            onClick = onToggleFavorite
        )
        if (hasRecents) {
            ActionButton(
                label = AppStrings.current.iptvRecentChannels,
                primary = false,
                icon = Icons.Filled.History,
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpenRecents
            )
        }
        ActionButton(
            label = S.iptvRefresh,
            primary = false,
            icon = Icons.Filled.Refresh,
            modifier = Modifier.fillMaxWidth(),
            onClick = onReload
        )
        Spacer(Modifier.weight(1f))
        ActionButton(S.iptvClose, primary = true, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

/** Audio and subtitle picker built from the stream's own tracks, in a TiviMate right-side drawer. */
@OptIn(UnstableApi::class)
@Composable
internal fun TracksDialog(tracks: Tracks, player: ExoPlayer, onDismiss: () -> Unit) {
    val colors = SeerflixTokens.colors
    val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val text = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val subtitlesOff = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) ||
        text.none { it.isSelected }
    val first = remember { FocusRequester() }
    SideDrawerDialog(onDismiss = onDismiss, width = 440.dp) {
        LaunchedEffect(Unit) {
            delay(50)
            runCatching { first.requestFocus() }
        }
        Text("TRACKS", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(S.iptvPlayerAudio, color = TiviPalette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (audio.isEmpty()) Text(S.iptvPlayerOneAudio, color = TiviPalette.textMuted, fontSize = 13.sp)
        audio.forEachIndexed { i, group ->
            for (t in 0 until group.length) {
                val format = group.getTrackFormat(t)
                TrackRow(
                    label = trackLabel(format.language, format.label, format.channelCount, i, S),
                    selected = group.isTrackSelected(t),
                    modifier = if (i == 0 && t == 0) Modifier.focusRequester(first) else Modifier
                ) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, t))
                        .build()
                    onDismiss()
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Spacer(Modifier.height(6.dp))
        Text(S.iptvPlayerSubtitles, color = TiviPalette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        TrackRow(
            label = S.iptvOff,
            selected = subtitlesOff,
            modifier = if (audio.isEmpty()) Modifier.focusRequester(first) else Modifier
        ) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            onDismiss()
        }
        text.forEachIndexed { i, group ->
            for (t in 0 until group.length) {
                val format = group.getTrackFormat(t)
                TrackRow(
                    label = trackLabel(format.language, format.label, 0, i, S),
                    selected = !subtitlesOff && group.isTrackSelected(t)
                ) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, t))
                        .build()
                    onDismiss()
                }
            }
        }
    }
}

private fun trackLabel(
    language: String?,
    label: String?,
    channels: Int,
    index: Int,
    strings: com.seerflix.tv.core.i18n.UiStrings
): String {
    val lang = language?.takeIf { it.isNotBlank() && it != "und" }?.let {
        Locale.forLanguageTag(
            it
        ).displayLanguage.ifBlank { it }
    }
    val ch = when (channels) {
        0, -1 -> null
        1 -> strings.iptvPlayerMono
        2 -> strings.iptvPlayerStereo
        6 -> "5.1"
        8 -> "7.1"
        else -> "${channels}ch"
    }
    return listOfNotNull(
        label?.takeIf { it.isNotBlank() } ?: lang,
        ch
    ).joinToString(" · ").ifBlank { strings.iptvPlayerTrack.format(index + 1) }
}

@Composable
private fun TrackRow(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    focused -> TiviPalette.rowFocused
                    selected -> colors.accent.copy(alpha = 0.18f)
                    else -> Color.Transparent
                }
            )
            .border(if (focused) 1.5.dp else 0.dp, if (focused) colors.accent else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            label,
            color = TiviPalette.textPrimary,
            fontSize = 14.sp,
            fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (selected) Text("✓", color = colors.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
