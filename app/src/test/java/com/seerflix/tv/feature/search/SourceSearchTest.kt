package com.seerflix.tv.feature.search

import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceSearchTest {
    private val profile = UserProfile("p", "Profile", "owner", "test")
    private val show = LiveTvProgram("id", "Football", startMs = 10L, endMs = 20L)
    private val channel = LiveTvChannel("channel", null, "Sport", null, currentProgram = show)

    @Test fun onlyTheCurrentProgrammeCanMatch() {
        val channels = listOf(channel)
        assertTrue(guideHits(channels, "football", 9L).isEmpty())
        assertEquals("Sport · Football", guideHits(channels, "football", 10L).single().title)
        assertTrue(guideHits(channels, "football", 20L).isEmpty())
        assertEquals("Sport", guideHits(channels, "sport", 20L).single().title)
    }

    @Test fun profileAndProviderChangesInvalidatePendingSearches() {
        assertTrue(sameSearchProfile(profile, profile.copy(name = "Renamed")))
        assertFalse(sameSearchProfile(profile, profile.copy(jellyfinUserId = "other")))
        assertFalse(sameSearchProfile(profile, profile.copy(kidsMode = true)))
        assertFalse(sameSearchProfile(profile, null))
        val original = SourcePolicy(1, false, emptyMap())
        assertTrue(original.accepts(original, "a", "a"))
        assertFalse(original.accepts(original, "b", "a"))
        assertFalse(original.accepts(original.copy(revision = 2), "a", "a"))
        assertFalse(original.accepts(original.copy(hideAdult = true), "a", "a"))
        assertFalse(original.accepts(original.copy(hidden = mapOf("LIVE:1" to "Hidden")), "a", "a"))
    }
}
