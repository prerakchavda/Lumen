package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.scopedTo
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Proxy

class LibraryIndexTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `merged series copies retain both lookup identities and never match a movie`() {
        val movie = JellyfinItemDto(id = "movie", name = "Movie", type = "Movie", providerIds = mapOf("Tmdb" to "42"))
        val series =
            JellyfinItemDto(id = "series", name = "Series", type = "Series", providerIds = mapOf("tmdb" to "42"))
        val extra = series.copy(id = "remote").scopedTo("friend")
        val merged = CrossServerMerge.mergeLibrary(listOf(listOf(movie, series), listOf(extra)))
        val index = LibraryIndex("u", merged.items, 0L, true, merged.links)
        assertEquals("movie", index.movies[42]?.id)
        assertEquals("series", index.series[42]?.id)
        assertEquals(42, index.seriesTmdbByJellyfinId[extra.id])
        assertEquals("series", index.seriesById[extra.id]?.id)
    }

    @Test
    fun `failed profile switch never retains another user's owned title lookup`() = runTest {
        val prefs = SessionPreferences(
            testFile = tempFolder.newFile("index.preferences_pb"),
            json = Json { ignoreUnknownKeys = true }
        )
        val api = Proxy.newProxyInstance(
            JellyfinApi::class.java.classLoader,
            arrayOf(JellyfinApi::class.java)
        ) { _, method, args ->
            check(method.name == "getLibraryItems")
            check(args[0] == "adult") { "new profile's library unavailable" }
            JellyfinItemsResponse(
                items = listOf(
                    JellyfinItemDto(
                        id = "adult-only",
                        name = "Restricted",
                        type = "Movie",
                        officialRating = "R",
                        providerIds = mapOf("Tmdb" to "123")
                    )
                )
            )
        } as JellyfinApi
        val repo = JellyfinLibraryIndexRepository(api, prefs, null, null, backgroundScope)
        repo.ensureLibraryIndex("adult", IndexPolicy.FORCE)
        assertEquals("adult-only", repo.findJellyfinIdForTmdb(123, MediaType.MOVIE))
        repo.ensureLibraryIndex("child", IndexPolicy.FORCE)
        assertNull(repo.findJellyfinIdForTmdb(123, MediaType.MOVIE))
        assertFalse(repo.itemsById.containsKey("adult-only"))
        val child =
            UserProfile(id = "child", name = "Child", jellyfinUserId = "child", jellyfinToken = "t", kidsMode = true)
        assertFalse(repo.isLibraryTitleAllowed("adult-only", child))
    }
}
