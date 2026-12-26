package com.seerflix.tv.feature.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.seerflix.tv.core.data.UpcomingDateFormatter
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.TICKS_PER_MINUTE
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.components.TitleMetaLine
import com.seerflix.tv.ui.components.buildSizedImageRequest
import com.seerflix.tv.ui.components.rememberEndsAtLabel
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import com.seerflix.tv.ui.theme.startToEndHorizontalGradient

private const val HEADER_SCRIM_MID_STOP = 0.45f
private const val HEADER_SCRIM_BOTTOM_STOP = 0.60f
private const val HEADER_SCRIM_START_ALPHA = 0.98f
private const val HEADER_SCRIM_MID_ALPHA = 0.85f
private const val HEADER_SCRIM_END_ALPHA = 0.2f
private const val HEADER_SCRIM_TOP_ALPHA = 0.4f
private const val LOGO_DECODE_WIDTH_FRACTION = 0.5f
private const val LOGO_MAX_WIDTH_FRACTION = 0.6f
private const val LOGO_MAX_REQUEST_PX = 480
private const val BACKDROP_MAX_REQUEST_PX = 1280
private const val HEADER_MAX_GENRES = 3
private const val HEADER_MAX_BADGES = 3
private const val OVERVIEW_MAX_LINES = 3
private const val BANNER_BG_ALPHA = 0.16f
private const val BANNER_BORDER_ALPHA = 0.55f
private val RELEASE_ACCENT_COLOR = Color(0xFFB39DDB)

@Composable
internal fun DetailsHeaderSection(
    config: DetailsHeaderActionConfig,
    focusMemory: DetailsFocusMemory,
    onBack: () -> Unit,
    callbacks: DetailsHeaderActionCallbacks
) {
    val colors = SeerflixTokens.colors
    val item = config.item
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 400.dp)
    ) {
        DetailsHeaderBackdrop(
            item = item,
            screenWidthDp = screenWidthDp,
            modifier = Modifier.matchParentSize()
        )

        DetailsHeaderBackButton(
            canFocus = focusMemory.initialFocusDone,
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 48.dp, top = 28.dp)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 48.dp, top = 84.dp, end = 160.dp, bottom = 20.dp)
        ) {
            DetailsHeaderStatusPills(item = item, isRefining = config.isRefining)

            Spacer(Modifier.height(10.dp))

            DetailsHeaderTitleLogo(item = item, screenWidthDp = screenWidthDp)

            Spacer(Modifier.height(10.dp))

            // Rating, year, maturity, runtime, genres, format badges — same line as the banner.
            // Movies in the library: when it would end if started (or resumed) now.
            val remainingMs = if (item.mediaType == MediaType.MOVIE && item.jellyfinId != null) {
                val runtimeTicks = item.runtimeTicks.takeIf { it > 0L }
                    ?: ((item.runtimeMinutes ?: 0) * TICKS_PER_MINUTE)
                ((runtimeTicks - item.resumePositionTicks) / TICKS_PER_MS).coerceAtLeast(0L)
            } else {
                0L
            }
            val endsAt = rememberEndsAtLabel(remainingMs)
            TitleMetaLine(
                item = item,
                fontSize = 14.sp,
                maxBadges = HEADER_MAX_BADGES,
                extraText = item.genres.take(HEADER_MAX_GENRES) + listOfNotNull(endsAt)
            )

            if (item.overview.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = item.overview,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = OVERVIEW_MAX_LINES,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Live Seerr Download Progress & ETA Bars (HD & 4K independently!)
            item.hdDownload?.let { dl ->
                Spacer(Modifier.height(10.dp))
                DownloadProgressCard(dl)
            }
            item.uhdDownload?.let { dl ->
                Spacer(Modifier.height(8.dp))
                DownloadProgressCard(dl)
            }

            config.feedbackBanner?.let { msg ->
                Spacer(Modifier.height(10.dp))
                DetailsHeaderFeedbackBanner(message = msg, isError = config.feedbackIsError)
            }

            Spacer(Modifier.height(16.dp))

            DetailsHeaderActionRow(
                config = config,
                focusMemory = focusMemory,
                callbacks = callbacks
            )
        }
    }
}

@Composable
private fun DetailsHeaderBackdrop(
    item: UnifiedMediaItem,
    screenWidthDp: Dp,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val headerBg = colors.background
    val headerBlack = colors.deepBlack
    val horizontalScrim = startToEndHorizontalGradient(
        0.0f to headerBg.copy(alpha = HEADER_SCRIM_START_ALPHA),
        HEADER_SCRIM_MID_STOP to headerBg.copy(alpha = HEADER_SCRIM_MID_ALPHA),
        1.0f to headerBg.copy(alpha = HEADER_SCRIM_END_ALPHA)
    )
    Box(modifier = modifier) {
        SizedAsyncImage(
            url = item.backdropUrl ?: item.posterUrl,
            contentDescription = item.title,
            width = screenWidthDp,
            height = 400.dp,
            maxRequestWidthPx = BACKDROP_MAX_REQUEST_PX,
            keepPreviousWhileLoading = true,
            modifier = Modifier.matchParentSize()
        )
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val vertical = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to headerBlack.copy(alpha = HEADER_SCRIM_TOP_ALPHA),
                            HEADER_SCRIM_BOTTOM_STOP to Color.Transparent,
                            1.0f to headerBg
                        )
                    )
                    onDrawBehind {
                        drawRect(horizontalScrim)
                        drawRect(vertical)
                    }
                }
        )
    }
}

@Composable
private fun DetailsHeaderBackButton(
    canFocus: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val backCorner = remember(spec.buttonCornerRadiusDp) { RoundedCornerShape(spec.buttonCornerRadiusDp.dp) }
    var backFocused by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(backCorner)
            .background(if (backFocused) colors.secondaryButtonFocusedBg else colors.secondaryButtonBg)
            .then(if (backFocused) Modifier.border(focusRing(2.dp), colors.focusBorder, backCorner) else Modifier)
            .onFocusChanged { backFocused = it.isFocused }
            // When Details opens, Compose/the View system hands focus to the first focusable,
            // which is this button (top-left). An OK press meant for Play then went Back. Keep it
            // out of focus until the primary action has been focused.
            .focusProperties { this.canFocus = canFocus }
            .clickable(onClick = onBack)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = strings.commonBack,
            tint = colors.white,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(strings.commonBack, color = colors.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DetailsHeaderStatusPills(
    item: UnifiedMediaItem,
    isRefining: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isRefining) {
            // The card's per-tier status may be stale/incomplete; wait for the real one.
            SkeletonBlock(96.dp, 20.dp, corner = 4.dp)
            SkeletonBlock(96.dp, 20.dp, corner = 4.dp)
        } else {
            val showHdPill = item.hdDownload == null && item.hdStatus != AvailabilityTier.UNKNOWN
            val show4kPill = item.uhdDownload == null && item.uhdStatus != AvailabilityTier.UNKNOWN
            if (showHdPill) TierPill("HD", item.hdStatus, item)
            if (show4kPill) TierPill("4K", item.uhdStatus, item)
            if (!showHdPill && !show4kPill && !item.isPlayable) {
                DetailsReleaseStatusPill(item = item)
            }
        }
    }
}

@Composable
private fun DetailsReleaseStatusPill(item: UnifiedMediaItem) {
    val strings = AppStrings.current
    // When not yet requested and not in library, tell the viewer clearly if it
    // isn't released yet or is still in theaters only.
    if (item.isUnreleased()) {
        val dateLabel = UpcomingDateFormatter.formatReleaseDateLabel(item.releaseDate, strings)
        ReleaseStatusPill(
            icon = Icons.Filled.Event,
            label = dateLabel?.let { strings.statusNotReleasedWithDate.format(it) }
                ?: strings.statusNotReleasedYet,
            accentColor = RELEASE_ACCENT_COLOR
        )
    } else if (item.isTheatricalOnly) {
        val homeLabel = UpcomingDateFormatter.formatReleaseDateLabel(item.homeReleaseDate, strings)
        ReleaseStatusPill(
            icon = Icons.Filled.Theaters,
            label = homeLabel?.let { strings.statusInTheatersWithDate.format(it) }
                ?: strings.statusInTheaters,
            accentColor = RELEASE_ACCENT_COLOR
        )
    }
}

@Composable
private fun DetailsHeaderTitleLogo(
    item: UnifiedMediaItem,
    screenWidthDp: Dp
) {
    val colors = SeerflixTokens.colors
    var logoFailed by remember(item.clearLogoUrl) { mutableStateOf(false) }
    if (!item.clearLogoUrl.isNullOrBlank() && !logoFailed) {
        val logoCtx = LocalContext.current
        val logoDensity = LocalDensity.current
        val logoW = with(logoDensity) { (screenWidthDp * LOGO_DECODE_WIDTH_FRACTION).roundToPx() }.coerceAtLeast(1)
        val logoH = with(logoDensity) { 72.dp.roundToPx() }.coerceAtLeast(1)
        val logoReq = remember(item.clearLogoUrl, logoW, logoH) {
            buildSizedImageRequest(
                context = logoCtx,
                url = item.clearLogoUrl,
                widthPx = logoW,
                heightPx = logoH,
                maxRequestWidthPx = LOGO_MAX_REQUEST_PX
            )
        }
        AsyncImage(
            model = logoReq,
            contentDescription = item.title,
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            onError = { logoFailed = true },
            modifier = Modifier
                .height(72.dp)
                .fillMaxWidth(LOGO_MAX_WIDTH_FRACTION)
        )
    } else {
        Text(
            text = item.title,
            color = colors.white,
            fontSize = 38.sp,
            fontWeight = FontWeight.Black,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DetailsHeaderFeedbackBanner(
    message: String,
    isError: Boolean
) {
    val colors = SeerflixTokens.colors
    val bannerColor = if (isError) colors.accent else colors.matchGreen
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(shape)
            .background(bannerColor.copy(alpha = BANNER_BG_ALPHA))
            .border(1.dp, bannerColor.copy(alpha = BANNER_BORDER_ALPHA), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = bannerColor,
            modifier = Modifier.size(16.dp)
        )
        Text(message, color = colors.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
