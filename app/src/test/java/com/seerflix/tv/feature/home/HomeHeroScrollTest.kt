package com.seerflix.tv.feature.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeHeroScrollTest {

    @Test
    fun `hero at top with zero offset is not scrolled away`() {
        assertFalse(
            isHeroScrolledAway(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                hasHero = true,
                thresholdPx = 80
            )
        )
    }

    @Test
    fun `tiny offset under threshold keeps hero visible`() {
        assertFalse(
            isHeroScrolledAway(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 40,
                hasHero = true,
                thresholdPx = 80
            )
        )
    }

    @Test
    fun `partial hero scroll past threshold switches to compact info header`() {
        // Focusing the first row on Movies/TV Shows leaves item 0 (hero) partially visible
        // with its title/meta scrolled off the top: the compact header must take over.
        assertTrue(
            isHeroScrolledAway(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 220,
                hasHero = true,
                thresholdPx = 80
            )
        )
    }

    @Test
    fun `past first item always shows compact header`() {
        assertTrue(
            isHeroScrolledAway(
                firstVisibleItemIndex = 1,
                firstVisibleItemScrollOffset = 0,
                hasHero = true,
                thresholdPx = 80
            )
        )
    }

    @Test
    fun `without hero item 0 scroll offset does not trigger hero-scrolled-away`() {
        assertFalse(
            isHeroScrolledAway(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 120,
                hasHero = false,
                thresholdPx = 80
            )
        )
    }
}
