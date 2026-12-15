package com.seerflix.tv.feature.iptv

import com.seerflix.tv.core.iptv.IptvCategory
import com.seerflix.tv.core.iptv.IptvChannel
import com.seerflix.tv.core.iptv.IptvPlayable
import com.seerflix.tv.core.iptv.IptvRepository
import com.seerflix.tv.core.iptv.IptvSection
import com.seerflix.tv.core.iptv.isAdultCategoryName

internal fun IptvChannel.toPlayable() = IptvPlayable(
    kind = IptvSection.LIVE,
    id = streamId,
    title = name,
    imageUrl = logoUrl,
    channelNumber = number,
    hasArchive = hasArchive
)

internal class ChannelVisibility(
    categories: List<IptvCategory>,
    private val hidden: Set<String>,
    private val hideAdult: Boolean
) {
    private val excluded = categories.filter { category ->
        IptvRepository.categoryKey(IptvSection.LIVE, category.id) in hidden ||
            (hideAdult && isAdultCategoryName(category.name))
    }.mapTo(hashSetOf()) { it.id }

    val groups = categories.filterNot { it.id in excluded }.distinctBy { it.id }

    fun allows(channel: IptvChannel): Boolean {
        val id = channel.categoryId
        if (id != null && (
                id in excluded ||
                    (hidden.isNotEmpty() && IptvRepository.categoryKey(IptvSection.LIVE, id) in hidden)
                )
        ) {
            return false
        }
        return !hideAdult || !isAdultCategoryName(channel.name)
    }
}

internal fun List<IptvChannel>.numberedQueue(
    number: Int,
    allowed: (IptvChannel) -> Boolean
): Pair<List<IptvPlayable>, Int>? {
    if (none { it.number == number && allowed(it) }) return null
    val items = asSequence().filter(allowed).distinctBy { it.streamId }
        .sortedBy { if (it.number > 0) it.number else Int.MAX_VALUE }
        .map { it.toPlayable() }.toList()
    val index = items.indexOfFirst { it.channelNumber == number }
    return if (index >= 0) items to index else null
}
