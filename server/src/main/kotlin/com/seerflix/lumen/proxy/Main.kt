package com.seerflix.lumen.proxy

import com.seerflix.lumen.proxy.sources.ProwlarrSource
import com.seerflix.lumen.proxy.sources.TorrentSource
import com.seerflix.lumen.proxy.sources.TorrentioSource
import com.seerflix.lumen.proxy.torbox.EpisodeStreamResolver
import com.seerflix.lumen.proxy.torbox.TorBoxClient
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import okhttp3.OkHttpClient
import org.slf4j.LoggerFactory
import java.util.concurrent.TimeUnit

fun main() {
    val log = LoggerFactory.getLogger("lumen-proxy")
    val config = ProxyConfig.load()
    val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val sources: List<TorrentSource> = config.sources.mapNotNull { name ->
        when (name) {
            "torrentio" -> TorrentioSource(config.torrentioBaseUrl, http)
            "prowlarr" -> {
                val url = config.prowlarrUrl
                val key = config.prowlarrApiKey
                if (url == null || key == null) {
                    log.warn("prowlarr listed in TORRENT_SOURCES but PROWLARR_URL / PROWLARR_API_KEY are not set; skipping")
                    null
                } else ProwlarrSource(url, key, http)
            }
            else -> {
                log.warn("Unknown torrent source '{}' in TORRENT_SOURCES; skipping", name)
                null
            }
        }
    }
    require(sources.isNotEmpty()) { "No usable torrent sources configured (TORRENT_SOURCES)" }

    val resolver = EpisodeStreamResolver(
        torBox = TorBoxClient(config.torBoxApiKey, httpClient = http),
        sources = sources,
        maxFileBytes = config.maxFileBytes
    )
    log.info("Lumen TorBox proxy on {}:{} (sources: {})", config.host, config.port, sources.joinToString { it.name })
    embeddedServer(CIO, host = config.host, port = config.port) {
        lumenProxyModule(config.proxyToken, resolver)
    }.start(wait = true)
}
