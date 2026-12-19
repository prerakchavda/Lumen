package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.LiveScoresRepository
import com.seerflix.tv.core.data.LiveTvEpgHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Live TV: keeps the score of a game on the channel being watched (banner and controls) fresh. */
internal fun CoroutineScope.launchLiveScores(
    uiStateFlow: MutableStateFlow<PlayerUiState>,
    liveScoresRepository: LiveScoresRepository
) = launch {
    uiStateFlow
        .map(::scoredChannelIds)
        .distinctUntilChanged()
        .collectLatest { channelIds ->
            if (channelIds.isEmpty()) {
                uiStateFlow.update { if (it.liveScores.isEmpty()) it else it.copy(liveScores = emptyMap()) }
            } else {
                pollScores(uiStateFlow, liveScoresRepository, channelIds)
            }
        }
}

/** The channel being watched and the one before it, while scores are shown and the guide is loaded. */
private fun scoredChannelIds(state: PlayerUiState): List<String> {
    val live = state.session?.takeIf { it.isLiveTv }?.itemId
    val wanted = live != null && state.showLiveScores && state.liveTvChannels.isNotEmpty()
    return if (wanted) listOfNotNull(live, state.previousLiveChannelId) else emptyList()
}

private suspend fun pollScores(
    uiStateFlow: MutableStateFlow<PlayerUiState>,
    liveScoresRepository: LiveScoresRepository,
    channelIds: List<String>
) {
    while (true) {
        val now = System.currentTimeMillis()
        val programs = uiStateFlow.value.liveTvChannels
            .filter { it.id in channelIds }
            .mapNotNull { LiveTvEpgHelper.nowAndNext(it, now).first }
        val scores = liveScoresRepository.scoresFor(programs, now)
        uiStateFlow.update { if (it.liveScores == scores) it else it.copy(liveScores = scores) }
        delay(LiveScoresRepository.REFRESH_MS)
    }
}
