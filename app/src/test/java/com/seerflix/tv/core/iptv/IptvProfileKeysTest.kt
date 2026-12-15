package com.seerflix.tv.core.iptv

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IptvProfileKeysTest {
    private val first = IptvProfileKeys("a")
    private val second = IptvProfileKeys("a/b")
    private val legacy = stringPreferencesKey("resume")

    @Test fun allFourCollectionsAreIndependent() {
        val prefs = mutablePreferencesOf()
        prefs[first.favorites] = "star"
        prefs[first.recents] = "live"
        prefs[first.history] = "history"
        prefs[first.resume] = "progress"
        assertNull(prefs[second.favorites])
        assertNull(prefs[second.recents])
        assertNull(prefs[second.history])
        assertNull(prefs[second.resume])
        assertEquals(4, prefs.asMap().size)
    }

    @Test fun migrationMovesLegacyDataExactlyOnce() {
        val prefs = mutablePreferencesOf(legacy to "progress")
        IptvProfileKeys.migrate(prefs, "a")
        IptvProfileKeys.migrate(prefs, "a/b")
        assertEquals("progress", prefs[first.resume])
        assertNull(prefs[legacy])
        assertNull(prefs[second.resume])
    }

    @Test fun ambiguousDataIsNeverAdoptedAfterAProfileIsRemoved() {
        val prefs = mutablePreferencesOf(legacy to "shared")
        IptvProfileKeys.migrate(prefs, null)
        IptvProfileKeys.migrate(prefs, "a")
        assertEquals("shared", prefs[legacy])
        assertNull(prefs[first.resume])
    }

    @Test fun switchingProvidersClearsEveryProfileAndPreservesSettings() {
        val setting = stringPreferencesKey("preview")
        val prefs = mutablePreferencesOf(
            legacy to "old",
            first.resume to "movie",
            second.history to "show",
            setting to "true"
        )
        IptvProfileKeys.clearProvider(prefs)
        assertEquals(1, prefs.asMap().size)
        assertEquals("true", prefs[setting])
    }
}
