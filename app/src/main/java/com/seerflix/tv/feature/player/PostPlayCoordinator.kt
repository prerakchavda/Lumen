package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val POST_PLAY_MAX_ITEMS = 8

internal class PostPlayCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<PlayerUiState>,
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    private val userId: () -> String
) {
    private var loadingItem: String? = null
    private var postPlayJob: Job? = null

    /**
     * Loads playable "More Like This" titles for the movie playing now, once per item. Only titles
     * the server has (and this profile may play) are offered; unwatched ones first.
     */
    fun loadPostPlay() {
        val session = uiState.value.session ?: return
        val itemId = session.itemId
        val loading = loadingItem == itemId && postPlayJob?.isActive == true
        if (uiState.value.postPlayForItemId == itemId || loading) return
        postPlayJob?.cancel()
        loadingItem = itemId
        postPlayJob = scope.launch {
            val profile = authRepository.activeProfileFlow.first()
            val recommendations = com.seerflix.tv.core.player.runCatchingCancellable {
                catalogRepository.loadRecommendations(
                    userId = userId(),
                    tmdbId = null,
                    jellyfinId = itemId,
                    mediaType = MediaType.MOVIE,
                    activeProfile = profile
                )
            }.getOrDefault(emptyList())
            ensureActive()
            val playable = recommendations
                .filter {
                    it.jellyfinId != null && it.jellyfinId != itemId && it.mediaType == MediaType.MOVIE &&
                        it.userLikes != false
                }
                .distinctBy { it.jellyfinId }
                .sortedBy { it.isWatched }
                .take(POST_PLAY_MAX_ITEMS)
            uiState.update {
                if (it.session?.itemId == itemId) it.copy(postPlayItems = playable, postPlayForItemId = itemId) else it
            }
        }
    }
}
