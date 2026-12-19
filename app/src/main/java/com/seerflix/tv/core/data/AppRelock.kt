package com.seerflix.tv.core.data

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Decides when a PIN-protected profile is asked for its PIN again. The PIN used to be checked on a
 * cold start only, so a parent who pressed Home left their profile open for whoever came next.
 */
object AppRelock {
    /** A short trip to the launcher and back (wrong button, checking an input) does not lock. */
    const val GRACE_MS = 30_000L

    @Volatile
    private var handoffPending = false

    /**
     * Lumen itself is sending the viewer to another screen and expects them back: an external
     * player, voice search, the package installer, a trailer. The next return does not lock.
     */
    fun expectReturn() {
        handoffPending = true
    }

    /** Reads and clears the [expectReturn] marker; call once each time the app comes back. */
    fun consumeHandoff(): Boolean {
        val pending = handoffPending
        handoffPending = false
        return pending
    }

    private val requests = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    /** Emits when the app came back and the screen on top must give way to the profile picker. */
    val lockRequests: SharedFlow<Unit> = requests.asSharedFlow()

    fun requestLock() {
        requests.tryEmit(Unit)
    }

    /**
     * True when coming back after [awayMs] in the background must go through the profile picker.
     * [sessionUnlocked] is false on Setup and on the picker itself, where there is nothing to lock.
     */
    fun locksOnReturn(profileHasPin: Boolean, sessionUnlocked: Boolean, awayMs: Long, wasHandoff: Boolean): Boolean =
        profileHasPin && sessionUnlocked && !wasHandoff && awayMs >= GRACE_MS
}
