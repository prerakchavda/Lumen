package com.seerflix.tv.core.network

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.seerflix.tv.core.model.ReadyRequestAlert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.seerflix.tv.core.network.SessionPreferenceKeys as Keys

/** What the background "is my request ready?" check remembers, and the alerts it raised. */
internal class RequestAlertStore(
    private val dataStore: DataStore<Preferences>,
    private val json: Json
) {
    val readyAlertsFlow: Flow<List<ReadyRequestAlert>> = dataStore.data.map { alerts(it) }

    private fun alerts(prefs: Preferences): List<ReadyRequestAlert> =
        json.decodeOrNull<List<ReadyRequestAlert>>(prefs[Keys.READY_ALERTS_JSON]).orEmpty()

    suspend fun trackedPendingIds(owner: String?): Set<Int> {
        val data = dataStore.data.first()
        val belongsToOwner = owner == null || data[Keys.TRACKED_REQUESTS_OWNER] == owner
        return json.decodeOrNull<Set<Int>>(data[Keys.TRACKED_REQUESTS_JSON].takeIf { belongsToOwner }).orEmpty()
    }

    suspend fun saveTrackedPendingIds(ids: Set<Int>, owner: String?) {
        dataStore.edit { prefs ->
            if (owner != null) prefs[Keys.TRACKED_REQUESTS_OWNER] = owner
            prefs[Keys.TRACKED_REQUESTS_JSON] = json.encodeToString(ids)
        }
    }

    suspend fun seenIds(owner: String): Set<Int>? {
        val data = dataStore.data.first()
        return json.decodeOrNull<Set<Int>>(
            data[Keys.SEEN_REQUESTS_JSON].takeIf { data[Keys.SEEN_REQUESTS_OWNER] == owner }
        )
    }

    suspend fun saveSeenIds(owner: String, ids: Set<Int>) {
        dataStore.edit { prefs ->
            prefs[Keys.SEEN_REQUESTS_OWNER] = owner
            prefs[Keys.SEEN_REQUESTS_JSON] = json.encodeToString(ids)
        }
    }

    suspend fun addReadyAlerts(added: List<ReadyRequestAlert>) {
        if (added.isEmpty()) return
        dataStore.edit { prefs ->
            val merged = (added + alerts(prefs)).distinctBy { it.requestId }.take(MAX_READY_ALERTS)
            prefs[Keys.READY_ALERTS_JSON] = json.encodeToString(merged)
        }
    }

    suspend fun dismissReadyAlert(requestId: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.READY_ALERTS_JSON] =
                json.encodeToString(alerts(prefs).filterNot { it.requestId == requestId })
        }
    }

    private companion object {
        const val MAX_READY_ALERTS = 10
    }
}
