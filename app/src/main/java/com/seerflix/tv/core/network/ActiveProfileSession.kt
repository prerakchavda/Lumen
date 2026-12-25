package com.seerflix.tv.core.network

import com.seerflix.tv.core.model.ServerCredentials
import com.seerflix.tv.core.model.UserProfile

/**
 * What the network layer and the player need to know about the active profile without reading the
 * disk. Kept in step by [ProfilePreferencesStore]: every write to the active profile is visible
 * here as soon as it is made, not only once a collector of the profile flow has run.
 */
internal class ActiveProfileSession(private val directory: ServerDirectory) {
    @Volatile
    var profileId: String? = null
        private set

    @Volatile
    var token: String? = null
        private set

    @Volatile
    var seerrCookie: String? = null

    /** The profile's Seerr user id (null = not known yet). */
    @Volatile
    var seerrUserId: Int? = null

    /** Kids / rating-limited profile: never lets the admin API key act on its behalf. */
    @Volatile
    var isRestricted: Boolean = false
        private set

    /** The profile is a Jellyfin administrator (and not restricted). */
    @Volatile
    var isAdmin: Boolean = false
        private set

    /** The profile's accounts on the extra servers, by server id. */
    @Volatile
    var serverCredentials: Map<String, ServerCredentials> = emptyMap()
        private set

    /** The profile's user id on the home server. */
    @Volatile
    var homeUserId: String = ""
        private set

    @Volatile
    var metadataLanguage: String = DEFAULT_LANGUAGE
        private set

    @Volatile
    var uiLanguage: String = DEFAULT_LANGUAGE
        private set

    @Volatile
    var audioPassthroughEnabled: Boolean = true
        private set

    /** [profile] became the active one (null = nobody). Its Seerr cookie is up to the caller. */
    fun install(profile: UserProfile?) {
        token = profile?.jellyfinToken
        seerrUserId = profile?.seerrUserId
        refresh(profile)
    }

    /** The active profile was changed: everything but its sign-in on the home server and Seerr. */
    fun refresh(profile: UserProfile?) {
        profileId = profile?.id
        isRestricted = profile?.isRestricted == true
        isAdmin = profile?.isAdmin == true
        audioPassthroughEnabled = profile?.audioPassthroughEnabled ?: true
        if (profile != null) installLanguages(profile)
        val credentials = profile?.serverCredentials.orEmpty()
        val userId = profile?.jellyfinUserId.orEmpty()
        if (credentials != serverCredentials || userId != homeUserId) {
            serverCredentials = credentials
            homeUserId = userId
            directory.bumpRevision()
        }
    }

    /** Null goes back to the default language. */
    fun installLanguages(profile: UserProfile?) {
        metadataLanguage = profile?.metadataLanguage.orEmpty().ifBlank { DEFAULT_LANGUAGE }
        uiLanguage = profile?.uiLanguage.orEmpty().ifBlank { DEFAULT_LANGUAGE }
    }

    private companion object {
        const val DEFAULT_LANGUAGE = "en"
    }
}
