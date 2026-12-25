package com.seerflix.tv.core.iptv

import android.content.Context
import com.seerflix.tv.core.data.BoundedCache
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.network.MediaClient
import com.seerflix.tv.core.player.runCatchingCancellable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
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

/** Atomic playback queue snapshot so items, start index, and start position always match. */
@androidx.compose.runtime.Immutable
data class IptvPlayQueue(
    val items: List<IptvPlayable> = emptyList(),
    val startIndex: Int = 0,
    val startPositionMs: Long = 0L
)

private class CatalogStore<T : Any> {
    val memory = ConcurrentHashMap<String, T>()
    val inFlight = ConcurrentHashMap<String, Deferred<T>>()

    fun clear() {
        memory.clear()
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
    }
}

private class CatalogSpec<T : Any>(
    val section: IptvSection,
    val store: CatalogStore<T>,
    val partial: (IptvCaches) -> BoundedCache<String, T>?,
    val serializer: KSerializer<T>?
)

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
    private val sessions: com.seerflix.tv.core.network.SessionPreferences? = null,
    private val metadata: IptvMetadataRepository? = null
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @MediaClient http: OkHttpClient,
        sessions: com.seerflix.tv.core.network.SessionPreferences,
        metadata: IptvMetadataRepository
    ) : this(
        XtreamClient(
            http.newBuilder()
                // Full VOD lists can be tens of MB on slow panels.
                .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
                .build()
        ),
        IptvStore(context),
        IptvDiskCache(File(context.cacheDir, "iptv"), XtreamClient.LENIENT_JSON),
        sessions,
        metadata
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // Full lists saved before TMDB ids were read ("all_"); the current ones are "all2_".
        scope.launch { runCatchingCancellable { disk.deleteByPrefix("all_") } }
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
    private val providerEpoch: StateFlow<Long?> = store.providerEpoch.stateIn(scope, SharingStarted.Eagerly, null)

    private val _accountInfo = MutableStateFlow<IptvAccountInfo?>(null)
    val accountInfo: StateFlow<IptvAccountInfo?> = _accountInfo.asStateFlow()

    private val cacheLock = Any()
    private val categoryStore = CatalogStore<List<IptvCategory>>()
    private val channelStore = CatalogStore<List<IptvChannel>>()
    private val movieStore = CatalogStore<List<IptvMovie>>()
    private val seriesStore = CatalogStore<List<IptvSeries>>()
    private val channelSpec = CatalogSpec(IptvSection.LIVE, channelStore, { it.channelCategories }, CHANNEL_LIST)
    private val movieSpec = CatalogSpec(IptvSection.MOVIES, movieStore, { it.movieCategories }, MOVIE_LIST)
    private val seriesSpec = CatalogSpec(IptvSection.SERIES, seriesStore, { it.seriesCategories }, SERIES_LIST)

    private val backgroundRefreshes = ConcurrentHashMap.newKeySet<String>()

    /** Bumped when caches are dropped (sign-in / sign-out / refresh): older downloads are then ignored. */
    private val revision = MutableStateFlow(0)
    internal val catalogRevision = revision.asStateFlow()
    private val generation get() = revision.value

    @Volatile private var cachedAccountKey: String? = null

    /** Deleting the saved lists (Refresh / sign-out); loads wait for it so they can't read the old copy. */
    @Volatile private var diskClear: Job? = null

    @Volatile private var caches = IptvCaches()

    /** Panels throttle bursts; the channel list asks for a guide per visible row. */
    private val epgLimiter = Semaphore(EPG_PARALLEL)

    private val _catalogUpdates = MutableSharedFlow<IptvSection>(extraBufferCapacity = 8)

    /** A section's lists were replaced by a fresher copy from the provider (after a stale disk copy was shown). */
    val catalogUpdates: SharedFlow<IptvSection> = _catalogUpdates.asSharedFlow()

    suspend fun currentAccount(): IptvAccount? = store.account.first()

    /** Checks the login with the provider, clears old provider caches, and then saves the new login. */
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
            return Result.failure(IllegalArgumentException("Enter your username and password"))
        }
        val account = IptvAccount(server, user, pass, userAgent.trim())
        return runCatchingCancellable { client.authenticate(account) }.onSuccess { info ->
            invalidateProvider(accountKey(account))
            _accountInfo.value = info
            store.setAccount(account)
        }
    }

    suspend fun signOut() {
        invalidateProvider(null)
        _accountInfo.value = null
        store.setAccount(null)
    }

    private suspend fun invalidateProvider(nextAccountKey: String?) {
        clearCaches(includeDisk = true)
        synchronized(cacheLock) { cachedAccountKey = nextAccountKey }
        setQueue(emptyList(), 0)
        metadata?.clear()
        diskClear?.join()
    }

    /** Re-reads subscription status (expiry, connections, allowed formats). */
    suspend fun refreshAccountInfo(): Result<IptvAccountInfo> {
        val expected = generation
        val account = currentAccount() ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatchingCancellable { client.authenticate(account) }.onSuccess { info ->
            synchronized(cacheLock) {
                requireGeneration(expected)
                _accountInfo.value = info
            }
        }
    }

    /** Drops cached lists; with [includeDisk] the next load comes from the provider, not the saved copy. */
    fun clearCaches(includeDisk: Boolean = false): Unit = synchronized(cacheLock) {
        dropCachesLocked(includeDisk)
    }

    private fun dropCachesLocked(includeDisk: Boolean) {
        revision.value++
        categoryStore.clear()
        channelStore.clear()
        movieStore.clear()
        seriesStore.clear()
        backgroundRefreshes.clear()
        caches = IptvCaches()
        movieLinks = null
        seriesLinks = null
        if (includeDisk) diskClear = scope.launch { disk.clear() }
    }

    suspend fun setHideAdult(hide: Boolean) = store.setHideAdult(hide)

    fun setCategoryHidden(section: IptvSection, category: IptvCategory, hidden: Boolean) {
        updateCategoryForCurrentProvider { epoch ->
            store.setCategoryHidden(categoryKey(section, category.id), category.name, hidden, epoch)
        }
    }

    fun unhideCategory(key: String) {
        updateCategoryForCurrentProvider { epoch ->
            store.setCategoryHidden(key, "", hidden = false, expectedEpoch = epoch)
        }
    }

    fun setCategoryPinned(section: IptvSection, categoryId: String, pinned: Boolean) {
        updateCategoryForCurrentProvider { epoch ->
            store.setCategoryPinned(categoryKey(section, categoryId), pinned, expectedEpoch = epoch)
        }
    }

    private fun updateCategoryForCurrentProvider(action: suspend (Long) -> Unit) {
        val expectedGen = generation
        val capturedEpoch = providerEpoch.value
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val epoch = capturedEpoch ?: store.providerEpoch()
            if (generation != expectedGen) return@launch
            action(epoch)
        }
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
        catalog(
            key = "cat_${section.name}",
            spec = CatalogSpec(section, categoryStore, { null }, CATEGORY_LIST)
        ) { client.categories(it, section) }

    suspend fun channels(categoryId: String?): List<IptvChannel> =
        sectionList(channelSpec, categoryId, { it.categoryId }) { account, cat ->
            client.liveStreams(account, cat)
        }

    suspend fun movies(categoryId: String?): List<IptvMovie> =
        sectionList(movieSpec, categoryId, { it.categoryId }) { account, cat ->
            client.vodStreams(account, cat)
        }

    suspend fun series(categoryId: String?): List<IptvSeries> =
        sectionList(seriesSpec, categoryId, { it.categoryId }) { account, cat ->
            client.series(account, cat)
        }

    /** True when the section's full list is ready without a download (memory or disk). */
    suspend fun hasFullList(section: IptvSection): Boolean {
        val key = fullKey(section)
        val hasMemory = when (section) {
            IptvSection.LIVE -> channelStore.memory.containsKey(key)
            IptvSection.MOVIES -> movieStore.memory.containsKey(key)
            IptvSection.SERIES -> seriesStore.memory.containsKey(key)
        }
        if (hasMemory) return true
        val account = currentAccount() ?: return false
        return withContext(Dispatchers.IO) {
            diskClear?.join()
            disk.exists(account, key)
        }
    }

    /** Starts loading the section's full list in the background so search / Favorites are instant later. */
    fun prefetch(section: IptvSection): Job = scope.launch {
        runCatchingCancellable {
            when (section) {
                IptvSection.LIVE -> channels(null)
                IptvSection.MOVIES -> movies(null)
                IptvSection.SERIES -> series(null)
            }
        }
    }

    private suspend fun <T> sectionList(
        spec: CatalogSpec<List<T>>,
        categoryId: String?,
        categoryOf: (T) -> String?,
        load: suspend (IptvAccount, String?) -> List<T>
    ): List<T> {
        val fullKey = fullKey(spec.section)
        val full: suspend () -> List<T> = { catalog(fullKey, spec) { load(it, null) } }
        if (categoryId == null) return full()
        // Once the full list is around (memory or disk), filter it instead of asking the panel again.
        return if (hasFullList(spec.section)) {
            withContext(Dispatchers.Default) { full().filter { categoryOf(it) == categoryId } }
        } else {
            val partialSpec = CatalogSpec(spec.section, spec.store, spec.partial, serializer = null)
            catalog("${spec.section.name}:$categoryId", partialSpec) { load(it, categoryId) }
        }
    }

    private fun requireGeneration(expected: Int) {
        if (expected != generation) throw CancellationException("IPTV catalogue changed")
    }

    private fun <T : Any> publish(expected: Int, store: CatalogStore<T>, key: String, value: T) =
        synchronized(cacheLock) {
            requireGeneration(expected)
            store.memory[key] = value
        }

    /**
     * Returns the list for [key]: from memory, else the disk copy (refreshed in the background when
     * older than [DISK_FRESH_MS]), else downloaded once however many callers ask at the same time.
     */
    private suspend fun <T : Any> catalog(
        key: String,
        spec: CatalogSpec<T>,
        load: suspend (IptvAccount) -> T
    ): T {
        val gen = generation
        val partial = spec.partial(caches)
        val cached = if (spec.serializer == null) partial?.get(key) else spec.store.memory[key]
        if (cached != null) {
            requireGeneration(gen)
            return cached
        }
        val account = requireAccount()
        val (effectiveGen, job) = synchronized(cacheLock) {
            requireGeneration(gen)
            val keyOfAccount = accountKey(account)
            if (cachedAccountKey != null && cachedAccountKey != keyOfAccount) {
                dropCachesLocked(includeDisk = false)
            }
            cachedAccountKey = keyOfAccount
            val currentGen = generation
            val d = spec.store.inFlight[key]?.takeIf { it.isActive }
                ?: startCatalogJob(account, currentGen, key, spec, load)
            currentGen to d
        }
        val result = job.await()
        requireGeneration(effectiveGen)
        return result
    }

    private fun <T : Any> startCatalogJob(
        account: IptvAccount,
        currentGen: Int,
        key: String,
        spec: CatalogSpec<T>,
        load: suspend (IptvAccount) -> T
    ): Deferred<T> {
        val currentPartial = spec.partial(caches)
        val serializer = spec.serializer
        return scope.async {
            diskClear?.join()
            val fromDisk = serializer?.let { disk.read(account, key, it) }
            if (fromDisk != null) {
                val (savedAt, data) = fromDisk
                publish(currentGen, spec.store, key, data)
                if (System.currentTimeMillis() - savedAt > DISK_FRESH_MS) {
                    refreshInBackground(account, key, spec, currentGen, load)
                }
                data
            } else {
                val data = load(account)
                if (generation == currentGen) {
                    if (serializer == null) {
                        currentPartial?.set(key, data)
                    } else {
                        publish(currentGen, spec.store, key, data)
                        disk.write(account, key, serializer, data)
                    }
                }
                data
            }
        }.also { deferred ->
            spec.store.inFlight[key] = deferred
            deferred.invokeOnCompletion { spec.store.inFlight.remove(key, deferred) }
        }
    }

    private fun <T : Any> refreshInBackground(
        account: IptvAccount,
        key: String,
        spec: CatalogSpec<T>,
        gen: Int,
        load: suspend (IptvAccount) -> T
    ) {
        val serializer = spec.serializer ?: return
        val request = "$gen:$key"
        if (!backgroundRefreshes.add(request)) return
        scope.launch {
            try {
                val fresh = load(account)
                if (generation == gen) {
                    publish(gen, spec.store, key, fresh)
                    disk.write(account, key, serializer, fresh)
                    requireGeneration(gen)
                    _catalogUpdates.emit(spec.section)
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
        val expected = generation
        currentAccount() ?: return emptyList()
        val list = movies(null)
        requireGeneration(expected)
        val index = movieLinks?.takeIf { it.source === list }
            ?: withContext(Dispatchers.Default) {
                IptvLinkIndex(list, { it.tmdbId }, { IptvLinkIndex.keysOf(it.name, null) })
            }.also { built ->
                synchronized(cacheLock) {
                    requireGeneration(expected)
                    movieLinks = built
                }
            }
        val found = index.find(tmdbId, titles, year, requireYear = true)
        return withoutAdult(IptvSection.MOVIES, found, { it.categoryId }, { it.name }).also {
            requireGeneration(expected)
        }
    }

    /** The provider's copies of a TMDB show; like [findMovies], but a show without a year can match by title. */
    suspend fun findSeries(tmdbId: Int?, titles: List<String>, year: Int?): List<IptvSeries> {
        val expected = generation
        currentAccount() ?: return emptyList()
        val list = series(null)
        requireGeneration(expected)
        val index = seriesLinks?.takeIf { it.source === list }
            ?: withContext(Dispatchers.Default) {
                IptvLinkIndex(list, { it.tmdbId }, { IptvLinkIndex.keysOf(it.name, IptvTitles.yearOf(it.releaseDate)) })
            }.also { built ->
                synchronized(cacheLock) {
                    requireGeneration(expected)
                    seriesLinks = built
                }
            }
        val found = index.find(tmdbId, titles, year, requireYear = false)
        return withoutAdult(IptvSection.SERIES, found, { it.categoryId }, { it.name }).also {
            requireGeneration(expected)
        }
    }

    private suspend fun <T> withoutAdult(
        section: IptvSection,
        items: List<T>,
        categoryOf: (T) -> String?,
        nameOf: (T) -> String
    ): List<T> = if (items.isEmpty() || !hideAdult.value) {
        items
    } else {
        val categories = runCatchingCancellable { categories(section) }.getOrNull()
        if (categories == null) {
            emptyList()
        } else {
            val adult = categories.filter { isAdultCategoryName(it.name) }.map { it.id }.toSet()
            items.filter { categoryOf(it) !in adult && !isAdultCategoryName(nameOf(it)) }
        }
    }

    /** Finds a show by id (for "Continue watching" episodes), loading the full list if needed. */
    suspend fun findSeries(seriesId: Long): IptvSeries? =
        withContext(Dispatchers.Default) {
            val expected = generation
            val full = seriesStore.memory[fullKey(IptvSection.SERIES)]
            if (full != null) {
                requireGeneration(expected)
                return@withContext full.firstOrNull { it.seriesId == seriesId }
            }
            val cached = caches.seriesCategories.valuesSnapshot()
                .firstNotNullOfOrNull { list -> list.firstOrNull { it.seriesId == seriesId } }
            if (cached != null) {
                requireGeneration(expected)
                return@withContext cached
            }
            series(null).firstOrNull { it.seriesId == seriesId }.also { requireGeneration(expected) }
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
            } catch (cancelled: CancellationException) {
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

    private val _playQueue = MutableStateFlow(IptvPlayQueue())
    val playQueue: StateFlow<IptvPlayQueue> = _playQueue.asStateFlow()

    val queueStartIndex: Int get() = _playQueue.value.startIndex

    /** Where the first item starts (a resume point); later items always start at 0. */
    val queueStartPositionMs: Long get() = _playQueue.value.startPositionMs

    /** What the IPTV player opens next: [items] is the zapping list / episode queue. */
    fun setQueue(items: List<IptvPlayable>, startIndex: Int, startPositionMs: Long = 0L) {
        val clamped = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        _playQueue.value = IptvPlayQueue(items = items, startIndex = clamped, startPositionMs = startPositionMs)
    }

    suspend fun streamUrl(playable: IptvPlayable, liveFormat: String? = null): String {
        val account = requireAccount()
        val format = liveFormat ?: XtreamClient.preferredLiveFormat(accountInfo.value)
        return XtreamClient.streamUrl(account, playable, format)
    }

    private suspend fun requireAccount(): IptvAccount =
        currentAccount() ?: throw IptvAuthException("Not signed in to IPTV")

    private fun accountKey(account: IptvAccount): String = "${account.serverUrl}|${account.username}"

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
