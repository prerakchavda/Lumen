package com.seerflix.tv.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.debrid.TorBoxEpisodeStream
import com.seerflix.tv.core.debrid.TorBoxProxyClient
import com.seerflix.tv.core.debrid.TorBoxResolveResult
import com.seerflix.tv.core.network.GeneralClient
import com.seerflix.tv.core.network.SessionPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/** Why a TorBox episode can't play; the screen turns it into a message. */
sealed interface TorBoxFailure {
    data object NotCached : TorBoxFailure
    data object NoReleases : TorBoxFailure
    data object NotConfigured : TorBoxFailure
    data object Unauthorized : TorBoxFailure
    data object NoImdbId : TorBoxFailure
    data class Unreachable(val detail: String) : TorBoxFailure
    data class Upstream(val detail: String) : TorBoxFailure
    data class Playback(val detail: String) : TorBoxFailure
}

sealed interface TorBoxPlayerState {
    data object Resolving : TorBoxPlayerState
    data class Ready(val stream: TorBoxEpisodeStream, val startPositionMs: Long = 0L) : TorBoxPlayerState
    data class Failed(val failure: TorBoxFailure) : TorBoxPlayerState
}

@HiltViewModel
class TorBoxPlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val proxy: TorBoxProxyClient,
    private val prefs: SessionPreferences,
    /** No auth headers / URL rewriting: the TorBox CDN link is used as is. */
    @GeneralClient val streamHttpClient: OkHttpClient
) : ViewModel() {

    val imdbId: String = savedStateHandle.get<String>("imdbId").orEmpty()
    val season: Int = savedStateHandle.get<Int>("season") ?: 0
    val episode: Int = savedStateHandle.get<Int>("episode") ?: 0
    val title: String = savedStateHandle.get<String>("title").orEmpty()

    val softwareAudioDecodingEnabled: Boolean get() = prefs.cachedSoftwareAudioDecoding

    private val _state = MutableStateFlow<TorBoxPlayerState>(TorBoxPlayerState.Resolving)
    val state: StateFlow<TorBoxPlayerState> = _state.asStateFlow()

    private var resolveJob: Job? = null

    init {
        resolve()
    }

    /** Asks the proxy for a stream; [resumeAtMs] carries the position over a retry. */
    fun resolve(resumeAtMs: Long = 0L) {
        if (!imdbId.startsWith("tt")) {
            _state.value = TorBoxPlayerState.Failed(TorBoxFailure.NoImdbId)
            return
        }
        resolveJob?.cancel()
        _state.value = TorBoxPlayerState.Resolving
        resolveJob = viewModelScope.launch {
            _state.value = when (val r = proxy.resolveEpisode(imdbId, season, episode)) {
                is TorBoxResolveResult.Ready -> TorBoxPlayerState.Ready(r.stream, resumeAtMs)
                TorBoxResolveResult.NotCached -> TorBoxPlayerState.Failed(TorBoxFailure.NotCached)
                TorBoxResolveResult.NoReleases -> TorBoxPlayerState.Failed(TorBoxFailure.NoReleases)
                TorBoxResolveResult.NotConfigured -> TorBoxPlayerState.Failed(TorBoxFailure.NotConfigured)
                TorBoxResolveResult.Unauthorized -> TorBoxPlayerState.Failed(TorBoxFailure.Unauthorized)
                is TorBoxResolveResult.Unreachable -> TorBoxPlayerState.Failed(TorBoxFailure.Unreachable(r.reason))
                is TorBoxResolveResult.UpstreamError -> TorBoxPlayerState.Failed(TorBoxFailure.Upstream(r.message))
            }
        }
    }

    fun onPlaybackError(detail: String) {
        _state.value = TorBoxPlayerState.Failed(TorBoxFailure.Playback(detail))
    }
}
