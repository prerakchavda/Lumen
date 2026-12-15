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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.withFrameNanos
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
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.iptv.IPTV_CARD
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing

@Composable
internal fun PosterOptionsDialog(
    item: UnifiedMediaItem,
    has4kServer: Boolean,
    canSubmitRequests: Boolean,
    isKidsLocked: Boolean,
    onPlay: () -> Unit,
    onRequestHd: () -> Unit,
    onRequest4k: () -> Unit,
    onToggleMyList: () -> Unit,
    onToggleWatched: () -> Unit,
    onViewDetails: () -> Unit,
    onRate: (com.seerflix.tv.core.data.TasteRating?) -> Unit = {},
    onNotInterested: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val firstActionFocusRequester = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        // Must run inside the dialog's own composition: from the parent it fires before the
        // dialog window's content is attached and silently fails, leaving the dialog unfocused.
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { firstActionFocusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(400.dp)
                .heightIn(max = 560.dp)
                .clip(dialogShape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogShape)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = item.title,
                color = colors.white,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildList {
                item.releaseYear?.let(::add)
                add(if (item.mediaType == MediaType.MOVIE) strings.commonMovie else strings.commonTvSeries)
                when {
                    item.isPlayable -> add(strings.commonInLibrary)
                    item.activeDownload != null -> add(item.activeDownload!!.label)
                    item.isUnreleased() -> add(strings.statusNotReleasedYet)
                    item.isTheatricalOnly -> add(strings.statusInTheaters)
                    item.overallAvailability == AvailabilityTier.PROCESSING -> add(strings.statusSearchingForDownload)
                    item.overallAvailability == AvailabilityTier.PENDING -> add(strings.commonRequested)
                    item.canRequestHd -> add(strings.homeAvailableToRequest)
                }
            }.joinToString(" • ")
            Text(subtitle, color = colors.textSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            var assignedFirst = false
            fun firstModifier(): Modifier = if (!assignedFirst) {
                assignedFirst = true
                Modifier.focusRequester(firstActionFocusRequester)
            } else {
                Modifier
            }
            if (item.isPlayable && item.jellyfinId != null) {
                ContextActionRow(Icons.Filled.PlayArrow, strings.actionPlay, onPlay, modifier = firstModifier())
                ContextActionRow(
                    icon = if (item.isWatched) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    label = if (item.isWatched) strings.actionMarkUnwatched else strings.actionMarkWatched,
                    onClick = onToggleWatched
                )
            }
            if (item.canRequestHd && canSubmitRequests) {
                ContextActionRow(
                    Icons.Filled.CloudDownload,
                    strings.actionRequestHd,
                    onRequestHd,
                    modifier = firstModifier()
                )
            }
            if (item.canRequest4k && has4kServer && canSubmitRequests) {
                ContextActionRow(Icons.Filled.Hd, strings.actionRequest4k, onRequest4k, modifier = firstModifier())
            }
            if (isKidsLocked && (item.canRequestHd || item.canRequest4k)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(strings.labelKidsLocked, color = colors.textMuted, fontSize = 12.sp)
                }
            }
            ContextActionRow(
                icon = if (item.isInMyList) Icons.Filled.Check else Icons.Filled.Add,
                label = if (item.isInMyList) strings.homeRemoveFromMyList else strings.homeAddToMyList,
                onClick = onToggleMyList,
                modifier = firstModifier()
            )
            ContextActionRow(Icons.Filled.Info, strings.homeDetailsCastTrailers, onViewDetails)
            // Netflix-style ratings: they steer Top Picks and "Because you watched".
            ContextActionRow(
                Icons.Filled.ThumbUp,
                strings.rateLike,
                { onRate(com.seerflix.tv.core.data.TasteRating.LIKE) }
            )
            ContextActionRow(
                Icons.Filled.Favorite,
                strings.rateLove,
                { onRate(com.seerflix.tv.core.data.TasteRating.LOVE) }
            )
            ContextActionRow(
                Icons.Filled.ThumbDown,
                strings.rateNotForMe,
                { onRate(com.seerflix.tv.core.data.TasteRating.DISLIKE) }
            )
            ContextActionRow(Icons.Filled.Block, strings.actionNotInterested, onNotInterested)
        }
    }
}

@Composable
internal fun ContinueWatchingOptionsDialog(
    item: UnifiedMediaItem,
    onResume: () -> Unit,
    onViewDetails: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val strings = AppStrings.current
    val firstActionFocusRequester = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { firstActionFocusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(380.dp)
                .clip(dialogShape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogShape)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = item.title,
                color = colors.white,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            item.episodeLabel?.let {
                Text(it, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            // An unstarted Next Up episode has nothing to resume or remove (clearing a position
            // that is already 0 doesn't stick: Jellyfin lists it again on the next refresh).
            val isUnstartedNextUp = item.isNextUp && item.resumePositionTicks <= 0L
            ContextActionRow(
                icon = Icons.Filled.PlayArrow,
                label = if (isUnstartedNextUp) strings.actionPlay else strings.actionResume,
                onClick = onResume,
                modifier = Modifier.focusRequester(firstActionFocusRequester)
            )
            if (!item.id.startsWith(
                    IPTV_CARD
                )
            ) {
                ContextActionRow(Icons.Filled.Info, strings.actionMoreInfo, onViewDetails)
            }
            if (!isUnstartedNextUp || item.id.startsWith(IPTV_CARD)) {
                ContextActionRow(Icons.Filled.DeleteOutline, strings.homeRemoveFromContinue, onRemove)
            }
        }
    }
}

@Composable
internal fun ContextActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    focused -> colors.surfaceElevated
                    highlighted -> colors.accent.copy(alpha = 0.22f)
                    else -> colors.surface
                }
            )
            .then(
                if (focused) {
                    Modifier.border(
                        focusRing(2.dp),
                        colors.focusBorder,
                        RoundedCornerShape(6.dp)
                    )
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.white, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            color = colors.white,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
