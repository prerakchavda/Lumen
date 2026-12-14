package com.seerflix.tv.core.iptv

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.stringPreferencesKey

internal class IptvProfileKeys(private val profileId: String) {
    init { require(profileId.isNotBlank()) }

    private fun scoped(name: String) = stringPreferencesKey("$PREFIX$profileId/$name")
    val favorites = scoped("favorites")
    val recents = scoped("recent_channels")
    val resume = scoped("resume")
    val history = scoped("watched_history")

    companion object {
        private const val PREFIX = "iptv_profile/"
        private val legacy = listOf("favorites", "recent_channels", "resume", "watched_history")
        private val migrated = stringPreferencesKey("iptv_scoping_version")

        fun migrate(prefs: MutablePreferences, soleOwner: String?) {
            if (prefs[migrated] != null) return
            // Never guess which member of a shared household watched an old title.
            if (!soleOwner.isNullOrBlank()) {
                val owner = IptvProfileKeys(soleOwner)
                for (name in legacy) {
                    val old = stringPreferencesKey(name)
                    val value = prefs[old] ?: continue
                    val target = owner.scoped(name)
                    if (prefs[target] == null) {
                        prefs[target] = value
                        prefs.remove(old)
                    }
                }
            }
            prefs[migrated] = "1"
        }

        fun clearProvider(prefs: MutablePreferences) {
            for (key in prefs.asMap().keys.toList()) {
                if (key.name.startsWith(PREFIX) || key.name in legacy) {
                    prefs.remove(stringPreferencesKey(key.name))
                }
            }
        }
    }
}
