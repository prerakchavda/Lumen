package com.seerflix.tv.core.data

internal object WinterSpringPlans {
    fun christmas(): SeasonalPlan =
        SeasonalPlan(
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

    fun newYear(): SeasonalPlan =
        SeasonalPlan(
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

    fun valentines(): SeasonalPlan =
        SeasonalPlan(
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

    fun stPatricks(): SeasonalPlan =
        SeasonalPlan(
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

    fun easter(): SeasonalPlan =
        SeasonalPlan(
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

    fun mothersDay(): SeasonalPlan =
        SeasonalPlan(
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

    fun winter(): SeasonalPlan =
        SeasonalPlan(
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

    fun awards(): SeasonalPlan =
        SeasonalPlan(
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

    fun spring(): SeasonalPlan =
        SeasonalPlan(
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
}
