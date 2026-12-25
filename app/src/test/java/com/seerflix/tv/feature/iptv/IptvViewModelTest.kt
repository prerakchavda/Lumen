package com.seerflix.tv.feature.iptv

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.iptv.IptvAccount
import com.seerflix.tv.core.iptv.IptvDiskCache
import com.seerflix.tv.core.iptv.IptvMetadataRepository
import com.seerflix.tv.core.iptv.IptvMovie
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.IptvSort
import com.seerflix.tv.core.iptv.IptvStore
import com.seerflix.tv.core.iptv.XtreamClient
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SessionPreferences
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

@OptIn(ExperimentalCoroutinesApi::class)
class IptvViewModelTest {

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
    private lateinit var metadata: IptvMetadataRepository
    private lateinit var repository: IptvRepository
    private lateinit var viewModel: IptvViewModel

    private var authSucceeds = true
    private var providerLabel = "A"

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(dispatcher)
        storeOwner = SupervisorJob()
        prefs = SessionPreferences(tmp.newFile("session.preferences_pb"), json)
        prefs.saveServerUrls(jellyfinUrl = "http://jf.test", seerrUrl = "http://seerr.test")
        prefs.upsertAndActivateProfile(
            UserProfile(id = "u1", name = "Viewer", jellyfinUserId = "jf1", jellyfinToken = "tok")
        )
        val ds = PreferenceDataStoreFactory.create(scope = CoroutineScope(storeOwner + Dispatchers.IO)) {
            tmp.newFile("iptv.preferences_pb")
        }
        store = IptvStore(ds)
        val disk = IptvDiskCache(tmp.newFolder("disk"), XtreamClient.LENIENT_JSON)
        metadata = IptvMetadataRepository(fakeSeerr(), prefs)
        val xtream = XtreamClient(OkHttpClient.Builder().addInterceptor(Interceptor { panel(it.request()) }).build())
        repository = IptvRepository(xtream, store, disk, prefs, metadata)
    }

    @After
    fun tearDown() = runBlocking {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        storeOwner.cancelAndJoin()
        Dispatchers.resetMain()
    }

    private fun createVm(seriesId: String? = null): IptvViewModel {
        val handle = if (seriesId != null) SavedStateHandle(mapOf("seriesId" to seriesId)) else SavedStateHandle()
        return IptvViewModel(
            repository = repository,
            metadata = metadata,
            sessionPreferences = prefs,
            playerHttpClient = OkHttpClient(),
            sharedPlayer = IptvSharedPlayer(OkHttpClient()),
            savedStateHandle = handle
        ).also { viewModel = it }
    }

    @Test
    fun `sign in failure sets error and success clears metadata and loads live channels`() = runBlocking {
        val vm = createVm()
        awaitState { it.accountChecked && !it.signedIn }

        authSucceeds = false
        vm.updateServer("http://provider-a.test")
        vm.updateUsername("alice")
        vm.updatePassword("bad")
        vm.signIn()
        val failed = awaitState { !it.signingIn && it.formError != null }
        assertFalse(failed.signedIn)

        assertNotNull(metadata.posterFor(IptvMovie(1, "Old", null, "1", null, "mp4", null, tmdbId = 55)))
        authSucceeds = true
        vm.updatePassword("good")
        vm.signIn()
        val ready = awaitState { it.signedIn && !it.loading && it.channels.isNotEmpty() }
        assertEquals("", ready.formPassword)
        assertNull(metadata.cachedPoster("movie:1"))
        assertEquals(listOf("News A", "Sport A"), ready.channels.map { it.name })
    }

    @Test
    fun `section browsing, search, submitSearch, clearSearch, and sorting work`() = runBlocking {
        store.setAccount(IptvAccount("http://provider-a.test", "alice", "good"))
        val vm = createVm()
        awaitState { it.signedIn && it.channels.isNotEmpty() }

        vm.selectSection(IptvSection.MOVIES)
        val movies = awaitState { it.section == IptvSection.MOVIES && !it.loading && it.movies.isNotEmpty() }
        assertEquals(listOf("Alpha", "Zeta"), movies.movies.map { it.name })

        vm.updateQuery("zet")
        vm.submitSearch()
        val filtered = awaitState { it.itemsKey == it.listKey && it.movies.size == 1 }
        assertEquals("Zeta", filtered.movies.single().name)

        vm.clearSearch()
        awaitState { it.query.isEmpty() && it.movies.size == 2 }

        vm.selectCategory(IptvVirtualCategory.ALL)
        vm.cycleSort()
        val sorted = awaitState { it.sort != IptvSort.DEFAULT }
        assertEquals(IptvSort.ADDED, sorted.sort)
    }

    @Test
    fun `pin, hide, unhide categories and adult toggle update visible state`(): Unit = runBlocking {
        store.setAccount(IptvAccount("http://provider-a.test", "alice", "good"))
        val vm = createVm()
        val loaded = awaitState { it.signedIn && it.categories.any { c -> !c.virtual } }
        val entry = loaded.categories.first { !it.virtual }

        vm.setCategoryPinned(entry.id, true)
        awaitState { vm.isCategoryPinned(entry.id) }

        vm.hideCategory(entry)
        awaitState { it.hiddenCategories.containsKey(IptvRepository.categoryKey(IptvSection.LIVE, entry.id)) }

        vm.unhideCategory(IptvRepository.categoryKey(IptvSection.LIVE, entry.id))
        awaitState { it.hiddenCategories.isEmpty() }

        vm.setHideAdult(false)
        awaitState { !it.hideAdult }
    }

    @Test
    fun `provider switch via signOut resets ui state and clears metadata`() = runBlocking {
        store.setAccount(IptvAccount("http://provider-a.test", "alice", "good"))
        val vm = createVm()
        awaitState { it.signedIn && it.channels.isNotEmpty() }
        assertNotNull(metadata.posterFor(IptvMovie(9, "Cached", null, "1", null, "mp4", null, tmdbId = 99)))

        vm.signOut()
        val out = awaitState { it.accountChecked && !it.signedIn }
        assertTrue(out.channels.isEmpty())
        assertNull(metadata.cachedPoster("movie:9"))

        providerLabel = "B"
        vm.updateServer("http://provider-b.test")
        vm.updateUsername("bob")
        vm.updatePassword("pw2")
        vm.signIn()
        val reloaded = awaitState { it.signedIn && it.channels.any { c -> c.name == "News B" } }
        assertTrue(reloaded.channels.none { it.name.endsWith(" A") })
    }

    @Test
    fun `epg catchup, movie detail, series detail, continueEpisode, and tuneNumber work`() = runBlocking {
        store.setAccount(IptvAccount("http://provider-a.test", "alice", "good"))
        val vm = createVm()
        val live = awaitState { it.signedIn && it.channels.isNotEmpty() }
        val ch = live.channels.first()

        vm.openCatchup(ch)
        val catchup = awaitState { it.catchup != null && !it.catchup!!.loading }
        assertEquals(1, catchup.catchup!!.programmes.size)
        vm.closeCatchup()
        assertNull(vm.state.value.catchup)

        assertTrue(vm.tuneNumber(ch.number))
        assertEquals(ch.streamId, repository.playQueue.value.items[repository.queueStartIndex].id)

        vm.selectSection(IptvSection.MOVIES)
        val movies = awaitState { it.section == IptvSection.MOVIES && it.movies.isNotEmpty() }
        vm.openMovie(movies.movies.first())
        val movieDetail = awaitState { it.movieDetail != null && !it.detailLoading }
        assertNotNull(movieDetail.movieDetail?.plot)
        vm.closeDetail()

        vm.selectSection(IptvSection.SERIES)
        val seriesState = awaitState { it.section == IptvSection.SERIES && it.series.isNotEmpty() }
        vm.openSeries(seriesState.series.first())
        val seriesDetail = awaitState { it.seriesDetail != null && !it.detailLoading }
        assertEquals(1, seriesDetail.selectedSeason)
        val ep = seriesDetail.seriesDetail!!.episodesBySeason[1]!!.first()
        val entry = com.seerflix.tv.core.iptv.IptvResumeEntry(
            key = "series:${ep.id}",
            kind = IptvSection.SERIES.name,
            id = ep.id,
            title = ep.title,
            positionMs = 15_000L,
            durationMs = 600_000L,
            updatedAtMs = 100L,
            seriesId = seriesState.series.first().seriesId
        )
        assertTrue(vm.prepareContinueEpisode(entry))
        assertEquals(15_000L, repository.queueStartPositionMs)
    }

    @Test
    fun `linkedSeriesId loads only the requested show`() = runBlocking {
        store.setAccount(IptvAccount("http://provider-a.test", "alice", "good"))
        val vm = createVm(seriesId = "20")
        val state = awaitState { it.seriesDetail != null && !it.detailLoading }
        assertEquals(20L, state.seriesDetail!!.series.seriesId)
        assertTrue(state.categories.isEmpty())
    }

    private suspend fun awaitState(predicate: (IptvUiState) -> Boolean): IptvUiState =
        withTimeout(TIMEOUT_MS) { viewModel.state.first(predicate) }

    private fun panel(req: okhttp3.Request): Response {
        val body = when (req.url.queryParameter("action")) {
            null -> if (authSucceeds) {
                """{"user_info":{"auth":1,"status":"Active","allowed_output_formats":["ts","m3u8"]}}"""
            } else {
                """{"user_info":{"auth":0}}"""
            }
            "get_live_categories" -> """[{"category_id":"1","category_name":"General"}]"""
            "get_live_streams" ->
                """[
                {"stream_id":101,"num":1,"name":"News $providerLabel","category_id":"1",
                 "tv_archive":1,"tv_archive_duration":2},
                {"stream_id":102,"num":2,"name":"Sport $providerLabel","category_id":"1"}
                ]"""
            "get_simple_data_table" -> {
                val nowSec = System.currentTimeMillis() / 1000
                """{"epg_listings":[{"title":"Morning Show","start_timestamp":"${nowSec - 3600}",""" +
                    """"stop_timestamp":"${nowSec - 1800}"}]}"""
            }
            "get_vod_categories" -> """[{"category_id":"10","category_name":"Films"}]"""
            "get_vod_streams" ->
                """[
                {"stream_id":201,"name":"Alpha","category_id":"10","added":"100","container_extension":"mp4"},
                {"stream_id":202,"name":"Zeta","category_id":"10","added":"200","container_extension":"mkv"}
                ]"""
            "get_vod_info" -> """{"info":{"plot":"Great movie","tmdb_id":"55"}}"""
            "get_series_categories" -> """[{"category_id":"20","category_name":"Drama"}]"""
            "get_series" -> """[{"series_id":20,"name":"Show One","category_id":"20"}]"""
            "get_series_info" ->
                """{
                "info":{"plot":"Great show"},
                "episodes":{"1":[{"id":"301","episode_num":1,"season":1,"title":"Pilot","container_extension":"mp4"}]}
                }"""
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

    private fun fakeSeerr(): SeerrApi = Proxy.newProxyInstance(
        SeerrApi::class.java.classLoader,
        arrayOf(SeerrApi::class.java)
    ) { _, method, args ->
        when (method.name) {
            "getMovieDetails" -> SeerrMovieDetailsDto(id = args[0] as Int, title = "M", posterPath = "/m.jpg")
            "toString" -> "FakeSeerrApi"
            else -> error("Unexpected SeerrApi.${method.name}")
        }
    } as SeerrApi

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
