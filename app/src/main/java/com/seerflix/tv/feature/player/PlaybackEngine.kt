package com.seerflix.tv.feature.player

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.seerflix.tv.core.player.AudioDelayProcessor
import com.seerflix.tv.core.player.ChannelDownmixProcessor
import com.seerflix.tv.core.player.NightModeProcessor
import com.seerflix.tv.core.player.OffsetSubtitleParserFactory
import com.seerflix.tv.core.player.PlayerTuning
import java.util.concurrent.atomic.AtomicLong

internal class PlaybackEngine(
    val player: ExoPlayer,
    val subtitleOffsetUsRef: AtomicLong,
    val audioDelayProcessor: AudioDelayProcessor,
    val nightModeProcessor: NightModeProcessor,
    val channelDownmixProcessor: ChannelDownmixProcessor
)

@OptIn(UnstableApi::class)
@Composable
internal fun rememberPlaybackEngine(state: PlayerUiState, viewModel: PlayerViewModel): PlaybackEngine {
    val context = LocalContext.current
    val subtitleOffsetUsRef = remember { AtomicLong(0L) }
    val audioDelayProcessor = remember { AudioDelayProcessor() }
    val nightModeProcessor = remember { NightModeProcessor() }
    val channelDownmixProcessor = remember {
        ChannelDownmixProcessor(
            initialMaxOutputChannels = if (state.stereoDownmixEnabled) 2 else state.sinkMaxPcmChannels
        )
    }
    // The audio sink (HDMI passthrough vs. local PCM decoding) is fixed when the renderers are
    // built, so toggling passthrough builds a new player; the VM reloads the item into it.
    val audioPassthroughForPlayer = state.audioPassthroughEnabled
    val player = remember(context, audioPassthroughForPlayer) {
        val subtitleParserFactory = OffsetSubtitleParserFactory { subtitleOffsetUsRef.get() }
        val upstreamFactory = OkHttpDataSource.Factory(viewModel.mediaHttpClient)
        val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, upstreamFactory))
            .setSubtitleParserFactory(subtitleParserFactory)
            .experimentalParseSubtitlesDuringExtraction(true)
        ExoPlayer.Builder(
            context,
            PlayerTuning.buildRenderersFactory(
                context = context,
                enableSoftwareAudioDecoding = viewModel.softwareAudioDecodingEnabled,
                audioDelayProcessor = audioDelayProcessor,
                nightModeProcessor = nightModeProcessor,
                channelDownmixProcessor = channelDownmixProcessor,
                audioPassthroughEnabled = audioPassthroughForPlayer
            )
        )
            .setMediaSourceFactory(mediaSourceFactory)
            // Faster start + a heap-bounded buffer so 4K remuxes can't OOM 2 GB sticks.
            .setLoadControl(PlayerTuning.buildLoadControl())
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                playWhenReady = true
            }
    }
    return remember(player) {
        PlaybackEngine(player, subtitleOffsetUsRef, audioDelayProcessor, nightModeProcessor, channelDownmixProcessor)
    }
}
