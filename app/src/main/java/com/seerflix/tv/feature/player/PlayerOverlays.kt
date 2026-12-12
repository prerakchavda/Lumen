package com.seerflix.tv.feature.player

import com.seerflix.tv.ui.theme.focusRing
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaSession
import com.seerflix.tv.core.player.SyncPlayAction
import com.seerflix.tv.core.model.PlayMethod
import com.seerflix.tv.core.model.SleepTimerOption
import com.seerflix.tv.core.model.SubtitleEdgeStyle
import com.seerflix.tv.core.model.SubtitlePosition
import com.seerflix.tv.core.model.SubtitleSelectionMode
import com.seerflix.tv.core.model.SubtitleTextColor
import com.seerflix.tv.core.model.TrackOption
import com.seerflix.tv.core.model.VideoResizeMode
import com.seerflix.tv.feature.settings.localized
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import coil3.compose.AsyncImage
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.ChapterMarker
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.ExternalSubtitleFile
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.RemoteSubtitleOption
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.TrickplayCrop
import com.seerflix.tv.core.model.TrickplayInfo
import com.seerflix.tv.core.player.AssActiveCuesOverlay
import com.seerflix.tv.core.player.AssCue
import com.seerflix.tv.core.player.AssCueIndex
import com.seerflix.tv.core.player.AudioDelayProcessor
import com.seerflix.tv.core.player.ChannelDownmixProcessor
import com.seerflix.tv.core.player.NextPreviousCommandsListener
import com.seerflix.tv.core.player.NightModeProcessor
import com.seerflix.tv.core.player.withNextPrevious
import com.seerflix.tv.core.player.AudioDescriptionPicker
import com.seerflix.tv.core.player.AutoSkipHelper
import com.seerflix.tv.core.player.FrameRateMatcher
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.OffsetSubtitleParserFactory
import com.seerflix.tv.core.player.PlaybackReportState
import com.seerflix.tv.core.player.PlayerTuning
import com.seerflix.tv.core.player.SkipSegment
import com.seerflix.tv.core.player.SkipSegmentType
import com.seerflix.tv.core.player.SubtitleTrackSelector
import com.seerflix.tv.core.player.TrickplayThumbnailLoader
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong


/** "More Like This" after a movie: a row of titles to play next, plus Watch Credits / Close. */
@Composable
internal fun PostPlayOverlay(
    items: List<com.seerflix.tv.core.model.UnifiedMediaItem>,
    ended: Boolean,
    onPlay: (com.seerflix.tv.core.model.UnifiedMediaItem) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val firstCardFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { firstCardFocus.requestFocus() }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.35f to Color.Black.copy(alpha = 0.35f),
                    1f to Color.Black.copy(alpha = 0.92f)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 48.dp, bottom = 36.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 48.dp)) {
                Text(
                    text = strings.playerMoreLikeThis,
                    color = colors.white,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                HeroPillButton(
                    text = if (ended) strings.commonClose else strings.playerWatchCredits,
                    icon = if (ended) Icons.Filled.Close else Icons.Filled.PlayArrow,
                    isPrimary = false,
                    onClick = onDismiss
                )
            }
            Spacer(Modifier.height(14.dp))
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(end = 48.dp)
            ) {
                items(items.size, key = { items[it].id }) { idx ->
                    val item = items[idx]
                    com.seerflix.tv.ui.components.NetflixPosterCard(
                        item = item,
                        onFocus = {},
                        onClick = { onPlay(item) },
                        modifier = if (idx == 0) Modifier.focusRequester(firstCardFocus) else Modifier
                    )
                }
            }
        }
    }
}

/** "You're watching" pause screen: title, episode line and synopsis over a dimmed frame. */
@Composable
internal fun PauseInfoOverlay(session: PlaybackSessionData) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                com.seerflix.tv.ui.theme.startToEndHorizontalGradient(
                    0f to Color.Black.copy(alpha = 0.85f),
                    0.55f to Color.Black.copy(alpha = 0.55f),
                    1f to Color.Black.copy(alpha = 0.25f)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 72.dp, end = 72.dp)
                .fillMaxWidth(0.55f)
        ) {
            Text(
                text = strings.playerYoureWatching,
                color = colors.textSecondary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = session.title,
                color = colors.white,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 44.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            session.subtitle?.takeIf { it.isNotBlank() }?.let { line ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = line,
                    color = colors.white,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            session.overview?.let { overview ->
                Spacer(Modifier.height(16.dp))
                Text(
                    text = overview,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = strings.playerPausedLabel,
            color = colors.textSecondary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 72.dp, bottom = 56.dp)
        )
    }
}

@Composable
fun StreamInfoOverlay(
    session: PlaybackSessionData,
    selectedQuality: QualityPreset,
    playbackSpeed: Float,
    modifier: Modifier = Modifier,
    // Lambda: the once-a-second stats refresh recomposes only this overlay, not the screen.
    liveStatsProvider: () -> LiveStreamStats? = { null }
) {
    val liveStats = liveStatsProvider()
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)
    Column(
        modifier = modifier
            .clip(corner)
            .background(colors.dialogSurface.copy(alpha = 0.92f))
            .border(1.dp, colors.badgeBorder, corner)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val playMethod = liveStats?.playMethod ?: session.playMethod
        val methodLabel = when (playMethod) {
            PlayMethod.DIRECT_PLAY -> strings.statsPlayMethodDirectPlay
            PlayMethod.DIRECT_STREAM -> strings.statsPlayMethodDirectStream
            PlayMethod.TRANSCODE -> strings.statsPlayMethodTranscode
        }
        Text(
            text = strings.statsPlayMethod.format(methodLabel),
            color = if (playMethod == PlayMethod.DIRECT_PLAY) colors.matchGreen else Color(0xFFFFB74D),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        val reasons = (liveStats?.transcodeReasons ?: session.transcodeReasons).takeIf { it.isNotEmpty() }
        if (reasons != null && playMethod != PlayMethod.DIRECT_PLAY) {
            Text(
                text = strings.statsTranscodeReasons.format(reasons.joinToString(", ")),
                color = Color(0xFFFFB74D),
                fontSize = 11.sp
            )
        }
        val fpsLabel = (liveStats?.videoFps ?: session.videoFps)?.let { String.format(Locale.US, "%.2f fps", it) }
        val vBitrateLabel = (liveStats?.videoBitrateBps ?: session.videoBitrate)?.takeIf { it > 0L }?.let {
            String.format(Locale.US, "%.1f Mbps", it / 1_000_000.0)
        }
        val videoParts = listOfNotNull(
            liveStats?.videoResolution ?: session.resolutionLabel,
            fpsLabel,
            liveStats?.hdrFormat ?: session.hdrFormat,
            liveStats?.videoCodec ?: session.videoCodec,
            vBitrateLabel
        )
        Text(
            text = strings.statsVideoLine.format(videoParts.joinToString(" • ").ifBlank { strings.playerVideoStream }),
            color = colors.white,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        val aBitrateLabel = (liveStats?.audioBitrateBps ?: session.audioBitrate)?.takeIf { it > 0L }?.let {
            "${it / 1_000L} kbps"
        }
        val audioParts = listOfNotNull(liveStats?.audioCodec ?: session.audioCodec, aBitrateLabel)
        if (audioParts.isNotEmpty()) {
            Text(
                text = strings.statsAudioLine.format(audioParts.joinToString(" • ")),
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }
        val decoders = listOfNotNull(liveStats?.videoDecoderName, liveStats?.audioDecoderName)
        if (decoders.isNotEmpty()) {
            Text(
                text = strings.statsDecoderLine.format(decoders.joinToString(" / ")),
                color = colors.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (liveStats != null) {
            Text(
                text = strings.statsBufferDroppedLine.format(liveStats.bufferedDurationMs / 1000.0, liveStats.droppedFrames),
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }
        Text(
            text = strings.playerQualityInfo.format(selectedQuality.localized(strings), "${playbackSpeed}x"),
            color = colors.textSecondary,
            fontSize = 11.sp
        )
    }
}

@Composable
internal fun StillWatchingOverlay(
    nextTitle: String?,
    onContinue: () -> Unit,
    onExit: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val continueFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { continueFocus.requestFocus() }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC000000)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(460.dp)
                .clip(corner)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, corner)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.playerStillWatchingTitle,
                color = colors.white,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            if (!nextTitle.isNullOrBlank()) {
                Text(
                    text = strings.playerStillWatchingBody.format(nextTitle),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HeroPillButton(
                    text = strings.playerStillWatchingContinue,
                    icon = Icons.Filled.PlayArrow,
                    isPrimary = true,
                    onClick = onContinue,
                    modifier = Modifier.focusRequester(continueFocus)
                )
                HeroPillButton(
                    text = strings.playerStillWatchingExit,
                    icon = Icons.Filled.Close,
                    isPrimary = false,
                    onClick = onExit
                )
            }
        }
    }
}

@Composable
fun NextEpisodeOverlayCard(
    nextEpisodeTitle: String,
    autoplayEnabled: Boolean = false,
    // Lambda: the per-second countdown recomposes only this card, not the screen.
    countdownSeconds: () -> Int = { 0 },
    onPlayNow: () -> Unit,
    onWatchCredits: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    Column(
        modifier = modifier
            .width(400.dp)
            .clip(corner)
            .background(colors.dialogSurface)
            .border(1.dp, colors.badgeBorder, corner)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (autoplayEnabled) strings.playerNextIn.format(countdownSeconds()) else strings.playerUpNext,
            color = if (autoplayEnabled) colors.accent else colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = nextEpisodeTitle,
            color = colors.white,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroPillButton(
                text = strings.playerPlayNow,
                icon = Icons.Filled.SkipNext,
                isPrimary = true,
                onClick = onPlayNow
            )
            if (autoplayEnabled) {
                HeroPillButton(
                    text = strings.playerWatchCredits,
                    icon = Icons.Filled.Close,
                    isPrimary = false,
                    onClick = onWatchCredits
                )
            }
        }
    }
}


/**
 * Styled ASS/SSA overlay with its own ~10 Hz position ticker. It only recomposes when the set of
 * visible cues changes (instead of the whole player screen 10x per second).
 */
@Composable
internal fun AssOverlayHost(
    player: Player,
    cues: List<AssCue>,
    offsetMs: Long,
    fontScale: Float,
    backgroundAlpha: Float,
    textColor: SubtitleTextColor = SubtitleTextColor.WHITE,
    edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    position: SubtitlePosition = SubtitlePosition.BOTTOM
) {
    val index = remember(cues) { AssCueIndex(cues) }
    var activeCues by remember(index) { mutableStateOf(emptyList<AssCue>()) }
    LaunchedEffect(index, offsetMs, player) {
        while (true) {
            // Structural equality: assigning an equal list doesn't invalidate anything.
            activeCues = index.activeAt(player.currentPosition.coerceAtLeast(0L) - offsetMs)
            delay(ASS_TICK_MS)
        }
    }
    AssActiveCuesOverlay(
        activeCues = activeCues,
        fontScale = fontScale,
        backgroundAlpha = backgroundAlpha,
        textColor = textColor,
        edgeStyle = edgeStyle,
        position = position
    )
}

@Composable
internal fun TrickplayPreviewCard(
    positionMs: Long,
    crop: TrickplayCrop?,
    loader: TrickplayThumbnailLoader,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    // Keeps the last thumbnail while the next one decodes (no blank flicker while scrubbing).
    var thumbnail by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(crop) {
        if (crop == null) {
            thumbnail = null
            return@LaunchedEffect
        }
        loader.peek(crop)?.let {
            thumbnail = it
            return@LaunchedEffect
        }
        // Region-decoded off the main thread; only a 320x180-ish RGB_565 bitmap is allocated.
        loader.load(crop)?.let { thumbnail = it }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        thumbnail?.let { bitmap ->
            Box(
                modifier = Modifier
                    .width(176.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(6.dp))
                    .border(focusRing(2.dp), colors.focusBorder, RoundedCornerShape(6.dp))
                    .background(Color.Black)
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = AppStrings.current.playerSeekPreview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(colors.dialogSurface)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = formatMs(positionMs),
                color = colors.white,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun EpisodesDrawerOverlay(
    seriesTitle: String,
    seasons: List<SeasonSummary>,
    selectedSeason: Int,
    episodes: List<EpisodeSummary>,
    isLoading: Boolean,
    currentEpisodeId: String?,
    onSelectSeason: (Int) -> Unit,
    onSelectEpisode: (EpisodeSummary) -> Unit,
    onClose: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val cardCorner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA000000))
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(520.dp)
                .fillMaxHeight()
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder)
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = seriesTitle.ifBlank { strings.playerEpisodes },
                        color = colors.white,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(strings.playerSelectEpisode, color = colors.textSecondary, fontSize = 12.sp)
                }
                PlayerControlIcon(Icons.Filled.Close, strings.commonClose, onClick = onClose)
            }

            if (seasons.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(seasons, key = { it.seasonNumber }) { season ->
                        var focused by remember { mutableStateOf(false) }
                        val selected = season.seasonNumber == selectedSeason
                        val tabCorner = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
                        Box(
                            modifier = Modifier
                                .clip(tabCorner)
                                .background(
                                    when {
                                        selected -> colors.white
                                        focused -> colors.surfaceElevated
                                        else -> colors.surface
                                    }
                                )
                                .then(
                                    if (focused) Modifier.border(2.dp, colors.accent, tabCorner)
                                    else Modifier
                                )
                                .onFocusChanged { focused = it.isFocused }
                                .clickable { onSelectSeason(season.seasonNumber) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = season.name,
                                color = if (selected) colors.deepBlack else colors.white,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent)
                }
            } else {
                val activeEpisodeFocusRequester = remember { FocusRequester() }
                val targetFocusEpisodeId = remember(episodes, currentEpisodeId) {
                    episodes.firstOrNull { it.id == currentEpisodeId }?.id ?: episodes.firstOrNull()?.id
                }
                val episodeListState = rememberLazyListState()
                LaunchedEffect(targetFocusEpisodeId) {
                    if (targetFocusEpisodeId != null) {
                        // Bring the row into composition first: episode 15 of 24 isn't laid out
                        // yet, and focusing an unattached requester silently does nothing.
                        val idx = episodes.indexOfFirst { it.id == targetFocusEpisodeId }
                        if (idx >= 0) runCatching { episodeListState.scrollToItem(idx) }
                        delay(60L)
                        runCatching { activeEpisodeFocusRequester.requestFocus() }
                    }
                }
                LazyColumn(
                    state = episodeListState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(episodes, key = { it.id }) { ep ->
                        var focused by remember { mutableStateOf(false) }
                        val isCurrent = ep.id == currentEpisodeId
                        val isFocusTarget = ep.id == targetFocusEpisodeId
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isFocusTarget) Modifier.focusRequester(activeEpisodeFocusRequester) else Modifier)
                                .clip(cardCorner)
                                .background(
                                    when {
                                        focused -> colors.surfaceElevated
                                        isCurrent -> colors.surfaceElevated.copy(alpha = 0.7f)
                                        else -> colors.surface
                                    }
                                )
                                .then(
                                    if (focused) Modifier.border(focusRing(2.dp), colors.focusBorder, cardCorner)
                                    else if (isCurrent) Modifier.border(1.dp, colors.accent, cardCorner)
                                    else Modifier
                                )
                                .onFocusChanged { focused = it.isFocused }
                                .clickable { onSelectEpisode(ep) }
                                .padding(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(120.dp)
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.surfaceElevated)
                            ) {
                                com.seerflix.tv.ui.components.SizedAsyncImage(
                                    url = ep.stillUrl,
                                    contentDescription = ep.name,
                                    width = 120.dp,
                                    height = 68.dp,
                                    maxRequestWidthPx = 340,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ep.episodeNumber}. ${ep.name}",
                                    color = colors.white,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = if (!ep.isAvailableInJellyfin) strings.playerNotOnJellyfin
                                    else if (isCurrent) strings.playerNowPlaying
                                    else ep.overview.ifBlank { strings.commonMinutesShort.format(ep.runtimeMinutes) },
                                    color = if (isCurrent) colors.accent else colors.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

