package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.scopedTo

internal class CatalogCollections(
    private val jellyfinApi: JellyfinApi,
    private val seerrApi: SeerrApi,
    private val prefs: SessionPreferences,
    private val gateway: JellyfinCatalogGateway,
    private val library: JellyfinLibraryIndexRepository,
    private val mapper: CatalogItemMapper
) {
    private val metaLang get() = prefs.cachedMetadataLanguage.ifBlank { "en" }

    private fun releaseKey(item: UnifiedMediaItem): String =
        item.releaseDate?.takeIf { it.isNotBlank() } ?: item.releaseYear ?: "9999"

    suspend fun loadBoxSetCollections(userId: String): List<CollectionSummary> {
        val base = prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }
        val merged = gateway.hasExtraServers
        val boxSets = runCatchingCancellable {
            gateway.mergedItems(
                extra = { s -> s.api.getCollections(userId = s.userId).items },
                home = { jellyfinApi.getCollections(userId = userId).items }
            )
        }.getOrDefault(emptyList())
        return boxSets.map { dto ->
            val tmdbColId = dto.providerIds["TmdbCollection"]?.toIntOrNull()
                ?: dto.providerIds["Tmdb"]?.toIntOrNull()
                ?: dto.providerIds["tmdb"]?.toIntOrNull()
            val backdrop = mapper.jellyfinBackdropUrl(base, dto)
                ?: mapper.jellyfinPrimaryUrl(base, dto, maxWidth = 1280)
            CollectionSummary(
                id = dto.id,
                tmdbCollectionId = tmdbColId,
                name = dto.name,
                overview = dto.overview.orEmpty(),
                posterUrl = mapper.jellyfinPrimaryUrl(base, dto),
                backdropUrl = backdrop,
                ownedCount = dto.childCount ?: 0,
                totalCount = null
            )
        }.let { all ->
            // The same collection on two servers is listed once (the home server's comes first).
            if (!merged) {
                all
            } else {
                all.distinctBy { c ->
                    c.tmdbCollectionId?.let { "tmdb:$it" } ?: "name:${c.name.trim().lowercase()}"
                }
            }
        }
    }

    suspend fun loadBoxSetDetails(
        userId: String,
        boxSetId: String,
        fallbackTitle: String = "Collection",
        tmdbCollectionIdHint: Int? = null
    ): CollectionSummary? {
        library.ensureLibraryIndex(userId)
        val ownedDtos = gateway.sessionFor(boxSetId, userId)?.let { session ->
            gateway.onServer(session) { s ->
                s.api.getCollectionItems(userId = s.userId, parentId = s.raw(boxSetId)).items
            }?.scopedTo(session.id)
        }.orEmpty()
        val ownedItems = ownedDtos
            .map { mapper.mapJellyfinItem(it) }
            .sortedBy(::releaseKey)

        val resolvedColId = if (prefs.isSeerrConfigured) {
            tmdbCollectionIdHint ?: ownedItems
                .firstOrNull { it.mediaType == MediaType.MOVIE && it.tmdbId != null }
                ?.tmdbId
                ?.let { movieTmdb ->
                    runCatchingCancellable {
                        seerrApi.getMovieDetails(movieTmdb, language = metaLang).resolvedCollection?.id
                    }.getOrNull()
                }
        } else {
            null
        }

        if (resolvedColId != null) {
            val saga = loadCollectionSaga(userId, resolvedColId)
            if (saga != null && saga.items.isNotEmpty()) {
                return mergeSaga(saga, ownedItems, boxSetId, fallbackTitle)
            }
        }

        return ownedSummary(ownedItems, boxSetId, resolvedColId, fallbackTitle)
    }

    private fun ownedSummary(
        ownedItems: List<UnifiedMediaItem>,
        boxSetId: String,
        resolvedColId: Int?,
        fallbackTitle: String
    ): CollectionSummary? {
        val first = ownedItems.firstOrNull() ?: return null
        return CollectionSummary(
            id = boxSetId,
            tmdbCollectionId = resolvedColId,
            name = fallbackTitle,
            overview = first.overview.orEmpty(),
            posterUrl = first.posterUrl,
            backdropUrl = first.backdropUrl,
            ownedCount = ownedItems.size,
            totalCount = null,
            items = ownedItems
        )
    }

    suspend fun loadCollectionSaga(
        userId: String,
        collectionId: Int,
        activeProfile: UserProfile? = null
    ): CollectionSummary? {
        if (!prefs.isSeerrConfigured) return null
        library.ensureLibraryIndex(userId)
        return runCatchingCancellable {
            seerrApi.getCollectionDetails(collectionId, language = metaLang)
        }.getOrNull()?.let { dto ->
            val items = ContentRatingHelper.filterForProfile(
                dto.parts
                    .map { mapper.mapSeerrResult(it, MediaType.MOVIE) }
                    .sortedBy(::releaseKey),
                activeProfile
            )
            val ownedCount = items.count { it.isPlayable }
            CollectionSummary(
                id = "tmdb_col_${dto.id}",
                tmdbCollectionId = dto.id,
                name = dto.name,
                overview = dto.overview.orEmpty(),
                posterUrl = MediaImageUrls.tmdbPoster(dto.posterPath) ?: items.firstOrNull()?.posterUrl,
                backdropUrl = MediaImageUrls.tmdbBackdrop(dto.backdropPath) ?: items.firstOrNull()?.backdropUrl,
                ownedCount = ownedCount,
                totalCount = items.size,
                items = items
            )
        }
    }

    private fun mergeSaga(
        saga: CollectionSummary,
        ownedItems: List<UnifiedMediaItem>,
        boxSetId: String,
        fallbackTitle: String
    ): CollectionSummary {
        val ownedByTmdb = ownedItems.filter { it.tmdbId != null }.associateBy { it.tmdbId!! }
        val sagaTmdbIds = saga.items.mapNotNull { it.tmdbId }.toSet()
        val mergedSaga = saga.items.map { part ->
            val owned = part.tmdbId?.let { ownedByTmdb[it] }
            owned ?: part
        }
        val extras = ownedItems.filter { it.tmdbId == null || it.tmdbId !in sagaTmdbIds }
        val combined = (mergedSaga + extras)
            .sortedBy(::releaseKey)
        return saga.copy(
            id = boxSetId,
            name = fallbackTitle.ifBlank { saga.name },
            ownedCount = combined.count { it.isPlayable },
            totalCount = combined.size,
            items = combined
        )
    }
}
