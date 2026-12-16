package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.PlaybackSessionData

typealias SkipSegmentType = com.seerflix.tv.core.model.SkipSegmentType
typealias SkipSegment = com.seerflix.tv.core.model.SkipSegment

private const val BUILT_IN_SEGMENTS = 3

object AutoSkipHelper {
    /**
     * Evaluates whether an intro/recap segment should auto-skip right now.
     * Prevents skip-loops if the user already auto-skipped this segment for [itemId]
     * (e.g. if they manually undo or rewind back into the segment).
     */
    fun shouldAutoSkip(
        enabled: Boolean,
        isTrailer: Boolean,
        itemId: String?,
        currentTicks: Long,
        startTicks: Long?,
        endTicks: Long?,
        alreadySkippedItemId: String?
    ): Boolean {
        if (!enabled || isTrailer || itemId.isNullOrBlank()) return false
        if (startTicks == null || endTicks == null) return false
        return alreadySkippedItemId != itemId && currentTicks in startTicks until endTicks
    }

    /**
     * Every skippable segment of [session], sorted by start. Credits are included only when their end
     * is known, since "Skip Credits" needs somewhere to land (a post-credits scene, or the very end).
     */
    fun segmentsOf(session: PlaybackSessionData): List<SkipSegment> {
        if (session.isTrailer || session.isCinemaIntro || session.isLiveTv) return emptyList()
        val list = ArrayList<SkipSegment>(BUILT_IN_SEGMENTS + session.extraSkipSegments.size)
        fun add(type: SkipSegmentType, start: Long?, end: Long?) {
            if (start != null && end != null && end > start) list += SkipSegment(type, start, end)
        }
        add(SkipSegmentType.RECAP, session.recapStartTicks, session.recapEndTicks)
        add(SkipSegmentType.INTRO, session.introStartTicks, session.introEndTicks)
        add(SkipSegmentType.CREDITS, session.creditsStartTicks, session.creditsEndTicks)
        session.extraSkipSegments.forEach { if (it.endTicks > it.startTicks) list += it }
        return list.sortedBy { it.startTicks }
    }

    /**
     * The segment that should offer a "Skip …" button at [positionTicks], or null.
     * Credits only offer a button when nothing plays next ([hasUpNext] false); otherwise the
     * Up Next card owns the end of the video.
     */
    fun activeSkipSegment(
        segments: List<SkipSegment>,
        positionTicks: Long,
        hasUpNext: Boolean
    ): SkipSegment? = segments.firstOrNull { segment ->
        positionTicks in segment && !(segment.type == SkipSegmentType.CREDITS && hasUpNext)
    }

    /**
     * The segment to skip automatically at [positionTicks], or null. Recaps follow [autoSkipRecap],
     * intros [autoSkipIntro], commercials and previews [autoSkipCommercials]. Credits are never auto-skipped (Up Next
     * handles them). A segment in [alreadySkipped] (see [SkipSegment.key]) is never skipped twice, so
     * rewinding into it after an Undo plays it.
     */
    fun autoSkipCandidate(
        itemId: String?,
        segments: List<SkipSegment>,
        positionTicks: Long,
        autoSkipIntro: Boolean,
        autoSkipRecap: Boolean,
        alreadySkipped: Set<String>,
        autoSkipCommercials: Boolean = autoSkipIntro
    ): SkipSegment? {
        if (itemId.isNullOrBlank()) return null
        return segments.firstOrNull { segment ->
            val enabled = when (segment.type) {
                SkipSegmentType.RECAP -> autoSkipRecap
                SkipSegmentType.INTRO -> autoSkipIntro
                SkipSegmentType.COMMERCIAL, SkipSegmentType.PREVIEW -> autoSkipCommercials
                SkipSegmentType.CREDITS -> false
            }
            enabled && positionTicks in segment && segment.key(itemId) !in alreadySkipped
        }
    }
}
