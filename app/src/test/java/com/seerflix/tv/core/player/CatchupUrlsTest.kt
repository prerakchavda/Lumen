package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.CatchupMode
import com.seerflix.tv.core.model.LiveTvSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class CatchupUrlsTest {

    private val start = ZonedDateTime.of(2026, 3, 1, 20, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
    private val end = start + 90 * 60_000L
    private val now = end + 3_600_000L

    @Test
    fun `parses Xtream live URLs`() {
        val s = CatchupUrls.parseXtream("http://panel.example:8080/live/user/pass/1234.ts")!!
        assertEquals("http://panel.example:8080", s.base)
        assertEquals("user", s.username)
        assertEquals("pass", s.password)
        assertEquals("1234", s.streamId)
        assertEquals("1234", CatchupUrls.parseXtream("http://panel.example/user/pass/1234")!!.streamId)
        assertNull(CatchupUrls.parseXtream("http://cdn.example/channel/index.m3u8"))
    }

    @Test
    fun `Xtream archive URL uses the panel time zone`() {
        val s = CatchupUrls.parseXtream("http://panel.example:8080/live/user/pass/1234.m3u8")!!
        assertEquals(
            "http://panel.example:8080/timeshift/user/pass/90/2026-03-01:20-00/1234.m3u8",
            CatchupUrls.xtreamArchive(s, start, end, null)
        )
        assertEquals(
            "http://panel.example:8080/timeshift/user/pass/90/2026-03-01:21-00/1234.m3u8",
            CatchupUrls.xtreamArchive(s, start, end, ZoneId.of("Europe/Berlin"))
        )
    }

    @Test
    fun `Flussonic archive URLs`() {
        val sec = start / 1000
        assertEquals(
            "http://flu.example/ch1/index-$sec-5400.m3u8?token=abc",
            CatchupUrls.flussonicArchive("http://flu.example/ch1/index.m3u8?token=abc", start, end)
        )
        assertEquals(
            "http://flu.example/ch1/timeshift_abs-$sec.ts",
            CatchupUrls.flussonicArchive("http://flu.example/ch1/mpegts", start, end)
        )
        assertNull(CatchupUrls.flussonicArchive("http://flu.example/ch1/stream.mp4", start, end))
    }

    @Test
    fun `custom templates fill placeholders and append queries`() {
        val sec = start / 1000
        assertEquals(
            "http://x/live.m3u8?a=1&utc=$sec&lutc=${now / 1000}",
            CatchupUrls.applyTemplate("?utc={utc}&lutc={lutc}", "http://x/live.m3u8?a=1", start, end, now)
        )
        assertEquals(
            "http://arch/2026/03/01/20-00?d=5400",
            CatchupUrls.applyTemplate("http://arch/{Y}/{m}/{d}/{H}-{M}?d=\${duration}", "http://x", start, end, now, ZoneOffset.UTC)
        )
    }

    @Test
    fun `build respects the mode and ignores future programmes`() {
        val live = "http://panel.example/live/u/p/7.ts"
        assertNull(CatchupUrls.build(live, start, end, now, LiveTvSettings(catchupMode = CatchupMode.OFF)))
        assertNull(CatchupUrls.build(live, now + 1000, now + 5000, now, LiveTvSettings()))
        assertEquals(
            "http://panel.example/timeshift/u/p/90/2026-03-01:20-00/7.ts",
            CatchupUrls.build(live, start, end, now, LiveTvSettings())
        )
        // A programme still on air is archived up to now.
        assertEquals(
            "http://panel.example/timeshift/u/p/30/2026-03-01:20-00/7.ts",
            CatchupUrls.build(live, start, end, start + 30 * 60_000L, LiveTvSettings())
        )
        assertEquals(
            "$live?s=${start / 1000}",
            CatchupUrls.build(live, start, end, now, LiveTvSettings(catchupMode = CatchupMode.CUSTOM, catchupTemplate = "?s={utc}"))
        )
    }
}
