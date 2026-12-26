package com.seerflix.tv.feature.requests

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaRequestSummary
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing

private const val POSTER_ASPECT_RATIO = 2f / 3f
private const val CARD_BORDER_ALPHA = 0.4f
private const val BADGE_UHD_ALPHA = 0.22f
private const val BADGE_ISSUE_ALPHA = 0.2f
private const val PROGRESS_BAR_WIDTH_FRACTION = 0.85f
private const val PROGRESS_TRACK_ALPHA = 0.27f
private const val PROGRESS_MIN_FRACTION = 0.03f
private const val PROGRESS_INDETERMINATE_FRACTION = 0.3f
private const val PERCENT_DIVISOR = 100f
private const val REQUEST_STATUS_DECLINED = 3

@Immutable
internal data class RequestCardCallbacks(
    val onApprove: () -> Unit,
    val onDecline: () -> Unit,
    val onCancel: () -> Unit,
    val onClick: () -> Unit,
    val onRemovedAfterAction: () -> Unit = {}
)

@Immutable
internal data class RequestCardAccess(
    val isAdmin: Boolean,
    val canCancel: Boolean,
    val isBusy: Boolean
)

@Immutable
internal data class IssueCardCallbacks(
    val onResolve: () -> Unit,
    val onReopen: () -> Unit,
    val onClick: () -> Unit
)

@Composable
internal fun RequestItemCard(
    req: MediaRequestSummary,
    access: RequestCardAccess,
    callbacks: RequestCardCallbacks
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }

    // Approve/Decline make their own buttons disappear (status leaves "pending"), which would drop
    // D-pad focus into nowhere. Remember that the user acted here and hand focus back to the card,
    // or — if the card itself leaves the filtered list — to the screen's fallback target.
    val showAdminActions = access.isAdmin && req.requestStatus == 1
    val cardFocusRequester = remember { FocusRequester() }
    var actionClicked by remember { mutableStateOf(false) }
    LaunchedEffect(showAdminActions) {
        if (!showAdminActions && actionClicked) {
            actionClicked = false
            runCatching { cardFocusRequester.requestFocus() }
        }
    }
    LaunchedEffect(access.isBusy) {
        // Action failed: the buttons are still there and still focused, nothing to rescue.
        if (!access.isBusy && showAdminActions) actionClicked = false
    }
    val latestOnRemoved by rememberUpdatedState(callbacks.onRemovedAfterAction)
    DisposableEffect(Unit) {
        onDispose { if (actionClicked) latestOnRemoved() }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(cardFocusRequester)
            .clip(corner)
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(
                if (focused) {
                    Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                } else {
                    Modifier.border(1.dp, colors.badgeBorder.copy(alpha = CARD_BORDER_ALPHA), corner)
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = callbacks.onClick)
            .padding(14.dp)
    ) {
        RequestCardPoster(req = req)
        Spacer(Modifier.width(18.dp))
        RequestCardMetadata(req = req, modifier = Modifier.weight(1f))
        RequestCardTrailingActions(
            req = req,
            actionState = RequestCardActionState(
                showAdminActions = showAdminActions,
                access = access,
                focused = focused,
                onActed = { actionClicked = true }
            ),
            callbacks = callbacks
        )
    }
}

private data class RequestCardActionState(
    val showAdminActions: Boolean,
    val access: RequestCardAccess,
    val focused: Boolean,
    val onActed: () -> Unit
)

@Composable
private fun RequestCardPoster(req: MediaRequestSummary) {
    val colors = SeerflixTokens.colors
    val posterUrl = req.posterUrl ?: req.backdropUrl
    var posterFailed by remember(posterUrl) { mutableStateOf(posterUrl.isNullOrBlank()) }
    Box(
        modifier = Modifier
            .width(64.dp)
            .aspectRatio(POSTER_ASPECT_RATIO)
            .clip(RoundedCornerShape(4.dp))
            .background(colors.surfaceElevated),
        contentAlignment = Alignment.Center
    ) {
        if (posterFailed) {
            Icon(
                imageVector = if (req.mediaType == MediaType.MOVIE) Icons.Filled.Movie else Icons.Filled.Tv,
                contentDescription = req.title,
                tint = colors.textMuted,
                modifier = Modifier.size(26.dp)
            )
        } else {
            SizedAsyncImage(
                url = posterUrl,
                contentDescription = req.title,
                width = 64.dp,
                height = 96.dp,
                modifier = Modifier.fillMaxSize(),
                onError = { posterFailed = true }
            )
        }
    }
}

@Composable
private fun RequestCardMetadata(
    req: MediaRequestSummary,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val badgeBg = if (req.is4k) {
        colors.pendingAmber.copy(alpha = BADGE_UHD_ALPHA)
    } else {
        colors.surfaceElevated
    }
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = req.title,
                color = colors.white,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // Without a weight a long title takes the whole row and squeezes the HD/4K badge out.
                modifier = Modifier.weight(1f, fill = false)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeBg)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (req.is4k) "4K" else "HD",
                    color = if (req.is4k) colors.pendingAmber else colors.white,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = strings.requestsRequestedBy.format(
                req.requestedBy,
                if (req.mediaType == MediaType.MOVIE) strings.commonMovie else strings.commonTvSeries
            ),
            color = colors.textSecondary,
            fontSize = 12.sp
        )

        Spacer(Modifier.height(8.dp))
        RequestCardStatusRow(req = req)

        req.downloadProgress?.let { dl ->
            Spacer(Modifier.height(6.dp))
            RequestCardProgressBar(sizeBytes = dl.sizeBytes, percentage = dl.percentage)
        }
    }
}

@Composable
private fun RequestCardStatusRow(req: MediaRequestSummary) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val (statusIcon, statusColor) = when {
        req.downloadProgress != null -> Icons.Filled.CloudDownload to colors.downloadingBlue
        req.mediaStatus.isInLibrary -> Icons.Filled.CheckCircle to colors.matchGreen
        req.requestStatus == REQUEST_STATUS_DECLINED -> Icons.Filled.Block to colors.accent
        req.isUnreleased -> Icons.Filled.Event to colors.pendingAmber
        req.isTheatricalOnly -> Icons.Filled.Theaters to colors.pendingAmber
        req.mediaStatus == AvailabilityTier.PROCESSING -> Icons.Filled.HourglassTop to colors.downloadingBlue
        else -> Icons.Filled.HourglassTop to colors.pendingAmber
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = statusIcon,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = req.localizedStatusText(strings),
            color = statusColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RequestCardProgressBar(sizeBytes: Long, percentage: Float) {
    val colors = SeerflixTokens.colors
    Box(
        modifier = Modifier
            .fillMaxWidth(PROGRESS_BAR_WIDTH_FRACTION)
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(colors.white.copy(alpha = PROGRESS_TRACK_ALPHA))
    ) {
        val frac = if (sizeBytes > 0L) {
            (percentage / PERCENT_DIVISOR).coerceIn(PROGRESS_MIN_FRACTION, 1f)
        } else {
            PROGRESS_INDETERMINATE_FRACTION
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(frac)
                .fillMaxHeight()
                .background(colors.progressFill)
        )
    }
}

@Composable
private fun RequestCardTrailingActions(
    req: MediaRequestSummary,
    actionState: RequestCardActionState,
    callbacks: RequestCardCallbacks
) {
    val strings = AppStrings.current
    val access = actionState.access
    if (actionState.showAdminActions) {
        Spacer(Modifier.width(12.dp))
        RequestAdminActionButtons(access = access, onActed = actionState.onActed, callbacks = callbacks)
    } else if (access.canCancel) {
        Spacer(Modifier.width(12.dp))
        HeroPillButton(
            text = if (access.isBusy) "..." else strings.detailsCancelRequest,
            icon = Icons.Filled.DeleteOutline,
            isPrimary = false,
            onClick = {
                if (!access.isBusy) {
                    actionState.onActed()
                    callbacks.onCancel()
                }
            }
        )
    } else if (actionState.focused && req.tmdbId > 0) {
        Spacer(Modifier.width(12.dp))
        RequestFocusedHintChip(inLibrary = req.mediaStatus.isInLibrary)
    }
}

@Composable
private fun RequestAdminActionButtons(
    access: RequestCardAccess,
    onActed: () -> Unit,
    callbacks: RequestCardCallbacks
) {
    val strings = AppStrings.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HeroPillButton(
            text = if (access.isBusy) "..." else strings.actionApprove,
            icon = Icons.Filled.Check,
            isPrimary = true,
            onClick = {
                if (!access.isBusy) {
                    onActed()
                    callbacks.onApprove()
                }
            }
        )
        HeroPillButton(
            text = strings.actionDecline,
            icon = Icons.Filled.Close,
            isPrimary = false,
            onClick = {
                if (!access.isBusy) {
                    onActed()
                    callbacks.onDecline()
                }
            }
        )
    }
}

@Composable
private fun RequestFocusedHintChip(inLibrary: Boolean) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (inLibrary) {
                    colors.matchGreen.copy(alpha = BADGE_ISSUE_ALPHA)
                } else {
                    colors.surface
                }
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (inLibrary) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = colors.matchGreen,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = if (inLibrary) strings.requestsOpenToWatch else strings.requestsViewDetails,
            color = if (inLibrary) colors.matchGreen else colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = if (inLibrary) colors.matchGreen else colors.textSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
internal fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .clip(RoundedCornerShape(20.dp))
            .background(
                when {
                    selected -> colors.white
                    focused -> colors.surfaceElevated
                    else -> colors.surface
                }
            )
            .then(if (focused) Modifier.border(2.dp, colors.accent, RoundedCornerShape(20.dp)) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (selected) colors.deepBlack else colors.white,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

internal fun RequestFilter.localized(s: UiStrings): String = when (this) {
    RequestFilter.ALL -> s.libraryFilterAll
    RequestFilter.DOWNLOADING -> s.commonDownloading
    RequestFilter.PENDING -> s.commonRequested
    RequestFilter.AVAILABLE -> s.requestsFilterAvailable
    RequestFilter.ISSUES -> s.actionReportIssue
}
