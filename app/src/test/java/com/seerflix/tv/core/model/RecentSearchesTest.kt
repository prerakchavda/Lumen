package com.seerflix.tv.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentSearchesTest {

    @Test
    fun `newest search goes first and duplicates move up ignoring case`() {
        val start = listOf("Dune", "Severance", "The Bear")
        assertEquals(
            listOf("severance", "Dune", "The Bear"),
            UserProfile.withRecentSearch(start, "  severance ")
        )
    }

    @Test
    fun `history is capped and very short queries are ignored`() {
        val full = (1..UserProfile.MAX_RECENT_SEARCHES).map { "query $it" }
        val next = UserProfile.withRecentSearch(full, "new one")
        assertEquals(UserProfile.MAX_RECENT_SEARCHES, next.size)
        assertEquals("new one", next.first())
        assertEquals(full, UserProfile.withRecentSearch(full, "a"))
    }

    @Test
    fun `inner whitespace is collapsed`() {
        assertEquals(listOf("star wars"), UserProfile.withRecentSearch(emptyList(), "star    wars"))
    }
}
