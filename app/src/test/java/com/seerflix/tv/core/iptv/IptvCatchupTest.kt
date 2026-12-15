package com.seerflix.tv.core.iptv

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IptvCatchupTest {

    private val account = IptvAccount("http://line.example.com:8080", "user", "p@ss word")

    @Test
    fun `timeshift start uses the panel's own clock text`() {
        assertEquals("2024-05-01:20-30", XtreamClient.timeshiftStart("2024-05-01 20:30:00"))
        assertEquals("2024-05-01:07-05", XtreamClient.timeshiftStart("2024-05-01T07:05:00"))
        assertNull(XtreamClient.timeshiftStart("yesterday"))
    }

    @Test
    fun `catch-up links in both forms`() {
        assertEquals(
            "http://line.example.com:8080/timeshift/user/p%40ss%20word/60/2024-05-01:20-30/42.ts",
            XtreamClient.timeshiftUrl(account, 42, "2024-05-01 20:30:00", 60)
        )
        val php = XtreamClient.timeshiftPhpUrl(account, 42, "2024-05-01 20:30:00", 60)!!
        assertTrue(php.startsWith("http://line.example.com:8080/streaming/timeshift.php?"))
        assertTrue("stream=42" in php && "start=2024-05-01%3A20-30" in php && "duration=60" in php)
    }

    @Test
    fun `stream url for a catch-up playable is the timeshift link, live otherwise`() {
        val live = IptvPlayable(kind = IptvSection.LIVE, id = 42, title = "News")
        assertEquals(
            "http://line.example.com:8080/live/user/p%40ss%20word/42.ts",
            XtreamClient.streamUrl(account, live, "ts")
        )
        val catchup = live.copy(catchupStart = "2024-05-01 20:30:00", catchupDurationMin = 30)
        assertTrue(catchup.isCatchup)
        assertTrue(XtreamClient.streamUrl(account, catchup, "ts").contains("/timeshift/"))
    }

    @Test
    fun `guide entries keep the archive flag and the panel's start text`() {
        val root = Json.parseToJsonElement(
            """{"epg_listings":[
                {"title":"TmV3cw==","start":"2024-05-01 20:30:00","end":"2024-05-01 21:00:00","start_timestamp":"1714595400","stop_timestamp":"1714597200","has_archive":1},
                {"title":"Weather","start":"2024-05-01 21:00:00","end":"2024-05-01 21:10:00","start_timestamp":"1714597200","stop_timestamp":"1714597800","has_archive":0}
            ]}"""
        ) as JsonObject
        val list = XtreamClient.parseEpg(root)
        assertEquals(2, list.size)
        assertEquals("News", list[0].title)
        assertTrue(list[0].hasArchive)
        assertEquals("2024-05-01 20:30:00", list[0].serverStart)
        assertFalse(list[1].hasArchive)
    }
}
