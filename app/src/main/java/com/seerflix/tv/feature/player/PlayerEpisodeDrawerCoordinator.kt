package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Loads series/episode drawer content separately from the critical playback startup path. */
internal class PlayerEpisodeDrawerCoordinator(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<PlayerUiState>,
    private val catalogRepository: UnifiedCatalogRepository,
    private val activeUserId: () -> String
) {
    var seriesTmdbId: Int? = null
        private set

    /** Episodes-drawer data is not needed to start playback; it loads a few seconds later or on open. */
    private var drawerJob: Job? = null
    private var pendingDrawerRequest: Pair<String, String?>? = null

    /** Season loads of the episodes drawer; a newer pick cancels the previous request. */
    private var drawerSeasonJob: Job? = null
    fun reset() {
        drawerJob?.cancel()
        drawerSeasonJob?.cancel()
        pendingDrawerRequest = null
        seriesTmdbId = null
    }

    /**
     * The drawer pulls full series details (seasons, possibly TMDB metadata); doing that while the
     * stream starts competes with it for network and CPU on low-end sticks, so it is deferred.
     */
    fun scheduleDrawerLoad(seriesId: String, currentSeasonId: String?) {
        drawerJob?.cancel()
        pendingDrawerRequest = seriesId to currentSeasonId
        drawerJob = scope.launch {
            delay(DRAWER_PRELOAD_DELAY_MS)
            loadPendingDrawer()
        }
    }

    /** Loads the episodes drawer right away if it hasn't been loaded yet (called when it opens). */
    fun ensureDrawerLoaded() {
        if (pendingDrawerRequest == null) return
        drawerJob?.cancel()
        drawerJob = scope.launch { loadPendingDrawer() }
    }

    private suspend fun loadPendingDrawer() {
        val (seriesId, currentSeasonId) = pendingDrawerRequest ?: return
        pendingDrawerRequest = null
        uiStateFlow.update { it.copy(drawerEpisodesLoading = true) }
        val details = catalogRepository.loadFullDetails(
            userId = activeUserId(),
            tmdbId = null,
            jellyfinId = seriesId,
            mediaType = MediaType.SERIES
        ).getOrNull()
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        // The queue / autoplay moved to another series while this loaded.
        if (uiStateFlow.value.session?.seriesId != seriesId) return
        if (details == null) {
            uiStateFlow.update { it.copy(drawerEpisodesLoading = false) }
            return
        }
        seriesTmdbId = details.tmdbId
        val targetSeason = details.seasons.firstOrNull { it.jellyfinSeasonId == currentSeasonId }?.seasonNumber
            ?: details.seasons.firstOrNull()?.seasonNumber
            ?: 1
        uiStateFlow.update {
            it.copy(
                drawerSeasons = details.seasons,
                drawerSelectedSeason = targetSeason
            )
        }
        selectDrawerSeason(targetSeason)
    }

    fun selectDrawerSeason(seasonNumber: Int) {
        val seriesId = uiStateFlow.value.session?.seriesId ?: return
        val season = uiStateFlow.value.drawerSeasons.firstOrNull { it.seasonNumber == seasonNumber }
        drawerSeasonJob?.cancel()
        drawerSeasonJob = scope.launch {
            uiStateFlow.update { it.copy(drawerSelectedSeason = seasonNumber, drawerEpisodesLoading = true) }
            val eps = catalogRepository.loadSeasonEpisodes(
                userId = activeUserId(),
                tmdbId = seriesTmdbId,
                jellyfinSeriesId = seriesId,
                jellyfinSeasonId = season?.jellyfinSeasonId,
                seasonNumber = seasonNumber
            )
            ensureActive()
            // Another series started meanwhile: these episodes belong to the previous one.
            if (uiStateFlow.value.session?.seriesId != seriesId) return@launch
            uiStateFlow.update { it.copy(drawerEpisodes = eps, drawerEpisodesLoading = false) }
        }
    }

    private companion object {
        const val DRAWER_PRELOAD_DELAY_MS = 6_000L
    }
}
