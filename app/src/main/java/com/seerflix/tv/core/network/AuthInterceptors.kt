package com.seerflix.tv.core.network

import com.seerflix.tv.BuildConfig
import com.seerflix.tv.core.model.ServerScopedId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

internal class JellyfinAuthInterceptor(
    private val prefs: SessionPreferences
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        // Never send the previously active profile's token on sign-in calls: a stale/revoked
        // token must not leak into (or interfere with) a fresh authentication for another user.
        val path = chain.request().url.encodedPath
        val isSignInCall = path.endsWith("/AuthenticateByName", ignoreCase = true) ||
            path.endsWith("/AuthenticateWithQuickConnect", ignoreCase = true) ||
            // Starting / polling Quick Connect is part of signing in too: a token that the server
            // has revoked must not get in the way of signing in again.
            path.endsWith("/QuickConnect/Initiate", ignoreCase = true) ||
            path.endsWith("/QuickConnect/Connect", ignoreCase = true)
        // Each server only ever sees its own token (the routing interceptor tagged the request).
        val serverId = chain.request().tag(JellyfinServerTag::class.java)?.serverId ?: ServerScopedId.HOME
        // Public endpoints (also used to test a URL typed into Server settings, which may be a
        // typo or someone else's host) never get the signed-in profile's token.
        val isPublicProbe = path.endsWith("/System/Info/Public", ignoreCase = true) ||
            path.endsWith("/Users/Public", ignoreCase = true) ||
            path.endsWith("/System/Ping", ignoreCase = true)
        // "Popular in Your Household" reads another profile on this TV with that profile's own
        // token; the override never leaves the device as a header of its own.
        val overrideToken = chain.request().header(JELLYFIN_USER_TOKEN_HEADER)?.takeIf { it.isNotBlank() }
        val token = if (isSignInCall || isPublicProbe) null else overrideToken ?: prefs.tokenFor(serverId)
        val authHeader = buildJellyfinAuthHeader(prefs.cachedDeviceId, token)
        val request = chain.request().newBuilder()
            .removeHeader(JELLYFIN_USER_TOKEN_HEADER)
            .header("Authorization", authHeader)
            .header("Accept", "application/json")
            .build()
        return chain.proceed(request)
    }
}

/** Per-request token override for [JellyfinAuthInterceptor] (stripped before sending). */
const val JELLYFIN_USER_TOKEN_HEADER = "X-Lumen-User-Token"

/**
 * Standard Jellyfin client authorization header value
 * (`MediaBrowser Client="…", Device="…", DeviceId="…", Version="…", Token="…"`).
 */
internal fun buildJellyfinAuthHeader(deviceId: String, token: String?): String = buildString {
    val deviceName = runCatching { android.os.Build.MODEL }
        .getOrNull()
        ?.trim()
        ?.replace(Regex("[^A-Za-z0-9 ._\\-]"), "")
        ?.takeIf { it.isNotBlank() }
        ?: "Google TV"
    append(
        """MediaBrowser Client="Lumen", Device="$deviceName", """ +
            """DeviceId="$deviceId", Version="${BuildConfig.VERSION_NAME}""""
    )
    if (!token.isNullOrBlank()) {
        append(""", Token="$token"""")
    }
}

internal sealed interface SeerrKeyMode {
    /** No API key: the profile's own Seerr session cookie (if any) authenticates the call. */
    data object NONE : SeerrKeyMode

    /** The API key alone, which Seerr treats as its admin (user 1). */
    data object ADMIN : SeerrKeyMode

    /** The API key acting as this Seerr user (`X-API-User`), with that user's permissions. */
    data class AsUser(val seerrUserId: Int) : SeerrKeyMode
}

/** What decides which identity a Seerr call goes out as (see [seerrKeyMode]). */
internal data class SeerrCallIdentity(
    /** [SEERR_SESSION_ONLY_HEADER]: "1" forbids the API key, "0" asks for the admin, null = the profile. */
    val marker: String?,
    val hasApiKey: Boolean,
    val seerrUserId: Int?,
    val profileRestricted: Boolean,
    val profileIsAdmin: Boolean = false,
    val isWrite: Boolean = false
)

/**
 * Which identity a Seerr call goes out as. Seerr lets the API key override the session cookie, so
 * sending it alone made every profile (Kids included) the Seerr admin: auto-approved requests,
 * no quotas, and everyone's requests shown as the admin's.
 */
internal fun seerrKeyMode(call: SeerrCallIdentity): SeerrKeyMode = when {
    !call.hasApiKey || call.marker == "1" -> SeerrKeyMode.NONE
    call.marker == "0" -> SeerrKeyMode.ADMIN
    // The household's Jellyfin admin manages requests (approve / decline) as the Seerr admin.
    call.profileIsAdmin && !call.profileRestricted -> SeerrKeyMode.ADMIN
    call.seerrUserId != null -> SeerrKeyMode.AsUser(call.seerrUserId)
    // Not linked to a Seerr account: Kids / rating-limited profiles may still browse through
    // the key, but never request, approve, decline or report as the admin.
    call.profileRestricted -> if (call.isWrite) SeerrKeyMode.NONE else SeerrKeyMode.ADMIN
    // Unrestricted profiles keep working through the key (the behaviour before 1.0).
    else -> SeerrKeyMode.ADMIN
}

/**
 * True when [url] points at one of the configured Seerr addresses (same scheme, host and port).
 * The API key and session cookie are only ever sent there: OkHttp follows redirects on its own
 * and only strips `Authorization` when the host changes, so a redirect to an SSO portal or any
 * other host would otherwise receive both.
 */
internal fun isConfiguredSeerrHost(url: HttpUrl, candidates: List<String>): Boolean =
    candidates.any { base ->
        val configured = base.trim().toHttpUrlOrNull() ?: return@any false
        configured.scheme == url.scheme &&
            configured.host.equals(url.host, ignoreCase = true) &&
            configured.port == url.port
    }

/**
 * Added as a *network* interceptor so it runs again for every redirect hop and only attaches the
 * key to Seerr itself (see [isConfiguredSeerrHost]).
 *
 * The marker and the read / write distinction come from the call as the app made it, not from the
 * hop: this interceptor strips the marker, and a 302 turns a POST into a GET, so judging the second
 * hop by its own request could hand it the admin key the first one was refused.
 */
internal class SeerrAuthInterceptor(
    private val prefs: SessionPreferences
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val asCalled = chain.call().request()
        val builder = original.newBuilder()
            .removeHeader(SEERR_SESSION_ONLY_HEADER)
            .header("Accept", "application/json")
        // A pasted key with an invisible / non-ASCII character makes OkHttp throw from header(),
        // which kills the process on an async call. Skip it; Seerr then answers 401 instead.
        val apiKey = prefs.cachedSeerrApiKey.trim().takeIf { key -> key.all { it in ' '..'~' } }.orEmpty()
        // Runs for every redirect hop: the key only ever goes to a configured Seerr address.
        val mode = if (!isConfiguredSeerrHost(original.url, prefs.seerrUrlCandidates)) {
            SeerrKeyMode.NONE
        } else {
            seerrKeyMode(
                SeerrCallIdentity(
                    marker = asCalled.header(SEERR_SESSION_ONLY_HEADER),
                    hasApiKey = apiKey.isNotBlank(),
                    seerrUserId = prefs.cachedSeerrUserId,
                    profileRestricted = prefs.cachedProfileRestricted,
                    profileIsAdmin = prefs.cachedProfileIsAdmin,
                    isWrite = isWrite(original) || isWrite(asCalled)
                )
            )
        }
        when (mode) {
            SeerrKeyMode.NONE -> builder.removeHeader("X-Api-Key").removeHeader("X-API-User")
            SeerrKeyMode.ADMIN -> builder.header("X-Api-Key", apiKey).removeHeader("X-API-User")
            is SeerrKeyMode.AsUser ->
                builder
                    .header("X-Api-Key", apiKey)
                    .header("X-API-User", mode.seerrUserId.toString())
        }
        return chain.proceed(builder.build())
    }

    private fun isWrite(request: Request): Boolean =
        !request.method.equals("GET", ignoreCase = true) && !request.method.equals("HEAD", ignoreCase = true)
}

internal class SeerrSessionCookieJar(
    private val prefs: SessionPreferences
) : CookieJar {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val sid = cookies.firstOrNull { it.name == "connect.sid" } ?: return
        if (!isConfiguredSeerrHost(url, prefs.seerrUrlCandidates)) return
        val encoded = "${sid.name}=${sid.value}"
        prefs.setImmediateSeerrCookie(encoded)
        // Sign-in responses belong to the profile being created; AuthRepository persists them via
        // upsertAndActivateProfile. Writing them to the *currently active* profile here would hand
        // the previous profile the new user's Seerr session.
        if (!url.encodedPath.contains("/api/v1/auth/", ignoreCase = true)) {
            scope.launch {
                runCatching { prefs.updateActiveSeerrCookie(encoded) }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        // The cookie jar is consulted for every redirect hop: never hand Seerr's session to a host
        // a redirect points at. The status probe also tests URLs typed into Server settings: don't
        // hand them a session either.
        val mayHaveSession = isConfiguredSeerrHost(url, prefs.seerrUrlCandidates) &&
            !url.encodedPath.endsWith("/api/v1/status")
        val parts = prefs.cachedSeerrCookie?.takeIf { mayHaveSession }?.split("=", limit = 2).orEmpty()
        if (parts.size != 2) return emptyList()
        return listOf(
            Cookie.Builder()
                .name(parts[0])
                .value(parts[1])
                .domain(url.host)
                .path("/")
                .build()
        )
    }
}
