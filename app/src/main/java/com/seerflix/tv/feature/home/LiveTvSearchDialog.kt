package com.seerflix.tv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

/**
 * Searches the whole loaded guide (36 hours) for a show, film, team or channel. Picking something
 * on now tunes to it; picking a later programme opens its details (where a reminder can be set).
 */
@Composable
internal fun LiveTvSearchDialog(
    channels: List<LiveTvChannel>,
    nowMs: Long,
    timeFmt: java.time.format.DateTimeFormatter,
    dayFmt: java.time.format.DateTimeFormatter,
    reminderProgramIds: Set<String>,
    onPick: (LiveTvEpgHelper.GuideSearchHit) -> Unit,
    onDismiss: () -> Unit,
    initialQuery: String = ""
) {
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val fieldFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    // Typing on a remote is slow; search once the text settles rather than on every letter.
    var settledQuery by remember { mutableStateOf(initialQuery) }
    LaunchedEffect(query) {
        delay(250L)
        settledQuery = query
    }
    val hits = remember(channels, settledQuery, nowMs) {
        LiveTvEpgHelper.searchGuide(channels, settledQuery, nowMs)
    }
    val today = remember(
        nowMs
    ) { java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            repeat(5) {
                withFrameNanos { }
                if (runCatching { fieldFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
        Column(
            modifier = Modifier
                .width(760.dp)
                .clip(RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(spec.dialogCornerRadiusDp.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                placeholder = { Text(strings.liveSearchHint) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.textSecondary) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    settledQuery = query
                    keyboard?.hide()
                    focusManager.moveFocus(FocusDirection.Down)
                }),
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
            if (settledQuery.isNotBlank() && hits.isEmpty()) {
                Text(
                    text = strings.liveSearchNoResults.format(settledQuery.trim()),
                    color = colors.textSecondary,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
            if (hits.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(hits, key = { it.channel.id + "|" + (it.program?.id ?: "channel") }) { hit ->
                        val program = hit.program
                        val onNow = program != null && program.startMs <= nowMs
                        val whenLabel = when {
                            program == null -> strings.liveSearchChannel
                            onNow -> {
                                val left = (program.remainingMs(nowMs) / MS_PER_MINUTE).toInt()
                                if (program.endMs > 0L) {
                                    "${strings.liveBadgeLive}  ·  ${strings.liveMinutesLeft.format(left)}"
                                } else {
                                    strings.liveBadgeLive
                                }
                            }
                            else -> {
                                val start = java.time.Instant.ofEpochMilli(program.startMs)
                                val day = start.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                                val time = timeFmt.format(start)
                                strings.liveStartsAt.format(if (day == today) time else "${dayFmt.format(start)} $time")
                            }
                        }
                        SearchHitRow(
                            channel = hit.channel,
                            title = program?.title ?: hit.channel.name,
                            detail = listOfNotNull(
                                program?.let { it.episodeTitle ?: it.seasonEpisodeLabel },
                                whenLabel
                            ).joinToString("  ·  "),
                            live = onNow,
                            reminded = program?.id?.let { it in reminderProgramIds } == true,
                            onClick = { onPick(hit) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHitRow(
    channel: LiveTvChannel,
    title: String,
    detail: String,
    live: Boolean,
    reminded: Boolean,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) colors.deepBlack else colors.white
    val subFg = if (focused) colors.deepBlack.copy(alpha = 0.7f) else colors.textSecondary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.white else colors.secondaryButtonBg)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Box(modifier = Modifier.width(76.dp), contentAlignment = Alignment.Center) {
            if (channel.logoUrl != null) {
                SizedAsyncImage(
                    url = channel.logoUrl,
                    contentDescription = null,
                    width = 64.dp,
                    height = 36.dp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 64.dp, height = 36.dp)
                )
            } else {
                Icon(Icons.Filled.LiveTv, contentDescription = null, tint = subFg, modifier = Modifier.size(24.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (reminded) {
                    Icon(
                        Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = if (focused) colors.deepBlack else colors.accent,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    title,
                    color = fg,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = detail,
                color = if (live && !focused) LiveRed else subFg,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = listOfNotNull(channel.number?.takeIf { it.isNotBlank() }, channel.name).joinToString("  "),
            color = subFg,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(170.dp)
        )
    }
}
