package com.seerflix.tv.feature.multiview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens

private const val FOCUS_RETRY_FRAMES = 5
private const val MUTED_TEXT_ALPHA = 0.7f

internal data class TileMenuActions(
    val onFullScreen: () -> Unit,
    val onRetry: () -> Unit,
    val onChange: () -> Unit,
    val onRemove: () -> Unit,
    val onDismiss: () -> Unit
)

@Composable
internal fun TileMenu(
    failed: Boolean,
    canRemove: Boolean,
    actions: TileMenuActions
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = actions.onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            repeat(FOCUS_RETRY_FRAMES) {
                withFrameNanos { }
                if (runCatching { firstFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
        Column(
            modifier = Modifier
                .width(380.dp)
                .clip(RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (failed) {
                MenuButton(strings.liveMultiviewRetry, actions.onRetry, Modifier.focusRequester(firstFocus))
                MenuButton(strings.liveMultiviewFullScreen, actions.onFullScreen)
            } else {
                MenuButton(strings.liveMultiviewFullScreen, actions.onFullScreen, Modifier.focusRequester(firstFocus))
            }
            MenuButton(strings.liveMultiviewSwap, actions.onChange)
            if (canRemove) MenuButton(strings.liveMultiviewRemove, actions.onRemove)
        }
    }
}

@Composable
internal fun MenuButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.white else colors.secondaryButtonBg)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        Text(
            label,
            color = if (focused) colors.deepBlack else colors.white,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun ChannelPicker(
    channels: List<LiveTvChannel>,
    loaded: Boolean,
    nowMs: Long,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(loaded, channels.isEmpty()) {
            repeat(FOCUS_RETRY_FRAMES) {
                withFrameNanos { }
                if (runCatching { firstFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
        Column(
            modifier = Modifier
                .width(620.dp)
                .clip(RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(strings.liveMultiviewPickTitle, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            when {
                !loaded -> {
                    Text(strings.liveMultiviewLoading, color = colors.textSecondary, fontSize = 15.sp)
                    MenuButton(strings.commonClose, onDismiss, Modifier.focusRequester(firstFocus))
                }
                channels.isEmpty() -> {
                    Text(strings.liveNoChannels, color = colors.textSecondary, fontSize = 15.sp)
                    MenuButton(strings.commonClose, onDismiss, Modifier.focusRequester(firstFocus))
                }
                else -> LazyColumn(
                    modifier = Modifier.heightIn(max = 470.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(channels, key = { it.id }) { ch ->
                        val isFirst = ch.id == channels.first().id
                        PickerRow(
                            channel = ch,
                            nowTitle = LiveTvEpgHelper.nowAndNext(ch, nowMs).first?.title,
                            onClick = { onPick(ch.id) },
                            modifier = if (isFirst) Modifier.focusRequester(firstFocus) else Modifier
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(channel: LiveTvChannel, nowTitle: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) colors.deepBlack else colors.white
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.white else colors.secondaryButtonBg)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            channel.number.orEmpty(),
            color = if (focused) colors.deepBlack.copy(alpha = MUTED_TEXT_ALPHA) else colors.textSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(44.dp)
        )
        Box(modifier = Modifier.width(56.dp), contentAlignment = Alignment.Center) {
            if (channel.logoUrl != null) {
                SizedAsyncImage(
                    url = channel.logoUrl,
                    contentDescription = null,
                    width = 52.dp,
                    height = 30.dp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 52.dp, height = 30.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                channel.name,
                color = fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (nowTitle != null) {
                Text(
                    nowTitle,
                    color = if (focused) colors.deepBlack.copy(alpha = MUTED_TEXT_ALPHA) else colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
