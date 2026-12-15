package com.seerflix.tv.feature.player

import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.player.AssCue
import com.seerflix.tv.core.player.AssSubtitleParser
import com.seerflix.tv.core.player.runCatchingCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Downloads bounded ASS/SSA subtitle data within the player lifecycle. */
internal class PlayerAssSubtitleCoordinator(
    private val scope: CoroutineScope,
    private val _uiState: MutableStateFlow<PlayerUiState>,
    private val mediaHttpClient: OkHttpClient
) {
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
            val cues = withContext(Dispatchers.IO) {
                runCatchingCancellable {
                    val req = Request.Builder().url(extFile.url).build()
                    mediaHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use emptyList<AssCue>()
                        val body = resp.body ?: return@use emptyList<AssCue>()
                        val contentLen = body.contentLength()
                        if (contentLen > MAX_ASS_SUBTITLE_BYTES) return@use emptyList<AssCue>()
                        val buffer = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        var total = 0L
                        body.byteStream().use { input ->
                            while (true) {
                                val read = input.read(chunk)
                                if (read <= 0) break
                                total += read
                                if (total > MAX_ASS_SUBTITLE_BYTES) return@use emptyList<AssCue>()
                                buffer.write(chunk, 0, read)
                            }
                        }
                        AssSubtitleParser.parse(buffer.toString(Charsets.UTF_8.name()))
                    }
                }.getOrDefault(emptyList())
            }
            ensureActive()
            _uiState.update {
                it.copy(
                    activeAssCues = cues,
                    activeAssSubtitleIndex = if (cues.isNotEmpty()) extFile.index else null
                )
            }
        }
    }

    private companion object {
        const val MAX_ASS_SUBTITLE_BYTES = 8L * 1024L * 1024L
    }
}
