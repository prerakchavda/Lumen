package com.seerflix.tv.feature.iptv

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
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
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.seerflix.tv.core.i18n.LocalStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvLiveView
import com.seerflix.tv.core.iptv.IptvSort
import com.seerflix.tv.core.iptv.IptvEpisode
import com.seerflix.tv.core.iptv.IptvMovie
import com.seerflix.tv.core.iptv.IptvMovieDetail
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.IptvSeries
import com.seerflix.tv.core.iptv.IptvSeriesDetail
import com.seerflix.tv.ui.components.TvTextFieldContainer
import com.seerflix.tv.ui.components.tvClickable
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** UI strings for the profile's language. */
internal val S: UiStrings
    @Composable
    @ReadOnlyComposable
    get() = LocalStrings.current

/**
 * Key of the item that opened the player; when the hub comes back on screen that item takes focus
 * again (Navigation re-creates the screen, so focus would otherwise be lost).
 */
private val LocalFocusRestore = androidx.compose.runtime.staticCompositionLocalOf { mutableStateOf<String?>(null) }

/**
 * IPTV hub (Xtream Codes): Live TV, Movies and Series from the user's own provider, with the
 * provider's categories on the left and favourites / recents / continue watching on top.
 * Long-press OK on any channel or title adds it to Favorites.
 */
@Composable
fun IptvScreen(
    onBack: () -> Unit,
    onPlay: () -> Unit,
    viewModel: IptvViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = SeerflixTokens.colors
    if (viewModel.linkedSeriesId != null) {
        LinkedSeriesScreen(state, viewModel, onBack, onPlay)
        return
    }
    val restoreState = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler {
        when {
            state.showAccount && state.signedIn -> viewModel.showAccount(false)
            state.signedIn && state.query.isNotEmpty() -> viewModel.clearSearch()
            else -> onBack()
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalFocusRestore provides restoreState) {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        when {
            !state.accountChecked -> CenteredSpinner()
            !state.signedIn -> SignInForm(state, viewModel, fullScreen = true)
            else -> Browser(state, viewModel, onPlay)
        }
    }

    }

    if (state.signedIn && state.showAccount) {
        AccountDialog(state, viewModel)
    }
    state.catchup?.let { catchup ->
        CatchupDialog(
            state = catchup,
            onPlay = { programme ->
                restoreState.value = "live:${catchup.channel.streamId}"
                viewModel.playCatchup(catchup.channel, programme)
                viewModel.closeCatchup()
                onPlay()
            },
            onDismiss = viewModel::closeCatchup
        )
    }
    state.movieDetail?.let { detail ->
        MovieDetailDialog(
            detail = detail,
            loading = state.detailLoading,
            resume = state.resumeByKey["movies:${detail.movie.streamId}"],
            isFavorite = IptvRepository.favoriteKey(IptvSection.MOVIES, detail.movie.streamId) in state.favorites,
            onPlay = { resume ->
                restoreState.value = "movie:${detail.movie.streamId}"
                viewModel.playMovie(detail, resume)
                viewModel.closeDetail()
                onPlay()
            },
            onToggleFavorite = { viewModel.toggleFavorite(IptvSection.MOVIES, detail.movie.streamId) },
            onDismiss = viewModel::closeDetail
        )
    }
    state.seriesDetail?.let { detail ->
        SeriesDetailDialog(
            detail = detail,
            loading = state.detailLoading,
            selectedSeason = state.selectedSeason,
            resumeByKey = state.resumeByKey,
            isFavorite = IptvRepository.favoriteKey(IptvSection.SERIES, detail.series.seriesId) in state.favorites,
            onSelectSeason = viewModel::selectSeason,
            onPlayEpisode = { ep ->
                restoreState.value = "series:${detail.series.seriesId}"
                viewModel.playEpisode(detail, ep)
                viewModel.closeDetail()
                onPlay()
            },
            onToggleFavorite = { viewModel.toggleFavorite(IptvSection.SERIES, detail.series.seriesId) },
            onDismiss = viewModel::closeDetail
        )
    }
}

/**
 * One show opened from a Lumen details page: just its seasons and episodes. Back returns to the
 * details page; after playing, the episode list is still here.
 */
@Composable
private fun LinkedSeriesScreen(state: IptvUiState, viewModel: IptvViewModel, onBack: () -> Unit, onPlay: () -> Unit) {
    val colors = SeerflixTokens.colors
    BackHandler(onBack = onBack)
    Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
        val detail = state.seriesDetail
        when {
            detail != null -> Unit
            state.error != null -> Text(state.error, color = colors.textSecondary, fontSize = 16.sp, modifier = Modifier.align(Alignment.Center))
            else -> CenteredSpinner()
        }
    }
    state.seriesDetail?.let { detail ->
        SeriesDetailDialog(
            detail = detail,
            loading = state.detailLoading,
            selectedSeason = state.selectedSeason,
            resumeByKey = state.resumeByKey,
            isFavorite = IptvRepository.favoriteKey(IptvSection.SERIES, detail.series.seriesId) in state.favorites,
            onSelectSeason = viewModel::selectSeason,
            onPlayEpisode = { ep ->
                viewModel.playEpisode(detail, ep)
                onPlay()
            },
            onToggleFavorite = { viewModel.toggleFavorite(IptvSection.SERIES, detail.series.seriesId) },
            onDismiss = onBack
        )
    }
}

// ---- Browser ---------------------------------------------------------------------------------------

@Composable
internal fun Browser(state: IptvUiState, viewModel: IptvViewModel, onPlay: () -> Unit) {
    val colors = SeerflixTokens.colors
    val sectionFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val firstResult = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // Set by the keyboard's Search key: focus the first result as soon as the results are on screen.
    var focusResultsPending by remember { mutableStateOf(false) }
    val showingCurrent = state.itemsKey == state.listKey && !state.loading
    LaunchedEffect(focusResultsPending, showingCurrent) {
        if (!focusResultsPending || !showingCurrent) return@LaunchedEffect
        focusResultsPending = false
        if (!isEmpty(state)) {
            delay(60)
            runCatching { firstResult.requestFocus() }
        }
    }
    // Only on first open: coming back from the player, focus stays where the user left it.
    var initialFocusDone by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val restore = LocalFocusRestore.current
    val scope = rememberCoroutineScope()
    val watchChannel: (IptvChannel) -> Unit = { channel ->
        restore.value = "live:${channel.streamId}"
        viewModel.playChannel(channel)
        onPlay()
    }
    var programmeDialog by remember { mutableStateOf<Pair<IptvChannel, IptvProgramme>?>(null) }
    programmeDialog?.let { (channel, programme) ->
        val past = programme.endEpochSec <= System.currentTimeMillis() / 1000
        ProgrammeDialog(
            channel = channel,
            programme = programme,
            onWatchChannel = { programmeDialog = null; watchChannel(channel) },
            onWatchCatchup = if (past && channel.hasArchive) {
                {
                    programmeDialog = null
                    restore.value = "live:${channel.streamId}"
                    viewModel.playCatchup(channel, programme)
                    onPlay()
                }
            } else null,
            onDismiss = { programmeDialog = null }
        )
    }
    // Remote number keys on Live TV: type a channel number, it tunes after a short pause.
    var searchEditing by remember { mutableStateOf(false) }
    var typedNumber by remember { mutableStateOf("") }
    var numberMessage by remember { mutableStateOf<String?>(null) }
    val notFoundFormat = S.iptvChannelNotFound
    LaunchedEffect(typedNumber) {
        if (typedNumber.isEmpty()) return@LaunchedEffect
        delay(NUMBER_SETTLE_MS)
        val number = typedNumber.toIntOrNull()
        typedNumber = ""
        if (number == null) return@LaunchedEffect
        if (viewModel.tuneNumber(number)) {
            onPlay()
        } else {
            numberMessage = notFoundFormat.format(number)
            delay(2_000)
            numberMessage = null
        }
    }
    // Back on screen (e.g. from the player): the preview may play again.
    LaunchedEffect(Unit) { viewModel.resumePreview() }
    LaunchedEffect(Unit) {
        if (initialFocusDone || restore.value != null) return@LaunchedEffect
        delay(80)
        runCatching { sectionFocus.requestFocus() }
        initialFocusDone = true
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || state.section != IptvSection.LIVE || searchEditing) return@onPreviewKeyEvent false
                val digit = digitOf(event.key) ?: return@onPreviewKeyEvent false
                if (typedNumber.length < 5) typedNumber += digit
                true
            }
    ) {
    Column(modifier = Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 22.dp)) {
        // Top bar: sections, search, refresh, account.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().focusGroup()) {
            Icon(Icons.Filled.Tv, contentDescription = null, tint = colors.accent, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(8.dp))
            Text(S.iptvTitle, color = colors.white, fontSize = 22.sp, fontWeight = FontWeight.Black)
            SubscriptionWarning(state)
            Spacer(Modifier.width(22.dp))
            IptvSection.entries.forEach { section ->
                Pill(
                    label = when (section) {
                        IptvSection.LIVE -> S.iptvSectionLive
                        IptvSection.MOVIES -> S.iptvSectionMovies
                        IptvSection.SERIES -> S.iptvSectionSeries
                    },
                    selected = state.section == section,
                    onClick = { viewModel.selectSection(section) },
                    modifier = if (state.section == section) Modifier.focusRequester(sectionFocus) else Modifier
                )
                Spacer(Modifier.width(6.dp))
            }
            Spacer(Modifier.width(14.dp))
            SearchField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                placeholder = when (state.section) {
                    IptvSection.LIVE -> S.iptvSearchChannels
                    IptvSection.MOVIES -> S.iptvSearchMovies
                    IptvSection.SERIES -> S.iptvSearchSeries
                },
                onSearch = {
                    keyboard?.hide()
                    viewModel.submitSearch()
                    focusResultsPending = state.query.isNotBlank()
                },
                focusRequester = searchFocus,
                onEditingChanged = { searchEditing = it },
                modifier = Modifier.weight(1f)
            )
            if (state.query.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                IconPill(Icons.Filled.Close, S.iptvClearSearch, onClick = {
                    viewModel.clearSearch()
                    runCatching { searchFocus.requestFocus() }
                })
            }
            Spacer(Modifier.width(10.dp))
            IconPill(Icons.Filled.Refresh, S.iptvRefresh, onClick = viewModel::refreshAll)
            Spacer(Modifier.width(6.dp))
            IconPill(Icons.Filled.AccountCircle, S.iptvAccount, onClick = { viewModel.showAccount(true) })
        }
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxSize()) {
            CategoryList(state, viewModel, modifier = Modifier.width(230.dp).fillMaxHeight())
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val stale = state.itemsKey != state.listKey
                // While typing a search, keep the previous results up instead of flashing a spinner.
                val searchToSearch = state.query.isNotBlank() && state.itemsKey?.contains("|q:") == true
                val showSpinner = state.error == null && (state.itemsKey == null || (stale && !searchToSearch))
                ContentHeader(state, viewModel, busy = state.loading && !showSpinner)
                Spacer(Modifier.height(8.dp))
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        state.error != null -> ErrorBox(state.error, onRetry = viewModel::refreshAll)
                        showSpinner -> CenteredSpinner(label = loadingLabel(state, S), delayMs = 150)
                        else -> when (state.section) {
                            IptvSection.LIVE -> if (state.showGuide) {
                                IptvGuide(
                                    state = state,
                                    viewModel = viewModel,
                                    firstResult = firstResult,
                                    onWatch = watchChannel,
                                    onProgramme = { channel, programme -> programmeDialog = channel to programme }
                                )
                            } else {
                                LiveContent(state, viewModel, onPlay, firstResult)
                            }
                            IptvSection.MOVIES -> MovieGrid(state, viewModel, firstResult)
                            IptvSection.SERIES -> SeriesGrid(state, viewModel, onPlay, firstResult)
                        }
                    }
                }
            }
        }
    }
        // Number being typed / not found.
        val overlay = typedNumber.ifEmpty { null } ?: numberMessage
        if (overlay != null) {
            Text(
                overlay,
                color = colors.white,
                fontSize = if (typedNumber.isNotEmpty()) 40.sp else 18.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 80.dp, end = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .border(1.dp, colors.badgeBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }
    }
}

private const val NUMBER_SETTLE_MS = 1_500L

private fun digitOf(key: Key): Char? = when (key) {
    Key.Zero, Key.NumPad0 -> '0'
    Key.One, Key.NumPad1 -> '1'
    Key.Two, Key.NumPad2 -> '2'
    Key.Three, Key.NumPad3 -> '3'
    Key.Four, Key.NumPad4 -> '4'
    Key.Five, Key.NumPad5 -> '5'
    Key.Six, Key.NumPad6 -> '6'
    Key.Seven, Key.NumPad7 -> '7'
    Key.Eight, Key.NumPad8 -> '8'
    Key.Nine, Key.NumPad9 -> '9'
    else -> null
}

/** Next to the title: the line is about to run out, or every connection is in use. */
@Composable
private fun SubscriptionWarning(state: IptvUiState) {
    val colors = SeerflixTokens.colors
    val info = state.accountInfo ?: return
    val nowSec = System.currentTimeMillis() / 1000
    val text = info.expiresAtEpochSec?.let { exp ->
        // Calendar days, so "tomorrow" means tomorrow's date.
        val zone = java.time.ZoneId.systemDefault()
        val days = java.time.temporal.ChronoUnit.DAYS.between(
            java.time.LocalDate.now(zone),
            java.time.Instant.ofEpochSecond(exp).atZone(zone).toLocalDate()
        ).toInt()
        when {
            exp <= nowSec -> null
            days >= 7 -> null
            days <= 0 -> S.iptvExpiresToday
            days == 1 -> S.iptvExpiresTomorrow
            else -> S.iptvExpiresInDays.format(days)
        }
    } ?: info.maxConnections?.takeIf { max -> max > 0 && (info.activeConnections ?: 0) >= max }?.let { S.iptvConnectionsFull.format(it) }
    ?: return
    Spacer(Modifier.width(12.dp))
    Text(
        text,
        color = colors.deepBlack,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = 200.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.accent)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    )
}

private fun isEmpty(state: IptvUiState): Boolean = when (state.section) {
    IptvSection.LIVE -> state.channels.isEmpty()
    IptvSection.MOVIES -> state.movies.isEmpty()
    IptvSection.SERIES -> state.series.isEmpty() && state.continueEpisodes.isEmpty()
}

private fun loadingLabel(state: IptvUiState, strings: UiStrings): String? = when {
    !state.loadingFullList -> null
    state.query.isNotBlank() -> strings.iptvLoadingFullListSearch
    else -> strings.iptvLoadingFullList
}

private fun itemCount(state: IptvUiState): Int = when (state.section) {
    IptvSection.LIVE -> state.channels.size
    IptvSection.MOVIES -> state.movies.size
    IptvSection.SERIES -> if (state.selectedCategoryId == IptvVirtualCategory.CONTINUE && state.query.isBlank()) {
        state.continueEpisodes.size
    } else state.series.size
}

/** Above the list: what's shown, how many, a small spinner while it updates, and the favourite hint. */
@Composable
private fun ContentHeader(state: IptvUiState, viewModel: IptvViewModel, busy: Boolean) {
    val colors = SeerflixTokens.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(32.dp).focusGroup()) {
        Text(
            if (state.query.isNotBlank()) S.iptvResultsFor.format(state.query.trim())
            else state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name.orEmpty(),
            color = colors.white,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.4f, fill = false)
        )
        if (state.itemsKey == state.listKey && state.error == null) {
            Spacer(Modifier.width(10.dp))
            Text(java.text.NumberFormat.getIntegerInstance().format(itemCount(state)), color = colors.textMuted, fontSize = 14.sp)
        }
        if (busy) {
            Spacer(Modifier.width(10.dp))
            CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.weight(1f))
        if (state.section == IptvSection.LIVE) {
            Spacer(Modifier.width(12.dp))
            SmallButton(S.iptvViewList, primary = !state.showGuide) { viewModel.setLiveView(IptvLiveView.LIST) }
            Spacer(Modifier.width(6.dp))
            SmallButton(S.iptvViewGuide, primary = state.showGuide) { viewModel.setLiveView(IptvLiveView.GUIDE) }
        }
        if (state.sortApplies && !state.showGuide) {
            Spacer(Modifier.width(12.dp))
            SmallButton(sortLabel(state.sort), primary = false, icon = Icons.Filled.Sort, onClick = viewModel::cycleSort)
        }
    }
}

@Composable
private fun sortLabel(sort: IptvSort): String = when (sort) {
    IptvSort.DEFAULT -> S.iptvSortDefault
    IptvSort.NAME -> S.iptvSortName
    IptvSort.NUMBER -> S.iptvSortNumber
    IptvSort.ADDED -> S.iptvSortAdded
    IptvSort.RATING -> S.iptvSortRating
}

@Composable
private fun CategoryList(state: IptvUiState, viewModel: IptvViewModel, modifier: Modifier) {
    val colors = SeerflixTokens.colors
    var menuFor by remember { mutableStateOf<IptvCategoryEntry?>(null) }
    menuFor?.let { entry ->
        val pinned = viewModel.isCategoryPinned(entry.id)
        CategoryMenuDialog(
            entry = entry,
            pinned = pinned,
            onTogglePin = { viewModel.setCategoryPinned(entry.id, !pinned) },
            onHide = { viewModel.hideCategory(entry) },
            onDismiss = { menuFor = null }
        )
    }
    val countFormat = remember { java.text.NumberFormat.getIntegerInstance() }
    Column(modifier = modifier.clip(RoundedCornerShape(10.dp)).background(colors.surface)) {
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        items(state.categories, key = { it.id }) { cat ->
            val selected = cat.id == state.selectedCategoryId && state.query.isBlank()
            val pinned = !cat.virtual && IptvRepository.categoryKey(state.section, cat.id) in state.pinnedCategories
            ListRow(
                selected = selected,
                onClick = { viewModel.selectCategory(cat.id) },
                // Provider categories: move to top / hide.
                onLongClick = if (cat.virtual) null else ({ menuFor = cat })
            ) { focused ->
                Text(
                    text = cat.name,
                    color = when {
                        focused -> colors.deepBlack
                        selected -> colors.accent
                        cat.virtual -> colors.white
                        else -> colors.textPrimary
                    },
                    fontSize = 14.sp,
                    fontWeight = if (cat.virtual || selected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (pinned) {
                    Icon(Icons.Filled.PushPin, contentDescription = null, tint = if (focused) colors.deepBlack.copy(alpha = 0.6f) else colors.textMuted, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                }
                state.categoryCounts[cat.id]?.let { n ->
                    Text(countFormat.format(n), color = if (focused) colors.deepBlack.copy(alpha = 0.6f) else colors.textMuted, fontSize = 12.sp)
                }
            }
            if (cat.id == IptvVirtualCategory.ALL) {
                Spacer(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(1.dp).background(colors.badgeBorder))
            }
        }
    }
        // How to favourite / remove, and how to manage categories.
        Text(
            (if (state.section == IptvSection.SERIES && state.selectedCategoryId == IptvVirtualCategory.CONTINUE && state.query.isBlank()) {
                S.iptvHoldToRemove
            } else S.iptvHoldToFavorite) + "\n" + S.iptvCategoryHint,
            color = colors.textMuted,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

// ---- Live -------------------------------------------------------------------------------------------

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun LiveContent(state: IptvUiState, viewModel: IptvViewModel, onPlay: () -> Unit, firstResult: FocusRequester) {
    val colors = SeerflixTokens.colors
    val epg by viewModel.epg.collectAsStateWithLifecycle()
    val restore = LocalFocusRestore.current
    // Set as soon as playback is requested so the preview lets go of its connection first.
    val previewStopped by viewModel.previewSuspended.collectAsStateWithLifecycle()
    val watch: (IptvChannel) -> Unit = { channel ->
        restore.value = "live:${channel.streamId}"
        viewModel.playChannel(channel)
        onPlay()
    }
    var focusedChannel by remember(state.channels) { mutableStateOf(state.channels.firstOrNull()) }
    // A new category / search starts at the top; coming back from the player keeps the position.
    val listState = androidx.compose.runtime.saveable.rememberSaveable(state.itemsKey, saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState()
    }
    // Clock for the progress bars and for dropping shows that have ended.
    var nowSec by remember { mutableStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowSec = System.currentTimeMillis() / 1000
        }
    }
    if (state.channels.isEmpty()) {
        EmptyBox(
            when (state.selectedCategoryId) {
                IptvVirtualCategory.FAVORITES -> S.iptvEmptyFavChannels
                IptvVirtualCategory.RECENT -> S.iptvEmptyRecentChannels
                else -> if (state.query.isNotBlank()) S.iptvNoChannelsMatch.format(state.query.trim()) else S.iptvNoChannelsInCategory
            }
        )
        return
    }
    Row(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            // Coming back from the side panel lands on the channel that was focused, not the nearest row.
            modifier = Modifier.weight(1f).fillMaxHeight().focusRestorer().focusGroup(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            itemsIndexed(state.channels, key = { _, it -> it.streamId }) { index, channel ->
                val fav = IptvRepository.favoriteKey(IptvSection.LIVE, channel.streamId) in state.favorites
                val now = epg[channel.streamId]?.firstOrNull { it.endEpochSec > nowSec && it.startEpochSec <= nowSec }
                // Fetch the row's guide once it has been on screen briefly (not while scrolling past).
                LaunchedEffect(channel.streamId) {
                    delay(450)
                    viewModel.requestRowEpg(channel)
                }
                ListRow(
                    selected = false,
                    modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier,
                    restoreKey = "live:${channel.streamId}",
                    onClick = { watch(channel) },
                    onLongClick = { viewModel.toggleFavorite(IptvSection.LIVE, channel.streamId) },
                    onFocused = {
                        focusedChannel = channel
                        viewModel.onChannelFocused(channel)
                    },
                    verticalPadding = 6.dp
                ) { focused ->
                    Text(
                        text = if (channel.number > 0) channel.number.toString() else "",
                        color = if (focused) colors.deepBlack else colors.textMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.width(44.dp)
                    )
                    ChannelLogo(channel.logoUrl, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            channel.name,
                            color = if (focused) colors.deepBlack else colors.white,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (now != null) {
                            Text(
                                now.title,
                                color = if (focused) colors.deepBlack.copy(alpha = 0.7f) else colors.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            ProgressBar(
                                now.progress(nowSec),
                                Modifier.width(140.dp),
                                track = if (focused) colors.deepBlack.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.18f),
                                height = 3.dp
                            )
                        }
                    }
                    if (channel.hasArchive) {
                        Icon(Icons.Filled.History, contentDescription = S.iptvCatchup, tint = if (focused) colors.deepBlack.copy(alpha = 0.6f) else colors.textMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    if (fav) {
                        Icon(Icons.Filled.Star, contentDescription = S.iptvFavorite, tint = if (focused) colors.deepBlack else colors.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.width(18.dp))
        ChannelPreview(
            channel = focusedChannel,
            programmes = focusedChannel?.let { ch -> epg[ch.streamId]?.filter { it.endEpochSec > nowSec } },
            isFavorite = focusedChannel?.let { IptvRepository.favoriteKey(IptvSection.LIVE, it.streamId) in state.favorites } == true,
            viewModel = viewModel,
            previewEnabled = state.previewEnabled,
            previewStopped = previewStopped,
            onWatch = watch,
            onCatchup = { viewModel.openCatchup(it) },
            modifier = Modifier.width(320.dp).fillMaxHeight()
        )
    }
}

@Composable
private fun ChannelPreview(
    channel: IptvChannel?,
    programmes: List<IptvProgramme>?,
    isFavorite: Boolean,
    viewModel: IptvViewModel,
    previewEnabled: Boolean,
    previewStopped: Boolean,
    onWatch: (IptvChannel) -> Unit,
    onCatchup: (IptvChannel) -> Unit,
    modifier: Modifier
) {
    val colors = SeerflixTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface)
            .focusGroup()
            .verticalScroll(rememberScrollState())
            .padding(18.dp)
    ) {
        if (channel == null) return@Column
        if (previewEnabled) {
            ChannelPreviewPlayer(
                channel = channel,
                viewModel = viewModel,
                stopped = previewStopped,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.height(10.dp))
        } else {
            ChannelLogo(channel.logoUrl, size = 72.dp)
            Spacer(Modifier.height(10.dp))
        }
        Text(channel.name, color = colors.white, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        val tags = listOfNotNull(
            S.iptvFavorite.takeIf { isFavorite },
            S.iptvCatchupDays.format(channel.archiveDays).takeIf { channel.hasArchive && channel.archiveDays > 0 }
        )
        if (tags.isNotEmpty()) Text(tags.joinToString(" · "), color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        // Reached with D-pad Right from the channel list.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton(S.iptvWatch, primary = true) { onWatch(channel) }
            if (channel.hasArchive) SmallButton(S.iptvCatchup, primary = false) { onCatchup(channel) }
            SmallButton(
                if (isFavorite) S.iptvRemoveFavorite else S.iptvAddFavorite,
                primary = false,
                icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder
            ) { viewModel.toggleFavorite(IptvSection.LIVE, channel.streamId) }
        }
        Spacer(Modifier.height(14.dp))
        when {
            programmes == null -> Text(S.iptvLoadingGuide, color = colors.textMuted, fontSize = 13.sp)
            programmes.isEmpty() -> Text(S.iptvNoGuide, color = colors.textMuted, fontSize = 13.sp)
            else -> {
                val nowSec = System.currentTimeMillis() / 1000
                programmes.take(4).forEachIndexed { i, p ->
                    val onAir = p.isOnAir(nowSec)
                    Text(
                        (if (onAir) S.iptvNow + "  " else "") + timeRange(p),
                        color = if (onAir) colors.accent else colors.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(p.title, color = colors.white, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (onAir) {
                        Spacer(Modifier.height(4.dp))
                        ProgressBar(p.progress(nowSec), Modifier.fillMaxWidth())
                        p.description?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

// ---- Movies / Series ---------------------------------------------------------------------------------

@Composable
private fun MovieGrid(state: IptvUiState, viewModel: IptvViewModel, firstResult: FocusRequester) {
    if (state.movies.isEmpty()) {
        EmptyBox(
            when (state.selectedCategoryId) {
                IptvVirtualCategory.CONTINUE -> S.iptvEmptyContinueMovies
                IptvVirtualCategory.FAVORITES -> S.iptvEmptyFavMovies
                else -> if (state.query.isNotBlank()) S.iptvNoMoviesMatch.format(state.query.trim()) else S.iptvNoMoviesInCategory
            }
        )
        return
    }
    val fallbackPosters by viewModel.fallbackPosters.collectAsStateWithLifecycle()
    PosterGrid(state.itemsKey) {
        itemsIndexed(state.movies, key = { _, it -> it.streamId }) { index, movie ->
            val resume = state.resumeByKey["movies:${movie.streamId}"]
            PosterCard(
                modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier,
                title = movie.name,
                imageUrl = movie.posterUrl,
                fallbackImageUrl = fallbackPosters["movie:${movie.streamId}"],
                onNeedFallback = { viewModel.requestFallbackPoster(movie) },
                caption = movie.rating?.let { "★ %.1f".format(it) },
                progress = resume?.progress,
                isFavorite = IptvRepository.favoriteKey(IptvSection.MOVIES, movie.streamId) in state.favorites,
                restoreKey = "movie:${movie.streamId}",
                onClick = { viewModel.openMovie(movie) },
                onLongClick = { viewModel.toggleFavorite(IptvSection.MOVIES, movie.streamId) }
            )
        }
    }
}

@Composable
private fun SeriesGrid(state: IptvUiState, viewModel: IptvViewModel, onPlay: () -> Unit, firstResult: FocusRequester) {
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
        PosterGrid(state.itemsKey) {
            itemsIndexed(state.continueEpisodes, key = { _, it -> it.key }) { index, entry ->
                PosterCard(
                    modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier,
                    title = entry.title,
                    imageUrl = entry.imageUrl,
                    caption = entry.subtitle,
                    progress = entry.progress,
                    isFavorite = false,
                    restoreKey = "continue:${entry.key}",
                    onClick = {
                        restore.value = "continue:${entry.key}"
                        scope.launch {
                            viewModel.prepareContinueEpisode(entry)
                            onPlay()
                        }
                    },
                    onLongClick = { confirmRemove = entry }
                )
            }
        }
        return
    }
    if (state.series.isEmpty()) {
        EmptyBox(
            when (state.selectedCategoryId) {
                IptvVirtualCategory.FAVORITES -> S.iptvEmptyFavSeries
                else -> if (state.query.isNotBlank()) S.iptvNoSeriesMatch.format(state.query.trim()) else S.iptvNoSeriesInCategory
            }
        )
        return
    }
    val fallbackPosters by viewModel.fallbackPosters.collectAsStateWithLifecycle()
    PosterGrid(state.itemsKey) {
        itemsIndexed(state.series, key = { _, it -> it.seriesId }) { index, series ->
            PosterCard(
                modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier,
                title = series.name,
                imageUrl = series.coverUrl,
                fallbackImageUrl = fallbackPosters["series:${series.seriesId}"],
                onNeedFallback = { viewModel.requestFallbackPoster(series) },
                caption = listOfNotNull(series.releaseDate?.take(4), series.rating?.let { "★ %.1f".format(it) }).joinToString("  ").ifBlank { null },
                progress = null,
                isFavorite = IptvRepository.favoriteKey(IptvSection.SERIES, series.seriesId) in state.favorites,
                restoreKey = "series:${series.seriesId}",
                onClick = { viewModel.openSeries(series) },
                onLongClick = { viewModel.toggleFavorite(IptvSection.SERIES, series.seriesId) }
            )
        }
    }
}

@Composable
private fun PosterGrid(listKey: String?, content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    // A new category / search starts at the top; coming back from the player keeps the position.
    val gridState = androidx.compose.runtime.saveable.rememberSaveable(listKey, saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver) {
        androidx.compose.foundation.lazy.grid.LazyGridState()
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 128.dp),
        modifier = Modifier.fillMaxSize().focusGroup(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp, start = 4.dp, end = 4.dp),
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
    caption: String?,
    progress: Float?,
    isFavorite: Boolean,
    restoreKey: String? = null,
    /** Shown when [imageUrl] is missing or fails to load (a TMDB poster). */
    fallbackImageUrl: String? = null,
    /** Called once when [imageUrl] is missing or fails, to look up [fallbackImageUrl]. */
    onNeedFallback: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    var primaryFailed by remember(imageUrl) { mutableStateOf(false) }
    val needFallback = imageUrl == null || primaryFailed
    if (needFallback && onNeedFallback != null && fallbackImageUrl == null) {
        LaunchedEffect(imageUrl) { onNeedFallback() }
    }
    val shownImage = if (needFallback) fallbackImageUrl else imageUrl
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = modifier
            .restoreFocus(restoreKey)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(colors.surfaceElevated)
                .border(if (focused) 3.dp else 0.dp, if (focused) colors.focusBorder else Color.Transparent, shape)
        ) {
            Text(
                title,
                color = colors.textMuted,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center).padding(10.dp),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            if (shownImage != null) {
                AsyncImage(
                    model = shownImage,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onError = { if (shownImage == imageUrl) primaryFailed = true }
                )
            }
            if (isFavorite) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = S.iptvFavorite,
                    tint = colors.accent,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp)
                )
            }
            if (progress != null && progress > 0f) {
                ProgressBar(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(6.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            title,
            color = if (focused) colors.white else colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        caption?.let { Text(it, color = colors.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

// ---- Details -----------------------------------------------------------------------------------------

@Composable
private fun MovieDetailDialog(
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
    FullScreenDialog(onDismiss) {
        LaunchedEffect(Unit) {
            delay(60)
            runCatching { playFocus.requestFocus() }
        }
        Backdrop(detail.backdropUrl ?: detail.movie.posterUrl)
        Row(modifier = Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp)) {
            Box(
                modifier = Modifier
                    .width(200.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceElevated)
            ) {
                detail.movie.posterUrl?.let {
                    AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(32.dp))
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(detail.movie.name, color = colors.white, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                val meta = listOfNotNull(
                    detail.releaseDate?.take(4),
                    detail.durationSec?.let { formatDuration(it * 1000) },
                    detail.movie.rating?.let { "★ %.1f".format(it) },
                    detail.genre
                ).joinToString("  ·  ")
                if (meta.isNotBlank()) Text(meta, color = colors.textSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (resume != null) {
                        ActionButton(S.iptvResumeAt.format(formatDuration(resume.positionMs)), primary = true, modifier = Modifier.focusRequester(playFocus)) { onPlay(true) }
                        ActionButton(S.iptvPlayFromStart, primary = false) { onPlay(false) }
                    } else {
                        ActionButton(S.iptvPlay, primary = true, modifier = Modifier.focusRequester(playFocus)) { onPlay(false) }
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
                    Text(S.iptvLoadingDetails, color = colors.textMuted, fontSize = 13.sp)
                }
                detail.plot?.let { Text(it, color = colors.textPrimary, fontSize = 15.sp, lineHeight = 22.sp) }
                Spacer(Modifier.height(12.dp))
                detail.director?.let { Text(S.iptvDirector.format(it), color = colors.textSecondary, fontSize = 13.sp) }
                detail.cast?.let { Text(S.iptvCast.format(it), color = colors.textSecondary, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
private fun SeriesDetailDialog(
    detail: IptvSeriesDetail,
    loading: Boolean,
    selectedSeason: Int?,
    resumeByKey: Map<String, IptvResumeEntry>,
    isFavorite: Boolean,
    onSelectSeason: (Int) -> Unit,
    onPlayEpisode: (IptvEpisode) -> Unit,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val firstFocus = remember { FocusRequester() }
    val episodes = selectedSeason?.let { detail.episodesBySeason[it] }.orEmpty()
    // Next up: the episode after the last one watched, else the in-progress one, else the first.
    val lastWatched = resumeByKey.values.filter { it.seriesId == detail.series.seriesId }.maxByOrNull { it.updatedAtMs }
    FullScreenDialog(onDismiss) {
        LaunchedEffect(loading) {
            delay(60)
            runCatching { firstFocus.requestFocus() }
        }
        Backdrop(detail.series.backdropUrl ?: detail.series.coverUrl)
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 32.dp)) {
            Text(detail.series.name, color = colors.white, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            val meta = listOfNotNull(
                detail.series.releaseDate?.take(4),
                detail.series.rating?.let { "★ %.1f".format(it) },
                detail.series.genre,
                detail.seasons.size.takeIf { it > 0 }?.let { if (it == 1) "1 season" else "$it seasons" }
            ).joinToString("  ·  ")
            if (meta.isNotBlank()) Text(meta, color = colors.textSecondary, fontSize = 14.sp)
            detail.series.plot?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 820.dp))
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val continueEp = lastWatched?.let { lw -> detail.episodesBySeason.values.flatten().firstOrNull { it.id == lw.id } }
                    ?: detail.episodesBySeason.values.firstOrNull()?.firstOrNull()
                if (continueEp != null) {
                    ActionButton(
                        if (lastWatched != null) S.iptvContinueEpisode.format(continueEp.season, continueEp.episodeNumber) else S.iptvPlayEpisode.format(continueEp.season, continueEp.episodeNumber),
                        primary = true,
                        modifier = Modifier.focusRequester(firstFocus)
                    ) { onPlayEpisode(continueEp) }
                    Spacer(Modifier.width(10.dp))
                }
                ActionButton(
                    if (isFavorite) S.iptvRemoveFavorite else S.iptvAddFavorite,
                    primary = false,
                    icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                    modifier = if (continueEp == null) Modifier.focusRequester(firstFocus) else Modifier,
                    onClick = onToggleFavorite
                )
            }
            Spacer(Modifier.height(14.dp))
            if (loading) {
                Text(S.iptvLoadingEpisodes, color = colors.textMuted, fontSize = 13.sp)
                return@Column
            }
            if (detail.seasons.isEmpty()) {
                Text(S.iptvNoEpisodes, color = colors.textMuted, fontSize = 14.sp)
                return@Column
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.focusGroup()) {
                items(detail.seasons) { season ->
                    Pill(label = S.iptvSeason.format(season), selected = season == selectedSeason, onClick = { onSelectSeason(season) })
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(modifier = Modifier.fillMaxSize().focusGroup(), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(episodes, key = { it.id }) { ep ->
                    val resume = resumeByKey["series:${ep.id}"]
                    ListRow(selected = false, onClick = { onPlayEpisode(ep) }, verticalPadding = 8.dp) { focused ->
                        Box(
                            modifier = Modifier
                                .width(150.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceElevated)
                        ) {
                            ep.imageUrl?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                            if (resume != null) ProgressBar(resume.progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(4.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${ep.episodeNumber}. ${ep.title}",
                                color = if (focused) colors.deepBlack else colors.white,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ep.durationSec?.let {
                                Text(formatDuration(it * 1000), color = if (focused) colors.deepBlack.copy(alpha = 0.7f) else colors.textMuted, fontSize = 12.sp)
                            }
                            ep.plot?.let {
                                Text(it, color = if (focused) colors.deepBlack.copy(alpha = 0.8f) else colors.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---- Account / sign-in ---------------------------------------------------------------------------------

@Composable
private fun SignInForm(state: IptvUiState, viewModel: IptvViewModel, fullScreen: Boolean) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { first.requestFocus() }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .then(if (fullScreen) Modifier.padding(horizontal = 64.dp, vertical = 36.dp) else Modifier)
            .widthIn(max = 760.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(S.iptvConnectTitle, color = colors.white, fontSize = if (fullScreen) 30.sp else 22.sp, fontWeight = FontWeight.Bold)
        Text(
            S.iptvConnectDesc,
            color = colors.textSecondary,
            fontSize = 15.sp,
            lineHeight = 21.sp
        )
        FormField(state.formServer, viewModel::updateServer, S.iptvServerAddress, "http://line.example.com:8080", KeyboardType.Uri, focusRequester = first)
        FormField(state.formUsername, viewModel::updateUsername, S.iptvUsername, "")
        FormField(state.formPassword, viewModel::updatePassword, S.iptvPassword, "", KeyboardType.Password, isPassword = true)
        FormField(state.formUserAgent, viewModel::updateUserAgent, S.iptvUserAgent, S.iptvUserAgentHint)
        state.formError?.let { Text(it, color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        ActionButton(if (state.signingIn) S.iptvChecking else S.iptvSignIn, primary = true, onClick = viewModel::signIn)
    }
}

@Composable
private fun AccountDialog(state: IptvUiState, viewModel: IptvViewModel) {
    val colors = SeerflixTokens.colors
    var editing by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    if (showHidden) {
        HiddenCategoriesDialog(
            hidden = state.hiddenCategories,
            onUnhide = viewModel::unhideCategory,
            onDismiss = { showHidden = false }
        )
    }
    Dialog(onDismissRequest = { viewModel.showAccount(false) }) {
        LaunchedEffect(editing) {
            delay(60)
            if (!editing) runCatching { first.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(520.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(14.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (editing) {
                SignInForm(state, viewModel, fullScreen = false)
                ActionButton(S.iptvCancel, primary = false) { editing = false }
                return@Column
            }
            Text(S.iptvAccountTitle, color = colors.white, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(state.formServer, color = colors.textSecondary, fontSize = 14.sp)
            Text(S.iptvUser.format(state.formUsername), color = colors.textSecondary, fontSize = 14.sp)
            state.accountInfo?.let { info ->
                val expiry = info.expiresAtEpochSec?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it * 1000)) } ?: S.iptvNever
                Text(S.iptvStatusExpires.format(info.status, expiry), color = colors.textPrimary, fontSize = 14.sp)
                if (info.maxConnections != null) {
                    Text(S.iptvConnections.format(info.activeConnections ?: 0, info.maxConnections), color = colors.textPrimary, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            ToggleRow(
                S.iptvHideAdult,
                checked = state.hideAdult,
                modifier = Modifier.focusRequester(first),
                onToggle = { viewModel.setHideAdult(!state.hideAdult) }
            )
            ToggleRow(
                S.iptvPreviewSetting,
                checked = state.previewEnabled,
                description = S.iptvPreviewSettingDesc,
                onToggle = { viewModel.setPreviewEnabled(!state.previewEnabled) }
            )
            ActionButton(S.iptvHiddenCategories.format(state.hiddenCategories.size), primary = false, modifier = Modifier.fillMaxWidth()) {
                showHidden = true
            }
            Text(S.iptvCategoryHint, color = colors.textMuted, fontSize = 12.sp)
            ActionButton(S.iptvChangeLogin, primary = false, modifier = Modifier.fillMaxWidth()) { editing = true }
            ActionButton(S.iptvSignOut, primary = false, modifier = Modifier.fillMaxWidth()) { viewModel.signOut() }
            ActionButton(S.iptvClose, primary = true, modifier = Modifier.fillMaxWidth()) { viewModel.showAccount(false) }
        }
    }
}

// ---- Small building blocks ------------------------------------------------------------------------------

@Composable
private fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val colors = SeerflixTokens.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(colors.background)) { content() }
    }
}

@Composable
private fun Backdrop(url: String?) {
    val colors = SeerflixTokens.colors
    if (url == null) return
    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(), alpha = 0.35f)
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(colors.background, colors.background.copy(alpha = 0.75f), Color.Transparent))
            )
        )
    }
}

@Composable
internal fun ChannelLogo(url: String?, size: androidx.compose.ui.unit.Dp) {
    val colors = SeerflixTokens.colors
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceElevated),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Filled.Tv, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(size / 2))
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(3.dp))
        }
    }
}

@Composable
internal fun ProgressBar(
    progress: Float,
    modifier: Modifier,
    track: Color = Color.White.copy(alpha = 0.25f),
    height: androidx.compose.ui.unit.Dp = 4.dp
) {
    val colors = SeerflixTokens.colors
    Box(modifier = modifier.height(height).clip(RoundedCornerShape(height / 2)).background(track)) {
        Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(colors.accent))
    }
}

@Composable
internal fun ListRow(
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    restoreKey: String? = null,
    verticalPadding: androidx.compose.ui.unit.Dp = 9.dp,
    content: @Composable androidx.compose.foundation.layout.RowScope.(focused: Boolean) -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    focused -> colors.white
                    selected -> colors.accent.copy(alpha = 0.16f)
                    else -> Color.Transparent
                }
            )
            .restoreFocus(restoreKey)
            .onFocusChanged {
                if (it.isFocused && !focused) onFocused()
                focused = it.isFocused
            }
            .tvClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = verticalPadding)
    ) {
        content(focused)
    }
}

@Composable
internal fun Pill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    focused -> colors.white
                    selected -> colors.accent
                    else -> colors.secondaryButtonBg
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Text(label, color = if (focused) colors.deepBlack else colors.white, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun IconPill(icon: ImageVector, description: String, onClick: () -> Unit) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (focused) colors.white else colors.secondaryButtonBg)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
    ) {
        Icon(icon, contentDescription = description, tint = if (focused) colors.deepBlack else colors.white, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun ActionButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    focused -> colors.white
                    primary -> colors.accent
                    else -> colors.secondaryButtonBg
                }
            )
            .border(2.dp, if (focused) colors.focusBorder else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (focused) colors.deepBlack else colors.white, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = if (focused) colors.deepBlack else colors.white, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, modifier: Modifier = Modifier, description: String? = null, onToggle: () -> Unit) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .border(2.dp, if (focused) colors.focusBorder else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = colors.white, fontSize = 15.sp)
            description?.let { Text(it, color = colors.textMuted, fontSize = 12.sp, lineHeight = 16.sp) }
        }
        Spacer(Modifier.width(10.dp))
        Text(if (checked) S.iptvOn else S.iptvOff, color = if (checked) colors.matchGreen else colors.textMuted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    val colors = SeerflixTokens.colors
    TvTextFieldContainer(
        modifier = Modifier.fillMaxWidth(),
        focusRingColor = colors.focusBorder,
        containerFocusRequester = focusRequester
    ) { fieldModifier ->
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, fontSize = 13.sp) },
            placeholder = { Text(placeholder, fontSize = 13.sp) },
            singleLine = true,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.white,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.badgeBorder,
                focusedLabelColor = colors.white,
                unfocusedLabelColor = colors.textSecondary
            ),
            modifier = fieldModifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    focusRequester: FocusRequester,
    onEditingChanged: (Boolean) -> Unit,
    modifier: Modifier
) {
    val colors = SeerflixTokens.colors
    TvTextFieldContainer(modifier = modifier, focusRingColor = colors.focusBorder, containerFocusRequester = focusRequester) { fieldModifier ->
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
            // Without a handler the keyboard's Search key did nothing and the keyboard stayed up.
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                onSearch = { onSearch() },
                onDone = { onSearch() },
                onGo = { onSearch() }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.white,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.badgeBorder
            ),
            modifier = fieldModifier.onFocusChanged { onEditingChanged(it.isFocused) }.fillMaxWidth().height(50.dp)
        )
    }
}

@Composable
internal fun CenteredSpinner(label: String? = null, delayMs: Long = 0) {
    val colors = SeerflixTokens.colors
    // Most loads are instant now (cached lists); a short delay avoids a spinner flash.
    var visible by remember { mutableStateOf(delayMs == 0L) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) {
            delay(delayMs)
            visible = true
        }
    }
    if (!visible) return
    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator(color = colors.accent, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
        label?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = colors.textSecondary, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(max = 460.dp))
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, message: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = SeerflixTokens.colors
    val cancelFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            delay(60)
            runCatching { cancelFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, RoundedCornerShape(14.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (message.isNotBlank()) Text(message, color = colors.textSecondary, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Cancel is focused first so a stray OK press doesn't delete anything.
                ActionButton(S.iptvCancel, primary = false, modifier = Modifier.focusRequester(cancelFocus), onClick = onDismiss)
                ActionButton(confirmLabel, primary = true, onClick = onConfirm)
            }
        }
    }
}

@Composable
internal fun EmptyBox(text: String) {
    val colors = SeerflixTokens.colors
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = colors.textSecondary, fontSize = 15.sp, modifier = Modifier.widthIn(max = 480.dp))
    }
}

@Composable
private fun ErrorBox(text: String, onRetry: () -> Unit) {
    val colors = SeerflixTokens.colors
    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(text, color = colors.textPrimary, fontSize = 15.sp, modifier = Modifier.widthIn(max = 480.dp))
        Spacer(Modifier.height(12.dp))
        ActionButton(S.iptvTryAgain, primary = true, onClick = onRetry)
    }
}

/** Takes focus once if this item opened the player (see [LocalFocusRestore]). */
@Composable
private fun Modifier.restoreFocus(key: String?): Modifier {
    if (key == null) return this
    val restore = LocalFocusRestore.current
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (restore.value == key) {
            delay(60)
            runCatching { requester.requestFocus() }
            restore.value = null
        }
    }
    return this.focusRequester(requester)
}

internal fun timeRange(p: IptvProgramme): String {
    val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
    return "${fmt.format(Date(p.startEpochSec * 1000))} – ${fmt.format(Date(p.endEpochSec * 1000))}"
}

internal fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
