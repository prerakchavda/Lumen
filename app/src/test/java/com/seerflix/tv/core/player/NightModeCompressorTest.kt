package com.seerflix.tv.core.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class NightModeCompressorTest {

    private val rate = 48_000

    /** One second of a stereo sine at [amplitude]. */
    private fun sine(amplitude: Float, channels: Int = 2, seconds: Float = 1f): FloatArray {
        val frames = (rate * seconds).toInt()
        return FloatArray(frames * channels) { i ->
            val frame = i / channels
            (amplitude * sin(2.0 * Math.PI * 440.0 * frame / rate)).toFloat()
        }
    }

    private fun peakOfLastHalf(samples: FloatArray): Float {
        var peak = 0f
        for (i in samples.size / 2 until samples.size) peak = maxOf(peak, abs(samples[i]))
        return peak
    }

    private fun compressor(enabled: Boolean, channels: Int = 2) = NightModeCompressor().apply {
        this.enabled = enabled
        configure(rate, channels)
    }

    @Test
    fun `off passes audio through untouched`() {
        val input = sine(0.5f)
        val out = input.copyOf()
        compressor(enabled = false).process(out, out.size / 2)
        assertArrayEquals(input, out, 0f)
    }

    @Test
    fun `quiet passages are raised and loud ones are lowered`() {
        val quiet = sine(0.02f) // about -34 dBFS
        val loud = sine(0.9f) // about -1 dBFS
        compressor(enabled = true).process(quiet, quiet.size / 2)
        compressor(enabled = true).process(loud, loud.size / 2)
        val quietPeak = peakOfLastHalf(quiet)
        val loudPeak = peakOfLastHalf(loud)
        assertTrue("quiet raised: $quietPeak", quietPeak > 0.04f)
        assertTrue("loud lowered: $loudPeak", loudPeak < 0.6f)
        // The gap between quiet and loud shrinks from ~33 dB to well under 20 dB.
        assertTrue(loudPeak / quietPeak < 10f)
    }

    @Test
    fun `output never exceeds the ceiling`() {
        val hot = FloatArray(rate * 2) { if (it % 2 == 0) 1f else -1f }
        compressor(enabled = true).process(hot, hot.size / 2)
        assertTrue(hot.all { abs(it) <= NightModeCompressor.CEILING + 1e-4f })
    }

    @Test
    fun `turning on fades in instead of jumping`() {
        val c = compressor(enabled = false)
        c.enabled = true
        val input = sine(0.02f, seconds = 0.5f)
        val out = input.copyOf()
        c.process(out, out.size / 2)
        // The first frames are still (almost) the dry signal; the ramp takes MIX_RAMP_MS.
        val earlyRatio = abs(out[20]) / maxOf(abs(input[20]), 1e-6f)
        assertTrue("early ratio $earlyRatio", earlyRatio < 1.2f)
        assertTrue(peakOfLastHalf(out) > peakOfLastHalf(input) * 1.5f)
    }

    @Test
    fun `surround dialogue channel is lifted relative to the fronts`() {
        val channels = 6
        val frames = rate
        val samples = FloatArray(frames * channels) { i ->
            val frame = i / channels
            val v = (0.02f * sin(2.0 * Math.PI * 440.0 * frame / rate)).toFloat()
            if (i % channels == 0 || i % channels == 2) v else 0f // FL and FC carry the same signal
        }
        compressor(enabled = true, channels = channels).process(samples, frames)
        var fl = 0f
        var fc = 0f
        for (f in frames / 2 until frames) {
            fl = maxOf(fl, abs(samples[f * channels]))
            fc = maxOf(fc, abs(samples[f * channels + 2]))
        }
        assertTrue("centre $fc vs front $fl", fc > fl * 1.4f)
    }

    @Test
    fun `gain curve applies make-up gain below the threshold`() {
        val below = NightModeCompressor.compressorGain(NightModeCompressor.dbToLinear(-40f))
        assertEquals(NightModeCompressor.dbToLinear(NightModeCompressor.MAKEUP_DB), below, 1e-4f)
        val above = NightModeCompressor.compressorGain(1f)
        assertTrue(above < below)
    }
}
