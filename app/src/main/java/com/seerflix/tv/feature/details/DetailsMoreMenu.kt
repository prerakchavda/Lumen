package com.seerflix.tv.feature.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.seerflix.tv.core.data.TasteRating
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import androidx.compose.material.icons.outlined.ThumbUp as OutlinedThumbUp

private const val MENU_FOCUS_DELAY_MS = 30L
private const val RATE_BORDER_ALPHA = 0.65f

internal class MoreAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** Netflix-style thumbs button: shows the current rating, opens the rating menu. */
@Composable
internal fun RateCircleButton(
    rating: TasteRating?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    var focused by remember { mutableStateOf(false) }
    val icon = when (rating) {
        TasteRating.LOVE -> Icons.Filled.Favorite
        TasteRating.DISLIKE -> Icons.Filled.ThumbDown
        TasteRating.LIKE -> Icons.Filled.ThumbUp
        null -> Icons.Outlined.OutlinedThumbUp
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (focused) colors.secondaryButtonFocusedBg else colors.secondaryButtonBg)
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) colors.focusBorder else colors.badgeBorder.copy(alpha = RATE_BORDER_ALPHA),
                CircleShape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(onClick = onClick)
    ) {
        Icon(icon, contentDescription = strings.rateTitle, tint = colors.white, modifier = Modifier.size(20.dp))
    }
}

/** The rating choices, in the same focus-trapped menu style as "More". */
@Composable
internal fun DetailsRateMenu(
    title: String,
    current: TasteRating?,
    onRate: (TasteRating?) -> Unit,
    onNotInterested: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.current
    fun iconFor(r: TasteRating, base: ImageVector) = if (current == r) Icons.Filled.Check else base
    DetailsMoreMenu(
        title = title,
        actions = buildList {
            add(
                MoreAction(iconFor(TasteRating.DISLIKE, Icons.Filled.ThumbDown), strings.rateNotForMe) {
                    onRate(TasteRating.DISLIKE)
                }
            )
            add(
                MoreAction(iconFor(TasteRating.LIKE, Icons.Filled.ThumbUp), strings.rateLike) {
                    onRate(TasteRating.LIKE)
                }
            )
            add(
                MoreAction(iconFor(TasteRating.LOVE, Icons.Filled.Favorite), strings.rateLove) {
                    onRate(TasteRating.LOVE)
                }
            )
            if (current != null) add(MoreAction(Icons.Filled.Close, strings.rateClear) { onRate(null) })
            add(MoreAction(Icons.Filled.Block, strings.actionNotInterested, onNotInterested))
        },
        onDismiss = onDismiss
    )
}

/** The Details "More" menu: every secondary action in one focus-trapped list. */
@Composable
internal fun DetailsMoreMenu(
    title: String,
    actions: List<MoreAction>,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val shape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            delay(MENU_FOCUS_DELAY_MS)
            runCatching { firstFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(400.dp)
                .heightIn(max = 520.dp)
                .clip(shape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, shape)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                title,
                color = colors.white,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            actions.forEachIndexed { index, action ->
                var focused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = (if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (focused) colors.white else colors.surface)
                        .onFocusChanged { focused = it.isFocused }
                        .clickable(onClick = action.onClick)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    val fg = if (focused) colors.deepBlack else colors.white
                    Icon(action.icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(action.label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

internal fun buildDetailsMoreActions(
    flags: DetailsHeaderActionFlags,
    callbacks: DetailsHeaderActionCallbacks,
    strings: UiStrings,
    wrapClose: (() -> Unit) -> () -> Unit
): List<MoreAction> = buildList {
    addPlaybackMoreActions(flags, callbacks, strings, wrapClose)
    addLibraryMoreActions(flags, callbacks, strings, wrapClose)
    addManagementMoreActions(flags, callbacks, strings, wrapClose)
}

private fun MutableList<MoreAction>.addPlaybackMoreActions(
    flags: DetailsHeaderActionFlags,
    callbacks: DetailsHeaderActionCallbacks,
    strings: UiStrings,
    wrapClose: (() -> Unit) -> () -> Unit
) {
    val item = flags.item
    if (flags.canPlay && item.resumePositionTicks > 0L) {
        add(MoreAction(Icons.Filled.Replay, strings.actionPlayFromBeginning, wrapClose(callbacks.onPlayFromBeginning)))
    }
    if (flags.showTrackPicker) {
        add(MoreAction(Icons.Filled.Subtitles, strings.actionTrackPicker, wrapClose(callbacks.onOpenTrackPicker)))
    }
    if (flags.canPlay && item.mediaType == MediaType.SERIES && item.jellyfinId != null) {
        add(MoreAction(Icons.Filled.Shuffle, strings.actionShuffleSeries, wrapClose(callbacks.onShuffleSeries)))
    }
    if (flags.showTrailer) {
        add(MoreAction(Icons.Filled.Theaters, strings.actionTrailer, wrapClose(callbacks.onWatchTrailer)))
    }
    if (flags.canPlay) {
        add(
            MoreAction(
                Icons.AutoMirrored.Filled.OpenInNew,
                strings.actionExternalPlayer,
                wrapClose(callbacks.onOpenExternalPlayer)
            )
        )
    }
    val iptvLink = flags.iptvLink
    if (flags.showIptvInMore && iptvLink != null) {
        val label = when {
            iptvLink.seriesId != null -> strings.detailsEpisodesOnIptv
            iptvLink.resumePositionMs > 0L -> strings.detailsResumeOnIptv
            else -> strings.detailsPlayOnIptv
        }
        add(MoreAction(Icons.Filled.LiveTv, label, wrapClose { callbacks.onPlayIptv(false) }))
    }
}

private fun MutableList<MoreAction>.addLibraryMoreActions(
    flags: DetailsHeaderActionFlags,
    callbacks: DetailsHeaderActionCallbacks,
    strings: UiStrings,
    wrapClose: (() -> Unit) -> () -> Unit
) {
    val item = flags.item
    if (item.jellyfinId != null) {
        add(
            MoreAction(
                Icons.AutoMirrored.Filled.PlaylistAdd,
                strings.actionAddToPlaylist,
                wrapClose(callbacks.onOpenPlaylistDialog)
            )
        )
    }
    if (flags.showWatched) {
        add(
            MoreAction(
                if (item.isWatched) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                if (item.isWatched) strings.actionMarkUnwatched else strings.actionMarkWatched,
                wrapClose(callbacks.onToggleWatched)
            )
        )
    }
    if (flags.showRemind) {
        add(
            MoreAction(
                if (item.isReminderSet) Icons.Filled.NotificationsActive else Icons.Filled.Notifications,
                if (item.isReminderSet) strings.detailsReminderSet else strings.detailsRemindMe,
                wrapClose(callbacks.onToggleReminder)
            )
        )
    }
    if (flags.showRmProgress) {
        add(
            MoreAction(
                Icons.Filled.DeleteOutline,
                strings.detailsRemoveProgress,
                wrapClose(callbacks.onRemoveFromContinueWatching)
            )
        )
    }
}

private fun MutableList<MoreAction>.addManagementMoreActions(
    flags: DetailsHeaderActionFlags,
    callbacks: DetailsHeaderActionCallbacks,
    strings: UiStrings,
    wrapClose: (() -> Unit) -> () -> Unit
) {
    val item = flags.item
    if (flags.showMediaInfo) {
        add(MoreAction(Icons.Filled.Info, strings.actionMediaInfo, wrapClose(callbacks.onOpenMediaInfo)))
    }
    if (flags.showIssue) {
        add(MoreAction(Icons.Filled.Flag, strings.actionReportIssue, wrapClose(callbacks.onOpenReportIssue)))
    }
    val pendingReqId = flags.pendingReqId
    if (flags.showCancelReq && pendingReqId != null) {
        add(
            MoreAction(
                Icons.Filled.Close,
                strings.detailsCancelRequest,
                wrapClose { callbacks.onCancelRequest(pendingReqId) }
            )
        )
    }
    if (flags.canDeleteItems && item.canDelete && item.jellyfinId != null) {
        add(MoreAction(Icons.Filled.DeleteOutline, strings.actionDeleteItem, wrapClose(callbacks.onOpenDeleteConfirm)))
    }
}
