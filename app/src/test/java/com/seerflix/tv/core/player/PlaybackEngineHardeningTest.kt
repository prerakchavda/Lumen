package com.seerflix.tv.core.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.seerflix.tv.core.data.TraktAccount
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.network.JellyfinSocketClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.TraktApi
import com.seerflix.tv.core.network.TraktDeviceCodeDto
import com.seerflix.tv.core.network.TraktDeviceCodeRequest
import com.seerflix.tv.core.network.TraktDeviceTokenRequest
import com.seerflix.tv.core.network.TraktRefreshRequest
import com.seerflix.tv.core.network.TraktScrobbleRequest
import com.seerflix.tv.core.network.TraktTitleDto
import com.seerflix.tv.core.network.TraktTokenDto
import com.seerflix.tv.core.network.TraktWatchedMovieDto
import com.seerflix.tv.core.network.TraktWatchedShowDto
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PlaybackEngineHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `FrameRateMatcher switches 23_976fps on 120Hz and 29_97fps on 60Hz to native fractional rates`() {
        val m120 = DisplayModeCandidate(1, 3840, 2160, 120.00f)
        val m60 = DisplayModeCandidate(2, 3840, 2160, 60.00f)
        val m5994 = DisplayModeCandidate(3, 3840, 2160, 59.94f)
        val m23976 = DisplayModeCandidate(4, 3840, 2160, 23.976f)
        val m24 = DisplayModeCandidate(5, 3840, 2160, 24.00f)
        val modes = listOf(m120, m60, m5994, m23976, m24)

        // 23.976 fps on 120.00 Hz (0.12 Hz drift -> 1 frame drop every 41s) should switch to native 23.976 Hz.
        val picked23 = FrameRateMatcher.selectBestDisplayMode(23.976f, m120, modes, FrameRateMatchMode.ALWAYS)
        assertEquals(m23976, picked23)

        // 29.97 fps on 60.00 Hz should switch to 59.94 Hz (2x exact multiple).
        val picked29 = FrameRateMatcher.selectBestDisplayMode(29.97f, m60, modes, FrameRateMatchMode.ALWAYS)
        assertEquals(m5994, picked29)

        // True 24.000 fps on 120.00 Hz IS an exact 5x multiple -> skip switch (null).
        assertNull(FrameRateMatcher.selectBestDisplayMode(24.00f, m120, modes, FrameRateMatchMode.ALWAYS))
    }

    @Test
    fun `ChannelDownmixProcessor normalizes 5_1 and 7_1 peaks without clipping`() {
        val proc = ChannelDownmixProcessor(initialMaxOutputChannels = 2)
        val in51 = AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_PCM_16BIT)
        proc.configure(in51)
        proc.flush()

        val buf = ByteBuffer.allocateDirect(6 * 2).order(ByteOrder.nativeOrder())
        // Worst-case full-scale positive signal on every channel simultaneously
        repeat(6) { buf.putShort(Short.MAX_VALUE) }
        buf.flip()
        proc.queueInput(buf)
        val out = proc.getOutput().order(ByteOrder.nativeOrder())
        val left = out.getShort().toInt()
        val right = out.getShort().toInt()
        assertTrue("Expected positive non-wrapped output, got L=$left R=$right", left > 25_000 && right > 25_000)
        assertTrue("Output must not exceed Short.MAX_VALUE", left <= Short.MAX_VALUE && right <= Short.MAX_VALUE)
    }

    @Test
    fun `NightModeProcessor boosts center dialogue on 3ch and 5ch tracks without crashing`() {
        val proc = NightModeProcessor()
        proc.setEnabled(true)

        for (channels in listOf(3, 5, 6)) {
            val fmt = AudioProcessor.AudioFormat(48_000, channels, C.ENCODING_PCM_16BIT)
            proc.configure(fmt)
            proc.flush()
            val buf = ByteBuffer.allocateDirect(channels * 2 * 16).order(ByteOrder.nativeOrder())
            repeat(16) {
                for (c in 0 until channels) {
                    // Put quiet dialogue on center channel (index 2)
                    buf.putShort(if (c == 2) 2000 else 0)
                }
            }
            buf.flip()
            proc.queueInput(buf)
            val out = proc.getOutput().order(ByteOrder.nativeOrder())
            assertEquals(channels * 2 * 16, out.remaining())
            // Check center sample on last frame is boosted above input
            out.position((15 * channels + 2) * 2)
            val boostedCenter = out.getShort().toInt()
            assertTrue("Expected center channel boost for ${channels}ch, got $boostedCenter", boostedCenter > 2000)
        }
    }

    @Test
    fun `AssSubtitleParser strips vector drawings, parses inline style spans, and indexes long cues`() {
        val ass = """
            [Script Info]
            PlayResX: 1920
            PlayResY: 1080
            [V4+ Styles]
            Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
            Style: Default,Arial,48,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,2,0,2,10,10,10,1
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:04.00,Default,,0,0,0,,{\p1}m 0 0 l 100 0 100 100 0 100{\p0}
            Dialogue: 0,0:00:02.00,0:00:05.00,Default,,0,0,0,,Hello {\i1}italic{\i0} and {\b1}bold{\r} world
            Dialogue: 0,0:00:00.00,0:02:00.00,Default,,0,0,0,,Long sign banner
        """.trimIndent()

        val cues = AssSubtitleParser.parse(ass)
        // Vector drawing line must be skipped completely!
        assertEquals(2, cues.size)

        val styled = cues.first { it.text.contains("italic") }
        assertTrue("Inline spans should preserve italic/bold segments", styled.spans.size >= 3)
        assertTrue(styled.spans.any { it.isItalic && it.text.contains("italic") })
        assertTrue(styled.spans.any { it.isBold && it.text.contains("bold") })

        // AssCueIndex must still find a 2-minute (>30s) long cue at t = 90s!
        val index = AssCueIndex(cues)
        val at90s = index.activeAt(90_000L)
        assertEquals(1, at90s.size)
        assertEquals("Long sign banner", at90s.first().text)
    }

    @Test
    fun `JellyfinSocketClient parseServerTime parses Z, +00_00, and numeric timezone offsets`() {
        val z = JellyfinSocketClient.parseServerTime("2026-12-07T18:00:00.0000000Z")
        val plusZero = JellyfinSocketClient.parseServerTime("2026-12-07T18:00:00.0000000+00:00")
        val offset = JellyfinSocketClient.parseServerTime("2026-12-07T19:00:00+01:00")

        assertNotNull(z)
        assertEquals(z, plusZero)
        assertEquals(z, offset)
        assertNull(JellyfinSocketClient.parseServerTime("not-a-timestamp"))
    }

    @Test
    fun `TraktAccount scrobbles START, PAUSE, and STOP for movies and episodes`() = runTest {
        val prefs =
            SessionPreferences(
                File(tempFolder.root, "trakt_scrobble.preferences_pb"),
                Json { ignoreUnknownKeys = true }
            )
        prefs.saveTraktToken(
            "u1",
            TraktTokenDto(
                accessToken = "tok-123",
                refreshToken = "ref-123",
                expiresIn = 7_776_000,
                createdAt = 1_000_000L
            )
        )
        val calls = mutableListOf<Pair<String, TraktScrobbleRequest>>()
        val fakeApi = object : TraktApi {
            override suspend fun deviceCode(body: TraktDeviceCodeRequest) = TraktDeviceCodeDto()
            override suspend fun deviceToken(body: TraktDeviceTokenRequest): retrofit2.Response<TraktTokenDto> =
                throw UnsupportedOperationException()
            override suspend fun refreshToken(body: TraktRefreshRequest) = TraktTokenDto()
            override suspend fun recommendedMovies(
                bearer: String,
                limit: Int,
                ignoreCollected: Boolean,
                ignoreWatchlisted: Boolean
            ) =
                emptyList<TraktTitleDto>()
            override suspend fun recommendedShows(
                bearer: String,
                limit: Int,
                ignoreCollected: Boolean,
                ignoreWatchlisted: Boolean
            ) =
                emptyList<TraktTitleDto>()
            override suspend fun watchedMovies(
                period: String,
                limit: Int,
                years: String?
            ) = emptyList<TraktWatchedMovieDto>()
            override suspend fun watchedShows(
                period: String,
                limit: Int,
                status: String?
            ) = emptyList<TraktWatchedShowDto>()
            override suspend fun scrobbleStart(bearer: String, body: TraktScrobbleRequest) { calls += "start" to body }
            override suspend fun scrobblePause(bearer: String, body: TraktScrobbleRequest) { calls += "pause" to body }
            override suspend fun scrobbleStop(bearer: String, body: TraktScrobbleRequest) { calls += "stop" to body }
        }
        val account = TraktAccount(fakeApi, prefs, clientId = "cid", clientSecret = "csec") { 1_000_050_000L }

        assertTrue(
            account.scrobble(
                "u1",
                TraktAccount.ScrobbleAction.START,
                tmdbId = 603,
                isEpisode = false,
                progressPercent = 5f
            )
        )
        assertTrue(
            account.scrobble(
                "u1",
                TraktAccount.ScrobbleAction.PAUSE,
                tmdbId = 1396,
                isEpisode = true,
                seasonNumber = 1,
                episodeNumber = 2,
                progressPercent = 42f
            )
        )
        assertTrue(
            account.scrobble(
                "u1",
                TraktAccount.ScrobbleAction.STOP,
                tmdbId = 603,
                isEpisode = false,
                progressPercent = 96f
            )
        )

        assertEquals(3, calls.size)
        assertEquals("start", calls[0].first)
        assertEquals(603, calls[0].second.movie?.ids?.tmdb)
        assertEquals("pause", calls[1].first)
        assertEquals(1396, calls[1].second.show?.ids?.tmdb)
        assertEquals(1, calls[1].second.episode?.season)
        assertEquals(2, calls[1].second.episode?.number)
        assertEquals("stop", calls[2].first)
        assertEquals(96f, calls[2].second.progress)
    }
}
