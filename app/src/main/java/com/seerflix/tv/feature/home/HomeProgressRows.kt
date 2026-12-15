package com.seerflix.tv.feature.home

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem

/** Keep existing shelf positions so refreshes do not undo a customized Home layout. */
internal fun List<CatalogRow>.withViewingProgress(
    watching: List<UnifiedMediaItem>,
    next: List<UnifiedMediaItem>,
    hidden: Set<String>,
    watchingTitle: String,
    nextTitle: String
): List<CatalogRow> {
    val rows = toMutableList()
    fun update(id: String, title: String, items: List<UnifiedMediaItem>, after: String?) {
        val index = rows.indexOfFirst { it.id == id }
        if (id in hidden || items.isEmpty()) {
            if (index >= 0) rows.removeAt(index)
            return
        }
        if (index >= 0) {
            rows[index] = rows[index].copy(title = title, items = items)
            return
        }
        val anchor = rows.indexOfFirst { it.id == after }
        val start = if (rows.firstOrNull()?.id == "ready_to_watch") 1 else 0
        rows.add(
            if (anchor >= 0) anchor + 1 else start,
            CatalogRow(
                id = id,
                title = title,
                items = items,
                style = RowStyle.CONTINUE_WATCHING
            )
        )
    }
    update("continue_watching", watchingTitle, watching, null)
    update("next_up", nextTitle, next, "continue_watching")
    return if (rows == this) this else rows
}
