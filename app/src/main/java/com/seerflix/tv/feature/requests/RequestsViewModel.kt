package com.seerflix.tv.feature.requests

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaRequestSummary
import com.seerflix.tv.core.model.SeerrIssueSummary
import com.seerflix.tv.core.network.SessionPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

private const val AUTO_REFRESH_INTERVAL_MS = 15_000L
private const val SEERR_STATUS_APPROVED = 2
private const val SEERR_STATUS_DECLINED = 3

enum class RequestFilter(val label: String) {
    ALL("All"),
    DOWNLOADING("Downloading"),
    PENDING("Requested"),
    AVAILABLE("Available"),
    ISSUES("Issues")
}

@Immutable
data class RequestsUiState(
    val filter: RequestFilter = RequestFilter.ALL,
    val allRequests: List<MediaRequestSummary> = emptyList(),
    val issues: List<SeerrIssueSummary> = emptyList(),
    val isAdmin: Boolean = false,
    val currentProfileName: String = "",
    val isSeerrConfigured: Boolean = true,
    /** Kids profile that isn't allowed to request: hide the household's request list entirely. */
    val isKidsLocked: Boolean = false,
    val busyRequestId: Int? = null,
    val busyIssueId: Int? = null,
    val hasMoreRequests: Boolean = false,
    val isLoadingMore: Boolean = false,
    val actionMessage: String? = null,
    val actionIsError: Boolean = false,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val issuesErrorMessage: String? = null
) {
    // Memoized once per immutable state snapshot so Compose recompositions don't re-filter.
    private val downloadingRequests: List<MediaRequestSummary> =
        allRequests.filter { it.isActivelyDownloadingOrSearching }
    private val pendingRequests: List<MediaRequestSummary> = allRequests.filter {
        it.requestStatus == 1 || it.mediaStatus == AvailabilityTier.PENDING || it.isWaitingForRelease
    }
    private val availableRequests: List<MediaRequestSummary> =
        allRequests.filter { it.mediaStatus.isInLibrary }

    private val counts: Map<RequestFilter, Int> = mapOf(
        RequestFilter.ALL to allRequests.size,
        RequestFilter.DOWNLOADING to downloadingRequests.size,
        RequestFilter.PENDING to pendingRequests.size,
        RequestFilter.AVAILABLE to availableRequests.size,
        RequestFilter.ISSUES to issues.count { !it.isResolved }
    )

    val visibleRequests: List<MediaRequestSummary> = when (filter) {
        RequestFilter.ALL -> allRequests
        RequestFilter.DOWNLOADING -> downloadingRequests
        RequestFilter.PENDING -> pendingRequests
        RequestFilter.AVAILABLE -> availableRequests
        RequestFilter.ISSUES -> emptyList()
    }

    fun requestsFor(target: RequestFilter): List<MediaRequestSummary> = when (target) {
        RequestFilter.ALL -> allRequests
        RequestFilter.DOWNLOADING -> downloadingRequests
        RequestFilter.PENDING -> pendingRequests
        RequestFilter.AVAILABLE -> availableRequests
        RequestFilter.ISSUES -> emptyList()
    }

    fun countFor(target: RequestFilter): Int = counts[target] ?: 0
}

@HiltViewModel
class RequestsViewModel @Inject constructor(
    private val catalogRepository: UnifiedCatalogRepository,
    private val authRepository: AuthRepository,
    private val sessionPreferences: SessionPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(RequestsUiState())
    val uiState: StateFlow<RequestsUiState> = _uiState.asStateFlow()

    /** UI strings for the active profile's language, read when a message is produced. */
    private val strings: UiStrings
        get() = stringsForLanguage(sessionPreferences.cachedUiLanguage)

    private val jobLock = Any()
    private var refreshJob: Job? = null
    private var loadMoreJob: Job? = null

    @Volatile private var hasBeenVisible = false
    private val loadedRawCount = AtomicInteger(0)

    init {
        refresh()
    }

    /**
     * Polls every 15s for as long as the caller's coroutine is active. The screen runs this inside
     * repeatOnLifecycle(STARTED), so polling stops while Details/Player is on top of Requests (the
     * old init-loop kept hitting Seerr every 15s for as long as the entry sat in the back stack).
     */
    suspend fun autoRefreshWhileVisible() {
        if (hasBeenVisible) {
            // Coming back (e.g. after requesting from Details): refresh right away.
            refresh(silent = true)
        }
        hasBeenVisible = true
        while (true) {
            delay(AUTO_REFRESH_INTERVAL_MS)
            refresh(silent = true)
        }
    }

    fun selectFilter(filter: RequestFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    /**
     * @param force replace an in-flight refresh. Background polls never interrupt a running load
     * (cancelling a user-triggered load would otherwise leave the spinner up).
     */
    fun refresh(silent: Boolean = false, force: Boolean = !silent) {
        synchronized(jobLock) {
            if (!force && refreshJob?.isActive == true) return
            refreshJob?.cancel()
            loadMoreJob?.cancel()
            loadMoreJob = null
            refreshJob = viewModelScope.launch(Dispatchers.IO) {
                executeRefresh(silent)
            }
        }
    }

    private suspend fun executeRefresh(silent: Boolean) {
        val profile = authRepository.activeProfileFlow.first()
        val access = resolveRefreshAccess(profile, sessionPreferences.isSeerrConfigured)
        if (!access.seerrConfigured || access.kidsLocked) {
            loadedRawCount.set(0)
            _uiState.update { it.toDisabledRequestsState(access) }
            return
        }
        _uiState.update { it.toRefreshingRequestsState(silent, access) }
        val pageTake = loadedRawCount.get().coerceAtLeast(PAGE_SIZE)
        val (requestsResult, issuesResult) = coroutineScope {
            val reqDef = async { catalogRepository.loadRequestsHub(take = pageTake, skip = 0) }
            val issDef = async { catalogRepository.loadSeerrIssues(take = PAGE_SIZE, skip = 0) }
            reqDef.await() to issDef.await()
        }
        // loadRequestsHub() wraps everything (CancellationException included) in a Result, so
        // bail out here rather than writing a superseded or cancelled result into the state.
        currentCoroutineContext().ensureActive()
        requestsResult
            .onSuccess { list ->
                loadedRawCount.set(list.size)
                val batch = RequestsLoadBatch(list, issuesResult, pageTake, silent)
                _uiState.update { cur -> cur.applyLoadedRequests(batch, access, strings) }
            }
            .onFailure { err ->
                // Background polls stay quiet, unless they replaced a load that was showing the
                // spinner (otherwise it would spin forever).
                if (!silent || _uiState.value.isLoading) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = UnifiedCatalogRepository.formatHttpError(err, strings.requestsLoadFailed)
                        )
                    }
                }
            }
    }

    fun loadMoreRequests() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMoreRequests) return
        synchronized(jobLock) {
            if (loadMoreJob?.isActive == true || refreshJob?.isActive == true) return
            _uiState.update { it.copy(isLoadingMore = true) }
            loadMoreJob = viewModelScope.launch(Dispatchers.IO) {
                val profile = authRepository.activeProfileFlow.first()
                val skip = loadedRawCount.get()
                val result = catalogRepository.loadRequestsHub(take = PAGE_SIZE, skip = skip)
                ensureActive()
                result
                    .onSuccess { more ->
                        loadedRawCount.set(skip + more.size)
                        val visibleMore = if (profile?.isRestricted == true) {
                            more.filter { req ->
                                req.requestedByJellyfinUsername.equals(profile.name, ignoreCase = true)
                            }
                        } else {
                            more
                        }
                        _uiState.update { cur ->
                            cur.copy(
                                allRequests = (cur.allRequests + visibleMore).distinctBy { it.requestId },
                                hasMoreRequests = more.size >= PAGE_SIZE,
                                isLoadingMore = false
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isLoadingMore = false,
                                actionMessage = UnifiedCatalogRepository.formatHttpError(
                                    err,
                                    strings.requestsLoadFailed
                                ),
                                actionIsError = true
                            )
                        }
                    }
            }
        }
    }

    fun cancelRequest(requestId: Int) {
        if (_uiState.value.busyRequestId != null) return
        val title = _uiState.value.allRequests.firstOrNull { it.requestId == requestId }?.title ?: "#$requestId"
        _uiState.update { it.copy(busyRequestId = requestId, actionMessage = null, actionIsError = false) }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.cancelRequest(requestId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            busyRequestId = null,
                            actionMessage = "${strings.detailsCancelRequest}: $title",
                            actionIsError = false,
                            allRequests = it.allRequests.filterNot { r -> r.requestId == requestId }
                        )
                    }
                    refresh(silent = true, force = true)
                }
                .onFailure { err ->
                    val s = strings
                    val reason = UnifiedCatalogRepository.formatHttpError(err, s.commonUnknownError)
                    _uiState.update {
                        it.copy(
                            busyRequestId = null,
                            actionMessage = s.detailsCancelFailed.format(reason),
                            actionIsError = true
                        )
                    }
                }
        }
    }

    fun approveRequest(requestId: Int) {
        // Claim the busy slot synchronously: setting it inside the IO coroutine let a quick
        // double OK start two requests before either had marked itself busy.
        if (_uiState.value.busyRequestId != null) return
        val title = _uiState.value.allRequests.firstOrNull { it.requestId == requestId }?.title ?: "#$requestId"
        _uiState.update { it.copy(busyRequestId = requestId, actionMessage = null, actionIsError = false) }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.approveRequest(requestId)
                .onSuccess {
                    // Reflect the new status immediately (Seerr: 2 = approved) so the admin buttons
                    // go away together with the busy state, then reconcile with the server.
                    _uiState.update {
                        it.copy(
                            busyRequestId = null,
                            actionMessage = strings.requestsApproved.format(title),
                            actionIsError = false,
                            allRequests = it.allRequests.withRequestStatus(requestId, SEERR_STATUS_APPROVED)
                        )
                    }
                    refresh(silent = true, force = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            busyRequestId = null,
                            actionMessage = UnifiedCatalogRepository.formatHttpError(
                                err,
                                strings.requestsApproveFailed
                            ),
                            actionIsError = true
                        )
                    }
                }
        }
    }

    fun declineRequest(requestId: Int) {
        // Claim the busy slot synchronously: setting it inside the IO coroutine let a quick
        // double OK start two requests before either had marked itself busy.
        if (_uiState.value.busyRequestId != null) return
        val title = _uiState.value.allRequests.firstOrNull { it.requestId == requestId }?.title ?: "#$requestId"
        _uiState.update { it.copy(busyRequestId = requestId, actionMessage = null, actionIsError = false) }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.declineRequest(requestId)
                .onSuccess {
                    // Seerr: 3 = declined.
                    _uiState.update {
                        it.copy(
                            busyRequestId = null,
                            actionMessage = strings.requestsDeclined.format(title),
                            actionIsError = false,
                            allRequests = it.allRequests.withRequestStatus(requestId, SEERR_STATUS_DECLINED)
                        )
                    }
                    refresh(silent = true, force = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            busyRequestId = null,
                            actionMessage = UnifiedCatalogRepository.formatHttpError(
                                err,
                                strings.requestsDeclineFailed
                            ),
                            actionIsError = true
                        )
                    }
                }
        }
    }

    fun resolveIssue(issueId: Int) {
        if (_uiState.value.busyIssueId != null) return
        _uiState.update { it.copy(busyIssueId = issueId, actionMessage = null, actionIsError = false) }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.resolveSeerrIssue(issueId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            busyIssueId = null,
                            issues = it.issues.map { iss ->
                                if (iss.issueId == issueId) iss.copy(isResolved = true) else iss
                            },
                            actionMessage = "Issue #$issueId resolved",
                            actionIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            busyIssueId = null,
                            actionMessage = UnifiedCatalogRepository.formatHttpError(err, "Failed to resolve issue"),
                            actionIsError = true
                        )
                    }
                }
        }
    }

    fun reopenIssue(issueId: Int) {
        if (_uiState.value.busyIssueId != null) return
        _uiState.update { it.copy(busyIssueId = issueId, actionMessage = null, actionIsError = false) }
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepository.reopenSeerrIssue(issueId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            busyIssueId = null,
                            issues = it.issues.map { iss ->
                                if (iss.issueId == issueId) iss.copy(isResolved = false) else iss
                            },
                            actionMessage = "Issue #$issueId reopened",
                            actionIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            busyIssueId = null,
                            actionMessage = UnifiedCatalogRepository.formatHttpError(err, "Failed to reopen issue"),
                            actionIsError = true
                        )
                    }
                }
        }
    }

    companion object {
        const val PAGE_SIZE = 50
    }
}

private data class RequestsRefreshAccess(
    val isAdmin: Boolean,
    val kidsLocked: Boolean,
    val seerrConfigured: Boolean,
    val profileName: String,
    val isRestricted: Boolean
)

private fun resolveRefreshAccess(
    profile: com.seerflix.tv.core.model.UserProfile?,
    seerrConfigured: Boolean
): RequestsRefreshAccess {
    val kidsMode = profile?.kidsMode == true
    return RequestsRefreshAccess(
        isAdmin = profile?.isAdmin == true && !kidsMode,
        kidsLocked = profile != null && !profile.canSubmitRequests,
        seerrConfigured = seerrConfigured,
        profileName = profile?.name.orEmpty(),
        isRestricted = profile?.isRestricted == true
    )
}

private fun RequestsUiState.toDisabledRequestsState(access: RequestsRefreshAccess): RequestsUiState = copy(
    isAdmin = access.isAdmin,
    currentProfileName = access.profileName,
    isSeerrConfigured = access.seerrConfigured,
    isKidsLocked = access.kidsLocked,
    allRequests = emptyList(),
    issues = emptyList(),
    hasMoreRequests = false,
    isLoadingMore = false,
    isLoading = false,
    errorMessage = null,
    issuesErrorMessage = null
)

private fun RequestsUiState.toRefreshingRequestsState(
    silent: Boolean,
    access: RequestsRefreshAccess
): RequestsUiState = if (!silent) {
    copy(
        isLoading = true,
        isLoadingMore = false,
        errorMessage = null,
        issuesErrorMessage = null,
        isAdmin = access.isAdmin,
        currentProfileName = access.profileName,
        isSeerrConfigured = true,
        isKidsLocked = false
    )
} else {
    copy(isLoadingMore = false)
}

private data class RequestsLoadBatch(
    val list: List<MediaRequestSummary>,
    val issuesResult: Result<List<SeerrIssueSummary>>,
    val pageTake: Int,
    val silent: Boolean
)

private fun RequestsUiState.applyLoadedRequests(
    batch: RequestsLoadBatch,
    access: RequestsRefreshAccess,
    strings: UiStrings
): RequestsUiState {
    val visible = if (access.isRestricted) {
        batch.list.filter { req -> req.requestedByJellyfinUsername.equals(access.profileName, ignoreCase = true) }
    } else {
        batch.list
    }
    val issuesError = batch.issuesResult.exceptionOrNull()?.let { err ->
        val shouldSurface = !batch.silent || isLoading || filter == RequestFilter.ISSUES
        if (shouldSurface) {
            UnifiedCatalogRepository.formatHttpError(err, strings.requestsLoadFailed)
        } else {
            issuesErrorMessage
        }
    }
    val rawIssues = batch.issuesResult.getOrElse { issues }
    val visibleIssues = if (access.isRestricted) {
        rawIssues.filter { it.reportedByJellyfinUsername.equals(access.profileName, ignoreCase = true) }
    } else {
        rawIssues
    }
    return copy(
        allRequests = visible.distinctBy { req -> req.requestId },
        issues = visibleIssues.distinctBy { iss -> iss.issueId },
        isAdmin = access.isAdmin,
        currentProfileName = access.profileName,
        isSeerrConfigured = true,
        isKidsLocked = false,
        hasMoreRequests = batch.list.size >= batch.pageTake,
        isLoadingMore = false,
        isLoading = false,
        errorMessage = null,
        issuesErrorMessage = issuesError
    )
}

private fun List<MediaRequestSummary>.withRequestStatus(requestId: Int, status: Int) =
    map { if (it.requestId == requestId) it.copy(requestStatus = status) else it }
