package com.seerflix.tv.feature.iptv

import com.seerflix.tv.core.model.MINUTES_PER_HOUR
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE

internal const val GUIDE_SLOT_MINUTES = 30
internal const val GUIDE_SLOT_SECONDS = GUIDE_SLOT_MINUTES * SECONDS_PER_MINUTE
internal const val GUIDE_SPAN_MIN = 12 * MINUTES_PER_HOUR

/** Both guides show the previous half-hour slot first. Returns epoch seconds. */
internal fun guideWindowStart(nowMs: Long): Long {
    val currentSlot = nowMs / MS_PER_SECOND / GUIDE_SLOT_SECONDS
    return (currentSlot - 1) * GUIDE_SLOT_SECONDS
}
