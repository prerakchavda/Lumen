package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.LiveChannelGroup
import com.seerflix.tv.core.model.LiveChannelSort
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvLayout
import com.seerflix.tv.core.model.LiveTvProgram

/**
 * The profile's arrangement of the Live TV lineup ([LiveTvLayout]): guide time offsets, merged
 * duplicates, channel order and groups (provider + custom). Pure functions, shared by the guide,
 * the player's channel list / surfing, Multiview and search.
 */
object LiveTvLineup {

    const val CUSTOM_PREFIX = "c:"
    const val PROVIDER_PREFIX = "p:"
    /** Guide offsets are limited to ±12 hours, in 15-minute steps in the UI. */
    const val MAX_EPG_OFFSET_MINUTES = 12 * 60

    fun customKey(groupId: String) = CUSTOM_PREFIX + groupId
    fun providerKey(name: String) = PROVIDER_PREFIX + name

    /** One entry of the guide's group list. */
    data class GuideGroup(
        val key: String,
        val name: String,
        val isCustom: Boolean,
        val hidden: Boolean,
        val channelCount: Int
    )

    /** Offsets, merged duplicates and order applied to [channels] (as loaded from the server). */
    fun arrange(
        channels: List<LiveTvChannel>,
        layout: LiveTvLayout,
        nowMs: Long = System.currentTimeMillis()
    ): List<LiveTvChannel> {
        if (channels.isEmpty()) return channels
        var list = if (layout.epgOffsetMinutes.isEmpty()) channels
        else channels.map { ch -> withEpgOffset(ch, layout.epgOffsetMinutes[ch.id] ?: 0, nowMs) }
        if (layout.mergeDuplicates) list = mergeDuplicates(list)
        return sort(list, layout)
    }

    // ---- Guide time offset ----

    /** [channel] with every programme moved by [minutes] (current / next recomputed for [nowMs]). */
    fun withEpgOffset(channel: LiveTvChannel, minutes: Int, nowMs: Long = System.currentTimeMillis()): LiveTvChannel {
        val clamped = minutes.coerceIn(-MAX_EPG_OFFSET_MINUTES, MAX_EPG_OFFSET_MINUTES)
        if (clamped == 0) return channel
        val delta = clamped * 60_000L
        fun LiveTvProgram.shifted() = copy(
            startMs = if (startMs > 0L) startMs + delta else startMs,
            endMs = if (endMs > 0L) endMs + delta else endMs
        )
        val shifted = channel.copy(
            programs = channel.programs.map { it.shifted() },
            currentProgram = channel.currentProgram?.shifted(),
            nextProgram = channel.nextProgram?.shifted(),
            epgOffsetMinutes = clamped
        )
        val (cur, nxt) = LiveTvEpgHelper.nowAndNext(shifted, nowMs)
        return shifted.copy(currentProgram = cur, nextProgram = nxt)
    }

    /** [current] with [channelId]'s offset set to [minutes] (0 removes it). */
    fun withOffset(current: Map<String, Int>, channelId: String, minutes: Int): Map<String, Int> {
        val m = minutes.coerceIn(-MAX_EPG_OFFSET_MINUTES, MAX_EPG_OFFSET_MINUTES)
        return if (m == 0) current - channelId else current + (channelId to m)
    }

    // ---- Duplicates ----

    private val DIACRITICS = Regex("\\p{Mn}+")
    private val QUALITY_TOKENS = setOf(
        "hd", "fhd", "uhd", "sd", "hq", "lq", "4k", "8k", "hevc", "h265", "h264", "x265", "x264",
        "1080p", "1080i", "720p", "2160p", "576p", "480p", "50fps", "60fps", "hdr", "backup", "raw"
    )
    private val NON_WORD = Regex("[^\\p{L}\\p{N}+]+")

    /**
     * What two copies of one channel have in common: the name in lower case without accents,
     * punctuation and quality tags ("ESPN HD", "ESPN (FHD)", "espn" → "espn"). Region prefixes
     * and "+1" stay, so "US: ESPN" / "ESPN 2" / "ITV +1" remain their own channels.
     */
    fun duplicateKey(name: String): String {
        val plain = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase(java.util.Locale.ROOT)
        return plain.split(NON_WORD)
            .filter { it.isNotEmpty() && it !in QUALITY_TOKENS }
            .joinToString(" ")
            .ifEmpty { plain.trim() }
    }

    /**
     * One entry per channel name: the copy that is a favourite, else has the most guide data,
     * else the lowest number becomes the entry; the others are kept as [LiveTvChannel.alternateIds]
     * (tried when it won't play). The entry sits where the first copy was.
     */
    fun mergeDuplicates(channels: List<LiveTvChannel>): List<LiveTvChannel> {
        val byKey = LinkedHashMap<String, MutableList<LiveTvChannel>>()
        channels.forEach { ch -> byKey.getOrPut(duplicateKey(ch.name)) { mutableListOf() } += ch }
        if (byKey.size == channels.size) return channels
        return byKey.values.map { copies ->
            if (copies.size == 1) return@map copies[0]
            val primary = copies.sortedWith(
                compareByDescending<LiveTvChannel> { it.isFavorite }
                    .thenByDescending { it.programs.size }
                    .thenBy { numberValue(it.number) ?: Double.MAX_VALUE }
            ).first()
            val others = copies.filter { it !== primary }
            val withGuide = if (primary.programs.isNotEmpty()) primary
            else others.firstOrNull { it.programs.isNotEmpty() } ?: primary
            primary.copy(
                programs = withGuide.programs,
                currentProgram = primary.currentProgram ?: withGuide.currentProgram,
                nextProgram = primary.nextProgram ?: withGuide.nextProgram,
                logoUrl = primary.logoUrl ?: others.firstNotNullOfOrNull { it.logoUrl },
                isFavorite = copies.any { it.isFavorite },
                groups = copies.flatMap { it.groups }.distinct(),
                alternateIds = (primary.alternateIds + others.flatMap { it.allIds }).distinct()
            )
        }
    }

    /** The lineup entry that is (or merged) [channelId]. */
    fun find(channels: List<LiveTvChannel>, channelId: String?): LiveTvChannel? {
        if (channelId == null) return null
        return channels.firstOrNull { it.id == channelId }
            ?: channels.firstOrNull { channelId in it.alternateIds }
    }

    // ---- Order ----

    /** Channel number as a number ("7" → 7, "7.1" → 7.1), or null. */
    fun numberValue(number: String?): Double? = number?.trim()?.toDoubleOrNull()

    fun sort(channels: List<LiveTvChannel>, layout: LiveTvLayout): List<LiveTvChannel> = when (layout.sort) {
        LiveChannelSort.PROVIDER -> channels
        LiveChannelSort.NUMBER -> channels.sortedWith(
            compareBy<LiveTvChannel> { numberValue(it.number) ?: Double.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
        LiveChannelSort.NAME -> {
            val collator = java.text.Collator.getInstance().apply { strength = java.text.Collator.PRIMARY }
            channels.sortedWith { a, b -> collator.compare(a.name, b.name) }
        }
        LiveChannelSort.CUSTOM -> orderBy(channels, layout.customOrder)
    }

    /** [channels] in [order] (ids, merged duplicates match too); channels not in it keep their place after. */
    fun orderBy(channels: List<LiveTvChannel>, order: List<String>): List<LiveTvChannel> {
        if (order.isEmpty()) return channels
        val rank = HashMap<String, Int>(order.size * 2)
        order.forEachIndexed { i, id -> rank.putIfAbsent(id, i) }
        fun rankOf(ch: LiveTvChannel): Int = ch.allIds.mapNotNull { rank[it] }.minOrNull() ?: Int.MAX_VALUE
        return channels.withIndex()
            .sortedWith(compareBy<IndexedValue<LiveTvChannel>> { rankOf(it.value) }.thenBy { it.index })
            .map { it.value }
    }

    /** [ids] with [id] moved [delta] places (clamped to the ends). */
    fun move(ids: List<String>, id: String, delta: Int): List<String> {
        val from = ids.indexOf(id)
        if (from < 0 || delta == 0) return ids
        val to = (from + delta).coerceIn(0, ids.lastIndex)
        if (to == from) return ids
        return ids.toMutableList().apply { add(to, removeAt(from)) }
    }

    // ---- Groups ----

    /**
     * Custom and provider groups for the filter list, in the profile's order: groups it arranged
     * first, then new custom groups, then provider groups as the lineup lists them. Provider
     * groups only appear when the lineup has at least two. Hidden ones only with [includeHidden].
     */
    fun groups(
        channels: List<LiveTvChannel>,
        layout: LiveTvLayout,
        includeHidden: Boolean = false
    ): List<GuideGroup> {
        val providerNames = LiveTvEpgHelper.channelGroups(channels)
        val all = LinkedHashMap<String, GuideGroup>()
        layout.customGroups.forEach { g ->
            val key = customKey(g.id)
            all[key] = GuideGroup(
                key = key,
                name = g.name,
                isCustom = true,
                hidden = key in layout.hiddenGroups,
                channelCount = channelsIn(key, channels, layout).size
            )
        }
        providerNames.forEach { name ->
            val key = providerKey(name)
            all[key] = GuideGroup(
                key = key,
                name = layout.groupNames[key]?.takeIf { it.isNotBlank() } ?: name,
                isCustom = false,
                hidden = key in layout.hiddenGroups,
                channelCount = channels.count { name in it.groups }
            )
        }
        val ordered = layout.groupOrder.mapNotNull { all[it] } +
            all.values.filter { it.key !in layout.groupOrder }
        return if (includeHidden) ordered else ordered.filterNot { it.hidden }
    }

    /** The channels of group [key]: a custom group in its own order, a provider group in lineup order. */
    fun channelsIn(key: String, channels: List<LiveTvChannel>, layout: LiveTvLayout): List<LiveTvChannel> {
        return if (key.startsWith(CUSTOM_PREFIX)) {
            val group = layout.customGroups.firstOrNull { customKey(it.id) == key } ?: return emptyList()
            group.channelIds.mapNotNull { find(channels, it) }.distinctBy { it.id }
        } else {
            val name = key.removePrefix(PROVIDER_PREFIX)
            channels.filter { name in it.groups }
        }
    }

    /** Display name of group [key] (custom or renamed provider group), or null if it is gone. */
    fun groupName(key: String?, channels: List<LiveTvChannel>, layout: LiveTvLayout): String? {
        if (key == null) return null
        return groups(channels, layout, includeHidden = true).firstOrNull { it.key == key }?.name
    }

    /** A new custom group id that isn't taken yet. */
    fun newGroupId(existing: List<LiveChannelGroup>, nowMs: Long = System.currentTimeMillis()): String {
        var id = java.lang.Long.toString(nowMs, 36)
        while (existing.any { it.id == id }) id += "x"
        return id
    }

    /** [layout] with [channelId] added to / removed from custom group [groupId]. */
    fun toggleInGroup(layout: LiveTvLayout, groupId: String, channelId: String): LiveTvLayout =
        layout.copy(customGroups = layout.customGroups.map { g ->
            if (g.id != groupId) g
            else if (channelId in g.channelIds) g.copy(channelIds = g.channelIds - channelId)
            else g.copy(channelIds = g.channelIds + channelId)
        })

    /** [layout] with group [key] moved [delta] places in the filter list. */
    fun moveGroup(layout: LiveTvLayout, channels: List<LiveTvChannel>, key: String, delta: Int): LiveTvLayout {
        val keys = groups(channels, layout, includeHidden = true).map { it.key }
        return layout.copy(groupOrder = move(keys, key, delta))
    }

    /** [layout] without custom group [key] (its order / hidden entries too). */
    fun deleteGroup(layout: LiveTvLayout, key: String): LiveTvLayout = layout.copy(
        customGroups = layout.customGroups.filterNot { customKey(it.id) == key },
        groupOrder = layout.groupOrder - key,
        hiddenGroups = layout.hiddenGroups - key
    )

    /** [layout] with group [key] renamed to [name] (a blank name restores a provider group's own). */
    fun renameGroup(layout: LiveTvLayout, key: String, name: String): LiveTvLayout {
        val trimmed = name.trim()
        return if (key.startsWith(CUSTOM_PREFIX)) {
            if (trimmed.isEmpty()) layout
            else layout.copy(customGroups = layout.customGroups.map { if (customKey(it.id) == key) it.copy(name = trimmed) else it })
        } else {
            layout.copy(groupNames = if (trimmed.isEmpty()) layout.groupNames - key else layout.groupNames + (key to trimmed))
        }
    }

    fun toggleGroupHidden(layout: LiveTvLayout, key: String): LiveTvLayout = layout.copy(
        hiddenGroups = if (key in layout.hiddenGroups) layout.hiddenGroups - key else layout.hiddenGroups + key
    )

    /**
     * [layout] with [channelId] moved [delta] places among [shown] (the channels on screen). In a
     * custom group the group's own order changes; otherwise the lineup switches to the custom
     * order, starting from what is on screen.
     */
    fun moveChannel(
        layout: LiveTvLayout,
        shown: List<LiveTvChannel>,
        all: List<LiveTvChannel>,
        channelId: String,
        delta: Int,
        groupKey: String?
    ): LiveTvLayout {
        if (groupKey != null && groupKey.startsWith(CUSTOM_PREFIX)) {
            return layout.copy(customGroups = layout.customGroups.map { g ->
                if (customKey(g.id) != groupKey) g
                else {
                    val ids = channelsIn(groupKey, all, layout).map { it.id }
                    g.copy(channelIds = move(ids, channelId, delta))
                }
            })
        }
        // Whole-lineup order: the full list as displayed, with the shown channels reordered among
        // themselves (a filter shows a subset; the others keep their places).
        val fullIds = all.map { it.id }
        val shownIds = shown.map { it.id }
        val movedShown = move(shownIds, channelId, delta)
        val shownSet = shownIds.toHashSet()
        val iter = movedShown.iterator()
        val newOrder = fullIds.map { id -> if (id in shownSet && iter.hasNext()) iter.next() else id }
        return layout.copy(sort = LiveChannelSort.CUSTOM, customOrder = newOrder)
    }
}
