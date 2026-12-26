package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.ContentRatingHelper
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.PersonSearchResult
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.scopedTo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Composes provider searches and person credits while preserving profile filters and server routing. */
internal class CatalogSearchRepository(
    private val jellyfinApi: JellyfinApi,
    private val seerrApi: SeerrApi,
    private val prefs: SessionPreferences,
    private val servers: JellyfinServers?,
    private val gateway: JellyfinCatalogGateway,
    private val library: JellyfinLibraryIndexRepository,
    private val itemMapper: CatalogItemMapper
) {
    private val isSeerrEnabled get() = prefs.isSeerrConfigured
    private val metaLang get() = prefs.cachedMetadataLanguage.ifBlank { "en" }
    private val jfBaseUrl get() = prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }

    suspend fun searchUnified(
        userId: String,
        query: String,
        activeProfile: UserProfile? = null
    ): List<UnifiedMediaItem> =
        searchUnifiedWithPeople(userId, query, activeProfile).first

    suspend fun searchUnifiedWithPeople(
        userId: String,
        query: String,
        activeProfile: UserProfile? = null
    ): Pair<List<UnifiedMediaItem>, List<PersonSearchResult>> = coroutineScope {
        if (query.isBlank()) return@coroutineScope emptyList<UnifiedMediaItem>() to emptyList()
        // Seerr results are matched to owned titles through the index (see loadFullDetails).
        val indexReady = async { runCatchingCancellable { library.ensureLibraryIndex(userId) } }
        val seerrDeferred = async {
            if (isSeerrEnabled) {
                runCatchingCancellable { seerrApi.search(query, language = metaLang).results }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
        }
        val jfDeferred = async {
            runCatchingCancellable { gateway.searchDtos(userId, query) }.getOrDefault(emptyList())
        }
        val jfPersonsDeferred = async {
            if (isSeerrEnabled) {
                emptyList()
            } else {
                runCatchingCancellable {
                    gateway.mergedItems(
                        extra = { s -> s.api.getPersons(searchTerm = query, limit = 15).items },
                        home = { jellyfinApi.getPersons(searchTerm = query, limit = 15).items }
                    )
                }.getOrDefault(emptyList())
            }
        }

        val rawSeerr = seerrDeferred.await()
        val seerrPeople = rawSeerr
            .filter { it.mediaType == "person" }
            .map { person ->
                PersonSearchResult(
                    id = person.id,
                    name = person.name ?: person.title ?: "Person",
                    department = person.knownForDepartment,
                    imageUrl = MediaImageUrls.tmdbProfile(person.profilePath)
                )
            }

        val people = if (seerrPeople.isNotEmpty()) {
            seerrPeople
        } else {
            val base = jfBaseUrl
            val jfPersons = if (!isSeerrEnabled) {
                jfPersonsDeferred.await()
            } else {
                // Even if Seerr is enabled, fall back to Jellyfin /Persons when Seerr returned no people.
                runCatchingCancellable {
                    gateway.mergedItems(
                        extra = { s -> s.api.getPersons(searchTerm = query, limit = 15).items },
                        home = { jellyfinApi.getPersons(searchTerm = query, limit = 15).items }
                    )
                }.getOrDefault(emptyList())
            }
            jfPersons
                .distinctBy { it.name.trim().lowercase() }
                .map { dto ->
                    PersonSearchResult(
                        id = syntheticJellyfinPersonId(dto.id),
                        name = dto.name.ifBlank { "Person" },
                        department = dto.type.takeIf { it.isNotBlank() && !it.equals("Person", ignoreCase = true) },
                        imageUrl = itemMapper.jellyfinPrimaryUrl(base, dto, maxWidth = 240),
                        jellyfinPersonId = dto.id
                    )
                }
        }

        indexReady.await()
        val seerrItems = rawSeerr.mapNotNull { res ->
            val type = when (res.mediaType) {
                "movie" -> MediaType.MOVIE
                "tv" -> MediaType.SERIES
                else -> null
            } ?: return@mapNotNull null
            itemMapper.mapSeerrResult(res, type)
        }
        // TMDB ids are per media type: a movie and a show (or an episode) can share a number.
        val seenTmdb = seerrItems.mapNotNull { item -> item.tmdbId?.let { "${item.mediaType}_$it" } }.toSet()
        val jfExtras = jfDeferred.await()
            .map { itemMapper.mapJellyfinItem(it) }
            .filter { it.tmdbId == null || "${it.mediaType}_${it.tmdbId}" !in seenTmdb }

        ContentRatingHelper.filterForProfile(seerrItems + jfExtras, activeProfile) to people
    }

    suspend fun loadPersonCredits(
        userId: String,
        personId: Int? = null,
        jellyfinPersonId: String? = null,
        personName: String? = null,
        activeProfile: UserProfile? = null
    ): List<UnifiedMediaItem> = coroutineScope {
        // 1. Prefer Seerr / TMDB credits when Seerr is configured and we have a numeric TMDB person ID
        //    (full filmography, requestable). The Jellyfin person id is only the fallback below.
        if (isSeerrEnabled && personId != null && personId > 0) {
            library.ensureLibraryIndex(userId)
            val credits = runCatchingCancellable {
                seerrApi.getPersonCredits(
                    personId,
                    language = metaLang
                )
            }.getOrNull()
            if (credits != null) {
                val combined = (credits.cast + credits.crew)
                    .mapNotNull { res ->
                        val type = when (res.mediaType) {
                            "movie" -> MediaType.MOVIE
                            "tv" -> MediaType.SERIES
                            else -> null
                        } ?: return@mapNotNull null
                        itemMapper.mapSeerrResult(res, type)
                    }
                    .distinctBy { "${it.mediaType}_${it.tmdbId}" }
                if (combined.isNotEmpty()) {
                    return@coroutineScope ContentRatingHelper.filterForProfile(combined, activeProfile)
                }
            }
        }

        // 2. Jellyfin-native Person filmography via /Users/{userId}/Items?PersonIds=...
        val resolvedJfPersonId = jellyfinPersonId?.takeIf { it.isNotBlank() }
            ?: personName?.takeIf { it.isNotBlank() }?.let { name ->
                runCatchingCancellable {
                    val candidates = jellyfinApi.getPersons(searchTerm = name, limit = 5).items
                    candidates.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
                        ?: candidates.firstOrNull()?.id
                }.getOrNull()
            }
            ?: return@coroutineScope emptyList()

        val owningSession = gateway.sessionFor(resolvedJfPersonId, userId) ?: gateway.homeSession(userId)
        val owningItemsDeferred = async {
            gateway.onServer(owningSession, ROW_EXTRA_TIMEOUT_MS) { s ->
                s.api.getItemsByPerson(userId = s.userId, personIds = s.raw(resolvedJfPersonId)).items
            }.orEmpty().scopedTo(owningSession.id)
        }
        // A known name lets us include credits from other connected servers.
        val otherServerItemsDeferred = async {
            val name = personName?.takeIf { it.isNotBlank() } ?: return@async emptyList<List<JellyfinItemDto>>()
            val extras = servers?.availableExtras().orEmpty()
            if (extras.isEmpty()) return@async emptyList()
            val otherSessions = buildList {
                if (!owningSession.isHome) add(gateway.homeSession(userId))
                extras.filter { it.id != owningSession.id }.forEach(::add)
            }
            otherSessions.map { session ->
                async {
                    // Extra credits only: a slow / offline server is time-boxed or skipped.
                    gateway.onServerForRow(session) { s ->
                        val pid = s.api.getPersons(searchTerm = name, limit = 5).items
                            .firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
                            ?: return@onServerForRow emptyList()
                        s.api.getItemsByPerson(userId = s.userId, personIds = pid).items
                    }.orEmpty().scopedTo(session.id)
                }
            }.awaitAll()
        }
        val mergedDtos = CrossServerMerge.mergeItems(
            perServer = listOf(owningItemsDeferred.await()) + otherServerItemsDeferred.await(),
            links = library.links,
            order = CrossServerMerge.Order.SERVER
        )
        val mapped = mergedDtos.map { itemMapper.mapJellyfinItem(it) }.distinctBy { it.id }
        ContentRatingHelper.filterForProfile(mapped, activeProfile)
    }

    internal companion object {
        /**
         * Deterministic negative non-zero ID for Jellyfin-only persons so they never collide with
         * positive TMDB person IDs and never overflow `abs(Int.MIN_VALUE)`.
         */
        fun syntheticJellyfinPersonId(jellyfinId: String): Int {
            val positive = (jellyfinId.hashCode() and Int.MAX_VALUE).let { if (it == 0) 1 else it }
            return -positive
        }
    }
}
