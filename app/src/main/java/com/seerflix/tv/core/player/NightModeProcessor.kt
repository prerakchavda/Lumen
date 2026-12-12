package com.seerflix.tv.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Night mode: evens out loud action and quiet dialogue so a film can be watched at low volume.
 *
 * - **Dialogue boost**: on 5.1 / 7.1 audio the centre channel (where dialogue lives) is lifted and the
 *   LFE channel lowered before compression.
 * - **Compressor**: a feed-forward peak compressor (threshold [THRESHOLD_DB], ratio [RATIO]) with
 *   make-up gain, so quiet passages come up and loud ones come down.
 * - **Limiter**: a soft clipper keeps the result under [CEILING].
 *
 * Switching on or off fades over [MIX_RAMP_MS] ms, so there is no click. Pure Kotlin with no Android
 * dependencies, so it is unit-tested directly; [NightModeProcessor] adapts it to Media3.
 */
class NightModeCompressor {
    private var sampleRate = 48_000
    private var channels = 2

    /** Channel count the compressor is configured for. */
    val channelCount: Int get() = channels
    private var envelope = 0f
    private var mix = 0f
    private var attackCoef = 0f
    private var releaseCoef = 0f
    private var mixStep = 0f

    @Volatile
    var enabled: Boolean = false

    fun configure(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(1)
        this.channels = channels.coerceAtLeast(1)
        attackCoef = exp(-1f / (this.sampleRate * ATTACK_MS / 1000f))
        releaseCoef = exp(-1f / (this.sampleRate * RELEASE_MS / 1000f))
        mixStep = 1f / (this.sampleRate * MIX_RAMP_MS / 1000f)
        reset()
    }

    fun reset() {
        envelope = 0f
        mix = if (enabled) 1f else 0f
    }

    /** True when the processor currently changes nothing (off and fully faded out). */
    val isBypassed: Boolean get() = !enabled && mix == 0f

    /** Processes interleaved float samples in place ([frames] frames of [channels] samples each). */
    fun process(samples: FloatArray, frames: Int) {
        if (isBypassed) return
        val ch = channels
        val hasCenter = ch >= 3 && ch != 4
        val hasLfe = ch >= 6
        val target = if (enabled) 1f else 0f
        for (f in 0 until frames) {
            val base = f * ch
            // Fade in/out of night mode.
            if (mix != target) {
                mix = if (mix < target) (mix + mixStep).coerceAtMost(1f) else (mix - mixStep).coerceAtLeast(0f)
            }
            // Detector: peak across channels after the dialogue / LFE balance.
            var peak = 0f
            for (c in 0 until ch) {
                val weight = channelWeight(c, hasCenter = hasCenter, hasLfe = hasLfe)
                val v = abs(samples[base + c] * weight)
                if (v > peak) peak = v
            }
            envelope = if (peak > envelope) {
                attackCoef * envelope + (1f - attackCoef) * peak
            } else {
                releaseCoef * envelope + (1f - releaseCoef) * peak
            }
            val gain = compressorGain(envelope)
            for (c in 0 until ch) {
                val dry = samples[base + c]
                val weight = channelWeight(c, hasCenter = hasCenter, hasLfe = hasLfe)
                val wet = softClip(dry * weight * gain)
                samples[base + c] = dry + (wet - dry) * mix
            }
        }
    }

    companion object {
        const val THRESHOLD_DB = -28f
        const val RATIO = 3.5f
        const val MAKEUP_DB = 10f
        const val ATTACK_MS = 5f
        const val RELEASE_MS = 180f
        const val MIX_RAMP_MS = 60f
        const val CEILING = 0.89f // about -1 dBFS
        private const val KNEE = 0.6f
        private val CENTER_GAIN = dbToLinear(4f)
        private val LFE_GAIN = dbToLinear(-6f)
        private val MAKEUP = dbToLinear(MAKEUP_DB)

        fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)

        /** Android / Media3 channel order: FL, FR, FC (3ch/5ch/5.1/7.1), LFE (5.1/7.1), surrounds. */
        internal fun channelWeight(channel: Int, hasCenter: Boolean = true, hasLfe: Boolean = true): Float = when {
            channel == 2 && hasCenter -> CENTER_GAIN
            channel == 3 && hasLfe -> LFE_GAIN
            else -> 1f
        }

        /** Linear gain for a detector level: compress above the threshold, then apply make-up gain. */
        internal fun compressorGain(level: Float): Float {
            if (level <= 1e-6f) return MAKEUP
            val levelDb = 20f * log10(level)
            if (levelDb <= THRESHOLD_DB) return MAKEUP
            val outDb = THRESHOLD_DB + (levelDb - THRESHOLD_DB) / RATIO
            return dbToLinear(outDb - levelDb) * MAKEUP
        }

        /** Transparent below [KNEE], then curves smoothly towards [CEILING] without hard clipping. */
        internal fun softClip(x: Float): Float {
            val a = abs(x)
            if (a <= KNEE) return x
            val range = CEILING - KNEE
            val shaped = KNEE + range * tanh((a - KNEE) / range)
            return if (x < 0f) -shaped else shaped
        }
    }
}

/** Media3 adapter for [NightModeCompressor]. Like every AudioProcessor, it does nothing on HDMI bitstream passthrough. */
@OptIn(UnstableApi::class)
class NightModeProcessor : BaseAudioProcessor() {
    private val compressor = NightModeCompressor()
    private var scratch = FloatArray(0)

    fun setEnabled(enabled: Boolean) {
        compressor.enabled = enabled
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        // The new format only takes effect at the next flush (old-format buffers may still arrive
        // until then), so the compressor is reconfigured in onFlush(), not here.
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        if (compressor.isBypassed) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        // Defensive: never step through a buffer with a channel count the compressor wasn't set up for.
        if (channels != compressor.channelCount) compressor.configure(inputAudioFormat.sampleRate, channels)
        val in16 = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        val bytesPerSample = if (in16) 2 else 4
        val samples = remaining / bytesPerSample
        val frames = samples / channels
        if (scratch.size < samples) scratch = FloatArray(samples)
        val src = inputBuffer.order(ByteOrder.nativeOrder())
        if (in16) {
            for (i in 0 until samples) scratch[i] = src.getShort().toFloat() / 32768f
        } else {
            for (i in 0 until samples) scratch[i] = src.getFloat()
        }
        // Any trailing partial frame (never expected) is passed through untouched below.
        compressor.process(scratch, frames)
        out.order(ByteOrder.nativeOrder())
        if (in16) {
            for (i in 0 until samples) {
                out.putShort((scratch[i] * 32767f).coerceIn(-32768f, 32767f).toInt().toShort())
            }
        } else {
            for (i in 0 until samples) out.putFloat(scratch[i])
        }
        while (src.hasRemaining()) out.put(src.get())
        out.flip()
    }

    override fun onFlush() {
        // inputAudioFormat is the newly configured format from here on.
        compressor.configure(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
    }

    override fun onReset() {
        compressor.reset()
        scratch = FloatArray(0)
    }
}
