package com.seerflix.tv.feature.iptv

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.iptv.IptvAccountInfo
import com.seerflix.tv.core.iptv.IptvAuthException
import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvEpisode
import com.seerflix.tv.core.iptv.IptvMovie
import com.seerflix.tv.core.iptv.IptvMovieDetail
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvProgramme
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvResumeEntry
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.IptvSeries
import com.seerflix.tv.core.iptv.IptvSeriesDetail
import com.seerflix.tv.core.iptv.isAdultCategoryName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val resumeByKey: Map<String, IptvResumeEntry> = emptyMap(),
    val accountInfo: IptvAccountInfo? = null,
    val hideAdult: Boolean = true,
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

    /** Name of what's listed: the category, or the search. */
    val listTitle: String
        get() = if (query.isNotBlank()) "Results for \"${query.trim()}\""
        else categories.firstOrNull { it.id == selectedCategoryId }?.name.orEmpty()
}

internal fun listKeyOf(section: IptvSection, categoryId: String, query: String): String =
    if (query.isNotBlank()) "${section.name}|q:${query.trim().lowercase()}" else "${section.name}|c:$categoryId"

@HiltViewModel
class IptvViewModel @Inject constructor(
    private val repository: IptvRepository
) : ViewModel() {

    private val _state = MutableStateFlow(IptvUiState())
    val state: StateFlow<IptvUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    /** Now / next by channel stream id, for the rows on screen and the focused channel's panel. */
    private val _epg = MutableStateFlow<Map<Long, List<IptvProgramme>>>(emptyMap())
    val epg: StateFlow<Map<Long, List<IptvProgramme>>> = _epg.asStateFlow()
    private var epgJob: Job? = null
    private val epgRequested = HashSet<Long>()

    init {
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
            if (account != null) {
                loadSection(IptvSection.LIVE)
                launch { repository.refreshAccountInfo() }
            }
        }
        viewModelScope.launch {
            combine(
                repository.favorites,
                repository.resume,
                repository.hideAdult,
                repository.accountInfo,
                repository.recentChannels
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
                _state.update { it.copy(signingIn = false, signedIn = true, showAccount = false, formPassword = "") }
                loadSection(IptvSection.LIVE)
            }.onFailure { e ->
                _state.update { it.copy(signingIn = false, formError = friendlyError(e)) }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
            _state.update { IptvUiState(accountChecked = true) }
        }
    }

    fun showAccount(show: Boolean) = _state.update { it.copy(showAccount = show) }

    fun setHideAdult(hide: Boolean) {
        viewModelScope.launch { repository.setHideAdult(hide) }
    }

    /** Refresh button: drops the saved lists and asks the provider again. */
    fun refreshAll() {
        repository.clearCaches(includeDisk = true)
        synchronized(epgRequested) { epgRequested.clear() }
        _epg.value = emptyMap()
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
                channels = emptyList(), movies = emptyList(), series = emptyList(),
                itemsKey = null,
                loading = true, error = null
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
                    section != IptvSection.LIVE && s.resumeByKey.values.any { it.kind == section.name } -> IptvVirtualCategory.CONTINUE
                    // Favorites / recents need the whole channel list: only open on them once it's saved
                    // or for Live, where the list is small enough to be worth the wait.
                    section == IptvSection.LIVE && s.favorites.any { it.startsWith("live:") } -> IptvVirtualCategory.FAVORITES
                    section == IptvSection.LIVE && repository.recentChannels.value.isNotEmpty() -> IptvVirtualCategory.RECENT
                    fullReady && section != IptvSection.LIVE && s.favorites.any { it.startsWith(section.name.lowercase() + ":") } ->
                        IptvVirtualCategory.FAVORITES
                    provider.isNotEmpty() -> provider.first().id
                    else -> IptvVirtualCategory.ALL
                }
                _state.update { it.copy(categories = entries, selectedCategoryId = initial) }
                // Search and Favorites read the whole list: start it now, in the background.
                repository.prefetch(section)
                loadItems()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendlyError(e)) }
            }
        }
    }

    /** Re-reads the provider's categories (after a background refresh) without changing the selection. */
    private fun refreshCategoryList() {
        viewModelScope.launch {
            val section = _state.value.section
            val entries = runCatching { buildCategoryEntries(section).first }.getOrNull() ?: return@launch
            _state.update { s ->
                if (s.section != section) s
                else s.copy(
                    categories = entries,
                    selectedCategoryId = s.selectedCategoryId.takeIf { id -> entries.any { it.id == id } } ?: s.selectedCategoryId
                )
            }
        }
    }

    private suspend fun buildCategoryEntries(section: IptvSection): Pair<List<IptvCategoryEntry>, List<IptvCategory>> {
                val hideAdult = _state.value.hideAdult
                val provider = repository.categories(section)
                    .filterNot { hideAdult && isAdultCategoryName(it.name) }
                val virtual = buildList {
                    when (section) {
                        IptvSection.LIVE -> {
                            add(IptvCategoryEntry(IptvVirtualCategory.FAVORITES, "Favorites", true))
                            add(IptvCategoryEntry(IptvVirtualCategory.RECENT, "Recently watched", true))
                            add(IptvCategoryEntry(IptvVirtualCategory.ALL, "All channels", true))
                        }
                        IptvSection.MOVIES -> {
                            add(IptvCategoryEntry(IptvVirtualCategory.CONTINUE, "Continue watching", true))
                            add(IptvCategoryEntry(IptvVirtualCategory.FAVORITES, "Favorites", true))
                            add(IptvCategoryEntry(IptvVirtualCategory.NEWEST, "Recently added", true))
                            add(IptvCategoryEntry(IptvVirtualCategory.ALL, "All movies", true))
                        }
                        IptvSection.SERIES -> {
                            add(IptvCategoryEntry(IptvVirtualCategory.CONTINUE, "Continue watching", true))
                            add(IptvCategoryEntry(IptvVirtualCategory.FAVORITES, "Favorites", true))
                            add(IptvCategoryEntry(IptvVirtualCategory.NEWEST, "Recently updated", true))
                            add(IptvCategoryEntry(IptvVirtualCategory.ALL, "All series", true))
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
                        repository.recentChannels.value.mapNotNull { byId[it] }
                    }
                    IptvVirtualCategory.ALL -> repository.channels(null)
                    else -> repository.channels(categoryId)
                }.filterNot { isHidden(it.categoryId) }.matching(query) { it.name }
                // Ignore a list the user has already moved away from.
                _state.update { if (it.listKey != key) it else it.copy(channels = list, itemsKey = key, loading = false, loadingFullList = false, error = null) }
            }
            IptvSection.MOVIES -> {
                val list = when (categoryId) {
                    IptvVirtualCategory.CONTINUE -> s.resumeByKey.values
                        .filter { it.kind == IptvSection.MOVIES.name }
                        .sortedByDescending { it.updatedAtMs }
                        .map { IptvMovie(it.id, it.title, it.imageUrl, null, null, it.containerExtension, null) }
                    IptvVirtualCategory.FAVORITES -> repository.movies(null)
                        .filter { IptvRepository.favoriteKey(IptvSection.MOVIES, it.streamId) in s.favorites }
                    IptvVirtualCategory.NEWEST -> repository.movies(null)
                        .sortedByDescending { it.addedEpochSec ?: 0 }.take(NEWEST_LIMIT)
                    IptvVirtualCategory.ALL -> repository.movies(null)
                    else -> repository.movies(categoryId)
                }.filterNot { isHidden(it.categoryId) }.matching(query) { it.name }
                // Ignore a list the user has already moved away from.
                _state.update { if (it.listKey != key) it else it.copy(movies = list, itemsKey = key, loading = false, loadingFullList = false, error = null) }
            }
            IptvSection.SERIES -> {
                val list = when (categoryId) {
                    // Rendered from continueEpisodes instead.
                    IptvVirtualCategory.CONTINUE -> emptyList()
                    IptvVirtualCategory.FAVORITES -> repository.series(null)
                        .filter { IptvRepository.favoriteKey(IptvSection.SERIES, it.seriesId) in s.favorites }
                    IptvVirtualCategory.NEWEST -> repository.series(null)
                        .sortedByDescending { it.lastModifiedEpochSec ?: 0 }.take(NEWEST_LIMIT)
                    IptvVirtualCategory.ALL -> repository.series(null)
                    else -> repository.series(categoryId)
                }.filterNot { isHidden(it.categoryId) }.matching(query) { it.name }
                // Ignore a list the user has already moved away from.
                _state.update { if (it.listKey != key) it else it.copy(series = list, itemsKey = key, loading = false, loadingFullList = false, error = null) }
            }
        }
    }

    /** True when [categoryId] belongs to a category the adult filter hid. */
    private fun hiddenCategoryFilter(s: IptvUiState): (String?) -> Boolean {
        if (!s.hideAdult) return { false }
        // Provider categories were already filtered: anything not in the visible list is hidden.
        val visible = s.categories.filterNot { it.virtual }.map { it.id }.toSet()
        if (visible.isEmpty()) return { false }
        return { id -> id != null && id !in visible }
    }

    /** Every word must appear in the name; accents and case are ignored ("cafe" finds "Café"). */
    private fun <T> List<T>.matching(query: String, name: (T) -> String): List<T> {
        if (query.isEmpty()) return this
        val words = searchForm(query).split(' ').filter { it.isNotBlank() }
        return filter { item -> val n = searchForm(name(item)); words.all { it in n } }
    }

    /** The focused channel's guide for the side panel; fetched once focus rests. */
    fun onChannelFocused(channel: IptvChannel) {
        repository.cachedNowAndNext(channel.streamId)?.let { putEpg(channel.streamId, it) }
        epgJob?.cancel()
        epgJob = viewModelScope.launch {
            // Only fetch once focus rests, not for every channel scrolled past.
            delay(300)
            putEpg(channel.streamId, repository.nowAndNext(channel.streamId))
        }
    }

    /** A channel row came on screen: fetch what's on now for it (once; the repository caches it). */
    fun requestRowEpg(channel: IptvChannel) {
        // No guide id: most panels have no listings for it, so don't spend a request.
        if (channel.epgChannelId.isNullOrBlank()) return
        repository.cachedNowAndNext(channel.streamId)?.let { putEpg(channel.streamId, it); return }
        synchronized(epgRequested) { if (!epgRequested.add(channel.streamId)) return }
        viewModelScope.launch {
            putEpg(channel.streamId, repository.nowAndNext(channel.streamId))
            synchronized(epgRequested) { epgRequested.remove(channel.streamId) }
        }
    }

    private fun putEpg(streamId: Long, list: List<IptvProgramme>) {
        _epg.update { it + (streamId to list) }
    }

    fun toggleFavorite(section: IptvSection, id: Long) = repository.toggleFavorite(IptvRepository.favoriteKey(section, id))

    fun removeResume(key: String) = repository.removeResume(key)

    // ---- Playback -----------------------------------------------------------------------------------

    /** Opens the player on [channel] with the visible list as the zapping list. */
    fun playChannel(channel: IptvChannel) {
        val channels = _state.value.channels
        val queue = channels.map { it.toPlayable() }
        repository.setQueue(queue, channels.indexOfFirst { it.streamId == channel.streamId }.coerceAtLeast(0))
    }

    fun openMovie(movie: IptvMovie) {
        _state.update { it.copy(movieDetail = IptvMovieDetail(movie, null, null, null, null, null, null, null, null), detailLoading = true) }
        viewModelScope.launch {
            val detail = runCatching { repository.movieDetail(movie) }.getOrNull()
            _state.update { s ->
                if (s.movieDetail?.movie?.streamId != movie.streamId) s
                else s.copy(movieDetail = detail ?: s.movieDetail, detailLoading = false)
            }
        }
    }

    fun closeDetail() = _state.update { it.copy(movieDetail = null, seriesDetail = null, selectedSeason = null, detailLoading = false) }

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
        val start = if (resume) repository.resumePositionMs(playable.resumeKey) else 0L
        repository.setQueue(listOf(playable), 0, start)
    }

    fun openSeries(series: IptvSeries, focusEpisodeId: Long? = null) {
        _state.update { it.copy(seriesDetail = IptvSeriesDetail(series, null, null, emptyMap()), selectedSeason = null, detailLoading = true) }
        viewModelScope.launch {
            val detail = runCatching { repository.seriesDetail(series) }.getOrNull()
            _state.update { s ->
                if (s.seriesDetail?.series?.seriesId != series.seriesId) return@update s
                val d = detail ?: s.seriesDetail
                // Open on the season of the last episode watched, else the first.
                val lastWatched = s.resumeByKey.values
                    .filter { it.seriesId == series.seriesId }
                    .maxByOrNull { it.updatedAtMs }
                val season = d.episodesBySeason.entries.firstOrNull { (_, eps) ->
                    eps.any { it.id == (focusEpisodeId ?: lastWatched?.id) }
                }?.key ?: d.seasons.firstOrNull()
                s.copy(seriesDetail = d, selectedSeason = season, detailLoading = false)
            }
        }
    }

    fun selectSeason(season: Int) = _state.update { it.copy(selectedSeason = season) }

    /** Plays [episode] with the rest of its season queued for auto-next. */
    fun playEpisode(detail: IptvSeriesDetail, episode: IptvEpisode, resume: Boolean = true) {
        val season = detail.episodesBySeason[episode.season].orEmpty()
        val queue = season.map { it.toPlayable(detail.series) }
        val index = season.indexOfFirst { it.id == episode.id }.coerceAtLeast(0)
        val key = queue.getOrNull(index)?.resumeKey
        val start = if (resume && key != null) repository.resumePositionMs(key) else 0L
        repository.setQueue(queue, index, start)
    }

    /** "Continue watching" episode: play straight away, with its season queued when we can get it. */
    suspend fun prepareContinueEpisode(entry: IptvResumeEntry): Boolean {
        val series = entry.seriesId?.let { runCatching { repository.findSeries(it) }.getOrNull() }
        val detail = series?.let { runCatching { repository.seriesDetail(it) }.getOrNull() }
        val episode = detail?.episodesBySeason?.values?.flatten()?.firstOrNull { it.id == entry.id }
        if (detail != null && episode != null) {
            playEpisode(detail, episode, resume = true)
        } else {
            val playable = IptvPlayable(
                kind = IptvSection.SERIES, id = entry.id, title = entry.title, subtitle = entry.subtitle,
                imageUrl = entry.imageUrl, containerExtension = entry.containerExtension, seriesId = entry.seriesId
            )
            repository.setQueue(listOf(playable), 0, entry.positionMs)
        }
        return true
    }

    private fun IptvChannel.toPlayable() = IptvPlayable(
        kind = IptvSection.LIVE,
        id = streamId,
        title = name,
        imageUrl = logoUrl,
        channelNumber = number
    )

    private fun IptvEpisode.toPlayable(series: IptvSeries) = IptvPlayable(
        kind = IptvSection.SERIES,
        id = id,
        title = series.name,
        subtitle = "S$season E$episodeNumber · $title",
        imageUrl = imageUrl ?: series.coverUrl,
        containerExtension = containerExtension,
        seriesId = series.seriesId
    )

    private fun friendlyError(e: Throwable): String = when {
        e is IptvAuthException -> e.message ?: "Login rejected"
        e is IllegalArgumentException -> e.message ?: "Check the details you entered"
        e is java.net.UnknownHostException -> "Can't find that server. Check the address."
        e is java.net.SocketTimeoutException -> "The server took too long to answer. Try again."
        e is java.net.ConnectException -> "Can't connect to the server. Check the address and port."
        e is javax.net.ssl.SSLException -> "Secure connection failed. Try http:// instead of https://."
        else -> e.message ?: "Something went wrong"
    }

    companion object {
        private const val NEWEST_LIMIT = 300
        private val DIACRITICS = Regex("\\p{Mn}+")

        internal fun searchForm(text: String): String =
            DIACRITICS.replace(Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD), "")
    }
}
