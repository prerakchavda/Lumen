package com.seerflix.tv.feature.iptv

/** Scan once without allocating a category list and a filtered copy of the entire catalogue. */
internal fun visibleCategoryCounts(ids: Sequence<String?>, hidden: (String?) -> Boolean): Map<String, Int> {
    val counts = HashMap<String, Int>()
    var total = 0
    for (id in ids) {
        if (hidden(id)) continue
        total++
        if (id != null) counts[id] = (counts[id] ?: 0) + 1
    }
    counts[IptvVirtualCategory.ALL] = total
    return counts
}
