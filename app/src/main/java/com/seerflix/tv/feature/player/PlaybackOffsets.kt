package com.seerflix.tv.feature.player

import com.seerflix.tv.core.player.AudioDelayProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

private const val MAX_SUBTITLE_OFFSET_MS = 60_000L

/** Session-only offsets. Clamp the requested change before adding it to avoid overflow. */
internal class PlaybackOffsets(private val state: MutableStateFlow<PlayerUiState>) {
    fun adjustAudioOffset(deltaMs: Long) {
        state.update {
            it.copy(audioOffsetMs = shifted(it.audioOffsetMs, deltaMs, AudioDelayProcessor.MAX_OFFSET_MS))
        }
    }

    fun resetAudioOffset() {
        state.update { it.copy(audioOffsetMs = 0L) }
    }

    fun adjustSubtitleOffset(deltaMs: Long) {
        state.update {
            it.copy(subtitleOffsetMs = shifted(it.subtitleOffsetMs, deltaMs, MAX_SUBTITLE_OFFSET_MS))
        }
    }

    fun resetSubtitleOffset() {
        state.update { it.copy(subtitleOffsetMs = 0L) }
    }

    private fun shifted(value: Long, delta: Long, limit: Long): Long {
        val current = value.coerceIn(-limit, limit)
        return current + delta.coerceIn(-limit - current, limit - current)
    }
}
