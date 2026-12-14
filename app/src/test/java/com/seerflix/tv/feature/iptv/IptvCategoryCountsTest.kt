package com.seerflix.tv.feature.iptv

import org.junit.Assert.assertEquals
import org.junit.Test

class IptvCategoryCountsTest {
    @Test fun uncategorizedItemsOnlyContributeToTotalAndHiddenItemsAreSkipped() {
        val ids = sequenceOf("sports", null, "hidden", "sports", "news").constrainOnce()
        val counts = visibleCategoryCounts(ids) { it == "hidden" }
        assertEquals(mapOf(IptvVirtualCategory.ALL to 4, "sports" to 2, "news" to 1), counts)
    }

    @Test fun largeCatalogueIsReadOnce() {
        val ids = (0 until 50_000).asSequence().map { if (it % 2 == 0) "a" else "b" }.constrainOnce()
        val counts = visibleCategoryCounts(ids) { false }
        assertEquals(mapOf(IptvVirtualCategory.ALL to 50_000, "a" to 25_000, "b" to 25_000), counts)
    }
}
