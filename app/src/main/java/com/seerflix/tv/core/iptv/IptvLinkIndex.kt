package com.seerflix.tv.core.iptv

/**
 * Looks up the provider's copies of a TMDB title in a full movie / show list: by the TMDB id the
 * panel sends, else by normalised title and year. Built once per list (tens of thousands of items).
 */
internal class IptvLinkIndex<T>(
    val source: List<T>,
    private val tmdbOf: (T) -> Int?,
    keysOf: (T) -> List<Pair<String, Int?>>
) {
    private val byTmdb: Map<Int, List<T>> = source
        .mapNotNull { item -> tmdbOf(item)?.let { it to item } }
        .groupBy({ it.first }, { it.second })

    /** Normalised title -> items with that title and the year their name carries (if any). */
    private val byTitle: Map<String, List<Pair<T, Int?>>> by lazy {
        val map = HashMap<String, MutableList<Pair<T, Int?>>>()
        for (item in source) {
            if (tmdbOf(item) != null) continue // Has its own id: matched by id only.
            for ((key, year) in keysOf(item)) map.getOrPut(key) { ArrayList(1) }.add(item to year)
        }
        map
    }

    /**
     * Copies of the title. With [requireYear], a copy whose name has no year never matches by title;
     * otherwise it does when no copy with a year matched.
     */
    fun find(tmdbId: Int?, titles: List<String>, year: Int?, requireYear: Boolean): List<T> {
        tmdbId?.let { id -> byTmdb[id]?.let { return it } }
        val keys = titles.map { IptvTitles.normalize(it) }.filter { it.isNotEmpty() }.distinct()
        val candidates = keys.flatMap { byTitle[it].orEmpty() }.distinctBy { it.first }
        if (candidates.isEmpty()) return emptyList()
        if (year != null) {
            val dated = candidates.filter { (_, y) -> y != null && kotlin.math.abs(y - year) <= 1 }
            if (dated.isNotEmpty()) return dated.map { it.first }
            // A copy dated to another year is another film / show.
        }
        if (requireYear) return emptyList()
        return candidates.filter { it.second == null }.map { it.first }
    }

    companion object {
        /** Index keys for a provider name: its title (and the title with a trailing number kept). */
        fun keysOf(name: String, knownYear: Int?): List<Pair<String, Int?>> {
            val p = IptvTitles.parse(name)
            val main = IptvTitles.normalize(p.title) to (p.year ?: knownYear)
            if (!p.yearMayBeTitle || p.year == null) return listOf(main)
            return listOf(main, IptvTitles.normalize("${p.title} ${p.year}") to knownYear)
        }
    }
}
