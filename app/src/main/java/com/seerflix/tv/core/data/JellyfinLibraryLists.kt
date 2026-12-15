package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.model.JellyfinLibraryView
import com.seerflix.tv.core.model.PlaylistSummary
import com.seerflix.tv.core.model.ServerScopedId
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinCreatePlaylistRequest
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.scopedTo
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Library navigation and server-aware playlist operations. */
internal class JellyfinLibraryLists(
    private val jellyfinApi: JellyfinApi,
    private val prefs: SessionPreferences,
    private val servers: JellyfinServers?,
    private val gateway: JellyfinCatalogGateway,
    private val library: JellyfinLibraryIndexRepository,
    private val mapper: CatalogItemMapper
) {
    /**
     * Loads all video-capable Jellyfin libraries across the home server and any extra connected
     * servers. Explicitly excludes non-video libraries (music, photos, books) to keep Lumen video-focused.
     */
    suspend fun loadUserLibraryViews(userId: String): List<JellyfinLibraryView> = coroutineScope {
        val extrasDeferred = async {
            servers?.fromExtras(ROW_EXTRA_TIMEOUT_MS) { s ->
                s.api.getUserViews(s.userId).items
                    .filter { JellyfinMediaPolicy.isVideoCapableLibrary(it.collectionType) }
                    .map { dto ->
                        JellyfinLibraryView(
                            id = s.scope(dto.id),
                            name = dto.name,
                            collectionType = dto.collectionType,
                            serverName = s.server.name.takeIf { it.isNotBlank() }
                        )
                    }
            }.orEmpty().flatMap { it.second }
        }
        val homeViews = runCatchingCancellable {
            jellyfinApi.getUserViews(userId).items
                .filter { JellyfinMediaPolicy.isVideoCapableLibrary(it.collectionType) }
                .map { dto ->
                    JellyfinLibraryView(
                        id = dto.id,
                        name = dto.name,
                        collectionType = dto.collectionType
                    )
                }
        }.getOrDefault(emptyList())
        val extraViews = extrasDeferred.await()
        if (extraViews.isEmpty()) {
            homeViews
        } else {
            val homeName = prefs.cachedServers.firstOrNull { it.isHome }?.name?.takeIf { it.isNotBlank() }
            homeViews.map { it.copy(serverName = homeName) } + extraViews
        }
    }

    suspend fun loadPlaylists(userId: String): List<PlaylistSummary> = coroutineScope {
        val dtos = runCatchingCancellable {
            jellyfinApi.getPlaylists(userId = userId).items
        }.getOrDefault(emptyList())
        val base = prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }
        dtos.map { dto ->
            PlaylistSummary(
                id = dto.id,
                name = dto.name,
                itemCount = dto.childCount ?: 0,
                posterUrl = mapper.jellyfinPrimaryUrl(base, dto),
                backdropUrl = mapper.jellyfinBackdropUrl(base, dto),
                overview = dto.overview.orEmpty()
            )
        }
    }

    suspend fun loadPlaylistItems(
        userId: String,
        playlistId: String,
        activeProfile: UserProfile? = null
    ): List<UnifiedMediaItem> {
        val session = gateway.requireSession(playlistId, userId)
        // Time-boxed on another server: a slow or offline one mustn't hang the screen.
        val items = gateway.onServer(session) { s ->
            s.api.getPlaylistItems(
                playlistId = s.raw(playlistId),
                userId = s.userId
            ).items
        }.orEmpty().scopedTo(session.id).map { mapper.mapJellyfinItem(it) }
        return ContentRatingHelper.filterForProfile(items, activeProfile)
    }

    suspend fun createPlaylist(
        userId: String,
        name: String,
        initialItemIds: List<String> = emptyList()
    ): Result<String> = runCatchingCancellable {
        // Playlists live on the home server: use each title's home copy.
        val rawIds = initialItemIds
            .mapNotNull { id -> library.links.copiesOf(id).firstOrNull { ServerScopedId.isHome(it) } }
            .map { ServerScopedId.rawOf(it) }
            .distinct()
        if (initialItemIds.isNotEmpty() && rawIds.isEmpty()) throw PlaylistServerMismatchException()
        val resp = jellyfinApi.createPlaylist(
            JellyfinCreatePlaylistRequest(
                name = name.trim(),
                ids = rawIds,
                userId = userId,
                mediaType = "Video"
            )
        )
        resp.id
    }

    suspend fun addToPlaylist(
        userId: String,
        playlistId: String,
        itemIds: List<String>
    ): Result<Unit> = runCatchingCancellable {
        val session = gateway.requireSession(playlistId, userId)
        // An id from another server means nothing to the playlist's server: use that server's
        // copy of the title, and fail loudly instead of a silent no-op when it has none.
        val rawIds = itemIds
            .mapNotNull { id -> library.links.copiesOf(id).firstOrNull { session.owns(it) } }
            .map { session.raw(it) }
            .filter { it.isNotBlank() }
            .distinct()
        if (rawIds.isEmpty()) {
            if (itemIds.isNotEmpty()) throw PlaylistServerMismatchException()
            return@runCatchingCancellable
        }
        session.api.addItemsToPlaylist(
            playlistId = session.raw(playlistId),
            ids = rawIds.joinToString(","),
            userId = session.userId
        )
    }

    suspend fun removeFromPlaylist(
        userId: String,
        playlistId: String,
        entryIds: List<String>
    ): Result<Unit> = runCatchingCancellable {
        val session = gateway.requireSession(playlistId, userId)
        val cleanIds = entryIds.filter { it.isNotBlank() }
        if (cleanIds.isEmpty()) return@runCatchingCancellable
        session.api.removeItemsFromPlaylist(
            playlistId = session.raw(playlistId),
            entryIds = cleanIds.joinToString(",")
        )
    }
}
