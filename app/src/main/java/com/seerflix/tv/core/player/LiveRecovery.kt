package com.seerflix.tv.core.player

/**
 * What to do when a Live TV stream errors or sits buffering too long. Pure, so the policy can be
 * unit tested without a player.
 *
 * - A provider URL played directly that never started is switched to Jellyfin's stream at once.
 * - A direct stream that was playing gets a few quiet reconnects at the live edge, then Jellyfin.
 * - A stream relayed by Jellyfin gets [SERVER_MAX_SAME_URL_RECONNECTS] reconnects to the same URL
 *   (cheap, enough for a network blip). If that doesn't help, the server most likely ended the
 *   transcode / live stream, so the URL is dead: a fresh session is opened instead (new
 *   PlaybackInfo, new live stream), up to [MAX_FRESH_SESSIONS] times, then the error is shown.
 */
object LiveRecovery {
    enum class Action {
        /** Seek to the live edge and prepare the same URL again. */
        RECONNECT,

        /** Close this play session and open the channel again from scratch. */
        FRESH_SESSION,

        /** Stop playing the provider URL; stream the channel through Jellyfin. */
        FALLBACK_TO_SERVER,

        /** Show the error screen (Retry / Back). */
        GIVE_UP
    }

    /** Quiet reconnects of a direct (provider URL) stream in a row before falling back to Jellyfin. */
    const val DIRECT_MAX_RECONNECTS = 5

    /** Reconnects to the same Jellyfin URL before opening a fresh session. */
    const val SERVER_MAX_SAME_URL_RECONNECTS = 2

    /** Fresh sessions in a row (without the stream playing in between) before giving up. */
    const val MAX_FRESH_SESSIONS = 2

    /**
     * @param isDirectLive the stream is the provider / tuner URL, not Jellyfin's.
     * @param started this stream reached the ready state at least once.
     * @param reconnects same-URL reconnects since the stream last played (or was opened).
     * @param freshSessions fresh sessions opened since the channel last played.
     */
    fun decide(isDirectLive: Boolean, started: Boolean, reconnects: Int, freshSessions: Int): Action = when {
        isDirectLive && !started -> Action.FALLBACK_TO_SERVER
        isDirectLive -> if (reconnects < DIRECT_MAX_RECONNECTS) Action.RECONNECT else Action.FALLBACK_TO_SERVER
        // Never played: the same URL won't start on a second try either.
        !started -> if (freshSessions < MAX_FRESH_SESSIONS) Action.FRESH_SESSION else Action.GIVE_UP
        reconnects < SERVER_MAX_SAME_URL_RECONNECTS -> Action.RECONNECT
        freshSessions < MAX_FRESH_SESSIONS -> Action.FRESH_SESSION
        else -> Action.GIVE_UP
    }

    /** Behind the live edge by less than this counts as "live" (no timeshift shown). */
    const val AT_LIVE_TOLERANCE_MS = 10_000L

    /**
     * After a stall the player resumes where it stopped, so it plays behind the live edge. Speed
     * correction can't catch up with audio passthrough (and is slow anyway): when the viewer
     * didn't pause / rewind on purpose and the stream is this far behind, it jumps back to live.
     */
    const val DRIFT_JUMP_TO_LIVE_MS = 20_000L

    /**
     * How far [positionMs] is behind the live edge ([defaultPositionMs] of the live window), or
     * null when the stream has no seekable live window (e.g. a raw MPEG-TS provider stream).
     */
    fun behindLiveMs(isSeekableLive: Boolean, defaultPositionMs: Long, positionMs: Long): Long? {
        if (!isSeekableLive || defaultPositionMs < 0L) return null
        return (defaultPositionMs - positionMs).coerceAtLeast(0L)
    }

    /** True when a stall left the stream far enough behind live (and not on purpose) to jump back. */
    fun shouldJumpToLiveAfterStall(behindLiveMs: Long?, viewerTimeshifted: Boolean): Boolean =
        !viewerTimeshifted && behindLiveMs != null && behindLiveMs >= DRIFT_JUMP_TO_LIVE_MS

    /**
     * Target of a timeshift seek by [deltaMs] in a live window: never before the window start and
     * never past the live edge.
     */
    fun timeshiftTarget(positionMs: Long, deltaMs: Long, defaultPositionMs: Long): Long =
        (positionMs + deltaMs).coerceIn(0L, defaultPositionMs.coerceAtLeast(0L))
}
