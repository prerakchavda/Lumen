package com.seerflix.tv.feature.search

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seerflix.tv.core.data.AppRelock
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.iptv.SourceHit
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.PersonSearchResult
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.TvIconButton
import com.seerflix.tv.ui.components.TvTextFieldContainer
import com.seerflix.tv.ui.theme.CardPresentationStyle
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing

private val BROWSE_GENRES: List<GenreFilterOption> = GenreFilterOption.ALL_GENRES.drop(1)
private const val GENRE_BORDER_ALPHA = 0.5f

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onSource: (SourceHit) -> Unit = {},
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

    SearchContentBody(
        state = state,
        voiceSearchAvailable = voiceAvailable,
        actions = SearchContentActions(
            onBack = onBack,
            onQueryChange = viewModel::onQueryChange,
            onVoiceSearch = {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, strings.searchVoicePrompt)
                }
                runCatching {
                    AppRelock.expectReturn()
                    voiceLauncher.launch(intent)
                }
            },
            onSelectGenre = viewModel::selectGenre,
            onSelectPerson = viewModel::selectPerson,
            onClearFilter = viewModel::clearFilter,
            onOpenDetails = { item ->
                viewModel.rememberCurrentQuery()
                onOpenDetails(item)
            },
            onSource = {
                viewModel.rememberCurrentQuery()
                onSource(it)
            },
            onRecentSearch = viewModel::runRecentSearch,
            onClearRecentSearches = viewModel::clearRecentSearches,
            onSelectMediaFilter = viewModel::setMediaFilter,
            onSelectAvailabilityFilter = viewModel::setAvailabilityFilter,
            onRetry = viewModel::retry
        )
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
    onSource: (SourceHit) -> Unit = {},
    onRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    voiceSearchAvailable: Boolean = true,
    onSelectMediaFilter: (SearchMediaFilter) -> Unit = {},
    onSelectAvailabilityFilter: (SearchAvailabilityFilter) -> Unit = {}
) {
    SearchContentBody(
        state = state,
        voiceSearchAvailable = voiceSearchAvailable,
        actions = SearchContentActions(
            onBack = onBack,
            onQueryChange = onQueryChange,
            onVoiceSearch = onVoiceSearch,
            onSelectGenre = onSelectGenre,
            onSelectPerson = onSelectPerson,
            onClearFilter = onClearFilter,
            onOpenDetails = onOpenDetails,
            onSource = onSource,
            onRecentSearch = onRecentSearch,
            onClearRecentSearches = onClearRecentSearches,
            onSelectMediaFilter = onSelectMediaFilter,
            onSelectAvailabilityFilter = onSelectAvailabilityFilter,
            onRetry = {}
        )
    )
}

private data class SearchContentActions(
    val onBack: () -> Unit,
    val onQueryChange: (String) -> Unit,
    val onVoiceSearch: () -> Unit,
    val onSelectGenre: (GenreFilterOption) -> Unit,
    val onSelectPerson: (PersonSearchResult) -> Unit,
    val onClearFilter: () -> Unit,
    val onOpenDetails: (UnifiedMediaItem) -> Unit,
    val onSource: (SourceHit) -> Unit,
    val onRecentSearch: (String) -> Unit,
    val onClearRecentSearches: () -> Unit,
    val onSelectMediaFilter: (SearchMediaFilter) -> Unit,
    val onSelectAvailabilityFilter: (SearchAvailabilityFilter) -> Unit,
    val onRetry: () -> Unit
)

private class SearchFocusState(
    val searchInputFocusRequester: FocusRequester,
    val clearFilterFocusRequester: FocusRequester,
    val returnFocusModifier: (UnifiedMediaItem) -> Modifier,
    val openKeyboardOnEntry: Boolean,
    val rememberOpenedItem: (String) -> Unit
) {
    var pendingFocusTarget by mutableStateOf<FocusRequester?>(null)

    fun requestFocusOn(target: FocusRequester) {
        pendingFocusTarget = target
    }
}

@Composable
private fun rememberSearchFocusState(state: SearchUiState): SearchFocusState {
    val searchInputFocusRequester = remember { FocusRequester() }
    val clearFilterFocusRequester = remember { FocusRequester() }
    var autoFocused by rememberSaveable { mutableStateOf(false) }
    val firstEntry = remember { !autoFocused }
    var openedItemId by rememberSaveable { mutableStateOf<String?>(null) }
    val returnTargetId = remember { Snapshot.withoutReadObservation { openedItemId } }
    val returnFocusRequester = remember { FocusRequester() }
    val returnFocusModifier: (UnifiedMediaItem) -> Modifier = remember(returnTargetId, returnFocusRequester) {
        fun(item: UnifiedMediaItem): Modifier = if (returnTargetId != null && item.id == returnTargetId) {
            Modifier.focusRequester(returnFocusRequester)
        } else {
            Modifier
        }
    }
    val openKeyboardOnEntry = remember {
        firstEntry && state.query.isEmpty() && state.activePersonName == null && state.selectedGenre == null
    }
    val focusState = remember(returnFocusModifier, openKeyboardOnEntry) {
        SearchFocusState(
            searchInputFocusRequester = searchInputFocusRequester,
            clearFilterFocusRequester = clearFilterFocusRequester,
            returnFocusModifier = returnFocusModifier,
            openKeyboardOnEntry = openKeyboardOnEntry,
            rememberOpenedItem = { openedItemId = it }
        )
    }

    LaunchedEffect(Unit) {
        if (autoFocused) {
            withFrameNanos { }
            runCatching { returnFocusRequester.requestFocus() }
        } else {
            autoFocused = true
            val target = if (state.activePersonName != null) clearFilterFocusRequester else searchInputFocusRequester
            runCatching { target.requestFocus() }
        }
    }
    LaunchedEffect(focusState.pendingFocusTarget, state.activePersonName, state.selectedGenre) {
        val target = focusState.pendingFocusTarget ?: return@LaunchedEffect
        val waitingForClearChip = target == clearFilterFocusRequester &&
            state.activePersonName == null && state.selectedGenre == null
        if (!waitingForClearChip) {
            focusState.pendingFocusTarget = null
            runCatching { target.requestFocus() }
        }
    }

    return focusState
}

@Composable
private fun SearchContentBody(
    state: SearchUiState,
    voiceSearchAvailable: Boolean,
    actions: SearchContentActions
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val gridMinWidth = if (spec.cardStyle == CardPresentationStyle.WIDESCREEN_16_9) 224.dp else 148.dp
    val focus = rememberSearchFocusState(state)
    val resultsCallbacks = remember(actions, focus) {
        SearchResultsCallbacks(
            onOpenDetails = { item ->
                focus.rememberOpenedItem(item.id)
                actions.onOpenDetails(item)
            },
            onSelectPerson = { person ->
                actions.onSelectPerson(person)
                focus.requestFocusOn(focus.clearFilterFocusRequester)
            },
            onSelectMediaFilter = actions.onSelectMediaFilter,
            onSelectAvailabilityFilter = actions.onSelectAvailabilityFilter,
            onRecentSearch = { recent ->
                actions.onRecentSearch(recent)
                focus.requestFocusOn(focus.searchInputFocusRequester)
            },
            onClearRecentSearches = {
                actions.onClearRecentSearches()
                focus.requestFocusOn(focus.searchInputFocusRequester)
            },
            onClearAll = {
                actions.onQueryChange("")
                actions.onClearFilter()
                focus.requestFocusOn(focus.searchInputFocusRequester)
            },
            onRetry = actions.onRetry,
            returnFocusModifier = focus.returnFocusModifier
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 48.dp, vertical = 28.dp)
    ) {
        SearchTopInputRow(
            state = state,
            openKeyboardOnEntry = focus.openKeyboardOnEntry,
            voiceSearchAvailable = voiceSearchAvailable,
            searchInputFocusRequester = focus.searchInputFocusRequester,
            callbacks = SearchTopBarCallbacks(
                onBack = actions.onBack,
                onQueryChange = actions.onQueryChange,
                onVoiceSearch = actions.onVoiceSearch
            )
        )
        Spacer(Modifier.height(14.dp))
        SearchGenreChipRow(selectedGenre = state.selectedGenre, onSelectGenre = actions.onSelectGenre)
        Spacer(Modifier.height(18.dp))
        if (state.sources.isNotEmpty()) {
            SearchSourcesRow(sources = state.sources, onSource = actions.onSource)
        }
        val activeFilterLabel = when {
            state.activePersonName != null -> strings.searchFilmography.format(state.activePersonName)
            state.selectedGenre != null -> strings.searchGenreHeader.format(state.selectedGenre.localizedLabel(strings))
            else -> null
        }
        if (activeFilterLabel != null) {
            SearchActiveFilterBanner(
                label = activeFilterLabel,
                clearFilterFocusRequester = focus.clearFilterFocusRequester,
                onClear = {
                    actions.onClearFilter()
                    focus.requestFocusOn(focus.searchInputFocusRequester)
                }
            )
        }
        SearchMainArea(state = state, gridMinWidth = gridMinWidth, resultsCallbacks = resultsCallbacks)
    }
}

@Composable
private fun SearchMainArea(
    state: SearchUiState,
    gridMinWidth: androidx.compose.ui.unit.Dp,
    resultsCallbacks: SearchResultsCallbacks
) {
    val colors = SeerflixTokens.colors
    Box(modifier = Modifier.fillMaxSize()) {
        val hasActiveFilter = state.activePersonName != null || state.selectedGenre != null
        when {
            state.isSearching -> CircularProgressIndicator(
                color = colors.accent,
                modifier = Modifier.align(Alignment.Center)
            )
            state.errorMessage != null -> SearchErrorState(
                message = state.errorMessage,
                onRetry = resultsCallbacks.onRetry,
                modifier = Modifier.align(Alignment.Center)
            )
            !hasActiveFilter && state.query.trim().length < 2 -> SearchIdleContent(
                state = state,
                gridMinWidth = gridMinWidth,
                callbacks = resultsCallbacks
            )
            state.results.isEmpty() && state.personResults.isEmpty() && state.sources.isNotEmpty() -> Unit
            state.results.isEmpty() && state.personResults.isEmpty() -> SearchEmptyState(
                query = state.query,
                hasActiveFilter = hasActiveFilter,
                onClearAll = resultsCallbacks.onClearAll,
                modifier = Modifier.align(Alignment.Center)
            )
            else -> SearchResultsBody(
                state = state,
                gridMinWidth = gridMinWidth,
                callbacks = resultsCallbacks
            )
        }
    }
}

private data class SearchTopBarCallbacks(
    val onBack: () -> Unit,
    val onQueryChange: (String) -> Unit,
    val onVoiceSearch: () -> Unit
)

@Composable
private fun SearchTopInputRow(
    state: SearchUiState,
    openKeyboardOnEntry: Boolean,
    voiceSearchAvailable: Boolean,
    searchInputFocusRequester: FocusRequester,
    callbacks: SearchTopBarCallbacks
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        TvIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = strings.commonBack,
            onClick = callbacks.onBack
        )

        // TV: OK opens the keyboard; D-pad back up from the results doesn't. A fresh, empty
        // search opens straight into typing.
        TvTextFieldContainer(
            modifier = Modifier.weight(1f),
            startEditing = openKeyboardOnEntry,
            focusRingColor = colors.accent,
            containerFocusRequester = searchInputFocusRequester
        ) { fieldModifier ->
            OutlinedTextField(
                value = state.query,
                onValueChange = callbacks.onQueryChange,
                placeholder = {
                    Text(
                        if (state.isSeerrConfigured) {
                            strings.searchPlaceholderSeerr
                        } else {
                            strings.searchPlaceholderLibrary
                        }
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
            TvIconButton(
                icon = Icons.Filled.Close,
                contentDescription = strings.searchClearText,
                onClick = {
                    callbacks.onQueryChange("")
                    runCatching { searchInputFocusRequester.requestFocus() }
                }
            )
        }

        if (voiceSearchAvailable) {
            TvIconButton(
                icon = Icons.Filled.Mic,
                contentDescription = strings.searchVoice,
                onClick = callbacks.onVoiceSearch
            )
        }
    }
}

@Composable
private fun SearchGenreChipRow(
    selectedGenre: GenreFilterOption?,
    onSelectGenre: (GenreFilterOption) -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val shape = RoundedCornerShape(18.dp)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(BROWSE_GENRES, key = { it.id }, contentType = { "genre_chip" }) { genre ->
            var focused by remember { mutableStateOf(false) }
            val selected = selectedGenre?.id == genre.id
            Box(
                modifier = Modifier
                    .semantics {
                        role = Role.Tab
                        this.selected = selected
                    }
                    .clip(shape)
                    .background(
                        when {
                            selected -> colors.white
                            focused -> colors.surfaceElevated
                            else -> colors.surface
                        }
                    )
                    .then(
                        if (focused) {
                            Modifier.border(2.dp, colors.accent, shape)
                        } else {
                            Modifier.border(1.dp, colors.badgeBorder.copy(alpha = GENRE_BORDER_ALPHA), shape)
                        }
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
}

@Composable
private fun SearchActiveFilterBanner(
    label: String,
    clearFilterFocusRequester: FocusRequester,
    onClear: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val chipShape = RoundedCornerShape(16.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(bottom = 12.dp)
    ) {
        Text(
            text = label,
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
                .clip(chipShape)
                .background(if (clearFocused) colors.surfaceElevated else colors.surface)
                .then(
                    if (clearFocused) {
                        Modifier.border(focusRing(2.dp), colors.focusBorder, chipShape)
                    } else {
                        Modifier
                    }
                )
                .onFocusChanged { clearFocused = it.isFocused }
                .clickable(onClick = onClear)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = strings.searchClear,
                tint = colors.white,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(strings.searchClear, color = colors.white, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
