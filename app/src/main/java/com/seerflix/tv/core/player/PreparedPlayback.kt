package com.seerflix.tv.core.player

import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinMediaSegmentDto
import kotlinx.coroutines.Deferred

/** Intro / recap / credits / commercial / preview markers (Jellyfin media segments). Not needed for the first frame. */
data class PlaybackSegments(
    val introStartTicks: Long? = null,
    val introEndTicks: Long? = null,
    val recapStartTicks: Long? = null,
    val recapEndTicks: Long? = null,
    val creditsStartTicks: Long? = null,
    val creditsEndTicks: Long? = null,
    val extraSegments: List<SkipSegment> = emptyList()
) {
    fun applyTo(session: PlaybackSessionData): PlaybackSessionData = session.copy(
        introStartTicks = introStartTicks,
        introEndTicks = introEndTicks,
        recapStartTicks = recapStartTicks,
        recapEndTicks = recapEndTicks,
        creditsStartTicks = creditsStartTicks,
        creditsEndTicks = creditsEndTicks,
        extraSkipSegments = extraSegments
    )

    companion object {
        fun from(segments: List<JellyfinMediaSegmentDto>): PlaybackSegments {
            val valid = segments.filter { it.endTicks > it.startTicks }
            val intro = valid.firstOrNull { it.type.equals("Intro", ignoreCase = true) }
            val recap = valid.firstOrNull { it.type.equals("Recap", ignoreCase = true) }
            val credits = valid.firstOrNull {
                it.type.equals("Outro", ignoreCase = true) || it.type.equals("Credits", ignoreCase = true)
            }
            val extras = valid.mapNotNull { dto ->
                val type = when {
                    dto.type.equals("Commercial", ignoreCase = true) -> SkipSegmentType.COMMERCIAL
                    dto.type.equals("Preview", ignoreCase = true) -> SkipSegmentType.PREVIEW
                    else -> null
                } ?: return@mapNotNull null
                SkipSegment(type, dto.startTicks, dto.endTicks)
            }.sortedBy { it.startTicks }
            return PlaybackSegments(
                introStartTicks = intro?.startTicks,
                introEndTicks = intro?.endTicks,
                recapStartTicks = recap?.startTicks,
                recapEndTicks = recap?.endTicks,
                creditsStartTicks = credits?.startTicks,
                creditsEndTicks = credits?.endTicks,
                extraSegments = extras
            )
        }

        fun of(session: PlaybackSessionData) = PlaybackSegments(
            introStartTicks = session.introStartTicks,
            introEndTicks = session.introEndTicks,
            recapStartTicks = session.recapStartTicks,
            recapEndTicks = session.recapEndTicks,
            creditsStartTicks = session.creditsStartTicks,
            creditsEndTicks = session.creditsEndTicks,
            extraSegments = session.extraSkipSegments
        )
    }
}

/** The episode that follows the one being played ("Up Next"). Only needed near the end. */
data class NextEpisodeInfo(val id: String, val title: String) {
    companion object {
        fun of(item: JellyfinItemDto) = NextEpisodeInfo(
            id = item.id,
            title = "S${item.parentIndexNumber ?: 1}:E${item.indexNumber ?: 0} • ${item.name}"
        )
    }
}

/**
 * A playback session that is ready to start, plus the data that is fetched in the background so
 * it doesn't delay the first frame. A deferred completes with `null` when its lookup failed
 * (as opposed to "there is none", e.g. [PlaybackSegments] with no markers / a null next episode
 * inside a successful [NextEpisodeLookup]).
 */
class PreparedPlayback(
    val session: PlaybackSessionData,
    /** Frame rate of the primary video stream per Jellyfin's metadata, for early display-mode matching. */
    val videoFrameRate: Float?,
    val segments: Deferred<PlaybackSegments?>?,
    val nextEpisode: Deferred<NextEpisodeLookup?>?,
    /** Maximum linear PCM channel count supported by the active HDMI / TV audio sink. */
    val maxPcmChannels: Int = 8
)

/** Wrapper so a successful "no next episode" (null [next]) differs from a failed lookup. */
data class NextEpisodeLookup(val next: NextEpisodeInfo?)

/** Live player state included in Jellyfin `/Sessions/Playing*` progress reports. */
data class PlaybackReportState(
    val playMethod: String? = null,
    val audioStreamIndex: Int? = null,
    val subtitleStreamIndex: Int? = null,
    val isMuted: Boolean? = null,
    val volumeLevel: Int? = null,
    val playbackRate: Float? = null
)
