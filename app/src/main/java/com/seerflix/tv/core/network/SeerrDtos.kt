package com.seerflix.tv.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SeerrStatusDto(
    val version: String? = null,
    val commitTag: String? = null
)

@Serializable
data class SeerrUserDto(
    val id: Int,
    val username: String? = null,
    val displayName: String? = null,
    val jellyfinUsername: String? = null,
    val permissions: Long = 0L
)

@Serializable
data class SeerrUserListItemDto(
    val id: Int,
    val jellyfinUserId: String? = null,
    val jellyfinUsername: String? = null
)

@Serializable
data class SeerrUserListResponseDto(
    val results: List<SeerrUserListItemDto> = emptyList()
)

@Serializable
data class SeerrJellyfinLoginRequest(
    val username: String,
    val password: String,
    val hostname: String? = null
)

@Serializable
data class SeerrQuickConnectInitiateResponse(
    val code: String,
    val secret: String
)

@Serializable
data class SeerrQuickConnectCheckResponse(
    val authenticated: Boolean = false
)

@Serializable
data class SeerrQuickConnectAuthRequest(
    val secret: String
)

@Serializable
data class SeerrDiscoverPageDto(
    val page: Int = 1,
    val totalPages: Int = 1,
    val totalResults: Int = 0,
    val results: List<SeerrMediaResultDto> = emptyList()
)

@Serializable
data class SeerrKeywordDto(
    val id: Int,
    val name: String = ""
)

@Serializable
data class SeerrKeywordSearchResponseDto(
    val page: Int = 1,
    val totalPages: Int = 1,
    val totalResults: Int = 0,
    val results: List<SeerrKeywordDto> = emptyList()
)

@Serializable
data class SeerrMediaResultDto(
    val id: Int,
    val mediaType: String? = null,
    val title: String? = null,
    val name: String? = null,
    val originalTitle: String? = null,
    val originalName: String? = null,
    val overview: String? = null,
    val releaseDate: String? = null,
    val firstAirDate: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val profilePath: String? = null,
    val knownForDepartment: String? = null,
    val knownFor: List<SeerrMediaResultDto> = emptyList(),
    val voteAverage: Double? = null,
    val popularity: Double? = null,
    val genreIds: List<Int> = emptyList(),
    val adult: Boolean = false,
    val mediaInfo: SeerrMediaInfoDto? = null
)

@Serializable
data class SeerrPersonDetailsDto(
    val id: Int,
    val name: String = "",
    val biography: String? = null,
    val profilePath: String? = null,
    val knownForDepartment: String? = null
)

@Serializable
data class SeerrPersonCreditsDto(
    val id: Int? = null,
    val cast: List<SeerrMediaResultDto> = emptyList(),
    val crew: List<SeerrMediaResultDto> = emptyList()
)

@Serializable
data class SeerrMediaInfoDto(
    val id: Int? = null,
    val mediaType: String? = null,
    val tmdbId: Int? = null,
    val tvdbId: Int? = null,
    val imdbId: String? = null,
    val status: Int? = null,
    val status4k: Int? = null,
    val jellyfinMediaId: String? = null,
    val jellyfinMediaId4k: String? = null,
    val requests: List<SeerrRequestSummaryDto> = emptyList(),
    val downloadStatus: List<SeerrDownloadStatusDto> = emptyList(),
    val downloadStatus4k: List<SeerrDownloadStatusDto> = emptyList(),
    val seasons: List<SeerrSeasonStatusDto> = emptyList()
)

@Serializable
data class SeerrSeasonStatusDto(
    val seasonNumber: Int,
    val status: Int? = null,
    val status4k: Int? = null
)

@Serializable
data class SeerrDownloadStatusDto(
    val title: String? = null,
    val status: String? = null,
    val size: Long = 0L,
    val sizeLeft: Long = 0L,
    val estimatedCompletionTime: String? = null,
    val timeLeft: String? = null,
    val externalId: Int? = null
)

@Serializable
data class SeerrRequestSummaryDto(
    val id: Int,
    val status: Int,
    val is4k: Boolean = false,
    val createdAt: String? = null,
    val requestedBy: SeerrUserDto? = null,
    val media: SeerrMediaInfoDto? = null,
    val seasons: List<SeerrRequestedSeasonDto> = emptyList()
)

@Serializable
data class SeerrRequestedSeasonDto(
    val seasonNumber: Int,
    val status: Int? = null
)

@Serializable
data class SeerrGenreDto(
    val id: Int,
    val name: String = ""
)

@Serializable
data class SeerrRelatedVideoDto(
    val url: String? = null,
    val key: String? = null,
    val name: String? = null,
    val size: Int? = null,
    val type: String? = null,
    val site: String? = null
)

@Serializable
data class SeerrCastDto(
    val id: Int? = null,
    val name: String = "",
    val character: String? = null,
    val profilePath: String? = null
)

@Serializable
data class SeerrCreditsDto(
    val cast: List<SeerrCastDto> = emptyList()
)

@Serializable
data class SeerrExternalIdsDto(
    val imdbId: String? = null,
    val tvdbId: Int? = null
)

@Serializable
data class SeerrSeasonDetailDto(
    val id: Int? = null,
    val seasonNumber: Int,
    val name: String? = null,
    val overview: String? = null,
    val episodeCount: Int? = null,
    val posterPath: String? = null,
    val episodes: List<SeerrEpisodeDto> = emptyList()
)

@Serializable
data class SeerrEpisodeDto(
    val id: Int? = null,
    val episodeNumber: Int,
    val seasonNumber: Int,
    val name: String? = null,
    val overview: String? = null,
    val stillPath: String? = null,
    val airDate: String? = null
)

@Serializable
data class SeerrBelongsToCollectionDto(
    val id: Int,
    val name: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null
)

@Serializable
data class SeerrCollectionDetailsDto(
    val id: Int,
    val name: String = "",
    val overview: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val parts: List<SeerrMediaResultDto> = emptyList()
)

@Serializable
data class SeerrMovieDetailsDto(
    val id: Int,
    val title: String = "",
    val overview: String? = null,
    val tagline: String? = null,
    val releaseDate: String? = null,
    val runtime: Int? = null,
    val voteAverage: Double? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val adult: Boolean = false,
    val genres: List<SeerrGenreDto> = emptyList(),
    val credits: SeerrCreditsDto? = null,
    val relatedVideos: List<SeerrRelatedVideoDto> = emptyList(),
    val externalIds: SeerrExternalIdsDto? = null,
    val mediaInfo: SeerrMediaInfoDto? = null,
    val collection: SeerrBelongsToCollectionDto? = null,
    val belongsToCollection: SeerrBelongsToCollectionDto? = null,
    val releases: SeerrReleasesDto? = null
) {
    val resolvedCollection: SeerrBelongsToCollectionDto?
        get() = collection ?: belongsToCollection

    /** First non-blank theatrical/home certification (e.g. "PG-13"), preferring [country]. */
    fun certification(country: String = "US"): String? {
        val byCountry = releases?.results.orEmpty()
        val ordered = byCountry.filter { it.countryCode.equals(country, ignoreCase = true) } +
            byCountry.filterNot { it.countryCode.equals(country, ignoreCase = true) }
        return ordered.asSequence()
            .flatMap { it.releaseDates.asSequence() }
            .mapNotNull { it.certification?.trim()?.takeIf { c -> c.isNotEmpty() } }
            .firstOrNull()
    }
}

@Serializable
data class SeerrReleasesDto(
    val results: List<SeerrReleaseCountryDto> = emptyList()
)

@Serializable
data class SeerrReleaseCountryDto(
    @SerialName("iso_3166_1") val countryCode: String? = null,
    @SerialName("release_dates") val releaseDates: List<SeerrReleaseDateDto> = emptyList()
)

@Serializable
data class SeerrReleaseDateDto(
    val certification: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    /** TMDB release type: 1=Premiere, 2=Theatrical(limited), 3=Theatrical, 4=Digital, 5=Physical, 6=TV. */
    val type: Int? = null
)

@Serializable
data class SeerrContentRatingsDto(
    val results: List<SeerrContentRatingDto> = emptyList()
)

@Serializable
data class SeerrContentRatingDto(
    @SerialName("iso_3166_1") val countryCode: String? = null,
    val rating: String? = null
)

@Serializable
data class SeerrTvDetailsDto(
    val id: Int,
    val name: String = "",
    val overview: String? = null,
    val tagline: String? = null,
    val firstAirDate: String? = null,
    val episodeRunTime: List<Int> = emptyList(),
    val voteAverage: Double? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val genres: List<SeerrGenreDto> = emptyList(),
    val credits: SeerrCreditsDto? = null,
    val relatedVideos: List<SeerrRelatedVideoDto> = emptyList(),
    val externalIds: SeerrExternalIdsDto? = null,
    val seasons: List<SeerrSeasonDetailDto> = emptyList(),
    val mediaInfo: SeerrMediaInfoDto? = null,
    val contentRatings: SeerrContentRatingsDto? = null
) {
    /** TV content rating (e.g. "TV-14"), preferring [country]. */
    fun certification(country: String = "US"): String? {
        val all = contentRatings?.results.orEmpty()
        return (all.filter { it.countryCode.equals(country, ignoreCase = true) } + all)
            .firstNotNullOfOrNull { it.rating?.trim()?.takeIf { r -> r.isNotEmpty() } }
    }
}

@Serializable
data class SeerrCreateRequestBody(
    val mediaType: String,
    val mediaId: Int,
    val is4k: Boolean = false,
    val seasons: List<Int>? = null,
    val serverId: Int? = null,
    val profileId: Int? = null,
    val rootFolder: String? = null
)

@Serializable
data class SeerrRequestsPageDto(
    val pageInfo: SeerrPageInfoDto? = null,
    val results: List<SeerrRequestSummaryDto> = emptyList()
)

@Serializable
data class SeerrPageInfoDto(
    val pages: Int = 1,
    val page: Int = 1,
    val results: Int = 0
)

@Serializable
data class SeerrArrProfileDto(
    val id: Int,
    val name: String = ""
)

@Serializable
data class SeerrArrRootFolderDto(
    val id: Int? = null,
    val path: String = ""
)

@Serializable
data class SeerrArrServerDto(
    val id: Int,
    val name: String? = null,
    val is4k: Boolean = false,
    val isDefault: Boolean = false,
    val activeProfileId: Int? = null,
    val activeDirectory: String? = null,
    val profiles: List<SeerrArrProfileDto> = emptyList(),
    val rootFolders: List<SeerrArrRootFolderDto> = emptyList()
)

@Serializable
data class SeerrArrServerDetailsResponseDto(
    val server: SeerrArrServerDto? = null,
    val profiles: List<SeerrArrProfileDto> = emptyList(),
    val rootFolders: List<SeerrArrRootFolderDto> = emptyList()
)

@Serializable
data class SeerrCreateIssueBody(
    val issueType: Int,
    val message: String,
    val mediaId: Int
)

@Serializable
data class SeerrIssueCommentDto(
    val id: Int = 0,
    val message: String = "",
    val createdAt: String? = null,
    val user: SeerrUserDto? = null
)

@Serializable
data class SeerrIssueDto(
    val id: Int,
    val issueType: Int = 4,
    /** Seerr: 1 = Open, 2 = Resolved. */
    val status: Int = 1,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val createdBy: SeerrUserDto? = null,
    val media: SeerrMediaInfoDto? = null,
    val comments: List<SeerrIssueCommentDto> = emptyList()
)

@Serializable
data class SeerrIssuesPageDto(
    val pageInfo: SeerrPageInfoDto? = null,
    val results: List<SeerrIssueDto> = emptyList()
)
