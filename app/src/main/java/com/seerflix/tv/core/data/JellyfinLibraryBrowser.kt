package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.LibraryPage
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.ServerSession
import com.seerflix.tv.core.network.scopedTo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Owns single- and multi-server library paging, genre filters and merge-cursor lifecycle. */
internal class JellyfinLibraryBrowser(
    private val jellyfinApi: JellyfinApi,
    private val servers: JellyfinServers?,
    private val gateway: JellyfinCatalogGateway,
    private val library: JellyfinLibraryIndexRepository,
    private val itemMapper: CatalogItemMapper
) {
    suspend fun browseLibrary(
        userId: String,
        parentId: String?,
        includeItemTypes: String,
        sortBy: String,
        sortOrder: String,
        filters: String?,
        genre: String?,
        nameStartsWith: String?,
        nameLessThan: String?,
        maxOfficialRating: String?,
        startIndex: Int,
        limit: Int,
        recursive: Boolean = true,
        years: String? = null
    ): LibraryPage {
        // An individual library (parentId) routes directly to the server that owns it (home or extra);
        // the global All Movies / All Shows grids interleave every connected server's titles.
        val extras = if (parentId == null && recursive) servers?.availableExtras().orEmpty() else emptyList()
        if (extras.isNotEmpty()) {
            return browseMerged(
                userId, extras, includeItemTypes, sortBy, sortOrder, filters, genre,
                nameStartsWith, nameLessThan, maxOfficialRating, startIndex, limit, years
            )
        }
        val session = if (parentId != null) gateway.requireSession(parentId, userId) else gateway.homeSession(userId)
        val resp = session.api.browseItems(
            userId = session.userId,
            parentId = parentId?.let { session.raw(it) },
            includeItemTypes = includeItemTypes,
            recursive = recursive,
            sortBy = sortBy,
            sortOrder = sortOrder,
            filters = filters,
            genres = genre,
            years = years,
            nameStartsWith = nameStartsWith,
            nameLessThan = nameLessThan,
            maxOfficialRating = maxOfficialRating,
            startIndex = startIndex,
            limit = limit
        )
        return LibraryPage(
            resp.items.scopedTo(session.id).map { itemMapper.mapJellyfinItem(it) },
            resp.totalRecordCount
        )
    }

    suspend fun loadGenres(userId: String, parentId: String?, includeItemTypes: String): List<String> = coroutineScope {
        if (parentId != null) {
            val session = gateway.sessionFor(parentId, userId) ?: return@coroutineScope emptyList()
            // Time-boxed on another server, like the merged lookup below.
            return@coroutineScope gateway.onServer(session, ROW_EXTRA_TIMEOUT_MS) { s ->
                s.api.getGenres(
                    userId = s.userId,
                    parentId = s.raw(parentId),
                    includeItemTypes = includeItemTypes
                ).items.map { it.name }.filter { it.isNotBlank() }
            }.orEmpty()
        }
        val extraDeferred = async {
            servers?.fromExtras(ROW_EXTRA_TIMEOUT_MS) { s ->
                s.api.getGenres(userId = s.userId, includeItemTypes = includeItemTypes).items.map { it.name }
            }.orEmpty().flatMap { it.second }
        }
        val home = runCatchingCancellable {
            jellyfinApi.getGenres(userId = userId, parentId = null, includeItemTypes = includeItemTypes)
                .items.map { it.name }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
        val extra = extraDeferred.await().filter { it.isNotBlank() }
        if (extra.isEmpty()) {
            home
        } else {
            (home + extra).distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
        }
    }

    private class BrowseStream(val session: ServerSession) {
        val buffer = ArrayDeque<JellyfinItemDto>()
        var nextStart = 0
        var total = 0
        var exhausted = false
    }

    /** Where an interleaved library grid is up to: one paging cursor per server. */
    private class MergedBrowse(val signature: String, val streams: List<BrowseStream>) {
        var emitted = 0
        var duplicates = 0
        var turn = 0
        val seen = HashSet<String>()
    }

    private var mergedBrowse: MergedBrowse? = null
    private val browseMutex = Mutex()

    /**
     * One page of a grid that spans several servers. Each server pages through its own sorted
     * list; the pages are interleaved in the same order, and a title that was already listed from
     * another server is skipped. A server that stops answering just ends its part of the grid.
     */
    private suspend fun browseMerged(
        userId: String,
        extras: List<ServerSession>,
        includeItemTypes: String,
        sortBy: String,
        sortOrder: String,
        filters: String?,
        genre: String?,
        nameStartsWith: String?,
        nameLessThan: String?,
        maxOfficialRating: String?,
        startIndex: Int,
        limit: Int,
        years: String? = null
    ): LibraryPage = browseMutex.withLock {
        val signature = listOf(
            userId, includeItemTypes, sortBy, sortOrder, filters, genre, years, nameStartsWith, nameLessThan,
            maxOfficialRating, extras.joinToString(",") { "${it.id}:${it.userId}" }
        ).joinToString("|")
        var state = mergedBrowse
        if (state == null || state.signature != signature || state.emitted != startIndex) {
            state = MergedBrowse(
                signature,
                listOf(BrowseStream(gateway.homeSession(userId))) + extras.map { BrowseStream(it) }
            )
            mergedBrowse = state
        }
        val comparator = CrossServerMerge.browseComparator(sortBy, sortOrder.equals("Descending", ignoreCase = true))
        val pageLinks = library.links

        suspend fun refill(stream: BrowseStream) {
            if (stream.exhausted || stream.buffer.isNotEmpty()) return
            suspend fun page(s: ServerSession) = s.api.browseItems(
                userId = s.userId,
                includeItemTypes = includeItemTypes,
                sortBy = sortBy,
                sortOrder = sortOrder,
                filters = filters,
                genres = genre,
                years = years,
                nameStartsWith = nameStartsWith,
                nameLessThan = nameLessThan,
                maxOfficialRating = maxOfficialRating,
                startIndex = stream.nextStart,
                limit = limit,
                fields = BROWSE_FIELDS_MERGED
            )
            // The home server failing is an error, as before; another server failing ends its part.
            val resp = if (stream.session.isHome) {
                page(stream.session)
            } else {
                servers?.callExtra(stream.session, ROW_EXTRA_TIMEOUT_MS) { page(it) }
            }
            if (resp == null) {
                stream.exhausted = true
                return
            }
            stream.total = resp.totalRecordCount
            stream.nextStart += resp.items.size
            stream.buffer.addAll(resp.items.scopedTo(stream.session.id))
            if (resp.items.size < limit || stream.nextStart >= resp.totalRecordCount) stream.exhausted = true
        }

        suspend fun next(): JellyfinItemDto? {
            while (true) {
                coroutineScope { state.streams.map { async { refill(it) } }.awaitAll() }
                val ready = state.streams.filter { it.buffer.isNotEmpty() }
                if (ready.isEmpty()) return null
                val pick = if (comparator != null) {
                    ready.minWithOrNull { a, b -> comparator.compare(a.buffer.first(), b.buffer.first()) }!!
                } else {
                    // No comparable order (Random): take turns.
                    ready[state.turn++ % ready.size]
                }
                val dto = pick.buffer.removeFirst()
                val keys = listOf("id:${pageLinks.canonical(dto.id)}") + CrossServerMerge.providerKeys(dto)
                if (keys.any { it in state.seen }) {
                    state.duplicates++
                    continue
                }
                state.seen.addAll(keys)
                return dto
            }
        }

        // The grid normally asks for consecutive pages; after anything else, catch up from the top.
        while (state.emitted < startIndex) {
            next() ?: break
            state.emitted++
        }
        val items = ArrayList<JellyfinItemDto>(limit)
        while (items.size < limit) {
            items += next() ?: break
            state.emitted++
        }
        val finished = state.streams.all { it.exhausted && it.buffer.isEmpty() }
        val total = if (finished) {
            state.emitted
        } else {
            maxOf(state.emitted + 1, state.streams.sumOf { it.total } - state.duplicates)
        }
        LibraryPage(items.map { itemMapper.mapJellyfinItem(it) }, total)
    }

    private companion object {
        private const val BROWSE_FIELDS_MERGED =
            "ProviderIds,ProductionYear,OfficialRating,CommunityRating," +
                "UserData,PrimaryImageAspectRatio,Genres,RunTimeTicks,SortName,DateCreated"
    }
}
