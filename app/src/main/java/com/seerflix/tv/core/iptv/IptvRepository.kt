package com.seerflix.tv.core.iptv

import android.content.Context
import com.seerflix.tv.core.network.MediaClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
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
    private val store: IptvStore
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @MediaClient http: OkHttpClient
    ) : this(
        XtreamClient(
            http.newBuilder()
                // Full VOD lists can be tens of MB on slow panels.
                .readTimeout(90, TimeUnit.SECONDS)
                .build()
        ),
        IptvStore(context)
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val account: Flow<IptvAccount?> = store.account
    val favorites: StateFlow<Set<String>> = store.favorites.stateIn(scope, SharingStarted.Eagerly, emptySet())
    val recentChannels: StateFlow<List<Long>> = store.recentChannels.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val resume: StateFlow<List<IptvResumeEntry>> = store.resume.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val hideAdult: StateFlow<Boolean> = store.hideAdult.stateIn(scope, SharingStarted.Eagerly, true)

    private val _accountInfo = MutableStateFlow<IptvAccountInfo?>(null)
    val accountInfo: StateFlow<IptvAccountInfo?> = _accountInfo.asStateFlow()

    private val categoryCache = ConcurrentHashMap<IptvSection, List<IptvCategory>>()
    private val channelCache = ConcurrentHashMap<String, List<IptvChannel>>()
    private val movieCache = ConcurrentHashMap<String, List<IptvMovie>>()
    private val seriesCache = ConcurrentHashMap<String, List<IptvSeries>>()
    private val movieDetailCache = ConcurrentHashMap<Long, IptvMovieDetail>()
    private val seriesDetailCache = ConcurrentHashMap<Long, IptvSeriesDetail>()
    private val epgCache = ConcurrentHashMap<Long, Pair<Long, List<IptvProgramme>>>()
    private val loadLocks = ConcurrentHashMap<String, Mutex>()

    suspend fun currentAccount(): IptvAccount? = store.account.first()

    /** Checks the login with the provider and saves it when it works. */
    suspend fun signIn(serverInput: String, username: String, password: String, userAgent: String): Result<IptvAccountInfo> {
        val creds = XtreamClient.credentialsFromUrl(serverInput)
        val user = username.trim().ifEmpty { creds?.first.orEmpty() }
        val pass = password.ifEmpty { creds?.second.orEmpty() }
        val server = XtreamClient.normalizeServerUrl(serverInput)
            ?: return Result.failure(IllegalArgumentException("Enter the server address from your provider"))
        if (user.isEmpty() || pass.isEmpty()) return Result.failure(IllegalArgumentException("Enter your username and password"))
        val account = IptvAccount(server, user, pass, userAgent.trim())
        return runCatching { client.authenticate(account) }.onSuccess { info ->
            clearCaches()
            _accountInfo.value = info
            store.setAccount(account)
        }
    }

    suspend fun signOut() {
        clearCaches()
        _accountInfo.value = null
        store.setAccount(null)
    }

    /** Re-reads subscription status (expiry, connections, allowed formats). */
    suspend fun refreshAccountInfo(): Result<IptvAccountInfo> {
        val account = currentAccount() ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching { client.authenticate(account) }.onSuccess { _accountInfo.value = it }
    }

    fun clearCaches() {
        categoryCache.clear(); channelCache.clear(); movieCache.clear(); seriesCache.clear()
        movieDetailCache.clear(); seriesDetailCache.clear(); epgCache.clear()
    }

    suspend fun setHideAdult(hide: Boolean) = store.setHideAdult(hide)

    suspend fun categories(section: IptvSection, refresh: Boolean = false): List<IptvCategory> {
        val account = requireAccount()
        return cached("cat:$section", refresh, { categoryCache[section] }, { categoryCache[section] = it }) {
            client.categories(account, section)
        }
    }

    suspend fun channels(categoryId: String?, refresh: Boolean = false): List<IptvChannel> {
        val account = requireAccount()
        val key = categoryId ?: ALL
        // Once the full list is loaded, filter it instead of asking the panel again.
        if (!refresh && categoryId != null) channelCache[ALL]?.let { all -> return all.filter { it.categoryId == categoryId } }
        return cached("live:$key", refresh, { channelCache[key] }, { channelCache[key] = it }) {
            client.liveStreams(account, categoryId)
        }
    }

    suspend fun movies(categoryId: String?, refresh: Boolean = false): List<IptvMovie> {
        val account = requireAccount()
        val key = categoryId ?: ALL
        if (!refresh && categoryId != null) movieCache[ALL]?.let { all -> return all.filter { it.categoryId == categoryId } }
        return cached("vod:$key", refresh, { movieCache[key] }, { movieCache[key] = it }) {
            client.vodStreams(account, categoryId)
        }
    }

    suspend fun series(categoryId: String?, refresh: Boolean = false): List<IptvSeries> {
        val account = requireAccount()
        val key = categoryId ?: ALL
        if (!refresh && categoryId != null) seriesCache[ALL]?.let { all -> return all.filter { it.categoryId == categoryId } }
        return cached("series:$key", refresh, { seriesCache[key] }, { seriesCache[key] = it }) {
            client.series(account, categoryId)
        }
    }

    suspend fun movieDetail(movie: IptvMovie): IptvMovieDetail {
        movieDetailCache[movie.streamId]?.let { return it }
        return client.vodInfo(requireAccount(), movie).also { movieDetailCache[movie.streamId] = it }
    }

    suspend fun seriesDetail(series: IptvSeries): IptvSeriesDetail {
        seriesDetailCache[series.seriesId]?.let { return it }
        return client.seriesInfo(requireAccount(), series).also { seriesDetailCache[series.seriesId] = it }
    }

    /** Finds a show by id (for "Continue watching" episodes), loading the full list if needed. */
    suspend fun findSeries(seriesId: Long): IptvSeries? =
        seriesCache.values.firstNotNullOfOrNull { list -> list.firstOrNull { it.seriesId == seriesId } }
            ?: series(null).firstOrNull { it.seriesId == seriesId }

    /** Now / next for a channel; cached for a couple of minutes and dropped once "now" has ended. */
    suspend fun nowAndNext(streamId: Long): List<IptvProgramme> {
        val nowSec = System.currentTimeMillis() / 1000
        epgCache[streamId]?.let { (fetchedAt, list) ->
            val stillValid = nowSec - fetchedAt < EPG_TTL_SEC && (list.firstOrNull()?.endEpochSec ?: Long.MAX_VALUE) > nowSec
            if (stillValid) return list
        }
        val account = currentAccount() ?: return emptyList()
        val list = runCatching { client.shortEpg(account, streamId) }.getOrDefault(emptyList())
            .filter { it.endEpochSec > nowSec }
        epgCache[streamId] = nowSec to list
        return list
    }

    fun cachedNowAndNext(streamId: Long): List<IptvProgramme>? = epgCache[streamId]?.second

    // ---- Favourites / recents / resume ------------------------------------------------------

    fun toggleFavorite(key: String) {
        scope.launch { store.toggleFavorite(key) }
    }

    fun markChannelWatched(streamId: Long) {
        scope.launch { store.markChannelWatched(streamId) }
    }

    fun saveResume(entry: IptvResumeEntry) {
        scope.launch { store.saveResume(entry) }
    }

    fun removeResume(key: String) {
        scope.launch { store.removeResume(key) }
    }

    fun resumePositionMs(key: String): Long = resume.value.firstOrNull { it.key == key }?.positionMs ?: 0L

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

    private suspend fun <T> cached(
        lockKey: String,
        refresh: Boolean,
        read: () -> T?,
        write: (T) -> Unit,
        load: suspend () -> T
    ): T {
        if (!refresh) read()?.let { return it }
        // Two screens asking for the same big list at once must not download it twice.
        return loadLocks.getOrPut(lockKey) { Mutex() }.withLock {
            if (!refresh) read()?.let { return@withLock it }
            load().also(write)
        }
    }

    companion object {
        private const val ALL = "__all__"
        private const val EPG_TTL_SEC = 120L

        fun favoriteKey(section: IptvSection, id: Long): String = "${section.name.lowercase()}:$id"
    }
}
