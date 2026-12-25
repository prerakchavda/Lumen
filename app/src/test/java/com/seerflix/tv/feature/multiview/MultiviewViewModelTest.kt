package com.seerflix.tv.feature.multiview

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.LiveScoresRepository
import com.seerflix.tv.core.data.LiveTvEpgHelper
import com.seerflix.tv.core.data.PinAttemptThrottle
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.JellyfinMediaSourceDto
import com.seerflix.tv.core.network.JellyfinPlaybackInfoRequest
import com.seerflix.tv.core.network.JellyfinPlaybackInfoResponse
import com.seerflix.tv.core.network.JellyfinPlaybackProgressRequest
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.LiveRecovery
import com.seerflix.tv.core.player.WatchTimeGrantor
import com.seerflix.tv.core.player.WatchTimeTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Proxy
import java.time.LocalDateTime
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * Every Multiview tile holds a tuner or a live transcode on the server, so besides the tile grid
 * itself these check that each stream a tile opened is reported and released again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MultiviewViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** Virtual clock for the retry pause and the periodic keep-alive. */
    private val dispatcher = UnconfinedTestDispatcher()

    /** Channels the server cannot open right now. */
    private val brokenChannels: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private var guideChannels = listOf("c1", "c2", "c3")
    private val sessionCounter = AtomicInteger()

    /** Calls made to the server, e.g. "open:c1" or "stopped:ps-c1-2:live-c1-2". */
    private val calls: MutableList<String> = Collections.synchronizedList(mutableListOf())

    private lateinit var prefs: SessionPreferences
    private lateinit var viewModel: MultiviewViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `opening with channels starts one tile each, four at most, without repeats`() = runBlocking {
        start(channels = "c1, c2,c1,,c3,c4,c5")

        val state = awaitTilesLoaded()
        assertEquals(listOf("c1", "c2", "c3", "c4"), state.slots.map { it.channelId })
        assertEquals(state.slots.size, state.slots.map { it.slotId }.distinct().size)
        assertTrue(state.slots.all { it.session?.isLiveTv == true && !it.loading && !it.failed })
        assertEquals(state.slots.map { it.channelId }, state.slots.map { it.session?.itemId })
        assertFalse(state.canAdd)
        assertFalse(state.pickerOpen)
    }

    @Test
    fun `opening without a channel asks for one and adds it as the first tile`() = runBlocking {
        start(channels = "")
        assertTrue(viewModel.uiState.value.pickerOpen)
        assertNull(viewModel.uiState.value.pickerSlotId)
        assertTrue(viewModel.uiState.value.slots.isEmpty())

        viewModel.pickChannel("c2")

        val state = awaitTilesLoaded()
        assertEquals(listOf("c2"), state.slots.map { it.channelId })
        assertFalse(state.pickerOpen)
        assertTrue(state.canAdd)
    }

    @Test
    fun `the picker lists the guide without the channels this profile hid`() = runBlocking {
        start(channels = "c1", profile = profile(hiddenChannels = listOf("c2")))

        val state = awaitState { it.channelsLoaded }
        assertEquals(listOf("c1", "c3"), state.channels.map { it.id })
        assertEquals("Channel c3", state.channels.last().name)
    }

    @Test
    fun `a channel that is already on screen is not added a second time`() = runBlocking {
        start(channels = "c1,c2")
        awaitTilesLoaded()
        val opened = calls.count { it.startsWith("open:") }

        viewModel.openPicker(null)
        assertTrue(viewModel.uiState.value.pickerOpen)
        viewModel.pickChannel("c2")

        val state = viewModel.uiState.value
        assertEquals(listOf("c1", "c2"), state.slots.map { it.channelId })
        assertFalse(state.pickerOpen)
        assertEquals(opened, calls.count { it.startsWith("open:") })
    }

    @Test
    fun `with four tiles nothing can be added but a tile can still change channel`() = runBlocking {
        start(channels = "c1,c2,c3,c4")
        val full = awaitTilesLoaded()
        assertEquals(LiveTvEpgHelper.MULTIVIEW_MAX_TILES, full.slots.size)

        viewModel.openPicker(null)
        assertFalse(viewModel.uiState.value.pickerOpen)

        val second = full.slots[1]
        viewModel.openPicker(second.slotId)
        assertTrue(viewModel.uiState.value.pickerOpen)
        assertEquals(second.slotId, viewModel.uiState.value.pickerSlotId)
        viewModel.closePicker()
        assertFalse(viewModel.uiState.value.pickerOpen)
        assertNull(viewModel.uiState.value.pickerSlotId)
    }

    @Test
    fun `changing a tile's channel keeps its place and closes the stream it had`() = runBlocking {
        start(channels = "c1,c2")
        val before = awaitTilesLoaded()
        val first = before.slots.first()
        val oldSession = first.session!!

        viewModel.openPicker(first.slotId)
        viewModel.pickChannel("c3")

        val after = awaitState { it.slots.first().session?.itemId == "c3" }
        assertEquals(listOf("c3", "c2"), after.slots.map { it.channelId })
        assertEquals(before.slots.map { it.slotId }, after.slots.map { it.slotId })
        assertEquals(before.slots[1].session, after.slots[1].session)
        assertFalse(after.pickerOpen)
        // Never played, but the server opened a live stream for it: that is closed again.
        awaitCall { it.startsWith("stopped:${oldSession.playSessionId}:live-c1") }
    }

    @Test
    fun `a playing tile is reported started, kept alive and reported stopped when removed`() = runBlocking {
        start(channels = "c1,c2")
        val state = awaitTilesLoaded()
        val playing = state.slots.first()
        val playSessionId = playing.session!!.playSessionId

        viewModel.onStarted(playing.slotId)
        viewModel.onStarted(playing.slotId)
        awaitCall { it == "start:$playSessionId" }

        // Only tiles that play are kept alive on the server.
        dispatcher.scheduler.advanceTimeBy(PROGRESS_INTERVAL_MS)
        dispatcher.scheduler.runCurrent()
        awaitCall { it == "progress:$playSessionId" }
        assertEquals(1, calls.count { it.startsWith("progress:") })

        viewModel.removeSlot(playing.slotId)
        assertEquals(listOf("c2"), viewModel.uiState.value.slots.map { it.channelId })
        assertTrue(viewModel.uiState.value.canAdd)
        awaitCall { it.startsWith("stopped:$playSessionId:") }
        assertEquals(1, calls.count { it == "start:$playSessionId" })

        // Removing a tile that is gone already changes nothing.
        viewModel.removeSlot(playing.slotId)
        assertEquals(1, viewModel.uiState.value.slots.size)
    }

    @Test
    fun `a channel that cannot be opened shows a failed tile and Retry opens it`() = runBlocking {
        brokenChannels += "c1"
        start(channels = "c1,c2")

        // One quiet second try after a pause, then the tile gives up.
        val failed = awaitStateAdvancingClock { it.slots.first().failed && it.slots[1].session != null }
        assertNull(failed.slots.first().session)
        assertFalse(failed.slots.first().loading)
        assertEquals(2, calls.count { it == "open:c1" })

        brokenChannels -= "c1"
        val slotId = failed.slots.first().slotId
        viewModel.retry(slotId)

        val retried = awaitTilesLoaded()
        assertEquals(slotId, retried.slots.first().slotId)
        assertFalse(retried.slots.first().failed)
        assertEquals("c1", retried.slots.first().session?.itemId)
    }

    @Test
    fun `a provider stream that never played is retried once through the server`() = runBlocking {
        start(channels = "direct1")
        val slot = awaitTilesLoaded().slots.single()
        val direct = slot.session!!
        assertTrue(direct.isDirectLive)
        assertEquals(DIRECT_URL, direct.streamUrl)

        viewModel.onFailed(slot.slotId, everStarted = false)

        val relayed = awaitState { it.slots.single().session != null }.slots.single().session!!
        assertFalse(relayed.isDirectLive)
        assertNotEquals(direct.playSessionId, relayed.playSessionId)
        assertFalse(viewModel.uiState.value.slots.single().failed)
    }

    @Test
    fun `a dead server stream is reopened a couple of times before the tile fails`() = runBlocking {
        start(channels = "c1")
        val slot = awaitTilesLoaded().slots.single()
        var current = slot.session!!.playSessionId

        repeat(LiveRecovery.MAX_FRESH_SESSIONS) {
            val dead = current
            viewModel.onFailed(slot.slotId, everStarted = true)
            val reopened = awaitState { it.slots.single().session?.playSessionId?.equals(dead) == false }
            assertFalse(reopened.slots.single().failed)
            current = reopened.slots.single().session!!.playSessionId
            awaitCall { it.startsWith("stopped:$dead:") }
        }

        viewModel.onFailed(slot.slotId, everStarted = true)
        val gaveUp = viewModel.uiState.value.slots.single()
        assertTrue(gaveUp.failed)
        assertNull(gaveUp.session)
        assertEquals(slot.slotId, gaveUp.slotId)
    }

    @Test
    fun `without a signed-in profile tiles fail and the server is never asked`() = runBlocking {
        createViewModel(channels = "c1")

        val state = awaitState { it.channelsLoaded && it.slots.all { slot -> slot.failed } }
        assertEquals(listOf("c1"), state.slots.map { it.channelId })
        assertTrue(state.channels.isEmpty())
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `backgrounding releases sessions and skips ticks until foregrounded`() = runBlocking {
        start(channels = "c1,c2", profile = profile(dailyLimitMinutes = 30))
        val before = awaitTilesLoaded()
        val first = before.slots.first()
        val firstSession = first.session!!.playSessionId

        viewModel.onStarted(first.slotId)
        awaitCall { it == "start:$firstSession" }

        viewModel.onBackgrounded()
        awaitCall { it.startsWith("stopped:$firstSession:") }
        assertTrue(viewModel.uiState.value.slots.all { it.session == null && !it.failed })
        assertEquals(listOf("c1", "c2"), viewModel.uiState.value.slots.map { it.channelId })

        val progressBefore = calls.count { it.startsWith("progress:") }
        dispatcher.scheduler.advanceTimeBy(PROGRESS_INTERVAL_MS * 2)
        dispatcher.scheduler.runCurrent()
        assertEquals(progressBefore, calls.count { it.startsWith("progress:") })

        viewModel.onForegrounded()
        val resumed = awaitTilesLoaded()
        assertEquals(before.slots.map { it.slotId }, resumed.slots.map { it.slotId })
        assertNotEquals(firstSession, resumed.slots.first().session!!.playSessionId)
    }

    @Test
    fun `a direct provider stream that fails after starting falls back to the server`() = runBlocking {
        start(channels = "direct1")
        val slot = awaitTilesLoaded().slots.single()
        val direct = slot.session!!
        assertTrue(direct.isDirectLive)

        viewModel.onStarted(slot.slotId)
        viewModel.onFailed(slot.slotId, everStarted = true)

        val relayed = awaitState { it.slots.single().session != null }.slots.single().session!!
        assertFalse(relayed.isDirectLive)
        assertNotEquals(direct.playSessionId, relayed.playSessionId)
        assertFalse(viewModel.uiState.value.slots.single().failed)
    }

    @Test
    fun `onStarted keeps retry budget spent until onStablePlayback resets it`() = runBlocking {
        start(channels = "c1")
        val slot = awaitTilesLoaded().slots.single()
        var current = slot.session!!.playSessionId

        repeat(LiveRecovery.MAX_FRESH_SESSIONS) {
            val dead = current
            viewModel.onStarted(slot.slotId)
            viewModel.onFailed(slot.slotId, everStarted = true)
            val reopened = awaitState { it.slots.single().session?.playSessionId?.equals(dead) == false }
            current = reopened.slots.single().session!!.playSessionId
            awaitCall { it.startsWith("stopped:$dead:") }
        }

        // First frame alone does not restore the budget.
        viewModel.onStarted(slot.slotId)
        viewModel.onFailed(slot.slotId, everStarted = true)
        assertTrue(viewModel.uiState.value.slots.single().failed)

        // After retry and sustained playback, the budget is restored and a failure reopens the tile.
        viewModel.retry(slot.slotId)
        current = awaitState { it.slots.single().session != null }.slots.single().session!!.playSessionId
        repeat(LiveRecovery.MAX_FRESH_SESSIONS) {
            val dead = current
            viewModel.onFailed(slot.slotId, everStarted = true)
            val reopened = awaitState { it.slots.single().session?.playSessionId?.equals(dead) == false }
            current = reopened.slots.single().session!!.playSessionId
            awaitCall { it.startsWith("stopped:$dead:") }
        }
        val beforeStable = current
        viewModel.onStablePlayback(slot.slotId)
        viewModel.onFailed(slot.slotId, everStarted = true)
        val afterStable = awaitState { it.slots.single().session?.playSessionId?.equals(beforeStable) == false }
        assertFalse(afterStable.slots.single().failed)
    }

    @Test
    fun `startup watch time block offers parent PIN grant and restores channels`() = runBlocking {
        val parent = UserProfile(
            id = "parent",
            name = "Parent",
            jellyfinUserId = USER_ID,
            jellyfinToken = "parent-token",
            pinHash = SessionPreferences.hashPin(PARENT_PIN)
        )
        val today = WatchTimeRules.dayKey(LocalDateTime.now())
        val kid = profile(dailyLimitMinutes = 1).copy(
            watchTimeDay = today,
            watchTimeTodayMs = BLOCKED_USED_MS
        )
        prefs.saveServerUrls(jellyfinUrl = HOME_URL, seerrUrl = "")
        prefs.upsertAndActivateProfile(parent)
        prefs.upsertAndActivateProfile(kid)
        createViewModel("c1,c2")

        val blocked = awaitState { it.watchTimeBlockedMessage != null && it.watchTimeCanGrant }
        assertTrue(blocked.slots.isEmpty())

        assertEquals(WatchTimeGrantor.Result.WrongPin, viewModel.grantMoreWatchTime("0000", GRANT_MINUTES))
        assertEquals(WatchTimeGrantor.Result.Granted, viewModel.grantMoreWatchTime(PARENT_PIN, GRANT_MINUTES))

        val restored = awaitTilesLoaded()
        assertNull(restored.watchTimeBlockedMessage)
        assertFalse(restored.watchTimeCanGrant)
        assertEquals(listOf("c1", "c2"), restored.slots.map { it.channelId })
        assertTrue(restored.channelsLoaded)
    }

    @Test
    fun `mid-playback watch time block pauses tiles and parent PIN restores them`() = runBlocking {
        val parent = UserProfile(
            id = "parent",
            name = "Parent",
            jellyfinUserId = USER_ID,
            jellyfinToken = "parent-token",
            pinHash = SessionPreferences.hashPin(PARENT_PIN)
        )
        val today = WatchTimeRules.dayKey(LocalDateTime.now())
        val kid = profile(dailyLimitMinutes = 1).copy(
            watchTimeDay = today,
            watchTimeTodayMs = WatchTimeTracker.TICK_MS * 3
        )
        prefs.saveServerUrls(jellyfinUrl = HOME_URL, seerrUrl = "")
        prefs.upsertAndActivateProfile(parent)
        prefs.upsertAndActivateProfile(kid)
        createViewModel("c1")

        val playing = awaitTilesLoaded().slots.single()
        viewModel.onStarted(playing.slotId)
        dispatcher.scheduler.advanceTimeBy(WatchTimeTracker.TICK_MS)
        dispatcher.scheduler.runCurrent()

        val blocked = awaitState { it.watchTimeBlockedMessage != null && it.watchTimeCanGrant }
        assertTrue(blocked.slots.isEmpty())

        assertEquals(WatchTimeGrantor.Result.Granted, viewModel.grantMoreWatchTime(PARENT_PIN, GRANT_MINUTES))
        val restored = awaitTilesLoaded()
        assertEquals(listOf("c1"), restored.slots.map { it.channelId })
    }

    private suspend fun start(channels: String, profile: UserProfile = profile()) {
        prefs.saveServerUrls(jellyfinUrl = HOME_URL, seerrUrl = "")
        prefs.upsertAndActivateProfile(profile)
        createViewModel(channels)
    }

    private fun createViewModel(channels: String) {
        val api = fakeJellyfin()
        val seerr = unusedApi<SeerrApi>()
        val httpClient = OkHttpClient()
        val authRepository = AuthRepository(prefs, api, seerr)
        viewModel = MultiviewViewModel(
            SavedStateHandle(mapOf("channels" to channels)),
            WatchTimeGrantor(authRepository, PinAttemptThrottle(prefs) { 0L }),
            MultiviewDependencies(
                authRepository = authRepository,
                playbackManager = JellyfinPlaybackManager(api, prefs),
                catalogRepository = UnifiedCatalogRepository(api, seerr, prefs),
                prefs = prefs,
                mediaHttpClient = httpClient,
                liveScoresRepository = LiveScoresRepository(httpClient, json)
            )
        )
    }

    private suspend fun awaitState(predicate: (MultiviewUiState) -> Boolean): MultiviewUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    private suspend fun awaitTilesLoaded(): MultiviewUiState =
        awaitState { it.slots.isNotEmpty() && it.slots.all { slot -> slot.session != null } }

    /** Like [awaitState], while letting the view model's own pauses pass on the virtual clock. */
    private suspend fun awaitStateAdvancingClock(predicate: (MultiviewUiState) -> Boolean): MultiviewUiState =
        withTimeout(TIMEOUT_MS) {
            while (!predicate(viewModel.uiState.value)) {
                dispatcher.scheduler.advanceTimeBy(CLOCK_STEP_MS)
                dispatcher.scheduler.runCurrent()
                delay(POLL_MS)
            }
            viewModel.uiState.value
        }

    /** Reports go out on the playback manager's own queue, so they are waited for. */
    private suspend fun awaitCall(predicate: (String) -> Boolean) = withTimeout(TIMEOUT_MS) {
        while (synchronized(calls) { calls.none(predicate) }) delay(POLL_MS)
    }

    private fun profile(hiddenChannels: List<String> = emptyList(), dailyLimitMinutes: Int = 0) = UserProfile(
        id = "viewer",
        name = "Viewer",
        jellyfinUserId = USER_ID,
        jellyfinToken = "fixture-token",
        hiddenLiveChannelIds = hiddenChannels,
        dailyWatchLimitMinutes = dailyLimitMinutes
    )

    /**
     * A Live TV server: every channel opens, except [brokenChannels]. Channels named "direct..."
     * expose their provider URL; the others are streams the server opens itself (a live stream id
     * that has to be closed again).
     */
    private fun fakeJellyfin(): JellyfinApi = Proxy.newProxyInstance(
        JellyfinApi::class.java.classLoader,
        arrayOf(JellyfinApi::class.java)
    ) { _, method, args ->
        when (method.name) {
            "getItemDetails" -> {
                val id = args[1] as String
                calls += "open:$id"
                if (id in brokenChannels) error("HTTP 500 tuner busy")
                channelDto(id)
            }
            "getPlaybackInfo" -> playbackInfo(args[0] as String, args[2] as JellyfinPlaybackInfoRequest)
            "getLiveTvChannels" -> JellyfinItemsResponse(items = guideChannels.map(::channelDto))
            "getLiveTvPrograms" -> JellyfinItemsResponse()
            "reportPlaybackStart" -> record("start", args[0])
            "reportPlaybackProgress" -> record("progress", args[0])
            "reportPlaybackStopped" -> record("stopped", args[0])
            "toString" -> "FakeJellyfinApi"
            else -> error("Unexpected JellyfinApi.${method.name} call")
        }
    } as JellyfinApi

    private fun record(kind: String, body: Any?) {
        val report = body as JellyfinPlaybackProgressRequest
        calls += if (kind == "stopped") {
            "stopped:${report.playSessionId}:${report.liveStreamId}"
        } else {
            "$kind:${report.playSessionId}"
        }
    }

    private fun channelDto(id: String) = JellyfinItemDto(id = id, name = "Channel $id", type = "TvChannel")

    private fun playbackInfo(id: String, request: JellyfinPlaybackInfoRequest): JellyfinPlaybackInfoResponse {
        val number = sessionCounter.incrementAndGet()
        val source = if (id.startsWith("direct")) {
            JellyfinMediaSourceDto(id = "src-$id", path = DIRECT_URL, protocol = "Http")
        } else {
            JellyfinMediaSourceDto(
                id = "src-$id",
                supportsDirectStream = true,
                liveStreamId = if (request.autoOpenLiveStream) "live-$id-$number" else null
            )
        }
        return JellyfinPlaybackInfoResponse(mediaSources = listOf(source), playSessionId = "ps-$id-$number")
    }

    /** Multiview never reaches Seerr; any call is a test failure. */
    private inline fun <reified T : Any> unusedApi(): T = Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java)
    ) { _, method, _ -> error("Unexpected ${T::class.java.simpleName}.${method.name} call") } as T

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val POLL_MS = 5L
        const val CLOCK_STEP_MS = 500L
        const val PROGRESS_INTERVAL_MS = 30_000L
        const val BLOCKED_USED_MS = 120_000L
        const val GRANT_MINUTES = 15
        const val PARENT_PIN = "2468"
        const val USER_ID = "jf-viewer"
        const val HOME_URL = "http://192.168.1.50:8096"
        const val DIRECT_URL = "http://provider.invalid/live/direct1.m3u8"
    }
}
