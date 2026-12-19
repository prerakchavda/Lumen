package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.HomeTabId
import com.seerflix.tv.core.model.PlaylistSummary
import com.seerflix.tv.core.model.UiPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Home's appearance, layout, library and playlist dialogs. */
internal class HomeLibraryDialogs(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<HomeUiState>,
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    private val strings: () -> UiStrings,
    private val showFeedback: (String) -> Unit
) {
    private var playlistJob: Job? = null

    fun selectUiPreset(preset: UiPreset) {
        uiStateFlow.update { it.copy(showAppearanceDialog = false) }
        scope.launch(Dispatchers.IO) {
            authRepository.updateActiveUiPreset(preset)
            showFeedback(strings().homePresetSwitched.format(preset.displayName))
        }
    }

    fun openCustomizeHome() {
        uiStateFlow.update { it.copy(showCustomizeHomeDialog = true) }
        if (uiStateFlow.value.libraryViews.isEmpty()) loadLibraryViews()
    }

    fun openLibraries() {
        uiStateFlow.update { it.copy(showLibrariesDialog = true) }
        loadLibraryViews()
    }

    private fun loadLibraryViews() {
        val userId = uiStateFlow.value.profile?.jellyfinUserId ?: return
        scope.launch(Dispatchers.IO) {
            val views = catalogRepository.loadUserLibraryViews(userId)
            uiStateFlow.update { it.copy(libraryViews = views) }
        }
    }

    fun saveCustomization(
        pinnedLibraryIds: List<String>,
        hiddenRowIds: List<String>,
        rowOrder: List<String>,
        defaultStartupTab: HomeTabId
    ) {
        val current = uiStateFlow.value.profile ?: return
        uiStateFlow.update { it.copy(showCustomizeHomeDialog = false) }
        scope.launch(Dispatchers.IO) {
            authRepository.updateProfile(current.id) {
                it.copy(
                    pinnedLibraryIds = pinnedLibraryIds,
                    hiddenHomeRowIds = hiddenRowIds,
                    homeRowOrder = rowOrder,
                    defaultStartupTab = defaultStartupTab
                )
            }
            // The active-profile collector reloads the rows when the layout actually changed.
            showFeedback(strings().homeLayoutSaved)
        }
    }

    fun openPlaylist(playlist: PlaylistSummary) {
        val profile = uiStateFlow.value.profile ?: return
        playlistJob?.cancel()
        uiStateFlow.update { it.copy(activePlaylistDetails = playlist, playlistDetailsLoading = true) }
        playlistJob = scope.launch(Dispatchers.IO) {
            val items = catalogRepository.loadPlaylistItems(profile.jellyfinUserId, playlist.id, profile)
            uiStateFlow.update {
                it.copy(
                    activePlaylistDetails = playlist.copy(items = items, itemCount = items.size),
                    playlistDetailsLoading = false
                )
            }
        }
    }

    fun dismissPlaylist() {
        playlistJob?.cancel()
        uiStateFlow.update { it.copy(activePlaylistDetails = null, playlistDetailsLoading = false) }
    }

    fun removePlaylistItem(playlistId: String, entryId: String) {
        val profile = uiStateFlow.value.profile ?: return
        scope.launch(Dispatchers.IO) {
            catalogRepository.removeFromPlaylist(profile.jellyfinUserId, playlistId, listOf(entryId))
                .onSuccess {
                    // Read and write inside update{}: two removals finishing together must not
                    // bring the first removed item back.
                    uiStateFlow.update { s ->
                        val active = s.activePlaylistDetails?.takeIf { it.id == playlistId } ?: return@update s
                        val updatedItems = active.items.filterNot { it.playlistItemId == entryId }
                        s.copy(
                            activePlaylistDetails = active.copy(items = updatedItems, itemCount = updatedItems.size),
                            playlists = s.playlists.map {
                                if (it.id == playlistId) it.copy(itemCount = updatedItems.size) else it
                            }
                        )
                    }
                    showFeedback(strings().playlistRemovedFeedback)
                }
        }
    }
}
