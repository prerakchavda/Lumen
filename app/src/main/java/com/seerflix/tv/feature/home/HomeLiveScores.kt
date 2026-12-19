package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.LiveScoresRepository
import com.seerflix.tv.core.data.LiveTvEpgHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Live scores while the Live TV tab is on screen (and the profile wants them). */
internal fun CoroutineScope.launchHomeLiveScores(
    uiStateFlow: MutableStateFlow<HomeUiState>,
    screenVisible: Flow<Boolean>,
    liveScoresRepository: LiveScoresRepository
) = launch {
    combine(uiStateFlow.map(::showsLiveScores).distinctUntilChanged(), screenVisible) { liveTab, visible ->
        liveTab && visible
    }
        .distinctUntilChanged()
        .collectLatest { active ->
            if (active) pollScores(uiStateFlow, liveScoresRepository) else clearUnwantedScores(uiStateFlow)
        }
}

private fun showsLiveScores(state: HomeUiState): Boolean {
    val wanted = state.profile?.showLiveScores != false
    return state.activeTab == HomeTab.LIVE_TV && wanted && state.liveTvChannels.isNotEmpty()
}

/** Scores stay on screen across a tab switch, but not once the profile turned them off. */
private fun clearUnwantedScores(uiStateFlow: MutableStateFlow<HomeUiState>) {
    val state = uiStateFlow.value
    if (state.liveScores.isNotEmpty() && state.profile?.showLiveScores == false) {
        uiStateFlow.update { it.copy(liveScores = emptyMap()) }
    }
}

private suspend fun pollScores(
    uiStateFlow: MutableStateFlow<HomeUiState>,
    liveScoresRepository: LiveScoresRepository
) {
    while (true) {
        val now = System.currentTimeMillis()
        val onNow = uiStateFlow.value.liveTvChannels.mapNotNull { LiveTvEpgHelper.nowAndNext(it, now).first }
        val scores = liveScoresRepository.scoresFor(onNow, now)
        uiStateFlow.update { if (it.liveScores == scores) it else it.copy(liveScores = scores) }
        delay(LiveScoresRepository.REFRESH_MS)
    }
}
