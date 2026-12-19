package com.seerflix.tv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.seerflix.tv.core.data.LiveGame
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvFilter
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.theme.SeerflixTokens
import java.time.format.DateTimeFormatter

private const val FOCUS_RETRY_ATTEMPTS = 5
private const val PRIMARY_BUTTON_ALPHA = 0.9f

@Immutable
internal data class LiveTvFilterState(
    val selectedFilter: LiveTvFilter,
    val selectedGroup: String?,
    val groups: List<String>,
    val hasRecent: Boolean,
    val hiddenCount: Int = 0,
    val showingHidden: Boolean = false
)

@Immutable
internal data class LiveTvFilterActions(
    val onSelect: (LiveTvFilter, String?) -> Unit,
    val onSelectHidden: () -> Unit = {},
    val onDismiss: () -> Unit
)

@Immutable
internal data class LiveTvProgramDialogOptions(
    val selectedProgram: LiveTvProgram? = null,
    val isHidden: Boolean = false,
    val reminderProgramIds: Set<String> = emptySet(),
    val liveScores: Map<String, LiveGame> = emptyMap()
)

@Immutable
internal data class LiveTvProgramDialogActions(
    val onWatch: () -> Unit,
    val onToggleFavorite: () -> Unit = {},
    val onToggleHidden: (() -> Unit)? = null,
    val onToggleReminder: ((LiveTvProgram) -> Unit)? = null,
    val onDismiss: () -> Unit
)

private data class FilterOptionRow(
    val key: String,
    val label: String,
    val selected: Boolean,
    val icon: ImageVector? = null,
    val onClick: () -> Unit
)

internal fun liveFilterLabel(filter: LiveTvFilter, strings: UiStrings): String = when (filter) {
    LiveTvFilter.ALL -> strings.liveFilterAll
    LiveTvFilter.FAVORITES -> strings.liveFilterFavorites
    LiveTvFilter.RECENT -> strings.liveFilterRecent
    LiveTvFilter.MOVIES -> strings.liveFilterMovies
    LiveTvFilter.SPORTS -> strings.liveFilterSports
    LiveTvFilter.NEWS -> strings.liveFilterNews
    LiveTvFilter.KIDS -> strings.liveFilterKids
}

@Composable
internal fun LiveTvFilterPicker(
    state: LiveTvFilterState,
    actions: LiveTvFilterActions
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val firstFocus = remember { FocusRequester() }
    val filters = LiveTvFilter.entries.filter { it != LiveTvFilter.RECENT || state.hasRecent }
    val focusKey = (if (state.showingHidden) "h:" else null)
        ?: state.selectedGroup?.takeIf { it in state.groups }?.let { "g:$it" }
        ?: state.selectedFilter.takeIf { it in filters }?.let { "f:${it.name}" }
        ?: "f:${filters.first().name}"

    Dialog(
        onDismissRequest = actions.onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        RequestInitialFocus(firstFocus)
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
            val sections = buildFilterOptionSections(filters, state, strings, actions)
            sections.forEachIndexed { idx, rows ->
                if (idx > 0) Spacer(Modifier.height(6.dp))
                rows.forEach { row ->
                    val modifier = if (focusKey == row.key) Modifier.focusRequester(firstFocus) else Modifier
                    LiveMenuButton(
                        label = (if (row.selected) "✓  " else "") + row.label,
                        onClick = row.onClick,
                        modifier = modifier,
                        icon = row.icon
                    )
                }
            }
        }
    }
}

private fun buildFilterOptionSections(
    filters: List<LiveTvFilter>,
    state: LiveTvFilterState,
    strings: UiStrings,
    actions: LiveTvFilterActions
): List<List<FilterOptionRow>> = buildList {
    add(
        filters.map { filter ->
            FilterOptionRow(
                key = "f:${filter.name}",
                label = liveFilterLabel(filter, strings),
                selected = !state.showingHidden && state.selectedGroup == null && state.selectedFilter == filter,
                onClick = { actions.onSelect(filter, null) }
            )
        }
    )
    if (state.groups.isNotEmpty()) {
        add(
            state.groups.map { group ->
                FilterOptionRow(
                    key = "g:$group",
                    label = group,
                    selected = state.selectedGroup == group,
                    onClick = { actions.onSelect(LiveTvFilter.ALL, group) }
                )
            }
        )
    }
    if (state.hiddenCount > 0) {
        add(
            listOf(
                FilterOptionRow(
                    key = "h:",
                    label = strings.liveFilterHidden.format(state.hiddenCount),
                    selected = state.showingHidden,
                    icon = Icons.Filled.VisibilityOff,
                    onClick = actions.onSelectHidden
                )
            )
        )
    }
}

@Composable
internal fun LiveTvNumberOverlay(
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
            Text(
                strings.liveNoChannelNumber.format(digits),
                color = colors.white,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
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
                    channel.currentProgram?.title?.let { title ->
                        Text(
                            title,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiveTvProgramDialog(
    channel: LiveTvChannel,
    options: LiveTvProgramDialogOptions,
    actions: LiveTvProgramDialogActions
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val programTimeFmt = rememberLiveTvClockFormatter(strings.languageCode)
    val dayFmt = rememberLiveTvDayFormatter(strings.languageCode)
    val firstFocus = remember { FocusRequester() }
    val nowMs = remember { System.currentTimeMillis() }
    val headline = options.selectedProgram ?: channel.currentProgram ?: channel.nextProgram
    val upNext = if (options.selectedProgram == null && headline == channel.currentProgram) {
        channel.nextProgram
    } else {
        null
    }

    Dialog(
        onDismissRequest = actions.onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        RequestInitialFocus(firstFocus)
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
                score = headline?.id?.let { options.liveScores[it] },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(LIVE_HERO_HEIGHT)
            )
            if (upNext != null) {
                ProgramDialogUpNext(upNext, programTimeFmt)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                LiveMenuButton(
                    label = strings.dvrWatchLive,
                    onClick = actions.onWatch,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(firstFocus),
                    icon = Icons.Filled.PlayArrow,
                    primary = true
                )
                LiveMenuButton(
                    label = if (channel.isFavorite) strings.liveFavoriteRemove else strings.liveFavoriteAdd,
                    onClick = actions.onToggleFavorite,
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.Star
                )
            }
            ProgramDialogSecondaryActions(headline, nowMs, options, actions)
        }
    }
}

@Composable
private fun ProgramDialogUpNext(upNext: LiveTvProgram, programTimeFmt: DateTimeFormatter) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val range = LiveTvEpgHelper.timeRangeLabel(upNext, programTimeFmt)
    Text(
        text = "${strings.liveUpNext}  ${upNext.title}${if (range.isNotBlank()) "  •  $range" else ""}",
        color = colors.textSecondary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun ProgramDialogSecondaryActions(
    headline: LiveTvProgram?,
    nowMs: Long,
    options: LiveTvProgramDialogOptions,
    actions: LiveTvProgramDialogActions
) {
    val strings = AppStrings.current
    val reminded = headline != null && headline.id in options.reminderProgramIds
    val toggleReminder = actions.onToggleReminder
    val remindAction = toggleReminder?.takeIf {
        headline != null && (reminded || LiveTvEpgHelper.canRemind(headline, nowMs))
    }
    val hideAction = actions.onToggleHidden
    if (remindAction == null && hideAction == null) return

    val remindLabel = if (reminded) strings.liveReminderCancel else strings.liveRemindMe
    val hideLabel = if (options.isHidden) strings.liveUnhideChannel else strings.liveHideChannel
    val hideIcon = if (options.isHidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (remindAction != null && headline != null) {
            LiveMenuButton(
                label = remindLabel,
                onClick = { remindAction(headline) },
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.NotificationsActive
            )
        }
        if (hideAction != null) {
            LiveMenuButton(
                label = hideLabel,
                onClick = hideAction,
                modifier = Modifier.weight(1f),
                icon = hideIcon
            )
        }
    }
}

@Composable
private fun LiveMenuButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    val background = when {
        focused -> colors.white
        primary -> colors.primaryButtonBg.copy(alpha = PRIMARY_BUTTON_ALPHA)
        else -> colors.secondaryButtonBg
    }
    val fg = when {
        focused -> colors.deepBlack
        primary -> colors.primaryButtonFg
        else -> colors.white
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        }
        Text(
            label,
            color = fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RequestInitialFocus(focusRequester: FocusRequester) {
    LaunchedEffect(Unit) {
        repeat(FOCUS_RETRY_ATTEMPTS) {
            withFrameNanos { }
            if (runCatching { focusRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
}
