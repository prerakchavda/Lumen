package com.seerflix.tv.core.network

import com.seerflix.tv.core.data.BackupRepository
import com.seerflix.tv.core.model.CatchupMode
import com.seerflix.tv.core.model.LiveChannelGroup
import com.seerflix.tv.core.model.LiveTvLayout
import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun `backup leaves sign-ins out and restore keeps this TV's`() = runTest {
        val source = SessionPreferences(File(tempFolder.root, "source.preferences_pb"), json)
        source.upsertAndActivateProfile(
            UserProfile(
                "1", "Alice", "jf1", "secret_token",
                seerrCookie = "cookie",
                pinHash = "hash",
                autoSkipIntro = true,
                liveTvLayout = LiveTvLayout(customGroups = listOf(LiveChannelGroup("g", "Sport", listOf("c1"))))
            )
        )
        source.updateLiveTvSettings { it.copy(catchupMode = CatchupMode.CUSTOM, catchupTemplate = "?utc={utc}", catchupDays = 3) }
        val backup = source.exportBackup()
        assertFalse(backup.contains("secret_token"))
        assertFalse(backup.contains("cookie"))
        assertFalse(backup.contains("\"hash\""))

        val target = SessionPreferences(File(tempFolder.root, "target.preferences_pb"), json)
        target.upsertAndActivateProfile(UserProfile("9", "alice", "jf1", "new_token", pinHash = "tv_pin"))
        target.upsertAndActivateProfile(UserProfile("8", "Bob", "jf2", "bob_token"))
        assertEquals(1, target.importBackup(backup))

        val alice = target.profilesFlow.first().single { it.id == "9" }
        assertEquals("new_token", alice.jellyfinToken)
        assertEquals("tv_pin", alice.pinHash)
        assertNull(alice.seerrCookie)
        assertTrue(alice.autoSkipIntro)
        assertEquals("Sport", alice.liveTvLayout.customGroups.single().name)
        val bob = target.profilesFlow.first().single { it.id == "8" }
        assertFalse(bob.autoSkipIntro)
        val live = target.liveTvSettings()
        assertEquals(CatchupMode.CUSTOM, live.catchupMode)
        assertEquals(3, live.catchupDays)
    }

    @Test(expected = Exception::class)
    fun `restore rejects a file that is not a backup`() = runTest {
        val prefs = SessionPreferences(File(tempFolder.root, "bad.preferences_pb"), json)
        prefs.importBackup("""{"profiles":[]}""")
    }

    @Test
    fun `server copy survives packing`() {
        val text = "{\"format\":\"lumen-backup\",\"x\":\"" + "é".repeat(20_000) + "\"}"
        assertEquals(text, BackupRepository.unpack(BackupRepository.pack(text)))
    }
}
