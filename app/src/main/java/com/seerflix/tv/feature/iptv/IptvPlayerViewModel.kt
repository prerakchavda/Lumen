package com.seerflix.tv.feature.iptv

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.XtreamClient
import com.seerflix.tv.core.iptv.bookmark
import com.seerflix.tv.core.iptv.recoveryDelayMs
import com.seerflix.tv.core.iptv.withIptvRow
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.network.PlayerClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.WatchTimeGrantor
import com.seerflix.tv.core.player.WatchTimeTracker
import com.seerflix.tv.core.player.runCatchingCancellable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject

private const val RECENT_CHANNEL_LIMIT = 12

/** One prepared stream: [token] changes on every (re)load so the screen knows to prepare again. */
@Immutable
data class IptvStream(
    val playable: IptvPlayable,
    val url: String,
    val isHls: Boolean,
    val userAgent: String,
    val startPositionMs: Long,
    val token: Int,
    val forceReload: Boolean = false
)

@Immutable
data class IptvPlayerState(
    val queue: List<IptvPlayable> = emptyList(),
    val index: Int = 0,
    /** Set when playing a catch-up show from the overlay so the live channel [queue] stays intact. */
    val activeCatchup: IptvPlayable? = null,
    val stream: IptvStream? = null,
    val error: String? = null,
    /** Now / next for the playing channel (live only). */
    val programmes: List<IptvProgramme> = emptyList(),
    /** Cached/fetched EPG by channel stream id for the in-player channel overlay. */
    val channelEpg: Map<Long, List<IptvProgramme>> = emptyMap(),
    /** Multi-hour EPG timeline by channel stream id for the translucent in-player EPG overlay. */
    val guideEpg: Map<Long, List<IptvProgramme>> = emptyMap(),
    /** Recently watched channels for the TiviMate-style bottom history strip. */
    val recentChannels: List<IptvPlayable> = emptyList(),
    /** Live TV groups for switching categories without leaving the player. */
    val liveGroups: List<IptvCategory> = emptyList(),
    val browsedChannels: List<IptvPlayable>? = null,
    val activeGroupId: String? = null,
    val activeGroupName: String? = null,
    val favorites: Set<String> = emptySet(),
    /** The profile's watch time is used up or it's bedtime: nothing plays, this says why. */
    val watchTimeBlockedMessage: String? = null,
    /** A parent profile has a PIN, so the time's-up screen can offer more time. */
    val watchTimeCanGrant: Boolean = false
) {
    /** A group is a preview until the viewer picks a channel. A missing match has no playing row. */
    fun forChannelBrowser(): IptvPlayerState {
        val channels = browsedChannels ?: return this
        val playingId = current?.id
        return copy(queue = channels, index = channels.indexOfFirst { it.id == playingId })
    }

    val current: IptvPlayable? get() = activeCatchup ?: queue.getOrNull(index)

    internal fun acceptsCallback(preparedToken: Int?): Boolean =
        stream != null && stream.token == preparedToken && stream.playable == current &&
            error == null && watchTimeBlockedMessage == null

    /** A live channel as it airs (zapping, no seeking). Catch-up of a past show plays like a recording. */
    val isLive: Boolean get() = current?.let { it.kind == IptvSection.LIVE && !it.isCatchup } == true
}

@HiltViewModel
class IptvPlayerViewModel @Inject constructor(
    private val repository: IptvRepository,
    private val sessionPreferences: SessionPreferences,
    authRepository: AuthRepository,
    private val watchTimeGrantor: WatchTimeGrantor,
    @PlayerClient val httpClient: OkHttpClient,
    val sharedPlayer: IptvSharedPlayer
) : ViewModel() {
    private val personal = repository.personal(sessionPreferences.cachedActiveProfileId, viewModelScope)

    private val watchTime = WatchTimeTracker(authRepository)
    private val profileFlow = authRepository.activeProfileFlow

    private val strings: UiStrings
        get() = stringsForLanguage(sessionPreferences.cachedUiLanguage)

    private val _state = MutableStateFlow(IptvPlayerState())
    val state: StateFlow<IptvPlayerState> = _state.asStateFlow()

    internal var lastPositionMs = 0L
        private set
    private var recovery: Job? = null
    private var preparation: Job? = null
    var awaitingNetwork = false
        private set
    private var failures = 0
    private var token = 0

    /** Live: which output format we're on; flips ts <-> m3u8 once when a channel won't play. */
    private var liveFormat: String? = null
    private var triedAlternateFormat = false

    /** Catch-up: switched to the panel's older timeshift link after the usual one failed. */
    private var triedCatchupFallback = false
    private suspend fun channelVisibility(): ChannelVisibility {
        val groups = runCatchingCancellable { repository.categories(IptvSection.LIVE) }.getOrDefault(emptyList())
        return ChannelVisibility(groups, repository.hiddenCategories.value.keys, repository.hideAdult.value)
    }

    private var groupJob: Job? = null
    private var epgJob: Job? = null
    private val rowEpgRequested = HashSet<Long>()
    private val guideEpgRequested = HashSet<Long>()

    init {
        val initialQueue = repository.playQueue.value
        val queue = initialQueue.items
        val startIndex = initialQueue.startIndex
        val startPositionMs = initialQueue.startPositionMs
        _state.update { it.copy(queue = queue, index = startIndex) }
        viewModelScope.launch { personal.favorites.collect { fav -> _state.update { it.copy(favorites = fav) } } }
        viewModelScope.launch {
            personal.recentChannels.collectLatest { recentIds ->
                if (_state.value.current?.kind == IptvSection.LIVE) {
                    refreshRecentChannels(recentIds)
                }
            }
        }
        viewModelScope.launch {
            if (queue.getOrNull(startIndex)?.kind == IptvSection.LIVE) {
                val cats = channelVisibility().groups
                _state.update { it.copy(liveGroups = cats) }
            }
        }
        viewModelScope.launch {
            // Watch-time limit / bedtime first: nothing starts when time is up.
            lastPositionMs = startPositionMs
            val block = profileFlow.first()?.let { watchTime.start(it) }
            if (block != null) blockForWatchTime(block) else load(startIndex, startPositionMs)
        }
    }

    /** [elapsedMs] more playback (from the screen while it plays); stops once time is up. */
    fun addWatchTime(elapsedMs: Long) {
        if (_state.value.watchTimeBlockedMessage != null) return
        watchTime.add(elapsedMs)?.let(::blockForWatchTime)
    }

    private fun blockForWatchTime(block: WatchTimeRules.Block) {
        recovery?.cancel()
        preparation?.cancel()
        sharedPlayer.stop()
        _state.update { it.copy(stream = null, watchTimeBlockedMessage = WatchTimeTracker.message(block, strings)) }
        val profileId = watchTime.currentProfileId ?: return
        viewModelScope.launch {
            val canGrant = runCatchingCancellable { watchTimeGrantor.canGrant(profileId) }.getOrDefault(false)
            _state.update { it.copy(watchTimeCanGrant = canGrant) }
        }
    }

    /** A parent's PIN on the time's-up screen: [minutes] more, then playback picks up again. */
    suspend fun grantMoreWatchTime(pin: String, minutes: Int): WatchTimeGrantor.Result {
        val profileId = watchTime.currentProfileId ?: return WatchTimeGrantor.Result.WrongPin
        val result = watchTimeGrantor.grant(profileId, pin, minutes)
        if (result == WatchTimeGrantor.Result.Granted) {
            profileFlow.first()?.let { watchTime.start(it) }
            _state.update { it.copy(watchTimeBlockedMessage = null, watchTimeCanGrant = false) }
            val catchup = _state.value.activeCatchup
            if (catchup != null) {
                loadPlayable(catchup, lastPositionMs, clearCatchup = false)
            } else {
                load(_state.value.index, if (_state.value.isLive) 0L else lastPositionMs)
            }
        }
        return result
    }

    override fun onCleared() {
        watchTime.flush()
        super.onCleared()
    }

    private fun load(index: Int, startPositionMs: Long) {
        if (_state.value.watchTimeBlockedMessage != null) return
        val playable = _state.value.queue.getOrNull(index) ?: return
        _state.update { it.copy(index = index, activeCatchup = null) }
        loadPlayable(playable, startPositionMs, clearCatchup = true)
    }

    private fun loadPlayable(playable: IptvPlayable, startPositionMs: Long, clearCatchup: Boolean) {
        if (_state.value.watchTimeBlockedMessage != null) return
        recovery?.cancel()
        failures = 0
        awaitingNetwork = false
        lastPositionMs = startPositionMs
        triedAlternateFormat = false
        triedCatchupFallback = false
        val live = playable.kind == IptvSection.LIVE && !playable.isCatchup
        _state.update {
            it.copy(
                activeCatchup = if (clearCatchup) null else playable,
                stream = null,
                error = null,
                programmes = emptyList()
            )
        }
        prepare(playable, startPositionMs)
        if (live) {
            personal.markChannelWatched(playable.id)
            refreshEpg(playable)
        }
    }

    private fun prepare(
        playable: IptvPlayable,
        startPositionMs: Long,
        overrideUrl: String? = null,
        forceReload: Boolean = false
    ) {
        if (_state.value.watchTimeBlockedMessage != null) return
        preparation?.cancel()
        preparation = viewModelScope.launch {
            runCatchingCancellable {
                val account = repository.currentAccount() ?: error(strings.iptvErrNotSignedIn)
                val format = liveFormat
                    ?: XtreamClient.preferredLiveFormat(repository.accountInfo.value).also { liveFormat = it }
                val url = overrideUrl ?: repository.streamUrl(playable, format)
                IptvStream(
                    playable = playable,
                    url = url,
                    isHls = url.substringBefore('?').endsWith(".m3u8", ignoreCase = true),
                    userAgent = account.effectiveUserAgent,
                    startPositionMs = startPositionMs,
                    token = ++token,
                    forceReload = forceReload
                )
            }.onSuccess { stream ->
                ensureActive()
                _state.update { it.copy(stream = stream, error = null) }
            }.onFailure {
                ensureActive()
                _state.update { it.copy(error = strings.iptvErrCantPlay) }
            }
        }
    }

    private fun refreshEpg(playable: IptvPlayable) {
        epgJob?.cancel()
        repository.cachedNowAndNext(playable.id)?.let { cached -> _state.update { it.copy(programmes = cached) } }
        epgJob = viewModelScope.launch {
            val list = repository.nowAndNext(playable.id)
            if (_state.value.current?.id == playable.id) _state.update { it.copy(programmes = list) }
        }
    }

    /** Called when the banner is shown so "now" doesn't go stale on a channel left playing. */
    fun refreshEpgIfStale() {
        val current = _state.value.current ?: return
        if (current.kind != IptvSection.LIVE) return
        val nowSec = System.currentTimeMillis() / MS_PER_SECOND
        val now = _state.value.programmes.firstOrNull()
        if (now == null || now.endEpochSec <= nowSec) refreshEpg(current)
    }

    /**
     * Number keys: tunes the channel with that number, from the zapping list or else from all
     * channels (which then becomes the zapping list). False when there's no such channel.
     */
    suspend fun tuneNumber(number: Int): Boolean {
        val s = _state.value
        if (s.current?.kind != IptvSection.LIVE) return false
        val inQueue = s.queue.indexOfFirst { !it.isCatchup && it.channelNumber == number }
        if (inQueue >= 0) {
            load(inQueue, 0L)
            return true
        }
        val (queue, index) = withContext(Dispatchers.Default) {
            val visibility = channelVisibility()
            val all = runCatchingCancellable { repository.channels(null) }.getOrNull() ?: return@withContext null
            all.numberedQueue(number, visibility::allows)
        } ?: return false
        if (_state.value.current != s.current) return false
        groupJob?.cancel()
        repository.setQueue(queue, index)
        _state.update {
            it.copy(
                queue = queue,
                index = index,
                activeCatchup = null,
                browsedChannels = null,
                activeGroupId = null,
                activeGroupName = null
            )
        }
        load(index, 0L)
        return true
    }

    fun zap(delta: Int) {
        val s = _state.value
        if (!s.isLive || s.queue.size < 2) return
        val next = Math.floorMod(s.index + delta, s.queue.size)
        load(next, 0L)
    }

    fun playIndex(index: Int) {
        if (index == _state.value.index && _state.value.activeCatchup == null && _state.value.error == null) return
        load(index, 0L)
    }

    /** Loads now/next EPG for a visible row inside the in-player glass channel list. */
    fun requestChannelEpg(streamId: Long) {
        requestListing(streamId, timeline = false)
    }

    fun requestGuideEpg(streamId: Long) {
        requestListing(streamId, timeline = true)
    }

    private fun requestListing(id: Long, timeline: Boolean) {
        val pending = if (timeline) guideEpgRequested else rowEpgRequested
        if (!pending.add(id)) return
        viewModelScope.launch {
            try {
                val shows = if (timeline) repository.guide(id) else repository.nowAndNext(id)
                val upcoming = if (timeline) repository.cachedNowAndNext(id) else shows
                _state.update {
                    it.copy(
                        guideEpg = if (timeline) it.guideEpg.withIptvRow(id, shows) else it.guideEpg,
                        channelEpg = if (upcoming != null) it.channelEpg.withIptvRow(id, upcoming) else it.channelEpg
                    )
                }
            } finally {
                pending.remove(id)
            }
        }
    }

    /** Plays a past archived programme straight from the translucent in-player EPG overlay. */
    fun playCatchupFromOverlay(channel: IptvPlayable, programme: IptvProgramme) {
        val start = programme.archiveStart()
        val minutes = programme.archiveMinutes().coerceAtLeast(1)
        val catchupItem = IptvPlayable(
            kind = IptvSection.LIVE,
            id = channel.id,
            title = programme.title,
            subtitle = channel.title,
            imageUrl = channel.imageUrl,
            channelNumber = channel.channelNumber,
            catchupStart = start,
            catchupDurationMin = minutes,
            hasArchive = channel.hasArchive
        )
        loadPlayable(catchupItem, 0L, clearCatchup = false)
    }

    private suspend fun refreshRecentChannels(recentIds: List<Long>) {
        val ids = recentIds.take(RECENT_CHANNEL_LIMIT)
        val queue = _state.value.queue
        val resolved = withContext(Dispatchers.Default) {
            val missing = ids.toMutableSet()
            val matches = mutableMapOf<Long, IptvPlayable>()
            for (item in queue) {
                if (missing.isEmpty()) break
                if (!item.isCatchup && missing.remove(item.id)) matches[item.id] = item
            }
            if (missing.isNotEmpty()) {
                val all = runCatchingCancellable { repository.channels(null) }.getOrDefault(emptyList())
                ensureActive()
                val visibility = channelVisibility()
                for (channel in all) {
                    if (missing.isEmpty()) break
                    if (channel.streamId in missing && visibility.allows(channel)) {
                        missing.remove(channel.streamId)
                        matches[channel.streamId] = channel.toPlayable()
                    }
                }
            }
            ids.mapNotNull { matches[it] }
        }
        _state.update { it.copy(recentChannels = resolved) }
    }

    /** Tunes a channel picked from the TiviMate-style recent channels strip. */
    fun playRecentChannel(playable: IptvPlayable) {
        val s = _state.value
        val inQueue = s.queue.indexOfFirst { !it.isCatchup && it.id == playable.id }
        if (inQueue >= 0) {
            playIndex(inQueue)
            return
        }
        val updated = listOf(playable) + s.queue
        repository.setQueue(updated, 0)
        _state.update { it.copy(queue = updated, activeCatchup = null) }
        load(0, 0L)
    }

    fun selectGroup(category: IptvCategory?) {
        groupJob?.cancel()
        groupJob = viewModelScope.launch {
            val channels = withContext(Dispatchers.Default) {
                val results = runCatchingCancellable { repository.channels(category?.id) }.getOrDefault(emptyList())
                ensureActive()
                val visibility = channelVisibility()
                results.asSequence().filter(visibility::allows).distinctBy { it.streamId }
                    .map { it.toPlayable() }.toList()
            }
            if (channels.isNotEmpty() && _state.value.isLive) {
                _state.update {
                    it.copy(browsedChannels = channels, activeGroupId = category?.id, activeGroupName = category?.name)
                }
            }
        }
    }

    fun tuneFromBrowser(channels: List<IptvPlayable>, index: Int) {
        val channel = channels.getOrNull(index) ?: return
        val state = _state.value
        if (!state.isLive || state.watchTimeBlockedMessage != null) return
        groupJob?.cancel()
        val alreadyPlaying = state.current?.id == channel.id && state.error == null
        repository.setQueue(channels, index)
        _state.update { it.copy(queue = channels, index = index, activeCatchup = null, browsedChannels = null) }
        if (!alreadyPlaying) load(index, 0L)
    }

    /** VOD: next episode in the queue. Returns false when there is none. */
    fun playNext(): Boolean {
        val s = _state.value
        if (s.isLive || s.activeCatchup != null || s.index + 1 >= s.queue.size) return false
        load(s.index + 1, personal.resumePositionMs(s.queue[s.index + 1].resumeKey))
        return true
    }

    fun hasNext(): Boolean {
        val s = _state.value
        return !s.isLive && s.activeCatchup == null && s.index + 1 < s.queue.size
    }

    // Only reset the retry budget after sustained playback, never on a brief READY.
    fun onStablePlayback() {
        failures = 0
        triedAlternateFormat = false
    }

    fun onPlaybackError(message: String?, positionMs: Long, transient: Boolean = true) {
        val s = _state.value
        val current = s.current ?: return
        if (s.watchTimeBlockedMessage != null) return
        recovery?.cancel()
        if (!s.isLive && positionMs > 0) savePosition(positionMs, 0L)
        val start = if (s.isLive) 0L else lastPositionMs
        if (current.isCatchup && !triedCatchupFallback) {
            triedCatchupFallback = true
            recovery = viewModelScope.launch {
                val fallback = runCatchingCancellable { repository.catchupFallbackUrl(current) }.getOrNull()
                ensureActive()
                if (fallback != null) {
                    prepare(current, start, overrideUrl = fallback, forceReload = true)
                } else {
                    _state.update { it.copy(error = strings.iptvErrCatchup) }
                }
            }
            return
        }
        if (s.isLive && !triedAlternateFormat) {
            triedAlternateFormat = true
            liveFormat = if (liveFormat == "m3u8") "ts" else "m3u8"
            prepare(current, 0L, forceReload = true)
            return
        }
        val wait = if (transient) recoveryDelayMs(failures) else null
        if (wait == null) {
            awaitingNetwork = transient
            _state.update { it.copy(error = if (current.isCatchup) strings.iptvErrCatchup else friendly(message)) }
            return
        }
        failures++
        recovery = viewModelScope.launch {
            delay(wait)
            if (_state.value.current == current) {
                prepare(current, start, overrideUrl = s.stream?.url.takeIf { current.isCatchup }, forceReload = true)
            }
        }
    }

    fun retry() {
        val s = _state.value
        val catchup = s.activeCatchup
        if (catchup != null) {
            loadPlayable(catchup, lastPositionMs, clearCatchup = false)
        } else if (s.current != null) {
            load(s.index, if (s.isLive) 0L else lastPositionMs)
        }
    }

    fun toggleFavorite() {
        val current = _state.value.current ?: return
        val key = when (current.kind) {
            IptvSection.SERIES -> current.seriesId?.let { IptvRepository.favoriteKey(IptvSection.SERIES, it) }
            else -> IptvRepository.favoriteKey(current.kind, current.id)
        } ?: return
        personal.toggleFavorite(key)
    }

    fun toggleFavoriteFor(streamId: Long) {
        personal.toggleFavorite(IptvRepository.favoriteKey(IptvSection.LIVE, streamId))
    }

    fun isFavorite(): Boolean {
        val current = _state.value.current ?: return false
        val key = when (current.kind) {
            IptvSection.SERIES -> current.seriesId?.let { IptvRepository.favoriteKey(IptvSection.SERIES, it) }
            else -> IptvRepository.favoriteKey(current.kind, current.id)
        }
        return key != null && key in _state.value.favorites
    }

    /** Movies / episodes: remember where we are. Catch-up keeps [lastPositionMs] in memory for retry/resume. */
    fun savePosition(positionMs: Long, durationMs: Long) {
        val s = _state.value
        val current = s.current ?: return
        if (s.isLive || positionMs <= 0L || !s.acceptsCallback(s.stream?.token)) return
        lastPositionMs = positionMs
        if (current.kind != IptvSection.LIVE) {
            val now = System.currentTimeMillis()
            val next = s.queue.getOrNull(s.index + 1)?.bookmark(0L, 0L, now)
            personal.saveResume(current.bookmark(positionMs, durationMs, now), next)
        }
    }

    private fun friendly(message: String?): String {
        val m = message.orEmpty()
        val strings = strings
        return when {
            "403" in m || "401" in m -> strings.iptvErrRefused
            "404" in m -> strings.iptvErrNoStream
            "509" in m || "429" in m || "458" in m -> strings.iptvErrTooMany
            "timeout" in m.lowercase() -> strings.iptvErrStartTimeout
            else -> strings.iptvErrCantPlay
        }
    }
}
