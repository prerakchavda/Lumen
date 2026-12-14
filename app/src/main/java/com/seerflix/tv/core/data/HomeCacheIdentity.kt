package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.ServerConfig
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.feature.home.HomeTab

/** The splash preloader and tab refreshes must agree on the same profile and source set. */
internal fun SessionPreferences.homeCacheKeyFor(
    profile: UserProfile,
    tab: HomeTab,
    genre: GenreFilterOption,
    availabilityFilter: AvailabilityFilter,
    serverConfig: ServerConfig
): HomeContentCache.Key? {
    if (tab == HomeTab.COLLECTIONS || tab == HomeTab.LIVE_TV) return null
    return HomeContentCache.keyFor(
        profile = profile,
        tab = tab.name,
        genreId = genre.id,
        availability = availabilityFilter.name,
        seerrConfigured = serverConfig.isSeerrConfigured,
        // The extra servers this profile is signed in to are part of what Home shows.
        jellyfinServer = serverConfig.jellyfinUrl.ifBlank { serverConfig.jellyfinLocalUrl } +
            extraServers.filter { userIdFor(it.id) != null }.joinToString("") { "+${it.id}" },
        seerrServer = serverConfig.seerrUrl.ifBlank { serverConfig.seerrLocalUrl },
        metadataLanguage = profile.metadataLanguage.ifBlank { "en" },
        seasonKey = SeasonalCatalogEngine.activePlan(java.time.LocalDate.now()).seasonKey
    )
}
