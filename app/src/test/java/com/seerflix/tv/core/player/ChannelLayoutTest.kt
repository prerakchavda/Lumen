package com.seerflix.tv.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelLayoutTest {
    @Test
    fun unsupportedSurroundLayoutsProduceCompleteStereoFrames() {
        val channels = ChannelDownmixer.targetOutputChannels(inputChannels = 10, maxOutputChannels = 6)
        assertEquals(2, channels)
        val input = FloatArray(20)
        input[0] = 1f
        input[11] = 1f
        val output = FloatArray(channels * 2) { Float.NaN }
        ChannelDownmixer.downmix(input, output, frames = 2, inputChannels = 10, outputChannels = channels)
        assertTrue(output[0] > 0f)
        assertEquals(0f, output[1], 0f)
        assertEquals(0f, output[2], 0f)
        assertEquals(output[0], output[3], 0f)
    }

    @Test
    fun knownSurroundLayoutsKeepSixChannelsOnCompatibleReceivers() {
        assertEquals(6, ChannelDownmixer.targetOutputChannels(7, 6))
        assertEquals(6, ChannelDownmixer.targetOutputChannels(8, 6))
        assertEquals(8, ChannelDownmixer.targetOutputChannels(8, 8))
        assertEquals(10, ChannelDownmixer.targetOutputChannels(10, 10))
    }
}
