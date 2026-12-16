package com.seerflix.tv.feature.home

import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.player.SyncPlayManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class HomeSyncPlayCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<HomeUiState>,
    private val manager: SyncPlayManager,
    private val language: () -> UiStrings,
    private val showActionFeedback: (String) -> Unit
) {
    private val strings: UiStrings get() = language()

    fun observe() {
        scope.launch {
            manager.availableGroups.collect { groups ->
                uiState.update { it.copy(syncPlayGroups = groups) }
            }
        }
        scope.launch {
            manager.activeGroup.collect { active ->
                uiState.update { it.copy(activeSyncPlayGroup = active) }
            }
        }
    }

    fun openSyncPlayDialog() {
        uiState.update { it.copy(showSyncPlayDialog = true) }
        refreshSyncPlayGroups()
    }

    fun dismissSyncPlayDialog() {
        uiState.update { it.copy(showSyncPlayDialog = false) }
    }

    fun refreshSyncPlayGroups() {
        scope.launch(Dispatchers.IO) {
            manager.refreshGroups()
        }
    }

    fun createSyncPlayGroup(name: String) {
        scope.launch(Dispatchers.IO) {
            manager.createGroup(name)
                .onSuccess { grp ->
                    showActionFeedback(strings.syncPlayStarted.format(grp?.groupName ?: name))
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val s = strings
                    showActionFeedback(s.syncPlayUnavailable.format(err.message ?: s.syncPlayCheckJellyfin))
                }
        }
    }

    fun joinSyncPlayGroup(groupId: String) {
        scope.launch(Dispatchers.IO) {
            manager.joinGroup(groupId)
                .onSuccess { grp ->
                    val s = strings
                    showActionFeedback(s.syncPlayJoined.format(grp?.groupName ?: s.syncPlayRoomFallback))
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val s = strings
                    showActionFeedback(s.syncPlayJoinFailed.format(err.message ?: s.commonError))
                }
        }
    }

    fun leaveSyncPlayGroup() {
        scope.launch(Dispatchers.IO) {
            manager.leaveGroup()
                .onSuccess { showActionFeedback(strings.syncPlayLeft) }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val s = strings
                    showActionFeedback(s.syncPlayLeaveFailed.format(err.message ?: s.commonError))
                }
        }
    }
}
