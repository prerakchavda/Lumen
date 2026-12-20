package com.seerflix.tv.feature.home

import android.content.ContextWrapper
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AppStartupPreloader
import com.seerflix.tv.core.data.AppUpdateChecker
import com.seerflix.tv.core.data.AppUpdateInstaller
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.HomeContentCache
import com.seerflix.tv.core.data.LiveScoresRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.HomeTabId
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.JellyfinSocketClient
import com.seerflix.tv.core.network.JellyfinUserDataDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.SyncPlayManager
import com.seerflix.tv.core.player.YouTubeTrailerResolver
import com.seerflix.tv.core.tv.TvChannelSyncManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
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
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/**
 * How Home loads a tab: which rows end up on screen when tabs are switched quickly, when a tab is
 * revisited, when a load fails and when the profile changes. The real ViewModel, catalog
 * repository, row cache and preferences store are used; only the two HTTP APIs are faked.
 *
 * Seerr is left unconfigured, so the rows are Jellyfin's own: Continue Watching, My List and
 * Recently Added on Home, the saved titles on My List.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelCatalogTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val strings = stringsForLanguage("en")
    private val jellyfin = FakeHomeServer("JellyfinApi")
    private val seerr = FakeHomeServer("SeerrApi")
    private val gates = CopyOnWriteArrayList<ResponseGate>()

    /** What the server lists as recently added. */
    @Volatile
    private var latest = listOf(movie("m1", "Movie One"), series("s1", "Show One"))

    private lateinit var prefs: SessionPreferences
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
        jellyfin["getResumeItems"] = { resumeItems() }
        jellyfin["getLatestItems"] = { args -> latestItems(args) }
        jellyfin["getFavoriteItems"] = { args -> favouritesOf(args) }
        jellyfin["getLiveTvChannels"] = {
            JellyfinItemsResponse(items = listOf(JellyfinItemDto(id = "ch1", name = "News 24", type = "TvChannel")))
        }
    }

    @After
    fun tearDown() {
        // A response still held back would keep its request thread waiting.
        gates.forEach { it.release() }
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `a slow answer for the tab left behind does not replace the rows of the tab now selected`() = runBlocking {
        start()
        val slowMovies = hold("getLatestItems") { args -> latestItems(args) }

        val moviesLoad = startedBy { viewModel.selectTab(HomeTab.MOVIES) }
        slowMovies.awaitRequest()
        settle { viewModel.selectTab(HomeTab.MY_LIST) }
        assertEquals(listOf("my_list_page"), rowIds())

        // The Movies answer arrives only now, after My List is on screen.
        slowMovies.release()
        withTimeout(TIMEOUT_MS) { moviesLoad.joinAll() }

        val state = viewModel.uiState.value
        assertEquals(HomeTab.MY_LIST, state.activeTab)
        assertEquals(listOf("my_list_page"), rowIds())
        assertEquals(listOf("Saved by $USER_ID"), titlesIn("my_list_page"))
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    @Test
    fun `a slow answer for the filter left behind does not replace the rows of the filter now chosen`() = runBlocking {
        start()
        settle { viewModel.selectTab(HomeTab.MOVIES) }
        val slowWatchNow = hold("getLatestItems") { args -> latestItems(args) }

        val watchNowLoad = startedBy { viewModel.selectAvailabilityFilter(AvailabilityFilter.WATCH_NOW) }
        slowWatchNow.awaitRequest()
        // Requestable asks Jellyfin for nothing, so it finishes while Watch Now is still waiting.
        settle { viewModel.selectAvailabilityFilter(AvailabilityFilter.REQUESTABLE) }
        val requestable = viewModel.uiState.value.rows

        slowWatchNow.release()
        withTimeout(TIMEOUT_MS) { watchNowLoad.joinAll() }

        val state = viewModel.uiState.value
        assertEquals(AvailabilityFilter.REQUESTABLE, state.availabilityFilter)
        assertEquals(requestable, state.rows)
        assertTrue(state.rows.none { row -> row.items.any { it.title == "Movie One" } })
        assertFalse(state.isLoading)
    }

    @Test
    fun `going back to a tab shows its rows at once, then what the server has now`() = runBlocking {
        start()
        val homeRows = viewModel.uiState.value.rows
        settle { viewModel.selectTab(HomeTab.MY_LIST) }

        latest = latest + movie("m2", "Movie Two")
        val slowHome = hold("getResumeItems") { resumeItems() }
        val homeLoad = startedBy { viewModel.selectTab(HomeTab.HOME) }

        // Nothing has come back from the server yet: these are the rows Home had when it was left.
        val shown = viewModel.uiState.value
        assertEquals(HomeTab.HOME, shown.activeTab)
        assertEquals(homeRows, shown.rows)
        assertFalse(shown.isLoading)
        assertNull(shown.errorMessage)

        slowHome.release()
        withTimeout(TIMEOUT_MS) { homeLoad.joinAll() }
        assertEquals(listOf("Movie One", "Show One", "Movie Two"), titlesIn("recently_added"))
    }

    @Test
    fun `Refresh asks the server again and shows the new rows`() = runBlocking {
        start()
        val requestsBefore = jellyfin.callsTo("getLatestItems").size
        latest = listOf(movie("m9", "Brand New"))
        val slowLatest = hold("getLatestItems") { args -> latestItems(args) }

        val refresh = startedBy { viewModel.refresh() }
        slowLatest.awaitRequest()
        assertTrue(viewModel.uiState.value.isLoading)
        slowLatest.release()
        withTimeout(TIMEOUT_MS) { refresh.joinAll() }

        assertEquals(requestsBefore + 1, jellyfin.callsTo("getLatestItems").size)
        assertEquals(listOf("Brand New"), titlesIn("recently_added"))
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `a title removed from Continue Watching is still gone after switching away and back`() = runBlocking {
        start()
        val watching = itemIn("continue_watching", "Heat")

        settle { viewModel.removeFromContinueWatching(watching) }
        assertFalse("continue_watching" in rowIds())
        settle { viewModel.selectTab(HomeTab.MY_LIST) }

        // The server would still list it; hold its answer so only what Home kept can be on screen.
        val slowHome = hold("getResumeItems") { resumeItems() }
        viewModel.selectTab(HomeTab.HOME)

        val shown = viewModel.uiState.value
        assertEquals(HomeTab.HOME, shown.activeTab)
        assertEquals(listOf("my_list", "recently_added"), rowIds())
        assertFalse(shown.isLoading)
        slowHome.release()
    }

    @Test
    fun `a My List toggle and a watched mark are still there after switching away and back`() = runBlocking {
        start()

        settle { viewModel.togglePosterMyList(itemIn("recently_added", "Movie One")) }
        assertEquals(strings.homeAddedToMyList.format("Movie One"), viewModel.uiState.value.actionFeedbackMessage)
        settle { viewModel.togglePosterWatched(itemIn("recently_added", "Show One")) }
        assertEquals(strings.homeMarkedWatched.format("Show One"), viewModel.uiState.value.actionFeedbackMessage)
        assertTrue(itemIn("recently_added", "Movie One").isInMyList)
        assertTrue(itemIn("recently_added", "Show One").isWatched)
        val edited = viewModel.uiState.value.rows
        settle { viewModel.selectTab(HomeTab.MY_LIST) }

        // The faked server never learns of the edits; hold its answer so it cannot undo them here.
        val slowHome = hold("getResumeItems") { resumeItems() }
        viewModel.selectTab(HomeTab.HOME)

        assertEquals(edited, viewModel.uiState.value.rows)
        assertTrue(itemIn("recently_added", "Movie One").isInMyList)
        assertTrue(itemIn("recently_added", "Show One").isWatched)
        assertEquals(listOf(USER_ID, "m1"), jellyfin.callsTo("addFavorite").single())
        assertEquals(listOf(USER_ID, "s1"), jellyfin.callsTo("markPlayed").single())
        slowHome.release()
    }

    @Test
    fun `a failed refresh keeps the rows on screen and says what went wrong`() = runBlocking {
        start()
        val rows = viewModel.uiState.value.rows
        jellyfin["getLatestItems"] = { throw timedOut() }

        settle { viewModel.refresh() }

        val state = viewModel.uiState.value
        assertEquals(rows, state.rows)
        assertFalse(state.isLoading)
        assertEquals(FAILURE, state.errorMessage)
        assertEquals(FAILURE, state.actionFeedbackMessage)
    }

    @Test
    fun `a refresh that returns nothing keeps the rows on screen`() = runBlocking {
        start()
        val rows = viewModel.uiState.value.rows
        assertTrue(rows.isNotEmpty())
        // The repository turns each failed request into an empty row.
        jellyfin.failEverything()

        settle { viewModel.refresh() }

        val state = viewModel.uiState.value
        assertEquals(rows, state.rows)
        assertFalse(state.isLoading)
        assertTrue(state.actionFeedbackMessage.orEmpty().isNotBlank())
    }

    @Test
    fun `a failed load of another tab clears the page and shows the error`() = runBlocking {
        start()
        assertNotNull(viewModel.featuredState.value.featuredItem)
        jellyfin["getLatestItems"] = { throw timedOut() }

        settle { viewModel.selectTab(HomeTab.MOVIES) }

        val state = viewModel.uiState.value
        assertEquals(HomeTab.MOVIES, state.activeTab)
        assertTrue(state.rows.isEmpty())
        assertNull(state.featuredItem)
        assertNull(viewModel.featuredState.value.featuredItem)
        assertFalse(state.isLoading)
        assertEquals(FAILURE, state.errorMessage)
    }

    @Test
    fun `a Kids profile asking for Live TV or Collections stays on Home`() = runBlocking {
        start(viewer(kidsMode = true))
        val homeRows = viewModel.uiState.value.rows
        assertTrue(homeRows.isNotEmpty())

        settle { viewModel.selectTab(HomeTab.LIVE_TV) }
        assertEquals(HomeTab.HOME, viewModel.uiState.value.activeTab)
        settle { viewModel.selectTab(HomeTab.COLLECTIONS) }

        val state = viewModel.uiState.value
        assertEquals(HomeTab.HOME, state.activeTab)
        assertEquals(homeRows, state.rows)
        assertTrue(state.liveTvChannels.isEmpty())
        assertTrue(state.collections.isEmpty())
        assertTrue(jellyfin.callsTo("getLiveTvChannels").isEmpty())
    }

    @Test
    fun `a Kids profile whose startup tab is Live TV starts on Home`() = runBlocking {
        start(viewer(kidsMode = true, startupTab = HomeTabId.LIVE_TV))

        val state = viewModel.uiState.value
        assertEquals(HomeTab.HOME, state.activeTab)
        assertTrue("recently_added" in rowIds())
        assertTrue(state.liveTvChannels.isEmpty())
        assertTrue(jellyfin.callsTo("getLiveTvChannels").isEmpty())
    }

    @Test
    fun `an unrestricted profile whose startup tab is Live TV starts on its channels`() = runBlocking {
        start(viewer(startupTab = HomeTabId.LIVE_TV))

        val state = viewModel.uiState.value
        assertEquals(HomeTab.LIVE_TV, state.activeTab)
        assertEquals(listOf("News 24"), state.liveTvChannels.map { it.name })
        assertTrue(state.rows.isEmpty())
    }

    @Test
    fun `after a profile switch a tab the previous profile opened shows only the new profile's rows`() = runBlocking {
        start()
        settle { viewModel.selectTab(HomeTab.MY_LIST) }
        assertEquals(listOf("Saved by $USER_ID"), titlesIn("my_list_page"))
        settle { viewModel.selectTab(HomeTab.HOME) }

        prefs.upsertAndActivateProfile(viewer(id = "sibling", userId = OTHER_USER_ID))
        // Home reloads by itself for the new profile; only that load can put the sibling's title there.
        awaitState { !it.isLoading && it.showsTitle("Saved by $OTHER_USER_ID") }
        settle { viewModel.refresh() }
        assertEquals(listOf("Saved by $OTHER_USER_ID"), titlesIn("my_list"))

        val slowMyList = hold("getFavoriteItems") { args -> favouritesOf(args) }
        val myListLoad = startedBy { viewModel.selectTab(HomeTab.MY_LIST) }
        // My List has to be asked for again: what the first profile saw there is not reused.
        slowMyList.awaitRequest()
        assertEquals(OTHER_USER_ID, jellyfin.callsTo("getFavoriteItems").last().first())
        assertFalse(viewModel.uiState.value.showsTitle("Saved by $USER_ID"))

        slowMyList.release()
        withTimeout(TIMEOUT_MS) { myListLoad.joinAll() }
        assertEquals(HomeTab.MY_LIST, viewModel.uiState.value.activeTab)
        assertEquals(listOf("Saved by $OTHER_USER_ID"), titlesIn("my_list_page"))
    }

    @Test
    fun `the availability filter picked on Movies does not follow to Home`() = runBlocking {
        start()
        settle { viewModel.selectTab(HomeTab.MOVIES) }
        settle { viewModel.selectAvailabilityFilter(AvailabilityFilter.WATCH_NOW) }
        assertEquals(AvailabilityFilter.WATCH_NOW, viewModel.uiState.value.availabilityFilter)

        settle { viewModel.selectTab(HomeTab.HOME) }

        val state = viewModel.uiState.value
        assertEquals(HomeTab.HOME, state.activeTab)
        assertEquals(AvailabilityFilter.ALL, state.availabilityFilter)
        assertEquals(listOf("Movie One", "Show One"), titlesIn("recently_added"))
    }

    /** Signs [profile] in and opens Home; returns once its startup tab is loaded and nothing is in flight. */
    private suspend fun start(profile: UserProfile = viewer()) {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = "")
        prefs.upsertAndActivateProfile(profile)
        createViewModel()
        awaitState { !it.isLoading && it.profile != null }
        // The first load is started by the ViewModel itself, so there is no job to wait on and it
        // may still be saving its rows; a refresh replaces it with a load that can be joined.
        settle { viewModel.refresh() }
    }

    private fun createViewModel() {
        val jellyfinApi = jellyfin.api<JellyfinApi>()
        val seerrApi = seerr.api<SeerrApi>()
        val auth = AuthRepository(prefs, jellyfinApi, seerrApi)
        val catalog = UnifiedCatalogRepository(jellyfinApi, seerrApi, prefs)
        val cache = HomeContentCache { tempFolder.root.resolve("home-cache") }
        // Nothing here may reach the network (update check, trailers, scores, the socket).
        val offline = OkHttpClient.Builder().addInterceptor { throw IOException("offline") }.build()
        val socket = JellyfinSocketClient(offline, prefs, jellyfinApi, json)
        // The launcher channels and the update installer only use it inside their own error handling.
        val context = ContextWrapper(null)
        viewModel = HomeViewModel(
            authRepository = auth,
            catalogRepository = catalog,
            trailerResolver = YouTubeTrailerResolver(prefs, offline),
            tvChannelSyncManager = TvChannelSyncManager(context),
            syncPlayManager = SyncPlayManager(jellyfinApi, socket, json, prefs),
            appUpdateChecker = AppUpdateChecker(offline, json),
            appUpdateInstaller = AppUpdateInstaller(context, offline),
            playbackManager = JellyfinPlaybackManager(jellyfinApi, prefs),
            prefs = prefs,
            previewHttpClient = offline,
            homeContentCache = cache,
            startupPreloader = AppStartupPreloader(context, auth, catalog, cache, prefs),
            liveScoresRepository = LiveScoresRepository(offline, json),
            socketClient = socket
        )
    }

    /**
     * The coroutines [action] starts in the ViewModel before it returns: the load of a tab, filter
     * or refresh, or a poster action's request. The server is paused meanwhile, so none of them
     * gets far enough to start something of its own (the feedback banner stays up for seconds).
     */
    private fun startedBy(action: () -> Unit): List<Job> {
        val owner = viewModel.viewModelScope.coroutineContext.job
        val before = owner.children.toSet()
        jellyfin.pause()
        try {
            action()
            return owner.children.filter { it !in before }.toList()
        } finally {
            jellyfin.resume()
        }
    }

    /** Runs [action] and waits until everything it started has finished. */
    private suspend fun settle(action: () -> Unit) {
        val started = startedBy(action)
        withTimeout(TIMEOUT_MS) { started.joinAll() }
    }

    /** From now on [method] answers only once the returned gate is released. */
    private fun hold(method: String, answer: (List<Any?>) -> Any?): ResponseGate {
        val gate = ResponseGate().also { gates += it }
        jellyfin[method] = { args ->
            gate.hold()
            answer(args)
        }
        return gate
    }

    private suspend fun awaitState(predicate: (HomeUiState) -> Boolean): HomeUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    private fun rowIds(): List<String> = viewModel.uiState.value.rows.map { it.id }

    private fun titlesIn(rowId: String): List<String> =
        viewModel.uiState.value.rows.firstOrNull { it.id == rowId }?.items.orEmpty().map { it.title }

    private fun itemIn(rowId: String, title: String): UnifiedMediaItem =
        viewModel.uiState.value.rows.first { it.id == rowId }.items.first { it.title == title }

    private fun HomeUiState.showsTitle(title: String): Boolean =
        rows.any { row -> row.items.any { it.title == title } }

    private fun viewer(
        id: String = "viewer",
        userId: String = USER_ID,
        kidsMode: Boolean = false,
        startupTab: HomeTabId = HomeTabId.HOME
    ) = UserProfile(
        id = id,
        name = id,
        jellyfinUserId = userId,
        jellyfinToken = "fixture-token",
        kidsMode = kidsMode,
        defaultStartupTab = startupTab
    )

    private fun resumeItems() = JellyfinItemsResponse(
        items = listOf(
            movie("heat", "Heat").copy(userData = JellyfinUserDataDto(playbackPositionTicks = RESUME_TICKS))
        )
    )

    /** Recently added, narrowed to the item types the tab asked for. */
    private fun latestItems(args: List<Any?>): List<JellyfinItemDto> {
        val types = (args[2] as String).split(",")
        return latest.filter { it.type in types }
    }

    /** Each user has one saved title, named after them. */
    private fun favouritesOf(args: List<Any?>) = JellyfinItemsResponse(
        items = listOf(movie("fav-${args.first()}", "Saved by ${args.first()}"))
    )

    private fun movie(id: String, title: String) = item(id, title, "Movie")

    private fun series(id: String, title: String) = item(id, title, "Series")

    private fun item(id: String, title: String, type: String) =
        JellyfinItemDto(id = id, name = title, type = type, overview = "About $title", officialRating = "G")

    /**
     * The repository turns a request that fails with an I/O or HTTP error into an empty row, so a
     * tab load only fails when a request is cancelled under it, as a timeout does.
     */
    private fun timedOut() = CancellationException(FAILURE)

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val JELLYFIN_URL = "http://192.168.1.50:8096"
        const val USER_ID = "jf-viewer"
        const val OTHER_USER_ID = "jf-sibling"
        const val RESUME_TICKS = 6_000_000_000L
        const val FAILURE = "Timed out"
    }
}
