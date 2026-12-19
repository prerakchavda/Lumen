package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.player.WatchTimeGrantor
import com.seerflix.tv.core.player.WatchTimeTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Enforces the playing profile's daily watch-time limit and bedtime inside the player. */
internal class PlayerWatchTimeCoordinator(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<PlayerUiState>,
    authRepository: AuthRepository,
    private val grantor: WatchTimeGrantor,
    private val strings: () -> UiStrings,
    private val showFeedback: (message: String, durationMs: Long) -> Unit
) {
    private val tracker = WatchTimeTracker(authRepository)

    /**
     * Reads [profile]'s watch-time limit and bedtime. True when it can't watch right now; the
     * player then shows why instead of playing.
     */
    fun blocksPlayback(profile: UserProfile, announceTimeLeft: Boolean): Boolean {
        val block = tracker.start(profile)
        if (block != null) {
            showBlock(block)
            return true
        }
        if (uiStateFlow.value.watchTimeBlocked) uiStateFlow.update { it.copy(watchTimeBlocked = false) }
        val left = tracker.minutesLeftToday
        if (announceTimeLeft && left != null) {
            val remaining = WatchTimeRules.formatDuration(left, strings())
            showFeedback(strings().watchTimeLeftToday.format(remaining), LIMIT_INFO_MS)
        }
        return false
    }

    /** [elapsedMs] more of playback (from the player while it plays); stops once time is up. */
    fun add(elapsedMs: Long) {
        val block = tracker.add(elapsedMs)
        if (block != null) {
            if (!uiStateFlow.value.watchTimeBlocked) showBlock(block)
            return
        }
        tracker.takeEndingSoonWarning()?.let { left ->
            val remaining = WatchTimeRules.formatDuration(left, strings())
            showFeedback(strings().watchTimeEndingSoon.format(remaining), LIMIT_WARNING_MS)
        }
    }

    /** A parent's PIN on the time's-up screen: [minutes] more for the profile that is blocked. */
    suspend fun grant(pin: String, minutes: Int): WatchTimeGrantor.Result {
        val profileId = tracker.currentProfileId ?: return WatchTimeGrantor.Result.WrongPin
        return grantor.grant(profileId, pin, minutes)
    }

    fun flush() = tracker.flush()

    private fun showBlock(block: WatchTimeRules.Block) {
        uiStateFlow.update {
            it.copy(
                autoplayCancelled = true,
                isLoading = false,
                errorMessage = WatchTimeTracker.message(block, strings()),
                watchTimeBlocked = true
            )
        }
        val profileId = tracker.currentProfileId ?: return
        scope.launch {
            val canGrant = runCatching { grantor.canGrant(profileId) }.getOrDefault(false)
            uiStateFlow.update { it.copy(watchTimeCanGrant = canGrant) }
        }
    }

    private companion object {
        const val LIMIT_INFO_MS = 6_000L
        const val LIMIT_WARNING_MS = 8_000L
    }
}
