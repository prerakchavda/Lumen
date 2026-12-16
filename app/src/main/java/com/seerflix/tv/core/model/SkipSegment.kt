package com.seerflix.tv.core.model

import androidx.compose.runtime.Immutable

enum class SkipSegmentType(val label: String) {
    RECAP("Recap"),
    INTRO("Intro"),
    CREDITS("Credits"),
    COMMERCIAL("Commercial"),
    PREVIEW("Preview")
}

/** One skippable stretch of a video, in Jellyfin ticks (100 ns). */
@Immutable
data class SkipSegment(
    val type: SkipSegmentType,
    val startTicks: Long,
    val endTicks: Long
) {
    /** Stable per item, so a segment that was auto-skipped once is never auto-skipped again. */
    fun key(itemId: String): String = "$itemId:${type.name}:$startTicks"

    operator fun contains(ticks: Long): Boolean = ticks in startTicks until endTicks
}
