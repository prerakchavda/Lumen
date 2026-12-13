package com.seerflix.tv.feature.multiview

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.network.PlayerClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.runCatchingCancellable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/** One tile of Multiview: a channel and the play session streaming it. */
@Immutable
data class MultiviewSlot(
    val slotId: Long,
    val channelId: String,
    val session: PlaybackSessionData? = null,
    val failed: Boolean = false
) {
    val loading: Boolean get() = session == null && !failed
}

@Immutable
data class MultiviewUiState(
    val slots: List<MultiviewSlot> = emptyList(),
    /** Every channel this profile can see (hidden ones left out), for labels and the picker. */
    val channels: List<LiveTvChannel> = emptyList(),
    val channelsLoaded: Boolean = false,
    /** The channel picker is open: for [pickerSlotId], or to add a tile when that is null. */
    val pickerOpen: Boolean = false,
    val pickerSlotId: Long? = null,
    /** Scores of games on the tiles' channels, by programme id. */
    val liveScores: Map<String, com.seerflix.tv.core.data.LiveGame> = emptyMap(),
    /** Tiles this TV's decoders can play at once (up to 9). */
    val maxTiles: Int = 4,
    /** Reconnect dropped provider streams inside each tile (Live TV settings). */
    val stabilizeLiveStreams: Boolean = true
) {
    val canAdd: Boolean get() = slots.size < maxTiles
}

/**
 * Live TV Multiview: up to nine channels playing at once (as many as the TV's decoders allow). Each tile has its own play session on
 * the server; every one is reported started / stopped like a normal channel so the server frees
 * its tuner or live transcode when the tile goes away.
 */
@HiltViewModel
class MultiviewViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val playbackManager: JellyfinPlaybackManager,
    private val catalogRepository: UnifiedCatalogRepository,
    private val prefs: SessionPreferences,
    @PlayerClient val mediaHttpClient: OkHttpClient,
    private val liveScoresRepository: com.seerflix.tv.core.data.LiveScoresRepository
) : ViewModel() {

    val softwareAudioDecodingEnabled: Boolean
        get() = prefs.cachedSoftwareAudioDecoding

    /** Tiles this TV can decode side by side (from its H.264 decoder's instance limit). */
    private val multiviewCapacity: Int = LiveTvEpgHelper.multiviewCapacity(maxAvcDecoderInstances())

    private val _uiState = MutableStateFlow(
        MultiviewUiState(
            maxTiles = multiviewCapacity,
            stabilizeLiveStreams = prefs.cachedLiveTvSettings.streamStabilizer
        )
    )
    val uiState: StateFlow<MultiviewUiState> = _uiState.asStateFlow()

    private var nextSlotId = 1L
    private val userId = CompletableDeferred<String>()
    private val prepareJobs = HashMap<Long, Job>()
    /** Play sessions whose stream started playing (reported started, so they get a stop report). */
    private val startedSessions = HashSet<String>()
    /** Direct (provider URL) failures already retried through the server, per slot. */
    private val directFallbackDone = HashSet<Long>()
    /** Fresh sessions opened per tile since its stream last played (Jellyfin URL went dead). */
    private val freshReopens = HashMap<Long, Int>()

    init {
        val initial = savedStateHandle.get<String>("channels").orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(multiviewCapacity)
        initial.forEach { addSlot(it) }
        if (initial.isEmpty()) _uiState.update { it.copy(pickerOpen = true, pickerSlotId = null) }

        viewModelScope.launch {
            val profile = authRepository.activeProfileFlow.first()
            val id = profile?.jellyfinUserId.orEmpty()
            userId.complete(id)
            if (id.isBlank()) {
                _uiState.update { it.copy(channelsLoaded = true) }
                return@launch
            }
            val channels = runCatchingCancellable { catalogRepository.loadLiveTvChannelsAndPrograms(id) }
                .getOrDefault(emptyList())
                .let { com.seerflix.tv.core.data.LiveTvLineup.arrange(it, profile?.liveTvLayout ?: com.seerflix.tv.core.model.LiveTvLayout()) }
            val visible = LiveTvEpgHelper.visibleChannels(channels, profile?.hiddenLiveChannelIds.orEmpty())
            _uiState.update { it.copy(channels = visible, channelsLoaded = true) }
            if (profile?.showLiveScores == false) return@launch
            // Scores for games on the tiles.
            while (isActive) {
                val now = System.currentTimeMillis()
                val state = _uiState.value
                val onTiles = state.slots.map { it.channelId }.toSet()
                val programs = state.channels.filter { it.id in onTiles }
                    .mapNotNull { LiveTvEpgHelper.nowAndNext(it, now).first }
                val scores = liveScoresRepository.scoresFor(programs, now)
                _uiState.update { if (it.liveScores == scores) it else it.copy(liveScores = scores) }
                delay(com.seerflix.tv.core.data.LiveScoresRepository.REFRESH_MS)
            }
        }
        // Keep each server session alive and its "now playing" entry current.
        viewModelScope.launch {
            while (isActive) {
                delay(PROGRESS_INTERVAL_MS)
                _uiState.value.slots.mapNotNull { it.session }
                    .filter { it.playSessionId in startedSessions }
                    .forEach { playbackManager.enqueueProgress(it, 0L, isPaused = false) }
            }
        }
    }

    fun openPicker(slotId: Long?) {
        if (slotId == null && !_uiState.value.canAdd) return
        _uiState.update { it.copy(pickerOpen = true, pickerSlotId = slotId) }
    }

    fun closePicker() {
        _uiState.update { it.copy(pickerOpen = false, pickerSlotId = null) }
    }

    /** The picker chose [channelId]: put it in the slot being changed, or in a new tile. */
    fun pickChannel(channelId: String) {
        val state = _uiState.value
        val target = state.pickerSlotId
        closePicker()
        if (state.slots.any { it.channelId == channelId }) return
        if (target == null) addSlot(channelId) else replaceChannel(target, channelId)
    }

    fun removeSlot(slotId: Long) {
        val slot = _uiState.value.slots.firstOrNull { it.slotId == slotId } ?: return
        release(slot)
        _uiState.update { s -> s.copy(slots = s.slots.filterNot { it.slotId == slotId }) }
    }

    fun retry(slotId: Long) {
        val slot = _uiState.value.slots.firstOrNull { it.slotId == slotId } ?: return
        release(slot)
        freshReopens.remove(slotId)
        updateSlot(slotId) { it.copy(session = null, failed = false) }
        prepare(slotId, slot.channelId)
    }

    /** The tile's stream played its first frame. */
    fun onStarted(slotId: Long) {
        freshReopens.remove(slotId)
        val session = _uiState.value.slots.firstOrNull { it.slotId == slotId }?.session ?: return
        if (startedSessions.add(session.playSessionId)) {
            playbackManager.enqueueStart(session, 0L)
        }
    }

    /**
     * The tile's stream failed for good. A provider URL that never played is retried once through
     * Jellyfin, and a Jellyfin stream whose URL went dead is reopened with a new session (like the
     * full-screen player does); otherwise the tile shows an error with Retry.
     */
    fun onFailed(slotId: Long, everStarted: Boolean) {
        val slot = _uiState.value.slots.firstOrNull { it.slotId == slotId } ?: return
        val session = slot.session
        release(slot)
        if (session != null && session.isDirectLive && !everStarted && directFallbackDone.add(slotId)) {
            playbackManager.markDirectLiveFailed(session.itemId)
            updateSlot(slotId) { it.copy(session = null, failed = false) }
            prepare(slotId, slot.channelId)
        } else if (session != null && !session.isDirectLive &&
            (freshReopens[slotId] ?: 0) < com.seerflix.tv.core.player.LiveRecovery.MAX_FRESH_SESSIONS
        ) {
            freshReopens[slotId] = (freshReopens[slotId] ?: 0) + 1
            updateSlot(slotId) { it.copy(session = null, failed = false) }
            prepare(slotId, slot.channelId)
        } else {
            updateSlot(slotId) { it.copy(session = null, failed = true) }
        }
    }

    private fun addSlot(channelId: String) {
        if (!_uiState.value.canAdd) return
        val slotId = nextSlotId++
        _uiState.update { it.copy(slots = it.slots + MultiviewSlot(slotId, channelId)) }
        prepare(slotId, channelId)
    }

    private fun replaceChannel(slotId: Long, channelId: String) {
        val slot = _uiState.value.slots.firstOrNull { it.slotId == slotId } ?: return
        release(slot)
        directFallbackDone.remove(slotId)
        freshReopens.remove(slotId)
        updateSlot(slotId) { it.copy(channelId = channelId, session = null, failed = false) }
        prepare(slotId, channelId)
    }

    private fun prepare(slotId: Long, channelId: String) {
        prepareJobs.remove(slotId)?.cancel()
        prepareJobs[slotId] = viewModelScope.launch {
            val uid = userId.await()
            if (uid.isBlank()) {
                updateSlot(slotId) { it.copy(failed = true) }
                return@launch
            }
            // Coming from the full-screen player on this channel: let its stop (which closes its
            // stream / frees the tuner) reach the server before opening the channel again.
            playbackManager.awaitPendingStops(channelId, timeoutMs = PENDING_STOP_WAIT_MS)
            suspend fun open() = playbackManager.preparePlayback(
                userId = uid,
                itemId = channelId,
                // Muting a tile needs decoded (PCM) audio: a bitstreamed track can't be silenced.
                audioPassthroughEnabled = false,
                stereoDownmixEnabled = true
            ).map { it.copy(isLiveTv = true) }.getOrNull()
            // One quiet second try: a tuner the previous screen held may take a moment to free.
            val session = open() ?: run {
                delay(RETRY_DELAY_MS)
                open()
            }
            val current = _uiState.value.slots.firstOrNull { it.slotId == slotId }
            if (current == null || current.channelId != channelId) {
                // The tile was removed or changed while this was loading: free what was opened.
                session?.let { playbackManager.releaseUnusedPlaySession(it.playSessionId) }
                return@launch
            }
            updateSlot(slotId) { it.copy(session = session, failed = session == null) }
        }
    }

    private fun release(slot: MultiviewSlot) {
        prepareJobs.remove(slot.slotId)?.cancel()
        val session = slot.session ?: return
        if (startedSessions.remove(session.playSessionId)) {
            playbackManager.reportStoppedDetached(session, 0L)
        } else {
            playbackManager.releaseUnusedPlaySession(session.playSessionId)
        }
    }

    private fun updateSlot(slotId: Long, transform: (MultiviewSlot) -> MultiviewSlot) {
        _uiState.update { s -> s.copy(slots = s.slots.map { if (it.slotId == slotId) transform(it) else it }) }
    }

    override fun onCleared() {
        _uiState.value.slots.forEach(::release)
        super.onCleared()
    }

    private companion object {
        const val PROGRESS_INTERVAL_MS = 30_000L
        const val PENDING_STOP_WAIT_MS = 3_000L
        const val RETRY_DELAY_MS = 2_000L
    }
}

/** Concurrent instances the best hardware H.264 decoder supports, or null when unknown. */
private fun maxAvcDecoderInstances(): Int? = runCatching {
    android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
        .filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals("video/avc", ignoreCase = true) } }
        .filter { info ->
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) info.isHardwareAccelerated
            else !info.name.startsWith("OMX.google.") && !info.name.startsWith("c2.android.")
        }
        .maxOfOrNull { it.getCapabilitiesForType("video/avc").maxSupportedInstances }
}.getOrNull()
