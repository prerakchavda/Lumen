package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.TasteRating
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the poster and Continue Watching menus do to a title, applied in place to the rows on screen. */
internal class HomePosterActions(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<HomeUiState>,
    private val featuredStateFlow: MutableStateFlow<FeaturedHeroState>,
    private val catalogRepository: UnifiedCatalogRepository,
    private val strings: () -> UiStrings,
    private val showFeedback: (String) -> Unit
) {
    fun toggleFeaturedMyList() {
        val featured = featuredStateFlow.value.featuredItem ?: uiStateFlow.value.featuredItem ?: return
        toggleMyList(featured)
    }

    fun toggleMyList(target: UnifiedMediaItem) {
        val profile = uiStateFlow.value.profile ?: return
        scope.launch(Dispatchers.IO) {
            catalogRepository.toggleMyList(profile.jellyfinUserId, target)
                .onSuccess { inList ->
                    updateTitle(target.id, { it.copy(isInMyList = inList) }) { it.withMyListChange(target, inList) }
                    val message = if (inList) strings().homeAddedToMyList else strings().homeRemovedFromMyList
                    showFeedback(message.format(target.title))
                }
                .onFailure { err -> reportFailure(err, strings().myListUpdateFailed) }
        }
    }

    fun toggleWatched(item: UnifiedMediaItem) {
        val profile = uiStateFlow.value.profile ?: return
        val jfId = item.jellyfinId ?: return
        val nextWatched = !item.isWatched
        uiStateFlow.update { it.copy(posterMenuTarget = null) }
        scope.launch(Dispatchers.IO) {
            catalogRepository.markWatched(profile.jellyfinUserId, jfId, nextWatched)
                .onSuccess {
                    val mark: (UnifiedMediaItem) -> UnifiedMediaItem = { it.copy(isWatched = nextWatched) }
                    updateTitle(item.id, mark) { it.mapItem(item.id, mark) }
                    val message = if (nextWatched) strings().homeMarkedWatched else strings().homeMarkedUnwatched
                    showFeedback(message.format(item.title))
                }
                .onFailure { err ->
                    showFeedback(strings().watchedUpdateFailed.format(err.message ?: strings().commonError))
                }
        }
    }

    fun rate(item: UnifiedMediaItem, rating: TasteRating?) {
        val profile = uiStateFlow.value.profile ?: return
        uiStateFlow.update { it.copy(posterMenuTarget = null) }
        scope.launch(Dispatchers.IO) {
            catalogRepository.rateTitle(profile.jellyfinUserId, item, rating)
                .onSuccess {
                    if (rating == TasteRating.DISLIKE) removeFromDiscoveryRows(item)
                    val s = strings()
                    val title = item.seriesName ?: item.title
                    showFeedback(
                        when (rating) {
                            TasteRating.LIKE -> s.rateSavedLike.format(title)
                            TasteRating.LOVE -> s.rateSavedLove.format(title)
                            TasteRating.DISLIKE -> s.rateSavedDislike.format(title)
                            null -> s.rateCleared
                        }
                    )
                }
                .onFailure { err -> reportFailure(err, strings().rateFailed) }
        }
    }

    fun markNotInterested(item: UnifiedMediaItem) {
        val profile = uiStateFlow.value.profile ?: return
        uiStateFlow.update { it.copy(posterMenuTarget = null) }
        scope.launch(Dispatchers.IO) {
            catalogRepository.setNotInterested(profile.jellyfinUserId, item, true)
                .onSuccess {
                    removeFromDiscoveryRows(item)
                    showFeedback(strings().notInterestedFeedback.format(item.seriesName ?: item.title))
                }
                .onFailure { err -> reportFailure(err, strings().rateFailed) }
        }
    }

    fun quickRequest(item: UnifiedMediaItem, is4k: Boolean) {
        val tmdbId = item.tmdbId ?: return
        uiStateFlow.update { it.copy(posterMenuTarget = null) }
        val state = uiStateFlow.value
        val blocked = when {
            !state.isSeerrConfigured -> strings().requestNeedsSeerr
            state.profile?.canSubmitRequests == false -> strings().requestsLockedKids
            else -> null
        }
        if (blocked != null) {
            showFeedback(blocked)
            return
        }
        scope.launch(Dispatchers.IO) {
            val seasons = item.seasons.takeIf { item.mediaType == MediaType.SERIES }
                ?.map { it.seasonNumber }?.filter { it > 0 }?.ifEmpty { null }
            catalogRepository.submitRequest(tmdbId = tmdbId, mediaType = item.mediaType, is4k = is4k, seasons = seasons)
                .onSuccess {
                    val markPending = pendingRequestMarker(item, is4k)
                    featuredStateFlow.update { fs -> fs.copy(featuredItem = fs.featuredItem?.let(markPending)) }
                    uiStateFlow.update { s ->
                        s.copy(
                            featuredItem = s.featuredItem?.let(markPending),
                            rows = s.rows.map { row -> row.copy(items = row.items.map(markPending)) },
                            activeDownloadCount = s.activeDownloadCount + 1
                        )
                    }
                    val quality = if (is4k) "4K" else "HD"
                    showFeedback(strings().requestedTitleQualityFeedback.format(item.title, quality))
                }
                .onFailure { err ->
                    showFeedback(strings().requestFailed.format(err.message ?: strings().commonUnknownError))
                }
        }
    }

    fun removeFromContinueWatching(item: UnifiedMediaItem) {
        val profile = uiStateFlow.value.profile ?: return
        val jfId = item.jellyfinId ?: return
        uiStateFlow.update { it.copy(continueWatchingMenuTarget = null) }
        scope.launch(Dispatchers.IO) {
            catalogRepository.removeFromContinueWatching(profile.jellyfinUserId, jfId)
                .onSuccess { uiStateFlow.update { it.copy(rows = it.rows.withoutContinueWatching(item.id)) } }
                .onFailure { err -> reportFailure(err, strings().homeContinueRemoveFailed) }
        }
    }

    private fun removeFromDiscoveryRows(item: UnifiedMediaItem) {
        uiStateFlow.update { it.copy(rows = it.rows.withoutDiscoveryTitle(item)) }
    }

    /** Changes a title in the rows and in the hero, which keeps its own copy in both state flows. */
    private fun updateTitle(
        itemId: String,
        transform: (UnifiedMediaItem) -> UnifiedMediaItem,
        rows: (List<CatalogRow>) -> List<CatalogRow>
    ) {
        featuredStateFlow.update { it.copy(featuredItem = it.featuredItem.ifId(itemId, transform)) }
        uiStateFlow.update { it.copy(featuredItem = it.featuredItem.ifId(itemId, transform), rows = rows(it.rows)) }
    }

    private fun reportFailure(err: Throwable, template: String) {
        if (err is CancellationException) throw err
        showFeedback(template.format(err.message ?: strings().commonError))
    }
}
