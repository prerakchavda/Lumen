package com.seerflix.tv.core.tv

import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/** The launcher's tables in memory: enough of TvProvider for the rows Lumen writes. */
internal class FakeLauncherProvider : LauncherProvider {
    data class Row(val table: String, val id: Long, val values: ContentValues)

    val rows = mutableListOf<Row>()
    val logosStoredFor = mutableListOf<Long>()
    val browsableRequests = mutableListOf<Long>()
    private var nextId = 1L

    val channels get() = table("channel")
    val previews get() = table("preview_program")
    val watchNext get() = table("watch_next_program")

    override fun query(uri: Uri, projection: Array<String>): Cursor {
        val cursor = MatrixCursor(projection)
        table(uri.pathSegments.first()).forEach { row ->
            cursor.addRow(projection.map { column -> if (column == "_id") row.id else row.values.get(column) })
        }
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues): Uri {
        val row = Row(uri.pathSegments.first(), nextId++, values)
        rows += row
        return uri.buildUpon().appendPath(row.id.toString()).build()
    }

    override fun bulkInsert(uri: Uri, values: Array<ContentValues>) = values.forEach { insert(uri, it) }

    override fun update(uri: Uri, values: ContentValues) {
        val index = rows.indexOfFirst { it.isAt(uri) }
        if (index >= 0) rows[index] = rows[index].copy(values = values)
    }

    override fun delete(uri: Uri) {
        rows.removeAll { it.isAt(uri) }
    }

    override fun requestBrowsable(channelId: Long) {
        browsableRequests += channelId
    }

    override fun ensureChannelLogo(channelId: Long) {
        logosStoredFor += channelId
    }

    private fun table(name: String) = rows.filter { it.table == name }

    /** One row by id, or a channel's programs by the `channel` parameter. */
    private fun Row.isAt(uri: Uri): Boolean {
        if (table != uri.pathSegments.first()) return false
        val channel = uri.getQueryParameter("channel")
        return if (channel != null) {
            values.getAsLong("channel_id") == channel.toLong()
        } else {
            uri.pathSegments.getOrNull(1)?.toLong() == id
        }
    }
}
