package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrEpisodeDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal class SeasonEpisodes(
    private val gateway: JellyfinCatalogGateway,
    private val seerr: SeerrApi,
    private val prefs: SessionPreferences,
    private val mapper: CatalogItemMapper
) {
    suspend fun load(
        userId: String,
        tmdbId: Int?,
        seriesId: String?,
        seasonId: String?,
        seasonNumber: Int
    ): List<EpisodeSummary> = coroutineScope {
        val library = async {
            seriesId?.let { gateway.episodesAcrossServers(userId, it, seasonId, seasonNumber) }.orEmpty()
        }
        val metadata = loadMetadata(tmdbId, seasonNumber)
        val episodes = library.await()
        val base = prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }
        EpisodeMerger(tmdbId, seasonNumber) { mapper.primaryImage(base, it, EPISODE_STILL_WIDTH) }
            .merge(episodes, metadata)
    }

    private suspend fun loadMetadata(tmdbId: Int?, season: Int): List<SeerrEpisodeDto> {
        if (tmdbId == null || !prefs.isSeerrConfigured) return emptyList()
        return runCatchingCancellable {
            val language = prefs.cachedMetadataLanguage.ifBlank { "en" }
            seerr.getTvSeasonDetails(tmdbId, season, language = language).episodes
        }.getOrNull().orEmpty()
    }
}

internal const val EPISODE_STILL_WIDTH = 480

/** Provider order is preserved unless server-only specials need to be inserted by episode number. */
internal class EpisodeMerger(
    private val tmdbId: Int?,
    private val seasonNumber: Int,
    private val still: (String) -> String?
) {
    fun merge(library: List<JellyfinItemDto>, metadata: List<SeerrEpisodeDto>): List<EpisodeSummary> {
        if (metadata.isEmpty()) return library.map(::fromLibrary)
        val byNumber = library.associateBy { it.indexNumber ?: -1 }
        val result = metadata.mapTo(ArrayList(metadata.size)) { episode ->
            fromMetadata(episode, byNumber[episode.episodeNumber])
        }
        val listed = metadata.mapTo(HashSet()) { it.episodeNumber }
        for (episode in library) {
            if (episode.indexNumber == null || episode.indexNumber !in listed) result.add(fromLibrary(episode))
        }
        if (result.size > metadata.size) result.sortBy { it.episodeNumber }
        return result
    }

    private fun fromLibrary(item: JellyfinItemDto) = EpisodeSummary(
        id = item.id,
        name = item.name,
        overview = item.overview.orEmpty(),
        seasonNumber = item.parentIndexNumber ?: seasonNumber,
        episodeNumber = item.indexNumber ?: 0,
        runtimeTicks = item.runTimeTicks ?: 0L,
        resumePositionTicks = item.userData?.playbackPositionTicks ?: 0L,
        stillUrl = still(item.id),
        isAvailableInJellyfin = true,
        isWatched = item.userData?.played == true,
        airDate = item.premiereDate
    )

    private fun fromMetadata(episode: SeerrEpisodeDto, item: JellyfinItemDto?) = EpisodeSummary(
        id = item?.id ?: "tmdb_${tmdbId}_s${seasonNumber}_e${episode.episodeNumber}",
        name = item?.name ?: episode.name ?: "Episode ${episode.episodeNumber}",
        overview = item?.overview ?: episode.overview.orEmpty(),
        seasonNumber = seasonNumber,
        episodeNumber = episode.episodeNumber,
        runtimeTicks = item?.runTimeTicks ?: 0L,
        resumePositionTicks = item?.userData?.playbackPositionTicks ?: 0L,
        stillUrl = item?.let { still(it.id) } ?: MediaImageUrls.tmdbBackdrop(episode.stillPath),
        isAvailableInJellyfin = item != null,
        isWatched = item?.userData?.played == true,
        airDate = episode.airDate ?: item?.premiereDate
    )
}
