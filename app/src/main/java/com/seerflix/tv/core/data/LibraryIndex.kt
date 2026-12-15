package com.seerflix.tv.core.data

import com.seerflix.tv.core.network.CrossServerLinks
import com.seerflix.tv.core.network.JellyfinItemDto

/**
 * Snapshot of one Jellyfin user's owned Movies/Series plus the lookup maps derived from it.
 * Swapped atomically so readers never see a half-built index.
 */
internal class LibraryIndex(
    val userId: String,
    val items: List<JellyfinItemDto>,
    val fetchedAtMs: Long,
    /** false = placeholder after a failed first fetch for this user (not a usable copy). */
    val isUsable: Boolean,
    /** Which items are the same title on another server ([items] lists each title once). */
    val links: CrossServerLinks = CrossServerLinks.EMPTY
) {
    val movies: Map<Int, JellyfinItemDto>
    val series: Map<Int, JellyfinItemDto>
    val seriesTmdbByJellyfinId: Map<String, Int>
    /** Owned series by Jellyfin id, every server's copy included (episode rating/genre fallback). */
    val seriesById: Map<String, JellyfinItemDto>
    val byId: Map<String, JellyfinItemDto> by lazy(LazyThreadSafetyMode.PUBLICATION) { items.associateBy { it.id } }

    init {
        val m = HashMap<Int, JellyfinItemDto>(items.size)
        val s = HashMap<Int, JellyfinItemDto>(items.size)
        val byId = HashMap<String, JellyfinItemDto>()
        items.forEach { dto ->
            if (dto.type.equals("Series", ignoreCase = true)) {
                links.copiesOf(dto.id).forEach { copyId -> byId.putIfAbsent(copyId, dto) }
            }
            val tmdb = dto.providerIds["Tmdb"]?.toIntOrNull()
                ?: dto.providerIds["tmdb"]?.toIntOrNull()
            if (tmdb != null) {
                when {
                    dto.type.equals("Movie", ignoreCase = true) -> m[tmdb] = dto
                    dto.type.equals("Series", ignoreCase = true) -> s[tmdb] = dto
                }
            }
        }
        val bySeriesId = HashMap<String, Int>(s.size)
        s.forEach { (tmdb, dto) ->
            // Every copy of the series resolves to the same TMDB id.
            links.copiesOf(dto.id).forEach { copyId -> bySeriesId.putIfAbsent(copyId, tmdb) }
        }
        movies = m
        series = s
        seriesTmdbByJellyfinId = bySeriesId
        seriesById = byId
    }
}

