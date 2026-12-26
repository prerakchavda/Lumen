package com.seerflix.tv.feature.details

import android.content.Context
import com.seerflix.tv.core.data.runCatchingCancellable
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.IptvTitles
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.player.ExternalPlayerHelper
import com.seerflix.tv.core.player.JellyfinPlaybackManager
import com.seerflix.tv.core.player.QueueEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val RELEASE_YEAR_LENGTH = 4
private const val TICKS_PER_MILLISECOND = 10_000L

/** Owns IPTV matching/playback, series shuffle queuing, and external player handoff for DetailsViewModel. */
internal class DetailsPlaybackActions(
    private val host: DetailsCoordinatorHost,
    private val playbackManager: JellyfinPlaybackManager,
    private val iptvRepository: IptvRepository
) {
    private var iptvJob: Job? = null
    private var shuffleJob: Job? = null
    private var externalPlayerJob: Job? = null

    fun cancelIptv() {
        iptvJob?.cancel()
        iptvJob = null
    }

    /**
     * Looks for this title on the user's IPTV provider (by TMDB id, else title + year) and keeps the
     * IPTV resume point current. Not for restricted profiles, where IPTV is hidden.
     */
    fun findOnIptv(item: UnifiedMediaItem, profile: UserProfile) {
        cancelIptv()
        if (profile.isRestricted || item.mediaType == MediaType.EPISODE) return
        iptvJob = host.scope.launch(Dispatchers.IO) {
            if (iptvRepository.currentAccount() == null) return@launch
            val year = item.releaseYear?.take(RELEASE_YEAR_LENGTH)?.toIntOrNull()
                ?: IptvTitles.yearOf(item.releaseDate)
            val titles = listOf(item.title)
            val bookmarks = iptvRepository.bookmarksFor(profile.id)
            val saved = bookmarks.first()
            val link = runCatchingCancellable {
                when (item.mediaType) {
                    MediaType.MOVIE -> {
                        val copies = iptvRepository.findMovies(item.tmdbId, titles, year)
                        val pick = copies.firstOrNull { c -> saved.any { it.key == "movies:${c.streamId}" } }
                            ?: copies.firstOrNull()
                        pick?.let { IptvDetailsLink(movie = it) }
                    }
                    MediaType.SERIES -> {
                        val copies = iptvRepository.findSeries(item.tmdbId, titles, year)
                        val pick = copies.firstOrNull { c -> saved.any { it.seriesId == c.seriesId } }
                            ?: copies.firstOrNull()
                        pick?.let { IptvDetailsLink(seriesId = it.seriesId) }
                    }
                    MediaType.EPISODE -> null
                }
            }.getOrNull() ?: return@launch
            bookmarks.collect { entries ->
                val pos = link.movie?.let { m ->
                    entries.firstOrNull { it.key == "movies:${m.streamId}" }?.positionMs
                } ?: 0L
                host.uiState.update {
                    if (it.item?.tmdbId != item.tmdbId || it.item?.mediaType != item.mediaType) {
                        it
                    } else {
                        it.copy(iptvLink = link.copy(resumePositionMs = pos))
                    }
                }
            }
        }
    }

    /** Queues the IPTV copy of this movie for the IPTV player; false when there is none. */
    suspend fun prepareIptvMovie(fromStart: Boolean): Boolean {
        val state = host.uiState.value
        val link = state.iptvLink
        val movie = link?.movie
        if (link == null || movie == null) return false
        val item = state.item
        // The list's container extension can be a guess; the movie's own info has the real one.
        val extension = runCatchingCancellable { iptvRepository.movieDetail(movie).movie.containerExtension }
            .getOrDefault(movie.containerExtension)
        val playable = IptvPlayable(
            kind = IptvSection.MOVIES,
            id = movie.streamId,
            title = item?.title ?: movie.name,
            subtitle = listOfNotNull(
                item?.releaseYear,
                item?.genres?.firstOrNull()
            ).joinToString(" · ").ifBlank { null },
            imageUrl = item?.posterUrl ?: movie.posterUrl,
            containerExtension = extension
        )
        iptvRepository.setQueue(listOf(playable), 0, if (fromStart) 0L else link.resumePositionMs)
        return true
    }

    /** Every episode of this series (all seasons, no specials) as a queue for "Shuffle All Episodes". */
    fun shuffleSeries(onQueue: (List<QueueEntry>) -> Unit) {
        val seriesId = host.uiState.value.item?.jellyfinId
        val userId = host.activeUserId
        if (seriesId == null || userId.isBlank() || shuffleJob?.isActive == true) return
        shuffleJob = host.scope.launch {
            val episodes = runCatchingCancellable { playbackManager.allSeriesEpisodes(userId, seriesId) }
                .getOrDefault(emptyList())
            val s = host.strings()
            if (episodes.isEmpty()) {
                host.uiState.update {
                    it.copy(
                        feedbackBanner = s.playerErrorNoEpisodes.format(it.item?.title.orEmpty()),
                        feedbackIsError = true
                    )
                }
                return@launch
            }
            onQueue(
                episodes.map { ep ->
                    QueueEntry(
                        itemId = ep.id,
                        title = s.episodeCodeTitle.format(
                            ep.parentIndexNumber ?: 1,
                            ep.indexNumber ?: 0,
                            ep.name.orEmpty()
                        )
                    )
                }
            )
        }
    }

    fun openExternalPlayer(context: Context) {
        val state = host.uiState.value
        val item = state.item
        val userId = host.activeUserId
        // For a series, hand the series id to the playback manager: it resolves the in-progress /
        // next-up episode. Picking the first episode of the currently selected season restarted
        // S1E1 for someone halfway through season 3.
        val playableId = when {
            item == null -> null
            item.mediaType == MediaType.SERIES ->
                item.jellyfinId ?: state.episodes.firstOrNull { it.isAvailableInJellyfin }?.id
            else -> item.jellyfinId
        }
        val hasTarget = item != null && playableId != null && userId.isNotBlank()
        if (!hasTarget || externalPlayerJob?.isActive == true) return
        val targetItem = item!!
        val targetPlayableId = playableId!!

        // Never capture an Activity Context across the playback-preparation suspension point.
        val appContext = context.applicationContext ?: context
        externalPlayerJob = host.scope.launch {
            host.uiState.update {
                it.copy(feedbackBanner = host.strings().detailsOpeningExternalPlayer, feedbackIsError = false)
            }
            val sourceId = host.uiState.value.selectedMediaSourceId
            // A version that lives on another server is played as that server's copy.
            val versionItemId = sourceId?.let { id -> targetItem.mediaVersions.firstOrNull { it.id == id }?.itemId }
            playbackManager.preparePlayback(
                userId = userId,
                itemId = versionItemId ?: targetPlayableId,
                mediaSourceId = sourceId
            )
                .onSuccess { session ->
                    val s = host.strings()
                    val launched = ExternalPlayerHelper.launchExternalPlayer(
                        context = appContext,
                        streamUrl = session.directPlayUrl ?: session.streamUrl,
                        title = session.title,
                        positionMs = session.resumeTicks / TICKS_PER_MILLISECOND,
                        externalSubtitles = session.externalSubtitleFiles,
                        chooserTitle = s.playerOpenWithExternal
                    )
                    host.uiState.update {
                        it.copy(
                            feedbackBanner = if (launched) null else s.detailsNoExternalPlayer,
                            feedbackIsError = !launched
                        )
                    }
                }
                .onFailure { err ->
                    val s = host.strings()
                    host.uiState.update {
                        it.copy(
                            feedbackBanner = s.detailsExternalPlayerFailed.format(
                                err.message ?: s.commonUnknownError
                            ),
                            feedbackIsError = true
                        )
                    }
                }
        }
    }
}
