package com.seerflix.tv.core.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PcmSamplesTest {
    @Test
    fun signedPcmUsesFullScaleWithoutConsumingTrailingBytes() {
        val buffer = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putShort(Short.MIN_VALUE).putShort(Short.MAX_VALUE).put(42).flip()
        val samples = FloatArray(2)
        buffer.readPcm(samples, samples.size, pcm16 = true)
        assertArrayEquals(floatArrayOf(-1f, 32767f / 32768f), samples, 0f)
        assertEquals(42, buffer.get().toInt())
    }

    @Test
    fun integerOutputClipsAndFloatOutputPreservesHeadroom() {
        val input = floatArrayOf(-2f, 0f, 2f)
        val buffer = ByteBuffer.allocate(12).order(ByteOrder.nativeOrder())
        buffer.writePcm(input, input.size, pcm16 = true)
        buffer.flip()
        assertEquals(Short.MIN_VALUE.toInt(), buffer.short.toInt())
        assertEquals(0, buffer.short.toInt())
        assertEquals(Short.MAX_VALUE.toInt(), buffer.short.toInt())
        buffer.clear()
        buffer.writePcm(input, input.size, pcm16 = false)
        buffer.flip()
        val result = FloatArray(input.size)
        buffer.readPcm(result, result.size, pcm16 = false)
        assertArrayEquals(input, result, 0f)
    }
}
