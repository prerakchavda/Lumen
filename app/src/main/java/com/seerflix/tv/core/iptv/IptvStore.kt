package com.seerflix.tv.core.iptv

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.seerflix.tv.core.network.SecretCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.iptvDataStore: DataStore<Preferences> by preferencesDataStore(name = "lumen_iptv")

/**
 * Device-level IPTV settings: the Xtream login (password encrypted with the app's Keystore key),
 * favourites, recently watched channels and movie / episode resume points.
 */
internal class IptvStore(context: Context) {
    private val dataStore = context.applicationContext.iptvDataStore
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class StoredAccount(val serverUrl: String, val username: String, val password: String, val userAgent: String = "")

    private object Keys {
        val ACCOUNT = stringPreferencesKey("account")
        val FAVORITES = stringPreferencesKey("favorites")
        val RECENT_CHANNELS = stringPreferencesKey("recent_channels")
        val RESUME = stringPreferencesKey("resume")
        val HIDE_ADULT = stringPreferencesKey("hide_adult")
    }

    val account: Flow<IptvAccount?> = dataStore.data.map { prefs ->
        prefs[Keys.ACCOUNT]?.let { raw ->
            runCatching { json.decodeFromString(StoredAccount.serializer(), raw) }.getOrNull()?.let {
                val password = SecretCipher.decrypt(it.password)
                if (password.isEmpty()) null else IptvAccount(it.serverUrl, it.username, password, it.userAgent)
            }
        }
    }

    suspend fun setAccount(account: IptvAccount?) {
        dataStore.edit { prefs ->
            if (account == null) {
                prefs.remove(Keys.ACCOUNT)
                // Another provider has other ids: its favourites / resume points would be wrong.
                prefs.remove(Keys.FAVORITES)
                prefs.remove(Keys.RECENT_CHANNELS)
                prefs.remove(Keys.RESUME)
            } else {
                prefs[Keys.ACCOUNT] = json.encodeToString(
                    StoredAccount.serializer(),
                    StoredAccount(account.serverUrl, account.username, SecretCipher.encrypt(account.password), account.userAgent)
                )
            }
        }
    }

    val favorites: Flow<Set<String>> = dataStore.data.map { prefs -> decodeStrings(prefs[Keys.FAVORITES]).toSet() }

    suspend fun toggleFavorite(key: String) {
        dataStore.edit { prefs ->
            val current = decodeStrings(prefs[Keys.FAVORITES])
            val next = if (key in current) current - key else current + key
            prefs[Keys.FAVORITES] = json.encodeToString(ListSerializer(String.serializer()), next)
        }
    }

    val recentChannels: Flow<List<Long>> = dataStore.data.map { prefs ->
        decodeStrings(prefs[Keys.RECENT_CHANNELS]).mapNotNull { it.toLongOrNull() }
    }

    suspend fun markChannelWatched(streamId: Long) {
        dataStore.edit { prefs ->
            val current = decodeStrings(prefs[Keys.RECENT_CHANNELS])
            val next = (listOf(streamId.toString()) + current.filter { it != streamId.toString() }).take(MAX_RECENT_CHANNELS)
            prefs[Keys.RECENT_CHANNELS] = json.encodeToString(ListSerializer(String.serializer()), next)
        }
    }

    val resume: Flow<List<IptvResumeEntry>> = dataStore.data.map { prefs ->
        prefs[Keys.RESUME]?.let { raw ->
            runCatching { json.decodeFromString(ListSerializer(IptvResumeEntry.serializer()), raw) }.getOrNull()
        }.orEmpty().sortedByDescending { it.updatedAtMs }
    }

    /** Saves (or, once nearly finished, clears) a resume point. */
    suspend fun saveResume(entry: IptvResumeEntry) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.RESUME]?.let { raw ->
                runCatching { json.decodeFromString(ListSerializer(IptvResumeEntry.serializer()), raw) }.getOrNull()
            }.orEmpty().filter { it.key != entry.key }
            val finished = entry.durationMs > 0 && entry.positionMs >= entry.durationMs * WATCHED_FRACTION
            val tooEarly = entry.positionMs < MIN_RESUME_MS
            val next = if (finished || tooEarly) current else listOf(entry) + current
            prefs[Keys.RESUME] = json.encodeToString(
                ListSerializer(IptvResumeEntry.serializer()),
                next.sortedByDescending { it.updatedAtMs }.take(MAX_RESUME)
            )
        }
    }

    suspend fun removeResume(key: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.RESUME]?.let { raw ->
                runCatching { json.decodeFromString(ListSerializer(IptvResumeEntry.serializer()), raw) }.getOrNull()
            }.orEmpty()
            prefs[Keys.RESUME] = json.encodeToString(ListSerializer(IptvResumeEntry.serializer()), current.filter { it.key != key })
        }
    }

    val hideAdult: Flow<Boolean> = dataStore.data.map { prefs -> prefs[Keys.HIDE_ADULT] != "false" }

    suspend fun setHideAdult(hide: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.HIDE_ADULT] = hide.toString() }
    }

    private fun decodeStrings(raw: String?): List<String> =
        raw?.let { runCatching { json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() }.orEmpty()

    companion object {
        const val MAX_RECENT_CHANNELS = 20
        const val MAX_RESUME = 40
        const val MIN_RESUME_MS = 60_000L
        const val WATCHED_FRACTION = 0.92
    }
}
