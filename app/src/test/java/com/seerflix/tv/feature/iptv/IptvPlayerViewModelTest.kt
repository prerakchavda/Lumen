package com.seerflix.tv.feature.iptv

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.PinAttemptThrottle
import com.seerflix.tv.core.iptv.IptvAccount
import com.seerflix.tv.core.iptv.IptvDiskCache
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.IptvStore
import com.seerflix.tv.core.iptv.XtreamClient
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.WatchTimeGrantor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Proxy
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class IptvPlayerViewModelTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var storeOwner: kotlinx.coroutines.CompletableJob
    private lateinit var prefs: SessionPreferences
    private lateinit var store: IptvStore
    private lateinit var repository: IptvRepository
    private lateinit var authRepository: AuthRepository
    private lateinit var sharedPlayer: IptvSharedPlayer
    private lateinit var viewModel: IptvPlayerViewModel

    private val live1 = IptvPlayable(IptvSection.LIVE, 101L, "News", channelNumber = 1, hasArchive = true)
    private val live2 = IptvPlayable(IptvSection.LIVE, 102L, "Sport", channelNumber = 2)
    private val movie1 = IptvPlayable(IptvSection.MOVIES, 201L, "Film 1", containerExtension = "mp4")
    private val movie2 = IptvPlayable(IptvSection.MOVIES, 202L, "Film 2", containerExtension = "mkv")

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(dispatcher)
        storeOwner = SupervisorJob()
        prefs = SessionPreferences(tmp.newFile("session.preferences_pb"), json)
        prefs.saveServerUrls(jellyfinUrl = "http://jf.test", seerrUrl = "")
        prefs.upsertAndActivateProfile(
            UserProfile(id = "u1", name = "Viewer", jellyfinUserId = "jf1", jellyfinToken = "tok")
        )
        val ds = PreferenceDataStoreFactory.create(scope = CoroutineScope(storeOwner + Dispatchers.IO)) {
            tmp.newFile("iptv.preferences_pb")
        }
        store = IptvStore(ds)
        store.setAccount(IptvAccount("http://panel.test", "alice", "pw"))
        val disk = IptvDiskCache(tmp.newFolder("disk"), XtreamClient.LENIENT_JSON)
        val xtream = XtreamClient(OkHttpClient.Builder().addInterceptor(Interceptor { panel(it.request()) }).build())
        repository = IptvRepository(xtream, store, disk, prefs)
        authRepository = AuthRepository(prefs, unusedApi<JellyfinApi>(), unusedApi<SeerrApi>())
        sharedPlayer = IptvSharedPlayer(OkHttpClient())
    }

    @After
    fun tearDown() = runBlocking {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        storeOwner.cancelAndJoin()
        Dispatchers.resetMain()
    }

    private fun createVm(): IptvPlayerViewModel = IptvPlayerViewModel(
        repository = repository,
        sessionPreferences = prefs,
        authRepository = authRepository,
        watchTimeGrantor = WatchTimeGrantor(authRepository, PinAttemptThrottle(prefs) { 0L }),
        httpClient = OkHttpClient(),
        sharedPlayer = sharedPlayer
    ).also { viewModel = it }

    @Test
    fun `initial live queue loads atomically and supports zapping and number tuning`() = runBlocking {
        repository.setQueue(listOf(live1, live2), startIndex = 0, startPositionMs = 0L)
        val vm = createVm()
        val first = awaitState { it.stream != null }
        assertEquals(live1.id, first.current?.id)
        assertTrue(first.isLive)

        vm.zap(1)
        val second = awaitState { it.current?.id == live2.id && it.stream != null }
        assertEquals(1, second.index)

        assertTrue(vm.tuneNumber(1))
        val tuned = awaitState { it.current?.id == live1.id && it.stream != null }
        assertEquals(0, tuned.index)
    }

    @Test
    fun `playCatchupFromOverlay preserves live queue and keeps lastPositionMs in memory only`() = runBlocking {
        repository.setQueue(listOf(live1, live2), startIndex = 0)
        val vm = createVm()
        awaitState { it.stream != null }

        val show = IptvProgramme(
            title = "Past News",
            description = "Recap",
            startEpochSec = 1_700_000_000L,
            endEpochSec = 1_700_003_600L,
            serverStart = "2023-11-14 22:13:20"
        )
        vm.playCatchupFromOverlay(live1, show)
        val catchupState = awaitState { it.activeCatchup != null && it.stream != null }
        assertEquals(listOf(live1, live2), catchupState.queue)
        assertEquals(listOf(live1, live2), repository.playQueue.value.items)
        assertFalse(catchupState.isLive)

        vm.savePosition(positionMs = 45_000L, durationMs = 3_600_000L)
        assertEquals(45_000L, vm.lastPositionMs)
        assertTrue(repository.bookmarksFor("u1").first().isEmpty())
    }

    @Test
    fun `non-transient playback error fails immediately without retry`() = runBlocking {
        repository.setQueue(listOf(movie1, movie2), startIndex = 0, startPositionMs = 12_000L)
        val vm = createVm()
        val ready = awaitState { it.stream != null }
        assertEquals(12_000L, ready.stream?.startPositionMs)

        vm.onPlaybackError("HTTP 403 Forbidden", positionMs = 20_000L, transient = false)
        val failed = awaitState { it.error != null }
        assertFalse(vm.awaitingNetwork)
        assertEquals(20_000L, vm.lastPositionMs)
        assertNotNull(failed.error)
    }

    @Test
    fun `live format flips once on failure and catchup falls back to timeshift url`() = runBlocking {
        repository.setQueue(listOf(live1), startIndex = 0)
        val vm = createVm()
        val initial = awaitState { it.stream != null }
        val firstUrl = initial.stream!!.url
        val firstToken = initial.stream!!.token

        vm.onPlaybackError("500", positionMs = 0L, transient = true)
        val flipped = awaitState { it.stream != null && it.stream!!.token != firstToken }
        assertTrue(flipped.stream!!.url != firstUrl)

        val show = IptvProgramme("Archive Show", null, 1_700_000_000L, 1_700_003_600L)
        vm.playCatchupFromOverlay(live1, show)
        val catchup = awaitState { it.activeCatchup != null && it.stream != null }
        val catchupToken = catchup.stream!!.token
        vm.onPlaybackError("404", positionMs = 0L, transient = false)
        val fallback = awaitState { it.stream != null && it.stream!!.token != catchupToken }
        assertTrue(fallback.stream!!.url.contains("streaming/timeshift.php"))
    }

    @Test
    fun `playNext advances VOD queue and onStablePlayback resets retry budget`() = runBlocking {
        repository.setQueue(listOf(movie1, movie2), startIndex = 0)
        val vm = createVm()
        awaitState { it.stream != null }
        assertTrue(vm.hasNext())

        vm.onStablePlayback()
        assertTrue(vm.playNext())
        val next = awaitState { it.index == 1 && it.stream != null }
        assertEquals(movie2.id, next.current?.id)
        assertFalse(vm.hasNext())
    }

    @Test
    fun `watch time block offers parent PIN grant and restores playback`() = runBlocking {
        val parent = UserProfile(
            id = "parent",
            name = "Parent",
            jellyfinUserId = "jf1",
            jellyfinToken = "ptok",
            pinHash = SessionPreferences.hashPin(PARENT_PIN)
        )
        val today = WatchTimeRules.dayKey(LocalDateTime.now())
        val kid = UserProfile(
            id = "kid",
            name = "Kid",
            jellyfinUserId = "jf1",
            jellyfinToken = "ktok",
            dailyWatchLimitMinutes = 1,
            watchTimeDay = today,
            watchTimeTodayMs = 120_000L
        )
        prefs.upsertAndActivateProfile(parent)
        prefs.upsertAndActivateProfile(kid)
        repository.setQueue(listOf(movie1), startIndex = 0, startPositionMs = 5_000L)
        val vm = createVm()

        val blocked = awaitState { it.watchTimeBlockedMessage != null && it.watchTimeCanGrant }
        assertNull(blocked.stream)
        assertEquals(WatchTimeGrantor.Result.WrongPin, vm.grantMoreWatchTime("9999", GRANT_MINUTES))
        assertEquals(WatchTimeGrantor.Result.Granted, vm.grantMoreWatchTime(PARENT_PIN, GRANT_MINUTES))

        val restored = awaitState { it.watchTimeBlockedMessage == null && it.stream != null }
        assertFalse(restored.watchTimeCanGrant)
        assertEquals(5_000L, restored.stream?.startPositionMs)
    }

    @Test
    fun `isTransientErrorCode classifies HTTP 4xx and 509 as non-transient`() {
        assertFalse(isTransientErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 401))
        assertFalse(isTransientErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 403))
        assertFalse(isTransientErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 404))
        assertFalse(isTransientErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 429))
        assertFalse(isTransientErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 509))
        assertFalse(isTransientErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, null))
        assertTrue(isTransientErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 500))
        assertTrue(isTransientErrorCode(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 503))
        assertTrue(isTransientErrorCode(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, null))
        assertTrue(isTransientErrorCode(PlaybackException.ERROR_CODE_TIMEOUT, null))
    }

    @Test
    fun `shared player release increments generation and timeline scroll stays bounded`() {
        assertEquals(0, sharedPlayer.generation.value)
        sharedPlayer.release()
        assertEquals(1, sharedPlayer.generation.value)

        assertEquals(
            0,
            computeTimelineScrollOffset(
                currentOffsetPx = 100,
                bounds = TimelineScrollBounds(viewportWidthPx = 500, totalWidthPx = 1_200, marginPx = 24),
                blockStartPx = 0,
                blockEndPx = 150
            )
        )
        assertEquals(
            700,
            computeTimelineScrollOffset(
                currentOffsetPx = 0,
                bounds = TimelineScrollBounds(viewportWidthPx = 500, totalWidthPx = 1_200, marginPx = 24),
                blockStartPx = 1_100,
                blockEndPx = 1_300
            )
        )
    }

    private suspend fun awaitState(predicate: (IptvPlayerState) -> Boolean): IptvPlayerState =
        withTimeout(TIMEOUT_MS) { viewModel.state.first(predicate) }

    private fun panel(req: okhttp3.Request): Response {
        val body = when (req.url.queryParameter("action")) {
            "get_live_categories" -> """[{"category_id":"1","category_name":"General"}]"""
            "get_live_streams" -> """[{"stream_id":101,"num":1,"name":"News","category_id":"1","tv_archive":1}]"""
            else -> "[]"
        }
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private inline fun <reified T : Any> unusedApi(): T = Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java)
    ) { _, method, _ -> error("Unexpected ${T::class.java.simpleName}.${method.name}") } as T

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val PARENT_PIN = "2468"
        const val GRANT_MINUTES = 15
    }
}
