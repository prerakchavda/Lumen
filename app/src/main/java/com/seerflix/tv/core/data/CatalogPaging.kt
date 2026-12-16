package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.UnifiedMediaItem
import java.time.LocalDate
import java.time.format.DateTimeParseException

internal const val TOP_N = 10
internal const val CURATED_ROW_SIZE = 20
private const val FILTERED_PAGE_LIMIT = 3
private const val CURATED_PAGE_LIMIT = 2
private const val ISO_DATE_LENGTH = 10

internal suspend fun fetchTop10Matching(
    availabilityFilter: AvailabilityFilter,
    fetchPage: suspend (Int) -> List<UnifiedMediaItem>
): List<UnifiedMediaItem> = collectPages(availabilityFilter, TOP_N, FILTERED_PAGE_LIMIT, fetchPage).take(TOP_N)

internal suspend fun fetchCuratedPool(
    availabilityFilter: AvailabilityFilter,
    fetchPage: suspend (Int) -> List<UnifiedMediaItem>
): List<UnifiedMediaItem> =
    collectPages(availabilityFilter, CURATED_ROW_SIZE, CURATED_PAGE_LIMIT, fetchPage).take(CURATED_ROW_SIZE)

/** Keep the entire last page so genre ranking can select from the full candidate pool. */
internal suspend fun fetchGenrePool(
    availabilityFilter: AvailabilityFilter,
    fetchPage: suspend (Int) -> List<UnifiedMediaItem>
): List<UnifiedMediaItem> = collectPages(availabilityFilter, CURATED_ROW_SIZE, FILTERED_PAGE_LIMIT, fetchPage)

private suspend fun collectPages(
    filter: AvailabilityFilter,
    minimum: Int,
    filteredPages: Int,
    fetchPage: suspend (Int) -> List<UnifiedMediaItem>
): List<UnifiedMediaItem> {
    val pageLimit = if (filter == AvailabilityFilter.ALL) 1 else filteredPages
    val result = ArrayList<UnifiedMediaItem>(minimum)
    val seen = mutableSetOf<String>()
    var page = 1
    while (page <= pageLimit && result.size < minimum) {
        val items = fetchPage(page++)
        if (items.isEmpty()) break
        for (item in items) {
            if (filter.matches(item) && seen.add("${item.mediaType}_${item.tmdbId}_${item.id}")) result.add(item)
        }
    }
    return result
}

internal fun isReleasedOnOrBefore(dateStr: String?, cutoff: LocalDate): Boolean {
    val prefix = dateStr?.trim()?.take(ISO_DATE_LENGTH) ?: return false
    return try {
        !LocalDate.parse(prefix).isAfter(cutoff)
    } catch (_: DateTimeParseException) {
        // Providers can omit the date or supply an incomplete date for an upcoming title.
        false
    }
}
