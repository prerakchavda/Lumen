package com.seerflix.tv.core.iptv

import com.seerflix.tv.core.data.BoundedCache

/** Each account/refresh gets new caches so late responses only write to the retired instance. */
internal class IptvCaches {
    val categories = BoundedCache<String, Any>(12)
    val movies = BoundedCache<Long, IptvMovieDetail>(128)
    val series = BoundedCache<Long, IptvSeriesDetail>(32)
    val nowNext = ProgrammeCache(256, 120L, expireAtProgrammeEnd = true)
    val guide = ProgrammeCache(128, 15 * 60L)
    val archive = ProgrammeCache(16, 5 * 60L)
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
        if (now - entry.fetched !in 0L until ttlSec) return null
        if (expireAtProgrammeEnd && (entry.shows.firstOrNull()?.endEpochSec ?: Long.MAX_VALUE) <= now) return null
        return entry.shows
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
