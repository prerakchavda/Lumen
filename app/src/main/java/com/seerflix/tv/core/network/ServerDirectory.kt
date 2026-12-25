package com.seerflix.tv.core.network

import com.seerflix.tv.core.model.JellyfinServer
import com.seerflix.tv.core.model.ServerConfig
import com.seerflix.tv.core.model.ServerScopedId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * In-memory copy of the configured servers, for the network layer: which addresses to try, which
 * one last worked and whose certificates are accepted. [ServerPreferencesStore] keeps it in step
 * with what is saved.
 */
internal class ServerDirectory {
    /** The home Jellyfin server and Seerr as last loaded or saved (the device id is not kept here). */
    @Volatile
    var config = ServerConfig()
        private set

    @Volatile
    var resolvedJellyfinUrl: String = ""

    @Volatile
    var resolvedSeerrUrl: String = ""

    /** Every configured server, home first. */
    @Volatile
    var servers: List<JellyfinServer> = emptyList()
        private set

    /**
     * A server that is being added (URL tested, not signed in yet). It can be reached through the
     * network layer like a saved one, but nothing is persisted until sign-in succeeds.
     */
    @Volatile
    var draftServer: JellyfinServer? = null

    private val revisionCounter = AtomicInteger()
    val revision: Int get() = revisionCounter.get()

    private val resolvedServerUrls = ConcurrentHashMap<String, String>()

    /** Hosts whose certificates are accepted as-is (the per-server "trust self-signed" toggle). */
    @Volatile
    private var selfSignedHosts: Set<String> = emptySet()

    val anySelfSignedTrusted: Boolean
        get() = selfSignedHosts.isNotEmpty() || draftServer?.trustSelfSignedCerts == true

    fun bumpRevision() {
        revisionCounter.incrementAndGet()
    }

    fun installConfig(updated: ServerConfig) {
        config = updated
        if (resolvedJellyfinUrl.isBlank() || resolvedJellyfinUrl !in updated.jellyfinCandidates) {
            resolvedJellyfinUrl = updated.jellyfinCandidates.firstOrNull().orEmpty()
        }
        if (resolvedSeerrUrl.isBlank() || resolvedSeerrUrl !in updated.seerrCandidates) {
            resolvedSeerrUrl = updated.seerrCandidates.firstOrNull().orEmpty()
        }
        rebuildSelfSignedHosts()
    }

    fun installServers(updated: List<JellyfinServer>) {
        if (updated != servers) {
            servers = updated
            bumpRevision()
        }
        rebuildSelfSignedHosts()
    }

    fun serverById(serverId: String): JellyfinServer? =
        draftServer?.takeIf { it.id == serverId } ?: servers.firstOrNull { it.id == serverId }

    /** Base URLs to try for [serverId]: the one that last worked, then LAN, then remote. */
    fun urlCandidatesFor(serverId: String): List<String> {
        if (serverId == ServerScopedId.HOME) {
            return (listOf(resolvedJellyfinUrl, config.jellyfinLocalUrl, config.jellyfinUrl))
                .filter { it.isNotBlank() }.distinct()
        }
        val candidates = serverById(serverId)?.candidates.orEmpty()
        val resolved = resolvedServerUrls[serverId]?.takeIf { it.isNotBlank() && it in candidates }
        return (listOfNotNull(resolved) + candidates).distinct()
    }

    fun onResolvedUrl(serverId: String, url: String) {
        if (serverId == ServerScopedId.HOME) resolvedJellyfinUrl = url else resolvedServerUrls[serverId] = url
    }

    fun forgetResolvedUrl(serverId: String) {
        resolvedServerUrls.remove(serverId)
    }

    fun trustsSelfSignedHost(host: String): Boolean {
        val h = host.lowercase()
        return h in selfSignedHosts || (draftServer?.trustSelfSignedCerts == true && isDraftHost(h))
    }

    /** [host] belongs to the server being added right now. */
    fun isDraftHost(host: String): Boolean =
        draftServer?.candidates?.any { SessionPreferences.hostOf(it) == host.lowercase() } == true

    private fun rebuildSelfSignedHosts() {
        val current = config
        // The home toggle covers the home Jellyfin server and Seerr, as it always has.
        val home = (current.jellyfinCandidates + current.seerrCandidates).takeIf { current.trustSelfSignedCerts }
        val extra = servers.filter { !it.isHome && it.trustSelfSignedCerts }.flatMap { it.candidates }
        selfSignedHosts = (home.orEmpty() + extra).mapNotNullTo(HashSet()) { SessionPreferences.hostOf(it) }
    }
}
