package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.player.SyncPlayManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** In a SyncPlay group play, pause and seek are requests to the group, applied when the server says so. */
internal class PlayerSyncPlayCoordinator(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<PlayerUiState>,
    private val syncPlayManager: SyncPlayManager
) {
    val isActive: Boolean
        get() = syncPlayManager.isActive

    init {
        scope.launch {
            syncPlayManager.activeGroup.collect { group ->
                uiStateFlow.update { it.copy(syncPlayGroup = group) }
            }
        }
    }

    fun requestPause() {
        scope.launch { syncPlayManager.requestPause() }
    }

    fun requestUnpause() {
        scope.launch { syncPlayManager.requestUnpause() }
    }

    fun notifySeek(positionMs: Long) {
        if (!syncPlayManager.isActive) return
        scope.launch { syncPlayManager.requestSeek(positionMs.coerceAtLeast(0L) * TICKS_PER_MS) }
    }

    fun reportState(ready: Boolean, positionMs: Long, isPlaying: Boolean) {
        if (!syncPlayManager.isActive) return
        val ticks = positionMs.coerceAtLeast(0L) * TICKS_PER_MS
        scope.launch {
            if (ready) {
                syncPlayManager.reportReady(ticks, isPlaying)
            } else {
                syncPlayManager.reportBuffering(ticks, isPlaying)
            }
        }
    }

    fun isCurrentItem(itemId: String): Boolean {
        val current = uiStateFlow.value.session?.itemId ?: return false
        return SyncPlayManager.normalizeId(current) == SyncPlayManager.normalizeId(itemId)
    }
}
