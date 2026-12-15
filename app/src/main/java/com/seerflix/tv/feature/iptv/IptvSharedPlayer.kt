package com.seerflix.tv.feature.iptv

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.seerflix.tv.core.network.PlayerClient
import com.seerflix.tv.core.player.PlayerTuning
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-scoped ExoPlayer shared between [IptvScreen] (guide hero / channel list preview) and
 * [IptvPlayerScreen] (full-screen playback).
 *
 * Keeping one [ExoPlayer] alive across both screens lets entering full-screen from a live preview
 * and pressing Back from full-screen back into [TiviMateGuideHero] reattach the video surface with
 * zero re-buffering and a single active provider connection.
 *
 * All methods must be called on the main thread (Compose / ExoPlayer application looper).
 */
@OptIn(UnstableApi::class)
@Singleton
class IptvSharedPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    @PlayerClient val httpClient: OkHttpClient
) {
    private var exoPlayer: ExoPlayer? = null

    private val _activeLiveStreamId = MutableStateFlow<Long?>(null)

    /** Stream id of the live channel currently loaded on [exoPlayer], or null for VOD/catch-up/idle. */
    val activeLiveStreamId: StateFlow<Long?> = _activeLiveStreamId.asStateFlow()

    /** Returns the shared [ExoPlayer], creating it lazily on first use. */
    fun acquire(): ExoPlayer {
        exoPlayer?.let { return it }
        return ExoPlayer.Builder(context, PlayerTuning.buildRenderersFactory(context = context))
            .setLoadControl(PlayerTuning.buildLoadControl())
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */
                true
            )
            .build()
            .apply { playWhenReady = true }
            .also { exoPlayer = it }
    }

    fun currentOrNull(): ExoPlayer? = exoPlayer

    /**
     * True when the shared player already holds an active, healthy stream for live [streamId],
     * so a screen transition can simply reattach its [androidx.media3.ui.PlayerView] without re-buffering.
     */
    fun isPlayingLive(streamId: Long): Boolean {
        val p = exoPlayer ?: return false
        return _activeLiveStreamId.value == streamId &&
            p.playerError == null &&
            p.playbackState != Player.STATE_IDLE &&
            p.playbackState != Player.STATE_ENDED
    }

    /**
     * Prepares [url] on the shared player, or keeps the existing stream uninterrupted when
     * [liveStreamId] is already playing and [forceReload] is false.
     *
     * @return true if a new media source was loaded; false if the existing live stream was reused.
     */
    fun prepareStream(
        url: String,
        isHls: Boolean,
        userAgent: String,
        startPositionMs: Long = 0L,
        liveStreamId: Long? = null,
        forceReload: Boolean = false
    ): Boolean {
        val player = acquire()
        if (!forceReload && liveStreamId != null && isPlayingLive(liveStreamId)) {
            player.playWhenReady = true
            return false
        }
        val item = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply { if (isHls) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        val http = OkHttpDataSource.Factory(httpClient).setUserAgent(userAgent)
        val source = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)).createMediaSource(item)
        _activeLiveStreamId.value = liveStreamId
        player.setMediaSource(source, /* resetPosition = */ true)
        if (startPositionMs > 0) player.seekTo(startPositionMs)
        player.prepare()
        player.playWhenReady = true
        return true
    }

    /** Stops playback and drops the current stream while keeping the player warm for the next channel. */
    fun stop() {
        _activeLiveStreamId.value = null
        exoPlayer?.let {
            it.stop()
            it.clearMediaItems()
        }
    }

    /** Releases the underlying [ExoPlayer] completely (e.g. when leaving IPTV or backgrounding the app). */
    fun release() {
        _activeLiveStreamId.value = null
        exoPlayer?.release()
        exoPlayer = null
    }
}
