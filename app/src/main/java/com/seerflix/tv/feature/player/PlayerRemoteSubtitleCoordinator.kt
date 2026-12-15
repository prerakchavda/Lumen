package com.seerflix.tv.feature.player

import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Owns remote subtitle operations; a changed item cancels any in-flight work. */
internal class PlayerRemoteSubtitleCoordinator(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<PlayerUiState>,
    private val playbackManager: JellyfinPlaybackManager,
    private val localizedStrings: () -> UiStrings,
    private val reloadWithSubtitle: (String, Long, Set<Int>) -> Unit
) {
    private val strings get() = localizedStrings()

    /** Remote subtitle search / download for the current item; cancelled when another item loads. */
    private var remoteSubtitleSearchJob: Job? = null
    private var remoteSubtitleDownloadJob: Job? = null
    fun cancel() {
        remoteSubtitleSearchJob?.cancel()
        remoteSubtitleDownloadJob?.cancel()
    }

    fun searchRemoteSubtitles(language: String = uiStateFlow.value.remoteSubtitleLanguage) {
        val session = uiStateFlow.value.session ?: return
        if (session.isTrailer) return
        remoteSubtitleSearchJob?.cancel()
        remoteSubtitleSearchJob = scope.launch {
            uiStateFlow.update {
                it.copy(
                    remoteSubtitleLanguage = language,
                    remoteSubtitlesLoading = true,
                    subtitleSearchMessage = null
                )
            }
            val result = playbackManager.searchRemoteSubtitles(session.itemId, language)
            ensureActive()
            // The player moved on to another item meanwhile: these results are for the old one.
            if (uiStateFlow.value.session?.itemId != session.itemId) return@launch
            result
                .onSuccess { results ->
                    uiStateFlow.update {
                        it.copy(
                            remoteSubtitles = results,
                            remoteSubtitlesLoading = false,
                            subtitleSearchMessage = if (results.isEmpty()) {
                                strings.playerNoRemoteSubtitles.format(language)
                            } else {
                                null
                            }
                        )
                    }
                }
                .onFailure { err ->
                    uiStateFlow.update {
                        it.copy(
                            remoteSubtitlesLoading = false,
                            subtitleSearchMessage = strings.playerSubtitleSearchFailed.format(
                                err.message
                                    ?: strings.commonUnknownError
                            )
                        )
                    }
                }
        }
    }

    fun downloadRemoteSubtitle(subtitleId: String, currentPosMs: Long) {
        val session = uiStateFlow.value.session ?: return
        if (session.isTrailer) return
        val searchLang = uiStateFlow.value.remoteSubtitleLanguage
        remoteSubtitleDownloadJob?.cancel()
        remoteSubtitleDownloadJob = scope.launch {
            uiStateFlow.update { it.copy(downloadingSubtitleId = subtitleId, subtitleSearchMessage = null) }
            val result = playbackManager.downloadRemoteSubtitle(session.itemId, subtitleId)
            ensureActive()
            // Autoplay / the drawer moved on meanwhile: don't reload the old episode.
            val current = uiStateFlow.value.session
            if (current == null || current.itemId != session.itemId) return@launch
            result
                .onSuccess {
                    uiStateFlow.update {
                        it.copy(
                            downloadingSubtitleId = null,
                            preferredSubtitleLang = searchLang,
                            subtitleSearchMessage = strings.playerSubtitleDownloaded
                        )
                    }
                    reloadWithSubtitle(
                        session.itemId,
                        currentPosMs,
                        current.subtitleTracks.mapTo(HashSet()) { it.index }
                    )
                }
                .onFailure { err ->
                    uiStateFlow.update {
                        it.copy(
                            downloadingSubtitleId = null,
                            subtitleSearchMessage = strings.playerSubtitleDownloadFailed.format(
                                err.message
                                    ?: strings.commonUnknownError
                            )
                        )
                    }
                }
        }
    }
}
