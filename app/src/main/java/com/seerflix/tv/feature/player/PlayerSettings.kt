package com.seerflix.tv.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.SleepTimerOption
import com.seerflix.tv.core.model.VideoResizeMode
import com.seerflix.tv.feature.settings.localized
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import kotlinx.coroutines.delay

@Composable
internal fun PlaybackSettingsSideSheet(
    session: PlaybackSessionData?,
    isTrailer: Boolean,
    isLiveTv: Boolean = false,
    selectedSpeed: Float,
    selectedQuality: QualityPreset,
    selectedMediaSourceId: String?,
    videoResizeMode: VideoResizeMode,
    sleepTimerOption: SleepTimerOption,
    autoSkipIntro: Boolean,
    autoSkipRecap: Boolean,
    autoSkipCommercials: Boolean,
    frameRateMatchMode: FrameRateMatchMode,
    showStreamInfo: Boolean,
    onSelectSpeed: (Float) -> Unit,
    onSelectQuality: (QualityPreset) -> Unit,
    onSwitchMediaSource: (String) -> Unit,
    onSelectResizeMode: (VideoResizeMode) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onToggleAutoSkipIntro: () -> Unit,
    onToggleAutoSkipRecap: () -> Unit,
    onToggleAutoSkipCommercials: () -> Unit,
    onSelectFrameRateMatchMode: (FrameRateMatchMode) -> Unit,
    onToggleStreamInfo: () -> Unit,
    onOpenExternalPlayer: () -> Unit,
    onClose: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val firstFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { firstFocusRequester.requestFocus() }
    }

    val summary = listOfNotNull(
        session?.resolutionLabel,
        selectedQuality.localized(strings),
        "${selectedSpeed}x"
    ).joinToString(" • ")

    PlayerSideSheet(
        title = strings.playerPlaybackSettings,
        subtitle = summary,
        icon = Icons.Filled.Settings,
        onClose = onClose
    ) {
        // Streaming Quality / Bitrate Cap
        if (!isTrailer) {
            SheetSectionHeader(strings.playerVideoQuality, showTopSpacer = false)
            QualityPreset.entries.forEachIndexed { idx, preset ->
                TrackChoiceRow(
                    label = preset.localized(strings),
                    selected = selectedQuality == preset,
                    onClick = { onSelectQuality(preset) },
                    modifier = if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier
                )
            }
        }

        // Versions & Editions (Multiple MediaSources)
        val sources = session?.mediaSources.orEmpty()
        if (!isTrailer && sources.size > 1) {
            SheetSectionHeader(strings.labelVersions)
            sources.forEach { src ->
                TrackChoiceRow(
                    label = src.displayLabel,
                    selected = src.id == (selectedMediaSourceId ?: session?.mediaSourceId),
                    onClick = { onSwitchMediaSource(src.id) }
                )
            }
        }

        // Aspect Ratio / Zoom Mode
        SheetSectionHeader(strings.playerAspectRatio, showTopSpacer = !isTrailer)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoResizeMode.entries.forEachIndexed { idx, mode ->
                SettingChip(
                    label = mode.localized(strings),
                    selected = videoResizeMode == mode,
                    onClick = { onSelectResizeMode(mode) },
                    modifier = if (isTrailer && idx == 0) {
                        Modifier.weight(1f).focusRequester(firstFocusRequester)
                    } else {
                        Modifier.weight(1f)
                    }
                )
            }
        }

        // Playback Speed
        SheetSectionHeader(strings.playerSpeed)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { spd ->
                SettingChip(
                    label = "${spd}x",
                    selected = selectedSpeed == spd,
                    onClick = { onSelectSpeed(spd) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Sleep Timer
        if (!isTrailer) {
            SheetSectionHeader(strings.playerSleepTimer)
            val sleepEntries = SleepTimerOption.entries
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sleepEntries.take(3).forEach { opt ->
                    SettingChip(
                        label = opt.localized(strings, isLiveTv),
                        selected = sleepTimerOption == opt,
                        onClick = { onSelectSleepTimer(opt) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sleepEntries.drop(3).forEach { opt ->
                    SettingChip(
                        label = opt.localized(strings, isLiveTv),
                        selected = sleepTimerOption == opt,
                        onClick = { onSelectSleepTimer(opt) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Display & Automation (Frame-Rate Matching & Auto-Skip)
        if (!isTrailer) {
            SheetSectionHeader(strings.playerAutomation)
            Text(strings.settingsFrameRateTitle, color = colors.textSecondary, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FrameRateMatchMode.entries.forEach { mode ->
                    SettingChip(
                        label = mode.localized(strings),
                        selected = frameRateMatchMode == mode,
                        onClick = { onSelectFrameRateMatchMode(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            TrackChoiceRow(
                label = strings.settingsAutoSkipIntroTitle,
                selected = autoSkipIntro,
                onClick = onToggleAutoSkipIntro
            )
            TrackChoiceRow(
                label = strings.settingsAutoSkipRecapTitle,
                selected = autoSkipRecap,
                onClick = onToggleAutoSkipRecap
            )
            TrackChoiceRow(
                label = strings.playerAutoSkipCommercials,
                selected = autoSkipCommercials,
                onClick = onToggleAutoSkipCommercials
            )
        }

        // Diagnostics & External Player
        SheetSectionHeader(strings.playerStreamInfo)
        TrackChoiceRow(
            label = strings.playerStreamInfo,
            selected = showStreamInfo,
            onClick = onToggleStreamInfo
        )
        if (!isTrailer) {
            TrackChoiceRow(
                label = strings.actionExternalPlayer,
                selected = false,
                onClick = onOpenExternalPlayer
            )
        }
    }
}

@Composable
internal fun SettingChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(corner)
            .background(
                when {
                    selected -> colors.white
                    focused -> colors.surfaceElevated
                    else -> colors.surface
                }
            )
            .then(
                if (focused) {
                    Modifier.border(2.dp, colors.accent, corner)
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) colors.deepBlack else colors.white,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TrackChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(corner)
            .background(
                when {
                    focused -> colors.surfaceElevated
                    selected -> colors.surfaceElevated.copy(alpha = 0.7f)
                    else -> colors.surface
                }
            )
            .then(
                if (focused) {
                    Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                } else if (selected) {
                    Modifier.border(1.dp, colors.accent.copy(alpha = 0.6f), corner)
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.white,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Text(AppStrings.current.commonActive, color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}
