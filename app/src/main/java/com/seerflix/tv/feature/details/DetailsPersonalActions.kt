package com.seerflix.tv.feature.details

import com.seerflix.tv.core.data.PlaylistServerMismatchException
import com.seerflix.tv.core.data.TasteRating
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.data.runCatchingCancellable
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Owns watched state, My List, taste ratings, reminders, playlists, and delete actions for DetailsViewModel. */
internal class DetailsPersonalActions(
    private val host: DetailsCoordinatorHost,
    private val catalogRepository: UnifiedCatalogRepository,
    private val refreshStatusSilently: suspend () -> Unit
) {
    private var watchedJob: Job? = null
    private var myListJob: Job? = null
    private var reminderJob: Job? = null
    private var continueWatchingJob: Job? = null
    private var deleteJob: Job? = null
    private var seasonWatchedJob: Job? = null
    private val inFlightEpisodeWatches = ConcurrentHashMap.newKeySet<String>()

    fun toggleWatched() {
        val state = host.uiState.value
        val item = state.item
        val jfId = item?.jellyfinId
        val userId = host.activeUserId
        val canToggle = !state.isRefining && item != null && jfId != null
        if (!canToggle || userId.isBlank() || watchedJob?.isActive == true) return
        val nextWatched = !item!!.isWatched
        watchedJob = host.scope.launch {
            catalogRepository.markWatched(userId, jfId!!, nextWatched)
                .onSuccess {
                    val s = host.strings()
                    val banner = if (nextWatched) s.detailsMarkedWatched else s.detailsMarkedUnwatched
                    host.uiState.update { cur ->
                        val nextItem = cur.item?.copy(
                            isWatched = nextWatched,
                            resumePositionTicks = if (nextWatched) 0L else cur.item.resumePositionTicks
                        )
                        val nextEpisodes = if (item.mediaType == MediaType.SERIES) {
                            applyWatchedToEpisodes(cur.episodes, nextWatched) { it.isAvailableInJellyfin }
                        } else {
                            cur.episodes
                        }
                        cur.copy(
                            item = nextItem,
                            episodes = nextEpisodes,
                            feedbackBanner = banner,
                            feedbackIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    val s = host.strings()
                    host.uiState.update {
                        it.copy(
                            feedbackBanner = s.watchedUpdateFailed.format(err.message ?: s.commonUnknownError),
                            feedbackIsError = true
                        )
                    }
                }
        }
    }

    fun toggleMyList() {
        val state = host.uiState.value
        val item = state.item
        val userId = host.activeUserId
        val canToggle = !state.isRefining && item != null
        if (!canToggle || userId.isBlank() || myListJob?.isActive == true) return
        myListJob = host.scope.launch {
            catalogRepository.toggleMyList(userId, item!!)
                .onSuccess { inList ->
                    val s = host.strings()
                    host.uiState.update {
                        it.copy(
                            item = it.item?.copy(isInMyList = inList),
                            feedbackBanner = if (inList) s.detailsAddedToMyList else s.detailsRemovedFromMyList,
                            feedbackIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    val s = host.strings()
                    host.uiState.update {
                        it.copy(
                            feedbackBanner = s.myListUpdateFailed.format(err.message ?: s.commonUnknownError),
                            feedbackIsError = true
                        )
                    }
                }
        }
    }

    fun submitTasteAction(rating: TasteRating?, notInterested: Boolean) {
        val state = host.uiState.value
        val item = state.item
        val userId = host.activeUserId
        if (item == null || userId.isBlank()) return
        host.uiState.update { it.copy(showRateMenu = false) }
        val title = item.seriesName ?: item.title
        val next = if (!notInterested && rating != null && rating == state.tasteRating) null else rating
        host.scope.launch {
            val result = if (notInterested) {
                catalogRepository.setNotInterested(userId, item, true)
            } else {
                catalogRepository.rateTitle(userId, item, next)
            }
            result
                .onSuccess {
                    val banner = tasteFeedbackMessage(host.strings(), title, next, notInterested)
                    host.uiState.update {
                        it.copy(
                            tasteRating = if (notInterested) it.tasteRating else next,
                            feedbackBanner = banner,
                            feedbackIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    val s = host.strings()
                    host.uiState.update {
                        it.copy(
                            feedbackBanner = s.rateFailed.format(err.message ?: s.commonUnknownError),
                            feedbackIsError = true
                        )
                    }
                }
        }
    }

    fun toggleReminder() {
        val state = host.uiState.value
        val item = state.item
        val userId = host.activeUserId
        val canToggle = !state.isRefining && item != null
        if (!canToggle || userId.isBlank() || reminderJob?.isActive == true) return
        reminderJob = host.scope.launch {
            runCatchingCancellable { catalogRepository.toggleReminder(userId, item!!) }
                .onSuccess { set ->
                    val s = host.strings()
                    host.uiState.update {
                        it.copy(
                            item = it.item?.copy(isReminderSet = set),
                            feedbackBanner = if (set) s.detailsReminderAdded else s.detailsReminderRemoved,
                            feedbackIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    val s = host.strings()
                    host.uiState.update {
                        it.copy(
                            feedbackBanner = err.message ?: s.commonUnknownError,
                            feedbackIsError = true
                        )
                    }
                }
        }
    }

    fun removeFromContinueWatching() {
        val state = host.uiState.value
        val item = state.item
        val jfId = item?.jellyfinId
        val userId = host.activeUserId
        val hasTarget = !state.isRefining && item != null && jfId != null
        if (!hasTarget || userId.isBlank() || continueWatchingJob?.isActive == true) return
        continueWatchingJob = host.scope.launch {
            catalogRepository.removeFromContinueWatching(userId, jfId!!)
                .onSuccess {
                    host.uiState.update {
                        it.copy(
                            item = it.item?.copy(resumePositionTicks = 0L),
                            feedbackBanner = host.strings().detailsRemovedFromContinue,
                            feedbackIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    val s = host.strings()
                    host.uiState.update {
                        it.copy(
                            feedbackBanner = s.homeContinueRemoveFailed.format(err.message ?: s.commonUnknownError),
                            feedbackIsError = true
                        )
                    }
                }
        }
    }

    fun openPlaylistDialog() {
        host.uiState.update { it.copy(showPlaylistDialog = true) }
        val userId = host.activeUserId
        if (userId.isBlank()) return
        host.scope.launch(Dispatchers.IO) {
            val playlists = runCatchingCancellable { catalogRepository.loadPlaylists(userId) }.getOrDefault(emptyList())
            host.uiState.update { it.copy(playlists = playlists) }
        }
    }

    fun saveToPlaylist(playlistId: String?, name: String) {
        val userId = host.activeUserId
        val jfId = host.uiState.value.item?.jellyfinId
        val cleanName = name.trim()
        val valid = userId.isNotBlank() && if (playlistId != null) jfId != null else cleanName.isNotBlank()
        if (!valid) return
        host.uiState.update { it.copy(showPlaylistDialog = false) }
        host.scope.launch(Dispatchers.IO) {
            val result: Result<Any> = if (playlistId != null) {
                catalogRepository.addToPlaylist(userId, playlistId, listOf(jfId!!))
            } else {
                catalogRepository.createPlaylist(userId, cleanName, listOfNotNull(jfId))
            }
            val s = host.strings()
            result
                .onSuccess {
                    val msg = if (playlistId != null) {
                        s.playlistAddedFeedback.format(name)
                    } else {
                        s.playlistCreatedFeedback.format(cleanName)
                    }
                    host.uiState.update { it.copy(feedbackBanner = msg, feedbackIsError = false) }
                }
                .onFailure { err ->
                    val fallback = if (playlistId != null) s.playlistAddFailed else s.playlistCreateFailed
                    val msg = if (err is PlaylistServerMismatchException) {
                        s.playlistWrongServer
                    } else {
                        err.message ?: fallback
                    }
                    host.uiState.update { it.copy(feedbackBanner = msg, feedbackIsError = true) }
                }
        }
    }

    fun confirmDeleteItem() {
        val state = host.uiState.value
        val item = state.item
        val jfId = item?.jellyfinId
        val userId = host.activeUserId
        val itemDeletable = item != null && jfId != null && item.canDelete
        val profileAllowed = userId.isNotBlank() && host.activeProfile()?.isRestricted != true
        val canDelete = itemDeletable && profileAllowed && !state.itemDeleted
        if (!canDelete || deleteJob?.isActive == true) return
        host.uiState.update { it.copy(showDeleteConfirmDialog = false) }
        deleteJob = host.scope.launch(Dispatchers.IO) {
            catalogRepository.deleteItem(userId, jfId!!)
                .onSuccess {
                    host.uiState.update {
                        it.copy(
                            itemDeleted = true,
                            feedbackBanner = host.strings().deleteSuccessFeedback,
                            feedbackIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    host.uiState.update {
                        it.copy(
                            feedbackBanner = err.message ?: host.strings().deleteFailed,
                            feedbackIsError = true
                        )
                    }
                }
        }
    }

    fun toggleEpisodeWatched(episode: EpisodeSummary) {
        val userId = host.activeUserId
        if (!episode.isAvailableInJellyfin || userId.isBlank()) return
        if (!inFlightEpisodeWatches.add(episode.id)) return
        val nextWatched = !episode.isWatched
        host.uiState.update { it.copy(episodeMenuTarget = null) }
        host.scope.launch(Dispatchers.IO) {
            try {
                catalogRepository.markWatched(userId, episode.id, nextWatched)
                    .onSuccess {
                        host.uiState.update { state ->
                            state.copy(
                                episodes = applyWatchedToEpisodes(state.episodes, nextWatched) { it.id == episode.id },
                                feedbackIsError = false
                            )
                        }
                    }
                    .onFailure { err ->
                        val s = host.strings()
                        host.uiState.update {
                            it.copy(
                                feedbackBanner = s.watchedUpdateFailed.format(err.message ?: s.commonUnknownError),
                                feedbackIsError = true
                            )
                        }
                    }
            } finally {
                inFlightEpisodeWatches.remove(episode.id)
            }
        }
    }

    fun toggleCurrentSeasonWatched() {
        val state = host.uiState.value
        val item = state.item
        val userId = host.activeUserId
        val playableEps = state.episodes.filter { it.isAvailableInJellyfin }
        val hasWork = item != null && userId.isNotBlank() && playableEps.isNotEmpty()
        if (!hasWork || seasonWatchedJob?.isActive == true) return
        val nextWatched = !playableEps.all { it.isWatched }
        val seasonNumber = state.selectedSeasonNumber
        val seasonKey = state.selectedSeasonKey
        val season = state.selectedSeasonIn(item!!.seasons)
        val episodeIds = playableEps.map { it.id }
        val episodeIdSet = episodeIds.toSet()
        seasonWatchedJob = host.scope.launch(Dispatchers.IO) {
            catalogRepository.markSeasonWatched(
                userId = userId,
                jellyfinSeasonId = season?.jellyfinSeasonId,
                episodeIds = episodeIds,
                watched = nextWatched
            ).onSuccess {
                host.uiState.update { cur ->
                    // The user may have switched seasons meanwhile: only touch the episodes marked.
                    val sameSeason = cur.selectedSeasonNumber == seasonNumber && cur.selectedSeasonKey == seasonKey
                    if (!sameSeason) {
                        cur
                    } else {
                        cur.copy(
                            episodes = applyWatchedToEpisodes(cur.episodes, nextWatched) { it.id in episodeIdSet },
                            feedbackIsError = false
                        )
                    }
                }
                // Resume / Mark Watched on the header follow the series' new state.
                runCatchingCancellable { refreshStatusSilently() }
            }.onFailure { err ->
                val s = host.strings()
                host.uiState.update {
                    it.copy(
                        feedbackBanner = s.watchedUpdateFailed.format(err.message ?: s.commonUnknownError),
                        feedbackIsError = true
                    )
                }
            }
        }
    }
}

private fun applyWatchedToEpisodes(
    episodes: List<EpisodeSummary>,
    watched: Boolean,
    predicate: (EpisodeSummary) -> Boolean
): List<EpisodeSummary> = episodes.map { ep ->
    if (predicate(ep)) {
        ep.copy(isWatched = watched, resumePositionTicks = if (watched) 0L else ep.resumePositionTicks)
    } else {
        ep
    }
}

private fun tasteFeedbackMessage(
    strings: UiStrings,
    title: String,
    rating: TasteRating?,
    notInterested: Boolean
): String = when {
    notInterested -> strings.notInterestedFeedback.format(title)
    rating == TasteRating.LIKE -> strings.rateSavedLike.format(title)
    rating == TasteRating.LOVE -> strings.rateSavedLove.format(title)
    rating == TasteRating.DISLIKE -> strings.rateSavedDislike.format(title)
    else -> strings.rateCleared
}
