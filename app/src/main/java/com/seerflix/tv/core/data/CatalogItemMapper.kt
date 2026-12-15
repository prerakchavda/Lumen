package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CastMember
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RelatedVideoItem
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.ServerScopedId
import com.seerflix.tv.core.model.TICKS_PER_MINUTE
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.SeerrMediaInfoDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrRelatedVideoDto
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.player.YouTubeUrlParser
import java.time.LocalDate

/** Maps provider DTOs to catalog models without network calls or UI state. */
internal class CatalogItemMapper(
    private val prefs: SessionPreferences,
    private val servers: JellyfinServers?,
    private val library: JellyfinLibraryIndexRepository
) {
    private val jfBaseUrl get() = prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }
    private val tmdbToJellyfinMovie get() = library.tmdbToJellyfinMovie
    private val tmdbToJellyfinSeries get() = library.tmdbToJellyfinSeries
    private fun seriesForRatingFallback(dto: JellyfinItemDto) = library.seriesForRatingFallback(dto)

    // Image URLs are built against the server that owns the item ([homeBase] is the home server's
    // base URL, already resolved by the caller).
    private fun imageBase(scopedId: String, homeBase: String): String =
        if (ServerScopedId.isHome(scopedId)) homeBase else servers?.baseUrlForItem(scopedId).orEmpty()

    fun primaryImage(homeBase: String, scopedId: String, maxWidth: Int = 340): String? =
        MediaImageUrls.jellyfinPrimary(imageBase(scopedId, homeBase), ServerScopedId.rawOf(scopedId), maxWidth)

    fun backdropImage(homeBase: String, scopedId: String): String? =
        MediaImageUrls.jellyfinBackdrop(imageBase(scopedId, homeBase), ServerScopedId.rawOf(scopedId))

    fun logoImage(homeBase: String, scopedId: String): String? =
        MediaImageUrls.jellyfinLogo(imageBase(scopedId, homeBase), ServerScopedId.rawOf(scopedId))

    /** Appends the image tag so Jellyfin serves the image with long-lived cache headers. */
    private fun withImageTag(url: String?, tag: String?): String? =
        if (url == null || tag.isNullOrBlank()) url else "$url&tag=$tag"

    fun jellyfinPrimaryUrl(base: String, dto: JellyfinItemDto, maxWidth: Int = 340): String? =
        withImageTag(primaryImage(base, dto.id, maxWidth), dto.imageTags["Primary"])

    /** Only when the item actually has a backdrop; null otherwise. */
    fun jellyfinBackdropUrl(base: String, dto: JellyfinItemDto): String? {
        val tag = dto.backdropImageTags.firstOrNull() ?: return null
        return withImageTag(backdropImage(base, dto.id), tag)
    }

    /** Only when the item actually has a logo: a guessed URL 404s and hides the hero's title text. */
    fun jellyfinLogoUrl(base: String, dto: JellyfinItemDto): String? {
        val tag = dto.imageTags["Logo"]?.takeIf { it.isNotBlank() } ?: return null
        return withImageTag(logoImage(base, dto.id), tag)
    }

    fun mapJellyfinItem(dto: JellyfinItemDto, isNextUp: Boolean = false): UnifiedMediaItem {
        val base = jfBaseUrl
        val isFolder = dto.type.equals("Folder", ignoreCase = true) ||
            dto.type.equals("CollectionFolder", ignoreCase = true) ||
            dto.type.equals("UserView", ignoreCase = true)
        val type = when {
            dto.type.equals("Movie", ignoreCase = true) ||
                dto.type.equals("Video", ignoreCase = true) ||
                dto.type.equals("MusicVideo", ignoreCase = true) ||
                dto.type.equals("Recording", ignoreCase = true) -> MediaType.MOVIE
            dto.type.equals("Episode", ignoreCase = true) -> MediaType.EPISODE
            else -> MediaType.SERIES
        }
        val tmdb = dto.providerIds["Tmdb"]?.toIntOrNull() ?: dto.providerIds["tmdb"]?.toIntOrNull()
        val epLabel = if (type == MediaType.EPISODE && dto.parentIndexNumber != null && dto.indexNumber != null) {
            "S${dto.parentIndexNumber}:E${dto.indexNumber}"
        } else {
            null
        }

        // Episodes are presented with their series' artwork. The DTO doesn't carry the parent's image
        // tags, so the series poster/backdrop URLs are untagged and no logo is guessed (a 404'ing
        // logo hides the hero title; hero enrichment loads the series and fills in a real one).
        val usesSeriesArt = type == MediaType.EPISODE && !dto.seriesId.isNullOrBlank()
        val posterItemId = if (usesSeriesArt) dto.seriesId!! else dto.id
        val posterUrl = if (usesSeriesArt) {
            primaryImage(base, posterItemId)
        } else {
            jellyfinPrimaryUrl(base, dto)
        }
        val backdropUrl = when {
            usesSeriesArt -> backdropImage(base, posterItemId)
            dto.backdropImageTags.isNotEmpty() -> jellyfinBackdropUrl(base, dto)
            type == MediaType.EPISODE -> backdropImage(base, dto.id)
            else -> jellyfinPrimaryUrl(base, dto, maxWidth = 1280)
        }
        val clearLogoUrl = if (usesSeriesArt) null else jellyfinLogoUrl(base, dto)
        val badges = JellyfinMediaPolicy.extractMediaBadges(dto.mediaStreams)
        val ytKey = extractYouTubeKey(dto.remoteTrailers.firstOrNull()?.url)
        val related = buildRelatedVideos(
            seerrVideos = emptyList(),
            localTrailerId = null,
            jfRemoteTrailers = dto.remoteTrailers.mapNotNull { t ->
                val k = extractYouTubeKey(t.url) ?: return@mapNotNull null
                RelatedVideoItem(
                    title = t.name ?: "Trailer",
                    type = "Trailer",
                    youtubeKey = k,
                    thumbnailUrl = "https://img.youtube.com/vi/$k/hqdefault.jpg"
                )
            },
            backdropUrl = backdropUrl
        )
        val itemServerId = ServerScopedId.serverOf(dto.id)
        val parentSeries = seriesForRatingFallback(dto)

        return UnifiedMediaItem(
            id = "jf_${dto.id}",
            tmdbId = tmdb,
            jellyfinId = dto.id,
            imdbId = dto.providerIds["Imdb"],
            tvdbId = dto.providerIds["Tvdb"]?.toIntOrNull(),
            mediaType = type,
            title = if (type == MediaType.EPISODE && !dto.seriesName.isNullOrBlank()) {
                "${dto.seriesName} • ${dto.name}"
            } else {
                dto.name
            },
            overview = dto.overview.orEmpty(),
            tagline = dto.taglines.firstOrNull(),
            releaseYear = dto.productionYear?.toString(),
            runtimeMinutes = dto.runTimeTicks?.let { (it / TICKS_PER_MINUTE).toInt() },
            maturityRating = dto.officialRating?.takeIf { it.isNotBlank() } ?: parentSeries?.officialRating,
            voteAverage = dto.communityRating,
            genres = dto.genres.ifEmpty { parentSeries?.genres.orEmpty() },
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            clearLogoUrl = clearLogoUrl,
            hdStatus = AvailabilityTier.AVAILABLE,
            resumePositionTicks = dto.userData?.playbackPositionTicks ?: 0L,
            runtimeTicks = dto.runTimeTicks ?: 0L,
            isWatched = dto.userData?.played == true,
            isInMyList = dto.userData?.isFavorite == true,
            userLikes = dto.userData?.likes,
            lastPlayedMs = CrossServerMerge.parseDateMs(dto.userData?.lastPlayedDate),
            seriesJellyfinId = dto.seriesId,
            mediaBadges = badges,
            episodeLabel = epLabel,
            seriesName = dto.seriesName,
            seriesId = dto.seriesId,
            releaseDate = dto.premiereDate,
            youtubeTrailerKey = ytKey,
            relatedVideos = related,
            cast = dto.people.take(12).map { p ->
                val scopedPid = p.id?.takeIf { it.isNotBlank() }?.let { ServerScopedId.scope(itemServerId, it) }
                CastMember(
                    name = p.name,
                    role = p.role.orEmpty(),
                    imageUrl = scopedPid?.let { primaryImage(base, it, 200) },
                    jellyfinPersonId = scopedPid
                )
            },
            isNextUp = isNextUp,
            isFolder = isFolder,
            playlistItemId = dto.playlistItemId,
            canDelete = dto.canDelete == true
        )
    }

    fun mapSeerrResult(
        res: SeerrMediaResultDto,
        type: MediaType,
        today: LocalDate = LocalDate.now()
    ): UnifiedMediaItem {
        val jfBase = jfBaseUrl
        val matchedJf = if (type == MediaType.MOVIE) tmdbToJellyfinMovie[res.id] else tmdbToJellyfinSeries[res.id]
        val mediaInfo = res.mediaInfo
        val hdStatus = if (matchedJf != null) {
            AvailabilityTier.AVAILABLE
        } else {
            AvailabilityTier.fromSeerrCode(mediaInfo?.status)
        }
        val uhdStatus = AvailabilityTier.fromSeerrCode(mediaInfo?.status4k)
        val rawReleaseDate = (res.releaseDate ?: res.firstAirDate)?.takeIf { it.isNotBlank() }
        val upcomingBadge = UpcomingDateFormatter.formatComingSoonBadge(rawReleaseDate, today = today)

        return UnifiedMediaItem(
            id = "tmdb_${type.name}_${res.id}",
            tmdbId = res.id,
            jellyfinId = matchedJf?.id ?: mediaInfo?.jellyfinMediaId ?: mediaInfo?.jellyfinMediaId4k,
            mediaType = type,
            title = res.title ?: res.name ?: res.originalTitle ?: res.originalName ?: "Untitled",
            overview = res.overview.orEmpty(),
            releaseYear = rawReleaseDate?.take(4),
            releaseDate = rawReleaseDate,
            upcomingBadgeLabel = upcomingBadge,
            // Seerr list results carry no certification; use the owned copy's rating when we have
            // one so parental filtering can see it.
            maturityRating = matchedJf?.officialRating,
            voteAverage = res.voteAverage,
            genres = matchedJf?.genres?.takeIf { it.isNotEmpty() }
                ?: res.genreIds.mapNotNull { TMDB_GENRE_NAMES[it] },
            posterUrl = MediaImageUrls.tmdbPoster(res.posterPath)
                ?: matchedJf?.let { jellyfinPrimaryUrl(jfBase, it) },
            backdropUrl = MediaImageUrls.tmdbBackdrop(res.backdropPath)
                ?: matchedJf?.let { jellyfinBackdropUrl(jfBase, it) },
            clearLogoUrl = matchedJf?.let { jellyfinLogoUrl(jfBase, it) },
            hdStatus = hdStatus,
            uhdStatus = uhdStatus,
            hdDownload = DownloadProgressParser.parse(mediaInfo?.downloadStatus.orEmpty(), is4k = false),
            uhdDownload = DownloadProgressParser.parse(mediaInfo?.downloadStatus4k.orEmpty(), is4k = true),
            resumePositionTicks = matchedJf?.userData?.playbackPositionTicks ?: 0L,
            runtimeTicks = matchedJf?.runTimeTicks ?: 0L,
            isWatched = matchedJf?.userData?.played == true,
            isInMyList = matchedJf?.userData?.isFavorite == true,
            userLikes = matchedJf?.userData?.likes,
            mediaBadges = matchedJf?.let { JellyfinMediaPolicy.extractMediaBadges(it.mediaStreams) }.orEmpty(),
            isAdult = res.adult
        )
    }

    fun mergeMovieDetails(
        seerr: com.seerflix.tv.core.network.SeerrMovieDetailsDto,
        jf: JellyfinItemDto?,
        localTrailerId: String?
    ): UnifiedMediaItem {
        val jfBase = jfBaseUrl
        val info = seerr.mediaInfo
        val hdStatus = if (jf != null) AvailabilityTier.AVAILABLE else AvailabilityTier.fromSeerrCode(info?.status)
        val uhdStatus = AvailabilityTier.fromSeerrCode(info?.status4k)
        val backdropUrl = MediaImageUrls.tmdbBackdrop(seerr.backdropPath)
            ?: jf?.let { jellyfinBackdropUrl(jfBase, it) }
        val collection = seerr.resolvedCollection
        val today = LocalDate.now()
        val homeRelease = MovieReleaseClassifier.homeReleaseDate(seerr)
        val isFutureRelease = UpcomingDateFormatter.isFutureDate(seerr.releaseDate, today)
        val isTheatricalOnly = !isFutureRelease && !MovieReleaseClassifier.isAvailableAtHome(seerr, today)

        return UnifiedMediaItem(
            id = "tmdb_MOVIE_${seerr.id}",
            tmdbId = seerr.id,
            jellyfinId = jf?.id ?: info?.jellyfinMediaId ?: info?.jellyfinMediaId4k,
            imdbId = seerr.externalIds?.imdbId,
            mediaType = MediaType.MOVIE,
            title = seerr.title,
            overview = seerr.overview.orEmpty(),
            tagline = seerr.tagline,
            releaseYear = seerr.releaseDate?.take(4),
            releaseDate = seerr.releaseDate,
            homeReleaseDate = homeRelease?.date?.toString(),
            isTheatricalOnly = isTheatricalOnly,
            collectionId = collection?.id,
            collectionName = collection?.name,
            runtimeMinutes = seerr.runtime ?: jf?.runTimeTicks?.let { (it / TICKS_PER_MINUTE).toInt() },
            maturityRating = jf?.officialRating ?: seerr.certification(),
            voteAverage = seerr.voteAverage,
            genres = seerr.genres.map { it.name },
            posterUrl = MediaImageUrls.tmdbPoster(seerr.posterPath)
                ?: jf?.let { jellyfinPrimaryUrl(jfBase, it) },
            backdropUrl = backdropUrl,
            clearLogoUrl = jf?.let { jellyfinLogoUrl(jfBase, it) },
            hdStatus = hdStatus,
            uhdStatus = uhdStatus,
            hdDownload = DownloadProgressParser.parse(info?.downloadStatus.orEmpty(), is4k = false),
            uhdDownload = DownloadProgressParser.parse(info?.downloadStatus4k.orEmpty(), is4k = true),
            hdRequestId = info?.requests?.firstOrNull { !it.is4k }?.id,
            uhdRequestId = info?.requests?.firstOrNull { it.is4k }?.id,
            resumePositionTicks = jf?.userData?.playbackPositionTicks ?: 0L,
            runtimeTicks = jf?.runTimeTicks ?: 0L,
            isWatched = jf?.userData?.played == true,
            isInMyList = jf?.userData?.isFavorite == true,
            userLikes = jf?.userData?.likes,
            mediaBadges = jf?.let { JellyfinMediaPolicy.extractMediaBadges(it.mediaStreams) }.orEmpty(),
            youtubeTrailerKey = pickBestYouTubeTrailer(seerr.relatedVideos)
                ?: extractYouTubeKey(jf?.remoteTrailers?.firstOrNull()?.url),
            localTrailerItemId = localTrailerId,
            relatedVideos = buildRelatedVideos(seerr.relatedVideos, localTrailerId, emptyList(), backdropUrl),
            cast = seerr.credits?.cast?.take(12)?.map {
                CastMember(
                    name = it.name,
                    role = it.character.orEmpty(),
                    imageUrl = MediaImageUrls.tmdbProfile(it.profilePath),
                    personId = it.id
                )
            }.orEmpty(),
            isAdult = seerr.adult
        )
    }

    fun mergeTvDetails(
        seerr: com.seerflix.tv.core.network.SeerrTvDetailsDto,
        jf: JellyfinItemDto?,
        jfSeasons: List<JellyfinItemDto>,
        localTrailerId: String?
    ): UnifiedMediaItem {
        val jfBase = jfBaseUrl
        val info: SeerrMediaInfoDto? = seerr.mediaInfo
        val hdStatus = if (jf != null) {
            val seerrHd = AvailabilityTier.fromSeerrCode(info?.status)
            if (seerrHd == AvailabilityTier.PARTIALLY_AVAILABLE) seerrHd else AvailabilityTier.AVAILABLE
        } else {
            AvailabilityTier.fromSeerrCode(info?.status)
        }
        val uhdStatus = AvailabilityTier.fromSeerrCode(info?.status4k)

        val jfSeasonByNum = jfSeasons.associateBy { it.indexNumber ?: -1 }
        val seerrSeasonStatus = info?.seasons?.associateBy { it.seasonNumber }.orEmpty()

        val seasons = seerr.seasons
            .filter { it.seasonNumber > 0 }
            .map { s ->
                val jfS = jfSeasonByNum[s.seasonNumber]
                val sStatus = seerrSeasonStatus[s.seasonNumber]
                SeasonSummary(
                    seasonNumber = s.seasonNumber,
                    name = s.name ?: "Season ${s.seasonNumber}",
                    episodeCount = s.episodeCount ?: s.episodes.size,
                    overview = s.overview,
                    posterUrl = MediaImageUrls.tmdbPoster(s.posterPath),
                    hdStatus = if (jfS != null) {
                        AvailabilityTier.AVAILABLE
                    } else {
                        AvailabilityTier.fromSeerrCode(
                            sStatus?.status
                        )
                    },
                    uhdStatus = AvailabilityTier.fromSeerrCode(sStatus?.status4k),
                    jellyfinSeasonId = jfS?.id
                )
            }
            .let { fromSeerr ->
                // Seasons only the server has (Specials, extra seasons TMDB doesn't list) stay visible.
                val listed = fromSeerr.mapTo(HashSet()) { it.seasonNumber }
                val jellyfinOnly = jfSeasons.filter { it.indexNumber != null && it.indexNumber !in listed }
                if (jellyfinOnly.isEmpty()) {
                    fromSeerr
                } else {
                    (
                        fromSeerr + jellyfinOnly.map { s ->
                            SeasonSummary(
                                seasonNumber = s.indexNumber!!,
                                name = s.name,
                                episodeCount = s.childCount ?: 0,
                                overview = s.overview,
                                posterUrl = primaryImage(jfBase, s.id),
                                hdStatus = AvailabilityTier.AVAILABLE,
                                jellyfinSeasonId = s.id
                            )
                        }
                        ).sortedBy { it.seasonNumber }
                }
            }
        val backdropUrl = MediaImageUrls.tmdbBackdrop(seerr.backdropPath)
            ?: jf?.let { jellyfinBackdropUrl(jfBase, it) }

        return UnifiedMediaItem(
            id = "tmdb_SERIES_${seerr.id}",
            tmdbId = seerr.id,
            jellyfinId = jf?.id ?: info?.jellyfinMediaId ?: info?.jellyfinMediaId4k,
            imdbId = seerr.externalIds?.imdbId,
            tvdbId = seerr.externalIds?.tvdbId,
            mediaType = MediaType.SERIES,
            title = seerr.name,
            overview = seerr.overview.orEmpty(),
            tagline = seerr.tagline,
            releaseYear = seerr.firstAirDate?.take(4),
            releaseDate = seerr.firstAirDate,
            runtimeMinutes = seerr.episodeRunTime.firstOrNull(),
            maturityRating = jf?.officialRating ?: seerr.certification(),
            voteAverage = seerr.voteAverage,
            genres = seerr.genres.map { it.name },
            posterUrl = MediaImageUrls.tmdbPoster(seerr.posterPath)
                ?: jf?.let { jellyfinPrimaryUrl(jfBase, it) },
            backdropUrl = backdropUrl,
            clearLogoUrl = jf?.let { jellyfinLogoUrl(jfBase, it) },
            hdStatus = hdStatus,
            uhdStatus = uhdStatus,
            hdDownload = DownloadProgressParser.parse(info?.downloadStatus.orEmpty(), is4k = false),
            uhdDownload = DownloadProgressParser.parse(info?.downloadStatus4k.orEmpty(), is4k = true),
            hdRequestId = info?.requests?.firstOrNull { !it.is4k }?.id,
            uhdRequestId = info?.requests?.firstOrNull { it.is4k }?.id,
            isInMyList = jf?.userData?.isFavorite == true,
            userLikes = jf?.userData?.likes,
            mediaBadges = jf?.let { JellyfinMediaPolicy.extractMediaBadges(it.mediaStreams) }.orEmpty(),
            youtubeTrailerKey = pickBestYouTubeTrailer(seerr.relatedVideos)
                ?: extractYouTubeKey(jf?.remoteTrailers?.firstOrNull()?.url),
            localTrailerItemId = localTrailerId,
            relatedVideos = buildRelatedVideos(seerr.relatedVideos, localTrailerId, emptyList(), backdropUrl),
            seasons = seasons,
            cast = seerr.credits?.cast?.take(12)?.map {
                CastMember(
                    name = it.name,
                    role = it.character.orEmpty(),
                    imageUrl = MediaImageUrls.tmdbProfile(it.profilePath),
                    personId = it.id
                )
            }.orEmpty()
        )
    }

    private fun buildRelatedVideos(
        seerrVideos: List<SeerrRelatedVideoDto>,
        localTrailerId: String?,
        jfRemoteTrailers: List<RelatedVideoItem>,
        backdropUrl: String?
    ): List<RelatedVideoItem> = buildList {
        if (!localTrailerId.isNullOrBlank()) {
            add(
                RelatedVideoItem(
                    title = "Server Trailer",
                    type = "Trailer",
                    localTrailerItemId = localTrailerId,
                    thumbnailUrl = backdropUrl
                )
            )
        }
        seerrVideos.forEach { v ->
            val isYt = v.site.equals("YouTube", ignoreCase = true) ||
                v.url?.contains("youtube.com", ignoreCase = true) == true ||
                v.url?.contains("youtu.be", ignoreCase = true) == true
            val key = if (isYt) (v.key ?: extractYouTubeKey(v.url)) else null
            if (!key.isNullOrBlank()) {
                add(
                    RelatedVideoItem(
                        title = v.name ?: (v.type ?: "Video"),
                        type = v.type ?: "Trailer",
                        youtubeKey = key,
                        thumbnailUrl = "https://img.youtube.com/vi/$key/hqdefault.jpg"
                    )
                )
            }
        }
        if (isEmpty()) {
            addAll(jfRemoteTrailers)
        }
    }.distinctBy { it.localTrailerItemId ?: it.youtubeKey ?: it.title }

    private fun pickBestYouTubeTrailer(videos: List<SeerrRelatedVideoDto>): String? {
        val ytVideos = videos.filter {
            it.site.equals("YouTube", ignoreCase = true) ||
                it.url?.contains("youtube.com", ignoreCase = true) == true ||
                it.url?.contains("youtu.be", ignoreCase = true) == true
        }
        val preferred = ytVideos.firstOrNull { it.type.equals("Trailer", ignoreCase = true) }
            ?: ytVideos.firstOrNull { it.type.equals("Teaser", ignoreCase = true) }
            ?: ytVideos.firstOrNull()
        return preferred?.key ?: extractYouTubeKey(preferred?.url)
    }

    private fun extractYouTubeKey(url: String?): String? =
        YouTubeUrlParser.extractVideoKey(url)

    private companion object {
        private val TMDB_GENRE_NAMES = mapOf(
            12 to "Adventure",
            14 to "Fantasy",
            16 to "Animation",
            18 to "Drama",
            27 to "Horror",
            28 to "Action",
            35 to "Comedy",
            36 to "History",
            37 to "Western",
            53 to "Thriller",
            80 to "Crime",
            99 to "Documentary",
            878 to "Sci-Fi",
            9648 to "Mystery",
            10402 to "Music",
            10749 to "Romance",
            10751 to "Family",
            10752 to "War",
            10759 to "Action & Adventure",
            10762 to "Kids",
            10763 to "News",
            10764 to "Reality",
            10765 to "Sci-Fi & Fantasy",
            10766 to "Soap",
            10767 to "Talk",
            10768 to "War & Politics"
        )
    }
}
