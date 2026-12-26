package com.seerflix.tv.feature.details

import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.data.runCatchingCancellable
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

internal class DetailsCoordinatorHost(
    val scope: CoroutineScope,
    val uiState: MutableStateFlow<DetailsUiState>,
    val strings: () -> UiStrings,
    val activeProfile: () -> UserProfile?
) {
    val activeUserId: String
        get() = activeProfile()?.jellyfinUserId.orEmpty()
}

internal data class DetailsRequestSubmission(
    val requestHd: Boolean,
    val request4k: Boolean,
    val seasons: List<Int>?,
    val hdServerId: Int? = null,
    val hdProfileId: Int? = null,
    val hdRootFolder: String? = null,
    val uhdServerId: Int? = null,
    val uhdProfileId: Int? = null,
    val uhdRootFolder: String? = null
)

/** Owns Seerr requests, issue reporting, and collection batch requests for DetailsViewModel. */
internal class DetailsRequestCoordinator(
    private val host: DetailsCoordinatorHost,
    private val catalogRepository: UnifiedCatalogRepository,
    private val refreshStatusSilently: suspend () -> Unit,
    private val onAfterRequestCancelled: (UnifiedMediaItem?) -> Unit
) {
    private val inFlightCancels = ConcurrentHashMap.newKeySet<Int>()
    private val inFlightCollectionRequests = ConcurrentHashMap.newKeySet<Int>()
    private var requestAllJob: Job? = null
    private var arrServersJob: Job? = null

    fun openRequestModal() {
        val state = host.uiState.value
        val item = state.item
        val blockedMessage = when {
            state.isRefining || item == null -> null
            !state.isSeerrConfigured -> host.strings().requestNeedsSeerr
            !state.canSubmitRequests -> host.strings().requestsLockedKids
            else -> ""
        }
        if (blockedMessage == null) return
        if (blockedMessage.isNotEmpty()) {
            host.uiState.update { it.copy(feedbackBanner = blockedMessage, feedbackIsError = true) }
            return
        }
        host.uiState.update { it.copy(showRequestModal = true, feedbackBanner = null, feedbackIsError = false) }
        if (host.uiState.value.arrServers.isEmpty() && arrServersJob?.isActive != true) {
            arrServersJob = host.scope.launch(Dispatchers.IO) {
                host.uiState.update { it.copy(arrServersLoading = true) }
                val servers = runCatchingCancellable {
                    catalogRepository.loadArrServers(item!!.mediaType)
                }.getOrDefault(emptyList())
                host.uiState.update { it.copy(arrServers = servers, arrServersLoading = false) }
            }
        }
    }

    fun closeRequestModal() {
        host.uiState.update { it.copy(showRequestModal = false) }
    }

    fun submitRequest(submission: DetailsRequestSubmission) {
        val state = host.uiState.value
        val item = state.item
        val tmdbId = item?.tmdbId
        val hasTier = submission.requestHd || submission.request4k
        if (item == null || tmdbId == null) return
        if (!state.canSubmitRequests) {
            host.uiState.update {
                it.copy(
                    showRequestModal = false,
                    feedbackBanner = host.strings().requestsLockedKids,
                    feedbackIsError = true
                )
            }
        } else if (!state.isSubmittingRequest && hasTier) {
            // Double OK-press on "Send Request" must not fire duplicate requests (Seerr answers 409).
            launchSubmitRequest(item, tmdbId, submission)
        }
    }

    private fun launchSubmitRequest(
        item: UnifiedMediaItem,
        tmdbId: Int,
        submission: DetailsRequestSubmission
    ) {
        host.uiState.update {
            it.copy(isSubmittingRequest = true, feedbackBanner = null, feedbackIsError = false)
        }
        host.scope.launch {
            var anySuccess = false
            var lastError: String? = null
            if (submission.requestHd) {
                catalogRepository.submitRequest(
                    tmdbId = tmdbId,
                    mediaType = item.mediaType,
                    is4k = false,
                    seasons = submission.seasons,
                    serverId = submission.hdServerId,
                    profileId = submission.hdProfileId,
                    rootFolder = submission.hdRootFolder
                )
                    .onSuccess { anySuccess = true }
                    .onFailure { lastError = it.message }
            }
            if (submission.request4k) {
                catalogRepository.submitRequest(
                    tmdbId = tmdbId,
                    mediaType = item.mediaType,
                    is4k = true,
                    seasons = submission.seasons,
                    serverId = submission.uhdServerId,
                    profileId = submission.uhdProfileId,
                    rootFolder = submission.uhdRootFolder
                )
                    .onSuccess { anySuccess = true }
                    .onFailure { lastError = it.message }
            }

            val s = host.strings()
            val successMsg = if (item.isWaitingForRelease()) {
                s.detailsRequestSentUnreleased
            } else {
                s.detailsRequestSent
            }
            host.uiState.update {
                it.copy(
                    isSubmittingRequest = false,
                    showRequestModal = false,
                    feedbackBanner = if (anySuccess) {
                        successMsg
                    } else {
                        s.requestFailed.format(lastError ?: s.commonUnknownError)
                    },
                    feedbackIsError = !anySuccess
                )
            }
            if (anySuccess) {
                runCatchingCancellable { refreshStatusSilently() }
            }
        }
    }

    fun cancelRequest(requestId: Int) {
        if (!inFlightCancels.add(requestId)) return
        host.scope.launch {
            try {
                catalogRepository.cancelRequest(requestId)
                    .onSuccess {
                        // Reflect the cancellation locally instead of re-fetching: the repository's
                        // details cache isn't invalidated by cancelRequest(), so a refresh (or the live
                        // poll) would put the stale "Requested" item back for up to two minutes.
                        var updatedItem: UnifiedMediaItem? = null
                        host.uiState.update { state ->
                            val cur = state.item
                            val updated = when {
                                cur == null -> null
                                cur.uhdRequestId == requestId -> cur.copy(
                                    uhdRequestId = null,
                                    uhdStatus = AvailabilityTier.UNKNOWN,
                                    uhdDownload = null
                                )
                                cur.hdRequestId == requestId -> cur.copy(
                                    hdRequestId = null,
                                    hdStatus = if (cur.jellyfinId != null) cur.hdStatus else AvailabilityTier.UNKNOWN,
                                    hdDownload = null
                                )
                                else -> cur
                            }
                            updatedItem = updated
                            state.copy(
                                item = updated,
                                feedbackBanner = host.strings().detailsRequestCancelled,
                                feedbackIsError = false
                            )
                        }
                        onAfterRequestCancelled(updatedItem)
                    }
                    .onFailure { err ->
                        val s = host.strings()
                        host.uiState.update {
                            it.copy(
                                feedbackBanner = s.detailsCancelFailed.format(err.message ?: s.commonUnknownError),
                                feedbackIsError = true
                            )
                        }
                    }
            } finally {
                inFlightCancels.remove(requestId)
            }
        }
    }

    fun openReportIssueModal() {
        val state = host.uiState.value
        if (state.isRefining) return
        if (!state.isSeerrConfigured) {
            host.uiState.update {
                it.copy(feedbackBanner = host.strings().detailsIssueNeedsSeerr, feedbackIsError = true)
            }
            return
        }
        host.uiState.update {
            it.copy(showReportIssueModal = true, feedbackBanner = null, feedbackIsError = false)
        }
    }

    fun closeReportIssueModal() {
        host.uiState.update { it.copy(showReportIssueModal = false) }
    }

    fun submitIssue(issueType: SeerrIssueType, message: String) {
        val state = host.uiState.value
        val item = state.item
        val tmdbId = item?.tmdbId
        if (item == null || tmdbId == null || state.isReportingIssue) return
        host.uiState.update { it.copy(isReportingIssue = true) }
        host.scope.launch {
            catalogRepository.reportIssue(
                tmdbId = tmdbId,
                mediaType = item.mediaType,
                issueType = issueType,
                message = message
            )
                .onSuccess {
                    host.uiState.update {
                        it.copy(
                            isReportingIssue = false,
                            showReportIssueModal = false,
                            feedbackBanner = host.strings().detailsIssueReported,
                            feedbackIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    val s = host.strings()
                    host.uiState.update {
                        it.copy(
                            isReportingIssue = false,
                            showReportIssueModal = false,
                            feedbackBanner = s.detailsIssueFailed.format(err.message ?: s.commonUnknownError),
                            feedbackIsError = true
                        )
                    }
                }
        }
    }

    fun requestCollectionItem(part: UnifiedMediaItem, is4k: Boolean = false) {
        val tmdbId = part.tmdbId
        if (tmdbId == null || !host.uiState.value.canSubmitRequests) return
        if (!inFlightCollectionRequests.add(tmdbId)) return
        host.scope.launch {
            try {
                catalogRepository.submitRequest(tmdbId = tmdbId, mediaType = part.mediaType, is4k = is4k)
                    .onSuccess {
                        host.uiState.update { state ->
                            state.copy(
                                collectionSaga = markRequestedInSaga(state.collectionSaga, setOf(tmdbId), is4k),
                                feedbackBanner = host.strings().requestedTitleFeedback.format(part.title),
                                feedbackIsError = false
                            )
                        }
                    }
                    .onFailure { err ->
                        val s = host.strings()
                        host.uiState.update {
                            it.copy(
                                feedbackBanner = s.requestFailed.format(err.message ?: s.commonUnknownError),
                                feedbackIsError = true
                            )
                        }
                    }
            } finally {
                inFlightCollectionRequests.remove(tmdbId)
            }
        }
    }

    fun requestAllMissingInCollection(is4k: Boolean = false) {
        val state = host.uiState.value
        val saga = state.collectionSaga
        val missing = saga?.items.orEmpty().filter { part ->
            part.tmdbId != null && if (is4k) part.canRequest4k else !part.isPlayable && part.canRequestHd
        }
        // A second OK while the batch runs would request every title again.
        if (!state.canSubmitRequests || missing.isEmpty() || requestAllJob?.isActive == true) return
        requestAllJob = host.scope.launch {
            var count = 0
            val requestedIds = mutableSetOf<Int>()
            missing.forEach { part ->
                val tmdb = part.tmdbId ?: return@forEach
                catalogRepository.submitRequest(tmdbId = tmdb, mediaType = part.mediaType, is4k = is4k)
                    .onSuccess {
                        count++
                        requestedIds += tmdb
                    }
            }
            val s = host.strings()
            host.uiState.update { cur ->
                val updatedSaga = if (requestedIds.isNotEmpty()) {
                    markRequestedInSaga(cur.collectionSaga, requestedIds, is4k)
                } else {
                    cur.collectionSaga
                }
                cur.copy(
                    collectionSaga = updatedSaga,
                    feedbackBanner = when {
                        count == 1 -> s.requestedMissingOne
                        count > 1 -> s.requestedMissingMany.format(count)
                        else -> s.requestsSubmitFailed
                    },
                    feedbackIsError = count == 0
                )
            }
        }
    }
}

private fun markRequestedInSaga(
    saga: com.seerflix.tv.core.model.CollectionSummary?,
    requestedIds: Set<Int>,
    is4k: Boolean
): com.seerflix.tv.core.model.CollectionSummary? = saga?.copy(
    items = saga.items.map { part ->
        if (part.tmdbId in requestedIds) {
            if (is4k) {
                part.copy(uhdStatus = AvailabilityTier.PENDING)
            } else {
                part.copy(hdStatus = AvailabilityTier.PENDING)
            }
        } else {
            part
        }
    }
)
