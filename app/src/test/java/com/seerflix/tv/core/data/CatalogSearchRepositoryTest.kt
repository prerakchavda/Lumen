package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.ContentRatingLimit
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrDiscoverPageDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrPersonCreditsDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

class CatalogSearchRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val jellyfin = FakeApi("JellyfinApi")
    private val seerr = FakeApi("SeerrApi")
    private lateinit var prefs: SessionPreferences
    private lateinit var repository: CatalogSearchRepository

    @Before
    fun setUp() {
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
        val jfApi = jellyfin.create<JellyfinApi>()
        val seerrApi = seerr.create<SeerrApi>()
        val library = JellyfinLibraryIndexRepository(
            jellyfinApi = jfApi,
            prefs = prefs,
            indexStore = null,
            servers = null,
            indexScope = kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
            )
        )
        val gateway = JellyfinCatalogGateway(jfApi, servers = null) { library.links }
        val mapper = CatalogItemMapper(prefs, servers = null, library = library)
        repository = CatalogSearchRepository(jfApi, seerrApi, prefs, servers = null, gateway, library, mapper)
    }

    @Test
    fun `syntheticJellyfinPersonId is always negative and handles Int MIN_VALUE and zero hashCode`() {
        // "polygenelubricants" has String.hashCode() == Int.MIN_VALUE; "" has hashCode() == 0.
        assertEquals(Int.MIN_VALUE, "polygenelubricants".hashCode())
        assertEquals(0, "".hashCode())

        val minValId = CatalogSearchRepository.syntheticJellyfinPersonId("polygenelubricants")
        val zeroHashId = CatalogSearchRepository.syntheticJellyfinPersonId("")
        val normalId = CatalogSearchRepository.syntheticJellyfinPersonId("jf-person-42")

        assertTrue(minValId < 0)
        assertNotEquals(Int.MIN_VALUE, minValId)
        assertTrue(zeroHashId < 0)
        assertTrue(normalId < 0)
        assertEquals(normalId, CatalogSearchRepository.syntheticJellyfinPersonId("jf-person-42"))
    }

    @Test
    fun `searchUnifiedWithPeople merges Seerr and Jellyfin extras and deduplicates by mediaType and tmdbId`() =
        runBlocking {
            prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL)
            seerr["search"] = {
                SeerrDiscoverPageDto(
                    results = listOf(
                        SeerrMediaResultDto(id = 100, mediaType = "movie", title = "Matrix"),
                        SeerrMediaResultDto(id = 200, mediaType = "person", name = "Keanu Reeves")
                    )
                )
            }
            jellyfin["searchItems"] = {
                JellyfinItemsResponse(
                    items = listOf(
                        JellyfinItemDto(
                            id = "jf-matrix",
                            name = "Matrix",
                            type = "Movie",
                            providerIds = mapOf("Tmdb" to "100")
                        ),
                        JellyfinItemDto(
                            id = "jf-home-video",
                            name = "Matrix Making Of",
                            type = "Movie"
                        )
                    )
                )
            }

            val (items, people) = repository.searchUnifiedWithPeople(USER_ID, "Matrix")

            assertEquals(listOf("Matrix", "Matrix Making Of"), items.map { it.title })
            assertEquals(1, people.size)
            assertEquals(200, people.single().id)
            assertEquals("Keanu Reeves", people.single().name)
            assertNull(people.single().jellyfinPersonId)
        }

    @Test
    fun `searchUnifiedWithPeople falls back to Jellyfin persons with negative synthetic IDs`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = "")
        jellyfin["getPersons"] = {
            JellyfinItemsResponse(
                items = listOf(
                    JellyfinItemDto(id = "polygenelubricants", name = "Jane Doe", type = "Actor"),
                    JellyfinItemDto(id = "duplicate-name", name = "jane doe", type = "Actor"),
                    JellyfinItemDto(id = "jf-p2", name = "John Smith", type = "Person")
                )
            )
        }

        val (_, people) = repository.searchUnifiedWithPeople(USER_ID, "Jane")

        assertEquals(2, people.size)
        assertTrue(people.all { it.id < 0 && it.id != Int.MIN_VALUE })
        assertEquals(listOf("polygenelubricants", "jf-p2"), people.map { it.jellyfinPersonId })
        assertEquals(listOf("Actor", null), people.map { it.department })
        assertEquals(0, seerr.calls.size)
    }

    @Test
    fun `searchUnifiedWithPeople applies profile parental rating filter`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = "")
        jellyfin["searchItems"] = {
            JellyfinItemsResponse(
                items = listOf(
                    JellyfinItemDto(id = "pg-1", name = "Family Film", type = "Movie", officialRating = "PG"),
                    JellyfinItemDto(id = "r-1", name = "Adult Film", type = "Movie", officialRating = "R")
                )
            )
        }
        val restricted = UserProfile(
            id = "kid",
            name = "Kid",
            jellyfinUserId = USER_ID,
            jellyfinToken = "token",
            maxContentRating = ContentRatingLimit.PG
        )

        val (items, _) = repository.searchUnifiedWithPeople(USER_ID, "Film", activeProfile = restricted)

        assertEquals(listOf("Family Film"), items.map { it.title })
    }

    @Test
    fun `loadPersonCredits prefers Seerr TMDB credits when personId is positive`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL)
        seerr["getPersonCredits"] = {
            SeerrPersonCreditsDto(
                id = 77,
                cast = listOf(
                    SeerrMediaResultDto(id = 10, mediaType = "movie", title = "Star Movie"),
                    SeerrMediaResultDto(id = 10, mediaType = "movie", title = "Star Movie")
                ),
                crew = listOf(
                    SeerrMediaResultDto(id = 20, mediaType = "tv", name = "Star Show")
                )
            )
        }

        val items = repository.loadPersonCredits(USER_ID, personId = 77, personName = "Actor")

        assertEquals(listOf("Star Movie", "Star Show"), items.map { it.title })
        assertEquals(listOf(MediaType.MOVIE, MediaType.SERIES), items.map { it.mediaType })
        assertEquals(0, jellyfin.callsTo("getPersons").size)
    }

    @Test
    fun `loadPersonCredits avoids duplicate getPersons network calls when exact name is absent`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = "")
        jellyfin["getPersons"] = {
            JellyfinItemsResponse(
                items = listOf(JellyfinItemDto(id = "jf-person-1", name = "Christopher Nolan Jr.", type = "Person"))
            )
        }
        jellyfin["getItemsByPerson"] = {
            JellyfinItemsResponse(
                items = listOf(JellyfinItemDto(id = "jf-movie-1", name = "Inception", type = "Movie"))
            )
        }

        val items = repository.loadPersonCredits(USER_ID, personId = null, personName = "Christopher Nolan")

        assertEquals(listOf("Inception"), items.map { it.title })
        // Regression: fallback to first candidate must reuse the limit=5 result without a second network call.
        assertEquals(1, jellyfin.callsTo("getPersons").size)
    }

    @Test
    fun `searchUnified returns empty for blank query without calling APIs`() = runBlocking {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL)

        val items = repository.searchUnified(USER_ID, "   ")

        assertTrue(items.isEmpty())
        assertEquals(0, seerr.calls.size)
        assertEquals(0, jellyfin.calls.size)
    }

    private class FakeApi(private val name: String) {
        private val answers = ConcurrentHashMap<String, (List<Any?>) -> Any?>()
        val calls = CopyOnWriteArrayList<Pair<String, List<Any?>>>()

        operator fun set(method: String, answer: (List<Any?>) -> Any?) {
            answers[method] = answer
        }

        fun callsTo(method: String): List<List<Any?>> = calls.filter { it.first == method }.map { it.second }

        inline fun <reified T : Any> create(): T = Proxy.newProxyInstance(
            T::class.java.classLoader,
            arrayOf(T::class.java)
        ) { _, method, args ->
            val arguments = args.orEmpty().dropLast(1)
            calls += method.name to arguments
            val answer = answers[method.name]
            if (answer != null) answer(arguments) else defaultAnswer(method)
        } as T

        private fun defaultAnswer(method: Method): Any {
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
        const val JELLYFIN_URL = "http://192.168.1.50:8096"
        const val SEERR_URL = "http://192.168.1.50:5055"
        const val USER_ID = "jf-user-1"
    }
}
