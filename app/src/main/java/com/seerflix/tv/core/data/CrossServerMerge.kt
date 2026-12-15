package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.ServerScopedId
import com.seerflix.tv.core.network.CrossServerLinks
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinUserDataDto
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Pure rules for showing several Jellyfin servers as one library.
 *
 * Everything here takes its inputs as "one list per server, home server first" and works on ids
 * that are already server scoped, so two servers can never be confused with each other.
 *
 *  - A movie or series that is on several servers is shown once. Titles are matched by provider id:
 *    TMDB, then IMDb, then TVDB. The copy from the earliest server in the list (the home server
 *    when it has one) is the one that is shown and played first; the others are remembered as
 *    alternates ([CrossServerLinks]).
 *  - Episodes are matched by season and episode number once their series are matched, so a series
 *    that is on two servers gets the union of both servers' episodes.
 *  - Resume position and played state come from whichever copy was played most recently.
 */
internal object CrossServerMerge {

    /** One title after merging: [item] is what is shown, [copies] every copy (shown copy first). */
    data class Merged(val item: JellyfinItemDto, val copies: List<JellyfinItemDto>)

    data class MergedLibrary(val items: List<JellyfinItemDto>, val links: CrossServerLinks)

    enum class Order {
        /** Server order: the home server's items first, then what only the others have. */
        SERVER,

        /** Most recently played first (Continue Watching). */
        LAST_PLAYED,

        /** Most recently added first (Latest). */
        DATE_CREATED,

        /**
         * Round robin by each server's own rank (Next Up: unplayed episodes carry no play date to
         * sort on, so the home list would otherwise fill the whole row before any other server's).
         */
        INTERLEAVE
    }

    private fun isMovie(dto: JellyfinItemDto) = dto.type.equals("Movie", ignoreCase = true)
    private fun isSeries(dto: JellyfinItemDto) = dto.type.equals("Series", ignoreCase = true)
    private fun isEpisode(dto: JellyfinItemDto) = dto.type.equals("Episode", ignoreCase = true)

    private fun providerId(dto: JellyfinItemDto, name: String): String? =
        (dto.providerIds[name] ?: dto.providerIds.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value)
            ?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "0" }

    /**
     * Match keys of a movie / series in priority order (TMDB, IMDb, TVDB). Movies and series never
     * match each other. Anything else (episodes, box sets, ...) has no keys.
     */
    fun providerKeys(dto: JellyfinItemDto): List<String> {
        val kind = when {
            isMovie(dto) -> "m"
            isSeries(dto) -> "s"
            else -> return emptyList()
        }
        return buildList(3) {
            providerId(dto, "Tmdb")?.let { add("$kind:tmdb:$it") }
            providerId(dto, "Imdb")?.let { add("$kind:imdb:$it") }
            providerId(dto, "Tvdb")?.let { add("$kind:tvdb:$it") }
        }
    }

    fun parseDateMs(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return runCatching { Instant.parse(iso).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }
            .getOrNull()
    }

    private fun hasProgress(data: JellyfinUserDataDto?): Boolean =
        data != null && (data.played || data.playbackPositionTicks > 0L || !data.lastPlayedDate.isNullOrBlank())

    /**
     * The watch state for a title given each copy's (first = shown copy): the copy that was played
     * most recently wins; with no play date anywhere the shown copy's own state is kept. A favourite
     * on any server makes the title a favourite.
     */
    fun mergeUserData(copies: List<JellyfinUserDataDto?>): JellyfinUserDataDto? {
        val primary = copies.firstOrNull()
        if (copies.size <= 1) return primary
        var best: JellyfinUserDataDto? = primary
        var bestMs = if (hasProgress(
                primary
            )
        ) {
            parseDateMs(primary?.lastPlayedDate) ?: Long.MIN_VALUE
        } else {
            Long.MIN_VALUE
        }
        var bestHasProgress = hasProgress(primary)
        for (i in 1 until copies.size) {
            val candidate = copies[i]
            if (!hasProgress(candidate)) continue
            val ms = parseDateMs(candidate?.lastPlayedDate) ?: Long.MIN_VALUE
            if (!bestHasProgress || ms > bestMs) {
                best = candidate
                bestMs = ms
                bestHasProgress = true
            }
        }
        val favorite = copies.any { it?.isFavorite == true }
        return when {
            best == null -> if (favorite) JellyfinUserDataDto(isFavorite = true) else null
            best.isFavorite == favorite -> best
            else -> best.copy(isFavorite = favorite)
        }
    }

    private fun lastPlayedMs(dto: JellyfinItemDto): Long = parseDateMs(dto.userData?.lastPlayedDate) ?: Long.MIN_VALUE

    private fun withMergedUserData(copies: List<JellyfinItemDto>): JellyfinItemDto {
        val primary = copies.first()
        if (copies.size == 1) return primary
        val merged = mergeUserData(copies.map { it.userData })
        return if (merged === primary.userData) primary else primary.copy(userData = merged)
    }

    /**
     * Merges whole libraries (movies and series): the result lists every title once and records
     * which items are copies of each other.
     */
    fun mergeLibrary(perServer: List<List<JellyfinItemDto>>): MergedLibrary {
        val groups = groupTitles(perServer, CrossServerLinks.EMPTY)
        val primaryOf = HashMap<String, String>()
        val copies = HashMap<String, List<String>>()
        val items = ArrayList<JellyfinItemDto>(groups.size)
        for (group in groups) {
            items += withMergedUserData(group)
            if (group.size > 1) {
                val primaryId = group.first().id
                copies[primaryId] = group.map { it.id }
                for (i in 1 until group.size) primaryOf[group[i].id] = primaryId
            }
        }
        return MergedLibrary(items, CrossServerLinks(primaryOf, copies))
    }

    /**
     * Merges any item lists (rows, search results, Continue Watching...). Movies and series are
     * matched through [links] and their provider ids; episodes through their (linked) series plus
     * season / episode number. Anything else is kept as is.
     */
    fun mergeLists(
        perServer: List<List<JellyfinItemDto>>,
        links: CrossServerLinks = CrossServerLinks.EMPTY,
        order: Order = Order.SERVER
    ): List<Merged> {
        val nonEmpty = perServer.count { it.isNotEmpty() }
        val merged = if (nonEmpty <= 1) {
            // One server answered: nothing to match, keep its list exactly as it came.
            perServer.firstOrNull { it.isNotEmpty() }.orEmpty().map { Merged(it, listOf(it)) }
        } else {
            groupTitles(perServer, links).map { Merged(withMergedUserData(it), it) }
        }
        return when (order) {
            Order.SERVER -> merged
            // sortedBy is stable: items without a date keep their place at the end.
            Order.LAST_PLAYED -> if (nonEmpty <= 1) merged else merged.sortedByDescending { lastPlayedMs(it.item) }
            Order.DATE_CREATED -> if (nonEmpty <= 1) {
                merged
            } else {
                merged.sortedByDescending { m ->
                    m.copies.maxOf { parseDateMs(it.dateCreated) ?: Long.MIN_VALUE }
                }
            }
            Order.INTERLEAVE -> if (nonEmpty <= 1) {
                merged
            } else {
                val rank = HashMap<String, Int>()
                perServer.forEach { items -> items.forEachIndexed { i, dto -> rank.putIfAbsent(dto.id, i) } }
                // A title on several servers takes its best rank; ties keep server order (stable sort).
                merged.sortedBy { m -> m.copies.minOf { rank[it.id] ?: Int.MAX_VALUE } }
            }
        }
    }

    fun mergeItems(
        perServer: List<List<JellyfinItemDto>>,
        links: CrossServerLinks = CrossServerLinks.EMPTY,
        order: Order = Order.SERVER
    ): List<JellyfinItemDto> = mergeLists(perServer, links, order).map { it.item }

    /** Groups copies of the same title; each group is in server order, groups in first-seen order. */
    private fun groupTitles(
        perServer: List<List<JellyfinItemDto>>,
        links: CrossServerLinks
    ): List<List<JellyfinItemDto>> {
        val groups = ArrayList<MutableList<JellyfinItemDto>>()
        val groupServers = ArrayList<MutableSet<Int>>()
        val byKey = HashMap<String, Int>()

        perServer.forEachIndexed { serverIdx, items ->
            for (dto in items) {
                val keys = matchKeys(dto, links)
                // A title matches an earlier one from a *different* server only: two entries on the
                // same server (say a 4K and an HD library) stay separate, as they always have.
                val hit = keys.firstNotNullOfOrNull { key ->
                    byKey[key]?.takeIf { serverIdx !in groupServers[it] }
                }
                if (hit != null) {
                    groups[hit] += dto
                    groupServers[hit] += serverIdx
                    keys.forEach { byKey.putIfAbsent(it, hit) }
                } else {
                    val idx = groups.size
                    groups += mutableListOf(dto)
                    groupServers += mutableSetOf(serverIdx)
                    keys.forEach { byKey.putIfAbsent(it, idx) }
                }
            }
        }
        return groups
    }

    private fun matchKeys(dto: JellyfinItemDto, links: CrossServerLinks): List<String> = when {
        isEpisode(dto) -> {
            val series = dto.seriesId
            val season = dto.parentIndexNumber
            val episode = dto.indexNumber
            if (series.isNullOrBlank() || season == null || episode == null) {
                emptyList()
            } else {
                listOf("e:${links.canonical(series)}:$season:$episode")
            }
        }
        isMovie(dto) || isSeries(dto) -> buildList {
            // Known link from the library index first, then the provider ids themselves (covers
            // titles the index hasn't caught up with yet).
            add("id:${links.canonical(dto.id)}")
            addAll(providerKeys(dto))
        }
        else -> emptyList()
    }

    /**
     * Episodes of one series from each server that has it, merged by season / episode number and
     * sorted. An episode missing on the first server is filled in from the next one that has it.
     */
    fun mergeEpisodes(perServer: List<List<JellyfinItemDto>>): List<Merged> {
        val groups = LinkedHashMap<String, MutableList<JellyfinItemDto>>()
        perServer.forEachIndexed { serverIdx, episodes ->
            val seenHere = HashSet<String>()
            for (ep in episodes) {
                val season = ep.parentIndexNumber
                val number = ep.indexNumber
                // Unnumbered episodes can't be matched; a second file for the same number on the
                // same server (a multi-version episode) stays its own entry.
                val key = if (season != null && number != null && seenHere.add("$season:$number")) {
                    "$season:$number"
                } else {
                    "u:$serverIdx:${ep.id}"
                }
                groups.getOrPut(key) { mutableListOf() } += ep
            }
        }
        return groups.values
            .map { Merged(withMergedUserData(it), it) }
            .sortedWith(
                compareBy({ it.item.parentIndexNumber ?: Int.MAX_VALUE }, { it.item.indexNumber ?: Int.MAX_VALUE })
            )
    }

    /** Seasons of one series from each server, merged by season number (first server's wins). */
    fun mergeSeasons(perServer: List<List<JellyfinItemDto>>): List<Merged> {
        val groups = LinkedHashMap<String, MutableList<JellyfinItemDto>>()
        perServer.forEachIndexed { serverIdx, seasons ->
            val seenHere = HashSet<Int>()
            for (season in seasons) {
                val number = season.indexNumber
                val key = if (number != null && seenHere.add(number)) "n:$number" else "u:$serverIdx:${season.id}"
                groups.getOrPut(key) { mutableListOf() } += season
            }
        }
        return groups.values.map { copies ->
            val primary = copies.first()
            // The episode count on the card is the most any one server has for that season.
            val count = copies.mapNotNull { it.childCount }.maxOrNull()
            Merged(
                if (count != null && count != primary.childCount) primary.copy(childCount = count) else primary,
                copies
            )
        }.sortedBy { it.item.indexNumber ?: Int.MAX_VALUE }
    }

    /**
     * Order of two items for a library grid sorted server-side by [sortBy] (Jellyfin's `SortBy`),
     * used to interleave pages from several servers. Only the leading sort field matters here; the
     * servers already sorted their own pages.
     */
    fun browseComparator(sortBy: String, descending: Boolean): Comparator<JellyfinItemDto>? {
        val base: Comparator<JellyfinItemDto> = when (sortBy.substringBefore(',').trim().lowercase()) {
            "sortname" -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.sortName ?: it.name }
            "datecreated" -> compareBy { parseDateMs(it.dateCreated) ?: Long.MIN_VALUE }
            "premieredate" -> compareBy {
                parseDateMs(it.premiereDate) ?: it.productionYear?.let { year -> (year - 1970L) * YEAR_MS }
                    ?: Long.MIN_VALUE
            }
            "communityrating" -> compareBy { it.communityRating ?: Double.NEGATIVE_INFINITY }
            // Random (or anything unknown): no meaningful order, the caller alternates servers.
            else -> return null
        }
        return if (descending) base.reversed() else base
    }

    /**
     * Deduplicates Next Up episodes against in-progress Resume items across all connected servers:
     * any Next Up episode whose exact item OR parent series already appears in [resumeItems] is
     * dropped so a show never shows up twice in Continue Watching / Next Up.
     */
    fun dedupeNextUpAgainstResume(
        resumeItems: List<JellyfinItemDto>,
        nextUpItems: List<JellyfinItemDto>,
        links: CrossServerLinks = CrossServerLinks.EMPTY
    ): List<JellyfinItemDto> {
        if (nextUpItems.isEmpty()) return emptyList()
        val resumeItemKeys = HashSet<String>(resumeItems.size * 2)
        val resumeSeriesKeys = HashSet<String>(resumeItems.size)
        for (dto in resumeItems) {
            resumeItemKeys += "id:${links.canonical(dto.id)}"
            matchKeys(dto, links).forEach { resumeItemKeys += it }
            dto.seriesId?.takeIf { it.isNotBlank() }?.let { sid ->
                resumeSeriesKeys += links.canonical(sid)
            }
            if (isSeries(dto)) {
                resumeSeriesKeys += links.canonical(dto.id)
            }
        }
        val seenSeries = HashSet<String>(nextUpItems.size)
        return nextUpItems.filter { candidate ->
            val idKey = "id:${links.canonical(candidate.id)}"
            if (idKey in resumeItemKeys) return@filter false
            if (matchKeys(candidate, links).any { it in resumeItemKeys }) return@filter false
            val canonicalSeries = candidate.seriesId?.takeIf { it.isNotBlank() }?.let { links.canonical(it) }
            if (canonicalSeries != null) {
                if (canonicalSeries in resumeSeriesKeys) return@filter false
                if (!seenSeries.add(canonicalSeries)) return@filter false
            }
            true
        }
    }

    /**
     * Collapses multiple in-progress episodes of the same series in [resumeItems] down to a single
     * entry (the most recently played episode, breaking ties by further season/episode order).
     *
     * Jellyfin's `/Items/Resume` returns every episode with a non-zero position — when two devices
     * leave different episodes of the same show unfinished, this keeps only the latest one instead
     * of showing duplicate cards for the same series.
     */
    fun dedupeResumeBySeries(
        resumeItems: List<JellyfinItemDto>,
        links: CrossServerLinks = CrossServerLinks.EMPTY
    ): List<JellyfinItemDto> {
        if (resumeItems.size <= 1) return resumeItems
        val bestBySeries = HashMap<String, JellyfinItemDto>(resumeItems.size)
        for (dto in resumeItems) {
            if (!isEpisode(dto)) continue
            val canonicalSeries = dto.seriesId?.takeIf { it.isNotBlank() }?.let { links.canonical(it) } ?: continue
            val existing = bestBySeries[canonicalSeries]
            if (existing == null || isMoreRecentEpisode(dto, existing)) {
                bestBySeries[canonicalSeries] = dto
            }
        }
        if (bestBySeries.isEmpty()) return resumeItems
        val emittedSeries = HashSet<String>(bestBySeries.size)
        val result = ArrayList<JellyfinItemDto>(resumeItems.size)
        for (dto in resumeItems) {
            if (!isEpisode(dto)) {
                result += dto
                continue
            }
            val canonicalSeries = dto.seriesId?.takeIf { it.isNotBlank() }?.let { links.canonical(it) }
            if (canonicalSeries == null) {
                result += dto
            } else if (emittedSeries.add(canonicalSeries)) {
                result += bestBySeries.getValue(canonicalSeries)
            }
        }
        return result
    }

    /**
     * Reconciles [resumeItems] and [nextUpItems] across devices and servers so each series appears
     * at most once with the furthest/most recent point:
     *
     * 1. Deduplicates multiple in-progress episodes of the same series in [resumeItems] (keeping
     *    the most recently played one).
     * 2. If the same server's Next Up episode for a series is strictly ahead of an unfinished
     *    (`played != true`) Resume episode (e.g. an older TV left S1E2 unfinished, then a newer TV
     *    finished S1E3..S1E5 so Next Up moved to S1E6), drops the stale Resume episode and keeps
     *    Next Up. Intentional rewatches (`played == true`) and in-progress current episodes stay.
     * 3. Drops any remaining Next Up whose series/item is still represented in [resumeItems], and
     *    ensures at most one Next Up per series.
     */
    fun reconcileContinueWatchingAndNextUp(
        resumeItems: List<JellyfinItemDto>,
        nextUpItems: List<JellyfinItemDto>,
        links: CrossServerLinks = CrossServerLinks.EMPTY
    ): Pair<List<JellyfinItemDto>, List<JellyfinItemDto>> {
        val dedupedResume = dedupeResumeBySeries(resumeItems, links)
        if (nextUpItems.isEmpty()) return dedupedResume to emptyList()

        // First Next Up candidate per canonical series.
        val nextUpBySeries = HashMap<String, JellyfinItemDto>(nextUpItems.size)
        for (candidate in nextUpItems) {
            val canonicalSeries = candidate.seriesId?.takeIf { it.isNotBlank() }?.let { links.canonical(it) }
                ?: continue
            nextUpBySeries.putIfAbsent(canonicalSeries, candidate)
        }

        val staleResumeSeries = HashSet<String>()
        for (res in dedupedResume) {
            if (!isEpisode(res)) continue
            // An already-played episode with resume progress is an intentional rewatch: keep it.
            if (res.userData?.played == true) continue
            val canonicalSeries = res.seriesId?.takeIf { it.isNotBlank() }?.let { links.canonical(it) } ?: continue
            val nextUp = nextUpBySeries[canonicalSeries] ?: continue
            // On the same Jellyfin server, Next Up only moves past the immediately-next episode
            // (a later season, or >= 2 episodes ahead in the same season) when a later episode was
            // completed on another device while this earlier episode was left unfinished.
            if (ServerScopedId.serverOf(res.id) == ServerScopedId.serverOf(nextUp.id) &&
                isClearlyAheadOfRegularEpisode(nextUp, res)
            ) {
                staleResumeSeries += canonicalSeries
            }
        }

        val finalResume = if (staleResumeSeries.isEmpty()) {
            dedupedResume
        } else {
            dedupedResume.filterNot { res ->
                isEpisode(res) &&
                    res.seriesId?.takeIf { it.isNotBlank() }?.let { links.canonical(it) } in staleResumeSeries
            }
        }
        val finalNextUp = dedupeNextUpAgainstResume(finalResume, nextUpItems, links)
        return finalResume to finalNextUp
    }

    /**
     * Picks which episode to play from a series/season episode list when starting playback:
     * prefers the most recently played in-progress episode, unless a strictly later episode was
     * completed more recently (in which case it advances to the first unwatched episode after that
     * completed episode instead of jumping back to a stale unfinished earlier episode).
     */
    fun pickEpisodeToPlay(episodes: List<JellyfinItemDto>): JellyfinItemDto? {
        val regular = episodes
            .filter { (it.parentIndexNumber ?: 1) > 0 }
            .sortedWith(compareBy({ it.parentIndexNumber ?: 1 }, { it.indexNumber ?: 1 }))
        if (regular.isEmpty()) return episodes.firstOrNull()

        val latestResume = regular
            .filter { (it.userData?.playbackPositionTicks ?: 0L) > 0L }
            .reduceOrNull { best, candidate -> if (isMoreRecentEpisode(candidate, best)) candidate else best }

        val latestWatched = regular
            .filter { it.userData?.played == true }
            .reduceOrNull { best, candidate -> if (isMoreRecentEpisode(candidate, best)) candidate else best }

        val nextAfterWatched = latestWatched?.let { watched ->
            regular.firstOrNull { ep ->
                ep.userData?.played != true && isStrictlyAfterRegularEpisode(ep, watched)
            }
        }

        if (latestResume != null) {
            val staleBehindWatched = latestResume.userData?.played != true &&
                latestWatched != null &&
                nextAfterWatched != null &&
                isStrictlyAfterRegularEpisode(latestWatched, latestResume) &&
                lastPlayedMs(latestWatched) >= lastPlayedMs(latestResume)
            return if (staleBehindWatched) nextAfterWatched else latestResume
        }

        return nextAfterWatched
            ?: regular.firstOrNull { it.userData?.played != true }
            ?: regular.firstOrNull()
    }

    private fun isMoreRecentEpisode(candidate: JellyfinItemDto, current: JellyfinItemDto): Boolean {
        val candMs = lastPlayedMs(candidate)
        val currMs = lastPlayedMs(current)
        if (candMs != currMs) return candMs > currMs
        return isStrictlyAfterRegularEpisode(candidate, current)
    }

    private fun isStrictlyAfterRegularEpisode(later: JellyfinItemDto, earlier: JellyfinItemDto): Boolean {
        val ls = later.parentIndexNumber ?: return false
        val le = later.indexNumber ?: return false
        val es = earlier.parentIndexNumber ?: return false
        val ee = earlier.indexNumber ?: return false
        if (ls <= 0 || es <= 0) return false
        return ls > es || (ls == es && le > ee)
    }

    private fun isClearlyAheadOfRegularEpisode(later: JellyfinItemDto, earlier: JellyfinItemDto): Boolean {
        val ls = later.parentIndexNumber ?: return false
        val le = later.indexNumber ?: return false
        val es = earlier.parentIndexNumber ?: return false
        val ee = earlier.indexNumber ?: return false
        if (ls <= 0 || es <= 0) return false
        return ls > es || (ls == es && le >= ee + 2)
    }

    private const val YEAR_MS = 31_556_952_000L
}
