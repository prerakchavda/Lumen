package com.seerflix.tv.core.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.PinAttemptThrottle
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "More time": a parent's PIN on the time's-up screen gives a profile a few extra minutes past
 * its daily limit or bedtime ([UserProfile.watchTimeBonusUntilMs]).
 */
@Singleton
class WatchTimeGrantor @Inject constructor(
    private val authRepository: AuthRepository,
    private val pinThrottle: PinAttemptThrottle
) {
    sealed interface Result {
        data object Granted : Result
        data object WrongPin : Result
        data class LockedOut(val remainingMs: Long) : Result
    }

    /** Profiles whose PIN can grant time to [profileId]: unrestricted, PIN-protected, not itself. */
    private suspend fun parents(profileId: String): List<UserProfile> =
        authRepository.profilesFlow.first().filter { it.id != profileId && it.hasPin && !it.needsGuardianToEdit }

    suspend fun canGrant(profileId: String): Boolean = parents(profileId).isNotEmpty()

    suspend fun grant(profileId: String, pin: String, minutes: Int): Result {
        val parents = parents(profileId)
        val ids = parents.map { it.id }
        if (ids.isEmpty()) return Result.WrongPin
        val locked = pinThrottle.remainingLockoutMs(ids)
        if (locked > 0L) return Result.LockedOut(locked)
        val matched = parents.firstOrNull { authRepository.verifyProfilePin(it, pin) }
        if (matched == null) {
            val lockout = pinThrottle.recordFailure(ids)
            return if (lockout > 0L) Result.LockedOut(lockout) else Result.WrongPin
        }
        pinThrottle.recordSuccess(matched.id)
        val until = System.currentTimeMillis() + minutes * MS_PER_MINUTE
        authRepository.updateProfile(profileId) { it.copy(watchTimeBonusUntilMs = until) }
        return Result.Granted
    }

    companion object {
        val GRANT_CHOICES_MINUTES = listOf(15, 30)
    }
}
