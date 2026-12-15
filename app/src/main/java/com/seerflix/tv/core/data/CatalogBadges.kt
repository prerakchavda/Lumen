package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem

/** Index one refresh so matching cards across rows needs no per-card lists or string keys. */
internal class CatalogBadges(
    top10Movies: List<UnifiedMediaItem>,
    top10Tv: List<UnifiedMediaItem>,
    latestItems: List<UnifiedMediaItem>,
    airingThisWeek: List<UnifiedMediaItem>
) {
    private val movies = top10Movies.mapNotNullTo(mutableSetOf()) { it.tmdbId }
    private val series = top10Tv.mapNotNullTo(mutableSetOf()) { it.tmdbId }
    private val episodes = PlayableIndex(airingThisWeek)
    private val seasons = PlayableIndex(latestItems.filter { it.mediaType == MediaType.SERIES })
    private val additions = PlayableIndex(latestItems.filter { it.mediaType == MediaType.MOVIE })

    fun decorate(rows: List<CatalogRow>): List<CatalogRow> = rows.map { row ->
        if (row.style == RowStyle.CONTINUE_WATCHING) row else row.copy(items = row.items.map(::decorateItem))
    }

    private fun decorateItem(item: UnifiedMediaItem): UnifiedMediaItem {
        if (item.boxSetId != null) return item
        val ranked = when (item.mediaType) {
            MediaType.MOVIE -> item.tmdbId in movies
            MediaType.SERIES -> item.tmdbId in series
            MediaType.EPISODE -> false
        }
        val label = when {
            !item.upcomingBadgeLabel.isNullOrBlank() -> item.netflixBadgeLabel
            item in episodes -> "New Episode"
            item in seasons -> "New Season"
            item in additions -> "Recently Added"
            else -> item.netflixBadgeLabel
        }
        return if (ranked == item.isTop10 && label == item.netflixBadgeLabel) {
            item
        } else {
            item.copy(isTop10 = ranked, netflixBadgeLabel = label)
        }
    }
}

private class PlayableIndex(items: List<UnifiedMediaItem>) {
    private val libraryIds = mutableSetOf<String>()
    private val tmdbIds = mutableMapOf<MediaType, MutableSet<Int>>()

    init {
        items.filter { it.isPlayable }.forEach { item ->
            item.jellyfinId?.let(libraryIds::add)
            item.tmdbId?.let { tmdbIds.getOrPut(item.mediaType) { mutableSetOf() }.add(it) }
        }
    }

    operator fun contains(item: UnifiedMediaItem): Boolean =
        item.jellyfinId in libraryIds || item.tmdbId in tmdbIds[item.mediaType].orEmpty()
}
