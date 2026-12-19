package com.seerflix.tv.feature.player

import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.PlaybackSessionData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Switches ASS/SSA subtitles between the styled overlay, server burn-in and plain text. Burn-in
 * and plain text are part of the stream or the media item, so those changes [reload] the item.
 */
internal class PlayerAssModeCoordinator(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<PlayerUiState>,
    private val authRepository: AuthRepository,
    private val assSubtitles: PlayerAssSubtitleCoordinator,
    private val reload: (PlayerSubtitleReload) -> Unit
) {
    fun selectExternalTrack(extFile: ExternalSubtitleFile?, currentPosMs: Long) {
        val session = uiStateFlow.value.session ?: return
        when {
            extFile == null -> clearTrack(session, currentPosMs)
            uiStateFlow.value.assSubtitleMode == AssSubtitleMode.BURN_IN ->
                reload(PlayerSubtitleReload(session.itemId, currentPosMs, burnInSubtitle = extFile.index))
            else -> assSubtitles.loadAssSubtitleFile(extFile)
        }
    }

    private fun clearTrack(session: PlaybackSessionData, currentPosMs: Long) {
        assSubtitles.cancel()
        val wasBurnIn = uiStateFlow.value.burnInSubtitleIndex != null
        uiStateFlow.update {
            it.copy(activeAssCues = emptyList(), activeAssSubtitleIndex = null, burnInSubtitleIndex = null)
        }
        if (wasBurnIn) {
            reload(
                PlayerSubtitleReload(
                    session.itemId,
                    currentPosMs,
                    burnInSubtitle = null,
                    subtitleSelection = PlayerTrackSelection.SUBTITLE_OFF
                )
            )
        }
    }

    fun setMode(mode: AssSubtitleMode, currentPosMs: Long) {
        val session = uiStateFlow.value.session
        // The styled track in use, so the new mode keeps showing the same subtitle.
        val previousAssIndex = uiStateFlow.value.activeAssSubtitleIndex
        if (mode != AssSubtitleMode.STYLED) assSubtitles.cancel()
        uiStateFlow.update {
            it.copy(
                assSubtitleMode = mode,
                activeAssCues = if (mode != AssSubtitleMode.STYLED) emptyList() else it.activeAssCues,
                activeAssSubtitleIndex = if (mode != AssSubtitleMode.STYLED) null else it.activeAssSubtitleIndex
            )
        }
        scope.launch {
            authRepository.updatePlaybackPreferences(assSubtitleMode = mode)
            if (session == null || session.isTrailer) return@launch
            applyMode(session, mode, currentPosMs, previousAssIndex)
        }
    }

    private fun applyMode(
        session: PlaybackSessionData,
        mode: AssSubtitleMode,
        currentPosMs: Long,
        previousAssIndex: Int?
    ) {
        val firstAss = session.externalSubtitleFiles.firstOrNull { isAssCodec(it.codec) }
        val burnIn = uiStateFlow.value.burnInSubtitleIndex
        when (mode) {
            AssSubtitleMode.BURN_IN -> (previousAssIndex ?: firstAss?.index)?.let { idx ->
                reload(PlayerSubtitleReload(session.itemId, currentPosMs, burnInSubtitle = idx))
            }
            AssSubtitleMode.STYLED -> if (burnIn != null) {
                // The burned-in track comes back as the styled overlay (if it is ASS/SSA).
                reload(
                    PlayerSubtitleReload(
                        session.itemId,
                        currentPosMs,
                        burnInSubtitle = null,
                        subtitleSelection = burnIn
                    )
                )
            } else {
                assSubtitles.autoLoadMatchingAssTrack(session, uiStateFlow.value.preferredSubtitleLang)
            }
            // ASS/SSA files are only side-loaded into ExoPlayer as plain text tracks when the
            // media item is built in PLAIN mode, so the item has to be reloaded for them to appear.
            AssSubtitleMode.PLAIN -> if (burnIn != null || firstAss != null) {
                reload(
                    PlayerSubtitleReload(
                        session.itemId,
                        currentPosMs,
                        burnInSubtitle = null,
                        subtitleSelection = previousAssIndex ?: burnIn ?: PlayerLoadDefaults.KEEP_SUBTITLE
                    )
                )
            }
        }
    }
}
