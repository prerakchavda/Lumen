package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackProfileTest {
    private val viewer = UserProfile(
        "p",
        "Player",
        "user",
        "token",
        preferredAudioLang = "eng",
        preferredSubtitleLang = "fra"
    )

    @Test fun reloadPreservesOverridesButNewTitleUsesProfile() {
        val old = PlayerUiState(preferredAudioLang = "spa", preferredSubtitleLang = "deu", nightModeEnabled = true)
        val reload = old.withPlaybackProfile(viewer, sameItem = true, automaticNightMode = false)
        assertTrue(reload.nightModeEnabled)
        assertEquals("spa", reload.preferredAudioLang)
        assertEquals("deu", reload.preferredSubtitleLang)
        val fresh = old.withPlaybackProfile(viewer, sameItem = false, automaticNightMode = false)
        assertFalse(fresh.nightModeEnabled)
        assertEquals("eng", fresh.preferredAudioLang)
        assertEquals("fra", fresh.preferredSubtitleLang)
        assertTrue(fresh.withPlaybackProfile(viewer, sameItem = false, automaticNightMode = true).nightModeEnabled)
    }

    @Test fun versionSwitchRejectsWrongLanguageAndForcedTracks() {
        val wanted = TrackOption(0, "English", "eng", "aac")
        val wrong = listOf(wanted.copy(isForced = true), wanted.copy(language = "spa"))
        assertNull(matchVersionTrack(wanted, wrong))
        val match = wanted.copy(index = 1)
        assertEquals(match, matchVersionTrack(wanted, wrong + wanted.copy(codec = "ac3") + match))
    }
}
