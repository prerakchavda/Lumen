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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.material.icons.filled.SwapVert
import com.seerflix.tv.core.data.LiveTvLineup
import com.seerflix.tv.core.model.LiveChannelGroup
import com.seerflix.tv.core.model.LiveChannelSort
import com.seerflix.tv.core.model.LiveTvLayout

/*
 * Live TV lineup management: groups (create / rename / reorder / hide / delete), channel order,
 * merged duplicates, a channel's groups and its guide time offset. Everything is per profile
 * ([LiveTvLayout]) and only changes how this TV shows the lineup.
 */

internal fun liveSortLabel(sort: LiveChannelSort, strings: UiStrings): String = when (sort) {
    LiveChannelSort.PROVIDER -> strings.liveSortProvider
    LiveChannelSort.NUMBER -> strings.liveSortNumber
    LiveChannelSort.NAME -> strings.liveSortName
    LiveChannelSort.CUSTOM -> strings.liveSortCustom
}

/** "+30 min" / "−15 min" / "0". */
internal fun liveOffsetLabel(minutes: Int, strings: UiStrings): String = when {
    minutes == 0 -> strings.liveGuideOffsetNone
    minutes > 0 -> strings.liveGuideOffsetValue.format("+$minutes")
    else -> strings.liveGuideOffsetValue.format("−${-minutes}")
}

@Composable
private fun LiveDialogFrame(
    width: androidx.compose.ui.unit.Dp = 640.dp,
    firstFocus: FocusRequester,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            repeat(5) {
                withFrameNanos { }
                if (runCatching { firstFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
        Column(
            modifier = Modifier
                .width(width)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

/** Asks for a group name (new group or rename). A blank name is only accepted when [allowBlank]. */
@Composable
internal fun LiveTvNameDialog(
    title: String,
    initial: String,
    allowBlank: Boolean = false,
    maxLength: Int = 40,
    placeholder: String? = null,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val fieldFocus = remember { FocusRequester() }
    var name by remember { mutableStateOf(initial) }
    val keyboard = LocalSoftwareKeyboardController.current
    fun save() {
        if (name.isNotBlank() || allowBlank) {
            keyboard?.hide()
            onSave(name.trim())
        }
    }
    LiveDialogFrame(width = if (maxLength > 40) 820.dp else 520.dp, firstFocus = fieldFocus, onDismiss = onDismiss) {
        Text(title, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(maxLength) },
            placeholder = { Text(placeholder ?: strings.liveGroupName) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.white,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.badgeBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fieldFocus)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            LiveMenuButton(strings.commonSave, { save() }, Modifier.weight(1f), primary = true)
            LiveMenuButton(strings.actionCancel, onDismiss, Modifier.weight(1f))
        }
    }
}

/**
 * Groups & order: the lineup's order (provider / number / A–Z / own), merging duplicates, and
 * every group with move up / down, rename, hide / show and (custom groups) delete.
 */
@Composable
internal fun LiveTvGroupsDialog(
    channels: List<LiveTvChannel>,
    layout: LiveTvLayout,
    onUpdateLayout: ((LiveTvLayout) -> LiveTvLayout) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val firstFocus = remember { FocusRequester() }
    var renaming by remember { mutableStateOf<LiveTvLineup.GuideGroup?>(null) }
    var creating by remember { mutableStateOf(false) }
    val groups = remember(channels, layout) { LiveTvLineup.groups(channels, layout, includeHidden = true) }

    renaming?.let { g ->
        LiveTvNameDialog(
            title = strings.liveRenameGroup,
            initial = g.name,
            // Clearing a provider group's name brings its own back.
            allowBlank = !g.isCustom,
            onSave = { name ->
                onUpdateLayout { LiveTvLineup.renameGroup(it, g.key, name) }
                renaming = null
            },
            onDismiss = { renaming = null }
        )
    }
    if (creating) {
        LiveTvNameDialog(
            title = strings.liveNewGroup,
            initial = "",
            onSave = { name ->
                onUpdateLayout { l ->
                    l.copy(customGroups = l.customGroups + LiveChannelGroup(LiveTvLineup.newGroupId(l.customGroups), name))
                }
                creating = false
            },
            onDismiss = { creating = false }
        )
    }

    LiveDialogFrame(width = 720.dp, firstFocus = firstFocus, onDismiss = onDismiss) {
        Text(strings.liveManageGroups, color = colors.white, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(strings.liveSortLabel, color = colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiveChannelSort.entries.forEachIndexed { idx, sort ->
                LiveTvChipButton(
                    label = liveSortLabel(sort, strings),
                    selected = layout.sort == sort,
                    onClick = { onUpdateLayout { it.copy(sort = sort) } },
                    modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier
                )
            }
        }
        if (layout.sort == LiveChannelSort.CUSTOM) {
            Text(strings.liveSortCustomHint, color = colors.textMuted, fontSize = 12.sp)
        }
        LiveTvChipButton(
            label = "${strings.liveMergeDuplicates}: ${if (layout.mergeDuplicates) strings.optionOn else strings.optionOff}",
            selected = layout.mergeDuplicates,
            onClick = { onUpdateLayout { it.copy(mergeDuplicates = !it.mergeDuplicates) } }
        )
        Text(strings.liveMergeDuplicatesHint, color = colors.textMuted, fontSize = 12.sp)

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(strings.liveGroupsTitle, color = colors.white, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            LiveTvChipButton(label = "+ ${strings.liveNewGroup}", selected = false, onClick = { creating = true })
        }
        if (groups.isEmpty()) {
            Text(strings.liveGroupsEmpty, color = colors.textSecondary, fontSize = 13.sp)
        }
        groups.forEachIndexed { idx, g ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = g.name,
                        color = if (g.hidden) colors.textMuted else colors.white,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            strings.liveChannelsShort.format(g.channelCount),
                            strings.liveGroupCustomTag.takeIf { g.isCustom },
                            strings.liveGroupHiddenTag.takeIf { g.hidden }
                        ).joinToString(" · "),
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
                if (idx > 0) {
                    LiveTvChipButton(label = "▲", selected = false, onClick = { onUpdateLayout { LiveTvLineup.moveGroup(it, channels, g.key, -1) } })
                }
                if (idx < groups.lastIndex) {
                    LiveTvChipButton(label = "▼", selected = false, onClick = { onUpdateLayout { LiveTvLineup.moveGroup(it, channels, g.key, 1) } })
                }
                LiveTvChipButton(label = strings.liveRenameGroup, selected = false, onClick = { renaming = g })
                LiveTvChipButton(
                    label = if (g.hidden) strings.liveShowGroup else strings.liveHideGroup,
                    selected = false,
                    onClick = { onUpdateLayout { LiveTvLineup.toggleGroupHidden(it, g.key) } }
                )
                if (g.isCustom) {
                    LiveTvChipButton(label = strings.liveDeleteGroup, selected = false, onClick = { onUpdateLayout { LiveTvLineup.deleteGroup(it, g.key) } })
                }
            }
        }
        LiveMenuButton(strings.commonDone, onDismiss, Modifier.padding(top = 6.dp), primary = true)
    }
}

/**
 * The channel-menu part of lineup management: which custom groups [channel] is in (toggle, or a
 * new group with it), its guide time offset, and moving it in the lineup.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun LiveTvChannelArrangeSection(
    channel: LiveTvChannel,
    layout: LiveTvLayout,
    onUpdateLayout: ((LiveTvLayout) -> LiveTvLayout) -> Unit,
    onMoveChannel: (() -> Unit)?
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        LiveTvNameDialog(
            title = strings.liveNewGroup,
            initial = "",
            onSave = { name ->
                onUpdateLayout { l ->
                    l.copy(customGroups = l.customGroups + LiveChannelGroup(LiveTvLineup.newGroupId(l.customGroups), name, listOf(channel.id)))
                }
                creating = false
            },
            onDismiss = { creating = false }
        )
    }
    Text(strings.liveAddToGroup, color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        layout.customGroups.forEach { g ->
            val inGroup = channel.allIds.any { it in g.channelIds }
            LiveTvChipButton(
                label = (if (inGroup) "✓  " else "") + g.name,
                selected = inGroup,
                onClick = {
                    onUpdateLayout { l ->
                        if (inGroup) {
                            // Remove every copy (a merged channel may be listed under another id).
                            l.copy(customGroups = l.customGroups.map {
                                if (it.id == g.id) it.copy(channelIds = it.channelIds - channel.allIds.toSet()) else it
                            })
                        } else LiveTvLineup.toggleInGroup(l, g.id, channel.id)
                    }
                }
            )
        }
        LiveTvChipButton(label = "+ ${strings.liveNewGroup}", selected = false, onClick = { creating = true })
    }
    val offset = layout.epgOffsetMinutes[channel.id] ?: 0
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(strings.liveGuideOffset, color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        LiveTvChipButton(label = "− 15", selected = false, onClick = {
            onUpdateLayout { it.copy(epgOffsetMinutes = LiveTvLineup.withOffset(it.epgOffsetMinutes, channel.id, offset - 15)) }
        })
        Text(
            text = liveOffsetLabel(offset, strings),
            color = if (offset != 0) colors.accent else colors.white,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = 70.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        LiveTvChipButton(label = "+ 15", selected = false, onClick = {
            onUpdateLayout { it.copy(epgOffsetMinutes = LiveTvLineup.withOffset(it.epgOffsetMinutes, channel.id, offset + 15)) }
        })
        if (offset != 0) {
            LiveTvChipButton(label = strings.commonReset, selected = false, onClick = {
                onUpdateLayout { it.copy(epgOffsetMinutes = LiveTvLineup.withOffset(it.epgOffsetMinutes, channel.id, 0)) }
            })
        }
    }
    if (channel.alternateIds.isNotEmpty()) {
        Text(strings.liveMergedSources.format(channel.allIds.size), color = colors.textMuted, fontSize = 12.sp)
    }
    if (onMoveChannel != null) {
        LiveMenuButton(strings.liveMoveChannel, onMoveChannel, icon = Icons.Filled.SwapVert)
    }
}
