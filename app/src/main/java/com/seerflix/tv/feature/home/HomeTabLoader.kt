package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Fetch only what the active tab uses. The ViewModel owns cache and generation checks. */
internal class HomeTabLoader(
    private val catalog: UnifiedCatalogRepository,
    private val visible: (List<CatalogRow>) -> List<CatalogRow>
) {
    suspend fun load(
        tab: HomeTab,
        profile: UserProfile,
        genre: GenreFilterOption,
        availability: AvailabilityFilter,
        forceRefresh: Boolean
    ): CatalogLoadBundle = coroutineScope {
        val user = profile.jellyfinUserId
        // The guide and collections have no reliable parental ratings.
        val collections = if (tab == HomeTab.COLLECTIONS && !profile.isRestricted) {
            catalog.loadBoxSetCollections(user)
        } else {
            emptyList()
        }
        val channels = if (tab == HomeTab.LIVE_TV && !profile.isRestricted) {
            catalog.loadLiveTvChannelsAndPrograms(user)
        } else {
            emptyList()
        }
        val playlists = if (tab == HomeTab.MY_LIST) async { catalog.loadPlaylists(user) } else null
        val rows = visible(rowsFor(tab, profile, genre, availability, forceRefresh))
        CatalogLoadBundle(
            rows = rows,
            collections = collections,
            playlists = playlists?.await().orEmpty(),
            liveChannels = channels,
            featured = pickInitialFeatured(rows)
        )
    }

    private suspend fun rowsFor(
        tab: HomeTab,
        profile: UserProfile,
        genre: GenreFilterOption,
        availability: AvailabilityFilter,
        forceRefresh: Boolean
    ): List<CatalogRow> = when (tab) {
        HomeTab.COLLECTIONS, HomeTab.LIVE_TV -> emptyList()
        HomeTab.NEW_AND_POPULAR -> catalog.loadNewAndPopular(
            userId = profile.jellyfinUserId,
            availabilityFilter = availability,
            activeProfile = profile,
            forceRefresh = forceRefresh
        )
        HomeTab.MY_LIST -> savedRows(catalog.loadMyList(profile.jellyfinUserId))
        HomeTab.HOME, HomeTab.SHOWS, HomeTab.MOVIES -> catalog.loadHomeRows(
            userId = profile.jellyfinUserId,
            filterType = tab.filter,
            genreFilter = genre.takeIf { it.movieGenreId != null || it.tvGenreId != null },
            availabilityFilter = availability,
            activeProfile = profile,
            forceRefresh = forceRefresh
        )
    }
}

internal fun savedRows(items: List<UnifiedMediaItem>): List<CatalogRow> = buildList {
    if (items.isEmpty()) return@buildList
    add(CatalogRow("my_list_page", "My List", RowStyle.POSTER, items))
    val (movies, shows) = items.partition { it.mediaType == MediaType.MOVIE }
    if (movies.isNotEmpty() && shows.isNotEmpty()) {
        add(CatalogRow("my_list_shows", "Saved TV Shows", RowStyle.POSTER, shows))
        add(CatalogRow("my_list_movies", "Saved Movies", RowStyle.POSTER, movies))
    }
}
