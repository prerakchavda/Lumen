package com.seerflix.tv.core.iptv

import com.seerflix.tv.core.data.BoundedCache
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE

private const val CATEGORY_CAPACITY = 12
private const val MOVIE_CAPACITY = 128
private const val SERIES_CAPACITY = 32
private const val NOW_NEXT_CHANNELS = 256
private const val NOW_NEXT_TTL_SEC = 120L
private const val GUIDE_CHANNELS = 128
private const val GUIDE_TTL_SEC = 15 * SECONDS_PER_MINUTE
private const val ARCHIVE_CHANNELS = 16
private const val ARCHIVE_TTL_SEC = 5 * SECONDS_PER_MINUTE

/** Each account/refresh gets new caches so late responses only write to the retired instance. */
internal class IptvCaches {
    val channelCategories = BoundedCache<String, List<IptvChannel>>(CATEGORY_CAPACITY)
    val movieCategories = BoundedCache<String, List<IptvMovie>>(CATEGORY_CAPACITY)
    val seriesCategories = BoundedCache<String, List<IptvSeries>>(CATEGORY_CAPACITY)
    val movies = BoundedCache<Long, IptvMovieDetail>(MOVIE_CAPACITY)
    val series = BoundedCache<Long, IptvSeriesDetail>(SERIES_CAPACITY)
    val nowNext = ProgrammeCache(NOW_NEXT_CHANNELS, NOW_NEXT_TTL_SEC, expireAtProgrammeEnd = true)
    val guide = ProgrammeCache(GUIDE_CHANNELS, GUIDE_TTL_SEC)
    val archive = ProgrammeCache(ARCHIVE_CHANNELS, ARCHIVE_TTL_SEC)
}

internal class ProgrammeCache(
    limit: Int,
    private val ttlSec: Long,
    private val expireAtProgrammeEnd: Boolean = false
) {
    private data class Entry(val fetched: Long, val shows: List<IptvProgramme>)
    private val entries = BoundedCache<Long, Entry>(limit)

    fun put(id: Long, now: Long, shows: List<IptvProgramme>) {
        entries[id] = Entry(now, shows)
    }

    fun fresh(id: Long, now: Long): List<IptvProgramme>? {
        val entry = entries[id] ?: return null
        val fresh = now - entry.fetched in 0L until ttlSec
        val ended = expireAtProgrammeEnd && (entry.shows.firstOrNull()?.endEpochSec ?: Long.MAX_VALUE) <= now
        return entry.shows.takeIf { fresh && !ended }
    }
}

// ViewModels also hold references to rows. Keep those snapshots bounded independently.
internal fun <K, T> Map<K, T>.withIptvRow(id: K, value: T, limit: Int = 128): Map<K, T> {
    val rows = LinkedHashMap(this)
    rows.remove(id)
    rows[id] = value
    if (rows.size > limit) rows.remove(rows.keys.first())
    return rows
}
