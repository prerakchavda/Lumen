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
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.JellyfinUserDataDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrArrServerDto
import com.seerflix.tv.core.network.SeerrCreateRequestBody
import com.seerflix.tv.core.network.SeerrDiscoverPageDto
import com.seerflix.tv.core.network.SeerrEpisodeDto
import com.seerflix.tv.core.network.SeerrMediaInfoDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SeerrReleaseCountryDto
import com.seerflix.tv.core.network.SeerrReleaseDateDto
import com.seerflix.tv.core.network.SeerrReleasesDto
import com.seerflix.tv.core.network.SeerrRequestSummaryDto
import com.seerflix.tv.core.network.SeerrSeasonDetailDto
import com.seerflix.tv.core.network.SeerrTvDetailsDto
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.QueueEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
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

/**
 * The Details page decides what a viewer can do with a title (play, request, mark watched, add to
 * My List), so it is exercised with the real catalog repository, playback manager and preferences
 * store; only the two HTTP APIs are faked.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DetailsViewModelTest {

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

    private lateinit var prefs: SessionPreferences
    private lateinit var viewModel: DetailsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
    }

    @After
    fun tearDown() = runBlocking {
        // Stops the 15 s status polling a pending request starts.
        if (::viewModel.isInitialized) {
            viewModel.onScreenHidden()
            viewModel.viewModelScope.cancel()
        }
        iptvOwner.cancelAndJoin()
        Dispatchers.resetMain()
    }

    @Test
    fun `a movie that is not in the library opens as requestable with its recommendations`() = runBlocking {
        signIn()
        seerr["getMovieDetails"] = { seerrMovie() }
        seerr["getMovieRecommendations"] = {
            SeerrDiscoverPageDto(
                results = listOf(
                    SeerrMediaResultDto(id = REC_TMDB_ID, title = "Sequel"),
                    SeerrMediaResultDto(id = REC_TMDB_ID, title = "Sequel"),
                    SeerrMediaResultDto(id = REC_TMDB_ID + 1, title = "Spin-off")
                )
            )
        }

        open(MediaType.MOVIE, tmdbId = MOVIE_TMDB_ID)
        val state = awaitState { it.item != null && it.recommendations.isNotEmpty() }

        val item = state.item!!
        assertEquals("The Heist", item.title)
        assertEquals(MediaType.MOVIE, item.mediaType)
        assertFalse(item.isPlayable)
        assertTrue(item.canRequestHd)
        assertTrue(state.isSeerrConfigured)
        assertFalse(state.isRefining)
        assertNull(state.errorMessage)
        // A repeated recommendation would crash the row, whose keys are item ids.
        assertEquals(listOf("Sequel", "Spin-off"), state.recommendations.map { it.title })
    }

    @Test
    fun `a library movie opens playable with its resume point, and requesting needs Seerr`() = runBlocking {
        signIn(seerrUrl = "")
        jellyfin["getItemDetails"] = {
            libraryMovie(userData = JellyfinUserDataDto(playbackPositionTicks = RESUME_TICKS))
        }

        open(MediaType.MOVIE, jellyfinId = MOVIE_JF_ID)
        val state = awaitState { it.item != null }

        val item = state.item!!
        assertEquals("The Heist", item.title)
        assertTrue(item.isPlayable)
        assertEquals(RESUME_TICKS, item.resumePositionTicks)
        assertFalse(state.isSeerrConfigured)
        assertEquals(0, seerr.calls.size)

        viewModel.openRequestModal()

        assertFalse(viewModel.uiState.value.showRequestModal)
        assertEquals(strings.requestNeedsSeerr, viewModel.uiState.value.feedbackBanner)
    }

    @Test
    fun `a series opens on its first season and switching season swaps the episode list`() = runBlocking {
        signIn()
        stubSeries()

        open(MediaType.SERIES, tmdbId = SERIES_TMDB_ID, jellyfinId = SERIES_JF_ID)
        val opened = awaitState { it.item != null && !it.episodesLoading && it.episodes.isNotEmpty() }

        val item = opened.item!!
        assertEquals("The Lighthouse Keepers", item.title)
        assertEquals(listOf(1, 2), item.seasons.map { it.seasonNumber })
        assertEquals(1, opened.selectedSeasonNumber)
        assertEquals(listOf("Arrival", "The Storm"), opened.episodes.map { it.name })
        // Episode 2 is known to Seerr but not on the server yet.
        assertEquals(listOf(true, false), opened.episodes.map { it.isAvailableInJellyfin })

        viewModel.selectSeason(item.seasons.last())
        val switched = awaitState { it.selectedSeasonNumber == 2 && !it.episodesLoading }

        assertEquals(listOf("Homecoming"), switched.episodes.map { it.name })
        assertEquals(seasonSelectionKey(item.seasons.last()), switched.selectedSeasonKey)
        assertEquals(item.seasons.last(), switched.selectedSeasonIn(item.seasons))
    }

    @Test
    fun `a failed load shows the error and Retry recovers`() = runBlocking {
        signIn()
        seerr["getMovieDetails"] = { error("connection refused") }

        open(MediaType.MOVIE, tmdbId = MOVIE_TMDB_ID)
        val failed = awaitState { !it.isLoading }

        assertNull(failed.item)
        assertEquals("connection refused", failed.errorMessage)
        assertFalse(failed.isBlockedByParentalControls)

        seerr["getMovieDetails"] = { seerrMovie() }
        viewModel.loadAll()
        val recovered = awaitState { it.item != null }

        assertNull(recovered.errorMessage)
        assertEquals("The Heist", recovered.item?.title)
    }

    @Test
    fun `nothing is loaded when no profile is signed in`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL)

        open(MediaType.MOVIE, tmdbId = MOVIE_TMDB_ID)
        val state = awaitState { !it.isLoading }

        assertNull(state.item)
        assertEquals(strings.commonNoActiveProfile, state.errorMessage)
        assertEquals(0, seerr.calls.size)
        assertEquals(0, jellyfin.calls.size)
    }

    @Test
    fun `a Kids profile is refused a title above its rating`() = runBlocking {
        signIn(seerrUrl = "", kidsMode = true)
        jellyfin["getItemDetails"] = { libraryMovie(officialRating = "R") }

        open(MediaType.MOVIE, jellyfinId = MOVIE_JF_ID)
        val state = awaitState { !it.isLoading }

        assertNull(state.item)
        assertTrue(state.isBlockedByParentalControls)
        assertEquals(strings.detailsBlockedForProfile, state.errorMessage)
    }

    @Test
    fun `a Kids profile cannot request titles`() = runBlocking {
        signIn(kidsMode = true)
        seerr["getMovieDetails"] = { seerrMovie(certification = "G") }

        open(MediaType.MOVIE, tmdbId = MOVIE_TMDB_ID)
        val state = awaitState { it.item != null }
        assertTrue(state.isRestrictedProfile)
        assertFalse(state.canSubmitRequests)

        viewModel.openRequestModal()
        assertFalse(viewModel.uiState.value.showRequestModal)
        assertEquals(strings.requestsLockedKids, viewModel.uiState.value.feedbackBanner)

        viewModel.submitRequest(requestHd = true, request4k = false, seasons = null)
        assertEquals(strings.requestsLockedKids, viewModel.uiState.value.feedbackBanner)
        assertEquals(0, seerr.callsTo("createRequest").size)
    }

    @Test
    fun `adding a library title to My List favourites it on the server`() = runBlocking {
        signIn(seerrUrl = "")
        jellyfin["getItemDetails"] = { libraryMovie() }
        open(MediaType.MOVIE, jellyfinId = MOVIE_JF_ID)
        assertFalse(awaitState { it.item != null }.item!!.isInMyList)

        viewModel.toggleMyList()
        val added = awaitState { it.feedbackBanner == strings.detailsAddedToMyList }

        assertTrue(added.item!!.isInMyList)
        assertEquals(listOf<Any?>(JF_USER_ID, MOVIE_JF_ID), jellyfin.callsTo("addFavorite").single())

        // The server refuses the removal: the title stays in My List and the viewer is told why.
        jellyfin["removeFavorite"] = { error("server offline") }
        viewModel.toggleMyList()
        val failed = awaitState { it.feedbackBanner == strings.myListUpdateFailed.format("server offline") }

        assertTrue(failed.item!!.isInMyList)
    }

    @Test
    fun `marking a series watched ticks its available episodes and clears their progress`() = runBlocking {
        signIn()
        stubSeries()
        open(MediaType.SERIES, tmdbId = SERIES_TMDB_ID, jellyfinId = SERIES_JF_ID)
        val opened = awaitState { it.item != null && !it.episodesLoading && it.episodes.isNotEmpty() }
        assertEquals(RESUME_TICKS, opened.episodes.first().resumePositionTicks)

        viewModel.toggleWatched()
        val watched = awaitState { it.feedbackBanner == strings.detailsMarkedWatched }

        assertTrue(watched.item!!.isWatched)
        assertEquals(listOf<Any?>(JF_USER_ID, SERIES_JF_ID), jellyfin.callsTo("markPlayed").single())
        val (onServer, missing) = watched.episodes
        assertTrue(onServer.isWatched)
        assertEquals(0L, onServer.resumePositionTicks)
        // An episode that is not on the server cannot have been watched.
        assertFalse(missing.isWatched)
    }

    @Test
    fun `marking one episode watched leaves the series and the other episodes alone`() = runBlocking {
        signIn()
        stubSeries()
        open(MediaType.SERIES, tmdbId = SERIES_TMDB_ID, jellyfinId = SERIES_JF_ID)
        val opened = awaitState { it.item != null && !it.episodesLoading && it.episodes.isNotEmpty() }
        val (onServer, missing) = opened.episodes

        // The menu never opens for an episode that cannot be played.
        viewModel.openEpisodeMenu(missing)
        assertNull(viewModel.uiState.value.episodeMenuTarget)
        viewModel.toggleEpisodeWatched(missing)

        viewModel.openEpisodeMenu(onServer)
        assertEquals(onServer.id, viewModel.uiState.value.episodeMenuTarget?.id)
        viewModel.toggleEpisodeWatched(onServer)
        val state = awaitState { it.episodes.first().isWatched }

        assertNull(state.episodeMenuTarget)
        assertFalse(state.episodes.last().isWatched)
        assertFalse(state.item!!.isWatched)
        assertEquals(listOf<Any?>(JF_USER_ID, onServer.id), jellyfin.callsTo("markPlayed").single())
    }

    @Test
    fun `a sent request closes the dialog, confirms it and shows the title as pending`() = runBlocking {
        signIn()
        var requested = false
        seerr["getMovieDetails"] = { seerrMovie(pendingRequest = requested) }
        seerr["getRadarrServers"] = { listOf(SeerrArrServerDto(id = ARR_SERVER_ID, name = "Radarr", isDefault = true)) }
        seerr["createRequest"] = {
            requested = true
            SeerrRequestSummaryDto(id = REQUEST_ID, status = 1)
        }
        open(MediaType.MOVIE, tmdbId = MOVIE_TMDB_ID)
        awaitState { it.item != null }

        viewModel.openRequestModal()
        val dialog = awaitState { it.showRequestModal && it.arrServers.isNotEmpty() && !it.arrServersLoading }
        assertEquals(listOf("Radarr"), dialog.arrServers.map { it.name })

        viewModel.submitRequest(requestHd = true, request4k = false, seasons = null, hdServerId = ARR_SERVER_ID)
        val sent = awaitState {
            it.feedbackBanner == strings.detailsRequestSent && it.item?.hdStatus == AvailabilityTier.PENDING
        }

        assertFalse(sent.showRequestModal)
        assertFalse(sent.isSubmittingRequest)
        assertFalse(sent.feedbackIsError)
        assertEquals(REQUEST_ID, sent.item?.hdRequestId)
        val body = seerr.callsTo("createRequest").single().single() as SeerrCreateRequestBody
        assertEquals("movie", body.mediaType)
        assertEquals(MOVIE_TMDB_ID, body.mediaId)
        assertFalse(body.is4k)
        assertEquals(ARR_SERVER_ID, body.serverId)
    }

    @Test
    fun `a rejected request reports the reason and leaves the title requestable`() = runBlocking {
        signIn()
        seerr["getMovieDetails"] = { seerrMovie() }
        seerr["createRequest"] = { error("quota exceeded") }
        open(MediaType.MOVIE, tmdbId = MOVIE_TMDB_ID)
        awaitState { it.item != null }
        viewModel.openRequestModal()

        // Asking for neither quality is not a request.
        viewModel.submitRequest(requestHd = false, request4k = false, seasons = null)
        assertTrue(viewModel.uiState.value.showRequestModal)

        viewModel.submitRequest(requestHd = true, request4k = true, seasons = null)
        val failed = awaitState { it.feedbackIsError }

        assertEquals(strings.requestFailed.format("quota exceeded"), failed.feedbackBanner)
        assertFalse(failed.showRequestModal)
        assertFalse(failed.isSubmittingRequest)
        assertTrue(failed.item!!.canRequestHd)
        val qualities = seerr.callsTo("createRequest").map { (it.single() as SeerrCreateRequestBody).is4k }
        assertEquals(listOf(false, true), qualities)
    }

    @Test
    fun `cancelling a pending request makes the title requestable again`() = runBlocking {
        signIn()
        seerr["getMovieDetails"] = { seerrMovie(pendingRequest = true) }
        open(MediaType.MOVIE, tmdbId = MOVIE_TMDB_ID)
        val pending = awaitState { it.item != null }
        assertEquals(AvailabilityTier.PENDING, pending.item?.hdStatus)
        assertEquals(REQUEST_ID, pending.item?.hdRequestId)

        viewModel.cancelRequest(REQUEST_ID)
        val cancelled = awaitState { it.feedbackBanner == strings.detailsRequestCancelled }

        assertNull(cancelled.item?.hdRequestId)
        assertEquals(AvailabilityTier.UNKNOWN, cancelled.item?.hdStatus)
        assertTrue(cancelled.item!!.canRequestHd)
        assertFalse(cancelled.feedbackIsError)
        assertEquals(listOf<Any?>(REQUEST_ID), seerr.callsTo("deleteRequest").single())
    }

    @Test
    fun `Shuffle queues every regular episode and skips specials`() = runBlocking {
        signIn()
        stubSeries()
        jellyfin["getEpisodesLite"] = {
            JellyfinItemsResponse(
                items = listOf(
                    episode("special", "Behind the Scenes", season = 0, number = 1),
                    episode("s1e1", "Arrival", season = 1, number = 1),
                    episode("s2e1", "Homecoming", season = 2, number = 1)
                )
            )
        }
        open(MediaType.SERIES, tmdbId = SERIES_TMDB_ID, jellyfinId = SERIES_JF_ID)
        awaitState { it.item != null }
        val queued = CompletableDeferred<List<QueueEntry>>()

        viewModel.shuffleSeries { queued.complete(it) }
        val queue = withTimeout(TIMEOUT_MS) { queued.await() }

        assertEquals(listOf("s1e1", "s2e1"), queue.map { it.itemId })
        assertEquals(
            listOf(
                strings.episodeCodeTitle.format(1, 1, "Arrival"),
                strings.episodeCodeTitle.format(2, 1, "Homecoming")
            ),
            queue.map { it.title }
        )
    }

    @Test
    fun `Shuffle with nothing to play says so instead of opening the player`() = runBlocking {
        signIn()
        stubSeries()
        open(MediaType.SERIES, tmdbId = SERIES_TMDB_ID, jellyfinId = SERIES_JF_ID)
        awaitState { it.item != null }
        var opened = 0

        viewModel.shuffleSeries { opened++ }
        val state = awaitState { it.feedbackIsError }

        assertEquals(strings.playerErrorNoEpisodes.format("The Lighthouse Keepers"), state.feedbackBanner)
        assertEquals(0, opened)
        // Without an IPTV copy of the title there is nothing to hand to the IPTV player either.
        assertFalse(viewModel.prepareIptvMovie(fromStart = true))
    }

    private suspend fun signIn(seerrUrl: String = SEERR_URL, kidsMode: Boolean = false) {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = seerrUrl)
        prefs.upsertAndActivateProfile(
            UserProfile(
                id = "viewer",
                name = "Viewer",
                jellyfinUserId = JF_USER_ID,
                jellyfinToken = "placeholder",
                kidsMode = kidsMode
            )
        )
    }

    /** Opens the page the way navigation does: route arguments in, loading starts at once. */
    private fun open(mediaType: MediaType, tmdbId: Int? = null, jellyfinId: String? = null) {
        val jellyfinApi = jellyfin.api<JellyfinApi>()
        val seerrApi = seerr.api<SeerrApi>()
        val route = mapOf(
            "tmdbId" to (tmdbId?.toString() ?: "0"),
            "jellyfinId" to (jellyfinId ?: "none"),
            "mediaType" to mediaType.name
        )
        viewModel = DetailsViewModel(
            savedStateHandle = SavedStateHandle(route),
            authRepository = AuthRepository(prefs, jellyfinApi, seerrApi),
            catalogRepository = UnifiedCatalogRepository(jellyfinApi, seerrApi, prefs),
            playbackManager = JellyfinPlaybackManager(jellyfinApi, prefs),
            sessionPreferences = prefs,
            iptvRepository = iptvWithoutAccount(),
            mediaHttpClient = OkHttpClient()
        )
    }

    /** No IPTV provider is signed in, so the page never looks for an IPTV copy. */
    private fun iptvWithoutAccount(): IptvRepository {
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(iptvOwner + Dispatchers.IO)) {
            tempFolder.root.resolve("iptv.preferences_pb")
        }
        return IptvRepository(
            XtreamClient(OkHttpClient()),
            IptvStore(store),
            IptvDiskCache(tempFolder.newFolder("iptv"), XtreamClient.LENIENT_JSON)
        )
    }

    private suspend fun awaitState(predicate: (DetailsUiState) -> Boolean): DetailsUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    private fun seerrMovie(pendingRequest: Boolean = false, certification: String? = null) = SeerrMovieDetailsDto(
        id = MOVIE_TMDB_ID,
        title = "The Heist",
        releaseDate = "1999-03-31",
        releases = certification?.let {
            SeerrReleasesDto(
                listOf(SeerrReleaseCountryDto(releaseDates = listOf(SeerrReleaseDateDto(certification = it))))
            )
        },
        mediaInfo = if (pendingRequest) {
            SeerrMediaInfoDto(
                tmdbId = MOVIE_TMDB_ID,
                status = AvailabilityTier.PENDING.code,
                requests = listOf(SeerrRequestSummaryDto(id = REQUEST_ID, status = 1))
            )
        } else {
            null
        }
    )

    private fun libraryMovie(officialRating: String? = null, userData: JellyfinUserDataDto? = null) =
        JellyfinItemDto(
            id = MOVIE_JF_ID,
            name = "The Heist",
            type = "Movie",
            officialRating = officialRating,
            userData = userData
        )

    private fun episode(id: String, name: String, season: Int, number: Int, resumeTicks: Long = 0L) =
        JellyfinItemDto(
            id = id,
            name = name,
            type = "Episode",
            seriesId = SERIES_JF_ID,
            parentIndexNumber = season,
            indexNumber = number,
            userData = JellyfinUserDataDto(playbackPositionTicks = resumeTicks)
        )

    /** Two seasons; season 1 has one episode on the server and one that only Seerr knows about. */
    private fun stubSeries() {
        val libraryEpisodes = mapOf(
            1 to listOf(episode("s1e1", "Arrival", season = 1, number = 1, resumeTicks = RESUME_TICKS)),
            2 to listOf(episode("s2e1", "Homecoming", season = 2, number = 1))
        )
        jellyfin["getItemDetails"] = {
            JellyfinItemDto(
                id = SERIES_JF_ID,
                name = "The Lighthouse Keepers",
                type = "Series",
                providerIds = mapOf("Tmdb" to SERIES_TMDB_ID.toString())
            )
        }
        jellyfin["getSeasons"] = {
            JellyfinItemsResponse(
                items = listOf(1, 2).map { JellyfinItemDto(id = "season-$it", name = "Season $it", indexNumber = it) }
            )
        }
        jellyfin["getEpisodes"] = { args ->
            val season = (args[2] as String).removePrefix("season-").toInt()
            JellyfinItemsResponse(items = libraryEpisodes.getValue(season))
        }
        jellyfin["getEpisodesBySeasonNumber"] = { args ->
            JellyfinItemsResponse(items = libraryEpisodes.getValue(args[2] as Int))
        }
        seerr["getTvDetails"] = {
            SeerrTvDetailsDto(
                id = SERIES_TMDB_ID,
                name = "The Lighthouse Keepers",
                firstAirDate = "2015-01-10",
                seasons = listOf(1, 2).map { SeerrSeasonDetailDto(seasonNumber = it, name = "Season $it") }
            )
        }
        seerr["getTvSeasonDetails"] = { args ->
            val season = args[1] as Int
            val names = if (season == 1) listOf("Arrival", "The Storm") else listOf("Homecoming")
            SeerrSeasonDetailDto(
                seasonNumber = season,
                episodes = names.mapIndexed { i, name ->
                    SeerrEpisodeDto(episodeNumber = i + 1, seasonNumber = season, name = name)
                }
            )
        }
    }

    /**
     * One faked HTTP API. Stubbed calls answer with the given block; any other call answers like an
     * empty server (no items, nothing to do) when that is possible and fails otherwise, which the
     * repository treats as that request failing.
     */
    private class FakeServer(private val name: String) {
        private val answers = ConcurrentHashMap<String, (List<Any?>) -> Any?>()
        val calls = CopyOnWriteArrayList<Pair<String, List<Any?>>>()

        operator fun set(method: String, answer: (List<Any?>) -> Any?) {
            answers[method] = answer
        }

        /** The arguments of every call made to [method], in order. */
        fun callsTo(method: String): List<List<Any?>> = calls.filter { it.first == method }.map { it.second }

        inline fun <reified T : Any> api(): T = Proxy.newProxyInstance(
            T::class.java.classLoader,
            arrayOf(T::class.java)
        ) { _, method, args ->
            // The last argument of a suspend function is its continuation.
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
        const val SERIES_TMDB_ID = 1399
        const val SERIES_JF_ID = "series-1"
        const val REC_TMDB_ID = 700
        const val REQUEST_ID = 77
        const val ARR_SERVER_ID = 3
        const val RESUME_TICKS = 6_000_000_000L
    }
}
