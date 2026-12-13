package com.seerflix.tv.core.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import java.io.IOException

/**
 * What an IPTV app's "HLS proxy" does, inside the player instead of through a local server:
 *
 *  - A continuous live stream (MPEG-TS over HTTP, no length) that drops or is closed by the
 *    provider is reopened right away and its bytes keep flowing to the extractor, which resyncs
 *    on the next TS packet. The player never sees the error.
 *  - Failed HLS playlist / segment downloads are retried more times, with a short backoff,
 *    before playback gives up (the player's own reconnect logic then takes over).
 */
@OptIn(UnstableApi::class)
object LiveStreamStabilizer {

    /** Reopens in a row before the drop is passed on. */
    const val MAX_REOPENS = 6
    /** Bytes delivered after a reopen that count as "playing again" (resets the counter). */
    private const val HEALTHY_BYTES = 512L * 1024L

    /** [upstream] with live-stream reconnects. */
    fun dataSourceFactory(upstream: DataSource.Factory): DataSource.Factory =
        DataSource.Factory { ReconnectingDataSource(upstream.createDataSource()) }

    /** Retries failed loads longer than the default before giving up. */
    fun loadErrorPolicy(): LoadErrorHandlingPolicy = StabilizerLoadErrorPolicy()

    /** Backoff before reopen number [attempt] (1-based): 0.3 s, 0.6 s, 1.2 s … up to 3 s. */
    fun backoffMs(attempt: Int): Long = (300L shl (attempt - 1).coerceIn(0, 4)).coerceAtMost(3_000L)

    private class StabilizerLoadErrorPolicy : DefaultLoadErrorHandlingPolicy(/* minimumLoadableRetryCount = */ 10) {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val base = super.getRetryDelayMsFor(loadErrorInfo)
            if (base == C.TIME_UNSET) return base
            return minOf(loadErrorInfo.errorCount * 500L, 4_000L)
        }
    }

    /**
     * Wraps one connection. Only requests with no known length (a live TS stream) are reopened;
     * anything bounded (HLS segments, files) behaves exactly like [upstream].
     */
    class ReconnectingDataSource(private val upstream: DataSource) : DataSource {
        private var spec: DataSpec? = null
        private var unbounded = false
        private var reopens = 0
        private var bytesSinceReopen = 0L
        private var opened = false

        override fun addTransferListener(transferListener: TransferListener) {
            upstream.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            spec = dataSpec
            reopens = 0
            bytesSinceReopen = 0L
            val length = upstream.open(dataSpec)
            opened = true
            unbounded = dataSpec.length == C.LENGTH_UNSET.toLong() && length == C.LENGTH_UNSET.toLong()
            return length
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            while (true) {
                val result = try {
                    upstream.read(buffer, offset, length)
                } catch (e: IOException) {
                    if (!canReopen()) throw e
                    reopen(e)
                    continue
                }
                if (result == C.RESULT_END_OF_INPUT && unbounded && canReopen()) {
                    // The provider closed a stream that has no end: it's a drop, not the end.
                    reopen(null)
                    continue
                }
                if (result > 0) {
                    bytesSinceReopen += result
                    if (bytesSinceReopen >= HEALTHY_BYTES) reopens = 0
                }
                return result
            }
        }

        private fun canReopen(): Boolean = unbounded && opened && spec != null && reopens < MAX_REOPENS &&
            !Thread.currentThread().isInterrupted

        /** Reopens the stream at the live edge, trying until it opens or the budget is spent. */
        private fun reopen(cause: IOException?) {
            var last: IOException? = cause
            // Live: start from the live edge again (no byte offset to resume from).
            val fresh = spec!!.buildUpon().setPosition(0L).setLength(C.LENGTH_UNSET.toLong()).build()
            while (reopens < MAX_REOPENS) {
                reopens++
                bytesSinceReopen = 0L
                runCatching { upstream.close() }
                try {
                    Thread.sleep(backoffMs(reopens))
                } catch (ie: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw last ?: IOException("interrupted", ie)
                }
                try {
                    upstream.open(fresh)
                    return
                } catch (e: IOException) {
                    last = e
                }
            }
            opened = false
            throw last ?: IOException("Live stream ended")
        }

        override fun getUri(): Uri? = upstream.uri

        override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

        override fun close() {
            opened = false
            upstream.close()
        }
    }
}
