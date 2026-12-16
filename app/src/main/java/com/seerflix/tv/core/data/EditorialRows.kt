package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType

private const val RATED_SORT = "vote_average.desc"
private const val LAUGH_VOTES = 300
private const val LAUGH_SCORE = 6.8
private const val CRITICS_VOTES = 250
private const val CRITICS_SCORE = 7.4
private const val BLOCKBUSTER_VOTES = 1500
private const val DRAMA_VOTES = 200
private const val DRAMA_SCORE = 7.6
private const val FAVORITE_VOTES = 500
private const val REALITY_VOTES = 5

internal data class EditorialRow(val id: String, val title: String, val filters: DiscoveryFilters)

/** Only schedule searches that the selected tab can render. */
internal object EditorialRows {
    private val movies = listOf(
        EditorialRow(
            "need_a_good_laugh",
            "Need a Good Laugh?",
            DiscoveryFilters("35", RATED_SORT, LAUGH_VOTES, LAUGH_SCORE)
        ),
        EditorialRow(
            "animation_critics_love",
            "Animation Critics Love",
            DiscoveryFilters("16", RATED_SORT, CRITICS_VOTES, CRITICS_SCORE)
        ),
        EditorialRow("blockbuster_movies", "Blockbuster Movies", DiscoveryFilters(voteCountGte = BLOCKBUSTER_VOTES)),
        EditorialRow("movie_comedies", "Comedies", DiscoveryFilters("35")),
        EditorialRow("movie_action_adventure", "Action & Adventure Movies", DiscoveryFilters("28")),
        EditorialRow("movie_horror", "Horror Movies", DiscoveryFilters("27")),
        EditorialRow("movie_drama", "Drama Movies", DiscoveryFilters("18")),
        EditorialRow("movie_family_animation", "Family Animation", DiscoveryFilters("16,10751")),
        EditorialRow("movie_scifi", "Sci-Fi Movies", DiscoveryFilters("878"))
    )

    private val series = listOf(
        EditorialRow(
            "award_winning_tv_dramas",
            "Award-Winning TV Dramas",
            DiscoveryFilters("18", RATED_SORT, DRAMA_VOTES, DRAMA_SCORE)
        ),
        EditorialRow("imaginative_tv", "Imaginative TV Shows", DiscoveryFilters("10765")),
        EditorialRow("familiar_tv_favorites", "Familiar TV Favorites", DiscoveryFilters(voteCountGte = FAVORITE_VOTES)),
        EditorialRow("tv_comedies", "TV Comedies", DiscoveryFilters("35")),
        EditorialRow("tv_reality", "Reality TV", DiscoveryFilters("10764", voteCountGte = REALITY_VOTES)),
        EditorialRow("tv_crime", "Crime TV Shows", DiscoveryFilters("80"))
    )

    fun forTab(type: MediaType?): List<EditorialRow> = when (type) {
        MediaType.MOVIE -> movies
        MediaType.SERIES -> series
        else -> emptyList()
    }
}
