package com.seerflix.tv.feature.multiview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.ui.components.WatchTimeBlockedScreen
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

private const val FOCUS_RETRY_FRAMES = 5
private const val ADD_TILE_ALPHA = 0.5f

private data class MultiviewGridConfig(
    val nowMs: Long,
    val player: MultiviewPlayerConfig,
    val initialFocusedSlotId: Long?
)

private data class MultiviewGridActions(
    val onBack: () -> Unit,
    val onWatchFullScreen: (String) -> Unit,
    val onStarted: (Long) -> Unit,
    val onStablePlayback: (Long) -> Unit,
    val onFailed: (Long, Boolean) -> Unit,
    val onOpenPicker: (Long?) -> Unit,
    val onClosePicker: () -> Unit,
    val onPickChannel: (String) -> Unit,
    val onRetry: (Long) -> Unit,
    val onRemove: (Long) -> Unit
)

/**
 * Live TV Multiview: 2-4 channels in a grid. D-pad moves between tiles and the sound follows the
 * highlighted one; OK opens the tile's options (full screen, change channel, remove); the last
 * tile adds a channel until there are four. Stops decoders and reporting on ON_STOP.
 */
@Composable
fun MultiviewScreen(
    onBack: () -> Unit,
    onWatchFullScreen: (String) -> Unit,
    viewModel: MultiviewViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isForeground = true
                    viewModel.onForegrounded()
                }
                Lifecycle.Event.ON_STOP -> {
                    isForeground = false
                    viewModel.onBackgrounded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val nowMs by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(MS_PER_MINUTE - System.currentTimeMillis() % MS_PER_MINUTE)
            value = System.currentTimeMillis()
        }
    }
    state.watchTimeBlockedMessage?.let { message ->
        WatchTimeBlockedScreen(
            message = message,
            onBack = onBack,
            onGrant = if (state.watchTimeCanGrant) {
                { pin, minutes -> viewModel.grantMoreWatchTime(pin, minutes) }
            } else {
                null
            }
        )
        return
    }
    MultiviewGridContent(
        state = state,
        config = MultiviewGridConfig(
            nowMs = nowMs,
            player = MultiviewPlayerConfig(
                mediaHttpClient = viewModel.mediaHttpClient,
                softwareAudioDecoding = viewModel.softwareAudioDecodingEnabled,
                isForeground = isForeground
            ),
            initialFocusedSlotId = null
        ),
        actions = MultiviewGridActions(
            onBack = onBack,
            onWatchFullScreen = onWatchFullScreen,
            onStarted = viewModel::onStarted,
            onStablePlayback = viewModel::onStablePlayback,
            onFailed = viewModel::onFailed,
            onOpenPicker = viewModel::openPicker,
            onClosePicker = viewModel::closePicker,
            onPickChannel = viewModel::pickChannel,
            onRetry = viewModel::retry,
            onRemove = viewModel::removeSlot
        )
    )
}

/** Multiview's layout, separate from the view-model (also rendered by the screenshot tests). */
@Composable
internal fun MultiviewContent(
    state: MultiviewUiState,
    nowMs: Long,
    mediaHttpClient: OkHttpClient?,
    softwareAudioDecoding: Boolean,
    onBack: () -> Unit,
    onWatchFullScreen: (String) -> Unit,
    onStarted: (Long) -> Unit,
    onFailed: (Long, Boolean) -> Unit,
    onOpenPicker: (Long?) -> Unit,
    onClosePicker: () -> Unit,
    onPickChannel: (String) -> Unit,
    onRetry: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    initialFocusedSlotId: Long? = null
) {
    MultiviewGridContent(
        state = state,
        config = MultiviewGridConfig(
            nowMs = nowMs,
            player = MultiviewPlayerConfig(
                mediaHttpClient = mediaHttpClient,
                softwareAudioDecoding = softwareAudioDecoding,
                isForeground = true
            ),
            initialFocusedSlotId = initialFocusedSlotId
        ),
        actions = MultiviewGridActions(
            onBack = onBack,
            onWatchFullScreen = onWatchFullScreen,
            onStarted = onStarted,
            onStablePlayback = {},
            onFailed = onFailed,
            onOpenPicker = onOpenPicker,
            onClosePicker = onClosePicker,
            onPickChannel = onPickChannel,
            onRetry = onRetry,
            onRemove = onRemove
        )
    )
}

@Composable
private fun MultiviewGridContent(
    state: MultiviewUiState,
    config: MultiviewGridConfig,
    actions: MultiviewGridActions
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    var focusedSlotId by remember { mutableStateOf(config.initialFocusedSlotId) }
    var menuSlotId by remember { mutableStateOf<Long?>(null) }
    val firstTileFocus = remember { FocusRequester() }
    val audioSlotId = focusedSlotId?.takeIf { id -> state.slots.any { it.slotId == id } }
        ?: state.slots.firstOrNull()?.slotId

    BackHandler(enabled = menuSlotId == null && !state.pickerOpen) { actions.onBack() }

    LaunchedEffect(menuSlotId, state.slots) {
        if (menuSlotId != null && state.slots.none { it.slotId == menuSlotId }) {
            menuSlotId = null
        }
    }

    LaunchedEffect(state.slots.isNotEmpty(), state.pickerOpen) {
        if (state.slots.isNotEmpty() && !state.pickerOpen && focusedSlotId == null) {
            repeat(FOCUS_RETRY_FRAMES) {
                withFrameNanos { }
                if (runCatching { firstTileFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
    }
    LaunchedEffect(state.slots.isEmpty(), state.pickerOpen) {
        if (state.slots.isEmpty() && !state.pickerOpen) actions.onBack()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.liveMultiview, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    strings.liveMultiviewHint,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            MultiviewGrid(
                state = state,
                config = config,
                focus = MultiviewGridFocus(
                    audioSlotId = audioSlotId,
                    firstTileFocus = firstTileFocus,
                    onFocusSlot = { focusedSlotId = it },
                    onOpenMenu = { menuSlotId = it }
                ),
                actions = actions,
                modifier = Modifier.weight(1f)
            )
        }
    }

    val menuSlot = state.slots.firstOrNull { it.slotId == menuSlotId }
    if (menuSlot != null) {
        TileMenu(
            failed = menuSlot.failed,
            canRemove = state.slots.size > 1,
            actions = TileMenuActions(
                onFullScreen = {
                    menuSlotId = null
                    actions.onWatchFullScreen(menuSlot.channelId)
                },
                onRetry = {
                    menuSlotId = null
                    actions.onRetry(menuSlot.slotId)
                },
                onChange = {
                    menuSlotId = null
                    actions.onOpenPicker(menuSlot.slotId)
                },
                onRemove = {
                    menuSlotId = null
                    focusedSlotId = null
                    actions.onRemove(menuSlot.slotId)
                },
                onDismiss = { menuSlotId = null }
            )
        )
    }

    if (state.pickerOpen) {
        val inUse = state.slots.map { it.channelId }.toSet()
        ChannelPicker(
            channels = state.channels.filter { it.id !in inUse },
            loaded = state.channelsLoaded,
            nowMs = config.nowMs,
            onPick = actions.onPickChannel,
            onDismiss = actions.onClosePicker
        )
    }
}

private data class MultiviewGridFocus(
    val audioSlotId: Long?,
    val firstTileFocus: FocusRequester,
    val onFocusSlot: (Long?) -> Unit,
    val onOpenMenu: (Long) -> Unit
)

@Composable
private fun MultiviewGrid(
    state: MultiviewUiState,
    config: MultiviewGridConfig,
    focus: MultiviewGridFocus,
    actions: MultiviewGridActions,
    modifier: Modifier = Modifier
) {
    val showAddTile = state.canAdd && state.slots.isNotEmpty()
    val tileCount = state.slots.size + if (showAddTile) 1 else 0
    val (cols, rows) = LiveTvEpgHelper.multiviewGrid(tileCount)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (r in 0 until rows) {
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (c in 0 until cols) {
                    MultiviewGridCell(
                        cell = MultiviewGridCellParams(r * cols + c, showAddTile),
                        state = state,
                        config = config,
                        focus = focus,
                        actions = actions
                    )
                }
            }
        }
    }
}

private data class MultiviewGridCellParams(
    val index: Int,
    val showAddTile: Boolean
)

@Composable
private fun androidx.compose.foundation.layout.RowScope.MultiviewGridCell(
    cell: MultiviewGridCellParams,
    state: MultiviewUiState,
    config: MultiviewGridConfig,
    focus: MultiviewGridFocus,
    actions: MultiviewGridActions
) {
    val modifier = Modifier.weight(1f).fillMaxSize()
    when {
        cell.index < state.slots.size -> {
            val slot = state.slots[cell.index]
            val mod = if (cell.index == 0) modifier.focusRequester(focus.firstTileFocus) else modifier
            key(slot.slotId) {
                MultiviewTile(
                    props = MultiviewTileProps(
                        slot = slot,
                        channel = state.channels.firstOrNull { it.id == slot.channelId },
                        liveScores = state.liveScores,
                        nowMs = config.nowMs,
                        hasAudio = slot.slotId == focus.audioSlotId,
                        focusedForPreview = slot.slotId == config.initialFocusedSlotId
                    ),
                    config = config.player,
                    actions = MultiviewTileActions(
                        onStarted = { actions.onStarted(slot.slotId) },
                        onStablePlayback = { actions.onStablePlayback(slot.slotId) },
                        onFailed = { started -> actions.onFailed(slot.slotId, started) },
                        onFocused = { focus.onFocusSlot(slot.slotId) },
                        onClick = { focus.onOpenMenu(slot.slotId) }
                    ),
                    modifier = mod
                )
            }
        }
        cell.index == state.slots.size && cell.showAddTile -> AddChannelTile(
            onClick = { actions.onOpenPicker(null) },
            onFocused = { focus.onFocusSlot(null) },
            modifier = modifier
        )
        else -> Spacer(modifier)
    }
}

@Composable
private fun AddChannelTile(onClick: () -> Unit, onFocused: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier.clip(shape)
            .background(if (focused) colors.white else colors.surface.copy(alpha = ADD_TILE_ALPHA))
            .border(if (focused) 3.dp else 1.dp, if (focused) colors.accent else colors.badgeBorder, shape)
            .onFocusChanged {
                val f = it.isFocused || it.hasFocus
                if (f && !focused) onFocused()
                focused = f
            }
            .tvClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = if (focused) colors.deepBlack else colors.white,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.size(6.dp))
            Text(
                strings.liveMultiviewAddChannel,
                color = if (focused) colors.deepBlack else colors.white,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
