package com.seerflix.tv.core.network

import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.serialization.json.Json

/** Names of everything in the `seerflix_prefs` file, shared by the stores that split it up. */
internal object SessionPreferenceKeys {
    val JELLYFIN_URL = stringPreferencesKey("jellyfin_url")
    val JELLYFIN_LOCAL_URL = stringPreferencesKey("jellyfin_local_url")
    val SEERR_URL = stringPreferencesKey("seerr_url")
    val SEERR_LOCAL_URL = stringPreferencesKey("seerr_local_url")
    val SEERR_API_KEY = stringPreferencesKey("seerr_api_key")
    val TRUST_SELF_SIGNED = stringPreferencesKey("trust_self_signed")
    val SELF_SIGNED_PINS_JSON = stringPreferencesKey("self_signed_pins_json")
    val DEVICE_ID = stringPreferencesKey("device_id")
    val PROFILES_JSON = stringPreferencesKey("profiles_json")
    val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
    val TRACKED_REQUESTS_JSON = stringPreferencesKey("tracked_requests_json")
    val TRACKED_REQUESTS_OWNER = stringPreferencesKey("tracked_requests_owner")
    val SEEN_REQUESTS_JSON = stringPreferencesKey("seen_requests_json")
    val SEEN_REQUESTS_OWNER = stringPreferencesKey("seen_requests_owner")
    val READY_ALERTS_JSON = stringPreferencesKey("ready_alerts_json")
    val MATCH_DEVICE_CAPS = stringPreferencesKey("match_device_capabilities")
    val SOFTWARE_AUDIO_DECODING = stringPreferencesKey("software_audio_decoding")
    val ALLOW_REMOTE_CONTROL = stringPreferencesKey("allow_remote_control")
    val AUTO_UPDATE_ENABLED = stringPreferencesKey("auto_update_enabled")

    /** Every Jellyfin server (home first). The home entry's URLs live in the keys above. */
    val JELLYFIN_SERVERS_JSON = stringPreferencesKey("jellyfin_servers_json")
    val SCHEMA_VERSION = stringPreferencesKey("schema_version")
    val PIN_THROTTLE_JSON = stringPreferencesKey("pin_throttle_json")
    val DIRECT_LIVE_FAILURES_JSON = stringPreferencesKey("direct_live_failures_json")

    fun localMyList(profileId: String) = stringPreferencesKey("local_my_list_$profileId")
    fun reminders(profileId: String) = stringPreferencesKey("reminders_$profileId")
    fun taste(userId: String) = stringPreferencesKey("taste_$userId")
    fun traktToken(userId: String) = stringPreferencesKey("trakt_token_$userId")
}

/** [raw] decoded, or null when nothing is stored or it can't be parsed. */
internal inline fun <reified T> Json.decodeOrNull(raw: String?): T? =
    raw?.let { runCatching { decodeFromString<T>(it) }.getOrNull() }
