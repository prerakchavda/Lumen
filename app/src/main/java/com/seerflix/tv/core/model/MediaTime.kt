package com.seerflix.tv.core.model

// Jellyfin reports time in 100 ns ticks. Media3 positions are in milliseconds.
internal const val TICKS_PER_MS = 10_000L
internal const val MICROS_PER_MS = 1_000L
internal const val MS_PER_SECOND = 1_000L
internal const val SECONDS_PER_MINUTE = 60L
internal const val MINUTES_PER_HOUR = 60
internal const val TICKS_PER_SECOND = TICKS_PER_MS * MS_PER_SECOND
internal const val MS_PER_MINUTE = MS_PER_SECOND * SECONDS_PER_MINUTE
internal const val SECONDS_PER_HOUR = SECONDS_PER_MINUTE * MINUTES_PER_HOUR
internal const val HOURS_PER_DAY = 24
internal const val SECONDS_PER_DAY = SECONDS_PER_HOUR * HOURS_PER_DAY
internal const val TICKS_PER_MINUTE = TICKS_PER_MS * MS_PER_MINUTE

internal fun formatPlaybackTime(ms: Long, padMinutes: Boolean): String {
    val total = (ms / MS_PER_SECOND).coerceAtLeast(0L)
    val hours = total / SECONDS_PER_HOUR
    val minutes = total / SECONDS_PER_MINUTE % MINUTES_PER_HOUR
    val seconds = total % SECONDS_PER_MINUTE
    return when {
        hours > 0 -> "%d:%02d:%02d".format(hours, minutes, seconds)
        padMinutes -> "%02d:%02d".format(minutes, seconds)
        else -> "%d:%02d".format(minutes, seconds)
    }
}
