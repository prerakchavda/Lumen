package com.seerflix.tv.core.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class ServerConfig(
    val jellyfinUrl: String = "",
    val seerrUrl: String = "",
    val deviceId: String = "",
    val jellyfinLocalUrl: String = "",
    val seerrLocalUrl: String = "",
    val trustSelfSignedCerts: Boolean = false,
    val seerrApiKey: String = ""
) {
    val isJellyfinConfigured: Boolean
        get() = jellyfinUrl.isNotBlank() || jellyfinLocalUrl.isNotBlank()

    val isSeerrConfigured: Boolean
        get() = seerrUrl.isNotBlank() || seerrLocalUrl.isNotBlank()

    val isConfigured: Boolean
        get() = isJellyfinConfigured

    val jellyfinCandidates: List<String>
        get() = listOf(jellyfinLocalUrl, jellyfinUrl)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    val seerrCandidates: List<String>
        get() = listOf(seerrLocalUrl, seerrUrl)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
}

@Serializable
enum class FrameRateMatchMode(val label: String) {
    OFF("Off"),
    SEAMLESS_ONLY("Seamless"),
    ALWAYS("Always (HDMI)")
}

/** Subtitle text colour (ARGB). */
@Serializable
enum class SubtitleTextColor(val label: String, val argb: Long) {
    WHITE("White", 0xFFFFFFFF),
    YELLOW("Yellow", 0xFFFFE14D),
    CYAN("Cyan", 0xFF7FE7FF),
    GREEN("Green", 0xFF9CFF8A),
    GREY("Light grey", 0xFFD0D0D0)
}

@Serializable
enum class SubtitleEdgeStyle(val label: String) {
    OUTLINE("Outline"),
    DROP_SHADOW("Drop shadow"),
    RAISED("Raised"),
    NONE("None")
}

/** How far above the bottom edge subtitles sit, as a fraction of the video height. */
@Serializable
enum class SubtitlePosition(val label: String, val bottomFraction: Float) {
    BOTTOM("Bottom", 0.08f),
    RAISED("Raised", 0.15f),
    HIGH("High", 0.24f)
}

@Serializable
enum class AssSubtitleMode(val label: String) {
    STYLED("Styled (ASS)"),
    BURN_IN("Server Burn-In"),
    PLAIN("Plain Text")
}

@Serializable
enum class SubtitleSelectionMode(val label: String) {
    DEFAULT("Default"),
    SMART("Smart"),
    ONLY_FORCED("Only Forced"),
    ALWAYS("Always"),
    NONE("None")
}

@Serializable
enum class VideoResizeMode(val label: String) {
    FIT("Fit"),
    FILL("Fill / Crop"),
    STRETCH("Stretch")
}

enum class SleepTimerOption(val minutes: Int?) {
    OFF(null),
    MIN_15(15),
    MIN_30(30),
    MIN_45(45),
    MIN_60(60),
    END_OF_VIDEO(-1)
}

@Serializable
enum class ContentRatingLimit(val label: String, val maxRank: Int, val jellyfinMaxOfficialRating: String?) {
    ALL("All Ages (Unrestricted)", 4, null),
    PG_13("Teen (PG-13 / TV-14)", 3, "PG-13"),
    PG("Family (PG / TV-PG)", 2, "PG"),
    G("Kids Only (G / TV-Y)", 1, "G")
}

@Serializable
enum class HomeTabId(val label: String) {
    HOME("Home"),
    SHOWS("TV Shows"),
    MOVIES("Movies"),
    COLLECTIONS("Collections"),
    LIVE_TV("Live TV"),
    NEW_AND_POPULAR("New & Popular"),
    MY_LIST("My List")
}

/** A Live TV programme this profile asked to be reminded of when it starts. */
@Immutable
@Serializable
data class LiveTvReminder(
    val programId: String,
    val channelId: String,
    val title: String,
    val channelName: String = "",
    val channelNumber: String? = null,
    val startMs: Long,
    val endMs: Long = 0L
)

/**
 * The audio and subtitle language last picked in the player for one series. [subtitleLang] is
 * [SUBTITLES_OFF] when subtitles were switched off; null means no pick was made for that part.
 */
@Immutable
@Serializable
data class SeriesTrackChoice(
    val seriesId: String,
    val audioLang: String? = null,
    val subtitleLang: String? = null,
    /** Playback speed last picked for this series; null = never changed. */
    val speed: Float? = null
) {
    companion object {
        const val SUBTITLES_OFF = "off"
    }
}

@Immutable
@Serializable
data class UserProfile(
    val id: String,
    val name: String,
    val jellyfinUserId: String,
    val jellyfinToken: String,
    val avatarUrl: String? = null,
    val avatarColorHex: Long = 0xFFE50914,
    val seerrCookie: String? = null,
    /** This profile's Seerr user id: Seerr calls made with the API key act as this user. */
    val seerrUserId: Int? = null,
    val isAdmin: Boolean = false,
    val pinHash: String? = null,
    val autoplayNextEpisode: Boolean = true,
    val autoplayPreviews: Boolean = false,
    val preferredAudioLang: String? = null,
    val preferredSubtitleLang: String? = null,
    val subtitleSelectionMode: SubtitleSelectionMode = SubtitleSelectionMode.DEFAULT,
    val playDefaultAudioTrack: Boolean = true,
    val hasLocalTrackPreferenceOverride: Boolean = false,
    val subtitleFontScale: Float = 1.0f,
    val subtitleBackgroundAlpha: Float = 0.6f,
    val subtitleTextColor: SubtitleTextColor = SubtitleTextColor.WHITE,
    val subtitleEdgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    val subtitlePosition: SubtitlePosition = SubtitlePosition.BOTTOM,
    val autoSkipIntro: Boolean = false,
    val autoSkipRecap: Boolean = false,
    val frameRateMatchMode: FrameRateMatchMode = FrameRateMatchMode.OFF,
    val uiPreset: UiPreset = UiPreset.NETFLIX,
    val kidsMode: Boolean = false,
    val maxContentRating: ContentRatingLimit = ContentRatingLimit.ALL,
    val allowKidsRequests: Boolean = false,
    val audioPassthroughEnabled: Boolean = true,
    val stereoDownmixEnabled: Boolean = false,
    val assSubtitleMode: AssSubtitleMode = AssSubtitleMode.STYLED,
    val bingeLimitEpisodes: Int = 0,
    /** Seconds to go back when a title resumes from its saved position (0 = exactly where it was). */
    val resumeRewindSeconds: Int = 5,
    val mergeNextUpIntoContinueWatching: Boolean = true,
    val screensaverTimeoutMinutes: Int = 0,
    val cinemaIntrosEnabled: Boolean = false,
    val themeSongsEnabled: Boolean = false,
    /** Night mode: dynamic range compression with a dialogue boost in the player. */
    val nightModeEnabled: Boolean = false,
    /** Night mode turns on by itself late in the evening ([WatchTimeRules.isNightModeHour]). */
    val nightModeAuto: Boolean = false,
    /** Auto-skip Jellyfin Commercial and Preview segments (separate from intros). */
    val autoSkipCommercials: Boolean = false,
    /** Pick an audio-description track in the preferred language when there is one. */
    val preferAudioDescription: Boolean = false,
    /** App-wide text size multiplier. */
    val uiTextScale: Float = 1f,
    /** No focus zoom and no moving trailer previews. */
    val reduceMotion: Boolean = false,
    /** Thicker, high-visibility focus ring. */
    val highContrastFocus: Boolean = false,
    /** Most recent search queries, newest first (at most [UserProfile.MAX_RECENT_SEARCHES]). */
    val recentSearches: List<String> = emptyList(),
    /** Live TV channels this profile tuned to lately, newest first (at most [MAX_RECENT_CHANNELS]). */
    val recentLiveChannelIds: List<String> = emptyList(),
    /** Live TV channels this profile hid from the guide, On Now and channel surfing. */
    val hiddenLiveChannelIds: List<String> = emptyList(),
    /** Upcoming Live TV programmes to announce when they start (see [LiveTvReminder]). */
    val liveTvReminders: List<LiveTvReminder> = emptyList(),
    /** Show scores of games on Live TV (guide, channel banner, Multiview). */
    val showLiveScores: Boolean = true,
    /**
     * Audio / subtitle languages picked in the player for a series, most recent first (at most
     * [MAX_SERIES_TRACK_CHOICES]). The next episode starts with the same choice.
     */
    val seriesTrackChoices: List<SeriesTrackChoice> = emptyList(),
    /** Daily watch time allowed on this profile, in minutes (0 = no limit). See [WatchTimeRules]. */
    val dailyWatchLimitMinutes: Int = 0,
    /** Local hour from which watching stops until [WatchTimeRules.BEDTIME_END_HOUR]; -1 = no bedtime. */
    val bedtimeHour: Int = -1,
    /** Local date (yyyy-MM-dd) that [watchTimeTodayMs] was counted on. */
    val watchTimeDay: String = "",
    /** Time spent playing on [watchTimeDay] (only counted while a limit or bedtime is set). */
    val watchTimeTodayMs: Long = 0L,
    /** A parent granted extra time: no limit or bedtime applies until this time (epoch ms). */
    val watchTimeBonusUntilMs: Long = 0L,
    val defaultStartupTab: HomeTabId = HomeTabId.HOME,
    val pinnedLibraryIds: List<String> = emptyList(),
    val hiddenHomeRowIds: List<String> = emptyList(),
    val homeRowOrder: List<String> = emptyList(),
    /** Move Home rows this profile opens titles from higher up (only without a hand-made order). */
    val personalizedRowOrder: Boolean = true,
    val metadataLanguage: String = "en",
    val uiLanguage: String = "en",
    /**
     * Accounts on the extra (non-home) servers, keyed by [JellyfinServer.id]. The home server's
     * account stays in [jellyfinUserId] / [jellyfinToken], which is also what older versions read.
     */
    val serverCredentials: Map<String, ServerCredentials> = emptyMap()
) {
    /** The account this profile uses on [serverId], or null when it has none there. */
    fun credentialsFor(serverId: String): ServerCredentials? =
        if (serverId == ServerScopedId.HOME) {
            if (jellyfinUserId.isBlank()) {
                null
            } else {
                ServerCredentials(userId = jellyfinUserId, accessToken = jellyfinToken, userName = name)
            }
        } else {
            serverCredentials[serverId]
        }

    val hasPin: Boolean
        get() = !pinHash.isNullOrBlank()

    val effectiveRatingLimit: ContentRatingLimit
        get() = if (kidsMode && maxContentRating == ContentRatingLimit.ALL) {
            ContentRatingLimit.PG
        } else {
            maxContentRating
        }

    val canSubmitRequests: Boolean
        get() = !kidsMode || allowKidsRequests

    companion object {
        const val MAX_RECENT_SEARCHES = 8
        const val MAX_RECENT_CHANNELS = 12

        /** [channelId] moved to the front of [current], trimmed to [MAX_RECENT_CHANNELS]. */
        fun withRecentChannel(current: List<String>, channelId: String): List<String> {
            if (channelId.isBlank()) return current
            return (listOf(channelId) + current.filterNot { it == channelId }).take(MAX_RECENT_CHANNELS)
        }

        const val MAX_LIVE_REMINDERS = 50
        const val MAX_SERIES_TRACK_CHOICES = 100

        /**
         * Records a pick for [seriesId]: a null [audioLang] / [subtitleLang] keeps what was stored
         * for that part. The series moves to the front; the list is trimmed to the limit.
         */
        fun withSeriesTrackChoice(
            current: List<SeriesTrackChoice>,
            seriesId: String,
            audioLang: String?,
            subtitleLang: String?,
            speed: Float? = null
        ): List<SeriesTrackChoice> {
            if (seriesId.isBlank() || (audioLang == null && subtitleLang == null && speed == null)) return current
            val existing = current.firstOrNull { it.seriesId == seriesId }
            val merged = SeriesTrackChoice(
                seriesId = seriesId,
                audioLang = audioLang ?: existing?.audioLang,
                subtitleLang = subtitleLang ?: existing?.subtitleLang,
                speed = speed ?: existing?.speed
            )
            return (listOf(merged) + current.filterNot { it.seriesId == seriesId }).take(MAX_SERIES_TRACK_CHOICES)
        }

        /** Adds [reminder] (replacing one for the same programme), drops ones already over. */
        fun withReminder(current: List<LiveTvReminder>, reminder: LiveTvReminder, nowMs: Long): List<LiveTvReminder> =
            (current.filterNot { it.programId == reminder.programId } + reminder)
                .filter { reminderStillUseful(it, nowMs) }
                .sortedBy { it.startMs }
                .take(MAX_LIVE_REMINDERS)

        /** A reminder is kept until its programme ends (or an hour after it starts without an end). */
        fun reminderStillUseful(reminder: LiveTvReminder, nowMs: Long): Boolean {
            val end = if (reminder.endMs > reminder.startMs) reminder.endMs else reminder.startMs + 60 * MS_PER_MINUTE
            return end > nowMs
        }

        /** [query] moved to the front of [current] (case-insensitive de-dup), trimmed to the limit. */
        fun withRecentSearch(current: List<String>, query: String): List<String> {
            val q = query.trim().replace(Regex("\\s+"), " ")
            if (q.length < 2) return current
            return (listOf(q) + current.filterNot { it.equals(q, ignoreCase = true) }).take(MAX_RECENT_SEARCHES)
        }
    }

    /** Kids Mode or a rating limit: may not change server settings or edit itself without a parent. */
    val isRestricted: Boolean
        get() = kidsMode || effectiveRatingLimit != ContentRatingLimit.ALL

    /** Restricted, or under a watch-time limit / bedtime: editing it needs a parent's PIN. */
    val needsGuardianToEdit: Boolean
        get() = isRestricted || WatchTimeRules.hasRules(this)
}
