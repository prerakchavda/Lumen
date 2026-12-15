package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.player.AudioDelayProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MAX_SUBTITLE_OFFSET_MS = 60_000L

internal class PlaybackSettingsCoordinator(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<PlayerUiState>,
    private val authRepository: AuthRepository
) {
    fun adjustAudioOffset(deltaMs: Long) {
        state.update {
            val next = (it.audioOffsetMs + deltaMs).coerceIn(
                -AudioDelayProcessor.MAX_OFFSET_MS,
                AudioDelayProcessor.MAX_OFFSET_MS
            )
            it.copy(audioOffsetMs = next)
        }
    }

    fun resetAudioOffset() {
        state.update { it.copy(audioOffsetMs = 0L) }
    }

    fun adjustSubtitleOffset(deltaMs: Long) {
        state.update {
            val next = (it.subtitleOffsetMs + deltaMs).coerceIn(-MAX_SUBTITLE_OFFSET_MS, MAX_SUBTITLE_OFFSET_MS)
            it.copy(subtitleOffsetMs = next)
        }
    }

    fun resetSubtitleOffset() {
        state.update { it.copy(subtitleOffsetMs = 0L) }
    }

    fun toggleAutoSkipIntro() {
        val next = !state.value.autoSkipIntro
        state.update { it.copy(autoSkipIntro = next) }
        scope.launch {
            authRepository.updatePlaybackPreferences(autoSkipIntro = next)
        }
    }

    fun toggleAutoSkipCommercials() {
        val next = !state.value.autoSkipCommercials
        state.update { it.copy(autoSkipCommercials = next) }
        scope.launch {
            val profile = authRepository.activeProfileFlow.first() ?: return@launch
            authRepository.updateProfile(profile.id) { it.copy(autoSkipCommercials = next) }
        }
    }

    /** Night mode is on only because of the automatic night-time setting (not saved as on). */
    var nightModeOnByClock = false

    fun toggleNightMode() {
        val next = !state.value.nightModeEnabled
        state.update { it.copy(nightModeEnabled = next) }
        if (nightModeOnByClock) {
            // Switched off over the automatic setting: for this session only.
            nightModeOnByClock = false
            return
        }
        scope.launch {
            authRepository.updatePlaybackPreferences(nightModeEnabled = next)
        }
    }

    fun toggleAutoSkipRecap() {
        val next = !state.value.autoSkipRecap
        state.update { it.copy(autoSkipRecap = next) }
        scope.launch {
            authRepository.updatePlaybackPreferences(autoSkipRecap = next)
        }
    }

    fun setFrameRateMatchMode(mode: FrameRateMatchMode) {
        state.update { it.copy(frameRateMatchMode = mode) }
        scope.launch {
            authRepository.updatePlaybackPreferences(frameRateMatchMode = mode)
        }
    }

    fun setSubtitleAppearance(fontScale: Float, bgAlpha: Float) {
        state.update { it.copy(subtitleFontScale = fontScale, subtitleBackgroundAlpha = bgAlpha) }
        scope.launch {
            authRepository.updateSubtitleAppearance(fontScale, bgAlpha)
        }
    }

    fun setSubtitleStyle(
        textColor: com.seerflix.tv.core.model.SubtitleTextColor? = null,
        edgeStyle: com.seerflix.tv.core.model.SubtitleEdgeStyle? = null,
        position: com.seerflix.tv.core.model.SubtitlePosition? = null
    ) {
        state.update {
            it.copy(
                subtitleTextColor = textColor ?: it.subtitleTextColor,
                subtitleEdgeStyle = edgeStyle ?: it.subtitleEdgeStyle,
                subtitlePosition = position ?: it.subtitlePosition
            )
        }
        scope.launch {
            authRepository.updateSubtitleStyle(textColor, edgeStyle, position)
        }
    }
}
