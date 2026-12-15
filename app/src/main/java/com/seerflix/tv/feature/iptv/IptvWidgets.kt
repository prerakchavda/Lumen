package com.seerflix.tv.feature.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.formatPlaybackTime
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.TvTextFieldContainer
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@Composable
internal fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(TiviPalette.canvasBrush)) { content() }
    }
}

@Composable
internal fun Backdrop(url: String?) {
    if (url == null) return
    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            alpha = 0.35f
        )
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    listOf(TiviPalette.canvasBottom, TiviPalette.canvasBottom.copy(alpha = 0.78f), Color.Transparent)
                )
            )
        )
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, TiviPalette.canvasBottom.copy(alpha = 0.65f), TiviPalette.canvasBottom)
                )
            )
        )
    }
}

@Composable
internal fun ChannelLogo(url: String?, size: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(TiviPalette.logoPlate)
            .border(1.dp, TiviPalette.hairline, shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Tv,
            contentDescription = null,
            tint = TiviPalette.textMuted,
            modifier = Modifier.size(size / 2)
        )
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(4.dp)
            )
        }
    }
}

@Composable
internal fun ProgressBar(
    progress: Float,
    modifier: Modifier,
    track: Color = Color.White.copy(alpha = 0.16f),
    height: androidx.compose.ui.unit.Dp = 4.dp
) {
    val colors = SeerflixTokens.colors
    Box(modifier = modifier.height(height).clip(RoundedCornerShape(height / 2)).background(track)) {
        Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(colors.accent))
    }
}

@Composable
internal fun ListRow(
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    restoreKey: String? = null,
    verticalPadding: androidx.compose.ui.unit.Dp = 9.dp,
    content: @Composable androidx.compose.foundation.layout.RowScope.(focused: Boolean) -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.5.dp)
            .clip(shape)
            .background(
                when {
                    focused -> TiviPalette.rowFocused
                    selected -> colors.accent.copy(alpha = 0.14f)
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) colors.accent else Color.Transparent,
                shape = shape
            )
            .restoreFocus(restoreKey)
            .onFocusChanged {
                if (it.isFocused && !focused) onFocused()
                focused = it.isFocused
            }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = verticalPadding)
    ) {
        content(focused)
    }
}

@Composable
internal fun Pill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    focused && selected -> colors.accent
                    focused -> TiviPalette.rowFocused
                    selected -> colors.accent.copy(alpha = 0.24f)
                    else -> TiviPalette.cardSurface
                }
            )
            .border(
                width = if (focused) 1.5.dp else 1.dp,
                color = if (focused || selected) colors.accent else TiviPalette.hairline,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = if (focused || selected) TiviPalette.textPrimary else TiviPalette.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun IconPill(icon: ImageVector, description: String, onClick: () -> Unit) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(shape)
            .background(if (focused) TiviPalette.rowFocused else TiviPalette.cardSurface)
            .border(if (focused) 1.5.dp else 1.dp, if (focused) colors.accent else TiviPalette.hairline, shape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (focused) TiviPalette.textPrimary else TiviPalette.textSecondary,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
internal fun ActionButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(10.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    focused && primary -> colors.accent
                    focused -> TiviPalette.rowFocused
                    primary -> colors.accent.copy(alpha = 0.85f)
                    else -> TiviPalette.cardSurface
                }
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TiviPalette.textPrimary else if (primary) colors.accent else TiviPalette.hairline,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = TiviPalette.textPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = TiviPalette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    description: String? = null,
    onToggle: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) TiviPalette.rowFocused else TiviPalette.cardSurface)
            .border(if (focused) 1.5.dp else 1.dp, if (focused) colors.accent else TiviPalette.hairline, shape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TiviPalette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            description?.let { Text(it, color = TiviPalette.textMuted, fontSize = 12.sp, lineHeight = 16.sp) }
        }
        Spacer(Modifier.width(10.dp))
        TechBadge(
            text = if (checked) S.iptvOn else S.iptvOff,
            background = if (checked) colors.matchGreen.copy(alpha = 0.2f) else TiviPalette.badgeBg,
            textColor = if (checked) colors.matchGreen else TiviPalette.textMuted,
            borderColor = if (checked) colors.matchGreen.copy(alpha = 0.5f) else TiviPalette.hairline
        )
    }
}

@Composable
internal fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    val colors = SeerflixTokens.colors
    TvTextFieldContainer(
        modifier = Modifier.fillMaxWidth(),
        focusRingColor = colors.focusBorder,
        containerFocusRequester = focusRequester
    ) { fieldModifier ->
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, fontSize = 13.sp) },
            placeholder = { Text(placeholder, fontSize = 13.sp) },
            singleLine = true,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.white,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.badgeBorder,
                focusedLabelColor = colors.white,
                unfocusedLabelColor = colors.textSecondary
            ),
            modifier = fieldModifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    focusRequester: FocusRequester,
    onEditingChanged: (Boolean) -> Unit,
    modifier: Modifier
) {
    val colors = SeerflixTokens.colors
    TvTextFieldContainer(
        modifier = modifier,
        focusRingColor = colors.focusBorder,
        containerFocusRequester = focusRequester
    ) { fieldModifier ->
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, fontSize = 13.sp) },
            leadingIcon = {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
            // Without a handler the keyboard's Search key did nothing and the keyboard stayed up.
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                onSearch = { onSearch() },
                onDone = { onSearch() },
                onGo = { onSearch() }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.white,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.badgeBorder
            ),
            modifier = fieldModifier.onFocusChanged { onEditingChanged(it.isFocused) }.fillMaxWidth().height(50.dp)
        )
    }
}

@Composable
internal fun CenteredSpinner(label: String? = null, delayMs: Long = 0) {
    val colors = SeerflixTokens.colors
    // Most loads are instant now (cached lists); a short delay avoids a spinner flash.
    var visible by remember { mutableStateOf(delayMs == 0L) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) {
            delay(delayMs)
            visible = true
        }
    }
    if (!visible) return
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(color = colors.accent, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
        label?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                it,
                color = colors.textSecondary,
                fontSize = 14.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.widthIn(max = 460.dp)
            )
        }
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val cancelFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            delay(FOCUS_SETTLE_MS)
            runCatching { cancelFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(14.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (message.isNotBlank()) {
                Text(
                    message,
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Cancel is focused first so a stray OK press doesn't delete anything.
                ActionButton(
                    S.iptvCancel,
                    primary = false,
                    modifier = Modifier.focusRequester(cancelFocus),
                    onClick = onDismiss
                )
                ActionButton(confirmLabel, primary = true, onClick = onConfirm)
            }
        }
    }
}

@Composable
internal fun EmptyBox(text: String) {
    val colors = SeerflixTokens.colors
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = colors.textSecondary, fontSize = 15.sp, modifier = Modifier.widthIn(max = 480.dp))
    }
}

@Composable
internal fun ErrorBox(text: String, onRetry: () -> Unit) {
    val colors = SeerflixTokens.colors
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text, color = colors.textPrimary, fontSize = 15.sp, modifier = Modifier.widthIn(max = 480.dp))
        Spacer(Modifier.height(12.dp))
        ActionButton(S.iptvTryAgain, primary = true, onClick = onRetry)
    }
}

/** Takes focus once if this item opened the player (see [LocalFocusRestore]). */
@Composable
internal fun Modifier.restoreFocus(key: String?): Modifier {
    if (key == null) return this
    val restore = LocalFocusRestore.current
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (restore.value == key) {
            delay(FOCUS_SETTLE_MS)
            runCatching { requester.requestFocus() }
            restore.value = null
        }
    }
    return this.focusRequester(requester)
}

internal fun timeRange(p: IptvProgramme): String {
    val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
    return "${fmt.format(Date(p.startEpochSec * MS_PER_SECOND))} – ${fmt.format(Date(p.endEpochSec * MS_PER_SECOND))}"
}

internal fun formatDuration(ms: Long): String = formatPlaybackTime(ms, padMinutes = false)
