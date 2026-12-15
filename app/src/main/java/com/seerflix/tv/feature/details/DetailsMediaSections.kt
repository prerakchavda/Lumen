package com.seerflix.tv.feature.details

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CastMember
import com.seerflix.tv.core.model.DownloadProgressInfo
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.ExtrasItem
import com.seerflix.tv.core.model.MediaSourceOption
import com.seerflix.tv.core.model.RelatedVideoItem
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.VIDEO_ASPECT_RATIO
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import kotlinx.coroutines.delay

// Sections below take only their own slice of the item. DetailsViewModel reuses unchanged list
// instances across refreshes, so a 15s poll tick that only moves a download bar skips these.

@Composable
internal fun MediaVersionsSection(
    versions: List<MediaSourceOption>,
    selectedId: String?,
    onSelectMediaSource: (String) -> Unit
) {
    val colors = SeerflixTokens.colors
    Column(modifier = Modifier.padding(horizontal = 48.dp, vertical = 10.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(versions, key = { it.id }) { src ->
                SeasonTabChip(
                    label = src.displayLabel,
                    isSelected = src.id == selectedId,
                    isAvailable = true,
                    onClick = { onSelectMediaSource(src.id) }
                )
            }
        }
    }
}

@Composable
internal fun ExtrasSection(
    extras: List<ExtrasItem>,
    fallbackBackdropUrl: String?,
    onPlayItem: (String, String?) -> Unit
) {
    val colors = SeerflixTokens.colors
    Column(modifier = Modifier.padding(top = 10.dp)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(extras, key = { it.id }) { extra ->
                ExtrasFeatureCard(
                    extra = extra,
                    fallbackBackdropUrl = fallbackBackdropUrl,
                    onClick = { onPlayItem(extra.id, null) }
                )
            }
        }
    }
}

@Composable
internal fun RelatedVideosSection(
    videos: List<RelatedVideoItem>,
    fallbackBackdropUrl: String?,
    onPlayTrailer: (title: String, youtubeKey: String?, localTrailerId: String?) -> Unit
) {
    val colors = SeerflixTokens.colors
    Column(modifier = Modifier.padding(top = 10.dp)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(
                videos,
                key = { idx, v -> "video_${idx}_${v.youtubeKey}_${v.localTrailerItemId}" }
            ) { _, video ->
                RelatedVideoCard(
                    video = video,
                    fallbackBackdropUrl = fallbackBackdropUrl,
                    onClick = {
                        onPlayTrailer(video.title, video.youtubeKey, video.localTrailerItemId)
                    }
                )
            }
        }
    }
}

@Composable
internal fun CastSection(
    cast: List<CastMember>,
    onSearchPerson: (name: String, personId: Int?, jellyfinPersonId: String?) -> Unit
) {
    val colors = SeerflixTokens.colors
    Column(modifier = Modifier.padding(top = 10.dp)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // TMDB can list the same actor/role twice; name+role alone isn't unique.
            itemsIndexed(cast, key = { idx, m -> "cast_${idx}_${m.name}" }) { _, member ->
                var castFocused by remember { mutableStateOf(false) }
                Column(
                    modifier = Modifier
                        .width(108.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (castFocused) colors.surfaceElevated else Color.Transparent)
                        .then(
                            if (castFocused) {
                                Modifier.border(
                                    focusRing(2.dp),
                                    colors.focusBorder,
                                    RoundedCornerShape(8.dp)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .onFocusChanged { castFocused = it.isFocused }
                        .clickable { onSearchPerson(member.name, member.personId, member.jellyfinPersonId) }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    com.seerflix.tv.ui.components.SizedAsyncImage(
                        url = member.imageUrl,
                        contentDescription = member.name,
                        width = 84.dp,
                        height = 84.dp,
                        maxRequestWidthPx = 240,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(42.dp))
                            .background(colors.surfaceElevated)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = member.name,
                        color = if (castFocused) colors.white else colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (member.role.isNotBlank()) {
                        Text(
                            text = member.role,
                            color = colors.textMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// ---- Static skeletons (no shimmer: a continuously animating placeholder costs frames on a stick) ----

internal val EPISODE_SKELETON_KEYS = listOf("eps_skeleton_0", "eps_skeleton_1", "eps_skeleton_2")

@Composable
internal fun SkeletonBlock(
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 6.dp
) {
    Box(
        modifier = modifier
            .size(width, height)
            .clip(RoundedCornerShape(corner))
            .background(SeerflixTokens.colors.surfaceElevated.copy(alpha = 0.75f))
    )
}

/** Placeholder for action buttons whose state isn't known yet (non-focusable on purpose). */
@Composable
internal fun SkeletonPill(width: Dp) {
    SkeletonBlock(width = width, height = 40.dp, corner = SeerflixTokens.spec.buttonCornerRadiusDp.dp)
}

/** Full-page placeholder used only when there is no seed to show. */
@Composable
internal fun DetailsLoadingSkeleton() {
    // The seed usually lands within a frame or two (profile read); don't flash gray blocks first.
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(150L)
        visible = true
    }
    if (!visible) return
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp)
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 48.dp, end = 160.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBlock(96.dp, 20.dp, corner = 4.dp)
                    SkeletonBlock(96.dp, 20.dp, corner = 4.dp)
                }
                SkeletonBlock(360.dp, 44.dp)
                SkeletonBlock(240.dp, 16.dp)
                SkeletonBlock(520.dp, 14.dp)
                SkeletonBlock(460.dp, 14.dp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SkeletonPill(120.dp)
                    SkeletonPill(150.dp)
                    SkeletonPill(120.dp)
                }
            }
        }
    }
}

/** Below-the-header placeholder while the seed is showing. */
@Composable
internal fun DetailsSectionsSkeleton(isSeries: Boolean) {
    Column(
        modifier = Modifier.padding(horizontal = 48.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SkeletonBlock(180.dp, 20.dp)
        if (isSeries) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(4) { SkeletonPill(96.dp) }
            }
            EpisodeRowSkeleton()
            EpisodeRowSkeleton()
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(7) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.width(108.dp).padding(6.dp)
                    ) {
                        SkeletonBlock(84.dp, 84.dp, corner = 42.dp)
                        SkeletonBlock(72.dp, 10.dp, corner = 3.dp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun EpisodeRowSkeleton(modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    val corner = RoundedCornerShape(SeerflixTokens.spec.cardCornerRadiusDp.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(corner)
            .background(colors.surface)
            .padding(12.dp)
    ) {
        Spacer(Modifier.width(36.dp))
        SkeletonBlock(168.dp, 94.dp)
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBlock(220.dp, 16.dp)
            SkeletonBlock(420.dp, 12.dp)
            SkeletonBlock(360.dp, 12.dp)
        }
    }
}

@Composable
private fun RelatedVideoCard(
    video: RelatedVideoItem,
    fallbackBackdropUrl: String?,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = remember(spec.cardCornerRadiusDp) { RoundedCornerShape(spec.cardCornerRadiusDp.dp) }
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .width(220.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(VIDEO_ASPECT_RATIO)
                .clip(corner)
                .background(colors.surfaceElevated)
                .then(
                    if (focused) {
                        Modifier.border(focusRing(2.5.dp), colors.focusBorder, corner)
                    } else {
                        Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.45f), corner)
                    }
                )
        ) {
            com.seerflix.tv.ui.components.SizedAsyncImage(
                url = video.thumbnailUrl ?: fallbackBackdropUrl,
                contentDescription = video.title,
                width = 220.dp,
                height = 124.dp,
                maxRequestWidthPx = 480,
                modifier = Modifier.fillMaxSize()
            )
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = AppStrings.current.detailsPlayTrailer,
                tint = colors.white,
                modifier = Modifier
                    .size(36.dp)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.deepBlack.copy(alpha = 0.72f))
                    .padding(6.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.deepBlack.copy(alpha = 0.78f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(video.type, color = colors.white, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = video.title,
            color = if (focused) colors.white else colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExtrasFeatureCard(
    extra: ExtrasItem,
    fallbackBackdropUrl: String?,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = remember(spec.cardCornerRadiusDp) { RoundedCornerShape(spec.cardCornerRadiusDp.dp) }
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .width(220.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(VIDEO_ASPECT_RATIO)
                .clip(corner)
                .background(colors.surfaceElevated)
                .then(
                    if (focused) {
                        Modifier.border(focusRing(2.5.dp), colors.focusBorder, corner)
                    } else {
                        Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.45f), corner)
                    }
                )
        ) {
            com.seerflix.tv.ui.components.SizedAsyncImage(
                url = extra.thumbnailUrl ?: fallbackBackdropUrl,
                contentDescription = extra.name,
                width = 220.dp,
                height = 124.dp,
                maxRequestWidthPx = 480,
                modifier = Modifier.fillMaxSize()
            )
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = AppStrings.current.detailsPlayExtra,
                tint = colors.white,
                modifier = Modifier
                    .size(36.dp)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.deepBlack.copy(alpha = 0.72f))
                    .padding(6.dp)
            )
            extra.extraType?.takeIf { it.isNotBlank() }?.let { et ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.deepBlack.copy(alpha = 0.78f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(et, color = colors.white, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = extra.name,
            color = if (focused) colors.white else colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        extra.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
            Text(AppStrings.current.commonMinutesShort.format(mins), color = colors.textMuted, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun ReleaseStatusPill(
    icon: ImageVector,
    label: String,
    accentColor: Color
) {
    val colors = SeerflixTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(colors.surface.copy(alpha = 0.85f))
            .border(1.dp, accentColor.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(13.dp))
        Text(text = label, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun TierPill(tierName: String, status: AvailabilityTier, item: UnifiedMediaItem) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val upcomingTint = Color(0xFFB39DDB)
    val (label, color) = when (status) {
        AvailabilityTier.AVAILABLE -> strings.detailsTierAvailable.format(tierName) to colors.matchGreen
        AvailabilityTier.PARTIALLY_AVAILABLE -> strings.detailsTierPartial.format(tierName) to colors.pendingAmber
        AvailabilityTier.PROCESSING -> when {
            item.isUnreleased() -> {
                val dateLabel = com.seerflix.tv.core.data.UpcomingDateFormatter.formatReleaseDateLabel(
                    item.releaseDate,
                    strings
                )
                val text = if (dateLabel != null) {
                    "${strings.commonRequested} · ${strings.statusReleasesDate.format(dateLabel)}"
                } else {
                    strings.statusRequestedWaitingRelease
                }
                text to upcomingTint
            }
            item.isTheatricalOnly -> strings.statusRequestedWaitingStreaming to upcomingTint
            else -> strings.detailsTierSearching.format(tierName) to colors.downloadingBlue
        }
        AvailabilityTier.PENDING -> {
            if (item.isUnreleased()) {
                val dateLabel = com.seerflix.tv.core.data.UpcomingDateFormatter.formatReleaseDateLabel(
                    item.releaseDate,
                    strings
                )
                val text = if (dateLabel != null) {
                    "${strings.commonRequested} · ${strings.statusReleasesDate.format(dateLabel)}"
                } else {
                    strings.statusRequestedWaitingRelease
                }
                text to upcomingTint
            } else {
                strings.detailsTierRequested.format(tierName) to colors.pendingAmber
            }
        }
        else -> strings.detailsTierNotInLibrary.format(tierName) to colors.textMuted
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(colors.surface.copy(alpha = 0.78f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text = label, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun DownloadProgressCard(dl: DownloadProgressInfo) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)
    val remainingText = remember(dl.sizeLeftBytes, dl.sizeBytes) {
        if (dl.sizeBytes > 0L && dl.sizeLeftBytes > 0L) {
            val gb = dl.sizeLeftBytes / (1024.0 * 1024.0 * 1024.0)
            if (gb >= 1.0) {
                String.format(java.util.Locale.US, "%.1f GB left", gb)
            } else {
                val mb = (dl.sizeLeftBytes / (1024L * 1024L)).coerceAtLeast(1L)
                "$mb MB left"
            }
        } else {
            null
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth(0.7f)
            .clip(corner)
            .background(colors.surface.copy(alpha = 0.88f))
            .border(1.dp, colors.downloadingBlue.copy(alpha = 0.6f), corner)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = dl.label,
                color = colors.white,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            remainingText?.let {
                Text(
                    text = it,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0x44FFFFFF))
        ) {
            val frac = if (dl.sizeBytes > 0L) (dl.percentage / 100f).coerceIn(0.02f, 1f) else 0.35f
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac)
                    .fillMaxHeight()
                    .background(colors.progressFill)
            )
        }
    }
}

@Composable
internal fun SeasonTabChip(
    label: String,
    isSelected: Boolean,
    isAvailable: Boolean,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(corner)
            .background(
                when {
                    isSelected -> colors.white
                    focused -> colors.surfaceElevated
                    else -> colors.surface
                }
            )
            .then(
                if (focused) {
                    Modifier.border(2.dp, colors.accent, corner)
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (isSelected) colors.deepBlack else colors.white,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        if (isAvailable) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = if (isSelected) colors.deepBlack else colors.matchGreen,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EpisodeRowCard(
    episode: EpisodeSummary,
    seasonStatus: AvailabilityTier = AvailabilityTier.UNKNOWN,
    canRequest: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val corner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(corner)
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(
                if (focused) {
                    Modifier.border(focusRing(2.dp), colors.focusBorder, corner)
                } else {
                    Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.4f), corner)
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(12.dp)
    ) {
        Text(
            text = "${episode.episodeNumber}",
            color = colors.textSecondary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(36.dp)
        )

        Box(
            modifier = Modifier
                .width(168.dp)
                .aspectRatio(VIDEO_ASPECT_RATIO)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surfaceElevated)
        ) {
            com.seerflix.tv.ui.components.SizedAsyncImage(
                url = episode.stillUrl,
                contentDescription = episode.name,
                width = 168.dp,
                height = 95.dp,
                maxRequestWidthPx = 480,
                modifier = Modifier.fillMaxSize()
            )
            if (episode.isAvailableInJellyfin) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = strings.actionPlay,
                    tint = colors.white,
                    modifier = Modifier
                        .size(34.dp)
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(17.dp))
                        .background(colors.deepBlack.copy(alpha = 0.65f))
                        .padding(4.dp)
                )
            }
            if (episode.isWatched) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = strings.actionMarkWatched,
                    tint = colors.matchGreen,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.deepBlack.copy(alpha = 0.8f))
                        .padding(3.dp)
                )
            }
            if (episode.progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color(0x66FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(episode.progressFraction)
                            .fillMaxHeight()
                            .background(colors.progressFill)
                    )
                }
            }
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = episode.name,
                    color = colors.white,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (episode.runtimeMinutes > 0) {
                    Text(
                        text = strings.commonMinutesShort.format(episode.runtimeMinutes),
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
                if (!episode.isAvailableInJellyfin) {
                    val upcomingTint = Color(0xFFB39DDB)
                    val (badgeText, badgeColor) = when {
                        episode.isUnreleased() -> {
                            val dateLabel = com.seerflix.tv.core.data.UpcomingDateFormatter.formatReleaseDateLabel(
                                episode.airDate,
                                strings,
                                isEpisode = true
                            )
                            val label = if (dateLabel != null) {
                                strings.statusAirsDate.format(dateLabel)
                            } else {
                                strings.statusNotReleasedYet
                            }
                            label to upcomingTint
                        }
                        episode.airDate.isNullOrBlank() -> strings.statusComingSoon to upcomingTint
                        seasonStatus == AvailabilityTier.PROCESSING ->
                            strings.statusSearchingForDownload to colors.downloadingBlue
                        seasonStatus == AvailabilityTier.PENDING -> strings.commonRequested to colors.pendingAmber
                        else -> strings.detailsNotOnServer to colors.pendingAmber
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(badgeColor.copy(alpha = 0.16f))
                            .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(badgeText, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    if (focused && canRequest && !seasonStatus.isRequestedOrDownloading) {
                        Text(
                            text = strings.detailsEpisodePressToRequest,
                            color = colors.textMuted,
                            fontSize = 11.sp
                        )
                    }
                } else if (focused && onLongClick != null) {
                    Text(
                        text = strings.cardHoldOk,
                        color = colors.textMuted,
                        fontSize = 11.sp
                    )
                }
            }
            if (episode.overview.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = episode.overview,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
