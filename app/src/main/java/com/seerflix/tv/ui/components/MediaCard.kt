package com.seerflix.tv.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.data.UpcomingDateFormatter
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.theme.CardPresentationStyle
import com.seerflix.tv.ui.theme.LocalAccessibilityPrefs
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.Top10Style
import com.seerflix.tv.ui.theme.focusRing
import com.seerflix.tv.ui.theme.focusScale
import kotlinx.coroutines.delay

internal val WIDESCREEN_CARD_WIDTH = 224.dp

/** Leaf title composable that reads [focusedState] locally so card artwork never recomposes on focus. */
@Composable
private fun FocusAwareCardTitle(
    text: String,
    focusedState: State<Boolean>,
    focusedColor: Color,
    unfocusedColor: Color,
    fontSize: TextUnit,
    focusedWeight: FontWeight,
    unfocusedWeight: FontWeight
) {
    val focused = focusedState.value
    Text(
        text = text,
        color = if (focused) focusedColor else unfocusedColor,
        fontSize = fontSize,
        fontWeight = if (focused) focusedWeight else unfocusedWeight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Leaf "Hold OK" badge that reads [focusedState] locally so Continue Watching cards don't recompose on focus. */
@Composable
private fun FocusHoldOkPill(
    focusedState: State<Boolean>,
    modifier: Modifier = Modifier
) {
    if (!focusedState.value) return
    val colors = SeerflixTokens.colors
    Box(
        modifier = modifier
            .padding(6.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(colors.deepBlack.copy(alpha = 0.78f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = AppStrings.current.cardHoldOk,
            color = colors.textSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Card legibility scrim; cached so focus-driven recompositions don't re-allocate the shader brush. */
@Composable
private fun rememberBottomScrim(base: Color, alpha: Float): Brush =
    remember(base, alpha) { Brush.verticalGradient(listOf(Color.Transparent, base.copy(alpha = alpha))) }

/**
 * Card artwork with an identifiable fallback: when the URL is missing or fails to load (common for
 * newly-added items before metadata/artwork is fetched) a gradient tile with the title + year is
 * drawn instead of an empty grey box. Returns true while the fallback is shown.
 */
@Composable
private fun CardArtwork(
    url: String?,
    item: UnifiedMediaItem,
    width: Dp,
    height: Dp
): Boolean {
    var failed by remember(url) { mutableStateOf(url.isNullOrBlank()) }
    if (failed) {
        ArtworkFallbackTile(item = item, compact = height < 120.dp, modifier = Modifier.fillMaxSize())
    } else {
        SizedAsyncImage(
            url = url,
            contentDescription = item.title,
            width = width,
            height = height,
            modifier = Modifier.fillMaxSize(),
            onError = { failed = true }
        )
    }
    return failed
}

@Composable
fun ArtworkFallbackTile(
    item: UnifiedMediaItem,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = SeerflixTokens.colors
    val tileBrush = remember(colors.surfaceElevated, colors.surface) {
        Brush.verticalGradient(listOf(colors.surfaceElevated, colors.surface))
    }
    val strings = AppStrings.current
    val subtitle = remember(item.releaseYear, item.mediaType, strings) {
        listOfNotNull(
            item.releaseYear,
            if (item.mediaType.name == "MOVIE") strings.commonMovie else strings.commonSeries
        ).joinToString(" • ")
    }
    Box(
        modifier = modifier
            .background(tileBrush)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = item.title,
                color = colors.textPrimary,
                fontSize = if (compact) 13.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis,
                lineHeight = if (compact) 16.sp else 18.sp
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AvailabilityBadge(
    item: UnifiedMediaItem,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    // Modern Netflix shows no "in your library" / "4K" stickers: the metadata line already lists
    // 4K, so only states that change what OK does (downloading, requested, request) get a badge.
    val hideLibraryBadges = SeerflixTokens.spec.preset == UiPreset.NETFLIX
    val activeDownload = item.activeDownload
    val isRequestableBadge = activeDownload == null &&
        item.overallAvailability == AvailabilityTier.UNKNOWN &&
        item.canRequestHd

    val (text, bgColor, textColor) = when {
        activeDownload != null -> {
            val label = if (compact) {
                if (activeDownload.sizeBytes > 0) "↓ ${formatPercent(activeDownload.percentage)}" else "↓ …"
            } else {
                activeDownload.label
            }
            Triple(label, colors.downloadingBlue.copy(alpha = 0.92f), colors.white)
        }
        item.overallAvailability == AvailabilityTier.PROCESSING -> {
            if (item.isWaitingForRelease()) {
                Triple(strings.commonRequested, colors.pendingAmber.copy(alpha = 0.92f), colors.deepBlack)
            } else {
                Triple(
                    if (compact) strings.commonRequested else strings.statusSearchingForDownload,
                    colors.pendingAmber.copy(alpha = 0.92f),
                    colors.deepBlack
                )
            }
        }
        item.overallAvailability == AvailabilityTier.PENDING -> {
            Triple(strings.commonRequested, colors.pendingAmber.copy(alpha = 0.92f), colors.deepBlack)
        }
        item.has4k -> {
            if (hideLibraryBadges) return
            Triple(
                if (compact) "4K" else strings.detailsTierAvailable.format("4K"),
                colors.matchGreen.copy(alpha = 0.9f),
                colors.deepBlack
            )
        }
        item.hasHd -> {
            // On cards "it's in your library" is the normal case, so it gets no badge at all
            // (a PLAY badge on every poster told you nothing). Banner / Details still say it.
            if (compact || hideLibraryBadges) return
            Triple(strings.commonInLibrary, colors.accent.copy(alpha = 0.92f), colors.white)
        }
        item.overallAvailability == AvailabilityTier.PARTIALLY_AVAILABLE -> {
            Triple(strings.cardPartial, colors.pendingAmber.copy(alpha = 0.9f), colors.deepBlack)
        }
        item.canRequestHd -> {
            Triple(
                if (compact) strings.cardBadgeRequest else strings.homeFilterRequestable,
                colors.surfaceElevated.copy(alpha = 0.88f),
                colors.white
            )
        }
        else -> return
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .then(
                if (isRequestableBadge) {
                    Modifier.border(1.dp, colors.badgeBorder, RoundedCornerShape(4.dp))
                } else {
                    Modifier
                }
            )
            .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = if (compact) 2.dp else 4.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = if (compact) 10.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            style = TabularNumbers
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NetflixPosterCard(
    item: UnifiedMediaItem,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onOptionsMenu: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    forcePortrait: Boolean = false,
    /**
     * Netflix-style: after resting on the card for a moment it widens to the title's backdrop with
     * its name and details. Only for horizontal rows: it changes the card's width.
     */
    expandOnFocus: Boolean = false,
    /** Draws the card already expanded (previews and screenshots, which have no focus). */
    expandedPreview: Boolean = false
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val reduceMotion = LocalAccessibilityPrefs.current.reduceMotion
    val focusRingWidth = focusRing(2.5.dp)
    val isWidescreen = !forcePortrait && spec.cardStyle == CardPresentationStyle.WIDESCREEN_16_9
    val cornerRadiusDp = spec.cardCornerRadiusDp.dp
    val corner = remember(spec.cardCornerRadiusDp) { RoundedCornerShape(cornerRadiusDp) }

    val focusedState = remember { mutableStateOf(false) }
    val cardA11yStrings = AppStrings.current
    val stateDesc = remember(item, cardA11yStrings) { cardStateDescription(item, cardA11yStrings) }

    if (isWidescreen) {
        val meta = remember(item.releaseYear, item.mediaType, cardA11yStrings) {
            listOfNotNull(
                item.releaseYear,
                if (item.mediaType.name == "MOVIE") cardA11yStrings.commonMovie else cardA11yStrings.commonSeries
            ).joinToString(" • ")
        }
        Column(
            modifier = modifier
                .width(WIDESCREEN_CARD_WIDTH)
                .tvFocusScale(
                    focusedScale = 1.07f,
                    reduceMotion = reduceMotion,
                    onFocusStateChanged = { isNowFocused ->
                        focusedState.value = isNowFocused
                        if (isNowFocused) onFocus()
                    }
                )
                .semantics { stateDesc?.let { stateDescription = it } }
                .tvClickable(
                    onClick = onClick,
                    onLongClick = onOptionsMenu
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(VIDEO_ASPECT_RATIO)
                    .clip(corner)
                    .background(colors.surface)
                    .tvFocusBorder(
                        focusedState = focusedState,
                        cornerRadius = cornerRadiusDp,
                        focusedWidth = focusRingWidth,
                        focusedColor = colors.focusBorder,
                        unfocusedWidth = 1.dp,
                        unfocusedColor = colors.badgeBorder.copy(alpha = 0.45f)
                    )
            ) {
                CardArtwork(
                    url = item.backdropUrl ?: item.posterUrl,
                    item = item,
                    width = WIDESCREEN_CARD_WIDTH,
                    height = WIDESCREEN_CARD_WIDTH * 9f / 16f
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .align(Alignment.BottomCenter)
                        .background(rememberBottomScrim(colors.deepBlack, 0.85f))
                )
                AvailabilityBadge(
                    item = item,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
                if (item.watchProgressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter)
                            .background(Color(0x55FFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(item.watchProgressFraction)
                                .fillMaxHeight()
                                .background(colors.progressFill)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            FocusAwareCardTitle(
                text = item.title,
                focusedState = focusedState,
                focusedColor = colors.white,
                unfocusedColor = colors.textPrimary,
                fontSize = 13.sp,
                focusedWeight = FontWeight.Bold,
                unfocusedWeight = FontWeight.SemiBold
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }

    val cardWidth = posterWidth(spec.preset)
    val cardHeight = cardWidth * POSTER_HEIGHT_RATIO
    val canExpand = expandOnFocus || expandedPreview

    // Fast path (default): fixed-width poster card with zero recomposition on focus/scale.
    if (!canExpand) {
        Column(
            modifier = modifier
                .width(cardWidth)
                .tvFocusScale(
                    focusedScale = 1.07f,
                    reduceMotion = reduceMotion,
                    onFocusStateChanged = { isNowFocused ->
                        focusedState.value = isNowFocused
                        if (isNowFocused) onFocus()
                    }
                )
                .semantics { stateDesc?.let { stateDescription = it } }
                .tvClickable(
                    onClick = onClick,
                    onLongClick = onOptionsMenu
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
                    .clip(corner)
                    .background(colors.surface)
                    .tvFocusBorder(
                        focusedState = focusedState,
                        cornerRadius = cornerRadiusDp,
                        focusedWidth = focusRingWidth,
                        focusedColor = colors.focusBorder,
                        unfocusedWidth = 1.dp,
                        unfocusedColor = Color(0x22FFFFFF)
                    )
            ) {
                CardArtwork(
                    url = item.posterUrl ?: item.backdropUrl,
                    item = item,
                    width = cardWidth,
                    height = cardHeight
                )
                PosterCardOverlays(
                    item = item,
                    showExpandedLayer = false
                )
            }
            if (spec.showPosterTitleBelow) {
                Spacer(Modifier.height(5.dp))
                FocusAwareCardTitle(
                    text = item.title,
                    focusedState = focusedState,
                    focusedColor = colors.white,
                    unfocusedColor = colors.textSecondary,
                    fontSize = 12.sp,
                    focusedWeight = FontWeight.Bold,
                    unfocusedWeight = FontWeight.Medium
                )
            }
        }
        return
    }

    val expandedWidth = cardWidth * EXPANDED_CARD_WIDTH_FACTOR
    var focused by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(expandedPreview) }
    val scaleState = animateFloatAsState(
        targetValue = focusScale(focused, 1.07f),
        animationSpec = tween(durationMillis = 120),
        label = "posterScale"
    )
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    if (expandOnFocus && !expandedPreview) {
        LaunchedEffect(focused) {
            if (!focused) {
                expanded = false
                return@LaunchedEffect
            }
            delay(EXPAND_DWELL_MS)
            expanded = true
            delay(EXPAND_ANIM_MS.toLong())
            runCatching { bringIntoViewRequester.bringIntoView() }
        }
    }
    val animatedWidth by animateDpAsState(
        targetValue = if (expanded) expandedWidth else cardWidth,
        animationSpec = tween(durationMillis = if (expandedPreview) 0 else EXPAND_ANIM_MS),
        label = "posterExpand"
    )
    val expandFraction = ((animatedWidth - cardWidth) / (expandedWidth - cardWidth)).coerceIn(0f, 1f)
    val showExpandedLayer = expandFraction > 0f
    Column(
        modifier = modifier
            .width(animatedWidth)
            .bringIntoViewRequester(bringIntoViewRequester)
            .graphicsLayer {
                val s = 1f + (scaleState.value - 1f) * (1f - 0.7f * expandFraction)
                scaleX = s
                scaleY = s
            }
            .onFocusChanged {
                val isNowFocused = it.isFocused || it.hasFocus
                focused = isNowFocused
                focusedState.value = isNowFocused
                if (isNowFocused) onFocus()
            }
            .semantics { stateDesc?.let { stateDescription = it } }
            .tvClickable(
                onClick = onClick,
                onLongClick = onOptionsMenu
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .clip(corner)
                .background(colors.surface)
                .tvFocusBorder(
                    focusedState = focusedState,
                    cornerRadius = cornerRadiusDp,
                    focusedWidth = focusRingWidth,
                    focusedColor = colors.focusBorder,
                    unfocusedWidth = 1.dp,
                    unfocusedColor = Color(0x22FFFFFF),
                    alwaysFocused = expandedPreview
                )
        ) {
            Box(modifier = Modifier.width(cardWidth).fillMaxHeight()) {
                CardArtwork(
                    url = item.posterUrl ?: item.backdropUrl,
                    item = item,
                    width = cardWidth,
                    height = cardHeight
                )
            }
            if (showExpandedLayer) {
                ExpandedPosterLayer(
                    item = item,
                    width = expandedWidth,
                    height = cardHeight,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = expandFraction }
                )
            }
            PosterCardOverlays(
                item = item,
                showExpandedLayer = showExpandedLayer
            )
        }
        if (spec.showPosterTitleBelow) {
            Spacer(Modifier.height(5.dp))
            FocusAwareCardTitle(
                text = item.title,
                focusedState = focusedState,
                focusedColor = colors.white,
                unfocusedColor = colors.textSecondary,
                fontSize = 12.sp,
                focusedWeight = FontWeight.Bold,
                unfocusedWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PosterCardOverlays(
    item: UnifiedMediaItem,
    showExpandedLayer: Boolean
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val hasUpcomingBadge = !item.upcomingBadgeLabel.isNullOrBlank() && !showExpandedLayer
    val hasNetflixBadge = !hasUpcomingBadge &&
        !item.netflixBadgeLabel.isNullOrBlank() &&
        spec.preset == UiPreset.NETFLIX &&
        item.boxSetId == null &&
        !showExpandedLayer
    val hasBottomBadge = hasUpcomingBadge || hasNetflixBadge
    if (hasBottomBadge) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .align(Alignment.BottomCenter)
                .background(rememberBottomScrim(colors.deepBlack, 0.78f))
        )
    }

    if (item.boxSetId != null || item.isFolder) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.navBarBackground)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (item.isFolder) AppStrings.current.libraryFolderBadge else AppStrings.current.cardCollection,
                color = colors.white,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        if (item.isTop10 && spec.preset == UiPreset.NETFLIX) {
            Top10CornerRibbon(
                modifier = Modifier.align(Alignment.TopStart)
            )
        }
        AvailabilityBadge(
            item = item,
            compact = true,
            modifier = Modifier
                .align(if (spec.preset == UiPreset.NETFLIX) Alignment.TopEnd else Alignment.TopStart)
                .padding(6.dp)
        )
    }

    if (hasUpcomingBadge) {
        val isHighlight =
            remember(item.upcomingBadgeLabel) { UpcomingDateFormatter.isHighlightBadge(item.upcomingBadgeLabel) }
        val badgeStrings = AppStrings.current
        val badgeText = remember(item.upcomingBadgeLabel, badgeStrings) {
            UpcomingDateFormatter.localizeBadge(item.upcomingBadgeLabel!!, badgeStrings)
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 6.dp, vertical = if (item.watchProgressFraction > 0f) 8.dp else 6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(
                    if (isHighlight) {
                        colors.accent.copy(alpha = 0.92f)
                    } else {
                        colors.navBarBackground
                    }
                )
                .border(
                    1.dp,
                    if (isHighlight) Color.Transparent else colors.badgeBorder,
                    RoundedCornerShape(4.dp)
                )
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = badgeText,
                color = colors.white,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TabularNumbers
            )
        }
    } else if (hasNetflixBadge) {
        NetflixBottomRibbon(
            label = item.netflixBadgeLabel!!,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (item.watchProgressFraction > 0f) 4.dp else 0.dp)
        )
    }

    if (item.watchProgressFraction > 0f) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .align(Alignment.BottomCenter)
                .background(Color(0x66FFFFFF))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(item.watchProgressFraction)
                    .fillMaxHeight()
                    .background(colors.progressFill)
            )
        }
    }
}

/** How much wider than the poster the expanded card gets (136 dp -> ~300 dp, same height). */
private const val EXPANDED_CARD_WIDTH_FACTOR = 2.2f

/** How long focus has to rest on a card before it expands. */
private const val EXPAND_DWELL_MS = 350L
private const val EXPAND_ANIM_MS = 200

/**
 * The expanded poster card's content: the backdrop, and the title's status tag, name and
 * metadata line over a bottom scrim.
 */
@Composable
private fun ExpandedPosterLayer(
    item: UnifiedMediaItem,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    Box(modifier = modifier.background(colors.surface)) {
        CardArtwork(
            url = item.backdropUrl ?: item.posterUrl,
            item = item,
            width = width,
            height = height
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height * 0.62f)
                .align(Alignment.BottomCenter)
                .background(rememberBottomScrim(colors.deepBlack, 0.92f))
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, end = 12.dp, bottom = if (item.watchProgressFraction > 0f) 12.dp else 10.dp)
        ) {
            val tag = remember(item.upcomingBadgeLabel, item.netflixBadgeLabel, item.boxSetId, strings) {
                item.upcomingBadgeLabel?.takeIf { it.isNotBlank() }
                    ?.let { UpcomingDateFormatter.localizeBadge(it, strings) }
                    ?: item.netflixBadgeLabel?.takeIf { it.isNotBlank() && item.boxSetId == null }?.let { label ->
                        when (label) {
                            "Recently Added" -> strings.badgeRecentlyAdded
                            "New Season" -> strings.badgeNewSeason
                            "New Episode" -> strings.badgeNewEpisode
                            else -> label
                        }
                    }
            }
            if (tag != null) {
                Text(
                    text = tag,
                    color = colors.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = item.title,
                color = colors.white,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                lineHeight = 20.sp,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            TitleMetaLine(item = item, fontSize = 11.sp, maxBadges = 0)
        }
    }
}

/** Netflix's signature red top-left "TOP 10" corner ribbon shown on Top 10 titles across regular rows. */
@Composable
fun Top10CornerRibbon(modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(bottomEnd = 4.dp))
            .background(colors.accent)
            .padding(horizontal = 5.dp, vertical = 3.dp)
    ) {
        Text(
            text = "TOP",
            color = colors.white,
            fontSize = 6.5.sp,
            lineHeight = 7.5.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
        Text(
            text = "10",
            color = colors.white,
            fontSize = 10.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            style = TabularNumbers
        )
    }
}

/** Netflix's centered bottom-edge red pill ("Recently Added", "New Season", "New Episode"). */
@Composable
fun NetflixBottomRibbon(
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(colors.accent)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        val strings = AppStrings.current
        Text(
            // The catalog stores these status labels in English.
            text = when (label) {
                "Recently Added" -> strings.badgeRecentlyAdded
                "New Season" -> strings.badgeNewSeason
                "New Episode" -> strings.badgeNewEpisode
                else -> label
            },
            color = colors.white,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Top10PosterCard(
    rank: Int,
    item: UnifiedMediaItem,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onOptionsMenu: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val reduceMotion = LocalAccessibilityPrefs.current.reduceMotion
    val focusRingWidth = focusRing(2.5.dp)
    val cornerRadiusDp = spec.cardCornerRadiusDp.dp
    val corner = remember(spec.cardCornerRadiusDp) { RoundedCornerShape(cornerRadiusDp) }
    val focusedState = remember { mutableStateOf(false) }
    val cardA11yStrings = AppStrings.current
    val stateDesc = remember(item, cardA11yStrings) { cardStateDescription(item, cardA11yStrings) }

    when (spec.top10Style) {
        Top10Style.CORNER_PILL_BADGE -> {
            Column(
                modifier = modifier
                    .width(rankedLandscapeWidth)
                    .tvFocusScale(
                        focusedScale = 1.06f,
                        reduceMotion = reduceMotion,
                        onFocusStateChanged = { isNowFocused ->
                            focusedState.value = isNowFocused
                            if (isNowFocused) onFocus()
                        }
                    )
                    .semantics { stateDesc?.let { stateDescription = it } }
                    .tvClickable(
                        onClick = onClick,
                        onLongClick = onOptionsMenu
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(VIDEO_ASPECT_RATIO)
                        .clip(corner)
                        .background(colors.surface)
                        .tvFocusBorder(
                            focusedState = focusedState,
                            cornerRadius = cornerRadiusDp,
                            focusedWidth = focusRingWidth,
                            focusedColor = colors.focusBorder,
                            unfocusedWidth = 1.dp,
                            unfocusedColor = colors.badgeBorder.copy(alpha = 0.45f)
                        )
                ) {
                    CardArtwork(
                        url = item.backdropUrl ?: item.posterUrl,
                        item = item,
                        width = rankedLandscapeWidth,
                        height = rankedLandscapeWidth / VIDEO_ASPECT_RATIO
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.deepBlack.copy(alpha = 0.82f))
                            .border(1.dp, colors.badgeBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "#$rank",
                            color = colors.white,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            style = TabularNumbers
                        )
                    }
                    AvailabilityBadge(
                        item = item,
                        compact = true,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                FocusAwareCardTitle(
                    text = item.title,
                    focusedState = focusedState,
                    focusedColor = colors.white,
                    unfocusedColor = colors.textPrimary,
                    fontSize = 13.sp,
                    focusedWeight = FontWeight.Bold,
                    unfocusedWeight = FontWeight.SemiBold
                )
            }
        }
        Top10Style.SAPPHIRE_BADGE -> {
            Box(
                modifier = modifier
                    .width(rankedPosterWidth)
                    .aspectRatio(1f / POSTER_HEIGHT_RATIO)
                    .tvFocusScale(
                        focusedScale = 1.06f,
                        reduceMotion = reduceMotion,
                        onFocusStateChanged = { isNowFocused ->
                            focusedState.value = isNowFocused
                            if (isNowFocused) onFocus()
                        }
                    )
                    .semantics { stateDesc?.let { stateDescription = it } }
                    .tvClickable(
                        onClick = onClick,
                        onLongClick = onOptionsMenu
                    )
                    .clip(corner)
                    .background(colors.surface)
                    .tvFocusBorder(
                        focusedState = focusedState,
                        cornerRadius = cornerRadiusDp,
                        focusedWidth = focusRingWidth,
                        focusedColor = colors.focusBorder,
                        unfocusedWidth = 1.dp,
                        unfocusedColor = colors.badgeBorder.copy(alpha = 0.4f)
                    )
            ) {
                CardArtwork(
                    url = item.posterUrl ?: item.backdropUrl,
                    item = item,
                    width = rankedPosterWidth,
                    height = rankedPosterHeight
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.accent.copy(alpha = 0.95f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = AppStrings.current.cardTopRank.format(rank),
                        color = colors.white,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        style = TabularNumbers
                    )
                }
                AvailabilityBadge(
                    item = item,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                )
            }
        }
        Top10Style.OUTLINED_NUMERAL -> {
            val rankText = remember(rank) { rank.toString() }
            // Heavy condensed face (Roboto Condensed Bold ships on every Android TV), so "1"
            // and "8" sit at the same visual weight and "10" fits without shrinking to a smudge.
            val numeralTypeface = remember {
                android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            }
            val strokePaint = remember {
                android.graphics.Paint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    strokeJoin = android.graphics.Paint.Join.ROUND
                    typeface = numeralTypeface
                }
            }
            val fillPaint = remember {
                android.graphics.Paint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.FILL
                    typeface = numeralTypeface
                }
            }
            val glyphBounds = remember { android.graphics.Rect() }
            val focusedStrokeArgb = colors.white.toArgb()
            val idleStrokeArgb = TOP10_NUMERAL_IDLE.toArgb()
            val fillArgb = colors.background.toArgb()
            Box(
                modifier = modifier
                    .width(TOP10_NUMERAL_SLOT + TOP10_POSTER_WIDTH)
                    .height(TOP10_POSTER_HEIGHT)
                    .tvFocusScale(
                        focusedScale = 1.06f,
                        reduceMotion = reduceMotion,
                        onFocusStateChanged = { isNowFocused ->
                            focusedState.value = isNowFocused
                            if (isNowFocused) onFocus()
                        }
                    )
                    .semantics { stateDesc?.let { stateDescription = it } }
                    .tvClickable(
                        onClick = onClick,
                        onLongClick = onOptionsMenu
                    )
            ) {
                // The rank numeral: bottom flush with the poster's bottom edge, right edge tucked
                // TOP10_NUMERAL_TUCK under the poster — the same overlap for every rank, whatever
                // the digit's width. Two-digit ranks are narrowed rather than shrunk.
                Canvas(
                    modifier = Modifier
                        .width(TOP10_NUMERAL_SLOT + TOP10_NUMERAL_TUCK)
                        .fillMaxHeight()
                        .align(Alignment.BottomStart)
                ) {
                    val strokePx = TOP10_NUMERAL_STROKE.toPx()
                    strokePaint.strokeWidth = strokePx
                    // Read focusedState inside draw scope so focus changes never recompose the card.
                    strokePaint.color = if (focusedState.value) focusedStrokeArgb else idleStrokeArgb
                    fillPaint.color = fillArgb
                    val scaleX = if (rankText.length > 1) 0.72f else 1f
                    strokePaint.textScaleX = scaleX
                    fillPaint.textScaleX = scaleX
                    // Digit height ~= 88% of the poster: Roboto's digits are ~0.71 em tall.
                    var textSize = size.height * 0.88f / 0.71f
                    strokePaint.textSize = textSize
                    strokePaint.getTextBounds(rankText, 0, rankText.length, glyphBounds)
                    val maxWidth = size.width - strokePx
                    if (glyphBounds.width() > maxWidth) {
                        textSize *= maxWidth / glyphBounds.width()
                        strokePaint.textSize = textSize
                        strokePaint.getTextBounds(rankText, 0, rankText.length, glyphBounds)
                    }
                    fillPaint.textSize = textSize
                    val x = size.width - glyphBounds.right - strokePx / 2f
                    val y = size.height - glyphBounds.bottom - strokePx / 2f
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText(rankText, x, y, fillPaint)
                        canvas.nativeCanvas.drawText(rankText, x, y, strokePaint)
                    }
                }

                // Poster over the right side of the numeral
                Box(
                    modifier = Modifier
                        .width(TOP10_POSTER_WIDTH)
                        .fillMaxHeight()
                        .align(Alignment.CenterEnd)
                        .clip(corner)
                        .background(colors.surface)
                        .tvFocusBorder(
                            focusedState = focusedState,
                            cornerRadius = cornerRadiusDp,
                            focusedWidth = focusRingWidth,
                            focusedColor = colors.focusBorder,
                            unfocusedWidth = 1.dp,
                            unfocusedColor = Color(0x22FFFFFF)
                        )
                ) {
                    CardArtwork(
                        url = item.posterUrl ?: item.backdropUrl,
                        item = item,
                        width = TOP10_POSTER_WIDTH,
                        height = TOP10_POSTER_HEIGHT
                    )
                    AvailabilityBadge(
                        item = item,
                        compact = true,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    )
                    if (!item.netflixBadgeLabel.isNullOrBlank()) {
                        NetflixBottomRibbon(
                            label = item.netflixBadgeLabel,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }
}

internal val TOP10_POSTER_WIDTH = 128.dp
internal val TOP10_POSTER_HEIGHT = 192.dp

/** Visible width left of the poster for the numeral. */
private val TOP10_NUMERAL_SLOT = 76.dp

/** How far the numeral runs under the poster's left edge. */
private val TOP10_NUMERAL_TUCK = 22.dp
private val TOP10_NUMERAL_STROKE = 3.dp
private val TOP10_NUMERAL_IDLE = Color(0xFFD0D0D0)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingCard(
    item: UnifiedMediaItem,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onOptionsMenu: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val reduceMotion = LocalAccessibilityPrefs.current.reduceMotion
    val focusRingWidth = focusRing(2.5.dp)
    val cornerRadiusDp = spec.cardCornerRadiusDp.dp
    val corner = remember(spec.cardCornerRadiusDp) { RoundedCornerShape(cornerRadiusDp) }
    val cardWidth = continueWatchingWidth(spec.preset)
    val focusedState = remember { mutableStateOf(false) }
    val cardA11yStrings = AppStrings.current
    val stateDesc = remember(item, cardA11yStrings) { cardStateDescription(item, cardA11yStrings) }

    Column(
        modifier = modifier
            .width(cardWidth)
            .tvFocusScale(
                focusedScale = 1.06f,
                reduceMotion = reduceMotion,
                onFocusStateChanged = { isNowFocused ->
                    focusedState.value = isNowFocused
                    if (isNowFocused) onFocus()
                }
            )
            .semantics { stateDesc?.let { stateDescription = it } }
            .tvClickable(
                onClick = onClick,
                onLongClick = onOptionsMenu
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(VIDEO_ASPECT_RATIO)
                .clip(corner)
                .background(colors.surface)
                .tvFocusBorder(
                    focusedState = focusedState,
                    cornerRadius = cornerRadiusDp,
                    focusedWidth = focusRingWidth,
                    focusedColor = colors.focusBorder,
                    unfocusedWidth = 1.dp,
                    unfocusedColor = Color(0x22FFFFFF)
                )
        ) {
            CardArtwork(
                url = item.backdropUrl ?: item.posterUrl,
                item = item,
                width = cardWidth,
                height = cardWidth * 9f / 16f
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(rememberBottomScrim(colors.deepBlack, 0.85f))
            )

            if (onOptionsMenu != null) {
                FocusHoldOkPill(
                    focusedState = focusedState,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }

            // Progress bar (shown for in-progress titles; omitted for unstarted Next Up episodes)
            if (item.resumePositionTicks > 0L || !item.isNextUp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color(0x55FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(item.watchProgressFraction.coerceAtLeast(0.05f))
                            .fillMaxHeight()
                            .background(colors.progressFill)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        FocusAwareCardTitle(
            text = item.seriesName?.takeIf { it.isNotBlank() && !item.episodeLabel.isNullOrBlank() } ?: item.title,
            focusedState = focusedState,
            focusedColor = colors.white,
            unfocusedColor = colors.textPrimary,
            fontSize = 13.sp,
            focusedWeight = FontWeight.SemiBold,
            unfocusedWeight = FontWeight.SemiBold
        )
        // "S2 E5 · Up Next" for Next Up episodes, or "S2 E4 · 32m left" for in-progress titles.
        val strings = AppStrings.current
        val subtitle =
            remember(item.episodeLabel, item.runtimeTicks, item.resumePositionTicks, item.isNextUp, strings) {
                val statusPart = if (item.isNextUp && item.resumePositionTicks <= 0L) {
                    strings.cardUpNext
                } else {
                    formatTimeLeft(item.runtimeTicks, item.resumePositionTicks)?.let { strings.cardTimeLeft.format(it) }
                }
                listOfNotNull(
                    item.episodeLabel?.takeIf { it.isNotBlank() }?.let(::normalizeEpisodeCode),
                    statusPart
                ).joinToString(" · ")
            }
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                color = if (item.isNextUp && item.resumePositionTicks <= 0L) colors.accent else colors.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TabularNumbers
            )
        }
    }
}

/**
 * What a screen reader says about a card besides its title: time left, watched, in My List.
 * The card's click target merges its texts, so the title is read from the card itself.
 */
internal fun cardStateDescription(item: UnifiedMediaItem, strings: com.seerflix.tv.core.i18n.UiStrings): String? =
    listOfNotNull(
        item.episodeLabel,
        if (!item.isWatched && item.resumePositionTicks > 0L) {
            formatTimeLeft(item.runtimeTicks, item.resumePositionTicks)?.let { strings.cardTimeLeft.format(it) }
        } else {
            null
        },
        strings.libraryFilterWatched.takeIf { item.isWatched },
        strings.navMyList.takeIf { item.isInMyList }
    ).joinToString(", ").ifBlank { null }
