package com.seerflix.tv.feature.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.core.player.PlaybackSubtitles
import okhttp3.OkHttpClient

/** Bind the source without carrying a previous title's track overrides into the new session. */
@OptIn(UnstableApi::class)
internal fun ExoPlayer.bindPlaybackSource(
    context: Context,
    client: OkHttpClient,
    session: PlaybackSessionData,
    state: PlayerUiState
) {
    val trailerAudio = session.trailerAudioUrl
    if (trailerAudio != null) {
        val factory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
        val video = ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(session.streamUrl))
        val audio = ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(trailerAudio))
        setMediaSource(MergingMediaSource(video, audio))
    } else {
        val item = session.toMediaItem(state.assSubtitleMode)
        if (session.isDirectLive) {
            val direct = OkHttpDataSource.Factory(client).setDefaultRequestProperties(session.directLiveHeaders)
            val sources = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, direct))
            setMediaSource(sources.createMediaSource(item))
        } else {
            setMediaItem(item)
        }
    }
    applyTrackPreferences(state)
}

@OptIn(UnstableApi::class)
private fun PlaybackSessionData.toMediaItem(mode: AssSubtitleMode): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setDisplayTitle(title)
        .setSubtitle(subtitle)
        .build()
    val builder = MediaItem.Builder().setUri(streamUrl).setMediaMetadata(metadata)
    if (isHls) builder.setMimeType(MimeTypes.APPLICATION_M3U8)
    val subtitles = sideLoadedSubtitles(mode).map { it.configuration() }
    if (subtitles.isNotEmpty()) builder.setSubtitleConfigurations(subtitles)
    return builder.build()
}

/** Do not wait for Jellyfin extraction of embedded tracks Media3 is already demuxing. */
internal fun PlaybackSessionData.sideLoadedSubtitles(mode: AssSubtitleMode): List<ExternalSubtitleFile> {
    val container = mediaSources.firstOrNull { it.id == mediaSourceId }?.container
    val embedded = subtitleTracks.asSequence()
        .filter { PlaybackSubtitles.isInBandTextSubtitle(container, it.codec, it.isExternal, isHls) }
        .mapTo(hashSetOf()) { it.index }
    return externalSubtitleFiles.filter { file ->
        val styled = file.codec.equals("ass", true) || file.codec.equals("ssa", true)
        file.index !in embedded && (!styled || mode == AssSubtitleMode.PLAIN)
    }
}

@OptIn(UnstableApi::class)
private fun ExternalSubtitleFile.configuration(): MediaItem.SubtitleConfiguration {
    val mimeType = when (codec?.lowercase()) {
        "vtt", "webvtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        else -> MimeTypes.APPLICATION_SUBRIP
    }
    val flags = (if (isForced) C.SELECTION_FLAG_FORCED else 0) or (if (isDefault) C.SELECTION_FLAG_DEFAULT else 0)
    return MediaItem.SubtitleConfiguration.Builder(Uri.parse(url))
        .setMimeType(mimeType)
        .setLanguage(language)
        .setLabel(title)
        .setSelectionFlags(flags)
        .build()
}

internal fun PlayerUiState.disableTextTracks(): Boolean {
    val automaticOff = subtitleSelectionMode == SubtitleSelectionMode.NONE || preferredSubtitleLang == "off"
    return burnInSubtitleIndex != null ||
        preselectedSubtitleStreamIndex == PlayerTrackSelection.SUBTITLE_OFF ||
        (preselectedSubtitleStreamIndex == null && automaticOff)
}

@OptIn(UnstableApi::class)
private fun Player.applyTrackPreferences(state: PlayerUiState) {
    val off = state.disableTextTracks()
    val params = trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, off)
    state.preferredAudioLang?.takeIf { it.isNotBlank() }?.let { params.setPreferredAudioLanguage(it) }
    if (!off) {
        state.preferredSubtitleLang?.takeIf { it.isNotBlank() && it != "off" }?.let {
            params.setPreferredTextLanguage(it)
        }
    }
    trackSelectionParameters = params.build()
}
