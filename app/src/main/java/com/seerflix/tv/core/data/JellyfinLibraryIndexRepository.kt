package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.CrossServerLinks
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.ServerSession
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.scopedTo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal enum class IndexPolicy {
    /** Serve any usable copy now and refresh in the background when stale; block only with no copy. */
    STALE_WHILE_REVALIDATE,

    /** Block until a copy younger than the TTL exists. */
    BLOCK_IF_STALE,

    /** Always refetch (user pressed Refresh). */
    FORCE
}

/** Owns library-index persistence, refresh, cross-server merging and profile-scoped lookups. */
internal class JellyfinLibraryIndexRepository(
    private val jellyfinApi: JellyfinApi,
    private val prefs: SessionPreferences,
    private val indexStore: LibraryIndexStore?,
    private val servers: JellyfinServers?,
    private val indexScope: CoroutineScope
) {
    @Volatile
    private var libraryIndex: LibraryIndex? = null

    /** The Jellyfin user the app most recently asked the index for; fetches for others never install. */
    @Volatile
    private var requestedIndexUserId: String? = null

    /**
     * The index, unless it belongs to another Jellyfin user than the one last asked for (right
     * after a profile switch, before the new user's copy is in): never match against another
     * user's library.
     */
    private val currentIndex: LibraryIndex?
        get() = libraryIndex?.takeIf { idx -> requestedIndexUserId.let { it == null || it == idx.userId } }

    val tmdbToJellyfinMovie: Map<Int, JellyfinItemDto>
        get() = currentIndex?.movies.orEmpty()
    val tmdbToJellyfinSeries: Map<Int, JellyfinItemDto>
        get() = currentIndex?.series.orEmpty()
    val allLibraryItems: List<JellyfinItemDto>
        get() = currentIndex?.items.orEmpty()

    /** Index fetches outlive the (cancellable) caller that started them: others may be awaiting. */
    private val indexLock = Any()
    private var indexFetch: Pair<String, Deferred<LibraryIndex?>>? = null
    private var backgroundIndexRefresh: Job? = null
    private val indexDiskMutex = Mutex()

    val links: CrossServerLinks get() = currentIndex?.links ?: CrossServerLinks.EMPTY
    val itemsById: Map<String, JellyfinItemDto> get() = currentIndex?.byId.orEmpty()

    fun findJellyfinIdForTmdb(tmdbId: Int, mediaType: MediaType): String? {
        return when (mediaType) {
            MediaType.MOVIE -> tmdbToJellyfinMovie[tmdbId]?.id
            MediaType.SERIES, MediaType.EPISODE -> tmdbToJellyfinSeries[tmdbId]?.id
        }
    }

    /**
     * Whether [profile] may see the owned movie / series [jellyfinId], with the same rating check
     * as every row (e.g. a launcher "Ready" promotion made while another profile was active).
     * A restricted profile is not allowed a title the current library index doesn't know.
     */
    fun isLibraryTitleAllowed(jellyfinId: String, profile: UserProfile?): Boolean {
        if (profile == null || !profile.isRestricted) return true
        val dto = currentIndex?.items?.firstOrNull { it.id == jellyfinId } ?: return false
        return ContentRatingHelper.isAllowed(dto.officialRating, dto.genres, profile)
    }

    /**
     * The indexed parent series of an episode whose own rating or genres are missing: Jellyfin keeps
     * them on the series, and an unrated episode would be hidden from every restricted profile.
     */
    fun seriesForRatingFallback(dto: JellyfinItemDto): JellyfinItemDto? {
        if (!dto.officialRating.isNullOrBlank() && dto.genres.isNotEmpty()) return null
        val seriesId = dto.seriesId?.takeIf { it.isNotBlank() } ?: return null
        return currentIndex?.seriesById?.get(seriesId)
    }

    /** TMDB id of an owned series given its Jellyfin item id (episodes only carry their own TMDB id). */
    fun seriesTmdbIdFor(seriesId: String?): Int? {
        if (seriesId.isNullOrBlank()) return null
        return currentIndex?.seriesTmdbByJellyfinId?.get(seriesId)
    }

    /**
     * Loads the persisted library index from disk into memory without triggering a network fetch.
     * Called during the startup splash so the in-memory lookup maps are hot before Home renders.
     */
    suspend fun warmLibraryIndexFromDisk(userId: String) {
        if (userId.isBlank()) return
        selectIndexUser(userId)
        syncIndexWithServers(userId)
        runCatchingCancellable { currentOrDiskIndex(userId) }
    }

    // The index is deliberately NOT filtered by MaxOfficialRating: it is used to match Seerr
    // results to owned items. If restricted titles were dropped here, an R-rated movie that is
    // in the library would surface in discovery rows as an unrated, "requestable" Seerr item and
    // slip past the parental filter. Rating filtering is applied client-side to every row
    // (ContentRatingHelper) using the matched item's OfficialRating instead.
    suspend fun ensureLibraryIndex(
        userId: String,
        policy: IndexPolicy = IndexPolicy.STALE_WHILE_REVALIDATE
    ) {
        selectIndexUser(userId)
        val serverWithoutIndex = syncIndexWithServers(userId)
        if (policy == IndexPolicy.FORCE) {
            startIndexFetch(userId).await()
            return
        }
        val current = currentOrDiskIndex(userId)
        if (current == null) {
            // No copy at all for this user (first run, or a profile switch with no disk copy).
            startIndexFetch(userId).await()
            return
        }
        if (serverWithoutIndex && syncIndexWithServers(userId)) {
            // A server was just added (or signed in to) and nothing of it is cached yet: fetch
            // only the missing shares (not the whole home library again), and at most once per
            // cooldown per server, so a server whose library query keeps failing can't make every
            // screen load wait on it.
            fetchMissingExtraParts(userId)
        }
        if (System.currentTimeMillis() - current.fetchedAtMs < LIBRARY_INDEX_TTL_MS) return
        if (policy == IndexPolicy.BLOCK_IF_STALE) {
            startIndexFetch(userId).await()
        } else {
            scheduleBackgroundIndexRefresh(userId)
        }
    }

    /** One server's share of the index; its item ids are already server scoped. */
    private class IndexPart(val ownerKey: String, val items: List<JellyfinItemDto>, val fetchedAtMs: Long)

    /** The home server's share of the current index, kept so the other shares can be re-merged. */
    @Volatile
    private var homeIndexPart: IndexPart? = null
    private val extraIndexParts = java.util.concurrent.ConcurrentHashMap<String, IndexPart>()

    /** The extra servers the current index was merged for (ids + accounts). */
    @Volatile
    private var indexServersSignature: String = ""

    private fun extraPartKey(userId: String, session: ServerSession) = "$userId@${session.id}:${session.userId}"
    private fun extraStoreUser(userId: String, session: ServerSession) = "$userId@${session.id}"
    private fun extraStoreServer(session: ServerSession) = "${session.server.cacheKey}|${session.userId}"

    /**
     * The index for [userId]: the home server's titles plus those of every extra server that is
     * usable right now, each title once (see [CrossServerMerge]). A server that is offline or needs
     * a new sign-in is left out, so nothing that can't be played is offered.
     */
    private fun buildIndex(userId: String, home: IndexPart): LibraryIndex {
        val extraParts = servers?.availableExtras().orEmpty().mapNotNull { session ->
            extraIndexParts[session.id]?.takeIf { it.ownerKey == extraPartKey(userId, session) }?.items
        }
        if (extraParts.isEmpty()) return LibraryIndex(userId, home.items, home.fetchedAtMs, isUsable = true)
        val merged = CrossServerMerge.mergeLibrary(listOf(home.items) + extraParts)
        return LibraryIndex(userId, merged.items, home.fetchedAtMs, isUsable = true, links = merged.links)
    }

    /** Publish only the selected user's links, even while an older fetch is still in flight. */
    private fun selectIndexUser(userId: String) {
        synchronized(indexLock) {
            if (requestedIndexUserId != userId) {
                backgroundIndexRefresh?.cancel()
                backgroundIndexRefresh = null
                requestedIndexUserId = userId
                servers?.links = currentIndex?.links ?: CrossServerLinks.EMPTY
            }
        }
    }

    /** Call with [indexLock] held. */
    private fun installIndex(index: LibraryIndex) {
        libraryIndex = index
        servers?.links = index.links
    }

    /**
     * Keeps the index in step with the extra servers: when one was added, removed, went offline or
     * came back, the cached shares are re-merged right away. Returns true when a usable server has
     * no share yet (so a fetch is needed before its titles can show up).
     */
    private fun syncIndexWithServers(userId: String): Boolean {
        val srv = servers ?: return false
        val sessions = srv.availableExtras()
        val signature = sessions.joinToString(",") { "${it.id}:${it.userId}" }
        if (signature != indexServersSignature) {
            synchronized(indexLock) {
                indexServersSignature = signature
                extraIndexParts.keys.retainAll(srv.signedInExtras().map { it.id }.toSet())
                val home = homeIndexPart
                val cur = libraryIndex
                if (requestedIndexUserId == userId && home != null && home.ownerKey == userId && cur != null &&
                    cur.userId == userId &&
                    cur.isUsable
                ) {
                    installIndex(buildIndex(userId, home))
                }
            }
        }
        return sessions.any { extraIndexParts[it.id]?.ownerKey != extraPartKey(userId, it) }
    }

    /** The usable in-memory index for [userId], else its disk copy (installed as current), else null. */
    private suspend fun currentOrDiskIndex(userId: String): LibraryIndex? {
        libraryIndex?.takeIf { it.userId == userId && it.isUsable }?.let { return it }
        val store = indexStore ?: return null
        return indexDiskMutex.withLock {
            libraryIndex?.takeIf { it.userId == userId && it.isUsable }?.let { return@withLock it }
            val snapshot = withContext(Dispatchers.IO) { store.read(userId, indexServerKey) }
                ?: return@withLock null
            val home = IndexPart(userId, snapshot.items.map { it.toItemDto() }, snapshot.fetchedAtMs)
            loadExtraPartsFromDisk(userId, store)
            synchronized(indexLock) {
                val loaded = buildIndex(userId, home)
                val cur = libraryIndex
                // Never replace a network copy for this user that landed meanwhile.
                if (requestedIndexUserId == userId && (cur == null || cur.userId != userId || !cur.isUsable)) {
                    homeIndexPart = home
                    installIndex(loaded)
                }
                loaded
            }
        }
    }

    /** Disk copies of the extra servers' shares, so a cold start shows the merged library at once. */
    private suspend fun loadExtraPartsFromDisk(userId: String, store: LibraryIndexStore) {
        val sessions = servers?.signedInExtras().orEmpty()
        for (session in sessions) {
            val key = extraPartKey(userId, session)
            if (extraIndexParts[session.id]?.ownerKey == key) continue
            val snapshot = withContext(Dispatchers.IO) {
                store.read(extraStoreUser(userId, session), extraStoreServer(session))
            } ?: continue
            extraIndexParts.putIfAbsent(
                session.id,
                IndexPart(key, snapshot.items.map { it.toItemDto().scopedTo(session.id) }, snapshot.fetchedAtMs)
            )
        }
    }

    /** Single in-flight fetch per user; concurrent callers share (and await) it. */
    private fun startIndexFetch(userId: String): Deferred<LibraryIndex?> = synchronized(indexLock) {
        val existing = indexFetch
        if (existing != null && existing.first == userId && existing.second.isActive) {
            return existing.second
        }
        val deferred = indexScope.async { fetchAndInstallIndex(userId) }
        indexFetch = userId to deferred
        deferred
    }

    private fun scheduleBackgroundIndexRefresh(userId: String) {
        synchronized(indexLock) {
            if (backgroundIndexRefresh?.isActive == true) return
            val existing = indexFetch
            if (existing != null && existing.first == userId && existing.second.isActive) return
            backgroundIndexRefresh = indexScope.launch {
                // Let the screen's own (small) requests go first on a slow device.
                delay(BACKGROUND_INDEX_REFRESH_DELAY_MS)
                if (requestedIndexUserId != userId) return@launch
                val cur = libraryIndex
                val refreshedMeanwhile = cur != null && cur.userId == userId && cur.isUsable &&
                    System.currentTimeMillis() - cur.fetchedAtMs < LIBRARY_INDEX_TTL_MS
                if (!refreshedMeanwhile) startIndexFetch(userId).await()
            }
        }
    }

    /** Every owned Movie / Series of one server's user, trimmed to what the index keeps. */
    private suspend fun fetchIndexEntries(api: JellyfinApi, apiUserId: String): List<LibraryIndexEntry> {
        val collected = ArrayList<LibraryIndexEntry>()
        var startIndex = 0
        while (collected.size < MAX_LIBRARY_INDEX_ITEMS) {
            val page = api.getLibraryItems(
                userId = apiUserId,
                fields = LIBRARY_INDEX_FIELDS,
                limit = LIBRARY_INDEX_PAGE_SIZE,
                startIndex = startIndex.takeIf { it > 0 },
                // Only "has a backdrop" is read; skip Primary/Logo/Thumb tags and their blurhashes.
                enableImages = true,
                imageTypeLimit = 1,
                enableImageTypes = "Backdrop",
                enableUserData = true,
                enableTotalRecordCount = false
            )
            // Trim each page right away so full DTOs never pile up for a big library.
            page.items.mapTo(collected) { it.toIndexEntry() }
            startIndex += page.items.size
            // Only a short page means "done". TotalRecordCount can't be trusted here: with
            // EnableTotalRecordCount=false Jellyfin reports it as the page size (1000), which
            // stopped paging after the newest 1000 items and dropped the rest of the library.
            if (page.items.isEmpty() || page.items.size < LIBRARY_INDEX_PAGE_SIZE) {
                break
            }
        }
        return collected
    }

    private suspend fun fetchAndInstallIndex(userId: String): LibraryIndex? {
        // The extra servers are fetched alongside the home server, each within its own time limit.
        val extraFetches = servers?.availableExtras().orEmpty().map { session ->
            indexScope.async { fetchExtraIndexPart(userId, session) }
        }
        val entries = runCatchingCancellable { fetchIndexEntries(jellyfinApi, userId) }.getOrNull()

        val now = System.currentTimeMillis()
        if (entries == null) {
            // Never keep serving another user's index after a profile switch, even if this fetch failed.
            synchronized(indexLock) {
                val cur = libraryIndex
                if (requestedIndexUserId == userId && (cur == null || cur.userId != userId)) {
                    homeIndexPart = null
                    installIndex(LibraryIndex(userId, emptyList(), now, isUsable = false))
                }
            }
            return null
        }
        val home = IndexPart(userId, entries.map { it.toItemDto() }, now)
        // Give the other servers a moment so the first merged view is complete, but never hold the
        // home library back for a slow one: its share is merged in when it arrives.
        if (extraFetches.isNotEmpty()) {
            withTimeoutOrNull(EXTRA_INDEX_WAIT_MS) { extraFetches.awaitAll() }
        }
        val fresh = synchronized(indexLock) {
            val built = buildIndex(userId, home)
            if (requestedIndexUserId == userId) {
                homeIndexPart = home
                installIndex(built)
            }
            built
        }
        indexStore?.write(userId, indexServerKey, now, entries)
        extraFetches.filterNot { it.isCompleted }.forEach { pending ->
            indexScope.launch { if (pending.await()) remergeIndex(userId) }
        }
        return fresh
    }

    /** Fetches one extra server's share; false when the server didn't answer in time. */
    private suspend fun fetchExtraIndexPart(userId: String, session: ServerSession): Boolean {
        val srv = servers ?: return false
        val entries = srv.callExtra(session, EXTRA_INDEX_FETCH_TIMEOUT_MS) { s ->
            fetchIndexEntries(s.api, s.userId)
        } ?: return false
        val now = System.currentTimeMillis()
        extraIndexParts[session.id] = IndexPart(
            extraPartKey(userId, session),
            entries.map { it.toItemDto().scopedTo(session.id) },
            now
        )
        indexStore?.write(extraStoreUser(userId, session), extraStoreServer(session), now, entries)
        return true
    }

    /** Last attempt to fetch an extra server's missing share, by server id. */
    private val extraPartAttemptAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private suspend fun fetchMissingExtraParts(userId: String) {
        val now = System.currentTimeMillis()
        val missing = servers?.availableExtras().orEmpty().filter { session ->
            extraIndexParts[session.id]?.ownerKey != extraPartKey(userId, session) &&
                now - (extraPartAttemptAtMs[session.id] ?: 0L) > EXTRA_PART_RETRY_COOLDOWN_MS
        }
        if (missing.isEmpty()) return
        missing.forEach { extraPartAttemptAtMs[it.id] = now }
        val fetches = missing.map { session -> indexScope.async { fetchExtraIndexPart(userId, session) } }
        // Same wait as a full fetch; a slower share is merged in when it arrives.
        val results = withTimeoutOrNull(EXTRA_INDEX_WAIT_MS) { fetches.awaitAll() }
        if (results?.any { it } == true || (results == null && fetches.any { it.isCompleted })) {
            remergeIndex(userId)
        }
        fetches.filterNot { it.isCompleted }.forEach { pending ->
            indexScope.launch { if (pending.await()) remergeIndex(userId) }
        }
    }

    /** Rebuilds the current index from the cached shares (a late share arrived). */
    private fun remergeIndex(userId: String) {
        synchronized(indexLock) {
            val home = homeIndexPart ?: return
            val cur = libraryIndex ?: return
            if (requestedIndexUserId == userId && home.ownerKey == userId && cur.userId == userId && cur.isUsable) {
                installIndex(buildIndex(userId, home))
            }
        }
    }

    /** Ties a disk copy of the index to the configured Jellyfin server. */
    private val indexServerKey: String
        get() = prefs.cachedJellyfinUrl.trim().trimEnd('/')

    private companion object {
        private const val LIBRARY_INDEX_PAGE_SIZE = 1000
        private const val MAX_LIBRARY_INDEX_ITEMS = 20_000
        private const val LIBRARY_INDEX_TTL_MS = 180_000L
        private const val BACKGROUND_INDEX_REFRESH_DELAY_MS = 4_000L
        private const val EXTRA_PART_RETRY_COOLDOWN_MS = 10 * 60_000L
        private const val EXTRA_INDEX_WAIT_MS = 6_000L
        private const val EXTRA_INDEX_FETCH_TIMEOUT_MS = 45_000L
        private const val LIBRARY_INDEX_FIELDS =
            "ProviderIds,Genres,RunTimeTicks,ProductionYear,OfficialRating,CommunityRating,DateCreated"
    }
}
