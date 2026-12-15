package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.model.UnifiedMediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class HomeCollectionCoordinator(
    private val scope: CoroutineScope,
    private val stateFlow: MutableStateFlow<HomeUiState>,
    private val catalogRepository: UnifiedCatalogRepository,
    private val currentStrings: () -> UiStrings,
    private val showActionFeedback: (String) -> Unit
) {
    private val strings get() = currentStrings()
    private var collectionJob: Job? = null

    fun openCollection(boxSetId: String, title: String, tmdbCollectionId: Int? = null) {
        val profile = stateFlow.value.profile ?: return
        stateFlow.update {
            it.copy(
                activeCollectionDetails = CollectionSummary(
                    id = boxSetId,
                    tmdbCollectionId = tmdbCollectionId,
                    name = title
                ),
                collectionDetailsLoading = true
            )
        }
        collectionJob?.cancel()
        collectionJob = scope.launch(Dispatchers.IO) {
            val details = try {
                catalogRepository.loadBoxSetDetails(
                    userId = profile.jellyfinUserId,
                    boxSetId = boxSetId,
                    fallbackTitle = title,
                    tmdbCollectionIdHint = tmdbCollectionId
                )?.let { col ->
                    // Same parental filter as every row: a collection can mix ratings.
                    val allowed = ContentRatingHelper.filterForProfile(col.items, profile)
                    col.copy(items = allowed, ownedCount = allowed.count {
                        it.isPlayable
                    }, totalCount = col.totalCount?.let { allowed.size })
                }
            } catch (e: CancellationException) {
                ensureActive() // rethrow if the dialog was dismissed / superseded
                null
            } catch (e: Exception) {
                // Never leave the dialog spinning forever (or crash the app) on a network error.
                null
            }
            ensureActive()
            stateFlow.update { state ->
                if (state.activeCollectionDetails?.id != boxSetId || state.profile?.id != profile.id) {
                    state
                } else {
                    state.copy(
                        activeCollectionDetails = details ?: state.activeCollectionDetails,
                        collectionDetailsLoading = false
                    )
                }
            }
        }
    }

    fun dismissCollectionDetails() {
        collectionJob?.cancel()
        stateFlow.update { it.copy(activeCollectionDetails = null, collectionDetailsLoading = false) }
    }

    fun requestCollectionItem(item: UnifiedMediaItem, is4k: Boolean = false) {
        val tmdbId = item.tmdbId ?: return
        val profile = stateFlow.value.profile
        if (!stateFlow.value.isSeerrConfigured) {
            showActionFeedback(strings.requestNeedsSeerr)
            return
        }
        if (profile != null && !profile.canSubmitRequests) {
            showActionFeedback(strings.requestsLockedKids)
            return
        }
        scope.launch(Dispatchers.IO) {
            catalogRepository.submitRequest(tmdbId = tmdbId, mediaType = item.mediaType, is4k = is4k)
                .onSuccess {
                    stateFlow.update { state ->
                        val updatedCol = state.activeCollectionDetails?.let { col ->
                            col.copy(
                                items = col.items.map { part ->
                                    if (part.tmdbId == tmdbId) {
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
                        }
                        state.copy(
                            activeCollectionDetails = updatedCol,
                            activeDownloadCount = state.activeDownloadCount + 1
                        )
                    }
                    showActionFeedback(strings.requestedTitleFeedback.format(item.title))
                }
                .onFailure { err ->
                    val s = strings
                    showActionFeedback(s.requestFailed.format(err.message ?: s.commonUnknownError))
                }
        }
    }

    private var requestAllJob: Job? = null

    fun requestAllMissingInCollection(is4k: Boolean = false) {
        val profile = stateFlow.value.profile
        if (!stateFlow.value.isSeerrConfigured) {
            showActionFeedback(strings.requestNeedsSeerr)
            return
        }
        if (profile != null && !profile.canSubmitRequests) {
            showActionFeedback(strings.requestsLockedKids)
            return
        }
        val col = stateFlow.value.activeCollectionDetails ?: return
        val missing = col.items.filter { !it.isPlayable && it.canRequestHd && it.tmdbId != null }
        if (missing.isEmpty()) return
        // A second OK while the batch runs would request every title again.
        if (requestAllJob?.isActive == true) return
        requestAllJob = scope.launch(Dispatchers.IO) {
            var count = 0
            val requestedTmdbIds = mutableSetOf<Int>()
            missing.forEach { part ->
                val tmdb = part.tmdbId ?: return@forEach
                catalogRepository.submitRequest(tmdbId = tmdb, mediaType = part.mediaType, is4k = is4k)
                    .onSuccess {
                        count++
                        requestedTmdbIds += tmdb
                    }
            }
            if (requestedTmdbIds.isNotEmpty()) {
                stateFlow.update { state ->
                    val updatedCol = state.activeCollectionDetails?.let { cur ->
                        cur.copy(
                            items = cur.items.map { part ->
                                if (part.tmdbId in requestedTmdbIds) {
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
                    }
                    state.copy(
                        activeCollectionDetails = updatedCol,
                        activeDownloadCount = state.activeDownloadCount + count
                    )
                }
            }
            val s = strings
            showActionFeedback(
                when {
                    count == 1 -> s.requestedMissingInOne.format(col.name)
                    count > 1 -> s.requestedMissingInMany.format(count, col.name)
                    else -> s.requestsSubmitFailed
                }
            )
        }
    }
}
