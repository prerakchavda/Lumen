package com.seerflix.tv.core.network

import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class UnreadableProfilesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }

    @After
    fun tearDown() {
        SecretCipher.keyOverrideForTesting = null
    }

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(KEY_BITS) }.generateKey()

    private fun profile(id: String) =
        UserProfile(id = id, name = id, jellyfinUserId = "jf-$id", jellyfinToken = "token-$id")

    @Test
    fun `profiles that cannot be decrypted are left alone instead of being overwritten`() = runBlocking {
        val file = File(tempFolder.root, "unreadable.preferences_pb")
        val key = newKey()
        SecretCipher.keyOverrideForTesting = key
        val prefs = SessionPreferences(file, json)
        prefs.upsertAndActivateProfile(profile("parent").copy(pinHash = SessionPreferences.hashPin("1234")))
        prefs.upsertAndActivateProfile(profile("kid").copy(kidsMode = true))

        // The Keystore key is unavailable: the stored list reads as empty.
        SecretCipher.keyOverrideForTesting = newKey()
        assertTrue(prefs.profilesFlow.first().isEmpty())
        // Signing in now must not replace the stored list with just the new profile.
        assertThrows(ProfilesUnreadableException::class.java) {
            runBlocking { prefs.upsertAndActivateProfile(profile("newcomer")) }
        }

        SecretCipher.keyOverrideForTesting = key
        val restored = prefs.profilesFlow.first()
        assertEquals(listOf("parent", "kid"), restored.map { it.id })
        assertTrue(restored.first().hasPin)
        assertTrue(restored.last().kidsMode)
    }

    private companion object {
        const val KEY_BITS = 256
    }
}
