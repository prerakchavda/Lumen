package com.seerflix.tv.feature.iptv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seerflix.tv.core.i18n.LocalStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** UI strings for the profile's language. */
internal val S: UiStrings
    @Composable
    @ReadOnlyComposable
    get() = LocalStrings.current

/**
 * Key of the item that opened the player; when the hub comes back on screen that item takes focus
 * again (Navigation re-creates the screen, so focus would otherwise be lost).
 */
internal val LocalFocusRestore = androidx.compose.runtime.staticCompositionLocalOf { mutableStateOf<String?>(null) }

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
            history = state.history,
            onSetWatched = { ep, watched -> viewModel.setWatched(detail, ep, watched) },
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
            state.error != null -> Text(
                state.error,
                color = colors.textSecondary,
                fontSize = 16.sp,
                modifier = Modifier.align(Alignment.Center)
            )
            else -> CenteredSpinner()
        }
    }
    state.seriesDetail?.let { detail ->
        SeriesDetailDialog(
            detail = detail,
            loading = state.detailLoading,
            selectedSeason = state.selectedSeason,
            resumeByKey = state.resumeByKey,
            history = state.history,
            onSetWatched = { ep, watched -> viewModel.setWatched(detail, ep, watched) },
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
            delay(FOCUS_SETTLE_MS)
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
        val past = programme.endEpochSec <= System.currentTimeMillis() / MS_PER_SECOND
        ProgrammeDialog(
            channel = channel,
            programme = programme,
            onWatchChannel = {
                programmeDialog = null
                watchChannel(channel)
            },
            onWatchCatchup = if (past && channel.hasArchive) {
                {
                    programmeDialog = null
                    restore.value = "live:${channel.streamId}"
                    viewModel.playCatchup(channel, programme)
                    onPlay()
                }
            } else {
                null
            },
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
            delay(FOCUS_SETTLE_MS)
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
                if (event.type != KeyEventType.KeyDown || state.section != IptvSection.LIVE ||
                    searchEditing
                ) {
                    return@onPreviewKeyEvent false
                }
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
                                    actions = IptvGuideActions(
                                        onRequestGroups = {
                                            groupsCollapsedInGuide = false
                                            scope.launch {
                                                delay(FOCUS_SETTLE_MS)
                                                runCatching { groupsFocus.requestFocus() }
                                            }
                                        },
                                        onWatch = watchChannel,
                                        onProgramme = { channel, programme -> programmeDialog = channel to programme }
                                    )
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
