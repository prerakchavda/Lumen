package com.seerflix.tv.core.network

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.seerflix.tv.core.data.TasteData
import com.seerflix.tv.core.model.JellyfinServer
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.ReadyRequestAlert
import com.seerflix.tv.core.model.ServerConfig
import com.seerflix.tv.core.model.ServerCredentials
import com.seerflix.tv.core.model.ServerScopedId
import com.seerflix.tv.core.model.SubtitleEdgeStyle
import com.seerflix.tv.core.model.SubtitlePosition
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.core.model.SubtitleTextColor
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import com.seerflix.tv.core.network.SessionPreferenceKeys as Keys

// A corrupted prefs file would otherwise throw from every read (crash loop on launch).
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "seerflix_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/**
 * Wrong-PIN state of one profile. [lockedUntilElapsedMs] is on the time-since-boot clock and
 * [lockoutMs] is how long that lockout was; [lockedUntilMs] is a date, written only by older versions.
 */
@Serializable
data class PinThrottleEntry(
    val failures: Int = 0,
    val strikes: Int = 0,
    val lockedUntilMs: Long = 0L,
    val lockedUntilElapsedMs: Long = 0L,
    val lockoutMs: Long = 0L
)

/**
 * Everything Lumen remembers between launches. This is the one entry point the app uses; the work is
 * done by a store per subject: [ServerPreferencesStore] and [TlsPinStore], [ProfilePreferencesStore],
 * [RequestAlertStore] and [UserPersonalDataStore]. The `cached…` values are in-memory copies for code
 * that can't suspend (interceptors, the player), refreshed by the flows and by every write.
 */
@Singleton
class SessionPreferences private constructor(
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
    private val appCacheDir: File?
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        json: Json
    ) : this(context.dataStore, json, context.cacheDir)

    internal constructor(
        testFile: File,
        json: Json
    ) : this(
        PreferenceDataStoreFactory.create(produceFile = { testFile }),
        json,
        null
    )

    private val directory = ServerDirectory()
    private val session = ActiveProfileSession(directory)
    private val tlsPins = TlsPinStore(dataStore, json)
    private val serverStore = ServerPreferencesStore(dataStore, json, directory, tlsPins)
    private val profileStore = ProfilePreferencesStore(dataStore, json, session)
    private val requestAlerts = RequestAlertStore(dataStore, json)
    private val personalData = UserPersonalDataStore(dataStore, json)

    val serverConfigFlow: Flow<ServerConfig> = serverStore.configFlow
    val serversFlow: Flow<List<JellyfinServer>> = serverStore.serversFlow
    val profilesFlow: Flow<List<UserProfile>> = profileStore.profilesFlow
    val activeProfileFlow: Flow<UserProfile?> = profileStore.activeProfileFlow
    val readyAlertsFlow: Flow<List<ReadyRequestAlert>> = requestAlerts.readyAlertsFlow

    suspend fun warmup() {
        serverStore.migrateToServerList()
        serverConfigFlow.first()
        serversFlow.first()
        matchDeviceCapabilitiesFlow.first()
        softwareAudioDecodingFlow.first()
        allowRemoteControlFlow.first()
        autoUpdateEnabledFlow.first()
        activeProfileFlow.first()
        serverStore.ensureDeviceId()
    }

    // ---- Home Jellyfin server and Seerr ----

    val cachedJellyfinUrl: String get() = directory.config.jellyfinUrl
    val cachedJellyfinLocalUrl: String get() = directory.config.jellyfinLocalUrl
    val cachedSeerrUrl: String get() = directory.config.seerrUrl
    val cachedSeerrLocalUrl: String get() = directory.config.seerrLocalUrl
    val cachedSeerrApiKey: String get() = directory.config.seerrApiKey
    val cachedTrustSelfSigned: Boolean get() = directory.config.trustSelfSignedCerts
    val cachedDeviceId: String get() = serverStore.deviceId

    var cachedResolvedJellyfinUrl: String
        get() = directory.resolvedJellyfinUrl
        internal set(value) {
            directory.resolvedJellyfinUrl = value
        }

    var cachedResolvedSeerrUrl: String
        get() = directory.resolvedSeerrUrl
        internal set(value) {
            directory.resolvedSeerrUrl = value
        }

    val isSeerrConfigured: Boolean
        get() = directory.config.isSeerrConfigured

    val jellyfinUrlCandidates: List<String>
        get() = directory.urlCandidatesFor(ServerScopedId.HOME)

    val seerrUrlCandidates: List<String>
        get() = listOf(cachedResolvedSeerrUrl, cachedSeerrLocalUrl, cachedSeerrUrl)
            .filter { it.isNotBlank() }.distinct()

    suspend fun saveServerUrls(
        jellyfinUrl: String,
        seerrUrl: String,
        jellyfinLocalUrl: String = "",
        seerrLocalUrl: String = "",
        trustSelfSignedCerts: Boolean = false,
        seerrApiKey: String = cachedSeerrApiKey
    ) = serverStore.saveConfig(
        ServerConfig(
            jellyfinUrl = jellyfinUrl,
            seerrUrl = seerrUrl,
            jellyfinLocalUrl = jellyfinLocalUrl,
            seerrLocalUrl = seerrLocalUrl,
            trustSelfSignedCerts = trustSelfSignedCerts,
            seerrApiKey = seerrApiKey
        )
    )

    /** The certificates remembered for self-signed hosts, for [restoreServerConfig]. */
    internal suspend fun selfSignedPins(): Map<String, String> = tlsPins.snapshot()

    /** Undoes a [saveServerUrls] whose servers turned out not to work, remembered certificates included. */
    internal suspend fun restoreServerConfig(previous: ServerConfig, pins: Map<String, String>) =
        serverStore.saveConfig(previous, restoredPins = pins)

    // ---- Multiple Jellyfin servers ----

    /** Every configured server, home first. Kept in sync by [serversFlow] and the write paths. */
    val cachedServers: List<JellyfinServer> get() = directory.servers

    /** Bumped whenever the server list or the active profile's accounts change. */
    val serversRevision: Int get() = directory.revision

    /**
     * A server that is being added (URL tested, not signed in yet). It can be reached through the
     * network layer like a saved one, but nothing is persisted until sign-in succeeds.
     */
    val draftServer: JellyfinServer? get() = directory.draftServer

    fun setDraftServer(server: JellyfinServer?) {
        directory.draftServer = server
    }

    val extraServers: List<JellyfinServer>
        get() = cachedServers.filterNot { it.isHome }

    fun serverById(serverId: String): JellyfinServer? = directory.serverById(serverId)

    /** Base URLs to try for [serverId]: the one that last worked, then LAN, then remote. */
    fun urlCandidatesFor(serverId: String): List<String> = directory.urlCandidatesFor(serverId)

    fun onResolvedServerUrl(serverId: String, url: String) = directory.onResolvedUrl(serverId, url)

    /** The base URL currently used for [serverId] (for image / stream URLs). */
    fun resolvedUrlFor(serverId: String): String = urlCandidatesFor(serverId).firstOrNull().orEmpty()

    fun tokenFor(serverId: String): String? =
        if (serverId == ServerScopedId.HOME) cachedToken else cachedServerCredentials[serverId]?.accessToken

    fun userIdFor(serverId: String): String? =
        if (serverId == ServerScopedId.HOME) {
            cachedHomeUserId.takeIf { it.isNotBlank() }
        } else {
            cachedServerCredentials[serverId]?.userId
        }

    val anySelfSignedTrusted: Boolean get() = directory.anySelfSignedTrusted

    fun trustsSelfSignedHost(host: String): Boolean = directory.trustsSelfSignedHost(host)

    /** See [TlsPinStore.accepts]. Called on a network thread during the TLS handshake. */
    fun acceptsSelfSignedCertificate(host: String, sha256: String): Boolean =
        tlsPins.accepts(host.lowercase(), sha256, beingConnected = directory.isDraftHost(host))

    /** Adds [server] or replaces the stored one with the same id (the home entry keeps its URLs). */
    suspend fun upsertServer(server: JellyfinServer) = serverStore.upsertServer(server)

    /** Removes an extra server and every profile's account on it. The home server can't be removed. */
    suspend fun removeServer(serverId: String) {
        if (serverId == ServerScopedId.HOME) return
        serverStore.removeServer(serverId) { prefs -> profileStore.dropServerAccounts(prefs, serverId) }
    }

    /** Stores (or with null, forgets) [profileId]'s account on an extra server. */
    suspend fun setServerCredentials(profileId: String, serverId: String, credentials: ServerCredentials?) {
        if (serverId == ServerScopedId.HOME) return
        profileStore.update(profileId) { profile ->
            val others = profile.serverCredentials - serverId
            profile.copy(
                serverCredentials = if (credentials == null) others else others + (serverId to credentials)
            )
        }
    }

    suspend fun setHomeServerName(name: String) {
        if (name.isBlank()) return
        serverStore.editServers { current -> current.map { if (it.isHome) it.copy(name = name) else it } }
    }

    // ---- Device-wide settings ----

    /** Device-wide: build the playback profile from what this box / TV reports (default on). */
    @Volatile
    var cachedMatchDeviceCapabilities: Boolean = true
        private set

    val matchDeviceCapabilitiesFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        (prefs[Keys.MATCH_DEVICE_CAPS] != "false").also { cachedMatchDeviceCapabilities = it }
    }

    /** Device-wide: decode surround / lossless audio (AC3, E-AC3, DTS, TrueHD) locally via FFmpeg to PCM. */
    @Volatile
    var cachedSoftwareAudioDecoding: Boolean = true
        private set

    val softwareAudioDecodingFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        (prefs[Keys.SOFTWARE_AUDIO_DECODING] != "false").also { cachedSoftwareAudioDecoding = it }
    }

    /** Device-wide: show up as a "Play on" target for other Jellyfin apps (default on). */
    @Volatile
    var cachedAllowRemoteControl: Boolean = true
        private set

    val allowRemoteControlFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        (prefs[Keys.ALLOW_REMOTE_CONTROL] != "false").also { cachedAllowRemoteControl = it }
    }

    /** Device-wide: automatically download new app updates on startup and prompt to install (default off). */
    @Volatile
    var cachedAutoUpdateEnabled: Boolean = false
        private set

    val autoUpdateEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        (prefs[Keys.AUTO_UPDATE_ENABLED] == "true").also { cachedAutoUpdateEnabled = it }
    }

    /** Wrong-PIN counters per profile id, kept on disk so killing the app does not reset a lockout. */
    suspend fun pinThrottleState(): Map<String, PinThrottleEntry> {
        val raw = dataStore.data.first()[Keys.PIN_THROTTLE_JSON] ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, PinThrottleEntry>>(raw) }.getOrDefault(emptyMap())
    }

    suspend fun savePinThrottleState(state: Map<String, PinThrottleEntry>) {
        dataStore.edit { it[Keys.PIN_THROTTLE_JSON] = json.encodeToString(state) }
    }

    /**
     * Live TV channels (scoped ids) whose provider URL failed to play directly, with when that
     * happened (epoch ms). Kept on disk so a broken URL isn't tried again after every restart.
     */
    suspend fun directLiveFailures(): Map<String, Long> {
        val raw = dataStore.data.first()[Keys.DIRECT_LIVE_FAILURES_JSON] ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrDefault(emptyMap())
    }

    suspend fun saveDirectLiveFailures(failures: Map<String, Long>) {
        dataStore.edit { it[Keys.DIRECT_LIVE_FAILURES_JSON] = json.encodeToString(failures) }
    }

    suspend fun setAllowRemoteControl(enabled: Boolean) {
        cachedAllowRemoteControl = enabled
        dataStore.edit { it[Keys.ALLOW_REMOTE_CONTROL] = enabled.toString() }
    }

    suspend fun setAutoUpdateEnabled(enabled: Boolean) {
        cachedAutoUpdateEnabled = enabled
        dataStore.edit { it[Keys.AUTO_UPDATE_ENABLED] = enabled.toString() }
    }

    suspend fun setMatchDeviceCapabilities(enabled: Boolean) {
        cachedMatchDeviceCapabilities = enabled
        dataStore.edit { it[Keys.MATCH_DEVICE_CAPS] = enabled.toString() }
    }

    suspend fun setSoftwareAudioDecoding(enabled: Boolean) {
        cachedSoftwareAudioDecoding = enabled
        dataStore.edit { it[Keys.SOFTWARE_AUDIO_DECODING] = enabled.toString() }
    }

    // ---- Profiles ----

    val cachedToken: String? get() = session.token
    val cachedSeerrCookie: String? get() = session.seerrCookie

    /** The active profile's Seerr user id (null = not known yet). */
    val cachedSeerrUserId: Int? get() = session.seerrUserId

    /** Kids / rating-limited profile: never lets the admin API key act on its behalf. */
    val cachedProfileRestricted: Boolean get() = session.isRestricted

    /** The active profile is a Jellyfin administrator (and not restricted). */
    val cachedProfileIsAdmin: Boolean get() = session.isAdmin

    /** The active profile's accounts on the extra servers, by server id. */
    val cachedServerCredentials: Map<String, ServerCredentials> get() = session.serverCredentials

    /** The active profile's user id on the home server. */
    val cachedHomeUserId: String get() = session.homeUserId
    val cachedMetadataLanguage: String get() = session.metadataLanguage
    val cachedUiLanguage: String get() = session.uiLanguage

    /** Active profile's audio passthrough setting, so the player is built for it up front. */
    val cachedAudioPassthroughEnabled: Boolean get() = session.audioPassthroughEnabled
    internal val cachedActiveProfileId: String? get() = session.profileId

    fun setImmediateSeerrCookie(cookie: String?) {
        session.seerrCookie = cookie
    }

    fun setImmediateSeerrUserId(id: Int?) {
        session.seerrUserId = id
    }

    /** Another Seerr server (or key): the stored Seerr user ids belong to the old one. */
    suspend fun clearSeerrUserIds() = profileStore.clearSeerrUserIds()

    suspend fun updateProfileSeerrUserId(profileId: String, seerrUserId: Int) {
        val isActive = profileStore.update(profileId) { it.copy(seerrUserId = seerrUserId) }
        if (isActive) session.seerrUserId = seerrUserId
    }

    /**
     * Stores [profile] (merged over any saved copy) and makes it active, unless the saved copy is
     * PIN-locked: signing in again as that user (Add Profile with the parent's Jellyfin account)
     * must not skip the PIN. Then only the fresh token is saved and the caller has to run the PIN
     * challenge before switching. Returns the stored profile (its [UserProfile.hasPin] tells which).
     */
    suspend fun upsertAndActivateProfile(profile: UserProfile): UserProfile = profileStore.upsertAndActivate(profile)

    /**
     * Changes [profileId] in one atomic edit, starting from the STORED profile: only the fields
     * [transform] touches change, so a concurrent write (a playback toggle, a refreshed cookie,
     * server track defaults) is never rolled back by a stale snapshot.
     */
    suspend fun updateProfile(profileId: String, transform: (UserProfile) -> UserProfile) {
        profileStore.update(profileId, transform)
    }

    /**
     * Callers edit preferences on a snapshot of the profile. Keep the sign-in state from the stored
     * copy, so a token / Seerr cookie / server account written since that snapshot was taken isn't
     * rolled back by a settings change.
     */
    suspend fun updateProfilePreferences(updatedProfile: UserProfile) {
        profileStore.update(updatedProfile.id) { stored ->
            updatedProfile.copy(
                jellyfinUserId = stored.jellyfinUserId,
                jellyfinToken = stored.jellyfinToken,
                seerrCookie = stored.seerrCookie,
                serverCredentials = stored.serverCredentials,
                // Written by the player while the snapshot was open: not rolled back.
                seriesTrackChoices = stored.seriesTrackChoices,
                watchTimeDay = stored.watchTimeDay,
                watchTimeTodayMs = stored.watchTimeTodayMs,
                watchTimeBonusUntilMs = stored.watchTimeBonusUntilMs
            )
        }
    }

    /**
     * Applies the server's track defaults (Jellyfin `/Users/{id}` configuration) to [profileId] in one
     * atomic edit, re-reading the stored profile so concurrent changes (a subtitle mode picked while
     * the request was in flight, a refreshed Seerr cookie) are never overwritten. Skipped once the
     * user has chosen track preferences locally.
     */
    suspend fun applyServerTrackDefaults(
        profileId: String,
        audioLang: String?,
        subtitleLang: String?,
        subtitleMode: SubtitleSelectionMode,
        playDefaultAudioTrack: Boolean
    ) {
        profileStore.update(profileId) {
            if (it.hasLocalTrackPreferenceOverride) return@update it
            it.copy(
                preferredAudioLang = audioLang?.takeIf { l -> l.isNotBlank() } ?: it.preferredAudioLang,
                preferredSubtitleLang = subtitleLang?.takeIf { l -> l.isNotBlank() } ?: it.preferredSubtitleLang,
                subtitleSelectionMode = subtitleMode,
                playDefaultAudioTrack = playDefaultAudioTrack
            )
        }
    }

    suspend fun updateSubtitleAppearance(fontScale: Float, backgroundAlpha: Float) {
        profileStore.update(null) {
            it.copy(subtitleFontScale = fontScale, subtitleBackgroundAlpha = backgroundAlpha)
        }
    }

    suspend fun updateSubtitleStyle(
        textColor: SubtitleTextColor? = null,
        edgeStyle: SubtitleEdgeStyle? = null,
        position: SubtitlePosition? = null
    ) {
        profileStore.update(null) {
            it.copy(
                subtitleTextColor = textColor ?: it.subtitleTextColor,
                subtitleEdgeStyle = edgeStyle ?: it.subtitleEdgeStyle,
                subtitlePosition = position ?: it.subtitlePosition
            )
        }
    }

    suspend fun updatePlaybackPreferences(
        autoSkipIntro: Boolean? = null,
        autoSkipRecap: Boolean? = null,
        frameRateMatchMode: com.seerflix.tv.core.model.FrameRateMatchMode? = null,
        audioPassthroughEnabled: Boolean? = null,
        stereoDownmixEnabled: Boolean? = null,
        assSubtitleMode: com.seerflix.tv.core.model.AssSubtitleMode? = null,
        subtitleSelectionMode: com.seerflix.tv.core.model.SubtitleSelectionMode? = null,
        bingeLimitEpisodes: Int? = null,
        mergeNextUpIntoContinueWatching: Boolean? = null,
        screensaverTimeoutMinutes: Int? = null,
        cinemaIntrosEnabled: Boolean? = null,
        themeSongsEnabled: Boolean? = null,
        nightModeEnabled: Boolean? = null,
        personalizedRowOrder: Boolean? = null
    ) {
        profileStore.update(null) {
            it.copy(
                autoSkipIntro = autoSkipIntro ?: it.autoSkipIntro,
                autoSkipRecap = autoSkipRecap ?: it.autoSkipRecap,
                frameRateMatchMode = frameRateMatchMode ?: it.frameRateMatchMode,
                audioPassthroughEnabled = audioPassthroughEnabled ?: it.audioPassthroughEnabled,
                stereoDownmixEnabled = stereoDownmixEnabled ?: it.stereoDownmixEnabled,
                assSubtitleMode = assSubtitleMode ?: it.assSubtitleMode,
                subtitleSelectionMode = subtitleSelectionMode ?: it.subtitleSelectionMode,
                hasLocalTrackPreferenceOverride =
                if (subtitleSelectionMode != null) true else it.hasLocalTrackPreferenceOverride,
                bingeLimitEpisodes = bingeLimitEpisodes ?: it.bingeLimitEpisodes,
                mergeNextUpIntoContinueWatching = mergeNextUpIntoContinueWatching
                    ?: it.mergeNextUpIntoContinueWatching,
                screensaverTimeoutMinutes = screensaverTimeoutMinutes ?: it.screensaverTimeoutMinutes,
                cinemaIntrosEnabled = cinemaIntrosEnabled ?: it.cinemaIntrosEnabled,
                themeSongsEnabled = themeSongsEnabled ?: it.themeSongsEnabled,
                nightModeEnabled = nightModeEnabled ?: it.nightModeEnabled,
                personalizedRowOrder = personalizedRowOrder ?: it.personalizedRowOrder
            )
        }
    }

    suspend fun updateActiveUiPreset(preset: UiPreset) {
        profileStore.update(null) { it.copy(uiPreset = preset) }
    }

    suspend fun setActiveProfile(profileId: String?) = profileStore.setActive(profileId)

    suspend fun updateActiveSeerrCookie(cookie: String) {
        session.seerrCookie = cookie
        profileStore.update(null) { it.copy(seerrCookie = cookie) }
    }

    suspend fun removeProfile(profileId: String) {
        val userId = profileStore.remove(profileId) { prefs, removedUserId ->
            personalData.forget(prefs, profileId, removedUserId)
        }
        appCacheDir?.let { dir -> runCatching { evictCachedFiles(dir, profileId, userId) } }
    }

    // ---- "Your request is ready" ----

    suspend fun getTrackedPendingRequestIds(owner: String? = null): Set<Int> = requestAlerts.trackedPendingIds(owner)

    /**
     * Every request id the ready check saw last time for [owner] (profile + Seerr server); null
     * before its first run for that owner. Another profile or server sees a different set of
     * requests, so comparing against a set saved for someone else would flood "ready" alerts.
     */
    suspend fun getSeenRequestIds(owner: String): Set<Int>? = requestAlerts.seenIds(owner)

    suspend fun saveSeenRequestIds(owner: String, ids: Set<Int>) = requestAlerts.saveSeenIds(owner, ids)

    suspend fun saveTrackedPendingRequestIds(ids: Set<Int>, owner: String? = null) =
        requestAlerts.saveTrackedPendingIds(ids, owner)

    suspend fun addReadyRequestAlerts(alerts: List<ReadyRequestAlert>) = requestAlerts.addReadyAlerts(alerts)

    suspend fun dismissReadyAlert(requestId: Int) = requestAlerts.dismissReadyAlert(requestId)

    // ---- Per user and profile: taste, Trakt, My List, reminders ----

    suspend fun getTaste(userId: String): TasteData = personalData.taste(userId)

    suspend fun updateTaste(userId: String, transform: (TasteData) -> TasteData): TasteData =
        personalData.updateTaste(userId, transform)

    /** The Trakt account this Jellyfin user connected (null = not connected). */
    suspend fun getTraktToken(userId: String): TraktTokenDto? = personalData.traktToken(userId)

    suspend fun saveTraktToken(userId: String, token: TraktTokenDto?) = personalData.saveTraktToken(userId, token)

    suspend fun getLocalMyList(profileId: String): List<LocalMyListEntry> = personalData.myList(profileId)

    suspend fun isInLocalMyList(profileId: String, tmdbId: Int, mediaType: MediaType): Boolean =
        getLocalMyList(profileId).any { it.tmdbId == tmdbId && it.mediaType == mediaType }

    suspend fun toggleLocalMyList(profileId: String, item: UnifiedMediaItem): Boolean {
        val tmdbId = item.tmdbId ?: return false
        var added = false
        personalData.editMyList(profileId) { current ->
            val others = current.filterNot { it.tmdbId == tmdbId && it.mediaType == item.mediaType }
            added = others.size == current.size
            if (added) others + item.toMyListEntry(tmdbId) else others
        }
        return added
    }

    suspend fun removeFromLocalMyList(profileId: String, tmdbId: Int, mediaType: MediaType) =
        personalData.editMyList(profileId) { current ->
            current.filterNot { it.tmdbId == tmdbId && it.mediaType == mediaType }
        }

    suspend fun getReminders(profileId: String): Set<String> = personalData.reminders(profileId)

    suspend fun isReminderSet(profileId: String, tmdbId: Int, mediaType: MediaType): Boolean =
        reminderKey(tmdbId, mediaType) in getReminders(profileId)

    suspend fun toggleReminder(profileId: String, tmdbId: Int, mediaType: MediaType): Boolean =
        personalData.toggleReminder(profileId, reminderKey(tmdbId, mediaType))

    companion object {
        /** Lower-cased host of a server URL, or null when it doesn't parse. */
        fun hostOf(url: String): String? {
            if (url.isBlank()) return null
            return runCatching { URI(normalizeUrl(url)).host }.getOrNull()
                ?.lowercase()?.takeIf { it.isNotBlank() }
        }

        fun reminderKey(tmdbId: Int, mediaType: MediaType): String = "${mediaType.name}_$tmdbId"

        fun hashPin(pin: String): String = PinHashUtils.hash(pin)

        fun verifyPin(pinHash: String?, enteredPin: String): Boolean = PinHashUtils.verify(pinHash, enteredPin)

        fun normalizeUrl(raw: String): String {
            var trimmed = raw.trim().trimEnd('/')
            when {
                trimmed.isEmpty() -> Unit
                // TV keyboards often auto-capitalise ("Http://…"); OkHttp rejects "http://Http://…".
                trimmed.startsWith("http://", ignoreCase = true) ->
                    trimmed = "http://" + trimmed.substring("http://".length)
                trimmed.startsWith("https://", ignoreCase = true) ->
                    trimmed = "https://" + trimmed.substring("https://".length)
                else -> trimmed = "http://$trimmed"
            }
            return trimmed
        }
    }
}
