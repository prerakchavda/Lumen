package com.seerflix.tv.ui.components

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.theme.specForPreset
import org.junit.Assert.assertEquals
import org.junit.Test

class RowArtworkTest {
    private val movie = UnifiedMediaItem(
        id = "test",
        title = "Test",
        mediaType = MediaType.MOVIE,
        backdropUrl = "landscape",
        posterUrl = "portrait"
    )

    @Test
    fun rankedCardsMatchEachPreset() {
        fun ranked(preset: UiPreset) = rowArtwork(specForPreset(preset), RowStyle.TOP_10, movie)

        assertEquals(RowArtwork("landscape", 232f, 130.5f), ranked(UiPreset.APPLE_TV))
        assertEquals(RowArtwork("portrait", 146f, 219f), ranked(UiPreset.DISNEY_PLUS))
        assertEquals(RowArtwork("portrait", 128f, 192f), ranked(UiPreset.NETFLIX))
    }

    @Test
    fun missingImagesFallBackWithoutChangingCardSize() {
        val spec = specForPreset(UiPreset.NETFLIX)
        val landscape = rowArtwork(spec, RowStyle.CONTINUE_WATCHING, movie.copy(backdropUrl = null))
        val portrait = rowArtwork(spec, RowStyle.POSTER, movie.copy(posterUrl = null))

        assertEquals(RowArtwork("portrait", 212f, 119.25f), landscape)
        assertEquals(RowArtwork("landscape", 136f, 204f), portrait)
    }
}
