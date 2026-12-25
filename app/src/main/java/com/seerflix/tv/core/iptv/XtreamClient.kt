package com.seerflix.tv.core.iptv

import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.SECONDS_PER_HOUR
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.decodeToSequence
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.PushbackInputStream
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resumeWithException

class IptvAuthException(message: String) : IOException(message)

/**
 * Talks to an Xtream Codes compatible panel (`player_api.php`). Providers are inconsistent about
 * types (ids as strings or numbers, `""` for missing numbers, arrays vs. objects), so every field
 * is read leniently from a [JsonElement] instead of a strict DTO. Large lists (tens of thousands of
 * movies) are decoded element by element so the whole response is never held as one tree.
 */
class XtreamClient(
    private val http: OkHttpClient,
    private val json: Json = LENIENT_JSON
) {

    suspend fun authenticate(account: IptvAccount): IptvAccountInfo = withContext(Dispatchers.IO) {
        val root = getObject(account, action = null)
        parseAccountInfo(root)
    }

    suspend fun categories(account: IptvAccount, section: IptvSection): List<IptvCategory> = withContext(
        Dispatchers.IO
    ) {
        val action = when (section) {
            IptvSection.LIVE -> "get_live_categories"
            IptvSection.MOVIES -> "get_vod_categories"
            IptvSection.SERIES -> "get_series_categories"
        }
        streamArray(account, action, emptyMap()) { parseCategory(it) }.distinctBy { it.id }
    }

    suspend fun liveStreams(account: IptvAccount, categoryId: String? = null): List<IptvChannel> = withContext(
        Dispatchers.IO
    ) {
        // Some panels list a stream twice; ids must be unique for the lists on screen.
        streamArray(
            account,
            "get_live_streams",
            categoryParams(categoryId)
        ) { parseChannel(it) }.distinctBy { it.streamId }
    }

    suspend fun vodStreams(account: IptvAccount, categoryId: String? = null): List<IptvMovie> = withContext(
        Dispatchers.IO
    ) {
        streamArray(
            account,
            "get_vod_streams",
            categoryParams(categoryId)
        ) { parseMovie(it) }.distinctBy { it.streamId }
    }

    suspend fun series(account: IptvAccount, categoryId: String? = null): List<IptvSeries> = withContext(
        Dispatchers.IO
    ) {
        streamArray(account, "get_series", categoryParams(categoryId)) { parseSeries(it) }.distinctBy { it.seriesId }
    }

    suspend fun vodInfo(account: IptvAccount, movie: IptvMovie): IptvMovieDetail = withContext(Dispatchers.IO) {
        parseMovieDetail(getObject(account, "get_vod_info", mapOf("vod_id" to movie.streamId.toString())), movie)
    }

    suspend fun seriesInfo(account: IptvAccount, series: IptvSeries): IptvSeriesDetail = withContext(Dispatchers.IO) {
        parseSeriesDetail(
            getObject(account, "get_series_info", mapOf("series_id" to series.seriesId.toString())),
            series
        )
    }

    suspend fun shortEpg(account: IptvAccount, streamId: Long, limit: Int = 4): List<IptvProgramme> = withContext(
        Dispatchers.IO
    ) {
        val root =
            getObject(account, "get_short_epg", mapOf("stream_id" to streamId.toString(), "limit" to limit.toString()))
        parseEpg(root)
    }

    /** The channel's whole guide the panel has, past shows included (for catch-up). */
    suspend fun fullEpg(account: IptvAccount, streamId: Long): List<IptvProgramme> = withContext(Dispatchers.IO) {
        parseEpg(getObject(account, "get_simple_data_table", mapOf("stream_id" to streamId.toString())))
    }

    private fun categoryParams(categoryId: String?): Map<String, String> =
        if (categoryId.isNullOrBlank()) emptyMap() else mapOf("category_id" to categoryId)

    private fun request(account: IptvAccount, action: String?, params: Map<String, String>): Request {
        val url = apiUrl(account, action, params) ?: throw IOException("Invalid server address")
        return Request.Builder()
            .url(url)
            .header("User-Agent", account.effectiveUserAgent)
            .header("Accept", "application/json")
            .build()
    }

    private suspend fun <T> executeCancellable(request: Request, handle: (Response) -> T): T =
        suspendCancellableCoroutine { cont ->
            val call = http.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            checkResponseStatus(it)
                            handle(it)
                        }
                    }
                    if (cont.isActive) cont.resumeWith(result)
                }
            })
        }

    private fun checkResponseStatus(response: Response) {
        if (response.code == HTTP_UNAUTHORIZED || response.code == HTTP_FORBIDDEN) {
            throw IptvAuthException("Login rejected (HTTP ${response.code})")
        }
        if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
    }

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun getObject(
        account: IptvAccount,
        action: String?,
        params: Map<String, String> = emptyMap()
    ): JsonObject = executeCancellable(request(account, action, params)) { response ->
        val body = response.body ?: throw IOException("Empty response")
        val input = PushbackInputStream(BufferedInputStream(body.byteStream()), PUSHBACK_BYTES)
        val first = skipBomAndWhitespace(input) ?: return@executeCancellable JsonObject(emptyMap())
        input.unread(first)
        val element = runCatching { json.decodeFromStream<JsonElement>(input) }
            .getOrElse { throw IOException("The server didn't answer like an Xtream Codes panel") }
        // Some panels answer `[]` instead of `{}` when there is nothing to show.
        element as? JsonObject ?: JsonObject(emptyMap())
    }

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun <T> streamArray(
        account: IptvAccount,
        action: String,
        params: Map<String, String>,
        map: (JsonObject) -> T?
    ): List<T> = executeCancellable(request(account, action, params)) { response ->
        val body = response.body ?: return@executeCancellable emptyList()
        decodeObjects(BufferedInputStream(body.byteStream()), json, map)
    }

    companion object {
        val LENIENT_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        /**
         * Accepts what people type: `line.example.com:8080`, `http://host:port/`, or a full
         * `.../player_api.php?username=...` / `get.php?...` link. Returns `scheme://host[:port]`
         * (keeping any sub-path a reverse proxy may need), or null when it isn't a URL.
         */
        fun normalizeServerUrl(input: String): String? {
            var raw = input.trim()
            if (raw.isEmpty()) return null
            if (!raw.contains("://")) raw = "http://$raw"
            val url = raw.toHttpUrlOrNull() ?: return null
            val segments = url.pathSegments.filter { it.isNotEmpty() }.toMutableList()
            if (segments.lastOrNull()?.endsWith(".php") == true) segments.removeAt(segments.lastIndex)
            val base = url.newBuilder().query(null).fragment(null).encodedPath("/").build()
            val path = segments.joinToString("/")
            return base.toString().trimEnd('/') + if (path.isNotEmpty()) "/$path" else ""
        }

        /** Pulls username / password out of a pasted `get.php?username=..&password=..` link. */
        fun credentialsFromUrl(input: String): Pair<String, String>? {
            var raw = input.trim()
            if (!raw.contains("://")) raw = "http://$raw"
            val url = raw.toHttpUrlOrNull() ?: return null
            val user = url.queryParameter("username")?.takeIf { it.isNotBlank() } ?: return null
            val pass = url.queryParameter("password")?.takeIf { it.isNotBlank() } ?: return null
            return user to pass
        }

        fun apiUrl(account: IptvAccount, action: String?, params: Map<String, String> = emptyMap()): HttpUrl? {
            val base = "${account.serverUrl}/player_api.php".toHttpUrlOrNull() ?: return null
            return base.newBuilder()
                .addQueryParameter("username", account.username)
                .addQueryParameter("password", account.password)
                .apply {
                    if (action != null) addQueryParameter("action", action)
                    params.forEach { (k, v) -> addQueryParameter(k, v) }
                }
                .build()
        }

        /** Picks `ts` (lowest latency, what most panels serve) unless the line only allows HLS. */
        fun preferredLiveFormat(info: IptvAccountInfo?): String {
            val formats = info?.allowedOutputFormats.orEmpty().map { it.lowercase() }
            return if (formats.isEmpty() ||
                "ts" in formats
            ) {
                "ts"
            } else if ("m3u8" in formats) "m3u8" else formats.first()
        }

        fun liveStreamUrl(account: IptvAccount, streamId: Long, format: String): String =
            "${account.serverUrl}/live/${enc(account.username)}/${enc(account.password)}/$streamId.$format"

        fun movieStreamUrl(account: IptvAccount, streamId: Long, extension: String): String =
            "${account.serverUrl}/movie/${enc(
                account.username
            )}/${enc(account.password)}/$streamId.${extension.ifBlank { "mp4" }}"

        fun episodeStreamUrl(account: IptvAccount, episodeId: Long, extension: String): String =
            "${account.serverUrl}/series/${enc(
                account.username
            )}/${enc(account.password)}/$episodeId.${extension.ifBlank { "mp4" }}"

        /** `yyyy-MM-dd HH:mm:ss` (server time) -> `yyyy-MM-dd:HH-mm`, the form timeshift links use. */
        internal fun timeshiftStart(serverStart: String): String? {
            val m = Regex("""(\d{4}-\d{2}-\d{2})[ T](\d{2}):(\d{2})""").find(serverStart) ?: return null
            return "${m.groupValues[1]}:${m.groupValues[2]}-${m.groupValues[3]}"
        }

        /** Catch-up: the path form most panels serve. */
        fun timeshiftUrl(account: IptvAccount, streamId: Long, serverStart: String, durationMin: Int): String? {
            val start = timeshiftStart(serverStart) ?: return null
            return "${account.serverUrl}/timeshift/${enc(account.username)}/${enc(account.password)}/" +
                "${durationMin.coerceAtLeast(1)}/$start/$streamId.ts"
        }

        /** Catch-up: the older script form, for panels that don't serve the path form. */
        fun timeshiftPhpUrl(account: IptvAccount, streamId: Long, serverStart: String, durationMin: Int): String? {
            val start = timeshiftStart(serverStart) ?: return null
            val base = "${account.serverUrl}/streaming/timeshift.php".toHttpUrlOrNull() ?: return null
            return base.newBuilder()
                .addQueryParameter("username", account.username)
                .addQueryParameter("password", account.password)
                .addQueryParameter("stream", streamId.toString())
                .addQueryParameter("start", start)
                .addQueryParameter("duration", durationMin.coerceAtLeast(1).toString())
                .build()
                .toString()
        }

        fun streamUrl(account: IptvAccount, playable: IptvPlayable, liveFormat: String): String = when (playable.kind) {
            IptvSection.LIVE ->
                playable.catchupStart
                    ?.let { timeshiftUrl(account, playable.id, it, playable.catchupDurationMin) }
                    ?: liveStreamUrl(account, playable.id, liveFormat)
            IptvSection.MOVIES -> movieStreamUrl(account, playable.id, playable.containerExtension)
            IptvSection.SERIES -> episodeStreamUrl(account, playable.id, playable.containerExtension)
        }

        private fun enc(part: String): String =
            java.net.URLEncoder.encode(part, "UTF-8").replace("+", "%20")

        /**
         * Reads a top-level JSON array one element at a time. Panels sometimes answer with an object
         * keyed by index instead (or `{}` / an error object when empty); those are handled too.
         */
        @OptIn(ExperimentalSerializationApi::class)
        internal fun <T> decodeObjects(stream: InputStream, json: Json, map: (JsonObject) -> T?): List<T> {
            val input = PushbackInputStream(BufferedInputStream(stream), PUSHBACK_BYTES)
            val first = skipBomAndWhitespace(input) ?: return emptyList()
            input.unread(first)
            return when (first.toChar()) {
                '[' -> json.decodeToSequence(input, JsonElement.serializer(), DecodeSequenceMode.ARRAY_WRAPPED)
                    .mapNotNull { (it as? JsonObject)?.let { obj -> runCatching { map(obj) }.getOrNull() } }
                    .toList()
                '{' -> {
                    val obj = runCatching { json.decodeFromStream<JsonElement>(input) }.getOrNull() as? JsonObject
                    obj?.values?.mapNotNull {
                        (it as? JsonObject)?.let { o -> runCatching { map(o) }.getOrNull() }
                    }.orEmpty()
                }
                else -> emptyList()
            }
        }

        internal fun skipBomAndWhitespace(input: PushbackInputStream): Int? {
            val bom = ByteArray(PUSHBACK_BYTES)
            var read = 0
            while (read < PUSHBACK_BYTES) {
                val b = input.read()
                if (b == -1) break
                bom[read++] = b.toByte()
            }
            val hasBom = read == PUSHBACK_BYTES &&
                (bom[0].toInt() and BYTE_MASK) == BOM_BYTE_0 &&
                (bom[1].toInt() and BYTE_MASK) == BOM_BYTE_1 &&
                (bom[2].toInt() and BYTE_MASK) == BOM_BYTE_2
            if (!hasBom) {
                for (i in read - 1 downTo 0) input.unread(bom[i].toInt() and BYTE_MASK)
            }
            var next = input.read()
            while (next != -1 && next in 0..ASCII_MAX && next.toChar().isWhitespace()) {
                next = input.read()
            }
            return next.takeIf { it != -1 }
        }

        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private const val PUSHBACK_BYTES = 3
        private const val BOM_BYTE_0 = 0xEF
        private const val BOM_BYTE_1 = 0xBB
        private const val BOM_BYTE_2 = 0xBF
        private const val BYTE_MASK = 0xFF
        private const val ASCII_MAX = 0x7F

        // ---- Lenient field readers -------------------------------------------------------------

        internal fun JsonElement?.str(): String? {
            val p = this as? JsonPrimitive ?: return null
            if (p is JsonNull) return null
            return p.content.trim().takeIf { it.isNotEmpty() && it != "null" }
        }

        internal fun JsonElement?.long(): Long? = str()?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
        internal fun JsonElement?.int(): Int? = long()?.toInt()
        internal fun JsonElement?.double(): Double? = str()?.replace(',', '.')?.toDoubleOrNull()
        internal fun JsonElement?.bool(): Boolean = when (val s = str()?.lowercase()) {
            null -> false
            "1", "true", "yes" -> true
            else -> s.toIntOrNull()?.let { it != 0 } ?: false
        }

        /**
         * The TMDB id a panel attaches to a movie / show: `tmdb` or `tmdb_id`, as a number, a string,
         * or a themoviedb.org link. 0 / blank mean "none".
         */
        internal fun tmdbIdOf(o: JsonObject): Int? {
            for (key in TMDB_KEYS) {
                val raw = o[key].str() ?: continue
                val id = raw.toIntOrNull() ?: raw.toDoubleOrNull()?.toInt()
                    ?: TMDB_URL_ID.find(raw)?.groupValues?.get(1)?.toIntOrNull()
                if (id != null && id > 0) return id
            }
            return null
        }

        private val TMDB_KEYS = listOf("tmdb", "tmdb_id", "tmdbId")
        private val TMDB_URL_ID = Regex("""themoviedb\.org/(?:movie|tv)/(\d+)""")

        /** First non-blank string of a field that may be a string or an array of strings. */
        internal fun JsonElement?.firstUrl(): String? = when (this) {
            is JsonArray -> firstNotNullOfOrNull { it.str() }
            else -> str()
        }?.takeIf { it.startsWith("http", ignoreCase = true) }

        // ---- Parsers -----------------------------------------------------------------------------

        internal fun parseAccountInfo(root: JsonObject): IptvAccountInfo {
            val user = root["user_info"] as? JsonObject
                ?: throw IOException("The server didn't answer like an Xtream Codes panel")
            if (!user["auth"].bool()) throw IptvAuthException("Wrong username or password")
            val status = user["status"].str() ?: "Active"
            if (status.equals("Disabled", true) || status.equals("Banned", true) || status.equals("Expired", true)) {
                throw IptvAuthException("Subscription is $status")
            }
            val formats = (user["allowed_output_formats"] as? JsonArray)?.mapNotNull { it.str() }.orEmpty()
            return IptvAccountInfo(
                status = status,
                expiresAtEpochSec = user["exp_date"].long()?.takeIf { it > 0 },
                maxConnections = user["max_connections"].int(),
                activeConnections = user["active_cons"].int(),
                allowedOutputFormats = formats
            )
        }

        internal fun parseCategory(o: JsonObject): IptvCategory? {
            val id = o["category_id"].str() ?: return null
            return IptvCategory(id = id, name = o["category_name"].str() ?: id)
        }

        internal fun parseChannel(o: JsonObject): IptvChannel? {
            val id = o["stream_id"].long() ?: return null
            return IptvChannel(
                streamId = id,
                number = o["num"].int() ?: 0,
                name = o["name"].str() ?: "Channel $id",
                logoUrl = o["stream_icon"].firstUrl(),
                categoryId = o["category_id"].str(),
                epgChannelId = o["epg_channel_id"].str(),
                hasArchive = o["tv_archive"].bool(),
                archiveDays = o["tv_archive_duration"].int() ?: 0
            )
        }

        internal fun parseMovie(o: JsonObject): IptvMovie? {
            val id = o["stream_id"].long() ?: return null
            return IptvMovie(
                streamId = id,
                name = o["name"].str() ?: "Movie $id",
                posterUrl = o["stream_icon"].firstUrl(),
                categoryId = o["category_id"].str(),
                rating = o["rating"].double()?.takeIf { it > 0 }
                    ?: o["rating_5based"].double()?.takeIf { it > 0 }?.times(2),
                containerExtension = o["container_extension"].str() ?: "mp4",
                addedEpochSec = o["added"].long(),
                tmdbId = tmdbIdOf(o)
            )
        }

        internal fun parseSeries(o: JsonObject): IptvSeries? {
            val id = o["series_id"].long() ?: return null
            return IptvSeries(
                seriesId = id,
                name = o["name"].str() ?: "Series $id",
                coverUrl = o["cover"].firstUrl(),
                categoryId = o["category_id"].str(),
                plot = o["plot"].str(),
                genre = o["genre"].str(),
                releaseDate = (o["releaseDate"] ?: o["release_date"]).str(),
                rating = o["rating"].double()?.takeIf { it > 0 },
                backdropUrl = o["backdrop_path"].firstUrl(),
                lastModifiedEpochSec = o["last_modified"].long(),
                tmdbId = tmdbIdOf(o)
            )
        }

        internal fun parseMovieDetail(root: JsonObject, movie: IptvMovie): IptvMovieDetail {
            val info = root["info"] as? JsonObject ?: JsonObject(emptyMap())
            val data = root["movie_data"] as? JsonObject
            val ext = data?.get("container_extension").str() ?: movie.containerExtension
            val durationSec = info["duration_secs"].long()?.takeIf { it > 0 } ?: parseDuration(info["duration"].str())
            return IptvMovieDetail(
                movie = movie.copy(
                    containerExtension = ext,
                    posterUrl = movie.posterUrl ?: info["movie_image"].firstUrl() ?: info["cover_big"].firstUrl(),
                    rating = movie.rating ?: info["rating"].double()?.takeIf { it > 0 },
                    tmdbId = movie.tmdbId ?: tmdbIdOf(info) ?: data?.let { tmdbIdOf(it) }
                ),
                plot = (info["plot"] ?: info["description"]).str(),
                genre = info["genre"].str(),
                director = info["director"].str(),
                cast = (info["cast"] ?: info["actors"]).str(),
                releaseDate = (info["releasedate"] ?: info["release_date"]).str(),
                durationSec = durationSec,
                backdropUrl = info["backdrop_path"].firstUrl(),
                youtubeTrailer = info["youtube_trailer"].str()
            )
        }

        internal fun parseSeriesDetail(root: JsonObject, series: IptvSeries): IptvSeriesDetail {
            val info = root["info"] as? JsonObject ?: JsonObject(emptyMap())
            // `episodes` is usually {"1": [..], "2": [..]} but some panels send [[..], [..]].
            val buckets: List<JsonElement> = when (val e = root["episodes"]) {
                is JsonObject -> e.values.toList()
                is JsonArray -> e.toList()
                else -> emptyList()
            }
            val episodes = buckets.flatMap { bucket ->
                (bucket as? JsonArray)?.mapNotNull {
                    (it as? JsonObject)?.let { o ->
                        parseEpisode(
                            o,
                            series.seriesId
                        )
                    }
                }.orEmpty()
            }
            val bySeason = episodes
                .distinctBy { it.id }
                .groupBy { it.season }
                .mapValues { (_, list) -> list.sortedBy { it.episodeNumber } }
                .toSortedMap()
            return IptvSeriesDetail(
                series = series.copy(
                    plot = series.plot ?: info["plot"].str(),
                    genre = series.genre ?: info["genre"].str(),
                    coverUrl = series.coverUrl ?: info["cover"].firstUrl(),
                    backdropUrl = series.backdropUrl ?: info["backdrop_path"].firstUrl(),
                    releaseDate = series.releaseDate ?: (info["releaseDate"] ?: info["release_date"]).str(),
                    tmdbId = series.tmdbId ?: tmdbIdOf(info)
                ),
                cast = info["cast"].str(),
                director = info["director"].str(),
                episodesBySeason = bySeason
            )
        }

        private fun parseEpisode(o: JsonObject, seriesId: Long): IptvEpisode? {
            val id = o["id"].long() ?: return null
            val info = o["info"] as? JsonObject
            val number = o["episode_num"].int() ?: 0
            return IptvEpisode(
                id = id,
                seriesId = seriesId,
                season = o["season"].int() ?: info?.get("season").int() ?: 1,
                episodeNumber = number,
                title = o["title"].str() ?: "Episode $number",
                plot = info?.get("plot").str(),
                imageUrl = info?.get("movie_image").firstUrl(),
                durationSec = info?.get("duration_secs").long()?.takeIf { it > 0 }
                    ?: parseDuration(info?.get("duration").str()),
                containerExtension = o["container_extension"].str() ?: "mp4"
            )
        }

        internal fun parseEpg(root: JsonObject): List<IptvProgramme> {
            val listings = root["epg_listings"] as? JsonArray ?: return emptyList()
            return listings.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val start = o["start_timestamp"].long() ?: parseEpgDate(o["start"].str()) ?: return@mapNotNull null
                val end = o["stop_timestamp"].long() ?: parseEpgDate(o["end"].str()) ?: return@mapNotNull null
                IptvProgramme(
                    title = decodeMaybeBase64(o["title"].str()) ?: return@mapNotNull null,
                    description = decodeMaybeBase64(o["description"].str()),
                    startEpochSec = start,
                    endEpochSec = end,
                    hasArchive = o["has_archive"].bool(),
                    serverStart = o["start"].str()
                )
            }.distinctBy { it.startEpochSec }.sortedBy { it.startEpochSec }
        }

        /** EPG titles / descriptions are base64 on most panels and plain text on a few. */
        internal fun decodeMaybeBase64(value: String?): String? {
            if (value.isNullOrBlank()) return null
            val looksBase64 = value.length % 4 == 0 &&
                value.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' }
            if (!looksBase64) return value
            return runCatching { String(Base64.getDecoder().decode(value), Charsets.UTF_8) }
                .getOrNull()
                ?.takeIf { decoded ->
                    decoded.isNotBlank() && decoded.none {
                        it.isISOControl() && it != '\n' && it != '\r' && it != '\t'
                    }
                }
                ?: value
        }

        private fun parseEpgDate(value: String?): Long? {
            if (value.isNullOrBlank()) return null
            return runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                    .parse(value)?.time?.div(MS_PER_SECOND)
            }.getOrNull()
        }

        /** "01:52:10" or "112 min" -> seconds. */
        internal fun parseDuration(value: String?): Long? {
            if (value.isNullOrBlank()) return null
            val parts = value.split(':').mapNotNull { it.trim().toLongOrNull() }
            if (parts.size == 3) return parts[0] * SECONDS_PER_HOUR + parts[1] * SECONDS_PER_MINUTE + parts[2]
            if (parts.size == 2) return parts[0] * SECONDS_PER_MINUTE + parts[1]
            return Regex(
                """(\d+)\s*min""",
                RegexOption.IGNORE_CASE
            ).find(value)?.groupValues?.get(1)?.toLongOrNull()?.times(SECONDS_PER_MINUTE)
        }
    }
}
