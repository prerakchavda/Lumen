package com.seerflix.tv.core.model

import com.seerflix.tv.core.i18n.UiStrings
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * A profile's daily watch-time limit and bedtime ([UserProfile.dailyWatchLimitMinutes],
 * [UserProfile.bedtimeHour]). Time is counted while the player is actually playing, per local day.
 */
object WatchTimeRules {
    /** Bedtime lasts until this hour (local time) the next morning. */
    const val BEDTIME_END_HOUR = 6

    /** Automatic night mode ([UserProfile.nightModeAuto]) runs from this hour... */
    const val NIGHT_MODE_START_HOUR = 22

    /** ...until this one. */
    const val NIGHT_MODE_END_HOUR = 7

    fun isNightModeHour(now: LocalDateTime): Boolean =
        now.hour >= NIGHT_MODE_START_HOUR || now.hour < NIGHT_MODE_END_HOUR

    private const val HALF_HOUR_MINUTES = MINUTES_PER_HOUR / 2
    private const val MAX_LIMIT_HOURS = 3
    private const val EARLIEST_BEDTIME = 19
    private const val LATEST_BEDTIME = 22

    /** Choices offered in the profile settings (0 = no limit). */
    val LIMIT_CHOICES_MINUTES = (0..2 * MINUTES_PER_HOUR step HALF_HOUR_MINUTES).toList() +
        (MAX_LIMIT_HOURS * MINUTES_PER_HOUR)

    /** Choices offered in the profile settings (-1 = no bedtime). */
    val BEDTIME_CHOICES = listOf(-1) + (EARLIEST_BEDTIME..LATEST_BEDTIME)

    enum class Block { DAILY_LIMIT, BEDTIME }

    fun dayKey(now: LocalDateTime): String = now.toLocalDate().toString()

    fun hasRules(limitMinutes: Int, bedtimeHour: Int): Boolean =
        limitMinutes > 0 || bedtimeHour in 0 until HOURS_PER_DAY

    fun hasRules(profile: UserProfile): Boolean = hasRules(profile.dailyWatchLimitMinutes, profile.bedtimeHour)

    /** Time watched on [now]'s day (0 when what is stored belongs to an earlier day). */
    fun usedTodayMs(profile: UserProfile, now: LocalDateTime): Long =
        if (profile.watchTimeDay == dayKey(now)) profile.watchTimeTodayMs.coerceAtLeast(0L) else 0L

    fun isBedtime(bedtimeHour: Int, now: LocalDateTime): Boolean {
        if (bedtimeHour !in 0 until HOURS_PER_DAY) return false
        val hour = now.hour
        return if (bedtimeHour >= BEDTIME_END_HOUR) {
            hour >= bedtimeHour || hour < BEDTIME_END_HOUR
        } else {
            hour in bedtimeHour until BEDTIME_END_HOUR
        }
    }

    /** Why watching isn't allowed right now, or null when it is. */
    fun block(limitMinutes: Int, bedtimeHour: Int, usedTodayMs: Long, now: LocalDateTime): Block? = when {
        isBedtime(bedtimeHour, now) -> Block.BEDTIME
        limitMinutes > 0 && usedTodayMs >= limitMinutes * MS_PER_MINUTE -> Block.DAILY_LIMIT
        else -> null
    }

    fun block(profile: UserProfile, now: LocalDateTime): Block? =
        if (System.currentTimeMillis() < profile.watchTimeBonusUntilMs) {
            null
        } else {
            block(profile.dailyWatchLimitMinutes, profile.bedtimeHour, usedTodayMs(profile, now), now)
        }

    /** [profile] with [addMs] more watched on [now]'s day (an earlier day's total starts over). */
    fun withWatchTime(profile: UserProfile, addMs: Long, now: LocalDateTime): UserProfile =
        withWatchTime(profile, addMs, dayKey(now))

    /**
     * [profile] with [addMs] more watched on [day] (yyyy-MM-dd). A later day than the stored one
     * starts over; time for a day before the stored one (saved late, after midnight) is dropped.
     */
    fun withWatchTime(profile: UserProfile, addMs: Long, day: String): UserProfile = when {
        profile.watchTimeDay == day ->
            profile.copy(watchTimeTodayMs = profile.watchTimeTodayMs.coerceAtLeast(0L) + addMs.coerceAtLeast(0L))
        profile.watchTimeDay.isBlank() || day > profile.watchTimeDay ->
            profile.copy(watchTimeDay = day, watchTimeTodayMs = addMs.coerceAtLeast(0L))
        else -> profile
    }

    /**
     * Minutes until watching stops (the daily limit runs out or bedtime starts, whichever is
     * first), rounded up; null when neither applies today.
     */
    fun minutesUntilBlock(limitMinutes: Int, bedtimeHour: Int, usedTodayMs: Long, now: LocalDateTime): Long? {
        val byLimit = if (limitMinutes > 0) {
            ((limitMinutes * MS_PER_MINUTE - usedTodayMs).coerceAtLeast(0L) + MS_PER_MINUTE - 1) / MS_PER_MINUTE
        } else {
            null
        }
        val byBedtime = if (bedtimeHour in BEDTIME_END_HOUR until HOURS_PER_DAY && !isBedtime(bedtimeHour, now)) {
            val bedtime = now.toLocalDate().atTime(bedtimeHour, 0)
            java.time.Duration.between(now, bedtime).toMinutes().takeIf { it >= 0 }?.plus(1)
        } else {
            null
        }
        return listOfNotNull(byLimit, byBedtime).minOrNull()
    }

    /** Minutes left today under the daily limit, or null without one. */
    fun minutesLeftToday(profile: UserProfile, now: LocalDateTime): Long? {
        if (profile.dailyWatchLimitMinutes <= 0) return null
        val leftMs = profile.dailyWatchLimitMinutes * MS_PER_MINUTE - usedTodayMs(profile, now)
        return (leftMs.coerceAtLeast(0L) + MS_PER_MINUTE - 1) / MS_PER_MINUTE
    }

    /** "45 min", "1 h", "1.5 h", "2 h 15 min" in [strings]' language. */
    fun formatDuration(minutes: Long, strings: UiStrings): String {
        val hours = minutes / MINUTES_PER_HOUR
        val rest = minutes % MINUTES_PER_HOUR
        return when {
            hours == 0L -> strings.watchMinutesShort.format(rest.toInt())
            rest == 0L -> strings.watchHoursShort.format(hours.toString())
            rest == HALF_HOUR_MINUTES.toLong() -> strings.watchHoursShort.format(
                String.format(
                    Locale.forLanguageTag(strings.languageCode),
                    "%.1f",
                    minutes / MINUTES_PER_HOUR.toDouble()
                )
            )
            else -> strings.watchHoursShort.format(hours.toString()) +
                " " + strings.watchMinutesShort.format(rest.toInt())
        }
    }

    /** "8:00 PM" / "20:00" for [hour] in the device's locale. */
    fun formatHour(hour: Int, locale: Locale = Locale.getDefault()): String =
        LocalTime.of(
            hour.coerceIn(0, HOURS_PER_DAY - 1),
            0
        ).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
}
