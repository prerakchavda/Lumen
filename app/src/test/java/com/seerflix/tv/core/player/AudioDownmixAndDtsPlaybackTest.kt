package com.seerflix.tv.core.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.seerflix.tv.core.network.JellyfinMediaSourceDto
import com.seerflix.tv.core.network.JellyfinMediaStreamDto
import com.seerflix.tv.core.network.JellyfinPlaybackInfoResponse
import com.seerflix.tv.core.network.NetworkModule
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioDownmixAndDtsPlaybackTest {

    @After
    fun tearDown() {
        FfmpegAudioSupport.availabilityOverrideForTesting = null
    }

    private val googleTvHdr10NoDts = DeviceMediaCapabilities.BASELINE.copy(
        hevc = true,
        hevcMain10 = true,
        displayHdr10 = true,
        maxResolution = mapOf("h264" to (3840 to 2160), "hevc" to (3840 to 2160)),
        passthroughDts = false,
        passthroughDtsHd = false,
        passthroughTrueHd = false,
        dtsDecoder = false,
        trueHdDecoder = false,
        softwareAudioDecoderAvailable = true,
        maxPcmChannels = 2
    )

    @Test
    fun `stereo downmix DeviceProfile excludes DTS and caps AudioChannels to 2 while keeping 4K HDR10 video`() {
        FfmpegAudioSupport.availabilityOverrideForTesting = true
        val profile = JellyfinPlaybackManager.buildDeviceProfile(
            audioPassthroughEnabled = true,
            stereoDownmixEnabled = true,
            capabilities = googleTvHdr10NoDts,
            softwareAudioDecodingEnabled = true
        )

        val directAudio = profile.directPlayProfiles.first().audioCodec.split(',')
        assertFalse("dts" in directAudio)
        assertFalse("dca" in directAudio)
        assertFalse("truehd" in directAudio)

        val audioCodecProfile = profile.codecProfiles.firstOrNull { it.type == "Audio" }
        assertTrue(audioCodecProfile != null)
        val chCondition = audioCodecProfile!!.conditions.firstOrNull { it.property == "AudioChannels" }
        assertEquals("LessThanEqual", chCondition?.condition)
        assertEquals("2", chCondition?.value)

        val transcode = profile.transcodingProfiles.first()
        assertEquals("hls", transcode.protocol)
        assertEquals("ts", transcode.container)
        assertEquals("h264,hevc", transcode.videoCodec)
        assertEquals("aac,mp3", transcode.audioCodec)
        assertEquals("2", transcode.maxAudioChannels)
        assertEquals("Streaming", transcode.context)
        assertTrue(transcode.breakOnNonKeyFrames)

        // 4K HDR10 HEVC stays eligible for DirectStream (-c:v copy) instead of forcing video transcode.
        val hevcRanges = profile.codecProfiles.first { it.codec == "hevc" }.conditions
            .first { it.property == "VideoRangeType" }.value.split('|')
        assertTrue("HDR10" in hevcRanges)

        // Codec-agnostic Audio profile omits null "Codec" in JSON (Jellyfin convention).
        val serialized = NetworkModule.provideJson().encodeToString(profile)
        assertTrue(serialized.contains("\"Property\":\"AudioChannels\""))
        assertTrue(serialized.contains("\"MaxAudioChannels\":\"2\""))
    }

    @Test
    fun `buildStreamUrl with Downmix ON preserves server transcodingUrl instead of discarding it`() {
        val serverTranscodeUrl =
            "/videos/movie-4k/master.m3u8?DeviceId=tv-device-1&MediaSourceId=src-4k" +
                "&VideoCodec=hevc,h264&AudioCodec=aac,mp3&AudioStreamIndex=1" +
                "&PlaySessionId=ps-1&TranscodingMaxAudioChannels=2&SegmentContainer=ts" +
                "&TranscodeReasons=AudioCodecNotSupported"
        val source = JellyfinMediaSourceDto(
            id = "src-4k",
            container = "mkv",
            supportsDirectPlay = false,
            supportsDirectStream = true,
            supportsTranscoding = true,
            transcodingUrl = serverTranscodeUrl,
            defaultAudioStreamIndex = 1,
            mediaStreams = listOf(
                JellyfinMediaStreamDto(index = 0, type = "Video", codec = "hevc", width = 3840, height = 2160),
                JellyfinMediaStreamDto(index = 1, type = "Audio", codec = "dts", channels = 8, isDefault = true),
                JellyfinMediaStreamDto(index = 2, type = "Subtitle", codec = "PGSSUB")
            )
        )

        val (url, isHls) = JellyfinPlaybackManager.buildStreamUrl(
            base = "http://jf.local:8096",
            token = "tok-xyz",
            itemId = "movie-4k",
            source = source,
            playSessionId = "ps-1",
            maxBitrateBps = null,
            stereoDownmix = true,
            deviceId = "tv-device-1"
        )

        assertTrue(isHls)
        assertTrue(url.startsWith("http://jf.local:8096/videos/movie-4k/master.m3u8?"))
        assertTrue(url.contains("DeviceId=tv-device-1"))
        assertTrue(url.contains("SegmentContainer=ts"))
        assertTrue(url.contains("TranscodingMaxAudioChannels=2"))
        assertTrue(url.contains("TranscodeReasons=AudioCodecNotSupported"))
        assertTrue(url.contains("api_key=tok-xyz"))
    }

    @Test
    fun `buildStreamUrl fallback HLS URL includes DeviceId, SegmentContainer, and TranscodingMaxAudioChannels`() {
        val source = JellyfinMediaSourceDto(
            id = "src-4k",
            supportsDirectPlay = true,
            transcodingUrl = null,
            defaultAudioStreamIndex = 1,
            mediaStreams = listOf(
                JellyfinMediaStreamDto(index = 0, type = "Video", codec = "hevc", width = 3840, height = 2160),
                JellyfinMediaStreamDto(index = 1, type = "Audio", codec = "dts", channels = 8, isDefault = true)
            )
        )

        val (url, isHls) = JellyfinPlaybackManager.buildStreamUrl(
            base = "http://jf.local:8096",
            token = "tok-xyz",
            itemId = "movie-4k",
            source = source,
            playSessionId = "ps-1",
            maxBitrateBps = null,
            stereoDownmix = true,
            deviceId = "tv-device-1"
        )

        assertTrue(isHls)
        assertTrue(url.contains("DeviceId=tv-device-1"))
        assertTrue(url.contains("SegmentContainer=ts"))
        assertTrue(url.contains("BreakOnNonKeyFrames=true"))
        assertTrue(url.contains("AudioStreamIndex=1"))
        assertTrue(url.contains("MaxAudioChannels=2"))
        assertTrue(url.contains("TranscodingMaxAudioChannels=2"))
    }

    @Test
    fun `buildStreamUrl with Downmix ON still DirectPlays native 2ch stereo when approved`() {
        val stereoSource = JellyfinMediaSourceDto(
            id = "src-stereo",
            supportsDirectPlay = true,
            transcodingUrl = null,
            defaultAudioStreamIndex = 1,
            mediaStreams = listOf(
                JellyfinMediaStreamDto(index = 0, type = "Video", codec = "hevc", width = 3840, height = 2160),
                JellyfinMediaStreamDto(index = 1, type = "Audio", codec = "aac", channels = 2, isDefault = true)
            )
        )

        val (url, isHls) = JellyfinPlaybackManager.buildStreamUrl(
            base = "http://jf.local:8096",
            token = "tok-xyz",
            itemId = "movie-stereo",
            source = stereoSource,
            playSessionId = "ps-1",
            maxBitrateBps = null,
            stereoDownmix = true,
            deviceId = "tv-device-1"
        )

        assertFalse(isHls)
        assertTrue(url.contains("/Videos/movie-stereo/stream?Static=true"))
    }

    @Test
    fun `directPlaysUnsupportedAudio catches multi-channel tracks that violate AudioChannels cap`() {
        val downmixProfile = JellyfinPlaybackManager.buildDeviceProfile(
            stereoDownmixEnabled = true,
            capabilities = googleTvHdr10NoDts
        )
        val surroundAacPlayback = JellyfinPlaybackInfoResponse(
            mediaSources = listOf(
                JellyfinMediaSourceDto(
                    id = "src-51",
                    supportsDirectPlay = true,
                    mediaStreams = listOf(
                        JellyfinMediaStreamDto(index = 0, type = "Video", codec = "hevc"),
                        JellyfinMediaStreamDto(index = 1, type = "Audio", codec = "aac", channels = 6, isDefault = true)
                    )
                )
            )
        )
        assertTrue(JellyfinPlaybackManager.directPlaysUnsupportedAudio(surroundAacPlayback, null, downmixProfile))

        val stereoAacPlayback = JellyfinPlaybackInfoResponse(
            mediaSources = listOf(
                JellyfinMediaSourceDto(
                    id = "src-20",
                    supportsDirectPlay = true,
                    mediaStreams = listOf(
                        JellyfinMediaStreamDto(index = 0, type = "Video", codec = "hevc"),
                        JellyfinMediaStreamDto(index = 1, type = "Audio", codec = "aac", channels = 2, isDefault = true)
                    )
                )
            )
        )
        assertFalse(JellyfinPlaybackManager.directPlaysUnsupportedAudio(stereoAacPlayback, null, downmixProfile))
    }

    @Test
    fun `forceServerAudioTranscode excludes DTS and caps AudioChannels while preserving HEVC video`() {
        FfmpegAudioSupport.availabilityOverrideForTesting = true
        val profile = JellyfinPlaybackManager.buildDeviceProfile(
            audioPassthroughEnabled = true,
            stereoDownmixEnabled = false,
            capabilities = googleTvHdr10NoDts,
            softwareAudioDecodingEnabled = true,
            forceServerAudioTranscode = true
        )
        val directAudio = profile.directPlayProfiles.first().audioCodec.split(',')
        assertFalse("dts" in directAudio)
        assertFalse("truehd" in directAudio)
        assertEquals("aac,mp3", profile.transcodingProfiles.first().audioCodec)
        assertEquals("2", profile.transcodingProfiles.first().maxAudioChannels)
        assertEquals("h264,hevc", profile.transcodingProfiles.first().videoCodec)
    }

    @Test
    fun `ChannelDownmixProcessor downmixes 7_1 PCM to stereo and 5_1 and bypasses when within limit`() {
        val stereoProcessor = ChannelDownmixProcessor(initialMaxOutputChannels = 2)
        val in71 = AudioProcessor.AudioFormat(48_000, 8, C.ENCODING_PCM_16BIT)
        val outStereo = stereoProcessor.configure(in71)
        stereoProcessor.flush()
        assertTrue(stereoProcessor.isActive())
        assertEquals(2, outStereo.channelCount)
        assertEquals(C.ENCODING_PCM_16BIT, outStereo.encoding)

        // Feed 1 frame of 7.1 audio with pure center-channel dialogue (FC = 16000) and verify
        // it folds symmetrically into both Left and Right stereo channels with non-zero output.
        val inputBuf = ByteBuffer.allocateDirect(8 * 2).order(ByteOrder.nativeOrder())
        val frame71 = shortArrayOf(0, 0, 16_000, 0, 0, 0, 0, 0) // FL, FR, FC, LFE, BL, BR, SL, SR
        frame71.forEach { inputBuf.putShort(it) }
        inputBuf.flip()
        stereoProcessor.queueInput(inputBuf)
        val outBuf = stereoProcessor.getOutput().order(ByteOrder.nativeOrder())
        assertEquals(4, outBuf.remaining())
        val left = outBuf.getShort()
        val right = outBuf.getShort()
        assertEquals(left, right)
        assertTrue("Center dialogue should be clearly audible in stereo output, got $left", left > 4_000)

        // 7.1 -> 5.1 downmix
        val surroundProcessor = ChannelDownmixProcessor(initialMaxOutputChannels = 6)
        val out51 = surroundProcessor.configure(in71)
        surroundProcessor.flush()
        assertTrue(surroundProcessor.isActive())
        assertEquals(6, out51.channelCount)

        // 7.1 on 7.1 AVR -> transparent bypass
        val avrProcessor = ChannelDownmixProcessor(initialMaxOutputChannels = 8)
        avrProcessor.configure(in71)
        avrProcessor.flush()
        assertFalse(avrProcessor.isActive())
    }
}
