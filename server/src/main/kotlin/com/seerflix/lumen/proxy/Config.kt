package com.seerflix.lumen.proxy

import java.io.File

data class ProxyConfig(
    val torBoxApiKey: String,
    val proxyToken: String,
    val host: String,
    val port: Int,
    val maxFileBytes: Long,
    val sources: List<String>,
    val torrentioBaseUrl: String,
    val prowlarrUrl: String?,
    val prowlarrApiKey: String?
) {
    companion object {
        /** Real environment variables win over a .env file in the working directory. */
        fun load(env: Map<String, String> = System.getenv(), dotEnv: File = File(".env")): ProxyConfig {
            val merged = parseDotEnv(dotEnv) + env.filterValues { it.isNotBlank() }
            fun get(key: String) = merged[key]?.trim()?.takeIf { it.isNotEmpty() }
            fun require(key: String) = get(key) ?: error("$key is not set (see server/.env.example)")

            val maxGb = get("TORBOX_MAX_FILE_GB")?.toDoubleOrNull() ?: 8.0
            return ProxyConfig(
                torBoxApiKey = require("TORBOX_API_KEY"),
                proxyToken = require("LUMEN_PROXY_TOKEN").also {
                    check(it.length >= 16) { "LUMEN_PROXY_TOKEN must be at least 16 characters" }
                },
                host = get("HOST") ?: "0.0.0.0",
                port = get("PORT")?.toIntOrNull() ?: 8787,
                maxFileBytes = (maxGb * (1L shl 30)).toLong(),
                sources = (get("TORRENT_SOURCES") ?: "torrentio").split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() },
                torrentioBaseUrl = get("TORRENTIO_BASE_URL") ?: "https://torrentio.strem.fun",
                prowlarrUrl = get("PROWLARR_URL"),
                prowlarrApiKey = get("PROWLARR_API_KEY")
            )
        }

        fun parseDotEnv(file: File): Map<String, String> {
            if (!file.isFile) return emptyMap()
            return file.readLines().mapNotNull { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#") || !line.contains('=')) return@mapNotNull null
                val key = line.substringBefore('=').removePrefix("export ").trim()
                val value = line.substringAfter('=').trim().removeSurrounding("\"").removeSurrounding("'")
                key to value
            }.toMap()
        }
    }
}
