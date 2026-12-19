package com.seerflix.tv.feature.player

import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.player.YouTubeTrailerResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Resolves a local or YouTube trailer into a playable session. */
internal class PlayerTrailerLoader(
    private val uiStateFlow: MutableStateFlow<PlayerUiState>,
    private val trailerResolver: YouTubeTrailerResolver,
    private val strings: () -> UiStrings
) {
    suspend fun load(title: String, localTrailerId: String?, youtubeKey: String?) {
        uiStateFlow.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                canOpenTrailerExternally = false,
                subtitleOffsetMs = 0L,
                activeAssCues = emptyList(),
                videoFrameRateHint = null
            )
        }
        val resolved = trailerResolver.resolvePreview(
            localTrailerId = localTrailerId,
            youtubeKey = youtubeKey,
            timeoutMs = TRAILER_RESOLVE_TIMEOUT_MS
        )
        if (resolved == null) {
            uiStateFlow.update {
                it.copy(
                    isLoading = false,
                    errorMessage = strings().playerTrailerResolveFailed,
                    canOpenTrailerExternally = !youtubeKey.isNullOrBlank()
                )
            }
            return
        }
        uiStateFlow.update {
            it.copy(
                session = PlaybackSessionData(
                    itemId = "trailer_${youtubeKey ?: localTrailerId ?: "clip"}",
                    title = title,
                    subtitle = strings().actionTrailer,
                    streamUrl = resolved.videoUrl,
                    isHls = false,
                    mediaSourceId = "trailer",
                    playSessionId = "trailer_${System.currentTimeMillis()}",
                    resumeTicks = 0L,
                    runtimeTicks = 0L,
                    isTrailer = true,
                    trailerAudioUrl = resolved.audioUrl
                ),
                canOpenTrailerExternally = false,
                isLoading = false
            )
        }
    }

    /** A cached YouTube stream URL may have expired (403): the next load resolves a fresh one. */
    fun evict(youtubeKey: String?) = trailerResolver.evict(youtubeKey)

    private companion object {
        const val TRAILER_RESOLVE_TIMEOUT_MS = 15_000L
    }
}
