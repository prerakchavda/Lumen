package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.network.JellyfinItemDto
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

/**
 * Specification for one dynamic seasonal/holiday row.
 *
 * When [keywordQueries] is non-empty, the repository resolves the TMDB keyword IDs via Seerr's
 * `/api/v1/search/keyword` (falling back to [KNOWN_TMDB_KEYWORD_IDS]) and queries TMDB Discover
 * with `keywords=<id>` so Christmas actually returns Christmas movies, Thanksgiving returns
 * Thanksgiving/autumn favorites, Valentine's Day returns Valentine's/romance picks, etc.
 *
 * Owned titles on the user's Jellyfin server are matched via Jellyfin `Tags` plus word-boundary
 * title matching against [titleKeywords], so seasonal rows work seamlessly in both Seerr-backed
 * and Jellyfin-only setups.
 */
data class SeasonalRowSpec(
    val id: String,
    val title: String,
    val keywordQueries: List<String> = emptyList(),
    val movieGenre: String? = null,
    val tvGenre: String? = null,
    /**
     * When true, [movieGenre]/[tvGenre] narrows the keyword query itself (e.g. Christmas + Family
     * for "Holiday Classics for the Whole Family"). When false, the keyword query runs across all
     * genres and [movieGenre]/[tvGenre] is only used as a fallback if keyword results are sparse.
     */
    val combineGenreWithKeywords: Boolean = false,
    val excludeGenreNames: Set<String> = emptySet(),
    val sortBy: String = "popularity.desc",
    val voteCountGte: Int = 40,
    val voteAverageGte: Double? = null,
    val jellyfinTags: List<String> = emptyList(),
    val titleKeywords: List<String> = emptyList(),
    val includeMovies: Boolean = true,
    val includeTv: Boolean = true
)

/**
 * Active seasonal curation plan for a given calendar date and region.
 */
data class SeasonalPlan(
    /** Stable key folded into [HomeContentCache] so crossing into a new holiday invalidates stale rows. */
    val seasonKey: String,
    /** True during active holiday peaks so the primary seasonal row rises near the top of Home/Movies/TV. */
    val promoteNearTop: Boolean,
    val rows: List<SeasonalRowSpec>
)

/**
 * Pure date-window calendar and ranking engine for Netflix-style dynamic seasonal discovery.
 *
 * Covers fixed and floating holidays year-round (New Year's, Winter/Awards, Valentine's Day,
 * St. Patrick's Day, Easter & Spring, Mother's Day, Father's Day, Fourth of July, Summer,
 * Early Autumn, Halloween, Thanksgiving, and Christmas) with deterministic daily rotation.
 */
object SeasonalCatalogEngine {

    /**
     * Verified TMDB keyword IDs used as immediate fallbacks when Seerr's keyword lookup is
     * unavailable or returns no exact match.
     */
    val KNOWN_TMDB_KEYWORD_IDS: Map<String, Int> = mapOf(
        "christmas" to 207317
    )

    /** Returns the active seasonal curation plan for [today] and [region] (ISO-3166 alpha-2). */
    fun activePlan(today: LocalDate, region: String = "US"): SeasonalPlan =
        SeasonalCalendar.plan(today, region.trim().uppercase())

    /**
     * Matches owned Jellyfin library titles against [spec.titleKeywords] using word-boundary
     * matching (so "elf" matches "Elf" and "Elf: Buddy's Musical Christmas", never "Selfless").
     */
    fun matchLibraryTitles(
        index: List<JellyfinItemDto>,
        spec: SeasonalRowSpec,
        typeFilter: MediaType? = null,
        limit: Int = 20
    ): List<JellyfinItemDto> {
        if (spec.titleKeywords.isEmpty()) return emptyList()
        val regexes = spec.titleKeywords.map { phrase ->
            Regex("\\b${Regex.escape(phrase)}\\b", RegexOption.IGNORE_CASE)
        }
        val excluded = spec.excludeGenreNames.mapTo(HashSet()) { DiscoveryEngine.normalizeGenre(it) }
        return index.asSequence()
            .filter { dto ->
                val isMovie = dto.type.equals("Movie", ignoreCase = true)
                val isSeries = dto.type.equals("Series", ignoreCase = true)
                when (typeFilter) {
                    MediaType.MOVIE -> isMovie && spec.includeMovies
                    MediaType.SERIES, MediaType.EPISODE -> isSeries && spec.includeTv
                    null -> (isMovie && spec.includeMovies) || (isSeries && spec.includeTv)
                }
            }
            .filter { dto ->
                if (excluded.isEmpty()) {
                    true
                } else {
                    dto.genres.none { DiscoveryEngine.normalizeGenre(it) in excluded }
                }
            }
            .filter { dto ->
                val title = dto.name
                title.isNotBlank() && regexes.any { it.containsMatchIn(title) }
            }
            .sortedByDescending { it.communityRating ?: 0.0 }
            .take(limit)
            .toList()
    }

    /**
     * Merges owned seasonal titles and Seerr/TMDB keyword discoveries into one cohesive, Netflix-style
     * dynamic row:
     * - Deduplicates across sources (preferring the playable library copy).
     * - Drops disliked / not-interested items and excluded genres.
     * - Scores each candidate by base discovery rank, playable-right-now bonus, profile genre
     *   affinity, community rating, and a gentle deterministic daily rotation so the lineup feels
     *   fresh day-to-day throughout the season without shuffling mid-session.
     */
    fun rankSeasonalItems(
        owned: List<UnifiedMediaItem>,
        discovered: List<UnifiedMediaItem>,
        affinity: Map<String, Double>,
        taste: TasteData,
        today: LocalDate,
        profileId: String,
        rowId: String,
        excludeGenreNames: Set<String> = emptySet(),
        limit: Int = 20
    ): List<UnifiedMediaItem> {
        val excluded = excludeGenreNames.mapTo(HashSet()) { DiscoveryEngine.normalizeGenre(it) }
        val merged = LinkedHashMap<String, Pair<UnifiedMediaItem, Double>>()

        fun isAllowed(item: UnifiedMediaItem): Boolean {
            if (taste.isNotInterested(item) || taste.ratingFor(item) == TasteRating.DISLIKE) return false
            if (excluded.isNotEmpty() && item.genres.any {
                    DiscoveryEngine.normalizeGenre(it) in excluded
                }
            ) {
                return false
            }
            return true
        }

        fun dailyJitter(itemKey: String): Double {
            val hash = (
                today.toEpochDay() * 31L +
                    profileId.hashCode() * 17L + rowId.hashCode() * 13L + itemKey.hashCode()
                )
            // Deterministic hash mix -> [0.0, 1.0)
            var z = hash xor (hash ushr 33)
            z *= -49064778989728563L
            z = z xor (z ushr 33)
            z *= -4265267296055464877L
            z = z xor (z ushr 33)
            val unit = (abs(z % 10_000L)).toDouble() / 10_000.0
            return unit * 0.9
        }

        // Score discovered items first (preserves TMDB popularity rank signal).
        discovered.forEachIndexed { idx, item ->
            if (!isAllowed(item)) return@forEachIndexed
            val key = DiscoveryEngine.identity(item)
            val rankScore = 3.0 / (1.0 + idx * 0.14)
            val ownedBonus = if (item.isPlayable) 1.1 else 0.0
            val affinityBonus = DiscoveryEngine.affinityOf(item.genres, affinity) * 0.8
            val ratingBonus = (((item.voteAverage ?: 6.5) - 6.0) * 0.18).coerceIn(-0.4, 0.7)
            val score = rankScore + ownedBonus + affinityBonus + ratingBonus + dailyJitter(key)
            val existing = merged[key]
            if (existing == null || score > existing.second) {
                val chosen = if (existing != null && existing.first.isPlayable &&
                    !item.isPlayable
                ) {
                    existing.first
                } else {
                    item
                }
                merged[key] = chosen to score
            }
        }

        // Owned library matches (from Jellyfin Tags / title match) get a strong watch-now boost.
        owned.forEachIndexed { idx, item ->
            if (!isAllowed(item)) return@forEachIndexed
            val key = DiscoveryEngine.identity(item)
            val existing = merged[key]
            val rankScore = 2.6 / (1.0 + idx * 0.16)
            val ownedBonus = 1.4
            val affinityBonus = DiscoveryEngine.affinityOf(item.genres, affinity) * 0.8
            val ratingBonus = (((item.voteAverage ?: 6.5) - 6.0) * 0.18).coerceIn(-0.4, 0.7)
            val score = rankScore + ownedBonus + affinityBonus + ratingBonus + dailyJitter(key)
            if (existing == null) {
                merged[key] = item to score
            } else {
                // Keep the richer playable item and boost its score for matching both owned & TMDB.
                val bestItem = if (item.isPlayable) item else existing.first
                merged[key] = bestItem to (maxOf(existing.second, score) + 0.6)
            }
        }

        return merged.values
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)
    }

    /**
     * Gentle Netflix-style daily rotation for non-chart discovery rows: keeps the top
     * [pinnedPrefix] strongest matches in place while deterministically rotating mid-pack titles
     * by calendar day + profile so the Home screen feels fresh every day without jumping on reloads.
     */
    fun applyDailyFreshness(
        items: List<UnifiedMediaItem>,
        today: LocalDate,
        profileId: String,
        rowId: String,
        pinnedPrefix: Int = 3
    ): List<UnifiedMediaItem> {
        if (items.size <= pinnedPrefix + 2) return items
        val head = items.take(pinnedPrefix)
        val tail = items.drop(pinnedPrefix)
        val seed = abs((today.toEpochDay() * 31L + profileId.hashCode() * 7L + rowId.hashCode()).toInt())
        val shift = seed % tail.size
        if (shift == 0) return items
        return head + tail.drop(shift) + tail.take(shift)
    }

    // ---- Calendar helpers (exact fixed & floating holiday dates) ----

    /** 4th Thursday of November. */
    fun usThanksgiving(year: Int): LocalDate =
        LocalDate.of(year, Month.NOVEMBER, 1)
            .with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY))

    /** 2nd Monday of October. */
    fun caThanksgiving(year: Int): LocalDate =
        LocalDate.of(year, Month.OCTOBER, 1)
            .with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.MONDAY))

    /** 2nd Sunday of May. */
    fun mothersDay(year: Int): LocalDate =
        LocalDate.of(year, Month.MAY, 1)
            .with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.SUNDAY))

    /** 3rd Sunday of June. */
    fun fathersDay(year: Int): LocalDate =
        LocalDate.of(year, Month.JUNE, 1)
            .with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.SUNDAY))

    /** Western (Gregorian) Easter Sunday via the Anonymous Gregorian algorithm. */
    fun westernEaster(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }
}
