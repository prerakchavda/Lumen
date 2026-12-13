package com.seerflix.tv.feature.search

import com.seerflix.tv.ui.theme.focusRing
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.seerflix.tv.ui.components.TvTextFieldContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.PersonSearchResult
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.theme.CardPresentationStyle
import com.seerflix.tv.ui.theme.SeerflixTokens

private val BROWSE_GENRES: List<GenreFilterOption> = GenreFilterOption.ALL_GENRES.drop(1)

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onPlayLiveChannel: (String) -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = AppStrings.current
    val context = LocalContext.current
    val voiceAvailable = remember(context) {
        val probe = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        runCatching { context.packageManager.queryIntentActivities(probe, 0).isNotEmpty() }.getOrDefault(false)
    }
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.onQueryChange(spoken)
            }
        }
    }

    SearchContent(
        state = state,
        onBack = onBack,
        onQueryChange = viewModel::onQueryChange,
        onVoiceSearch = {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, strings.searchVoicePrompt)
            }
            runCatching { voiceLauncher.launch(intent) }
        },
        onSelectGenre = viewModel::selectGenre,
        onSelectPerson = viewModel::selectPerson,
        onClearFilter = viewModel::clearFilter,
        onOpenDetails = { item ->
            viewModel.rememberCurrentQuery()
            onOpenDetails(item)
        },
        onRecentSearch = viewModel::runRecentSearch,
        onClearRecentSearches = viewModel::clearRecentSearches,
        voiceSearchAvailable = voiceAvailable,
        onSelectMediaFilter = viewModel::setMediaFilter,
        onSelectAvailabilityFilter = viewModel::setAvailabilityFilter,
        onPlayLiveChannel = { channelId ->
            viewModel.rememberCurrentQuery()
            onPlayLiveChannel(channelId)
        }
    )
}

@Composable
fun SearchContent(
    state: SearchUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    onSelectGenre: (GenreFilterOption) -> Unit,
    onSelectPerson: (PersonSearchResult) -> Unit,
    onClearFilter: () -> Unit,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    voiceSearchAvailable: Boolean = true,
    onSelectMediaFilter: (SearchMediaFilter) -> Unit = {},
    onSelectAvailabilityFilter: (SearchAvailabilityFilter) -> Unit = {},
    onPlayLiveChannel: (String) -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val gridMinWidth = if (spec.cardStyle == CardPresentationStyle.WIDESCREEN_16_9) 224.dp else 148.dp
    val searchInputFocusRequester = remember { FocusRequester() }
    val clearFilterFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    // Set when the focused element is about to disappear (a person tile or the Clear chip), so
    // focus can be handed to a stable target on the next frame instead of being lost.
    var pendingFocusTarget by remember { mutableStateOf<FocusRequester?>(null) }
    // Only the first arrival grabs focus / opens the keyboard: coming back from Details must leave
    // focus on the restored result card.
    var autoFocused by rememberSaveable { mutableStateOf(false) }
    val firstEntry = remember { !autoFocused }
    // The card opened last; read once, unobserved, so clicks don't recompose every card.
    var openedItemId by rememberSaveable { mutableStateOf<String?>(null) }
    val returnTargetId = remember { Snapshot.withoutReadObservation { openedItemId } }
    val returnFocusRequester = remember { FocusRequester() }
    val returnFocusModifier = { item: UnifiedMediaItem ->
        if (returnTargetId != null && item.id == returnTargetId) Modifier.focusRequester(returnFocusRequester) else Modifier
    }
    LaunchedEffect(Unit) {
        if (autoFocused) {
            withFrameNanos { } // let the grid lay its cards out
            runCatching { returnFocusRequester.requestFocus() }
            return@LaunchedEffect
        }
        autoFocused = true
        // Arriving on an actor's filmography (from Details) shouldn't pop the on-screen keyboard
        // over the results; focus the filter chip instead of the text field.
        val target = if (state.activePersonName != null) clearFilterFocusRequester else searchInputFocusRequester
        runCatching { target.requestFocus() }
    }
    LaunchedEffect(pendingFocusTarget, state.activePersonName, state.selectedGenre) {
        val target = pendingFocusTarget ?: return@LaunchedEffect
        if (target == clearFilterFocusRequester && state.activePersonName == null && state.selectedGenre == null) {
            return@LaunchedEffect // Clear chip not composed yet
        }
        pendingFocusTarget = null
        runCatching { target.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 48.dp, vertical = 28.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            SearchIconCircleButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = strings.commonBack,
                onClick = onBack
            )

            // TV: OK opens the keyboard; D-pad back up from the results doesn't. A fresh, empty
            // search opens straight into typing.
            val openKeyboardOnEntry = remember {
                firstEntry && state.query.isEmpty() && state.activePersonName == null && state.selectedGenre == null
            }
            TvTextFieldContainer(
                modifier = Modifier.weight(1f),
                startEditing = openKeyboardOnEntry,
                focusRingColor = colors.accent,
                containerFocusRequester = searchInputFocusRequester
            ) { fieldModifier ->
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        if (state.isSeerrConfigured) strings.searchPlaceholderSeerr
                        else strings.searchPlaceholderLibrary
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.textSecondary) },
                singleLine = true,
                // The IME's action key closes the keyboard and moves into the results instead of
                // doing nothing (default single-line behaviour), which left TV users stuck behind it.
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboardController?.hide()
                    focusManager.moveFocus(FocusDirection.Down)
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.white,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.badgeBorder
                ),
                modifier = fieldModifier.fillMaxWidth()
            )
            }

            if (state.query.isNotEmpty()) {
                SearchIconCircleButton(
                    icon = Icons.Filled.Close,
                    contentDescription = strings.searchClearText,
                    onClick = {
                        onQueryChange("")
                        runCatching { searchInputFocusRequester.requestFocus() }
                    }
                )
            }

            if (voiceSearchAvailable) {
                SearchIconCircleButton(
                    icon = Icons.Filled.Mic,
                    contentDescription = strings.searchVoice,
                    onClick = onVoiceSearch
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Browse by Genre chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(BROWSE_GENRES, key = { it.id }, contentType = { "genre_chip" }) { genre ->
                var focused by remember { mutableStateOf(false) }
                val selected = state.selectedGenre?.id == genre.id
                Box(
                    modifier = Modifier
                        .semantics {
                            role = Role.Tab
                            this.selected = selected
                        }
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            when {
                                selected -> colors.white
                                focused -> colors.surfaceElevated
                                else -> colors.surface
                            }
                        )
                        .then(
                            if (focused) Modifier.border(2.dp, colors.accent, RoundedCornerShape(18.dp))
                            else Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        )
                        .onFocusChanged { focused = it.isFocused }
                        .clickable { onSelectGenre(genre) }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = genre.localizedLabel(strings),
                        color = if (selected) colors.deepBlack else colors.white,
                        fontSize = 12.sp,
                        fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Active Person or Genre header banner
        val activeFilterLabel = when {
            state.activePersonName != null -> strings.searchFilmography.format(state.activePersonName)
            state.selectedGenre != null -> strings.searchGenreHeader.format(state.selectedGenre.localizedLabel(strings))
            else -> null
        }
        if (activeFilterLabel != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Text(
                    text = activeFilterLabel,
                    color = colors.white,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                var clearFocused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .focusRequester(clearFilterFocusRequester)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (clearFocused) colors.surfaceElevated else colors.surface)
                        .then(if (clearFocused) Modifier.border(focusRing(2.dp), colors.focusBorder, RoundedCornerShape(16.dp)) else Modifier)
                        .onFocusChanged { clearFocused = it.isFocused }
                        .clickable {
                            // This chip disappears once the filter is cleared.
                            onClearFilter()
                            pendingFocusTarget = searchInputFocusRequester
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = strings.searchClear, tint = colors.white, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.searchClear, color = colors.white, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            val hasActiveFilter = state.activePersonName != null || state.selectedGenre != null
            when {
                state.isSearching -> {
                    CircularProgressIndicator(
                        color = colors.accent,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                !hasActiveFilter && state.query.trim().length < 2 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (state.recentSearches.isNotEmpty()) {
                            Text(
                                text = strings.searchRecent,
                                color = colors.white,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 20.dp)
                            ) {
                                items(state.recentSearches, key = { "recent_$it" }, contentType = { "recent_chip" }) { recent ->
                                    SearchChip(
                                        text = recent,
                                        icon = Icons.Filled.History,
                                        onClick = {
                                            // The chip row is replaced by results; keep focus on the search box.
                                            onRecentSearch(recent)
                                            pendingFocusTarget = searchInputFocusRequester
                                        }
                                    )
                                }
                                item(key = "recent_clear", contentType = "recent_chip") {
                                    SearchChip(
                                        text = strings.searchClearRecent,
                                        icon = Icons.Filled.Close,
                                        onClick = {
                                            // The chip row disappears; keep focus on the search box.
                                            onClearRecentSearches()
                                            pendingFocusTarget = searchInputFocusRequester
                                        }
                                    )
                                }
                            }
                        }
                        Text(
                            text = strings.searchTopSearches,
                            color = colors.white,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        if (state.isLoadingSuggestions && state.trendingItems.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = colors.accent)
                            }
                        } else if (state.trendingItems.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = strings.searchTypeHint,
                                    color = colors.textSecondary,
                                    fontSize = 15.sp
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = gridMinWidth),
                                contentPadding = PaddingValues(bottom = 32.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                items(state.trendingItems, key = { "trending_${it.id}" }, contentType = { "poster_card" }) { item ->
                                    NetflixPosterCard(
                                        item = item,
                                        onFocus = {},
                                        onClick = {
                                            openedItemId = item.id
                                            onOpenDetails(item)
                                        },
                                        modifier = returnFocusModifier(item)
                                    )
                                }
                            }
                        }
                    }
                }
                state.results.isEmpty() && state.personResults.isEmpty() && state.liveHits.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = if (hasActiveFilter) strings.searchNoMatches else strings.searchNoResults.format(state.query),
                            color = colors.white,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = strings.searchNoResultsHint,
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                        if (state.query.isNotEmpty() || hasActiveFilter) {
                            Spacer(Modifier.height(4.dp))
                            SearchChip(
                                text = strings.searchClearText,
                                icon = Icons.Filled.Close,
                                onClick = {
                                    onQueryChange("")
                                    onClearFilter()
                                    pendingFocusTarget = searchInputFocusRequester
                                }
                            )
                        }
                    }
                }
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (state.personResults.isNotEmpty()) {
                            Text(
                                text = strings.searchPeople,
                                color = colors.white,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.padding(bottom = 18.dp)
                            ) {
                                items(state.personResults, key = { it.id }, contentType = { "person" }) { person ->
                                    var focused by remember { mutableStateOf(false) }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(96.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (focused) colors.surfaceElevated else Color.Transparent)
                                            .then(if (focused) Modifier.border(focusRing(2.dp), colors.focusBorder, RoundedCornerShape(8.dp)) else Modifier)
                                            .onFocusChanged { focused = it.isFocused }
                                            .clickable {
                                                // The People row is removed once a person is picked.
                                                onSelectPerson(person)
                                                pendingFocusTarget = clearFilterFocusRequester
                                            }
                                            .padding(6.dp)
                                    ) {
                                        SizedAsyncImage(
                                            url = person.imageUrl,
                                            contentDescription = person.name,
                                            width = 64.dp,
                                            height = 64.dp,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(RoundedCornerShape(32.dp))
                                                .background(colors.surfaceElevated)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = person.name,
                                            color = if (focused) colors.white else colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (state.liveHits.isNotEmpty() && !hasActiveFilter) {
                            Text(
                                text = strings.searchLiveTvRow,
                                color = colors.white,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(bottom = 18.dp)
                            ) {
                                items(
                                    state.liveHits,
                                    key = { "live_${it.channel.id}_${it.program?.id.orEmpty()}" },
                                    contentType = { "live_hit" }
                                ) { hit ->
                                    LiveSearchCard(hit = hit, onClick = { onPlayLiveChannel(hit.channel.id) })
                                }
                            }
                        }

                        if (state.results.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 12.dp)
                            ) {
                                item(key = "mf_all", contentType = "filter_chip") {
                                    SearchFilterPill(
                                        label = strings.libraryFilterAll,
                                        selected = state.mediaFilter == SearchMediaFilter.ALL,
                                        onClick = { onSelectMediaFilter(SearchMediaFilter.ALL) }
                                    )
                                }
                                item(key = "mf_movies", contentType = "filter_chip") {
                                    SearchFilterPill(
                                        label = strings.navMovies,
                                        selected = state.mediaFilter == SearchMediaFilter.MOVIES,
                                        onClick = { onSelectMediaFilter(SearchMediaFilter.MOVIES) }
                                    )
                                }
                                item(key = "mf_shows", contentType = "filter_chip") {
                                    SearchFilterPill(
                                        label = strings.navShows,
                                        selected = state.mediaFilter == SearchMediaFilter.TV_SHOWS,
                                        onClick = { onSelectMediaFilter(SearchMediaFilter.TV_SHOWS) }
                                    )
                                }
                                if (state.isSeerrConfigured) {
                                    item(key = "af_in_lib", contentType = "filter_chip") {
                                        SearchFilterPill(
                                            label = strings.commonInLibrary,
                                            selected = state.availabilityFilter == SearchAvailabilityFilter.IN_LIBRARY,
                                            onClick = {
                                                val next = if (state.availabilityFilter == SearchAvailabilityFilter.IN_LIBRARY) {
                                                    SearchAvailabilityFilter.ALL
                                                } else SearchAvailabilityFilter.IN_LIBRARY
                                                onSelectAvailabilityFilter(next)
                                            }
                                        )
                                    }
                                    item(key = "af_req", contentType = "filter_chip") {
                                        SearchFilterPill(
                                            label = strings.homeFilterRequestable,
                                            selected = state.availabilityFilter == SearchAvailabilityFilter.REQUESTABLE,
                                            onClick = {
                                                val next = if (state.availabilityFilter == SearchAvailabilityFilter.REQUESTABLE) {
                                                    SearchAvailabilityFilter.ALL
                                                } else SearchAvailabilityFilter.REQUESTABLE
                                                onSelectAvailabilityFilter(next)
                                            }
                                        )
                                    }
                                }
                            }
                            if (state.personResults.isNotEmpty()) {
                                Text(
                                    text = strings.searchMoviesAndShows,
                                    color = colors.white,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 10.dp)
                                )
                            }
                            val displayed = state.filteredResults
                            if (displayed.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = strings.searchNoMatches,
                                        color = colors.textSecondary,
                                        fontSize = 15.sp
                                    )
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = gridMinWidth),
                                    contentPadding = PaddingValues(bottom = 32.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(20.dp)
                                ) {
                                    items(displayed, key = { it.id }, contentType = { "poster_card" }) { item ->
                                        NetflixPosterCard(
                                            item = item,
                                            onFocus = {},
                                            onClick = {
                                                openedItemId = item.id
                                                onOpenDetails(item)
                                            },
                                            modifier = returnFocusModifier(item)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchIconCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(if (focused) Modifier.border(focusRing(2.dp), colors.focusBorder, RoundedCornerShape(22.dp)) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = colors.white)
    }
}

private fun GenreFilterOption.localizedLabel(s: UiStrings): String = when (id) {
    "all" -> s.genreAll
    "action" -> s.genreAction
    "comedy" -> s.genreComedy
    "scifi" -> s.genreSciFi
    "horror" -> s.genreHorrorMystery
    "drama" -> s.genreDrama
    "crime" -> s.genreCrime
    "thriller" -> s.genreThriller
    "documentary" -> s.genreDocumentary
    "animation" -> s.genreAnimation
    "family" -> s.genreFamily
    "fantasy" -> s.genreFantasy
    "romance" -> s.genreRomance
    "reality" -> s.genreReality
    "kids" -> s.genreKids
    "history" -> s.genreHistory
    "music" -> s.genreMusic
    else -> label
}

/** A pill for recent searches (and their Clear action), styled like the genre chips. */
@Composable
private fun SearchChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(
                if (focused) Modifier.border(2.dp, colors.accent, RoundedCornerShape(18.dp))
                else Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused) colors.white else colors.textSecondary,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            color = colors.white,
            fontSize = 12.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .clip(RoundedCornerShape(16.dp))
            .background(
                when {
                    selected -> colors.white
                    focused -> colors.surfaceElevated
                    else -> colors.surface
                }
            )
            .then(
                if (focused) Modifier.border(2.dp, colors.accent, RoundedCornerShape(16.dp))
                else Modifier.border(1.dp, colors.badgeBorder.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) colors.deepBlack else colors.white,
            fontSize = 12.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/** A Live TV search result: a channel, or a programme on now / later on a channel. Opens the channel. */
@Composable
private fun LiveSearchCard(
    hit: com.seerflix.tv.core.data.LiveTvEpgHelper.GuideSearchHit,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(10.dp)
    var focused by remember { mutableStateOf(false) }
    val program = hit.program
    val now = System.currentTimeMillis()
    val timeLabel = when {
        program == null -> strings.searchLiveChannel
        program.startMs <= now -> strings.liveGridNow
        else -> {
            val start = java.util.Date(program.startMs)
            val sameDay = android.text.format.DateUtils.isToday(program.startMs)
            val time = android.text.format.DateFormat.getTimeFormat(context).format(start)
            if (sameDay) time
            else android.text.format.DateUtils.formatDateTime(
                context, program.startMs,
                android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_ABBREV_WEEKDAY
            ) + " " + time
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(300.dp)
            .clip(shape)
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(if (focused) Modifier.border(focusRing(2.dp), colors.focusBorder, shape) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        SizedAsyncImage(
            url = hit.channel.logoUrl,
            contentDescription = hit.channel.name,
            width = 56.dp,
            height = 42.dp,
            modifier = Modifier
                .size(width = 56.dp, height = 42.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surfaceElevated)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = listOfNotNull(hit.channel.number?.takeIf { it.isNotBlank() }, hit.channel.name).joinToString("  "),
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = program?.title ?: hit.channel.name,
                color = if (focused) colors.white else colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = timeLabel,
                color = if (program != null && program.startMs <= now) colors.accent else colors.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
