package com.seerflix.lumen.proxy

import com.seerflix.lumen.proxy.release.EpisodeMatcher
import com.seerflix.lumen.proxy.release.EpisodeMatcher.FileRef
import com.seerflix.lumen.proxy.release.ReleaseParser
import com.seerflix.lumen.proxy.release.VideoCodec
import com.seerflix.lumen.proxy.sources.normalizeInfoHash
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReleaseMatchingTest {
    @Test
    fun parsesResolutionCodecAndFlags() {
        val a = ReleaseParser.parse("Show.Name.S01E02.1080p.WEB-DL.DDP5.1.H.264-GRP")
        assertEquals(1080, a.resolution)
        assertEquals(VideoCodec.H264, a.codec)
        assertEquals("eac3", a.audio)
        assertFalse(a.isRemux)

        val b = ReleaseParser.parse("Show.Name.S01E02.2160p.UHD.BluRay.REMUX.HDR.HEVC.TrueHD")
        assertEquals(2160, b.resolution)
        assertTrue(b.isRemux)
        assertTrue(b.isHdr)
        assertEquals(VideoCodec.HEVC, b.codec)

        val c = ReleaseParser.parse("Show S01E02 4K x265 10bit")
        assertEquals(2160, c.resolution)
        assertTrue(c.is10Bit)

        // "1080p" inside a word must not count, nor "4k" inside one.
        assertNull(ReleaseParser.parse("Show.S01E02.WEB.x264-4kids").resolution)
    }

    @Test
    fun episodeNumbersFromNames() {
        assertEquals(setOf(2), EpisodeMatcher.episodesIn("Show.S01E02.1080p.mkv", 1))
        assertEquals(setOf(2), EpisodeMatcher.episodesIn("show s1e2 720p", 1))
        assertEquals(emptySet(), EpisodeMatcher.episodesIn("Show.S02E02.1080p.mkv", 1))
        assertEquals(setOf(1, 2), EpisodeMatcher.episodesIn("Show.S01E01E02.1080p.mkv", 1))
        assertEquals(setOf(1, 2, 3), EpisodeMatcher.episodesIn("Show.S01E01-E03.mkv", 1))
        assertEquals(setOf(5), EpisodeMatcher.episodesIn("Show.S01E05-720p.mkv", 1))
        assertEquals(setOf(4), EpisodeMatcher.episodesIn("Show 1x04 Title.mkv", 1))
    }

    @Test
    fun matchesEpisodeInSeasonPack() {
        val files = listOf(
            FileRef(1, "Show.S01.1080p.WEB/Show.S01E01.1080p.WEB.mkv", 1_000),
            FileRef(2, "Show.S01.1080p.WEB/Show.S01E02.1080p.WEB.mkv", 1_100),
            FileRef(3, "Show.S01.1080p.WEB/Show.S01E02.sample.mkv", 10),
            FileRef(4, "Show.S01.1080p.WEB/Show.S01E03.1080p.WEB.mkv", 1_200),
            FileRef(5, "Show.S01.1080p.WEB/Show.S01.nfo", 1)
        )
        assertEquals(2, EpisodeMatcher.match(files, 1, 2)?.id)
        assertNull(EpisodeMatcher.match(files, 1, 9))
        assertNull(EpisodeMatcher.match(files, 2, 2))
    }

    @Test
    fun prefersDedicatedFileOverDoubleEpisode() {
        val files = listOf(
            FileRef(1, "Show.S01E01E02.mkv", 2_000),
            FileRef(2, "Show.S01E02.mkv", 1_000)
        )
        assertEquals(2, EpisodeMatcher.match(files, 1, 2)?.id)
        assertEquals(1, EpisodeMatcher.match(files, 1, 1)?.id)
    }

    @Test
    fun singleEpisodeTorrentWithoutNumberInFileName() {
        val files = listOf(FileRef(7, "Show.Episode.Title.mkv", 900), FileRef(8, "readme.txt", 1))
        assertEquals(7, EpisodeMatcher.match(files, 1, 2, releaseName = "Show.S01E02.1080p.WEB")?.id)
        assertNull(EpisodeMatcher.match(files, 1, 3, releaseName = "Show.S01E02.1080p.WEB"))
    }

    @Test
    fun seasonFolderWithBareEpisodeNumbers() {
        val files = listOf(
            FileRef(1, "Show/Season 1/01 - Pilot.mkv", 900),
            FileRef(2, "Show/Season 1/02 - Second.mkv", 900)
        )
        assertEquals(2, EpisodeMatcher.match(files, 1, 2)?.id)
        assertNull(EpisodeMatcher.match(files, 2, 2))
    }

    @Test
    fun normalizesHashes() {
        val hex = "0123456789abcdef0123456789abcdef01234567"
        assertEquals(hex, normalizeInfoHash(hex.uppercase()))
        assertEquals(hex, normalizeInfoHash("magnet:?xt=urn:btih:$hex&dn=x"))
        // Base32 form of the same hash.
        assertEquals(hex, normalizeInfoHash("AERUKZ4JVPG66AJDIVTYTK6N54ASGRLH"))
        assertNull(normalizeInfoHash("not-a-hash"))
    }
}
