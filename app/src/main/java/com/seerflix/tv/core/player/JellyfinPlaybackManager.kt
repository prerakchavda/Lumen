package com.seerflix.tv.core.player

import com.seerflix.tv.core.data.CrossServerCopies
import com.seerflix.tv.core.data.CrossServerMerge
import com.seerflix.tv.core.data.ItemCopy
import com.seerflix.tv.core.data.crossServerVersions
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.JellyfinServer
import com.seerflix.tv.core.model.ServerScopedId
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.ServerSession
import com.seerflix.tv.core.network.scopedTo
import com.seerflix.tv.core.network.unscoped
import com.seerflix.tv.core.model.ChapterMarker
import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.MediaSourceOption
import com.seerflix.tv.core.model.PlayMethod
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.TrickplayInfo
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinDeviceProfileDto
import com.seerflix.tv.core.network.JellyfinCodecProfileDto
import com.seerflix.tv.core.network.JellyfinProfileConditionDto
import com.seerflix.tv.core.network.JellyfinDirectPlayProfileDto
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinMediaSegmentDto
import com.seerflix.tv.core.network.JellyfinMediaSourceDto
import com.seerflix.tv.core.network.JellyfinPlaybackInfoRequest
import com.seerflix.tv.core.network.JellyfinPlaybackInfoResponse
import com.seerflix.tv.core.network.JellyfinPlaybackProgressRequest
import com.seerflix.tv.core.network.JellyfinSubtitleProfileDto
import com.seerflix.tv.core.network.JellyfinTranscodingProfileDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Like [runCatching] but rethrows [CancellationException] so cancelled coroutines stay cancelled
 * instead of being reported as a regular failure (e.g. "Playback initialization failed").
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}

/** Intro / recap / credits / commercial / preview markers (Jellyfin media segments). Not needed for the first frame. */
data class PlaybackSegments(
    val introStartTicks: Long? = null,
    val introEndTicks: Long? = null,
    val recapStartTicks: Long? = null,
    val recapEndTicks: Long? = null,
    val creditsStartTicks: Long? = null,
    val creditsEndTicks: Long? = null,
    val extraSegments: List<SkipSegment> = emptyList()
) {
    fun applyTo(session: PlaybackSessionData): PlaybackSessionData = session.copy(
        introStartTicks = introStartTicks,
        introEndTicks = introEndTicks,
        recapStartTicks = recapStartTicks,
        recapEndTicks = recapEndTicks,
        creditsStartTicks = creditsStartTicks,
        creditsEndTicks = creditsEndTicks,
        extraSkipSegments = extraSegments
    )

    companion object {
        fun from(segments: List<JellyfinMediaSegmentDto>): PlaybackSegments {
            val valid = segments.filter { it.endTicks > it.startTicks }
            val intro = valid.firstOrNull { it.type.equals("Intro", ignoreCase = true) }
            val recap = valid.firstOrNull { it.type.equals("Recap", ignoreCase = true) }
            val credits = valid.firstOrNull {
                it.type.equals("Outro", ignoreCase = true) || it.type.equals("Credits", ignoreCase = true)
            }
            val extras = valid.mapNotNull { dto ->
                val type = when {
                    dto.type.equals("Commercial", ignoreCase = true) -> SkipSegmentType.COMMERCIAL
                    dto.type.equals("Preview", ignoreCase = true) -> SkipSegmentType.PREVIEW
                    else -> null
                } ?: return@mapNotNull null
                SkipSegment(type, dto.startTicks, dto.endTicks)
            }.sortedBy { it.startTicks }
            return PlaybackSegments(
                introStartTicks = intro?.startTicks,
                introEndTicks = intro?.endTicks,
                recapStartTicks = recap?.startTicks,
                recapEndTicks = recap?.endTicks,
                creditsStartTicks = credits?.startTicks,
                creditsEndTicks = credits?.endTicks,
                extraSegments = extras
            )
        }

        fun of(session: PlaybackSessionData) = PlaybackSegments(
            introStartTicks = session.introStartTicks,
            introEndTicks = session.introEndTicks,
            recapStartTicks = session.recapStartTicks,
            recapEndTicks = session.recapEndTicks,
            creditsStartTicks = session.creditsStartTicks,
            creditsEndTicks = session.creditsEndTicks,
            extraSegments = session.extraSkipSegments
        )
    }
}

/** The episode that follows the one being played ("Up Next"). Only needed near the end. */
data class NextEpisodeInfo(val id: String, val title: String) {
    companion object {
        fun of(item: JellyfinItemDto) = NextEpisodeInfo(
            id = item.id,
            title = "S${item.parentIndexNumber ?: 1}:E${item.indexNumber ?: 0} • ${item.name}"
        )
    }
}

/**
 * A playback session that is ready to start, plus the data that is fetched in the background so
 * it doesn't delay the first frame. A deferred completes with `null` when its lookup failed
 * (as opposed to "there is none", e.g. [PlaybackSegments] with no markers / a null next episode
 * inside a successful [NextEpisodeLookup]).
 */
class PreparedPlayback(
    val session: PlaybackSessionData,
    /** Frame rate of the primary video stream per Jellyfin's metadata, for early display-mode matching. */
    val videoFrameRate: Float?,
    val segments: Deferred<PlaybackSegments?>?,
    val nextEpisode: Deferred<NextEpisodeLookup?>?,
    /** Maximum linear PCM channel count supported by the active HDMI / TV audio sink. */
    val maxPcmChannels: Int = 8
)

/** Wrapper so a successful "no next episode" (null [next]) differs from a failed lookup. */
data class NextEpisodeLookup(val next: NextEpisodeInfo?)

/** Live player state included in Jellyfin `/Sessions/Playing*` progress reports. */
data class PlaybackReportState(
    val playMethod: String? = null,
    val audioStreamIndex: Int? = null,
    val subtitleStreamIndex: Int? = null,
    val isMuted: Boolean? = null,
    val volumeLevel: Int? = null,
    val playbackRate: Float? = null
)

@Singleton
class JellyfinPlaybackManager @Inject constructor(
    private val jellyfinApi: JellyfinApi,
    private val prefs: SessionPreferences,
    private val capabilityProvider: DeviceCapabilityProvider = DeviceCapabilityProvider.Permissive,
    /** The extra servers; null (unit tests) = the home server only. [jellyfinApi] is the home server. */
    private val servers: JellyfinServers? = null,
    private val copies: CrossServerCopies? = null
) {
    /** What is about to be played: the server it is on and the item with that server's raw ids. */
    private class Target(val session: ServerSession, val item: JellyfinItemDto)

    /** UI strings for the active profile's language (error texts and fallback track labels). */
    private val strings: UiStrings
        get() = stringsForLanguage(prefs.cachedUiLanguage)

    private fun homeSession(userId: String): ServerSession =
        ServerSession(prefs.serverById(ServerScopedId.HOME) ?: HOME_SERVER, jellyfinApi, userId)

    /** The session of the server that owns [scopedId]; null when the profile has no account there. */
    private fun sessionFor(scopedId: String, userId: String): ServerSession? =
        if (ServerScopedId.isHome(scopedId)) homeSession(userId) else servers?.sessionForItem(scopedId, userId)

    /** Requested quality limited by the server's own streaming cap (home or extra server). */
    private fun cappedBitrate(requested: Long?, session: ServerSession): Long? =
        listOfNotNull(requested, session.server.maxStreamingBitrateBps).minOrNull()

    /**
     * Process-lifetime scope for fire-and-forget reports (e.g. "playback stopped") that must
     * survive the PlayerScreen being disposed and its ViewModel being cleared.
     */
    private val reportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** A "stopped" report still in flight and the (normalized) item / series ids it covers. */
    private class PendingStop(val ids: Set<String>, val job: Job)

    /** "Stopped" reports still in flight, keyed by play session. */
    private val pendingStops = ConcurrentHashMap<String, PendingStop>()

    private val _stopReported = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Scoped item id of every item whose "stopped" report has finished (sent or failed). */
    val stopReported: SharedFlow<String> = _stopReported.asSharedFlow()

    /**
     * Waits (bounded) for in-flight "stopped" reports. Jellyfin only saves the resume position once
     * it has processed the stop (after killing any transcode, which can take a few seconds), so
     * anything that reads the resume position right after leaving the player must wait for it.
     */
    suspend fun awaitPendingStops(
        itemId: String? = null,
        timeoutMs: Long = PENDING_STOP_TIMEOUT_MS
    ) {
        val wanted = itemId?.let(::normalizeStopId)
        val jobs = pendingStops.values
            .filter { wanted == null || wanted in it.ids }
            .map { it.job }
        if (jobs.isEmpty()) return
        withTimeoutOrNull(timeoutMs) { jobs.forEach { it.join() } }
    }

    /**
     * Start / progress / stop reports go out one at a time, in the order they were made. Sent
     * concurrently, a progress report could reach the server after the stop and bring the
     * session back as "now playing" (and rewrite the watched position). Bounded so server stalls
     * cannot grow memory unboundedly.
     */
    private val reportQueue = Channel<suspend () -> Unit>(
        capacity = 128,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )

    /** Play sessions already reported stopped: later progress for them is dropped (bounded LRU). */
    private val stoppedPlaySessionIds = java.util.Collections.synchronizedSet(
        java.util.Collections.newSetFromMap(
            object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 256
            }
        )
    )

    /**
     * A live stream (Live TV tuner / M3U connection) the server opened for a play session. Jellyfin
     * keeps it open until a stop report carrying its LiveStreamId arrives, so every entry is taken
     * out of [openLiveStreams] exactly once, by whoever sends that stop.
     */
    private class OpenLiveStream(val session: PlaybackSessionData, val liveStreamId: String)

    /** Open live streams by play session id. */
    private val openLiveStreams = java.util.concurrent.ConcurrentHashMap<String, OpenLiveStream>()

    init {
        reportScope.launch {
            for (job in reportQueue) runCatchingCancellable { job() }
        }
    }

    /** The live stream the server opened for [playSessionId], if any (sent with every report). */
    fun liveStreamIdOf(playSessionId: String): String? = openLiveStreams[playSessionId]?.liveStreamId

    /**
     * Releases a prepared play session that never became the playing one (e.g. a channel passed
     * while surfing, or a session replaced before it started): if the server opened a live stream
     * for it, a stop report carrying the LiveStreamId frees the tuner. No-op otherwise, and for a
     * session that was already reported stopped.
     */
    fun releaseUnusedPlaySession(playSessionId: String) {
        val live = openLiveStreams.remove(playSessionId) ?: return
        stoppedPlaySessionIds += playSessionId
        reportQueue.trySend { reportStopped(live.session, 0L, liveStreamId = live.liveStreamId) }
    }

    /**
     * Channels (scoped ids) whose direct provider URL failed, with when (epoch ms): they go through
     * the server instead. Saved to disk so a broken URL doesn't cost a failed attempt after every
     * restart, and forgotten after [DIRECT_LIVE_FAILURE_TTL_MS] so a fixed provider is tried again.
     */
    private val directLiveFailures = ConcurrentHashMap<String, Long>()

    /** Set once the saved failures were read (or reading failed). */
    @Volatile
    private var directLiveFailuresLoaded = false
    private val directLiveFailuresLoadLock = kotlinx.coroutines.sync.Mutex()

    private suspend fun ensureDirectLiveFailuresLoaded() {
        if (directLiveFailuresLoaded) return
        directLiveFailuresLoadLock.withLock {
            if (directLiveFailuresLoaded) return
            val saved = runCatchingCancellable { prefs.directLiveFailures() }.getOrNull().orEmpty()
            // A failure marked while loading is newer than the saved one.
            saved.forEach { (id, at) -> directLiveFailures.putIfAbsent(id, at) }
            directLiveFailuresLoaded = true
        }
    }

    /** True when [channelId] (scoped) recently failed to play from its provider URL. */
    private suspend fun directLiveRecentlyFailed(channelId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        ensureDirectLiveFailuresLoaded()
        val at = directLiveFailures[channelId] ?: return false
        return isRecentDirectLiveFailure(at, nowMs)
    }

    /** [channelId] (scoped) couldn't be played from its provider URL: use Jellyfin's stream next time. */
    fun markDirectLiveFailed(channelId: String) {
        val now = System.currentTimeMillis()
        directLiveFailures[channelId] = now
        reportScope.launch {
            runCatchingCancellable {
                ensureDirectLiveFailuresLoaded()
                prefs.saveDirectLiveFailures(
                    directLiveFailures.filterValues { isRecentDirectLiveFailure(it, now) }
                )
            }
        }
    }

    /** Remembers the live stream [session] plays from (see [OpenLiveStream]). */
    private fun registerLiveStream(session: PlaybackSessionData, liveStreamId: String?) {
        if (liveStreamId.isNullOrBlank()) return
        openLiveStreams[session.playSessionId] = OpenLiveStream(session, liveStreamId)
    }

    /** Stops (and so closes) the live streams of a PlaybackInfo answer that is not used. */
    private fun releaseLiveStreamsOf(server: ServerSession, rawItemId: String, playback: JellyfinPlaybackInfoResponse) {
        val playSessionId = playback.playSessionId ?: return
        playback.mediaSources.filter { !it.liveStreamId.isNullOrBlank() }.forEach { source ->
            reportQueue.trySend {
                runCatchingCancellable {
                    server.api.reportPlaybackStopped(
                        JellyfinPlaybackProgressRequest(
                            itemId = rawItemId,
                            mediaSourceId = source.id,
                            playSessionId = playSessionId,
                            positionTicks = 0L,
                            canSeek = false,
                            liveStreamId = source.liveStreamId
                        )
                    )
                }
            }
        }
    }

    /** Queues a "playback started" report (ordered with progress / stop reports). */
    fun enqueueStart(
        session: PlaybackSessionData,
        positionTicks: Long,
        reportState: PlaybackReportState? = null
    ) {
        // A session handed to an external player and resumed here is started again.
        stoppedPlaySessionIds.remove(session.playSessionId)
        reportQueue.trySend { reportStart(session, positionTicks, reportState) }
    }

    /** Queues a progress report; dropped if the session is reported stopped before it is sent. */
    fun enqueueProgress(
        session: PlaybackSessionData,
        positionTicks: Long,
        isPaused: Boolean,
        reportState: PlaybackReportState? = null
    ) {
        reportQueue.trySend {
            if (session.playSessionId !in stoppedPlaySessionIds) {
                reportProgress(session, positionTicks, isPaused, reportState)
            }
        }
    }

    /**
     * Resolves a playable session. Only the calls needed to start the stream are awaited; media
     * segments and the next episode are not fetched (use [preparePlaybackWithExtras] for those).
     */
    suspend fun preparePlayback(
        userId: String,
        itemId: String,
        maxBitrateBps: Long? = null,
        mediaSourceId: String? = null,
        audioPassthroughEnabled: Boolean = true,
        stereoDownmixEnabled: Boolean = false,
        assSubtitleMode: AssSubtitleMode = AssSubtitleMode.STYLED,
        burnInSubtitleIndex: Int? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        softwareAudioDecodingEnabled: Boolean = prefs.cachedSoftwareAudioDecoding,
        forceHls: Boolean = false,
        forceServerAudioTranscode: Boolean = false
    ): Result<PlaybackSessionData> = prepareInternal(
        extrasScope = null,
        userId = userId,
        itemId = itemId,
        maxBitrateBps = maxBitrateBps,
        mediaSourceId = mediaSourceId,
        audioPassthroughEnabled = audioPassthroughEnabled,
        stereoDownmixEnabled = stereoDownmixEnabled,
        assSubtitleMode = assSubtitleMode,
        burnInSubtitleIndex = burnInSubtitleIndex,
        audioStreamIndex = audioStreamIndex,
        subtitleStreamIndex = subtitleStreamIndex,
        softwareAudioDecodingEnabled = softwareAudioDecodingEnabled,
        forceHls = forceHls,
        forceServerAudioTranscode = forceServerAudioTranscode
    ).map { it.session }

    /**
     * Like [preparePlayback], but also starts fetching media segments (skip intro/recap, credits)
     * and the next episode in [extrasScope] as soon as the item is resolved. The session is
     * returned as soon as PlaybackInfo is known; the extras complete later and must be merged by
     * the caller. Cancelling [extrasScope] cancels them.
     */
    suspend fun preparePlaybackWithExtras(
        extrasScope: CoroutineScope,
        userId: String,
        itemId: String,
        maxBitrateBps: Long? = null,
        mediaSourceId: String? = null,
        audioPassthroughEnabled: Boolean = true,
        stereoDownmixEnabled: Boolean = false,
        assSubtitleMode: AssSubtitleMode = AssSubtitleMode.STYLED,
        burnInSubtitleIndex: Int? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        softwareAudioDecodingEnabled: Boolean = prefs.cachedSoftwareAudioDecoding,
        forceHls: Boolean = false,
        forceServerAudioTranscode: Boolean = false
    ): Result<PreparedPlayback> = prepareInternal(
        extrasScope = extrasScope,
        userId = userId,
        itemId = itemId,
        maxBitrateBps = maxBitrateBps,
        mediaSourceId = mediaSourceId,
        audioPassthroughEnabled = audioPassthroughEnabled,
        stereoDownmixEnabled = stereoDownmixEnabled,
        assSubtitleMode = assSubtitleMode,
        burnInSubtitleIndex = burnInSubtitleIndex,
        audioStreamIndex = audioStreamIndex,
        subtitleStreamIndex = subtitleStreamIndex,
        softwareAudioDecodingEnabled = softwareAudioDecodingEnabled,
        forceHls = forceHls,
        forceServerAudioTranscode = forceServerAudioTranscode
    )

    private suspend fun prepareInternal(
        extrasScope: CoroutineScope?,
        userId: String,
        itemId: String,
        maxBitrateBps: Long?,
        mediaSourceId: String?,
        audioPassthroughEnabled: Boolean,
        stereoDownmixEnabled: Boolean,
        assSubtitleMode: AssSubtitleMode,
        burnInSubtitleIndex: Int?,
        audioStreamIndex: Int?,
        subtitleStreamIndex: Int?,
        softwareAudioDecodingEnabled: Boolean,
        forceHls: Boolean,
        forceServerAudioTranscode: Boolean
    ): Result<PreparedPlayback> {
        // Play session built here; if the caller is cancelled before it gets the result (fast
        // channel surfing), nobody would ever stop it and an opened live stream would hold its tuner.
        var builtPlaySessionId: String? = null
        try {
            return prepareSession(
                extrasScope, userId, itemId, maxBitrateBps, mediaSourceId, audioPassthroughEnabled,
                stereoDownmixEnabled, assSubtitleMode, burnInSubtitleIndex, audioStreamIndex,
                subtitleStreamIndex, softwareAudioDecodingEnabled, forceHls, forceServerAudioTranscode
            ) { builtPlaySessionId = it }
        } catch (e: CancellationException) {
            builtPlaySessionId?.let { releaseUnusedPlaySession(it) }
            throw e
        }
    }

    private suspend fun prepareSession(
        extrasScope: CoroutineScope?,
        userId: String,
        itemId: String,
        maxBitrateBps: Long?,
        mediaSourceId: String?,
        audioPassthroughEnabled: Boolean,
        stereoDownmixEnabled: Boolean,
        assSubtitleMode: AssSubtitleMode,
        burnInSubtitleIndex: Int?,
        audioStreamIndex: Int?,
        subtitleStreamIndex: Int?,
        softwareAudioDecodingEnabled: Boolean,
        forceHls: Boolean,
        forceServerAudioTranscode: Boolean,
        onSessionBuilt: (playSessionId: String) -> Unit
    ): Result<PreparedPlayback> = runCatchingCancellable {
        coroutineScope {
            // Ids arrive server scoped; from here on each call goes to the owning server with the
            // raw id, and only the finished session carries scoped ids again.
            val requestedSession = sessionFor(itemId, userId)
                ?: error(strings.playerErrorSignInAgain)
            val requestedSourceId = mediaSourceId?.let { ServerScopedId.rawOf(it) }
            val capabilities = if (prefs.cachedMatchDeviceCapabilities) {
                // MediaCodecList / AudioCapabilities / display HDR queries: keep them off Main.
                withContext(Dispatchers.Default) { capabilityProvider.current() }
            } else {
                DeviceMediaCapabilities.PERMISSIVE
            }
            val effectiveMaxAudioChannels = when {
                stereoDownmixEnabled -> 2
                forceServerAudioTranscode -> capabilities.maxPcmChannels.coerceIn(2, 6)
                else -> null
            }
            fun deviceProfileFor(session: ServerSession) = buildDeviceProfile(
                maxBitrateBps = cappedBitrate(maxBitrateBps, session),
                audioPassthroughEnabled = audioPassthroughEnabled,
                stereoDownmixEnabled = stereoDownmixEnabled,
                assSubtitleMode = assSubtitleMode,
                burnInSubtitleIndex = burnInSubtitleIndex,
                capabilities = capabilities,
                softwareAudioDecodingEnabled = softwareAudioDecodingEnabled,
                forceServerAudioTranscode = forceServerAudioTranscode
            )
            val initialEnableDirectPlay = if (forceHls || forceServerAudioTranscode || burnInSubtitleIndex != null) false else null
            fun playbackInfoAsync(
                session: ServerSession,
                id: String,
                sourceId: String?,
                enableDirectPlay: Boolean? = initialEnableDirectPlay,
                // Not until we know the item is a channel that has to go through the server: an
                // opened stream holds a tuner / provider connection even if it is never played.
                autoOpenLiveStream: Boolean = false
            ): Deferred<JellyfinPlaybackInfoResponse?> = async {
                runCatchingCancellable {
                    session.api.getPlaybackInfo(
                        itemId = id,
                        userId = session.userId,
                        body = JellyfinPlaybackInfoRequest(
                            userId = session.userId,
                            mediaSourceId = sourceId,
                            audioStreamIndex = audioStreamIndex,
                            subtitleStreamIndex = burnInSubtitleIndex ?: subtitleStreamIndex,
                            maxAudioChannels = effectiveMaxAudioChannels,
                            deviceProfile = deviceProfileFor(session),
                            enableDirectPlay = enableDirectPlay,
                            autoOpenLiveStream = autoOpenLiveStream
                        )
                    )
                }.getOrNull()
            }

            // Almost every request is a direct movie/episode id, so PlaybackInfo (the slowest call)
            // is requested speculatively alongside the item details instead of after them. For a
            // Series/Season the speculative request is dropped once the episode is resolved.
            val requestedRawId = requestedSession.raw(itemId)
            val speculativePlayback = playbackInfoAsync(requestedSession, requestedRawId, requestedSourceId)
            val requested = requestedSession.api.getItemDetails(
                requestedSession.userId, requestedRawId, fields = PLAYBACK_ITEM_FIELDS
            )
            var target: Target
            var sourceId = requestedSourceId
            var playbackDeferred: Deferred<JellyfinPlaybackInfoResponse?>
            if (requested.type.equals("Series", ignoreCase = true) || requested.type.equals("Season", ignoreCase = true)) {
                speculativePlayback.cancel()
                val candidate = resolveEpisodeToPlay(userId, requestedSession, requested)
                // The episode id is known now: fetch its details and PlaybackInfo in parallel.
                val detailsDeferred = async {
                    runCatchingCancellable {
                        candidate.session.api.getItemDetails(
                            candidate.session.userId, candidate.item.id, fields = PLAYBACK_ITEM_FIELDS
                        )
                    }.getOrDefault(candidate.item)
                }
                playbackDeferred = playbackInfoAsync(candidate.session, candidate.item.id, requestedSourceId)
                target = Target(candidate.session, detailsDeferred.await())
            } else {
                target = Target(requestedSession, requested)
                playbackDeferred = speculativePlayback
            }

            // The same title on the other servers (empty unless it really is on several): the home
            // server's copy is played first, the rest become extra versions, and the most recent
            // progress of any copy is where playback resumes.
            var others = copies?.others(
                target.item.scopedTo(target.session.id), userId, itemFields = PLAYBACK_ITEM_FIELDS
            ).orEmpty()
            // An explicitly chosen version (Versions picker / in-player switch) pins this copy.
            val versionChosen = sourceId != null && target.item.mediaSources.any { it.id == sourceId }
            val homeCopy = others.firstOrNull { it.session.isHome }
            if (!versionChosen && !target.session.isHome && homeCopy != null) {
                playbackDeferred.cancel()
                val asked = target
                target = Target(homeCopy.session, homeCopy.item.unscoped())
                sourceId = null
                playbackDeferred = playbackInfoAsync(target.session, target.item.id, null)
                others = others.filterNot { it === homeCopy } +
                    ItemCopy(asked.session, asked.item.scopedTo(asked.session.id))
            }
            val session = target.session
            val item = target.item
            var playback = playbackDeferred.await()

            // Live TV: play the provider / tuner URL directly when Jellyfin exposes one (no relay,
            // no ffmpeg: faster channel changes, no server-side drops). Otherwise, or after this
            // channel failed that way, have the server open the stream as before.
            val isChannel = item.type.equals("TvChannel", ignoreCase = true)
            val directLive = if (isChannel && !forceHls && burnInSubtitleIndex == null &&
                !directLiveRecentlyFailed(session.scope(item.id))
            ) {
                playback?.let { pickDirectLiveSource(it, sourceId) }
            } else null
            val openLive = isChannel && directLive == null
            if (openLive) {
                playback = playbackInfoAsync(session, item.id, sourceId, autoOpenLiveStream = true).await() ?: playback
            }

            // Server quirk: when a file's audio track isn't flagged default (or user picked a track
            // whose codec or channel count requires server conversion), Jellyfin may approve direct
            // play without checking the audio track. Ask again with direct play off to get converted audio.
            if (directLive == null && playback != null &&
                directPlaysUnsupportedAudio(playback, sourceId, deviceProfileFor(session), audioStreamIndex)
            ) {
                val first: JellyfinPlaybackInfoResponse = playback
                playback = playbackInfoAsync(session, item.id, sourceId, enableDirectPlay = false, autoOpenLiveStream = openLive).await() ?: first
                // A live stream the server opened for the discarded answer is never played.
                if (playback !== first) releaseLiveStreamsOf(session, item.id, first)
            }

            // Start the non-critical lookups now so they overlap with session building / player
            // preparation. They never fail (a failure completes them with null).
            val segmentsDeferred = extrasScope?.async {
                runCatchingCancellable { PlaybackSegments.from(session.api.getMediaSegments(item.id).items) }.getOrNull()
            }
            val nextEpisodeDeferred = extrasScope?.async {
                runCatchingCancellable { NextEpisodeLookup(findNextEpisode(userId, session, item)) }.getOrNull()
            }
            try {
                val (prepared, frameRate) = buildSession(
                    server = session,
                    others = others,
                    item = item,
                    playback = playback,
                    mediaSourceId = sourceId,
                    maxBitrateBps = maxBitrateBps,
                    stereoDownmixEnabled = stereoDownmixEnabled,
                    burnInSubtitleIndex = burnInSubtitleIndex,
                    audioStreamIndex = audioStreamIndex,
                    forceHls = forceHls || forceServerAudioTranscode,
                    hlsCodecs = hlsTranscodeCodecs(
                        caps = capabilities,
                        audioPassthroughEnabled = audioPassthroughEnabled,
                        stereoDownmixEnabled = stereoDownmixEnabled,
                        softwareAudioDecodingEnabled = softwareAudioDecodingEnabled,
                        forceServerAudioTranscode = forceServerAudioTranscode
                    )
                )
                val finalSession = if (directLive != null) {
                    prepared.copy(
                        streamUrl = directLive.url,
                        directPlayUrl = directLive.url,
                        isHls = directLive.isHls,
                        isDirectLive = true,
                        directLiveHeaders = directLive.headers,
                        playMethod = PlayMethod.DIRECT_PLAY,
                        transcodeReasons = emptyList()
                    )
                } else prepared
                onSessionBuilt(finalSession.playSessionId)
                PreparedPlayback(
                    session = finalSession,
                    videoFrameRate = frameRate,
                    segments = segmentsDeferred,
                    nextEpisode = nextEpisodeDeferred,
                    maxPcmChannels = capabilities.maxPcmChannels
                )
            } catch (t: Throwable) {
                segmentsDeferred?.cancel()
                nextEpisodeDeferred?.cancel()
                throw t
            }
        }
    }

    /** Picks the episode to play for a Series/Season: most recent in-progress, or Next Up if a later episode was completed. */
    private suspend fun resolveEpisodeToPlay(
        homeUserId: String,
        session: ServerSession,
        seriesOrSeason: JellyfinItemDto
    ): Target {
        val isSeason = seriesOrSeason.type.equals("Season", ignoreCase = true)
        val targetSeriesId = if (isSeason) seriesOrSeason.seriesId ?: seriesOrSeason.id else seriesOrSeason.id
        val targetSeasonId = if (isSeason) seriesOrSeason.id else null
        // A series that is on several servers: pick from the merged episode list instead.
        mergedSeriesEpisodes(homeUserId, session.scope(targetSeriesId))?.let { merged ->
            val pool = merged
                .filter { !isSeason || seriesOrSeason.indexNumber == null || it.parentIndexNumber == seriesOrSeason.indexNumber }
            val pick = CrossServerMerge.pickEpisodeToPlay(pool)
            val owner = pick?.let { sessionFor(it.id, homeUserId) }
            if (pick != null && owner != null) return Target(owner, pick.unscoped())
        }
        val userId = session.userId
        val jellyfinApi = session.api
        val reconciledCandidate = if (targetSeasonId == null) {
            coroutineScope {
                val resumeDeferred = async {
                    runCatchingCancellable {
                        jellyfinApi.getResumeItemsLite(userId, parentId = targetSeriesId, limit = 10)
                            .items.filter { it.seriesId == targetSeriesId }
                    }.getOrDefault(emptyList())
                }
                val nextUpDeferred = async {
                    runCatchingCancellable {
                        jellyfinApi.getNextUp(userId = userId, limit = 2, seriesId = targetSeriesId)
                            .items.filter { it.seriesId == targetSeriesId }
                    }.getOrDefault(emptyList())
                }
                val (reconciledResume, reconciledNextUp) = CrossServerMerge.reconcileContinueWatchingAndNextUp(
                    resumeItems = resumeDeferred.await(),
                    nextUpItems = nextUpDeferred.await()
                )
                reconciledResume.firstOrNull() ?: reconciledNextUp.firstOrNull()
            }
        } else {
            null
        }
        val episode = reconciledCandidate ?: runCatchingCancellable {
            val allEpisodes = jellyfinApi.getEpisodesLite(
                seriesId = targetSeriesId,
                userId = userId,
                seasonId = targetSeasonId
            ).items
            CrossServerMerge.pickEpisodeToPlay(allEpisodes)
        }.getOrNull() ?: error(strings.playerErrorNoEpisodes.format(seriesOrSeason.name))
        return Target(session, episode)
    }

    /**
     * Every episode of a series that exists on several servers, merged by season / episode number
     * (ids server scoped, watch state from the most recently played copy, the home server's copy
     * of each episode first). Null when the series is on one server only.
     */
    private suspend fun mergedSeriesEpisodes(homeUserId: String, scopedSeriesId: String): List<JellyfinItemDto>? {
        val srv = servers ?: return null
        val seriesCopies = srv.links.copiesOf(scopedSeriesId)
        if (seriesCopies.size < 2) return null
        val perServer = coroutineScope {
            seriesCopies.map { copyId ->
                async {
                    val session = sessionFor(copyId, homeUserId) ?: return@async emptyList()
                    if (!srv.isAvailable(session.id)) return@async emptyList()
                    suspend fun fetch(s: ServerSession) =
                        s.api.getEpisodesLite(seriesId = s.raw(copyId), userId = s.userId).items
                    val episodes = if (session.isHome) runCatchingCancellable { fetch(session) }.getOrNull()
                    else srv.callExtra(session, CrossServerCopies.LOOKUP_TIMEOUT_MS) { fetch(it) }
                    episodes?.scopedTo(session.id).orEmpty()
                }
            }.awaitAll()
        }
        if (perServer.count { it.isNotEmpty() } < 2) return null
        return CrossServerMerge.mergeEpisodes(perServer).map { it.item }
    }

    /**
     * Finds the episode after [item]: the next one in the season, or for a season finale the
     * first episode of the next (non-special) season. Uses a small `StartItemId` page of the
     * series instead of downloading whole season / series episode lists.
     */
    private suspend fun findNextEpisode(homeUserId: String, session: ServerSession, item: JellyfinItemDto): NextEpisodeInfo? {
        val seriesId = item.seriesId
        if (!item.type.equals("Episode", ignoreCase = true) || seriesId.isNullOrBlank()) return null
        // On several servers: the next episode may only exist on another one.
        mergedSeriesEpisodes(homeUserId, session.scope(seriesId))?.let { merged ->
            val idx = merged.indexOfFirst {
                it.parentIndexNumber == item.parentIndexNumber && it.indexNumber == item.indexNumber
            }
            if (idx >= 0) return pickNextEpisode(item, merged.drop(idx + 1))?.let(NextEpisodeInfo::of)
        }
        return findNextEpisodeOnServer(session, item, seriesId)?.let { it.copy(id = session.scope(it.id)) }
    }

    private suspend fun findNextEpisodeOnServer(
        session: ServerSession,
        item: JellyfinItemDto,
        seriesId: String
    ): NextEpisodeInfo? {
        val userId = session.userId
        val jellyfinApi = session.api
        val page = runCatchingCancellable {
            jellyfinApi.getEpisodesLite(
                seriesId = seriesId,
                userId = userId,
                startItemId = item.id,
                limit = NEXT_EPISODE_LOOKAHEAD
            ).items
        }.getOrDefault(emptyList())
        val currentIdx = page.indexOfFirst { it.id == item.id }
        if (currentIdx >= 0) {
            return pickNextEpisode(item, page.drop(currentIdx + 1))?.let(NextEpisodeInfo::of)
        }
        // Server ignored StartItemId (or the current episode is filtered out): fall back to the
        // season list, then the series list for a season finale.
        val seasonEps = jellyfinApi.getEpisodesLite(
            seriesId = seriesId,
            userId = userId,
            seasonId = item.seasonId
        ).items.sortedBy { it.indexNumber ?: 0 }
        val idx = seasonEps.indexOfFirst { it.id == item.id }
        val currentSeasonNumber = item.parentIndexNumber ?: 0
        val nextEp = if (idx >= 0 && idx + 1 < seasonEps.size) {
            seasonEps[idx + 1]
        } else if (idx >= 0 && currentSeasonNumber > 0) {
            jellyfinApi.getEpisodesLite(seriesId = seriesId, userId = userId).items
                .filter { (it.parentIndexNumber ?: 0) > currentSeasonNumber }
                .minWithOrNull(compareBy({ it.parentIndexNumber ?: 0 }, { it.indexNumber ?: 0 }))
        } else {
            null
        }
        return nextEp?.let(NextEpisodeInfo::of)
    }

    private fun buildSession(
        server: ServerSession,
        others: List<ItemCopy>,
        item: JellyfinItemDto,
        playback: JellyfinPlaybackInfoResponse?,
        mediaSourceId: String?,
        maxBitrateBps: Long?,
        stereoDownmixEnabled: Boolean,
        burnInSubtitleIndex: Int?,
        audioStreamIndex: Int?,
        forceHls: Boolean = false,
        hlsCodecs: HlsCodecs = HlsCodecs.DEFAULT
    ): Pair<PlaybackSessionData, Float?> {
        val labels = strings
        val availableSources = playback?.mediaSources?.takeIf { it.isNotEmpty() }
            ?: item.mediaSources.takeIf { it.isNotEmpty() }
            ?: listOf(
                JellyfinMediaSourceDto(
                    id = item.id,
                    name = item.name,
                    supportsDirectPlay = true,
                    supportsDirectStream = true,
                    mediaStreams = item.mediaStreams
                )
            )

        val source = if (!mediaSourceId.isNullOrBlank()) {
            availableSources.firstOrNull { it.id == mediaSourceId }
                ?: availableSources.firstOrNull()
        } else {
            availableSources.firstOrNull()
        } ?: error(strings.playerErrorNoSources)

        val playSessionId = playback?.playSessionId ?: "${System.currentTimeMillis()}"
        // Stream, subtitle and trickplay URLs go to the server that owns this copy, with its token.
        val base = if (server.isHome) {
            prefs.cachedResolvedJellyfinUrl
                .ifBlank { prefs.cachedJellyfinLocalUrl }
                .ifBlank { prefs.cachedJellyfinUrl }
                .trim()
                .trimEnd('/')
        } else {
            servers?.baseUrl(server.id).orEmpty()
        }
        val token = if (server.isHome) prefs.cachedToken.orEmpty() else servers?.token(server.id).orEmpty()

        // The server's own cap is normally applied by the server (it is in the device profile sent
        // with PlaybackInfo, so a file under the cap still direct plays). Only when that answer is
        // missing does the URL itself have to ask for a capped stream.
        val serverCap = server.server.maxStreamingBitrateBps
        val urlBitrate = maxBitrateBps?.let { cappedBitrate(it, server) }
            ?: serverCap?.takeIf { cap -> playback == null && (source.bitrate ?: 0L) > cap }

        val (streamUrl, isHls) = buildStreamUrl(
            base = base,
            token = token,
            itemId = item.id,
            source = source,
            playSessionId = playSessionId,
            maxBitrateBps = urlBitrate,
            stereoDownmix = stereoDownmixEnabled,
            burnInSubtitleIndex = burnInSubtitleIndex,
            audioStreamIndex = audioStreamIndex,
            forceHls = forceHls,
            hlsCodecs = hlsCodecs,
            isLiveTv = item.type.equals("TvChannel", ignoreCase = true),
            deviceId = prefs.cachedDeviceId
        )

        val audioTracks = source.mediaStreams
            .filter { it.type.equals("Audio", ignoreCase = true) }
            .map {
                TrackOption(
                    index = it.index,
                    label = it.displayTitle ?: it.language?.uppercase() ?: labels.playerAudioTrackN.format(it.index),
                    language = it.language,
                    codec = it.codec,
                    isDefault = it.isDefault,
                    isForced = it.isForced,
                    isHearingImpaired = it.isHearingImpaired,
                    channels = it.channels,
                    bitRate = it.bitRate,
                    sampleRate = it.sampleRate
                )
            }

        val externalSubtitles = source.mediaStreams
            .filter { it.type.equals("Subtitle", ignoreCase = true) }
            .mapNotNull { stream ->
                val ext = normalizeSubtitleFormat(stream.codec)
                val delivery = stream.deliveryUrl?.takeIf { it.isNotBlank() }?.let { path ->
                    resolveRelativeJellyfinUrl(base, path, token)
                } ?: run {
                    // Image-based subtitles (PGS/VobSub/DVB) cannot be served as text; side-loading a
                    // "Stream.srt" for them fails on the server and makes ExoPlayer abort playback.
                    if (isImageBasedSubtitle(stream.codec)) return@mapNotNull null
                    "$base/Videos/${item.id}/${source.id}/Subtitles/${stream.index}/0/Stream.$ext?api_key=$token"
                }
                ExternalSubtitleFile(
                    index = stream.index,
                    title = stream.displayTitle ?: stream.title ?: stream.language?.uppercase() ?: labels.playerSubtitleTrackN.format(stream.index),
                    language = stream.language,
                    codec = stream.codec,
                    url = delivery,
                    isDefault = stream.isDefault,
                    isForced = stream.isForced
                )
            }

        val subtitleTracks = source.mediaStreams
            .filter { it.type.equals("Subtitle", ignoreCase = true) }
            .map { stream ->
                val matchingExt = externalSubtitles.firstOrNull { it.index == stream.index }
                TrackOption(
                    index = stream.index,
                    label = stream.displayTitle ?: stream.language?.uppercase() ?: labels.playerSubtitleTrackN.format(stream.index),
                    language = stream.language,
                    codec = stream.codec,
                    isExternal = stream.isExternal,
                    externalUrl = matchingExt?.url,
                    isDefault = stream.isDefault,
                    isForced = stream.isForced,
                    isHearingImpaired = stream.isHearingImpaired
                )
            }

        // Chapter images are addressed by the chapter's index in the server's full list, so the
        // index is taken before filtering.
        val chapters = item.chapters
            .withIndex()
            .filter { (_, ch) -> !ch.name.isNullOrBlank() || ch.startPositionTicks > 0L }
            .mapIndexed { idx, (serverIdx, ch) ->
                ChapterMarker(
                    name = ch.name?.takeIf { it.isNotBlank() } ?: labels.playerChapterN.format(idx + 1),
                    startPositionMs = (ch.startPositionTicks / 10_000L).coerceAtLeast(0L),
                    imageUrl = ch.imageTag?.takeIf { it.isNotBlank() && base.isNotBlank() }?.let { tag ->
                        "$base/Items/${item.id}/Images/Chapter/$serverIdx?tag=$tag&maxWidth=320&quality=85&api_key=$token"
                    }
                )
            }
            .sortedBy { it.startPositionMs }

        // This copy's files, then the copies on other servers (labelled with their server).
        val mediaSourceOptions = crossServerVersions(
            ownServerId = server.id,
            ownServerName = if (others.isNotEmpty() || !server.isHome) {
                server.server.displayName.takeIf { servers != null }
            } else null,
            ownSources = availableSources,
            others = others
        )
        // Resume from whichever copy was played most recently.
        val watchState = CrossServerMerge.mergeUserData(listOf(item.userData) + others.map { it.item.userData })

        val primaryVideo = source.mediaStreams.firstOrNull { it.type.equals("Video", ignoreCase = true) }
        val activeAudioIdx = audioStreamIndex
            ?: source.defaultAudioStreamIndex
            ?: audioTracks.firstOrNull { it.isDefault }?.index
            ?: audioTracks.firstOrNull()?.index
        val primaryAudio = source.mediaStreams.firstOrNull {
            it.type.equals("Audio", ignoreCase = true) && it.index == activeAudioIdx
        } ?: source.mediaStreams.firstOrNull { it.type.equals("Audio", ignoreCase = true) }

        val resolutionLabel = primaryVideo?.let { v ->
            when {
                (v.width ?: 0) >= 3800 || (v.height ?: 0) >= 2000 -> "4K UHD"
                (v.width ?: 0) >= 1900 || (v.height ?: 0) >= 1000 -> "1080p"
                (v.width ?: 0) >= 1200 || (v.height ?: 0) >= 700 -> "720p"
                v.height != null -> "${v.height}p"
                else -> null
            }
        }
        val hdrFormat = primaryVideo?.let { v ->
            val rt = v.videoRangeType.orEmpty()
            when {
                rt.contains("DOVI", ignoreCase = true) || rt.contains("Dolby", ignoreCase = true) -> "Dolby Vision"
                rt.contains("HDR10Plus", ignoreCase = true) -> "HDR10+"
                rt.contains("HDR10", ignoreCase = true) -> "HDR10"
                v.videoRange.equals("HDR", ignoreCase = true) -> "HDR"
                else -> null
            }
        }
        val audioSummary = primaryAudio?.let { a ->
            val codec = a.codec?.uppercase()
            val ch = when (a.channels) {
                8 -> "7.1"
                6 -> "5.1"
                2 -> "2.0"
                else -> null
            }
            val atmos = if (a.audioSpatialFormat.orEmpty().contains("Atmos", ignoreCase = true)) "Atmos" else null
            listOfNotNull(codec, ch, atmos).joinToString(" ").ifBlank { null }
        }
        val videoFrameRate = (primaryVideo?.realFrameRate ?: primaryVideo?.averageFrameRate)
            ?.takeIf { it > 1f && it < 400f }

        val (playMethod, transcodeReasons) = resolvePlayMethodAndReasons(
            isHls = isHls,
            source = source,
            streamUrl = streamUrl,
            maxBitrateBps = urlBitrate,
            stereoDownmix = stereoDownmixEnabled,
            burnInSubtitleIndex = burnInSubtitleIndex
        )

        val trickplay = extractTrickplayInfo(item, source.id, base, token)

        val title = if (item.type.equals("Episode", ignoreCase = true) && !item.seriesName.isNullOrBlank()) {
            item.seriesName
        } else item.name

        val subtitle = if (item.type.equals("Episode", ignoreCase = true)) {
            "S${item.parentIndexNumber ?: 1}:E${item.indexNumber ?: 0} • ${item.name}"
        } else item.productionYear?.toString()

        val directPlayUrl = "$base/Videos/${item.id}/stream?Static=true&MediaSourceId=${source.id}&api_key=$token"

        val session = PlaybackSessionData(
            itemId = server.scope(item.id),
            title = title,
            subtitle = subtitle,
            streamUrl = streamUrl,
            isHls = isHls,
            mediaSourceId = server.scope(source.id),
            playSessionId = playSessionId,
            resumeTicks = watchState?.playbackPositionTicks ?: 0L,
            runtimeTicks = source.runTimeTicks ?: item.runTimeTicks ?: 0L,
            overview = item.overview?.takeIf { it.isNotBlank() },
            trickplayInfo = trickplay,
            seriesId = item.seriesId?.let { server.scope(it) },
            seasonId = item.seasonId?.let { server.scope(it) },
            videoCodec = primaryVideo?.codec?.uppercase(),
            audioCodec = audioSummary,
            resolutionLabel = resolutionLabel,
            hdrFormat = hdrFormat,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            chapters = chapters,
            mediaSources = mediaSourceOptions,
            externalSubtitleFiles = externalSubtitles,
            directPlayUrl = directPlayUrl,
            isLiveTv = item.type.equals("TvChannel", ignoreCase = true),
            playMethod = playMethod,
            transcodeReasons = transcodeReasons,
            videoBitrate = primaryVideo?.bitRate ?: source.bitrate,
            audioBitrate = primaryAudio?.bitRate,
            videoFps = videoFrameRate,
            container = source.container ?: item.container,
            fileSizeBytes = source.size,
            filePath = source.path ?: item.path,
            activeAudioStreamIndex = activeAudioIdx,
            burnedInSubtitleIndex = burnInSubtitleIndex,
            tmdbId = item.providerIds?.entries
                ?.firstOrNull { it.key.equals("Tmdb", ignoreCase = true) }
                ?.value?.toIntOrNull(),
            isEpisode = item.type.equals("Episode", ignoreCase = true),
            seasonNumber = item.parentIndexNumber,
            episodeNumber = item.indexNumber
        )
        // Reported with start / progress and closed by this session's stop (see [OpenLiveStream]).
        registerLiveStream(session, source.liveStreamId)
        return session to videoFrameRate
    }

    /**
     * A past programme from the provider's archive (catch-up): the first of [channelIds] (a
     * channel and its merged duplicates) whose live URL catch-up can be derived from. Fails with
     * a message when none can. [xtreamZone] looks up an Xtream panel's time zone.
     */
    suspend fun prepareCatchupPlayback(
        userId: String,
        channelIds: List<String>,
        startMs: Long,
        endMs: Long,
        title: String,
        subtitle: String?,
        xtreamZone: (CatchupUrls.XtreamStream, Map<String, String>) -> java.time.ZoneId? = { _, _ -> null }
    ): Result<PlaybackSessionData> = runCatchingCancellable {
        val settings = prefs.liveTvSettings()
        if (settings.catchupMode == com.seerflix.tv.core.model.CatchupMode.OFF) error(strings.liveCatchupUnavailable)
        val nowMs = System.currentTimeMillis()
        for (channelId in channelIds.distinct()) {
            val session = sessionFor(channelId, userId) ?: continue
            val raw = session.raw(channelId)
            val playback = runCatchingCancellable {
                session.api.getPlaybackInfo(
                    itemId = raw,
                    userId = session.userId,
                    body = JellyfinPlaybackInfoRequest(
                        userId = session.userId,
                        deviceProfile = buildDeviceProfile(),
                        autoOpenLiveStream = false
                    )
                )
            }.getOrNull() ?: continue
            val direct = pickDirectLiveSource(playback, null) ?: continue
            val zone = CatchupUrls.parseXtream(direct.url)?.let { stream ->
                withContext(Dispatchers.IO) { xtreamZone(stream, direct.headers) }
            }
            val url = CatchupUrls.build(direct.url, startMs, endMs, nowMs, settings, zone) ?: continue
            val playedEnd = minOf(endMs, nowMs)
            return@runCatchingCancellable PlaybackSessionData(
                itemId = channelId,
                title = title,
                subtitle = subtitle,
                streamUrl = url,
                isHls = CatchupUrls.isHls(url),
                mediaSourceId = playback.mediaSources.firstOrNull()?.id?.let { session.scope(it) }.orEmpty(),
                playSessionId = playback.playSessionId ?: java.util.UUID.randomUUID().toString().replace("-", ""),
                resumeTicks = 0L,
                runtimeTicks = (playedEnd - startMs).coerceAtLeast(0L) * 10_000L,
                directPlayUrl = url,
                isCatchup = true,
                catchupStartMs = startMs,
                directLiveHeaders = direct.headers,
                playMethod = PlayMethod.DIRECT_PLAY
            )
        }
        error(strings.liveCatchupUnavailable)
    }

    suspend fun prepareLiveTvPlayback(
        userId: String,
        channelId: String
    ): Result<PlaybackSessionData> = preparePlayback(
        userId = userId,
        itemId = channelId
    ).map { session ->
        session.copy(isLiveTv = true)
    }

    /**
     * Queries Jellyfin's `/Users/{userId}/Items/{itemId}/Intros` for cinema pre-roll clips
     * (trailers/intros configured on the server) and returns scoped item IDs ready to play.
     */
    suspend fun loadCinemaIntros(userId: String, itemId: String): List<String> {
        val server = sessionFor(itemId, userId) ?: return emptyList()
        return runCatchingCancellable {
            server.api.getIntros(userId = server.userId, itemId = server.raw(itemId))
                .items
                .mapNotNull { dto -> dto.id.takeIf { it.isNotBlank() }?.let(server::scope) }
        }.getOrDefault(emptyList())
    }

    suspend fun searchRemoteSubtitles(
        itemId: String,
        language: String = "eng"
    ): Result<List<com.seerflix.tv.core.model.RemoteSubtitleOption>> = runCatchingCancellable {
        val labels = strings
        val server = sessionFor(itemId, prefs.cachedHomeUserId) ?: error(labels.playerErrorNotSignedIn)
        server.api.searchRemoteSubtitles(itemId = server.raw(itemId), language = language)
            .map { dto ->
                com.seerflix.tv.core.model.RemoteSubtitleOption(
                    id = dto.id,
                    name = dto.name ?: dto.comment ?: labels.playerRemoteSubtitleFallback.format(dto.id),
                    language = dto.threeLetterIsoLanguageName ?: language,
                    format = dto.format,
                    providerName = dto.providerName,
                    downloadCount = dto.downloadCount,
                    communityRating = dto.communityRating,
                    isHashMatch = dto.isHashMatch == true
                )
            }
            .sortedWith(
                compareByDescending<com.seerflix.tv.core.model.RemoteSubtitleOption> { it.isHashMatch }
                    .thenByDescending { it.downloadCount ?: 0 }
                    .thenByDescending { it.communityRating ?: 0f }
            )
    }

    suspend fun downloadRemoteSubtitle(
        itemId: String,
        subtitleId: String
    ): Result<Unit> = runCatchingCancellable {
        val server = sessionFor(itemId, prefs.cachedHomeUserId) ?: error(strings.playerErrorNotSignedIn)
        server.api.downloadRemoteSubtitle(itemId = server.raw(itemId), subtitleId = subtitleId)
    }

    /**
     * Start / progress / stop go only to the server that is actually streaming [session], with
     * that server's raw ids.
     */
    private suspend fun report(
        session: PlaybackSessionData,
        positionTicks: Long,
        isPaused: Boolean,
        reportState: PlaybackReportState? = null,
        liveStreamId: String? = liveStreamIdOf(session.playSessionId),
        send: suspend (JellyfinApi, JellyfinPlaybackProgressRequest) -> Unit
    ): Boolean {
        if (session.isTrailer || session.isCinemaIntro) return false
        val server = sessionFor(session.itemId, prefs.cachedHomeUserId) ?: return false
        return runCatchingCancellable {
            send(
                server.api,
                JellyfinPlaybackProgressRequest(
                    itemId = server.raw(session.itemId),
                    mediaSourceId = ServerScopedId.rawOf(session.mediaSourceId),
                    playSessionId = session.playSessionId,
                    positionTicks = positionTicks,
                    isPaused = isPaused,
                    playMethod = reportState?.playMethod ?: session.playMethod.jellyfinValue,
                    audioStreamIndex = reportState?.audioStreamIndex ?: session.activeAudioStreamIndex,
                    subtitleStreamIndex = reportState?.subtitleStreamIndex ?: session.burnedInSubtitleIndex,
                    isMuted = reportState?.isMuted,
                    volumeLevel = reportState?.volumeLevel,
                    playbackRate = reportState?.playbackRate,
                    // Live TV can't be seeked; everything else can (remote-control seek bars).
                    canSeek = !session.isLiveTv,
                    liveStreamId = liveStreamId
                )
            )
        }.isSuccess
    }

    suspend fun reportStart(
        session: PlaybackSessionData,
        positionTicks: Long,
        reportState: PlaybackReportState? = null
    ) {
        report(session, positionTicks, isPaused = false, reportState = reportState) { api, body ->
            api.reportPlaybackStart(body)
        }
    }

    suspend fun reportProgress(
        session: PlaybackSessionData,
        positionTicks: Long,
        isPaused: Boolean,
        reportState: PlaybackReportState? = null
    ) {
        report(session, positionTicks, isPaused, reportState = reportState) { api, body ->
            api.reportPlaybackProgress(body)
        }
    }

    /**
     * Sends the "stopped" report on a process-lifetime scope so it is not cancelled when the
     * caller's scope (e.g. a ViewModel being cleared on exit) goes away.
     */
    fun reportStoppedDetached(
        session: PlaybackSessionData,
        positionTicks: Long,
        reportState: PlaybackReportState? = null
    ) {
        stoppedPlaySessionIds += session.playSessionId
        // Taken now, so only this stop carries (and closes) the live stream: a later stop for the
        // same session (e.g. the position an external player returned) must not close it again.
        val live = openLiveStreams.remove(session.playSessionId)
        // Tracked until the queued report has been sent, so re-opening the title (or Details
        // coming back) can wait for the server to store the new resume position.
        val key = session.playSessionId
        val done = Job()
        val pending = PendingStop(
            ids = listOfNotNull(session.itemId, session.seriesId).map(::normalizeStopId).toSet(),
            job = done
        )
        pendingStops[key] = pending
        val queued = reportQueue.trySend {
            try {
                reportStopped(session, positionTicks, reportState, live?.liveStreamId)
            } finally {
                done.complete()
                pendingStops.remove(key, pending)
                _stopReported.tryEmit(session.itemId)
            }
        }
        if (queued.isFailure) {
            done.complete()
            pendingStops.remove(key, pending)
        }
    }

    /**
     * With [liveStreamId] the server also closes that live stream (frees the tuner). Only the
     * stop that took it out of [openLiveStreams] passes it.
     */
    suspend fun reportStopped(
        session: PlaybackSessionData,
        positionTicks: Long,
        reportState: PlaybackReportState? = null,
        liveStreamId: String? = null
    ) {
        report(
            session,
            positionTicks,
            isPaused = false,
            reportState = reportState,
            liveStreamId = liveStreamId
        ) { api, body ->
            api.reportPlaybackStopped(body)
        }
    }

    companion object {
        private val HOME_SERVER = JellyfinServer(id = ServerScopedId.HOME, isHome = true)

        /**
         * Only what playback reads from the item (chapters, sources/streams, trickplay; user data
         * and series/season numbering are always included) — not People/Overview/etc.
         */
        const val PLAYBACK_ITEM_FIELDS = "Chapters,MediaSources,MediaStreams,Trickplay"

        /** Episodes requested after the current one; enough to skip a few interleaved specials. */
        const val NEXT_EPISODE_LOOKAHEAD = 8

        const val PENDING_STOP_TIMEOUT_MS = 4_000L

        private fun normalizeStopId(id: String): String = id.replace("-", "").lowercase()

        /**
         * Picks the next episode from [following] (episodes after [current] in the server's
         * series order): specials are skipped unless the current episode is itself a special.
         */
        fun pickNextEpisode(current: JellyfinItemDto, following: List<JellyfinItemDto>): JellyfinItemDto? {
            val currentIsSpecial = (current.parentIndexNumber ?: 1) == 0
            return following.firstOrNull { candidate ->
                val candidateIsSpecial = (candidate.parentIndexNumber ?: 1) == 0
                candidate.id != current.id && candidateIsSpecial == currentIsSpecial
            }
        }

        private val IN_BAND_TEXT_SUBTITLE_CODECS_MKV = setOf(
            "srt", "subrip", "ass", "ssa", "webvtt", "vtt"
        )
        private val IN_BAND_TEXT_SUBTITLE_CODECS_MP4 = setOf("mov_text", "tx3g", "webvtt", "wvtt")

        /**
         * True when an embedded text subtitle is demuxed by ExoPlayer from the directly played
         * container itself, so it must NOT also be side-loaded: every side-loaded subtitle is an
         * extra HTTP request on the critical path (the player only becomes prepared once each one
         * has responded, and Jellyfin first extracts embedded subtitles from the whole file) and
         * it duplicated the in-band track in the subtitle menu.
         */
        fun isInBandTextSubtitle(
            container: String?,
            codec: String?,
            isExternal: Boolean,
            isHls: Boolean
        ): Boolean {
            if (isHls || isExternal) return false
            val normalizedCodec = codec?.trim()?.lowercase() ?: return false
            val containers = container.orEmpty().lowercase().split(',').map { it.trim() }.toSet()
            return when {
                containers.any { it == "mkv" || it == "matroska" || it == "webm" } ->
                    normalizedCodec in IN_BAND_TEXT_SUBTITLE_CODECS_MKV
                containers.any { it == "mp4" || it == "m4v" || it == "mov" } ->
                    normalizedCodec in IN_BAND_TEXT_SUBTITLE_CODECS_MP4
                else -> false
            }
        }

        /**
         * The profile Jellyfin uses to decide between direct play, remux and transcode.
         * Built from what the device reports ([capabilities]) so the server converts anything the
         * box, screen or receiver can't handle instead of the stream failing or looking wrong.
         */
        private fun transcodeAudioCodecs(stereoDownmixEnabled: Boolean, surroundAudio: List<String>): String =
            if (stereoDownmixEnabled) {
                "aac,mp3"
            } else {
                (listOf("aac") + surroundAudio.filter { it == "ac3" || it == "eac3" } + "mp3").joinToString(",")
            }

        /**
         * Codecs for the HLS URLs the app builds itself (burn-in, quality cap, downmix, the error
         * fallback). They used to hard-code h264,hevc + ac3/eac3, so the server could stream-copy
         * a 10-bit HEVC or AC3 track the box can't decode — often the very stream that had just
         * failed. Same rules as the device profile's transcoding target.
         */
        fun hlsTranscodeCodecs(
            caps: DeviceMediaCapabilities,
            audioPassthroughEnabled: Boolean,
            stereoDownmixEnabled: Boolean,
            softwareAudioDecodingEnabled: Boolean,
            forceServerAudioTranscode: Boolean = false
        ): HlsCodecs {
            fun swSupports(codec: String): Boolean {
                if (!softwareAudioDecodingEnabled || forceServerAudioTranscode) return false
                return if (FfmpegAudioSupport.isAvailable()) {
                    FfmpegAudioSupport.supportsCodec(codec)
                } else {
                    caps.softwareAudioDecoderAvailable && codec in FfmpegAudioSupport.SOFTWARE_DECODABLE_CODECS
                }
            }
            fun audioOk(codec: String, passthrough: Boolean, decoder: Boolean) =
                !forceServerAudioTranscode && ((audioPassthroughEnabled && passthrough) || decoder || swSupports(codec))
            val surround = buildList {
                if (audioOk("ac3", caps.passthroughAc3, caps.ac3Decoder)) add("ac3")
                if (audioOk("eac3", caps.passthroughEac3, caps.eac3Decoder)) add("eac3")
            }
            return HlsCodecs(
                video = if (caps.hevc) "h264,hevc" else "h264",
                audio = transcodeAudioCodecs(stereoDownmixEnabled || forceServerAudioTranscode, surround),
                hevcMaxBitDepth = if (caps.hevc && !caps.hevcMain10) 8 else null
            )
        }

        fun buildDeviceProfile(
            maxBitrateBps: Long? = null,
            audioPassthroughEnabled: Boolean = true,
            stereoDownmixEnabled: Boolean = false,
            assSubtitleMode: AssSubtitleMode = AssSubtitleMode.STYLED,
            burnInSubtitleIndex: Int? = null,
            capabilities: DeviceMediaCapabilities = DeviceMediaCapabilities.PERMISSIVE,
            softwareAudioDecodingEnabled: Boolean = false,
            forceServerAudioTranscode: Boolean = false
        ): JellyfinDeviceProfileDto {
            val caps = capabilities
            val baseAudio = listOf("aac", "mp3", "opus", "flac", "vorbis")
            fun swSupports(codec: String): Boolean {
                if (!softwareAudioDecodingEnabled || forceServerAudioTranscode) return false
                return if (FfmpegAudioSupport.isAvailable()) {
                    FfmpegAudioSupport.supportsCodec(codec)
                } else {
                    caps.softwareAudioDecoderAvailable && codec in FfmpegAudioSupport.SOFTWARE_DECODABLE_CODECS
                }
            }
            val swAnyActive = softwareAudioDecodingEnabled && !forceServerAudioTranscode &&
                (caps.softwareAudioDecoderAvailable || FfmpegAudioSupport.isAvailable())
            // Passthrough needs both the user's toggle and a sink (TV / AVR) that accepts the format;
            // otherwise the box has to decode it, via platform MediaCodec or bundled FFmpeg PCM.
            fun audioOk(codec: String, passthrough: Boolean, decoder: Boolean) =
                !forceServerAudioTranscode && ((audioPassthroughEnabled && passthrough) || decoder || swSupports(codec))
            val surroundAudio = buildList {
                if (audioOk("ac3", caps.passthroughAc3, caps.ac3Decoder)) add("ac3")
                if (audioOk("eac3", caps.passthroughEac3, caps.eac3Decoder)) add("eac3")
                if (audioOk("dts", caps.passthroughDts, caps.dtsDecoder)) { add("dts"); add("dca") }
                if (audioOk("truehd", caps.passthroughTrueHd, caps.trueHdDecoder)) add("truehd")
            }
            val directAudioCodecs = if (stereoDownmixEnabled || forceServerAudioTranscode) {
                baseAudio.joinToString(",")
            } else {
                (baseAudio + surroundAudio).joinToString(",")
            }
            val transcodeAudioCodecs = transcodeAudioCodecs(
                stereoDownmixEnabled = stereoDownmixEnabled || forceServerAudioTranscode,
                surroundAudio = surroundAudio
            )
            // Cap audio channels in the profile whenever Stereo Downmix is enabled, when falling
            // back to a server audio transcode, or when neither passthrough nor local FFmpeg PCM
            // downmixing is active and the HDMI sink supports fewer than 8 PCM channels.
            val maxAudioChannels: Int? = when {
                stereoDownmixEnabled -> 2
                forceServerAudioTranscode -> caps.maxPcmChannels.coerceIn(2, 6)
                !swAnyActive && !audioPassthroughEnabled && caps.maxPcmChannels < 8 ->
                    caps.maxPcmChannels.coerceAtLeast(2)
                else -> null
            }

            val directVideo = buildList {
                add("h264")
                if (caps.hevc) add("hevc")
                if (caps.vp9) add("vp9")
                if (caps.av1) add("av1")
            }
            val transcodeVideo = if (caps.hevc) "h264,hevc" else "h264"

            val ranges = DeviceMediaCapabilities.allowedVideoRanges(caps)
            fun rangeCondition(allowed: List<String>) =
                JellyfinProfileConditionDto("EqualsAny", "VideoRangeType", allowed.joinToString("|"))
            fun sizeConditions(codec: String) = caps.maxResolution[codec]?.let { (w, h) ->
                listOf(
                    JellyfinProfileConditionDto("LessThanEqual", "Width", w.toString()),
                    JellyfinProfileConditionDto("LessThanEqual", "Height", h.toString())
                )
            }.orEmpty()
            fun bitDepthCondition(tenBit: Boolean) = if (tenBit) emptyList() else
                listOf(JellyfinProfileConditionDto("LessThanEqual", "VideoBitDepth", "8"))

            val codecProfiles = buildList {
                add(
                    JellyfinCodecProfileDto(
                        type = "Video",
                        codec = "h264",
                        conditions = listOf(rangeCondition(listOf("SDR"))) +
                            bitDepthCondition(caps.h264High10) + sizeConditions("h264")
                    )
                )
                if (caps.hevc) {
                    add(
                        JellyfinCodecProfileDto(
                            type = "Video",
                            codec = "hevc",
                            // An 8-bit-only HEVC decoder can't take HDR (always 10-bit) either.
                            conditions = listOf(
                                rangeCondition(if (caps.hevcMain10) ranges else listOf("SDR", "DOVIWithSDR"))
                            ) + bitDepthCondition(caps.hevcMain10) + sizeConditions("hevc")
                        )
                    )
                }
                if (caps.vp9) {
                    add(
                        JellyfinCodecProfileDto(
                            type = "Video",
                            codec = "vp9",
                            conditions = listOf(
                                rangeCondition(
                                    if (caps.vp9Profile2) ranges.filterNot { it.startsWith("DOVI") } else listOf("SDR")
                                )
                            ) + bitDepthCondition(caps.vp9Profile2) + sizeConditions("vp9")
                        )
                    )
                }
                if (caps.av1) {
                    add(
                        JellyfinCodecProfileDto(
                            type = "Video",
                            codec = "av1",
                            conditions = listOf(
                                rangeCondition(if (caps.av1Main10) ranges else listOf("SDR", "DOVIWithSDR"))
                            ) + bitDepthCondition(caps.av1Main10) + sizeConditions("av1")
                        )
                    )
                }
                if (maxAudioChannels != null) {
                    add(
                        JellyfinCodecProfileDto(
                            type = "Audio",
                            codec = null,
                            conditions = listOf(
                                JellyfinProfileConditionDto(
                                    condition = "LessThanEqual",
                                    property = "AudioChannels",
                                    value = maxAudioChannels.toString()
                                )
                            )
                        )
                    )
                }
            }

            val assMethod = if (assSubtitleMode == AssSubtitleMode.BURN_IN && burnInSubtitleIndex != null) {
                "Encode"
            } else {
                "External"
            }
            val bitmapSubMethod = if (burnInSubtitleIndex != null) "Encode" else "Embed"
            val fmp4Video = listOfNotNull(
                "hevc".takeIf { capabilities.hevc },
                "av1".takeIf { capabilities.av1 },
                "h264"
            ).joinToString(",")
            return JellyfinDeviceProfileDto(
                maxStreamingBitrate = maxBitrateBps ?: 120_000_000L,
                directPlayProfiles = listOf(
                    JellyfinDirectPlayProfileDto(
                        type = "Video",
                        container = "mp4,m4v,mkv,webm,mov,ts",
                        videoCodec = directVideo.joinToString(","),
                        audioCodec = directAudioCodecs
                    )
                ),
                transcodingProfiles = listOf(
                    JellyfinTranscodingProfileDto(
                        container = "ts",
                        type = "Video",
                        videoCodec = transcodeVideo,
                        audioCodec = transcodeAudioCodecs,
                        protocol = "hls",
                        maxAudioChannels = maxAudioChannels?.toString()
                    ),
                    // fMP4 HLS enables Jellyfin 10.9+ to DirectStream/transcode HEVC HDR10/DV and AV1.
                    JellyfinTranscodingProfileDto(
                        container = "mp4",
                        type = "Video",
                        videoCodec = fmp4Video,
                        audioCodec = transcodeAudioCodecs,
                        protocol = "hls",
                        maxAudioChannels = maxAudioChannels?.toString()
                    )
                ),
                subtitleProfiles = listOf(
                    JellyfinSubtitleProfileDto("ass", assMethod),
                    JellyfinSubtitleProfileDto("ssa", assMethod),
                    JellyfinSubtitleProfileDto("srt", "External"),
                    JellyfinSubtitleProfileDto("vtt", "External"),
                    JellyfinSubtitleProfileDto("subrip", "External"),
                    JellyfinSubtitleProfileDto("pgssub", bitmapSubMethod),
                    JellyfinSubtitleProfileDto("pgs", bitmapSubMethod),
                    JellyfinSubtitleProfileDto("dvdsub", bitmapSubMethod),
                    JellyfinSubtitleProfileDto("vobsub", bitmapSubMethod),
                    JellyfinSubtitleProfileDto("dvbsub", bitmapSubMethod)
                ),
                codecProfiles = codecProfiles
            )
        }

        /** How long a channel whose provider URL failed keeps going through Jellyfin. */
        const val DIRECT_LIVE_FAILURE_TTL_MS = 24L * 60L * 60L * 1000L

        /** True while a direct-play failure recorded at [failedAtMs] still applies at [nowMs]. */
        fun isRecentDirectLiveFailure(failedAtMs: Long, nowMs: Long): Boolean =
            nowMs - failedAtMs in 0 until DIRECT_LIVE_FAILURE_TTL_MS

        /** A Live TV source the TV can open itself, without Jellyfin in between. */
        data class DirectLiveSource(
            val url: String,
            val isHls: Boolean,
            val headers: Map<String, String>
        )

        /**
         * The provider / tuner URL of a Live TV channel (M3U playlist entry, HDHomeRun stream),
         * from a PlaybackInfo answer that did *not* open the stream. Null when the server doesn't
         * expose an http(s) URL, so the channel has to be streamed through Jellyfin.
         */
        fun pickDirectLiveSource(playback: JellyfinPlaybackInfoResponse, sourceId: String?): DirectLiveSource? {
            val ordered = if (sourceId != null) {
                playback.mediaSources.sortedByDescending { it.id == sourceId }
            } else playback.mediaSources
            for (src in ordered) {
                val raw = src.path?.trim().orEmpty()
                val url = raw.toHttpUrlOrNull() ?: continue
                if (src.protocol != null && !src.protocol.equals("Http", ignoreCase = true)) continue
                val lowerPath = url.encodedPath.lowercase()
                // A stream the server already opened / shares is served by Jellyfin itself.
                if (lowerPath.contains("/livetv/livestreamfiles/") || lowerPath.contains("/videos/")) continue
                val isHls = lowerPath.endsWith(".m3u8") || lowerPath.endsWith(".m3u") ||
                    src.container.equals("hls", ignoreCase = true)
                return DirectLiveSource(
                    url = raw,
                    isHls = isHls,
                    headers = src.requiredHttpHeaders.filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
                )
            }
            return null
        }

        /**
         * True when the server approved direct play although the source's audio ([audioStreamIndex]
         * if explicitly requested, else the default track, else the first) is not in the profile's
         * direct-play audio codecs or exceeds an `AudioChannels` cap in `CodecProfiles`.
         */
        fun directPlaysUnsupportedAudio(
            playback: JellyfinPlaybackInfoResponse,
            mediaSourceId: String?,
            profile: JellyfinDeviceProfileDto,
            audioStreamIndex: Int? = null
        ): Boolean {
            val source = playback.mediaSources.firstOrNull { it.id == mediaSourceId }
                ?: playback.mediaSources.firstOrNull() ?: return false
            if (!source.supportsDirectPlay) return false
            val allowed = profile.directPlayProfiles
                .flatMap { it.audioCodec.split(',') }
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .toSet()
            if (allowed.isEmpty()) return false
            val audio = source.mediaStreams.filter { it.type.equals("Audio", ignoreCase = true) }
            val chosen = audioStreamIndex?.let { idx -> audio.firstOrNull { it.index == idx } }
                ?: audio.firstOrNull { it.isDefault }
                ?: audio.firstOrNull()
                ?: return false
            val codec = chosen.codec?.trim()?.lowercase() ?: return false
            if (codec !in allowed) return true
            val channels = chosen.channels ?: return false
            val maxChannels = profile.codecProfiles
                .filter { it.type.equals("Audio", ignoreCase = true) }
                .filter { it.codec.isNullOrBlank() || it.codec.split(',').any { c -> c.trim().equals(codec, ignoreCase = true) } }
                .flatMap { it.conditions }
                .filter {
                    it.property.equals("AudioChannels", ignoreCase = true) &&
                        it.condition.equals("LessThanEqual", ignoreCase = true)
                }
                .mapNotNull { it.value.toIntOrNull() }
                .minOrNull()
            return maxChannels != null && channels > maxChannels
        }

        fun mapMediaSourceOption(source: JellyfinMediaSourceDto): MediaSourceOption {
            val video = source.mediaStreams.firstOrNull { it.type.equals("Video", ignoreCase = true) }
            val audio = source.mediaStreams.firstOrNull { it.type.equals("Audio", ignoreCase = true) }
            val res = video?.let {
                when {
                    (it.width ?: 0) >= 3800 || (it.height ?: 0) >= 2000 -> "4K"
                    (it.width ?: 0) >= 1900 || (it.height ?: 0) >= 1000 -> "1080p"
                    (it.width ?: 0) >= 1200 || (it.height ?: 0) >= 700 -> "720p"
                    it.height != null -> "${it.height}p"
                    else -> null
                }
            }
            val audioLabel = audio?.let { a ->
                val ch = when (a.channels) {
                    8 -> "7.1"
                    6 -> "5.1"
                    2 -> "2.0"
                    else -> null
                }
                listOfNotNull(a.codec?.uppercase(), ch).joinToString(" ").ifBlank { null }
            }
            return MediaSourceOption(
                id = source.id,
                name = source.name ?: source.container?.uppercase() ?: source.id,
                container = source.container,
                bitrate = source.bitrate,
                resolutionLabel = res,
                videoCodec = video?.codec?.uppercase(),
                audioSummary = audioLabel
            )
        }

        fun normalizeSubtitleFormat(codec: String?): String = when (codec?.lowercase()) {
            "subrip", "srt" -> "srt"
            "ass" -> "ass"
            "ssa" -> "ssa"
            "vtt", "webvtt" -> "vtt"
            else -> "srt"
        }

        private val IMAGE_SUBTITLE_CODECS = setOf(
            "pgs", "pgssub", "hdmv_pgs_subtitle", "dvdsub", "dvd_subtitle", "vobsub",
            "dvbsub", "dvb_subtitle", "xsub"
        )

        fun isImageBasedSubtitle(codec: String?): Boolean {
            val normalized = codec?.trim()?.lowercase() ?: return false
            return normalized in IMAGE_SUBTITLE_CODECS
        }

        fun resolveRelativeJellyfinUrl(base: String, rawPath: String, token: String): String {
            val cleanBase = base.trim().trimEnd('/')
            val fullUrl = if (rawPath.startsWith("http://", ignoreCase = true) || rawPath.startsWith("https://", ignoreCase = true)) {
                rawPath
            } else {
                "$cleanBase/${rawPath.trimStart('/')}"
            }
            return if (token.isNotBlank() && !fullUrl.contains("api_key=", ignoreCase = true)) {
                val sep = if ('?' in fullUrl) "&" else "?"
                "${fullUrl}${sep}api_key=$token"
            } else {
                fullUrl
            }
        }

        private fun appendQueryParamIfMissing(url: String, name: String, value: String): String {
            if (value.isBlank() || url.contains("$name=", ignoreCase = true)) return url
            val sep = if ('?' in url) "&" else "?"
            return "$url$sep$name=$value"
        }

        /** Replaces an existing query parameter value (case-insensitive) or appends it when missing. */
        private fun upsertQueryParam(url: String, name: String, value: String): String {
            if (value.isBlank()) return url
            val regex = Regex("([?&])${Regex.escape(name)}=[^&]*", RegexOption.IGNORE_CASE)
            return if (regex.containsMatchIn(url)) {
                regex.replaceFirst(url, "$1$name=$value")
            } else {
                val sep = if ('?' in url) "&" else "?"
                "$url$sep$name=$value"
            }
        }

        fun buildStreamUrl(
            base: String,
            token: String,
            itemId: String,
            source: JellyfinMediaSourceDto,
            playSessionId: String,
            maxBitrateBps: Long?,
            stereoDownmix: Boolean = false,
            burnInSubtitleIndex: Int? = null,
            audioStreamIndex: Int? = null,
            forceHls: Boolean = false,
            hlsCodecs: HlsCodecs = HlsCodecs.DEFAULT,
            /** Live TV channel: the session (and its live stream) must be identifiable from the URL. */
            isLiveTv: Boolean = false,
            /** Stable client DeviceId required by Jellyfin's HLS master playlist endpoint when no auth header is sent. */
            deviceId: String = ""
        ): Pair<String, Boolean> {
            val cleanBase = base.trim().trimEnd('/')
            val codecParams = hlsCodecs.queryParams
            val liveStreamId = source.liveStreamId?.takeIf { it.isNotBlank() }
            val liveStreamParam = liveStreamId?.let { "&LiveStreamId=$it" }.orEmpty()
            val deviceIdParam = deviceId.takeIf { it.isNotBlank() }?.let { "&DeviceId=$it" }.orEmpty()
            val resolvedAudioIdx = audioStreamIndex ?: source.defaultAudioStreamIndex
            val audioIdxParam = resolvedAudioIdx?.let { "&AudioStreamIndex=$it" }.orEmpty()
            val audioParam = if (stereoDownmix) "&MaxAudioChannels=2&TranscodingMaxAudioChannels=2" else ""
            val bitrateParam = maxBitrateBps?.let { "&MaxStreamingBitrate=$it" }.orEmpty()
            val hasTranscodingUrl = !source.transcodingUrl.isNullOrBlank()

            fun resolveServerTranscodingUrl(): String {
                var url = resolveRelativeJellyfinUrl(cleanBase, source.transcodingUrl!!, token)
                url = appendQueryParamIfMissing(url, "DeviceId", deviceId)
                if (audioStreamIndex != null) {
                    url = upsertQueryParam(url, "AudioStreamIndex", audioStreamIndex.toString())
                }
                if (liveStreamId != null) {
                    url = appendQueryParamIfMissing(url, "LiveStreamId", liveStreamId)
                }
                if (burnInSubtitleIndex != null) {
                    url = upsertQueryParam(url, "SubtitleStreamIndex", burnInSubtitleIndex.toString())
                    url = upsertQueryParam(url, "SubtitleMethod", "Encode")
                }
                if (maxBitrateBps != null) {
                    url = upsertQueryParam(url, "MaxStreamingBitrate", maxBitrateBps.toString())
                }
                if (stereoDownmix) {
                    url = upsertQueryParam(url, "MaxAudioChannels", "2")
                    url = upsertQueryParam(url, "TranscodingMaxAudioChannels", "2")
                }
                return url
            }

            fun buildFallbackHlsUrl(includeBitrateDefault: Boolean, includeCodecs: Boolean): String {
                val brParam = if (includeBitrateDefault) {
                    "&MaxStreamingBitrate=${maxBitrateBps ?: 120_000_000L}"
                } else {
                    bitrateParam
                }
                val subParam = burnInSubtitleIndex?.let { "&SubtitleStreamIndex=$it&SubtitleMethod=Encode" }.orEmpty()
                val codecs = if (includeCodecs) codecParams else ""
                return "$cleanBase/Videos/$itemId/master.m3u8?MediaSourceId=${source.id}&PlaySessionId=$playSessionId" +
                    "$deviceIdParam&SegmentContainer=ts&BreakOnNonKeyFrames=true&MinSegments=2" +
                    "$audioIdxParam$subParam$brParam$audioParam$liveStreamParam$codecs&api_key=$token"
            }

            fun buildStaticDirectPlayUrl(): String {
                // A direct-streamed channel names its play session (and live stream), so the
                // server can tie the connection to the session that is later reported stopped.
                val sessionParams = if (isLiveTv || liveStreamParam.isNotEmpty()) {
                    "&PlaySessionId=$playSessionId$liveStreamParam"
                } else ""
                return "$cleanBase/Videos/$itemId/stream?Static=true&MediaSourceId=${source.id}$sessionParams&api_key=$token"
            }

            // Always prefer Jellyfin's server-generated TranscodingUrl whenever HLS/transcoding is
            // requested: PlaybackInfo already received our DeviceProfile, MaxAudioChannels,
            // bitrate cap, and subtitle burn-in settings, and the server URL carries all required
            // HLS parameters (DeviceId, SegmentContainer, VideoBitrate, AudioBitrate, codec flags)
            // so Jellyfin DirectStreams 4K HDR video (-c:v copy) + transcodes only audio cleanly.
            if (burnInSubtitleIndex != null) {
                return if (hasTranscodingUrl) {
                    resolveServerTranscodingUrl() to true
                } else {
                    buildFallbackHlsUrl(includeBitrateDefault = false, includeCodecs = true) to true
                }
            }
            if (maxBitrateBps != null || forceHls) {
                return if (hasTranscodingUrl) {
                    resolveServerTranscodingUrl() to true
                } else {
                    buildFallbackHlsUrl(includeBitrateDefault = true, includeCodecs = true) to true
                }
            }
            if (stereoDownmix) {
                if (hasTranscodingUrl) return resolveServerTranscodingUrl() to true
                // Native stereo track approved for DirectPlay by PlaybackInfo needs no transcode.
                val audioStreams = source.mediaStreams.filter { it.type.equals("Audio", ignoreCase = true) }
                val activeAudio = resolvedAudioIdx?.let { idx -> audioStreams.firstOrNull { it.index == idx } }
                    ?: audioStreams.firstOrNull { it.isDefault }
                    ?: audioStreams.firstOrNull()
                val alreadyStereo = source.supportsDirectPlay && (activeAudio?.channels in 1..2)
                return if (alreadyStereo) {
                    buildStaticDirectPlayUrl() to false
                } else {
                    buildFallbackHlsUrl(includeBitrateDefault = true, includeCodecs = true) to true
                }
            }
            // DirectStream-only sources need the server's remux/transcode URL: serving the raw file
            // (Static=true) for a container/codec the device profile rejected fails in ExoPlayer.
            return if (source.supportsDirectPlay) {
                buildStaticDirectPlayUrl() to false
            } else if (hasTranscodingUrl) {
                resolveServerTranscodingUrl() to true
            } else {
                buildFallbackHlsUrl(includeBitrateDefault = false, includeCodecs = true) to true
            }
        }

        /**
         * Determines the actual Jellyfin [PlayMethod] (`DirectPlay`, `DirectStream`, `Transcode`)
         * and human-readable transcode reasons from the media source and stream URL.
         */
        fun resolvePlayMethodAndReasons(
            isHls: Boolean,
            source: JellyfinMediaSourceDto,
            streamUrl: String,
            maxBitrateBps: Long? = null,
            stereoDownmix: Boolean = false,
            burnInSubtitleIndex: Int? = null
        ): Pair<PlayMethod, List<String>> {
            if (!isHls) return PlayMethod.DIRECT_PLAY to emptyList()
            val reasons = mutableListOf<String>()
            val query = streamUrl.substringAfter('?', "")
            if (query.isNotBlank()) {
                query.split('&').forEach { part ->
                    val (k, v) = part.split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                    if (k.equals("TranscodeReasons", ignoreCase = true) && v.isNotBlank()) {
                        v.split(',', ';')
                            .map { it.replace("%2C", ",", ignoreCase = true).trim() }
                            .flatMap { it.split(',') }
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .forEach { reasons += it }
                    }
                }
            }
            if (burnInSubtitleIndex != null && reasons.none { it.contains("Subtitle", ignoreCase = true) }) {
                reasons += "SubtitleCodecNotSupported"
            }
            if (maxBitrateBps != null && reasons.none { it.contains("Bitrate", ignoreCase = true) }) {
                reasons += "ContainerBitrateExceedsLimit"
            }
            if (stereoDownmix && reasons.none { it.contains("Audio", ignoreCase = true) }) {
                reasons += "AudioChannelsNotSupported"
            }
            val distinctReasons = reasons.distinct()
            val isRemuxOnly = burnInSubtitleIndex == null &&
                maxBitrateBps == null &&
                !stereoDownmix &&
                source.supportsDirectStream &&
                !streamUrl.contains("VideoBitrate=", ignoreCase = true) &&
                (distinctReasons.isEmpty() || distinctReasons.all { it.contains("Container", ignoreCase = true) })
            val method = if (isRemuxOnly) PlayMethod.DIRECT_STREAM else PlayMethod.TRANSCODE
            return method to distinctReasons
        }

        fun extractTrickplayInfo(
            item: JellyfinItemDto,
            mediaSourceId: String,
            base: String,
            token: String
        ): TrickplayInfo? {
            if (item.trickplay.isEmpty() || base.isBlank()) return null
            val byWidth = item.trickplay[mediaSourceId] ?: item.trickplay.values.firstOrNull() ?: return null
            val chosen = byWidth["320"] ?: byWidth.values.minByOrNull { kotlin.math.abs(it.width - 320) } ?: return null
            if (chosen.thumbnailCount <= 0 || chosen.width <= 0 || chosen.height <= 0) return null
            val template = "$base/Videos/${item.id}/Trickplay/${chosen.width}/{tileIndex}.jpg?mediaSourceId=$mediaSourceId&api_key=$token"
            return TrickplayInfo(
                width = chosen.width,
                height = chosen.height,
                tileWidth = chosen.tileWidth.coerceAtLeast(1),
                tileHeight = chosen.tileHeight.coerceAtLeast(1),
                thumbnailCount = chosen.thumbnailCount,
                intervalMs = chosen.interval.coerceAtLeast(1000),
                baseUrlTemplate = template
            )
        }
    }
}

/** VideoCodec / AudioCodec (and HEVC bit-depth limit) for app-built HLS stream URLs. */
data class HlsCodecs(
    val video: String,
    val audio: String,
    val hevcMaxBitDepth: Int? = null
) {
    val queryParams: String
        get() = "&VideoCodec=$video&AudioCodec=$audio" +
            (hevcMaxBitDepth?.let { "&hevc-videobitdepth=$it" } ?: "")

    companion object {
        val DEFAULT = HlsCodecs(video = "h264,hevc", audio = "aac,ac3,eac3,mp3")
    }
}
