package com.seerflix.tv.core.network

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.seerflix.tv.core.model.JellyfinServer
import com.seerflix.tv.core.model.ServerConfig
import com.seerflix.tv.core.model.ServerScopedId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import com.seerflix.tv.core.network.SessionPreferenceKeys as Keys

/** The saved servers: home Jellyfin + Seerr addresses, and the list of extra Jellyfin servers. */
internal class ServerPreferencesStore(
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
    private val directory: ServerDirectory,
    private val tlsPins: TlsPinStore
) {
    @Volatile
    var deviceId: String = UUID.randomUUID().toString()
        private set

    val configFlow: Flow<ServerConfig> = dataStore.data.map { prefs ->
        readConfig(prefs).also { config ->
            deviceId = config.deviceId
            directory.installConfig(config)
        }
    }

    val serversFlow: Flow<List<JellyfinServer>> = dataStore.data.map { prefs ->
        readServers(prefs).also { directory.installServers(it) }
    }

    private fun readConfig(prefs: Preferences) = ServerConfig(
        jellyfinUrl = prefs[Keys.JELLYFIN_URL].orEmpty(),
        seerrUrl = prefs[Keys.SEERR_URL].orEmpty(),
        deviceId = prefs[Keys.DEVICE_ID] ?: UUID.randomUUID().toString(),
        jellyfinLocalUrl = prefs[Keys.JELLYFIN_LOCAL_URL].orEmpty(),
        seerrLocalUrl = prefs[Keys.SEERR_LOCAL_URL].orEmpty(),
        trustSelfSignedCerts = prefs[Keys.TRUST_SELF_SIGNED] == "true",
        seerrApiKey = SecretCipher.decrypt(prefs[Keys.SEERR_API_KEY])
    )

    /**
     * The stored list with the home entry's URLs / trust flag overlaid from the classic keys, which
     * stay the single source of truth for the home server (and keep a downgrade working).
     */
    private fun readServers(prefs: Preferences): List<JellyfinServer> {
        val stored = json.decodeOrNull<List<JellyfinServer>>(prefs[Keys.JELLYFIN_SERVERS_JSON]).orEmpty()
        val (storedHome, extra) = stored.partition { it.isHome || it.id == ServerScopedId.HOME }
        val home = (storedHome.firstOrNull() ?: JellyfinServer(id = ServerScopedId.HOME)).copy(
            id = ServerScopedId.HOME,
            isHome = true,
            remoteUrl = prefs[Keys.JELLYFIN_URL].orEmpty(),
            localUrl = prefs[Keys.JELLYFIN_LOCAL_URL].orEmpty(),
            trustSelfSignedCerts = prefs[Keys.TRUST_SELF_SIGNED] == "true"
        )
        return listOf(home) + extra
    }

    /**
     * One-time upgrade from the single-server layout (0.9 and earlier): the configured server
     * becomes the "home" entry of the server list. Profiles, PINs, My List and every other key are
     * left exactly as they are; a profile's home account stays in its existing fields.
     */
    suspend fun migrateToServerList() {
        dataStore.edit { prefs ->
            if (prefs[Keys.SCHEMA_VERSION] == SCHEMA_MULTI_SERVER) return@edit
            val stored = json.decodeOrNull<List<JellyfinServer>>(prefs[Keys.JELLYFIN_SERVERS_JSON]).orEmpty()
            if (stored.none { it.isHome || it.id == ServerScopedId.HOME }) {
                prefs[Keys.JELLYFIN_SERVERS_JSON] = json.encodeToString(readServers(prefs))
            }
            prefs[Keys.SCHEMA_VERSION] = SCHEMA_MULTI_SERVER
        }
    }

    suspend fun ensureDeviceId() {
        dataStore.edit { ensureDeviceId(it) }
    }

    private fun ensureDeviceId(prefs: MutablePreferences) {
        if (prefs[Keys.DEVICE_ID].isNullOrBlank()) prefs[Keys.DEVICE_ID] = deviceId
    }

    /** Adds [server] or replaces the stored one with the same id (the home entry keeps its URLs). */
    suspend fun upsertServer(server: JellyfinServer) {
        val clean = server.copy(
            localUrl = SessionPreferences.normalizeUrl(server.localUrl),
            remoteUrl = SessionPreferences.normalizeUrl(server.remoteUrl),
            isHome = server.id == ServerScopedId.HOME
        )
        editServers { current ->
            if (current.any { it.id == clean.id }) {
                current.map { if (it.id == clean.id) clean else it }
            } else {
                current + clean
            }
        }
        if (directory.draftServer?.id == clean.id) directory.draftServer = null
    }

    /** Removes an extra server; [alsoEdit] takes the profiles' accounts on it out in the same write. */
    suspend fun removeServer(serverId: String, alsoEdit: (MutablePreferences) -> Unit) {
        editServers(alsoEdit) { current -> current.filterNot { it.id == serverId } }
        directory.forgetResolvedUrl(serverId)
    }

    /** Rewrites the server list in one edit and installs the result. */
    suspend fun editServers(
        alsoEdit: (MutablePreferences) -> Unit = {},
        transform: (List<JellyfinServer>) -> List<JellyfinServer>
    ) {
        dataStore.edit { prefs ->
            val current = readServers(prefs)
            val updated = transform(current)
            if (updated != current) prefs[Keys.JELLYFIN_SERVERS_JSON] = json.encodeToString(updated)
            alsoEdit(prefs)
            directory.installServers(readServers(prefs))
        }
    }

    /**
     * Saves the home server and Seerr. By default their remembered certificates are forgotten:
     * connecting the home server again is how a changed certificate is accepted. With
     * [restoredPins] this instead undoes a failed attempt, certificates included.
     */
    suspend fun saveConfig(config: ServerConfig, restoredPins: Map<String, String>? = null) {
        val clean = config.copy(
            jellyfinUrl = SessionPreferences.normalizeUrl(config.jellyfinUrl),
            jellyfinLocalUrl = SessionPreferences.normalizeUrl(config.jellyfinLocalUrl),
            seerrUrl = SessionPreferences.normalizeUrl(config.seerrUrl),
            seerrLocalUrl = SessionPreferences.normalizeUrl(config.seerrLocalUrl),
            seerrApiKey = config.seerrApiKey.trim()
        )
        val triedHosts = hostsOf(directory.config)
        // Start over from the first address: the last one that worked may belong to the old servers.
        directory.resolvedJellyfinUrl = ""
        directory.resolvedSeerrUrl = ""
        directory.installConfig(clean)
        dataStore.edit { prefs ->
            prefs[Keys.JELLYFIN_URL] = clean.jellyfinUrl
            prefs[Keys.JELLYFIN_LOCAL_URL] = clean.jellyfinLocalUrl
            prefs[Keys.SEERR_URL] = clean.seerrUrl
            prefs[Keys.SEERR_LOCAL_URL] = clean.seerrLocalUrl
            prefs[Keys.SEERR_API_KEY] = SecretCipher.encrypt(clean.seerrApiKey)
            prefs[Keys.TRUST_SELF_SIGNED] = clean.trustSelfSignedCerts.toString()
            if (restoredPins == null) {
                tlsPins.forget(prefs, hostsOf(clean))
            } else {
                tlsPins.restore(prefs, restoredPins, triedHosts)
            }
            ensureDeviceId(prefs)
            directory.installServers(readServers(prefs))
        }
    }

    private fun hostsOf(config: ServerConfig): Set<String> =
        (config.jellyfinCandidates + config.seerrCandidates).mapNotNull { SessionPreferences.hostOf(it) }.toSet()

    private companion object {
        const val SCHEMA_MULTI_SERVER = "2"
    }
}
