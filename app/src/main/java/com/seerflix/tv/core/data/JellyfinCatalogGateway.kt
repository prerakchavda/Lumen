package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.JellyfinServer
import com.seerflix.tv.core.model.ServerScopedId
import com.seerflix.tv.core.network.CrossServerLinks
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.ServerSession
import com.seerflix.tv.core.network.scopedTo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Shared limits for catalog operations routed to Jellyfin servers. */
internal const val ROW_EXTRA_TIMEOUT_MS = 3_500L
internal const val OVERVIEW_BACKFILL_LIMIT = 60

/**
 * Owns Jellyfin catalog transport and server routing. The catalog orchestrator supplies the current
 * cross-server link snapshot, but this gateway never depends on the orchestrator or presentation.
 */
internal class JellyfinCatalogGateway(
    private val jellyfinApi: JellyfinApi,
    private val servers: JellyfinServers?,
    private val currentLinks: () -> CrossServerLinks
) {
    // ---------------------------------------------------------------------------------------
    // Several servers. Everything below works on server scoped ids (see ServerScopedId): the
    // home server's are plain, another server's carry its id, and each call is sent to the
    // server that owns the id with the raw id.
    // ---------------------------------------------------------------------------------------

    fun homeSession(userId: String): ServerSession = ServerSession(HOME_SERVER, jellyfinApi, userId)

    /** The session that owns [scopedId]; null when the profile has no account on that server. */
    fun sessionFor(scopedId: String, userId: String): ServerSession? =
        if (ServerScopedId.isHome(scopedId)) homeSession(userId) else servers?.sessionForItem(scopedId, userId)

    fun requireSession(scopedId: String, userId: String): ServerSession =
        sessionFor(scopedId, userId) ?: error("Not signed in to the server this title is on")

    private val links: CrossServerLinks
        get() = currentLinks()

    val hasExtraServers: Boolean
        get() = servers?.availableExtras()?.isNotEmpty() == true

    /** Best-effort call on [session]: null when it fails (an extra server is also time-boxed). */
    suspend fun <T : Any> onServer(
        session: ServerSession,
        timeoutMs: Long = DETAILS_EXTRA_TIMEOUT_MS,
        block: suspend (ServerSession) -> T
    ): T? =
        if (session.isHome) {
            runCatchingCancellable { block(session) }.getOrNull()
        } else {
            servers?.callExtra(session, timeoutMs, block)
        }

    /**
     * [onServer] for a secondary part of a screen (a row, extra credits): an extra server that is
     * offline or backing off is skipped right away, any other is time-boxed like the merged rows.
     */
    suspend fun <T : Any> onServerForRow(
        session: ServerSession,
        block: suspend (ServerSession) -> T
    ): T? {
        if (!session.isHome && servers?.isAvailable(session.id) == false) return null
        return onServer(session, ROW_EXTRA_TIMEOUT_MS, block)
    }

    /**
     * A list every server contributes to. With no extra server this is exactly [home] (result or
     * failure). Otherwise the extra servers are asked in parallel within [timeoutMs]; whatever came
     * back in time is merged with the home list (one entry per title, most recent watch state),
     * and a server that didn't answer is simply left out.
     */
    suspend fun mergedItems(
        order: CrossServerMerge.Order = CrossServerMerge.Order.SERVER,
        timeoutMs: Long = ROW_EXTRA_TIMEOUT_MS,
        extra: suspend (ServerSession) -> List<JellyfinItemDto>,
        home: suspend () -> List<JellyfinItemDto>
    ): List<JellyfinItemDto> {
        val srv = servers
        if (srv == null || srv.availableExtras().isEmpty()) return home()
        return coroutineScope {
            val extrasDeferred = async { srv.fromExtras(timeoutMs) { s -> extra(s).scopedTo(s.id) } }
            val homeResult = runCatchingCancellable { home() }
            val extraLists = extrasDeferred.await().map { it.second }
            if (homeResult.isFailure && extraLists.all { it.isEmpty() }) homeResult.getOrThrow()
            CrossServerMerge.mergeItems(listOf(homeResult.getOrDefault(emptyList())) + extraLists, links, order)
        }
    }

    suspend fun resumeDtos(userId: String, limit: Int): List<JellyfinItemDto> = mergedItems(
        order = CrossServerMerge.Order.LAST_PLAYED,
        extra = { s -> s.api.getResumeItems(userId = s.userId, limit = limit).items },
        home = { jellyfinApi.getResumeItems(userId = userId, limit = limit).items }
    ).take(limit)

    suspend fun nextUpDtos(userId: String, limit: Int): List<JellyfinItemDto> = mergedItems(
        // Next Up episodes are unplayed (no play date), so LAST_PLAYED kept the home list first and
        // take(limit) cut every other server's entries.
        order = CrossServerMerge.Order.INTERLEAVE,
        extra = { s -> s.api.getNextUp(userId = s.userId, limit = limit).items },
        home = { jellyfinApi.getNextUp(userId = userId, limit = limit).items }
    ).take(limit)

    suspend fun latestDtos(
        userId: String,
        limit: Int,
        includeItemTypes: String = "Movie,Series"
    ): List<JellyfinItemDto> {
        // DateCreated is only needed to interleave several servers' lists.
        if (!hasExtraServers) {
            return jellyfinApi.getLatestItems(
                userId = userId,
                limit = limit,
                includeItemTypes = includeItemTypes
            )
        }
        return mergedItems(
            order = CrossServerMerge.Order.DATE_CREATED,
            extra = { s ->
                s.api.getLatestItems(
                    userId = s.userId,
                    limit = limit,
                    includeItemTypes = includeItemTypes,
                    fields = LATEST_FIELDS_MERGED
                )
            },
            home = {
                jellyfinApi.getLatestItems(
                    userId = userId,
                    limit = limit,
                    includeItemTypes = includeItemTypes,
                    fields = LATEST_FIELDS_MERGED
                )
            }
        ).take(limit)
    }

    suspend fun playedDtos(userId: String, limit: Int): List<JellyfinItemDto> = mergedItems(
        order = CrossServerMerge.Order.LAST_PLAYED,
        extra = { s -> s.api.getPlayedItems(userId = s.userId, limit = limit).items },
        home = { jellyfinApi.getPlayedItems(userId = userId, limit = limit).items }
    ).take(limit)

    suspend fun favoriteDtos(userId: String): List<JellyfinItemDto> = mergedItems(
        extra = { s -> s.api.getFavoriteItems(userId = s.userId).items },
        home = { jellyfinApi.getFavoriteItems(userId = userId).items }
    )

    suspend fun searchDtos(userId: String, query: String): List<JellyfinItemDto> = mergedItems(
        extra = { s -> s.api.searchItems(s.userId, query).items },
        home = { jellyfinApi.searchItems(userId, query).items }
    )

    /** One item from the server that owns it, ids scoped; null when it can't be loaded. */
    suspend fun fetchItem(userId: String, scopedId: String): JellyfinItemDto? {
        val session = sessionFor(scopedId, userId) ?: return null
        return onServer(session) { s -> s.api.getItemDetails(s.userId, s.raw(scopedId)) }?.scopedTo(session.id)
    }

    /** Seasons of a series from every server that has it, merged by season number. */
    suspend fun seasonsAcrossServers(userId: String, seriesId: String): List<JellyfinItemDto> = coroutineScope {
        val perServer = links.copiesOf(seriesId).map { copyId ->
            async {
                val session = sessionFor(copyId, userId) ?: return@async emptyList()
                onServer(session) { s -> s.api.getSeasons(s.raw(copyId), s.userId).items }
                    ?.scopedTo(session.id).orEmpty()
            }
        }.awaitAll()
        if (perServer.size == 1) perServer.first() else CrossServerMerge.mergeSeasons(perServer).map { it.item }
    }

    /**
     * Episodes of one season from every server that has the series, merged by episode number: an
     * episode missing on one server is filled in from another.
     */
    suspend fun episodesAcrossServers(
        userId: String,
        seriesId: String,
        seasonId: String?,
        seasonNumber: Int
    ): List<JellyfinItemDto> = coroutineScope {
        val seriesCopies = links.copiesOf(seriesId)
        val perServer = seriesCopies.map { copyId ->
            async {
                val session = sessionFor(copyId, userId) ?: return@async emptyList()
                // A season id only means something on the server it came from; the other copies of
                // the series are asked for the season by its number.
                val ownSeasonId = seasonId?.takeIf { session.owns(it) }
                onServer(session) { s ->
                    // Without a season id, ask by number even on a single server: an unfiltered
                    // getEpisodes fetched every episode of the series just to keep one season.
                    if (ownSeasonId != null) {
                        s.api.getEpisodes(
                            seriesId = s.raw(copyId),
                            userId = s.userId,
                            seasonId = s.raw(ownSeasonId)
                        ).items
                    } else {
                        s.api.getEpisodesBySeasonNumber(
                            seriesId = s.raw(copyId),
                            userId = s.userId,
                            season = seasonNumber
                        ).items.filter { it.parentIndexNumber == seasonNumber }
                    }
                }?.scopedTo(session.id).orEmpty()
            }
        }.awaitAll()
        if (perServer.size == 1) perServer.first() else CrossServerMerge.mergeEpisodes(perServer).map { it.item }
    }

    /**
     * The index carries no Overview (it is most of the payload). Rows built from index items
     * back-fill it for their first [max] items with one small by-id request.
     */
    suspend fun withOverviews(
        userId: String,
        dtos: List<JellyfinItemDto>,
        max: Int = OVERVIEW_BACKFILL_LIMIT
    ): List<JellyfinItemDto> {
        val missingIds = dtos.asSequence()
            .filter { it.overview == null }
            .map { it.id }
            .distinct()
            .take(max)
            .toList()
        if (missingIds.isEmpty()) return dtos
        // One by-id request per server that owns some of the items.
        val overviews = coroutineScope {
            missingIds.groupBy { ServerScopedId.serverOf(it) }.map { (_, ids) ->
                async {
                    val session = sessionFor(ids.first(), userId) ?: return@async emptyMap()
                    onServer(session, ROW_EXTRA_TIMEOUT_MS) { s ->
                        s.api.getLibraryItems(
                            userId = s.userId,
                            fields = "Overview",
                            limit = ids.size,
                            ids = ids.joinToString(",") { s.raw(it) },
                            enableImages = false,
                            enableUserData = false,
                            enableTotalRecordCount = false
                        ).items.mapNotNull { dto -> dto.overview?.let { s.scope(dto.id) to it } }.toMap()
                    }.orEmpty()
                }
            }.awaitAll().fold(emptyMap<String, String>()) { acc, part -> if (acc.isEmpty()) part else acc + part }
        }
        if (overviews.isEmpty()) return dtos
        return dtos.map { dto -> overviews[dto.id]?.let { dto.copy(overview = it) } ?: dto }
    }

    private companion object {
        private val HOME_SERVER = JellyfinServer(id = ServerScopedId.HOME, isHome = true)
        private const val DETAILS_EXTRA_TIMEOUT_MS = 5_000L
        private const val LATEST_FIELDS_MERGED =
            "PrimaryImageAspectRatio,Overview,Genres,ProviderIds," +
                "UserData,RunTimeTicks,RemoteTrailers,MediaStreams,DateCreated"
    }
}
