package com.seerflix.tv.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.RemoteSubtitleOption
import com.seerflix.tv.core.model.SeriesTrackChoice
import com.seerflix.tv.core.model.SubtitleEdgeStyle
import com.seerflix.tv.core.model.SubtitlePosition
import com.seerflix.tv.core.model.SubtitleTextColor
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.SubtitleTrackSelector
import com.seerflix.tv.feature.settings.localized
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun CaptionsSideSheet(
    player: ExoPlayer,
    tracksRevision: Int,
    session: PlaybackSessionData?,
    isTrailer: Boolean,
    subtitleFontScale: Float,
    subtitleBackgroundAlpha: Float,
    subtitleTextColor: SubtitleTextColor,
    subtitleEdgeStyle: SubtitleEdgeStyle,
    subtitlePosition: SubtitlePosition,
    subtitleOffsetMs: Long,
    assSubtitleMode: AssSubtitleMode,
    activeAssSubtitleIndex: Int?,
    burnInSubtitleIndex: Int?,
    remoteSubtitles: List<RemoteSubtitleOption>,
    remoteSubtitlesLoading: Boolean,
    remoteSubtitleLanguage: String,
    downloadingSubtitleId: String?,
    subtitleSearchMessage: String?,
    onSetSubtitleAppearance: (Float, Float) -> Unit,
    onSetSubtitleStyle: (SubtitleTextColor?, SubtitleEdgeStyle?, SubtitlePosition?) -> Unit,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    onSelectAssMode: (AssSubtitleMode) -> Unit,
    onSelectExternalAssTrack: (ExternalSubtitleFile?) -> Unit,
    onSelectBurnInSubtitle: (Int?) -> Unit,
    /** Stop burning in and show this Jellyfin subtitle (null: automatic choice) instead. */
    onLeaveBurnInForTextTrack: (Int?) -> Unit,
    /** A subtitle language was picked by hand ("off" for none): remembered for the series. */
    onPickSubtitleLanguage: (String?) -> Unit,
    onSearchRemoteSubtitles: (String) -> Unit,
    onDownloadRemoteSubtitle: (String) -> Unit,
    onClose: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val firstFocusRequester = remember { FocusRequester() }

    val textGroups = remember(tracksRevision, player) {
        player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    }
    val selectedTextMime = textGroups
        .firstOrNull { it.isSelected }
        ?.let { group ->
            (0 until group.length)
                .firstOrNull { group.isTrackSelected(it) }
                ?.let { idx -> group.getTrackFormat(idx).sampleMimeType }
        }
    val isBitmapSubtitle = burnInSubtitleIndex != null ||
        selectedTextMime == MimeTypes.APPLICATION_PGS ||
        selectedTextMime == MimeTypes.APPLICATION_VOBSUB ||
        selectedTextMime == MimeTypes.APPLICATION_DVBSUBS
    val assExternalTracks = session?.externalSubtitleFiles.orEmpty().filter {
        it.codec.equals("ass", ignoreCase = true) ||
            it.codec.equals("ssa", ignoreCase = true) ||
            it.url.contains(".ass", ignoreCase = true) ||
            it.url.contains(".ssa", ignoreCase = true)
    }
    val bitmapSubtitleTracks = remember(session?.subtitleTracks) {
        session?.subtitleTracks.orEmpty().filter { JellyfinPlaybackManager.isImageBasedSubtitle(it.codec) }
    }
    val hasAnySubtitles = textGroups.isNotEmpty() || assExternalTracks.isNotEmpty() ||
        (!isTrailer && bitmapSubtitleTracks.isNotEmpty())

    val activeCaptionLabel =
        remember(tracksRevision, activeAssSubtitleIndex, burnInSubtitleIndex, assExternalTracks, bitmapSubtitleTracks) {
            when {
                burnInSubtitleIndex != null -> {
                    val bmp = bitmapSubtitleTracks.firstOrNull { it.index == burnInSubtitleIndex }
                    listOfNotNull(
                        bmp?.language?.uppercase(),
                        bmp?.label?.takeIf { it.isNotBlank() },
                        strings.playerBurnInBadge
                    ).distinct().joinToString(" • ").ifBlank { strings.playerBurnInBadge }
                }
                activeAssSubtitleIndex != null -> {
                    val ext = assExternalTracks.firstOrNull { it.index == activeAssSubtitleIndex }
                    listOfNotNull(ext?.language?.uppercase(), ext?.title?.takeIf { it.isNotBlank() })
                        .joinToString(" • ").ifBlank { strings.assStyled }
                }
                else -> textGroups.firstOrNull { it.isSelected }?.let { group ->
                    val fmt = group.getTrackFormat(0)
                    listOfNotNull(
                        fmt.language?.uppercase(),
                        fmt.label
                    ).joinToString(" • ").ifBlank { strings.settingsSubtitlesSection }
                } ?: strings.optionOff
            }
        }

    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { firstFocusRequester.requestFocus() }
    }

    PlayerSideSheet(
        title = strings.playerCaptions,
        subtitle = activeCaptionLabel,
        icon = Icons.Filled.Subtitles,
        onClose = onClose,
        closeFocusRequester = if (isTrailer && !hasAnySubtitles) {
            firstFocusRequester
        } else {
            remember { FocusRequester() }
        }
    ) {
        SheetSectionHeader(strings.settingsSubtitlesSection, showTopSpacer = false)

        if (!hasAnySubtitles) {
            Text(
                text = strings.playerNoSubtitles,
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            TrackChoiceRow(
                label = strings.optionOff,
                selected = textGroups.none { it.isSelected } && activeAssSubtitleIndex == null &&
                    burnInSubtitleIndex == null,
                onClick = {
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                    onPickSubtitleLanguage(SeriesTrackChoice.SUBTITLES_OFF)
                    onSelectExternalAssTrack(null)
                    if (burnInSubtitleIndex != null) onSelectBurnInSubtitle(null)
                },
                modifier = Modifier.focusRequester(firstFocusRequester)
            )
            textGroups.forEachIndexed { idx, group ->
                val format = group.getTrackFormat(0)
                val isForced = (format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0
                val label = listOfNotNull(
                    format.language?.uppercase()?.takeIf { it != "UND" },
                    format.label?.takeIf { it.isNotBlank() },
                    if (isForced) strings.playerForcedBadge else null
                ).distinct().joinToString(" • ")
                    .ifBlank { strings.playerSubtitleTrackN.format(idx + 1) }
                TrackChoiceRow(
                    label = label,
                    selected = group.isSelected && activeAssSubtitleIndex == null && burnInSubtitleIndex == null,
                    onClick = {
                        player.trackSelectionParameters = player.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                            .build()
                        if (!isForced) onPickSubtitleLanguage(format.language)
                        // The styled ASS overlay hides ExoPlayer's SubtitleView; drop it so the
                        // chosen track is actually visible.
                        if (activeAssSubtitleIndex != null) onSelectExternalAssTrack(null)
                        // Leaving burn-in reloads the stream: carry this pick over to it.
                        if (burnInSubtitleIndex != null) {
                            onLeaveBurnInForTextTrack(
                                matchJellyfinSubtitleTrack(format, session?.subtitleTracks.orEmpty())?.index
                            )
                        }
                    }
                )
            }
        }

        // Image-based subtitles (PGS / VobSub / DVB) — surfaced in HLS and available for explicit server burn-in
        if (!isTrailer && bitmapSubtitleTracks.isNotEmpty()) {
            SheetSectionHeader(strings.playerBitmapBurnInSection)
            bitmapSubtitleTracks.forEach { track ->
                val label = listOfNotNull(
                    track.language?.uppercase()?.takeIf { it != "UND" },
                    track.label.takeIf { it.isNotBlank() },
                    track.codec?.uppercase(),
                    if (track.isForced) strings.playerForcedBadge else null,
                    strings.playerBurnInBadge
                ).distinct().joinToString(" • ")
                TrackChoiceRow(
                    label = label,
                    selected = burnInSubtitleIndex == track.index,
                    onClick = {
                        if (!track.isForced) onPickSubtitleLanguage(track.language)
                        onSelectBurnInSubtitle(track.index)
                    }
                )
            }
        }

        // ASS / SSA Anime & Styled Subtitle Engine
        if (!isTrailer && assExternalTracks.isNotEmpty()) {
            SheetSectionHeader(strings.playerAssEngine)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssSubtitleMode.entries.forEach { mode ->
                    SettingChip(
                        label = mode.localized(strings),
                        selected = assSubtitleMode == mode,
                        onClick = { onSelectAssMode(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            assExternalTracks.forEach { ext ->
                val label = listOfNotNull(
                    ext.language?.uppercase(),
                    ext.title.ifBlank { strings.playerAssTrackN.format(ext.index) },
                    ext.codec?.uppercase(),
                    if (ext.isForced) strings.playerForcedBadge else null
                ).distinct().joinToString(" • ")
                TrackChoiceRow(
                    label = label,
                    selected = activeAssSubtitleIndex == ext.index,
                    onClick = {
                        if (!ext.isForced) onPickSubtitleLanguage(ext.language)
                        onSelectExternalAssTrack(ext)
                    }
                )
            }
        }

        // Subtitle Timing Sync (±ms)
        if (!isTrailer) {
            val offsetSec = subtitleOffsetMs / MS_PER_SECOND.toDouble()
            val offsetLabel = String.format(Locale.US, "%+.2fs", offsetSec)
            SheetSectionHeader(strings.playerSubtitleSync.format(offsetLabel))
            if (isBitmapSubtitle) {
                Text(
                    text = strings.playerSubtitleSyncBitmap,
                    color = Color(0xFFFFB74D),
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val syncModifier = if (!hasAnySubtitles) {
                    Modifier.weight(1f).focusRequester(firstFocusRequester)
                } else {
                    Modifier.weight(1f)
                }
                SettingChip(
                    label = "-0.5s",
                    selected = false,
                    onClick = { onAdjustSubtitleOffset(-500L) },
                    modifier = syncModifier
                )
                SettingChip(label = "-0.25s", selected = false, onClick = {
                    onAdjustSubtitleOffset(-250L)
                }, modifier = Modifier.weight(1f))
                SettingChip(
                    label = "0.0s",
                    selected = subtitleOffsetMs == 0L,
                    onClick = onResetSubtitleOffset,
                    modifier = Modifier.weight(1f)
                )
                SettingChip(label = "+0.25s", selected = false, onClick = {
                    onAdjustSubtitleOffset(250L)
                }, modifier = Modifier.weight(1f))
                SettingChip(label = "+0.5s", selected = false, onClick = {
                    onAdjustSubtitleOffset(500L)
                }, modifier = Modifier.weight(1f))
            }
        }

        // Live Caption Style Controls
        SheetSectionHeader(strings.playerCaptionStyle)

        Text(strings.playerSubtitleSize, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                strings.sizeSmall to 0.8f,
                strings.sizeMedium to 1.0f,
                strings.sizeLarge to 1.3f
            ).forEach { (label, scale) ->
                SettingChip(
                    label = label,
                    selected = kotlin.math.abs(subtitleFontScale - scale) < 0.05f,
                    onClick = { onSetSubtitleAppearance(scale, subtitleBackgroundAlpha) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(strings.playerSubtitleBackground, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(strings.backgroundNone to 0f, "50%" to 0.5f, "80%" to 0.8f).forEach { (label, alpha) ->
                SettingChip(
                    label = label,
                    selected = kotlin.math.abs(subtitleBackgroundAlpha - alpha) < 0.05f,
                    onClick = { onSetSubtitleAppearance(subtitleFontScale, alpha) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(strings.settingsSubtitleColor, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SubtitleTextColor.entries.forEach { colorOption ->
                SettingChip(
                    label = colorOption.localized(strings),
                    selected = subtitleTextColor == colorOption,
                    onClick = { onSetSubtitleStyle(colorOption, null, null) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(strings.settingsSubtitleEdge, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SubtitleEdgeStyle.entries.forEach { edgeOption ->
                SettingChip(
                    label = edgeOption.localized(strings),
                    selected = subtitleEdgeStyle == edgeOption,
                    onClick = { onSetSubtitleStyle(null, edgeOption, null) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(strings.settingsSubtitlePosition, color = colors.textSecondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubtitlePosition.entries.forEach { posOption ->
                SettingChip(
                    label = posOption.localized(strings),
                    selected = subtitlePosition == posOption,
                    onClick = { onSetSubtitleStyle(null, null, posOption) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // On-Demand Jellyfin Remote Subtitle Search / Download
        if (!isTrailer) {
            SheetSectionHeader(strings.playerSearchSubtitles)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("eng" to "EN", "spa" to "ES", "fra" to "FR", "jpn" to "JP").forEach { (code, label) ->
                    SettingChip(
                        label = label,
                        selected = remoteSubtitleLanguage == code,
                        onClick = { onSearchRemoteSubtitles(code) },
                        modifier = Modifier.weight(1f)
                    )
                }
                SettingChip(
                    label = if (remoteSubtitlesLoading) strings.playerSearching else strings.navSearch,
                    selected = false,
                    onClick = { onSearchRemoteSubtitles(remoteSubtitleLanguage) },
                    modifier = Modifier.weight(1.4f)
                )
            }
            subtitleSearchMessage?.let { msg ->
                Text(msg, color = colors.textSecondary, fontSize = 12.sp)
            }
            if (remoteSubtitles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    remoteSubtitles.take(5).forEach { sub ->
                        val details = listOfNotNull(
                            sub.format?.uppercase(),
                            sub.downloadCount?.let { strings.playerSubtitleDownloads.format(it) },
                            if (sub.communityRating != null) {
                                String.format(
                                    Locale.US,
                                    "★%.1f",
                                    sub.communityRating
                                )
                            } else {
                                null
                            }
                        ).joinToString(" • ")
                        val label = if (details.isBlank()) sub.name else "${sub.name} ($details)"
                        TrackChoiceRow(
                            label = label,
                            selected = downloadingSubtitleId == sub.id,
                            onClick = { onDownloadRemoteSubtitle(sub.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AudioSideSheet(
    player: ExoPlayer,
    tracksRevision: Int,
    session: PlaybackSessionData?,
    isTrailer: Boolean,
    selectedAudioStreamIndex: Int?,
    audioOffsetMs: Long,
    audioPassthroughEnabled: Boolean,
    stereoDownmixEnabled: Boolean,
    nightModeEnabled: Boolean,
    onToggleNightMode: () -> Unit,
    onSelectServerAudioTrack: (Int, Boolean) -> Unit,
    /** An audio language was picked by hand: remembered for the series. */
    onPickAudioLanguage: (String?) -> Unit,
    onAdjustAudioOffset: (Long) -> Unit,
    onResetAudioOffset: () -> Unit,
    onToggleAudioPassthrough: () -> Unit,
    onToggleStereoDownmix: () -> Unit,
    onClose: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val firstFocusRequester = remember { FocusRequester() }

    val audioGroups = remember(tracksRevision, player) {
        player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    }
    val serverAudioTracks = session?.audioTracks.orEmpty()
    val useServerAudioList = !isTrailer && session?.isHls == true && serverAudioTracks.isNotEmpty()
    val activeServerAudioIndex = selectedAudioStreamIndex
        ?: session?.activeAudioStreamIndex
        ?: serverAudioTracks.firstOrNull { it.isDefault }?.index
        ?: serverAudioTracks.firstOrNull()?.index

    val activeAudioLabel =
        remember(tracksRevision, audioGroups, useServerAudioList, activeServerAudioIndex, serverAudioTracks) {
            if (useServerAudioList) {
                serverAudioTracks.firstOrNull { it.index == activeServerAudioIndex }?.let {
                    formatServerAudioTrackLabel(
                        it,
                        strings
                    )
                }
            } else {
                audioGroups.firstOrNull { it.isSelected }?.let { group ->
                    formatAudioTrackLabel(group.getTrackFormat(0), 0, strings)
                }
            }
        }

    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { firstFocusRequester.requestFocus() }
    }

    val hasNoTracks = if (useServerAudioList) serverAudioTracks.isEmpty() else audioGroups.isEmpty()

    PlayerSideSheet(
        title = strings.playerAudio,
        subtitle = activeAudioLabel,
        icon = Icons.AutoMirrored.Filled.VolumeUp,
        onClose = onClose,
        closeFocusRequester = if (hasNoTracks && isTrailer) firstFocusRequester else remember { FocusRequester() }
    ) {
        SheetSectionHeader(strings.playerAudioTracks, showTopSpacer = false)
        if (useServerAudioList) {
            serverAudioTracks.forEachIndexed { idx, track ->
                TrackChoiceRow(
                    label = formatServerAudioTrackLabel(track, strings),
                    selected = track.index == activeServerAudioIndex,
                    onClick = {
                        if (track.index != activeServerAudioIndex) {
                            onPickAudioLanguage(track.language)
                            onSelectServerAudioTrack(track.index, false)
                        }
                    },
                    modifier = if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier
                )
            }
        } else if (audioGroups.isEmpty()) {
            Text(
                text = strings.playerNoAudioTracks,
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            audioGroups.forEachIndexed { idx, group ->
                val format = group.getTrackFormat(0)
                val label = formatAudioTrackLabel(format, idx, strings)
                val isSupportedLocally = group.isTrackSupported(0)
                TrackChoiceRow(
                    label = label,
                    selected = group.isSelected,
                    onClick = {
                        if (!group.isSelected) onPickAudioLanguage(format.language)
                        if (isSupportedLocally || isTrailer) {
                            player.trackSelectionParameters = player.trackSelectionParameters
                                .buildUpon()
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                                .build()
                        } else {
                            // Direct Play track cannot be decoded locally; fall back to server audio conversion.
                            val matchingServerTrack = serverAudioTracks.getOrNull(idx)
                                ?: serverAudioTracks.firstOrNull {
                                    SubtitleTrackSelector.normalizeLanguage(it.language) ==
                                        SubtitleTrackSelector.normalizeLanguage(format.language)
                                }
                            if (matchingServerTrack != null) {
                                onSelectServerAudioTrack(matchingServerTrack.index, true)
                            } else {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                                    .build()
                            }
                        }
                    },
                    modifier = if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier
                )
            }
        }

        if (!isTrailer) {
            // Audio Sync Offset (±ms)
            val audioOffsetLabel = String.format(Locale.US, "%+dms", audioOffsetMs)
            SheetSectionHeader(strings.playerAudioSync.format(audioOffsetLabel))
            Text(
                text = if (audioPassthroughEnabled) {
                    "${strings.playerAudioSyncHint} (PCM only — disabled during HDMI bitstream passthrough)"
                } else {
                    strings.playerAudioSyncHint
                },
                color = colors.textSecondary,
                fontSize = 11.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val offsetMod = if (hasNoTracks) {
                    Modifier.weight(
                        1f
                    ).focusRequester(firstFocusRequester)
                } else {
                    Modifier.weight(1f)
                }
                SettingChip(
                    label = "-250ms",
                    selected = false,
                    onClick = { onAdjustAudioOffset(-250L) },
                    modifier = offsetMod
                )
                SettingChip(
                    label = "-50ms",
                    selected = false,
                    onClick = { onAdjustAudioOffset(-50L) },
                    modifier = Modifier.weight(1f)
                )
                SettingChip(
                    label = "0ms",
                    selected = audioOffsetMs == 0L,
                    onClick = onResetAudioOffset,
                    modifier = Modifier.weight(1f)
                )
                SettingChip(
                    label = "+50ms",
                    selected = false,
                    onClick = { onAdjustAudioOffset(50L) },
                    modifier = Modifier.weight(1f)
                )
                SettingChip(
                    label = "+250ms",
                    selected = false,
                    onClick = { onAdjustAudioOffset(250L) },
                    modifier = Modifier.weight(1f)
                )
            }

            SheetSectionHeader(strings.playerAudioRouting)
            TrackChoiceRow(
                label = strings.playerPassthrough,
                selected = audioPassthroughEnabled,
                onClick = onToggleAudioPassthrough
            )
            TrackChoiceRow(
                label = if (audioPassthroughEnabled) "${strings.playerDownmix} (PCM)" else strings.playerDownmix,
                selected = stereoDownmixEnabled,
                onClick = onToggleStereoDownmix
            )
            TrackChoiceRow(
                label = if (audioPassthroughEnabled) "${strings.playerNightMode} (PCM)" else strings.playerNightMode,
                selected = nightModeEnabled,
                onClick = onToggleNightMode
            )
            Text(
                text = if (audioPassthroughEnabled) {
                    "${strings.playerNightModeHint} (PCM only — turn off passthrough for bitstream tracks)"
                } else {
                    strings.playerNightModeHint
                },
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }
    }
}
