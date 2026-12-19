package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.DiscoveryEngine
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile

private val MY_LIST_ROWS = setOf("my_list", "my_list_page")
private val MY_LIST_SPLIT_ROWS = setOf("my_list_shows", "my_list_movies")

/** Rows about the profile's own viewing: a disliked or dismissed title stays in them. */
private val PERSONAL_ROWS = MY_LIST_ROWS + MY_LIST_SPLIT_ROWS + setOf("continue_watching", "next_up", "watch_it_again")

/** Kids / rating-limited profiles have no Live TV or Collections tab: those open Home instead. */
internal fun tabAllowedFor(profile: UserProfile?, tab: HomeTab): HomeTab {
    val restrictedTab = tab == HomeTab.LIVE_TV || tab == HomeTab.COLLECTIONS
    return if (profile?.isRestricted == true && restrictedTab) HomeTab.HOME else tab
}

/** Applies [transform] to every copy of the title with [itemId] on the page. */
internal fun List<CatalogRow>.mapItem(
    itemId: String,
    transform: (UnifiedMediaItem) -> UnifiedMediaItem
): List<CatalogRow> = map { row ->
    row.copy(items = row.items.map { if (it.id == itemId) transform(it) else it })
}

internal fun UnifiedMediaItem?.ifId(itemId: String, transform: (UnifiedMediaItem) -> UnifiedMediaItem) =
    if (this?.id == itemId) transform(this) else this

/**
 * [target] was added to or removed from My List: the My List rows gain or lose it (an emptied
 * row disappears) and every other copy of the title shows the new state.
 */
internal fun List<CatalogRow>.withMyListChange(target: UnifiedMediaItem, inList: Boolean): List<CatalogRow> =
    map { row ->
        val items = when {
            row.id in MY_LIST_ROWS && inList ->
                (listOf(target.copy(isInMyList = true)) + row.items).distinctBy { it.id }
            row.id in MY_LIST_ROWS -> row.items.filterNot { it.id == target.id }
            // My List tab split rows must also drop the removed title.
            !inList && row.id in MY_LIST_SPLIT_ROWS -> row.items.filterNot { it.id == target.id }
            else -> row.items.map { if (it.id == target.id) it.copy(isInMyList = inList) else it }
        }
        row.copy(items = items)
    }.filter { it.items.isNotEmpty() }

/** Takes a title out of every discovery row on screen (personal rows like My List keep it). */
internal fun List<CatalogRow>.withoutDiscoveryTitle(item: UnifiedMediaItem): List<CatalogRow> {
    val key = DiscoveryEngine.identity(item)
    return map { row ->
        if (row.id in PERSONAL_ROWS) {
            row
        } else {
            row.copy(items = row.items.filterNot { DiscoveryEngine.identity(it) == key })
        }
    }.filter { it.items.isNotEmpty() }
}

/** Drops [itemId] from Continue Watching; the row goes when it was the last title in it. */
internal fun List<CatalogRow>.withoutContinueWatching(itemId: String): List<CatalogRow> = mapNotNull { row ->
    if (row.id != "continue_watching") return@mapNotNull row
    row.items.filterNot { it.id == itemId }.takeIf { it.isNotEmpty() }?.let { row.copy(items = it) }
}

/** Marks every copy of the [requested] title (same item, or same TMDB title) as pending in HD or 4K. */
internal fun pendingRequestMarker(requested: UnifiedMediaItem, is4k: Boolean): (UnifiedMediaItem) -> UnifiedMediaItem =
    { current ->
        val sameTitle = current.tmdbId == requested.tmdbId && current.mediaType == requested.mediaType
        when {
            current.id != requested.id && !sameTitle -> current
            is4k -> current.copy(uhdStatus = AvailabilityTier.PENDING)
            else -> current.copy(hdStatus = AvailabilityTier.PENDING)
        }
    }
