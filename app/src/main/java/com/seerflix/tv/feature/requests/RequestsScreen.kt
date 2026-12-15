package com.seerflix.tv.feature.requests

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaRequestSummary
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.SeerrIssueSummary
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing

@Composable
fun RequestsScreen(
    onBack: () -> Unit,
    onOpenRequestDetails: (tmdbId: Int, mediaType: MediaType) -> Unit,
    viewModel: RequestsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        // 15s live polling only while this destination is actually on screen.
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.autoRefreshWhileVisible()
        }
    }
    RequestsContent(
        state = state,
        onBack = onBack,
        onRefresh = { viewModel.refresh() },
        onSelectFilter = viewModel::selectFilter,
        onOpenRequestDetails = onOpenRequestDetails,
        onApproveRequest = viewModel::approveRequest,
        onDeclineRequest = viewModel::declineRequest,
        onCancelRequest = viewModel::cancelRequest,
        onLoadMore = viewModel::loadMoreRequests,
        onResolveIssue = viewModel::resolveIssue,
        onReopenIssue = viewModel::reopenIssue
    )
}

@Composable
fun RequestsContent(
    state: RequestsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectFilter: (RequestFilter) -> Unit,
    onOpenRequestDetails: (tmdbId: Int, mediaType: MediaType) -> Unit,
    onApproveRequest: (Int) -> Unit = {},
    onDeclineRequest: (Int) -> Unit = {},
    onCancelRequest: (Int) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onResolveIssue: (Int) -> Unit = {},
    onReopenIssue: (Int) -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    // Initial D-pad focus (nothing was focused on entry, so the first remote press did nothing),
    // and the fallback target when the focused request card disappears after Approve/Decline.
    val filterFocusRequester = remember { FocusRequester() }
    var focusRescueTick by remember { mutableStateOf(0) }
    LaunchedEffect(focusRescueTick) {
        runCatching { filterFocusRequester.requestFocus() }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 48.dp, vertical = 28.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FocusIconButton(Icons.AutoMirrored.Filled.ArrowBack, strings.commonBack, onBack)
                Column {
                    Text(
                        text = strings.requestsTitle,
                        color = colors.white,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = if (state.isSeerrConfigured) {
                            strings.requestsSubtitle
                        } else {
                            strings.requestsSubtitleJellyfinOnly
                        },
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }

            FocusIconButton(Icons.Filled.Refresh, strings.commonRefresh, onRefresh)
        }

        state.actionMessage?.let { msg ->
            Spacer(Modifier.height(12.dp))
            val bannerColor = if (state.actionIsError) colors.accent else colors.matchGreen
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(bannerColor.copy(alpha = 0.14f))
                    .border(1.dp, bannerColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = if (state.actionIsError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = bannerColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(msg, color = colors.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(18.dp))

        // Plain Row (only 5 chips): every chip stays composed, so the focus requester is always attached.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RequestFilter.entries.forEach { filter ->
                val count = if (state.isLoading) 0 else state.countFor(filter)
                val chipLabel = if (count > 0) "${filter.localized(strings)} · $count" else filter.localized(strings)
                FilterChip(
                    label = chipLabel,
                    selected = state.filter == filter,
                    onClick = { onSelectFilter(filter) },
                    modifier = if (state.filter == filter) Modifier.focusRequester(filterFocusRequester) else Modifier
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.isKidsLocked -> {
                    Text(
                        text = strings.labelKidsLocked,
                        color = colors.textSecondary,
                        fontSize = 16.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                !state.isSeerrConfigured -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.requestsSeerrNotConnected,
                            color = colors.white,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.requestsSeerrNotConnectedHint,
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
                state.isLoading -> {
                    CircularProgressIndicator(color = colors.accent, modifier = Modifier.align(Alignment.Center))
                }
                state.errorMessage != null -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(state.errorMessage.orEmpty(), color = colors.accent)
                        HeroPillButton(
                            text = strings.commonRetry,
                            icon = Icons.Filled.Refresh,
                            isPrimary = true,
                            onClick = onRefresh
                        )
                    }
                }
                state.filter == RequestFilter.ISSUES -> {
                    if (state.issues.isEmpty()) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Flag,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No reported issues.",
                                color = colors.textSecondary,
                                fontSize = 15.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(state.issues, key = { "issue_${it.issueId}" }, contentType = { "issue" }) { issue ->
                                IssueItemCard(
                                    issue = issue,
                                    isAdmin = state.isAdmin,
                                    isBusy = state.busyIssueId == issue.issueId,
                                    onResolve = { onResolveIssue(issue.issueId) },
                                    onReopen = { onReopenIssue(issue.issueId) },
                                    onClick = {
                                        if (issue.tmdbId > 0) {
                                            onOpenRequestDetails(issue.tmdbId, issue.mediaType)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                state.visibleRequests.isEmpty() -> {
                    val emptyText = when (state.filter) {
                        RequestFilter.ALL -> strings.requestsEmpty
                        RequestFilter.DOWNLOADING -> strings.requestsEmptyDownloading
                        RequestFilter.PENDING -> strings.requestsEmptyPending
                        RequestFilter.AVAILABLE -> strings.requestsEmptyAvailable
                        RequestFilter.ISSUES -> strings.requestsEmpty
                    }
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudDownload,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = emptyText,
                            color = colors.textSecondary,
                            fontSize = 15.sp
                        )
                        if (state.filter != RequestFilter.ALL && state.allRequests.isNotEmpty()) {
                            HeroPillButton(
                                text = strings.requestsShowAll,
                                icon = Icons.Filled.Refresh,
                                isPrimary = false,
                                onClick = { onSelectFilter(RequestFilter.ALL) }
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.visibleRequests, key = { it.requestId }, contentType = { "request" }) { req ->
                            val isOwnRequest = state.currentProfileName.isNotBlank() && (
                                req.requestedByJellyfinUsername.equals(state.currentProfileName, ignoreCase = true) ||
                                    req.requestedBy.equals(state.currentProfileName, ignoreCase = true)
                                )
                            val canCancel = !req.mediaStatus.isInLibrary && (
                                (isOwnRequest && req.requestStatus in 1..2) ||
                                    (state.isAdmin && req.requestStatus != 1)
                                )
                            RequestItemCard(
                                req = req,
                                isAdmin = state.isAdmin,
                                canCancel = canCancel,
                                isBusy = state.busyRequestId == req.requestId,
                                onApprove = { onApproveRequest(req.requestId) },
                                onDecline = { onDeclineRequest(req.requestId) },
                                onCancel = { onCancelRequest(req.requestId) },
                                onRemovedAfterAction = { focusRescueTick++ },
                                onClick = {
                                    if (req.tmdbId > 0) {
                                        onOpenRequestDetails(req.tmdbId, req.mediaType)
                                    }
                                }
                            )
                        }
                        if (state.hasMoreRequests) {
                            item(key = "load_more_requests", contentType = { "load_more" }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    HeroPillButton(
                                        text = if (state.isLoadingMore) "…" else "Load More",
                                        icon = Icons.Filled.Refresh,
                                        isPrimary = false,
                                        onClick = { if (!state.isLoadingMore) onLoadMore() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestItemCard(
    req: MediaRequestSummary,
    isAdmin: Boolean,
    canCancel: Boolean,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onDecline: () -> Unit,
    onCancel: () -> Unit,
    onClick: () -> Unit,
    onRemovedAfterAction: () -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val corner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }

    // Approve/Decline make their own buttons disappear (status leaves "pending"), which would drop
    // D-pad focus into nowhere. Remember that the user acted here and hand focus back to the card,
    // or — if the card itself leaves the filtered list — to the screen's fallback target.
    val showAdminActions = isAdmin && req.requestStatus == 1
    val cardFocusRequester = remember { FocusRequester() }
    var actionClicked by remember { mutableStateOf(false) }
    LaunchedEffect(showAdminActions) {
        if (!showAdminActions && actionClicked) {
            actionClicked = false
            runCatching { cardFocusRequester.requestFocus() }
        }
    }
    LaunchedEffect(isBusy) {
        // Action failed: the buttons are still there and still focused, nothing to rescue.
        if (!isBusy && showAdminActions) actionClicked = false
    }
    val latestOnRemoved by rememberUpdatedState(onRemovedAfterAction)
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
                    Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.4f), corner)
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        val posterUrl = req.posterUrl ?: req.backdropUrl
        var posterFailed by remember(posterUrl) { mutableStateOf(posterUrl.isNullOrBlank()) }
        Box(
            modifier = Modifier
                .width(64.dp)
                .aspectRatio(2f / 3f)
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

        Spacer(Modifier.width(18.dp))

        Column(modifier = Modifier.weight(1f)) {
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
                        .background(if (req.is4k) colors.pendingAmber.copy(alpha = 0.22f) else colors.surfaceElevated)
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

            val (statusIcon, statusColor) = when {
                req.downloadProgress != null -> Icons.Filled.CloudDownload to colors.downloadingBlue
                req.mediaStatus.isInLibrary -> Icons.Filled.CheckCircle to colors.matchGreen
                req.requestStatus == 3 -> Icons.Filled.Block to colors.accent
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

            req.downloadProgress?.let { dl ->
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.white.copy(alpha = 0.27f))
                ) {
                    val frac = if (dl.sizeBytes > 0L) (dl.percentage / 100f).coerceIn(0.03f, 1f) else 0.3f
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(frac)
                            .fillMaxHeight()
                            .background(colors.progressFill)
                    )
                }
            }
        }

        if (showAdminActions) {
            Spacer(Modifier.width(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroPillButton(
                    text = if (isBusy) "..." else strings.actionApprove,
                    icon = Icons.Filled.Check,
                    isPrimary = true,
                    onClick = {
                        if (!isBusy) {
                            actionClicked = true
                            onApprove()
                        }
                    }
                )
                HeroPillButton(
                    text = strings.actionDecline,
                    icon = Icons.Filled.Close,
                    isPrimary = false,
                    onClick = {
                        if (!isBusy) {
                            actionClicked = true
                            onDecline()
                        }
                    }
                )
            }
        } else if (canCancel) {
            Spacer(Modifier.width(12.dp))
            HeroPillButton(
                text = if (isBusy) "..." else strings.detailsCancelRequest,
                icon = Icons.Filled.DeleteOutline,
                isPrimary = false,
                onClick = {
                    if (!isBusy) {
                        actionClicked = true
                        onCancel()
                    }
                }
            )
        } else if (focused && req.tmdbId > 0) {
            Spacer(Modifier.width(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (req.mediaStatus.isInLibrary) colors.matchGreen.copy(alpha = 0.2f) else colors.surface
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                if (req.mediaStatus.isInLibrary) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = colors.matchGreen,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = if (req.mediaStatus.isInLibrary) {
                        strings.requestsOpenToWatch
                    } else {
                        strings.requestsViewDetails
                    },
                    color = if (req.mediaStatus.isInLibrary) colors.matchGreen else colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (req.mediaStatus.isInLibrary) colors.matchGreen else colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun IssueItemCard(
    issue: SeerrIssueSummary,
    isAdmin: Boolean,
    isBusy: Boolean,
    onResolve: () -> Unit,
    onReopen: () -> Unit,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(corner)
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(
                if (focused) {
                    Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                } else {
                    Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.4f), corner)
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        val posterUrl = issue.posterUrl ?: issue.backdropUrl
        Box(
            modifier = Modifier
                .width(56.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (posterUrl.isNullOrBlank()) {
                Icon(
                    imageVector = Icons.Filled.Flag,
                    contentDescription = issue.title,
                    tint = colors.textMuted,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                SizedAsyncImage(
                    url = posterUrl,
                    contentDescription = issue.title,
                    width = 56.dp,
                    height = 84.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = issue.title,
                    color = colors.white,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                val badgeColor = if (issue.isResolved) colors.matchGreen else colors.pendingAmber
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeColor.copy(alpha = 0.2f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (issue.isResolved) "Resolved" else issue.issueType.label,
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = issue.message,
                color = colors.textPrimary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = issue.reportedBy,
                color = colors.textSecondary,
                fontSize = 12.sp
            )
        }

        if (isAdmin) {
            Spacer(Modifier.width(12.dp))
            HeroPillButton(
                text = if (isBusy) "..." else if (issue.isResolved) "Reopen" else "Resolve",
                icon = if (issue.isResolved) Icons.Filled.Refresh else Icons.Filled.Check,
                isPrimary = !issue.isResolved,
                onClick = {
                    if (!isBusy) {
                        if (issue.isResolved) onReopen() else onResolve()
                    }
                }
            )
        }
    }
}

@Composable
private fun FilterChip(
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

@Composable
private fun FocusIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(
                if (focused) {
                    Modifier.border(
                        focusRing(2.dp),
                        colors.focusBorder,
                        RoundedCornerShape(22.dp)
                    )
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = colors.white)
    }
}

private fun RequestFilter.localized(s: UiStrings): String = when (this) {
    RequestFilter.ALL -> s.libraryFilterAll
    RequestFilter.DOWNLOADING -> s.commonDownloading
    RequestFilter.PENDING -> s.commonRequested
    RequestFilter.AVAILABLE -> s.requestsFilterAvailable
    RequestFilter.ISSUES -> s.actionReportIssue
}
