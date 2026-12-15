package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.player.AssSubtitleLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/** Downloads bounded ASS/SSA subtitle data within the player lifecycle. */
internal class PlayerAssSubtitleCoordinator(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<PlayerUiState>,
    mediaHttpClient: OkHttpClient
) {
    private val loader = AssSubtitleLoader(mediaHttpClient)
    private var assLoadJob: Job? = null

    fun cancel() {
        assLoadJob?.cancel()
    }

    fun autoLoadMatchingAssTrack(session: PlaybackSessionData, preferredLang: String?) {
        val assFiles = session.externalSubtitleFiles.filter {
            it.codec.equals("ass", ignoreCase = true) || it.codec.equals("ssa", ignoreCase = true)
        }
        if (assFiles.isEmpty()) return
        val lang = preferredLang?.takeIf { it.isNotBlank() }
        val preferredMatch = if (lang != null) {
            // A preferred language with no matching track: don't force a foreign-language track on.
            assFiles.firstOrNull { it.language?.equals(lang, ignoreCase = true) == true } ?: return
        } else {
            assFiles.firstOrNull() ?: return
        }
        loadAssSubtitleFile(preferredMatch)
    }

    fun loadAssSubtitleFile(extFile: ExternalSubtitleFile) {
        assLoadJob?.cancel()
        assLoadJob = scope.launch {
            val cues = loader.load(extFile.url)
            ensureActive()
            uiStateFlow.update {
                it.copy(
                    activeAssCues = cues,
                    activeAssSubtitleIndex = if (cues.isNotEmpty()) extFile.index else null
                )
            }
        }
    }
}
