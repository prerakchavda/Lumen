package com.seerflix.tv.core.debrid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TorBoxProxyClientTest {
    @Test
    fun readyStreamIsParsed() {
        val body = """{"status":"ok","stream":{"url":"https://cdn.example/x.mkv","fileName":"Show.S01E02.mkv",
            "sizeBytes":2147483648,"releaseName":"Show.S01E02.1080p","infoHash":"aa","torrentId":5,"fileId":2,
            "resolution":1080,"videoCodec":"H264","is10Bit":false,"audio":"aac","container":"MKV","reusedExisting":true,"future":1}}"""
        val r = TorBoxProxyClient.parseResponse(200, body)
        assertTrue(r is TorBoxResolveResult.Ready)
        val s = (r as TorBoxResolveResult.Ready).stream
        assertEquals("https://cdn.example/x.mkv", s.url)
        assertEquals("1080p · H264 · AAC · MKV · 2.0 GB", s.summary())
    }

    @Test
    fun statusesMapToResults() {
        assertEquals(
            TorBoxResolveResult.NotCached,
            TorBoxProxyClient.parseResponse(404, """{"status":"not_cached","message":"No cached 1080p stream found"}""")
        )
        assertEquals(TorBoxResolveResult.NoReleases, TorBoxProxyClient.parseResponse(404, """{"status":"no_releases"}"""))
        assertEquals(TorBoxResolveResult.Unauthorized, TorBoxProxyClient.parseResponse(401, ""))
        assertEquals(
            TorBoxResolveResult.UpstreamError("TorBox down"),
            TorBoxProxyClient.parseResponse(502, """{"status":"upstream_error","message":"TorBox down"}""")
        )
        assertEquals(TorBoxResolveResult.UpstreamError("HTTP 500"), TorBoxProxyClient.parseResponse(500, "<html>"))
    }

    @Test
    fun proxyUrlNormalization() {
        assertEquals("http://192.168.1.10:8787", TorBoxProxyClient.normalizeProxyUrl(" 192.168.1.10:8787/ "))
        assertEquals("https://proxy.example.com", TorBoxProxyClient.normalizeProxyUrl("https://proxy.example.com/"))
        assertNull(TorBoxProxyClient.normalizeProxyUrl(""))
        assertNull(TorBoxProxyClient.normalizeProxyUrl("http://"))
    }
}
