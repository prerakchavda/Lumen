package com.seerflix.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.LiveTvReminder
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

/**
 * Watches the active profile's Live TV reminders and, about a minute before one starts, shows a
 * small card in the top corner (over any screen, the player included) with Watch / Dismiss.
 * Only while Lumen is open: Android TV has no notification shade to post to.
 *
 * [playingItemId]: what the player is showing now; a reminder for that channel is just cleared.
 * [onRemove]: takes a reminder off the profile (answered, expired, or already being watched).
 */
@Composable
fun LiveTvReminderHost(
    reminders: List<LiveTvReminder>,
    enabled: Boolean,
    playingItemId: String?,
    onWatch: (LiveTvReminder) -> Unit,
    onRemove: (List<String>) -> Unit
) {
    val nowMs by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(REMINDER_TICK_MS - System.currentTimeMillis() % REMINDER_TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    val currentOnRemove by rememberUpdatedState(onRemove)
    // Reminders whose programme is over (the TV was off, or Lumen closed) are dropped.
    LaunchedEffect(reminders, nowMs) {
        val expired = reminders.filterNot { UserProfile.reminderStillUseful(it, nowMs) }.map { it.programId }
        if (expired.isNotEmpty()) currentOnRemove(expired)
    }
    if (!enabled) return
    val due = remember(reminders, nowMs) { LiveTvEpgHelper.dueReminders(reminders, nowMs) }
    // Already watching that channel: nothing to remind.
    LaunchedEffect(due, playingItemId) {
        val watching = due.filter { it.channelId == playingItemId }.map { it.programId }
        if (watching.isNotEmpty()) currentOnRemove(watching)
    }
    val reminder = due.firstOrNull { it.channelId != playingItemId } ?: return
    LiveTvReminderCard(
        reminder = reminder,
        nowMs = nowMs,
        onWatch = {
            currentOnRemove(listOf(reminder.programId))
            onWatch(reminder)
        },
        onDismiss = { currentOnRemove(listOf(reminder.programId)) }
    )
}

@Composable
internal fun LiveTvReminderCard(
    reminder: LiveTvReminder,
    nowMs: Long,
    onWatch: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val watchFocus = remember { FocusRequester() }
    // Left alone (nobody at the TV), it goes away instead of covering the screen for the whole show.
    LaunchedEffect(reminder.programId) {
        delay(AUTO_DISMISS_MS)
        onDismiss()
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // A corner card, not a dimmed modal: whatever is playing stays fully visible.
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        LaunchedEffect(reminder.programId) {
            repeat(5) {
                withFrameNanos { }
                if (runCatching { watchFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
        Box(modifier = Modifier.fillMaxSize().padding(top = 32.dp, end = 40.dp), contentAlignment = Alignment.TopEnd) {
            val shape = RoundedCornerShape(SeerflixTokens.spec.dialogCornerRadiusDp.dp)
            Column(
                modifier = Modifier
                    .width(440.dp)
                    .background(colors.dialogSurface, shape)
                    .border(1.dp, colors.badgeBorder, shape)
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    val minutes = ((reminder.startMs - nowMs) / MS_PER_MINUTE).toInt()
                    Text(
                        text = if (minutes >= 1) {
                            strings.liveStartsIn.format(
                                minutes
                            )
                        } else {
                            strings.liveReminderStartingNow
                        },
                        color = colors.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    reminder.title,
                    color = colors.textPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val channelLabel = listOfNotNull(
                    reminder.channelNumber?.takeIf { it.isNotBlank() },
                    reminder.channelName.takeIf { it.isNotBlank() }
                )
                    .joinToString("  ")
                if (channelLabel.isNotBlank()) {
                    Text(
                        channelLabel,
                        color = colors.textSecondary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ReminderButton(
                        strings.dvrWatchLive,
                        primary = true,
                        onClick = onWatch,
                        modifier = Modifier.focusRequester(watchFocus)
                    )
                    ReminderButton(strings.liveReminderDismiss, primary = false, onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ReminderButton(label: String, primary: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .background(
                when {
                    focused -> colors.white
                    primary -> colors.primaryButtonBg
                    else -> colors.secondaryButtonBg
                },
                shape
            )
            .border(2.dp, if (focused) colors.primaryButtonFocusBorder else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            color = if (focused) colors.deepBlack else if (primary) colors.primaryButtonFg else colors.white,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private const val REMINDER_TICK_MS = 15_000L
private const val AUTO_DISMISS_MS = MS_PER_MINUTE
