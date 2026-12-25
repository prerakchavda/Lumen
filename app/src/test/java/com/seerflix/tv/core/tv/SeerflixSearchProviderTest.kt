package com.seerflix.tv.core.tv

import android.app.SearchManager
import android.content.ContentProvider
import android.database.Cursor
import android.net.Uri
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Lumen's titles in the Android TV system search. */
class SeerflixSearchProviderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var app: FakeTvApp
    private lateinit var provider: SeerflixSearchProvider

    @Before
    fun setUp() {
        app = FakeTvApp(tempFolder.newFile("session.preferences_pb"))
        provider = SeerflixSearchProvider()
        // attachInfo() needs a running system; the provider only reads its context.
        ContentProvider::class.java.getDeclaredField("mContext").apply { isAccessible = true }.set(provider, app)
        app.jellyfin.on("searchItems") {
            JellyfinItemsResponse(
                items = listOf(
                    JellyfinItemDto(id = "m1", name = "Pilot Fish", type = "Movie", productionYear = 1998),
                    JellyfinItemDto(id = "s1", name = "Pilots", type = "Series"),
                    JellyfinItemDto(id = "e1", name = "Pilot", type = "Episode", seriesName = "Lost", seriesId = "s2")
                )
            )
        }
    }

    @Test
    fun `movies, series and episodes are each labelled as what they are`() {
        signIn(UserProfile("u1", "Alex", "u1", "token"))
        val strings = stringsForLanguage("en")

        val labels = query().texts(SearchManager.SUGGEST_COLUMN_TEXT_2).map { it.substringBefore(" • ") }

        assertEquals(listOf(strings.commonMovie, strings.commonTvSeries, strings.detailsTabEpisodes), labels)
    }

    @Test
    fun `labels follow the profile's language`() {
        signIn(UserProfile("u1", "Alex", "u1", "token", uiLanguage = "de"))

        val labels = query().texts(SearchManager.SUGGEST_COLUMN_TEXT_2)

        assertTrue(labels.last().startsWith(stringsForLanguage("de").detailsTabEpisodes))
        MediaType.entries.forEach { type ->
            assertTrue(SeerflixSearchProvider.mediaTypeLabel(type, stringsForLanguage("de")).isNotBlank())
        }
    }

    @Test
    fun `results open the title in Lumen`() {
        signIn(UserProfile("u1", "Alex", "u1", "token"))

        assertEquals(
            listOf("m1/MOVIE", "s1/SERIES", "e1/EPISODE").map { "seerflix://details/0/$it" },
            query().texts(SearchManager.SUGGEST_COLUMN_INTENT_DATA)
        )
    }

    @Test
    fun `a PIN-locked profile's titles are not searchable`() {
        signIn(UserProfile("u1", "Alex", "u1", "token", pinHash = SessionPreferences.hashPin("4821")))

        assertEquals(0, query().count)
        assertTrue(app.jellyfin.callsTo("searchItems").isEmpty())
    }

    private fun signIn(profile: UserProfile) = runBlocking {
        app.prefs.saveServerUrls(jellyfinUrl = "http://192.168.1.50:8096", seerrUrl = "")
        app.prefs.upsertAndActivateProfile(profile)
    }

    private fun query(): Cursor =
        provider.query(Uri.parse("content://${SeerflixSearchProvider.AUTHORITY}/x"), null, null, arrayOf("pilot"), null)

    private fun Cursor.texts(column: String): List<String> {
        val index = getColumnIndex(column)
        return generateSequence { if (moveToNext()) getString(index) else null }.toList()
    }
}
