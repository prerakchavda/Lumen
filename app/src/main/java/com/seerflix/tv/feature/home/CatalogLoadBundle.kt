package com.seerflix.tv.feature.home

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.UnifiedMediaItem

/** Only the row-based tabs are cached; Collections / Live TV load as before. */

internal data class CatalogLoadBundle(
    val rows: List<CatalogRow>,
    val collections: List<CollectionSummary>,
    val playlists: List<com.seerflix.tv.core.model.PlaylistSummary> = emptyList(),
    val liveChannels: List<LiveTvChannel>,
    val featured: UnifiedMediaItem?
) {
    fun hasContentFor(tab: HomeTab): Boolean = when (tab) {
        HomeTab.COLLECTIONS -> collections.isNotEmpty()
        HomeTab.LIVE_TV -> liveChannels.isNotEmpty()
        HomeTab.MY_LIST -> rows.isNotEmpty() || playlists.isNotEmpty()
        else -> rows.isNotEmpty()
    }
}
