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
    fun activePlan(today: LocalDate, region: String = "US"): SeasonalPlan {
        val year = today.year
        val normalizedRegion = region.trim().uppercase()
        val usThanksgiving = usThanksgiving(year)
        val easter = westernEaster(year)
        val mothersDay = mothersDay(year)
        val fathersDay = fathersDay(year)

        // 1. Christmas & Holiday Season: day after US Thanksgiving through Dec 26.
        val christmasStart = usThanksgiving.plusDays(1)
        val christmasEnd = LocalDate.of(year, Month.DECEMBER, 26)
        if (!today.isBefore(christmasStart) && !today.isAfter(christmasEnd)) {
            return SeasonalPlan(
                seasonKey = "christmas",
                promoteNearTop = true,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Christmas & Holiday Favorites",
                        keywordQueries = listOf("christmas", "santa claus"),
                        movieGenre = "10751",
                        tvGenre = "10751",
                        combineGenreWithKeywords = false,
                        voteCountGte = 40,
                        jellyfinTags = listOf("christmas", "holiday", "santa claus", "christmas eve", "xmas"),
                        titleKeywords = CHRISTMAS_TITLE_KEYWORDS,
                        includeMovies = true,
                        includeTv = true
                    ),
                    SeasonalRowSpec(
                        id = "seasonal_picks_2",
                        title = "Holiday Comedies & Romance",
                        keywordQueries = listOf("christmas"),
                        movieGenre = "35",
                        tvGenre = "35",
                        combineGenreWithKeywords = true,
                        excludeGenreNames = setOf("horror"),
                        voteCountGte = 30,
                        jellyfinTags = listOf("christmas", "holiday"),
                        titleKeywords = CHRISTMAS_ROMCOM_KEYWORDS,
                        includeMovies = true,
                        includeTv = true
                    ),
                    SeasonalRowSpec(
                        id = "seasonal_family",
                        title = "Holiday Classics for the Whole Family",
                        keywordQueries = listOf("christmas"),
                        movieGenre = "10751",
                        tvGenre = "10751",
                        combineGenreWithKeywords = true,
                        excludeGenreNames = setOf("horror", "thriller", "crime"),
                        voteCountGte = 30,
                        jellyfinTags = listOf("christmas", "santa claus"),
                        titleKeywords = CHRISTMAS_FAMILY_KEYWORDS,
                        includeMovies = true,
                        includeTv = true
                    )
                )
            )
        }

        // 2. New Year's Celebration: Dec 27 – Jan 7.
        val isNewYears = (today.month == Month.DECEMBER && today.dayOfMonth >= 27) ||
            (today.month == Month.JANUARY && today.dayOfMonth <= 7)
        if (isNewYears) {
            return SeasonalPlan(
                seasonKey = "new_years",
                promoteNearTop = true,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Ring in the New Year",
                        keywordQueries = listOf("new year's eve", "new year"),
                        movieGenre = "35",
                        tvGenre = "35",
                        combineGenreWithKeywords = false,
                        voteCountGte = 30,
                        jellyfinTags = listOf("new year's eve", "new year"),
                        titleKeywords = listOf("new year", "new years", "new year's", "midnight", "countdown"),
                        includeMovies = true,
                        includeTv = true
                    ),
                    SeasonalRowSpec(
                        id = "seasonal_picks_2",
                        title = "Fresh Starts & Feel-Good Picks",
                        movieGenre = "35",
                        tvGenre = "35",
                        sortBy = "vote_average.desc",
                        voteCountGte = 250,
                        voteAverageGte = 7.3,
                        includeMovies = true,
                        includeTv = true
                    )
                )
            )
        }

        // 3. Valentine's Day: Feb 1 – Feb 16.
        if (today.month == Month.FEBRUARY && today.dayOfMonth <= 16) {
            return SeasonalPlan(
                seasonKey = "valentines",
                promoteNearTop = true,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Valentine's Day & Date Night",
                        keywordQueries = listOf("valentine's day", "romantic comedy"),
                        movieGenre = "10749",
                        tvGenre = "10749",
                        combineGenreWithKeywords = false,
                        excludeGenreNames = setOf("horror"),
                        voteCountGte = 40,
                        jellyfinTags = listOf("valentine's day", "romance", "romantic comedy", "love"),
                        titleKeywords = listOf(
                            "valentine",
                            "love actually",
                            "notebook",
                            "pride & prejudice",
                            "romantic",
                            "cupid",
                            "sweetheart"
                        ),
                        includeMovies = true,
                        includeTv = true
                    ),
                    SeasonalRowSpec(
                        id = "seasonal_picks_2",
                        title = "Swoon-Worthy Rom-Coms",
                        keywordQueries = listOf("love", "falling in love"),
                        movieGenre = "10749",
                        tvGenre = "35",
                        combineGenreWithKeywords = true,
                        excludeGenreNames = setOf("horror"),
                        voteCountGte = 80,
                        jellyfinTags = listOf("romantic comedy", "love"),
                        includeMovies = true,
                        includeTv = true
                    )
                )
            )
        }

        // 4. St. Patrick's Day: Mar 10 – Mar 19.
        if (today.month == Month.MARCH && today.dayOfMonth in 10..19) {
            return SeasonalPlan(
                seasonKey = "st_patricks",
                promoteNearTop = true,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "St. Patrick's Day & Irish Favorites",
                        keywordQueries = listOf("ireland", "dublin"),
                        movieGenre = "35",
                        tvGenre = "18",
                        combineGenreWithKeywords = false,
                        voteCountGte = 30,
                        jellyfinTags = listOf("ireland", "irish", "dublin", "st. patrick's day"),
                        titleKeywords = listOf(
                            "irish",
                            "ireland",
                            "dublin",
                            "belfast",
                            "leprechaun",
                            "banshees of inisherin",
                            "sing street",
                            "boondock saints"
                        ),
                        includeMovies = true,
                        includeTv = true
                    )
                )
            )
        }

        // 5. Easter & Springtime: 14 days before Western Easter through Easter Monday.
        val easterStart = easter.minusDays(14)
        val easterEnd = easter.plusDays(1)
        if (!today.isBefore(easterStart) && !today.isAfter(easterEnd)) {
            return SeasonalPlan(
                seasonKey = "easter",
                promoteNearTop = true,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Easter & Springtime Favorites",
                        keywordQueries = listOf("easter", "rabbit"),
                        movieGenre = "10751",
                        tvGenre = "10751",
                        combineGenreWithKeywords = false,
                        excludeGenreNames = setOf("horror"),
                        voteCountGte = 25,
                        jellyfinTags = listOf("easter", "spring", "bunny"),
                        titleKeywords = listOf(
                            "easter",
                            "peter rabbit",
                            "hop",
                            "rise of the guardians",
                            "zootopia",
                            "wallace & gromit"
                        ),
                        includeMovies = true,
                        includeTv = true
                    ),
                    SeasonalRowSpec(
                        id = "seasonal_picks_2",
                        title = "Springtime Feel-Good Picks",
                        movieGenre = "12",
                        tvGenre = "35",
                        sortBy = "vote_average.desc",
                        voteCountGte = 200,
                        voteAverageGte = 7.2,
                        includeMovies = true,
                        includeTv = true
                    )
                )
            )
        }

        // 6. Mother's Day week (7 days ending on Mother's Day).
        if (!today.isBefore(mothersDay.minusDays(6)) && !today.isAfter(mothersDay)) {
            return SeasonalPlan(
                seasonKey = "mothers_day",
                promoteNearTop = true,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Mother's Day & Heartwarming Stories",
                        keywordQueries = listOf("mother daughter relationship", "mother son relationship"),
                        movieGenre = "18",
                        tvGenre = "18",
                        combineGenreWithKeywords = false,
                        excludeGenreNames = setOf("horror"),
                        voteCountGte = 40,
                        jellyfinTags = listOf("mother", "motherhood", "family"),
                        titleKeywords = listOf(
                            "mother's day",
                            "mamma mia",
                            "freaky friday",
                            "brave",
                            "turning red",
                            "little women",
                            "lady bird"
                        ),
                        includeMovies = true,
                        includeTv = true
                    )
                )
            )
        }

        // 7. Halloween / Spooky Season: Oct 1 – Oct 31 (with Canadian Thanksgiving nod Oct 1–14 in CA).
        if (today.month == Month.OCTOBER) {
            val rows = mutableListOf(
                SeasonalRowSpec(
                    id = "seasonal_picks",
                    title = "Spooky Season Picks",
                    keywordQueries = listOf("halloween", "haunted house"),
                    movieGenre = "27",
                    tvGenre = "9648",
                    combineGenreWithKeywords = false,
                    voteCountGte = 40,
                    jellyfinTags = listOf("halloween", "haunted house", "witch", "ghost", "vampire", "slasher"),
                    titleKeywords = HALLOWEEN_TITLE_KEYWORDS,
                    includeMovies = true,
                    includeTv = true
                ),
                SeasonalRowSpec(
                    id = "seasonal_picks_2",
                    title = "Fright Night Classics & Thrillers",
                    keywordQueries = listOf("slasher", "supernatural"),
                    movieGenre = "27",
                    tvGenre = "9648",
                    combineGenreWithKeywords = true,
                    voteCountGte = 60,
                    jellyfinTags = listOf("slasher", "horror", "supernatural", "monster"),
                    titleKeywords = HALLOWEEN_THRILLER_KEYWORDS,
                    includeMovies = true,
                    includeTv = true
                ),
                SeasonalRowSpec(
                    id = "seasonal_family",
                    title = "Spooky Fun for the Whole Family",
                    keywordQueries = listOf("halloween", "witch"),
                    movieGenre = "10751",
                    tvGenre = "10751",
                    combineGenreWithKeywords = true,
                    excludeGenreNames = setOf("horror"),
                    voteCountGte = 25,
                    jellyfinTags = listOf("halloween", "witch", "monster"),
                    titleKeywords = HALLOWEEN_FAMILY_KEYWORDS,
                    includeMovies = true,
                    includeTv = true
                )
            )
            val caThanksgiving = caThanksgiving(year)
            if (normalizedRegion == "CA" && !today.isBefore(caThanksgiving.minusDays(6)) && !today.isAfter(caThanksgiving)) {
                rows.add(
                    1,
                    SeasonalRowSpec(
                        id = "seasonal_picks_ca_thanksgiving",
                        title = "Cozy Autumn & Thanksgiving Picks",
                        keywordQueries = listOf("thanksgiving", "family gathering"),
                        movieGenre = "35",
                        tvGenre = "35",
                        combineGenreWithKeywords = false,
                        excludeGenreNames = setOf("horror"),
                        voteCountGte = 30,
                        jellyfinTags = listOf("thanksgiving", "autumn", "family"),
                        titleKeywords = THANKSGIVING_TITLE_KEYWORDS,
                        includeMovies = true,
                        includeTv = true
                    )
                )
            }
            return SeasonalPlan(
                seasonKey = if (normalizedRegion == "CA" && today.dayOfMonth <= 14) "halloween_ca_thanksgiving" else "halloween",
                promoteNearTop = true,
                rows = rows
            )
        }

        // 8. Thanksgiving & Cozy Autumn: Nov 1 through US Thanksgiving Day.
        if (today.month == Month.NOVEMBER && !today.isAfter(usThanksgiving)) {
            return SeasonalPlan(
                seasonKey = "thanksgiving",
                promoteNearTop = true,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Cozy Autumn & Thanksgiving Picks",
                        keywordQueries = listOf("thanksgiving", "family gathering"),
                        movieGenre = "35",
                        tvGenre = "35",
                        combineGenreWithKeywords = false,
                        excludeGenreNames = setOf("horror"),
                        voteCountGte = 30,
                        jellyfinTags = listOf("thanksgiving", "autumn", "family gathering", "family dinner"),
                        titleKeywords = THANKSGIVING_TITLE_KEYWORDS,
                        includeMovies = true,
                        includeTv = true
                    ),
                    SeasonalRowSpec(
                        id = "seasonal_picks_2",
                        title = "Heartwarming Family Comedies",
                        keywordQueries = listOf("family relationships", "autumn"),
                        movieGenre = "10751",
                        tvGenre = "35",
                        combineGenreWithKeywords = false,
                        excludeGenreNames = setOf("horror", "thriller"),
                        voteCountGte = 80,
                        jellyfinTags = listOf("family", "autumn", "comfort"),
                        titleKeywords = listOf(
                            "knives out",
                            "dead poets",
                            "when harry met sally",
                            "good will hunting",
                            "fantastic mr. fox",
                            "rushmore"
                        ),
                        includeMovies = true,
                        includeTv = true
                    )
                )
            )
        }

        // 9. Fourth of July (US): Jul 1 – Jul 7.
        if (today.month == Month.JULY && today.dayOfMonth in 1..7 && (normalizedRegion == "US" || normalizedRegion.isBlank())) {
            return SeasonalPlan(
                seasonKey = "july4",
                promoteNearTop = true,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Summer Blockbusters",
                        keywordQueries = listOf("independence day", "summer"),
                        movieGenre = "28",
                        tvGenre = "10759",
                        combineGenreWithKeywords = false,
                        voteCountGte = 80,
                        jellyfinTags = listOf("independence day", "summer", "blockbuster"),
                        titleKeywords = listOf(
                            "independence day",
                            "top gun",
                            "jaws",
                            "national treasure",
                            "sandlot",
                            "apollo 13"
                        ),
                        includeMovies = true,
                        includeTv = true
                    ),
                    SeasonalRowSpec(
                        id = "seasonal_picks_2",
                        title = "Road Trips & Summer Escapes",
                        keywordQueries = listOf("road trip", "summer vacation"),
                        movieGenre = "12",
                        tvGenre = "35",
                        combineGenreWithKeywords = false,
                        voteCountGte = 60,
                        jellyfinTags = listOf("road trip", "summer", "vacation"),
                        includeMovies = true,
                        includeTv = true
                    )
                )
            )
        }

        // 10. Summer (Jun, Jul, Aug) — with Father's Day spotlight in June.
        if (today.monthValue in 6..8) {
            val isFathersDayWeek = !today.isBefore(fathersDay.minusDays(6)) && !today.isAfter(fathersDay)
            val rows = buildList {
                if (isFathersDayWeek) {
                    add(
                        SeasonalRowSpec(
                            id = "seasonal_picks",
                            title = "Father's Day Favorites",
                            keywordQueries = listOf("father son relationship", "father daughter relationship"),
                            movieGenre = "12",
                            tvGenre = "18",
                            combineGenreWithKeywords = false,
                            excludeGenreNames = setOf("horror"),
                            voteCountGte = 60,
                            jellyfinTags = listOf("father", "fatherhood", "family"),
                            titleKeywords = listOf(
                                "finding nemo",
                                "field of dreams",
                                "big fish",
                                "pursuit of happyness",
                                "indiana jones",
                                "taken"
                            ),
                            includeMovies = true,
                            includeTv = true
                        )
                    )
                    add(
                        SeasonalRowSpec(
                            id = "seasonal_picks_2",
                            title = "Summer Blockbusters",
                            keywordQueries = listOf("summer", "vacation"),
                            movieGenre = "28",
                            tvGenre = "10759",
                            combineGenreWithKeywords = false,
                            voteCountGte = 100,
                            jellyfinTags = listOf("summer", "vacation"),
                            includeMovies = true,
                            includeTv = true
                        )
                    )
                } else {
                    add(
                        SeasonalRowSpec(
                            id = "seasonal_picks",
                            title = "Summer Blockbusters",
                            keywordQueries = listOf("summer", "vacation"),
                            movieGenre = "28",
                            tvGenre = "10759",
                            combineGenreWithKeywords = false,
                            voteCountGte = 100,
                            jellyfinTags = listOf("summer", "vacation", "beach"),
                            titleKeywords = listOf(
                                "summer",
                                "jaws",
                                "jurassic",
                                "top gun",
                                "mamma mia",
                                "sandlot",
                                "moana",
                                "luca"
                            ),
                            includeMovies = true,
                            includeTv = true
                        )
                    )
                    add(
                        SeasonalRowSpec(
                            id = "seasonal_picks_2",
                            title = "Road Trips & Summer Escapes",
                            keywordQueries = listOf("road trip", "summer vacation"),
                            movieGenre = "35",
                            tvGenre = "35",
                            combineGenreWithKeywords = false,
                            voteCountGte = 60,
                            jellyfinTags = listOf("road trip", "summer", "vacation"),
                            includeMovies = true,
                            includeTv = true
                        )
                    )
                }
            }
            return SeasonalPlan(
                seasonKey = if (isFathersDayWeek) "fathers_day" else "summer",
                promoteNearTop = isFathersDayWeek,
                rows = rows
            )
        }

        // 11. January Winter & Awards Season (Jan 8 – Jan 31).
        if (today.month == Month.JANUARY) {
            return SeasonalPlan(
                seasonKey = "winter_awards",
                promoteNearTop = false,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Winter Nights & Snowbound Thrills",
                        keywordQueries = listOf("winter", "snow"),
                        movieGenre = "53",
                        tvGenre = "18",
                        combineGenreWithKeywords = false,
                        voteCountGte = 60,
                        jellyfinTags = listOf("winter", "snow", "blizzard"),
                        titleKeywords = listOf(
                            "fargo",
                            "frozen",
                            "the thing",
                            "hateful eight",
                            "wind river",
                            "everest",
                            "revenant",
                            "snowpiercer"
                        ),
                        includeMovies = true,
                        includeTv = true
                    ),
                    SeasonalRowSpec(
                        id = "seasonal_picks_2",
                        title = "Awards Season Spotlight",
                        sortBy = "vote_average.desc",
                        voteCountGte = 400,
                        voteAverageGte = 7.6,
                        includeMovies = true,
                        includeTv = false
                    )
                )
            )
        }

        // 12. Late February – Early March: Awards Season (Oscars).
        if (today.month == Month.FEBRUARY || (today.month == Month.MARCH && today.dayOfMonth < 10)) {
            return SeasonalPlan(
                seasonKey = "awards_season",
                promoteNearTop = false,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Awards Season Spotlight",
                        sortBy = "vote_average.desc",
                        voteCountGte = 400,
                        voteAverageGte = 7.6,
                        includeMovies = true,
                        includeTv = false
                    )
                )
            )
        }

        // 13. Early Autumn (September): Back to School & Cozy Autumn.
        if (today.month == Month.SEPTEMBER) {
            return SeasonalPlan(
                seasonKey = "early_autumn",
                promoteNearTop = false,
                rows = listOf(
                    SeasonalRowSpec(
                        id = "seasonal_picks",
                        title = "Back to School & Cozy Autumn",
                        keywordQueries = listOf("high school", "autumn"),
                        movieGenre = "35",
                        tvGenre = "18",
                        combineGenreWithKeywords = false,
                        voteCountGte = 80,
                        jellyfinTags = listOf("high school", "college", "autumn"),
                        titleKeywords = listOf(
                            "dead poets",
                            "harry potter",
                            "breakfast club",
                            "ferris bueller",
                            "school of rock",
                            "good will hunting",
                            "gilmore"
                        ),
                        includeMovies = true,
                        includeTv = true
                    )
                )
            )
        }

        // 14. Springtime (remaining March / April / May outside Easter & Mother's Day).
        return SeasonalPlan(
            seasonKey = "spring",
            promoteNearTop = false,
            rows = listOf(
                SeasonalRowSpec(
                    id = "seasonal_picks",
                    title = "Springtime Feel-Good Picks",
                    keywordQueries = listOf("spring", "coming of age"),
                    movieGenre = "12",
                    tvGenre = "35",
                    combineGenreWithKeywords = false,
                    sortBy = "popularity.desc",
                    voteCountGte = 100,
                    jellyfinTags = listOf("spring", "coming of age", "feel-good"),
                    includeMovies = true,
                    includeTv = true
                )
            )
        )
    }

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
            if (excluded.isNotEmpty() && item.genres.any { DiscoveryEngine.normalizeGenre(it) in excluded }) return false
            return true
        }

        fun dailyJitter(itemKey: String): Double {
            val hash = (today.toEpochDay() * 31L + profileId.hashCode() * 17L + rowId.hashCode() * 13L + itemKey.hashCode())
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
                val chosen = if (existing != null && existing.first.isPlayable && !item.isPlayable) existing.first else item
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

    private val CHRISTMAS_TITLE_KEYWORDS = listOf(
        "christmas", "santa", "grinch", "scrooge", "elf", "polar express", "home alone",
        "nutcracker", "holiday", "jingle", "mistletoe", "noel", "reindeer", "rudolph",
        "frosty", "klaus", "spirited", "krampus", "miracle on 34th", "it's a wonderful life",
        "love actually", "white christmas", "arthur christmas", "die hard", "gremlins",
        "red one", "the holdovers", "a boy called christmas"
    )

    private val CHRISTMAS_ROMCOM_KEYWORDS = listOf(
        "love actually", "the holiday", "elf", "christmas vacation", "four christmases",
        "last christmas", "happiest season", "love hard", "holidate", "spirited",
        "the family stone", "while you were sleeping", "serendipity", "deck the halls",
        "christmas", "holiday", "mistletoe"
    )

    private val CHRISTMAS_FAMILY_KEYWORDS = listOf(
        "polar express", "grinch", "home alone", "elf", "santa clause", "klaus",
        "arthur christmas", "rudolph", "frosty", "charlie brown christmas", "muppet christmas",
        "christmas carol", "nutcracker", "jingle all the way", "noelle", "christmas"
    )

    private val HALLOWEEN_TITLE_KEYWORDS = listOf(
        "halloween", "hocus pocus", "beetlejuice", "nightmare before christmas", "ghostbusters",
        "addams family", "coraline", "scream", "conjuring", "poltergeist", "casper",
        "corpse bride", "frankenweenie", "hotel transylvania", "goosebumps", "trick 'r treat",
        "practical magic", "sleepy hollow", "monster house", "haunted mansion", "paranorman"
    )

    private val HALLOWEEN_THRILLER_KEYWORDS = listOf(
        "halloween", "scream", "conjuring", "insidious", "sinister", "hereditary",
        "get out", "a quiet place", "nightmare on elm", "friday the 13th", "exorcist",
        "shining", "poltergeist", "terrifier", "trick 'r treat"
    )

    private val HALLOWEEN_FAMILY_KEYWORDS = listOf(
        "hocus pocus", "casper", "hotel transylvania", "coraline", "monster house",
        "goosebumps", "nightmare before christmas", "paranorman", "addams family",
        "frankenweenie", "haunted mansion", "corpse bride", "scooby-doo", "halloween"
    )

    private val THANKSGIVING_TITLE_KEYWORDS = listOf(
        "thanksgiving", "planes, trains", "planes trains", "charlie brown thanksgiving",
        "free birds", "pieces of april", "home for the holidays", "dan in real life",
        "addams family values", "autumn in new york", "fantastic mr. fox", "knives out",
        "you've got mail", "when harry met sally", "dutch"
    )
}
