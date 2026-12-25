package com.seerflix.tv.feature.iptv

import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.withIptvRow
import com.seerflix.tv.core.player.runCatchingCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val CHANNEL_FOCUS_EPG_DELAY_MS = 300L

/** Coordinates IPTV now/next EPG, timeline guide rows, catch-up loading, and preview suspension. */
internal class IptvEpgCoordinator(
    private val repository: IptvRepository,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<IptvUiState>
) {
    private val _epg = MutableStateFlow<Map<Long, List<IptvProgramme>>>(emptyMap())
    val epg: StateFlow<Map<Long, List<IptvProgramme>>> = _epg.asStateFlow()

    private val _guide = MutableStateFlow<Map<Long, List<IptvProgramme>>>(emptyMap())
    val guide: StateFlow<Map<Long, List<IptvProgramme>>> = _guide.asStateFlow()

    private val _previewSuspended = MutableStateFlow(false)
    val previewSuspended: StateFlow<Boolean> = _previewSuspended.asStateFlow()

    private var epgJob: Job? = null
    private var guideEpoch = 0
    private var epgRequested = HashSet<Long>()
    private var guideRequested = HashSet<Long>()

    fun setPreviewSuspended(suspended: Boolean) {
        _previewSuspended.value = suspended
    }

    fun clear() {
        guideEpoch++
        epgJob?.cancel()
        epgRequested = HashSet()
        guideRequested = HashSet()
        _epg.value = emptyMap()
        _guide.value = emptyMap()
    }

    suspend fun previewStream(channel: IptvChannel): Pair<String, String>? = runCatchingCancellable {
        val account = repository.currentAccount() ?: return null
        repository.streamUrl(channel.toPlayable()) to account.effectiveUserAgent
    }.getOrNull()

    fun onChannelFocused(channel: IptvChannel) {
        repository.cachedNowAndNext(channel.streamId)?.let { cached ->
            _epg.update { it.withIptvRow(channel.streamId, cached) }
        }
        epgJob?.cancel()
        val epoch = guideEpoch
        epgJob = scope.launch {
            delay(CHANNEL_FOCUS_EPG_DELAY_MS)
            val list = repository.nowAndNext(channel.streamId)
            if (epoch == guideEpoch) _epg.update { it.withIptvRow(channel.streamId, list) }
        }
    }

    fun requestRowEpg(channel: IptvChannel) {
        if (channel.epgChannelId.isNullOrBlank()) return
        repository.cachedNowAndNext(channel.streamId)?.let { cached ->
            _epg.update { it.withIptvRow(channel.streamId, cached) }
            return
        }
        requestListing(channel.streamId, timeline = false)
    }

    fun requestGuide(channel: IptvChannel) {
        repository.cachedGuide(channel.streamId)?.let { cached ->
            if (_guide.value[channel.streamId] !== cached) {
                _guide.update { it.withIptvRow(channel.streamId, cached) }
            }
            return
        }
        requestListing(channel.streamId, timeline = true)
    }

    fun openCatchup(channel: IptvChannel) {
        state.update { it.copy(catchup = IptvCatchupState(channel)) }
        scope.launch {
            val result = runCatchingCancellable { repository.catchup(channel) }
            state.update { s ->
                if (s.catchup?.channel?.streamId != channel.streamId) {
                    s
                } else {
                    s.copy(
                        catchup = s.catchup.copy(
                            programmes = result.getOrDefault(emptyList()),
                            loading = false,
                            failed = result.isFailure
                        )
                    )
                }
            }
        }
    }

    fun playCatchup(channel: IptvChannel, programme: IptvProgramme) {
        _previewSuspended.value = true
        repository.setQueue(listOf(repository.catchupPlayable(channel, programme)), 0)
    }

    private fun requestListing(id: Long, timeline: Boolean) {
        val pending = if (timeline) guideRequested else epgRequested
        val epoch = guideEpoch
        if (!pending.add(id)) return
        scope.launch {
            try {
                val list = if (timeline) repository.guide(id) else repository.nowAndNext(id)
                if (epoch != guideEpoch) return@launch
                if (timeline) {
                    _guide.update { it.withIptvRow(id, list) }
                } else {
                    _epg.update { it.withIptvRow(id, list) }
                }
            } finally {
                pending.remove(id)
            }
        }
    }
}
