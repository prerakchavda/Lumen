package com.seerflix.tv.core.iptv

private const val FINISHED_FRACTION = 0.92f
private const val RESUME_LIMIT = 40
private const val HISTORY_LIMIT = 1000
private const val MIN_BOOKMARK_MS = 60_000L
private const val FIRST_RETRY_MS = 1_000L
private const val SECOND_RETRY_MS = 3_000L
private const val LAST_RETRY_MS = 7_000L
private val retryDelaysMs = longArrayOf(FIRST_RETRY_MS, SECOND_RETRY_MS, LAST_RETRY_MS)

/** A provider may send seasons out of order or leave gaps in the numbering. */
internal fun IptvSeriesDetail.orderedEpisodes(): List<IptvEpisode> =
    seasons.flatMap { episodesBySeason[it].orEmpty().sortedBy { ep -> ep.episodeNumber } }
        .distinctBy { it.id }

internal fun IptvEpisode.playable(series: IptvSeries) = IptvPlayable(
    kind = IptvSection.SERIES,
    id = id,
    title = series.name,
    subtitle = "S$season E$episodeNumber · $title",
    imageUrl = imageUrl ?: series.coverUrl,
    containerExtension = containerExtension,
    seriesId = series.seriesId
)

internal fun IptvPlayable.bookmark(position: Long, duration: Long, now: Long) = IptvResumeEntry(
    key = resumeKey, kind = kind.name, id = id, title = title, subtitle = subtitle,
    imageUrl = imageUrl, containerExtension = containerExtension, seriesId = seriesId,
    positionMs = position, durationMs = duration, updatedAtMs = now
)

internal data class IptvProgress(
    val resume: List<IptvResumeEntry>,
    val history: List<IptvResumeEntry>
) {
    private fun isStale(
        entry: IptvResumeEntry,
        previous: IptvResumeEntry?,
        completed: IptvResumeEntry?
    ) = (previous != null && previous.updatedAtMs > entry.updatedAtMs) ||
        (completed != null && completed.updatedAtMs >= entry.updatedAtMs)

    fun record(entry: IptvResumeEntry, next: IptvResumeEntry? = null, manual: Boolean? = null): IptvProgress {
        val previous = resume.firstOrNull { it.key == entry.key }
        val completed = history.firstOrNull { it.key == entry.key }
        if (manual == null && isStale(entry, previous, completed)) return this
        val saved = if (entry.durationMs > 0) entry else entry.copy(durationMs = previous?.durationMs ?: 0L)
        val finished = manual ?: (saved.durationMs > 0 && saved.progress >= FINISHED_FRACTION)
        val others = resume.filterNot { it.key == entry.key }
        val past = history.filterNot { it.key == entry.key }
        return when {
            manual == false -> copy(history = past)
            finished -> complete(saved, next, others, past)
            saved.positionMs < MIN_BOOKMARK_MS -> this
            else -> resumeAt(saved, others)
        }
    }

    private fun complete(
        entry: IptvResumeEntry,
        next: IptvResumeEntry?,
        others: List<IptvResumeEntry>,
        past: List<IptvResumeEntry>
    ): IptvProgress {
        // Never overwrite a real bookmark in the following episode.
        val upcoming = next?.takeIf { n ->
            entry.seriesId != null && n.seriesId == entry.seriesId &&
                others.none { it.seriesId == n.seriesId } && past.none { it.key == n.key }
        }
        return IptvProgress(
            (listOfNotNull(upcoming) + others).take(RESUME_LIMIT),
            (listOf(entry) + past).take(HISTORY_LIMIT)
        )
    }

    private fun resumeAt(saved: IptvResumeEntry, others: List<IptvResumeEntry>): IptvProgress {
        return copy(
            resume = (
                listOf(saved) + others.filterNot {
                    saved.seriesId != null && it.seriesId == saved.seriesId && it.positionMs == 0L
                }
                ).take(RESUME_LIMIT)
        )
    }
}

internal fun recoveryDelayMs(attempt: Int): Long? = retryDelaysMs.getOrNull(attempt)
