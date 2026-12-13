package com.seerflix.tv.core.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.SessionPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves and restores the app's settings ([SessionPreferences.exportBackup]) either on the Jellyfin
 * server, in the signed-in user's display preferences, or as a JSON file in Downloads.
 */
@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: SessionPreferences,
    private val jellyfinApi: JellyfinApi
) {
    /** Stores the backup under [userId] on the home Jellyfin server. */
    suspend fun backupToServer(userId: String) = withContext(Dispatchers.IO) {
        val encoded = pack(prefs.exportBackup())
        val current = jellyfinApi.getDisplayPreferences(PREFS_ID, userId, CLIENT)
        val custom = (current["CustomPrefs"] as? JsonObject).orEmpty()
            .filterKeys { !it.startsWith(KEY_PREFIX) }
            .toMutableMap()
        val parts = encoded.chunked(CHUNK_CHARS)
        parts.forEachIndexed { i, part -> custom["$KEY_PREFIX$i"] = JsonPrimitive(part) }
        custom[KEY_COUNT] = JsonPrimitive(parts.size.toString())
        val body = JsonObject(current + ("CustomPrefs" to JsonObject(custom)))
        jellyfinApi.updateDisplayPreferences(PREFS_ID, userId, CLIENT, body)
    }

    /** Restores the backup stored under [userId]; null when there is none. */
    suspend fun restoreFromServer(userId: String): Int? = withContext(Dispatchers.IO) {
        val current = jellyfinApi.getDisplayPreferences(PREFS_ID, userId, CLIENT)
        val custom = current["CustomPrefs"] as? JsonObject ?: return@withContext null
        val count = custom.string(KEY_COUNT)?.toIntOrNull()?.takeIf { it > 0 } ?: return@withContext null
        val encoded = buildString {
            for (i in 0 until count) append(custom.string("$KEY_PREFIX$i") ?: return@withContext null)
        }
        prefs.importBackup(unpack(encoded))
    }

    /** Writes the backup to Downloads; returns where it went, for the confirmation. */
    suspend fun exportToFile(): String = withContext(Dispatchers.IO) {
        val bytes = prefs.exportBackup().toByteArray(Charsets.UTF_8)
        val name = "lumen-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("no Downloads folder")
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("can't write $name")
            "${Environment.DIRECTORY_DOWNLOADS}/$name"
        } else {
            // Android 8–9: the public Downloads folder needs a storage permission; the app's own
            // Downloads folder does not and is still reachable over USB / a file manager.
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: error("no storage")
            dir.mkdirs()
            val file = File(dir, name)
            file.writeBytes(bytes)
            file.absolutePath
        }
    }

    /** Restores a backup file the user picked. */
    suspend fun importFromUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: error("can't read file")
        prefs.importBackup(text)
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    companion object {
        const val PREFS_ID = "lumen-backup"
        const val CLIENT = "lumen"
        private const val KEY_PREFIX = "lumenBackup."
        private const val KEY_COUNT = "lumenBackupParts"
        /** Display-preference values are stored per row; keep each well under any column limit. */
        private const val CHUNK_CHARS = 8_000

        /** gzip + base64: profile JSON compresses ~5×, so most backups fit in one or two values. */
        internal fun pack(json: String): String {
            val out = ByteArrayOutputStream()
            GZIPOutputStream(out).use { it.write(json.toByteArray(Charsets.UTF_8)) }
            return java.util.Base64.getEncoder().encodeToString(out.toByteArray())
        }

        internal fun unpack(encoded: String): String {
            val bytes = java.util.Base64.getDecoder().decode(encoded)
            return GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes().toString(Charsets.UTF_8) }
        }
    }
}
