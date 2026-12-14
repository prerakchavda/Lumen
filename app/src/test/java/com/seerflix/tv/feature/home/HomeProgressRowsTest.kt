package com.seerflix.tv.feature.home

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class HomeProgressRowsTest {
    private val items = listOf(UnifiedMediaItem(id = "a", title = "One", mediaType = MediaType.MOVIE))
    private fun row(id: String) = CatalogRow(id = id, title = id, style = RowStyle.POSTER, items = items)

    @Test fun insertAfterReadyRowAndKeepSubsequentRefreshStable() {
        val base = listOf(row("ready_to_watch"), row("movies"))
        val result = base.withViewingProgress(items, items, emptySet(), "Watch", "Next")
        assertEquals(listOf("ready_to_watch", "continue_watching", "next_up", "movies"), result.map { it.id })
        assertSame(result, result.withViewingProgress(items, items, emptySet(), "Watch", "Next"))
        assertEquals(2, base.size)
    }

    @Test fun hiddenAndEmptyShelvesDisappearWithoutMovingOtherRows() {
        val base = listOf(row("movies"), row("next_up"), row("continue_watching"), row("shows"))
        val result = base.withViewingProgress(items, emptyList(), setOf("continue_watching"), "Watch", "Next")
        assertEquals(listOf("movies", "shows"), result.map { it.id })
    }

    @Test fun existingShelfKeepsItsCustomPositionAndGetsFreshLanguage() {
        val base = listOf(row("movies"), row("next_up"))
        val result = base.withViewingProgress(emptyList(), items, emptySet(), "Watch", "Suivant")
        assertEquals("Suivant", result[1].title)
        assertSame(base[0], result[0])
    }
}
