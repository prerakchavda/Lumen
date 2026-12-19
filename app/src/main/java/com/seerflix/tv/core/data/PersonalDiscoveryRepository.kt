package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.ServerScopedId
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinPersonDto
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

private const val LIBRARY_ROWS_OVERVIEW_LIMIT = 90
private const val SEEDS_TO_EXPAND = 6
private const val MAX_BECAUSE_ROWS = 3
private const val MIN_DISCOVERY_ROW_ITEMS = 5
private const val MIN_PERSON_ROW_ITEMS = 4
private const val MAX_HOUSEHOLD_USERS = 12
private const val PERSON_SEED_LIMIT = 10
private const val TOP_PICKS_RANK_LIMIT = 30
private const val SEED_RECS_TTL_MS = 30L * 60 * 1000

internal class PersonalDiscovery(
    val seeds: List<DiscoveryEngine.Seed>,
    val affinity: Map<String, Double>,
    val perSeed: List<Pair<DiscoveryEngine.Seed, List<UnifiedMediaItem>>>,
    val topPicks: List<UnifiedMediaItem>,
    val historyIds: Set<String>
)

internal data class RecommendationLookup(
    val userId: String,
    val tmdbId: Int?,
    val jellyfinId: String?,
    val mediaType: MediaType,
    val activeProfile: UserProfile?
)

internal data class PersonCreditsLookup(
    val userId: String,
    val jellyfinPersonId: String,
    val personName: String,
    val activeProfile: UserProfile?
)

internal data class PersonalDiscoveryRequest(
    val userId: String,
    val watchingRaw: List<JellyfinItemDto>,
    val playedRaw: List<JellyfinItemDto>,
    val favorites: List<UnifiedMediaItem>,
    val taste: TasteData,
    val activeProfile: UserProfile?
)

internal data class LibraryDiscoveryRequest(
    val userId: String,
    val filterType: MediaType?,
    val affinity: Map<String, Double>,
    val today: LocalDate,
    val taste: TasteData
)

internal class PersonalDiscoveryRepository(
    private val bridge: CatalogLibraryBridge,
    private val charts: CatalogDiscoveryChartsRepository,
    private val traktAccount: TraktAccount?,
    private val loadRecommendations: suspend (RecommendationLookup) -> List<UnifiedMediaItem>,
    private val loadPersonCredits: suspend (PersonCreditsLookup) -> List<UnifiedMediaItem>
) {
    private val seedRecsCache = ConcurrentHashMap<String, Pair<Long, List<UnifiedMediaItem>>>()

    suspend fun buildPersonalDiscovery(request: PersonalDiscoveryRequest): PersonalDiscovery = coroutineScope {
        val watching = historyTitles(request.watchingRaw)
        val played = historyTitles(request.playedRaw)
        val seeds = DiscoveryEngine.buildSeeds(watching, played, request.favorites, request.taste)
        val affinity = DiscoveryEngine.genreAffinity(seeds, request.taste)
        val perSeed = seeds.take(SEEDS_TO_EXPAND).map { seed ->
            async {
                val type = DiscoveryEngine.titleType(seed.item.mediaType)
                val tmdb = seed.item.tmdbId
                    ?: seed.item.jellyfinId?.let {
                        if (type == MediaType.SERIES) bridge.library.seriesTmdbIdFor(it) else null
                    }
                val cacheKey = "${request.userId}|$type|${tmdb ?: seed.item.jellyfinId}" +
                    "|${bridge.metaLang}|${request.activeProfile?.effectiveRatingLimit}"
                val now = System.currentTimeMillis()
                val cached = seedRecsCache[cacheKey]?.takeIf { now - it.first in 0 until SEED_RECS_TTL_MS }?.second
                val recs = cached ?: runCatchingCancellable {
                    loadRecommendations(
                        RecommendationLookup(
                            userId = request.userId,
                            tmdbId = tmdb,
                            jellyfinId = seed.item.jellyfinId,
                            mediaType = type,
                            activeProfile = request.activeProfile
                        )
                    )
                }.getOrNull()?.also { if (it.isNotEmpty()) seedRecsCache[cacheKey] = now to it }.orEmpty()
                seed to recs.map(::refreshFromIndex)
            }
        }.awaitAll()
        val historyIds = (watching + played).map { DiscoveryEngine.identity(it) }.toSet()
        val topPicks = DiscoveryEngine.rankRecommendations(
            perSeed = perSeed,
            affinity = affinity,
            taste = request.taste,
            exclude = historyIds,
            limit = TOP_PICKS_RANK_LIMIT
        )
        PersonalDiscovery(seeds, affinity, perSeed, topPicks, historyIds)
    }

    fun becauseYouWatchedRows(
        discovery: PersonalDiscovery,
        taste: TasteData,
        filterType: MediaType?,
        availabilityFilter: AvailabilityFilter
    ): List<CatalogRow> {
        val seedIds = discovery.seeds.map { DiscoveryEngine.identity(it.item) }.toSet()
        return discovery.perSeed.asSequence()
            .mapNotNull { (seed, recs) ->
                val items = recs.filter { rec ->
                    (filterType == null || rec.mediaType == filterType) &&
                        availabilityFilter.matches(rec) &&
                        !rec.isWatched &&
                        DiscoveryEngine.identity(rec) !in seedIds &&
                        DiscoveryEngine.identity(rec) !in discovery.historyIds &&
                        !taste.isNotInterested(rec) &&
                        taste.ratingFor(rec) != TasteRating.DISLIKE
                }
                if (items.size < MIN_DISCOVERY_ROW_ITEMS) null else seed to items
            }
            .take(MAX_BECAUSE_ROWS)
            .mapIndexed { idx, (seed, items) ->
                val prefix = when (seed.reason) {
                    DiscoveryEngine.SeedReason.LOVED, DiscoveryEngine.SeedReason.LIKED ->
                        UnifiedCatalogRepository.BECAUSE_YOU_LIKED_PREFIX
                    else -> UnifiedCatalogRepository.BECAUSE_YOU_WATCHED_PREFIX
                }
                val id = if (idx == 0) "because_you_watched" else "because_you_watched_${idx + 1}"
                CatalogRow(id, prefix + (seed.item.seriesName ?: seed.item.title), RowStyle.POSTER, items)
            }
            .toList()
    }

    suspend fun libraryDiscoveryRows(request: LibraryDiscoveryRequest): Map<String, List<UnifiedMediaItem>> {
        val index = bridge.library.allLibraryItems
        if (index.isEmpty()) return emptyMap()
        val nowMs = request.today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val raw = linkedMapOf(
            "unwatched_in_library" to DiscoveryEngine.unwatchedInLibrary(index, request.affinity, request.filterType),
            "hidden_gems" to DiscoveryEngine.hiddenGems(
                index,
                request.affinity,
                request.today.year,
                request.filterType
            ),
            "forgotten_in_library" to DiscoveryEngine.forgottenInLibrary(
                index,
                request.affinity,
                nowMs,
                request.filterType
            )
        )
        if (request.filterType == null || request.filterType == MediaType.MOVIE) {
            raw["short_tonight"] = DiscoveryEngine.shortTonight(index, request.affinity)
        }
        val union = raw.values.flatten().distinctBy { it.id }
        return if (union.isEmpty()) {
            emptyMap()
        } else {
            val withText = bridge.gateway.withOverviews(
                request.userId,
                union,
                max = union.size.coerceAtMost(LIBRARY_ROWS_OVERVIEW_LIMIT)
            ).associateBy { it.id }
            raw.mapValues { (_, dtos) ->
                dtos.map { bridge.itemMapper.mapJellyfinItem(withText[it.id] ?: it) }
                    .filterNot {
                        request.taste.isNotInterested(it) || request.taste.ratingFor(it) == TasteRating.DISLIKE
                    }
            }.filterValues { it.size >= MIN_DISCOVERY_ROW_ITEMS }
        }
    }

    suspend fun libraryGenreRows(
        userId: String,
        filterType: MediaType?,
        affinity: Map<String, Double>
    ): List<CatalogRow> {
        val index = bridge.library.allLibraryItems
        val genres = DiscoveryEngine.topLibraryGenres(index, affinity, filterType)
        if (genres.isEmpty()) return emptyList()
        val raw = genres.map { g -> g to DiscoveryEngine.libraryGenreRow(index, g, filterType) }
        val union = raw.flatMap { it.second }.distinctBy { it.id }
        val withText = bridge.gateway.withOverviews(
            userId,
            union,
            max = union.size.coerceAtMost(LIBRARY_ROWS_OVERVIEW_LIMIT)
        ).associateBy { it.id }
        return raw.mapNotNull { (genre, dtos) ->
            val items = dtos.map { bridge.itemMapper.mapJellyfinItem(withText[it.id] ?: it) }
            if (items.size < MIN_DISCOVERY_ROW_ITEMS) {
                null
            } else {
                CatalogRow(
                    id = "library_genre_" + DiscoveryEngine.normalizeGenre(genre).replace(Regex("[^a-z0-9]+"), "_"),
                    title = genre,
                    style = RowStyle.POSTER,
                    items = items
                )
            }
        }
    }

    suspend fun favoritePersonRow(
        userId: String,
        discovery: PersonalDiscovery,
        filterType: MediaType?,
        activeProfile: UserProfile?
    ): CatalogRow? = coroutineScope {
        val seeds = discovery.seeds.filter { it.item.jellyfinId != null }.take(PERSON_SEED_LIMIT)
        if (seeds.size < 2) return@coroutineScope null
        val ids = seeds.mapNotNull { it.item.jellyfinId }
        val peopleById = ids.groupBy { ServerScopedId.serverOf(it) }.map { (_, group) ->
            async {
                val session = bridge.gateway.sessionFor(group.first(), userId) ?: return@async emptyMap()
                bridge.gateway.onServer(session, ROW_EXTRA_TIMEOUT_MS) { s ->
                    s.api.getLibraryItems(
                        userId = s.userId,
                        fields = "People",
                        limit = group.size,
                        ids = group.joinToString(",") { s.raw(it) },
                        enableImages = false,
                        enableUserData = false,
                        enableTotalRecordCount = false
                    ).items.associate { dto ->
                        s.scope(dto.id) to dto.people.map { p -> p.copy(id = p.id?.let(s::scope)) }
                    }
                }.orEmpty()
            }
        }.awaitAll().fold(emptyMap<String, List<JellyfinPersonDto>>()) { a, b -> a + b }
        val pick = DiscoveryEngine.favoritePerson(
            seeds.mapNotNull { seed -> peopleById[seed.item.jellyfinId]?.let { seed.weight to it } }
        ) ?: return@coroutineScope null
        val seedIds = discovery.seeds.map { DiscoveryEngine.identity(it.item) }.toSet()
        val items = runCatchingCancellable {
            loadPersonCredits(PersonCreditsLookup(userId, pick.id, pick.name, activeProfile))
        }.getOrDefault(emptyList())
            .filter { (filterType == null || it.mediaType == filterType) && DiscoveryEngine.identity(it) !in seedIds }
            .sortedBy { it.isWatched }
            .take(CURATED_ROW_SIZE)
        if (items.size < MIN_PERSON_ROW_ITEMS) return@coroutineScope null
        val prefix = if (pick.isDirector) {
            UnifiedCatalogRepository.DIRECTED_BY_PREFIX
        } else {
            UnifiedCatalogRepository.STARRING_PREFIX
        }
        CatalogRow("more_from_person", prefix + pick.name, RowStyle.POSTER, items)
    }

    suspend fun traktRecommendedItems(
        userId: String,
        filterType: MediaType?,
        today: LocalDate
    ): List<UnifiedMediaItem> {
        val account = traktAccount?.takeIf { it.isAvailable } ?: return emptyList()
        return TraktRecommendationRow(
            recommend = { type -> account.recommendations(userId, type) },
            owned = { type, id ->
                val index = if (type == MediaType.MOVIE) {
                    bridge.library.tmdbToJellyfinMovie
                } else {
                    bridge.library.tmdbToJellyfinSeries
                }
                index[id]?.let { bridge.itemMapper.mapJellyfinItem(it) }
            },
            discover = { type, id ->
                if (bridge.isSeerrEnabled) charts.chartCardWithDetails(id, type, today)?.first else null
            }
        ).load(filterType)
    }

    suspend fun householdPopularItems(
        userId: String,
        activeProfile: UserProfile?,
        nowMs: Long
    ): List<UnifiedMediaItem> = coroutineScope {
        val fromServer = if (activeProfile?.isAdmin == true) {
            runCatchingCancellable { bridge.jellyfinApi.getUsers() }.getOrNull()
                ?.filter { it.id != userId }
                ?.take(MAX_HOUSEHOLD_USERS)
                ?.map { u ->
                    async {
                        runCatchingCancellable { bridge.jellyfinApi.getRecentlyPlayedForUser(null, u.id).items }
                            .getOrDefault(emptyList())
                    }
                }?.awaitAll()
        } else {
            null
        }
        val perUser = fromServer ?: run {
            val others = runCatchingCancellable { bridge.prefs.profilesFlow.first() }.getOrDefault(emptyList())
                .filter { it.jellyfinUserId.isNotBlank() && it.jellyfinUserId != userId }
                .filter { it.jellyfinToken.isNotBlank() && !it.hasPin }
                .distinctBy { it.jellyfinUserId }
                .take(MAX_HOUSEHOLD_USERS)
            others.map { p ->
                async {
                    runCatchingCancellable {
                        bridge.jellyfinApi.getRecentlyPlayedForUser(p.jellyfinToken, p.jellyfinUserId).items
                    }.getOrDefault(emptyList())
                }
            }.awaitAll()
        }
        if (perUser.all { it.isEmpty() }) return@coroutineScope emptyList()
        val byId = bridge.library.itemsById
        val dtos = DiscoveryEngine.householdPopular(perUser, nowMs)
            .mapNotNull { byId[it.titleId] }
            .filterNot { it.userData?.played == true }
        bridge.gateway.withOverviews(userId, dtos).map { bridge.itemMapper.mapJellyfinItem(it) }
    }

    private fun historyTitles(dtos: List<JellyfinItemDto>): List<UnifiedMediaItem> {
        val byId = bridge.library.itemsById
        return dtos.mapNotNull { dto ->
            when {
                dto.type.equals("Episode", ignoreCase = true) -> {
                    val sid = dto.seriesId ?: return@mapNotNull null
                    byId[sid]?.let { bridge.itemMapper.mapJellyfinItem(it) } ?: UnifiedMediaItem(
                        id = sid,
                        jellyfinId = sid,
                        tmdbId = bridge.library.seriesTmdbIdFor(sid),
                        mediaType = MediaType.SERIES,
                        title = dto.seriesName ?: dto.name,
                        genres = dto.genres
                    )
                }
                dto.type.equals("Movie", ignoreCase = true) || dto.type.equals("Series", ignoreCase = true) ->
                    bridge.itemMapper.mapJellyfinItem(
                        byId[dto.id]?.let { idx -> dto.copy(genres = dto.genres.ifEmpty { idx.genres }) } ?: dto
                    )
                else -> null
            }
        }.distinctBy { DiscoveryEngine.identity(it) }
    }

    private fun refreshFromIndex(rec: UnifiedMediaItem): UnifiedMediaItem {
        val tmdb = rec.tmdbId
        val owned = tmdb?.let {
            if (rec.mediaType == MediaType.MOVIE) {
                bridge.library.tmdbToJellyfinMovie[it]
            } else {
                bridge.library.tmdbToJellyfinSeries[it]
            }
        }
        return if (owned == null) {
            rec
        } else {
            rec.copy(
                jellyfinId = rec.jellyfinId ?: owned.id,
                isWatched = owned.userData?.played == true,
                resumePositionTicks = owned.userData?.playbackPositionTicks ?: rec.resumePositionTicks
            )
        }
    }
}
