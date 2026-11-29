package com.seerflix.tv.core.network

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UserProfile
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPreferencesTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun `normalizeUrl trims whitespace and trailing slashes`() {
        assertEquals("http://192.168.1.50:8096", SessionPreferences.normalizeUrl("  http://192.168.1.50:8096/  "))
        assertEquals("https://seerr.example.com", SessionPreferences.normalizeUrl("https://seerr.example.com///"))
    }

    @Test
    fun `normalizeUrl prepends http when scheme missing`() {
        assertEquals("http://192.168.1.50:5055", SessionPreferences.normalizeUrl("192.168.1.50:5055/"))
    }

    @Test
    fun `normalizeUrl treats an auto-capitalised scheme as a scheme`() {
        assertEquals("https://jf.example.com", SessionPreferences.normalizeUrl("Https://jf.example.com/"))
        assertEquals("http://192.168.1.50:8096", SessionPreferences.normalizeUrl("HTTP://192.168.1.50:8096"))
    }

    @Test
    fun `shared Json encodes default-valued request fields and omits nulls`() {
        val appJson = NetworkModule.provideJson()
        assertEquals(
            """{"PlaybackPositionTicks":0}""",
            appJson.encodeToString(JellyfinUpdateUserDataRequest.serializer(), JellyfinUpdateUserDataRequest(0L))
        )
        val body = appJson.encodeToString(
            SeerrCreateRequestBody.serializer(),
            SeerrCreateRequestBody(mediaType = "movie", mediaId = 1)
        )
        assertTrue(body.contains("\"is4k\":false"))
        assertFalse(body.contains("null"))
        val profile = appJson.encodeToString(JellyfinDeviceProfileDto.serializer(), JellyfinDeviceProfileDto())
        assertTrue(profile.contains("DirectPlayProfiles"))
    }

    @Test
    fun `normalizeUrl returns empty string when blank`() {
        assertEquals("", SessionPreferences.normalizeUrl("   "))
    }

    @Test
    fun `hashPin is deterministic SHA-256 hex and verifyPin checks match`() {
        val hash1 = SessionPreferences.hashPin("1234")
        val hash2 = SessionPreferences.hashPin("1234")
        val otherHash = SessionPreferences.hashPin("9999")

        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
        assertNotEquals(hash1, otherHash)

        assertTrue(SessionPreferences.verifyPin(hash1, "1234"))
        assertFalse(SessionPreferences.verifyPin(hash1, "4321"))
        assertTrue(SessionPreferences.verifyPin(null, "anything"))
        assertTrue(SessionPreferences.verifyPin("", "0000"))
    }

    @Test
    fun `reminderKey distinguishes media type and tmdb id`() {
        assertEquals("MOVIE_693134", SessionPreferences.reminderKey(693134, MediaType.MOVIE))
        assertEquals("SERIES_95396", SessionPreferences.reminderKey(95396, MediaType.SERIES))
    }

    @Test
    fun `profile JSON saved with a removed uiPreset still loads`() {
        val savedJson = """
            {
              "id": "u1",
              "name": "Prerak",
              "jellyfinUserId": "jf1",
              "jellyfinToken": "tok1",
              "avatarColorHex": 15010068,
              "uiPreset": "APPLE_TV"
            }
        """.trimIndent()

        val decoded = json.decodeFromString<UserProfile>(savedJson)
        assertEquals("u1", decoded.id)
        assertEquals("tok1", decoded.jellyfinToken)
    }
}
