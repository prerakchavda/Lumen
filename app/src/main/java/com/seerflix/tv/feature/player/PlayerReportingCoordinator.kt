package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.TraktAccount
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.PlaybackReportState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Owns per-session reporting state and Trakt scrobbling; stop reports survive screen disposal. */
internal class PlayerReportingCoordinator(
    private val uiStateFlow: StateFlow<PlayerUiState>,
    private val playbackManager: JellyfinPlaybackManager,
    private val traktAccount: TraktAccount,
    private val activeUserId: () -> String,
    private val activeSeriesTmdbId: () -> Int?,
    private val invalidateDetailsCache: () -> Unit
) {
    /** Play session already reported as stopped: no further progress / stop reports for it. */
    private var stoppedPlaySessionId: String? = null

    /** Play session handed to an external player (reporting restarts if playback resumes here). */
    private var externalHandoffPlaySessionId: String? = null

    /** Play session stopped when the app moved to the background (restarts only if explicitly unpaused). */
    private var backgroundStoppedPlaySessionId: String? = null
    fun restartAfterFailedHandoff(sessionId: String, positionMs: Long) {
        if (stoppedPlaySessionId == sessionId) {
            stoppedPlaySessionId = null
            reportStart(positionMs)
        }
    }

    fun markExternalHandoff(sessionId: String) {
        externalHandoffPlaySessionId = sessionId
    }

    fun isExternalHandoff(sessionId: String): Boolean = externalHandoffPlaySessionId == sessionId

    fun reportExternalPosition(session: PlaybackSessionData, positionMs: Long) {
        playbackManager.reportStoppedDetached(session, positionMs * TICKS_PER_MS, buildDefaultReportState(null))
    }

    private var lastTraktSessionId: String? = null
    private var lastTraktPaused: Boolean? = null

    private fun dispatchTraktScrobble(
        session: PlaybackSessionData,
        action: com.seerflix.tv.core.data.TraktAccount.ScrobbleAction,
        positionMs: Long
    ) {
        if (session.isTrailer || session.isCinemaIntro || session.isLiveTv) return
        if (!traktAccount.isAvailable) return
        val userId = activeUserId().takeIf { it.isNotBlank() } ?: return
        val tmdbId = (if (session.isEpisode) activeSeriesTmdbId() else session.tmdbId)
            ?: session.tmdbId
            ?: return
        val runtimeMs = (session.runtimeTicks / TICKS_PER_MS).coerceAtLeast(0L)
        if (runtimeMs <= 0L) return
        val progress = ((positionMs.coerceAtLeast(0L).toDouble() / runtimeMs.toDouble()) * 100.0)
            .toFloat()
            .coerceIn(0f, 100f)
        traktScrobbleScope.launch {
            traktAccount.scrobble(
                userId = userId,
                action = action,
                tmdbId = tmdbId,
                isEpisode = session.isEpisode,
                seasonNumber = session.seasonNumber,
                episodeNumber = session.episodeNumber,
                progressPercent = progress
            )
        }
    }

    private fun buildDefaultReportState(override: PlaybackReportState?): PlaybackReportState {
        val state = uiStateFlow.value
        val session = state.session
        return PlaybackReportState(
            playMethod = override?.playMethod ?: session?.playMethod?.jellyfinValue,
            audioStreamIndex = override?.audioStreamIndex ?: state.selectedAudioStreamIndex
                ?: session?.activeAudioStreamIndex,
            subtitleStreamIndex = override?.subtitleStreamIndex ?: state.burnInSubtitleIndex
                ?: state.activeAssSubtitleIndex
                ?: state.selectedSubtitleStreamIndex,
            isMuted = override?.isMuted,
            volumeLevel = override?.volumeLevel,
            playbackRate = override?.playbackRate ?: state.selectedSpeed
        )
    }

    fun reportStart(positionMs: Long, reportState: PlaybackReportState? = null) {
        val session = uiStateFlow.value.session ?: return
        if (session.isTrailer || session.isCinemaIntro) return
        // Already reported stopped (e.g. the next channel was tuned before this one's stream was
        // set up): a start now would bring it back on the server with nothing left to stop it.
        // An external-player hand-off resumed here clears this first (reportProgress).
        if (session.playSessionId == stoppedPlaySessionId) return
        val full = buildDefaultReportState(reportState)
        playbackManager.enqueueStart(session, positionMs * TICKS_PER_MS, full)
        lastTraktSessionId = session.playSessionId
        lastTraktPaused = false
        dispatchTraktScrobble(session, com.seerflix.tv.core.data.TraktAccount.ScrobbleAction.START, positionMs)
    }

    fun reportProgress(positionMs: Long, isPaused: Boolean, reportState: PlaybackReportState? = null) {
        val state = uiStateFlow.value
        val session = state.session ?: return
        // While a new item/version is loading the old session has already been reported as stopped;
        // a late progress report would resurrect it on the server. (The "Still watching?" prompt
        // doesn't stop the session: it keeps reporting, paused, while the prompt is up.)
        if (session.isTrailer || session.isCinemaIntro || state.isLoading || state.errorMessage != null) return
        if (session.playSessionId == stoppedPlaySessionId) {
            // Handed to an external player or stopped on backgrounding, then explicitly unpaused
            // here: start reporting this session again. Never resurrect a stopped session on pause.
            val canResume = externalHandoffPlaySessionId == session.playSessionId ||
                backgroundStoppedPlaySessionId == session.playSessionId
            if (!canResume || isPaused) return
            externalHandoffPlaySessionId = null
            backgroundStoppedPlaySessionId = null
            stoppedPlaySessionId = null
            reportStart(positionMs, reportState)
            return
        }
        val full = buildDefaultReportState(reportState)
        playbackManager.enqueueProgress(session, positionMs * TICKS_PER_MS, isPaused, full)
        if (lastTraktSessionId == session.playSessionId && lastTraktPaused != isPaused) {
            lastTraktPaused = isPaused
            val action = if (isPaused) {
                com.seerflix.tv.core.data.TraktAccount.ScrobbleAction.PAUSE
            } else {
                com.seerflix.tv.core.data.TraktAccount.ScrobbleAction.START
            }
            dispatchTraktScrobble(session, action, positionMs)
        }
    }

    /**
     * Called when the player moves to the background (TV turned off, Home pressed, input switch):
     * flushes the current position with a stop report so other devices immediately see the latest
     * watch point and closes the active server session (including Live TV tuners/transcodes),
     * while allowing reporting to restart if the user later returns to this screen and explicitly
     * unpauses.
     */
    fun reportBackgroundStopped(positionMs: Long, reportState: PlaybackReportState? = null) {
        val session = uiStateFlow.value.session ?: return
        if (session.isTrailer || session.isCinemaIntro) return
        if (session.playSessionId == stoppedPlaySessionId) return
        backgroundStoppedPlaySessionId = session.playSessionId
        reportStopped(positionMs, reportState)
    }

    fun reportStopped(positionMs: Long, reportState: PlaybackReportState? = null) {
        val session = uiStateFlow.value.session ?: return
        if (session.isTrailer || session.isCinemaIntro) return
        // Once per play session (e.g. a channel change while the previous one is still loading).
        if (session.playSessionId == stoppedPlaySessionId) return
        stoppedPlaySessionId = session.playSessionId
        val full = buildDefaultReportState(reportState)
        // Not viewModelScope: this is called from the screen's onDispose right before the
        // ViewModel is cleared, which would cancel the request before it is sent.
        playbackManager.reportStoppedDetached(session, positionMs.coerceAtLeast(0L) * TICKS_PER_MS, full)
        dispatchTraktScrobble(session, com.seerflix.tv.core.data.TraktAccount.ScrobbleAction.STOP, positionMs)
        lastTraktPaused = null
        invalidateDetailsCache()
    }

    private companion object {
        val traktScrobbleScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
        )
    }
}
