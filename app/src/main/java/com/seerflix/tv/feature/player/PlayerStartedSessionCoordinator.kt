package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.ServerScopedId
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.player.NextEpisodeInfo
import com.seerflix.tv.core.player.PreparedPlayback
import com.seerflix.tv.core.player.SyncPlayManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What follows a session becoming the playing one: live TV, Watch Together, late markers, styled subtitles. */
internal class PlayerStartedSessionCoordinator(
    private val uiStateFlow: MutableStateFlow<PlayerUiState>,
    private val catalogRepository: UnifiedCatalogRepository,
    private val syncPlayManager: SyncPlayManager,
    private val liveChannels: PlayerLiveChannelCoordinator,
    private val assSubtitles: PlayerAssSubtitleCoordinator,
    private val activeUserId: () -> String
) {
    /** [scope] is the load's own job, so everything started here stops when another load begins. */
    fun start(
        scope: CoroutineScope,
        plan: PlayerLoadPlan,
        session: PlaybackSessionData,
        prepared: PreparedPlayback,
        selection: AdoptedSelection
    ) {
        startLiveTvExtras(scope, plan, session)
        startGroupQueueIfHosting(scope, plan, session)
        mergeDeferredExtras(scope, prepared, session.playSessionId)
        loadStyledSubtitle(plan, session, selection)
    }

    fun loadScreensaverSlides(scope: CoroutineScope, profile: UserProfile) {
        if (profile.screensaverTimeoutMinutes > 0 && uiStateFlow.value.screensaverSlides.isEmpty()) {
            scope.launch(Dispatchers.IO) {
                val slides = catalogRepository.loadScreensaverBackdrops(activeUserId(), profile)
                if (slides.isNotEmpty()) uiStateFlow.update { it.copy(screensaverSlides = slides) }
            }
        }
    }

    private fun startLiveTvExtras(scope: CoroutineScope, plan: PlayerLoadPlan, session: PlaybackSessionData) {
        if (!session.isLiveTv) return
        if (!plan.flags.isSameItem) {
            // TiviMate-style info banner whenever a channel starts, and remember it.
            liveChannels.showChannelBanner(session.itemId)
            liveChannels.rememberRecentChannel(plan.profile.id, session.itemId)
        }
        if (uiStateFlow.value.liveTvChannels.isEmpty()) {
            scope.launch(Dispatchers.IO) {
                val channels = catalogRepository.loadLiveTvChannelsAndPrograms(activeUserId())
                if (channels.isNotEmpty()) {
                    uiStateFlow.update { it.copy(liveTvChannels = channels) }
                }
            }
        }
    }

    private fun startGroupQueueIfHosting(scope: CoroutineScope, plan: PlayerLoadPlan, session: PlaybackSessionData) {
        syncPlayManager.localPlayingItemId = SyncPlayManager.normalizeId(session.itemId)
        val isOwnNewItem = !plan.flags.isSameItem && !plan.fromSyncPlay && !plan.flags.isCinemaIntroClip
        // Watch Together runs on the home server, which only knows its own items.
        val onHomeServer = ServerScopedId.isHome(session.itemId)
        if (isOwnNewItem && syncPlayManager.isActive && onHomeServer) {
            // Watching together: make this the group's item; the server then tells every
            // member (us included) to load it and starts playback once all are ready.
            scope.launch {
                syncPlayManager.startQueue(session.itemId, session.resumeTicks)
            }
        }
    }

    /** Skip markers and the next episode arrive after playback starts; merge them in when they do. */
    private fun mergeDeferredExtras(scope: CoroutineScope, prepared: PreparedPlayback, playSessionId: String) {
        prepared.segments?.let { deferred ->
            scope.launch {
                val segments = deferred.await() ?: return@launch
                updateSessionIfCurrent(playSessionId) { segments.applyTo(it) }
            }
        }
        prepared.nextEpisode?.let { deferred ->
            scope.launch {
                val lookup = deferred.await() ?: return@launch
                updateSessionIfCurrent(playSessionId) { it.withNextEpisode(lookup.next) }
            }
        }
    }

    private fun loadStyledSubtitle(plan: PlayerLoadPlan, session: PlaybackSessionData, selection: AdoptedSelection) {
        val styled = plan.profile.assSubtitleMode == AssSubtitleMode.STYLED &&
            selection.burnInSubtitle == null && !plan.keepAssOverlay
        if (!styled) return
        val selectedSub = startingSubtitleTrack(
            session,
            plan.profile,
            uiStateFlow.value,
            selection.subtitleChoice,
            selection.audioIndex
        )
        // Only the selected track itself goes to the styled overlay: an ASS overlay
        // loaded for a different (e.g. SRT) selection would hide that subtitle.
        if (selectedSub != null && isAssCodec(selectedSub.codec)) {
            session.externalSubtitleFiles
                .firstOrNull { it.index == selectedSub.index }?.let { ext ->
                    assSubtitles.loadAssSubtitleFile(ext)
                }
        }
    }

    /** Applies late-arriving playback data only if [playSessionId] is still the active session. */
    private fun updateSessionIfCurrent(
        playSessionId: String,
        transform: (PlaybackSessionData) -> PlaybackSessionData
    ) {
        uiStateFlow.update { state ->
            val current = state.session
            if (current != null && current.playSessionId == playSessionId) {
                state.copy(session = transform(current))
            } else {
                state
            }
        }
    }

    private fun PlaybackSessionData.withNextEpisode(next: NextEpisodeInfo?): PlaybackSessionData =
        copy(nextEpisodeId = next?.id, nextEpisodeTitle = next?.title)
}
