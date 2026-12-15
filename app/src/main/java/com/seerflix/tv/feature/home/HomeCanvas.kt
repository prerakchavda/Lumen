package com.seerflix.tv.feature.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.ReadyRequestAlert
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.theme.NavLayoutStyle
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/** D-pad Down (key down) anywhere in a nav bar runs [onMoveDown]; consumed only if it moved focus. */
internal fun Modifier.onNavDown(onMoveDown: () -> Boolean): Modifier = onKeyEvent { event ->
    event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && onMoveDown()
}

/** Height of the Netflix top tab bar that floats over the banner. */
internal val NETFLIX_TOP_TABS_HEIGHT = 64.dp

/**
 * D-pad scrolling for the vertical Home list.
 *
 * - Top of the page: anything that is fully visible with the list scrolled to the very top (hero
 *   buttons, the first row) keeps the list at the top, so on launch you see the banner AND the
 *   whole first row.
 * - Further down, the focused row is parked just below the compact info header ([pivotPx]), so
 *   every Down/Up press scrolls by exactly one row (Netflix-style).
 */
private val TV_VERTICAL_SCROLL_SPRING: AnimationSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 320f
)

private val TV_HORIZONTAL_SCROLL_SPRING: AnimationSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 360f
)

@OptIn(ExperimentalFoundationApi::class)
@Stable
private class HomeListBringIntoViewSpec(
    private val listState: LazyListState,
    private val pivotPx: Float,
    private val reduceMotion: Boolean = false
) : BringIntoViewSpec {
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override val scrollAnimationSpec: AnimationSpec<Float>
        get() = if (reduceMotion) snap() else TV_VERTICAL_SCROLL_SPRING

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (listState.firstVisibleItemIndex == 0) {
            val scrolled = listState.firstVisibleItemScrollOffset.toFloat()
            val absoluteBottom = offset + scrolled + size
            if (absoluteBottom <= containerSize) return -scrolled
        }
        val pivot = pivotPx.coerceAtMost(containerSize * 0.5f)
        // Too tall to fit below the pivot: align its bottom with the viewport end instead.
        val target = if (size <= containerSize && containerSize - pivot < size) containerSize - size else pivot
        return offset - target
    }
}

/**
 * Wraps the platform TV [BringIntoViewSpec] to preserve Android TV pivot positioning while
 * replacing Compose's stiff default scroll curve with a critically-damped TV spring.
 */
@OptIn(ExperimentalFoundationApi::class)
@Stable
private class TvHorizontalBringIntoViewSpec(
    private val delegate: BringIntoViewSpec,
    private val reduceMotion: Boolean = false
) : BringIntoViewSpec {
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override val scrollAnimationSpec: AnimationSpec<Float>
        get() = if (reduceMotion) snap() else TV_HORIZONTAL_SCROLL_SPRING

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        delegate.calculateScrollDistance(offset, size, containerSize)
}

/** Height of the info header that replaces the banner once you scroll into the rows. */
internal val COMPACT_HEADER_HEIGHT = 150.dp

/** Row title + spacing above a row's cards (see CatalogRowSection). */
private val ROW_TITLE_ALLOWANCE = 48.dp

/**
 * Scroll offset while item 0 (the hero billboard) is still partially visible past which its title
 * and metadata have scrolled off the top, so the compact info header takes over and the floating
 * top tabs fade out.
 */
private val HERO_SCROLLED_AWAY_THRESHOLD = 40.dp

internal fun isHeroScrolledAway(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    hasHero: Boolean,
    thresholdPx: Int
): Boolean = firstVisibleItemIndex > 0 || (hasHero && firstVisibleItemScrollOffset > thresholdPx)

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun HomeMainCanvas(
    state: HomeUiState,
    featuredStateFlow: kotlinx.coroutines.flow.StateFlow<FeaturedHeroState>? = null,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onPlayDirect: (String) -> Unit,
    onRefresh: () -> Unit,
    onTogglePreviewMute: () -> Unit,
    onItemFocused: (UnifiedMediaItem) -> Unit,
    onSelectTab: (HomeTab) -> Unit,
    onSelectGenre: (GenreFilterOption) -> Unit,
    onSelectAvailabilityFilter: (AvailabilityFilter) -> Unit,
    onToggleFeaturedMyList: () -> Unit,
    onOpenContinueWatchingOptions: (UnifiedMediaItem) -> Unit,
    onOpenPosterOptions: (UnifiedMediaItem) -> Unit,
    onOpenCollection: (boxSetId: String, title: String, tmdbCollectionId: Int?) -> Unit,
    onPlayReadyAlert: (ReadyRequestAlert) -> Unit,
    onDismissReadyAlert: (Int) -> Unit,
    onBackToNav: () -> Unit = {},
    /** Whether anything on Home (nav included) holds focus. */
    homeHasFocus: () -> Boolean = { true },
    contentEntry: HomeContentEntry? = null,
    previewHttpClient: OkHttpClient? = null,
    extraActions: HomeExtraActions = HomeExtraActions(),
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val scope = rememberCoroutineScope()
    val hasBackDispatcher = LocalOnBackPressedDispatcherOwner.current != null

    // Duplicate row ids would crash LazyColumn ("Key was already used").
    val rows = remember(state.rows) { state.rows.distinctBy { it.id } }
    // Precompute Top-10 rank lookup once per catalog update instead of scanning rows on every focus.
    val top10RankById = remember(rows) {
        buildMap {
            rows.forEach { row ->
                if (row.style == RowStyle.TOP_10) {
                    row.items.forEachIndexed { idx, item -> putIfAbsent(item.id, idx + 1) }
                }
            }
        }
    }

    // --- D-pad focus bookkeeping -------------------------------------------------------------
    // Key of the last focused card; saveable so it survives navigating to Details and back.
    // Held as a raw State (not delegated) and only written from focus callbacks so focus moves
    // don't recompose this whole canvas.
    val lastFocusedCardKey = rememberSaveable { mutableStateOf<String?>(null) }
    // Non-null only when Home re-enters composition with a saved focus target (Back from Details/Player).
    val restoreFocusKey = remember { Snapshot.withoutReadObservation { lastFocusedCardKey.value } }
    val restoreFocusRequester = remember { FocusRequester() }
    val heroFocusRequester = remember { FocusRequester() }
    // Movies / TV Shows / New & Popular: the filter chips are the top of the page when there is no banner.
    val filterBarFocusRequester = remember { FocusRequester() }
    // The first row (entered at its first card): fallback when there is neither a hero nor a filter bar.
    val firstCardFocusRequester = remember { FocusRequester() }
    var initialFocusHandled by rememberSaveable { mutableStateOf(false) }
    var contentHasFocus by remember { mutableStateOf(false) }
    val onCardFocused = remember<(String) -> Unit> { { cardKey -> lastFocusedCardKey.value = cardKey } }

    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    // Hoisted out of the list branch so it survives a visit to Collections / Live TV.
    // Pre-compose upcoming rows ahead of vertical scroll so pressing D-pad Down doesn't stall.
    val listState = rememberLazyListState(
        prefetchStrategy = remember { LazyListPrefetchStrategy(nestedPrefetchItemCount = 3) }
    )
    val density = androidx.compose.ui.platform.LocalDensity.current
    val heroScrollThresholdPx = remember(density) { with(density) { HERO_SCROLLED_AWAY_THRESHOLD.roundToPx() } }
    val hasHero = state.featuredItem != null

    // Scrolled into the rows (including partial scroll of the tall hero on Movies / TV Shows),
    // only the compact header shows the featured title: tell the VM so it doesn't fetch / decode
    // trailers nobody can see, and fade out the floating Netflix top tabs.
    val onHeroVisibilityChanged by rememberUpdatedState(extraActions.onHeroVisibilityChanged)
    val currentHasHero by rememberUpdatedState(hasHero)
    LaunchedEffect(listState, heroScrollThresholdPx) {
        snapshotFlow {
            !isHeroScrolledAway(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                hasHero = currentHasHero,
                thresholdPx = heroScrollThresholdPx
            )
        }
            .distinctUntilChanged()
            .collect { onHeroVisibilityChanged(it) }
    }

    val focusTop: suspend () -> Boolean = {
        withFrameNanos { }
        withFrameNanos { }
        // The banner's Play button (or the top filter bar when there is no banner): it is not
        // inside a recycled row, so it is always the real top of the page at scroll offset 0.
        runCatching { heroFocusRequester.requestFocus() }.getOrDefault(false) ||
            runCatching { filterBarFocusRequester.requestFocus() }.getOrDefault(false) ||
            runCatching { firstCardFocusRequester.requestFocus() }.getOrDefault(false)
    }

    // Restore focus to the card the user left from instead of dumping it on the hero / nothing.
    // Coming back with no saved card (e.g. the player was opened from a Watch Next/deep link)
    // lands at the top of the page.
    LaunchedEffect(Unit) {
        if (restoreFocusKey == null && !initialFocusHandled) return@LaunchedEffect
        withFrameNanos { }
        val restored = restoreFocusKey != null &&
            runCatching { restoreFocusRequester.requestFocus(FocusDirection.Enter) }.getOrDefault(false)
        // Live TV / Collections have neither a hero nor a first row: fall back to the nav, so
        // something has focus (and Back doesn't go straight to the system and close the app).
        if (!restored && !focusTop()) onBackToNav()
    }
    // One-shot initial focus once the first load settles: start at the top of the screen
    // (hero banner CTA, or filter bar / first row if there is no banner) so the list stays at
    // scroll offset 0 instead of scrolling down to bring the first row into view.
    LaunchedEffect(state.isLoading) {
        if (state.isLoading || initialFocusHandled || restoreFocusKey != null) return@LaunchedEffect
        initialFocusHandled = true
        if (!focusTop() && state.errorMessage == null) onBackToNav()
    }

    // --- Per-tab scroll memory & silky GPU opacity glide on tab switch --------------------
    val tabScroll = remember { mutableMapOf<HomeTab, Pair<Int, Int>>() }
    var shownTab by remember { mutableStateOf(state.activeTab) }
    var pendingRestoreTab by remember { mutableStateOf<HomeTab?>(null) }
    val tabFadeAlpha = remember { Animatable(1f) }
    LaunchedEffect(state.activeTab) {
        if (shownTab == state.activeTab) return@LaunchedEffect
        tabScroll[shownTab] = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        shownTab = state.activeTab
        val saved = tabScroll[state.activeTab]
        if (rows.isNotEmpty() || saved == null) {
            val (index, offset) = saved ?: (0 to 0)
            runCatching { listState.scrollToItem(index, offset) }
            pendingRestoreTab = null
        } else {
            pendingRestoreTab = state.activeTab
        }
        if (!reduceMotion) {
            tabFadeAlpha.snapTo(0.88f)
            tabFadeAlpha.animateTo(1f, tween(110, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(pendingRestoreTab, rows.isNotEmpty()) {
        val tab = pendingRestoreTab ?: return@LaunchedEffect
        if (rows.isEmpty()) return@LaunchedEffect
        pendingRestoreTab = null
        val (index, offset) = tabScroll[tab] ?: (0 to 0)
        runCatching { listState.scrollToItem(index, offset) }
    }

    // Back: Collections -> Movies; deep in the rows -> back to the top of the page;
    // at the top -> the nav. Only a Back from the nav exits the app.
    if (hasBackDispatcher) {
        BackHandler(enabled = contentHasFocus) {
            when {
                state.activeTab == HomeTab.COLLECTIONS -> {
                    onSelectTab(HomeTab.MOVIES)
                    onBackToNav()
                }
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 -> {
                    scope.launch {
                        listState.scrollToItem(0)
                        if (!focusTop()) onBackToNav()
                    }
                }
                else -> onBackToNav()
            }
        }
    }

    val hasContentForTab = when (state.activeTab) {
        HomeTab.COLLECTIONS -> state.collections.isNotEmpty()
        HomeTab.LIVE_TV -> state.liveTvChannels.isNotEmpty()
        else -> state.rows.isNotEmpty()
    }

    // A load that swaps the rows for a spinner removes the focused card (e.g. the Collections
    // chip, a genre chip). Put focus back on the new content once it arrives instead of leaving
    // the remote pointing at nothing.
    val collectionsFocusRequester = remember { FocusRequester() }
    val liveTvFocusRequester = remember { FocusRequester() }
    if (contentEntry != null) {
        SideEffect {
            contentEntry.focusContent = {
                fun FocusRequester.tryFocus() = runCatching { requestFocus() }.getOrDefault(false)
                when (state.activeTab) {
                    HomeTab.COLLECTIONS -> collectionsFocusRequester.tryFocus()
                    HomeTab.LIVE_TV -> liveTvFocusRequester.tryFocus()
                    else -> {
                        val moved = heroFocusRequester.tryFocus() ||
                            filterBarFocusRequester.tryFocus() ||
                            firstCardFocusRequester.tryFocus()
                        if (!moved && (
                                listState.firstVisibleItemIndex > 0 ||
                                    listState.firstVisibleItemScrollOffset > 0
                                )
                        ) {
                            // The nav was forced on while scrolled into the rows: the top of the page
                            // isn't composed, so scroll back to it first.
                            scope.launch {
                                runCatching { listState.scrollToItem(0) }
                                focusTop()
                            }
                            true
                        } else {
                            moved
                        }
                    }
                }
            }
        }
    }
    // Set from the focus callback: by the time an effect runs, the focused card is already gone.
    var refocusAfterLoad by remember { mutableStateOf(false) }
    val showsSpinner = state.isLoading && !hasContentForTab
    val currentShowsSpinner by rememberUpdatedState(showsSpinner)
    LaunchedEffect(state.isLoading, hasContentForTab) {
        if (state.isLoading || !refocusAfterLoad) return@LaunchedEffect
        refocusAfterLoad = false
        withFrameNanos { }
        withFrameNanos { }
        // The user may have gone to the nav meanwhile; only fill a focus vacuum.
        if (contentHasFocus || homeHasFocus()) return@LaunchedEffect
        val ok = when (state.activeTab) {
            HomeTab.COLLECTIONS ->
                runCatching { collectionsFocusRequester.requestFocus() }.getOrDefault(false)
            HomeTab.LIVE_TV -> false
            else -> runCatching { heroFocusRequester.requestFocus() }.getOrDefault(false) ||
                runCatching { filterBarFocusRequester.requestFocus() }.getOrDefault(false) ||
                runCatching { firstCardFocusRequester.requestFocus() }.getOrDefault(false)
        }
        if (!ok) onBackToNav()
    }

    Box(
        modifier = modifier
            .graphicsLayer { alpha = tabFadeAlpha.value }
            .onFocusChanged {
                if (contentHasFocus && !it.hasFocus && currentShowsSpinner) refocusAfterLoad = true
                contentHasFocus = it.hasFocus
            }
    ) {
        when {
            // Per-tab check: switching to Collections / Live TV used to flash their
            // "nothing found" empty state while the request was still in flight.
            state.isLoading && !hasContentForTab -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = colors.accent)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = strings.homeLoadingHub.format(spec.preset.displayName),
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )
                }
            }
            state.errorMessage != null && !hasContentForTab -> {
                val retryFocusRequester = remember { FocusRequester() }
                LaunchedEffect(state.errorMessage) {
                    // Nothing else is focusable here; make sure the remote lands on Retry.
                    withFrameNanos { }
                    runCatching { retryFocusRequester.requestFocus() }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        color = colors.accent,
                        fontSize = 15.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(14.dp))
                    NavRailItem(
                        icon = Icons.Filled.Refresh,
                        label = strings.commonRetry,
                        expanded = true,
                        selected = false,
                        onClick = onRefresh,
                        modifier = Modifier
                            .width(160.dp)
                            .focusRequester(retryFocusRequester)
                    )
                }
            }
            state.activeTab == HomeTab.COLLECTIONS -> {
                CollectionsHubContent(
                    collections = state.collections,
                    onOpenCollection = { col ->
                        onOpenCollection(col.id, col.name, col.tmdbCollectionId)
                    },
                    firstCardFocusRequester = collectionsFocusRequester
                )
            }
            state.activeTab == HomeTab.LIVE_TV -> {
                LiveTvGuideContent(
                    entryFocusRequester = liveTvFocusRequester,
                    channels = state.liveTvChannels,
                    onTuneChannel = onPlayDirect,
                    onOpenChannelMenu = extraActions.onOpenLiveTvMenu,
                    recentChannelIds = state.profile?.recentLiveChannelIds.orEmpty(),
                    hiddenChannelIds = state.profile?.hiddenLiveChannelIds.orEmpty(),
                    reminderProgramIds = state.profile?.liveTvReminders.orEmpty().mapTo(HashSet()) { it.programId },
                    onOpenMultiview = extraActions.onOpenMultiview,
                    liveScores = state.liveScores
                )
            }
            state.activeTab == HomeTab.MY_LIST && state.rows.isEmpty() && state.playlists.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bookmark,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(strings.homeMyListEmpty, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.homeMyListEmptyHint,
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )
                }
            }
            else -> {
                // The Apple TV glass bar floats over the list; without a hero the filter bar sat under it.
                val topInset = if (spec.navStyle == NavLayoutStyle.TOP_GLASS_PILL) 70.dp else 0.dp
                // Netflix's tabs float over the top of the list too, but only while it is scrolled to
                // the top, so they push the first item down without affecting the compact header.
                val navOverlayInset = if (spec.navStyle == NavLayoutStyle.TOP_TEXT_TABS) {
                    NETFLIX_TOP_TABS_HEIGHT
                } else {
                    topInset
                }
                val listTopPadding = if (state.featuredItem == null) navOverlayInset + 22.dp else 0.dp
                // Platform spec (pivot on Android TV) wrapped with our critically-damped spring for
                // horizontal rows; the vertical list gets the Home-specific spec below.
                val platformRowBringIntoViewSpec = LocalBringIntoViewSpec.current
                val rowBringIntoViewSpec = remember(platformRowBringIntoViewSpec, reduceMotion) {
                    TvHorizontalBringIntoViewSpec(platformRowBringIntoViewSpec, reduceMotion)
                }
                // The pivot positions the focused CARD; leave room above it for the row's title.
                val pivotPx = with(density) { (topInset + COMPACT_HEADER_HEIGHT + ROW_TITLE_ALLOWANCE).toPx() }
                val homeBringIntoViewSpec = remember(listState, pivotPx, reduceMotion) {
                    HomeListBringIntoViewSpec(listState, pivotPx, reduceMotion)
                }
                val isMoviesOrShows = state.activeTab == HomeTab.SHOWS || state.activeTab == HomeTab.MOVIES
                // Proactively warm Coil memory cache for the next 2 rows below the visible viewport
                // after a short debounce so fast D-pad sweeps never contend with scroll frames.
                val prefetchContext = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(listState, rows, spec.preset) {
                    if (rows.isEmpty()) return@LaunchedEffect
                    val rowIndexById = rows.withIndex().associate { (idx, r) -> r.id to idx }
                    snapshotFlow {
                        listState.layoutInfo.visibleItemsInfo
                            .mapNotNull { info -> rowIndexById[info.key] }
                            .maxOrNull() ?: -1
                    }
                        .distinctUntilChanged()
                        .collectLatest { lastVisibleRowIdx ->
                            delay(ARTWORK_PREFETCH_DELAY_MS)
                            val start = (lastVisibleRowIdx + 1).coerceAtLeast(0)
                            val end = (start + 2).coerceAtMost(rows.size)
                            withContext(Dispatchers.Default) {
                                for (rIdx in start until end) {
                                    val row = rows[rIdx]
                                    row.items.take(ROW_NESTED_PREFETCH_COUNT).forEach { item ->
                                        prefetchRowCardArtwork(prefetchContext, density.density, spec, row.style, item)
                                    }
                                }
                            }
                        }
                }
                CompositionLocalProvider(LocalBringIntoViewSpec provides homeBringIntoViewSpec) {
                    LazyColumn(
                        state = listState,
                        // Coming back from the nav lands on the row (and card) you left, not on
                        // whatever happens to be level with the nav item.
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRestorer(),
                        contentPadding = PaddingValues(top = listTopPadding, bottom = 48.dp)
                    ) {
                        if (hasHero) {
                            item(key = "hero_billboard", contentType = "hero") {
                                HomeHeroSlot(
                                    featuredStateFlow = featuredStateFlow,
                                    fallbackItem = state.featuredItem,
                                    fallbackPreviewStream = state.previewStream,
                                    fallbackIsMuted = state.isPreviewMuted,
                                    top10RankById = top10RankById,
                                    primaryFocusRequester = heroFocusRequester,
                                    previewHttpClient = previewHttpClient,
                                    onToggleMute = onTogglePreviewMute,
                                    onOpenCollection = onOpenCollection,
                                    onPlayDirect = onPlayDirect,
                                    onOpenDetails = onOpenDetails,
                                    onToggleMyList = onToggleFeaturedMyList,
                                    onCardFocused = onCardFocused
                                )
                            }
                        }

                        if (state.readyAlerts.isNotEmpty() && state.profile?.isRestricted != true) {
                            item(key = "ready_alerts_banner", contentType = "alerts") {
                                ReadyRequestAlertsBanner(
                                    alerts = state.readyAlerts,
                                    onPlayAlert = onPlayReadyAlert,
                                    onDismissAlert = onDismissReadyAlert
                                )
                            }
                        }

                        if (state.activeTab == HomeTab.MY_LIST && state.playlists.isNotEmpty()) {
                            item(key = "playlists_row", contentType = "playlists") {
                                PlaylistsRowSection(
                                    playlists = state.playlists,
                                    rowBringIntoViewSpec = rowBringIntoViewSpec,
                                    onOpenPlaylist = extraActions.onOpenPlaylist
                                )
                            }
                        }

                        if (isMoviesOrShows) {
                            // Category, library, collection and availability controls.
                            item(key = "genre_filter_bar", contentType = "genre_bar") {
                                val tabMediaType = if (state.activeTab == HomeTab.MOVIES) {
                                    MediaType.MOVIE
                                } else {
                                    MediaType.SERIES
                                }
                                Box(Modifier.focusRequester(filterBarFocusRequester)) {
                                    GenreFilterBar(
                                        mediaType = tabMediaType,
                                        selectedGenre = state.selectedGenre,
                                        onSelectGenre = onSelectGenre,
                                        bringIntoViewSpec = rowBringIntoViewSpec,
                                        browseAllLabel = if (state.activeTab == HomeTab.MOVIES) {
                                            strings.libraryAllMovies
                                        } else {
                                            strings.libraryAllShows
                                        },
                                        onBrowseAll = { extraActions.onBrowseAll(tabMediaType) },
                                        onOpenLibraries = if (state.libraryViews.isNotEmpty()) {
                                            extraActions.onOpenLibraries
                                        } else {
                                            null
                                        },
                                        onOpenCollections = if (state.activeTab == HomeTab.MOVIES &&
                                            state.profile?.isRestricted != true
                                        ) {
                                            { onSelectTab(HomeTab.COLLECTIONS) }
                                        } else {
                                            null
                                        },
                                        selectedFilter = state.availabilityFilter,
                                        isSeerrConfigured = state.isSeerrConfigured,
                                        onSelectFilter = onSelectAvailabilityFilter
                                    )
                                }
                            }
                        } else if (state.activeTab.showsAvailabilityFilter) {
                            item(key = "availability_filter_bar", contentType = "filter_bar") {
                                Box(Modifier.focusRequester(filterBarFocusRequester)) {
                                    AvailabilityFilterBar(
                                        selectedFilter = state.availabilityFilter,
                                        isSeerrConfigured = state.isSeerrConfigured,
                                        onSelectFilter = onSelectAvailabilityFilter
                                    )
                                }
                            }
                        }

                        if (rows.isEmpty() && !state.isLoading) {
                            item(key = "empty_filtered_state", contentType = "empty") {
                                val isFiltered = state.availabilityFilter != AvailabilityFilter.ALL ||
                                    state.selectedGenre.id != GenreFilterOption.ALL_GENRES.first().id
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 48.dp, vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (isFiltered) {
                                            strings.homeNoTitlesMatch.format(
                                                state.availabilityFilter.localized(strings)
                                            )
                                        } else {
                                            strings.homeNothingYet
                                        },
                                        color = colors.white,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (isFiltered) {
                                            strings.homeNoTitlesMatchHint
                                        } else {
                                            // Restricted profiles: say why, rather than "your libraries are empty".
                                            if (state.profile?.isRestricted == true) {
                                                strings.homeNothingForProfileHint
                                            } else {
                                                strings.homeNothingYetHint
                                            }
                                        },
                                        color = colors.textSecondary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = rows,
                            key = { _, row -> row.id },
                            contentType = { _, row -> row.style }
                        ) { index, row ->
                            CatalogRowSection(
                                row = row,
                                rowBringIntoViewSpec = rowBringIntoViewSpec,
                                restoreFocusKey = restoreFocusKey,
                                restoreFocusRequester = restoreFocusRequester,
                                firstCardFocusRequester = if (index == 0) firstCardFocusRequester else null,
                                onCardFocused = onCardFocused,
                                onItemFocus = onItemFocused,
                                onItemClick = { item ->
                                    extraActions.onRowItemOpened(row.id)
                                    if (item.boxSetId != null) {
                                        onOpenCollection(item.boxSetId, item.title, item.collectionId)
                                    } else if (row.style == RowStyle.CONTINUE_WATCHING && item.jellyfinId != null) {
                                        onPlayDirect(item.jellyfinId)
                                    } else {
                                        onOpenDetails(item)
                                    }
                                },
                                onContinueWatchingOptions = onOpenContinueWatchingOptions,
                                onPosterOptions = onOpenPosterOptions
                            )
                        }
                    }
                }

                // Isolated sibling overlay: neither scrolling past the hero nor changing the
                // focused title recomposes HomeMainCanvas or the LazyColumn rows.
                HomeCompactHeaderOverlay(
                    listState = listState,
                    hasHero = hasHero,
                    heroScrollThresholdPx = heroScrollThresholdPx,
                    featuredStateFlow = featuredStateFlow,
                    fallbackFeaturedItem = state.featuredItem,
                    topInset = topInset,
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }
        }

        state.actionFeedbackMessage?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.dialogSurface)
                    .border(1.dp, colors.badgeBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Text(
                    text = message,
                    color = colors.white,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
