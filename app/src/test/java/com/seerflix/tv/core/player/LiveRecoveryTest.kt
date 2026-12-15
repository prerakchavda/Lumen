package com.seerflix.tv.core.player

import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.LiveRecovery.Action
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LiveRecoveryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `direct stream that never played falls back to jellyfin at once`() {
        assertEquals(
            Action.FALLBACK_TO_SERVER,
            LiveRecovery.decide(isDirectLive = true, started = false, reconnects = 0, freshSessions = 0)
        )
    }

    @Test
    fun `playing direct stream reconnects then falls back`() {
        assertEquals(Action.RECONNECT, LiveRecovery.decide(true, true, 0, 0))
        assertEquals(Action.RECONNECT, LiveRecovery.decide(true, true, LiveRecovery.DIRECT_MAX_RECONNECTS - 1, 0))
        assertEquals(Action.FALLBACK_TO_SERVER, LiveRecovery.decide(true, true, LiveRecovery.DIRECT_MAX_RECONNECTS, 0))
    }

    @Test
    fun `server stream reconnects to same url then opens fresh sessions then gives up`() {
        assertEquals(Action.RECONNECT, LiveRecovery.decide(false, true, 0, 0))
        assertEquals(
            Action.RECONNECT,
            LiveRecovery.decide(false, true, LiveRecovery.SERVER_MAX_SAME_URL_RECONNECTS - 1, 0)
        )
        assertEquals(
            Action.FRESH_SESSION,
            LiveRecovery.decide(false, true, LiveRecovery.SERVER_MAX_SAME_URL_RECONNECTS, 0)
        )
        assertEquals(
            Action.GIVE_UP,
            LiveRecovery.decide(
                false,
                true,
                LiveRecovery.SERVER_MAX_SAME_URL_RECONNECTS,
                LiveRecovery.MAX_FRESH_SESSIONS
            )
        )
    }

    @Test
    fun `server stream that never played skips same url retries and is bounded`() {
        assertEquals(Action.FRESH_SESSION, LiveRecovery.decide(false, false, 0, 0))
        assertEquals(Action.FRESH_SESSION, LiveRecovery.decide(false, false, 0, LiveRecovery.MAX_FRESH_SESSIONS - 1))
        assertEquals(Action.GIVE_UP, LiveRecovery.decide(false, false, 0, LiveRecovery.MAX_FRESH_SESSIONS))
    }

    @Test
    fun `every path ends in give up or fallback within a bounded number of steps`() {
        // Simulates a stream that never recovers: the screen must reach the error, not loop.
        for (direct in listOf(true, false)) for (startedFirst in listOf(true, false)) {
            var isDirect = direct
            var started = startedFirst
            var reconnects = 0
            var fresh = 0
            var steps = 0
            var gaveUp = false
            while (steps < 50) {
                steps++
                when (LiveRecovery.decide(isDirect, started, reconnects, fresh)) {
                    Action.RECONNECT -> reconnects++
                    Action.FRESH_SESSION -> {
                        fresh++
                        reconnects = 0
                        started = false
                    }
                    Action.FALLBACK_TO_SERVER -> {
                        isDirect = false
                        reconnects = 0
                        started = false
                    }
                    Action.GIVE_UP -> {
                        gaveUp = true
                        break
                    }
                }
            }
            assertTrue("direct=$direct started=$startedFirst", gaveUp)
            assertTrue(
                steps <= 1 +
                    LiveRecovery.DIRECT_MAX_RECONNECTS + LiveRecovery.MAX_FRESH_SESSIONS +
                    LiveRecovery.SERVER_MAX_SAME_URL_RECONNECTS + 1
            )
        }
    }

    @Test
    fun `behind live is measured only for seekable live windows`() {
        assertNull(LiveRecovery.behindLiveMs(isSeekableLive = false, defaultPositionMs = 60_000L, positionMs = 0L))
        assertNull(LiveRecovery.behindLiveMs(isSeekableLive = true, defaultPositionMs = -1L, positionMs = 0L))
        assertEquals(30_000L, LiveRecovery.behindLiveMs(true, 90_000L, 60_000L))
        assertEquals(0L, LiveRecovery.behindLiveMs(true, 90_000L, 95_000L))
    }

    @Test
    fun `stall drift jumps to live only when the viewer did not timeshift`() {
        assertTrue(
            LiveRecovery.shouldJumpToLiveAfterStall(LiveRecovery.DRIFT_JUMP_TO_LIVE_MS, viewerTimeshifted = false)
        )
        assertFalse(
            LiveRecovery.shouldJumpToLiveAfterStall(LiveRecovery.DRIFT_JUMP_TO_LIVE_MS, viewerTimeshifted = true)
        )
        assertFalse(
            LiveRecovery.shouldJumpToLiveAfterStall(LiveRecovery.DRIFT_JUMP_TO_LIVE_MS - 1, viewerTimeshifted = false)
        )
        assertFalse(LiveRecovery.shouldJumpToLiveAfterStall(null, viewerTimeshifted = false))
    }

    @Test
    fun `timeshift seeks stay inside the live window`() {
        assertEquals(50_000L, LiveRecovery.timeshiftTarget(60_000L, -10_000L, 90_000L))
        assertEquals(0L, LiveRecovery.timeshiftTarget(5_000L, -10_000L, 90_000L))
        assertEquals(90_000L, LiveRecovery.timeshiftTarget(85_000L, 10_000L, 90_000L))
    }

    @Test
    fun `direct live failures expire after a day`() {
        val now = 1_000_000_000L
        assertTrue(JellyfinPlaybackManager.isRecentDirectLiveFailure(now - 1_000L, now))
        assertFalse(
            JellyfinPlaybackManager.isRecentDirectLiveFailure(
                now - JellyfinPlaybackManager.DIRECT_LIVE_FAILURE_TTL_MS,
                now
            )
        )
        // A clock set backwards doesn't keep a failure forever.
        assertFalse(JellyfinPlaybackManager.isRecentDirectLiveFailure(now + 60_000L, now))
    }

    @Test
    fun `direct live failures survive a restart`() = runBlocking {
        val file = tempFolder.newFile("live_recovery.preferences_pb")
        val json = Json { ignoreUnknownKeys = true }
        val prefs = SessionPreferences(file, json)
        assertEquals(emptyMap<String, Long>(), prefs.directLiveFailures())
        prefs.saveDirectLiveFailures(mapOf("home:ch1" to 123L))
        assertEquals(mapOf("home:ch1" to 123L), prefs.directLiveFailures())
    }
}
