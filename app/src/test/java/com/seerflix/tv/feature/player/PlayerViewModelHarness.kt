package com.seerflix.tv.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.LiveScoresRepository
import com.seerflix.tv.core.data.PinAttemptThrottle
import com.seerflix.tv.core.data.TraktAccount
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.JellyfinMediaSegmentsResponse
import com.seerflix.tv.core.network.JellyfinMediaSourceDto
import com.seerflix.tv.core.network.JellyfinMediaStreamDto
import com.seerflix.tv.core.network.JellyfinPlaybackInfoRequest
import com.seerflix.tv.core.network.JellyfinPlaybackInfoResponse
import com.seerflix.tv.core.network.JellyfinPlaybackProgressRequest
import com.seerflix.tv.core.network.JellyfinSocketClient
import com.seerflix.tv.core.network.JellyfinUserDataDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.FakeRetrofitApi
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.PlaybackQueueManager
import com.seerflix.tv.core.player.SyncPlayManager
import com.seerflix.tv.core.player.WatchTimeGrantor
import com.seerflix.tv.core.player.YouTubeTrailerResolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds

/**
 * A real [PlayerViewModel] on top of the real playback manager, catalog repository, profile store
 * and watch-time rules; only the Jellyfin server is faked ([jellyfin]).
 *
 * The view model runs on [dispatcher] (install it as Dispatchers.Main), so everything it does
 * happens in order on the test's own thread. The profile store reads and writes its file on
 * Dispatchers.IO, which cannot be replaced, so tests wait for a state ([settle]) instead of
 * advancing a clock; `runTest` bounds that wait.
 */
internal class PlayerViewModelHarness(private val folder: File) {
    val dispatcher = StandardTestDispatcher()
    val jellyfin = FakeRetrofitApi("JellyfinApi")
    val strings = stringsForLanguage("en")
    val queue = PlaybackQueueManager()

    /** Time since boot, as the PIN lockout sees it. */
    var elapsedMs = 0L

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val items = ConcurrentHashMap<String, JellyfinItemDto>()
    private val intros = ConcurrentHashMap<String, List<String>>()
    private val broken = ConcurrentHashMap.newKeySet<String>()
    private val heldIntroLookups = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val playSessions = AtomicInteger()

    val prefs: SessionPreferences = SessionPreferences(File(folder, "session.preferences_pb"), json)
    private val api: JellyfinApi = jellyfin.create()
    private val seerr: SeerrApi = FakeRetrofitApi("SeerrApi").create()
    val authRepository = AuthRepository(prefs, api, seerr)
    val playbackManager = JellyfinPlaybackManager(api, prefs)
    lateinit var viewModel: PlayerViewModel
        private set

    init {
        jellyfin.on("getItemDetails") { args -> itemOrFailure(args[1] as String) }
        jellyfin.on("getPlaybackInfo") { args ->
            playbackInfo(args[0] as String, args[2] as JellyfinPlaybackInfoRequest)
        }
        jellyfin.on("getIntros") { args ->
            val itemId = args[1] as String
            heldIntroLookups[itemId]?.await()
            JellyfinItemsResponse(items = intros[itemId].orEmpty().map { JellyfinItemDto(id = it) })
        }
        jellyfin.on("getMediaSegments") { JellyfinMediaSegmentsResponse() }
    }

    /** Stores [profiles] on the device; the last one is the profile that is watching. */
    suspend fun signIn(vararg profiles: UserProfile) {
        prefs.saveServerUrls(jellyfinUrl = "http://192.168.1.50:8096", seerrUrl = "")
        profiles.forEach { prefs.upsertAndActivateProfile(it) }
    }

    /** Opens the player the way navigation does: route arguments in, loading starts at once. */
    fun open(itemId: String, vararg route: Pair<String, String>): PlayerViewModel {
        val socket = JellyfinSocketClient(OkHttpClient(), prefs, api, json)
        val http = OkHttpClient()
        viewModel = PlayerViewModel(
            savedStateHandle = SavedStateHandle(mapOf("itemId" to itemId) + route),
            authRepository = authRepository,
            watchTimeGrantor = WatchTimeGrantor(authRepository, PinAttemptThrottle(prefs) { elapsedMs }),
            playbackManager = playbackManager,
            catalogRepository = UnifiedCatalogRepository(api, seerr, prefs),
            trailerResolver = YouTubeTrailerResolver(prefs, null),
            syncPlayManager = SyncPlayManager(api, socket, json, prefs),
            playbackQueueManager = queue,
            prefs = prefs,
            socketClient = socket,
            mediaHttpClient = http,
            traktAccount = TraktAccount(null, prefs, "", ""),
            liveScoresRepository = LiveScoresRepository(http, json)
        )
        return viewModel
    }

    /**
     * Leaves the player: everything it still had running is cancelled, and has wound down (and
     * released what it had to) when this returns.
     */
    suspend fun close() {
        if (!::viewModel.isInitialized) return
        val running = viewModel.viewModelScope.coroutineContext.job
        running.cancel()
        running.join()
    }

    /** Waits for the "stopped" report that closes [liveStreamId] and returns it. */
    suspend fun awaitLiveStreamClosed(liveStreamId: String): JellyfinPlaybackProgressRequest =
        jellyfin.awaitCall("reportPlaybackStopped") { args ->
            (args[0] as JellyfinPlaybackProgressRequest).liveStreamId == liveStreamId
        }[0] as JellyfinPlaybackProgressRequest

    /**
     * Runs [action] and waits until the load it started is over: something plays, or the player
     * shows why nothing does. Also used right after [open].
     */
    suspend fun settle(action: () -> Unit = {}): PlayerUiState {
        action()
        // The load is launched on the view model's dispatcher: let it mark itself as loading first.
        dispatcher.scheduler.runCurrent()
        return viewModel.uiState.first { !it.isLoading }
    }

    fun addItem(item: JellyfinItemDto) {
        items[item.id] = item
    }

    /** Pre-roll clips the server plays before [itemId]. */
    fun setIntros(itemId: String, introIds: List<String>) {
        intros[itemId] = introIds
        introIds.forEach { addItem(movie(it)) }
    }

    /** The server stops answering for [itemId] (HTTP 500) until [repair]. */
    fun breakItem(itemId: String) {
        broken += itemId
    }

    fun repair(itemId: String) {
        broken -= itemId
    }

    /** Keeps the intro lookup for [itemId] unanswered until the returned gate is completed. */
    fun holdIntroLookup(itemId: String): CompletableDeferred<Unit> =
        CompletableDeferred<Unit>().also { heldIntroLookups[itemId] = it }

    /** The stream requests (PlaybackInfo bodies) the server received for [itemId], in order. */
    fun streamRequests(itemId: String): List<JellyfinPlaybackInfoRequest> =
        jellyfin.callsTo("getPlaybackInfo").filter { it[0] == itemId }.map { it[2] as JellyfinPlaybackInfoRequest }

    private fun itemOrFailure(itemId: String): JellyfinItemDto {
        check(itemId !in broken) { "HTTP 500 for $itemId" }
        return items[itemId] ?: error("HTTP 404 for $itemId")
    }

    private fun playbackInfo(itemId: String, request: JellyfinPlaybackInfoRequest): JellyfinPlaybackInfoResponse {
        val item = itemOrFailure(itemId)
        val sources = item.mediaSources.map { source ->
            // Asked not to direct play (burn-in, forced conversion): the server converts.
            if (request.enableDirectPlay == false) source.converted(itemId) else source
        }
        return JellyfinPlaybackInfoResponse(
            mediaSources = sources,
            playSessionId = "play-${playSessions.incrementAndGet()}"
        )
    }

    companion object {
        const val USER_ID = "jf-viewer"
        const val TICKS_PER_SECOND = 10_000_000L

        fun profile(id: String = "viewer"): UserProfile = UserProfile(
            id = id,
            name = id,
            jellyfinUserId = USER_ID,
            jellyfinToken = "placeholder"
        )

        fun movie(
            id: String,
            rating: String? = null,
            resumeSeconds: Long = 0L,
            sources: List<JellyfinMediaSourceDto> = listOf(source("$id-file"))
        ): JellyfinItemDto = JellyfinItemDto(
            id = id,
            name = "Movie $id",
            type = "Movie",
            officialRating = rating,
            userData = JellyfinUserDataDto(playbackPositionTicks = resumeSeconds * TICKS_PER_SECOND),
            mediaSources = sources
        )

        fun episode(id: String, seriesId: String, source: JellyfinMediaSourceDto): JellyfinItemDto =
            JellyfinItemDto(
                id = id,
                name = "Episode $id",
                type = "Episode",
                seriesId = seriesId,
                seriesName = "Series $seriesId",
                mediaSources = listOf(source)
            )

        /** A file the device plays as it is, with an English (default) and a German audio track. */
        fun source(id: String, liveStreamId: String? = null): JellyfinMediaSourceDto = JellyfinMediaSourceDto(
            id = id,
            supportsDirectPlay = true,
            supportsDirectStream = true,
            defaultAudioStreamIndex = ENGLISH_AUDIO,
            liveStreamId = liveStreamId,
            mediaStreams = listOf(
                JellyfinMediaStreamDto(index = 0, type = "Video", codec = "h264"),
                audio(ENGLISH_AUDIO, "eng", isDefault = true),
                audio(GERMAN_AUDIO, "ger", isDefault = false),
                JellyfinMediaStreamDto(index = ENGLISH_SUBTITLE, type = "Subtitle", codec = "subrip", language = "eng")
            )
        )

        /** [this] as the server converts it: an HLS stream with one audio track mixed in. */
        fun JellyfinMediaSourceDto.converted(itemId: String): JellyfinMediaSourceDto = copy(
            supportsDirectPlay = false,
            supportsDirectStream = false,
            supportsTranscoding = true,
            transcodingUrl = "/videos/$itemId/master.m3u8?MediaSourceId=$id"
        )

        private fun audio(index: Int, language: String, isDefault: Boolean) = JellyfinMediaStreamDto(
            index = index,
            type = "Audio",
            codec = "aac",
            language = language,
            channels = 2,
            isDefault = isDefault
        )

        const val ENGLISH_AUDIO = 1
        const val GERMAN_AUDIO = 2
        const val ENGLISH_SUBTITLE = 3
    }
}

/** Sets up a [PlayerViewModelHarness] per test and tears the player down afterwards. */
@OptIn(ExperimentalCoroutinesApi::class)
internal abstract class PlayerViewModelTestBase {

    @get:Rule
    val tempFolder = TemporaryFolder()

    protected lateinit var player: PlayerViewModelHarness

    @Before
    fun setUpPlayer() {
        player = PlayerViewModelHarness(tempFolder.root)
        Dispatchers.setMain(player.dispatcher)
    }

    /**
     * The player's work on other threads comes back to Dispatchers.Main, so it has to be over
     * before the next test replaces that dispatcher.
     */
    @After
    fun tearDownPlayer() {
        try {
            playerTest { player.close() }
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** A test on the player's virtual clock; a state that never arrives fails it after 30 s. */
    protected fun playerTest(body: suspend TestScope.() -> Unit): TestResult =
        runTest(timeout = 30.seconds, testBody = body)
}
