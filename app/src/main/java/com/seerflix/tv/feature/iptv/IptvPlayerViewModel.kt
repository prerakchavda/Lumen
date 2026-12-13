package com.seerflix.tv.feature.iptv

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.XtreamClient
import com.seerflix.tv.core.network.PlayerClient
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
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
    val token: Int
)

@Immutable
data class IptvPlayerState(
    val queue: List<IptvPlayable> = emptyList(),
    val index: Int = 0,
    val stream: IptvStream? = null,
    val error: String? = null,
    /** Now / next for the playing channel (live only). */
    val programmes: List<IptvProgramme> = emptyList(),
    val favorites: Set<String> = emptySet()
) {
    val current: IptvPlayable? get() = queue.getOrNull(index)
    val isLive: Boolean get() = current?.kind == IptvSection.LIVE
}

@HiltViewModel
class IptvPlayerViewModel @Inject constructor(
    private val repository: IptvRepository,
    @PlayerClient val httpClient: OkHttpClient
) : ViewModel() {

    private val _state = MutableStateFlow(IptvPlayerState())
    val state: StateFlow<IptvPlayerState> = _state.asStateFlow()

    private var token = 0
    /** Live: which output format we're on; flips ts <-> m3u8 once when a channel won't play. */
    private var liveFormat: String? = null
    private var triedAlternateFormat = false
    private var epgJob: Job? = null

    init {
        val queue = repository.queue.value
        _state.update { it.copy(queue = queue, index = repository.queueStartIndex) }
        viewModelScope.launch { repository.favorites.collect { fav -> _state.update { it.copy(favorites = fav) } } }
        load(repository.queueStartIndex, repository.queueStartPositionMs)
    }

    private fun load(index: Int, startPositionMs: Long) {
        val playable = _state.value.queue.getOrNull(index) ?: return
        triedAlternateFormat = false
        _state.update { it.copy(index = index, error = null, programmes = if (playable.kind == IptvSection.LIVE) it.programmes else emptyList()) }
        prepare(playable, startPositionMs)
        if (playable.kind == IptvSection.LIVE) {
            repository.markChannelWatched(playable.id)
            refreshEpg(playable)
        }
    }

    private fun prepare(playable: IptvPlayable, startPositionMs: Long) {
        viewModelScope.launch {
            runCatching {
                val account = repository.currentAccount() ?: error("Not signed in to IPTV")
                val format = liveFormat ?: XtreamClient.preferredLiveFormat(repository.accountInfo.value).also { liveFormat = it }
                val url = repository.streamUrl(playable, format)
                IptvStream(
                    playable = playable,
                    url = url,
                    isHls = url.substringBefore('?').endsWith(".m3u8", ignoreCase = true),
                    userAgent = account.effectiveUserAgent,
                    startPositionMs = startPositionMs,
                    token = ++token
                )
            }.onSuccess { stream ->
                _state.update { it.copy(stream = stream, error = null) }
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "Can't play this") }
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

    /** VOD: next episode in the queue. Returns false when there is none. */
    fun playNext(): Boolean {
        val s = _state.value
        if (s.isLive || s.index + 1 >= s.queue.size) return false
        load(s.index + 1, 0L)
        return true
    }

    fun hasNext(): Boolean = !_state.value.isLive && _state.value.index + 1 < _state.value.queue.size

    /**
     * Playback failed. Live channels get one retry in the other output format (some panels only
     * serve HLS for certain channels, others only TS); after that the error is shown.
     */
    fun onPlaybackError(message: String?, positionMs: Long) {
        val s = _state.value
        val current = s.current ?: return
        if (current.kind == IptvSection.LIVE && !triedAlternateFormat) {
            triedAlternateFormat = true
            liveFormat = if (liveFormat == "m3u8") "ts" else "m3u8"
            prepare(current, 0L)
            return
        }
        _state.update { it.copy(error = friendly(message)) }
        if (current.kind != IptvSection.LIVE && positionMs > 0) savePosition(positionMs, 0L)
    }

    fun retry() {
        val s = _state.value
        val current = s.current ?: return
        triedAlternateFormat = false
        _state.update { it.copy(error = null) }
        prepare(current, s.stream?.startPositionMs ?: 0L)
    }

    fun toggleFavorite() {
        val current = _state.value.current ?: return
        val key = when (current.kind) {
            IptvSection.SERIES -> current.seriesId?.let { IptvRepository.favoriteKey(IptvSection.SERIES, it) }
            else -> IptvRepository.favoriteKey(current.kind, current.id)
        } ?: return
        repository.toggleFavorite(key)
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
        val current = _state.value.current ?: return
        if (current.kind == IptvSection.LIVE) return
        repository.saveResume(
            IptvResumeEntry(
                key = current.resumeKey,
                kind = current.kind.name,
                id = current.id,
                title = current.title,
                subtitle = current.subtitle,
                imageUrl = current.imageUrl,
                containerExtension = current.containerExtension,
                seriesId = current.seriesId,
                positionMs = positionMs,
                durationMs = durationMs,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    private fun friendly(message: String?): String {
        val m = message.orEmpty()
        return when {
            "403" in m || "401" in m -> "Your provider refused the stream (login, expired line or too many connections)."
            "404" in m -> "Your provider doesn't have this stream right now."
            "509" in m || "429" in m || "458" in m -> "Too many connections on your IPTV line. Stop playback on another device and retry."
            "timeout" in m.lowercase() || "Timeout" in m -> "The stream took too long to start."
            else -> "Couldn't play this stream." + if (m.isNotBlank()) " ($m)" else ""
        }
    }
}
