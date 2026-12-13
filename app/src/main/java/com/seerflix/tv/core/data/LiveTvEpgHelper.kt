package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvProgram

/**
 * Pure time-grid math and channel-surfing helpers for Live TV EPG & in-player channel switching.
 */
object LiveTvEpgHelper {

    const val HALF_HOUR_MS: Long = 30L * 60_000L
    const val GRID_SLOTS: Int = 6 // 3 hours visible per page (6 × 30 min)
    const val GRID_WINDOW_MS: Long = HALF_HOUR_MS * GRID_SLOTS
    /** How far the grid moves when focus runs off its left / right edge (half the window). */
    const val SCROLL_SLOTS: Int = GRID_SLOTS / 2
    /** The guide loads 36 hours; the last window still has to start inside it. */
    const val MAX_WINDOW_OFFSET_SLOTS: Int = 66

    /** Colour family of a programme in the guide (TiviMate / YouTube TV style category tint). */
    enum class ProgramCategory { MOVIE, SPORTS, NEWS, KIDS, OTHER }

    fun categoryOf(program: LiveTvProgram?): ProgramCategory = when {
        program == null -> ProgramCategory.OTHER
        program.isSports -> ProgramCategory.SPORTS
        program.isKids -> ProgramCategory.KIDS
        program.isNews -> ProgramCategory.NEWS
        program.isMovie -> ProgramCategory.MOVIE
        else -> ProgramCategory.OTHER
    }

    /**
     * The channel the number typed so far points at: an exact number first ("7" = channel 7,
     * "007" = channel 7), else the first channel whose number starts with the digits, so the
     * overlay can preview "CH 20_ → 201 ESPN" while the user is still typing.
     */
    fun channelForNumber(channels: List<LiveTvChannel>, digits: String, allowPrefix: Boolean = false): LiveTvChannel? {
        val typed = digits.trim()
        if (typed.isEmpty()) return null
        val exact = channels.firstOrNull { it.number.equals(typed, ignoreCase = true) }
            ?: channels.firstOrNull { ch ->
                val n = ch.number?.trim()?.trimStart('0') ?: return@firstOrNull false
                n.isNotEmpty() && n.equals(typed.trimStart('0'), ignoreCase = true)
            }
        if (exact != null || !allowPrefix) return exact
        return channels.firstOrNull { it.number?.startsWith(typed) == true }
    }

    /** Fraction (0..1) of the grid window where [nowMs] falls, or null when it is outside it. */
    fun nowLineFraction(windowStartMs: Long, nowMs: Long): Float? {
        if (nowMs < windowStartMs || nowMs >= windowStartMs + GRID_WINDOW_MS) return null
        return ((nowMs - windowStartMs).toFloat() / GRID_WINDOW_MS.toFloat()).coerceIn(0f, 1f)
    }

    /** Half-hour slots from [baseWindowStartMs] to the slot holding [targetMs], within the loaded guide. */
    fun slotOffsetFor(baseWindowStartMs: Long, targetMs: Long): Int =
        (Math.floorDiv(targetMs - baseWindowStartMs, HALF_HOUR_MS)).toInt().coerceIn(0, MAX_WINDOW_OFFSET_SLOTS)

    /** Next local [hour]:00 at or after [nowMs] (today if it is still ahead, else tomorrow). */
    fun nextLocalHour(nowMs: Long, hour: Int, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long {
        val now = java.time.Instant.ofEpochMilli(nowMs).atZone(zone)
        var target = now.toLocalDate().atTime(hour, 0).atZone(zone)
        if (!target.isAfter(now)) target = target.plusDays(1)
        return target.toInstant().toEpochMilli()
    }

    /** Local [hour]:00 tomorrow. */
    fun tomorrowAt(nowMs: Long, hour: Int, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long {
        val now = java.time.Instant.ofEpochMilli(nowMs).atZone(zone)
        return now.toLocalDate().plusDays(1).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    }

    /** [channels] the profile watched lately, most recent first (ids that left the lineup are skipped). */
    fun recentChannels(channels: List<LiveTvChannel>, recentIds: List<String>): List<LiveTvChannel> {
        if (recentIds.isEmpty()) return emptyList()
        val byId = channels.associateBy { it.id }
        return recentIds.mapNotNull { byId[it] }
    }

    /** Provider groups across the lineup, in lineup order; empty when there are fewer than two. */
    fun channelGroups(channels: List<LiveTvChannel>): List<String> {
        val groups = LinkedHashSet<String>()
        channels.forEach { groups.addAll(it.groups) }
        return if (groups.size >= 2) groups.toList() else emptyList()
    }

    enum class OnNowSection { RECENT, FAVORITES, SPORTS, MOVIES, NEWS, KIDS, ALL }

    /**
     * "What's on" hub rows (Plex / Channels DVR style): recently watched, favourites, then what
     * is airing right now by category, then every channel. Empty rows are left out.
     */
    fun onNowSections(
        channels: List<LiveTvChannel>,
        nowMs: Long,
        recentIds: List<String> = emptyList()
    ): List<Pair<OnNowSection, List<LiveTvChannel>>> {
        val live = channels.map { ch ->
            val (cur, nxt) = nowAndNext(ch, nowMs)
            if (cur == ch.currentProgram && nxt == ch.nextProgram) ch else ch.copy(currentProgram = cur, nextProgram = nxt)
        }
        fun airing(category: ProgramCategory) = live.filter { categoryOf(it.currentProgram) == category }
        return listOf(
            OnNowSection.RECENT to recentChannels(live, recentIds),
            OnNowSection.FAVORITES to live.filter { it.isFavorite },
            OnNowSection.SPORTS to airing(ProgramCategory.SPORTS),
            OnNowSection.MOVIES to airing(ProgramCategory.MOVIE),
            OnNowSection.NEWS to airing(ProgramCategory.NEWS),
            OnNowSection.KIDS to airing(ProgramCategory.KIDS),
            OnNowSection.ALL to live
        ).filter { it.second.isNotEmpty() }
    }

    data class EpgCell(
        val program: LiveTvProgram?,
        val startMs: Long,
        val endMs: Long,
        val weightFraction: Float,
        val isCurrent: Boolean
    )

    /**
     * Floor [epochMs] down to the nearest half-hour boundary in local time (e.g. 14:22 -> 14:00,
     * 14:45 -> 14:30), so zones with a :15/:45 UTC offset still get :00/:30 slots.
     */
    fun floorToHalfHour(epochMs: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Long {
        if (epochMs <= 0L) return 0L
        val offset = zone.getOffset(epochMs).toLong()
        return Math.floorDiv(epochMs + offset, HALF_HOUR_MS) * HALF_HOUR_MS - offset
    }

    /**
     * "start - end" of [program] in [timeFmt] (the guide passes one that follows the TV's
     * 12/24-hour setting and the app language); the programme's preformatted label when it has
     * no times.
     */
    fun timeRangeLabel(program: LiveTvProgram, timeFmt: java.time.format.DateTimeFormatter): String =
        if (program.startMs > 0L && program.endMs > 0L) {
            "${timeFmt.format(java.time.Instant.ofEpochMilli(program.startMs))} - " +
                timeFmt.format(java.time.Instant.ofEpochMilli(program.endMs))
        } else {
            program.timeRangeLabel
        }

    /** Returns the [GRID_SLOTS] half-hour start timestamps starting at [windowStartMs]. */
    fun timeSlots(windowStartMs: Long): List<Long> =
        (0 until GRID_SLOTS).map { windowStartMs + it * HALF_HOUR_MS }

    /**
     * Projects [channel]'s chronological programs onto the `[windowStartMs, windowStartMs + GRID_WINDOW_MS]`
     * time window, filling gaps with placeholder cells (`program == null`) so every row spans 100% width.
     */
    /**
     * What is on [channel] now and next at [nowMs]. The channel's currentProgram / nextProgram
     * are fixed when the guide loads, so a guide left open would keep showing (and recording)
     * a programme that already ended.
     */
    fun nowAndNext(channel: LiveTvChannel, nowMs: Long): Pair<LiveTvProgram?, LiveTvProgram?> {
        val current = channel.programs.firstOrNull { nowMs >= it.startMs && nowMs < it.endMs }
            ?: channel.currentProgram?.takeIf { it.endMs <= 0L || it.endMs > nowMs }
        val nextStart = current?.endMs?.takeIf { it > 0L } ?: nowMs
        val next = channel.programs.firstOrNull { it.startMs >= nextStart && it.id != current?.id }
            ?: channel.nextProgram?.takeIf { it.id != current?.id && (it.endMs <= 0L || it.endMs > nowMs) }
        return current to next
    }

    fun cellsForWindow(
        channel: LiveTvChannel,
        windowStartMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): List<EpgCell> {
        val windowEndMs = windowStartMs + GRID_WINDOW_MS
        val totalSpan = GRID_WINDOW_MS.toFloat()
        val source = if (channel.programs.isNotEmpty()) {
            channel.programs
        } else {
            listOfNotNull(channel.currentProgram, channel.nextProgram)
        }
        val overlapping = source
            .filter { it.endMs > windowStartMs && it.startMs < windowEndMs && it.endMs > it.startMs }
            .sortedBy { it.startMs }

        if (overlapping.isEmpty()) {
            return listOf(
                EpgCell(
                    program = channel.currentProgram?.takeIf { nowMs in windowStartMs..windowEndMs },
                    startMs = windowStartMs,
                    endMs = windowEndMs,
                    weightFraction = 1f,
                    isCurrent = nowMs in windowStartMs until windowEndMs
                )
            )
        }

        val cells = mutableListOf<EpgCell>()
        var cursor = windowStartMs
        for (prog in overlapping) {
            val clippedStart = prog.startMs.coerceAtLeast(windowStartMs)
            val clippedEnd = prog.endMs.coerceAtMost(windowEndMs)
            if (clippedEnd <= cursor) continue
            if (clippedStart > cursor) {
                val gapWeight = ((clippedStart - cursor) / totalSpan).coerceAtLeast(0.04f)
                cells += EpgCell(
                    program = null,
                    startMs = cursor,
                    endMs = clippedStart,
                    weightFraction = gapWeight,
                    isCurrent = false
                )
            }
            val effStart = clippedStart.coerceAtLeast(cursor)
            val progWeight = ((clippedEnd - effStart) / totalSpan).coerceAtLeast(0.06f)
            cells += EpgCell(
                program = prog,
                startMs = effStart,
                endMs = clippedEnd,
                weightFraction = progWeight,
                isCurrent = nowMs in prog.startMs until prog.endMs
            )
            cursor = clippedEnd
        }
        if (cursor < windowEndMs) {
            val tailWeight = ((windowEndMs - cursor) / totalSpan).coerceAtLeast(0.04f)
            cells += EpgCell(
                program = null,
                startMs = cursor,
                endMs = windowEndMs,
                weightFraction = tailWeight,
                isCurrent = false
            )
        }
        return cells
    }

    /**
     * Wraps channel surfing by [delta] (+1 for channel up/next, -1 for channel down/previous).
     * Returns `null` if [channels] is empty or has only the current channel.
     */
    fun nextChannelId(
        channels: List<LiveTvChannel>,
        currentChannelId: String?,
        delta: Int
    ): LiveTvChannel? {
        if (channels.size <= 1) return null
        val curIndex = channels.indexOfFirst { it.id == currentChannelId }
        val targetIndex = if (curIndex < 0) {
            if (delta >= 0) 0 else channels.lastIndex
        } else {
            ((curIndex + delta) % channels.size + channels.size) % channels.size
        }
        return channels[targetIndex]
    }

    // ---- Hidden channels ----

    /**
     * [channels] without the ones in [hiddenIds]. [keepId] (e.g. the channel playing now) stays
     * even when hidden, so surfing from a hidden channel still has a starting point.
     */
    fun visibleChannels(
        channels: List<LiveTvChannel>,
        hiddenIds: Collection<String>,
        keepId: String? = null
    ): List<LiveTvChannel> =
        if (hiddenIds.isEmpty()) channels
        else channels.filter { it.id !in hiddenIds || it.id == keepId }

    // ---- Guide search ----

    /** One search result: a programme on [channel], or the channel itself when [program] is null. */
    data class GuideSearchHit(val channel: LiveTvChannel, val program: LiveTvProgram?)

    private val DIACRITICS = Regex("\\p{Mn}+")

    /** Lower case without accents, so "pokemon" finds "Pokémon". */
    fun normalizeForSearch(text: String): String =
        java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase(java.util.Locale.ROOT)
            .trim()

    /**
     * Searches the loaded guide for [query]: channels by name or number first, then programmes
     * (title or episode title) on now, then upcoming ones by start time. Programmes that already
     * ended are left out, and each programme appears once.
     */
    fun searchGuide(
        channels: List<LiveTvChannel>,
        query: String,
        nowMs: Long,
        limit: Int = 60
    ): List<GuideSearchHit> {
        val q = normalizeForSearch(query)
        if (q.length < 2 && q.none { it.isDigit() }) return emptyList()
        val channelHits = channels.filter { ch ->
            normalizeForSearch(ch.name).contains(q) || (ch.number != null && ch.number.trim() == q)
        }.map { GuideSearchHit(it, null) }

        val seen = HashSet<String>()
        val programmeHits = ArrayList<GuideSearchHit>()
        channels.forEach { ch ->
            val programs = if (ch.programs.isNotEmpty()) ch.programs else listOfNotNull(ch.currentProgram, ch.nextProgram)
            programs.forEach { p ->
                val over = p.endMs in 1..nowMs
                if (!over && seen.add(ch.id + "|" + p.id) &&
                    (normalizeForSearch(p.title).contains(q) ||
                        p.episodeTitle?.let { normalizeForSearch(it).contains(q) } == true)
                ) {
                    programmeHits += GuideSearchHit(ch, p)
                }
            }
        }
        val (onNow, upcoming) = programmeHits.partition { it.program!!.startMs <= nowMs }
        return (channelHits + onNow + upcoming.sortedBy { it.program!!.startMs }).take(limit)
    }

    // ---- Reminders ----

    /** How long before a programme starts its reminder pops up. */
    const val REMINDER_LEAD_MS: Long = 60_000L

    /** Reminders whose programme starts within [leadMs] (or has started and not ended yet). */
    fun dueReminders(
        reminders: List<com.seerflix.tv.core.model.LiveTvReminder>,
        nowMs: Long,
        leadMs: Long = REMINDER_LEAD_MS
    ): List<com.seerflix.tv.core.model.LiveTvReminder> =
        reminders.filter {
            it.startMs - leadMs <= nowMs &&
                com.seerflix.tv.core.model.UserProfile.reminderStillUseful(it, nowMs)
        }.sortedBy { it.startMs }

    /** True when [program] hasn't started yet, so a reminder makes sense. */
    fun canRemind(program: LiveTvProgram?, nowMs: Long): Boolean =
        program != null && program.startMs > nowMs

    // ---- Multiview ----

    /** Most tiles Multiview ever shows (3 × 3); the TV's decoders may allow fewer. */
    const val MULTIVIEW_MAX_TILES: Int = 9

    /** Columns × rows for [count] tiles: 1 → 1×1, 2 → 2×1, 3–4 → 2×2, 5–6 → 3×2, 7–9 → 3×3. */
    fun multiviewGrid(count: Int): Pair<Int, Int> = when {
        count <= 1 -> 1 to 1
        count == 2 -> 2 to 1
        count <= 4 -> 2 to 2
        count <= 6 -> 3 to 2
        else -> 3 to 3
    }

    /**
     * How many tiles this TV can play at once: what its H.264 decoder says it can run side by side
     * (one kept free for the rest of the system), between 2 and [MULTIVIEW_MAX_TILES]. [decoderInstances]
     * null (unknown) allows 4, the old fixed limit.
     */
    fun multiviewCapacity(decoderInstances: Int?): Int = when {
        decoderInstances == null || decoderInstances <= 0 -> 4
        else -> (decoderInstances - 1).coerceIn(2, MULTIVIEW_MAX_TILES)
    }

    /** Largest video size worth decoding in a tile when [count] tiles share a 1080p screen. */
    fun multiviewTileVideoSize(count: Int): Pair<Int, Int> {
        val (cols, rows) = multiviewGrid(count)
        return when {
            cols <= 1 -> 1920 to 1080
            cols == 2 && rows <= 2 -> 1280 to 720
            else -> 854 to 480
        }
    }
}
