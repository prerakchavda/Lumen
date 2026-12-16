package com.seerflix.tv.core.iptv

import android.content.Context
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.network.MediaClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything IPTV: the Xtream login, in-memory catalogue caches (providers' lists are large and
 * rarely change within a session), favourites, recents, resume points and the play queue the IPTV
 * player reads (the channel list to zap through, or a season's episodes for auto-next).
 */
@Singleton
class IptvRepository internal constructor(
    private val client: XtreamClient,
    private val store: IptvStore,
    private val disk: IptvDiskCache,
    private val sessions: com.seerflix.tv.core.network.SessionPreferences? = null
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @MediaClient http: OkHttpClient,
        sessions: com.seerflix.tv.core.network.SessionPreferences
    ) : this(
        XtreamClient(
            http.newBuilder()
                // Full VOD lists can be tens of MB on slow panels.
                .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
                .build()
        ),
        IptvStore(context),
        IptvDiskCache(File(context.cacheDir, "iptv"), XtreamClient.LENIENT_JSON),
        sessions
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // Full lists saved before TMDB ids were read ("all_"); the current ones are "all2_".
        scope.launch { runCatching { disk.deleteByPrefix("all_") } }
    }

    val account: Flow<IptvAccount?> = store.account
    val hideAdult: StateFlow<Boolean> = store.hideAdult.stateIn(scope, SharingStarted.Eagerly, true)
    val hiddenCategories: StateFlow<Map<String, String>> = store.hiddenCategories.stateIn(
        scope,
        SharingStarted.Eagerly,
        emptyMap()
    )
    val pinnedCategories: StateFlow<List<String>> = store.pinnedCategories.stateIn(
        scope,
        SharingStarted.Eagerly,
        emptyList()
    )
    val sorts: StateFlow<Map<IptvSection, IptvSort>> = store.sorts.stateIn(scope, SharingStarted.Eagerly, emptyMap())
    val liveView: StateFlow<IptvLiveView> = store.liveView.stateIn(scope, SharingStarted.Eagerly, IptvLiveView.LIST)
    val preview: StateFlow<Boolean> = store.preview.stateIn(scope, SharingStarted.Eagerly, false)

    private val _accountInfo = MutableStateFlow<IptvAccountInfo?>(null)
    val accountInfo: StateFlow<IptvAccountInfo?> = _accountInfo.asStateFlow()

    /** Catalogue lists by key (see [catalog]); categories and full lists are also kept on disk. */
    private val memory = ConcurrentHashMap<String, Any>()

    /**
     * Downloads in progress, shared by everyone asking for the same list. They run in [scope], not
     * the caller's: leaving a category or typing in search must not throw away a half-done download
     * of a 30 MB list (the old code restarted it on every keystroke).
     */
    private val inFlight = ConcurrentHashMap<String, Deferred<Any>>()
    private val backgroundRefreshes = ConcurrentHashMap.newKeySet<String>()

    /** Bumped when caches are dropped (sign-in / sign-out / refresh): older downloads are then ignored. */
    private val revision = MutableStateFlow(0)
    internal val catalogRevision = revision.asStateFlow()
    private val generation get() = revision.value

    /** Deleting the saved lists (Refresh / sign-out); loads wait for it so they can't read the old copy. */
    @Volatile private var diskClear: Job? = null

    @Volatile private var caches = IptvCaches()

    /** Panels throttle bursts; the channel list asks for a guide per visible row. */
    private val epgLimiter = Semaphore(EPG_PARALLEL)

    private val _catalogUpdates = MutableSharedFlow<IptvSection>(extraBufferCapacity = 8)

    /** A section's lists were replaced by a fresher copy from the provider (after a stale disk copy was shown). */
    val catalogUpdates: SharedFlow<IptvSection> = _catalogUpdates.asSharedFlow()

    suspend fun currentAccount(): IptvAccount? = store.account.first()

    /** Checks the login with the provider and saves it when it works. */
    suspend fun signIn(
        serverInput: String,
        username: String,
        password: String,
        userAgent: String
    ): Result<IptvAccountInfo> {
        val creds = XtreamClient.credentialsFromUrl(serverInput)
        val user = username.trim().ifEmpty { creds?.first.orEmpty() }
        val pass = password.ifEmpty { creds?.second.orEmpty() }
        val server = XtreamClient.normalizeServerUrl(serverInput)
            ?: return Result.failure(IllegalArgumentException("Enter the server address from your provider"))
        if (user.isEmpty() || pass.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Enter your username and password")
            )
        }
        val account = IptvAccount(server, user, pass, userAgent.trim())
        return runCatching { client.authenticate(account) }.onSuccess { info ->
            store.setAccount(account)
            invalidateProvider()
            _accountInfo.value = info
        }
    }

    suspend fun signOut() {
        store.setAccount(null)
        invalidateProvider()
        _accountInfo.value = null
    }

    private fun invalidateProvider() {
        clearCaches(includeDisk = true)
        setQueue(emptyList(), 0)
    }

    /** Re-reads subscription status (expiry, connections, allowed formats). */
    suspend fun refreshAccountInfo(): Result<IptvAccountInfo> {
        val expected = generation
        val account = currentAccount() ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching { client.authenticate(account) }.onSuccess { info ->
            synchronized(inFlight) {
                requireGeneration(expected)
                _accountInfo.value = info
            }
        }
    }

    /** Drops cached lists; with [includeDisk] the next load comes from the provider, not the saved copy. */
    fun clearCaches(includeDisk: Boolean = false): Unit = synchronized(inFlight) {
        revision.value++
        memory.clear()
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
        backgroundRefreshes.clear()
        caches = IptvCaches()
        movieLinks = null
        seriesLinks = null
        if (includeDisk) diskClear = scope.launch { disk.clear() }
    }

    suspend fun setHideAdult(hide: Boolean) = store.setHideAdult(hide)

    fun setCategoryHidden(section: IptvSection, category: IptvCategory, hidden: Boolean) {
        scope.launch { store.setCategoryHidden(categoryKey(section, category.id), category.name, hidden) }
    }

    fun unhideCategory(key: String) {
        scope.launch { store.setCategoryHidden(key, "", hidden = false) }
    }

    fun setCategoryPinned(section: IptvSection, categoryId: String, pinned: Boolean) {
        scope.launch { store.setCategoryPinned(categoryKey(section, categoryId), pinned) }
    }

    fun setSort(section: IptvSection, sort: IptvSort) {
        scope.launch { store.setSort(section, sort) }
    }

    fun setLiveView(view: IptvLiveView) {
        scope.launch { store.setLiveView(view) }
    }

    fun setPreview(enabled: Boolean) {
        scope.launch { store.setPreview(enabled) }
    }

    suspend fun categories(section: IptvSection): List<IptvCategory> =
        catalog("cat_${section.name}", section, CATEGORY_LIST) { client.categories(it, section) }

    suspend fun channels(categoryId: String?): List<IptvChannel> =
        sectionList(
            IptvSection.LIVE,
            categoryId,
            { it.categoryId }
        ) { account, cat -> client.liveStreams(account, cat) }

    suspend fun movies(categoryId: String?): List<IptvMovie> =
        sectionList(
            IptvSection.MOVIES,
            categoryId,
            { it.categoryId }
        ) { account, cat -> client.vodStreams(account, cat) }

    suspend fun series(categoryId: String?): List<IptvSeries> =
        sectionList(IptvSection.SERIES, categoryId, { it.categoryId }) { account, cat -> client.series(account, cat) }

    /** True when the section's full list is ready without a download (memory or disk). */
    suspend fun hasFullList(section: IptvSection): Boolean {
        val key = fullKey(section)
        if (memory.containsKey(key)) return true
        val account = currentAccount() ?: return false
        return withContext(Dispatchers.IO) {
            diskClear?.join()
            disk.exists(account, key)
        }
    }

    /** Starts loading the section's full list in the background so search / Favorites are instant later. */
    fun prefetch(section: IptvSection): Job =
        scope.launch {
            runCatching {
                when (section) {
                    IptvSection.LIVE -> channels(null)
                    IptvSection.MOVIES -> movies(null)
                    IptvSection.SERIES -> series(null)
                }
            }
        }

    private suspend fun <T> sectionList(
        section: IptvSection,
        categoryId: String?,
        categoryOf: (T) -> String?,
        load: suspend (IptvAccount, String?) -> List<T>
    ): List<T> {
        @Suppress("UNCHECKED_CAST")
        val serializer = when (section) {
            IptvSection.LIVE -> CHANNEL_LIST
            IptvSection.MOVIES -> MOVIE_LIST
            IptvSection.SERIES -> SERIES_LIST
        } as KSerializer<List<T>>
        val fullKey = fullKey(section)
        val full: suspend () -> List<T> = { catalog(fullKey, section, serializer) { load(it, null) } }
        if (categoryId == null) return full()
        // Once the full list is around (memory or disk), filter it instead of asking the panel again.
        if (hasFullList(section)) {
            return withContext(Dispatchers.Default) { full().filter { categoryOf(it) == categoryId } }
        }
        return catalog("${section.name}:$categoryId", section, serializer = null) { load(it, categoryId) }
    }

    private fun requireGeneration(expected: Int) {
        if (expected != generation) throw CancellationException("IPTV catalogue changed")
    }

    private fun publish(expected: Int, key: String, value: Any) = synchronized(inFlight) {
        requireGeneration(expected)
        memory[key] = value
    }

    /**
     * Returns the list for [key]: from memory, else the disk copy (refreshed in the background when
     * older than [DISK_FRESH_MS]), else downloaded once however many callers ask at the same time.
     */
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> catalog(
        key: String,
        section: IptvSection,
        serializer: KSerializer<T>?,
        load: suspend (IptvAccount) -> T
    ): T {
        // Full lists and category definitions have six fixed keys. Per-category results do not.
        val gen = generation
        val partial = caches.categories
        (if (serializer == null) partial[key] else memory[key])?.let {
            requireGeneration(gen)
            return it as T
        }
        val account = requireAccount()
        val job = synchronized(inFlight) {
            requireGeneration(gen)
            inFlight[key]?.takeIf { it.isActive } ?: scope.async {
                diskClear?.join()
                if (serializer != null) {
                    disk.read(account, key, serializer)?.let { (savedAt, data) ->
                        publish(gen, key, data)
                        if (System.currentTimeMillis() - savedAt > DISK_FRESH_MS) {
                            refreshInBackground(account, key, section, serializer, gen, load)
                        }
                        return@async data
                    }
                }
                val data = load(account)
                if (generation == gen) {
                    if (serializer == null) {
                        partial[key] = data
                    } else {
                        publish(gen, key, data)
                        disk.write(account, key, serializer, data)
                    }
                }
                data
            }.also { d ->
                inFlight[key] = d
                d.invokeOnCompletion { inFlight.remove(key, d) }
            }
        }
        val result = job.await() as T
        requireGeneration(gen)
        return result
    }

    private fun <T : Any> refreshInBackground(
        account: IptvAccount,
        key: String,
        section: IptvSection,
        serializer: KSerializer<T>,
        gen: Int,
        load: suspend (IptvAccount) -> T
    ) {
        val request = "$gen:$key"
        if (!backgroundRefreshes.add(request)) return
        scope.launch {
            try {
                val fresh = load(account)
                if (generation == gen) {
                    publish(gen, key, fresh)
                    disk.write(account, key, serializer, fresh)
                    requireGeneration(gen)
                    _catalogUpdates.emit(section)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep showing the saved copy; the next open tries again.
            } finally {
                backgroundRefreshes.remove(request)
            }
        }
    }

    suspend fun movieDetail(movie: IptvMovie): IptvMovieDetail {
        val expected = generation
        val movieDetailCache = caches.movies
        movieDetailCache[movie.streamId]?.let { return it }
        return client.vodInfo(requireAccount(), movie).also {
            requireGeneration(expected)
            movieDetailCache[movie.streamId] = it
        }
    }

    suspend fun seriesDetail(series: IptvSeries): IptvSeriesDetail {
        val expected = generation
        val seriesDetailCache = caches.series
        seriesDetailCache[series.seriesId]?.let { return it }
        return client.seriesInfo(requireAccount(), series).also {
            requireGeneration(expected)
            seriesDetailCache[series.seriesId] = it
        }
    }

    // ---- Links from Lumen's details pages ------------------------------------------------------

    @Volatile private var movieLinks: IptvLinkIndex<IptvMovie>? = null

    @Volatile private var seriesLinks: IptvLinkIndex<IptvSeries>? = null

    /**
     * The provider's copies of a TMDB movie: by the TMDB id the panel sends, else by title and year
     * (a year is required, so a remake is never offered for the original). Adult categories are
     * skipped while they're hidden. Downloads the movie list once if it isn't saved yet.
     */
    suspend fun findMovies(tmdbId: Int?, titles: List<String>, year: Int?): List<IptvMovie> {
        currentAccount() ?: return emptyList()
        val list = movies(null)
        val index = movieLinks?.takeIf { it.source === list }
            ?: withContext(Dispatchers.Default) {
                IptvLinkIndex(list, { it.tmdbId }, { IptvLinkIndex.keysOf(it.name, null) })
            }
                .also { movieLinks = it }
        val found = index.find(tmdbId, titles, year, requireYear = true)
        return withoutAdult(IptvSection.MOVIES, found) { it.categoryId }
    }

    /** The provider's copies of a TMDB show; like [findMovies], but a show without a year can match by title. */
    suspend fun findSeries(tmdbId: Int?, titles: List<String>, year: Int?): List<IptvSeries> {
        currentAccount() ?: return emptyList()
        val list = series(null)
        val index = seriesLinks?.takeIf { it.source === list }
            ?: withContext(Dispatchers.Default) {
                IptvLinkIndex(list, { it.tmdbId }, { IptvLinkIndex.keysOf(it.name, IptvTitles.yearOf(it.releaseDate)) })
            }.also { seriesLinks = it }
        val found = index.find(tmdbId, titles, year, requireYear = false)
        return withoutAdult(IptvSection.SERIES, found) { it.categoryId }
    }

    private suspend fun <T> withoutAdult(section: IptvSection, items: List<T>, categoryOf: (T) -> String?): List<T> {
        if (items.isEmpty() || !hideAdult.value) return items
        val adult = runCatching { categories(section) }.getOrDefault(emptyList())
            .filter { isAdultCategoryName(it.name) }.map { it.id }.toSet()
        return items.filter { categoryOf(it) !in adult }
    }

    /** Finds a show by id (for "Continue watching" episodes), loading the full list if needed. */
    suspend fun findSeries(seriesId: Long): IptvSeries? =
        withContext(Dispatchers.Default) {
            val full = memory[fullKey(IptvSection.SERIES)] as? List<*>
            if (full != null) {
                return@withContext full.firstOrNull {
                    (it as? IptvSeries)?.seriesId == seriesId
                } as? IptvSeries
            }
            caches.categories.valuesSnapshot().firstNotNullOfOrNull { list ->
                (list as? List<*>)?.firstNotNullOfOrNull { (it as? IptvSeries)?.takeIf { s -> s.seriesId == seriesId } }
            } ?: series(null).firstOrNull { it.seriesId == seriesId }
        }

    fun cachedNowAndNext(streamId: Long): List<IptvProgramme>? =
        caches.nowNext.fresh(streamId, System.currentTimeMillis() / MS_PER_SECOND)

    fun cachedGuide(streamId: Long): List<IptvProgramme>? =
        caches.guide.fresh(streamId, System.currentTimeMillis() / MS_PER_SECOND)

    suspend fun nowAndNext(streamId: Long): List<IptvProgramme> = listings(streamId, timeline = false)

    suspend fun guide(streamId: Long): List<IptvProgramme> = listings(streamId, timeline = true)

    private suspend fun listings(streamId: Long, timeline: Boolean): List<IptvProgramme> {
        val snapshot = caches
        val cache = if (timeline) snapshot.guide else snapshot.nowNext
        cache.fresh(streamId, System.currentTimeMillis() / MS_PER_SECOND)?.let { return it }
        val account = currentAccount() ?: return emptyList()
        return epgLimiter.withPermit {
            if (snapshot !== caches) return@withPermit emptyList()
            cache.fresh(streamId, System.currentTimeMillis() / MS_PER_SECOND)?.let { return@withPermit it }
            val shows = try {
                if (timeline) {
                    client.shortEpg(account, streamId, limit = GUIDE_LIMIT)
                } else {
                    client.shortEpg(account, streamId)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // An unavailable panel is not a successful empty schedule. Allow a later retry.
                return@withPermit emptyList()
            }
            if (snapshot !== caches) return@withPermit emptyList()
            val now = System.currentTimeMillis() / MS_PER_SECOND
            val upcoming = shows.filter { it.endEpochSec > now }
            snapshot.nowNext.put(streamId, now, upcoming)
            if (timeline) {
                val schedule = shows.filter { it.endEpochSec > now - GUIDE_PAST_SEC }
                snapshot.guide.put(streamId, now, schedule)
                schedule
            } else {
                upcoming
            }
        }
    }

    /**
     * Shows that can be watched again on a catch-up channel: started within the last
     * [IptvChannel.archiveDays] days, newest first. The show on air now is included (watch from start).
     */
    suspend fun catchup(channel: IptvChannel): List<IptvProgramme> {
        val nowSec = System.currentTimeMillis() / MS_PER_SECOND
        val expected = generation
        val archive = caches.archive
        val all = archive.fresh(channel.streamId, nowSec) ?: run {
            val account = requireAccount()
            val list = client.fullEpg(account, channel.streamId)
            requireGeneration(expected)
            archive.put(channel.streamId, nowSec, list)
            list
        }
        val oldest = nowSec - TimeUnit.DAYS.toSeconds(channel.archiveDays.coerceAtLeast(1).toLong())
        return all.filter { it.startEpochSec in oldest..nowSec }.sortedByDescending { it.startEpochSec }
    }

    /** What the player opens to watch [programme] from the channel's catch-up archive. */
    fun catchupPlayable(channel: IptvChannel, programme: IptvProgramme): IptvPlayable {
        val start = programme.archiveStart()
        val minutes = programme.archiveMinutes()
        return IptvPlayable(
            kind = IptvSection.LIVE,
            id = channel.streamId,
            title = programme.title,
            subtitle = channel.name,
            imageUrl = channel.logoUrl,
            channelNumber = channel.number,
            catchupStart = start,
            catchupDurationMin = minutes
        )
    }

    /** Fallback catch-up link for panels that only serve the script form. */
    suspend fun catchupFallbackUrl(playable: IptvPlayable): String? {
        val start = playable.catchupStart ?: return null
        return XtreamClient.timeshiftPhpUrl(requireAccount(), playable.id, start, playable.catchupDurationMin)
    }

    // ---- Favourites / recents / resume ------------------------------------------------------

    private val migration = scope.async(start = kotlinx.coroutines.CoroutineStart.LAZY) {
        val owner = sessions?.profilesFlow?.first()?.singleOrNull()?.takeUnless { it.isRestricted }
        store.migratePersonalData(owner?.id)
    }

    internal suspend fun bookmarksFor(profileId: String): Flow<List<IptvResumeEntry>> {
        migration.await()
        return store.Personal(IptvProfileKeys(profileId)).resume
    }

    internal fun personal(profileId: String?, reader: CoroutineScope): IptvPersonalData {
        val data = profileId?.takeIf { it.isNotBlank() }?.let { store.Personal(IptvProfileKeys(it)) }
        return IptvPersonalData(data, reader, scope, migration)
    }

    // ---- Playback ------------------------------------------------------------------------------

    private val _queue = MutableStateFlow<List<IptvPlayable>>(emptyList())
    val queue: StateFlow<List<IptvPlayable>> = _queue.asStateFlow()
    var queueStartIndex: Int = 0
        private set

    /** Where the first item starts (a resume point); later items always start at 0. */
    var queueStartPositionMs: Long = 0L
        private set

    /** What the IPTV player opens next: [items] is the zapping list / episode queue. */
    fun setQueue(items: List<IptvPlayable>, startIndex: Int, startPositionMs: Long = 0L) {
        _queue.value = items
        queueStartIndex = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        queueStartPositionMs = startPositionMs
    }

    suspend fun streamUrl(playable: IptvPlayable, liveFormat: String? = null): String {
        val account = requireAccount()
        val format = liveFormat ?: XtreamClient.preferredLiveFormat(accountInfo.value)
        return XtreamClient.streamUrl(account, playable, format)
    }

    private suspend fun requireAccount(): IptvAccount =
        currentAccount() ?: throw IptvAuthException("Not signed in to IPTV")

    companion object {
        private const val EPG_PARALLEL = 4

        /** A saved catalogue older than this is shown at once and refreshed in the background. */
        private const val DISK_FRESH_MS = 6 * 60 * 60 * MS_PER_SECOND

        private val CATEGORY_LIST = ListSerializer(IptvCategory.serializer())
        private val CHANNEL_LIST = ListSerializer(IptvChannel.serializer())
        private val MOVIE_LIST = ListSerializer(IptvMovie.serializer())
        private val SERIES_LIST = ListSerializer(IptvSeries.serializer())

        /** v2: lists saved before TMDB ids were read are downloaded again once. */
        private fun fullKey(section: IptvSection): String = "all2_${section.name}"

        private const val READ_TIMEOUT_SEC = 90L
        private const val GUIDE_LIMIT = 40
        private const val GUIDE_PAST_SEC = 3 * 60 * 60L

        fun favoriteKey(section: IptvSection, id: Long): String = "${section.name.lowercase()}:$id"

        fun categoryKey(section: IptvSection, categoryId: String): String = "${section.name}:$categoryId"
    }
}
