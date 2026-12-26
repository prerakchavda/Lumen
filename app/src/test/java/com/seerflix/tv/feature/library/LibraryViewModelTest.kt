package com.seerflix.tv.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.ContentRatingLimit
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.JellyfinUserDataDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.http.Query
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.Collections

/**
 * The library grid pages a few thousand titles from the server, so what it asks for (sort, filters,
 * offsets) and what it keeps on screen when a page fails are checked against a scripted server.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val strings = stringsForLanguage("en")

    /** The server's library, in the order it returns it. */
    private var library: List<JellyfinItemDto> = movies(LIBRARY_SIZE)
    private var genres: List<String> = listOf("Drama", "Comedy")

    /** Set to make the next browse requests fail. */
    private var browseFailure: String? = null

    /** Set to make getGenres fail during init. */
    private var genresFailure: String? = null

    /** Query parameters of every browse request, oldest first. */
    private val requests: MutableList<Map<String, Any?>> = Collections.synchronizedList(mutableListOf())

    private lateinit var prefs: SessionPreferences
    private lateinit var catalog: UnifiedCatalogRepository
    private lateinit var viewModel: LibraryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `opening a library loads its first page, total and genres`() = runBlocking {
        start()

        val state = viewModel.uiState.value
        assertEquals("Movies", state.title)
        assertEquals(LibraryViewModel.PAGE_SIZE, state.items.size)
        assertEquals("Movie 000", state.items.first().title)
        assertEquals(LIBRARY_SIZE, state.totalCount)
        assertTrue(state.canLoadMore)
        assertNull(state.errorMessage)
        assertEquals(genres, awaitState { it.genres.isNotEmpty() }.genres)

        val request = requests.single()
        assertEquals(LIBRARY_ID, request["ParentId"])
        assertEquals("Movie", request["IncludeItemTypes"])
        assertEquals("SortName", request["SortBy"])
        assertEquals("Ascending", request["SortOrder"])
        assertEquals(0, request["StartIndex"])
        assertEquals(LibraryViewModel.PAGE_SIZE, request["Limit"])
        assertEquals(true, request["Recursive"])
    }

    @Test
    fun `scrolling to the end loads page after page until the library is complete`() = runBlocking {
        start()

        viewModel.loadMore()
        val second = awaitState { !it.isLoadingMore }
        assertEquals(2 * LibraryViewModel.PAGE_SIZE, second.items.size)
        assertEquals(LibraryViewModel.PAGE_SIZE, requests.last()["StartIndex"])
        assertTrue(second.canLoadMore)

        viewModel.loadMore()
        val all = awaitState { !it.isLoadingMore }
        assertEquals(LIBRARY_SIZE, all.items.size)
        assertEquals(all.items.size, all.items.distinctBy { it.id }.size)
        assertFalse(all.canLoadMore)

        // Nothing left: reaching the end again asks the server for nothing.
        viewModel.loadMore()
        assertFalse(viewModel.uiState.value.isLoadingMore)
        assertEquals(PAGES_IN_LIBRARY, requests.size)
    }

    @Test
    fun `changing the sort reloads from the top in that sort's usual order`() = runBlocking {
        start()
        viewModel.loadMore()
        awaitState { !it.isLoadingMore }

        viewModel.setSort(LibrarySort.DATE_ADDED)
        val sorted = awaitReload(2)
        assertEquals(LibrarySort.DATE_ADDED, sorted.sort)
        assertFalse(sorted.sortAscending)
        assertEquals(LibraryViewModel.PAGE_SIZE, sorted.items.size)
        assertEquals("DateCreated,SortName", requests.last()["SortBy"])
        assertEquals("Descending", requests.last()["SortOrder"])
        assertEquals(0, requests.last()["StartIndex"])

        viewModel.toggleSortOrder()
        assertTrue(awaitReload(3).sortAscending)
        assertEquals("Ascending", requests.last()["SortOrder"])

        // Picking the sort that is already active is not a reload.
        val before = requests.size
        viewModel.setSort(LibrarySort.DATE_ADDED)
        assertEquals(3, viewModel.uiState.value.reloadGeneration)
        assertEquals(before, requests.size)
    }

    @Test
    fun `random order has no direction but can be shuffled again`() = runBlocking {
        start()

        viewModel.setSort(LibrarySort.RANDOM)
        awaitReload(2)
        assertEquals("Random", requests.last()["SortBy"])

        viewModel.toggleSortOrder()
        assertEquals(2, viewModel.uiState.value.reloadGeneration)

        viewModel.setSort(LibrarySort.RANDOM)
        awaitReload(3)
        Unit
    }

    @Test
    fun `filter, genre, decade and letter are all sent to the server together`() = runBlocking {
        start()

        viewModel.setFilter(LibraryFilter.UNWATCHED)
        awaitReload(2)
        viewModel.setGenre("Drama")
        awaitReload(3)
        viewModel.setDecade(LibraryDecade.D1990S)
        awaitReload(4)
        viewModel.setLetter("B")
        awaitReload(5)

        val request = requests.last()
        assertEquals("IsUnplayed", request["Filters"])
        assertEquals("Drama", request["Genres"])
        assertEquals((1990..1999).joinToString(","), request["Years"])
        assertEquals("B", request["NameStartsWith"])
        assertNull(request["NameLessThan"])

        // "#" is everything sorted before "A": titles starting with a digit or symbol.
        viewModel.setLetter("#")
        awaitReload(6)
        assertNull(requests.last()["NameStartsWith"])
        assertEquals("A", requests.last()["NameLessThan"])

        viewModel.setFilter(LibraryFilter.ALL)
        awaitReload(7)
        assertNull(requests.last()["Filters"])
    }

    @Test
    fun `a failed first load shows the error and Retry loads the library`() = runBlocking {
        browseFailure = "HTTP 503 Service Unavailable"
        start()

        val failed = viewModel.uiState.value
        assertEquals(strings.errorHttpServer.format(HTTP_UNAVAILABLE), failed.errorMessage)
        assertTrue(failed.items.isEmpty())
        assertFalse(failed.loadMoreFailed)

        browseFailure = null
        viewModel.retry()
        val loaded = awaitReload(2)
        assertNull(loaded.errorMessage)
        assertEquals(LibraryViewModel.PAGE_SIZE, loaded.items.size)
    }

    @Test
    fun `a failed next page keeps the grid and Retry fetches that page`() = runBlocking {
        start()

        browseFailure = "timeout"
        viewModel.loadMore()
        val failed = awaitState { it.loadMoreFailed }
        assertFalse(failed.isLoadingMore)
        assertNull(failed.errorMessage)
        assertEquals(LibraryViewModel.PAGE_SIZE, failed.items.size)

        // Focus staying near the end must not hammer a server that just failed.
        val before = requests.size
        viewModel.loadMore()
        assertEquals(before, requests.size)

        browseFailure = null
        viewModel.retry()
        val recovered = awaitState { !it.isLoadingMore && !it.loadMoreFailed }
        assertEquals(2 * LibraryViewModel.PAGE_SIZE, recovered.items.size)
        assertEquals(LibraryViewModel.PAGE_SIZE, requests.last()["StartIndex"])
    }

    @Test
    fun `titles above the profile's rating limit never reach the grid`() = runBlocking {
        // A whole first page of R-rated titles, then family titles the profile may see.
        library = movies(LibraryViewModel.PAGE_SIZE, rating = "R") +
            movies(FAMILY_TITLES, offset = LibraryViewModel.PAGE_SIZE, rating = "PG")
        start(profile(maxContentRating = ContentRatingLimit.PG))

        // The emptied page is skipped by itself: there would be nothing to focus to ask for more.
        val state = awaitState { !it.isLoading && it.items.isNotEmpty() }
        assertEquals(FAMILY_TITLES, state.items.size)
        assertTrue(state.items.all { it.maturityRating == "PG" })
        assertFalse(state.canLoadMore)
        assertEquals("PG", requests.first()["MaxOfficialRating"])
        assertEquals(listOf(0, LibraryViewModel.PAGE_SIZE), requests.map { it["StartIndex"] })
    }

    @Test
    fun `without a signed-in profile the grid says so instead of loading`() = runBlocking {
        createViewModel()

        val state = awaitState { !it.isLoading }
        assertEquals(strings.commonNoActiveProfile, state.errorMessage)
        assertTrue(state.items.isEmpty())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `folder view drills into a folder and comes back to it`() = runBlocking {
        start()
        viewModel.setGenre("Drama")
        awaitReload(2)

        viewModel.toggleFolderMode()
        val folders = awaitReload(3)
        assertTrue(folders.folderMode)
        assertNull(folders.genre)
        assertEquals(false, requests.last()["Recursive"])
        assertEquals("Movie,Video,Folder", requests.last()["IncludeItemTypes"])

        viewModel.enterFolder("folder-1", "Extras")
        val inside = awaitReload(4)
        assertEquals(listOf("Extras"), inside.folderBreadcrumbs)
        assertEquals("Movies › Extras", inside.displayTitle)
        assertTrue(inside.refocusGrid)
        assertEquals("folder-1", requests.last()["ParentId"])

        assertTrue(viewModel.navigateUpFolder())
        val back = awaitReload(5)
        assertTrue(back.folderBreadcrumbs.isEmpty())
        assertEquals("folder-1", back.focusTargetId)
        assertEquals(LIBRARY_ID, requests.last()["ParentId"])

        // At the library root Back is not handled here: the screen closes.
        assertFalse(viewModel.navigateUpFolder())
    }

    @Test
    fun `the all-movies grid has no folder view`() = runBlocking {
        start(savedState = mapOf("title" to "Movies", "collectionType" to "movies", "folderMode" to true))

        assertFalse(viewModel.uiState.value.canToggleFolderMode)
        assertFalse(viewModel.uiState.value.folderMode)
        viewModel.toggleFolderMode()
        assertEquals(1, viewModel.uiState.value.reloadGeneration)
        assertNull(requests.single()["ParentId"])
    }

    @Test
    fun `Surprise Me picks an unwatched title, a watched one when all are, and says when nothing matches`() =
        runBlocking {
            // The server lists the two watched titles first; only the third is unwatched.
            val watched = movies(2).map { it.copy(userData = JellyfinUserDataDto(played = true)) }
            library = watched + movies(1, offset = 2)
            start()

            assertEquals("Movie 002", surprise()?.title)
            assertEquals("Random", requests.last()["SortBy"])
            assertEquals("IsUnplayed", requests.last()["Filters"])
            assertFalse(viewModel.uiState.value.surprisePicking)

            // Nothing unwatched is left, so the whole library is asked for instead.
            library = watched
            assertEquals("Movie 000", surprise()?.title)
            assertNull(requests.last()["Filters"])
            assertNull(viewModel.uiState.value.surpriseMessage)

            library = emptyList()
            assertNull(surprise())
            val nothing = viewModel.uiState.value
            assertEquals(strings.librarySurpriseNothing, nothing.surpriseMessage)
            assertFalse(nothing.surprisePicking)
            assertNull(requests.last()["Filters"])

            viewModel.clearSurpriseMessage()
            assertNull(viewModel.uiState.value.surpriseMessage)
        }

    @Test
    fun `a deleted title leaves the grid and the next page does not skip one`() = runBlocking {
        start()
        val deleted = viewModel.uiState.value.items.first()

        library = library.drop(1)
        catalog.deleteItem(USER_ID, deleted.jellyfinId.orEmpty()).getOrThrow()

        val state = awaitState { it.items.none { item -> item.id == deleted.id } }
        assertEquals(LibraryViewModel.PAGE_SIZE - 1, state.items.size)
        assertEquals(LIBRARY_SIZE - 1, state.totalCount)

        viewModel.loadMore()
        val next = awaitState { !it.isLoadingMore && it.items.size > state.items.size }
        assertEquals(LibraryViewModel.PAGE_SIZE - 1, requests.last()["StartIndex"])
        assertEquals((1 until 2 * LibraryViewModel.PAGE_SIZE).map(::movieTitle), next.items.map { it.title })
    }

    @Test
    fun `letter picker starts with the symbol bucket and maps to server queries`() {
        assertEquals("#", LibraryViewModel.LETTERS.first())
        assertEquals(LETTER_COUNT, LibraryViewModel.LETTERS.size)
        assertEquals(null to null, LibraryViewModel.letterQuery(null))
        assertEquals(null to "A", LibraryViewModel.letterQuery("#"))
        assertEquals("Q" to null, LibraryViewModel.letterQuery("Q"))
    }

    @Test
    fun `empty filtered pages stop advancing after MAX_EMPTY_PAGES_PER_LOAD`() = runBlocking {
        // 15 full pages of R-rated titles that Kids filtering empties completely.
        val pagesCount = LibraryViewModel.MAX_EMPTY_PAGES_PER_LOAD + 5
        library = movies(pagesCount * LibraryViewModel.PAGE_SIZE, rating = "R")
        start(profile(maxContentRating = ContentRatingLimit.PG))

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.items.isEmpty())
        assertEquals(LibraryViewModel.MAX_EMPTY_PAGES_PER_LOAD + 1, requests.size)
    }

    @Test
    fun `a genre load failure in init does not prevent the library from loading`() = runBlocking {
        genresFailure = "genres endpoint offline"
        start()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals(LibraryViewModel.PAGE_SIZE, state.items.size)
        assertTrue(state.genres.isEmpty())
    }

    private suspend fun start(
        profile: UserProfile = profile(),
        savedState: Map<String, Any?> = LIBRARY_ARGS
    ) {
        prefs.upsertAndActivateProfile(profile)
        createViewModel(savedState)
        awaitState { !it.isLoading }
    }

    /** Presses Surprise Me and waits for it to finish; the title it picked, if any. */
    private suspend fun surprise(): UnifiedMediaItem? {
        val owner = viewModel.viewModelScope.coroutineContext.job
        val before = owner.children.toSet()
        var picked: UnifiedMediaItem? = null
        viewModel.surpriseMe { picked = it }
        withTimeout(TIMEOUT_MS) { owner.children.filter { it !in before }.toList().joinAll() }
        return picked
    }

    private fun createViewModel(savedState: Map<String, Any?> = LIBRARY_ARGS) {
        val api = fakeJellyfin()
        val seerr = unusedApi<SeerrApi>()
        catalog = UnifiedCatalogRepository(api, seerr, prefs)
        viewModel = LibraryViewModel(SavedStateHandle(savedState), AuthRepository(prefs, api, seerr), catalog, prefs)
    }

    private suspend fun awaitState(predicate: (LibraryUiState) -> Boolean): LibraryUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    /** The [generation]-th full reload (the first is the one made on opening) has finished. */
    private suspend fun awaitReload(generation: Int): LibraryUiState =
        awaitState { it.reloadGeneration == generation && !it.isLoading }

    private fun profile(maxContentRating: ContentRatingLimit = ContentRatingLimit.ALL) = UserProfile(
        id = "viewer",
        name = "Viewer",
        jellyfinUserId = USER_ID,
        jellyfinToken = "fixture-token",
        maxContentRating = maxContentRating
    )

    private fun movies(count: Int, offset: Int = 0, rating: String? = null) = (offset until offset + count).map {
        JellyfinItemDto(id = "movie-$it", name = movieTitle(it), type = "Movie", officialRating = rating)
    }

    private fun movieTitle(index: Int) = "Movie %03d".format(index)

    /** Serves [library] page by page, unwatched titles only when asked, and records each browse request. */
    private fun fakeJellyfin(): JellyfinApi = Proxy.newProxyInstance(
        JellyfinApi::class.java.classLoader,
        arrayOf(JellyfinApi::class.java)
    ) { _, method, args ->
        when (method.name) {
            "browseItems" -> {
                val query = queryOf(method, args)
                requests += query
                browseFailure?.let { error(it) }
                val start = query["StartIndex"] as Int
                val limit = query["Limit"] as Int
                val unwatchedOnly = query["Filters"] == "IsUnplayed"
                val matching = library.filter { !unwatchedOnly || it.userData?.played != true }
                JellyfinItemsResponse(items = matching.drop(start).take(limit), totalRecordCount = matching.size)
            }
            "getGenres" -> {
                genresFailure?.let { error(it) }
                JellyfinItemsResponse(items = genres.map { JellyfinItemDto(id = it, name = it) })
            }
            "deleteItem" -> Unit
            "toString" -> "FakeJellyfinApi"
            else -> error("Unexpected JellyfinApi.${method.name} call")
        }
    } as JellyfinApi

    /** The request's query string as Retrofit would build it: parameter name to value. */
    private fun queryOf(method: Method, args: Array<Any?>): Map<String, Any?> =
        method.parameterAnnotations.mapIndexedNotNull { index, annotations ->
            annotations.filterIsInstance<Query>().firstOrNull()?.let { it.value to args[index] }
        }.toMap()

    /** Browsing a library never reaches Seerr; any call is a test failure. */
    private inline fun <reified T : Any> unusedApi(): T = Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java)
    ) { _, method, _ -> error("Unexpected ${T::class.java.simpleName}.${method.name} call") } as T

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val USER_ID = "jf-viewer"
        const val LIBRARY_ID = "lib-movies"
        const val LIBRARY_SIZE = 130
        const val PAGES_IN_LIBRARY = 3
        const val FAMILY_TITLES = 5
        const val LETTER_COUNT = 27
        const val HTTP_UNAVAILABLE = 503
        val LIBRARY_ARGS = mapOf("title" to "Movies", "parentId" to LIBRARY_ID, "collectionType" to "movies")
    }
}
