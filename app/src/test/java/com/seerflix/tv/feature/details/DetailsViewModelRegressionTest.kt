package com.seerflix.tv.feature.details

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
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.JellyfinUserDataDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrBelongsToCollectionDto
import com.seerflix.tv.core.network.SeerrCollectionDetailsDto
import com.seerflix.tv.core.network.SeerrCreateRequestBody
import com.seerflix.tv.core.network.SeerrMediaInfoDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SeerrRequestSummaryDto
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.JellyfinPlaybackManager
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
import java.util.concurrent.Executors

@OptIn(ExperimentalCoroutinesApi::class)
class DetailsViewModelRegressionTest {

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

    private val mainThread = Executors.newSingleThreadExecutor()
    private lateinit var prefs: SessionPreferences
    private lateinit var viewModel: DetailsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(mainThread.asCoroutineDispatcher())
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
    }

    @After
    fun tearDown() = runBlocking {
        if (::viewModel.isInitialized) {
            viewModel.onScreenHidden()
            viewModel.viewModelScope.cancel()
        }
        iptvOwner.cancelAndJoin()
        Dispatchers.resetMain()
        mainThread.shutdownNow()
        Unit
    }

    @Test
    fun `feedbackIsError is set on failures and reset on subsequent successes`() = runBlocking {
        signIn()
        jellyfin["getItemDetails"] = { libraryMovie(resumeTicks = 500_000_000L) }
        jellyfin["removeFavorite"] = { error("offline") }
        jellyfin["markPlayed"] = { error("watched error") }
        jellyfin["updateUserData"] = { error("continue error") }

        open(MediaType.MOVIE, jellyfinId = MOVIE_JF_ID)
        awaitState { it.item != null }

        viewModel.toggleWatched()
        val watchedFailed = awaitState { it.feedbackBanner == strings.watchedUpdateFailed.format("watched error") }
        assertTrue(watchedFailed.feedbackIsError)

        // Subsequent success resets feedbackIsError back to false.
        viewModel.toggleMyList()
        val added = awaitState { it.feedbackBanner == strings.detailsAddedToMyList }
        assertFalse(added.feedbackIsError)

        // removeFromContinueWatching falls back to markPlayed when updateUserData fails.
        jellyfin["markPlayed"] = { error("continue error") }
        viewModel.removeFromContinueWatching()
        val continueFailed = awaitState {
            it.feedbackBanner == strings.homeContinueRemoveFailed.format("continue error")
        }
        assertTrue(continueFailed.feedbackIsError)
    }

    @Test
    fun `in-flight guards prevent duplicate calls on submitIssue cancelRequest and toggleMyList`() = runBlocking {
        signIn()
        val favStarted = CompletableDeferred<Unit>()
        val favGate = CompletableDeferred<Unit>()
        val issueStarted = CompletableDeferred<Unit>()
        val issueGate = CompletableDeferred<Unit>()
        val cancelStarted = CompletableDeferred<Unit>()
        val cancelGate = CompletableDeferred<Unit>()
        seerr["getMovieDetails"] = {
            SeerrMovieDetailsDto(
                id = MOVIE_TMDB_ID,
                title = "Dual Tier",
                mediaInfo = SeerrMediaInfoDto(
                    id = 99,
                    tmdbId = MOVIE_TMDB_ID,
                    status = AvailabilityTier.PENDING.code,
                    status4k = AvailabilityTier.PENDING.code,
                    requests = listOf(
                        SeerrRequestSummaryDto(id = 71, status = 1, is4k = false),
                        SeerrRequestSummaryDto(id = 72, status = 1, is4k = true)
                    )
                )
            )
        }
        jellyfin["getItemDetails"] = { libraryMovie() }
        jellyfin["addFavorite"] = {
            favStarted.complete(Unit)
            runBlocking { favGate.await() }
            Unit
        }
        seerr["createIssue"] = {
            issueStarted.complete(Unit)
            runBlocking { issueGate.await() }
            Unit
        }
        seerr["deleteRequest"] = {
            cancelStarted.complete(Unit)
            runBlocking { cancelGate.await() }
            Unit
        }

        open(MediaType.MOVIE, tmdbId = MOVIE_TMDB_ID, jellyfinId = MOVIE_JF_ID)
        awaitState { it.item != null }

        viewModel.toggleMyList()
        withTimeout(TIMEOUT_MS) { favStarted.await() }
        viewModel.toggleMyList()
        favGate.complete(Unit)
        awaitState { it.feedbackBanner == strings.detailsAddedToMyList }
        assertEquals(1, jellyfin.callsTo("addFavorite").size)

        viewModel.submitIssue(SeerrIssueType.AUDIO, "No sound")
        withTimeout(TIMEOUT_MS) { issueStarted.await() }
        viewModel.submitIssue(SeerrIssueType.AUDIO, "No sound")
        issueGate.complete(Unit)
        awaitState { it.feedbackBanner == strings.detailsIssueReported }
        assertEquals(1, seerr.callsTo("createIssue").size)

        viewModel.cancelRequest(71)
        withTimeout(TIMEOUT_MS) { cancelStarted.await() }
        viewModel.cancelRequest(71)
        cancelGate.complete(Unit)
        val afterHdCancel = awaitState { it.item?.hdRequestId == null && it.item?.uhdRequestId == 72 }
        assertEquals(1, seerr.callsTo("deleteRequest").size)
        // 4K tier is still pending, so the UHD request remains tracked on the item.
        assertEquals(AvailabilityTier.PENDING, afterHdCancel.item?.uhdStatus)
    }

    @Test
    fun `requestAllMissingInCollection checks canRequest4k when is4k is true`() = runBlocking {
        signIn()
        seerr["getMovieDetails"] = {
            SeerrMovieDetailsDto(
                id = MOVIE_TMDB_ID,
                title = "Saga Part 1",
                collection = SeerrBelongsToCollectionDto(id = 10, name = "Test Saga")
            )
        }
        seerr["getCollectionDetails"] = {
            SeerrCollectionDetailsDto(
                id = 10,
                name = "Test Saga",
                parts = listOf(
                    // Already has HD (playable) but NOT 4K -> eligible for 4K batch request!
                    SeerrMediaResultDto(
                        id = 101,
                        mediaType = "movie",
                        title = "Part 1",
                        mediaInfo = SeerrMediaInfoDto(
                            status = AvailabilityTier.AVAILABLE.code,
                            status4k = AvailabilityTier.UNKNOWN.code
                        )
                    ),
                    // Already has 4K -> NOT eligible for 4K batch request.
                    SeerrMediaResultDto(
                        id = 102,
                        mediaType = "movie",
                        title = "Part 2",
                        mediaInfo = SeerrMediaInfoDto(
                            status = AvailabilityTier.AVAILABLE.code,
                            status4k = AvailabilityTier.AVAILABLE.code
                        )
                    )
                )
            )
        }
        seerr["createRequest"] = { SeerrRequestSummaryDto(id = 88, status = 1, is4k = true) }

        open(MediaType.MOVIE, tmdbId = MOVIE_TMDB_ID)
        awaitState { it.collectionSaga != null }

        viewModel.requestAllMissingInCollection(is4k = true)
        val done = awaitState { it.feedbackBanner == strings.requestedMissingOne }

        assertFalse(done.feedbackIsError)
        val created = seerr.callsTo("createRequest").single().single() as SeerrCreateRequestBody
        assertEquals(101, created.mediaId)
        assertTrue(created.is4k)
        assertEquals(AvailabilityTier.PENDING, done.collectionSaga!!.items.first().uhdStatus)
    }

    @Test
    fun `DetailsFocusMemory Saver resets initialFocusDone when no episode is tracked`() {
        val memory = DetailsFocusMemory().apply {
            initialFocusDone = true
            section = DetailsSection.CAST
            lastPlayedEpisodeId = null
        }
        val saved = with(DetailsFocusMemory.Saver) {
            androidx.compose.runtime.saveable.SaverScope { true }.save(memory)
        }
        assertNotNull(saved)
        val restored = DetailsFocusMemory.Saver.restore(saved!!)!!
        assertFalse(restored.initialFocusDone)
        assertEquals(DetailsSection.CAST, restored.section)
        assertNull(restored.lastPlayedEpisodeId)

        val episodeMemory = DetailsFocusMemory().apply {
            initialFocusDone = true
            lastPlayedEpisodeId = "ep-1"
        }
        val savedEp = with(DetailsFocusMemory.Saver) {
            androidx.compose.runtime.saveable.SaverScope { true }.save(episodeMemory)
        }!!
        val restoredEp = DetailsFocusMemory.Saver.restore(savedEp)!!
        assertTrue(restoredEp.initialFocusDone)
        assertEquals("ep-1", restoredEp.lastPlayedEpisodeId)
    }

    private suspend fun signIn() {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL)
        prefs.upsertAndActivateProfile(
            UserProfile(
                id = "viewer",
                name = "Viewer",
                jellyfinUserId = JF_USER_ID,
                jellyfinToken = "placeholder"
            )
        )
    }

    private fun open(mediaType: MediaType, tmdbId: Int? = null, jellyfinId: String? = null) {
        val jfApi = jellyfin.api<JellyfinApi>()
        val seerrApi = seerr.api<SeerrApi>()
        val route = mapOf(
            "tmdbId" to (tmdbId?.toString() ?: "0"),
            "jellyfinId" to (jellyfinId ?: "none"),
            "mediaType" to mediaType.name
        )
        viewModel = DetailsViewModel(
            savedStateHandle = SavedStateHandle(route),
            authRepository = AuthRepository(prefs, jfApi, seerrApi),
            catalogRepository = UnifiedCatalogRepository(jfApi, seerrApi, prefs),
            playbackManager = JellyfinPlaybackManager(jfApi, prefs),
            sessionPreferences = prefs,
            iptvRepository = iptvWithoutAccount(),
            mediaHttpClient = OkHttpClient()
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

    private fun libraryMovie(resumeTicks: Long = 0L) = JellyfinItemDto(
        id = MOVIE_JF_ID,
        name = "Test Movie",
        type = "Movie",
        canDelete = true,
        userData = JellyfinUserDataDto(playbackPositionTicks = resumeTicks)
    )

    private suspend fun awaitState(predicate: (DetailsUiState) -> Boolean): DetailsUiState =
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
                else -> error("Unexpected $name.${method.name} call")
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val JELLYFIN_URL = "http://192.168.1.50:8096"
        const val SEERR_URL = "http://192.168.1.50:5055"
        const val JF_USER_ID = "jf-viewer"
        const val MOVIE_TMDB_ID = 603
        const val MOVIE_JF_ID = "movie-1"
    }
}
