package com.seerflix.tv.core.data

import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.ArrQualityProfile
import com.seerflix.tv.core.model.ArrServerOption
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaRequestSummary
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.SeerrIssueSummary
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrCreateIssueBody
import com.seerflix.tv.core.network.SeerrCreateRequestBody
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import java.time.LocalDate

/** Owns Seerr request/issue actions, ARR configuration, and request-title caching. */
internal class SeerrRequestRepository(
    private val seerrApi: SeerrApi,
    private val prefs: SessionPreferences,
    private val invalidateDetailsCache: () -> Unit
) {
    private val isSeerrEnabled get() = prefs.isSeerrConfigured
    private val metaLang get() = prefs.cachedMetadataLanguage.ifBlank { "en" }
    private val strings get() = stringsForLanguage(prefs.cachedUiLanguage.ifBlank { "en" })

    private fun formatHttpError(err: Throwable, fallback: String): String =
        UnifiedCatalogRepository.formatHttpError(err, fallback, strings)

    private data class CapabilityCacheEntry(
        val has4k: Boolean,
        val checkedAtMs: Long,
        val serverKey: String
    )

    @Volatile private var cachedMovie4k: CapabilityCacheEntry? = null

    @Volatile private var cachedTv4k: CapabilityCacheEntry? = null

    private fun seerrServerKey(): String = "${prefs.cachedSeerrLocalUrl}|${prefs.cachedSeerrUrl}"

    suspend fun has4kServerConfigured(mediaType: MediaType): Boolean = runCatchingCancellable {
        if (!isSeerrEnabled) return@runCatchingCancellable false
        val now = System.currentTimeMillis()
        val serverKey = seerrServerKey()
        val cached = if (mediaType == MediaType.MOVIE) cachedMovie4k else cachedTv4k
        if (cached != null && cached.serverKey == serverKey && now - cached.checkedAtMs < CAPABILITY_CACHE_TTL_MS) {
            return@runCatchingCancellable cached.has4k
        }
        val servers = if (mediaType == MediaType.MOVIE) {
            seerrApi.getRadarrServers()
        } else {
            seerrApi.getSonarrServers()
        }
        val has4k = servers.any { it.is4k }
        val entry = CapabilityCacheEntry(has4k = has4k, checkedAtMs = now, serverKey = serverKey)
        if (mediaType == MediaType.MOVIE) {
            cachedMovie4k = entry
        } else {
            cachedTv4k = entry
        }
        has4k
    }.getOrDefault(false)

    suspend fun loadArrServers(mediaType: MediaType): List<ArrServerOption> = coroutineScope {
        if (!isSeerrEnabled) return@coroutineScope emptyList()
        val servers = runCatchingCancellable {
            if (mediaType == MediaType.MOVIE) seerrApi.getRadarrServers() else seerrApi.getSonarrServers()
        }.getOrDefault(emptyList())

        servers.map { srv ->
            async {
                val detail = runCatchingCancellable {
                    if (mediaType == MediaType.MOVIE) {
                        seerrApi.getRadarrServerDetails(srv.id)
                    } else {
                        seerrApi.getSonarrServerDetails(srv.id)
                    }
                }.getOrNull()
                val profiles = (detail?.profiles?.takeIf { it.isNotEmpty() } ?: srv.profiles)
                    .map { ArrQualityProfile(id = it.id, name = it.name.ifBlank { "Profile ${it.id}" }) }
                val roots = (detail?.rootFolders?.takeIf { it.isNotEmpty() } ?: srv.rootFolders)
                    .mapNotNull { it.path.takeIf { p -> p.isNotBlank() } }
                    .ifEmpty { listOfNotNull(srv.activeDirectory?.takeIf { it.isNotBlank() }) }
                ArrServerOption(
                    id = srv.id,
                    name = srv.name ?: if (srv.is4k) "4K Server" else "HD Server",
                    is4k = srv.is4k,
                    isDefault = srv.isDefault,
                    profiles = profiles,
                    rootFolders = roots,
                    defaultProfileId = detail?.server?.activeProfileId ?: srv.activeProfileId,
                    defaultRootFolder = (detail?.server?.activeDirectory ?: srv.activeDirectory)
                        ?.takeIf { it.isNotBlank() }
                )
            }
        }.map { it.await() }
    }

    suspend fun submitRequest(
        tmdbId: Int,
        mediaType: MediaType,
        is4k: Boolean,
        seasons: List<Int>? = null,
        serverId: Int? = null,
        profileId: Int? = null,
        rootFolder: String? = null
    ): Result<Unit> = runCatchingCancellable {
        check(isSeerrEnabled) { "Seerr is not configured (Jellyfin-Only Mode)" }
        invalidateDetailsCache()
        val resolvedSeasons = if (mediaType == MediaType.SERIES) {
            // A failed lookup fails the request: silently asking for season 1 only looked like success.
            seasons?.takeIf { it.isNotEmpty() } ?: seerrApi.getTvDetails(tmdbId, language = metaLang).seasons
                .map { it.seasonNumber }
                .filter { it > 0 }
                .ifEmpty { listOf(1) }
        } else {
            null
        }

        seerrApi.createRequest(
            SeerrCreateRequestBody(
                mediaType = if (mediaType == MediaType.MOVIE) "movie" else "tv",
                mediaId = tmdbId,
                is4k = is4k,
                seasons = resolvedSeasons,
                serverId = serverId,
                profileId = profileId,
                rootFolder = rootFolder
            )
        )
        Unit
    }.recoverCatching { throw IllegalStateException(formatHttpError(it, "Request failed"), it) }

    suspend fun approveRequest(requestId: Int): Result<Unit> = runCatchingCancellable {
        check(isSeerrEnabled) { "Seerr is not configured" }
        seerrApi.approveRequest(requestId)
        invalidateDetailsCache()
    }.recoverCatching { throw IllegalStateException(formatHttpError(it, "Approve failed"), it) }

    suspend fun declineRequest(requestId: Int): Result<Unit> = runCatchingCancellable {
        check(isSeerrEnabled) { "Seerr is not configured" }
        seerrApi.declineRequest(requestId)
        invalidateDetailsCache()
    }.recoverCatching { throw IllegalStateException(formatHttpError(it, "Decline failed"), it) }

    suspend fun cancelRequest(requestId: Int): Result<Unit> = runCatchingCancellable {
        check(isSeerrEnabled) { "Seerr is not configured" }
        seerrApi.deleteRequest(requestId)
        invalidateDetailsCache()
    }.recoverCatching { throw IllegalStateException(formatHttpError(it, "Cancel failed"), it) }

    suspend fun reportIssue(
        tmdbId: Int,
        mediaType: MediaType,
        issueType: SeerrIssueType,
        message: String
    ): Result<Unit> = runCatchingCancellable {
        check(isSeerrEnabled) { "Seerr is not configured" }
        val seerrMediaId = if (mediaType == MediaType.MOVIE) {
            seerrApi.getMovieDetails(tmdbId, language = metaLang).mediaInfo?.id
        } else {
            seerrApi.getTvDetails(tmdbId, language = metaLang).mediaInfo?.id
        } ?: error("This item does not have an active Seerr media record yet")

        seerrApi.createIssue(
            SeerrCreateIssueBody(
                issueType = issueType.code,
                message = message.trim().ifBlank { issueType.label },
                mediaId = seerrMediaId
            )
        )
    }.recoverCatching { throw IllegalStateException(formatHttpError(it, "Failed to report issue"), it) }

    /**
     * Number of requests that are pending/processing or downloading (Home's nav badge). Same rule as
     * counting [loadRequestsHub] results, but from the single requests page: the request's `media`
     * already carries status + downloadStatus, so the per-request title/poster detail lookups
     * (up to 50 extra Seerr calls) are skipped.
     */
    suspend fun loadActiveDownloadCount(): Int {
        if (!isSeerrEnabled) return 0
        val page = runCatchingCancellable {
            seerrApi.getRequests(take = 50, skip = 0, filter = "all", sort = "added")
        }.getOrNull() ?: return 0
        return page.results.count { req ->
            if (req.status == 3) return@count false
            val downloads = if (req.is4k) req.media?.downloadStatus4k else req.media?.downloadStatus
            DownloadProgressParser.parse(downloads.orEmpty(), is4k = req.is4k) != null ||
                AvailabilityTier.fromSeerrCode(
                    if (req.is4k) req.media?.status4k else req.media?.status
                ).isRequestedOrDownloading
        }
    }

    private data class RequestTitleInfo(
        val title: String,
        val posterPath: String?,
        val backdropPath: String?,
        val releaseDate: String?,
        val homeReleaseDate: String?,
        val isUnreleased: Boolean,
        val isTheatricalOnly: Boolean,
        val atMs: Long
    )

    /**
     * Title / artwork per requested title. The Requests screen polls every 15 s; without this each
     * poll made one Seerr details call per request (~50) on top of the list.
     */
    private val requestTitleCache = java.util.concurrent.ConcurrentHashMap<String, RequestTitleInfo>()

    private fun putRequestTitleCache(key: String, value: RequestTitleInfo) {
        if (requestTitleCache.size >= 500) {
            val now = System.currentTimeMillis()
            requestTitleCache.entries.removeIf { now - it.value.atMs >= REQUEST_TITLE_TTL_MS }
            if (requestTitleCache.size >= 500) {
                val oldestKey = requestTitleCache.entries.minByOrNull { it.value.atMs }?.key
                if (oldestKey != null) requestTitleCache.remove(oldestKey)
            }
        }
        requestTitleCache[key] = value
    }

    /** A request's media status only, from the single requests page (no per-title lookups). */
    data class RequestStatus(val requestId: Int, val mediaStatus: AvailabilityTier)

    /**
     * The status of the latest requests with one Seerr call. The background "request is ready"
     * check uses this first and only loads titles / posters (and the library index) for the few
     * requests that actually became available.
     */
    suspend fun loadRequestStatuses(): Result<List<RequestStatus>> = runCatchingCancellable {
        if (!isSeerrEnabled) return@runCatchingCancellable emptyList()
        seerrApi.getRequests(take = 50, skip = 0, filter = "all", sort = "added").results.map { req ->
            RequestStatus(
                requestId = req.id,
                mediaStatus = AvailabilityTier.fromSeerrCode(if (req.is4k) req.media?.status4k else req.media?.status)
            )
        }
    }

    /** [onlyRequestIds]: look up titles / posters for just these requests (null = all). */
    suspend fun loadRequestsHub(
        onlyRequestIds: Set<Int>? = null,
        take: Int = 50,
        skip: Int = 0
    ): Result<List<MediaRequestSummary>> = runCatchingCancellable {
        if (!isSeerrEnabled) return@runCatchingCancellable emptyList()
        val page = seerrApi.getRequests(take = take, skip = skip, filter = "all", sort = "added")
        val wanted = if (onlyRequestIds == null) page.results else page.results.filter { it.id in onlyRequestIds }
        val today = LocalDate.now()
        val detailPermits = kotlinx.coroutines.sync.Semaphore(8)
        coroutineScope {
            wanted.map { req ->
                async {
                    val tmdbId = req.media?.tmdbId ?: 0
                    val isMovie = when (req.media?.mediaType?.lowercase()) {
                        "movie" -> true
                        "tv" -> false
                        else -> req.seasons.isEmpty() && (req.media?.tvdbId == null)
                    }
                    val type = if (isMovie) MediaType.MOVIE else MediaType.SERIES
                    var title = "#${req.id}"
                    var posterPath: String? = null
                    var backdropPath: String? = null
                    var releaseDate: String? = null
                    var homeReleaseDate: String? = null
                    var isUnreleased = false
                    var isTheatricalOnly = false
                    var downloadProgress = if (req.is4k) {
                        DownloadProgressParser.parse(req.media?.downloadStatus4k.orEmpty(), is4k = true)
                    } else {
                        DownloadProgressParser.parse(req.media?.downloadStatus.orEmpty(), is4k = false)
                    }

                    val processing = AvailabilityTier.fromSeerrCode(
                        if (req.is4k) req.media?.status4k else req.media?.status
                    ) == AvailabilityTier.PROCESSING
                    val cacheKey = "${type.name}_${tmdbId}_$metaLang"
                    val cached = requestTitleCache[cacheKey]
                        ?.takeIf { System.currentTimeMillis() - it.atMs < REQUEST_TITLE_TTL_MS }
                    if (cached != null) {
                        title = cached.title
                        posterPath = cached.posterPath
                        backdropPath = cached.backdropPath
                        releaseDate = cached.releaseDate
                        homeReleaseDate = cached.homeReleaseDate
                        isUnreleased = cached.isUnreleased
                        isTheatricalOnly = cached.isTheatricalOnly
                    }
                    // Details are still fetched for a download in progress whose request carries no
                    // download status (they hold it in mediaInfo). Bounded to 8 concurrent lookups
                    // so a 50-item cold page does not flood Seerr.
                    if (tmdbId > 0 && (cached == null || (processing && downloadProgress == null))) {
                        detailPermits.withPermit {
                            if (type == MediaType.MOVIE) {
                                runCatchingCancellable {
                                    seerrApi.getMovieDetails(
                                        tmdbId,
                                        language = metaLang
                                    )
                                }.getOrNull()?.let { m ->
                                    title = m.title
                                    posterPath = m.posterPath
                                    backdropPath = m.backdropPath
                                    releaseDate = m.releaseDate?.takeIf { it.isNotBlank() }
                                    val homeRelease = MovieReleaseClassifier.homeReleaseDate(m)
                                    homeReleaseDate = homeRelease?.date?.toString()
                                    isUnreleased = UpcomingDateFormatter.isFutureDate(m.releaseDate, today)
                                    isTheatricalOnly = !isUnreleased &&
                                        !MovieReleaseClassifier.isAvailableAtHome(m, today)
                                    if (downloadProgress == null) {
                                        val list = if (req.is4k) {
                                            m.mediaInfo?.downloadStatus4k
                                        } else {
                                            m.mediaInfo?.downloadStatus
                                        }
                                        downloadProgress = DownloadProgressParser.parse(list.orEmpty(), req.is4k)
                                    }
                                }
                            } else {
                                runCatchingCancellable {
                                    seerrApi.getTvDetails(
                                        tmdbId,
                                        language = metaLang
                                    )
                                }.getOrNull()?.let { tv ->
                                    title = tv.name
                                    posterPath = tv.posterPath
                                    backdropPath = tv.backdropPath
                                    releaseDate = tv.firstAirDate?.takeIf { it.isNotBlank() }
                                    isUnreleased = UpcomingDateFormatter.isFutureDate(tv.firstAirDate, today)
                                    isTheatricalOnly = false
                                    if (downloadProgress == null) {
                                        val list = if (req.is4k) {
                                            tv.mediaInfo?.downloadStatus4k
                                        } else {
                                            tv.mediaInfo?.downloadStatus
                                        }
                                        downloadProgress = DownloadProgressParser.parse(list.orEmpty(), req.is4k)
                                    }
                                }
                            }
                            if (title != "#${req.id}") {
                                putRequestTitleCache(
                                    cacheKey,
                                    RequestTitleInfo(
                                        title = title,
                                        posterPath = posterPath,
                                        backdropPath = backdropPath,
                                        releaseDate = releaseDate,
                                        homeReleaseDate = homeReleaseDate,
                                        isUnreleased = isUnreleased,
                                        isTheatricalOnly = isTheatricalOnly,
                                        atMs = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }

                    val mediaStatus = AvailabilityTier.fromSeerrCode(
                        if (req.is4k) req.media?.status4k else req.media?.status
                    )

                    MediaRequestSummary(
                        requestId = req.id,
                        tmdbId = tmdbId,
                        mediaType = type,
                        title = title,
                        posterUrl = MediaImageUrls.tmdbPoster(posterPath),
                        backdropUrl = MediaImageUrls.tmdbBackdrop(backdropPath),
                        is4k = req.is4k,
                        requestStatus = req.status,
                        mediaStatus = mediaStatus,
                        requestedBy = req.requestedBy?.displayName
                            ?: req.requestedBy?.jellyfinUsername
                            ?: req.requestedBy?.username
                            ?: strings.homeProfileFallback,
                        createdAt = req.createdAt.orEmpty(),
                        downloadProgress = downloadProgress,
                        requestedByJellyfinUsername = req.requestedBy?.jellyfinUsername,
                        releaseDate = releaseDate,
                        homeReleaseDate = homeReleaseDate,
                        isUnreleased = isUnreleased,
                        isTheatricalOnly = isTheatricalOnly
                    )
                }
            }.map { it.await() }
        }
    }.recoverCatching { throw IllegalStateException(formatHttpError(it, strings.requestsLoadFailed), it) }

    suspend fun loadSeerrIssues(
        take: Int =
            50,
        skip: Int = 0
    ): Result<List<SeerrIssueSummary>> = runCatchingCancellable {
        if (!isSeerrEnabled) return@runCatchingCancellable emptyList()
        val page = seerrApi.getIssues(take = take, skip = skip, filter = "all", sort = "added")
        val today = LocalDate.now()
        val detailPermits = kotlinx.coroutines.sync.Semaphore(8)
        coroutineScope {
            page.results.map { issue ->
                async {
                    val tmdbId = issue.media?.tmdbId ?: 0
                    val isMovie = when (issue.media?.mediaType?.lowercase()) {
                        "movie" -> true
                        "tv" -> false
                        else -> issue.media?.tvdbId == null
                    }
                    val type = if (isMovie) MediaType.MOVIE else MediaType.SERIES
                    var title = "#${issue.id}"
                    var posterPath: String? = null
                    var backdropPath: String? = null
                    val cacheKey = "${type.name}_${tmdbId}_$metaLang"
                    val cached = requestTitleCache[cacheKey]
                        ?.takeIf { System.currentTimeMillis() - it.atMs < REQUEST_TITLE_TTL_MS }
                    if (cached != null) {
                        title = cached.title
                        posterPath = cached.posterPath
                        backdropPath = cached.backdropPath
                    } else if (tmdbId > 0) {
                        detailPermits.withPermit {
                            val fetched = fetchTitleInfoForIssue(type, tmdbId, today)
                            if (fetched != null) {
                                title = fetched.title
                                posterPath = fetched.posterPath
                                backdropPath = fetched.backdropPath
                                putRequestTitleCache(cacheKey, fetched)
                            }
                        }
                    }
                    SeerrIssueSummary(
                        issueId = issue.id,
                        tmdbId = tmdbId,
                        mediaType = type,
                        title = title,
                        posterUrl = MediaImageUrls.tmdbPoster(posterPath),
                        backdropUrl = MediaImageUrls.tmdbBackdrop(backdropPath),
                        issueType = SeerrIssueType.fromCode(issue.issueType),
                        isResolved = issue.status == 2,
                        message = issue.comments.firstOrNull()?.message?.takeIf { it.isNotBlank() }
                            ?: SeerrIssueType.fromCode(issue.issueType).label,
                        reportedBy = issue.createdBy?.displayName
                            ?: issue.createdBy?.jellyfinUsername
                            ?: issue.createdBy?.username
                            ?: strings.homeProfileFallback,
                        reportedByJellyfinUsername = issue.createdBy?.jellyfinUsername,
                        createdAt = issue.createdAt.orEmpty()
                    )
                }
            }.map { it.await() }
        }
    }.recoverCatching { throw IllegalStateException(formatHttpError(it, strings.requestsLoadFailed), it) }

    private suspend fun fetchTitleInfoForIssue(
        type: MediaType,
        tmdbId: Int,
        today: LocalDate
    ): RequestTitleInfo? = if (type == MediaType.MOVIE) {
        runCatchingCancellable { seerrApi.getMovieDetails(tmdbId, language = metaLang) }.getOrNull()?.let { m ->
            val isUnreleased = UpcomingDateFormatter.isFutureDate(m.releaseDate, today)
            RequestTitleInfo(
                title = m.title,
                posterPath = m.posterPath,
                backdropPath = m.backdropPath,
                releaseDate = m.releaseDate?.takeIf { it.isNotBlank() },
                homeReleaseDate = MovieReleaseClassifier.homeReleaseDate(m)?.date?.toString(),
                isUnreleased = isUnreleased,
                isTheatricalOnly = !isUnreleased && !MovieReleaseClassifier.isAvailableAtHome(m, today),
                atMs = System.currentTimeMillis()
            )
        }
    } else {
        runCatchingCancellable { seerrApi.getTvDetails(tmdbId, language = metaLang) }.getOrNull()?.let { tv ->
            RequestTitleInfo(
                title = tv.name,
                posterPath = tv.posterPath,
                backdropPath = tv.backdropPath,
                releaseDate = tv.firstAirDate?.takeIf { it.isNotBlank() },
                homeReleaseDate = null,
                isUnreleased = UpcomingDateFormatter.isFutureDate(tv.firstAirDate, today),
                isTheatricalOnly = false,
                atMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun resolveSeerrIssue(issueId: Int): Result<Unit> = runCatchingCancellable {
        check(isSeerrEnabled) { "Seerr is not configured" }
        seerrApi.resolveIssue(issueId)
        Unit
    }.recoverCatching { throw IllegalStateException(formatHttpError(it, "Resolve issue failed"), it) }

    suspend fun reopenSeerrIssue(issueId: Int): Result<Unit> = runCatchingCancellable {
        check(isSeerrEnabled) { "Seerr is not configured" }
        seerrApi.reopenIssue(issueId)
        Unit
    }.recoverCatching { throw IllegalStateException(formatHttpError(it, "Reopen issue failed"), it) }

    private companion object {
        private const val CAPABILITY_CACHE_TTL_MS = 300_000L
        private const val REQUEST_TITLE_TTL_MS = 6L * 60 * 60 * 1000
    }
}
