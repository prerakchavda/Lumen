package com.seerflix.tv.core.tv

import android.content.Context
import android.database.Cursor
import android.net.Uri
import androidx.tvprovider.media.tv.Channel
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.model.UnifiedMediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TvChannelSyncManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    // Home loads, Continue Watching refreshes and the background worker can all sync at once;
    // overlapping read-then-insert passes left duplicate rows that were never cleaned up.
    private val syncMutex = Mutex()

    /**
     * @param profileLocked the active profile has a PIN. The launcher is usable without it, so
     *   its Continue Watching and recommendations are taken off the home screen instead.
     * @param keepReadyPromotion says whether a "Ready to watch" promotion (by Jellyfin id) may stay
     *   on the launcher's Watch Next row, which every profile shares: one promoted while an adult
     *   profile was active must not linger for a Kids / rating-limited one.
     */
    suspend fun syncHomeChannels(
        continueWatching: List<UnifiedMediaItem>,
        featuredRows: List<UnifiedMediaItem>,
        profileLocked: Boolean = false,
        keepReadyPromotion: (jellyfinId: String) -> Boolean = { true }
    ) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runCatching {
                syncWatchNext(
                    if (profileLocked) emptyList() else continueWatching,
                    dropPromotions = profileLocked,
                    keepReadyPromotion = keepReadyPromotion
                )
            }
            runCatching {
                if (profileLocked) clearSeerflixChannel() else syncSeerflixChannel(featuredRows)
            }
        }
    }

    /** Watch Next only: after playback, so the launcher shows the new progress / next episode. */
    suspend fun syncWatchNextOnly(
        continueWatching: List<UnifiedMediaItem>,
        profileLocked: Boolean,
        keepReadyPromotion: (jellyfinId: String) -> Boolean = { true }
    ) =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                runCatching {
                    syncWatchNext(
                        if (profileLocked) emptyList() else continueWatching,
                        dropPromotions = profileLocked,
                        keepReadyPromotion = keepReadyPromotion
                    )
                }
            }
        }

    suspend fun promoteNewReleaseToWatchNext(
        alert: com.seerflix.tv.core.model.ReadyRequestAlert,
        uiLanguage: String = "en"
    ) =
        withContext(Dispatchers.IO) {
            val jfId = alert.jellyfinId ?: return@withContext
            val readyDesc = com.seerflix.tv.core.i18n.stringsForLanguage(uiLanguage).homeJustArrivedBody
            syncMutex.withLock {
                runCatching {
                    val type = when (alert.mediaType) {
                        MediaType.MOVIE -> TvContractCompat.WatchNextPrograms.TYPE_MOVIE
                        MediaType.EPISODE -> TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE
                        MediaType.SERIES -> TvContractCompat.WatchNextPrograms.TYPE_TV_SERIES
                    }
                    val builder = WatchNextProgram.Builder()
                        .setType(type)
                        .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_NEW)
                        .setLastEngagementTimeUtcMillis(System.currentTimeMillis())
                        .setTitle(alert.title)
                        .setDescription(readyDesc)
                        .setIntentUri(buildPlayerDeepLink(jfId))
                        .setInternalProviderId("$READY_PREFIX$jfId")

                    alert.posterUrl?.let { art ->
                        builder.setPosterArtUri(Uri.parse(art))
                        builder.setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
                    }
                    val values = builder.build().toContentValues()
                    val existingRowId = findWatchNextRowId("$READY_PREFIX$jfId")
                    if (existingRowId != null) {
                        context.contentResolver.update(
                            TvContractCompat.buildWatchNextProgramUri(existingRowId),
                            values,
                            null,
                            null
                        )
                    } else {
                        context.contentResolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
                    }
                }
            }
        }

    /**
     * Removes the "Ready to watch" promotions [keep] rejects (e.g. on a switch to a Kids /
     * rating-limited profile), leaving Continue Watching entries alone.
     */
    suspend fun removeReadyPromotions(keep: (jellyfinId: String) -> Boolean) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runCatching {
                val resolver = context.contentResolver
                val doomed = mutableListOf<Long>()
                resolver.query(
                    TvContractCompat.WatchNextPrograms.CONTENT_URI,
                    arrayOf(
                        TvContractCompat.WatchNextPrograms._ID,
                        TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms._ID)
                    val provIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID)
                    if (idIdx >= 0 && provIdx >= 0) {
                        while (cursor.moveToNext()) {
                            val provId = cursor.getString(provIdx) ?: continue
                            if (provId.startsWith(READY_PREFIX) && !keep(provId.removePrefix(READY_PREFIX))) {
                                doomed += cursor.getLong(idIdx)
                            }
                        }
                    }
                }
                doomed.forEach { rowId ->
                    resolver.delete(TvContractCompat.buildWatchNextProgramUri(rowId), null, null)
                }
            }
        }
    }

    private fun findWatchNextRowId(internalProviderId: String): Long? {
        context.contentResolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            arrayOf(
                TvContractCompat.WatchNextPrograms._ID,
                TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms._ID)
            val provIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID)
            if (idIdx < 0 || provIdx < 0) return null
            while (cursor.moveToNext()) {
                if (cursor.getString(provIdx) == internalProviderId) return cursor.getLong(idIdx)
            }
        }
        return null
    }

    private fun syncWatchNext(
        items: List<UnifiedMediaItem>,
        dropPromotions: Boolean = false,
        keepReadyPromotion: (jellyfinId: String) -> Boolean = { true }
    ) {
        val resolver = context.contentResolver
        val existingIds = mutableMapOf<String, Long>()
        val duplicateRowIds = mutableListOf<Long>()
        val engagementByRowId = mutableMapOf<Long, Long>()

        resolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            arrayOf(
                TvContractCompat.WatchNextPrograms._ID,
                TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID,
                TvContractCompat.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS
            ),
            null,
            null,
            null
        )?.use { cursor: Cursor ->
            val idIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms._ID)
            val provIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID)
            val engagedIdx = cursor.getColumnIndex(
                TvContractCompat.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS
            )
            while (cursor.moveToNext()) {
                if (idIdx >= 0 && provIdx >= 0) {
                    val rowId = cursor.getLong(idIdx)
                    val provId = cursor.getString(provIdx)
                    if (!provId.isNullOrBlank()) {
                        existingIds.put(provId, rowId)?.let { duplicateRowIds += it }
                        if (engagedIdx >= 0 && !cursor.isNull(engagedIdx)) {
                            engagementByRowId[rowId] = cursor.getLong(engagedIdx)
                        }
                    }
                }
            }
        }

        duplicateRowIds.forEach { rowId ->
            resolver.delete(TvContractCompat.buildWatchNextProgramUri(rowId), null, null)
        }

        val currentProviderIds = mutableSetOf<String>()
        // A "ready to watch" series is resolved once one of its episodes is in Continue Watching.
        val currentSeriesIds = mutableSetOf<String>()
        val now = System.currentTimeMillis()
        // Watch Next mirrors the home server only (titles from the extra servers are left out).
        items.filter {
            com.seerflix.tv.core.model.ServerScopedId.isHome(
                it.jellyfinId
            )
        }.take(10).forEachIndexed { index, item ->
            val jfId = item.jellyfinId ?: return@forEachIndexed
            currentProviderIds += jfId
            item.seriesJellyfinId?.let { currentSeriesIds += com.seerflix.tv.core.model.ServerScopedId.rawOf(it) }
            val existingRowId = existingIds[jfId]
            // The launcher orders Watch Next across apps by this time. Stamping "now" on every
            // sync pushed weeks-old titles above other apps' fresh ones and lost our own order.
            val engagedAt = item.lastPlayedMs?.takeIf { it > 0L }
                ?: existingRowId?.let { engagementByRowId[it] }
                ?: (now - index * MS_PER_MINUTE)
            val program = buildWatchNextProgram(item, engagedAt) ?: return@forEachIndexed
            if (existingRowId != null) {
                resolver.update(
                    TvContractCompat.buildWatchNextProgramUri(existingRowId),
                    program.toContentValues(),
                    null,
                    null
                )
            } else {
                resolver.insert(
                    TvContractCompat.WatchNextPrograms.CONTENT_URI,
                    program.toContentValues()
                )
            }
        }

        // Remove stale entries no longer in Continue Watching. "Ready to watch" promotions
        // (inserted by promoteNewReleaseToWatchNext) are not Continue Watching rows, so they must
        // survive this sync; drop them once the title shows up in Continue Watching, they expire,
        // or the active profile may not see them (the row is shared by every profile).
        existingIds.forEach { (provId, rowId) ->
            val isReadyPromotion = provId.startsWith(READY_PREFIX)
            val stale = if (isReadyPromotion) {
                val promotedAt = engagementByRowId[rowId] ?: now
                val promotedId = provId.removePrefix(READY_PREFIX)
                dropPromotions ||
                    promotedId in currentProviderIds ||
                    com.seerflix.tv.core.model.ServerScopedId.rawOf(promotedId) in currentSeriesIds ||
                    now - promotedAt > READY_PROMOTION_TTL_MS ||
                    !keepReadyPromotion(promotedId)
            } else {
                provId !in currentProviderIds
            }
            if (stale) {
                resolver.delete(TvContractCompat.buildWatchNextProgramUri(rowId), null, null)
            }
        }
    }

    private fun clearSeerflixChannel() {
        // Re-filled on the next unlocked sync even if its items haven't changed.
        lastChannelSignature = null
        val channelId = findSeerflixChannelId() ?: return
        context.contentResolver.delete(TvContractCompat.buildPreviewProgramsUriForChannel(channelId), null, null)
    }

    private fun findSeerflixChannelId(): Long? {
        context.contentResolver.query(
            TvContractCompat.Channels.CONTENT_URI,
            arrayOf(TvContractCompat.Channels._ID, TvContractCompat.Channels.COLUMN_DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(TvContractCompat.Channels._ID)
            val nameIdx = cursor.getColumnIndex(TvContractCompat.Channels.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (nameIdx >= 0 && cursor.getString(nameIdx) == CHANNEL_NAME && idIdx >= 0) {
                    return cursor.getLong(idIdx)
                }
            }
        }
        return null
    }

    /** Channel id + item ids last written, so an unchanged Home load doesn't rewrite the launcher row. */
    @Volatile
    private var lastChannelSignature: String? = null

    private fun syncSeerflixChannel(items: List<UnifiedMediaItem>) {
        if (items.isEmpty()) return
        val resolver = context.contentResolver
        val channelId = getOrCreateSeerflixChannelId() ?: return
        val shown = items.take(15)
        val signature = "$channelId:" + shown.joinToString(",") {
            "${it.id}|${it.posterUrl.orEmpty()}|${it.backdropUrl.orEmpty()}"
        }
        if (signature == lastChannelSignature) return

        // Replace channel preview programs cleanly
        resolver.delete(
            TvContractCompat.buildPreviewProgramsUriForChannel(channelId),
            null,
            null
        )

        val values = shown.mapIndexed { index, item ->
            buildPreviewProgram(channelId, item, items.size - index).toContentValues()
        }.toTypedArray()
        // One provider transaction instead of one insert (and launcher refresh) per program.
        resolver.bulkInsert(TvContractCompat.PreviewPrograms.CONTENT_URI, values)
        lastChannelSignature = signature
    }

    private fun getOrCreateSeerflixChannelId(): Long? {
        val resolver = context.contentResolver
        resolver.query(
            TvContractCompat.Channels.CONTENT_URI,
            arrayOf(
                TvContractCompat.Channels._ID,
                TvContractCompat.Channels.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(TvContractCompat.Channels._ID)
            val nameIdx = cursor.getColumnIndex(TvContractCompat.Channels.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (nameIdx >= 0 && cursor.getString(nameIdx) == CHANNEL_NAME && idIdx >= 0) {
                    return cursor.getLong(idIdx)
                }
            }
        }

        val channel = Channel.Builder()
            .setType(TvContractCompat.Channels.TYPE_PREVIEW)
            .setDisplayName(CHANNEL_NAME)
            .setAppLinkIntentUri(Uri.parse("seerflix://home"))
            .build()

        val uri = resolver.insert(TvContractCompat.Channels.CONTENT_URI, channel.toContentValues())
            ?: return null
        val channelId = uri.lastPathSegment?.toLongOrNull() ?: return null
        runCatching { TvContractCompat.requestChannelBrowsable(context, channelId) }
        return channelId
    }

    companion object {
        private const val CHANNEL_NAME = "Lumen"
        private const val READY_PREFIX = "ready_"
        private const val READY_PROMOTION_TTL_MS = 14L * 24 * 60 * 60 * 1000

        fun buildPlayerDeepLink(jellyfinId: String): Uri =
            Uri.parse("seerflix://player/$jellyfinId")

        fun buildDetailsDeepLink(item: UnifiedMediaItem): Uri {
            val tmdb = item.tmdbId ?: 0
            val jf = item.jellyfinId ?: "none"
            return Uri.parse("seerflix://details/$tmdb/$jf/${item.mediaType.name}")
        }

        fun buildWatchNextProgram(
            item: UnifiedMediaItem,
            lastEngagementMs: Long = item.lastPlayedMs ?: System.currentTimeMillis()
        ): WatchNextProgram? {
            val jfId = item.jellyfinId ?: return null
            val type = when (item.mediaType) {
                MediaType.MOVIE -> TvContractCompat.WatchNextPrograms.TYPE_MOVIE
                MediaType.EPISODE -> TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE
                MediaType.SERIES -> TvContractCompat.WatchNextPrograms.TYPE_TV_SERIES
            }
            val builder = WatchNextProgram.Builder()
                .setType(type)
                .setWatchNextType(
                    // An unstarted Next Up episode is "next", not something to continue.
                    if (item.isNextUp && item.resumePositionTicks <= 0L) {
                        TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_NEXT
                    } else {
                        TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE
                    }
                )
                .setLastEngagementTimeUtcMillis(lastEngagementMs)
                .setTitle(item.title)
                .setDescription(item.overview.take(200))
                .setIntentUri(buildPlayerDeepLink(jfId))
                .setInternalProviderId(jfId)

            (item.backdropUrl ?: item.posterUrl)?.let { art ->
                builder.setPosterArtUri(Uri.parse(art))
                builder.setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9)
            }
            if (item.runtimeTicks > 0L) {
                builder.setDurationMillis((item.runtimeTicks / TICKS_PER_MS).toInt())
                builder.setLastPlaybackPositionMillis((item.resumePositionTicks / TICKS_PER_MS).toInt())
            }
            return builder.build()
        }

        fun buildPreviewProgram(
            channelId: Long,
            item: UnifiedMediaItem,
            weight: Int
        ): PreviewProgram {
            val type = when (item.mediaType) {
                MediaType.MOVIE -> TvContractCompat.PreviewPrograms.TYPE_MOVIE
                MediaType.EPISODE -> TvContractCompat.PreviewPrograms.TYPE_TV_EPISODE
                MediaType.SERIES -> TvContractCompat.PreviewPrograms.TYPE_TV_SERIES
            }
            val builder = PreviewProgram.Builder()
                .setChannelId(channelId)
                .setType(type)
                .setTitle(item.title)
                .setDescription(item.overview.take(200))
                .setIntentUri(buildDetailsDeepLink(item))
                .setInternalProviderId(item.id)
                .setWeight(weight)

            (item.posterUrl ?: item.backdropUrl)?.let { art ->
                builder.setPosterArtUri(Uri.parse(art))
                builder.setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
            }
            return builder.build()
        }
    }
}
