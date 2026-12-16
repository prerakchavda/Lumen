package com.seerflix.tv.core.iptv

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.model.UnifiedMediaItem
import kotlinx.coroutines.CancellationException

internal const val SOURCE_HIT_LIMIT = 12

internal suspend fun IptvRepository.lookup(section: IptvSection, query: String): List<SourceHit> {
    if (currentAccount() == null) return emptyList()
    val hidden = hiddenCategories.value
    val adult = if (hideAdult.value) {
        categories(section).filter { isAdultCategoryName(it.name) }
            .mapTo(hashSetOf()) { it.id }
    } else {
        emptySet<String>()
    }
    fun matches(name: String, category: String?): Boolean =
        name.contains(query, ignoreCase = true) &&
            (category == null || (category !in adult && IptvRepository.categoryKey(section, category) !in hidden)) &&
            (!hideAdult.value || !isAdultCategoryName(name))
    return when (section) {
        IptvSection.LIVE -> channels(null).asSequence()
            .filter { matches(it.name, it.categoryId) }.take(SOURCE_HIT_LIMIT)
            .map {
                SourceHit(
                    it.name,
                    playable = IptvPlayable(
                        section,
                        it.streamId,
                        it.name,
                        imageUrl = it.logoUrl,
                        channelNumber = it.number,
                        hasArchive = it.hasArchive
                    )
                )
            }
        IptvSection.MOVIES -> movies(null).asSequence()
            .filter { matches(it.name, it.categoryId) }.take(SOURCE_HIT_LIMIT)
            .map {
                SourceHit(
                    it.name,
                    playable = IptvPlayable(
                        section,
                        it.streamId,
                        it.name,
                        imageUrl = it.posterUrl,
                        containerExtension = it.containerExtension
                    )
                )
            }
        IptvSection.SERIES -> series(null).asSequence()
            .filter { matches(it.name, it.categoryId) }.take(SOURCE_HIT_LIMIT)
            .map {
                SourceHit(it.name, seriesId = it.seriesId)
            }
    }.toList()
}

internal suspend fun IptvRepository.queueFor(entry: IptvResumeEntry): Pair<List<IptvPlayable>, Int> {
    val kind = IptvSection.valueOf(entry.kind)
    if (kind == IptvSection.SERIES && entry.seriesId != null) {
        try {
            val show = findSeries(entry.seriesId)
            if (show != null) {
                val episodes = seriesDetail(show).orderedEpisodes()
                val index = episodes.indexOfFirst { it.id == entry.id }
                if (index >= 0) return episodes.map { it.playable(show) } to index
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The bookmark has everything needed to play even when the series API is down.
        }
    }
    return listOf(
        IptvPlayable(
            kind, entry.id, entry.title, entry.subtitle, entry.imageUrl,
            entry.containerExtension, seriesId = entry.seriesId
        )
    ) to 0
}

internal const val IPTV_CARD = "xtream:"

private fun resumeCards(entries: List<IptvResumeEntry>) =
    entries.asSequence()
        .filter { it.kind == IptvSection.MOVIES.name || it.kind == IptvSection.SERIES.name }
        .sortedByDescending { it.updatedAtMs }
        .distinctBy { it.seriesId?.let { id -> "show:$id" } ?: it.key }
        .map { entry ->
            UnifiedMediaItem(
                id = IPTV_CARD + entry.key, title = "IPTV · " + entry.title,
                mediaType = if (entry.seriesId == null) MediaType.MOVIE else MediaType.EPISODE,
                episodeLabel = entry.subtitle, posterUrl = entry.imageUrl, backdropUrl = entry.imageUrl,
                resumePositionTicks = entry.positionMs * TICKS_PER_MS, runtimeTicks = entry.durationMs * TICKS_PER_MS,
                isNextUp = entry.positionMs == 0L, lastPlayedMs = entry.updatedAtMs
            )
        }
        .toList()

internal fun mergeContinue(rows: List<CatalogRow>, entries: List<IptvResumeEntry>, label: String): List<CatalogRow> {
    val cards = resumeCards(entries)
    val index = rows.indexOfFirst { it.id == "continue_watching" }
    val result = rows.toMutableList()
    if (index < 0) {
        if (cards.isNotEmpty()) {
            val position = if (rows.firstOrNull()?.id == "ready_to_watch") 1 else 0
            result.add(position, CatalogRow("continue_watching", label, RowStyle.CONTINUE_WATCHING, cards))
        }
    } else {
        val original = rows[index]
        val local = original.items.filterNot { it.id.startsWith(IPTV_CARD) }
        if (cards.isEmpty() && local.size == original.items.size) return rows
        val combined = (local + cards).sortedByDescending { it.lastPlayedMs ?: 0L }
        if (combined.isEmpty()) result.removeAt(index) else result[index] = original.copy(items = combined)
    }
    return result
}
