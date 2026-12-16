package com.seerflix.tv.core.iptv

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IptvPersonalStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun withStore(test: suspend (IptvStore) -> Unit) = runBlocking {
        val owner = SupervisorJob()
        try {
            val prefs = PreferenceDataStoreFactory.create(scope = CoroutineScope(owner + Dispatchers.IO)) {
                folder.root.resolve("iptv.preferences_pb")
            }
            // Only account presence matters for the progress writer.
            prefs.edit { it[stringPreferencesKey("account")] = "{}" }
            test(IptvStore(prefs))
        } finally {
            owner.cancelAndJoin()
        }
    }

    private val movie = IptvResumeEntry(
        key = "movies:42",
        kind = "MOVIES",
        id = 42,
        title = "Feature",
        positionMs = 75_000,
        durationMs = 300_000,
        updatedAtMs = 100
    )

    @Test fun sameTitleCanBeCompleteForOneViewerAndInProgressForAnother() = withStore { store ->
        val a = store.Personal(IptvProfileKeys("a")).bindWriter()
        val b = store.Personal(IptvProfileKeys("b")).bindWriter()
        a.saveResume(movie, null, null)
        b.saveResume(movie, null, true)
        a.toggleFavorite(movie.key)
        b.markChannelWatched(4)
        assertEquals(listOf(movie), a.resume.first())
        assertTrue(a.history.first().isEmpty())
        assertTrue(b.resume.first().isEmpty())
        assertEquals(listOf(movie), b.history.first())
        assertEquals(setOf(movie.key), a.favorites.first())
        assertTrue(b.favorites.first().isEmpty())
        assertTrue(a.recentChannels.first().isEmpty())
        assertEquals(listOf(4L), b.recentChannels.first())
    }

    @Test fun queuedWritesCannotCrossProviderSwitch() = runBlocking {
        val owner = SupervisorJob()
        try {
            val prefs = PreferenceDataStoreFactory.create(scope = CoroutineScope(owner + Dispatchers.IO)) {
                folder.root.resolve("provider.preferences_pb")
            }
            val account = stringPreferencesKey("account")
            prefs.edit { it[account] = "A" }
            val store = IptvStore(prefs)
            val viewer = store.Personal(IptvProfileKeys("viewer"))
            val old = viewer.bindWriter()
            store.setAccount(null)
            prefs.edit { it[account] = "B" }
            val current = viewer.bindWriter()
            current.saveResume(movie, null, null)
            old.removeResume(movie.key)
            old.toggleFavorite(movie.key)
            old.markChannelWatched(4)
            old.saveResume(movie, null, true)
            assertEquals(listOf(movie), current.resume.first())
            assertTrue(current.history.first().isEmpty())
            assertTrue(current.recentChannels.first().isEmpty())
            assertTrue(current.favorites.first().isEmpty())
        } finally {
            owner.cancelAndJoin()
        }
    }

    @Test fun lateSaveAfterSignOutCannotRecreateHistory() = withStore { store ->
        val a = store.Personal(IptvProfileKeys("a")).bindWriter()
        val b = store.Personal(IptvProfileKeys("b")).bindWriter()
        a.saveResume(movie, null, true)
        b.toggleFavorite(movie.key)
        store.setAccount(null)
        a.saveResume(movie, null, null)
        b.markChannelWatched(4)
        assertTrue(a.resume.first().isEmpty())
        assertTrue(a.history.first().isEmpty())
        assertTrue(b.favorites.first().isEmpty())
        assertTrue(b.recentChannels.first().isEmpty())
    }
}
