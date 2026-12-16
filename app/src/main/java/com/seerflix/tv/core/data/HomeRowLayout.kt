package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem

/** One refresh owns one layout. Fetch completion order never determines placement. */
internal class HomeRowLayout {
    private val rows = mutableMapOf<String, CatalogRow>()
    var because: List<CatalogRow> = emptyList()
    var seasonal: List<CatalogRow> = emptyList()
    var promoteSeason = false
    var pinned: List<CatalogRow> = emptyList()
    var library: List<CatalogRow> = emptyList()
    var person: CatalogRow? = null

    fun put(id: String, title: String, items: List<UnifiedMediaItem>, style: RowStyle = RowStyle.POSTER) {
        if (items.isNotEmpty()) rows[id] = CatalogRow(id, title, style, items)
    }

    private fun MutableList<CatalogRow>.include(vararg ids: String) {
        ids.mapNotNullTo(this) { rows[it] }
    }

    private fun MutableList<CatalogRow>.promote(index: Int) {
        if (promoteSeason) seasonal.getOrNull(index)?.let { add(it) }
    }

    private fun MutableList<CatalogRow>.remainingSeason(promoted: Int) {
        addAll(if (promoteSeason) seasonal.drop(promoted) else seasonal)
    }

    private fun MutableList<CatalogRow>.home() {
        include("continue_watching", "next_up", "todays_top_picks")
        promote(0)
        include("gems_for_you")
        because.getOrNull(0)?.let { add(it) }
        include("trakt_recommended", "award_winning_tv", "top10_tv_now", "top10_movies_now")
        promote(1)
        include("unwatched_in_library", "my_list")
        addAll(pinned)
        because.getOrNull(1)?.let { add(it) }
        include("popular_household")
        person?.let { add(it) }
        remainingSeason(2)
        include("hidden_gems", "new_on_digital", "recently_added")
        because.getOrNull(2)?.let { add(it) }
        include("forgotten_in_library", "short_tonight")
    }

    private fun MutableList<CatalogRow>.movies() {
        include("todays_top_picks")
        promote(0)
        include("top10_movies_now", "continue_watching")
        because.firstOrNull()?.let { add(it) }
        include("unwatched_in_library", "trakt_recommended")
        include("need_a_good_laugh", "animation_critics_love", "blockbuster_movies")
        remainingSeason(1)
        include("movie_comedies", "movie_action_adventure", "movie_horror")
        include("movie_drama", "movie_family_animation", "movie_scifi")
        addAll(because.drop(1))
        include("short_tonight", "hidden_gems", "forgotten_in_library", "my_list")
        addAll(pinned)
        include("new_on_digital", "recently_added")
    }

    private fun MutableList<CatalogRow>.series() {
        include("todays_top_picks")
        promote(0)
        because.firstOrNull()?.let { add(it) }
        include("unwatched_in_library", "trakt_recommended")
        include("award_winning_tv_dramas", "thirty_minute_hits", "imaginative_tv", "familiar_tv_favorites")
        remainingSeason(1)
        include("continue_watching", "next_up", "top10_tv_now")
        include("tv_comedies", "recently_added", "tv_reality", "tv_crime")
        addAll(because.drop(1))
        include("hidden_gems", "forgotten_in_library", "my_list")
        addAll(pinned)
    }

    fun ordered(type: MediaType?): List<CatalogRow> = buildList {
        include("ready_to_watch")
        when (type) {
            null -> home()
            MediaType.MOVIE -> movies()
            MediaType.SERIES, MediaType.EPISODE -> series()
        }
        addAll(library)
        include("collections", "airing_this_week", "coming_to_streaming_dvd", "coming_soon_tv", "watch_it_again")
    }
}
