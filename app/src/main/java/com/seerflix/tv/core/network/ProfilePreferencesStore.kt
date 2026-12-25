package com.seerflix.tv.core.network

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.seerflix.tv.core.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.seerflix.tv.core.network.SessionPreferenceKeys as Keys

/** The saved profiles exist but could not be decrypted or parsed; nothing was changed. */
class ProfilesUnreadableException : java.io.IOException("Saved profiles could not be read")

/** The saved profiles (encrypted as one list) and which of them is active. */
internal class ProfilePreferencesStore(
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
    private val session: ActiveProfileSession
) {
    // Only re-decode the profiles JSON when it (or the active id) actually changed: every other
    // DataStore write (reminders, My List, tracked requests...) re-emits dataStore.data.
    val profilesFlow: Flow<List<UserProfile>> = dataStore.data
        .map { it[Keys.PROFILES_JSON] }
        .distinctUntilChanged()
        .map { raw -> read(raw).orEmpty() }

    val activeProfileFlow: Flow<UserProfile?> = dataStore.data
        .map { it[Keys.ACTIVE_PROFILE_ID] to it[Keys.PROFILES_JSON] }
        .distinctUntilChanged()
        .map { (activeId, raw) ->
            if (activeId == null) return@map null
            val found = read(raw).orEmpty().firstOrNull { it.id == activeId }
            session.install(found)
            session.installLanguages(found)
            found?.seerrCookie?.takeIf { it.isNotBlank() }?.let { session.seerrCookie = it }
            found
        }

    /** Null when [raw] holds profiles that cannot be read right now (the Keystore key is unavailable). */
    private fun read(raw: String?): List<UserProfile>? =
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            json.decodeOrNull<List<UserProfile>>(SecretCipher.decrypt(raw).takeIf { it.isNotBlank() })
        }

    /**
     * The saved profiles for a change that writes them back. Unreadable profiles must not be
     * treated as "none": writing the list back would erase every profile, its PIN and its
     * parental limits. The write is refused instead and the stored copy is left alone.
     */
    private fun readForEdit(prefs: Preferences): List<UserProfile> =
        read(prefs[Keys.PROFILES_JSON]) ?: throw ProfilesUnreadableException()

    private fun write(prefs: MutablePreferences, profiles: List<UserProfile>) {
        prefs[Keys.PROFILES_JSON] = SecretCipher.encrypt(json.encodeToString(profiles))
    }

    /** See [SessionPreferences.upsertAndActivateProfile]. */
    suspend fun upsertAndActivate(profile: UserProfile): UserProfile {
        var stored = profile
        dataStore.edit { prefs ->
            val current = readForEdit(prefs)
            val existing = current.firstOrNull { it.id == profile.id }
            stored = (existing?.signedInAgainAs(profile) ?: profile).copy(
                seerrCookie = profile.seerrCookie ?: session.seerrCookie ?: existing?.seerrCookie
            )
            write(prefs, current.filterNot { it.id == profile.id } + stored)
            if (existing?.pinHash == null || prefs[Keys.ACTIVE_PROFILE_ID] == profile.id) {
                prefs[Keys.ACTIVE_PROFILE_ID] = profile.id
                session.install(stored)
                session.seerrCookie = stored.seerrCookie
            }
        }
        return stored
    }

    /**
     * Changes [profileId] (null = the active profile) in one atomic edit, starting from the STORED
     * profile. Returns whether that is the active profile.
     */
    suspend fun update(profileId: String?, transform: (UserProfile) -> UserProfile): Boolean {
        var isActive = false
        dataStore.edit { prefs ->
            val activeId = prefs[Keys.ACTIVE_PROFILE_ID]
            val targetId = profileId ?: activeId ?: return@edit
            val current = readForEdit(prefs)
            val changed = current.firstOrNull { it.id == targetId }?.let(transform) ?: return@edit
            val updated = current.map { if (it.id == targetId) changed else it }
            if (updated != current) write(prefs, updated)
            isActive = targetId == activeId
            if (isActive) session.refresh(changed)
        }
        return isActive
    }

    suspend fun clearSeerrUserIds() {
        session.seerrUserId = null
        dataStore.edit { prefs ->
            val current = readForEdit(prefs)
            if (current.any { it.seerrUserId != null }) write(prefs, current.map { it.copy(seerrUserId = null) })
        }
    }

    /** Takes every profile's account on [serverId] out, as part of removing that server. */
    fun dropServerAccounts(prefs: MutablePreferences, serverId: String) {
        val current = readForEdit(prefs)
        if (current.none { serverId in it.serverCredentials }) return
        val updated = current.map { it.copy(serverCredentials = it.serverCredentials - serverId) }
        write(prefs, updated)
        session.refresh(updated.firstOrNull { it.id == prefs[Keys.ACTIVE_PROFILE_ID] })
    }

    suspend fun setActive(profileId: String?) {
        dataStore.edit { prefs ->
            val found = profileId?.let { id -> readForEdit(prefs).firstOrNull { it.id == id } }
            if (profileId == null) prefs.remove(Keys.ACTIVE_PROFILE_ID) else prefs[Keys.ACTIVE_PROFILE_ID] = profileId
            session.install(found)
            session.installLanguages(found)
            session.seerrCookie = found?.seerrCookie
        }
    }

    /**
     * Removes a profile; [alsoEdit] removes what else is stored for it in the same write. Returns
     * the Jellyfin user it belonged to.
     */
    suspend fun remove(profileId: String, alsoEdit: (MutablePreferences, userId: String?) -> Unit): String? {
        var userId: String? = null
        dataStore.edit { prefs ->
            val current = readForEdit(prefs)
            userId = current.firstOrNull { it.id == profileId }?.jellyfinUserId?.takeIf { it.isNotBlank() }
            write(prefs, current.filterNot { it.id == profileId })
            alsoEdit(prefs, userId)
            if (prefs[Keys.ACTIVE_PROFILE_ID] == profileId) {
                prefs.remove(Keys.ACTIVE_PROFILE_ID)
                session.install(null)
                session.seerrCookie = null
            }
        }
        return userId
    }
}

/**
 * This saved profile after [fresh] signed in to it again: the account comes from the new sign-in,
 * everything the household set up on this TV (PIN, limits, preferences, history) stays.
 */
private fun UserProfile.signedInAgainAs(fresh: UserProfile): UserProfile {
    val account = copy(
        name = fresh.name,
        jellyfinUserId = fresh.jellyfinUserId,
        jellyfinToken = fresh.jellyfinToken,
        avatarUrl = fresh.avatarUrl,
        avatarColorHex = fresh.avatarColorHex,
        isAdmin = fresh.isAdmin,
        seerrUserId = fresh.seerrUserId ?: seerrUserId,
        // Re-signing in to the home server must not drop the accounts on other servers.
        serverCredentials = serverCredentials + fresh.serverCredentials
    )
    // Track preferences follow the server until they are changed on this TV.
    return if (hasLocalTrackPreferenceOverride) {
        account
    } else {
        account.copy(
            preferredAudioLang = fresh.preferredAudioLang ?: preferredAudioLang,
            preferredSubtitleLang = fresh.preferredSubtitleLang ?: preferredSubtitleLang,
            subtitleSelectionMode = fresh.subtitleSelectionMode,
            playDefaultAudioTrack = fresh.playDefaultAudioTrack
        )
    }
}
