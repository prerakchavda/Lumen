package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeRowLayoutTest {
    private val items = listOf(UnifiedMediaItem(id = "1", title = "Example", mediaType = MediaType.MOVIE))
    private fun row(id: String) = CatalogRow(id, id, RowStyle.POSTER, items)

    @Test fun seasonalPromotionNeverDuplicatesRows() {
        val layout = HomeRowLayout().apply {
            seasonal = listOf(row("one"), row("two"), row("three"))
            put("my_list", "My List", items)
            put("continue_watching", "Continue", items, RowStyle.CONTINUE_WATCHING)
            put("ready_to_watch", "Ready", items)
        }
        assertEquals(
            listOf("ready_to_watch", "continue_watching", "my_list", "one", "two", "three"),
            layout.ordered(null).map { it.id }
        )
        layout.promoteSeason = true
        assertEquals(
            listOf("ready_to_watch", "continue_watching", "one", "two", "my_list", "three"),
            layout.ordered(null).map { it.id }
        )
    }

    @Test fun eachTabPlacesAllItsEditorialRowsOnceRegardlessOfArrivalOrder() {
        for (type in listOf(MediaType.MOVIE, MediaType.SERIES)) {
            val specs = EditorialRows.forTab(type)
            val layout = HomeRowLayout()
            specs.reversed().forEach { layout.put(it.id, it.title, items) }
            layout.put("next_up", "Next Up", emptyList())
            assertEquals(specs.map { it.id }, layout.ordered(type).map { it.id })
            assertEquals(emptyList<CatalogRow>(), layout.ordered(null))
        }
    }
}
