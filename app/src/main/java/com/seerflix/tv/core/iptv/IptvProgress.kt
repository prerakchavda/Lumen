package com.seerflix.tv.core.iptv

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
        val finished = manual ?: (saved.durationMs > 0 && saved.progress >= 0.92f)
        val others = resume.filterNot { it.key == entry.key }
        val past = history.filterNot { it.key == entry.key }
        if (manual == false) return copy(history = past)
        if (finished) {
            // Never overwrite a real bookmark in the following episode.
            val upcoming = next?.takeIf { n ->
                entry.seriesId != null && n.seriesId == entry.seriesId &&
                    others.none { it.seriesId == n.seriesId } && past.none { it.key == n.key }
            }
            return IptvProgress((listOfNotNull(upcoming) + others).take(40), (listOf(saved) + past).take(1000))
        }
        // A transient failure during startup must not erase a saved position or Next Up.
        if (saved.positionMs < 60_000L) return this
        return copy(
            resume = (
                listOf(saved) + others.filterNot {
                    saved.seriesId != null && it.seriesId == saved.seriesId && it.positionMs == 0L
                }
                ).take(40)
        )
    }
}

internal fun recoveryDelayMs(attempt: Int): Long? = when (attempt) {
    0 -> 1000L
    1 -> 3000L
    2 -> 7000L
    else -> null
}
