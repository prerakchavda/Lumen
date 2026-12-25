package com.seerflix.tv.feature.multiview

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.LiveGame
import com.seerflix.tv.core.data.LiveScoresRepository
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.network.PlayerClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.LiveRecovery
import com.seerflix.tv.core.player.WatchTimeGrantor
import com.seerflix.tv.core.player.WatchTimeTracker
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
    val liveScores: Map<String, LiveGame> = emptyMap(),
    /** The profile's watch time is used up or it's bedtime: nothing plays, this says why. */
    val watchTimeBlockedMessage: String? = null,
    /** A parent profile has a PIN, so the time's-up screen can offer more time. */
    val watchTimeCanGrant: Boolean = false
) {
    val canAdd: Boolean get() = slots.size < LiveTvEpgHelper.MULTIVIEW_MAX_TILES
}

/** Injectable service bundle keeping [MultiviewViewModel]'s constructor concise. */
class MultiviewDependencies @Inject constructor(
    val authRepository: AuthRepository,
    val playbackManager: JellyfinPlaybackManager,
    val catalogRepository: UnifiedCatalogRepository,
    val prefs: SessionPreferences,
    @PlayerClient val mediaHttpClient: OkHttpClient,
    val liveScoresRepository: LiveScoresRepository
)

/**
 * Live TV Multiview: up to four channels playing at once. Each tile has its own play session on
 * the server; every one is reported started / stopped like a normal channel so the server frees
 * its tuner or live transcode when the tile goes away or the app moves to the background.
 */
@HiltViewModel
class MultiviewViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val watchTimeGrantor: WatchTimeGrantor,
    private val deps: MultiviewDependencies
) : ViewModel() {

    private val authRepository get() = deps.authRepository
    private val playbackManager get() = deps.playbackManager
    private val catalogRepository get() = deps.catalogRepository
    private val prefs get() = deps.prefs
    val mediaHttpClient: OkHttpClient get() = deps.mediaHttpClient
    private val liveScoresRepository get() = deps.liveScoresRepository

    val softwareAudioDecodingEnabled: Boolean
        get() = prefs.cachedSoftwareAudioDecoding

    private val _uiState = MutableStateFlow(MultiviewUiState())
    val uiState: StateFlow<MultiviewUiState> = _uiState.asStateFlow()

    private var nextSlotId = 1L
    private val userId = CompletableDeferred<String>()
    private val prepareJobs = HashMap<Long, Job>()

    /** Play sessions whose stream started playing (reported started, so they get a stop report). */
    private val startedSessions = HashSet<String>()

    /** Direct (provider URL) failures already retried through the server, per slot. */
    private val directFallbackDone = HashSet<Long>()

    /** Fresh sessions opened per tile since its stream last played stably. */
    private val freshReopens = HashMap<Long, Int>()
    private val watchTime = WatchTimeTracker(authRepository)

    @Volatile private var isBackgrounded = false
    private var blockedChannels: List<String> = emptyList()
    private var sessionInitialized = false

    init {
        val initial = savedStateHandle.get<String>("channels").orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(LiveTvEpgHelper.MULTIVIEW_MAX_TILES)
        initial.forEach { addSlot(it) }
        if (initial.isEmpty()) _uiState.update { it.copy(pickerOpen = true, pickerSlotId = null) }

        viewModelScope.launch {
            val profile = authRepository.activeProfileFlow.first()
            val block = profile?.let { watchTime.start(it) }
            if (block != null) {
                blockForWatchTime(block)
                return@launch
            }
            startChannelsAndScores(profile)
        }
        startWatchTimeTicker()
        startProgressTicker()
    }

    private fun startChannelsAndScores(profile: UserProfile?) {
        if (sessionInitialized) return
        sessionInitialized = true
        val id = profile?.jellyfinUserId.orEmpty()
        userId.complete(id)
        viewModelScope.launch {
            if (id.isBlank()) {
                _uiState.update { it.copy(channelsLoaded = true) }
                return@launch
            }
            val channels = runCatchingCancellable { catalogRepository.loadLiveTvChannelsAndPrograms(id) }
                .getOrDefault(emptyList())
            val visible = LiveTvEpgHelper.visibleChannels(channels, profile?.hiddenLiveChannelIds.orEmpty())
            _uiState.update { it.copy(channels = visible, channelsLoaded = true) }
            if (profile?.showLiveScores == false) return@launch
            while (isActive) {
                if (!isBackgrounded && _uiState.value.watchTimeBlockedMessage == null) {
                    val now = System.currentTimeMillis()
                    val state = _uiState.value
                    val onTiles = state.slots.map { it.channelId }.toSet()
                    val programs = state.channels.filter { it.id in onTiles }
                        .mapNotNull { LiveTvEpgHelper.nowAndNext(it, now).first }
                    val scores = liveScoresRepository.scoresFor(programs, now)
                    _uiState.update { if (it.liveScores == scores) it else it.copy(liveScores = scores) }
                }
                delay(LiveScoresRepository.REFRESH_MS)
            }
        }
    }

    private fun startWatchTimeTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(WatchTimeTracker.TICK_MS)
                if (isBackgrounded || startedSessions.isEmpty() || _uiState.value.watchTimeBlockedMessage != null) {
                    continue
                }
                watchTime.add(WatchTimeTracker.TICK_MS)?.let(::blockForWatchTime)
            }
        }
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(PROGRESS_INTERVAL_MS)
                if (isBackgrounded || _uiState.value.watchTimeBlockedMessage != null) continue
                _uiState.value.slots.mapNotNull { it.session }
                    .filter { it.playSessionId in startedSessions }
                    .forEach { playbackManager.enqueueProgress(it, 0L, isPaused = false) }
            }
        }
    }

    fun onBackgrounded() {
        if (isBackgrounded) return
        isBackgrounded = true
        watchTime.flush()
        _uiState.value.slots.forEach(::release)
        _uiState.update { s -> s.copy(slots = s.slots.map { it.copy(session = null) }) }
    }

    fun onForegrounded() {
        if (!isBackgrounded) return
        isBackgrounded = false
        if (_uiState.value.watchTimeBlockedMessage != null) return
        viewModelScope.launch {
            val block = authRepository.activeProfileFlow.first()?.let { watchTime.start(it) }
            if (isBackgrounded) return@launch
            if (block != null) {
                blockForWatchTime(block)
                return@launch
            }
            _uiState.value.slots.filter { it.session == null && !it.failed }.forEach { slot ->
                prepare(slot.slotId, slot.channelId)
            }
        }
    }

    private fun blockForWatchTime(block: WatchTimeRules.Block) {
        if (_uiState.value.slots.isNotEmpty()) {
            blockedChannels = _uiState.value.slots.map { it.channelId }
        }
        _uiState.value.slots.forEach(::release)
        val message = WatchTimeTracker.message(block, stringsForLanguage(prefs.cachedUiLanguage))
        _uiState.update {
            it.copy(
                slots = emptyList(),
                pickerOpen = false,
                pickerSlotId = null,
                watchTimeBlockedMessage = message
            )
        }
        val profileId = watchTime.currentProfileId ?: return
        viewModelScope.launch {
            val canGrant = runCatchingCancellable { watchTimeGrantor.canGrant(profileId) }.getOrDefault(false)
            _uiState.update { it.copy(watchTimeCanGrant = canGrant) }
        }
    }

    /** A parent's PIN on the time's-up screen: [minutes] more, then restores blocked tiles. */
    suspend fun grantMoreWatchTime(pin: String, minutes: Int): WatchTimeGrantor.Result {
        val profileId = watchTime.currentProfileId ?: return WatchTimeGrantor.Result.WrongPin
        val result = watchTimeGrantor.grant(profileId, pin, minutes)
        if (result == WatchTimeGrantor.Result.Granted) {
            val profile = authRepository.activeProfileFlow.first()
            profile?.let { watchTime.start(it) }
            val restore = blockedChannels
            blockedChannels = emptyList()
            _uiState.update {
                it.copy(
                    watchTimeBlockedMessage = null,
                    watchTimeCanGrant = false,
                    pickerOpen = restore.isEmpty(),
                    pickerSlotId = null
                )
            }
            if (!sessionInitialized) startChannelsAndScores(profile)
            restore.forEach(::addSlot)
        }
        return result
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

    /** The tile's stream played its first frame (reports start; retry budget waits for stable playback). */
    fun onStarted(slotId: Long) {
        val session = _uiState.value.slots.firstOrNull { it.slotId == slotId }?.session ?: return
        if (startedSessions.add(session.playSessionId)) {
            playbackManager.enqueueStart(session, 0L)
        }
    }

    /** Only reset the fresh-session budget after sustained playback, never on first frame alone. */
    fun onStablePlayback(slotId: Long) {
        freshReopens.remove(slotId)
    }

    /**
     * The tile's stream exhausted local reconnects (or never started). Follows [LiveRecovery.decide]:
     * direct provider streams fall back to Jellyfin (pre- and post-start); Jellyfin streams reopen
     * up to [LiveRecovery.MAX_FRESH_SESSIONS] times before showing Retry.
     */
    fun onFailed(slotId: Long, everStarted: Boolean) {
        val slot = _uiState.value.slots.firstOrNull { it.slotId == slotId } ?: return
        val session = slot.session
        release(slot)
        if (session == null) {
            updateSlot(slotId) { it.copy(session = null, failed = true) }
            return
        }
        val exhaustedReconnects = when {
            !everStarted -> 0
            session.isDirectLive -> LiveRecovery.DIRECT_MAX_RECONNECTS
            else -> LiveRecovery.SERVER_MAX_SAME_URL_RECONNECTS
        }
        val action = LiveRecovery.decide(
            isDirectLive = session.isDirectLive,
            started = everStarted,
            reconnects = exhaustedReconnects,
            freshSessions = freshReopens[slotId] ?: 0
        )
        handleRecoveryAction(slotId, slot.channelId, session, action)
    }

    private fun handleRecoveryAction(
        slotId: Long,
        channelId: String,
        session: PlaybackSessionData,
        action: LiveRecovery.Action
    ) {
        when (action) {
            LiveRecovery.Action.FALLBACK_TO_SERVER -> {
                if (directFallbackDone.add(slotId)) {
                    playbackManager.markDirectLiveFailed(session.itemId)
                    updateSlot(slotId) { it.copy(session = null, failed = false) }
                    prepare(slotId, channelId)
                } else {
                    updateSlot(slotId) { it.copy(session = null, failed = true) }
                }
            }
            LiveRecovery.Action.FRESH_SESSION -> {
                freshReopens[slotId] = (freshReopens[slotId] ?: 0) + 1
                updateSlot(slotId) { it.copy(session = null, failed = false) }
                prepare(slotId, channelId)
            }
            LiveRecovery.Action.RECONNECT, LiveRecovery.Action.GIVE_UP ->
                updateSlot(slotId) { it.copy(session = null, failed = true) }
        }
    }

    private fun addSlot(channelId: String) {
        if (!_uiState.value.canAdd || _uiState.value.watchTimeBlockedMessage != null) return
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
        if (isBackgrounded) return
        prepareJobs.remove(slotId)?.cancel()
        prepareJobs[slotId] = viewModelScope.launch {
            val uid = userId.await()
            if (isBackgrounded) return@launch
            if (uid.isBlank()) {
                updateSlot(slotId) { it.copy(failed = true) }
                return@launch
            }
            playbackManager.awaitPendingStops(channelId, timeoutMs = PENDING_STOP_WAIT_MS)
            suspend fun open() = playbackManager.preparePlayback(
                userId = uid,
                itemId = channelId,
                audioPassthroughEnabled = false,
                stereoDownmixEnabled = true
            ).map { it.copy(isLiveTv = true) }.getOrNull()
            val session = open() ?: run {
                delay(RETRY_DELAY_MS)
                if (isBackgrounded) null else open()
            }
            val current = _uiState.value.slots.firstOrNull { it.slotId == slotId }
            if (isBackgrounded || current == null || current.channelId != channelId) {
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
        watchTime.flush()
        _uiState.value.slots.forEach(::release)
        super.onCleared()
    }

    private companion object {
        const val PROGRESS_INTERVAL_MS = 30_000L
        const val PENDING_STOP_WAIT_MS = 3_000L
        const val RETRY_DELAY_MS = 2_000L
    }
}
