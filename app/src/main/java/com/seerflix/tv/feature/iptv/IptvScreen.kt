package com.seerflix.tv.feature.iptv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
            .background(TiviPalette.canvasBrush)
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
    val groupsFocus = remember { FocusRequester() }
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
    // Navigation rail & search state.
    var railFocused by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchEditing by remember { mutableStateOf(false) }
    var groupsCollapsedInGuide by remember { mutableStateOf(false) }
    LaunchedEffect(state.showGuide) {
        if (!state.showGuide) groupsCollapsedInGuide = false
    }
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            delay(60)
            runCatching { searchFocus.requestFocus() }
        }
    }

    // Remote number keys on Live TV: type a channel number, it tunes after a short pause.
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
    LaunchedEffect(state.section, state.previewEnabled, state.signedIn) {
        if (!state.signedIn || state.section != IptvSection.LIVE || !state.previewEnabled) {
            viewModel.stopPreview()
        }
    }
    LaunchedEffect(Unit) {
        if (initialFocusDone || restore.value != null) return@LaunchedEffect
        delay(80)
        runCatching { sectionFocus.requestFocus() }
        initialFocusDone = true
    }

    val showGroups = !state.showGuide || !groupsCollapsedInGuide || railFocused
    val groupsWidth by animateDpAsState(
        targetValue = if (showGroups) 212.dp else 0.dp,
        animationSpec = tween(durationMillis = 180),
        label = "groupsWidth"
    )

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
        Row(modifier = Modifier.fillMaxSize()) {
            // TiviMate-style collapsible left icon rail.
            TiviMateNavRail(
                state = state,
                expanded = railFocused,
                sectionFocus = sectionFocus,
                onRailFocusChanged = { railFocused = it },
                onSelectSection = { section ->
                    groupsCollapsedInGuide = false
                    viewModel.selectSection(section)
                },
                onOpenSearch = {
                    searchOpen = true
                    runCatching { searchFocus.requestFocus() }
                },
                onRefresh = viewModel::refreshAll,
                onAccount = { viewModel.showAccount(true) }
            )

            // Slim collapsible groups drawer (hides automatically while navigating the full EPG grid).
            if (groupsWidth > 4.dp) {
                CategoryList(
                    state = state,
                    viewModel = viewModel,
                    groupsFocus = groupsFocus,
                    onCategoryFocused = { groupsCollapsedInGuide = false },
                    modifier = Modifier
                        .width(groupsWidth)
                        .fillMaxHeight()
                        .padding(top = 14.dp, bottom = 14.dp, start = 12.dp)
                )
            }

            // Main content area: header + live list / EPG guide / movies / series.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 14.dp, end = 24.dp, top = 14.dp, bottom = 10.dp)
            ) {
                val stale = state.itemsKey != state.listKey
                val searchToSearch = state.query.isNotBlank() && state.itemsKey?.contains("|q:") == true
                val showSpinner = state.error == null && (state.itemsKey == null || (stale && !searchToSearch))
                ContentHeader(
                    state = state,
                    viewModel = viewModel,
                    busy = state.loading && !showSpinner,
                    searchOpen = searchOpen || state.query.isNotEmpty(),
                    searchFocus = searchFocus,
                    onSearchSubmit = {
                        keyboard?.hide()
                        viewModel.submitSearch()
                        focusResultsPending = state.query.isNotBlank()
                    },
                    onClearSearch = {
                        viewModel.clearSearch()
                        searchOpen = false
                    },
                    onSearchEditingChanged = { searchEditing = it }
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onFocusChanged { focusState ->
                            if (state.showGuide && focusState.hasFocus) {
                                groupsCollapsedInGuide = true
                            }
                        }
                ) {
                    when {
                        state.error != null -> ErrorBox(state.error, onRetry = viewModel::refreshAll)
                        showSpinner -> CenteredSpinner(label = loadingLabel(state, S), delayMs = 150)
                        else -> when (state.section) {
                            IptvSection.LIVE -> if (state.showGuide) {
                                IptvGuide(
                                    state = state,
                                    viewModel = viewModel,
                                    firstResult = firstResult,
                                    groupsCollapsed = groupsCollapsedInGuide,
                                    onRequestGroups = {
                                        groupsCollapsedInGuide = false
                                        scope.launch {
                                            delay(60)
                                            runCatching { groupsFocus.requestFocus() }
                                        }
                                    },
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

        // Number being typed / not found.
        val overlay = typedNumber.ifEmpty { null } ?: numberMessage
        if (overlay != null) {
            Text(
                overlay,
                color = TiviPalette.textPrimary,
                fontSize = if (typedNumber.isNotEmpty()) 40.sp else 18.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 64.dp, end = 36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TiviPalette.panelBg)
                    .border(1.5.dp, colors.accent, RoundedCornerShape(12.dp))
                    .padding(horizontal = 22.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun TiviMateNavRail(
    state: IptvUiState,
    expanded: Boolean,
    sectionFocus: FocusRequester,
    onRailFocusChanged: (Boolean) -> Unit,
    onSelectSection: (IptvSection) -> Unit,
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit,
    onAccount: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val railWidth by animateDpAsState(
        targetValue = if (expanded) 192.dp else 64.dp,
        animationSpec = tween(durationMillis = 160),
        label = "railWidth"
    )
    val hasWarning = subscriptionWarningText(state) != null

    Row(
        modifier = Modifier
            .width(railWidth)
            .fillMaxHeight()
            .background(TiviPalette.railBg)
            .onFocusChanged { onRailFocusChanged(it.hasFocus) }
            .focusGroup()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 18.dp, horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Brand header.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.accent.copy(alpha = 0.2f))
                        .border(1.dp, colors.accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                ) {
                    Icon(Icons.Filled.LiveTv, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                }
                if (expanded) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        S.iptvTitle,
                        color = TiviPalette.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            NavRailItem(
                icon = Icons.Filled.Search,
                label = when (state.section) {
                    IptvSection.LIVE -> S.iptvSearchChannels
                    IptvSection.MOVIES -> S.iptvSearchMovies
                    IptvSection.SERIES -> S.iptvSearchSeries
                },
                selected = state.query.isNotEmpty(),
                expanded = expanded,
                onClick = onOpenSearch
            )

            Spacer(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp).height(1.dp).background(TiviPalette.hairline))

            IptvSection.entries.forEach { section ->
                val icon = when (section) {
                    IptvSection.LIVE -> Icons.Filled.Tv
                    IptvSection.MOVIES -> Icons.Filled.Movie
                    IptvSection.SERIES -> Icons.Filled.VideoLibrary
                }
                val label = when (section) {
                    IptvSection.LIVE -> S.iptvSectionLive
                    IptvSection.MOVIES -> S.iptvSectionMovies
                    IptvSection.SERIES -> S.iptvSectionSeries
                }
                NavRailItem(
                    icon = icon,
                    label = label,
                    selected = state.section == section,
                    expanded = expanded,
                    modifier = if (state.section == section) Modifier.focusRequester(sectionFocus) else Modifier,
                    onClick = { onSelectSection(section) }
                )
            }

            Spacer(Modifier.weight(1f))
            Spacer(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp).height(1.dp).background(TiviPalette.hairline))

            NavRailItem(
                icon = Icons.Filled.Refresh,
                label = S.iptvRefresh,
                selected = false,
                expanded = expanded,
                onClick = onRefresh
            )
            NavRailItem(
                icon = Icons.Filled.Settings,
                label = S.iptvAccount,
                selected = false,
                expanded = expanded,
                badgeDot = hasWarning,
                onClick = onAccount
            )
        }
        // Subtle right hairline border separating the rail from groups/guide.
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TiviPalette.hairline))
    }
}

@Composable
private fun NavRailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    badgeDot: Boolean = false,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(
                when {
                    focused -> TiviPalette.rowFocused
                    selected -> colors.accent.copy(alpha = 0.16f)
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) colors.accent else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Box {
            Icon(
                icon,
                contentDescription = label,
                tint = when {
                    focused -> TiviPalette.textPrimary
                    selected -> colors.accent
                    else -> TiviPalette.textSecondary
                },
                modifier = Modifier.size(20.dp)
            )
            if (badgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(TiviPalette.liveRed)
                )
            }
        }
        if (expanded) {
            Spacer(Modifier.width(12.dp))
            Text(
                label,
                color = when {
                    focused -> TiviPalette.textPrimary
                    selected -> colors.accent
                    else -> TiviPalette.textSecondary
                },
                fontSize = 14.sp,
                fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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

@Composable
private fun subscriptionWarningText(state: IptvUiState): String? {
    val info = state.accountInfo ?: return null
    val nowSec = System.currentTimeMillis() / 1000
    return info.expiresAtEpochSec?.let { exp ->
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
}

/** Next to the title: the line is about to run out, or every connection is in use. */
@Composable
private fun SubscriptionWarning(state: IptvUiState) {
    val colors = SeerflixTokens.colors
    val text = subscriptionWarningText(state) ?: return
    Spacer(Modifier.width(10.dp))
    TechBadge(
        text = text,
        background = colors.accent.copy(alpha = 0.22f),
        textColor = TiviPalette.textPrimary,
        borderColor = colors.accent.copy(alpha = 0.6f)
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

/** Sleek TiviMate header bar above the list / guide: active group, count, inline search, view toggles, and clock. */
@Composable
private fun ContentHeader(
    state: IptvUiState,
    viewModel: IptvViewModel,
    busy: Boolean,
    searchOpen: Boolean,
    searchFocus: FocusRequester,
    onSearchSubmit: () -> Unit,
    onClearSearch: () -> Unit,
    onSearchEditingChanged: (Boolean) -> Unit
) {
    val colors = SeerflixTokens.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(36.dp).focusGroup()
        ) {
            Text(
                if (state.query.isNotBlank()) S.iptvResultsFor.format(state.query.trim())
                else state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name.orEmpty(),
                color = TiviPalette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.2f, fill = false)
            )
            if (state.itemsKey == state.listKey && state.error == null) {
                Spacer(Modifier.width(8.dp))
                TechBadge(
                    text = java.text.NumberFormat.getIntegerInstance().format(itemCount(state)),
                    textColor = TiviPalette.textSecondary
                )
            }
            SubscriptionWarning(state)
            if (busy) {
                Spacer(Modifier.width(10.dp))
                CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.weight(1f))
            if (state.section == IptvSection.LIVE) {
                SmallButton(
                    label = S.iptvViewList,
                    primary = !state.showGuide,
                    icon = Icons.Filled.ViewList
                ) { viewModel.setLiveView(IptvLiveView.LIST) }
                Spacer(Modifier.width(6.dp))
                SmallButton(
                    label = S.iptvViewGuide,
                    primary = state.showGuide,
                    icon = Icons.Filled.GridView
                ) { viewModel.setLiveView(IptvLiveView.GUIDE) }
                Spacer(Modifier.width(6.dp))
                SmallButton(
                    label = if (state.previewEnabled) "Preview" else "Preview Off",
                    primary = state.previewEnabled,
                    icon = if (state.previewEnabled) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                ) { viewModel.setPreviewEnabled(!state.previewEnabled) }
            }
            if (state.sortApplies && !state.showGuide) {
                Spacer(Modifier.width(6.dp))
                SmallButton(sortLabel(state.sort), primary = false, icon = Icons.Filled.Sort, onClick = viewModel::cycleSort)
            }
            if (!state.showGuide) {
                Spacer(Modifier.width(14.dp))
                LiveClock(fontSize = 16.sp)
            }
        }
        AnimatedVisibility(visible = searchOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                SearchField(
                    value = state.query,
                    onValueChange = viewModel::updateQuery,
                    placeholder = when (state.section) {
                        IptvSection.LIVE -> S.iptvSearchChannels
                        IptvSection.MOVIES -> S.iptvSearchMovies
                        IptvSection.SERIES -> S.iptvSearchSeries
                    },
                    onSearch = onSearchSubmit,
                    focusRequester = searchFocus,
                    onEditingChanged = onSearchEditingChanged,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconPill(Icons.Filled.Close, S.iptvClearSearch, onClick = onClearSearch)
            }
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
private fun CategoryList(
    state: IptvUiState,
    viewModel: IptvViewModel,
    groupsFocus: FocusRequester,
    onCategoryFocused: () -> Unit,
    modifier: Modifier
) {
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
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TiviPalette.panelBg)
            .border(1.dp, TiviPalette.hairline, RoundedCornerShape(12.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                when (state.section) {
                    IptvSection.LIVE -> S.iptvSectionLive
                    IptvSection.MOVIES -> S.iptvSectionMovies
                    IptvSection.SERIES -> S.iptvSectionSeries
                }.uppercase(),
                color = colors.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                state.categories.size.toString(),
                color = TiviPalette.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            items(state.categories, key = { it.id }) { cat ->
                val selected = cat.id == state.selectedCategoryId && state.query.isBlank()
                val pinned = !cat.virtual && IptvRepository.categoryKey(state.section, cat.id) in state.pinnedCategories
                ListRow(
                    selected = selected,
                    modifier = if (selected) Modifier.focusRequester(groupsFocus) else Modifier,
                    onClick = { viewModel.selectCategory(cat.id) },
                    onLongClick = if (cat.virtual) null else ({ menuFor = cat }),
                    onFocused = onCategoryFocused,
                    verticalPadding = 8.dp
                ) { focused ->
                    Text(
                        text = cat.name,
                        color = when {
                            focused -> TiviPalette.textPrimary
                            selected -> colors.accent
                            cat.virtual -> TiviPalette.textPrimary
                            else -> TiviPalette.textSecondary
                        },
                        fontSize = 13.sp,
                        fontWeight = if (cat.virtual || selected || focused) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (pinned) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = null,
                            tint = if (focused) colors.accent else TiviPalette.textMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    state.categoryCounts[cat.id]?.let { n ->
                        Text(
                            countFormat.format(n),
                            color = if (focused) TiviPalette.textSecondary else TiviPalette.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }
                if (cat.id == IptvVirtualCategory.ALL) {
                    Spacer(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).height(1.dp).background(TiviPalette.hairline))
                }
            }
        }
        // Subtle footer hint.
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Text(
            (if (state.section == IptvSection.SERIES && state.selectedCategoryId == IptvVirtualCategory.CONTINUE && state.query.isBlank()) {
                S.iptvHoldToRemove
            } else S.iptvHoldToFavorite) + "\n" + S.iptvCategoryHint,
            color = TiviPalette.textMuted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
    val activeLiveId by viewModel.sharedPlayer.activeLiveStreamId.collectAsStateWithLifecycle()
    var focusedChannel by remember(state.channels) {
        mutableStateOf(
            activeLiveId?.let { id -> state.channels.firstOrNull { it.streamId == id } }
                ?: state.channels.firstOrNull()
        )
    }
    LaunchedEffect(activeLiveId, state.channels) {
        val playing = activeLiveId?.let { id -> state.channels.firstOrNull { it.streamId == id } }
        if (playing != null && focusedChannel?.streamId != playing.streamId) {
            focusedChannel = playing
        }
    }
    val listState = androidx.compose.runtime.saveable.rememberSaveable(state.itemsKey, saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState()
    }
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
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(12.dp))
                .background(TiviPalette.panelBg.copy(alpha = 0.65f))
                .border(1.dp, TiviPalette.hairline, RoundedCornerShape(12.dp))
                .focusRestorer()
                .focusGroup(),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            itemsIndexed(state.channels, key = { _, it -> it.streamId }) { index, channel ->
                val fav = IptvRepository.favoriteKey(IptvSection.LIVE, channel.streamId) in state.favorites
                val now = epg[channel.streamId]?.firstOrNull { it.endEpochSec > nowSec && it.startEpochSec <= nowSec }
                LaunchedEffect(channel.streamId) {
                    delay(400)
                    viewModel.requestRowEpg(channel)
                }
                ListRow(
                    selected = focusedChannel?.streamId == channel.streamId,
                    modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier,
                    restoreKey = "live:${channel.streamId}",
                    onClick = { watch(channel) },
                    onLongClick = { viewModel.toggleFavorite(IptvSection.LIVE, channel.streamId) },
                    onFocused = {
                        focusedChannel = channel
                        viewModel.onChannelFocused(channel)
                    },
                    verticalPadding = 7.dp
                ) { focused ->
                    Text(
                        text = if (channel.number > 0) channel.number.toString() else "",
                        color = if (focused) colors.accent else TiviPalette.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(40.dp)
                    )
                    ChannelLogo(channel.logoUrl, size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            channel.name,
                            color = TiviPalette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (now != null) {
                            Spacer(Modifier.height(1.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    now.title,
                                    color = if (focused) TiviPalette.textPrimary.copy(alpha = 0.85f) else TiviPalette.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                remainingLabel(now.endEpochSec, nowSec)?.let { rem ->
                                    Spacer(Modifier.width(8.dp))
                                    Text(rem, color = TiviPalette.textMuted, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            ProgressBar(
                                now.progress(nowSec),
                                Modifier.width(160.dp),
                                track = Color.White.copy(alpha = 0.12f),
                                height = 3.dp
                            )
                        }
                    }
                    if (channel.hasArchive) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = S.iptvCatchup,
                            tint = if (focused) colors.accent else TiviPalette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    if (fav) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = S.iptvFavorite,
                            tint = TiviPalette.gold,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        ChannelPreview(
            channel = focusedChannel,
            programmes = focusedChannel?.let { ch -> epg[ch.streamId]?.filter { it.endEpochSec > nowSec } },
            isFavorite = focusedChannel?.let { IptvRepository.favoriteKey(IptvSection.LIVE, it.streamId) in state.favorites } == true,
            viewModel = viewModel,
            previewEnabled = state.previewEnabled,
            previewStopped = previewStopped,
            onWatch = watch,
            onCatchup = { viewModel.openCatchup(it) },
            modifier = Modifier.width(340.dp).fillMaxHeight()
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
            .clip(RoundedCornerShape(12.dp))
            .background(TiviPalette.panelBg)
            .border(1.dp, TiviPalette.hairline, RoundedCornerShape(12.dp))
            .focusGroup()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        if (channel == null) return@Column
        val previewMod = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))
        if (previewEnabled) {
            ChannelPreviewPlayer(
                channel = channel,
                viewModel = viewModel,
                stopped = previewStopped,
                modifier = previewMod
            )
        } else {
            ChannelPreviewPlate(channel = channel, modifier = previewMod)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                channel.name,
                color = TiviPalette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isFavorite) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Filled.Star, contentDescription = S.iptvFavorite, tint = TiviPalette.gold, modifier = Modifier.size(16.dp))
            }
        }
        val tags = listOfNotNull(
            S.iptvCatchupDays.format(channel.archiveDays).takeIf { channel.hasArchive && channel.archiveDays > 0 }
        )
        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { tag ->
                    TechBadge(
                        text = tag,
                        background = colors.accent.copy(alpha = 0.16f),
                        textColor = colors.accent,
                        borderColor = colors.accent.copy(alpha = 0.4f)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton(S.iptvWatch, primary = true) { onWatch(channel) }
            if (channel.hasArchive) SmallButton(S.iptvCatchup, primary = false, icon = Icons.Filled.History) { onCatchup(channel) }
            SmallButton(
                if (isFavorite) S.iptvRemoveFavorite else S.iptvAddFavorite,
                primary = false,
                icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder
            ) { viewModel.toggleFavorite(IptvSection.LIVE, channel.streamId) }
        }
        Spacer(Modifier.height(14.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Spacer(Modifier.height(12.dp))
        when {
            programmes == null -> Text(S.iptvLoadingGuide, color = TiviPalette.textMuted, fontSize = 13.sp)
            programmes.isEmpty() -> Text(S.iptvNoGuide, color = TiviPalette.textMuted, fontSize = 13.sp)
            else -> {
                val nowSec = System.currentTimeMillis() / 1000
                programmes.take(4).forEach { p ->
                    val onAir = p.isOnAir(nowSec)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (onAir) {
                            TechBadge(
                                text = S.iptvNow,
                                background = colors.accent.copy(alpha = 0.22f),
                                textColor = TiviPalette.textPrimary,
                                borderColor = colors.accent.copy(alpha = 0.5f)
                            )
                        }
                        Text(
                            timeRange(p),
                            color = if (onAir) colors.accent else TiviPalette.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (onAir) {
                            remainingLabel(p.endEpochSec, nowSec)?.let { rem ->
                                Text("· $rem", color = TiviPalette.textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        p.title,
                        color = if (onAir) TiviPalette.textPrimary else TiviPalette.textSecondary,
                        fontSize = if (onAir) 15.sp else 14.sp,
                        fontWeight = if (onAir) FontWeight.Bold else FontWeight.Medium
                    )
                    if (onAir) {
                        Spacer(Modifier.height(5.dp))
                        ProgressBar(p.progress(nowSec), Modifier.fillMaxWidth(), track = Color.White.copy(alpha = 0.14f), height = 4.dp)
                        p.description?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, color = TiviPalette.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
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
                                color = TiviPalette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ep.durationSec?.let {
                                Text(formatDuration(it * 1000), color = if (focused) colors.accent else TiviPalette.textMuted, fontSize = 12.sp)
                            }
                            ep.plot?.let {
                                Text(it, color = TiviPalette.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
    SideDrawerDialog(onDismiss = { viewModel.showAccount(false) }, width = 480.dp) {
        LaunchedEffect(editing) {
            delay(60)
            if (!editing) runCatching { first.requestFocus() }
        }
        if (editing) {
            SignInForm(state, viewModel, fullScreen = false)
            ActionButton(S.iptvCancel, primary = false, modifier = Modifier.fillMaxWidth()) { editing = false }
            return@SideDrawerDialog
        }
        Text("IPTV SETTINGS", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(S.iptvAccountTitle, color = TiviPalette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TiviPalette.cardSurface)
                .border(1.dp, TiviPalette.hairline, RoundedCornerShape(10.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(state.formServer, color = TiviPalette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(S.iptvUser.format(state.formUsername), color = TiviPalette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            state.accountInfo?.let { info ->
                val expiry = info.expiresAtEpochSec?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it * 1000)) } ?: S.iptvNever
                Text(S.iptvStatusExpires.format(info.status, expiry), color = TiviPalette.textSecondary, fontSize = 13.sp)
                if (info.maxConnections != null) {
                    Text(S.iptvConnections.format(info.activeConnections ?: 0, info.maxConnections), color = TiviPalette.textSecondary, fontSize = 13.sp)
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
            Text(S.iptvCategoryHint, color = TiviPalette.textMuted, fontSize = 12.sp)
            ActionButton(S.iptvChangeLogin, primary = false, modifier = Modifier.fillMaxWidth()) { editing = true }
            ActionButton(S.iptvSignOut, primary = false, modifier = Modifier.fillMaxWidth()) { viewModel.signOut() }
        }
        ActionButton(S.iptvClose, primary = true, modifier = Modifier.fillMaxWidth()) { viewModel.showAccount(false) }
    }
}

// ---- Small building blocks ------------------------------------------------------------------------------

@Composable
private fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(TiviPalette.canvasBrush)) { content() }
    }
}

@Composable
private fun Backdrop(url: String?) {
    if (url == null) return
    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(), alpha = 0.35f)
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(TiviPalette.canvasBottom, TiviPalette.canvasBottom.copy(alpha = 0.78f), Color.Transparent))
            )
        )
    }
}

@Composable
internal fun ChannelLogo(url: String?, size: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(TiviPalette.logoPlate)
            .border(1.dp, TiviPalette.hairline, shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Filled.Tv, contentDescription = null, tint = TiviPalette.textMuted, modifier = Modifier.size(size / 2))
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
        }
    }
}

@Composable
internal fun ProgressBar(
    progress: Float,
    modifier: Modifier,
    track: Color = Color.White.copy(alpha = 0.16f),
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
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.5.dp)
            .clip(shape)
            .background(
                when {
                    focused -> TiviPalette.rowFocused
                    selected -> colors.accent.copy(alpha = 0.14f)
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) colors.accent else Color.Transparent,
                shape = shape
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
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    focused && selected -> colors.accent
                    focused -> TiviPalette.rowFocused
                    selected -> colors.accent.copy(alpha = 0.24f)
                    else -> TiviPalette.cardSurface
                }
            )
            .border(
                width = if (focused) 1.5.dp else 1.dp,
                color = if (focused || selected) colors.accent else TiviPalette.hairline,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = if (focused || selected) TiviPalette.textPrimary else TiviPalette.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun IconPill(icon: ImageVector, description: String, onClick: () -> Unit) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(shape)
            .background(if (focused) TiviPalette.rowFocused else TiviPalette.cardSurface)
            .border(if (focused) 1.5.dp else 1.dp, if (focused) colors.accent else TiviPalette.hairline, shape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (focused) TiviPalette.textPrimary else TiviPalette.textSecondary,
            modifier = Modifier.size(19.dp)
        )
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
    val shape = RoundedCornerShape(10.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    focused && primary -> colors.accent
                    focused -> TiviPalette.rowFocused
                    primary -> colors.accent.copy(alpha = 0.85f)
                    else -> TiviPalette.cardSurface
                }
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TiviPalette.textPrimary else if (primary) colors.accent else TiviPalette.hairline,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = TiviPalette.textPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = TiviPalette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, modifier: Modifier = Modifier, description: String? = null, onToggle: () -> Unit) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) TiviPalette.rowFocused else TiviPalette.cardSurface)
            .border(if (focused) 1.5.dp else 1.dp, if (focused) colors.accent else TiviPalette.hairline, shape)
            .onFocusChanged { focused = it.isFocused }
            .tvClickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TiviPalette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            description?.let { Text(it, color = TiviPalette.textMuted, fontSize = 12.sp, lineHeight = 16.sp) }
        }
        Spacer(Modifier.width(10.dp))
        TechBadge(
            text = if (checked) S.iptvOn else S.iptvOff,
            background = if (checked) colors.matchGreen.copy(alpha = 0.2f) else TiviPalette.badgeBg,
            textColor = if (checked) colors.matchGreen else TiviPalette.textMuted,
            borderColor = if (checked) colors.matchGreen.copy(alpha = 0.5f) else TiviPalette.hairline
        )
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
