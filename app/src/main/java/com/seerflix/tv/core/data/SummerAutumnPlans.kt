package com.seerflix.tv.core.data

internal object SummerAutumnPlans {
    fun halloween(canadianThanksgiving: Boolean): SeasonalPlan {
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
        if (canadianThanksgiving) {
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
            seasonKey = if (canadianThanksgiving) "halloween_ca_thanksgiving" else "halloween",
            promoteNearTop = true,
            rows = rows
        )
    }

    fun thanksgiving(): SeasonalPlan =
        SeasonalPlan(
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

    fun independenceDay(): SeasonalPlan =
        SeasonalPlan(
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

    fun summer(isFathersDayWeek: Boolean): SeasonalPlan {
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

    fun autumn(): SeasonalPlan =
        SeasonalPlan(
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
