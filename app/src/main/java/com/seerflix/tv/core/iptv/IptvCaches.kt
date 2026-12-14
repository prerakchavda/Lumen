package com.seerflix.tv.core.iptv

/** Each account/refresh gets new caches so late responses only write to the retired instance. */
internal class IptvCaches {
    val movies = IptvLru<IptvMovieDetail>(128)
    val series = IptvLru<IptvSeriesDetail>(32)
    val nowNext = ProgrammeCache(256, 120L, expireAtProgrammeEnd = true)
    val guide = ProgrammeCache(128, 15 * 60L)
    val archive = ProgrammeCache(16, 5 * 60L)
}

internal class IptvLru<T : Any>(private val limit: Int) {
    private val entries = LinkedHashMap<Long, T>(16, 0.75f, true)

    init { require(limit > 0) }

    @Synchronized operator fun get(id: Long): T? = entries[id]

    @Synchronized operator fun set(id: Long, value: T) {
        entries[id] = value
        if (entries.size > limit) entries.remove(entries.keys.first())
    }
}

internal class ProgrammeCache(
    limit: Int,
    private val ttlSec: Long,
    private val expireAtProgrammeEnd: Boolean = false
) {
    private data class Entry(val fetched: Long, val shows: List<IptvProgramme>)
    private val entries = IptvLru<Entry>(limit)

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
internal fun <T> Map<Long, T>.withIptvRow(id: Long, value: T, limit: Int = 128): Map<Long, T> {
    val rows = LinkedHashMap(this)
    rows.remove(id)
    rows[id] = value
    if (rows.size > limit) rows.remove(rows.keys.first())
    return rows
}
