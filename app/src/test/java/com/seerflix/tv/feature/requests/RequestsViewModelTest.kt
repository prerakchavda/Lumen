package com.seerflix.tv.feature.requests

import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrIssueCommentDto
import com.seerflix.tv.core.network.SeerrIssueDto
import com.seerflix.tv.core.network.SeerrIssuesPageDto
import com.seerflix.tv.core.network.SeerrMediaInfoDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SeerrRequestSummaryDto
import com.seerflix.tv.core.network.SeerrRequestsPageDto
import com.seerflix.tv.core.network.SeerrUserDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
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
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Proxy
import java.lang.reflect.WildcardType
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class RequestsViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val strings = stringsForLanguage("en")
    private val jellyfin = FakeServer("JellyfinApi")
    private val seerr = FakeServer("SeerrApi")

    private lateinit var prefs: SessionPreferences
    private lateinit var viewModel: RequestsViewModel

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
    fun `initial load populates requests, issues, counts, and filter tabs`() = runBlocking {
        signIn(isAdmin = true)
        stubDefaultRequestsAndIssues()

        open()
        val state = awaitState { !it.isLoading }

        assertTrue(state.isAdmin)
        assertTrue(state.isSeerrConfigured)
        assertFalse(state.isKidsLocked)
        assertNull(state.errorMessage)
        assertNull(state.issuesErrorMessage)
        assertEquals(2, state.countFor(RequestFilter.ALL))
        assertEquals(1, state.countFor(RequestFilter.PENDING))
        assertEquals(1, state.countFor(RequestFilter.AVAILABLE))
        assertEquals(1, state.countFor(RequestFilter.ISSUES))

        viewModel.selectFilter(RequestFilter.AVAILABLE)
        assertEquals(listOf(2), viewModel.uiState.value.visibleRequests.map { it.requestId })
    }

    @Test
    fun `Jellyfin-only mode and Kids-locked profile skip Seerr calls`() = runBlocking {
        signIn(seerrUrl = "")
        open()
        val noSeerr = awaitState { !it.isLoading }
        assertFalse(noSeerr.isSeerrConfigured)
        assertTrue(noSeerr.allRequests.isEmpty())
        assertEquals(0, seerr.calls.size)

        viewModel.viewModelScope.cancel()
        signIn(name = "Kid", seerrUrl = SEERR_URL, kidsMode = true, allowKidsRequests = false, isAdmin = true)
        open()
        val kidsLocked = awaitState { !it.isLoading }
        assertTrue(kidsLocked.isKidsLocked)
        assertFalse(kidsLocked.isAdmin)
        assertEquals(0, seerr.calls.size)
    }

    @Test
    fun `restricted profile only sees its own requests and issues`() = runBlocking {
        signIn(name = "Kid", kidsMode = true, allowKidsRequests = true, isAdmin = true)
        stubDefaultRequestsAndIssues()

        open()
        val state = awaitState { !it.isLoading }

        assertFalse(state.isAdmin)
        assertEquals(listOf(1), state.allRequests.map { it.requestId })
        assertEquals(listOf(10), state.issues.map { it.issueId })
    }

    @Test
    fun `issuesResult failure surfaces issuesErrorMessage without wiping loaded requests`() = runBlocking {
        signIn()
        stubDefaultRequestsAndIssues()
        seerr["getIssues"] = { error("issues endpoint 500") }

        open()
        val state = awaitState { !it.isLoading }

        assertEquals(2, state.allRequests.size)
        assertNull(state.errorMessage)
        assertNotNull(state.issuesErrorMessage)
        assertTrue(state.issuesErrorMessage!!.contains("issues endpoint 500"))

        // Recovering issues on the next refresh clears issuesErrorMessage.
        stubDefaultRequestsAndIssues()
        viewModel.refresh()
        val recovered = awaitState { !it.isLoading && it.issuesErrorMessage == null && it.issues.isNotEmpty() }
        assertEquals(1, recovered.issues.size)
    }

    @Test
    fun `cancelRequest failure uses detailsCancelFailed string and removes item on success`() = runBlocking {
        signIn()
        stubDefaultRequestsAndIssues()
        seerr["deleteRequest"] = { error("forbidden") }

        open()
        awaitState { !it.isLoading }

        viewModel.cancelRequest(1)
        val failed = awaitState { it.actionIsError && it.actionMessage != null }
        assertEquals(strings.detailsCancelFailed.format("forbidden"), failed.actionMessage)

        seerr["deleteRequest"] = { Unit }
        seerr["getRequests"] = {
            SeerrRequestsPageDto(results = listOf(requestDto(id = 2, tmdbId = 200, status = 2, mediaStatus = 5)))
        }
        viewModel.cancelRequest(1)
        val cancelled = awaitState { !it.actionIsError && it.allRequests.none { r -> r.requestId == 1 } }
        assertEquals(listOf(2), cancelled.allRequests.map { it.requestId })
    }

    @Test
    fun `admin approve decline resolve and reopen update state and guard double clicks`() = runBlocking {
        signIn(isAdmin = true)
        stubDefaultRequestsAndIssues()
        val approveGate = CompletableDeferred<Unit>()
        seerr["approveRequest"] = {
            runBlocking { approveGate.await() }
            SeerrRequestSummaryDto(id = 1, status = 2)
        }

        open()
        awaitState { !it.isLoading }

        // Double click while approve is in flight must send only 1 request.
        viewModel.approveRequest(1)
        viewModel.approveRequest(1)
        assertEquals(1, viewModel.uiState.value.busyRequestId)
        approveGate.complete(Unit)

        val approved = awaitState { it.busyRequestId == null && it.actionMessage != null }
        assertFalse(approved.actionIsError)
        assertEquals(1, seerr.callsTo("approveRequest").size)

        seerr["resolveIssue"] = { SeerrIssueDto(id = 10, status = 2) }
        seerr["reopenIssue"] = { SeerrIssueDto(id = 10, status = 1) }
        viewModel.resolveIssue(10)
        val resolved = awaitState { it.busyIssueId == null && it.issues.single().isResolved }
        assertTrue(resolved.issues.single().isResolved)

        viewModel.reopenIssue(10)
        val reopened = awaitState { it.busyIssueId == null && !it.issues.single().isResolved }
        assertFalse(reopened.issues.single().isResolved)
    }

    @Test
    fun `refresh cancels in-flight loadMoreJob and resets isLoadingMore`() = runBlocking {
        signIn()
        val page1 = (1..RequestsViewModel.PAGE_SIZE).map {
            requestDto(id = it, tmdbId = 100 + it, status = 1, mediaStatus = 2)
        }
        val loadMoreGate = CompletableDeferred<Unit>()
        seerr["getRequests"] = { args ->
            val skip = args[1] as Int
            if (skip == 0) {
                SeerrRequestsPageDto(results = page1)
            } else {
                runBlocking { loadMoreGate.await() }
                SeerrRequestsPageDto(results = listOf(requestDto(id = 999, tmdbId = 999, status = 1, mediaStatus = 2)))
            }
        }
        seerr["getIssues"] = { SeerrIssuesPageDto() }
        seerr["getMovieDetails"] = { args ->
            val id = args[0] as Int
            SeerrMovieDetailsDto(id = id, title = "Movie $id")
        }

        open()
        val loaded = awaitState { !it.isLoading }
        assertTrue(loaded.hasMoreRequests)

        viewModel.loadMoreRequests()
        awaitState { it.isLoadingMore }

        // User triggers refresh while loadMore is stuck: loadMore must be cancelled and not append #999.
        viewModel.refresh()
        loadMoreGate.complete(Unit)
        val refreshed = awaitState { !it.isLoading && !it.isLoadingMore }

        assertEquals(RequestsViewModel.PAGE_SIZE, refreshed.allRequests.size)
        assertTrue(refreshed.allRequests.none { it.requestId == 999 })
    }

    @Test
    fun `failed initial load shows errorMessage and refresh recovers`() = runBlocking {
        signIn()
        seerr["getRequests"] = { error("connection refused") }
        seerr["getIssues"] = { SeerrIssuesPageDto() }

        open()
        val failed = awaitState { !it.isLoading }
        assertEquals("connection refused", failed.errorMessage)

        stubDefaultRequestsAndIssues()
        viewModel.refresh()
        val recovered = awaitState { !it.isLoading && it.errorMessage == null }
        assertEquals(2, recovered.allRequests.size)
    }

    private fun stubDefaultRequestsAndIssues() {
        seerr["getRequests"] = {
            SeerrRequestsPageDto(
                results = listOf(
                    requestDto(id = 1, tmdbId = 100, status = 1, mediaStatus = 2, requestedBy = "Kid"),
                    requestDto(id = 2, tmdbId = 200, status = 2, mediaStatus = 5, requestedBy = "Adult")
                )
            )
        }
        seerr["getIssues"] = {
            SeerrIssuesPageDto(
                results = listOf(
                    SeerrIssueDto(
                        id = 10,
                        issueType = SeerrIssueType.VIDEO.code,
                        status = 1,
                        createdBy = SeerrUserDto(id = 1, displayName = "Kid", jellyfinUsername = "Kid"),
                        media = SeerrMediaInfoDto(tmdbId = 100, mediaType = "movie"),
                        comments = listOf(SeerrIssueCommentDto(message = "Stuttering"))
                    )
                )
            )
        }
        seerr["getMovieDetails"] = { args ->
            val id = args[0] as Int
            SeerrMovieDetailsDto(id = id, title = "Movie $id")
        }
    }

    private fun requestDto(
        id: Int,
        tmdbId: Int,
        status: Int,
        mediaStatus: Int,
        requestedBy: String = "Viewer"
    ) = SeerrRequestSummaryDto(
        id = id,
        status = status,
        requestedBy = SeerrUserDto(id = id, displayName = requestedBy, jellyfinUsername = requestedBy),
        media = SeerrMediaInfoDto(tmdbId = tmdbId, mediaType = "movie", status = mediaStatus)
    )

    private suspend fun signIn(
        name: String = "Viewer",
        seerrUrl: String = SEERR_URL,
        isAdmin: Boolean = false,
        kidsMode: Boolean = false,
        allowKidsRequests: Boolean = false
    ) {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = seerrUrl)
        prefs.upsertAndActivateProfile(
            UserProfile(
                id = "profile-$name",
                name = name,
                jellyfinUserId = "jf-$name",
                jellyfinToken = "token",
                isAdmin = isAdmin,
                kidsMode = kidsMode,
                allowKidsRequests = allowKidsRequests
            )
        )
    }

    private fun open() {
        val jfApi = jellyfin.api<JellyfinApi>()
        val seerrApi = seerr.api<SeerrApi>()
        viewModel = RequestsViewModel(
            catalogRepository = UnifiedCatalogRepository(jfApi, seerrApi, prefs),
            authRepository = AuthRepository(prefs, jfApi, seerrApi),
            sessionPreferences = prefs
        )
    }

    private suspend fun awaitState(predicate: (RequestsUiState) -> Boolean): RequestsUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    private class FakeServer(private val name: String) {
        private val answers = ConcurrentHashMap<String, (List<Any?>) -> Any?>()
        val calls = CopyOnWriteArrayList<Pair<String, List<Any?>>>()

        operator fun set(method: String, answer: (List<Any?>) -> Any?) {
            answers[method] = answer
        }

        fun callsTo(method: String): List<List<Any?>> = calls.filter { it.first == method }.map { it.second }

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
                SeerrRequestsPageDto::class.java -> SeerrRequestsPageDto()
                SeerrIssuesPageDto::class.java -> SeerrIssuesPageDto()
                else -> error("Unexpected $name.${method.name} call")
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val JELLYFIN_URL = "http://192.168.1.50:8096"
        const val SEERR_URL = "http://192.168.1.50:5055"
    }
}
