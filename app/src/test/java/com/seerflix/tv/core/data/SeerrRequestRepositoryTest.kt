package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrArrServerDto
import com.seerflix.tv.core.network.SeerrCreateIssueBody
import com.seerflix.tv.core.network.SeerrCreateRequestBody
import com.seerflix.tv.core.network.SeerrIssueCommentDto
import com.seerflix.tv.core.network.SeerrIssueDto
import com.seerflix.tv.core.network.SeerrIssuesPageDto
import com.seerflix.tv.core.network.SeerrMediaInfoDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SeerrRequestSummaryDto
import com.seerflix.tv.core.network.SeerrRequestsPageDto
import com.seerflix.tv.core.network.SeerrSeasonDetailDto
import com.seerflix.tv.core.network.SeerrTvDetailsDto
import com.seerflix.tv.core.network.SeerrUserDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.util.concurrent.atomic.AtomicInteger

class SeerrRequestRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val seerr = FakeSeerrApi()
    private val invalidations = AtomicInteger(0)
    private lateinit var prefs: SessionPreferences
    private lateinit var repository: SeerrRequestRepository

    @Before
    fun setUp() {
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
        repository = SeerrRequestRepository(seerr.create(), prefs) { invalidations.incrementAndGet() }
    }

    @Test
    fun `has4kServerConfigured caches per server and invalidates when Seerr server changes`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL_A)
        var movieHas4k = true
        seerr["getRadarrServers"] = { listOf(SeerrArrServerDto(id = 1, name = "Radarr", is4k = movieHas4k)) }
        seerr["getSonarrServers"] = { listOf(SeerrArrServerDto(id = 2, name = "Sonarr", is4k = false)) }

        assertTrue(repository.has4kServerConfigured(MediaType.MOVIE))
        assertTrue(repository.has4kServerConfigured(MediaType.MOVIE))
        assertFalse(repository.has4kServerConfigured(MediaType.SERIES))
        assertEquals(1, seerr.callsTo("getRadarrServers").size)
        assertEquals(1, seerr.callsTo("getSonarrServers").size)

        // Switching to a different Seerr server must immediately invalidate the 4K capability cache.
        movieHas4k = false
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL_B)

        assertFalse(repository.has4kServerConfigured(MediaType.MOVIE))
        assertEquals(2, seerr.callsTo("getRadarrServers").size)
    }

    @Test
    fun `loadSeerrIssues populates requestTitleCache for repeat polls and loadRequestsHub`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL_A)
        seerr["getIssues"] = {
            SeerrIssuesPageDto(
                results = listOf(
                    SeerrIssueDto(
                        id = 11,
                        issueType = SeerrIssueType.AUDIO.code,
                        status = 1,
                        createdBy = SeerrUserDto(id = 1, displayName = "Alice", jellyfinUsername = "alice"),
                        media = SeerrMediaInfoDto(tmdbId = 603, mediaType = "movie"),
                        comments = listOf(SeerrIssueCommentDto(message = "Audio out of sync"))
                    )
                )
            )
        }
        seerr["getMovieDetails"] = {
            SeerrMovieDetailsDto(
                id = 603,
                title = "The Matrix",
                posterPath = "/matrix.jpg",
                releaseDate = "1999-03-31"
            )
        }
        seerr["getRequests"] = {
            SeerrRequestsPageDto(
                results = listOf(
                    SeerrRequestSummaryDto(
                        id = 91,
                        status = 1,
                        media = SeerrMediaInfoDto(
                            tmdbId = 603,
                            mediaType = "movie",
                            status = AvailabilityTier.PENDING.code
                        )
                    )
                )
            )
        }

        val firstIssues = repository.loadSeerrIssues().getOrThrow()
        val secondIssues = repository.loadSeerrIssues().getOrThrow()
        val requests = repository.loadRequestsHub().getOrThrow()

        assertEquals("The Matrix", firstIssues.single().title)
        assertEquals("The Matrix", secondIssues.single().title)
        assertEquals("The Matrix", requests.single().title)
        // Populating requestTitleCache in loadSeerrIssues prevents duplicate detail lookups.
        assertEquals(1, seerr.callsTo("getMovieDetails").size)
    }

    @Test
    fun `submitRequest resolves TV seasons when omitted and invalidates details cache`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL_A)
        seerr["getTvDetails"] = {
            SeerrTvDetailsDto(
                id = 1399,
                name = "Show",
                seasons = listOf(
                    SeerrSeasonDetailDto(seasonNumber = 0),
                    SeerrSeasonDetailDto(seasonNumber = 1),
                    SeerrSeasonDetailDto(seasonNumber = 2)
                )
            )
        }
        seerr["createRequest"] = { SeerrRequestSummaryDto(id = 44, status = 1) }

        val result = repository.submitRequest(tmdbId = 1399, mediaType = MediaType.SERIES, is4k = false)

        assertTrue(result.isSuccess)
        assertEquals(1, invalidations.get())
        val body = seerr.callsTo("createRequest").single().single() as SeerrCreateRequestBody
        assertEquals(listOf(1, 2), body.seasons)
        assertEquals("tv", body.mediaType)
    }

    @Test
    fun `approve decline cancel and issue mutations enforce Seerr configuration and invalidate cache`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = "")
        assertTrue(repository.submitRequest(1, MediaType.MOVIE, is4k = false).isFailure)
        assertTrue(repository.approveRequest(1).isFailure)
        assertTrue(repository.declineRequest(1).isFailure)
        assertTrue(repository.cancelRequest(1).isFailure)
        assertTrue(repository.resolveSeerrIssue(1).isFailure)
        assertTrue(repository.reopenSeerrIssue(1).isFailure)

        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL_A)
        seerr["getMovieDetails"] = {
            SeerrMovieDetailsDto(id = 603, title = "The Matrix", mediaInfo = SeerrMediaInfoDto(id = 55))
        }
        seerr["approveRequest"] = { SeerrRequestSummaryDto(id = 10, status = 2) }
        seerr["declineRequest"] = { SeerrRequestSummaryDto(id = 11, status = 3) }
        seerr["resolveIssue"] = { SeerrIssueDto(id = 20, status = 2) }
        seerr["reopenIssue"] = { SeerrIssueDto(id = 20, status = 1) }
        assertTrue(repository.approveRequest(10).isSuccess)
        assertTrue(repository.declineRequest(11).isSuccess)
        assertTrue(repository.cancelRequest(12).isSuccess)
        assertTrue(repository.reportIssue(603, MediaType.MOVIE, SeerrIssueType.VIDEO, "").isSuccess)
        assertTrue(repository.resolveSeerrIssue(20).isSuccess)
        assertTrue(repository.reopenSeerrIssue(20).isSuccess)

        assertEquals(3, invalidations.get())
        val issueBody = seerr.callsTo("createIssue").single().single() as SeerrCreateIssueBody
        assertEquals(55, issueBody.mediaId)
        assertEquals(SeerrIssueType.VIDEO.label, issueBody.message)
    }

    @Test
    fun `loadActiveDownloadCount ignores declined requests and counts pending or processing`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL_A)
        seerr["getRequests"] = {
            SeerrRequestsPageDto(
                results = listOf(
                    SeerrRequestSummaryDto(
                        id = 1,
                        status = 1,
                        media = SeerrMediaInfoDto(status = AvailabilityTier.PENDING.code)
                    ),
                    SeerrRequestSummaryDto(
                        id = 2,
                        status = 2,
                        is4k = true,
                        media = SeerrMediaInfoDto(status4k = AvailabilityTier.PROCESSING.code)
                    ),
                    SeerrRequestSummaryDto(
                        id = 3,
                        status = 3,
                        media = SeerrMediaInfoDto(status = AvailabilityTier.PENDING.code)
                    ),
                    SeerrRequestSummaryDto(
                        id = 4,
                        status = 2,
                        media = SeerrMediaInfoDto(status = AvailabilityTier.AVAILABLE.code)
                    )
                )
            )
        }

        assertEquals(2, repository.loadActiveDownloadCount())
        val statuses = repository.loadRequestStatuses().getOrThrow()
        assertEquals(4, statuses.size)
        assertEquals(AvailabilityTier.PROCESSING, statuses[1].mediaStatus)
    }

    private class FakeSeerrApi {
        private val answers = ConcurrentHashMap<String, (List<Any?>) -> Any?>()
        val calls = CopyOnWriteArrayList<Pair<String, List<Any?>>>()

        operator fun set(method: String, answer: (List<Any?>) -> Any?) {
            answers[method] = answer
        }

        fun callsTo(method: String): List<List<Any?>> = calls.filter { it.first == method }.map { it.second }

        fun create(): SeerrApi = Proxy.newProxyInstance(
            SeerrApi::class.java.classLoader,
            arrayOf(SeerrApi::class.java)
        ) { _, method, args ->
            val arguments = args.orEmpty().dropLast(1)
            calls += method.name to arguments
            val answer = answers[method.name]
            if (answer != null) answer(arguments) else defaultAnswer(method)
        } as SeerrApi

        private fun defaultAnswer(method: Method): Any {
            val continuation = method.genericParameterTypes.last() as ParameterizedType
            val declared = continuation.actualTypeArguments.first()
            val result = (declared as? WildcardType)?.lowerBounds?.firstOrNull() ?: declared
            return when ((result as? ParameterizedType)?.rawType ?: result) {
                Unit::class.java -> Unit
                List::class.java -> emptyList<Any>()
                else -> error("Unexpected SeerrApi.${method.name} call")
            }
        }
    }

    private companion object {
        const val JELLYFIN_URL = "http://192.168.1.50:8096"
        const val SEERR_URL_A = "http://192.168.1.50:5055"
        const val SEERR_URL_B = "http://192.168.1.99:5055"
    }
}
