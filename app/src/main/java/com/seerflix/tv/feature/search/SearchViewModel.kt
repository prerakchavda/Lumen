package com.seerflix.tv.feature.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.PersonSearchResult
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.SessionPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SearchMediaFilter { ALL, MOVIES, TV_SHOWS }

enum class SearchAvailabilityFilter { ALL, IN_LIBRARY, REQUESTABLE }

@Immutable
data class SearchUiState(
    val query: String = "",
    val results: List<UnifiedMediaItem> = emptyList(),
    val personResults: List<PersonSearchResult> = emptyList(),
    val trendingItems: List<UnifiedMediaItem> = emptyList(),
    val selectedGenre: GenreFilterOption? = null,
    val activePersonName: String? = null,
    val mediaFilter: SearchMediaFilter = SearchMediaFilter.ALL,
    val availabilityFilter: SearchAvailabilityFilter = SearchAvailabilityFilter.ALL,
    val isSeerrConfigured: Boolean = true,
    val isSearching: Boolean = false,
    val isLoadingSuggestions: Boolean = false,
    /** This profile's recent searches, newest first. */
    val recentSearches: List<String> = emptyList(),
    /** Live TV channels and on-now / upcoming programmes matching the query. */
    val liveHits: List<com.seerflix.tv.core.data.LiveTvEpgHelper.GuideSearchHit> = emptyList()
) {
    val filteredResults: List<UnifiedMediaItem> = results.filter { item ->
        val matchesType = when (mediaFilter) {
            SearchMediaFilter.ALL -> true
            SearchMediaFilter.MOVIES -> item.mediaType == com.seerflix.tv.core.model.MediaType.MOVIE
            SearchMediaFilter.TV_SHOWS -> item.mediaType != com.seerflix.tv.core.model.MediaType.MOVIE
        }
        val matchesAvail = when (availabilityFilter) {
            SearchAvailabilityFilter.ALL -> true
            SearchAvailabilityFilter.IN_LIBRARY -> (item.hdStatus.isInLibrary || item.uhdStatus.isInLibrary)
            SearchAvailabilityFilter.REQUESTABLE -> !(item.hdStatus.isInLibrary || item.uhdStatus.isInLibrary)
        }
        matchesType && matchesAvail
    }
}

private const val LIVE_LINEUP_TTL_MS = 5 * 60_000L

@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    private val sessionPreferences: SessionPreferences
) : ViewModel() {

    private val initialQuery: String = savedStateHandle.get<String>("query").orEmpty()
    private val initialPersonId: Int? = savedStateHandle.get<String>("personId")?.toIntOrNull()?.takeIf { it > 0 }
    private val initialJfPersonId: String? = savedStateHandle.get<String>("jfPersonId")?.takeIf { it.isNotBlank() }
    private val initialPersonName: String? = savedStateHandle.get<String>("personName")?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow(
        SearchUiState(
            query = initialQuery,
            isSeerrConfigured = sessionPreferences.isSeerrConfigured
        )
    )
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    fun setMediaFilter(filter: SearchMediaFilter) {
        _uiState.update { it.copy(mediaFilter = filter) }
    }

    fun setAvailabilityFilter(filter: SearchAvailabilityFilter) {
        _uiState.update { it.copy(availabilityFilter = filter) }
    }

    private var searchJob: Job? = null

    init {
        loadTrendingSuggestions()
        viewModelScope.launch {
            authRepository.activeProfileFlow
                .map { profile -> profile?.recentSearches.orEmpty() }
                .distinctUntilChanged()
                .collect { recent -> _uiState.update { it.copy(recentSearches = recent) } }
        }
        when {
            initialPersonId != null || initialJfPersonId != null -> selectPerson(
                personId = initialPersonId,
                jellyfinPersonId = initialJfPersonId,
                name = initialPersonName ?: initialQuery.ifBlank {
                    stringsForLanguage(sessionPreferences.cachedUiLanguage).searchFilmographyFallback
                }
            )
            initialQuery.trim().length >= 2 -> onQueryChange(initialQuery)
        }
    }

    private fun loadTrendingSuggestions() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isLoadingSuggestions = true,
                    isSeerrConfigured = sessionPreferences.isSeerrConfigured
                )
            }
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val trending = catalogRepository.loadTrendingTitles(userId, activeProfile = profile)
            // Grid keys are derived from item ids; duplicates would crash the LazyVerticalGrid.
            _uiState.update { it.copy(trendingItems = trending.distinctBy { t -> t.id }, isLoadingSuggestions = false) }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update {
            it.copy(
                query = newQuery,
                selectedGenre = null,
                activePersonName = null
            )
        }
        searchJob?.cancel()
        if (newQuery.trim().length < 2) {
            _uiState.update { it.copy(results = emptyList(), personResults = emptyList(), liveHits = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(350L)
            _uiState.update { it.copy(isSearching = true) }
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val liveDeferred = async { searchLiveTv(profile, newQuery.trim()) }
            val (mediaResults, people) = catalogRepository.searchUnifiedWithPeople(
                userId = userId,
                query = newQuery.trim(),
                activeProfile = profile
            )
            val liveHits = liveDeferred.await()
            // A newer keystroke may have superseded this search while it was in flight; never let
            // stale results land on top of the current query.
            ensureActive()
            _uiState.update {
                if (it.query != newQuery) {
                    it
                } else {
                    it.copy(
                        results = mediaResults.distinctBy { r -> r.id },
                        personResults = people.distinctBy { p -> p.id },
                        liveHits = liveHits,
                        isSearching = false
                    )
                }
            }
        }
    }

    private var liveLineup: List<com.seerflix.tv.core.model.LiveTvChannel>? = null
    private var liveLineupAtMs = 0L
    private var liveLineupProfileId: String? = null
    private val liveLineupLock = kotlinx.coroutines.sync.Mutex()

    /**
     * Live TV part of the search: the profile's arranged lineup (hidden channels left out), loaded
     * once and kept for a few minutes so each keystroke only filters it. Restricted profiles get no
     * Live TV, as on Home.
     */
    private suspend fun searchLiveTv(
        profile: UserProfile?,
        query: String
    ): List<com.seerflix.tv.core.data.LiveTvEpgHelper.GuideSearchHit> {
        if (profile == null || profile.isRestricted) return emptyList()
        val channels = liveLineupLock.withLock {
            val now = System.currentTimeMillis()
            liveLineup?.takeIf { liveLineupProfileId == profile.id && now - liveLineupAtMs < LIVE_LINEUP_TTL_MS }
                ?: com.seerflix.tv.core.player.runCatchingCancellable {
                    val loaded = catalogRepository.loadLiveTvChannelsAndPrograms(profile.jellyfinUserId)
                    val hidden = profile.hiddenLiveChannelIds.toSet()
                    com.seerflix.tv.core.data.LiveTvLineup.arrange(loaded, profile.liveTvLayout)
                        .filterNot { ch -> ch.allIds.any { it in hidden } }
                }.getOrDefault(emptyList()).also {
                    liveLineup = it
                    liveLineupAtMs = now
                    liveLineupProfileId = profile.id
                }
        }
        if (channels.isEmpty()) return emptyList()
        return com.seerflix.tv.core.data.LiveTvEpgHelper.searchGuide(channels, query, System.currentTimeMillis(), limit = 30)
    }

    /** Runs a recent search again. */
    fun runRecentSearch(query: String) {
        onQueryChange(query)
    }

    /**
     * Saves the current query to this profile's recent searches. Called when a result is opened, so
     * half-typed queries never land in the history.
     */
    fun rememberCurrentQuery() {
        val query = _uiState.value.query
        if (query.trim().length < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            val profile = authRepository.activeProfileFlow.first() ?: return@launch
            authRepository.updateProfile(profile.id) {
                it.copy(recentSearches = UserProfile.withRecentSearch(it.recentSearches, query))
            }
        }
    }

    fun clearRecentSearches() {
        _uiState.update { it.copy(recentSearches = emptyList()) }
        viewModelScope.launch(Dispatchers.IO) {
            val profile = authRepository.activeProfileFlow.first() ?: return@launch
            authRepository.updateProfile(profile.id) { it.copy(recentSearches = emptyList()) }
        }
    }

    fun selectGenre(genre: GenreFilterOption) {
        if (_uiState.value.selectedGenre?.id == genre.id || genre.id == "all") {
            clearFilter()
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    query = "",
                    selectedGenre = genre,
                    activePersonName = null,
                    personResults = emptyList(),
                    isSearching = true
                )
            }
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val items = catalogRepository.loadByGenre(userId, genre, activeProfile = profile)
            ensureActive()
            _uiState.update { it.copy(results = items.distinctBy { r -> r.id }, isSearching = false) }
        }
    }

    fun selectPerson(person: PersonSearchResult) {
        selectPerson(
            personId = person.id.takeIf { it > 0 && person.jellyfinPersonId == null },
            jellyfinPersonId = person.jellyfinPersonId,
            name = person.name
        )
    }

    fun selectPerson(
        personId: Int? = null,
        jellyfinPersonId: String? = null,
        name: String
    ) {
        searchJob?.cancel()
        // Set synchronously (not inside the IO coroutine) so the very first frame already knows a
        // filmography is shown — the screen uses that to decide where initial focus goes.
        _uiState.update {
            it.copy(
                activePersonName = name,
                selectedGenre = null,
                personResults = emptyList(),
                isSearching = true
            )
        }
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val items = catalogRepository.loadPersonCredits(
                userId = userId,
                personId = personId,
                jellyfinPersonId = jellyfinPersonId,
                personName = name,
                activeProfile = profile
            )
            ensureActive()
            _uiState.update { it.copy(results = items.distinctBy { r -> r.id }, isSearching = false) }
        }
    }

    fun clearFilter() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                query = "",
                selectedGenre = null,
                activePersonName = null,
                results = emptyList(),
                personResults = emptyList(),
                isSearching = false
            )
        }
    }
}


