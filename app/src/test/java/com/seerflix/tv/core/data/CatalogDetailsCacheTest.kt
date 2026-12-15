package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogDetailsCacheTest {
    private fun item(id: String) = UnifiedMediaItem(id = id, title = id, mediaType = MediaType.MOVIE)

    @Test fun `keeps last accessed entry when capacity reached`() {
        var now = 10L
        val cache = CatalogDetailsCache(maxEntries = 2, ttlMs = 100L, nowMs = { now })
        cache["a"] = item("a")
        cache["b"] = item("b")
        assertEquals("a", cache["a"]?.id)
        cache["c"] = item("c")
        assertNull(cache["b"])
        assertEquals("a", cache["a"]?.id)
        assertEquals("c", cache["c"]?.id)
    }

    @Test fun `expires entries after ttl and clears watched state`() {
        var now = 0L
        val cache = CatalogDetailsCache(ttlMs = 100L, nowMs = { now })
        cache["movie"] = item("movie")
        now = 100L
        assertEquals("movie", cache["movie"]?.id)
        now = 101L
        assertNull(cache["movie"])
        cache["movie"] = item("movie")
        cache.clear()
        assertNull(cache["movie"])
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects zero capacity`() {
        CatalogDetailsCache(maxEntries = 0)
    }
}
