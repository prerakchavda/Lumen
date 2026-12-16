package com.seerflix.tv.feature.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.SOURCE_HIT_LIMIT
import com.seerflix.tv.core.iptv.SourceHit
import com.seerflix.tv.core.iptv.lookup
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.PersonSearchResult
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.SessionPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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
private const val SOURCES_PAUSE_MS = 400L
private const val GUIDE_LIFETIME_MS = 120_000L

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
    /** This profile's recent searches, newest first. */
    val recentSearches: List<String> = emptyList()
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

@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    private val iptv: IptvRepository,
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

    private var sourceJob: Job? = null
    private var guide: kotlinx.coroutines.Deferred<List<com.seerflix.tv.core.model.LiveTvChannel>>? = null
    private var guideUser: String? = null
    private var guideTime = 0L

    private fun clearSources() {
        sourceJob?.cancel()
        _uiState.update { it.copy(sources = emptyMap()) }
    }

    private fun searchSources(input: String) {
        val query = input.trim()
        sourceJob = viewModelScope.launch {
            delay(SOURCES_PAUSE_MS)
            val profile = authRepository.activeProfileFlow.first() ?: return@launch
            if (profile.isRestricted) return@launch
            val user = profile.jellyfinUserId
            val now = System.currentTimeMillis()
            if (guideUser != user || guide == null || now - guideTime > GUIDE_LIFETIME_MS) {
                guide?.cancel()
                guideUser = user
                guideTime = now
                guide = viewModelScope.async(Dispatchers.IO) { catalogRepository.loadLiveTvChannelsAndPrograms(user) }
            }
            val currentGuide = guide
            suspend fun publish(key: String, loader: suspend () -> List<SourceHit>) {
                val hits = try { loader() } catch (e: CancellationException) { throw e } catch (_: Exception) { return }
                ensureActive()
                if (hits.isEmpty()) return
                val active = authRepository.activeProfileFlow.first()
                if (active == null || active.id != profile.id || active.isRestricted) return
                _uiState.update { if (it.query == input) it.copy(sources = it.sources + (key to hits)) else it }
            }
            launch(Dispatchers.IO) {
                publish("Jellyfin") {
                    val time = System.currentTimeMillis()
                    currentGuide?.await().orEmpty().asSequence().mapNotNull { channel ->
                        val program = channel.programs.firstOrNull { it.startMs <= time && time < it.endMs }
                            ?: channel.currentProgram?.takeIf { it.endMs == 0L || it.endMs > time }
                        if (channel.name.contains(query, true) || program?.title?.contains(query, true) == true) {
                            SourceHit(
                                listOfNotNull(channel.name, program?.title).joinToString(" · "),
                                channelId = channel.id
                            )
                        } else {
                            null
                        }
                    }.take(SOURCE_HIT_LIMIT).toList()
                }
            }
            for (section in IptvSection.entries) launch(Dispatchers.IO) {
                publish(section.name) { iptv.lookup(section, query) }
            }
        }
    }

    private var searchJob: Job? = null

    private var suggestionsJob: Job? = null

    private fun resetForProfile(profile: UserProfile?) {
        searchJob?.cancel()
        suggestionsJob?.cancel()
        clearSources()
        guide?.cancel()
        guide = null
        guideUser = null
        _uiState.value = SearchUiState(
            isSeerrConfigured = sessionPreferences.isSeerrConfigured,
            recentSearches = profile?.recentSearches.orEmpty()
        )
    }

    init {
        viewModelScope.launch {
            var last: Triple<String?, String?, Boolean?>? = null
            authRepository.activeProfileFlow.collect { profile ->
                val identity = Triple(profile?.id, profile?.jellyfinUserId, profile?.isRestricted)
                if (last != identity) {
                    if (last != null) resetForProfile(profile)
                    last = identity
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
                name = initialPersonName ?: initialQuery.ifBlank {
                    stringsForLanguage(sessionPreferences.cachedUiLanguage).searchFilmographyFallback
                }
            )
            initialQuery.trim().length >= 2 -> onQueryChange(initialQuery)
        }
    }

    private fun loadTrendingSuggestions() {
        suggestionsJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isLoadingSuggestions = true,
                    isSeerrConfigured = sessionPreferences.isSeerrConfigured
                )
            }
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val trending = catalogRepository.loadTrendingTitles(userId, activeProfile = profile)
            ensureActive()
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
        clearSources()
        if (newQuery.trim().length < 2) {
            _uiState.update { it.copy(results = emptyList(), personResults = emptyList(), isSearching = false) }
            return
        }
        searchSources(newQuery)
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(SEARCH_PAUSE_MS)
            _uiState.update { it.copy(isSearching = true) }
            val profile = authRepository.activeProfileFlow.first()
            val userId = profile?.jellyfinUserId.orEmpty()
            val (mediaResults, people) = catalogRepository.searchUnifiedWithPeople(
                userId = userId,
                query = newQuery.trim(),
                activeProfile = profile
            )
            val active = authRepository.activeProfileFlow.first()
            if (active?.id != profile?.id || active?.isRestricted != profile?.isRestricted) return@launch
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
                        isSearching = false
                    )
                }
            }
        }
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
        clearSources()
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
        clearSources()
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
        clearSources()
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
