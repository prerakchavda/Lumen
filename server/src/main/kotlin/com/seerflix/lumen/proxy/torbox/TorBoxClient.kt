package com.seerflix.lumen.proxy.torbox

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.util.concurrent.TimeUnit

data class TorBoxFile(val id: Int, val name: String, val sizeBytes: Long)

data class TorBoxTorrent(
    val id: Int,
    val hash: String,
    val name: String,
    val sizeBytes: Long,
    val files: List<TorBoxFile>,
    val downloadPresent: Boolean
)

/** An entry from checkcached: cached on TorBox, with file names but no file ids yet. */
data class CachedRelease(
    val hash: String,
    val name: String,
    val sizeBytes: Long,
    val files: List<CachedFile>
)

data class CachedFile(val name: String, val sizeBytes: Long)

sealed interface CreateResult {
    data class Added(val torrentId: Int) : CreateResult
    /** TorBox refused (not cached, limit hit, ...). [message] is TorBox's own text. */
    data class Refused(val error: String?, val message: String) : CreateResult
}

class TorBoxException(message: String, val httpStatus: Int? = null) : Exception(message)

/**
 * Thin TorBox API client. The API key lives only here (server side): it goes into the
 * Authorization header and, for requestdl, the token query parameter of a request this server makes
 * itself. Neither is logged or returned to clients.
 */
class TorBoxClient(
    private val apiKey: String,
    baseUrl: String = "https://api.torbox.app/v1/api/",
    httpClient: OkHttpClient = OkHttpClient()
) {
    private val base: HttpUrl = baseUrl.toHttpUrl()
    private val json = Json { ignoreUnknownKeys = true }

    private val http = httpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer $apiKey").build())
        }
        .build()

    /** requestdl answers with a 302 to the CDN: read Location ourselves instead of following it. */
    private val noRedirectHttp = http.newBuilder().followRedirects(false).followSslRedirects(false).build()

    private fun url(path: String, vararg query: Pair<String, String?>): HttpUrl =
        base.newBuilder().addPathSegments(path).apply {
            query.forEach { (k, v) -> if (v != null) addQueryParameter(k, v) }
        }.build()

    /** All torrents in the account (or one, with [id]). bypass_cache avoids TorBox's list cache. */
    suspend fun myList(id: Int? = null): List<TorBoxTorrent> {
        val data = call(Request.Builder().url(url("torrents/mylist", "bypass_cache" to "true", "id" to id?.toString())).get().build())
        return when (data) {
            is JsonArray -> data.mapNotNull { (it as? JsonObject)?.toTorrent() }
            is JsonObject -> listOfNotNull(data.toTorrent())
            else -> emptyList()
        }
    }

    /** Which of [hashes] TorBox has cached, with their file lists. */
    suspend fun checkCached(hashes: List<String>): List<CachedRelease> {
        if (hashes.isEmpty()) return emptyList()
        val body = buildJsonObject { putJsonArray("hashes") { hashes.forEach { add(it) } } }
        val req = Request.Builder()
            .url(url("torrents/checkcached", "format" to "list", "list_files" to "true"))
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return when (val data = call(req)) {
            is JsonArray -> data.mapNotNull { (it as? JsonObject)?.toCached(null) }
            // format=object shape (hash -> entry), in case the list format is ignored.
            is JsonObject -> data.entries.mapNotNull { (hash, v) -> (v as? JsonObject)?.toCached(hash) }
            else -> emptyList()
        }
    }

    /** Adds a magnet only if TorBox already has it cached, so nothing is queued or uses a slot. */
    suspend fun createCachedOnly(magnet: String, name: String?): CreateResult {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("magnet", magnet)
            .addFormDataPart("add_only_if_cached", "true")
            .apply { if (!name.isNullOrBlank()) addFormDataPart("name", name) }
            .build()
        val req = Request.Builder().url(url("torrents/createtorrent")).post(form).build()
        return withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { resp ->
                val envelope = parseEnvelope(resp)
                if (resp.code == 401 || resp.code == 403) {
                    throw TorBoxException("TorBox rejected the API key (${resp.code})", resp.code)
                }
                val data = envelope?.get("data") as? JsonObject
                val torrentId = data?.int("torrent_id") ?: data?.int("id")
                if (resp.isSuccessful && envelope?.bool("success") != false && torrentId != null) {
                    CreateResult.Added(torrentId)
                } else {
                    CreateResult.Refused(
                        error = envelope?.str("error"),
                        message = envelope?.str("detail") ?: "HTTP ${resp.code}"
                    )
                }
            }
        }
    }

    /**
     * Resolves the CDN URL for one file. Uses redirect=true and reads the 302 Location here, so the
     * client only ever sees the CDN link, never the token. [userIp] helps TorBox pick a nearby CDN.
     */
    suspend fun requestDownloadUrl(torrentId: Int, fileId: Int, userIp: String? = null): String {
        val req = Request.Builder().url(
            url(
                "torrents/requestdl",
                "token" to apiKey,
                "torrent_id" to torrentId.toString(),
                "file_id" to fileId.toString(),
                "redirect" to "true",
                "user_ip" to userIp
            )
        ).get().build()
        return withContext(Dispatchers.IO) {
            noRedirectHttp.newCall(req).execute().use { resp ->
                if (resp.isRedirect) {
                    resp.header("Location")?.takeIf { it.startsWith("http") }
                        ?: throw TorBoxException("TorBox redirect had no Location", resp.code)
                } else {
                    // Some deployments answer 200 with the link in "data" even with redirect=true.
                    val envelope = parseEnvelope(resp)
                    val link = (envelope?.get("data") as? JsonPrimitive)?.contentOrNull
                    if (resp.isSuccessful && link != null && link.startsWith("http")) link
                    else throw TorBoxException(
                        "TorBox could not create a download link: ${envelope?.str("detail") ?: "HTTP ${resp.code}"}",
                        resp.code
                    )
                }
            }
        }
    }

    private suspend fun call(req: Request): JsonElement? = withContext(Dispatchers.IO) {
        http.newCall(req).execute().use { resp ->
            val envelope = parseEnvelope(resp)
            if (!resp.isSuccessful || envelope?.bool("success") == false) {
                val detail = envelope?.str("detail") ?: envelope?.str("error") ?: "HTTP ${resp.code}"
                throw TorBoxException("TorBox ${req.url.encodedPath.substringAfter("/api/")}: $detail", resp.code)
            }
            envelope?.get("data")?.takeUnless { it is JsonNull }
        }
    }

    private fun parseEnvelope(resp: Response): JsonObject? {
        val text = resp.body?.string().orEmpty()
        if (text.isBlank()) return null
        return runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
    }

    private fun JsonObject.toTorrent(): TorBoxTorrent? {
        val id = int("id") ?: return null
        val files = (get("files") as? JsonArray).orEmpty().mapNotNull { f ->
            val o = f as? JsonObject ?: return@mapNotNull null
            val fid = o.int("id") ?: return@mapNotNull null
            TorBoxFile(fid, o.str("name") ?: o.str("short_name") ?: "", o.long("size") ?: 0L)
        }
        return TorBoxTorrent(
            id = id,
            hash = str("hash")?.lowercase().orEmpty(),
            name = str("name").orEmpty(),
            sizeBytes = long("size") ?: 0L,
            files = files,
            downloadPresent = bool("download_present") ?: bool("download_finished") ?: false
        )
    }

    private fun JsonObject.toCached(hashKey: String?): CachedRelease? {
        val hash = (str("hash") ?: hashKey)?.lowercase() ?: return null
        val files = (get("files") as? JsonArray).orEmpty().mapNotNull { f ->
            val o = f as? JsonObject ?: return@mapNotNull null
            CachedFile(o.str("name") ?: return@mapNotNull null, o.long("size") ?: 0L)
        }
        return CachedRelease(hash, str("name").orEmpty(), long("size") ?: 0L, files)
    }

    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String) = (get(key) as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
    private fun JsonObject.long(key: String) = (get(key) as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
    private fun JsonObject.bool(key: String) = (get(key) as? JsonPrimitive)?.booleanOrNull
}
