package com.seerflix.tv.feature.player

import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackOffsetsTest {
    @Test
    fun `large changes saturate without reversing direction and reset independently`() {
        val state = MutableStateFlow(PlayerUiState(audioOffsetMs = 1, subtitleOffsetMs = -1))
        val offsets = PlaybackOffsets(state)
        offsets.adjustAudioOffset(Long.MAX_VALUE)
        offsets.adjustSubtitleOffset(Long.MIN_VALUE)
        assertEquals(1_000L, state.value.audioOffsetMs)
        assertEquals(-60_000L, state.value.subtitleOffsetMs)
        offsets.resetSubtitleOffset()
        assertEquals(0L, state.value.subtitleOffsetMs)
        offsets.adjustAudioOffset(-100)
        assertEquals(900L, state.value.audioOffsetMs)
        offsets.resetAudioOffset()
        assertEquals(0L, state.value.audioOffsetMs)
    }
}
