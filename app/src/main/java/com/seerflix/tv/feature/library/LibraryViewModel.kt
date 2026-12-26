package com.seerflix.tv.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.runCatchingCancellable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibrarySort(val sortBy: String, val defaultOrder: String) {
    NAME("SortName", "Ascending"),
    DATE_ADDED("DateCreated,SortName", "Descending"),
    RELEASED("PremiereDate,ProductionYear,SortName", "Descending"),
    RATING("CommunityRating,SortName", "Descending"),
    RANDOM("Random", "Ascending")
}

enum class LibraryFilter(val jellyfinFilter: String?) {
    ALL(null),
    UNWATCHED("IsUnplayed"),
    WATCHED("IsPlayed"),
    FAVORITES("IsFavorite")
}

enum class LibraryDecade(val label: String, val jellyfinYears: String?) {
    ALL("All Years", null),
    D2020S("2020s", (2020..2029).joinToString(",")),
    D2010S("2010s", (2010..2019).joinToString(",")),
    D2000S("2000s", (2000..2009).joinToString(",")),
    D1990S("1990s", (1990..1999).joinToString(",")),
    D1980S("1980s", (1980..1989).joinToString(",")),
    CLASSIC("Pre-1980", (1920..1979).joinToString(","))
}

@androidx.compose.runtime.Immutable
data class LibraryUiState(
    val title: String = "",
    val items: List<UnifiedMediaItem> = emptyList(),
    val totalCount: Int = 0,
    val sort: LibrarySort = LibrarySort.NAME,
    val sortAscending: Boolean = true,
    val filter: LibraryFilter = LibraryFilter.ALL,
    val decade: LibraryDecade = LibraryDecade.ALL,
    val genres: List<String> = emptyList(),
    val genre: String? = null,
    /** "A".."Z", "#" for titles starting with a digit or symbol, null for everything. */
    val letter: String? = null,
    val folderMode: Boolean = false,
    val canToggleFolderMode: Boolean = false,
    val folderBreadcrumbs: List<String> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    /** A "load more" page failed; the grid stays and shows a retry at the end. */
    val loadMoreFailed: Boolean = false,
    /** Server-side offset of the next page (items can be dropped by the on-device profile filter). */
    val nextServerIndex: Int = 0,
    /** Bumped on every full reload (folder change, sort, filter): the grid scrolls to the top and refocuses. */
    val reloadGeneration: Int = 0,
    /** After going back up a folder level: the folder card to land on (if it is on the first page). */
    val focusTargetId: String? = null,
    /** Folder navigation: move focus into the new grid (sort / filter / A–Z keep focus where it is). */
    val refocusGrid: Boolean = false,
    /** "Surprise Me" is looking for a title. */
    val surprisePicking: Boolean = false,
    /** "Surprise Me" found nothing for the current filters. */
    val surpriseMessage: String? = null
) {
    val canLoadMore: Boolean get() = nextServerIndex < totalCount
    val displayTitle: String
        get() = if (folderBreadcrumbs.isEmpty()) title else (listOf(title) + folderBreadcrumbs).joinToString(" › ")
    val effectiveSortOrder: String
        get() = if (sortAscending) "Ascending" else "Descending"
}

/**
 * The full A-Z grid for a library (Movies, TV Shows or one Jellyfin library), paged from the
 * server with its own sort and filters, so even a few thousand titles stay quick on a stick.
 * Supports optional Folder View (`Recursive=false`) with subfolder drill-down inside any library.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    private val sessionPreferences: SessionPreferences
) : ViewModel() {

    /** UI strings for the active profile's language, read when a message is produced. */
    private val strings: UiStrings
        get() = stringsForLanguage(sessionPreferences.cachedUiLanguage)

    private val rootParentId: String? = savedStateHandle.get<String>("parentId")?.takeIf { it.isNotBlank() }
    private val collectionType: String? = savedStateHandle.get<String>("collectionType")?.takeIf { it.isNotBlank() }
    private val baseIncludeTypes: String = savedStateHandle.get<String>("types")?.takeIf { it.isNotBlank() }
        ?: UnifiedCatalogRepository.includeTypesForCollectionType(collectionType, folderMode = false)
    private val initialFolderMode: Boolean = savedStateHandle.get<Boolean>("folderMode") == true

    private val folderStack = mutableListOf<Pair<String, String>>()

    private val _uiState = MutableStateFlow(
        LibraryUiState(
            title = savedStateHandle.get<String>("title").orEmpty(),
            folderMode = initialFolderMode && rootParentId != null,
            canToggleFolderMode = rootParentId != null
        )
    )
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    /** Loaded titles removed by deletes so far (a page in flight meanwhile used older offsets). */
    @Volatile
    private var deletedShift = 0

    private fun currentParentId(): String? = folderStack.lastOrNull()?.first ?: rootParentId

    private fun currentIncludeTypes(): String {
        return if (_uiState.value.folderMode) {
            UnifiedCatalogRepository.includeTypesForCollectionType(collectionType, folderMode = true)
        } else {
            baseIncludeTypes
        }
    }

    init {
        // A title deleted from its Details page leaves the grid right away (no 404 card).
        viewModelScope.launch {
            catalogRepository.deletedItemIds.collect { deleted ->
                if (deleted.isEmpty()) return@collect
                var removedNow = 0
                _uiState.update { state ->
                    val kept = state.items.filterNot { it.jellyfinId in deleted }
                    val removed = state.items.size - kept.size
                    removedNow = removed
                    if (removed == 0) return@update state
                    // The server's offsets shift down by every loaded title that is gone, so the
                    // next page starts that much earlier (else it skips titles, and the last one
                    // of the library might never load).
                    state.copy(
                        items = kept,
                        totalCount = (state.totalCount - removed).coerceAtLeast(kept.size),
                        nextServerIndex = (state.nextServerIndex - removed).coerceAtLeast(0)
                    )
                }
                deletedShift += removedNow
            }
        }
        viewModelScope.launch {
            val profile = authRepository.activeProfileFlow.first() ?: return@launch
            val genres = runCatchingCancellable {
                catalogRepository.loadGenres(profile.jellyfinUserId, rootParentId, baseIncludeTypes)
            }.getOrDefault(emptyList())
            _uiState.update { it.copy(genres = genres) }
        }
        reload()
    }

    private var surpriseJob: Job? = null

    /**
     * "Surprise Me": a random title from this library under the current genre / decade / filter
     * (unwatched first when the filter is All), handed to [onPick] (opens its details).
     */
    fun surpriseMe(onPick: (UnifiedMediaItem) -> Unit) {
        if (surpriseJob?.isActive == true) return
        surpriseJob = viewModelScope.launch {
            val state = _uiState.value
            val profile = authRepository.activeProfileFlow.first() ?: return@launch
            _uiState.update { it.copy(surprisePicking = true, surpriseMessage = null) }
            suspend fun pick(filters: String?): UnifiedMediaItem? {
                val page = runCatchingCancellable {
                    catalogRepository.browseLibrary(
                        userId = profile.jellyfinUserId,
                        parentId = currentParentId(),
                        includeItemTypes = baseIncludeTypes,
                        sortBy = LibrarySort.RANDOM.sortBy,
                        sortOrder = LibrarySort.RANDOM.defaultOrder,
                        filters = filters,
                        genre = state.genre,
                        nameStartsWith = null,
                        nameLessThan = null,
                        maxOfficialRating = profile.effectiveRatingLimit.jellyfinMaxOfficialRating,
                        startIndex = 0,
                        limit = SURPRISE_BATCH,
                        recursive = true,
                        years = state.decade.jellyfinYears
                    )
                }.getOrNull() ?: return null
                val deleted = catalogRepository.deletedItemIds.value
                return page.items.firstOrNull {
                    !it.isFolder && it.jellyfinId !in deleted && ContentRatingHelper.isAllowed(it, profile)
                }
            }
            val choice = if (state.filter == LibraryFilter.ALL) {
                pick(LibraryFilter.UNWATCHED.jellyfinFilter) ?: pick(null)
            } else {
                pick(state.filter.jellyfinFilter)
            }
            _uiState.update {
                it.copy(
                    surprisePicking = false,
                    surpriseMessage = if (choice == null) strings.librarySurpriseNothing else null
                )
            }
            choice?.let(onPick)
        }
    }

    fun clearSurpriseMessage() {
        _uiState.update { it.copy(surpriseMessage = null) }
    }

    fun toggleFolderMode() {
        if (!_uiState.value.canToggleFolderMode) return
        val next = !_uiState.value.folderMode
        folderStack.clear()
        _uiState.update {
            it.copy(
                folderMode = next,
                folderBreadcrumbs = emptyList(),
                genre = if (next) null else it.genre,
                letter = if (next) null else it.letter,
                decade = if (next) LibraryDecade.ALL else it.decade
            )
        }
        reload()
    }

    fun enterFolder(folderId: String, folderName: String) {
        folderStack += folderId to folderName
        _uiState.update {
            it.copy(
                folderMode = true,
                folderBreadcrumbs = folderStack.map { f -> f.second }
            )
        }
        reload(refocusGrid = true)
    }

    /** Navigates up one subfolder level; returns true if handled, false if already at library root. */
    fun navigateUpFolder(): Boolean {
        if (folderStack.isEmpty()) return false
        val leftFolderId = folderStack.removeAt(folderStack.lastIndex).first
        _uiState.update {
            it.copy(folderBreadcrumbs = folderStack.map { f -> f.second })
        }
        reload(focusTargetId = leftFolderId, refocusGrid = true)
        return true
    }

    fun setSort(sort: LibrarySort) {
        if (sort == _uiState.value.sort && sort != LibrarySort.RANDOM) return
        val defaultAsc = sort.defaultOrder.equals("Ascending", ignoreCase = true)
        _uiState.update { it.copy(sort = sort, sortAscending = defaultAsc) }
        reload()
    }

    fun toggleSortOrder() {
        if (_uiState.value.sort == LibrarySort.RANDOM) return
        _uiState.update { it.copy(sortAscending = !it.sortAscending) }
        reload()
    }

    fun setFilter(filter: LibraryFilter) {
        if (filter == _uiState.value.filter) return
        _uiState.update { it.copy(filter = filter) }
        reload()
    }

    fun setDecade(decade: LibraryDecade) {
        if (decade == _uiState.value.decade) return
        _uiState.update { it.copy(decade = decade) }
        reload()
    }

    fun setGenre(genre: String?) {
        if (genre == _uiState.value.genre) return
        _uiState.update { it.copy(genre = genre) }
        reload()
    }

    fun setLetter(letter: String?) {
        if (letter == _uiState.value.letter) return
        _uiState.update { it.copy(letter = letter) }
        reload()
    }

    private fun reload(focusTargetId: String? = null, refocusGrid: Boolean = false) {
        loadJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                loadMoreFailed = false,
                items = emptyList(),
                totalCount = 0,
                nextServerIndex = 0,
                reloadGeneration = it.reloadGeneration + 1,
                focusTargetId = focusTargetId,
                refocusGrid = refocusGrid
            )
        }
        loadJob = viewModelScope.launch { loadPage(startIndex = 0) }
    }

    /** Retry after a failed first load or a failed "load more". */
    fun retry() {
        val state = _uiState.value
        if (state.items.isEmpty()) {
            reload()
        } else if (state.loadMoreFailed) {
            _uiState.update { it.copy(loadMoreFailed = false) }
            loadMore()
        }
    }

    /** Called when focus gets close to the end of what is loaded. */
    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.loadMoreFailed || !state.canLoadMore) return
        _uiState.update { it.copy(isLoadingMore = true) }
        loadJob = viewModelScope.launch { loadPage(startIndex = state.nextServerIndex) }
    }

    private suspend fun loadPage(startIndex: Int) {
        val state = _uiState.value
        val profile = authRepository.activeProfileFlow.first()
        if (profile == null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    errorMessage = strings.commonNoActiveProfile
                )
            }
            return
        }
        try {
            val loaded = fetchNextNonEmptyPage(state, profile, startIndex)
            applyLoadedPage(startIndex, loaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleLoadPageFailure(startIndex, e)
        }
    }

    private suspend fun fetchNextNonEmptyPage(
        state: LibraryUiState,
        profile: com.seerflix.tv.core.model.UserProfile,
        startIndex: Int
    ): LoadedLibraryPage {
        val (startsWith, lessThan) = letterQuery(state.letter)
        var currentStart = startIndex
        var skippedEmptyPages = 0
        while (true) {
            val shiftAtStart = deletedShift
            val page = catalogRepository.browseLibrary(
                userId = profile.jellyfinUserId,
                parentId = currentParentId(),
                includeItemTypes = currentIncludeTypes(),
                sortBy = state.sort.sortBy,
                sortOrder = state.effectiveSortOrder,
                filters = state.filter.jellyfinFilter,
                genre = state.genre,
                nameStartsWith = startsWith,
                nameLessThan = lessThan,
                maxOfficialRating = profile.effectiveRatingLimit.jellyfinMaxOfficialRating,
                startIndex = currentStart,
                limit = PAGE_SIZE,
                recursive = !state.folderMode,
                years = state.decade.jellyfinYears
            )
            val deleted = catalogRepository.deletedItemIds.value
            val allowed = page.items
                .filter { it.isFolder || ContentRatingHelper.isAllowed(it, profile) }
                .filterNot { it.jellyfinId in deleted }
                .distinctBy { it.id }
            val shiftedMeanwhile = (deletedShift - shiftAtStart).coerceAtLeast(0)
            val nextIndex = (currentStart + page.items.size - shiftedMeanwhile).coerceAtLeast(0)
            val canAdvance = nextIndex > currentStart && nextIndex < page.totalCount
            val shouldSkip = allowed.isEmpty() && page.items.isNotEmpty() &&
                canAdvance && skippedEmptyPages < MAX_EMPTY_PAGES_PER_LOAD
            if (!shouldSkip) {
                return LoadedLibraryPage(allowed, page.totalCount, nextIndex)
            }
            skippedEmptyPages++
            currentStart = nextIndex
        }
    }

    private fun applyLoadedPage(startIndex: Int, loaded: LoadedLibraryPage) {
        _uiState.update { cur ->
            val merged = if (startIndex == 0) {
                loaded.items
            } else {
                val loadedIds = cur.items.mapTo(HashSet()) { item -> item.id }
                cur.items + loaded.items.filterNot { item -> item.id in loadedIds }
            }
            cur.copy(
                items = merged,
                totalCount = loaded.totalCount,
                nextServerIndex = loaded.nextIndex,
                isLoading = false,
                isLoadingMore = false,
                loadMoreFailed = false
            )
        }
    }

    private fun handleLoadPageFailure(startIndex: Int, error: Exception) {
        val message = UnifiedCatalogRepository.formatHttpError(error, strings.libraryLoadFailed)
        _uiState.update {
            if (startIndex > 0 && it.items.isNotEmpty()) {
                it.copy(isLoadingMore = false, loadMoreFailed = true)
            } else {
                it.copy(isLoading = false, isLoadingMore = false, errorMessage = message)
            }
        }
    }

    private data class LoadedLibraryPage(
        val items: List<UnifiedMediaItem>,
        val totalCount: Int,
        val nextIndex: Int
    )

    companion object {
        const val PAGE_SIZE = 60
        const val MAX_EMPTY_PAGES_PER_LOAD = 10
        private const val SURPRISE_BATCH = 12
        val LETTERS: List<String> = listOf("#") + ('A'..'Z').map { it.toString() }

        /** "#" means "before A" (digits and symbols); a letter is a prefix match. */
        fun letterQuery(letter: String?): Pair<String?, String?> = when (letter) {
            null -> null to null
            "#" -> null to "A"
            else -> letter to null
        }
    }
}
