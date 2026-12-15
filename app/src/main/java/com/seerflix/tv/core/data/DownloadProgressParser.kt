package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.DownloadProgressInfo
import com.seerflix.tv.core.model.HOURS_PER_DAY
import com.seerflix.tv.core.model.MINUTES_PER_HOUR
import com.seerflix.tv.core.model.SECONDS_PER_DAY
import com.seerflix.tv.core.model.SECONDS_PER_HOUR
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import com.seerflix.tv.core.network.SeerrDownloadStatusDto
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

object DownloadProgressParser {
    private const val COMPLETE_PERCENT = 100f
    private const val TIME_FIELDS = 3

    fun parse(
        downloads: List<SeerrDownloadStatusDto>,
        is4k: Boolean,
        now: Instant = Instant.now()
    ): DownloadProgressInfo? {
        if (downloads.isEmpty()) return null

        val primary = downloads.first()
        val totalSize = downloads.sumOf { it.size.coerceAtLeast(0L) }
        val totalLeft = downloads.sumOf { it.sizeLeft.coerceAtLeast(0L) }

        val percentage = if (totalSize > 0L) {
            (((totalSize - totalLeft).toDouble() / totalSize.toDouble()) * COMPLETE_PERCENT)
                .toFloat()
                .coerceIn(0f, COMPLETE_PERCENT)
        } else {
            0f
        }

        val etaText = formatEta(
            estimatedCompletionIso = primary.estimatedCompletionTime,
            rawTimeLeft = primary.timeLeft,
            now = now
        )

        return DownloadProgressInfo(
            is4k = is4k,
            status = primary.status ?: "downloading",
            title = primary.title,
            sizeBytes = totalSize,
            sizeLeftBytes = totalLeft,
            percentage = percentage,
            etaText = etaText,
            estimatedCompletionIso = primary.estimatedCompletionTime
        )
    }

    fun formatEta(
        estimatedCompletionIso: String?,
        rawTimeLeft: String?,
        now: Instant = Instant.now()
    ): String? {
        val target = estimatedCompletionIso?.takeIf { it.isNotBlank() }?.let { iso ->
            runCatching { Instant.parse(iso) }.recoverCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull()
        }
        val remaining = target?.let { Duration.between(now, it).seconds }?.takeIf { it > 0 }
            ?: rawTimeLeft?.let(::parseTimeLeftSeconds)?.takeIf { it > 0 }
        return remaining?.let(::formatSeconds)
    }

    internal fun parseTimeLeftSeconds(raw: String): Long? {
        // .NET TimeSpan uses [days.]hours:minutes:seconds[.fraction].
        val parts = raw.trim().split(":")
        if (parts.size != TIME_FIELDS) return null
        val head = parts.first()
        val days = head.substringBefore('.', "0").toLongOrNull()
        val hours = head.substringAfter('.').toLongOrNull()
        val minutes = parts[1].toLongOrNull()
        val seconds = parts.last().substringBefore('.').toLongOrNull()
        return when {
            days == null || hours == null -> null
            minutes == null || seconds == null -> null
            else -> days * SECONDS_PER_DAY + hours * SECONDS_PER_HOUR + minutes * SECONDS_PER_MINUTE + seconds
        }
    }

    private fun formatSeconds(totalSeconds: Long): String {
        val minutes = totalSeconds / SECONDS_PER_MINUTE
        val hours = minutes / MINUTES_PER_HOUR
        val remMinutes = minutes % MINUTES_PER_HOUR
        return when {
            totalSeconds < SECONDS_PER_MINUTE -> "< 1m left"
            hours >= HOURS_PER_DAY -> "~${hours / HOURS_PER_DAY}d ${hours % HOURS_PER_DAY}h left"
            hours > 0 -> if (remMinutes > 0) "~${hours}h ${remMinutes}m left" else "~${hours}h left"
            else -> "~${minutes}m left"
        }
    }
}
