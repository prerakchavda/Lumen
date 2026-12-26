package com.seerflix.tv.feature.search

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.iptv.IptvDiskCache
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvStore
import com.seerflix.tv.core.iptv.XtreamClient
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrDiscoverPageDto
import com.seerflix.tv.core.network.SeerrMediaInfoDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrPersonCreditsDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Proxy
import java.lang.reflect.WildcardType
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val strings = stringsForLanguage("en")
    private val jellyfin = FakeServer("JellyfinApi")
    private val seerr = FakeServer("SeerrApi")
    private val iptvOwner = SupervisorJob()

    private lateinit var mainExecutor: ExecutorService
    private lateinit var prefs: SessionPreferences
    private lateinit var viewModel: SearchViewModel

    @Before
    fun setUp() {
        mainExecutor = Executors.newSingleThreadExecutor()
        Dispatchers.setMain(mainExecutor.asCoroutineDispatcher())
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
    }

    @After
    fun tearDown() = runBlocking {
        if (::viewModel.isInitialized) {
            viewModel.viewModelScope.cancel()
        }
        iptvOwner.cancelAndJoin()
        Dispatchers.resetMain()
        mainExecutor.shutdownNow()
        Unit
    }

    @Test
    fun `opening search loads deduplicated trending titles and profile recent searches`() = runBlocking {
        signIn(recentSearches = listOf("dune", "matrix"))
        seerr["getTrending"] = {
            SeerrDiscoverPageDto(
                results = listOf(
                    SeerrMediaResultDto(id = 1, mediaType = "movie", title = "Dune"),
                    SeerrMediaResultDto(id = 1, mediaType = "movie", title = "Dune"),
                    SeerrMediaResultDto(id = 2, mediaType = "tv", name = "Severance")
                )
            )
        }

        open()
        val state = awaitState { !it.isLoadingSuggestions && it.trendingItems.isNotEmpty() }

        assertEquals(listOf("Dune", "Severance"), state.trendingItems.map { it.title })
        assertEquals(listOf("dune", "matrix"), state.recentSearches)
        assertNull(state.errorMessage)
    }

    @Test
    fun `query search returns results, supports filters, and clears on short queries`() = runBlocking {
        signIn()
        seerr["search"] = {
            SeerrDiscoverPageDto(
                results = listOf(
                    SeerrMediaResultDto(
                        id = 10,
                        mediaType = "movie",
                        title = "Owned Movie",
                        mediaInfo = SeerrMediaInfoDto(status = AvailabilityTier.AVAILABLE.code)
                    ),
                    SeerrMediaResultDto(id = 20, mediaType = "tv", name = "Missing Show"),
                    SeerrMediaResultDto(id = 30, mediaType = "person", name = "Denis Villeneuve")
                )
            )
        }

        open()
        viewModel.onQueryChange("dune")
        val state = awaitState { !it.isSearching && it.results.isNotEmpty() }

        assertEquals(listOf("Owned Movie", "Missing Show"), state.results.map { it.title })
        assertEquals(listOf("Denis Villeneuve"), state.personResults.map { it.name })
        // Fast-path: ALL/ALL returns the underlying list instance directly without copying.
        assertSame(state.results, state.filteredResults)

        viewModel.setMediaFilter(SearchMediaFilter.MOVIES)
        assertEquals(listOf("Owned Movie"), viewModel.uiState.value.filteredResults.map { it.title })

        viewModel.setMediaFilter(SearchMediaFilter.ALL)
        viewModel.setAvailabilityFilter(SearchAvailabilityFilter.REQUESTABLE)
        assertEquals(listOf("Missing Show"), viewModel.uiState.value.filteredResults.map { it.title })

        viewModel.onQueryChange("d")
        val cleared = viewModel.uiState.value
        assertTrue(cleared.results.isEmpty())
        assertTrue(cleared.personResults.isEmpty())
        assertFalse(cleared.isSearching)
    }

    @Test
    fun `genre browsing loads titles, retries cleanly, and toggles off when re-selected`() = runBlocking {
        signIn()
        val actionGenre = GenreFilterOption.ALL_GENRES.first { it.id == "action" }
        var failGenre = true
        seerr["getDiscoverMovies"] = {
            if (failGenre) {
                error("seerr down")
            } else {
                SeerrDiscoverPageDto(
                    results = listOf(
                        SeerrMediaResultDto(
                            id = 40,
                            mediaType = "movie",
                            title = "Mad Max",
                            releaseDate = "2015-05-15"
                        )
                    )
                )
            }
        }
        seerr["getDiscoverTv"] = { SeerrDiscoverPageDto() }

        open()
        viewModel.selectGenre(actionGenre)
        val genreLoaded = awaitState { !it.isSearching && it.selectedGenre?.id == "action" }
        assertFalse(genreLoaded.isSearching)

        failGenre = false
        viewModel.retry()
        val recovered = awaitState { !it.isSearching && it.results.any { r -> r.title == "Mad Max" } }
        assertEquals(listOf("Mad Max"), recovered.results.map { it.title })
        assertNull(recovered.errorMessage)

        // Tapping the same genre again clears the filter.
        viewModel.selectGenre(actionGenre)
        assertNull(viewModel.uiState.value.selectedGenre)
        assertTrue(viewModel.uiState.value.results.isEmpty())
    }

    @Test
    fun `initial person route loads filmography and clearFilter resets it`() = runBlocking {
        signIn()
        seerr["getPersonCredits"] = {
            SeerrPersonCreditsDto(
                id = 500,
                cast = listOf(SeerrMediaResultDto(id = 51, mediaType = "movie", title = "Arrival"))
            )
        }

        open(route = mapOf("personId" to "500", "personName" to "Amy Adams"))
        val state = awaitState { !it.isSearching && it.results.isNotEmpty() }

        assertEquals("Amy Adams", state.activePersonName)
        assertEquals(listOf("Arrival"), state.results.map { it.title })
        assertEquals(MediaType.MOVIE, state.results.single().mediaType)

        viewModel.clearFilter()
        val cleared = viewModel.uiState.value
        assertNull(cleared.activePersonName)
        assertTrue(cleared.results.isEmpty())
        assertNull(cleared.errorMessage)
    }

    @Test
    fun `rememberCurrentQuery and clearRecentSearches update profile history`() = runBlocking {
        signIn(recentSearches = listOf("initial"))
        seerr["search"] = {
            SeerrDiscoverPageDto(results = listOf(SeerrMediaResultDto(id = 9, mediaType = "movie", title = "Alien")))
        }

        open()
        awaitState { it.recentSearches == listOf("initial") }
        viewModel.onQueryChange("alien")
        awaitState { !it.isSearching && it.results.isNotEmpty() }

        viewModel.rememberCurrentQuery()
        val saved = awaitState { "alien" in it.recentSearches }
        assertEquals("alien", saved.recentSearches.first())

        viewModel.clearRecentSearches()
        val cleared = awaitState { it.recentSearches.isEmpty() }
        assertTrue(cleared.recentSearches.isEmpty())
        withTimeout(TIMEOUT_MS) {
            while (prefs.activeProfileFlow.first()?.recentSearches?.isNotEmpty() == true) {
                kotlinx.coroutines.delay(20L)
            }
        }
        assertTrue(prefs.activeProfileFlow.first()!!.recentSearches.isEmpty())
    }

    @Test
    fun `switching profiles mid-flight discards stale genre results`() = runBlocking {
        signIn(profileId = "adult", userId = "jf-adult", recentSearches = listOf("adult-init"))
        val gate = CompletableDeferred<Unit>()
        val actionGenre = GenreFilterOption.ALL_GENRES.first { it.id == "action" }
        seerr["getDiscoverMovies"] = {
            runBlocking { gate.await() }
            SeerrDiscoverPageDto(
                results = listOf(
                    SeerrMediaResultDto(
                        id = 99,
                        mediaType = "movie",
                        title = "Stale Action",
                        releaseDate = "2020-01-01"
                    )
                )
            )
        }

        open()
        awaitState { it.recentSearches == listOf("adult-init") && !it.isLoadingSuggestions }

        viewModel.selectGenre(actionGenre)
        awaitState { it.isSearching }

        // Switch profile while genre search is in flight.
        prefs.upsertAndActivateProfile(
            UserProfile(
                id = "kid",
                name = "Kid",
                jellyfinUserId = "jf-kid",
                jellyfinToken = "tok-kid",
                kidsMode = true
            )
        )
        gate.complete(Unit)

        val settled = awaitState { !it.isSearching && it.selectedGenre == null }
        assertTrue(settled.results.isEmpty())
    }

    @Test
    fun `SourceSearch evicts a failed live TV guide Deferred instead of caching it for 120 seconds`() = runBlocking {
        signIn()
        val jfApi = jellyfin.api<JellyfinApi>()
        val seerrApi = seerr.api<SeerrApi>()
        val state = kotlinx.coroutines.flow.MutableStateFlow(SearchUiState(query = "sports"))
        val attempts = AtomicInteger(0)
        val searchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val sourceSearch = SourceSearch(
                scope = searchScope,
                auth = AuthRepository(prefs, jfApi, seerrApi),
                loadGuide = {
                    if (attempts.incrementAndGet() == 1) {
                        error("guide offline")
                    } else {
                        listOf(
                            com.seerflix.tv.core.model.LiveTvChannel(
                                id = "ch-1",
                                number = "1",
                                name = "Sports Live",
                                logoUrl = null
                            )
                        )
                    }
                },
                iptv = iptvWithoutAccount(),
                state = state
            )

            sourceSearch.search("sports")
            withTimeout(TIMEOUT_MS) {
                while (attempts.get() < 1) kotlinx.coroutines.delay(25L)
            }
            kotlinx.coroutines.delay(100L)
            assertTrue(state.value.sources.isEmpty())

            // Next search must retry immediately instead of reusing the failed Deferred.
            sourceSearch.search("sports")
            val updated = withTimeout(TIMEOUT_MS) {
                state.first { it.sources["Jellyfin"]?.isNotEmpty() == true }
            }
            assertEquals(2, attempts.get())
            assertEquals("Sports Live", updated.sources.getValue("Jellyfin").single().title)
            assertNotNull(strings.searchNoResults)
        } finally {
            searchScope.cancel()
        }
    }

    private suspend fun signIn(
        profileId: String = "viewer",
        userId: String = JF_USER_ID,
        recentSearches: List<String> = emptyList()
    ) {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL)
        prefs.upsertAndActivateProfile(
            UserProfile(
                id = profileId,
                name = "Viewer",
                jellyfinUserId = userId,
                jellyfinToken = "placeholder",
                recentSearches = recentSearches
            )
        )
    }

    private fun open(route: Map<String, Any?> = emptyMap()) {
        val jfApi = jellyfin.api<JellyfinApi>()
        val seerrApi = seerr.api<SeerrApi>()
        viewModel = SearchViewModel(
            savedStateHandle = SavedStateHandle(route),
            authRepository = AuthRepository(prefs, jfApi, seerrApi),
            catalogRepository = UnifiedCatalogRepository(jfApi, seerrApi, prefs),
            iptv = iptvWithoutAccount(),
            sessionPreferences = prefs
        )
    }

    private fun iptvWithoutAccount(): IptvRepository {
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(iptvOwner + Dispatchers.IO)) {
            tempFolder.root.resolve("iptv-${System.nanoTime()}.preferences_pb")
        }
        return IptvRepository(
            XtreamClient(OkHttpClient()),
            IptvStore(store),
            IptvDiskCache(tempFolder.newFolder("iptv-${System.nanoTime()}"), XtreamClient.LENIENT_JSON)
        )
    }

    private suspend fun awaitState(predicate: (SearchUiState) -> Boolean): SearchUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    private class FakeServer(private val name: String) {
        private val answers = ConcurrentHashMap<String, (List<Any?>) -> Any?>()
        val calls = CopyOnWriteArrayList<Pair<String, List<Any?>>>()

        operator fun set(method: String, answer: (List<Any?>) -> Any?) {
            answers[method] = answer
        }

        inline fun <reified T : Any> api(): T = Proxy.newProxyInstance(
            T::class.java.classLoader,
            arrayOf(T::class.java)
        ) { _, method, args ->
            val arguments = args.orEmpty().dropLast(1)
            calls += method.name to arguments
            val answer = answers[method.name]
            if (answer != null) answer(arguments) else emptyAnswer(method)
        } as T

        fun emptyAnswer(method: Method): Any {
            val continuation = method.genericParameterTypes.last() as ParameterizedType
            val declared = continuation.actualTypeArguments.first()
            val result = (declared as? WildcardType)?.lowerBounds?.firstOrNull() ?: declared
            return when ((result as? ParameterizedType)?.rawType ?: result) {
                Unit::class.java -> Unit
                List::class.java -> emptyList<Any>()
                JellyfinItemsResponse::class.java -> JellyfinItemsResponse()
                SeerrDiscoverPageDto::class.java -> SeerrDiscoverPageDto()
                else -> error("Unexpected $name.${method.name} call")
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val JELLYFIN_URL = "http://192.168.1.50:8096"
        const val SEERR_URL = "http://192.168.1.50:5055"
        const val JF_USER_ID = "jf-viewer"
    }
}
