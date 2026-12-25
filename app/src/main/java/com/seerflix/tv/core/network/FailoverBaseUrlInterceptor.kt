package com.seerflix.tv.core.network

import com.seerflix.tv.core.model.ServerScopedId
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

/** Which Jellyfin server a request is for; set by the routing interceptor for the ones after it. */
internal data class JellyfinServerTag(val serverId: String)

/** Placeholder base URL of the Retrofit instance for [serverId]; the host names the server. */
internal fun jellyfinPlaceholderBaseUrl(serverId: String): String =
    if (serverId == ServerScopedId.HOME) {
        "http://$JELLYFIN_PLACEHOLDER_HOST/"
    } else {
        "http://$serverId.$JELLYFIN_PLACEHOLDER_HOST/"
    }

/** Inverse of [jellyfinPlaceholderBaseUrl]: the server a placeholder host stands for. */
internal fun serverIdForPlaceholderHost(host: String): String {
    val suffix = ".$JELLYFIN_PLACEHOLDER_HOST"
    return if (host.endsWith(suffix, ignoreCase = true)) {
        host.substring(0, host.length - suffix.length)
    } else {
        ServerScopedId.HOME
    }
}

private const val JELLYFIN_PLACEHOLDER_HOST = "jellyfin.local"

/** Extra servers get tighter timeouts than the home server so a slow one can't hold up a screen. */
private const val EXTRA_SERVER_CONNECT_TIMEOUT_S = 5
private const val EXTRA_SERVER_READ_TIMEOUT_S = 20

/** Private LAN IPs respond in milliseconds when reachable; cap failover stall when off-LAN. */
private const val LAN_FAILOVER_CONNECT_TIMEOUT_S = 3

private const val IPV4_OCTETS = 4
private const val MAX_OCTET = 255

/** RFC 1918 and link-local IPv4 addresses, and `.local` / `.lan` names. Never does a DNS lookup. */
internal fun isPrivateLanHost(host: String): Boolean {
    val h = host.trim().lowercase()
    if (h.endsWith(".local") || h.endsWith(".lan")) return true
    val octets = h.split('.').map { part -> part.toIntOrNull()?.takeIf { it in 0..MAX_OCTET } }
    val bytes = octets.filterNotNull().map { it.toByte() }.toByteArray()
    return octets.size == IPV4_OCTETS && bytes.size == IPV4_OCTETS &&
        InetAddress.getByAddress(bytes).let { it.isSiteLocalAddress || it.isLinkLocalAddress }
}

/**
 * Whether a failed attempt may be repeated on the next candidate URL: always for reads, and for
 * writes only when the request provably never reached a server (it failed while connecting).
 */
internal fun isSafeToRetryElsewhere(method: String, error: IOException): Boolean {
    if (method.equals("GET", ignoreCase = true) || method.equals("HEAD", ignoreCase = true)) return true
    return when (error) {
        is ConnectException,
        is UnknownHostException,
        is NoRouteToHostException,
        is SSLHandshakeException,
        // e.g. a domain certificate on the https://<LAN IP> address: fails before anything is sent.
        is SSLPeerUnverifiedException -> true
        is SocketTimeoutException -> error.message.orEmpty().contains("connect", ignoreCase = true)
        else -> false
    }
}

/**
 * Rewrites the placeholder base URL to the real one, trying each candidate in turn (LAN, then
 * remote). [candidatesProvider] / [onResolvedUrl] receive the id of the server the request is for:
 * always [ServerScopedId.HOME] unless [resolveServerFromHost] is set (the Jellyfin client), in which
 * case it is read from the placeholder host of the per-server Retrofit instance.
 */
internal class FailoverBaseUrlInterceptor(
    private val resolveServerFromHost: Boolean = false,
    private val candidatesProvider: (serverId: String) -> List<String>,
    private val onResolvedUrl: (serverId: String, url: String) -> Unit
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val serverId = if (resolveServerFromHost) serverIdForPlaceholderHost(original.url.host) else ServerScopedId.HOME
        val candidates = candidatesProvider(serverId)
        if (candidates.isEmpty()) {
            throw IOException("Server URL is not configured")
        }
        val isExtraServer = serverId != ServerScopedId.HOME
        val baseChain = if (isExtraServer) {
            chain.withConnectTimeout(EXTRA_SERVER_CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
                .withReadTimeout(EXTRA_SERVER_READ_TIMEOUT_S, TimeUnit.SECONDS)
        } else {
            chain
        }

        var lastError: IOException? = null
        for ((idx, rawBase) in candidates.withIndex()) {
            val targetBase = rawBase.toHttpUrlOrNull() ?: continue
            val hasFallback = idx < candidates.lastIndex
            val effectiveChain = if (hasFallback && isPrivateLanHost(targetBase.host)) {
                baseChain.withConnectTimeout(LAN_FAILOVER_CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
            } else {
                baseChain
            }
            val updated = rewriteRequestUrl(original, targetBase).newBuilder()
                .tag(JellyfinServerTag::class.java, JellyfinServerTag(serverId))
                .build()
            try {
                val response = effectiveChain.proceed(updated)
                onResolvedUrl(serverId, rawBase)
                return response
            } catch (io: IOException) {
                lastError = io
                // A cancelled call must not fan out to the next candidate URL.
                if (idx == candidates.lastIndex || chain.call().isCanceled()) throw io
                // A POST that may already have reached the server (e.g. a Seerr request that
                // timed out waiting on Sonarr) must not be sent again to the next address: the
                // user then gets "already requested" for a request that worked.
                if (!isSafeToRetryElsewhere(original.method, io)) throw io
            }
        }
        throw lastError ?: IOException("Unable to reach server URL")
    }

    private fun rewriteRequestUrl(original: Request, targetBase: HttpUrl): Request {
        val baseSegments = targetBase.pathSegments.filter { it.isNotEmpty() }
        val newUrlBuilder = original.url.newBuilder()
            .scheme(targetBase.scheme)
            .host(targetBase.host)
            .port(targetBase.port)

        if (baseSegments.isNotEmpty()) {
            val existingSegments = original.url.pathSegments.filter { it.isNotEmpty() }
            newUrlBuilder.encodedPath("/")
            (baseSegments + existingSegments).forEach { seg ->
                newUrlBuilder.addPathSegment(seg)
            }
        }

        return original.newBuilder()
            .url(newUrlBuilder.build())
            .build()
    }
}
