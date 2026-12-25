package com.seerflix.tv.core.iptv

import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrDiscoverPageDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SeerrTvDetailsDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger

class IptvMetadataRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private lateinit var prefs: SessionPreferences
    private val searchCalls = AtomicInteger()
    private val movieDetailCalls = mutableMapOf<Int, Int>()
    private val tvDetailCalls = AtomicInteger()

    private var onSearch: suspend (String) -> SeerrDiscoverPageDto = { SeerrDiscoverPageDto() }
    private var onMovieDetails: suspend (Int) -> SeerrMovieDetailsDto = { id ->
        SeerrMovieDetailsDto(id = id, title = "Movie $id", posterPath = "/poster-$id.jpg")
    }
    private var onTvDetails: suspend (Int) -> SeerrTvDetailsDto = { id ->
        SeerrTvDetailsDto(id = id, name = "Show $id", posterPath = "/show-$id.jpg")
    }

    private lateinit var repository: IptvMetadataRepository

    @Before
    fun setUp() = runBlocking {
        prefs = SessionPreferences(tmp.newFile("session.preferences_pb"), json)
        prefs.saveServerUrls(jellyfinUrl = "http://jellyfin.test", seerrUrl = "http://seerr.test")
        repository = IptvMetadataRepository(fakeSeerr(), prefs)
    }

    @Test
    fun `clear resets search, movie, tv, and poster caches`() = runBlocking {
        onSearch = {
            SeerrDiscoverPageDto(
                results = listOf(
                    SeerrMediaResultDto(id = 10, mediaType = "movie", title = "Matrix", releaseDate = "1999-03-31")
                )
            )
        }
        val movie = IptvMovie(1, "Matrix (1999)", null, "1", null, "mp4", null)
        val series = IptvSeries(2, "Dark", null, "2", null, null, "2017-12-01", null, null, null, tmdbId = 70)

        assertNotNull(repository.posterFor(movie))
        assertNotNull(repository.posterFor(series))
        assertNotNull(repository.cachedPoster("movie:1"))
        assertNotNull(repository.cachedPoster("series:2"))
        assertEquals(1, searchCalls.get())
        assertEquals(1, movieDetailCalls[10])
        assertEquals(1, tvDetailCalls.get())

        repository.clear()

        assertNull(repository.cachedPoster("movie:1"))
        assertNull(repository.cachedPoster("series:2"))
        assertNotNull(repository.posterFor(movie))
        assertNotNull(repository.posterFor(series))
        assertEquals(2, searchCalls.get())
        assertEquals(2, movieDetailCalls[10])
        assertEquals(2, tvDetailCalls.get())
    }

    @Test
    fun `transient errors are not cached as null and succeed on retry`() = runBlocking {
        val movie = IptvMovie(5, "Inception (2010)", null, "1", null, "mp4", null, tmdbId = 27)
        var fail = true
        onMovieDetails = { id ->
            if (fail) throw IOException("network timeout")
            SeerrMovieDetailsDto(id = id, title = "Inception", posterPath = "/inception.jpg")
        }

        assertNull(repository.posterFor(movie))
        assertNull(repository.cachedPoster("movie:5"))

        fail = false
        val url = repository.posterFor(movie)
        assertTrue(url?.endsWith("/inception.jpg") == true)
        assertEquals(url, repository.cachedPoster("movie:5"))
        assertEquals(2, movieDetailCalls[27])
    }

    @Test
    fun `genuine misses and HTTP 404 responses are cached until clear`() = runBlocking {
        val missingMovie = IptvMovie(9, "Unknown Film (2020)", null, "1", null, "mp4", null)
        val notFoundMovie = IptvMovie(10, "Removed Film", null, "1", null, "mp4", null, tmdbId = 404)
        val noPosterMovie = IptvMovie(11, "No Poster", null, "1", null, "mp4", null, tmdbId = 99)

        onSearch = { SeerrDiscoverPageDto(results = emptyList()) }
        onMovieDetails = { id ->
            if (id == 404) {
                throw HttpException(
                    Response.error<String>(404, "not found".toResponseBody("text/plain".toMediaType()))
                )
            }
            SeerrMovieDetailsDto(id = id, title = "No Poster", posterPath = null)
        }

        assertNull(repository.posterFor(missingMovie))
        assertNull(repository.posterFor(missingMovie))
        assertEquals(1, searchCalls.get())

        assertNull(repository.posterFor(notFoundMovie))
        assertNull(repository.posterFor(notFoundMovie))
        assertEquals(1, movieDetailCalls[404])

        assertNull(repository.posterFor(noPosterMovie))
        assertNull(repository.posterFor(noPosterMovie))
        assertEquals(1, movieDetailCalls[99])

        repository.clear()
        assertNull(repository.posterFor(notFoundMovie))
        assertEquals(2, movieDetailCalls[404])
    }

    @Test
    fun `in-flight poster fetch does not repopulate cache after clear`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        onMovieDetails = { id ->
            started.complete(Unit)
            release.await()
            SeerrMovieDetailsDto(id = id, title = "Slow", posterPath = "/slow.jpg")
        }
        val movie = IptvMovie(42, "Slow Movie", null, "1", null, "mp4", null, tmdbId = 420)
        val job = async(kotlinx.coroutines.Dispatchers.IO) { repository.posterFor(movie) }
        started.await()
        repository.clear()
        release.complete(Unit)
        assertTrue(job.await()?.endsWith("/slow.jpg") == true)
        assertNull(repository.cachedPoster("movie:42"))
    }

    @Test
    fun `tv cache is bounded and evicts oldest entry`() = runBlocking {
        for (id in 1..TV_EVICTION_COUNT) {
            val detail = IptvSeriesDetail(
                series = IptvSeries(id.toLong(), "S$id", null, "1", null, null, null, null, null, null, tmdbId = id),
                cast = null,
                director = null,
                episodesBySeason = emptyMap()
            )
            repository.enrich(detail)
        }
        val callsBefore = tvDetailCalls.get()
        // Entry 1 should have been evicted after 129 distinct shows (capacity = 128).
        val oldest = IptvSeriesDetail(
            series = IptvSeries(1L, "S1", null, "1", null, null, null, null, null, null, tmdbId = 1),
            cast = null,
            director = null,
            episodesBySeason = emptyMap()
        )
        repository.enrich(oldest)
        assertEquals(callsBefore + 1, tvDetailCalls.get())
    }

    private fun fakeSeerr(): SeerrApi = Proxy.newProxyInstance(
        SeerrApi::class.java.classLoader,
        arrayOf(SeerrApi::class.java)
    ) { _, method, args ->
        when (method.name) {
            "search" -> {
                searchCalls.incrementAndGet()
                // Suspends inside Proxy only when calling through suspend handler helper.
                runBlocking { onSearch(args[0] as String) }
            }
            "getMovieDetails" -> {
                val id = args[0] as Int
                movieDetailCalls[id] = (movieDetailCalls[id] ?: 0) + 1
                runBlocking { onMovieDetails(id) }
            }
            "getTvDetails" -> {
                val id = args[0] as Int
                tvDetailCalls.incrementAndGet()
                runBlocking { onTvDetails(id) }
            }
            "getTvSeasonDetails" -> error("Unexpected season details call")
            "toString" -> "FakeSeerrApi"
            else -> error("Unexpected SeerrApi.${method.name}")
        }
    } as SeerrApi

    private companion object {
        const val TV_EVICTION_COUNT = 129
    }
}
