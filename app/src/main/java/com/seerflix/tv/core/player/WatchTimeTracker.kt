package com.seerflix.tv.core.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * Counts playback time against a profile's daily limit / bedtime ([WatchTimeRules]) and saves it
 * on the profile about once a minute. One per player screen; call [flush] when it closes.
 */
class WatchTimeTracker(private val authRepository: AuthRepository) {
    // Not the view-model's scope: the last minute is also saved when the player closes.
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var profileId: String? = null
    private var limitMinutes: Int = 0
    private var bedtimeHour: Int = -1
    private var day: String = ""
    private var usedMs: Long = 0L

    /** Counted but not saved to the profile yet. */
    private var pendingMs: Long = 0L

    /** Parent-granted extra time: nothing blocks until then (epoch ms). */
    private var bonusUntilMs: Long = 0L

    /** The profile being counted (after [start]). */
    val currentProfileId: String?
        get() = profileId

    val hasRules: Boolean
        get() = profileId != null && WatchTimeRules.hasRules(limitMinutes, bedtimeHour)

    /** Minutes left today under the daily limit, or null without one. */
    val minutesLeftToday: Long?
        get() = if (limitMinutes > 0) {
            ((limitMinutes * MS_PER_MINUTE - usedMs).coerceAtLeast(0L) + MS_PER_MINUTE - 1) / MS_PER_MINUTE
        } else {
            null
        }

    /** The "ends in a few minutes" heads-up was given (once per [start] while time remains). */
    private var warned = false

    /**
     * Minutes left when it's time for the heads-up that watching is about to stop ([WARN_MINUTES]
     * or less), once; null otherwise.
     */
    @Synchronized
    fun takeEndingSoonWarning(now: LocalDateTime = LocalDateTime.now()): Long? {
        if (warned || !hasRules) return null
        val bonusLeftMs = bonusUntilMs - System.currentTimeMillis()
        val left = if (bonusLeftMs > 0L) {
            (bonusLeftMs + MS_PER_MINUTE - 1) / MS_PER_MINUTE
        } else {
            WatchTimeRules.minutesUntilBlock(limitMinutes, bedtimeHour, usedMs, now) ?: return null
        }
        if (left !in 1..WARN_MINUTES) return null
        warned = true
        return left
    }

    /** Reads [profile]'s rules and today's total. Returns why it can't watch now, or null. */
    @Synchronized
    fun start(profile: UserProfile, now: LocalDateTime = LocalDateTime.now()): WatchTimeRules.Block? {
        if (profileId != profile.id) {
            flush()
            profileId = profile.id
            warned = false
        }
        limitMinutes = profile.dailyWatchLimitMinutes
        bedtimeHour = profile.bedtimeHour
        if (profile.watchTimeBonusUntilMs != bonusUntilMs) {
            // New extra time from a parent: warn again before it runs out.
            bonusUntilMs = profile.watchTimeBonusUntilMs
            warned = false
        }
        day = WatchTimeRules.dayKey(now)
        // What is stored, plus what was counted here since the last save.
        usedMs = WatchTimeRules.usedTodayMs(profile, now) + pendingMs
        return blockNow(now)
    }

    /** [elapsedMs] more playback. Returns why playback must stop now, or null. */
    @Synchronized
    fun add(elapsedMs: Long, now: LocalDateTime = LocalDateTime.now()): WatchTimeRules.Block? {
        if (!hasRules) return null
        val today = WatchTimeRules.dayKey(now)
        if (today != day) {
            // Past midnight: today's count starts over.
            flush()
            day = today
            usedMs = 0L
        }
        if (elapsedMs > 0L) {
            usedMs += elapsedMs
            pendingMs += elapsedMs
        }
        val block = blockNow(now)
        if (pendingMs >= MS_PER_MINUTE || block != null) flush()
        return block
    }

    private fun blockNow(now: LocalDateTime): WatchTimeRules.Block? =
        if (System.currentTimeMillis() < bonusUntilMs) {
            null
        } else {
            WatchTimeRules.block(limitMinutes, bedtimeHour, usedMs, now)
        }

    @Synchronized
    fun flush() {
        val id = profileId ?: return
        val pending = pendingMs
        if (pending <= 0L) return
        pendingMs = 0L
        // Counted on [day]: time from before midnight isn't charged to the next day.
        val countedDay = day.ifBlank { WatchTimeRules.dayKey(LocalDateTime.now()) }
        saveScope.launch {
            runCatching {
                authRepository.updateProfile(id) { WatchTimeRules.withWatchTime(it, pending, countedDay) }
            }
        }
    }

    companion object {
        /** How often the players report time while playing. */
        const val TICK_MS = 15_000L

        /** The heads-up comes this many minutes before watching stops. */
        const val WARN_MINUTES = 5L

        fun message(block: WatchTimeRules.Block, strings: UiStrings): String = when (block) {
            WatchTimeRules.Block.BEDTIME ->
                strings.watchBedtimeReached.format(WatchTimeRules.formatHour(WatchTimeRules.BEDTIME_END_HOUR))
            WatchTimeRules.Block.DAILY_LIMIT -> strings.watchLimitReached
        }
    }
}
