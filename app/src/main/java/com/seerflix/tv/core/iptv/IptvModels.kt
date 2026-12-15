package com.seerflix.tv.core.iptv

import androidx.compose.runtime.Immutable
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.model.SECONDS_PER_MINUTE
import kotlinx.serialization.Serializable

/** An Xtream Codes login: the provider's server address plus the subscriber's username / password. */
@Immutable
data class IptvAccount(
    /** Normalised base URL, e.g. `http://line.example.com:8080` (no trailing slash, no path). */
    val serverUrl: String,
    val username: String,
    val password: String,
    /** Sent on every API call and stream; some providers only accept known players. Blank = default. */
    val userAgent: String = ""
) {
    val effectiveUserAgent: String get() = userAgent.ifBlank { DEFAULT_IPTV_USER_AGENT }
}

const val DEFAULT_IPTV_USER_AGENT = "Lumen/1.0 (Linux; Android TV) ExoPlayer"

/** What the provider says about the subscription (shown on the account card). */
@Immutable
data class IptvAccountInfo(
    val status: String,
    /** Epoch seconds; null = no expiry / unlimited. */
    val expiresAtEpochSec: Long?,
    val maxConnections: Int?,
    val activeConnections: Int?,
    /** e.g. ["m3u8", "ts"]; empty when the provider doesn't say. */
    val allowedOutputFormats: List<String>
)

enum class IptvSection { LIVE, MOVIES, SERIES }

@Serializable
@Immutable
data class IptvCategory(val id: String, val name: String)

@Serializable
@Immutable
data class IptvChannel(
    val streamId: Long,
    val number: Int,
    val name: String,
    val logoUrl: String?,
    val categoryId: String?,
    val epgChannelId: String?,
    /** Provider keeps a catch-up archive of this channel (days in [archiveDays]). */
    val hasArchive: Boolean,
    val archiveDays: Int
)

@Serializable
@Immutable
data class IptvMovie(
    val streamId: Long,
    val name: String,
    val posterUrl: String?,
    val categoryId: String?,
    val rating: Double?,
    val containerExtension: String,
    /** Epoch seconds the provider added it; used for "Recently added". */
    val addedEpochSec: Long?,
    /** TMDB id when the panel sends one; links the title to Lumen's details pages and fills gaps. */
    val tmdbId: Int? = null
)

@Immutable
data class IptvMovieDetail(
    val movie: IptvMovie,
    val plot: String?,
    val genre: String?,
    val director: String?,
    val cast: String?,
    val releaseDate: String?,
    val durationSec: Long?,
    val backdropUrl: String?,
    val youtubeTrailer: String?
)

@Serializable
@Immutable
data class IptvSeries(
    val seriesId: Long,
    val name: String,
    val coverUrl: String?,
    val categoryId: String?,
    val plot: String?,
    val genre: String?,
    val releaseDate: String?,
    val rating: Double?,
    val backdropUrl: String?,
    val lastModifiedEpochSec: Long?,
    /** TMDB id when the panel sends one. */
    val tmdbId: Int? = null
)

@Immutable
data class IptvEpisode(
    val id: Long,
    val seriesId: Long,
    val season: Int,
    val episodeNumber: Int,
    val title: String,
    val plot: String?,
    val imageUrl: String?,
    val durationSec: Long?,
    val containerExtension: String
)

@Immutable
data class IptvSeriesDetail(
    val series: IptvSeries,
    val cast: String?,
    val director: String?,
    /** Season number -> episodes, ascending. */
    val episodesBySeason: Map<Int, List<IptvEpisode>>
) {
    val seasons: List<Int> get() = episodesBySeason.keys.sorted()
}

@Immutable
data class IptvProgramme(
    val title: String,
    val description: String?,
    val startEpochSec: Long,
    val endEpochSec: Long,
    /** The provider keeps a recording of this show (catch-up). */
    val hasArchive: Boolean = false,
    /** Start exactly as the panel wrote it (`yyyy-MM-dd HH:mm:ss`, server time); catch-up links need it. */
    val serverStart: String? = null
) {
    internal fun archiveStart(): String = serverStart
        ?: java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date(startEpochSec * MS_PER_SECOND))

    internal fun archiveMinutes(): Int =
        ((endEpochSec - startEpochSec + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE).toInt()

    fun progress(nowSec: Long): Float {
        val span = (endEpochSec - startEpochSec).coerceAtLeast(1)
        return ((nowSec - startEpochSec).toFloat() / span).coerceIn(0f, 1f)
    }

    fun isOnAir(nowSec: Long): Boolean = startEpochSec <= nowSec && endEpochSec > nowSec
}

/** How a section's list is ordered. */
enum class IptvSort { DEFAULT, NAME, NUMBER, ADDED, RATING }

/** Live TV as a channel list or as a timeline guide. */
enum class IptvLiveView { LIST, GUIDE }

/** One thing the IPTV player can play. Live items form the zapping list; episodes the auto-next queue. */
@Immutable
data class IptvPlayable(
    val kind: IptvSection,
    val id: Long,
    val title: String,
    val subtitle: String? = null,
    val imageUrl: String? = null,
    /** Movies / episodes: container extension (mkv, mp4...). Unused for live. */
    val containerExtension: String = "mp4",
    /** Live channel number shown in the banner. */
    val channelNumber: Int = 0,
    /** Series id for episodes, so "Continue watching" can reopen the show. */
    val seriesId: Long? = null,
    /** Catch-up of a past show on a live channel: its start as the panel wrote it (`yyyy-MM-dd HH:mm:ss`). */
    val catchupStart: String? = null,
    val catchupDurationMin: Int = 0,
    /** True when the provider keeps a catch-up archive for this live channel. */
    val hasArchive: Boolean = false
) {
    val resumeKey: String get() = "${kind.name.lowercase()}:$id"
    val isCatchup: Boolean get() = catchupStart != null
}

/** Saved position of a movie / episode for "Continue watching". */
@Serializable
data class IptvResumeEntry(
    val key: String,
    val kind: String,
    val id: Long,
    val title: String,
    val subtitle: String? = null,
    val imageUrl: String? = null,
    val containerExtension: String = "mp4",
    val seriesId: Long? = null,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long
) {
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Words that mark a provider category as adult; hidden unless the user turns the filter off. */
private val ADULT_CATEGORY_PATTERN = Regex(
    """(?i)(\badult|\bxxx\b|\b18\s*\+|\+\s*18\b|\bporn|\bfor adults|\berotic)"""
)

fun isAdultCategoryName(name: String): Boolean = ADULT_CATEGORY_PATTERN.containsMatchIn(name)
