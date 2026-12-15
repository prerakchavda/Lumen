package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.player.PlaybackReportState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Manages channel navigation, timed channel banners, and profile-scoped recent channels. */
internal class PlayerLiveChannelCoordinator(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<PlayerUiState>,
    private val authRepository: AuthRepository,
    private val localizedStrings: () -> UiStrings,
    private val showFeedback: (String) -> Unit,
    private val reportStopped: (Long, PlaybackReportState?) -> Unit,
    private val loadChannel: (String) -> Unit
) {
    private val strings get() = localizedStrings()
    private var channelBannerJob: Job? = null

    /** Surfs to the next (+1) or previous (-1) Live TV channel in-place. */
    fun surfChannel(delta: Int, currentPosMs: Long, reportState: PlaybackReportState? = null): Boolean {
        val state = uiStateFlow.value
        val session = state.session ?: return false
        if (!session.isLiveTv) return false
        val next = com.seerflix.tv.core.data.LiveTvEpgHelper.nextChannelId(
            channels = com.seerflix.tv.core.data.LiveTvEpgHelper.visibleChannels(
                state.liveTvChannels, state.hiddenLiveChannelIds, keepId = session.itemId
            ),
            currentChannelId = session.itemId,
            delta = delta
        ) ?: return false
        tuneChannel(next, currentPosMs, reportState)
        return true
    }

    fun tuneChannel(
        channel: com.seerflix.tv.core.model.LiveTvChannel,
        currentPosMs: Long,
        reportState: PlaybackReportState? = null
    ) {
        val current = uiStateFlow.value.session
        if (current?.isLiveTv == true && current.itemId == channel.id) {
            // Already on it: just show what's on.
            showChannelBanner(channel.id)
            return
        }
        if (current?.isLiveTv == true) {
            uiStateFlow.update { it.copy(previousLiveChannelId = current.itemId) }
        }
        // Ends the old channel's session so the server frees its tuner / live transcode.
        reportStopped(currentPosMs, reportState)
        loadChannel(channel.id)
    }

    fun tuneChannelByNumber(
        number: String,
        currentPosMs: Long,
        reportState: PlaybackReportState? = null
    ): Boolean {
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return false
        val match = com.seerflix.tv.core.data.LiveTvEpgHelper.channelForNumber(
            uiStateFlow.value.liveTvChannels,
            cleaned
        )
        if (match == null) {
            showFeedback(strings.liveNoChannelNumber.format(cleaned))
            return false
        }
        tuneChannel(match, currentPosMs, reportState)
        return true
    }

    /** Back to the channel watched before this one (the remote's Last / "Previous Channel"). */
    fun tunePreviousChannel(currentPosMs: Long, reportState: PlaybackReportState? = null): Boolean {
        val state = uiStateFlow.value
        if (state.session?.isLiveTv != true) return false
        val previousId = state.previousLiveChannelId ?: return false
        val channel = state.liveTvChannels.firstOrNull { it.id == previousId }
            ?: com.seerflix.tv.core.model.LiveTvChannel(id = previousId, number = null, name = "", logoUrl = null)
        tuneChannel(channel, currentPosMs, reportState)
        return true
    }

    /** Shows the channel info banner for [channelId] for a few seconds. */
    fun showChannelBanner(channelId: String? = uiStateFlow.value.session?.takeIf { it.isLiveTv }?.itemId) {
        if (channelId == null) return
        channelBannerJob?.cancel()
        uiStateFlow.update { it.copy(channelBannerChannelId = channelId) }
        channelBannerJob = scope.launch {
            delay(CHANNEL_BANNER_MS)
            uiStateFlow.update {
                if (it.channelBannerChannelId == channelId) it.copy(channelBannerChannelId = null) else it
            }
        }
    }

    fun hideChannelBanner() {
        channelBannerJob?.cancel()
        if (uiStateFlow.value.channelBannerChannelId != null) {
            uiStateFlow.update {
                it.copy(channelBannerChannelId = null)
            }
        }
    }

    fun rememberRecentChannel(profileId: String, channelId: String) {
        uiStateFlow.update {
            it.copy(
                recentLiveChannelIds = com.seerflix.tv.core.model.UserProfile.withRecentChannel(
                    it.recentLiveChannelIds,
                    channelId
                )
            )
        }
        scope.launch {
            com.seerflix.tv.core.player.runCatchingCancellable {
                authRepository.updateProfile(profileId) { p ->
                    p.copy(
                        recentLiveChannelIds = com.seerflix.tv.core.model.UserProfile.withRecentChannel(
                            p.recentLiveChannelIds,
                            channelId
                        )
                    )
                }
            }
        }
    }

    private companion object {
        const val CHANNEL_BANNER_MS = 5_000L
    }
}
