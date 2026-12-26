package com.seerflix.tv.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.iptv.SourceHit
import com.seerflix.tv.core.model.PersonSearchResult
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.components.SizedAsyncImage
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import kotlinx.coroutines.delay

private const val MAX_SOURCE_TITLE_LEN = 55

@Immutable
internal data class SearchResultsCallbacks(
    val onOpenDetails: (UnifiedMediaItem) -> Unit,
    val onSelectPerson: (PersonSearchResult) -> Unit,
    val onSelectMediaFilter: (SearchMediaFilter) -> Unit,
    val onSelectAvailabilityFilter: (SearchAvailabilityFilter) -> Unit,
    val onRecentSearch: (String) -> Unit,
    val onClearRecentSearches: () -> Unit,
    val onClearAll: () -> Unit,
    val onRetry: () -> Unit,
    val returnFocusModifier: (UnifiedMediaItem) -> Modifier
)

@Composable
internal fun SearchSourcesRow(
    sources: Map<String, List<SourceHit>>,
    onSource: (SourceHit) -> Unit
) {
    val strings = AppStrings.current
    val sourceGroups = remember(strings) {
        listOf(
            "Jellyfin" to "Jellyfin · ${strings.navLiveTv}",
            "MOVIES" to "IPTV · ${strings.iptvSectionMovies}",
            "SERIES" to "IPTV · ${strings.iptvSectionSeries}",
            "LIVE" to "IPTV · ${strings.iptvSectionLive}"
        )
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        for ((key, label) in sourceGroups) {
            val hits = sources[key].orEmpty().distinctBy(::sourceHitStableId)
            items(
                hits,
                key = { hit -> "src_${key}_${sourceHitStableId(hit)}" },
                contentType = { "source_hit" }
            ) { hit ->
                SearchChip(
                    text = "$label · ${hit.title.take(MAX_SOURCE_TITLE_LEN)}",
                    icon = Icons.Filled.Search,
                    onClick = { onSource(hit) }
                )
            }
        }
    }
}

private fun sourceHitStableId(hit: SourceHit): String =
    hit.channelId
        ?: hit.seriesId?.toString()
        ?: hit.playable?.let { "${it.kind.name}_${it.id}" }
        ?: hit.title

@Composable
internal fun SearchIdleContent(
    state: SearchUiState,
    gridMinWidth: Dp,
    callbacks: SearchResultsCallbacks
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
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
                items(
                    state.recentSearches,
                    key = { "recent_$it" },
                    contentType = { "recent_chip" }
                ) { recent ->
                    SearchChip(
                        text = recent,
                        icon = Icons.Filled.History,
                        onClick = { callbacks.onRecentSearch(recent) }
                    )
                }
                item(key = "recent_clear", contentType = "recent_chip") {
                    SearchChip(
                        text = strings.searchClearRecent,
                        icon = Icons.Filled.Close,
                        onClick = callbacks.onClearRecentSearches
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
        when {
            state.isLoadingSuggestions && state.trendingItems.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent)
                }
            }
            state.trendingItems.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = strings.searchTypeHint,
                        color = colors.textSecondary,
                        fontSize = 15.sp
                    )
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = gridMinWidth),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    items(
                        state.trendingItems,
                        key = { "trending_${it.id}" },
                        contentType = { "poster_card" }
                    ) { item ->
                        NetflixPosterCard(
                            item = item,
                            onFocus = {},
                            onClick = { callbacks.onOpenDetails(item) },
                            modifier = callbacks.returnFocusModifier(item)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(FOCUS_SETTLE_MS)
        runCatching { retryFocus.requestFocus() }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(34.dp)
        )
        Text(
            text = message,
            color = colors.accent,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
        HeroPillButton(
            text = strings.commonRetry,
            icon = Icons.Filled.Refresh,
            isPrimary = true,
            onClick = onRetry,
            modifier = Modifier.focusRequester(retryFocus)
        )
    }
}

@Composable
internal fun SearchEmptyState(
    query: String,
    hasActiveFilter: Boolean,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    Column(
        modifier = modifier,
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
            text = if (hasActiveFilter) strings.searchNoMatches else strings.searchNoResults.format(query),
            color = colors.white,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = strings.searchNoResultsHint,
            color = colors.textSecondary,
            fontSize = 13.sp
        )
        if (query.isNotEmpty() || hasActiveFilter) {
            Spacer(Modifier.height(4.dp))
            SearchChip(
                text = strings.searchClearText,
                icon = Icons.Filled.Close,
                onClick = onClearAll
            )
        }
    }
}

@Composable
internal fun SearchResultsBody(
    state: SearchUiState,
    gridMinWidth: Dp,
    callbacks: SearchResultsCallbacks
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val displayed = remember(state.results, state.mediaFilter, state.availabilityFilter) {
        state.filteredResults
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (state.personResults.isNotEmpty()) {
            SearchPeopleRow(
                people = state.personResults,
                onSelectPerson = callbacks.onSelectPerson
            )
        }

        if (state.results.isNotEmpty()) {
            SearchFilterRow(
                mediaFilter = state.mediaFilter,
                availabilityFilter = state.availabilityFilter,
                isSeerrConfigured = state.isSeerrConfigured,
                onSelectMediaFilter = callbacks.onSelectMediaFilter,
                onSelectAvailabilityFilter = callbacks.onSelectAvailabilityFilter
            )
            if (state.personResults.isNotEmpty()) {
                Text(
                    text = strings.searchMoviesAndShows,
                    color = colors.white,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }
            if (displayed.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = strings.searchNoMatches, color = colors.textSecondary, fontSize = 15.sp)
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
                            onClick = { callbacks.onOpenDetails(item) },
                            modifier = callbacks.returnFocusModifier(item)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchPeopleRow(
    people: List<PersonSearchResult>,
    onSelectPerson: (PersonSearchResult) -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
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
        items(people, key = { it.id }, contentType = { "person" }) { person ->
            var focused by remember { mutableStateOf(false) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(96.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (focused) colors.surfaceElevated else Color.Transparent)
                    .then(
                        if (focused) {
                            Modifier.border(focusRing(2.dp), colors.focusBorder, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        }
                    )
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { onSelectPerson(person) }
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

@Composable
private fun SearchFilterRow(
    mediaFilter: SearchMediaFilter,
    availabilityFilter: SearchAvailabilityFilter,
    isSeerrConfigured: Boolean,
    onSelectMediaFilter: (SearchMediaFilter) -> Unit,
    onSelectAvailabilityFilter: (SearchAvailabilityFilter) -> Unit
) {
    val strings = AppStrings.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 12.dp)
    ) {
        item(key = "mf_all", contentType = "filter_chip") {
            SearchFilterPill(
                label = strings.libraryFilterAll,
                selected = mediaFilter == SearchMediaFilter.ALL,
                onClick = { onSelectMediaFilter(SearchMediaFilter.ALL) }
            )
        }
        item(key = "mf_movies", contentType = "filter_chip") {
            SearchFilterPill(
                label = strings.navMovies,
                selected = mediaFilter == SearchMediaFilter.MOVIES,
                onClick = { onSelectMediaFilter(SearchMediaFilter.MOVIES) }
            )
        }
        item(key = "mf_shows", contentType = "filter_chip") {
            SearchFilterPill(
                label = strings.navShows,
                selected = mediaFilter == SearchMediaFilter.TV_SHOWS,
                onClick = { onSelectMediaFilter(SearchMediaFilter.TV_SHOWS) }
            )
        }
        if (isSeerrConfigured) {
            item(key = "af_in_lib", contentType = "filter_chip") {
                SearchFilterPill(
                    label = strings.commonInLibrary,
                    selected = availabilityFilter == SearchAvailabilityFilter.IN_LIBRARY,
                    onClick = {
                        val next = if (availabilityFilter == SearchAvailabilityFilter.IN_LIBRARY) {
                            SearchAvailabilityFilter.ALL
                        } else {
                            SearchAvailabilityFilter.IN_LIBRARY
                        }
                        onSelectAvailabilityFilter(next)
                    }
                )
            }
            item(key = "af_req", contentType = "filter_chip") {
                SearchFilterPill(
                    label = strings.homeFilterRequestable,
                    selected = availabilityFilter == SearchAvailabilityFilter.REQUESTABLE,
                    onClick = {
                        val next = if (availabilityFilter == SearchAvailabilityFilter.REQUESTABLE) {
                            SearchAvailabilityFilter.ALL
                        } else {
                            SearchAvailabilityFilter.REQUESTABLE
                        }
                        onSelectAvailabilityFilter(next)
                    }
                )
            }
        }
    }
}
