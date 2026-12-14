package com.seerflix.tv.feature.iptv

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.XtreamClient
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.network.PlayerClient
import com.seerflix.tv.core.player.WatchTimeGrantor
import com.seerflix.tv.core.player.WatchTimeTracker
import kotlinx.coroutines.flow.first
import com.seerflix.tv.core.network.SessionPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import com.seerflix.tv.core.iptv.bookmark
import com.seerflix.tv.core.iptv.recoveryDelayMs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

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
    val activeGroupId: String? = null,
    val activeGroupName: String? = null,
    val favorites: Set<String> = emptySet(),
    /** The profile's watch time is used up or it's bedtime: nothing plays, this says why. */
    val watchTimeBlockedMessage: String? = null,
    /** A parent profile has a PIN, so the time's-up screen can offer more time. */
    val watchTimeCanGrant: Boolean = false
) {
    val current: IptvPlayable? get() = queue.getOrNull(index)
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

    private val watchTime = WatchTimeTracker(authRepository)
    private val profileFlow = authRepository.activeProfileFlow

    private val strings: UiStrings
        get() = stringsForLanguage(sessionPreferences.cachedUiLanguage)

    private val _state = MutableStateFlow(IptvPlayerState())
    val state: StateFlow<IptvPlayerState> = _state.asStateFlow()

    private var lastPositionMs = 0L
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
    private var epgJob: Job? = null
    private val rowEpgRequested = HashSet<Long>()
    private val guideEpgRequested = HashSet<Long>()

    init {
        val queue = repository.queue.value
        _state.update { it.copy(queue = queue, index = repository.queueStartIndex) }
        viewModelScope.launch { repository.favorites.collect { fav -> _state.update { it.copy(favorites = fav) } } }
        viewModelScope.launch {
            repository.recentChannels.collect { recentIds ->
                if (_state.value.current?.kind == IptvSection.LIVE) {
                    refreshRecentChannels(recentIds)
                }
            }
        }
        viewModelScope.launch {
            if (queue.getOrNull(repository.queueStartIndex)?.kind == IptvSection.LIVE) {
                val cats = runCatching { repository.categories(IptvSection.LIVE) }.getOrDefault(emptyList())
                _state.update { it.copy(liveGroups = cats) }
            }
        }
        val startIndex = repository.queueStartIndex
        val startPositionMs = repository.queueStartPositionMs
        viewModelScope.launch {
            // Watch-time limit / bedtime first: nothing starts when time is up.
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
            val canGrant = runCatching { watchTimeGrantor.canGrant(profileId) }.getOrDefault(false)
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
            load(_state.value.index, if (_state.value.isLive) 0L else lastPositionMs)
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
        recovery?.cancel()
        failures = 0
        awaitingNetwork = false
        lastPositionMs = startPositionMs
        triedAlternateFormat = false
        triedCatchupFallback = false
        val live = playable.kind == IptvSection.LIVE && !playable.isCatchup
        _state.update { it.copy(index = index, error = null, programmes = if (live) it.programmes else emptyList()) }
        prepare(playable, startPositionMs)
        if (live) {
            repository.markChannelWatched(playable.id)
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
            runCatching {
                val account = repository.currentAccount() ?: error(strings.iptvErrNotSignedIn)
                val format = liveFormat ?: XtreamClient.preferredLiveFormat(repository.accountInfo.value).also { liveFormat = it }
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
            }.onFailure { e ->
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
        val nowSec = System.currentTimeMillis() / 1000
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
        val all = runCatching { repository.channels(null) }.getOrNull() ?: return false
        val sorted = all.sortedBy { if (it.number > 0) it.number else Int.MAX_VALUE }
        val index = sorted.indexOfFirst { it.number == number }
        if (index < 0) return false
        val queue = sorted.map {
            IptvPlayable(
                kind = IptvSection.LIVE,
                id = it.streamId,
                title = it.name,
                imageUrl = it.logoUrl,
                channelNumber = it.number,
                hasArchive = it.hasArchive
            )
        }
        repository.setQueue(queue, index)
        _state.update { it.copy(queue = queue) }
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
        if (index == _state.value.index && _state.value.error == null) return
        load(index, 0L)
    }

    /** Loads now/next EPG for a visible row inside the in-player glass channel list. */
    fun requestChannelEpg(streamId: Long) {
        repository.cachedNowAndNext(streamId)?.let { cached ->
            if (_state.value.channelEpg[streamId] == null) {
                _state.update { it.copy(channelEpg = it.channelEpg + (streamId to cached)) }
            }
            return
        }
        if (!rowEpgRequested.add(streamId)) return
        viewModelScope.launch {
            val list = runCatching { repository.nowAndNext(streamId) }.getOrDefault(emptyList())
            _state.update { it.copy(channelEpg = it.channelEpg + (streamId to list)) }
        }
    }

    /** Loads multi-hour EPG timeline for a visible row inside the translucent in-player EPG overlay. */
    fun requestGuideEpg(streamId: Long) {
        repository.cachedGuide(streamId)?.let { cached ->
            if (_state.value.guideEpg[streamId] !== cached) {
                _state.update { it.copy(guideEpg = it.guideEpg + (streamId to cached)) }
            }
            return
        }
        if (!guideEpgRequested.add(streamId)) return
        viewModelScope.launch {
            val list = runCatching { repository.guide(streamId) }.getOrDefault(emptyList())
            val nowSec = System.currentTimeMillis() / 1000
            _state.update {
                it.copy(
                    guideEpg = it.guideEpg + (streamId to list),
                    channelEpg = it.channelEpg + (streamId to list.filter { p -> p.endEpochSec > nowSec })
                )
            }
            guideEpgRequested.remove(streamId)
        }
    }

    /** Plays a past archived programme straight from the translucent in-player EPG overlay. */
    fun playCatchupFromOverlay(channel: IptvPlayable, programme: IptvProgramme) {
        val start = programme.serverStart ?: java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date(programme.startEpochSec * 1000))
        val minutes = ((programme.endEpochSec - programme.startEpochSec + 59) / 60).toInt().coerceAtLeast(1)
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
        val updated = listOf(catchupItem)
        repository.setQueue(updated, 0)
        _state.update { it.copy(queue = updated, index = 0) }
        load(0, 0L)
    }

    private fun refreshRecentChannels(recentIds: List<Long>) {
        if (recentIds.isEmpty()) {
            _state.update { it.copy(recentChannels = emptyList()) }
            return
        }
        viewModelScope.launch {
            val byId = _state.value.queue.filter { !it.isCatchup }.associateBy { it.id }.toMutableMap()
            if (recentIds.any { it !in byId }) {
                val all = runCatching { repository.channels(null) }.getOrDefault(emptyList())
                all.forEach { ch ->
                    byId.putIfAbsent(
                        ch.streamId,
                        IptvPlayable(
                            kind = IptvSection.LIVE,
                            id = ch.streamId,
                            title = ch.name,
                            imageUrl = ch.logoUrl,
                            channelNumber = ch.number,
                            hasArchive = ch.hasArchive
                        )
                    )
                }
            }
            val resolved = recentIds.mapNotNull { byId[it] }.take(12)
            _state.update { it.copy(recentChannels = resolved) }
        }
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
        _state.update { it.copy(queue = updated) }
        load(0, 0L)
    }

    /** Switches the active channel group right inside the player overlay without leaving video. */
    fun selectGroup(category: IptvCategory?) {
        viewModelScope.launch {
            val channels = runCatching { repository.channels(category?.id) }.getOrDefault(emptyList())
            if (channels.isEmpty()) return@launch
            val currentId = _state.value.current?.id
            val queue = channels.map {
                IptvPlayable(
                    kind = IptvSection.LIVE,
                    id = it.streamId,
                    title = it.name,
                    imageUrl = it.logoUrl,
                    channelNumber = it.number,
                    hasArchive = it.hasArchive
                )
            }
            val existingIndex = queue.indexOfFirst { it.id == currentId }
            val startIdx = if (existingIndex >= 0) existingIndex else 0
            repository.setQueue(queue, startIdx)
            _state.update {
                it.copy(
                    queue = queue,
                    index = startIdx,
                    activeGroupId = category?.id,
                    activeGroupName = category?.name
                )
            }
        }
    }

    /** VOD: next episode in the queue. Returns false when there is none. */
    fun playNext(): Boolean {
        val s = _state.value
        if (s.isLive || s.index + 1 >= s.queue.size) return false
        load(s.index + 1, repository.resumePositionMs(s.queue[s.index + 1].resumeKey))
        return true
    }

    fun hasNext(): Boolean = !_state.value.isLive && _state.value.index + 1 < _state.value.queue.size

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
                val fallback = runCatching { repository.catchupFallbackUrl(current) }.getOrNull()
                ensureActive()
                if (fallback != null) prepare(current, start, overrideUrl = fallback, forceReload = true)
                else _state.update { it.copy(error = strings.iptvErrCatchup) }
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
        if (s.current != null) load(s.index, if (s.isLive) 0L else lastPositionMs)
    }

    fun toggleFavorite() {
        val current = _state.value.current ?: return
        val key = when (current.kind) {
            IptvSection.SERIES -> current.seriesId?.let { IptvRepository.favoriteKey(IptvSection.SERIES, it) }
            else -> IptvRepository.favoriteKey(current.kind, current.id)
        } ?: return
        repository.toggleFavorite(key)
    }

    fun toggleFavoriteFor(streamId: Long) {
        repository.toggleFavorite(IptvRepository.favoriteKey(IptvSection.LIVE, streamId))
    }

    fun isFavorite(): Boolean {
        val current = _state.value.current ?: return false
        val key = when (current.kind) {
            IptvSection.SERIES -> current.seriesId?.let { IptvRepository.favoriteKey(IptvSection.SERIES, it) }
            else -> IptvRepository.favoriteKey(current.kind, current.id)
        }
        return key != null && key in _state.value.favorites
    }

    /** Movies / episodes: remember where we are (cleared by the store once nearly finished). */
    fun savePosition(positionMs: Long, durationMs: Long) {
        lastPositionMs = positionMs
        val current = _state.value.current ?: return
        if (current.kind == IptvSection.LIVE) return
        val now = System.currentTimeMillis()
        val s = _state.value
        val next = s.queue.getOrNull(s.index + 1)?.bookmark(0L, 0L, now)
        repository.saveResume(current.bookmark(positionMs, durationMs, now), next)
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
