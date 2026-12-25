package com.seerflix.tv.feature.iptv

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.iptv.IptvAccountInfo
import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvEpisode
import com.seerflix.tv.core.iptv.IptvLiveView
import com.seerflix.tv.core.iptv.IptvMetadataRepository
import com.seerflix.tv.core.iptv.IptvMovie
import com.seerflix.tv.core.iptv.IptvMovieDetail
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.IptvSeries
import com.seerflix.tv.core.iptv.IptvSeriesDetail
import com.seerflix.tv.core.iptv.IptvSort
import com.seerflix.tv.core.iptv.bookmark
import com.seerflix.tv.core.iptv.isAdultCategoryName
import com.seerflix.tv.core.iptv.playable
import com.seerflix.tv.core.network.PlayerClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.runCatchingCancellable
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

private data class LayoutPrefs(
    val hidden: Map<String, String>,
    val pinned: List<String>,
    val sorts: Map<IptvSection, IptvSort>,
    val liveView: IptvLiveView,
    val preview: Boolean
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

    /** UI strings for the active profile's language, read when a message is produced. */
    private val strings: UiStrings
        get() = stringsForLanguage(sessionPreferences.cachedUiLanguage)

    private val _state = MutableStateFlow(IptvUiState())
    val state: StateFlow<IptvUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var countsJob: Job? = null

    private val epgCoordinator = IptvEpgCoordinator(repository, viewModelScope, _state)
    private val vodCoordinator = IptvVodDetailCoordinator(
        repository = repository,
        metadata = metadata,
        personal = personal,
        scope = viewModelScope,
        state = _state,
        strings = { strings }
    )
    private val accountDelegate = IptvAccountDelegate(
        repository = repository,
        metadata = metadata,
        scope = viewModelScope,
        state = _state,
        strings = { strings },
        callbacks = IptvAccountCallbacks(
            onResetProvider = ::resetProvider,
            onRebindPersonal = personal::rebindProvider,
            onSignedIn = { loadSection(IptvSection.LIVE) }
        )
    )

    val fallbackPosters: StateFlow<Map<String, String>> = vodCoordinator.fallbackPosters
    val epg: StateFlow<Map<Long, List<IptvProgramme>>> = epgCoordinator.epg
    val guide: StateFlow<Map<Long, List<IptvProgramme>>> = epgCoordinator.guide
    val previewSuspended: StateFlow<Boolean> = epgCoordinator.previewSuspended

    init {
        observePersonalData()
        observeAccountAndCatalog()
        observeLayoutPrefs()
    }

    private fun observePersonalData() {
        viewModelScope.launch {
            personal.history.collect { entries ->
                _state.update { it.copy(history = entries) }
                val s = _state.value
                if (s.signedIn && s.section != IptvSection.LIVE && linkedSeriesId == null) {
                    refreshCounts()
                    if (s.selectedCategoryId == IptvVirtualCategory.RECENT) reloadItems(silent = true)
                }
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
                    val current = _state.value
                    val isVirtual = current.selectedCategoryId in VIRTUAL_REFRESH_CATEGORIES
                    val needsRefresh = hideChanged || isVirtual
                    if (current.signedIn && current.categories.isNotEmpty() && needsRefresh) {
                        if (hideChanged) loadSection(current.section) else reloadItems(silent = true)
                    }
                }
        }
    }

    private fun observeAccountAndCatalog() {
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
                vodCoordinator.openLinkedSeries(linkedSeriesId)
            } else if (account != null) {
                loadSection(IptvSection.LIVE)
                launch { repository.refreshAccountInfo() }
            }
        }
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
    }

    private fun observeLayoutPrefs() {
        viewModelScope.launch {
            combine(
                repository.hiddenCategories,
                repository.pinnedCategories,
                repository.sorts,
                repository.liveView,
                repository.preview,
                ::LayoutPrefs
            ).collect { prefs ->
                val before = _state.value
                _state.update {
                    it.copy(
                        hiddenCategories = prefs.hidden,
                        pinnedCategories = prefs.pinned,
                        sorts = prefs.sorts,
                        liveView = prefs.liveView,
                        previewEnabled = prefs.preview
                    )
                }
                if (!before.signedIn || before.categories.isEmpty()) return@collect
                when {
                    before.hiddenCategories != prefs.hidden -> refreshCategoryList(thenReload = true)
                    before.pinnedCategories != prefs.pinned -> refreshCategoryList()
                    before.sorts[before.section] != prefs.sorts[before.section] -> reloadItems(silent = true)
                }
            }
        }
    }

    // ---- Preview / Account ------------------------------------------------------------------------

    fun resumePreview() = epgCoordinator.setPreviewSuspended(false)
    fun stopPreview() = sharedPlayer.stop()
    fun updateServer(v: String) = accountDelegate.updateServer(v)
    fun updateUsername(v: String) = accountDelegate.updateUsername(v)
    fun updatePassword(v: String) = accountDelegate.updatePassword(v)
    fun updateUserAgent(v: String) = accountDelegate.updateUserAgent(v)
    fun signIn() = accountDelegate.signIn()
    fun signOut() = accountDelegate.signOut()
    fun showAccount(show: Boolean) = accountDelegate.showAccount(show)
    fun setHideAdult(hide: Boolean) = accountDelegate.setHideAdult(hide)

    private fun resetProvider() {
        loadJob?.cancel()
        countsJob?.cancel()
        stopPreview()
        epgCoordinator.clear()
        vodCoordinator.clear()
    }

    /** Refresh button: drops the saved lists and asks the provider again. */
    fun refreshAll() {
        repository.clearCaches(includeDisk = true)
        epgCoordinator.clear()
        vodCoordinator.clear()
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
        reloadItems(debounceMs = if (q.isBlank()) 0 else SEARCH_DEBOUNCE_MS)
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
                val fullReady = repository.hasFullList(section)
                val initial = pickInitialCategory(section, previousCategory, entries, provider, fullReady)
                _state.update { it.copy(categories = entries, selectedCategoryId = initial) }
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
                _state.update { it.copy(loading = false, error = accountDelegate.friendlyError(e)) }
            }
        }
    }

    private fun pickInitialCategory(
        section: IptvSection,
        previousCategory: String?,
        entries: List<IptvCategoryEntry>,
        provider: List<IptvCategory>,
        fullReady: Boolean
    ): String {
        val s = _state.value
        val favPrefix = section.name.lowercase() + ":"
        return when {
            previousCategory != null && entries.any { it.id == previousCategory } -> previousCategory
            section != IptvSection.LIVE &&
                s.resumeByKey.values.any { it.kind == section.name } ->
                IptvVirtualCategory.CONTINUE
            section == IptvSection.LIVE && s.favorites.any { it.startsWith("live:") } -> IptvVirtualCategory.FAVORITES
            section == IptvSection.LIVE && personal.recentChannels.value.isNotEmpty() -> IptvVirtualCategory.RECENT
            fullReady && section != IptvSection.LIVE &&
                s.favorites.any { it.startsWith(favPrefix) } ->
                IptvVirtualCategory.FAVORITES
            provider.isNotEmpty() -> provider.first().id
            else -> IptvVirtualCategory.ALL
        }
    }

    private fun refreshCategoryList(thenReload: Boolean = false) {
        viewModelScope.launch {
            val section = _state.value.section
            val entries = runCatchingCancellable { buildCategoryEntries(section).first }.getOrNull() ?: return@launch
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
        val str = strings
        val provider = repository.categories(section)
            .filterNot { hideAdult && isAdultCategoryName(it.name) }
            .filterNot { IptvRepository.categoryKey(section, it.id) in hidden }
            .let { list ->
                val rank = pinned.withIndex().associate { (i, key) -> key to i }
                list.sortedBy { rank[IptvRepository.categoryKey(section, it.id)] ?: Int.MAX_VALUE }
            }
        val virtual = when (section) {
            IptvSection.LIVE -> listOf(
                IptvCategoryEntry(IptvVirtualCategory.FAVORITES, str.iptvCatFavorites, true),
                IptvCategoryEntry(IptvVirtualCategory.RECENT, str.iptvCatRecent, true),
                IptvCategoryEntry(IptvVirtualCategory.ALL, str.iptvCatAllChannels, true)
            )
            IptvSection.MOVIES -> listOf(
                IptvCategoryEntry(IptvVirtualCategory.CONTINUE, str.iptvCatContinue, true),
                IptvCategoryEntry(IptvVirtualCategory.RECENT, str.iptvCatRecent, true),
                IptvCategoryEntry(IptvVirtualCategory.FAVORITES, str.iptvCatFavorites, true),
                IptvCategoryEntry(IptvVirtualCategory.NEWEST, str.iptvCatRecentlyAdded, true),
                IptvCategoryEntry(IptvVirtualCategory.ALL, str.iptvCatAllMovies, true)
            )
            IptvSection.SERIES -> listOf(
                IptvCategoryEntry(IptvVirtualCategory.CONTINUE, str.iptvCatContinue, true),
                IptvCategoryEntry(IptvVirtualCategory.RECENT, str.iptvCatRecent, true),
                IptvCategoryEntry(IptvVirtualCategory.FAVORITES, str.iptvCatFavorites, true),
                IptvCategoryEntry(IptvVirtualCategory.NEWEST, str.iptvCatRecentlyUpdated, true),
                IptvCategoryEntry(IptvVirtualCategory.ALL, str.iptvCatAllSeries, true)
            )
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
                _state.update { it.copy(loading = false, error = accountDelegate.friendlyError(e)) }
            }
        }
    }

    private suspend fun loadItems() {
        val s = _state.value
        val key = s.listKey
        val query = s.query.trim()
        val categoryId = if (query.isNotEmpty()) IptvVirtualCategory.ALL else s.selectedCategoryId
        val isHidden = hiddenCategoryFilter(s)
        val needsFull = categoryId in FULL_LIST_CATEGORIES
        _state.update { it.copy(loadingFullList = needsFull && !repository.hasFullList(s.section)) }
        withContext(Dispatchers.Default) {
            when (s.section) {
                IptvSection.LIVE -> loadLiveItems(s, key, query, categoryId, isHidden)
                IptvSection.MOVIES -> loadMovieItems(s, key, query, categoryId, isHidden)
                IptvSection.SERIES -> loadSeriesItems(s, key, query, categoryId, isHidden)
            }
        }
    }

    private suspend fun loadLiveItems(
        s: IptvUiState,
        key: String,
        query: String,
        categoryId: String,
        isHidden: (String?) -> Boolean
    ) {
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
        _state.update {
            if (it.listKey != key) {
                it
            } else {
                it.copy(channels = list, itemsKey = key, loading = false, loadingFullList = false, error = null)
            }
        }
    }

    private suspend fun loadMovieItems(
        s: IptvUiState,
        key: String,
        query: String,
        categoryId: String,
        isHidden: (String?) -> Boolean
    ) {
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
        _state.update {
            if (it.listKey != key) {
                it
            } else {
                it.copy(movies = list, itemsKey = key, loading = false, loadingFullList = false, error = null)
            }
        }
    }

    private suspend fun loadSeriesItems(
        s: IptvUiState,
        key: String,
        query: String,
        categoryId: String,
        isHidden: (String?) -> Boolean
    ) {
        val list = when (categoryId) {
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
        _state.update {
            if (it.listKey != key) {
                it
            } else {
                it.copy(series = list, itemsKey = key, loading = false, loadingFullList = false, error = null)
            }
        }
    }

    private fun hiddenCategoryFilter(s: IptvUiState): (String?) -> Boolean {
        val visible = s.categories.filterNot { it.virtual }.map { it.id }.toSet()
        return { id ->
            id != null && (
                (s.hideAdult && visible.isNotEmpty() && id !in visible) ||
                    (s.hiddenCategories.isNotEmpty() && IptvRepository.categoryKey(s.section, id) in s.hiddenCategories)
                )
        }
    }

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

    fun cycleSort() {
        val s = _state.value
        val options = sortsFor(s.section)
        val next = options[(options.indexOf(s.sort).coerceAtLeast(0) + 1) % options.size]
        _state.update { it.copy(sorts = it.sorts + (s.section to next)) }
        repository.setSort(s.section, next)
        reloadItems(silent = true)
    }

    fun setLiveView(view: IptvLiveView) = repository.setLiveView(view)
    fun setPreviewEnabled(enabled: Boolean) = repository.setPreview(enabled)

    fun isCategoryPinned(id: String): Boolean =
        IptvRepository.categoryKey(_state.value.section, id) in _state.value.pinnedCategories

    fun setCategoryPinned(id: String, pinned: Boolean) = repository.setCategoryPinned(_state.value.section, id, pinned)

    fun hideCategory(entry: IptvCategoryEntry) {
        if (entry.virtual) return
        val s = _state.value
        if (s.selectedCategoryId == entry.id) _state.update { it.copy(selectedCategoryId = IptvVirtualCategory.ALL) }
        repository.setCategoryHidden(s.section, IptvCategory(entry.id, entry.name), hidden = true)
    }

    fun unhideCategory(key: String) = repository.unhideCategory(key)

    private fun refreshCounts() {
        countsJob?.cancel()
        countsJob = viewModelScope.launch(Dispatchers.Default) {
            val s = _state.value
            if (!s.signedIn || linkedSeriesId != null) return@launch
            val counts = virtualCounts(s)
            if (repository.hasFullList(s.section)) {
                val isHidden = hiddenCategoryFilter(s)
                runCatchingCancellable {
                    val ids = when (s.section) {
                        IptvSection.LIVE -> repository.channels(null).asSequence().map { it.categoryId }
                        IptvSection.MOVIES -> repository.movies(null).asSequence().map { it.categoryId }
                        IptvSection.SERIES -> repository.series(null).asSequence().map { it.categoryId }
                    }
                    visibleCategoryCounts(ids, isHidden)
                }.getOrNull()?.let { counts.putAll(it) }
            }
            ensureActive()
            _state.update { if (it.section == s.section) it.copy(categoryCounts = counts) else it }
        }
    }

    private fun virtualCounts(s: IptvUiState): HashMap<String, Int> {
        val prefix = s.section.name.lowercase() + ":"
        val counts = HashMap<String, Int>()
        counts[IptvVirtualCategory.FAVORITES] = s.favorites.count { it.startsWith(prefix) }
        if (s.section == IptvSection.LIVE) {
            counts[IptvVirtualCategory.RECENT] = personal.recentChannels.value.size
        } else {
            counts[IptvVirtualCategory.CONTINUE] = s.resumeByKey.values.count { it.kind == s.section.name }
            counts[IptvVirtualCategory.RECENT] = s.history.filter { it.kind == s.section.name }
                .distinctBy { it.seriesId ?: it.id }.size
        }
        return counts
    }

    // ---- Number entry & Playback / Delegates ------------------------------------------------------

    suspend fun tuneNumber(number: Int): Boolean {
        val shown = _state.value.channels
        shown.firstOrNull { it.number == number }?.let { channel ->
            if (_state.value.section == IptvSection.LIVE) {
                playChannel(channel)
                return true
            }
        }
        val all = runCatchingCancellable { repository.channels(null) }.getOrNull() ?: return false
        val isHidden = hiddenCategoryFilter(_state.value)
        val (queue, index) = withContext(Dispatchers.Default) {
            all.numberedQueue(number) { !isHidden(it.categoryId) }
        } ?: return false
        epgCoordinator.setPreviewSuspended(true)
        repository.setQueue(queue, index)
        return true
    }

    fun requestGuide(channel: IptvChannel) = epgCoordinator.requestGuide(channel)
    fun openCatchup(channel: IptvChannel) = epgCoordinator.openCatchup(channel)
    fun closeCatchup() = _state.update { it.copy(catchup = null) }
    fun playCatchup(channel: IptvChannel, programme: IptvProgramme) = epgCoordinator.playCatchup(channel, programme)
    suspend fun previewStream(channel: IptvChannel) = epgCoordinator.previewStream(channel)
    fun onChannelFocused(channel: IptvChannel) = epgCoordinator.onChannelFocused(channel)
    fun requestRowEpg(channel: IptvChannel) = epgCoordinator.requestRowEpg(channel)

    fun toggleFavorite(section: IptvSection, id: Long) = personal.toggleFavorite(
        IptvRepository.favoriteKey(section, id)
    )

    fun removeResume(key: String) = personal.removeResume(key)

    fun setWatched(detail: IptvSeriesDetail, ep: IptvEpisode, watched: Boolean) {
        val entry = ep.playable(detail.series).bookmark(0L, 0L, System.currentTimeMillis())
        personal.saveResume(entry, manual = watched)
    }

    fun playChannel(channel: IptvChannel) {
        epgCoordinator.setPreviewSuspended(true)
        val channels = _state.value.channels
        val queue = channels.map { it.toPlayable() }
        repository.setQueue(queue, channels.indexOfFirst { it.streamId == channel.streamId }.coerceAtLeast(0))
    }

    fun openMovie(movie: IptvMovie) = vodCoordinator.openMovie(movie)
    suspend fun requestFallbackPoster(movie: IptvMovie) =
        vodCoordinator.requestFallbackPoster("movie:${movie.streamId}") { metadata.posterFor(movie) }

    suspend fun requestFallbackPoster(series: IptvSeries) =
        vodCoordinator.requestFallbackPoster("series:${series.seriesId}") { metadata.posterFor(series) }

    fun closeDetail() = _state.update {
        it.copy(movieDetail = null, seriesDetail = null, selectedSeason = null, detailLoading = false)
    }

    fun playMovie(detail: IptvMovieDetail, resume: Boolean) = vodCoordinator.playMovie(detail, resume)
    fun openSeries(series: IptvSeries, focusEpisodeId: Long? = null) = vodCoordinator.openSeries(series, focusEpisodeId)
    fun selectSeason(season: Int) = _state.update { it.copy(selectedSeason = season) }
    fun playEpisode(detail: IptvSeriesDetail, episode: IptvEpisode, resume: Boolean = true) =
        vodCoordinator.playEpisode(detail, episode, resume)

    suspend fun prepareContinueEpisode(entry: IptvResumeEntry): Boolean = vodCoordinator.prepareContinueEpisode(entry)

    companion object {
        private const val NEWEST_LIMIT = 300
        private const val SEARCH_DEBOUNCE_MS = 350L
        private val VIRTUAL_REFRESH_CATEGORIES = setOf(
            IptvVirtualCategory.FAVORITES,
            IptvVirtualCategory.CONTINUE,
            IptvVirtualCategory.RECENT
        )
        private val FULL_LIST_CATEGORIES = setOf(
            IptvVirtualCategory.ALL,
            IptvVirtualCategory.FAVORITES,
            IptvVirtualCategory.RECENT,
            IptvVirtualCategory.NEWEST
        )
        private val DIACRITICS = Regex("\\p{Mn}+")

        internal fun searchForm(text: String): String =
            DIACRITICS.replace(Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD), "")
    }
}
