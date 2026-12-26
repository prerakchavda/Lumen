package com.seerflix.tv.feature.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.data.runCatchingCancellable
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.SourceHit
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.PersonSearchResult
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.ProfilesUnreadableException
import com.seerflix.tv.core.network.SessionPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val SEARCH_PAUSE_MS = 350L

enum class SearchMediaFilter { ALL, MOVIES, TV_SHOWS }

enum class SearchAvailabilityFilter { ALL, IN_LIBRARY, REQUESTABLE }

@Immutable
data class SearchUiState(
    val query: String = "",
    val sources: Map<String, List<SourceHit>> = emptyMap(),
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
    val errorMessage: String? = null,
    /** This profile's recent searches, newest first. */
    val recentSearches: List<String> = emptyList()
) {
    // Lazy so unrelated state.copy(...) updates (query keystrokes, sources, recent searches,
    // loading flags) never re-filter and allocate a fresh list unless read.
    val filteredResults: List<UnifiedMediaItem> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (mediaFilter == SearchMediaFilter.ALL && availabilityFilter == SearchAvailabilityFilter.ALL) {
            results
        } else {
            results.filter { item ->
                val matchesType = when (mediaFilter) {
                    SearchMediaFilter.ALL -> true
                    SearchMediaFilter.MOVIES -> item.mediaType == MediaType.MOVIE
                    SearchMediaFilter.TV_SHOWS -> item.mediaType != MediaType.MOVIE
                }
                val matchesAvail = when (availabilityFilter) {
                    SearchAvailabilityFilter.ALL -> true
                    SearchAvailabilityFilter.IN_LIBRARY -> item.hdStatus.isInLibrary || item.uhdStatus.isInLibrary
                    SearchAvailabilityFilter.REQUESTABLE -> !(item.hdStatus.isInLibrary || item.uhdStatus.isInLibrary)
                }
                matchesType && matchesAvail
            }
        }
    }
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    iptv: IptvRepository,
    private val sessionPreferences: SessionPreferences
) : ViewModel() {

    private val initialQuery: String = savedStateHandle.get<String>("query").orEmpty()
    private val initialPersonId: Int? = savedStateHandle.get<String>("personId")?.toIntOrNull()?.takeIf { it > 0 }
    private val initialJfPersonId: String? = savedStateHandle.get<String>("jfPersonId")?.takeIf { it.isNotBlank() }
    private val initialPersonName: String? = savedStateHandle.get<String>("personName")?.takeIf { it.isNotBlank() }

    private val strings: UiStrings
        get() = stringsForLanguage(sessionPreferences.cachedUiLanguage)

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

    private val sources = SourceSearch(
        scope = viewModelScope,
        auth = authRepository,
        loadGuide = catalogRepository::loadLiveTvChannelsAndPrograms,
        iptv = iptv,
        state = _uiState
    )

    private var searchJob: Job? = null
    private var suggestionsJob: Job? = null
    private var activePersonId: Int? = null
    private var activeJfPersonId: String? = null

    private fun resetForProfile(profile: UserProfile?) {
        searchJob?.cancel()
        suggestionsJob?.cancel()
        activePersonId = null
        activeJfPersonId = null
        sources.clear(resetGuide = true)
        _uiState.value = SearchUiState(
            isSeerrConfigured = sessionPreferences.isSeerrConfigured,
            recentSearches = profile?.recentSearches.orEmpty()
        )
    }

    init {
        viewModelScope.launch {
            var last: UserProfile? = null
            var initialized = false
            authRepository.activeProfileFlow.collect { profile ->
                if (!initialized || !sameSearchProfile(last, profile)) {
                    if (initialized) resetForProfile(profile)
                    initialized = true
                    last = profile
                    if (profile != null) loadTrendingSuggestions()
                }
                val recent = profile?.recentSearches.orEmpty()
                _uiState.update { it.copy(recentSearches = recent) }
            }
        }
        when {
            initialPersonId != null || initialJfPersonId != null -> selectPerson(
                personId = initialPersonId,
                jellyfinPersonId = initialJfPersonId,
                name = initialPersonName ?: initialQuery.ifBlank { strings.searchFilmographyFallback }
            )
            initialQuery.trim().length >= 2 -> onQueryChange(initialQuery)
        }
    }

    private fun loadTrendingSuggestions() {
        suggestionsJob?.cancel()
        suggestionsJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isLoadingSuggestions = true,
                    isSeerrConfigured = sessionPreferences.isSeerrConfigured
                )
            }
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val result = runCatchingCancellable {
                catalogRepository.loadTrendingTitles(userId, activeProfile = profile)
            }
            val active = authRepository.activeProfileFlow.first()
            if (!sameSearchProfile(profile, active)) return@launch
            ensureActive()
            result
                .onSuccess { trending ->
                    // Grid keys are derived from item ids; duplicates would crash the LazyVerticalGrid.
                    _uiState.update {
                        it.copy(trendingItems = trending.distinctBy { t -> t.id }, isLoadingSuggestions = false)
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingSuggestions = false) }
                }
        }
    }

    fun onQueryChange(newQuery: String) {
        activePersonId = null
        activeJfPersonId = null
        _uiState.update {
            it.copy(
                query = newQuery,
                selectedGenre = null,
                activePersonName = null,
                errorMessage = null
            )
        }
        searchJob?.cancel()
        sources.clear()
        if (newQuery.trim().length < 2) {
            _uiState.update {
                it.copy(results = emptyList(), personResults = emptyList(), isSearching = false, errorMessage = null)
            }
            return
        }
        sources.search(newQuery)
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(SEARCH_PAUSE_MS)
            _uiState.update { it.copy(isSearching = true, errorMessage = null) }
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val result = runCatchingCancellable {
                catalogRepository.searchUnifiedWithPeople(
                    userId = userId,
                    query = newQuery.trim(),
                    activeProfile = profile
                )
            }
            val active = authRepository.activeProfileFlow.first()
            if (!sameSearchProfile(profile, active)) return@launch
            // A newer keystroke may have superseded this search while it was in flight; never let
            // stale results land on top of the current query.
            ensureActive()
            result
                .onSuccess { (mediaResults, people) ->
                    _uiState.update {
                        if (it.query != newQuery) {
                            it
                        } else {
                            it.copy(
                                results = mediaResults.distinctBy { r -> r.id },
                                personResults = people.distinctBy { p -> p.id },
                                isSearching = false,
                                errorMessage = null
                            )
                        }
                    }
                }
                .onFailure { err ->
                    val message = UnifiedCatalogRepository.formatHttpError(err, strings.homeLoadFailed)
                    _uiState.update {
                        if (it.query != newQuery) {
                            it
                        } else {
                            it.copy(
                                results = emptyList(),
                                personResults = emptyList(),
                                isSearching = false,
                                errorMessage = message
                            )
                        }
                    }
                }
        }
    }

    /** Runs a recent search again. */
    fun runRecentSearch(query: String) {
        onQueryChange(query)
    }

    /** Retries the failed query, genre browse, or person filmography. */
    fun retry() {
        val state = _uiState.value
        val personName = state.activePersonName
        val genre = state.selectedGenre
        when {
            personName != null -> selectPerson(activePersonId, activeJfPersonId, personName)
            genre != null -> launchGenreSearch(genre)
            state.query.trim().length >= 2 -> onQueryChange(state.query)
            else -> loadTrendingSuggestions()
        }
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
            try {
                authRepository.updateProfile(profile.id) {
                    it.copy(recentSearches = UserProfile.withRecentSearch(it.recentSearches, query))
                }
            } catch (_: ProfilesUnreadableException) {
                // Keep navigation working when saved profiles cannot be updated.
            }
        }
    }

    fun clearRecentSearches() {
        _uiState.update { it.copy(recentSearches = emptyList()) }
        viewModelScope.launch(Dispatchers.IO) {
            val profile = authRepository.activeProfileFlow.first() ?: return@launch
            try {
                authRepository.updateProfile(profile.id) { it.copy(recentSearches = emptyList()) }
            } catch (_: ProfilesUnreadableException) {
                // Keep UI responsive when saved profiles cannot be updated.
            }
        }
    }

    fun selectGenre(genre: GenreFilterOption) {
        if (_uiState.value.selectedGenre?.id == genre.id || genre.id == "all") {
            clearFilter()
            return
        }
        launchGenreSearch(genre)
    }

    private fun launchGenreSearch(genre: GenreFilterOption) {
        activePersonId = null
        activeJfPersonId = null
        searchJob?.cancel()
        sources.clear()
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    query = "",
                    selectedGenre = genre,
                    activePersonName = null,
                    personResults = emptyList(),
                    isSearching = true,
                    errorMessage = null
                )
            }
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val result = runCatchingCancellable {
                catalogRepository.loadByGenre(userId, genre, activeProfile = profile)
            }
            val active = authRepository.activeProfileFlow.first()
            if (!sameSearchProfile(profile, active)) return@launch
            ensureActive()
            result
                .onSuccess { items ->
                    _uiState.update {
                        if (it.selectedGenre?.id != genre.id) {
                            it
                        } else {
                            it.copy(results = items.distinctBy { r -> r.id }, isSearching = false, errorMessage = null)
                        }
                    }
                }
                .onFailure { err ->
                    val message = UnifiedCatalogRepository.formatHttpError(err, strings.homeLoadFailed)
                    _uiState.update {
                        if (it.selectedGenre?.id != genre.id) {
                            it
                        } else {
                            it.copy(results = emptyList(), isSearching = false, errorMessage = message)
                        }
                    }
                }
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
        sources.clear()
        activePersonId = personId
        activeJfPersonId = jellyfinPersonId
        // Set synchronously (not inside the IO coroutine) so the very first frame already knows a
        // filmography is shown — the screen uses that to decide where initial focus goes.
        _uiState.update {
            it.copy(
                activePersonName = name,
                selectedGenre = null,
                personResults = emptyList(),
                isSearching = true,
                errorMessage = null
            )
        }
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val result = runCatchingCancellable {
                catalogRepository.loadPersonCredits(
                    userId = userId,
                    personId = personId,
                    jellyfinPersonId = jellyfinPersonId,
                    personName = name,
                    activeProfile = profile
                )
            }
            val active = authRepository.activeProfileFlow.first()
            if (!sameSearchProfile(profile, active)) return@launch
            ensureActive()
            result
                .onSuccess { items ->
                    _uiState.update {
                        if (it.activePersonName != name) {
                            it
                        } else {
                            it.copy(results = items.distinctBy { r -> r.id }, isSearching = false, errorMessage = null)
                        }
                    }
                }
                .onFailure { err ->
                    val message = UnifiedCatalogRepository.formatHttpError(err, strings.homeLoadFailed)
                    _uiState.update {
                        if (it.activePersonName != name) {
                            it
                        } else {
                            it.copy(results = emptyList(), isSearching = false, errorMessage = message)
                        }
                    }
                }
        }
    }

    fun clearFilter() {
        searchJob?.cancel()
        sources.clear()
        activePersonId = null
        activeJfPersonId = null
        _uiState.update {
            it.copy(
                query = "",
                selectedGenre = null,
                activePersonName = null,
                results = emptyList(),
                personResults = emptyList(),
                isSearching = false,
                errorMessage = null
            )
        }
    }
}
