package com.seerflix.tv.ui.components

import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.player.ResolvedPreviewStream
import com.seerflix.tv.ui.theme.SeerflixTokens
import okhttp3.OkHttpClient

private const val PREVIEW_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"

@OptIn(UnstableApi::class)
@Composable
fun HeroBillboard(
    item: UnifiedMediaItem,
    previewStream: ResolvedPreviewStream?,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onPrimaryAction: () -> Unit,
    onMoreInfo: () -> Unit,
    onToggleMyList: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /**
     * When provided, the caller owns initial focus (Home requests it once). When null the
     * billboard focuses its primary action itself whenever it enters composition.
     */
    primaryFocusRequester: FocusRequester? = null,
    /**
     * Client for the trailer preview (honours the self-signed-certificate toggle). Falls back to
     * Media3's DefaultHttpDataSource when null (e.g. screenshot tests).
     */
    previewHttpClient: OkHttpClient? = null,
    /** 1-based position in today's Top 10 row, shown as Netflix's "#2 in Movies Today" line. */
    top10Rank: Int? = null
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val isNetflix = spec.preset == UiPreset.NETFLIX
    val rankLine = if (isNetflix && top10Rank != null && top10Rank in 1..10) {
        (if (item.mediaType.name == "MOVIE") strings.heroTop10RankMovies else strings.heroTop10RankShows)
            .format(top10Rank)
    } else {
        null
    }
    var isVideoReady by remember(item.id, previewStream?.videoUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(spec.heroHeightDp.dp)
            .background(colors.background)
    ) {
        // Static backdrop image (avoids continuous 60fps full-screen GPU redraws on low-power TV sticks).
        // Requested at display size (capped at 1280 px server-side) and keeps showing the previous
        // backdrop until the next one is decoded, so a featured-item change is a single swap with
        // no background flash and no crossfade layer.
        //
        // Trailer preview: the video surface sits UNDER the backdrop and the backdrop fades out on
        // the first rendered frame. (ExoPlayer only reports a first frame once a surface is
        // attached, so the surface must be composed before the video can be "ready".) The player
        // is kept once created and only switches streams, instead of being built and released
        // (a blocking call) on every featured-item change.
        var keepPreviewPlayer by remember { mutableStateOf(false) }
        if (previewStream != null || keepPreviewPlayer) {
            SideEffect { keepPreviewPlayer = true }
            HeroPreviewVideoLayer(
                previewStream = previewStream,
                previewHttpClient = previewHttpClient,
                isMuted = isMuted,
                onFirstFrame = { isVideoReady = true }
            )
        }
        val backdropAlphaState = animateFloatAsState(
            targetValue = if (previewStream != null && isVideoReady) 0f else 1f,
            animationSpec = tween(if (isVideoReady) 500 else 0),
            label = "heroBackdropAlpha"
        )
        val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
        SizedAsyncImage(
            url = item.backdropUrl ?: item.posterUrl,
            contentDescription = item.title,
            width = screenWidthDp,
            height = spec.heroHeightDp.dp,
            maxRequestWidthPx = 1280,
            keepPreviousWhileLoading = true,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = backdropAlphaState.value }
        )

        // Preset-aware horizontal & vertical cinematic gradients, drawn by ONE node with cached
        // shaders. The vertical scrim is transparent between 32% and 60% of the height, so only its
        // top and bottom bands are filled (less overdraw than two stacked full-size gradient boxes).
        // Every preset's nav now sits over the top of the banner, so its top band is always darkened.
        val topScrim = colors.deepBlack.copy(alpha = 0.72f)
        val heroBg = colors.background
        val horizontalScrim = com.seerflix.tv.ui.theme.startToEndHorizontalGradient(
            0.0f to heroBg.copy(alpha = 0.96f),
            0.38f to heroBg.copy(alpha = 0.78f),
            0.72f to heroBg.copy(alpha = 0.25f),
            1.0f to Color.Transparent
        )
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val topBandEnd = size.height * 0.32f
                    val bottomBandStart = size.height * 0.60f
                    val top = Brush.verticalGradient(
                        colors = listOf(topScrim, Color.Transparent),
                        startY = 0f,
                        endY = topBandEnd
                    )
                    val bottom = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, heroBg),
                        startY = bottomBandStart,
                        endY = size.height
                    )
                    onDrawBehind {
                        drawRect(horizontalScrim)
                        drawRect(top, size = Size(size.width, topBandEnd))
                        drawRect(
                            bottom,
                            topLeft = Offset(0f, bottomBandStart),
                            size = Size(size.width, size.height - bottomBandStart)
                        )
                    }
                }
        )

        // Left info & CTA block
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = spec.contentStartPaddingDp.dp,
                    bottom = if (spec.preset == UiPreset.APPLE_TV) 22.dp else 16.dp
                )
                // Proportional instead of a fixed 340dp end inset: with the Netflix rail expanded
                // the fixed inset left too little width and the CTA pills wrapped/clipped.
                .fillMaxWidth(0.62f)
        ) {
            // Preset-aware micro-header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (spec.showBrandMicroMark) {
                    Text(
                        text = "L",
                        color = colors.accent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = if (item.mediaType.name == "MOVIE") strings.heroFilm else strings.heroSeries,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp
                    )
                } else {
                    val tagText = when (spec.preset) {
                        UiPreset.APPLE_TV -> "LUMEN • " + if (item.mediaType.name == "MOVIE") {
                            strings.heroFilm
                        } else {
                            strings.heroSeries
                        }
                        UiPreset.DISNEY_PLUS -> if (item.mediaType.name == "MOVIE") {
                            strings.heroFeaturedFilm
                        } else {
                            strings.heroFeaturedSeries
                        }
                        UiPreset.NETFLIX -> if (item.mediaType.name == "MOVIE") strings.heroFilm else strings.heroSeries
                    }
                    val pillShape = remember(spec.preset) {
                        RoundedCornerShape(if (spec.preset == UiPreset.APPLE_TV) 12.dp else 4.dp)
                    }
                    Box(
                        modifier = Modifier
                            .clip(pillShape)
                            .background(colors.surfaceElevated.copy(alpha = 0.85f))
                            .border(1.dp, colors.badgeBorder, pillShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = tagText,
                            color = colors.textPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                    }
                }
                AvailabilityBadge(item = item)
            }

            Spacer(Modifier.height(6.dp))

            // Jellyfin logo URLs are built for every library item whether or not a logo exists, so a
            // 404 is common (new items, Jellyfin-only servers). The title text is shown until the
            // logo has actually loaded, and stays if it fails — the billboard is never untitled.
            val logoUrl = item.clearLogoUrl?.takeIf { it.isNotBlank() }
            var logoLoaded by remember(logoUrl) { mutableStateOf(false) }
            val logoHeightDp = when (spec.preset) {
                UiPreset.APPLE_TV -> 66.dp
                UiPreset.NETFLIX -> 64.dp
                else -> 56.dp
            }
            val logoMaxWidthDp = screenWidthDp * 0.46f
            Box(contentAlignment = Alignment.CenterStart) {
                if (logoUrl != null) {
                    val logoContext = LocalContext.current
                    val logoDensity = androidx.compose.ui.platform.LocalDensity.current
                    val logoWidthPx = with(logoDensity) { logoMaxWidthDp.roundToPx() }.coerceAtLeast(1)
                    val logoHeightPx = with(logoDensity) { logoHeightDp.roundToPx() }.coerceAtLeast(1)
                    val logoRequest = remember(logoUrl, logoWidthPx, logoHeightPx) {
                        buildSizedImageRequest(
                            context = logoContext,
                            url = logoUrl,
                            widthPx = logoWidthPx,
                            heightPx = logoHeightPx,
                            maxRequestWidthPx = 480
                        )
                    }
                    AsyncImage(
                        model = logoRequest,
                        contentDescription = item.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.CenterStart,
                        onSuccess = { logoLoaded = true },
                        onError = { logoLoaded = false },
                        modifier = Modifier
                            .height(logoHeightDp)
                            .fillMaxWidth(0.75f)
                    )
                }
                if (!logoLoaded) {
                    Text(
                        text = item.title,
                        color = colors.white,
                        fontSize = when (spec.preset) {
                            UiPreset.APPLE_TV -> 36.sp
                            UiPreset.NETFLIX -> 40.sp
                            else -> 32.sp
                        },
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = if (isNetflix) 46.sp else 38.sp
                    )
                }
            }

            if (rankLine != null) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Top10RankBadge()
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = rankLine,
                        color = colors.white,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Rating, year, maturity, runtime, format badges — same line as Details and the header.
            TitleMetaLine(item = item)

            // Netflix-style concise genre descriptor line (e.g. "Movie • Sci-Fi • Adventure • Drama")
            val genreLine = remember(item.genres, item.mediaType, strings) {
                val topGenres = item.genres.filter { it.isNotBlank() }.distinct().take(3)
                if (topGenres.isEmpty()) {
                    null
                } else {
                    val kind = if (item.mediaType.name == "MOVIE") strings.commonMovie else strings.commonSeries
                    (listOf(kind) + topGenres).joinToString(" • ")
                }
            }
            // The banner has a fixed height: with enlarged text (accessibility text size or the TV's
            // font scale) the synopsis drops to one line, and on the short banner the genre line goes,
            // so the action buttons always keep their full size. Netflix's banner also trades the
            // genre line for the ranking line when the title is in the Top 10.
            val largeText = androidx.compose.ui.platform.LocalDensity.current.fontScale >= LARGE_TEXT_FONT_SCALE
            val shortBanner = spec.heroHeightDp < 240
            if (genreLine != null && rankLine == null && !(largeText && shortBanner)) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = genreLine,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.overview.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = item.overview,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    // The Disney+ banner is shorter (its header bar takes room) — one line there.
                    maxLines = if (shortBanner || largeText) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(14.dp))

            val ownFocusRequester = remember { FocusRequester() }
            val primaryActionFocusRequester = primaryFocusRequester ?: ownFocusRequester
            if (primaryFocusRequester == null) {
                LaunchedEffect(Unit) {
                    runCatching { primaryActionFocusRequester.requestFocus() }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val primaryLabel = when {
                    item.isPlayable && item.resumePositionTicks > 0L -> strings.actionResume
                    item.isPlayable && item.mediaType.name == "MOVIE" -> strings.actionPlayMovie
                    item.isPlayable -> strings.actionPlayShow
                    item.activeDownload != null -> strings.heroViewProgress
                    item.overallAvailability == AvailabilityTier.PROCESSING &&
                        !item.isWaitingForRelease() -> strings.heroViewProgress
                    item.overallAvailability.isRequestedOrDownloading -> strings.commonRequested
                    item.isWaitingForRelease() -> strings.detailsRequestForRelease
                    else -> strings.actionRequestMore
                }
                val primaryIcon = when {
                    item.isPlayable -> Icons.Filled.PlayArrow
                    item.activeDownload != null ||
                        (
                            item.overallAvailability == AvailabilityTier.PROCESSING &&
                                !item.isWaitingForRelease()
                            ) -> Icons.Filled.Info
                    item.overallAvailability.isRequestedOrDownloading -> Icons.Filled.Check
                    else -> Icons.Filled.Add
                }

                HeroPillButton(
                    text = primaryLabel,
                    icon = primaryIcon,
                    isPrimary = true,
                    onClick = onPrimaryAction,
                    modifier = Modifier.focusRequester(primaryActionFocusRequester)
                )
                HeroPillButton(
                    text = strings.actionMoreInfo,
                    icon = Icons.Filled.Info,
                    isPrimary = false,
                    onClick = onMoreInfo
                )
                if (onToggleMyList != null) {
                    HeroPillButton(
                        text = strings.navMyList,
                        icon = if (item.isInMyList) Icons.Filled.Check else Icons.Filled.Add,
                        isPrimary = false,
                        onClick = onToggleMyList
                    )
                }
            }
        }

        // Mute / Unmute preview button on bottom-right when trailer is playing
        if (previewStream != null && isVideoReady) {
            var muteFocused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 36.dp, bottom = 28.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.background.copy(alpha = 0.72f))
                    .border(
                        width = if (muteFocused) 2.dp else 1.dp,
                        color = if (muteFocused) colors.focusBorder else colors.badgeBorder,
                        shape = CircleShape
                    )
                    .onFocusChanged { muteFocused = it.isFocused || it.hasFocus }
                    .clickable(onClick = onToggleMute),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isMuted) {
                        Icons.AutoMirrored.Filled.VolumeOff
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = strings.heroTogglePreviewAudio,
                    tint = colors.white,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/** Netflix's square red "TOP 10" mark that leads the banner's ranking line. */
@Composable
private fun Top10RankBadge() {
    val colors = SeerflixTokens.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(colors.accent)
    ) {
        Text(
            text = "TOP",
            color = colors.white,
            fontSize = 7.sp,
            lineHeight = 7.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
        Text(
            text = "10",
            color = colors.white,
            fontSize = 12.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
    }
}

@Composable
fun HeroPillButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    var focused by remember { mutableStateOf(false) }

    val bg = when {
        isPrimary -> colors.primaryButtonBg
        focused -> colors.secondaryButtonFocusedBg
        else -> colors.secondaryButtonBg
    }
    val fg = if (isPrimary) colors.primaryButtonFg else colors.white
    val shape = remember(spec.buttonCornerRadiusDp) { RoundedCornerShape(spec.buttonCornerRadiusDp.dp) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .tvFocusScale(
                focusedScale = 1.05f,
                reduceMotion = reduceMotion,
                onFocusStateChanged = { focused = it }
            )
            .clip(shape)
            .background(bg)
            .then(
                if (focused) {
                    Modifier.border(
                        2.dp,
                        if (isPrimary) colors.primaryButtonFocusBorder else colors.focusBorder,
                        shape
                    )
                } else if (!isPrimary && (spec.preset == UiPreset.APPLE_TV || spec.preset == UiPreset.NETFLIX)) {
                    Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.65f), shape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (spec.preset == UiPreset.APPLE_TV || spec.preset == UiPreset.NETFLIX) 22.dp else 20.dp,
                vertical = 10.dp
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun HeroPreviewVideoLayer(
    previewStream: ResolvedPreviewStream?,
    previewHttpClient: OkHttpClient?,
    isMuted: Boolean,
    onFirstFrame: () -> Unit
) {
    val context = LocalContext.current
    // Use the app's media OkHttpClient when available so self-signed HTTPS Jellyfin servers
    // (local trailers) work; DefaultHttpDataSource ignores the "trust self-signed" toggle.
    val httpDataSourceFactory: DataSource.Factory = remember(previewHttpClient) {
        if (previewHttpClient != null) {
            OkHttpDataSource.Factory(previewHttpClient).setUserAgent(PREVIEW_USER_AGENT)
        } else {
            DefaultHttpDataSource.Factory().setUserAgent(PREVIEW_USER_AGENT)
        }
    }
    val previewPlayer = remember(context, httpDataSourceFactory) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpDataSourceFactory))
            )
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
            }
    }

    val currentOnFirstFrame by rememberUpdatedState(onFirstFrame)
    DisposableEffect(previewPlayer) {
        // Registered once per player (it used to be re-added on every URL change, leaking
        // listeners that each captured a stale callback).
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                currentOnFirstFrame()
            }
        }
        previewPlayer.addListener(listener)
        onDispose {
            previewPlayer.removeListener(listener)
            previewPlayer.release()
        }
    }

    // Home stays composed while another destination (Details, Player) or the launcher is on top.
    // Pausing alone keeps hardware MediaCodec decoders allocated on budget Android TV sticks,
    // which can starve PlayerScreen of a 4K/HDR decoder. Stop + clearMediaItems on ON_STOP so
    // decoders are released immediately, and re-prepare cleanly when returning to STARTED.
    val screensaverVisible = LocalScreensaverVisible.current
    var lifecycleGeneration by remember { mutableStateOf(0) }
    var isStarted by remember { mutableStateOf(true) }
    androidx.lifecycle.compose.LifecycleStartEffect(previewPlayer) {
        isStarted = true
        lifecycleGeneration++
        onStopOrDispose {
            isStarted = false
            previewPlayer.stop()
            previewPlayer.clearMediaItems()
        }
    }
    LifecycleResumeEffect(previewPlayer, screensaverVisible) {
        previewPlayer.playWhenReady = !screensaverVisible
        onPauseOrDispose { previewPlayer.playWhenReady = false }
    }

    LaunchedEffect(previewPlayer, isMuted) {
        previewPlayer.volume = if (isMuted) 0f else 0.7f
    }

    LaunchedEffect(previewPlayer, previewStream?.videoUrl, lifecycleGeneration) {
        if (!isStarted || previewStream == null) {
            // Between featured items or stopped: drop the stream and free hardware decoders.
            previewPlayer.stop()
            previewPlayer.clearMediaItems()
            return@LaunchedEffect
        }
        val dsFactory = httpDataSourceFactory
        if (previewStream.audioUrl != null) {
            val vSrc = ProgressiveMediaSource.Factory(dsFactory)
                .createMediaSource(MediaItem.fromUri(previewStream.videoUrl))
            val aSrc = ProgressiveMediaSource.Factory(dsFactory)
                .createMediaSource(MediaItem.fromUri(previewStream.audioUrl))
            previewPlayer.setMediaSource(MergingMediaSource(vSrc, aSrc))
        } else {
            previewPlayer.setMediaItem(MediaItem.fromUri(previewStream.videoUrl))
        }
        // playWhenReady is driven by the lifecycle effect above; don't force play() while paused.
        previewPlayer.prepare()
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                player = previewPlayer
            }
        },
        update = { view ->
            if (view.player !== previewPlayer) {
                view.player = previewPlayer
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

/** Font scale from which the banner trims its text to keep the buttons full size. */
private const val LARGE_TEXT_FONT_SCALE = 1.1f
