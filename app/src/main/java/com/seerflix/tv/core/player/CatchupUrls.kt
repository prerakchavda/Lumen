package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.CatchupMode
import com.seerflix.tv.core.model.LiveTvSettings
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Builds a provider archive ("catch-up") URL for a past programme from the channel's live URL.
 * Jellyfin doesn't keep an M3U's catch-up attributes, so the archive URL is derived the way IPTV
 * players do for the common panels (Xtream Codes, Flussonic) or from a user template.
 */
object CatchupUrls {

    /** An Xtream Codes live URL taken apart. */
    data class XtreamStream(
        val base: String,
        val username: String,
        val password: String,
        val streamId: String,
        val isHls: Boolean
    ) {
        /** The panel's API (its `server_info.timezone` is the zone archive times are given in). */
        val apiUrl: String get() = "$base/player_api.php?username=${enc(username)}&password=${enc(password)}"
    }

    private fun enc(value: String) = java.net.URLEncoder.encode(value, "UTF-8")

    private val STREAM_ID = Regex("^(\\d+)(?:\\.(\\w+))?$")

    /**
     * `http://host:port/live/USER/PASS/ID.ts` (or `.m3u8`), or the short form
     * `http://host:port/USER/PASS/ID`. Null for any other URL.
     */
    fun parseXtream(liveUrl: String): XtreamStream? {
        val url = liveUrl.toHttpUrlOrNull() ?: return null
        val segs = url.pathSegments.filter { it.isNotEmpty() }
        val parts = when {
            segs.size == 4 && segs[0].equals("live", ignoreCase = true) -> segs.drop(1)
            segs.size == 3 -> segs
            else -> return null
        }
        val m = STREAM_ID.matchEntire(parts[2]) ?: return null
        val ext = m.groupValues[2].lowercase()
        if (ext.isNotEmpty() && ext !in setOf("ts", "m3u8", "mpegts")) return null
        val port = if (url.port == okhttp3.HttpUrl.defaultPort(url.scheme)) "" else ":${url.port}"
        return XtreamStream(
            base = "${url.scheme}://${url.host}$port",
            username = parts[0],
            password = parts[1],
            streamId = m.groupValues[1],
            isHls = ext == "m3u8"
        )
    }

    private val XTREAM_TIME = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")

    /**
     * Xtream timeshift URL: `/timeshift/USER/PASS/MINUTES/YYYY-MM-DD:HH-MM/ID.ts`, with the start in
     * the panel's own time zone ([zone]; UTC when it isn't known).
     */
    fun xtreamArchive(stream: XtreamStream, startMs: Long, endMs: Long, zone: ZoneId?): String {
        val minutes = ((endMs - startMs + 59_999L) / 60_000L).coerceAtLeast(1L)
        val start = XTREAM_TIME.format(Instant.ofEpochMilli(startMs).atZone(zone ?: ZoneOffset.UTC))
        val ext = if (stream.isHls) "m3u8" else "ts"
        return "${stream.base}/timeshift/${stream.username}/${stream.password}/$minutes/$start/${stream.streamId}.$ext"
    }

    private val FLUSSONIC_HLS = Regex("^(index|mono|video|tracks-[^/]+)\\.m3u8$")

    /**
     * Flussonic archive URL: `/CHANNEL/index.m3u8` → `/CHANNEL/index-START-DURATION.m3u8`,
     * `/CHANNEL/mpegts` → `/CHANNEL/timeshift_abs-START.ts` (Unix seconds). Query (token) kept.
     */
    fun flussonicArchive(liveUrl: String, startMs: Long, endMs: Long): String? {
        val url = liveUrl.toHttpUrlOrNull() ?: return null
        val segs = url.pathSegments
        if (segs.size < 2) return null
        val last = segs.last()
        val startSec = startMs / 1000L
        val durationSec = ((endMs - startMs) / 1000L).coerceAtLeast(60L)
        val replacement = when {
            last == "mpegts" -> "timeshift_abs-$startSec.ts"
            FLUSSONIC_HLS.matches(last) -> {
                val name = last.removeSuffix(".m3u8")
                "$name-$startSec-$durationSec.m3u8"
            }
            else -> return null
        }
        return url.newBuilder().setPathSegment(segs.lastIndex, replacement).build().toString()
    }

    /**
     * [template] with its placeholders filled in for a programme from [startMs] to [endMs]. A
     * template starting with "?" or "&" is appended to [liveUrl]; `{url}` inserts it anywhere.
     * Local-time fields ({Y} {m} {d} {H} {M} {S}) use [zone].
     */
    fun applyTemplate(
        template: String,
        liveUrl: String,
        startMs: Long,
        endMs: Long,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): String {
        val t = template.trim()
        val startSec = startMs / 1000L
        val endSec = endMs / 1000L
        val duration = (endSec - startSec).coerceAtLeast(60L)
        val local = Instant.ofEpochMilli(startMs).atZone(zone)
        fun two(v: Int) = v.toString().padStart(2, '0')
        val values = mapOf(
            "url" to liveUrl,
            "utc" to startSec.toString(),
            "start" to startSec.toString(),
            "timestamp" to startSec.toString(),
            "utcend" to endSec.toString(),
            "end" to endSec.toString(),
            "lutc" to (nowMs / 1000L).toString(),
            "now" to (nowMs / 1000L).toString(),
            "duration" to duration.toString(),
            "duration_min" to ((duration + 59L) / 60L).toString(),
            "offset" to ((nowMs / 1000L) - startSec).coerceAtLeast(0L).toString(),
            "Y" to local.year.toString(),
            "m" to two(local.monthValue),
            "d" to two(local.dayOfMonth),
            "H" to two(local.hour),
            "M" to two(local.minute),
            "S" to two(local.second)
        )
        val filled = Regex("\\$?\\{(\\w+)}").replace(t) { m -> values[m.groupValues[1]] ?: m.value }
        return when {
            filled.startsWith("?") -> liveUrl + (if ('?' in liveUrl) "&" + filled.drop(1) else filled)
            filled.startsWith("&") -> liveUrl + (if ('?' in liveUrl) filled else "?" + filled.drop(1))
            else -> filled
        }
    }

    /**
     * The archive URL for a programme on a channel whose live URL is [liveUrl], or null when
     * [settings] turn catch-up off or the URL isn't one catch-up can be derived from.
     * [xtreamZone] is the Xtream panel's time zone when known.
     */
    fun build(
        liveUrl: String,
        startMs: Long,
        endMs: Long,
        nowMs: Long,
        settings: LiveTvSettings,
        xtreamZone: ZoneId? = null
    ): String? {
        if (startMs <= 0L || endMs <= startMs) return null
        // A programme still on air is archived up to now.
        val end = minOf(endMs, nowMs)
        if (end <= startMs) return null
        return when (settings.catchupMode) {
            CatchupMode.OFF -> null
            CatchupMode.CUSTOM -> settings.catchupTemplate.takeIf { it.isNotBlank() }
                ?.let { applyTemplate(it, liveUrl, startMs, end, nowMs) }
            CatchupMode.AUTO -> parseXtream(liveUrl)?.let { xtreamArchive(it, startMs, end, xtreamZone) }
                ?: flussonicArchive(liveUrl, startMs, end)
        }
    }

    private val zoneCache = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<ZoneId>>()

    /**
     * The Xtream panel's time zone (`server_info.timezone` from its player API), cached per
     * panel. Null when the panel doesn't say (archive times are then sent in UTC).
     */
    fun xtreamZone(
        stream: XtreamStream,
        client: okhttp3.OkHttpClient,
        headers: Map<String, String> = emptyMap()
    ): ZoneId? {
        zoneCache[stream.base]?.let { return it.orElse(null) }
        val zone = runCatching {
            val req = okhttp3.Request.Builder().url(stream.apiUrl).apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val tz = kotlinx.serialization.json.Json.parseToJsonElement(body)
                    .let { it as? kotlinx.serialization.json.JsonObject }
                    ?.get("server_info")
                    ?.let { it as? kotlinx.serialization.json.JsonObject }
                    ?.get("timezone")
                    ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                tz?.takeIf { it.isNotBlank() }?.let { ZoneId.of(it) }
            }
        }.getOrNull()
        zoneCache[stream.base] = java.util.Optional.ofNullable(zone)
        return zone
    }

    /** True when [url] is an HLS playlist. */
    fun isHls(url: String): Boolean {
        val path = url.toHttpUrlOrNull()?.encodedPath?.lowercase() ?: url.substringBefore('?').lowercase()
        return path.endsWith(".m3u8") || path.endsWith(".m3u")
    }
}
