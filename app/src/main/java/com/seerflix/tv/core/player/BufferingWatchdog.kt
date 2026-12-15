package com.seerflix.tv.core.player

/** Sampled on the player's existing ticker using elapsed realtime. Fire once per continuous stall. */
internal class BufferingWatchdog(private val timeoutMs: Long = 30_000L) {
    private var token: Int? = null
    private var since = 0L
    private var fired = false

    fun timedOut(streamToken: Int?, waitingForPlayback: Boolean, nowMs: Long, limitMs: Long = timeoutMs): Boolean {
        if (!waitingForPlayback || streamToken == null) {
            token = null
            return false
        }
        if (token != streamToken) {
            token = streamToken
            since = nowMs
            fired = false
        }
        if (fired || nowMs - since < limitMs) return false
        fired = true
        return true
    }
}
