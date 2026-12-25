package com.seerflix.tv.core.iptv

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.seerflix.tv.core.network.SecretCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

// A corrupted prefs file would otherwise throw from every read (crash loop on launch).
private val Context.iptvDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lumen_iptv",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/**
 * Device-level IPTV settings: the Xtream login (password encrypted with the app's Keystore key),
 * with separate favourites, recent channels, watch history and resume points for each profile.
 */
internal class IptvStore(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.iptvDataStore)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    private data class StoredAccount(
        val serverUrl: String,
        val username: String,
        val password: String,
        val userAgent: String = ""
    )

    private object Keys {
        val PROVIDER = longPreferencesKey("provider_epoch")
        val ACCOUNT = stringPreferencesKey("account")
        val HIDE_ADULT = stringPreferencesKey("hide_adult")
        val HIDDEN_CATEGORIES = stringPreferencesKey("hidden_categories")
        val PINNED_CATEGORIES = stringPreferencesKey("pinned_categories")
        val SORTS = stringPreferencesKey("sorts")
        val LIVE_VIEW = stringPreferencesKey("live_view")
        val PREVIEW = stringPreferencesKey("preview")
    }

    private val stringMap = MapSerializer(String.serializer(), String.serializer())

    // Progress writes should not re-decode unrelated preferences.
    private fun observe(key: Preferences.Key<String>): Flow<String?> =
        dataStore.data.map { it[key] }.distinctUntilChanged()

    val account: Flow<IptvAccount?> = observe(Keys.ACCOUNT).map { stored ->
        stored?.let { raw ->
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
                prefs[Keys.PROVIDER] = (prefs[Keys.PROVIDER] ?: 0L) + 1L
                prefs.remove(Keys.ACCOUNT)
                // Another provider has other ids: its favourites / resume points would be wrong.
                IptvProfileKeys.clearProvider(prefs)
                prefs.remove(Keys.HIDDEN_CATEGORIES)
                prefs.remove(Keys.PINNED_CATEGORIES)
            }
            if (account != null) {
                prefs[Keys.ACCOUNT] = json.encodeToString(
                    StoredAccount.serializer(),
                    StoredAccount(
                        account.serverUrl,
                        account.username,
                        SecretCipher.encrypt(account.password),
                        account.userAgent
                    )
                )
            }
        }
    }

    suspend fun migratePersonalData(owner: String?) {
        dataStore.edit { IptvProfileKeys.migrate(it, owner) }
    }

    inner class Personal(private val keys: IptvProfileKeys, private val epoch: Long? = null) {
        // Reads follow the current account. Every writer is pinned to one sign-in, even across A → B → A.
        suspend fun bindWriter(): Personal = Personal(keys, dataStore.data.first()[Keys.PROVIDER] ?: 0L)

        private fun owns(prefs: Preferences) =
            prefs[Keys.ACCOUNT] != null && epoch == (prefs[Keys.PROVIDER] ?: 0L)

        val favorites: Flow<Set<String>> = observe(keys.favorites).map { decodeStrings(it).toSet() }

        suspend fun toggleFavorite(key: String) {
            dataStore.edit { prefs ->
                if (!owns(prefs)) return@edit
                val current = decodeStrings(prefs[keys.favorites])
                val next = if (key in current) current - key else current + key
                prefs[keys.favorites] = json.encodeToString(ListSerializer(String.serializer()), next)
            }
        }

        val recentChannels: Flow<List<Long>> = observe(keys.recents).map { raw ->
            decodeStrings(raw).mapNotNull { it.toLongOrNull() }
        }

        suspend fun markChannelWatched(streamId: Long) {
            dataStore.edit { prefs ->
                if (!owns(prefs)) return@edit
                val current = decodeStrings(prefs[keys.recents])
                val next = (listOf(streamId.toString()) + current.filter { it != streamId.toString() }).take(
                    MAX_RECENT_CHANNELS
                )
                prefs[keys.recents] = json.encodeToString(ListSerializer(String.serializer()), next)
            }
        }

        private val entries = ListSerializer(IptvResumeEntry.serializer())

        private fun decodeEntries(raw: String?) = raw?.let {
            runCatching { json.decodeFromString(entries, it) }.getOrNull()
        }.orEmpty()

        val resume = observe(keys.resume).map { raw -> decodeEntries(raw).sortedByDescending { it.updatedAtMs } }
        val history = observe(keys.history).map { decodeEntries(it) }

        suspend fun saveResume(entry: IptvResumeEntry, next: IptvResumeEntry?, manual: Boolean?) {
            dataStore.edit { prefs ->
                if (!owns(prefs)) return@edit
                val before = IptvProgress(decodeEntries(prefs[keys.resume]), decodeEntries(prefs[keys.history]))
                val after = before.record(entry, next, manual)
                if (before.resume != after.resume) prefs[keys.resume] = json.encodeToString(entries, after.resume)
                if (before.history != after.history) prefs[keys.history] = json.encodeToString(entries, after.history)
            }
        }

        suspend fun removeResume(key: String) {
            dataStore.edit { prefs ->
                if (!owns(prefs)) return@edit
                val current = decodeEntries(prefs[keys.resume])
                prefs[keys.resume] = json.encodeToString(
                    ListSerializer(IptvResumeEntry.serializer()),
                    current.filter { it.key != key }
                )
            }
        }
    }

    val hideAdult: Flow<Boolean> = dataStore.data.map { prefs -> prefs[Keys.HIDE_ADULT] != "false" }

    suspend fun setHideAdult(hide: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.HIDE_ADULT] = hide.toString() }
    }

    val providerEpoch: Flow<Long> = dataStore.data.map { it[Keys.PROVIDER] ?: 0L }.distinctUntilChanged()

    suspend fun providerEpoch(): Long = dataStore.data.first()[Keys.PROVIDER] ?: 0L

    /** Hidden provider categories: "SECTION:id" -> name (the name is shown in the list to bring them back). */
    val hiddenCategories: Flow<Map<String, String>> = observe(Keys.HIDDEN_CATEGORIES).map { decodeMap(it) }

    suspend fun setCategoryHidden(key: String, name: String, hidden: Boolean, expectedEpoch: Long) {
        dataStore.edit { prefs ->
            if (prefs[Keys.ACCOUNT] == null || (prefs[Keys.PROVIDER] ?: 0L) != expectedEpoch) return@edit
            val current = decodeMap(prefs[Keys.HIDDEN_CATEGORIES])
            val next = if (hidden) current + (key to name) else current - key
            prefs[Keys.HIDDEN_CATEGORIES] = json.encodeToString(stringMap, next)
        }
    }

    /** Categories moved to the top, first = top-most ("SECTION:id"). */
    val pinnedCategories: Flow<List<String>> = observe(Keys.PINNED_CATEGORIES).map { decodeStrings(it) }

    suspend fun setCategoryPinned(key: String, pinned: Boolean, expectedEpoch: Long) {
        dataStore.edit { prefs ->
            if (prefs[Keys.ACCOUNT] == null || (prefs[Keys.PROVIDER] ?: 0L) != expectedEpoch) return@edit
            val current = decodeStrings(prefs[Keys.PINNED_CATEGORIES]).filter { it != key }
            val next = if (pinned) listOf(key) + current else current
            prefs[Keys.PINNED_CATEGORIES] = json.encodeToString(ListSerializer(String.serializer()), next)
        }
    }

    /** Sort order per section name. */
    val sorts: Flow<Map<IptvSection, IptvSort>> = observe(Keys.SORTS).map { raw ->
        decodeMap(raw).mapNotNull { (k, v) ->
            val section = IptvSection.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
            val sort = IptvSort.entries.firstOrNull { it.name == v } ?: return@mapNotNull null
            section to sort
        }.toMap()
    }

    suspend fun setSort(section: IptvSection, sort: IptvSort) {
        dataStore.edit { prefs ->
            prefs[Keys.SORTS] = json.encodeToString(
                stringMap,
                decodeMap(prefs[Keys.SORTS]) + (section.name to sort.name)
            )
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
        raw?.let {
            runCatching {
                json.decodeFromString(
                    ListSerializer(String.serializer()),
                    it
                )
            }.getOrNull()
        }.orEmpty()

    companion object {
        const val MAX_RECENT_CHANNELS = 20
    }
}
