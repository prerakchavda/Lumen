package com.seerflix.tv.core.player

import com.seerflix.tv.core.network.JellyfinMediaSourceDto
import com.seerflix.tv.core.network.JellyfinPlaybackInfoResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectLiveSourceTest {

    private fun info(vararg sources: JellyfinMediaSourceDto) =
        JellyfinPlaybackInfoResponse(mediaSources = sources.toList())

    private fun pick(vararg sources: JellyfinMediaSourceDto, sourceId: String? = null) =
        JellyfinPlaybackManager.pickDirectLiveSource(info(*sources), sourceId)

    @Test
    fun `provider ts url plays direct with its headers`() {
        val picked = pick(
            JellyfinMediaSourceDto(
                id = "a",
                path = "http://provider.example:8080/live/user/pass/123.ts",
                protocol = "Http",
                container = "mpegts",
                requiredHttpHeaders = mapOf("User-Agent" to "IPTV/1.0", "Referer" to "")
            )
        )!!
        assertEquals("http://provider.example:8080/live/user/pass/123.ts", picked.url)
        assertFalse(picked.isHls)
        assertEquals(mapOf("User-Agent" to "IPTV/1.0"), picked.headers)
    }

    @Test
    fun `m3u8 path or hls container counts as hls`() {
        assertTrue(pick(JellyfinMediaSourceDto(path = "https://cdn.example/ch/index.m3u8"))!!.isHls)
        assertTrue(pick(JellyfinMediaSourceDto(path = "https://cdn.example/ch/play", container = "hls"))!!.isHls)
    }

    @Test
    fun `non http sources fall back to jellyfin`() {
        assertNull(pick(JellyfinMediaSourceDto(path = "/mnt/tv/ch.ts", protocol = "File")))
        assertNull(pick(JellyfinMediaSourceDto(path = "udp://239.0.0.1:1234", protocol = "Udp")))
        assertNull(pick(JellyfinMediaSourceDto(path = null)))
        assertNull(pick(JellyfinMediaSourceDto(path = "rtsp://cam/stream", protocol = "Rtsp")))
    }

    @Test
    fun `streams served by jellyfin itself are not direct`() {
        assertNull(pick(JellyfinMediaSourceDto(path = "http://jf.local:8096/LiveTv/LiveStreamFiles/abc/stream.ts")))
        assertNull(pick(JellyfinMediaSourceDto(path = "http://jf.local:8096/Videos/abc/stream?Static=true")))
    }

    @Test
    fun `requested source is preferred`() {
        val picked = pick(
            JellyfinMediaSourceDto(id = "a", path = "http://one.example/a.ts"),
            JellyfinMediaSourceDto(id = "b", path = "http://two.example/b.ts"),
            sourceId = "b"
        )!!
        assertEquals("http://two.example/b.ts", picked.url)
    }
}
