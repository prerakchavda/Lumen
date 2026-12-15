package com.seerflix.tv.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.seerflix.tv.core.data.StreamingService
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.GenreFilterOption

internal fun AvailabilityFilter.localized(s: UiStrings): String = when (this) {
    AvailabilityFilter.ALL -> s.libraryFilterAll
    AvailabilityFilter.WATCH_NOW -> s.homeFilterWatchNow
    AvailabilityFilter.REQUESTABLE -> s.homeFilterRequestable
}

internal fun GenreFilterOption.localizedLabel(s: UiStrings): String = when (id) {
    "all" -> s.genreAll
    "action" -> s.genreAction
    "comedy" -> s.genreComedy
    "scifi" -> s.genreSciFi
    "horror" -> s.genreHorrorMystery
    "drama" -> s.genreDrama
    "crime" -> s.genreCrime
    "thriller" -> s.genreThriller
    "documentary" -> s.genreDocumentary
    "animation" -> s.genreAnimation
    "family" -> s.genreFamily
    "fantasy" -> s.genreFantasy
    "romance" -> s.genreRomance
    "reality" -> s.genreReality
    "kids" -> s.genreKids
    "history" -> s.genreHistory
    "music" -> s.genreMusic
    else -> label
}

/**
 * The catalog (UnifiedCatalogRepository) builds Home row titles in English. Resolve the shown
 * title from the row id instead; ids that carry no known meaning (server library names,
 * collections, anything new) keep the catalog's title.
 */
internal fun localizedHomeRowTitle(id: String, title: String, s: UiStrings): String {
    genreRowTitle(id, s)?.let { return it }
    // Personalized rows (0.9.8): several "Because you ..." rows and library genre rows.
    if (id.startsWith("because_you_watched")) {
        return when {
            title.startsWith(
                BECAUSE_YOU_LIKED_PREFIX
            ) -> s.rowBecauseYouLiked.format(title.removePrefix(BECAUSE_YOU_LIKED_PREFIX))
            title.startsWith(
                BECAUSE_YOU_WATCHED_PREFIX
            ) -> s.rowBecauseYouWatched.format(title.removePrefix(BECAUSE_YOU_WATCHED_PREFIX))
            else -> s.rowBecauseYouWatchedGeneric
        }
    }
    if (id.startsWith("library_genre_")) return s.rowGenreInLibrary.format(title)
    StreamingService.entries.firstOrNull { it.newAndPopularRowId == id }?.let {
        return s.rowTop10OnService.format(it.displayName)
    }
    return when (id) {
        "continue_watching" -> when {
            title.startsWith(CONTINUE_WATCHING_FOR_PREFIX) ->
                s.homeContinueWatchingFor.format(title.removePrefix(CONTINUE_WATCHING_FOR_PREFIX))
            title == "Continue Watching" -> s.rowContinueWatching
            else -> title // already localized by HomeViewModel
        }
        "next_up" -> s.rowNextUp
        "ready_to_watch" -> s.rowReadyToWatch
        "gems_for_you" -> s.rowGemsForYou
        "todays_top_picks" ->
            if (title.startsWith(
                    TOP_PICKS_FOR_PREFIX
                )
            ) {
                s.rowTopPicksFor.format(title.removePrefix(TOP_PICKS_FOR_PREFIX))
            } else {
                s.rowTodaysTopPicks
            }
        "unwatched_in_library" -> s.rowUnwatchedInLibrary
        "hidden_gems" -> s.rowHiddenGems
        "forgotten_in_library" -> s.rowForgottenInLibrary
        "short_tonight" -> s.rowShortTonight
        "popular_household" -> s.rowPopularHousehold
        "trakt_recommended" -> s.rowTraktRecommended
        "more_from_person" -> when {
            title.startsWith(DIRECTED_BY_PREFIX) -> s.rowDirectedBy.format(title.removePrefix(DIRECTED_BY_PREFIX))
            title.startsWith(STARRING_PREFIX) -> s.rowStarring.format(title.removePrefix(STARRING_PREFIX))
            else -> title
        }
        "award_winning_tv" -> s.rowAwardWinningTv
        "top10_tv_now", "np_top10_tv_now" ->
            regionalTop10Title(title, "Top 10 TV Shows", s.rowTop10TvToday, s.rowTop10TvIn, s)
        "top10_movies_now", "np_top10_movies_now" ->
            regionalTop10Title(title, "Top 10 Movies", s.rowTop10MoviesToday, s.rowTop10MoviesIn, s)
        "my_list", "my_list_page" -> s.navMyList
        "my_list_shows" -> s.rowSavedShows
        "my_list_movies" -> s.rowSavedMovies
        "seasonal_picks", "seasonal_picks_2", "seasonal_family", "seasonal_picks_ca_thanksgiving" -> when (title) {
            "Christmas & Holiday Favorites" -> s.rowSeasonalChristmas
            "Holiday Comedies & Romance" -> s.rowSeasonalHolidayRomCom
            "Holiday Classics for the Whole Family" -> s.rowSeasonalHolidayFamily
            "Ring in the New Year" -> s.rowSeasonalNewYears
            "Fresh Starts & Feel-Good Picks" -> s.rowSeasonalFreshStarts
            "Winter Nights & Snowbound Thrills" -> s.rowSeasonalWinter
            "Awards Season Spotlight" -> s.rowSeasonalAwards
            "Valentine's Day & Date Night" -> s.rowSeasonalValentines
            "Swoon-Worthy Rom-Coms" -> s.rowSeasonalRomComs
            "St. Patrick's Day & Irish Favorites" -> s.rowSeasonalStPatricks
            "Easter & Springtime Favorites" -> s.rowSeasonalEaster
            "Springtime Feel-Good Picks" -> s.rowSeasonalSpring
            "Mother's Day & Heartwarming Stories" -> s.rowSeasonalMothersDay
            "Father's Day Favorites" -> s.rowSeasonalFathersDay
            "Road Trips & Summer Escapes" -> s.rowSeasonalSummerEscapes
            "Back to School & Cozy Autumn" -> s.rowSeasonalEarlyAutumn
            "Fright Night Classics & Thrillers" -> s.rowSeasonalSpookyThrillers
            "Spooky Fun for the Whole Family" -> s.rowSeasonalSpookyFamily
            "Heartwarming Family Comedies" -> s.rowSeasonalFamilyComedies
            "Date Night & Romance" -> s.rowSeasonalRomance
            "Summer Blockbusters" -> s.rowSeasonalSummer
            "Spooky Season Picks" -> s.rowSeasonalSpooky
            "Cozy Autumn & Thanksgiving Picks" -> s.rowSeasonalAutumn
            "Holiday Favorites" -> s.rowSeasonalHoliday
            "Critically Acclaimed Films" -> s.rowSeasonalAcclaimed
            else -> title.ifBlank { s.rowSeasonalPicksGeneric }
        }
        "new_on_digital", "np_new_on_digital" -> s.rowNewOnDigital
        // The TV tab reuses this id for its "New on Lumen" row.
        "recently_added" -> if (title == "New on Lumen") s.rowNewOnLumen else s.rowRecentlyAdded
        "need_a_good_laugh" -> s.rowNeedALaugh
        "animation_critics_love" -> s.rowAnimationCriticsLove
        "blockbuster_movies" -> s.rowBlockbusterMovies
        "movie_comedies" -> s.rowMovieComedies
        "movie_action_adventure" -> s.rowMovieActionAdventure
        "movie_horror" -> s.rowMovieHorror
        "movie_drama" -> s.rowMovieDrama
        "movie_family_animation" -> s.rowMovieFamilyAnimation
        "movie_scifi" -> s.rowMovieSciFi
        "award_winning_tv_dramas" -> s.rowAwardWinningTvDramas
        "thirty_minute_hits" -> s.rowThirtyMinuteHits
        "imaginative_tv" -> s.rowImaginativeTv
        "familiar_tv_favorites" -> s.rowFamiliarTvFavorites
        "tv_comedies" -> s.rowTvComedies
        "tv_reality" -> s.genreReality
        "tv_crime" -> s.rowTvCrime
        "collections" -> s.navCollections
        "airing_this_week", "np_airing_this_week" -> s.rowAiringThisWeek
        "coming_to_streaming_dvd", "np_coming_streaming_dvd" -> s.rowComingToStreamingDvd
        "coming_soon_tv", "np_coming_tv" -> s.rowComingSoonTv
        "watch_it_again" -> s.rowWatchItAgain
        "jellyfin_movies" -> s.rowLibraryMovies
        "jellyfin_series" -> s.rowLibraryShows
        "np_trending" -> s.rowTrendingNow
        "np_latest" -> s.rowJustAddedToServer
        else -> title
    }
}

/** SyncPlay group state as Jellyfin / SyncPlayManager report it ("Playing", "Paused", ...), localized for display. */
internal fun syncPlayStateLabel(state: String, s: UiStrings): String = when (state.lowercase()) {
    "playing" -> s.syncPlayStatePlaying
    "paused" -> s.syncPlayStatePaused
    "idle" -> s.syncPlayStateIdle
    "waiting" -> s.syncPlayStateWaiting
    else -> state
}

private const val CONTINUE_WATCHING_FOR_PREFIX = "Continue Watching for "
private const val BECAUSE_YOU_WATCHED_PREFIX = "Because you watched "
private const val BECAUSE_YOU_LIKED_PREFIX = "Because you liked "
private const val TOP_PICKS_FOR_PREFIX = "Top Picks for "
private const val DIRECTED_BY_PREFIX = "Directed by "
private const val STARRING_PREFIX = "Starring "

/** Per-genre rows: `genre_<kind>_<genreId>`, with the genre label localized. */
private fun genreRowTitle(id: String, s: UiStrings): String? {
    val (prefix, format) = listOf(
        "genre_library_" to s.rowGenreInLibrary,
        "genre_top10_movies_" to s.rowGenreTop10Movies,
        "genre_more_movies_" to s.rowGenreMoreMovies,
        "genre_top10_tv_" to s.rowGenreTop10Tv,
        "genre_more_tv_" to s.rowGenreMoreTv
    ).firstOrNull { id.startsWith(it.first) } ?: return null
    val genreId = id.removePrefix(prefix)
    val genre = GenreFilterOption.ALL_GENRES.firstOrNull { it.id == genreId } ?: return null
    return format.format(genre.localizedLabel(s))
}

/** English region suffixes the catalog appends to Top 10 titles, by ISO country code. */
private val TOP10_REGION_SUFFIXES = mapOf(
    "in the U.S. Today" to "US",
    "in the UK Today" to "GB",
    "in Canada Today" to "CA",
    "in Australia Today" to "AU",
    "in Germany Today" to "DE",
    "in France Today" to "FR",
    "in Spain Today" to "ES",
    "in Japan Today" to "JP"
)

/** "Top 10 Movies in the UK Today" -> the localized title with the country name in the UI language. */
private fun regionalTop10Title(
    title: String,
    englishPrefix: String,
    todayTitle: String,
    regionFormat: String,
    s: UiStrings
): String {
    // Not a catalog title (e.g. a hidden row in Customize Home, named from its id).
    if (!title.startsWith(englishPrefix)) return todayTitle
    val suffix = title.removePrefix(englishPrefix).trim()
    if (suffix == "Today") return todayTitle
    val region = TOP10_REGION_SUFFIXES[suffix] ?: return title
    // English keeps the catalog's own wording ("in the U.S.").
    if (s.languageCode == "en") return title
    val country = runCatching {
        java.util.Locale.Builder().setRegion(region).build()
            .getDisplayCountry(java.util.Locale.forLanguageTag(s.languageCode))
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: return title
    return regionFormat.format(country)
}

@Composable
internal fun HomeTab.localizedLabel(strings: UiStrings): String = when (this) {
    HomeTab.HOME -> strings.navHome
    HomeTab.SHOWS -> strings.navShows
    HomeTab.MOVIES -> strings.navMovies
    HomeTab.COLLECTIONS -> strings.navCollections
    HomeTab.LIVE_TV -> strings.navLiveTv
    HomeTab.NEW_AND_POPULAR -> strings.navNewAndPopular
    HomeTab.MY_LIST -> strings.navMyList
}
