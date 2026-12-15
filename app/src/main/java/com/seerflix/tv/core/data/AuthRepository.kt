package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.ServerConfig
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinAuthRequest
import com.seerflix.tv.core.network.JellyfinQuickConnectAuthRequest
import com.seerflix.tv.core.network.JellyfinQuickConnectState
import com.seerflix.tv.core.network.JellyfinUserDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrJellyfinLoginRequest
import com.seerflix.tv.core.network.SeerrQuickConnectAuthRequest
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val prefs: SessionPreferences,
    private val jellyfinApi: JellyfinApi,
    private val seerrApi: SeerrApi
) {
    val serverConfigFlow: Flow<ServerConfig> = prefs.serverConfigFlow
    val profilesFlow: Flow<List<UserProfile>> = prefs.profilesFlow
    val activeProfileFlow: Flow<UserProfile?> = prefs.activeProfileFlow

    suspend fun warmup() = prefs.warmup()

    suspend fun testAndSaveServers(
        jellyfinUrl: String,
        seerrUrl: String,
        jellyfinLocalUrl: String = "",
        seerrLocalUrl: String = "",
        trustSelfSignedCerts: Boolean = false,
        seerrApiKey: String = ""
    ): Result<Pair<String, String>> {
        // The API clients resolve their base URL from prefs, so the new URLs must be saved to be
        // tested. If the test fails, put back the previous working config so backing out of
        // Settings doesn't leave the app pointed at a broken server.
        val previous = prefs.serverConfigFlow.first()
        var result: Result<Pair<String, String>>? = null
        try {
            result = testAndSaveServersInternal(
                jellyfinUrl, seerrUrl, jellyfinLocalUrl, seerrLocalUrl, trustSelfSignedCerts, seerrApiKey
            )
            if (result.isSuccess) {
                val seerrChanged = previous.seerrUrl != prefs.cachedSeerrUrl ||
                    previous.seerrLocalUrl != prefs.cachedSeerrLocalUrl ||
                    previous.seerrApiKey != prefs.cachedSeerrApiKey
                if (seerrChanged) {
                    // X-API-User ids are per Seerr server: an old id on a new server is someone else.
                    prefs.clearSeerrUserIds()
                    prefs.activeProfileFlow.first()?.let { runCatchingCancellable { linkSeerrAccount(it) } }
                }
            }
            return result
        } finally {
            // Also restore when cancelled mid-test (user pressed Back): result is still null then.
            // First-time setup included: `isConfigured` only checks for a Jellyfin URL, so leaving
            // a URL that just failed saved would skip Setup on the next launch and open an empty
            // profile picker against an unreachable server.
            if (result?.isSuccess != true) {
                withContext(NonCancellable) {
                    prefs.saveServerUrls(
                        jellyfinUrl = previous.jellyfinUrl,
                        seerrUrl = previous.seerrUrl,
                        jellyfinLocalUrl = previous.jellyfinLocalUrl,
                        seerrLocalUrl = previous.seerrLocalUrl,
                        trustSelfSignedCerts = previous.trustSelfSignedCerts,
                        seerrApiKey = previous.seerrApiKey
                    )
                }
            }
        }
    }

    private suspend fun testAndSaveServersInternal(
        jellyfinUrl: String,
        seerrUrl: String,
        jellyfinLocalUrl: String,
        seerrLocalUrl: String,
        trustSelfSignedCerts: Boolean,
        seerrApiKey: String
    ): Result<Pair<String, String>> = runCatchingCancellable {
        prefs.saveServerUrls(
            jellyfinUrl = jellyfinUrl,
            seerrUrl = seerrUrl,
            jellyfinLocalUrl = jellyfinLocalUrl,
            seerrLocalUrl = seerrLocalUrl,
            trustSelfSignedCerts = trustSelfSignedCerts,
            seerrApiKey = seerrApiKey
        )
        val jfInfo = jellyfinApi.getPublicSystemInfo()
        val jfName = jfInfo.serverName ?: "Jellyfin"
        val seerrVer = if (prefs.isSeerrConfigured) {
            val seerrStatus = seerrApi.getStatus()
            seerrStatus.version ?: "Seerr"
        } else {
            "Not Configured (Jellyfin-Only Mode)"
        }
        jfName to seerrVer
    }

    suspend fun fetchPublicUsers(): Result<List<JellyfinUserDto>> = runCatchingCancellable {
        jellyfinApi.getPublicUsers()
    }

    suspend fun signInWithPassword(username: String, password: String): Result<UserProfile> {
        // A failed sign-in (wrong password, cancelled "add profile") must not log the still-active
        // profile out of Seerr for the rest of the session.
        val previousSeerrCookie = prefs.cachedSeerrCookie
        val previousSeerrUserId = prefs.cachedSeerrUserId
        return signInWithPasswordInternal(username, password)
            .onFailure {
                prefs.setImmediateSeerrCookie(previousSeerrCookie)
                prefs.setImmediateSeerrUserId(previousSeerrUserId)
            }
            .onSuccess {
                if (it.hasPin) {
                    prefs.setImmediateSeerrCookie(previousSeerrCookie)
                    prefs.setImmediateSeerrUserId(previousSeerrUserId)
                }
            }
    }

    private suspend fun signInWithPasswordInternal(username: String, password: String): Result<UserProfile> =
        runCatchingCancellable {
            prefs.setImmediateSeerrCookie(null)
            prefs.setImmediateSeerrUserId(null)
            val jfAuth = jellyfinApi.authenticateByName(
                JellyfinAuthRequest(username = username.trim(), password = password)
            )
            val activeJfBase = prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }
            var seerrUserId: Int? = null
            if (prefs.isSeerrConfigured) {
                // Best-effort Seerr v3+ login using the same Jellyfin credentials
                val primaryAttempt = runCatchingCancellable {
                    seerrApi.loginWithJellyfin(
                        SeerrJellyfinLoginRequest(username = username.trim(), password = password)
                    )
                }
                seerrUserId = primaryAttempt.getOrNull()?.id
                if (primaryAttempt.isFailure && activeJfBase.isNotBlank()) {
                    seerrUserId = runCatchingCancellable {
                        seerrApi.loginWithJellyfin(
                            SeerrJellyfinLoginRequest(
                                username = username.trim(),
                                password = password,
                                hostname = activeJfBase
                            )
                        )
                    }.getOrNull()?.id
                }
            }
            // AuthenticateByName returns the user's Configuration. If it ever doesn't, the sync that runs
            // once this profile is active fills the track defaults in (a lookup here would still go out
            // with the previous profile's token).
            val serverCfg = jfAuth.user.configuration
            val profile = UserProfile(
                id = jfAuth.user.id,
                name = jfAuth.user.name,
                jellyfinUserId = jfAuth.user.id,
                jellyfinToken = jfAuth.accessToken,
                avatarUrl = jfAuth.user.primaryImageTag?.let {
                    MediaImageUrls.jellyfinUserAvatar(activeJfBase, jfAuth.user.id)
                },
                avatarColorHex = pickNetflixAvatarColor(jfAuth.user.name),
                seerrCookie = prefs.cachedSeerrCookie,
                seerrUserId = seerrUserId,
                isAdmin = jfAuth.user.policy?.isAdministrator == true,
                preferredAudioLang = serverCfg?.audioLanguagePreference?.takeIf { it.isNotBlank() },
                preferredSubtitleLang = serverCfg?.subtitleLanguagePreference?.takeIf { it.isNotBlank() },
                subtitleSelectionMode = com.seerflix.tv.core.player.SubtitleTrackSelector.fromJellyfinSubtitleMode(
                    serverCfg?.subtitleMode
                ),
                playDefaultAudioTrack = serverCfg?.playDefaultAudioTrack ?: true
            )
            // The stored copy: PIN-locked profiles come back with hasPin and are not active yet.
            prefs.upsertAndActivateProfile(profile)
        }

    suspend fun initiateQuickConnect(): Result<JellyfinQuickConnectState> = runCatchingCancellable {
        val seerrQc = if (prefs.isSeerrConfigured) {
            runCatchingCancellable { seerrApi.initiateQuickConnect() }.getOrNull()
        } else {
            null
        }
        if (seerrQc != null) {
            JellyfinQuickConnectState(
                secret = seerrQc.secret,
                code = seerrQc.code,
                authenticated = false
            )
        } else {
            jellyfinApi.initiateQuickConnect()
        }
    }

    suspend fun pollAndCompleteQuickConnect(secret: String): Result<UserProfile?> {
        val previousSeerrCookie = prefs.cachedSeerrCookie
        val previousSeerrUserId = prefs.cachedSeerrUserId
        return pollAndCompleteQuickConnectInternal(secret)
            .onFailure {
                prefs.setImmediateSeerrCookie(previousSeerrCookie)
                prefs.setImmediateSeerrUserId(previousSeerrUserId)
            }
            // A PIN-locked profile isn't activated yet (see upsertAndActivateProfile): the
            // still-active profile keeps its own Seerr session until the PIN is entered.
            .onSuccess {
                if (it?.hasPin == true) {
                    prefs.setImmediateSeerrCookie(previousSeerrCookie)
                    prefs.setImmediateSeerrUserId(previousSeerrUserId)
                }
            }
    }

    private suspend fun pollAndCompleteQuickConnectInternal(secret: String): Result<UserProfile?> =
        runCatchingCancellable {
            val seerrCheck = if (prefs.isSeerrConfigured) {
                runCatchingCancellable { seerrApi.checkQuickConnect(secret) }.getOrNull()
            } else {
                null
            }
            val isReady = seerrCheck?.authenticated ?: jellyfinApi.checkQuickConnect(secret).authenticated
            if (!isReady) return@runCatchingCancellable null

            prefs.setImmediateSeerrCookie(null)
            prefs.setImmediateSeerrUserId(null)
            val jfAuth = jellyfinApi.authenticateWithQuickConnect(
                JellyfinQuickConnectAuthRequest(secret = secret)
            )
            val seerrUserId = if (prefs.isSeerrConfigured) {
                runCatchingCancellable {
                    seerrApi.authenticateQuickConnect(SeerrQuickConnectAuthRequest(secret = secret))
                }.getOrNull()?.id
            } else {
                null
            }

            val activeJfBase = prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }
            // AuthenticateByName returns the user's Configuration. If it ever doesn't, the sync that runs
            // once this profile is active fills the track defaults in (a lookup here would still go out
            // with the previous profile's token).
            val serverCfg = jfAuth.user.configuration
            val profile = UserProfile(
                id = jfAuth.user.id,
                name = jfAuth.user.name,
                jellyfinUserId = jfAuth.user.id,
                jellyfinToken = jfAuth.accessToken,
                avatarUrl = jfAuth.user.primaryImageTag?.let {
                    MediaImageUrls.jellyfinUserAvatar(activeJfBase, jfAuth.user.id)
                },
                avatarColorHex = pickNetflixAvatarColor(jfAuth.user.name),
                seerrCookie = prefs.cachedSeerrCookie,
                seerrUserId = seerrUserId,
                isAdmin = jfAuth.user.policy?.isAdministrator == true,
                preferredAudioLang = serverCfg?.audioLanguagePreference?.takeIf { it.isNotBlank() },
                preferredSubtitleLang = serverCfg?.subtitleLanguagePreference?.takeIf { it.isNotBlank() },
                subtitleSelectionMode = com.seerflix.tv.core.player.SubtitleTrackSelector.fromJellyfinSubtitleMode(
                    serverCfg?.subtitleMode
                ),
                playDefaultAudioTrack = serverCfg?.playDefaultAudioTrack ?: true
            )
            // The stored copy: PIN-locked profiles come back with hasPin and are not active yet.
            prefs.upsertAndActivateProfile(profile)
        }

    /**
     * Pulls Jellyfin's `/Users/{userId}` configuration (AudioLanguagePreference,
     * SubtitleLanguagePreference, SubtitleMode, PlayDefaultAudioTrack) as defaults whenever the
     * active local profile has not explicitly overridden track preferences.
     */
    suspend fun syncUserConfigurationFromServer() {
        val profile = prefs.activeProfileFlow.first() ?: return
        runCatchingCancellable { linkSeerrAccount(profile) }
        if (profile.jellyfinUserId.isBlank() || profile.hasLocalTrackPreferenceOverride) return
        val cfg = runCatchingCancellable {
            jellyfinApi.getUser(profile.jellyfinUserId).configuration
        }.getOrNull() ?: return
        prefs.applyServerTrackDefaults(
            profileId = profile.id,
            audioLang = cfg.audioLanguagePreference,
            subtitleLang = cfg.subtitleLanguagePreference,
            subtitleMode = com.seerflix.tv.core.player.SubtitleTrackSelector.fromJellyfinSubtitleMode(cfg.subtitleMode),
            playDefaultAudioTrack = cfg.playDefaultAudioTrack
        )
    }

    /**
     * Profiles signed in before 1.0 don't know their Seerr user id, so the API key acted as the
     * Seerr admin for them. Look it up once: from the profile's own Seerr session, else (admin key)
     * by matching the Jellyfin user id in Seerr's user list.
     */
    private suspend fun linkSeerrAccount(profile: com.seerflix.tv.core.model.UserProfile) {
        if (profile.seerrUserId != null || !prefs.isSeerrConfigured) return
        val fromSession = if (!profile.seerrCookie.isNullOrBlank()) {
            runCatchingCancellable { seerrApi.getMeFromSession() }.getOrNull()
                ?.takeIf { it.jellyfinUsername == null || it.jellyfinUsername.equals(profile.name, ignoreCase = true) }
                ?.id
        } else {
            null
        }
        val id = fromSession ?: if (prefs.cachedSeerrApiKey.isNotBlank()) {
            runCatchingCancellable { seerrApi.listUsers() }.getOrNull()?.results
                ?.firstOrNull { sameJellyfinId(it.jellyfinUserId, profile.jellyfinUserId) }
                ?.id
        } else {
            null
        }
        if (id != null) prefs.updateProfileSeerrUserId(profile.id, id)
    }

    private fun sameJellyfinId(a: String?, b: String): Boolean =
        !a.isNullOrBlank() && a.replace("-", "").equals(b.replace("-", ""), ignoreCase = true)

    suspend fun switchProfile(profileId: String) {
        // No server sync here: MainActivity's LaunchedEffect(activeProfile?.jellyfinToken) runs
        // syncUserConfigurationFromServer() in the background, so a dead server can't hold up
        // navigation for the full network timeout.
        prefs.setActiveProfile(profileId)
    }

    suspend fun clearActiveProfile() {
        prefs.setActiveProfile(null)
    }

    suspend fun removeProfile(profileId: String) {
        prefs.removeProfile(profileId)
    }

    suspend fun updateProfilePreferences(profile: UserProfile) {
        prefs.updateProfilePreferences(profile)
    }

    /** Atomic change of a few fields of [profileId] (see [SessionPreferences.updateProfile]). */
    suspend fun updateProfile(profileId: String, transform: (UserProfile) -> UserProfile) {
        prefs.updateProfile(profileId, transform)
    }

    suspend fun updateSubtitleAppearance(fontScale: Float, backgroundAlpha: Float) {
        prefs.updateSubtitleAppearance(fontScale, backgroundAlpha)
    }

    suspend fun updateSubtitleStyle(
        textColor: com.seerflix.tv.core.model.SubtitleTextColor? = null,
        edgeStyle: com.seerflix.tv.core.model.SubtitleEdgeStyle? = null,
        position: com.seerflix.tv.core.model.SubtitlePosition? = null
    ) {
        prefs.updateSubtitleStyle(textColor, edgeStyle, position)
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
        prefs.updatePlaybackPreferences(
            autoSkipIntro = autoSkipIntro,
            autoSkipRecap = autoSkipRecap,
            frameRateMatchMode = frameRateMatchMode,
            audioPassthroughEnabled = audioPassthroughEnabled,
            stereoDownmixEnabled = stereoDownmixEnabled,
            assSubtitleMode = assSubtitleMode,
            subtitleSelectionMode = subtitleSelectionMode,
            bingeLimitEpisodes = bingeLimitEpisodes,
            mergeNextUpIntoContinueWatching = mergeNextUpIntoContinueWatching,
            screensaverTimeoutMinutes = screensaverTimeoutMinutes,
            cinemaIntrosEnabled = cinemaIntrosEnabled,
            themeSongsEnabled = themeSongsEnabled,
            nightModeEnabled = nightModeEnabled,
            personalizedRowOrder = personalizedRowOrder
        )
    }

    suspend fun updateActiveUiPreset(preset: UiPreset) {
        prefs.updateActiveUiPreset(preset)
    }

    fun verifyProfilePin(profile: UserProfile, enteredPin: String): Boolean {
        return SessionPreferences.verifyPin(profile.pinHash, enteredPin)
    }

    private fun pickNetflixAvatarColor(name: String): Long {
        val palette = listOf(
            0xFFE50914L, // Netflix Red
            0xFF0071EBL, // Cobalt Blue
            0xFFE87C03L, // Amber
            0xFF46D369L, // Emerald
            0xFF9B51E0L // Violet
        )
        // floorMod: Int.MIN_VALUE.absoluteValue is still negative and would index out of bounds.
        val idx = Math.floorMod(name.hashCode(), palette.size)
        return palette[idx]
    }
}
