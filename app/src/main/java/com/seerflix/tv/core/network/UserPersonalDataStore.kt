package com.seerflix.tv.core.network

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.seerflix.tv.core.data.TasteData
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import com.seerflix.tv.core.network.SessionPreferenceKeys as Keys

@Serializable
data class LocalMyListEntry(
    val id: String,
    val tmdbId: Int,
    val mediaType: MediaType,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val releaseYear: String? = null,
    val voteAverage: Double? = null,
    val overview: String = ""
) {
    fun toUnifiedMediaItem(): UnifiedMediaItem = UnifiedMediaItem(
        id = id,
        tmdbId = tmdbId,
        mediaType = mediaType,
        title = title,
        overview = overview,
        releaseYear = releaseYear,
        voteAverage = voteAverage,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        isInMyList = true
    )
}

internal fun UnifiedMediaItem.toMyListEntry(tmdbId: Int) = LocalMyListEntry(
    id = id,
    tmdbId = tmdbId,
    mediaType = mediaType,
    title = title,
    posterUrl = posterUrl,
    backdropUrl = backdropUrl,
    releaseYear = releaseYear,
    voteAverage = voteAverage,
    overview = overview
)

/**
 * My List and reminders (per profile), and taste and the Trakt account (per Jellyfin user): ratings,
 * "Not interested" and row engagement since 0.9.8.
 */
internal class UserPersonalDataStore(
    private val dataStore: DataStore<Preferences>,
    private val json: Json
) {
    /** In-memory copy so Home can read taste on every load without touching disk. */
    private val tasteCache = ConcurrentHashMap<String, TasteData>()

    suspend fun taste(userId: String): TasteData {
        if (userId.isBlank()) return TasteData()
        return tasteCache[userId]
            ?: (json.decodeOrNull<TasteData>(dataStore.data.first()[Keys.taste(userId)]) ?: TasteData())
                .also { tasteCache[userId] = it }
    }

    suspend fun updateTaste(userId: String, transform: (TasteData) -> TasteData): TasteData {
        if (userId.isBlank()) return TasteData()
        var result = TasteData()
        dataStore.edit { prefs ->
            val key = Keys.taste(userId)
            result = transform(json.decodeOrNull<TasteData>(prefs[key]) ?: TasteData())
            prefs[key] = json.encodeToString(result)
        }
        tasteCache[userId] = result
        return result
    }

    /** The Trakt account this Jellyfin user connected (null = not connected). */
    suspend fun traktToken(userId: String): TraktTokenDto? {
        if (userId.isBlank()) return null
        val plain = SecretCipher.decrypt(dataStore.data.first()[Keys.traktToken(userId)])
        return json.decodeOrNull<TraktTokenDto>(plain)?.takeIf { it.accessToken.isNotBlank() }
    }

    suspend fun saveTraktToken(userId: String, token: TraktTokenDto?) {
        if (userId.isBlank()) return
        // Nothing useful can be done with a failure here: Trakt then has to be connected again.
        val encrypted = token?.let {
            runCatching { SecretCipher.encrypt(json.encodeToString(it)) }.getOrElse { return }
        }
        dataStore.edit { prefs ->
            if (encrypted == null) {
                prefs.remove(Keys.traktToken(userId))
            } else {
                prefs[Keys.traktToken(userId)] = encrypted
            }
        }
    }

    suspend fun myList(profileId: String): List<LocalMyListEntry> =
        json.decodeOrNull<List<LocalMyListEntry>>(dataStore.data.first()[Keys.localMyList(profileId)]).orEmpty()

    /** Rewrites a profile's My List in one edit. */
    suspend fun editMyList(profileId: String, transform: (List<LocalMyListEntry>) -> List<LocalMyListEntry>) {
        dataStore.edit { prefs ->
            val key = Keys.localMyList(profileId)
            val current = json.decodeOrNull<List<LocalMyListEntry>>(prefs[key]).orEmpty()
            val updated = transform(current)
            if (updated != current) prefs[key] = json.encodeToString(updated)
        }
    }

    suspend fun reminders(profileId: String): Set<String> =
        json.decodeOrNull<Set<String>>(dataStore.data.first()[Keys.reminders(profileId)]).orEmpty()

    /** Returns whether the reminder is on now. */
    suspend fun toggleReminder(profileId: String, target: String): Boolean {
        var enabled = false
        dataStore.edit { prefs ->
            val key = Keys.reminders(profileId)
            val current = json.decodeOrNull<Set<String>>(prefs[key]).orEmpty()
            enabled = target !in current
            prefs[key] = json.encodeToString(if (enabled) current + target else current - target)
        }
        return enabled
    }

    /** Everything stored for a profile that is being removed ([userId] = its Jellyfin user). */
    fun forget(prefs: MutablePreferences, profileId: String, userId: String?) {
        prefs.remove(Keys.localMyList(profileId))
        prefs.remove(Keys.reminders(profileId))
        if (userId == null) return
        prefs.remove(Keys.taste(userId))
        prefs.remove(Keys.traktToken(userId))
        tasteCache.remove(userId)
    }
}

private const val CACHE_KEY_PREFIX_CHARS = 512

/** Deletes the cached Home rows and library index files that belong to a removed profile. */
internal fun evictCachedFiles(cacheDir: File, profileId: String, userId: String?) {
    File(cacheDir, "home_cache").listFiles().orEmpty()
        .filter { it.isFile && it.name.endsWith(".json") }
        .filter { file ->
            val start = runCatching { file.bufferedReader().use { it.readText() } }.getOrDefault("")
            "p=$profileId|" in start.take(CACHE_KEY_PREFIX_CHARS)
        }
        .forEach { it.delete() }
    if (userId == null) return
    File(cacheDir, "library_index").listFiles().orEmpty()
        .filter { it.isFile && userId in it.name }
        .forEach { it.delete() }
}
