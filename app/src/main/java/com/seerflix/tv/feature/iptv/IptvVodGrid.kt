package com.seerflix.tv.feature.iptv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
internal fun MovieGrid(state: IptvUiState, viewModel: IptvViewModel, firstResult: FocusRequester) {
    if (state.movies.isEmpty()) {
        EmptyBox(
            when (state.selectedCategoryId) {
                IptvVirtualCategory.CONTINUE -> S.iptvEmptyContinueMovies
                IptvVirtualCategory.FAVORITES -> S.iptvEmptyFavMovies
                else -> if (state.query.isNotBlank()) {
                    S.iptvNoMoviesMatch.format(
                        state.query.trim()
                    )
                } else {
                    S.iptvNoMoviesInCategory
                }
            }
        )
        return
    }
    val fallbackPosters by viewModel.fallbackPosters.collectAsStateWithLifecycle()
    var focusedMovieId by remember(state.itemsKey) { mutableStateOf<Long?>(null) }
    val focusedMovie = remember(state.movies, focusedMovieId) {
        state.movies.firstOrNull { it.streamId == focusedMovieId } ?: state.movies.firstOrNull()
    }
    val focusedResume = focusedMovie?.let { state.resumeByKey["movies:${it.streamId}"] }
    val focusedFav = focusedMovie?.let {
        IptvRepository.favoriteKey(IptvSection.MOVIES, it.streamId) in state.favorites
    } == true

    Column(modifier = Modifier.fillMaxSize()) {
        if (focusedMovie != null) {
            val heroPoster = focusedMovie.posterUrl ?: fallbackPosters["movie:${focusedMovie.streamId}"]
            val addedDate = remember(focusedMovie.addedEpochSec) {
                focusedMovie.addedEpochSec?.takeIf { it > 0L }?.let {
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it * MS_PER_SECOND))
                }
            }
            val remainingText = focusedResume?.let {
                val remMs = (it.durationMs - it.positionMs).coerceAtLeast(0L)
                if (remMs > 0L) formatDuration(remMs) else null
            }
            VodSpotlightHero(
                title = focusedMovie.name,
                posterUrl = heroPoster,
                backdropUrl = heroPoster,
                placeholderIcon = Icons.Filled.Movie,
                rating = focusedMovie.rating,
                badges = buildList {
                    focusedMovie.containerExtension.takeIf { it.isNotBlank() }?.uppercase()?.let { add(it) }
                    addedDate?.let { add(it) }
                },
                subtitle = null,
                plot = null,
                isFavorite = focusedFav,
                resumeProgress = focusedResume?.progress,
                resumeLabel = focusedResume?.let { r ->
                    if (remainingText != null) {
                        "${S.iptvResumeAt.format(formatDuration(r.positionMs))} · $remainingText"
                    } else {
                        S.iptvResumeAt.format(formatDuration(r.positionMs))
                    }
                }
            )
            Spacer(Modifier.height(10.dp))
        }
        PosterGrid(state.itemsKey, modifier = Modifier.weight(1f)) {
            itemsIndexed(state.movies, key = { _, item -> item.streamId }) { index, movie ->
                val resume = state.resumeByKey["movies:${movie.streamId}"]
                PosterCard(
                    modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier,
                    title = movie.name,
                    imageUrl = movie.posterUrl,
                    fallbackImageUrl = fallbackPosters["movie:${movie.streamId}"],
                    onNeedFallback = { viewModel.requestFallbackPoster(movie) },
                    ratingBadge = movie.rating?.let { "★ %.1f".format(it) },
                    caption = movie.containerExtension.takeIf { it.isNotBlank() }?.uppercase(),
                    placeholderIcon = Icons.Filled.Movie,
                    progress = resume?.progress,
                    isFavorite = IptvRepository.favoriteKey(IptvSection.MOVIES, movie.streamId) in state.favorites,
                    restoreKey = "movie:${movie.streamId}",
                    onFocused = { focusedMovieId = movie.streamId },
                    onClick = { viewModel.openMovie(movie) },
                    onLongClick = { viewModel.toggleFavorite(IptvSection.MOVIES, movie.streamId) }
                )
            }
        }
    }
}

@Composable
internal fun SeriesGrid(state: IptvUiState, viewModel: IptvViewModel, onPlay: () -> Unit, firstResult: FocusRequester) {
    val scope = rememberCoroutineScope()
    val restore = LocalFocusRestore.current
    var confirmRemove by remember { mutableStateOf<IptvResumeEntry?>(null) }
    confirmRemove?.let { entry ->
        ConfirmDialog(
            title = S.iptvRemoveContinueTitle,
            message = listOfNotNull(entry.title, entry.subtitle).joinToString(" · "),
            confirmLabel = S.iptvRemove,
            onConfirm = {
                viewModel.removeResume(entry.key)
                confirmRemove = null
            },
            onDismiss = { confirmRemove = null }
        )
    }
    if (state.selectedCategoryId == IptvVirtualCategory.CONTINUE && state.query.isBlank()) {
        if (state.continueEpisodes.isEmpty()) {
            EmptyBox(S.iptvEmptyContinueEpisodes)
            return
        }
        var openingContinue by remember { mutableStateOf(false) }
        var focusedEntryKey by remember(state.itemsKey) { mutableStateOf<String?>(null) }
        val focusedEntry = remember(state.continueEpisodes, focusedEntryKey) {
            state.continueEpisodes.firstOrNull { it.key == focusedEntryKey } ?: state.continueEpisodes.firstOrNull()
        }
        Column(modifier = Modifier.fillMaxSize()) {
            if (focusedEntry != null) {
                val remMs = (focusedEntry.durationMs - focusedEntry.positionMs).coerceAtLeast(0L)
                VodSpotlightHero(
                    title = focusedEntry.title,
                    posterUrl = focusedEntry.imageUrl,
                    backdropUrl = focusedEntry.imageUrl,
                    placeholderIcon = Icons.Filled.VideoLibrary,
                    rating = null,
                    badges = listOfNotNull(
                        focusedEntry.containerExtension.takeIf { it.isNotBlank() }?.uppercase()
                    ),
                    subtitle = focusedEntry.subtitle,
                    plot = null,
                    isFavorite = false,
                    resumeProgress = focusedEntry.progress,
                    resumeLabel = if (remMs > 0L) {
                        "${S.iptvResumeAt.format(formatDuration(focusedEntry.positionMs))} · ${formatDuration(remMs)}"
                    } else {
                        S.iptvResumeAt.format(formatDuration(focusedEntry.positionMs))
                    }
                )
                Spacer(Modifier.height(10.dp))
            }
            PosterGrid(state.itemsKey, modifier = Modifier.weight(1f)) {
                itemsIndexed(state.continueEpisodes, key = { _, item -> item.key }) { index, entry ->
                    PosterCard(
                        modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier,
                        title = entry.title,
                        imageUrl = entry.imageUrl,
                        ratingBadge = null,
                        caption = entry.subtitle,
                        placeholderIcon = Icons.Filled.VideoLibrary,
                        progress = entry.progress,
                        isFavorite = false,
                        restoreKey = "continue:${entry.key}",
                        onFocused = { focusedEntryKey = entry.key },
                        onClick = {
                            if (openingContinue) return@PosterCard
                            openingContinue = true
                            restore.value = "continue:${entry.key}"
                            scope.launch {
                                try {
                                    if (viewModel.prepareContinueEpisode(entry)) onPlay()
                                } finally {
                                    openingContinue = false
                                }
                            }
                        },
                        onLongClick = { confirmRemove = entry }
                    )
                }
            }
        }
        return
    }
    if (state.series.isEmpty()) {
        EmptyBox(
            when (state.selectedCategoryId) {
                IptvVirtualCategory.FAVORITES -> S.iptvEmptyFavSeries
                else -> if (state.query.isNotBlank()) {
                    S.iptvNoSeriesMatch.format(
                        state.query.trim()
                    )
                } else {
                    S.iptvNoSeriesInCategory
                }
            }
        )
        return
    }
    val fallbackPosters by viewModel.fallbackPosters.collectAsStateWithLifecycle()
    var focusedSeriesId by remember(state.itemsKey) { mutableStateOf<Long?>(null) }
    val focusedSeries = remember(state.series, focusedSeriesId) {
        state.series.firstOrNull { it.seriesId == focusedSeriesId } ?: state.series.firstOrNull()
    }
    val focusedFav = focusedSeries?.let {
        IptvRepository.favoriteKey(IptvSection.SERIES, it.seriesId) in state.favorites
    } == true

    Column(modifier = Modifier.fillMaxSize()) {
        if (focusedSeries != null) {
            val heroPoster = focusedSeries.coverUrl ?: fallbackPosters["series:${focusedSeries.seriesId}"]
            VodSpotlightHero(
                title = focusedSeries.name,
                posterUrl = heroPoster,
                backdropUrl = focusedSeries.backdropUrl ?: heroPoster,
                placeholderIcon = Icons.Filled.VideoLibrary,
                rating = focusedSeries.rating,
                badges = buildList {
                    focusedSeries.releaseDate?.take(4)?.takeIf { it.isNotBlank() }?.let { add(it) }
                    focusedSeries.genre
                        ?.split(',', '/', '|')
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        ?.take(2)
                        ?.forEach { add(it) }
                },
                subtitle = null,
                plot = focusedSeries.plot,
                isFavorite = focusedFav,
                resumeProgress = null,
                resumeLabel = null
            )
            Spacer(Modifier.height(10.dp))
        }
        PosterGrid(state.itemsKey, modifier = Modifier.weight(1f)) {
            itemsIndexed(state.series, key = { _, item -> item.seriesId }) { index, series ->
                PosterCard(
                    modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier,
                    title = series.name,
                    imageUrl = series.coverUrl,
                    fallbackImageUrl = fallbackPosters["series:${series.seriesId}"],
                    onNeedFallback = { viewModel.requestFallbackPoster(series) },
                    ratingBadge = series.rating?.let { "★ %.1f".format(it) },
                    caption = series.releaseDate?.take(4)?.takeIf { it.isNotBlank() }
                        ?: series.genre?.substringBefore(',')?.trim(),
                    placeholderIcon = Icons.Filled.VideoLibrary,
                    progress = null,
                    isFavorite = IptvRepository.favoriteKey(IptvSection.SERIES, series.seriesId) in state.favorites,
                    restoreKey = "series:${series.seriesId}",
                    onFocused = { focusedSeriesId = series.seriesId },
                    onClick = { viewModel.openSeries(series) },
                    onLongClick = { viewModel.toggleFavorite(IptvSection.SERIES, series.seriesId) }
                )
            }
        }
    }
}

/**
 * Compact TiviPalette glass spotlight hero shown above the Movies and Series grids.
 * Non-focusable so D-pad navigation stays crisp between the category sidebar, top bar, and poster grid.
 */
@Composable
private fun VodSpotlightHero(
    title: String,
    posterUrl: String?,
    backdropUrl: String?,
    placeholderIcon: ImageVector,
    rating: Double?,
    badges: List<String>,
    subtitle: String?,
    plot: String?,
    isFavorite: Boolean,
    resumeProgress: Float?,
    resumeLabel: String?
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .clip(shape)
            .background(TiviPalette.panelBg)
            .border(1.dp, TiviPalette.hairline, shape)
    ) {
        if (backdropUrl != null) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.28f,
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.55f)
                    .align(Alignment.CenterEnd)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to TiviPalette.panelBg,
                            0.52f to TiviPalette.panelBg.copy(alpha = 0.92f),
                            1f to TiviPalette.panelBg.copy(alpha = 0.38f)
                        )
                    )
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(TiviPalette.cardSurface)
                    .border(1.dp, TiviPalette.hairlineStrong, RoundedCornerShape(8.dp))
            ) {
                Icon(
                    placeholderIcon,
                    contentDescription = null,
                    tint = TiviPalette.textMuted,
                    modifier = Modifier.size(26.dp)
                )
                if (posterUrl != null) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        color = TiviPalette.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isFavorite) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = S.iptvFavorite,
                            tint = TiviPalette.gold,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rating?.let {
                        TechBadge(
                            text = "★ %.1f".format(it),
                            background = TiviPalette.gold.copy(alpha = 0.16f),
                            textColor = TiviPalette.gold,
                            borderColor = TiviPalette.gold.copy(alpha = 0.4f)
                        )
                    }
                    badges.forEach { badge ->
                        TechBadge(
                            text = badge,
                            background = TiviPalette.cardElevated,
                            textColor = TiviPalette.textSecondary,
                            borderColor = TiviPalette.hairline
                        )
                    }
                    if (resumeLabel != null) {
                        TechBadge(
                            text = resumeLabel,
                            background = colors.accent.copy(alpha = 0.2f),
                            textColor = TiviPalette.textPrimary,
                            borderColor = colors.accent.copy(alpha = 0.45f)
                        )
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!plot.isNullOrBlank()) {
                    Text(
                        text = plot,
                        color = TiviPalette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (resumeProgress != null && resumeProgress > 0f) {
                    Spacer(Modifier.height(2.dp))
                    ProgressBar(
                        progress = resumeProgress,
                        modifier = Modifier.fillMaxWidth(0.55f),
                        track = Color.White.copy(alpha = 0.14f),
                        height = 4.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun PosterGrid(
    listKey: String?,
    modifier: Modifier = Modifier,
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit
) {
    // A new category / search starts at the top; coming back from the player keeps the position.
    val gridState = androidx.compose.runtime.saveable.rememberSaveable(
        listKey,
        saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver
    ) {
        androidx.compose.foundation.lazy.grid.LazyGridState()
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 132.dp),
        modifier = modifier.fillMaxSize().focusGroup(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp, start = 6.dp, end = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

@Composable
private fun PosterCard(
    modifier: Modifier = Modifier,
    title: String,
    imageUrl: String?,
    ratingBadge: String? = null,
    caption: String?,
    placeholderIcon: ImageVector = Icons.Filled.Movie,
    progress: Float?,
    isFavorite: Boolean,
    restoreKey: String? = null,
    /** Shown when [imageUrl] is missing or fails to load (a TMDB poster). */
    fallbackImageUrl: String? = null,
    /** Called once when [imageUrl] is missing or fails, to look up [fallbackImageUrl]. */
    onNeedFallback: (suspend () -> Unit)? = null,
    onFocused: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.04f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "posterScale"
    )
    var primaryFailed by remember(imageUrl) { mutableStateOf(false) }
    val needFallback = imageUrl == null || primaryFailed
    if (needFallback && onNeedFallback != null && fallbackImageUrl == null) {
        LaunchedEffect(imageUrl) { onNeedFallback() }
    }
    val shownImage = if (needFallback) fallbackImageUrl else imageUrl
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .restoreFocus(restoreKey)
            .onFocusChanged {
                if (it.isFocused && !focused) onFocused()
                focused = it.isFocused
            }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(TiviPalette.cardSurface)
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) colors.accent else TiviPalette.hairline,
                    shape = shape
                )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(10.dp)
            ) {
                Icon(
                    placeholderIcon,
                    contentDescription = null,
                    tint = TiviPalette.textMuted.copy(alpha = 0.6f),
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    title,
                    color = TiviPalette.textMuted,
                    fontSize = 12.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (shownImage != null) {
                AsyncImage(
                    model = shownImage,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onError = { if (shownImage == imageUrl) primaryFailed = true }
                )
            }
            if (ratingBadge != null) {
                Text(
                    text = ratingBadge,
                    color = TiviPalette.gold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(TiviPalette.epgOverlayBg)
                        .border(1.dp, TiviPalette.hairline, RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
            if (isFavorite) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(TiviPalette.epgOverlayBg)
                        .border(1.dp, TiviPalette.gold.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = S.iptvFavorite,
                        tint = TiviPalette.gold,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            if (progress != null && progress > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    ProgressBar(
                        progress,
                        Modifier.fillMaxWidth(),
                        track = Color.White.copy(alpha = 0.22f),
                        height = 3.5.dp
                    )
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            title,
            color = if (focused) TiviPalette.textPrimary else TiviPalette.textPrimary.copy(alpha = 0.88f),
            fontSize = 13.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        caption?.let {
            Text(
                it,
                color = if (focused) colors.accent else TiviPalette.textMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---- Details -----------------------------------------------------------------------------------------
