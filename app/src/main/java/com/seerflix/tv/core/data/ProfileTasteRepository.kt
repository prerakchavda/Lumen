package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.network.JellyfinItemDto

internal class ProfileTasteRepository(
    private val bridge: CatalogLibraryBridge
) {
    suspend fun tasteFor(userId: String): TasteData {
        val local = bridge.prefs.getTaste(userId)
        val serverRated = bridge.library.allLibraryItems.mapNotNull { dto ->
            val likes = dto.userData?.likes ?: return@mapNotNull null
            TasteEntry(
                mediaType = DiscoveryEngine.titleType(jellyfinMediaType(dto)),
                tmdbId = dto.providerIds["Tmdb"]?.toIntOrNull() ?: dto.providerIds["tmdb"]?.toIntOrNull(),
                jellyfinId = dto.id,
                title = dto.name,
                genres = dto.genres,
                rating = if (likes) TasteRating.LIKE else TasteRating.DISLIKE
            )
        }
        val localKeys = local.ratings.flatMap { it.keys }.toSet()
        val extra = serverRated.filter { entry -> entry.keys.none { it in localKeys } }
        return if (extra.isEmpty()) local else local.copy(ratings = extra + local.ratings)
    }

    suspend fun ratingFor(userId: String, item: UnifiedMediaItem): TasteRating? =
        tasteFor(userId).ratingFor(withLibraryId(item))

    suspend fun rateTitle(userId: String, item: UnifiedMediaItem, rating: TasteRating?): Result<TasteData> =
        runCatchingCancellable {
            val target = withLibraryId(item)
            val updated = bridge.prefs.updateTaste(userId) {
                it.withRating(target, rating, System.currentTimeMillis())
            }
            target.jellyfinId?.let { jfId ->
                bridge.gateway.sessionFor(jfId, userId)?.let { session ->
                    runCatchingCancellable {
                        if (rating == null) {
                            session.api.deleteUserItemRating(session.userId, session.raw(jfId))
                        } else {
                            session.api.updateUserItemRating(
                                session.userId,
                                session.raw(jfId),
                                likes = rating != TasteRating.DISLIKE
                            )
                        }
                    }
                }
            }
            updated
        }

    suspend fun setNotInterested(
        userId: String,
        item: UnifiedMediaItem,
        notInterested: Boolean
    ): Result<TasteData> = runCatchingCancellable {
        val target = withLibraryId(item)
        bridge.prefs.updateTaste(userId) { it.withNotInterested(target, notInterested, System.currentTimeMillis()) }
    }

    suspend fun recordRowOpen(userId: String, rowId: String) {
        runCatchingCancellable { bridge.prefs.updateTaste(userId) { it.withRowOpened(rowId) } }
    }

    suspend fun resetTaste(userId: String): Result<Unit> = runCatchingCancellable {
        bridge.prefs.updateTaste(userId) { TasteData() }
        Unit
    }

    private fun withLibraryId(item: UnifiedMediaItem): UnifiedMediaItem {
        val tmdbId = item.tmdbId
        val jfId = if (item.jellyfinId == null && tmdbId != null) {
            bridge.library.findJellyfinIdForTmdb(tmdbId, DiscoveryEngine.titleType(item.mediaType))
        } else {
            null
        }
        return if (jfId != null) item.copy(jellyfinId = jfId) else item
    }

    private fun jellyfinMediaType(dto: JellyfinItemDto): MediaType = when {
        dto.type.equals("Series", ignoreCase = true) -> MediaType.SERIES
        dto.type.equals("Episode", ignoreCase = true) -> MediaType.EPISODE
        else -> MediaType.MOVIE
    }
}
