package com.seerflix.tv.feature.iptv

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.iptv.IptvAccountInfo
import com.seerflix.tv.core.iptv.IptvAuthException
import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvEpisode
import com.seerflix.tv.core.iptv.IptvLiveView
import com.seerflix.tv.core.iptv.IptvMetadataRepository
import com.seerflix.tv.core.iptv.IptvMovie
import com.seerflix.tv.core.iptv.IptvMovieDetail
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.IptvSeries
import com.seerflix.tv.core.iptv.IptvSeriesDetail
import com.seerflix.tv.core.iptv.IptvSort
import com.seerflix.tv.core.iptv.bookmark
import com.seerflix.tv.core.iptv.isAdultCategoryName
import com.seerflix.tv.core.iptv.orderedEpisodes
import com.seerflix.tv.core.iptv.playable
import com.seerflix.tv.core.iptv.queueFor
import com.seerflix.tv.core.iptv.withIptvRow
import com.seerflix.tv.core.network.PlayerClient
import com.seerflix.tv.core.network.SessionPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.text.Normalizer
import javax.inject.Inject

private data class PersonalData(
    val favorites: Set<String>,
    val resume: List<IptvResumeEntry>,
    val hideAdult: Boolean,
    val accountInfo: IptvAccountInfo?
)

/** Built-in list entries shown above the provider's own categories. */
object IptvVirtualCategory {
    const val CONTINUE = "__continue__"
    const val FAVORITES = "__favorites__"
    const val RECENT = "__recent__"
    const val NEWEST = "__newest__"
    const val ALL = "__all__"
}

@Immutable
data class IptvCategoryEntry(val id: String, val name: String, val virtual: Boolean)

@Immutable
data class IptvUiState(
    val accountChecked: Boolean = false,
    val signedIn: Boolean = false,
    val section: IptvSection = IptvSection.LIVE,
    val categories: List<IptvCategoryEntry> = emptyList(),
    val selectedCategoryId: String = IptvVirtualCategory.ALL,
    val loading: Boolean = false,
    /** The current load needs the provider's whole list and it isn't saved yet (first time only). */
    val loadingFullList: Boolean = false,
    val error: String? = null,
    val query: String = "",
    /** Which list the items on screen are for ([listKey]); differs from the selection while it loads. */
    val itemsKey: String? = null,
    val channels: List<IptvChannel> = emptyList(),
    val movies: List<IptvMovie> = emptyList(),
    val series: List<IptvSeries> = emptyList(),
    /** Section "Continue watching" for Series: saved episodes. */
    val continueEpisodes: List<IptvResumeEntry> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val history: List<IptvResumeEntry> = emptyList(),
    val resumeByKey: Map<String, IptvResumeEntry> = emptyMap(),
    val accountInfo: IptvAccountInfo? = null,
    val hideAdult: Boolean = true,
    /** Items per category id (provider ids and the built-in lists); filled once the full list is around. */
    val categoryCounts: Map<String, Int> = emptyMap(),
    val sorts: Map<IptvSection, IptvSort> = emptyMap(),
    val liveView: IptvLiveView = IptvLiveView.LIST,
    val previewEnabled: Boolean = false,
    /** Hidden provider categories ("SECTION:id" -> name), all sections. */
    val hiddenCategories: Map<String, String> = emptyMap(),
    val pinnedCategories: List<String> = emptyList(),
    val catchup: IptvCatchupState? = null,
    // Sign-in form
    val formServer: String = "",
    val formUsername: String = "",
    val formPassword: String = "",
    val formUserAgent: String = "",
    val signingIn: Boolean = false,
    val formError: String? = null,
    val showAccount: Boolean = false,
    // Details
    val movieDetail: IptvMovieDetail? = null,
    val seriesDetail: IptvSeriesDetail? = null,
    val selectedSeason: Int? = null,
    val detailLoading: Boolean = false
) {
    /** What the items on screen should be for: section + category, or section + search. */
    val listKey: String get() = listKeyOf(section, selectedCategoryId, query)

    val sort: IptvSort get() = sorts[section] ?: IptvSort.DEFAULT

    /** Built-in lists keep their own order (most recent first); sorting doesn't apply. */
    val sortApplies: Boolean
        get() = query.isNotBlank() || selectedCategoryId !in setOf(
            IptvVirtualCategory.RECENT, IptvVirtualCategory.CONTINUE, IptvVirtualCategory.NEWEST
        )

    val showGuide: Boolean get() = section == IptvSection.LIVE && liveView == IptvLiveView.GUIDE
}

/** Catch-up list for one channel. */
@Immutable
data class IptvCatchupState(
    val channel: IptvChannel,
    val programmes: List<IptvProgramme> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false
)

/** Sort orders offered for [section], in the order the sort button cycles through them. */
fun sortsFor(section: IptvSection): List<IptvSort> = when (section) {
    IptvSection.LIVE -> listOf(IptvSort.DEFAULT, IptvSort.NUMBER, IptvSort.NAME)
    IptvSection.MOVIES, IptvSection.SERIES -> listOf(IptvSort.DEFAULT, IptvSort.ADDED, IptvSort.NAME, IptvSort.RATING)
}

internal fun listKeyOf(section: IptvSection, categoryId: String, query: String): String =
    if (query.isNotBlank()) "${section.name}|q:${query.trim().lowercase()}" else "${section.name}|c:$categoryId"

@HiltViewModel
class IptvViewModel @Inject constructor(
    private val repository: IptvRepository,
    private val metadata: IptvMetadataRepository,
    private val sessionPreferences: SessionPreferences,
    /** For the channel preview's player. */
    @PlayerClient val playerHttpClient: OkHttpClient,
    val sharedPlayer: IptvSharedPlayer,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val personal = repository.personal(sessionPreferences.cachedActiveProfileId, viewModelScope)

    /**
     * Set when opened from a Lumen details page for one show (route `iptv/series/{seriesId}`): only
     * that show's episodes are shown, and the hub's lists aren't loaded.
     */
    val linkedSeriesId: Long? = savedStateHandle.get<String>("seriesId")?.toLongOrNull()

    /** Posters from TMDB for grid cards whose provider artwork is missing or broken ("movie:id" / "series:id"). */
    private val _fallbackPosters = MutableStateFlow<Map<String, String>>(emptyMap())
    val fallbackPosters: StateFlow<Map<String, String>> = _fallbackPosters.asStateFlow()
    private val posterSlots = Semaphore(3)

    /** UI strings for the active profile's language, read when a message is produced. */
    private val strings: UiStrings
        get() = stringsForLanguage(sessionPreferences.cachedUiLanguage)

    private val _state = MutableStateFlow(IptvUiState())
    val state: StateFlow<IptvUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    /** Now / next by channel stream id, for the rows on screen and the focused channel's panel. */
    private val _epg = MutableStateFlow<Map<Long, List<IptvProgramme>>>(emptyMap())
    val epg: StateFlow<Map<Long, List<IptvProgramme>>> = _epg.asStateFlow()
    private var epgJob: Job? = null
    private var guideEpoch = 0
    private var epgRequested = HashSet<Long>()

    /** Several hours of guide per channel, for the timeline view. */
    private val _guide = MutableStateFlow<Map<Long, List<IptvProgramme>>>(emptyMap())
    val guide: StateFlow<Map<Long, List<IptvProgramme>>> = _guide.asStateFlow()
    private var guideRequested = HashSet<Long>()
    private var countsJob: Job? = null

    /**
     * True from the moment playback is requested until the hub is shown again: pauses new delayed
     * preview loads during navigation while keeping the shared ExoPlayer stream alive for handoff.
     */
    private val _previewSuspended = MutableStateFlow(false)
    val previewSuspended: StateFlow<Boolean> = _previewSuspended.asStateFlow()

    /** The hub is on screen again (back from the player). */
    fun resumePreview() {
        _previewSuspended.value = false
    }

    /** Stops the shared preview stream (e.g. when leaving Live TV or disabling previews). */
    fun stopPreview() {
        sharedPlayer.stop()
    }

    fun setWatched(detail: IptvSeriesDetail, ep: IptvEpisode, watched: Boolean) {
        val entry = ep.playable(detail.series).bookmark(0L, 0L, System.currentTimeMillis())
        personal.saveResume(entry, manual = watched)
    }

    init {
        viewModelScope.launch {
            personal.history.collect { entries ->
                _state.update { it.copy(history = entries) }
                val state = _state.value
                if (state.signedIn && state.section != IptvSection.LIVE && linkedSeriesId == null) {
                    refreshCounts()
                    if (state.selectedCategoryId == IptvVirtualCategory.RECENT) reloadItems(silent = true)
                }
            }
        }
        viewModelScope.launch {
            val account = repository.currentAccount()
            _state.update {
                it.copy(
                    accountChecked = true,
                    signedIn = account != null,
                    formServer = account?.serverUrl.orEmpty(),
                    formUsername = account?.username.orEmpty(),
                    formUserAgent = account?.userAgent.orEmpty()
                )
            }
            if (account != null && linkedSeriesId != null) {
                openLinkedSeries(linkedSeriesId)
            } else if (account != null) {
                loadSection(IptvSection.LIVE)
                launch { repository.refreshAccountInfo() }
            }
        }
        viewModelScope.launch {
            combine(
                personal.favorites,
                personal.resume,
                repository.hideAdult,
                repository.accountInfo,
                personal.recentChannels
            ) { fav, resume, hide, info, _ -> PersonalData(fav, resume, hide, info) }
                .collect { data ->
                    val hideChanged = _state.value.hideAdult != data.hideAdult
                    _state.update { s ->
                        s.copy(
                            favorites = data.favorites,
                            resumeByKey = data.resume.associateBy { it.key },
                            continueEpisodes = data.resume.filter { it.kind == IptvSection.SERIES.name },
                            hideAdult = data.hideAdult,
                            accountInfo = data.accountInfo
                        )
                    }
                    refreshCounts()
                    // Virtual lists depend on favourites / recents / resume points: keep them current.
                    val selected = _state.value.selectedCategoryId
                    val virtualList = selected == IptvVirtualCategory.FAVORITES ||
                        selected == IptvVirtualCategory.CONTINUE || selected == IptvVirtualCategory.RECENT
                    if (_state.value.signedIn && _state.value.categories.isNotEmpty() && (hideChanged || virtualList)) {
                        if (hideChanged) loadSection(_state.value.section) else reloadItems(silent = true)
                    }
                }
        }
    }

    init {
        // A stale saved catalogue was shown and the provider's fresh copy just arrived.
        viewModelScope.launch {
            repository.catalogUpdates.collect { section ->
                val s = _state.value
                if (s.signedIn && s.section == section && s.categories.isNotEmpty() && !s.loading) {
                    refreshCategoryList()
                    reloadItems(silent = true)
                    refreshCounts()
                }
            }
        }
        // Category layout, sort order, guide view and preview.
        viewModelScope.launch {
            combine(
                repository.hiddenCategories,
                repository.pinnedCategories,
                repository.sorts,
                repository.liveView,
                repository.preview
            ) { hidden, pinned, sorts, view, preview -> listOf(hidden, pinned, sorts, view, preview) }
                .collect { values ->
                    @Suppress("UNCHECKED_CAST")
                    val hidden = values[0] as Map<String, String>

                    @Suppress("UNCHECKED_CAST")
                    val pinned = values[1] as List<String>

                    @Suppress("UNCHECKED_CAST")
                    val sorts = values[2] as Map<IptvSection, IptvSort>
                    val before = _state.value
                    _state.update {
                        it.copy(
                            hiddenCategories = hidden,
                            pinnedCategories = pinned,
                            sorts = sorts,
                            liveView = values[3] as IptvLiveView,
                            previewEnabled = values[4] as Boolean
                        )
                    }
                    if (!before.signedIn || before.categories.isEmpty()) return@collect
                    val hiddenChanged = before.hiddenCategories != hidden
                    if (hiddenChanged) {
                        // Hidden categories also drop out of "All" and search: reload once the list is rebuilt.
                        refreshCategoryList(thenReload = true)
                    } else if (before.pinnedCategories != pinned) {
                        refreshCategoryList()
                    } else if (before.sorts[before.section] != sorts[before.section]) {
                        reloadItems(silent = true)
                    }
                }
        }
    }

    // ---- Sign-in ----------------------------------------------------------------------------------

    fun updateServer(v: String) = _state.update { it.copy(formServer = v, formError = null) }
    fun updateUsername(v: String) = _state.update { it.copy(formUsername = v, formError = null) }
    fun updatePassword(v: String) = _state.update { it.copy(formPassword = v, formError = null) }
    fun updateUserAgent(v: String) = _state.update { it.copy(formUserAgent = v, formError = null) }

    fun signIn() {
        val s = _state.value
        if (s.signingIn) return
        _state.update { it.copy(signingIn = true, formError = null) }
        viewModelScope.launch {
            val result = repository.signIn(s.formServer, s.formUsername, s.formPassword, s.formUserAgent)
            result.onSuccess {
                resetProvider()
                personal.rebindProvider()
                _state.update { it.copy(signingIn = false, signedIn = true, showAccount = false, formPassword = "") }
                loadSection(IptvSection.LIVE)
            }.onFailure { e ->
                _state.update { it.copy(signingIn = false, formError = friendlyError(e)) }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            resetProvider()
            repository.signOut()
            _state.update { IptvUiState(accountChecked = true) }
        }
    }

    fun showAccount(show: Boolean) = _state.update { it.copy(showAccount = show) }

    fun setHideAdult(hide: Boolean) {
        viewModelScope.launch { repository.setHideAdult(hide) }
    }

    private fun resetProvider() {
        loadJob?.cancel()
        countsJob?.cancel()
        stopPreview()
        clearGuideRows()
    }

    private fun clearGuideRows() {
        guideEpoch++
        _fallbackPosters.value = emptyMap()
        epgJob?.cancel()
        epgRequested = HashSet()
        guideRequested = HashSet()
        _epg.value = emptyMap()
        _guide.value = emptyMap()
    }

    /** Refresh button: drops the saved lists and asks the provider again. */
    fun refreshAll() {
        repository.clearCaches(includeDisk = true)
        clearGuideRows()
        viewModelScope.launch { repository.refreshAccountInfo() }
        loadSection(_state.value.section, keepCategory = true)
    }

    // ---- Browsing ---------------------------------------------------------------------------------

    fun selectSection(section: IptvSection) {
        if (section == _state.value.section && _state.value.categories.isNotEmpty()) return
        loadSection(section)
    }

    fun selectCategory(id: String) {
        if (id == _state.value.selectedCategoryId) return
        _state.update { it.copy(selectedCategoryId = id) }
        reloadItems()
    }

    fun updateQuery(q: String) {
        if (q == _state.value.query) return
        _state.update { it.copy(query = q) }
        reloadItems(debounceMs = if (q.isBlank()) 0 else 350)
    }

    /** The keyboard's Search key: run the search now instead of after the typing pause. */
    fun submitSearch() {
        if (_state.value.query.isBlank()) return
        if (_state.value.itemsKey == _state.value.listKey && !_state.value.loading) return
        reloadItems()
    }

    fun clearSearch() = updateQuery("")

    private fun loadSection(section: IptvSection, keepCategory: Boolean = false) {
        loadJob?.cancel()
        val previousCategory = _state.value.selectedCategoryId.takeIf { keepCategory }
        _state.update {
            it.copy(
                section = section,
                categories = emptyList(),
                channels = emptyList(),
                movies = emptyList(),
                series = emptyList(),
                itemsKey = null,
                loading = true,
                error = null
            )
        }
        loadJob = viewModelScope.launch {
            try {
                val (entries, provider) = buildCategoryEntries(section)
                // Open on something with content: Continue watching / Favorites when there is any,
                // otherwise the provider's first category (small, loads fast) rather than "All".
                val s = _state.value
                val fullReady = repository.hasFullList(section)
                val initial = when {
                    previousCategory != null && entries.any { it.id == previousCategory } -> previousCategory
                    section != IptvSection.LIVE &&
                        s.resumeByKey.values.any { it.kind == section.name } -> IptvVirtualCategory.CONTINUE
                    // Favorites / recents need the whole channel list: only open on them once it's saved
                    // or for Live, where the list is small enough to be worth the wait.
                    section == IptvSection.LIVE &&
                        s.favorites.any { it.startsWith("live:") } -> IptvVirtualCategory.FAVORITES
                    section == IptvSection.LIVE &&
                        personal.recentChannels.value.isNotEmpty() -> IptvVirtualCategory.RECENT
                    fullReady && section != IptvSection.LIVE &&
                        s.favorites.any { it.startsWith(section.name.lowercase() + ":") } ->
                        IptvVirtualCategory.FAVORITES
                    provider.isNotEmpty() -> provider.first().id
                    else -> IptvVirtualCategory.ALL
                }
                _state.update { it.copy(categories = entries, selectedCategoryId = initial) }
                // Search and Favorites read the whole list: start it now, in the background.
                val prefetch = repository.prefetch(section)
                refreshCounts()
                launch {
                    prefetch.join()
                    if (_state.value.section == section) refreshCounts()
                }
                loadItems()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendlyError(e)) }
            }
        }
    }

    /** Re-reads the provider's categories (after a background refresh) without changing the selection. */
    private fun refreshCategoryList(thenReload: Boolean = false) {
        viewModelScope.launch {
            val section = _state.value.section
            val entries = runCatching { buildCategoryEntries(section).first }.getOrNull() ?: return@launch
            var selectionGone = false
            _state.update { s ->
                if (s.section != section) return@update s
                selectionGone = entries.none { it.id == s.selectedCategoryId }
                s.copy(
                    categories = entries,
                    selectedCategoryId = if (selectionGone) IptvVirtualCategory.ALL else s.selectedCategoryId
                )
            }
            if (thenReload || selectionGone) {
                reloadItems(silent = !selectionGone)
                refreshCounts()
            }
        }
    }

    private suspend fun buildCategoryEntries(section: IptvSection): Pair<List<IptvCategoryEntry>, List<IptvCategory>> {
        val hideAdult = _state.value.hideAdult
        val hidden = repository.hiddenCategories.value
        val pinned = repository.pinnedCategories.value
        val strings = strings
        val provider = repository.categories(section)
            .filterNot { hideAdult && isAdultCategoryName(it.name) }
            .filterNot { IptvRepository.categoryKey(section, it.id) in hidden }
            .let { list ->
                // Moved-to-top categories first, in the order they were moved; the rest as the provider lists them.
                val rank = pinned.withIndex().associate { (i, key) -> key to i }
                list.sortedBy { rank[IptvRepository.categoryKey(section, it.id)] ?: Int.MAX_VALUE }
            }
        val virtual = buildList {
            when (section) {
                IptvSection.LIVE -> {
                    add(IptvCategoryEntry(IptvVirtualCategory.FAVORITES, strings.iptvCatFavorites, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.RECENT, strings.iptvCatRecent, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.ALL, strings.iptvCatAllChannels, true))
                }
                IptvSection.MOVIES -> {
                    add(IptvCategoryEntry(IptvVirtualCategory.CONTINUE, strings.iptvCatContinue, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.RECENT, strings.iptvCatRecent, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.FAVORITES, strings.iptvCatFavorites, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.NEWEST, strings.iptvCatRecentlyAdded, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.ALL, strings.iptvCatAllMovies, true))
                }
                IptvSection.SERIES -> {
                    add(IptvCategoryEntry(IptvVirtualCategory.CONTINUE, strings.iptvCatContinue, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.RECENT, strings.iptvCatRecent, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.FAVORITES, strings.iptvCatFavorites, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.NEWEST, strings.iptvCatRecentlyUpdated, true))
                    add(IptvCategoryEntry(IptvVirtualCategory.ALL, strings.iptvCatAllSeries, true))
                }
            }
        }
        return (virtual + provider.map { IptvCategoryEntry(it.id, it.name, false) }) to provider
    }

    private fun reloadItems(debounceMs: Long = 0, silent: Boolean = false) {
        loadJob?.cancel()
        if (!silent) _state.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            try {
                loadItems()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendlyError(e)) }
            }
        }
    }

    private suspend fun loadItems() {
        val s = _state.value
        val key = s.listKey
        val query = s.query.trim()
        // A search looks through the whole section, whatever category is selected.
        val categoryId = if (query.isNotEmpty()) IptvVirtualCategory.ALL else s.selectedCategoryId
        val isHidden = hiddenCategoryFilter(s)
        val needsFull = categoryId == IptvVirtualCategory.ALL || categoryId == IptvVirtualCategory.FAVORITES ||
            categoryId == IptvVirtualCategory.RECENT || categoryId == IptvVirtualCategory.NEWEST
        val needsDownload = needsFull && !repository.hasFullList(s.section)
        _state.update { it.copy(loadingFullList = needsDownload) }
        withContext(Dispatchers.Default) { loadItemsFor(s, key, query, categoryId, isHidden) }
    }

    private suspend fun loadItemsFor(
        s: IptvUiState,
        key: String,
        query: String,
        categoryId: String,
        isHidden: (String?) -> Boolean
    ) {
        when (s.section) {
            IptvSection.LIVE -> {
                val list = when (categoryId) {
                    IptvVirtualCategory.FAVORITES -> repository.channels(null)
                        .filter { IptvRepository.favoriteKey(IptvSection.LIVE, it.streamId) in s.favorites }
                    IptvVirtualCategory.RECENT -> {
                        val byId = repository.channels(null).associateBy { it.streamId }
                        personal.recentChannels.value.mapNotNull { byId[it] }
                    }
                    IptvVirtualCategory.ALL -> repository.channels(null)
                    else -> repository.channels(categoryId)
                }.filterNot { isHidden(it.categoryId) }.matching(query) { it.name }
                    .let { if (s.sortApplies) sortChannels(it, s.sort) else it }
                // Ignore a list the user has already moved away from.
                _state.update {
                    if (it.listKey != key) {
                        it
                    } else {
                        it.copy(
                            channels = list,
                            itemsKey = key,
                            loading = false,
                            loadingFullList = false,
                            error = null
                        )
                    }
                }
            }
            IptvSection.MOVIES -> {
                val list = when (categoryId) {
                    IptvVirtualCategory.CONTINUE ->
                        s.resumeByKey.values
                            .filter { it.kind == IptvSection.MOVIES.name }
                            .sortedByDescending { it.updatedAtMs }
                            .map { IptvMovie(it.id, it.title, it.imageUrl, null, null, it.containerExtension, null) }
                    IptvVirtualCategory.RECENT -> {
                        val byId = repository.movies(null).associateBy { it.streamId }
                        s.history.filter { it.kind == IptvSection.MOVIES.name }.mapNotNull { byId[it.id] }
                    }
                    IptvVirtualCategory.FAVORITES -> repository.movies(null)
                        .filter { IptvRepository.favoriteKey(IptvSection.MOVIES, it.streamId) in s.favorites }
                    IptvVirtualCategory.NEWEST -> repository.movies(null)
                        .sortedByDescending { it.addedEpochSec ?: 0 }.take(NEWEST_LIMIT)
                    IptvVirtualCategory.ALL -> repository.movies(null)
                    else -> repository.movies(categoryId)
                }.filterNot { isHidden(it.categoryId) }.matching(query) { it.name }
                    .let { if (s.sortApplies) sortMovies(it, s.sort) else it }
                // Ignore a list the user has already moved away from.
                _state.update {
                    if (it.listKey != key) {
                        it
                    } else {
                        it.copy(
                            movies = list,
                            itemsKey = key,
                            loading = false,
                            loadingFullList = false,
                            error = null
                        )
                    }
                }
            }
            IptvSection.SERIES -> {
                val list = when (categoryId) {
                    // Rendered from continueEpisodes instead.
                    IptvVirtualCategory.CONTINUE -> emptyList()
                    IptvVirtualCategory.RECENT -> {
                        val byId = repository.series(null).associateBy { it.seriesId }
                        s.history.mapNotNull { it.seriesId }.distinct().mapNotNull { byId[it] }
                    }
                    IptvVirtualCategory.FAVORITES -> repository.series(null)
                        .filter { IptvRepository.favoriteKey(IptvSection.SERIES, it.seriesId) in s.favorites }
                    IptvVirtualCategory.NEWEST -> repository.series(null)
                        .sortedByDescending { it.lastModifiedEpochSec ?: 0 }.take(NEWEST_LIMIT)
                    IptvVirtualCategory.ALL -> repository.series(null)
                    else -> repository.series(categoryId)
                }.filterNot { isHidden(it.categoryId) }.matching(query) { it.name }
                    .let { if (s.sortApplies) sortSeries(it, s.sort) else it }
                // Ignore a list the user has already moved away from.
                _state.update {
                    if (it.listKey != key) {
                        it
                    } else {
                        it.copy(
                            series = list,
                            itemsKey = key,
                            loading = false,
                            loadingFullList = false,
                            error = null
                        )
                    }
                }
            }
        }
    }

    /** True when [categoryId] belongs to a category the adult filter hid. */
    private fun hiddenCategoryFilter(s: IptvUiState): (String?) -> Boolean {
        val visible = s.categories.filterNot { it.virtual }.map { it.id }.toSet()
        return { id ->
            id != null && (
                (s.hideAdult && visible.isNotEmpty() && id !in visible) ||
                    (s.hiddenCategories.isNotEmpty() && IptvRepository.categoryKey(s.section, id) in s.hiddenCategories)
                )
        }
    }

    /** Every word must appear in the name; accents and case are ignored ("cafe" finds "Café"). */
    private fun <T> List<T>.matching(query: String, name: (T) -> String): List<T> {
        if (query.isEmpty()) return this
        val words = searchForm(query).split(' ').filter { it.isNotBlank() }
        return filter { item ->
            val n = searchForm(name(item))
            words.all { it in n }
        }
    }

    private fun sortChannels(list: List<IptvChannel>, sort: IptvSort): List<IptvChannel> = when (sort) {
        IptvSort.NUMBER -> list.sortedWith(
            compareBy<IptvChannel> { if (it.number > 0) it.number else Int.MAX_VALUE }.thenBy { it.name.lowercase() }
        )
        IptvSort.NAME -> list.sortedBy { searchForm(it.name) }
        else -> list
    }

    private fun sortMovies(list: List<IptvMovie>, sort: IptvSort): List<IptvMovie> = when (sort) {
        IptvSort.NAME -> list.sortedBy { searchForm(it.name) }
        IptvSort.ADDED -> list.sortedByDescending { it.addedEpochSec ?: 0 }
        IptvSort.RATING -> list.sortedByDescending { it.rating ?: 0.0 }
        else -> list
    }

    private fun sortSeries(list: List<IptvSeries>, sort: IptvSort): List<IptvSeries> = when (sort) {
        IptvSort.NAME -> list.sortedBy { searchForm(it.name) }
        IptvSort.ADDED -> list.sortedByDescending { it.lastModifiedEpochSec ?: 0 }
        IptvSort.RATING -> list.sortedByDescending { it.rating ?: 0.0 }
        else -> list
    }

    /** Sort button: next order for this section. */
    fun cycleSort() {
        val s = _state.value
        val options = sortsFor(s.section)
        val next = options[(options.indexOf(s.sort).coerceAtLeast(0) + 1) % options.size]
        // Shown at once; the saved setting follows.
        _state.update { it.copy(sorts = it.sorts + (s.section to next)) }
        repository.setSort(s.section, next)
        reloadItems(silent = true)
    }

    fun setLiveView(view: IptvLiveView) = repository.setLiveView(view)

    fun setPreviewEnabled(enabled: Boolean) = repository.setPreview(enabled)

    // ---- Categories: move to top / hide --------------------------------------------------------

    fun isCategoryPinned(id: String): Boolean =
        IptvRepository.categoryKey(_state.value.section, id) in _state.value.pinnedCategories

    fun setCategoryPinned(id: String, pinned: Boolean) = repository.setCategoryPinned(_state.value.section, id, pinned)

    fun hideCategory(entry: IptvCategoryEntry) {
        if (entry.virtual) return
        val s = _state.value
        if (s.selectedCategoryId == entry.id) {
            _state.update { it.copy(selectedCategoryId = IptvVirtualCategory.ALL) }
        }
        repository.setCategoryHidden(s.section, IptvCategory(entry.id, entry.name), hidden = true)
    }

    fun unhideCategory(key: String) = repository.unhideCategory(key)

    /** Counts next to each category; provider categories need the full list, so they appear once it's loaded. */
    private fun refreshCounts() {
        countsJob?.cancel()
        countsJob = viewModelScope.launch(Dispatchers.Default) {
            val s = _state.value
            if (!s.signedIn || linkedSeriesId != null) return@launch
            val section = s.section
            val prefix = section.name.lowercase() + ":"
            val counts = HashMap<String, Int>()
            counts[IptvVirtualCategory.FAVORITES] = s.favorites.count { it.startsWith(prefix) }
            if (section == IptvSection.LIVE) {
                counts[IptvVirtualCategory.RECENT] = personal.recentChannels.value.size
            } else {
                counts[IptvVirtualCategory.CONTINUE] = s.resumeByKey.values.count { it.kind == section.name }
                counts[IptvVirtualCategory.RECENT] = s.history.filter { it.kind == section.name }
                    .distinctBy { it.seriesId ?: it.id }.size
            }
            if (repository.hasFullList(section)) {
                val isHidden = hiddenCategoryFilter(s)
                try {
                    val ids = when (section) {
                        IptvSection.LIVE -> repository.channels(null).asSequence().map { it.categoryId }
                        IptvSection.MOVIES -> repository.movies(null).asSequence().map { it.categoryId }
                        IptvSection.SERIES -> repository.series(null).asSequence().map { it.categoryId }
                    }
                    counts.putAll(visibleCategoryCounts(ids, isHidden))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Preserve virtual counts when the provider catalogue isn't available.
                }
            }
            ensureActive()
            _state.update { if (it.section == section) it.copy(categoryCounts = counts) else it }
        }
    }

    // ---- Number entry ---------------------------------------------------------------------------

    /**
     * Remote number keys: plays the channel with that number. The list on screen is the zapping list
     * when it has the channel; otherwise all channels. Returns false when there's no such channel.
     */
    suspend fun tuneNumber(number: Int): Boolean {
        val shown = _state.value.channels
        shown.firstOrNull { it.number == number }?.let { channel ->
            if (_state.value.section == IptvSection.LIVE) {
                playChannel(channel)
                return true
            }
        }
        val all = runCatching { repository.channels(null) }.getOrNull() ?: return false
        val isHidden = hiddenCategoryFilter(_state.value)
        val (queue, index) = withContext(Dispatchers.Default) {
            all.numberedQueue(number) { !isHidden(it.categoryId) }
        } ?: return false
        _previewSuspended.value = true
        repository.setQueue(queue, index)
        return true
    }

    // ---- Guide ------------------------------------------------------------------------------------

    /** A guide row came on screen: fetch several hours of its programmes. */
    fun requestGuide(channel: IptvChannel) {
        repository.cachedGuide(channel.streamId)?.let { cached ->
            if (_guide.value[channel.streamId] !== cached) _guide.update { it.withIptvRow(channel.streamId, cached) }
            return
        }
        requestListing(channel.streamId, timeline = true)
    }

    // ---- Catch-up ---------------------------------------------------------------------------------

    fun openCatchup(channel: IptvChannel) {
        _state.update { it.copy(catchup = IptvCatchupState(channel)) }
        viewModelScope.launch {
            val result = runCatching { repository.catchup(channel) }
            _state.update { s ->
                if (s.catchup?.channel?.streamId != channel.streamId) {
                    s
                } else {
                    s.copy(
                        catchup = s.catchup.copy(
                            programmes = result.getOrDefault(emptyList()),
                            loading = false,
                            failed = result.isFailure
                        )
                    )
                }
            }
        }
    }

    fun closeCatchup() = _state.update { it.copy(catchup = null) }

    /** Opens the player on a past show (or the one on now, from its start). */
    fun playCatchup(channel: IptvChannel, programme: IptvProgramme) {
        _previewSuspended.value = true
        repository.setQueue(listOf(repository.catchupPlayable(channel, programme)), 0)
    }

    // ---- Preview ----------------------------------------------------------------------------------

    /** Stream address and User-Agent for the side panel's preview of [channel]. */
    suspend fun previewStream(channel: IptvChannel): Pair<String, String>? = runCatching {
        val account = repository.currentAccount() ?: return null
        repository.streamUrl(channel.toPlayable()) to account.effectiveUserAgent
    }.getOrNull()

    /** The focused channel's guide for the side panel; fetched once focus rests. */
    fun onChannelFocused(channel: IptvChannel) {
        repository.cachedNowAndNext(channel.streamId)?.let { putEpg(channel.streamId, it) }
        epgJob?.cancel()
        val epoch = guideEpoch
        epgJob = viewModelScope.launch {
            // Only fetch once focus rests, not for every channel scrolled past.
            delay(300)
            val list = repository.nowAndNext(channel.streamId)
            if (epoch == guideEpoch) putEpg(channel.streamId, list)
        }
    }

    /** A channel row came on screen: fetch what's on now for it (once; the repository caches it). */
    fun requestRowEpg(channel: IptvChannel) {
        // No guide id: most panels have no listings for it, so don't spend a request.
        if (channel.epgChannelId.isNullOrBlank()) return
        repository.cachedNowAndNext(channel.streamId)?.let {
            putEpg(channel.streamId, it)
            return
        }
        requestListing(channel.streamId, timeline = false)
    }

    private fun requestListing(id: Long, timeline: Boolean) {
        val pending = if (timeline) guideRequested else epgRequested
        val epoch = guideEpoch
        if (!pending.add(id)) return
        viewModelScope.launch {
            try {
                val list = if (timeline) repository.guide(id) else repository.nowAndNext(id)
                if (epoch != guideEpoch) return@launch
                if (timeline) {
                    _guide.update { it.withIptvRow(id, list) }
                } else {
                    putEpg(id, list)
                }
            } finally {
                pending.remove(id)
            }
        }
    }

    private fun putEpg(streamId: Long, list: List<IptvProgramme>) {
        _epg.update { it.withIptvRow(streamId, list) }
    }

    fun toggleFavorite(section: IptvSection, id: Long) = personal.toggleFavorite(
        IptvRepository.favoriteKey(section, id)
    )

    fun removeResume(key: String) = personal.removeResume(key)

    // ---- Playback -----------------------------------------------------------------------------------

    /** Opens the player on [channel] with the visible list as the zapping list. */
    fun playChannel(channel: IptvChannel) {
        _previewSuspended.value = true
        val channels = _state.value.channels
        val queue = channels.map { it.toPlayable() }
        repository.setQueue(queue, channels.indexOfFirst { it.streamId == channel.streamId }.coerceAtLeast(0))
    }

    fun openMovie(movie: IptvMovie) {
        _state.update {
            it.copy(
                movieDetail = IptvMovieDetail(movie, null, null, null, null, null, null, null, null),
                detailLoading = true
            )
        }
        viewModelScope.launch {
            val detail = runCatching { repository.movieDetail(movie) }.getOrNull()
            _state.update { s ->
                if (s.movieDetail?.movie?.streamId != movie.streamId) {
                    s
                } else {
                    s.copy(movieDetail = detail ?: s.movieDetail, detailLoading = false)
                }
            }
            // Then fill what the provider left out (plot, artwork, cast...) from TMDB.
            val base = _state.value.movieDetail?.takeIf { it.movie.streamId == movie.streamId } ?: return@launch
            val enriched = runCatching { metadata.enrich(base) }.getOrNull() ?: return@launch
            if (enriched != base) {
                _state.update { s ->
                    if (s.movieDetail?.movie?.streamId != movie.streamId) {
                        s
                    } else {
                        s.copy(
                            movieDetail = enriched
                        )
                    }
                }
            }
        }
    }

    /** Asks TMDB for a poster when a card's provider artwork is missing or didn't load. */
    suspend fun requestFallbackPoster(movie: IptvMovie) =
        requestPoster("movie:${movie.streamId}") { metadata.posterFor(movie) }

    suspend fun requestFallbackPoster(series: IptvSeries) =
        requestPoster("series:${series.seriesId}") { metadata.posterFor(series) }

    private suspend fun requestPoster(key: String, fetch: suspend () -> String?) {
        if (key in _fallbackPosters.value) return
        val epoch = guideEpoch
        // The card owns the coroutine. Scrolling past cancels its wait and any pending request.
        delay(180)
        posterSlots.withPermit {
            if (epoch != guideEpoch || key in _fallbackPosters.value) return@withPermit
            val url = try {
                fetch()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } ?: return@withPermit
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (epoch == guideEpoch) _fallbackPosters.update { it.withIptvRow(key, url, limit = 256) }
        }
    }

    /** Linked mode: opens the show from the details page. */
    private suspend fun openLinkedSeries(seriesId: Long) {
        val series = runCatching { repository.findSeries(seriesId) }.getOrNull()
        if (series == null) {
            _state.update { it.copy(error = strings.iptvErrGeneric) }
            return
        }
        openSeries(series)
    }

    fun closeDetail() = _state.update {
        it.copy(
            movieDetail = null,
            seriesDetail = null,
            selectedSeason = null,
            detailLoading = false
        )
    }

    fun playMovie(detail: IptvMovieDetail, resume: Boolean) {
        val m = detail.movie
        val playable = IptvPlayable(
            kind = IptvSection.MOVIES,
            id = m.streamId,
            title = m.name,
            subtitle = listOfNotNull(detail.releaseDate?.take(4), detail.genre).joinToString(" · ").ifBlank { null },
            imageUrl = m.posterUrl,
            containerExtension = m.containerExtension
        )
        val start = if (resume) personal.resumePositionMs(playable.resumeKey) else 0L
        repository.setQueue(listOf(playable), 0, start)
    }

    fun openSeries(series: IptvSeries, focusEpisodeId: Long? = null) {
        _state.update {
            it.copy(
                seriesDetail = IptvSeriesDetail(series, null, null, emptyMap()),
                selectedSeason = null,
                detailLoading = true
            )
        }
        viewModelScope.launch {
            val detail = runCatching { repository.seriesDetail(series) }.getOrNull()
            _state.update { s ->
                if (s.seriesDetail?.series?.seriesId != series.seriesId) return@update s
                val d = detail ?: s.seriesDetail
                // Open on the season of the last episode watched, else the first.
                val lastWatched = s.resumeByKey.values.filter { it.seriesId == series.seriesId }
                    .maxByOrNull { it.updatedAtMs } ?: s.history.firstOrNull { it.seriesId == series.seriesId }
                val season = d.episodesBySeason.entries.firstOrNull { (_, eps) ->
                    eps.any { it.id == (focusEpisodeId ?: lastWatched?.id) }
                }?.key ?: d.seasons.firstOrNull()
                s.copy(seriesDetail = d, selectedSeason = season, detailLoading = false)
            }
            // Then episode names / plots / stills and the show's artwork from TMDB where the provider
            // has none. Same episodes and ids, so focus and the selected season stay put.
            val enriched = detail?.let { runCatching { metadata.enrich(it) }.getOrNull() } ?: return@launch
            if (enriched != detail) {
                _state.update { s ->
                    if (s.seriesDetail?.series?.seriesId != series.seriesId) {
                        s
                    } else {
                        s.copy(
                            seriesDetail = enriched
                        )
                    }
                }
            }
        }
    }

    fun selectSeason(season: Int) = _state.update { it.copy(selectedSeason = season) }

    /** Plays [episode] with the remaining seasons queued for auto-next. */
    fun playEpisode(detail: IptvSeriesDetail, episode: IptvEpisode, resume: Boolean = true) {
        val season = detail.orderedEpisodes()
        val queue = season.map { it.playable(detail.series) }
        val index = season.indexOfFirst { it.id == episode.id }.coerceAtLeast(0)
        val key = queue.getOrNull(index)?.resumeKey
        val start = if (resume && key != null) personal.resumePositionMs(key) else 0L
        repository.setQueue(queue, index, start)
    }

    /** Home and the IPTV hub resume the same cross-season queue. */
    suspend fun prepareContinueEpisode(entry: IptvResumeEntry): Boolean {
        val (items, index) = withContext(Dispatchers.IO) { repository.queueFor(entry) }
        repository.setQueue(items, index, entry.positionMs)
        return true
    }

    private fun friendlyError(e: Throwable): String {
        val strings = strings
        val message = e.message.orEmpty()
        // The repository / client speak English; show their known messages in the profile's language.
        val known = when {
            message == "Wrong username or password" -> strings.iptvErrWrongLogin
            message.startsWith(
                "Subscription is "
            ) -> strings.iptvErrSubscription.format(message.removePrefix("Subscription is "))
            message.startsWith(
                "Login rejected"
            ) -> strings.iptvErrLoginRejected + message.removePrefix("Login rejected")
            message == "Enter the server address from your provider" -> strings.iptvErrEnterServer
            message == "Enter your username and password" -> strings.iptvErrEnterLogin
            message == "The server didn't answer like an Xtream Codes panel" -> strings.iptvErrNotPanel
            message.startsWith("Not signed in") -> strings.iptvErrNotSignedIn
            else -> null
        }
        return known ?: when (e) {
            is IptvAuthException -> strings.iptvErrLoginRejected
            is IllegalArgumentException -> strings.iptvErrCheckDetails
            is java.net.UnknownHostException -> strings.iptvErrUnknownHost
            is java.net.SocketTimeoutException -> strings.iptvErrTimeout
            is java.net.ConnectException -> strings.iptvErrConnect
            is javax.net.ssl.SSLException -> strings.iptvErrSsl
            else -> message.ifBlank { strings.iptvErrGeneric }
        }
    }

    companion object {
        private const val NEWEST_LIMIT = 300
        private val DIACRITICS = Regex("\\p{Mn}+")

        internal fun searchForm(text: String): String =
            DIACRITICS.replace(Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD), "")
    }
}
