package com.seerflix.tv.feature.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.seerflix.tv.core.iptv.IptvEpisode
import com.seerflix.tv.core.iptv.IptvMovieDetail
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.IptvSeriesDetail
import com.seerflix.tv.core.iptv.orderedEpisodes
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.VIDEO_ASPECT_RATIO
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

@Composable
internal fun MovieDetailDialog(
    detail: IptvMovieDetail,
    loading: Boolean,
    resume: IptvResumeEntry?,
    isFavorite: Boolean,
    onPlay: (resume: Boolean) -> Unit,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val playFocus = remember { FocusRequester() }
    val genres = remember(detail.genre) {
        detail.genre
            ?.split(',', '/', '|')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.take(3)
            .orEmpty()
    }
    FullScreenDialog(onDismiss) {
        LaunchedEffect(Unit) {
            delay(FOCUS_SETTLE_MS)
            runCatching { playFocus.requestFocus() }
        }
        Backdrop(detail.backdropUrl ?: detail.movie.posterUrl)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 56.dp, vertical = 40.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(214.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TiviPalette.cardSurface)
                    .border(1.dp, TiviPalette.hairlineStrong, RoundedCornerShape(12.dp))
            ) {
                Icon(
                    Icons.Filled.Movie,
                    contentDescription = null,
                    tint = TiviPalette.textMuted,
                    modifier = Modifier.size(44.dp)
                )
                detail.movie.posterUrl?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = detail.movie.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(34.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    detail.movie.name,
                    color = TiviPalette.textPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 38.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    detail.movie.rating?.let {
                        TechBadge(
                            text = "★ %.1f".format(it),
                            background = TiviPalette.gold.copy(alpha = 0.16f),
                            textColor = TiviPalette.gold,
                            borderColor = TiviPalette.gold.copy(alpha = 0.45f)
                        )
                    }
                    detail.releaseDate?.take(4)?.takeIf { it.isNotBlank() }?.let {
                        TechBadge(text = it, background = TiviPalette.cardElevated, textColor = TiviPalette.textPrimary)
                    }
                    detail.durationSec?.takeIf { it > 0L }?.let {
                        TechBadge(
                            text = formatDuration(it * MS_PER_SECOND),
                            background = TiviPalette.cardElevated,
                            textColor = TiviPalette.textPrimary
                        )
                    }
                    detail.movie.containerExtension.takeIf { it.isNotBlank() }?.uppercase()?.let {
                        TechBadge(
                            text = it,
                            background = colors.accent.copy(alpha = 0.16f),
                            textColor = colors.accent,
                            borderColor = colors.accent.copy(alpha = 0.4f)
                        )
                    }
                    genres.forEach { g ->
                        TechBadge(text = g, background = TiviPalette.panelGlass, textColor = TiviPalette.textSecondary)
                    }
                }
                if (resume != null && resume.progress > 0f) {
                    Spacer(Modifier.height(14.dp))
                    val remMs = (resume.durationMs - resume.positionMs).coerceAtLeast(0L)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TiviPalette.panelGlass)
                            .border(1.dp, TiviPalette.hairline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                S.iptvResumeAt.format(formatDuration(resume.positionMs)),
                                color = TiviPalette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (remMs > 0L) {
                                Text(
                                    "${formatDuration(remMs)} left",
                                    color = TiviPalette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        ProgressBar(
                            resume.progress,
                            Modifier.fillMaxWidth(),
                            track = Color.White.copy(alpha = 0.14f),
                            height = 4.dp
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (resume != null) {
                        ActionButton(
                            S.iptvResumeAt.format(formatDuration(resume.positionMs)),
                            primary = true,
                            icon = Icons.Filled.PlayArrow,
                            modifier = Modifier.focusRequester(playFocus)
                        ) { onPlay(true) }
                        ActionButton(
                            S.iptvPlayFromStart,
                            primary = false,
                            icon = Icons.Filled.Replay
                        ) { onPlay(false) }
                    } else {
                        ActionButton(
                            S.iptvPlay,
                            primary = true,
                            icon = Icons.Filled.PlayArrow,
                            modifier = Modifier.focusRequester(playFocus)
                        ) { onPlay(false) }
                    }
                    ActionButton(
                        if (isFavorite) S.iptvRemoveFavorite else S.iptvAddFavorite,
                        primary = false,
                        icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        onClick = onToggleFavorite
                    )
                }
                Spacer(Modifier.height(18.dp))
                if (loading) {
                    Text(S.iptvLoadingDetails, color = TiviPalette.textMuted, fontSize = 13.sp)
                }
                val hasBody = !detail.plot.isNullOrBlank() || !detail.director.isNullOrBlank() ||
                    !detail.cast.isNullOrBlank()
                if (hasBody) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(TiviPalette.panelGlass)
                            .border(1.dp, TiviPalette.hairline, RoundedCornerShape(12.dp))
                            .padding(18.dp)
                    ) {
                        detail.plot?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = TiviPalette.textPrimary, fontSize = 15.sp, lineHeight = 22.sp)
                        }
                        if (!detail.director.isNullOrBlank() || !detail.cast.isNullOrBlank()) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
                        }
                        detail.director?.takeIf { it.isNotBlank() }?.let {
                            Text(S.iptvDirector.format(it), color = TiviPalette.textSecondary, fontSize = 13.sp)
                        }
                        detail.cast?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                S.iptvCast.format(it),
                                color = TiviPalette.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SeriesDetailDialog(
    detail: IptvSeriesDetail,
    loading: Boolean,
    selectedSeason: Int?,
    resumeByKey: Map<String, IptvResumeEntry>,
    history: List<IptvResumeEntry>,
    onSetWatched: (IptvEpisode, Boolean) -> Unit,
    isFavorite: Boolean,
    onSelectSeason: (Int) -> Unit,
    onPlayEpisode: (IptvEpisode) -> Unit,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val firstFocus = remember { FocusRequester() }
    val episodes = selectedSeason?.let { detail.episodesBySeason[it] }.orEmpty()
    val watchedIds = remember(history, detail.series.seriesId) {
        history.filter { it.seriesId == detail.series.seriesId }.map { it.id }.toSet()
    }
    val ordered = remember(detail) { detail.orderedEpisodes() }
    // Next up: the episode after the last one watched, else the in-progress one, else the first.
    val lastWatched = resumeByKey.values.filter { it.seriesId == detail.series.seriesId }.maxByOrNull { it.updatedAtMs }
    val genres = remember(detail.series.genre) {
        detail.series.genre
            ?.split(',', '/', '|')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.take(3)
            .orEmpty()
    }
    FullScreenDialog(onDismiss) {
        LaunchedEffect(loading) {
            delay(FOCUS_SETTLE_MS)
            runCatching { firstFocus.requestFocus() }
        }
        Backdrop(detail.series.backdropUrl ?: detail.series.coverUrl)
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 32.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                if (detail.series.coverUrl != null) {
                    Box(
                        modifier = Modifier
                            .width(112.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TiviPalette.cardSurface)
                            .border(1.dp, TiviPalette.hairlineStrong, RoundedCornerShape(10.dp))
                    ) {
                        AsyncImage(
                            model = detail.series.coverUrl,
                            contentDescription = detail.series.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.width(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        detail.series.name,
                        color = TiviPalette.textPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (ordered.isNotEmpty()) {
                            val count = ordered.count { it.id in watchedIds }
                            TechBadge(
                                text = "✓ $count / ${ordered.size} · ${count * 100 / ordered.size}%",
                                background = TiviPalette.cardElevated,
                                textColor = TiviPalette.textPrimary
                            )
                        }
                        detail.series.rating?.let {
                            TechBadge(
                                text = "★ %.1f".format(it),
                                background = TiviPalette.gold.copy(alpha = 0.16f),
                                textColor = TiviPalette.gold,
                                borderColor = TiviPalette.gold.copy(alpha = 0.45f)
                            )
                        }
                        detail.series.releaseDate?.take(4)?.takeIf { it.isNotBlank() }?.let {
                            TechBadge(
                                text = it,
                                background = TiviPalette.cardElevated,
                                textColor = TiviPalette.textPrimary
                            )
                        }
                        detail.seasons.size.takeIf { it > 0 }?.let { count ->
                            TechBadge(
                                text = if (count == 1) S.iptvOneSeason else S.iptvSeasons.format(count),
                                background = colors.accent.copy(alpha = 0.16f),
                                textColor = colors.accent,
                                borderColor = colors.accent.copy(alpha = 0.4f)
                            )
                        }
                        genres.forEach { g ->
                            TechBadge(
                                text = g,
                                background = TiviPalette.panelGlass,
                                textColor = TiviPalette.textSecondary
                            )
                        }
                    }
                    detail.series.plot?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            it,
                            color = TiviPalette.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 820.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val continueEp =
                            lastWatched?.let { lw ->
                                detail.episodesBySeason.values.flatten().firstOrNull { it.id == lw.id }
                            }
                                ?: ordered.firstOrNull { it.id !in watchedIds } ?: ordered.firstOrNull()
                        if (continueEp != null) {
                            ActionButton(
                                if (lastWatched != null) {
                                    S.iptvContinueEpisode.format(
                                        continueEp.season,
                                        continueEp.episodeNumber
                                    )
                                } else {
                                    S.iptvPlayEpisode.format(continueEp.season, continueEp.episodeNumber)
                                },
                                primary = true,
                                icon = Icons.Filled.PlayArrow,
                                modifier = Modifier.focusRequester(firstFocus)
                            ) { onPlayEpisode(continueEp) }
                        }
                        ActionButton(
                            if (isFavorite) S.iptvRemoveFavorite else S.iptvAddFavorite,
                            primary = false,
                            icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                            modifier = if (continueEp == null) Modifier.focusRequester(firstFocus) else Modifier,
                            onClick = onToggleFavorite
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
            Spacer(Modifier.height(12.dp))
            if (loading) {
                Text(S.iptvLoadingEpisodes, color = TiviPalette.textMuted, fontSize = 13.sp)
                return@Column
            }
            if (detail.seasons.isEmpty()) {
                Text(S.iptvNoEpisodes, color = TiviPalette.textMuted, fontSize = 14.sp)
                return@Column
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).focusGroup()
                ) {
                    items(detail.seasons) { season ->
                        Pill(
                            label = S.iptvSeason.format(season),
                            selected = season == selectedSeason,
                            onClick = { onSelectSeason(season) }
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                TechBadge(
                    text = "${episodes.size} ep",
                    background = TiviPalette.panelGlass,
                    textColor = TiviPalette.textSecondary
                )
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier.fillMaxSize().focusGroup(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(episodes, key = { it.id }) { ep ->
                    val resume = resumeByKey["series:${ep.id}"]
                    EpisodeGlassRow(
                        watched = ep.id in watchedIds,
                        onToggle = { onSetWatched(ep, ep.id !in watchedIds) },
                        episode = ep,
                        resume = resume,
                        fallbackBackdrop = detail.series.backdropUrl ?: detail.series.coverUrl,
                        onClick = { onPlayEpisode(ep) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeGlassRow(
    watched: Boolean,
    onToggle: () -> Unit,
    episode: IptvEpisode,
    resume: IptvResumeEntry?,
    fallbackBackdrop: String?,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val thumbShape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) TiviPalette.rowFocused else TiviPalette.panelGlass)
            .border(
                width = if (focused) 1.5.dp else 1.dp,
                color = if (focused) colors.accent else TiviPalette.hairline,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick, onLongClick = onToggle)
            .padding(10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(164.dp)
                .aspectRatio(VIDEO_ASPECT_RATIO)
                .clip(thumbShape)
                .background(TiviPalette.cardSurface)
                .border(1.dp, if (focused) colors.accent.copy(alpha = 0.6f) else TiviPalette.hairline, thumbShape)
        ) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = TiviPalette.textMuted,
                modifier = Modifier.size(28.dp)
            )
            val thumb = episode.imageUrl ?: fallbackBackdrop
            if (thumb != null) {
                AsyncImage(
                    model = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Text(
                text = (if (watched) "✓ " else "") + "E%02d".format(episode.episodeNumber),
                color = TiviPalette.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(TiviPalette.epgOverlayBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
            if (focused) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.9f))
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = TiviPalette.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (resume != null && resume.progress > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                        .padding(horizontal = 5.dp, vertical = 5.dp)
                ) {
                    ProgressBar(
                        resume.progress,
                        Modifier.fillMaxWidth(),
                        track = Color.White.copy(alpha = 0.22f),
                        height = 3.5.dp
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${episode.episodeNumber}. ${episode.title}",
                    color = TiviPalette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                episode.durationSec?.takeIf { it > 0L }?.let {
                    TechBadge(
                        text = formatDuration(it * MS_PER_SECOND),
                        background = if (focused) colors.accent.copy(alpha = 0.2f) else TiviPalette.cardElevated,
                        textColor = if (focused) TiviPalette.textPrimary else TiviPalette.textSecondary,
                        borderColor = if (focused) colors.accent.copy(alpha = 0.45f) else TiviPalette.hairline
                    )
                }
                if (resume != null && resume.progress > 0f) {
                    val remMs = (resume.durationMs - resume.positionMs).coerceAtLeast(0L)
                    if (remMs > 0L) {
                        Text(
                            text = "${formatDuration(remMs)} left",
                            color = colors.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            episode.plot?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    color = TiviPalette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ---- Account / sign-in ---------------------------------------------------------------------------------
