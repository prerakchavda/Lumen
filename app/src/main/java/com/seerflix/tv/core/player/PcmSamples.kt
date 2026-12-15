package com.seerflix.tv.core.player

import java.nio.ByteBuffer

private const val PCM_FULL_SCALE = 32768f
private const val PCM_PEAK = PCM_FULL_SCALE - 1f
internal const val STEREO = 2
internal const val THREE_FRONT = 3
internal const val QUAD = 4
internal const val SURROUND_50 = 5
internal const val SURROUND_51 = 6
internal const val SURROUND_61 = 7
internal const val SURROUND_71 = 8

/** The caller owns byte order and any trailing partial frame. */
internal fun ByteBuffer.readPcm(samples: FloatArray, count: Int, pcm16: Boolean) {
    if (pcm16) {
        for (i in 0 until count) samples[i] = getShort().toFloat() / PCM_FULL_SCALE
    } else {
        for (i in 0 until count) samples[i] = getFloat()
    }
}

internal fun ByteBuffer.writePcm(samples: FloatArray, count: Int, pcm16: Boolean) {
    if (pcm16) {
        for (i in 0 until count) {
            val scaled = (samples[i] * PCM_PEAK).coerceIn(-PCM_FULL_SCALE, PCM_PEAK)
            putShort(scaled.toInt().toShort())
        }
    } else {
        for (i in 0 until count) putFloat(samples[i])
    }
}
