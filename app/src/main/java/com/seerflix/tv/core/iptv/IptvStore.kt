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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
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
        val HISTORY = stringPreferencesKey("watched_history")
        val RESUME = stringPreferencesKey("resume")
        val HIDE_ADULT = stringPreferencesKey("hide_adult")
        val HIDDEN_CATEGORIES = stringPreferencesKey("hidden_categories")
        val PINNED_CATEGORIES = stringPreferencesKey("pinned_categories")
        val SORTS = stringPreferencesKey("sorts")
        val LIVE_VIEW = stringPreferencesKey("live_view")
        val PREVIEW = stringPreferencesKey("preview")
    }

    private val stringMap = MapSerializer(String.serializer(), String.serializer())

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
            val previous = prefs[Keys.ACCOUNT]?.let { raw ->
                runCatching { json.decodeFromString(StoredAccount.serializer(), raw) }.getOrNull()
            }
            if (account == null || previous?.serverUrl != account.serverUrl || previous?.username != account.username) {
                prefs.remove(Keys.ACCOUNT)
                // Another provider has other ids: its favourites / resume points would be wrong.
                prefs.remove(Keys.FAVORITES)
                prefs.remove(Keys.RECENT_CHANNELS)
                prefs.remove(Keys.RESUME)
                prefs.remove(Keys.HISTORY)
                prefs.remove(Keys.HIDDEN_CATEGORIES)
                prefs.remove(Keys.PINNED_CATEGORIES)
            }
            if (account != null) {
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

    private val entries = ListSerializer(IptvResumeEntry.serializer())

    private fun decodeEntries(raw: String?) = raw?.let {
        runCatching { json.decodeFromString(entries, it) }.getOrNull()
    }.orEmpty()

    val history = dataStore.data.map { it[Keys.HISTORY] }.distinctUntilChanged().map { decodeEntries(it) }

    suspend fun saveResume(entry: IptvResumeEntry, next: IptvResumeEntry?, manual: Boolean?) {
        dataStore.edit { prefs ->
            if (prefs[Keys.ACCOUNT] == null) return@edit
            val before = IptvProgress(decodeEntries(prefs[Keys.RESUME]), decodeEntries(prefs[Keys.HISTORY]))
            val after = before.record(entry, next, manual)
            if (before.resume != after.resume) prefs[Keys.RESUME] = json.encodeToString(entries, after.resume)
            if (before.history != after.history) prefs[Keys.HISTORY] = json.encodeToString(entries, after.history)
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

    /** Hidden provider categories: "SECTION:id" -> name (the name is shown in the list to bring them back). */
    val hiddenCategories: Flow<Map<String, String>> = dataStore.data.map { prefs -> decodeMap(prefs[Keys.HIDDEN_CATEGORIES]) }

    suspend fun setCategoryHidden(key: String, name: String, hidden: Boolean) {
        dataStore.edit { prefs ->
            val current = decodeMap(prefs[Keys.HIDDEN_CATEGORIES])
            val next = if (hidden) current + (key to name) else current - key
            prefs[Keys.HIDDEN_CATEGORIES] = json.encodeToString(stringMap, next)
        }
    }

    /** Categories moved to the top, first = top-most ("SECTION:id"). */
    val pinnedCategories: Flow<List<String>> = dataStore.data.map { prefs -> decodeStrings(prefs[Keys.PINNED_CATEGORIES]) }

    suspend fun setCategoryPinned(key: String, pinned: Boolean) {
        dataStore.edit { prefs ->
            val current = decodeStrings(prefs[Keys.PINNED_CATEGORIES]).filter { it != key }
            val next = if (pinned) listOf(key) + current else current
            prefs[Keys.PINNED_CATEGORIES] = json.encodeToString(ListSerializer(String.serializer()), next)
        }
    }

    /** Sort order per section name. */
    val sorts: Flow<Map<IptvSection, IptvSort>> = dataStore.data.map { prefs ->
        decodeMap(prefs[Keys.SORTS]).mapNotNull { (k, v) ->
            val section = IptvSection.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
            val sort = IptvSort.entries.firstOrNull { it.name == v } ?: return@mapNotNull null
            section to sort
        }.toMap()
    }

    suspend fun setSort(section: IptvSection, sort: IptvSort) {
        dataStore.edit { prefs ->
            prefs[Keys.SORTS] = json.encodeToString(stringMap, decodeMap(prefs[Keys.SORTS]) + (section.name to sort.name))
        }
    }

    val liveView: Flow<IptvLiveView> = dataStore.data.map { prefs ->
        IptvLiveView.entries.firstOrNull { it.name == prefs[Keys.LIVE_VIEW] } ?: IptvLiveView.LIST
    }

    suspend fun setLiveView(view: IptvLiveView) {
        dataStore.edit { prefs -> prefs[Keys.LIVE_VIEW] = view.name }
    }

    /** Play a small preview of the focused channel in the list. Off by default: it uses a connection. */
    val preview: Flow<Boolean> = dataStore.data.map { prefs -> prefs[Keys.PREVIEW] == "true" }

    suspend fun setPreview(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.PREVIEW] = enabled.toString() }
    }

    private fun decodeMap(raw: String?): Map<String, String> =
        raw?.let { runCatching { json.decodeFromString(stringMap, it) }.getOrNull() }.orEmpty()

    private fun decodeStrings(raw: String?): List<String> =
        raw?.let { runCatching { json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() }.orEmpty()

    companion object {
        const val MAX_RECENT_CHANNELS = 20
    }
}
