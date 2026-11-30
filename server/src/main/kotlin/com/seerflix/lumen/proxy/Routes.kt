package com.seerflix.lumen.proxy

import com.seerflix.lumen.proxy.torbox.ClientCaps
import com.seerflix.lumen.proxy.torbox.EpisodeStream
import com.seerflix.lumen.proxy.torbox.EpisodeStreamResolver
import com.seerflix.lumen.proxy.torbox.ResolveOutcome
import com.seerflix.lumen.proxy.torbox.TorBoxException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.origin
import io.ktor.server.response.respond
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.net.InetAddress
import java.security.MessageDigest

/** Response of GET /api/v1/torbox/episode-stream. [status] is one of the STATUS_* values. */
@Serializable
data class EpisodeStreamResponse(
    val status: String,
    val message: String? = null,
    val stream: EpisodeStream? = null
)

const val STATUS_OK = "ok"
const val STATUS_NOT_CACHED = "not_cached"
const val STATUS_NO_RELEASES = "no_releases"
const val STATUS_BAD_REQUEST = "bad_request"
const val STATUS_UNAUTHORIZED = "unauthorized"
const val STATUS_UPSTREAM_ERROR = "upstream_error"

private val IMDB_ID = Regex("^tt\\d{5,10}$")

fun Application.lumenProxyModule(proxyToken: String, resolver: EpisodeStreamResolver) {
    val log = LoggerFactory.getLogger("lumen-proxy")
    install(ContentNegotiation) {
        json(Json { encodeDefaults = true; explicitNulls = false })
    }
    routing {
        get("/health") { call.respond(mapOf("status" to "ok")) }

        get("/api/v1/torbox/episode-stream") {
            if (!call.isAuthorized(proxyToken)) {
                call.respond(HttpStatusCode.Unauthorized, EpisodeStreamResponse(STATUS_UNAUTHORIZED, "Missing or wrong proxy token"))
                return@get
            }
            val q = call.request.queryParameters
            val imdbId = q["imdbId"]?.trim()
            val season = q["season"]?.toIntOrNull()
            val episode = q["episode"]?.toIntOrNull()
            if (imdbId == null || !IMDB_ID.matches(imdbId) || season == null || season !in 0..99 || episode == null || episode !in 1..999) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    EpisodeStreamResponse(STATUS_BAD_REQUEST, "imdbId (tt…), season (0-99) and episode (1-999) are required")
                )
                return@get
            }
            val caps = ClientCaps(hevc = q["hevc"]?.toBooleanStrictOrNull() ?: false)
            val outcome = try {
                resolver.resolve(imdbId, season, episode, caps, call.publicClientIp())
            } catch (e: TorBoxException) {
                log.warn("TorBox error for {} S{}E{}: {}", imdbId, season, episode, e.message)
                call.respond(HttpStatusCode.BadGateway, EpisodeStreamResponse(STATUS_UPSTREAM_ERROR, e.message))
                return@get
            } catch (e: java.io.IOException) {
                log.warn("Network error for {} S{}E{}: {}", imdbId, season, episode, e.message)
                call.respond(HttpStatusCode.BadGateway, EpisodeStreamResponse(STATUS_UPSTREAM_ERROR, "Could not reach TorBox"))
                return@get
            }
            when (outcome) {
                is ResolveOutcome.Found -> call.respond(EpisodeStreamResponse(STATUS_OK, stream = outcome.stream))
                ResolveOutcome.NoReleases -> call.respond(
                    HttpStatusCode.NotFound,
                    EpisodeStreamResponse(STATUS_NO_RELEASES, "No releases found for this episode")
                )
                is ResolveOutcome.NotCached -> call.respond(
                    HttpStatusCode.NotFound,
                    EpisodeStreamResponse(STATUS_NOT_CACHED, "No cached 1080p stream found")
                )
            }
        }
    }
}

private fun RoutingCall.isAuthorized(expected: String): Boolean {
    val header = request.headers[HttpHeaders.Authorization] ?: return false
    val token = header.removePrefix("Bearer").trim()
    return MessageDigest.isEqual(token.toByteArray(), expected.toByteArray())
}

/** The caller's IP when it is public, so TorBox can pick a nearby CDN. LAN callers send none. */
private fun RoutingCall.publicClientIp(): String? {
    val forwarded = request.headers["X-Forwarded-For"]?.substringBefore(',')?.trim()
    val ip = forwarded?.takeIf { it.isNotEmpty() } ?: request.origin.remoteAddress
    return runCatching {
        val addr = InetAddress.getByName(ip)
        ip.takeUnless { addr.isSiteLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress }
    }.getOrNull()
}
