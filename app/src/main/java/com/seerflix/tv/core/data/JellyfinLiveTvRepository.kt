package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.core.model.ServerScopedId
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Jellyfin-specific channel retrieval, bounded guide paging and favorite operations. */
internal class JellyfinLiveTvRepository(
    private val jellyfinApi: JellyfinApi,
    private val prefs: SessionPreferences,
    private val servers: JellyfinServers?
) {
    private val jfBaseUrl: String
        get() = prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }

    private fun imageBase(scopedId: String, homeBase: String): String =
        if (ServerScopedId.isHome(scopedId)) homeBase else servers?.baseUrlForItem(scopedId).orEmpty()

    private fun primaryImage(homeBase: String, scopedId: String, maxWidth: Int): String? =
        MediaImageUrls.jellyfinPrimary(imageBase(scopedId, homeBase), ServerScopedId.rawOf(scopedId), maxWidth)

    suspend fun loadLiveTvChannelsAndPrograms(userId: String): List<LiveTvChannel> = coroutineScope {
        val nowInstant = Instant.now()
        val minEndIso = DateTimeFormatter.ISO_INSTANT.format(nowInstant)
        val maxStartIso = DateTimeFormatter.ISO_INSTANT.format(nowInstant.plusSeconds(36L * 3600L))
        val channelsDeferred = async {
            runCatchingCancellable {
                jellyfinApi.getLiveTvChannels(userId = userId, enableFavoriteSorting = true).items
            }.getOrDefault(emptyList())
        }

        // One request is sorted by start time across *all* channels, so a single page of a
        // few hundred programmes only covers the first few hours on a large lineup. Page
        // through the whole 36-hour window. The cap grows with the lineup (a fixed cap left
        // the later hours empty on every channel of a big guide) but stays bounded, so a huge
        // IPTV guide can't run forever or exhaust memory.
        suspend fun page(startIndex: Int, withTotal: Boolean) = runCatchingCancellable {
            jellyfinApi.getLiveTvPrograms(
                userId = userId,
                hasAired = false,
                limit = LIVE_TV_PROGRAM_PAGE,
                startIndex = startIndex.takeIf { it > 0 },
                minEndDate = minEndIso,
                maxStartDate = maxStartIso,
                sortBy = "StartDate",
                enableTotalRecordCount = withTotal
            )
        }.getOrNull()
        // The first page (it brings the total) goes out alongside the channel list.
        val firstPageDeferred = async { page(0, withTotal = true) }
        val channels = channelsDeferred.await()
        val programs = run {
            val first = firstPageDeferred.await() ?: return@run emptyList<JellyfinItemDto>()
            val collected = first.items.toMutableList()
            if (first.items.size >= LIVE_TV_PROGRAM_PAGE) {
                val cap = liveTvProgramCap(channels.size)
                val end = minOf(first.totalRecordCount, cap)
                if (end > first.items.size) {
                    // The rest in parallel, a few requests at a time.
                    val gate = Semaphore(LIVE_TV_PROGRAM_PARALLEL_PAGES)
                    val starts = first.items.size until end step LIVE_TV_PROGRAM_PAGE
                    val requests = starts.map { start ->
                        async { gate.withPermit { page(start, withTotal = false)?.items.orEmpty() } }
                    }
                    for (items in requests.awaitAll()) collected.addAll(items)
                } else {
                    // No usable total: page on one by one, as before.
                    var startIndex = first.items.size
                    while (startIndex < cap) {
                        val items = page(startIndex, withTotal = false)?.items ?: break
                        collected += items
                        if (items.size < LIVE_TV_PROGRAM_PAGE) break
                        startIndex += items.size
                    }
                }
            }
            collected.distinctBy { it.id }
        }
        val programsByChannel = programs.groupBy { it.channelId }
        val base = jfBaseUrl
        val nowMs = nowInstant.toEpochMilli()
        // Fallback label only: the guide formats start/end itself with the TV's 12/24-hour
        // setting (this layer has no Context). Localized short time, never a fixed "HH:mm".
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.forLanguageTag(prefs.cachedUiLanguage.ifBlank { "en" }))
            .withZone(ZoneId.systemDefault())

        channels.map { ch ->
            val progList = programsByChannel[ch.id].orEmpty().map { p ->
                val startMs = parseIsoMillis(p.startDate)
                val endMs = parseIsoMillis(p.endDate)
                val range = if (startMs > 0L && endMs > 0L) {
                    "${timeFmt.format(Instant.ofEpochMilli(startMs))} - ${timeFmt.format(Instant.ofEpochMilli(endMs))}"
                } else {
                    ""
                }
                val (imageUrl, landscape) = liveTvProgramImage(base, p.id, p.imageTags)
                LiveTvProgram(
                    id = p.id,
                    title = p.name,
                    overview = p.overview,
                    startMs = startMs,
                    endMs = endMs,
                    timeRangeLabel = range,
                    isSeries = p.isSeries,
                    isMovie = p.isMovie,
                    isSports = p.isSports,
                    isNews = p.isNews,
                    isKids = p.isKids,
                    imageUrl = imageUrl,
                    imageIsLandscape = landscape,
                    episodeTitle = p.episodeTitle?.takeIf { it.isNotBlank() && !it.equals(p.name, ignoreCase = true) },
                    seasonNumber = p.parentIndexNumber,
                    episodeNumber = p.indexNumber,
                    genres = p.genres,
                    officialRating = p.officialRating?.takeIf { it.isNotBlank() },
                    productionYear = p.productionYear,
                    isLive = p.isLive,
                    isPremiere = p.isPremiere,
                    isRepeat = p.isRepeat
                )
            }.sortedBy { it.startMs }

            val embeddedCurrent = ch.currentProgram?.let { cp ->
                // The paged guide has the same programme with richer data (genres, art).
                progList.firstOrNull { it.id == cp.id }
            } ?: ch.currentProgram?.let { cp ->
                val sMs = parseIsoMillis(cp.startDate)
                val eMs = parseIsoMillis(cp.endDate)
                val range = if (sMs > 0L && eMs > 0L) {
                    "${timeFmt.format(Instant.ofEpochMilli(sMs))} - ${timeFmt.format(Instant.ofEpochMilli(eMs))}"
                } else {
                    ""
                }
                val (imageUrl, landscape) = liveTvProgramImage(base, cp.id, cp.imageTags)
                LiveTvProgram(
                    id = cp.id,
                    title = cp.name ?: "Live Broadcast",
                    overview = cp.overview,
                    startMs = sMs,
                    endMs = eMs,
                    timeRangeLabel = range,
                    isSeries = cp.isSeries,
                    isMovie = cp.isMovie,
                    isSports = cp.isSports,
                    isNews = cp.isNews,
                    isKids = cp.isKids,
                    imageUrl = imageUrl,
                    imageIsLandscape = landscape,
                    episodeTitle = cp.episodeTitle?.takeIf {
                        it.isNotBlank() && !it.equals(cp.name, ignoreCase = true)
                    },
                    seasonNumber = cp.parentIndexNumber,
                    episodeNumber = cp.indexNumber,
                    genres = cp.genres,
                    officialRating = cp.officialRating?.takeIf { it.isNotBlank() },
                    isLive = cp.isLive,
                    isPremiere = cp.isPremiere,
                    isRepeat = cp.isRepeat
                )
            }
            val current = embeddedCurrent
                ?: progList.firstOrNull { nowMs in it.startMs..it.endMs }
                ?: progList.firstOrNull()
            val next = progList.firstOrNull { it.startMs > (current?.startMs ?: nowMs) }
            val mergedPrograms = buildList {
                if (current != null && progList.none { it.id == current.id }) add(current)
                addAll(progList)
            }.sortedBy { it.startMs }

            LiveTvChannel(
                id = ch.id,
                number = ch.channelNumber,
                name = ch.name,
                logoUrl = primaryImage(base, ch.id, 300),
                currentProgram = current,
                nextProgram = next,
                programs = mergedPrograms,
                isFavorite = ch.userData?.isFavorite == true,
                groups = ch.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            )
        }
    }

    /** Guide artwork for a programme: its landscape Thumb when there is one, else its Primary. */
    private fun liveTvProgramImage(
        homeBase: String,
        programId: String,
        imageTags: Map<String, String>
    ): Pair<String?, Boolean> {
        if (programId.isBlank()) return null to false
        val base = imageBase(programId, homeBase).trim().trimEnd('/')
        if (base.isBlank()) return null to false
        val raw = ServerScopedId.rawOf(programId)
        return when {
            imageTags.containsKey("Thumb") ->
                "$base/Items/$raw/Images/Thumb?maxWidth=640&quality=80&tag=${imageTags["Thumb"]}" to true
            imageTags.containsKey("Primary") ->
                "$base/Items/$raw/Images/Primary?maxWidth=640&quality=80&tag=${imageTags["Primary"]}" to false
            else -> null to false
        }
    }

    suspend fun toggleLiveTvChannelFavorite(userId: String, channelId: String, favorite: Boolean): Result<Unit> =
        runCatchingCancellable {
            val rawId = ServerScopedId.rawOf(channelId)
            if (favorite) {
                jellyfinApi.addFavorite(userId, rawId)
            } else {
                jellyfinApi.removeFavorite(userId, rawId)
            }
        }

    private fun parseIsoMillis(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        return runCatchingCancellable { Instant.parse(iso).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }
            .getOrDefault(0L)
    }

    companion object {
        /** Live TV guide: programmes per request, and the most fetched for the 36-hour window. */
        private const val LIVE_TV_PROGRAM_PAGE = 1000

        /** At least this many programmes, whatever the lineup (the old fixed cap). */
        private const val LIVE_TV_PROGRAM_MIN = 12_000

        /**
         * Budget per channel for 36 hours: 72 half-hour slots, doubled for lineups with short
         * programmes (news bulletins, kids' shorts).
         */
        private const val LIVE_TV_PROGRAMS_PER_CHANNEL = 150

        /** Hard ceiling, so a huge IPTV guide stays within memory. */
        private const val LIVE_TV_PROGRAM_MAX = 50_000

        /** Guide pages fetched at once. */
        private const val LIVE_TV_PROGRAM_PARALLEL_PAGES = 4

        /** How many guide programmes to fetch for a lineup of [channelCount] channels. */
        internal fun liveTvProgramCap(channelCount: Int): Int =
            (channelCount.coerceAtLeast(0).toLong() * LIVE_TV_PROGRAMS_PER_CHANNEL)
                .coerceIn(LIVE_TV_PROGRAM_MIN.toLong(), LIVE_TV_PROGRAM_MAX.toLong())
                .toInt()
    }
}
