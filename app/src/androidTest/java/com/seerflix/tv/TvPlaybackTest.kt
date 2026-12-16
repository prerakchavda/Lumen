package com.seerflix.tv

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.seerflix.tv.feature.iptv.IptvSharedPlayer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

private const val WAV_HEADER_BYTES = 44
private const val RIFF_METADATA_BYTES = 36
private const val SAMPLE_RATE = 16000
private const val PCM_BITS: Short = 16
private const val PCM_FORMAT_BYTES = 16
private const val WAIT_SECONDS = 30L

/** Exercise Lumen's shared Media3 engine on a device, without credentials or a remote provider. */
@RunWith(AndroidJUnit4::class)
class TvPlaybackTest {
    private fun oneSecondOfSilence(): ByteArray {
        val bytes = SAMPLE_RATE * Short.SIZE_BYTES
        return ByteBuffer.allocate(WAV_HEADER_BYTES + bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(RIFF_METADATA_BYTES + bytes)
            put("WAVEfmt ".toByteArray())
            putInt(PCM_FORMAT_BYTES)
            putShort(1)
            putShort(1)
            putInt(SAMPLE_RATE)
            putInt(bytes)
            putShort(Short.SIZE_BYTES.toShort())
            putShort(PCM_BITS)
            put("data".toByteArray())
            putInt(bytes)
        }.array()
    }

    @Test fun playsLocalMediaToCompletionAndReleasesThePlayer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val clip = context.cacheDir.resolve("lumen-playback-test.wav")
        clip.writeBytes(oneSecondOfSilence())
        val engine = IptvSharedPlayer(context, OkHttpClient())
        val completed = CountDownLatch(1)
        val failure = AtomicReference<PlaybackException?>()
        try {
            instrumentation.runOnMainSync {
                engine.acquire().addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        failure.set(error)
                        completed.countDown()
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) completed.countDown()
                    }
                })
                engine.prepareStream(clip.toURI().toString(), isHls = false, userAgent = "LumenTest")
            }
            assertTrue("Playback did not finish", completed.await(WAIT_SECONDS, TimeUnit.SECONDS))
            assertNull(failure.get())
            instrumentation.runOnMainSync {
                assertEquals(Player.STATE_ENDED, engine.acquire().playbackState)
                engine.stop()
                assertEquals(0, engine.acquire().mediaItemCount)
            }
        } finally {
            instrumentation.runOnMainSync { engine.release() }
            clip.delete()
        }
    }
}
