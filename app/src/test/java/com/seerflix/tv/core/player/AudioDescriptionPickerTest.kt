package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.TrackOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioDescriptionPickerTest {

    private fun track(index: Int, label: String, lang: String?, default: Boolean = false) =
        TrackOption(index = index, label = label, language = lang, codec = "aac", isDefault = default)

    @Test
    fun `recognises common audio description titles`() {
        listOf(
            "Audio Description - English - AAC - Stereo",
            "English (Descriptive) - AC3 - 5.1",
            "English AD - AAC",
            "[AD] English",
            "Français - Audiodescription",
            "Deutsch Hörfilm",
            "Visually Impaired - English"
        ).forEach { assertTrue(it, AudioDescriptionPicker.isAudioDescription(track(1, it, "eng"))) }
        listOf("English - TrueHD - 7.1", "Commentary - English", "Adventure Mix - English")
            .forEach { assertFalse(it, AudioDescriptionPicker.isAudioDescription(track(1, it, "eng"))) }
    }

    @Test
    fun `picks the description track in the preferred language only`() {
        val tracks = listOf(
            track(1, "English - TrueHD - 7.1", "eng", default = true),
            track(2, "Español - AC3 - 5.1", "spa"),
            track(3, "Audio Description - Español - AAC", "spa"),
            track(4, "Audio Description - English - AAC", "eng")
        )
        assertEquals(4, AudioDescriptionPicker.pick(tracks, null)?.index)
        assertEquals(3, AudioDescriptionPicker.pick(tracks, "es")?.index)
        assertNull(AudioDescriptionPicker.pick(tracks, "fr"))
    }

    @Test
    fun `no description track means no change`() {
        val tracks = listOf(track(1, "English - AC3", "eng", default = true), track(2, "Commentary", "eng"))
        assertNull(AudioDescriptionPicker.pick(tracks, "en"))
    }

    @Test
    fun `untagged description track is used when nothing tagged matches`() {
        val tracks = listOf(track(1, "English - AC3", "eng", default = true), track(2, "Audio Description", null))
        assertEquals(2, AudioDescriptionPicker.pick(tracks, null)?.index)
    }
}
