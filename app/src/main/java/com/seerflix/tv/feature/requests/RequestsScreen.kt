package com.seerflix.tv.feature.requests

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.components.TvIconButton
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

private const val BANNER_BG_ALPHA = 0.14f
private const val BANNER_BORDER_ALPHA = 0.55f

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
        RequestsTopBar(
            isSeerrConfigured = state.isSeerrConfigured,
            onBack = onBack,
            onRefresh = onRefresh
        )

        val bannerMessage = state.actionMessage
            ?: state.issuesErrorMessage.takeIf { state.filter != RequestFilter.ISSUES || state.issues.isNotEmpty() }
        val bannerIsError = if (state.actionMessage != null) state.actionIsError else true
        bannerMessage?.let { msg ->
            Spacer(Modifier.height(12.dp))
            RequestsStatusBanner(message = msg, isError = bannerIsError)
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
                    RequestsNotConnectedState(modifier = Modifier.align(Alignment.Center))
                }
                state.isLoading -> {
                    CircularProgressIndicator(color = colors.accent, modifier = Modifier.align(Alignment.Center))
                }
                state.errorMessage != null -> {
                    RequestsErrorState(
                        message = state.errorMessage,
                        onRetry = onRefresh,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                state.filter == RequestFilter.ISSUES -> {
                    RequestsIssuesBody(
                        state = state,
                        onRefresh = onRefresh,
                        onResolveIssue = onResolveIssue,
                        onReopenIssue = onReopenIssue,
                        onOpenRequestDetails = onOpenRequestDetails
                    )
                }
                state.visibleRequests.isEmpty() -> {
                    RequestsEmptyState(
                        filter = state.filter,
                        hasAnyRequests = state.allRequests.isNotEmpty(),
                        onShowAll = { onSelectFilter(RequestFilter.ALL) },
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    RequestsListBody(
                        state = state,
                        callbacks = RequestsListCallbacks(
                            onApproveRequest = onApproveRequest,
                            onDeclineRequest = onDeclineRequest,
                            onCancelRequest = onCancelRequest,
                            onRemovedAfterAction = { focusRescueTick++ },
                            onOpenRequestDetails = onOpenRequestDetails,
                            onLoadMore = onLoadMore
                        )
                    )
                }
            }
        }
    }
}

private data class RequestsListCallbacks(
    val onApproveRequest: (Int) -> Unit,
    val onDeclineRequest: (Int) -> Unit,
    val onCancelRequest: (Int) -> Unit,
    val onRemovedAfterAction: () -> Unit,
    val onOpenRequestDetails: (tmdbId: Int, mediaType: MediaType) -> Unit,
    val onLoadMore: () -> Unit
)

@Composable
private fun RequestsTopBar(
    isSeerrConfigured: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvIconButton(Icons.AutoMirrored.Filled.ArrowBack, strings.commonBack, onBack)
            Column {
                Text(
                    text = strings.requestsTitle,
                    color = colors.white,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = if (isSeerrConfigured) strings.requestsSubtitle else strings.requestsSubtitleJellyfinOnly,
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            }
        }

        TvIconButton(Icons.Filled.Refresh, strings.commonRefresh, onRefresh)
    }
}

@Composable
private fun RequestsStatusBanner(message: String, isError: Boolean) {
    val colors = SeerflixTokens.colors
    val bannerColor = if (isError) colors.accent else colors.matchGreen
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .clip(shape)
            .background(bannerColor.copy(alpha = BANNER_BG_ALPHA))
            .border(1.dp, bannerColor.copy(alpha = BANNER_BORDER_ALPHA), shape)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = bannerColor,
            modifier = Modifier.size(16.dp)
        )
        Text(message, color = colors.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RequestsNotConnectedState(modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    Column(
        modifier = modifier,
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

@Composable
private fun RequestsErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { retryFocus.requestFocus() }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(message, color = colors.accent)
        HeroPillButton(
            text = strings.commonRetry,
            icon = Icons.Filled.Refresh,
            isPrimary = true,
            onClick = onRetry,
            modifier = Modifier.focusRequester(retryFocus)
        )
    }
}

@Composable
private fun RequestsIssuesBody(
    state: RequestsUiState,
    onRefresh: () -> Unit,
    onResolveIssue: (Int) -> Unit,
    onReopenIssue: (Int) -> Unit,
    onOpenRequestDetails: (tmdbId: Int, mediaType: MediaType) -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    when {
        state.issues.isEmpty() && state.issuesErrorMessage != null -> {
            Box(modifier = Modifier.fillMaxSize()) {
                RequestsErrorState(
                    message = state.issuesErrorMessage,
                    onRetry = onRefresh,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
        state.issues.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize()) {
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
                        text = strings.requestsNoIssues,
                        color = colors.textSecondary,
                        fontSize = 15.sp
                    )
                }
            }
        }
        else -> {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.issues, key = { "issue_${it.issueId}" }, contentType = { "issue" }) { issue ->
                    IssueItemCard(
                        issue = issue,
                        isAdmin = state.isAdmin,
                        isBusy = state.busyIssueId == issue.issueId,
                        callbacks = IssueCardCallbacks(
                            onResolve = { onResolveIssue(issue.issueId) },
                            onReopen = { onReopenIssue(issue.issueId) },
                            onClick = {
                                if (issue.tmdbId > 0) {
                                    onOpenRequestDetails(issue.tmdbId, issue.mediaType)
                                }
                            }
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun RequestsEmptyState(
    filter: RequestFilter,
    hasAnyRequests: Boolean,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val emptyText = when (filter) {
        RequestFilter.ALL -> strings.requestsEmpty
        RequestFilter.DOWNLOADING -> strings.requestsEmptyDownloading
        RequestFilter.PENDING -> strings.requestsEmptyPending
        RequestFilter.AVAILABLE -> strings.requestsEmptyAvailable
        RequestFilter.ISSUES -> strings.requestsEmpty
    }
    Column(
        modifier = modifier,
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
        if (filter != RequestFilter.ALL && hasAnyRequests) {
            HeroPillButton(
                text = strings.requestsShowAll,
                icon = Icons.Filled.Refresh,
                isPrimary = false,
                onClick = onShowAll
            )
        }
    }
}

@Composable
private fun RequestsListBody(
    state: RequestsUiState,
    callbacks: RequestsListCallbacks
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.visibleRequests, key = { it.requestId }, contentType = { "request" }) { req ->
            RequestItemCard(
                req = req,
                access = RequestCardAccess(
                    isAdmin = state.isAdmin,
                    canCancel = canCancelRequest(state, req),
                    isBusy = state.busyRequestId == req.requestId
                ),
                callbacks = RequestCardCallbacks(
                    onApprove = { callbacks.onApproveRequest(req.requestId) },
                    onDecline = { callbacks.onDeclineRequest(req.requestId) },
                    onCancel = { callbacks.onCancelRequest(req.requestId) },
                    onRemovedAfterAction = callbacks.onRemovedAfterAction,
                    onClick = {
                        if (req.tmdbId > 0) {
                            callbacks.onOpenRequestDetails(req.tmdbId, req.mediaType)
                        }
                    }
                )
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
                        onClick = { if (!state.isLoadingMore) callbacks.onLoadMore() }
                    )
                }
            }
        }
    }
}

private fun canCancelRequest(
    state: RequestsUiState,
    req: com.seerflix.tv.core.model.MediaRequestSummary
): Boolean {
    if (req.mediaStatus.isInLibrary) return false
    val isOwnRequest = state.currentProfileName.isNotBlank() && (
        req.requestedByJellyfinUsername.equals(state.currentProfileName, ignoreCase = true) ||
            req.requestedBy.equals(state.currentProfileName, ignoreCase = true)
        )
    return (isOwnRequest && req.requestStatus in 1..2) || (state.isAdmin && req.requestStatus != 1)
}
