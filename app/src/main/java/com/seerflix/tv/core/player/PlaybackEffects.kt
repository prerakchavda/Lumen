package com.seerflix.tv.core.player

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay

/** Brief READY transitions during a reconnect must not replenish the retry budget. */
@Composable
internal fun StablePlaybackEffect(isPlaying: Boolean, session: Any?, onStable: () -> Unit) {
    val latest by rememberUpdatedState(onStable)
    LaunchedEffect(isPlaying, session) {
        if (isPlaying && session != null) {
            delay(30_000L)
            latest()
        }
    }
}

/** Count only active playback and flush the final fraction of a tick on pause or disposal. */
@Composable
internal fun WatchTimeEffect(isPlaying: Boolean, addElapsed: (Long) -> Unit) {
    val latest by rememberUpdatedState(addElapsed)
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var last = SystemClock.elapsedRealtime()
        try {
            while (true) {
                delay(WatchTimeTracker.TICK_MS)
                val now = SystemClock.elapsedRealtime()
                latest(now - last)
                last = now
            }
        } finally {
            latest(SystemClock.elapsedRealtime() - last)
        }
    }
}
