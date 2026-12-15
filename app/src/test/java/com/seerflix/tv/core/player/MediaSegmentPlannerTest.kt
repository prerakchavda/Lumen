package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.network.JellyfinMediaSegmentDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSegmentPlannerTest {

    private fun sec(s: Long) = s * 10_000_000L

    private fun session(
        segments: PlaybackSegments,
        isTrailer: Boolean = false,
        isLiveTv: Boolean = false
    ) = segments.applyTo(
        PlaybackSessionData(
            itemId = "movie-1",
            title = "Movie",
            subtitle = null,
            streamUrl = "http://x",
            isHls = false,
            mediaSourceId = "src",
            playSessionId = "ps",
            resumeTicks = 0L,
            runtimeTicks = sec(7200),
            isTrailer = isTrailer,
            isLiveTv = isLiveTv
        )
    )

    private val allSegments = PlaybackSegments.from(
        listOf(
            JellyfinMediaSegmentDto("Commercial", sec(900), sec(1020)),
            JellyfinMediaSegmentDto("Intro", sec(60), sec(150)),
            JellyfinMediaSegmentDto("Recap", sec(0), sec(45)),
            JellyfinMediaSegmentDto("Outro", sec(6900), sec(7150)),
            JellyfinMediaSegmentDto("Preview", sec(7150), sec(7200)),
            JellyfinMediaSegmentDto("Commercial", sec(3000), sec(3000)), // empty: dropped
            JellyfinMediaSegmentDto("Unknown", sec(10), sec(20))
        )
    )

    @Test
    fun `maps commercial preview and credits end, dropping empty and unknown segments`() {
        assertEquals(sec(7150), allSegments.creditsEndTicks)
        assertEquals(
            listOf(SkipSegmentType.COMMERCIAL, SkipSegmentType.PREVIEW),
            allSegments.extraSegments.map { it.type }
        )
        val ordered = AutoSkipHelper.segmentsOf(session(allSegments)).map { it.type }
        assertEquals(
            listOf(
                SkipSegmentType.RECAP,
                SkipSegmentType.INTRO,
                SkipSegmentType.COMMERCIAL,
                SkipSegmentType.CREDITS,
                SkipSegmentType.PREVIEW
            ),
            ordered
        )
    }

    @Test
    fun `trailers and live tv have no skippable segments`() {
        assertTrue(AutoSkipHelper.segmentsOf(session(allSegments, isTrailer = true)).isEmpty())
        assertTrue(AutoSkipHelper.segmentsOf(session(allSegments, isLiveTv = true)).isEmpty())
    }

    @Test
    fun `credits offer a skip button only when nothing plays next`() {
        val segments = AutoSkipHelper.segmentsOf(session(allSegments))
        assertEquals(
            SkipSegmentType.CREDITS,
            AutoSkipHelper.activeSkipSegment(segments, sec(7000), hasUpNext = false)?.type
        )
        assertNull(AutoSkipHelper.activeSkipSegment(segments, sec(7000), hasUpNext = true))
        assertEquals(
            SkipSegmentType.COMMERCIAL,
            AutoSkipHelper.activeSkipSegment(segments, sec(950), hasUpNext = true)?.type
        )
        assertNull(AutoSkipHelper.activeSkipSegment(segments, sec(500), hasUpNext = false))
    }

    @Test
    fun `segment end is exclusive so landing on it does not re-offer the button`() {
        val segments = AutoSkipHelper.segmentsOf(session(allSegments))
        assertNull(AutoSkipHelper.activeSkipSegment(segments, sec(150), hasUpNext = false))
    }

    @Test
    fun `auto-skip follows the intro and recap switches and never skips credits`() {
        val segments = AutoSkipHelper.segmentsOf(session(allSegments))
        fun candidate(pos: Long, intro: Boolean, recap: Boolean, skipped: Set<String> = emptySet()) =
            AutoSkipHelper.autoSkipCandidate(
                "movie-1",
                segments,
                sec(pos),
                intro,
                recap,
                skipped,
                autoSkipCommercials = intro
            )

        assertEquals(SkipSegmentType.RECAP, candidate(10, intro = false, recap = true)?.type)
        assertNull(candidate(10, intro = true, recap = false))
        assertEquals(SkipSegmentType.INTRO, candidate(100, intro = true, recap = false)?.type)
        assertEquals(SkipSegmentType.COMMERCIAL, candidate(950, intro = true, recap = false)?.type)
        assertEquals(SkipSegmentType.PREVIEW, candidate(7160, intro = true, recap = true)?.type)
        assertNull(candidate(7000, intro = true, recap = true))
    }

    @Test
    fun `ad breaks and previews follow their own switch`() {
        val segments = AutoSkipHelper.segmentsOf(session(allSegments))
        fun candidate(pos: Long, intro: Boolean, ads: Boolean) =
            AutoSkipHelper.autoSkipCandidate(
                "movie-1",
                segments,
                sec(pos),
                intro,
                false,
                emptySet(),
                autoSkipCommercials = ads
            )
        assertNull(candidate(950, intro = true, ads = false))
        assertEquals(SkipSegmentType.COMMERCIAL, candidate(950, intro = false, ads = true)?.type)
        assertEquals(SkipSegmentType.PREVIEW, candidate(7160, intro = false, ads = true)?.type)
        assertNull(candidate(100, intro = false, ads = true))
    }

    @Test
    fun `an auto-skipped segment is not skipped again after undo`() {
        val segments = AutoSkipHelper.segmentsOf(session(allSegments))
        val first = AutoSkipHelper.autoSkipCandidate("movie-1", segments, sec(950), true, true, emptySet())!!
        val again = AutoSkipHelper.autoSkipCandidate(
            "movie-1",
            segments,
            sec(950),
            true,
            true,
            setOf(first.key("movie-1"))
        )
        assertNull(again)
        // A different commercial in the same item still skips.
        val other = segments + SkipSegment(SkipSegmentType.COMMERCIAL, sec(4000), sec(4100))
        assertEquals(
            sec(4000),
            AutoSkipHelper.autoSkipCandidate(
                "movie-1",
                other,
                sec(4050),
                true,
                true,
                setOf(first.key("movie-1"))
            )?.startTicks
        )
    }
}
