package com.seerflix.tv.core.network

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.seerflix.tv.core.network.SessionPreferenceKeys as Keys

/**
 * Host to the SHA-256 of the certificate it showed when it was connected.
 *
 * "Trust self-signed" accepts a certificate no authority vouches for, so the only thing that tells
 * the server from someone in between is that it is the same certificate as last time.
 */
internal class TlsPinStore(
    private val dataStore: DataStore<Preferences>,
    private val json: Json
) {
    /** Null until read. */
    @Volatile
    private var pins: Map<String, String>? = null
    private val lock = Any()

    /**
     * The first certificate seen after the server is connected (Setup's Connect, adding a server)
     * is remembered; a different one later is refused until the server is connected again, which is
     * what [beingConnected] says. Called on a network thread during the TLS handshake.
     */
    fun accepts(host: String, sha256: String, beingConnected: Boolean): Boolean {
        // Read before taking the lock: the lock is never held across a DataStore call, because
        // [forget] and [restore] take it from inside one.
        val stored = pins ?: runBlocking { read(dataStore.data.first()) }
        var changed = false
        val accepted = synchronized(lock) {
            val current = pins ?: stored.also { pins = it }
            val known = current[host]
            if (known != sha256 && (known == null || beingConnected)) {
                pins = current + (host to sha256)
                changed = true
            }
            known == null || known == sha256 || beingConnected
        }
        if (changed) {
            runBlocking {
                dataStore.edit { prefs ->
                    // What is remembered by now, not by this handshake: another one, or a
                    // [forget] / [restore], may have got in between.
                    prefs[Keys.SELF_SIGNED_PINS_JSON] = json.encodeToString(synchronized(lock) { pins.orEmpty() })
                }
            }
        }
        return accepted
    }

    /** What is remembered now, for a [restore] should the servers about to be tried not work. */
    suspend fun snapshot(): Map<String, String> {
        val stored = read(dataStore.data.first())
        return synchronized(lock) { pins ?: stored }
    }

    /** The next certificate each of [hosts] shows is remembered as its own. */
    fun forget(prefs: MutablePreferences, hosts: Set<String>) = write(prefs) { it - hosts }

    /**
     * Back to [snapshot] after a connection attempt to [triedHosts] failed. Pins of other hosts
     * (an extra server used in the meantime) are kept.
     */
    fun restore(prefs: MutablePreferences, snapshot: Map<String, String>, triedHosts: Set<String>) =
        write(prefs) { it - triedHosts + snapshot }

    private fun write(prefs: MutablePreferences, change: (Map<String, String>) -> Map<String, String>) {
        val stored = read(prefs)
        val updated = synchronized(lock) { change(pins ?: stored).also { pins = it } }
        prefs[Keys.SELF_SIGNED_PINS_JSON] = json.encodeToString(updated)
    }

    private fun read(prefs: Preferences): Map<String, String> =
        json.decodeOrNull<Map<String, String>>(prefs[Keys.SELF_SIGNED_PINS_JSON]).orEmpty()
}
