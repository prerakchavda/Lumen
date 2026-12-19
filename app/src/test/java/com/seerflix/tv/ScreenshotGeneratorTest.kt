package com.seerflix.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.android.resources.Density
import com.android.resources.NightMode
import com.android.resources.ScreenOrientation
import com.android.resources.UiMode
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CastMember
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.DiscoveredServer
import com.seerflix.tv.core.model.DownloadProgressInfo
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.ExtrasItem
import com.seerflix.tv.core.model.LiveTvChannel
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.core.model.MediaRequestSummary
import com.seerflix.tv.core.model.MediaSourceOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.PersonSearchResult
import com.seerflix.tv.core.model.PlaybackSessionData
import com.seerflix.tv.core.model.QualityPreset
import com.seerflix.tv.core.model.RelatedVideoItem
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.feature.details.DetailsContent
import com.seerflix.tv.feature.details.DetailsUiState
import com.seerflix.tv.feature.home.HomeContent
import com.seerflix.tv.feature.home.HomeTab
import com.seerflix.tv.feature.home.HomeUiState
import com.seerflix.tv.feature.player.EpisodesDrawerOverlay
import com.seerflix.tv.feature.player.NextEpisodeOverlayCard
import com.seerflix.tv.feature.player.StreamInfoOverlay
import com.seerflix.tv.feature.profiles.PinEntryCard
import com.seerflix.tv.feature.profiles.ProfilePickerContent
import com.seerflix.tv.feature.profiles.ProfilePickerUiState
import com.seerflix.tv.feature.requests.RequestFilter
import com.seerflix.tv.feature.requests.RequestsContent
import com.seerflix.tv.feature.requests.RequestsUiState
import com.seerflix.tv.feature.search.SearchContent
import com.seerflix.tv.feature.search.SearchUiState
import com.seerflix.tv.feature.setup.SetupContent
import com.seerflix.tv.feature.setup.SetupUiState
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.components.UiPresetPickerCard
import com.seerflix.tv.ui.theme.NetflixColors
import com.seerflix.tv.ui.theme.SeerflixTheme
import com.seerflix.tv.ui.theme.SeerflixTokens
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

@OptIn(ExperimentalCoilApi::class)
class ScreenshotGeneratorTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig(
            screenWidth = 1920,
            screenHeight = 1080,
            xdpi = 320,
            ydpi = 320,
            orientation = ScreenOrientation.LANDSCAPE,
            uiMode = UiMode.TELEVISION,
            nightMode = NightMode.NIGHT,
            density = Density.XHIGH
        ),
        theme = "android:Theme.DeviceDefault.NoActionBar",
        appCompatEnabled = false
    )

    private val artworkPreviewHandler = AsyncImagePreviewHandler { request ->
        renderSyntheticArtwork(request.data.toString()).asImage()
    }

    @Test
    fun home() {
        val dune = sampleDune()
        val state = HomeUiState(
            activeTab = HomeTab.HOME,
            profile = UserProfile("1", "Prerak", "1", "token", avatarColorHex = 0xFFE50914),
            featuredItem = dune,
            activeDownloadCount = 2,
            isLoading = false,
            rows = listOf(
                CatalogRow(
                    id = "continue_watching",
                    title = "Continue Watching for Prerak",
                    style = RowStyle.CONTINUE_WATCHING,
                    items = listOf(
                        UnifiedMediaItem(
                            id = "cw_sev",
                            tmdbId = 95396,
                            jellyfinId = "jf_sev_ep",
                            mediaType = MediaType.SERIES,
                            title = "Severance",
                            episodeLabel = "S2 • E4",
                            backdropUrl = "art://backdrop/severance/SEVERANCE/0xFF0E3A4C/0xFF1CC8B8",
                            runtimeTicks = 30_000_000_000L,
                            resumePositionTicks = 18_600_000_000L,
                            hdStatus = AvailabilityTier.AVAILABLE,
                            uhdStatus = AvailabilityTier.AVAILABLE
                        ),
                        UnifiedMediaItem(
                            id = "cw_tlou",
                            tmdbId = 100088,
                            jellyfinId = "jf_tlou_ep",
                            mediaType = MediaType.SERIES,
                            title = "The Last of Us",
                            episodeLabel = "S2 • E1",
                            backdropUrl = "art://backdrop/tlou/THE LAST OF US/0xFF283518/0xFFD99B38",
                            runtimeTicks = 36_000_000_000L,
                            resumePositionTicks = 12_600_000_000L,
                            hdStatus = AvailabilityTier.AVAILABLE
                        ),
                        UnifiedMediaItem(
                            id = "cw_arc",
                            tmdbId = 94605,
                            jellyfinId = "jf_arc_ep",
                            mediaType = MediaType.SERIES,
                            title = "Arcane",
                            episodeLabel = "S2 • E7",
                            backdropUrl = "art://backdrop/arcane/ARCANE/0xFF20133A/0xFFE91E63",
                            runtimeTicks = 24_000_000_000L,
                            resumePositionTicks = 19_200_000_000L,
                            hdStatus = AvailabilityTier.AVAILABLE,
                            uhdStatus = AvailabilityTier.AVAILABLE
                        ),
                        UnifiedMediaItem(
                            id = "cw_andor",
                            tmdbId = 83867,
                            jellyfinId = "jf_andor_ep",
                            mediaType = MediaType.SERIES,
                            title = "Andor",
                            episodeLabel = "S1 • E9",
                            backdropUrl = "art://backdrop/andor/ANDOR/0xFF1F242D/0xFFFF7043",
                            runtimeTicks = 28_000_000_000L,
                            resumePositionTicks = 8_000_000_000L,
                            hdStatus = AvailabilityTier.AVAILABLE
                        )
                    )
                ),
                CatalogRow(
                    id = "top_10_movies",
                    title = "Top 10 Movies in the U.S. Today",
                    style = RowStyle.TOP_10,
                    items = listOf(
                        dune.copy(netflixBadgeLabel = "Recently Added"),
                        samplePosterItem(
                            "m2",
                            "Interstellar",
                            "art://poster/interstellar/INTERSTELLAR/0xFF0E1B38/0xFFF4B942",
                            uhd = AvailabilityTier.AVAILABLE,
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jf2"
                        ),
                        samplePosterItem(
                            "m3",
                            "The Brutalist",
                            "art://poster/brutalist/THE BRUTALIST/0xFF292421/0xFFE07A5F",
                            hd = AvailabilityTier.PROCESSING,
                            hdDl = DownloadProgressInfo(
                                false,
                                "downloading",
                                "2160p",
                                100L,
                                11L,
                                89f,
                                "~2m left",
                                null
                            ),
                            netflixBadgeLabel = "Recently Added"
                        ),
                        samplePosterItem(
                            "m4",
                            "Blade Runner 2049",
                            "art://poster/br2049/BLADE RUNNER/0xFF3E1810/0xFFFF9800",
                            uhd = AvailabilityTier.AVAILABLE,
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jf4"
                        ),
                        samplePosterItem(
                            "m5",
                            "Nosferatu",
                            "art://poster/nosferatu/NOSFERATU/0xFF121824/0xFF8FA8C8",
                            hd = AvailabilityTier.PENDING
                        )
                    )
                ),
                CatalogRow(
                    id = "todays_top_picks",
                    title = "Today's Top Picks for You",
                    style = RowStyle.POSTER,
                    items = listOf(
                        samplePosterItem(
                            "t1",
                            "Severance",
                            "art://poster/sev/SEVERANCE/0xFF0E3A4C/0xFF1CC8B8",
                            hd = AvailabilityTier.AVAILABLE,
                            uhd = AvailabilityTier.AVAILABLE,
                            jfId = "jft1",
                            isTop10 = true,
                            netflixBadgeLabel = "New Season"
                        ),
                        samplePosterItem(
                            "t2",
                            "Cyberpunk: Edgerunners",
                            "art://poster/cp/EDGERUNNERS/0xFF1E133D/0xFF00E5FF",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jft2",
                            netflixBadgeLabel = "Recently Added"
                        ),
                        samplePosterItem(
                            "t3",
                            "Daredevil: Born Again",
                            "art://poster/dd/DAREDEVIL/0xFF3D0A0E/0xFFE50914",
                            hd = AvailabilityTier.PENDING,
                            isTop10 = true
                        ),
                        samplePosterItem(
                            "t4",
                            "Shōgun",
                            "art://poster/shogun/SHOGUN/0xFF2B1B17/0xFFD4AF37",
                            hd = AvailabilityTier.AVAILABLE,
                            uhd = AvailabilityTier.AVAILABLE,
                            jfId = "jft4",
                            netflixBadgeLabel = "New Season"
                        ),
                        samplePosterItem(
                            "t5",
                            "Fallout",
                            "art://poster/fallout/FALLOUT/0xFF1B2E3C/0xFFFFD54F",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jft5"
                        ),
                        samplePosterItem(
                            "t6",
                            "Mickey 17",
                            "art://poster/mickey/MICKEY 17/0xFF1A2230/0xFF64B5F6",
                            hd = AvailabilityTier.UNKNOWN,
                            netflixBadgeLabel = "Recently Added"
                        )
                    )
                )
            )
        )

        snapshotScreen("home") {
            HomeContent(
                state = state,
                onOpenDetails = {},
                onPlayDirect = {},
                onOpenSearch = {},
                onOpenRequests = {},
                onSwitchProfile = {},
                onOpenSettings = {},
                onSelectTab = {},
                onRefresh = {},
                onTogglePreviewMute = {},
                onItemFocused = {}
            )
        }

        // Accessibility check: largest text size with high-contrast focus (not used in the README).
        for (preset in UiPreset.entries) snapshotScreen(
            "home-a11y-large-text-${preset.name.lowercase()}",
            preset = preset,
            textScale = 1.3f,
            accessibility = com.seerflix.tv.ui.theme.AccessibilityPrefs(highContrastFocus = true, reduceMotion = true)
        ) {
            HomeContent(
                state = state,
                onOpenDetails = {},
                onPlayDirect = {},
                onOpenSearch = {},
                onOpenRequests = {},
                onSwitchProfile = {},
                onOpenSettings = {},
                onSelectTab = {},
                onRefresh = {},
                onTogglePreviewMute = {},
                onItemFocused = {}
            )
        }
    }

    @Test
    fun details() {
        val severance = UnifiedMediaItem(
            id = "tmdb_tv_95396",
            tmdbId = 95396,
            jellyfinId = "jf_sev_series",
            mediaType = MediaType.SERIES,
            title = "Severance",
            overview = "Mark leads a team of office workers whose memories have been " +
                "surgically divided between their work and personal lives. When a mysterious colleague " +
                "appears outside of work, it begins a journey to discover the truth.",
            releaseYear = "2022",
            runtimeMinutes = 50,
            maturityRating = "TV-MA",
            voteAverage = 8.8,
            genres = listOf("Sci-Fi", "Mystery", "Drama"),
            backdropUrl = "art://backdrop/severance/SEVERANCE/0xFF0B2B38/0xFF26D0CE",
            posterUrl = "art://poster/sev/SEVERANCE/0xFF0E3A4C/0xFF1CC8B8",
            hdStatus = AvailabilityTier.AVAILABLE,
            uhdStatus = AvailabilityTier.PROCESSING,
            uhdDownload = DownloadProgressInfo(
                is4k = true,
                status = "downloading",
                title = "Severance.S02E05.2160p.WEB-DL.DV",
                sizeBytes = 6_400_000_000L,
                sizeLeftBytes = 2_304_000_000L,
                percentage = 64f,
                etaText = "~6m left",
                estimatedCompletionIso = null
            ),
            uhdRequestId = 42,
            isInMyList = true,
            mediaBadges = listOf("4K", "Dolby Vision", "Dolby Atmos", "CC"),
            youtubeTrailerKey = "xEQP4VVuyrY",
            relatedVideos = listOf(
                RelatedVideoItem(
                    title = "Official Trailer",
                    type = "Trailer",
                    youtubeKey = "xEQP4VVuyrY",
                    thumbnailUrl = "art://still/tr1/TRAILER/0xFF0E3A4C/0xFF1CC8B8"
                ),
                RelatedVideoItem(
                    title = "Inside Lumon Featurette",
                    type = "Featurette",
                    youtubeKey = "feat1",
                    thumbnailUrl = "art://still/tr2/FEATURETTE/0xFF20133A/0xFFE91E63"
                )
            ),
            seasons = listOf(
                SeasonSummary(
                    1,
                    "Season 1",
                    9,
                    hdStatus = AvailabilityTier.AVAILABLE,
                    uhdStatus = AvailabilityTier.AVAILABLE,
                    jellyfinSeasonId = "s1"
                ),
                SeasonSummary(
                    2,
                    "Season 2",
                    10,
                    hdStatus = AvailabilityTier.PARTIALLY_AVAILABLE,
                    uhdStatus = AvailabilityTier.PROCESSING,
                    jellyfinSeasonId = "s2"
                )
            ),
            cast = listOf(
                CastMember("Adam Scott", "Mark Scout", "art://cast/adam/AS/0xFF253746/0xFF78909C", personId = 36801),
                CastMember(
                    "Britt Lower",
                    "Helly Riggs",
                    "art://cast/britt/BL/0xFF3A1C2A/0xFFF06292",
                    personId = 1529460
                ),
                CastMember(
                    "Zach Cherry",
                    "Dylan George",
                    "art://cast/zach/ZC/0xFF1E3224/0xFF66BB6A",
                    personId = 1718281
                ),
                CastMember(
                    "Tramell Tillman",
                    "Seth Milchick",
                    "art://cast/tramell/TT/0xFF2C2538/0xFF9575CD",
                    personId = 1835993
                )
            ),
            mediaVersions = listOf(
                MediaSourceOption("src_4k_dv", "4K Dolby Vision Remux", "mkv", 62_000_000L, "4K", "HEVC", "TRUEHD 7.1"),
                MediaSourceOption("src_1080p", "1080p Web-DL", "mp4", 12_000_000L, "1080p", "H264", "EAC3 5.1")
            ),
            extras = listOf(
                ExtrasItem(
                    "ex1",
                    "The Lexington Letter (Companion Special)",
                    extraType = "Featurette",
                    runtimeMinutes = 14,
                    thumbnailUrl = "art://still/ex1/LEXINGTON/0xFF0E3A4C/0xFF1CC8B8"
                ),
                ExtrasItem(
                    "ex2",
                    "Designing Lumon Industries",
                    extraType = "BehindTheScenes",
                    runtimeMinutes = 9,
                    thumbnailUrl = "art://still/ex2/BEHIND SCENES/0xFF20133A/0xFFE91E63"
                )
            )
        )

        val state = DetailsUiState(
            item = severance,
            selectedSeasonNumber = 2,
            selectedMediaSourceId = "src_4k_dv",
            isLoading = false,
            has4kServer = true,
            isSeerrConfigured = true,
            canSubmitRequests = true,
            episodes = listOf(
                EpisodeSummary(
                    id = "ep1",
                    name = "Hello, Ms. Cobel",
                    overview = "Mark returns to Lumon under startlingly different circumstances " +
                        "as secrets from the outside world surface.",
                    seasonNumber = 2,
                    episodeNumber = 1,
                    runtimeTicks = 30_000_000_000L,
                    resumePositionTicks = 30_000_000_000L,
                    stillUrl = "art://still/ep1/S2E1/0xFF103742/0xFF4DD0E1",
                    isAvailableInJellyfin = true,
                    isWatched = true
                ),
                EpisodeSummary(
                    id = "ep2",
                    name = "Woe's Hollow",
                    overview = "The MDR team embarks on an outdoor team-building retreat in a snow-covered wilderness.",
                    seasonNumber = 2,
                    episodeNumber = 4,
                    runtimeTicks = 31_200_000_000L,
                    resumePositionTicks = 19_000_000_000L,
                    stillUrl = "art://still/ep4/S2E4/0xFF1D2939/0xFF90CAF9",
                    isAvailableInJellyfin = true,
                    isWatched = false
                )
            )
        )

        snapshotScreen("details") {
            DetailsContent(
                state = state,
                onBack = {},
                onPlayItem = { _, _ -> },
                onOpenDetails = {},
                onOpenRequestModal = {},
                onCloseRequestModal = {},
                onCancelRequest = {},
                onSelectSeason = {},
                onSubmitRequest = { _, _, _, _, _, _, _, _, _ -> },
                onWatchTrailer = {}
            )
        }
    }

    @Test
    fun requests() {
        val state = RequestsUiState(
            filter = RequestFilter.ALL,
            isAdmin = true,
            isSeerrConfigured = true,
            isLoading = false,
            allRequests = listOf(
                MediaRequestSummary(
                    requestId = 101,
                    tmdbId = 693134,
                    mediaType = MediaType.MOVIE,
                    title = "Dune: Part Two",
                    posterUrl = "art://poster/dune2/DUNE 2/0xFF5D2906/0xFFFF9800",
                    backdropUrl = null,
                    is4k = true,
                    requestStatus = 2,
                    mediaStatus = AvailabilityTier.PROCESSING,
                    requestedBy = "Prerak",
                    createdAt = "2026-11-13",
                    downloadProgress = DownloadProgressInfo(
                        is4k = true,
                        status = "downloading",
                        title = "Dune.Part.Two.2024.2160p.UHD",
                        sizeBytes = 24_000_000_000L,
                        sizeLeftBytes = 8_640_000_000L,
                        percentage = 64f,
                        etaText = "~6m left",
                        estimatedCompletionIso = null
                    )
                ),
                MediaRequestSummary(
                    requestId = 104,
                    tmdbId = 95396,
                    mediaType = MediaType.MOVIE,
                    title = "Project Hail Mary",
                    posterUrl = "art://poster/phm/HAIL MARY/0xFF1A237E/0xFF7986CB",
                    backdropUrl = null,
                    is4k = true,
                    requestStatus = 2,
                    mediaStatus = AvailabilityTier.PROCESSING,
                    requestedBy = "Prerak",
                    createdAt = "2026-11-12",
                    downloadProgress = null,
                    releaseDate = "2027-03-20",
                    isUnreleased = true
                ),
                MediaRequestSummary(
                    requestId = 103,
                    tmdbId = 202555,
                    mediaType = MediaType.SERIES,
                    title = "Daredevil: Born Again",
                    posterUrl = "art://poster/dd/DAREDEVIL/0xFF3D0A0E/0xFFE50914",
                    backdropUrl = null,
                    is4k = true,
                    requestStatus = 1,
                    mediaStatus = AvailabilityTier.PENDING,
                    requestedBy = "Sam",
                    createdAt = "2026-11-13",
                    downloadProgress = null
                ),
                MediaRequestSummary(
                    requestId = 102,
                    tmdbId = 549509,
                    mediaType = MediaType.MOVIE,
                    title = "The Brutalist",
                    posterUrl = "art://poster/brutalist/BRUTALIST/0xFF292421/0xFFE07A5F",
                    backdropUrl = null,
                    is4k = false,
                    requestStatus = 2,
                    mediaStatus = AvailabilityTier.PROCESSING,
                    requestedBy = "Alex",
                    createdAt = "2026-11-13",
                    downloadProgress = DownloadProgressInfo(
                        is4k = false,
                        status = "downloading",
                        title = "The.Brutalist.2024.1080p",
                        sizeBytes = 12_000_000_000L,
                        sizeLeftBytes = 1_320_000_000L,
                        percentage = 89f,
                        etaText = "~2m left",
                        estimatedCompletionIso = null
                    )
                ),
                MediaRequestSummary(
                    requestId = 105,
                    tmdbId = 95397,
                    mediaType = MediaType.SERIES,
                    title = "Severance",
                    posterUrl = "art://poster/sev/SEVERANCE/0xFF0E3A4C/0xFF1CC8B8",
                    backdropUrl = null,
                    is4k = true,
                    requestStatus = 2,
                    mediaStatus = AvailabilityTier.AVAILABLE,
                    requestedBy = "Prerak",
                    createdAt = "2026-11-12",
                    downloadProgress = null
                )
            )
        )

        snapshotScreen("requests") {
            RequestsContent(
                state = state,
                onBack = {},
                onRefresh = {},
                onSelectFilter = {},
                onOpenRequestDetails = { _, _ -> }
            )
        }
    }

    @Test
    fun profiles() {
        val state = ProfilePickerUiState(
            profiles = listOf(
                UserProfile("1", "Prerak", "1", "t1", avatarColorHex = 0xFFE50914, isAdmin = true),
                UserProfile(
                    "2",
                    "Alex",
                    "2",
                    "t2",
                    avatarColorHex = 0xFF0071EB,
                    pinHash = "locked",
                    uiPreset = UiPreset.APPLE_TV
                ),
                UserProfile(
                    "3",
                    "Sam (Kids)",
                    "3",
                    "t3",
                    avatarColorHex = 0xFF2EA44F,
                    kidsMode = true,
                    uiPreset = UiPreset.DISNEY_PLUS
                ),
                UserProfile("4", "Guest", "4", "t4", avatarColorHex = 0xFFD97706)
            )
        )

        snapshotScreen("profiles") {
            ProfilePickerContent(
                state = state,
                onOpenSettings = {},
                onSelectProfile = {},
                onOpenAddProfile = {},
                onCloseAuthDialog = {},
                onUpdateUsername = {},
                onUpdatePassword = {},
                onSignInWithPassword = {},
                onToggleAuthMode = {}
            )
        }
    }

    @Test
    fun profilesManage() {
        val state = ProfilePickerUiState(
            isManageMode = true,
            profiles = listOf(
                UserProfile("1", "Prerak", "1", "t1", avatarColorHex = 0xFFE50914, isAdmin = true),
                UserProfile(
                    "2",
                    "Alex",
                    "2",
                    "t2",
                    avatarColorHex = 0xFF0071EB,
                    pinHash = "locked",
                    uiPreset = UiPreset.APPLE_TV
                ),
                UserProfile(
                    "3",
                    "Sam (Kids)",
                    "3",
                    "t3",
                    avatarColorHex = 0xFF2EA44F,
                    kidsMode = true,
                    uiPreset = UiPreset.DISNEY_PLUS
                ),
                UserProfile("4", "Guest", "4", "t4", avatarColorHex = 0xFFD97706)
            )
        )

        snapshotScreen("profiles_manage") {
            ProfilePickerContent(
                state = state,
                onOpenSettings = {},
                onSelectProfile = {},
                onOpenAddProfile = {},
                onCloseAuthDialog = {},
                onUpdateUsername = {},
                onUpdatePassword = {},
                onSignInWithPassword = {},
                onToggleAuthMode = {}
            )
        }
    }

    @Test
    fun profilesWatchTime() {
        val today = com.seerflix.tv.core.model.WatchTimeRules.dayKey(java.time.LocalDateTime.now())
        val state = ProfilePickerUiState(
            profiles = listOf(
                UserProfile("1", "Prerak", "1", "t1", avatarColorHex = 0xFFE50914, isAdmin = true, pinHash = "locked"),
                UserProfile(
                    "3",
                    "Sam (Kids)",
                    "3",
                    "t3",
                    avatarColorHex = 0xFF2EA44F,
                    kidsMode = true,
                    uiPreset = UiPreset.DISNEY_PLUS,
                    dailyWatchLimitMinutes = 60, watchTimeDay = today, watchTimeTodayMs = 15 * 60_000L
                ),
                UserProfile(
                    "5",
                    "Riley",
                    "5",
                    "t5",
                    avatarColorHex = 0xFF9333EA,
                    dailyWatchLimitMinutes = 120,
                    watchTimeDay = today,
                    watchTimeTodayMs = 120 * 60_000L
                ),
                UserProfile("4", "Guest", "4", "t4", avatarColorHex = 0xFFD97706)
            )
        )

        snapshotScreen("profiles_watch_time") {
            ProfilePickerContent(
                state = state,
                onOpenSettings = {},
                onSelectProfile = {},
                onOpenAddProfile = {},
                onCloseAuthDialog = {},
                onUpdateUsername = {},
                onUpdatePassword = {},
                onSignInWithPassword = {},
                onToggleAuthMode = {}
            )
        }
    }

    @Test
    fun watchTimeBlocked() {
        snapshotScreen("watch_time_blocked") {
            com.seerflix.tv.ui.components.WatchTimeBlockedScreen(
                message = "Today's watch time for this profile is used up. It resets tomorrow.",
                onBack = {},
                onGrant = { _, _ -> com.seerflix.tv.core.player.WatchTimeGrantor.Result.Granted }
            )
        }
    }

    @Test
    fun profilePinCard() {
        snapshotScreen("profile_pin_card") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NetflixColors.Background),
                contentAlignment = Alignment.Center
            ) {
                PinEntryCard(
                    profileName = "Alex",
                    pinInput = "12",
                    errorMessage = null,
                    onDigit = {},
                    onBackspace = {},
                    onClear = {},
                    onDismiss = {}
                )
            }
        }
    }

    @Test
    fun search() {
        val state = SearchUiState(
            query = "Dune",
            results = listOf(
                sampleDune(),
                samplePosterItem(
                    "m2",
                    "Interstellar",
                    "art://poster/interstellar/INTERSTELLAR/0xFF0E1B38/0xFFF4B942",
                    uhd = AvailabilityTier.AVAILABLE,
                    hd = AvailabilityTier.AVAILABLE,
                    jfId = "jf2"
                ),
                samplePosterItem(
                    "m3",
                    "Arrival",
                    "art://poster/arrival/ARRIVAL/0xFF1F2A38/0xFF90CAF9",
                    hd = AvailabilityTier.AVAILABLE,
                    jfId = "jf3"
                ),
                samplePosterItem(
                    "m4",
                    "Blade Runner 2049",
                    "art://poster/br2049/BLADE RUNNER/0xFF3E1810/0xFFFF9800",
                    uhd = AvailabilityTier.AVAILABLE,
                    hd = AvailabilityTier.AVAILABLE,
                    jfId = "jf4"
                )
            ),
            personResults = listOf(
                PersonSearchResult(1, "Denis Villeneuve", "Directing", "art://cast/denis/DV/0xFF253746/0xFF78909C"),
                PersonSearchResult(2, "Rebecca Ferguson", "Acting", "art://cast/rebecca/RF/0xFF3A1C2A/0xFFF06292"),
                PersonSearchResult(3, "Timothée Chalamet", "Acting", "art://cast/timothee/TC/0xFF1E3224/0xFF66BB6A")
            )
        )

        snapshotScreen("search") {
            SearchContent(
                state = state,
                onBack = {},
                onQueryChange = {},
                onVoiceSearch = {},
                onSelectGenre = {},
                onSelectPerson = {},
                onClearFilter = {},
                onOpenDetails = {}
            )
        }
    }

    @Test
    fun playerOverlays() {
        val session = PlaybackSessionData(
            itemId = "ep2",
            title = "Severance",
            subtitle = "S2:E4 • Woe's Hollow",
            streamUrl = "http://example/stream",
            isHls = false,
            mediaSourceId = "src",
            playSessionId = "sess",
            resumeTicks = 0L,
            runtimeTicks = 30_000_000_000L,
            videoCodec = "HEVC",
            audioCodec = "EAC3 5.1 Atmos",
            resolutionLabel = "4K UHD",
            hdrFormat = "Dolby Vision"
        )
        val seasons = listOf(
            SeasonSummary(1, "Season 1", 9, hdStatus = AvailabilityTier.AVAILABLE, jellyfinSeasonId = "s1"),
            SeasonSummary(2, "Season 2", 10, hdStatus = AvailabilityTier.PARTIALLY_AVAILABLE, jellyfinSeasonId = "s2")
        )
        val episodes = listOf(
            EpisodeSummary(
                id = "ep1",
                name = "Hello, Ms. Cobel",
                overview = "Mark returns to Lumon under startlingly different circumstances.",
                seasonNumber = 2,
                episodeNumber = 1,
                runtimeTicks = 30_000_000_000L,
                resumePositionTicks = 30_000_000_000L,
                stillUrl = "art://still/ep1/S2E1/0xFF103742/0xFF4DD0E1",
                isAvailableInJellyfin = true,
                isWatched = true
            ),
            EpisodeSummary(
                id = "ep2",
                name = "Woe's Hollow",
                overview = "The MDR team embarks on an outdoor team-building retreat.",
                seasonNumber = 2,
                episodeNumber = 4,
                runtimeTicks = 31_200_000_000L,
                resumePositionTicks = 19_000_000_000L,
                stillUrl = "art://still/ep4/S2E4/0xFF1D2939/0xFF90CAF9",
                isAvailableInJellyfin = true,
                isWatched = false
            )
        )

        snapshotScreen("player_overlays") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NetflixColors.Background)
            ) {
                StreamInfoOverlay(
                    session = session,
                    selectedQuality = QualityPreset.AUTO,
                    playbackSpeed = 1.0f,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(32.dp)
                )
                NextEpisodeOverlayCard(
                    nextEpisodeTitle = "S2:E5 • Trojan's Horse",
                    onPlayNow = {},
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(32.dp)
                )
                EpisodesDrawerOverlay(
                    seriesTitle = "Severance",
                    seasons = seasons,
                    selectedSeason = 2,
                    episodes = episodes,
                    isLoading = false,
                    currentEpisodeId = "ep2",
                    onSelectSeason = {},
                    onSelectEpisode = {},
                    onClose = {}
                )
            }
        }
    }

    @Test
    fun setup() {
        val state = SetupUiState(
            jellyfinUrl = "https://jf.home.example.com",
            jellyfinLocalUrl = "http://192.168.1.50:8096",
            seerrUrl = "https://seerr.home.example.com",
            seerrLocalUrl = "http://192.168.1.50:5055",
            trustSelfSignedCerts = true,
            discoveredServers = listOf(
                DiscoveredServer("s1", "Living Room NAS", "http://192.168.1.50:8096"),
                DiscoveredServer("s2", "Studio Media Server", "http://192.168.1.78:8096")
            ),
            companionUrl = "http://192.168.1.42:49210/",
            isTesting = false,
            statusMessage = "Connected to Home Jellyfin & Seerr (v3.0.1)"
        )

        snapshotScreen("setup") {
            SetupContent(
                state = state,
                onJellyfinUrlChange = {},
                onSeerrUrlChange = {},
                onConnectClick = {}
            )
        }
    }

    @Test
    fun liveTv() {
        val state = sampleLiveTvState()
        snapshotScreen("live_tv") {
            HomeContent(
                state = state,
                onOpenDetails = {},
                onPlayDirect = {},
                onOpenSearch = {},
                onOpenRequests = {},
                onSwitchProfile = {},
                onOpenSettings = {},
                onSelectTab = {},
                onRefresh = {},
                onTogglePreviewMute = {},
                onItemFocused = {}
            )
        }
    }

    @Test
    fun liveTvOnNow() {
        val state = sampleLiveTvState()
        snapshotScreen("live_tv_on_now") {
            Box(Modifier.fillMaxSize().background(Color(0xFF141414))) {
                com.seerflix.tv.feature.home.LiveTvGuideContent(
                    channels = state.liveTvChannels,
                    onTuneChannel = {},
                    recentChannelIds = listOf("ch_espn", "ch_cnn", "ch_hbo"),
                    initialView = com.seerflix.tv.feature.home.LiveTvView.ON_NOW
                )
            }
        }
    }

    @Test
    fun liveTvProgramDetails() {
        val state = sampleLiveTvState()
        val espn = state.liveTvChannels.first { it.id == "ch_espn" }
        snapshotScreen("live_tv_program_details") {
            Box(Modifier.fillMaxSize().background(Color(0xFF141414))) {
                com.seerflix.tv.feature.home.LiveTvProgramDialog(
                    channel = espn,
                    options = com.seerflix.tv.feature.home.LiveTvProgramDialogOptions(
                        selectedProgram = espn.currentProgram
                    ),
                    actions = com.seerflix.tv.feature.home.LiveTvProgramDialogActions(
                        onWatch = {},
                        onDismiss = {}
                    )
                )
            }
        }
    }

    @Test
    fun liveTvGuideRemindersAndHidden() {
        val state = sampleLiveTvState()
        snapshotScreen("live_tv_guide_extras") {
            Box(Modifier.fillMaxSize().background(Color(0xFF141414))) {
                com.seerflix.tv.feature.home.LiveTvGuideContent(
                    channels = state.liveTvChannels,
                    onTuneChannel = {},
                    hiddenChannelIds = listOf("ch_food"),
                    reminderProgramIds = setOf("h2", "e2", "c3"),
                    onOpenMultiview = {},
                    liveScores = sampleScores()
                )
            }
        }
    }

    @Test
    fun liveTvProgramDetailsReminder() {
        val state = sampleLiveTvState()
        val hbo = state.liveTvChannels.first { it.id == "ch_hbo" }
        snapshotScreen("live_tv_program_reminder") {
            Box(Modifier.fillMaxSize().background(Color(0xFF141414))) {
                com.seerflix.tv.feature.home.LiveTvProgramDialog(
                    channel = hbo,
                    options = com.seerflix.tv.feature.home.LiveTvProgramDialogOptions(
                        selectedProgram = hbo.programs.first { it.id == "h2" },
                        reminderProgramIds = emptySet()
                    ),
                    actions = com.seerflix.tv.feature.home.LiveTvProgramDialogActions(
                        onWatch = {},
                        onToggleHidden = {},
                        onToggleReminder = {},
                        onDismiss = {}
                    )
                )
            }
        }
    }

    @Test
    fun liveTvSearch() {
        val state = sampleLiveTvState()
        val now = System.currentTimeMillis()
        val fmt = java.time.format.DateTimeFormatter.ofPattern("h:mm a").withZone(java.time.ZoneId.systemDefault())
        val dayFmt = java.time.format.DateTimeFormatter.ofPattern(
            "EEE d MMM"
        ).withZone(java.time.ZoneId.systemDefault())
        snapshotScreen("live_tv_search") {
            Box(Modifier.fillMaxSize().background(Color(0xFF141414))) {
                com.seerflix.tv.feature.home.LiveTvSearchDialog(
                    channels = state.liveTvChannels,
                    nowMs = now,
                    timeFmt = fmt,
                    dayFmt = dayFmt,
                    reminderProgramIds = setOf("a2"),
                    onPick = {},
                    onDismiss = {},
                    initialQuery = "the"
                )
            }
        }
    }

    @Test
    fun liveTvReminderCard() {
        val now = System.currentTimeMillis()
        snapshotScreen("live_tv_reminder") {
            Box(Modifier.fillMaxSize()) {
                com.seerflix.tv.ui.components.SizedAsyncImage(
                    url = "art://backdrop/dune/DUNE PART TWO/0xFF4A1E08/0xFFFFA726",
                    contentDescription = null,
                    width = 960.dp,
                    height = 540.dp,
                    modifier = Modifier.fillMaxSize()
                )
                com.seerflix.tv.ui.components.LiveTvReminderCard(
                    reminder = com.seerflix.tv.core.model.LiveTvReminder(
                        programId = "e2",
                        channelId = "ch_espn",
                        title = "NBA: Celtics at Lakers",
                        channelName = "ESPN HD",
                        channelNumber = "206",
                        startMs = now + 60_000L,
                        endMs = now + 3 * 3_600_000L
                    ),
                    nowMs = now,
                    onWatch = {},
                    onDismiss = {}
                )
            }
        }
    }

    @Test
    fun liveTvMultiview() {
        val state = sampleLiveTvState()
        fun session(id: String) = com.seerflix.tv.core.model.PlaybackSessionData(
            itemId = id, title = id, subtitle = null, streamUrl = "http://example.invalid/$id", isHls = true,
            mediaSourceId = id, playSessionId = "ps_$id", resumeTicks = 0L, runtimeTicks = 0L, isLiveTv = true
        )
        val slots = listOf("ch_espn", "ch_hbo", "ch_sci").mapIndexed { i, id ->
            com.seerflix.tv.feature.multiview.MultiviewSlot(slotId = i + 1L, channelId = id, session = session(id))
        }
        snapshotScreen("live_tv_multiview") {
            com.seerflix.tv.feature.multiview.MultiviewContent(
                state = com.seerflix.tv.feature.multiview.MultiviewUiState(
                    slots = slots,
                    channels = state.liveTvChannels,
                    channelsLoaded = true,
                    liveScores = sampleScores()
                ),
                nowMs = System.currentTimeMillis(),
                mediaHttpClient = null,
                softwareAudioDecoding = true,
                onBack = {},
                onWatchFullScreen = {},
                onStarted = {},
                onFailed = { _, _ -> },
                onOpenPicker = {},
                onClosePicker = {},
                onPickChannel = {},
                onRetry = {},
                onRemove = {},
                initialFocusedSlotId = 1L
            )
        }
    }

    @Test
    fun liveTvPlayerBanner() {
        val state = sampleLiveTvState()
        val espn = state.liveTvChannels.first { it.id == "ch_espn" }
        val hbo = state.liveTvChannels.first { it.id == "ch_hbo" }
        snapshotScreen("live_tv_player_banner") {
            Box(Modifier.fillMaxSize()) {
                com.seerflix.tv.ui.components.SizedAsyncImage(
                    url = "art://backdrop/nba/COURTSIDE/0xFF3D0A0E/0xFFFF6F00",
                    contentDescription = null,
                    width = 960.dp,
                    height = 540.dp,
                    modifier = Modifier.fillMaxSize()
                )
                com.seerflix.tv.feature.player.LiveChannelBanner(
                    channel = espn,
                    previousChannel = hbo,
                    liveScores = sampleScores(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp, vertical = 36.dp)
                )
            }
        }
    }

    private fun sampleScores(): Map<String, com.seerflix.tv.core.data.LiveGame> {
        fun team(name: String, full: String, abbr: String, city: String, score: String) =
            com.seerflix.tv.core.data.LiveTeam(name, full, name, abbr, city, score)
        return mapOf(
            "e1" to com.seerflix.tv.core.data.LiveGame(
                id = "401", league = com.seerflix.tv.core.data.ScoreLeague.NBA,
                home = team("Lakers", "Los Angeles Lakers", "LAL", "Los Angeles", "88"),
                away = team("Celtics", "Boston Celtics", "BOS", "Boston", "85"),
                state = com.seerflix.tv.core.data.GameState.IN, detail = "5:12 - 3rd", startMs = 0L
            )
        )
    }

    private fun sampleLiveTvState(): HomeUiState {
        val now = System.currentTimeMillis()
        val base = com.seerflix.tv.core.data.LiveTvEpgHelper.floorToHalfHour(now)
        val min = 60_000L
        fun prog(
            id: String,
            title: String,
            startMin: Long,
            lenMin: Long,
            sports: Boolean = false,
            movie: Boolean = false,
            news: Boolean = false,
            kids: Boolean = false,
            live: Boolean = false,
            premiere: Boolean = false,
            image: String? = null,
            episode: String? = null,
            season: Int? = null,
            ep: Int? = null,
            overview: String? = null,
            genres: List<String> = emptyList(),
            rating: String? = null,
            series: Boolean = false
        ) = LiveTvProgram(
            id = id, title = title, overview = overview,
            startMs = base + startMin * min, endMs = base + (startMin + lenMin) * min,
            isSports = sports, isMovie = movie, isNews = news, isKids = kids,
            isLive = live, isPremiere = premiere,
            imageUrl = image, imageIsLandscape = image != null, episodeTitle = episode,
            seasonNumber = season, episodeNumber = ep, genres = genres, officialRating = rating, isSeries = series
        )
        fun ch(
            id: String,
            number: String,
            name: String,
            logo: String,
            fav: Boolean,
            programs: List<LiveTvProgram>
        ): LiveTvChannel {
            val (cur, nxt) = com.seerflix.tv.core.data.LiveTvEpgHelper.nowAndNext(
                LiveTvChannel(id, number, name, logo, programs = programs),
                now
            )
            return LiveTvChannel(id, number, name, logo, cur, nxt, programs, isFavorite = fav)
        }
        val channels = listOf(
            ch(
                "ch_espn",
                "206",
                "ESPN HD",
                "art://still/espn/ESPN/0xFF3D0A0E/0xFFE50914",
                true,
                listOf(
                    prog(
                        "e1", "NBA: Celtics at Lakers", -45, 165, sports = true, live = true,
                        image = "art://still/nba/CELTICS @ LAKERS/0xFF3D0A0E/0xFFFF6F00",
                        overview = "A Finals rematch under the lights in Los Angeles: Boston's " +
                            "league-best defense meets the Lakers' new-look backcourt in the first meeting of " +
                            "the season.",
                        genres = listOf("Basketball"), rating = "TV-G"
                    ),
                    prog("e2", "SportsCenter", 120, 60, sports = true, live = true),
                    prog("e3", "NFL Live", 180, 60, sports = true)
                )
            ),
            ch(
                "ch_hbo",
                "501",
                "HBO 4K",
                "art://still/hbo/HBO/0xFF14182B/0xFF00D2FF",
                true,
                listOf(
                    prog(
                        "h1",
                        "Dune: Part Two",
                        -90,
                        166,
                        movie = true,
                        image = "art://still/dune/DUNE PART TWO/0xFF4A1E08/0xFFFFA726",
                        rating = "PG-13"
                    ),
                    prog(
                        "h2",
                        "The Last of Us",
                        76,
                        60,
                        series = true,
                        season = 2,
                        ep = 1,
                        episode = "Future Days",
                        premiere = true
                    ),
                    prog("h3", "Real Time with Bill Maher", 136, 60)
                )
            ),
            ch(
                "ch_cnn",
                "202",
                "CNN",
                "art://still/cnn/CNN/0xFF3D0A0E/0xFFE53935",
                false,
                listOf(
                    prog("c1", "Anderson Cooper 360", -30, 60, news = true, live = true),
                    prog("c2", "CNN NewsNight", 30, 60, news = true, live = true),
                    prog("c3", "Laura Coates Live", 90, 60, news = true),
                    prog("c4", "CNN Newsroom", 150, 60, news = true)
                )
            ),
            ch(
                "ch_sci",
                "284",
                "Discovery Sci",
                "art://still/sci/SCIENCE/0xFF0E3A4C/0xFF1CC8B8",
                false,
                listOf(
                    prog(
                        "s1",
                        "Cosmos: Possible Worlds",
                        -15,
                        60,
                        season = 1,
                        ep = 3,
                        episode = "Lost Cities of Life",
                        series = true,
                        image = "art://still/cosmos/COSMOS/0xFF0E3A4C/0xFF7C4DFF"
                    ),
                    prog("s2", "How the Universe Works", 45, 60, series = true),
                    prog("s3", "Through the Wormhole", 105, 60),
                    prog("s4", "Space Disasters", 165, 30)
                )
            ),
            ch(
                "ch_cn",
                "120",
                "Cartoon Network",
                "art://still/cn/CARTOON NETWORK/0xFF1B1B1B/0xFFFFEB3B",
                false,
                listOf(
                    prog("k1", "Adventure Time", -10, 30, kids = true),
                    prog("k2", "Steven Universe", 20, 30, kids = true),
                    prog("k3", "Teen Titans Go!", 50, 30, kids = true),
                    prog("k4", "We Bare Bears", 80, 30, kids = true),
                    prog("k5", "The Amazing World of Gumball", 110, 60, kids = true)
                )
            ),
            ch(
                "ch_food",
                "310",
                "Food Network",
                "art://still/food/FOOD/0xFF4A1E08/0xFFFF7043",
                false,
                listOf(
                    prog("f1", "Chopped", -20, 60, season = 58, ep = 4),
                    prog("f2", "Beat Bobby Flay", 40, 30),
                    prog("f3", "Diners, Drive-Ins and Dives", 70, 60),
                    prog("f4", "Guy's Grocery Games", 130, 60)
                )
            ),
            ch(
                "ch_amc",
                "404",
                "AMC",
                "art://still/amc/AMC/0xFF102A12/0xFF66BB6A",
                false,
                listOf(
                    prog("a1", "The Matrix", -60, 150, movie = true),
                    prog("a2", "The Matrix Reloaded", 90, 150, movie = true)
                )
            ),
            ch(
                "ch_natgeo",
                "330",
                "National Geographic",
                "art://still/natgeo/NAT GEO/0xFF2A2A0E/0xFFFFD600",
                false,
                listOf(
                    prog("n1", "Life Below Zero", 0, 60),
                    prog("n2", "Wicked Tuna", 60, 60),
                    prog("n3", "Locked Up Abroad", 120, 60)
                )
            )
        )
        return HomeUiState(
            activeTab = HomeTab.LIVE_TV,
            profile = UserProfile("1", "Prerak", "1", "token", avatarColorHex = 0xFFE50914),
            isLoading = false,
            liveTvChannels = channels
        )
    }

    @Test
    fun homeTop10() {
        val state = HomeUiState(
            activeTab = HomeTab.MOVIES,
            profile = UserProfile("1", "Prerak", "1", "token", avatarColorHex = 0xFFE50914),
            featuredItem = sampleDune().copy(resumePositionTicks = 0L),
            activeDownloadCount = 2,
            isLoading = false,
            rows = listOf(
                CatalogRow(
                    id = "top_10_movies",
                    title = "Top 10 Movies in the U.S. Today",
                    style = RowStyle.TOP_10,
                    items = listOf(
                        sampleDune().copy(netflixBadgeLabel = "Recently Added"),
                        samplePosterItem(
                            "m2",
                            "Interstellar",
                            "art://poster/interstellar/INTERSTELLAR/0xFF0E1B38/0xFFF4B942",
                            uhd = AvailabilityTier.AVAILABLE,
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jf2"
                        ),
                        samplePosterItem(
                            "m3",
                            "The Brutalist",
                            "art://poster/brutalist/THE BRUTALIST/0xFF292421/0xFFE07A5F",
                            hd = AvailabilityTier.PROCESSING,
                            hdDl = DownloadProgressInfo(
                                false,
                                "downloading",
                                "1080p",
                                100L,
                                11L,
                                89f,
                                "~2m left",
                                null
                            ),
                            netflixBadgeLabel = "Recently Added"
                        ),
                        samplePosterItem(
                            "m4",
                            "Blade Runner 2049",
                            "art://poster/br2049/BLADE RUNNER/0xFF3E1810/0xFFFF9800",
                            uhd = AvailabilityTier.AVAILABLE,
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jf4"
                        ),
                        samplePosterItem(
                            "m5",
                            "Nosferatu",
                            "art://poster/nosferatu/NOSFERATU/0xFF121824/0xFF8FA8C8",
                            hd = AvailabilityTier.PENDING,
                            netflixBadgeLabel = "Recently Added"
                        )
                    )
                )
            )
        )

        snapshotScreen("home_top10") {
            HomeContent(
                state = state,
                onOpenDetails = {},
                onPlayDirect = {},
                onOpenSearch = {},
                onOpenRequests = {},
                onSwitchProfile = {},
                onOpenSettings = {},
                onSelectTab = {},
                onRefresh = {},
                onTogglePreviewMute = {},
                onItemFocused = {}
            )
        }
    }

    @Test
    fun homeNetflixCurated() {
        val state = HomeUiState(
            activeTab = HomeTab.SHOWS,
            profile = UserProfile("1", "Prerak", "1", "token", avatarColorHex = 0xFFE50914),
            featuredItem = UnifiedMediaItem(
                id = "tmdb_tv_1396",
                tmdbId = 1396,
                jellyfinId = "jf_bb",
                mediaType = MediaType.SERIES,
                title = "Breaking Bad",
                overview = "A high school chemistry teacher diagnosed with inoperable lung " +
                    "cancer turns to manufacturing and selling methamphetamine to secure his family's future.",
                releaseYear = "2008",
                runtimeMinutes = 47,
                maturityRating = "TV-MA",
                voteAverage = 8.9,
                genres = listOf("Crime", "Drama", "Thriller"),
                posterUrl = "art://poster/bb/BREAKING BAD/0xFF142A18/0xFF46D369",
                backdropUrl = "art://backdrop/bb/BREAKING BAD/0xFF102414/0xFF46D369",
                hdStatus = AvailabilityTier.AVAILABLE,
                uhdStatus = AvailabilityTier.AVAILABLE,
                isInMyList = true,
                mediaBadges = listOf("4K", "Dolby Vision")
            ),
            activeDownloadCount = 2,
            isLoading = false,
            rows = listOf(
                CatalogRow(
                    id = "todays_top_picks",
                    title = "Today's Top Picks for You",
                    style = RowStyle.POSTER,
                    items = listOf(
                        samplePosterItem(
                            "s1",
                            "Severance",
                            "art://poster/sev/SEVERANCE/0xFF0E3A4C/0xFF1CC8B8",
                            hd = AvailabilityTier.AVAILABLE,
                            uhd = AvailabilityTier.AVAILABLE,
                            jfId = "jfs1",
                            isTop10 = true,
                            netflixBadgeLabel = "New Season"
                        ),
                        samplePosterItem(
                            "s2",
                            "One Piece",
                            "art://poster/op/ONE PIECE/0xFF4D2908/0xFFFFC107",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jfs2",
                            netflixBadgeLabel = "New Season"
                        ),
                        samplePosterItem(
                            "s3",
                            "From",
                            "art://poster/from/FROM/0xFF1C232B/0xFF90A4AE",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jfs3",
                            isTop10 = true,
                            netflixBadgeLabel = "Recently Added"
                        ),
                        samplePosterItem(
                            "s4",
                            "Cyberpunk: Edgerunners",
                            "art://poster/cp/EDGERUNNERS/0xFF3A0B14/0xFFFF1744",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jfs4"
                        ),
                        samplePosterItem(
                            "s5",
                            "Shōgun",
                            "art://poster/shogun/SHOGUN/0xFF2B1B17/0xFFD4AF37",
                            hd = AvailabilityTier.AVAILABLE,
                            uhd = AvailabilityTier.AVAILABLE,
                            jfId = "jfs5",
                            isTop10 = true
                        ),
                        samplePosterItem(
                            "s6",
                            "Arcane",
                            "art://poster/arcane/ARCANE/0xFF1D1038/0xFFE91E63",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jfs6",
                            netflixBadgeLabel = "Recently Added"
                        )
                    )
                ),
                CatalogRow(
                    id = "award_winning_tv_dramas",
                    title = "Award-Winning TV Dramas",
                    style = RowStyle.POSTER,
                    items = listOf(
                        samplePosterItem(
                            "d1",
                            "Breaking Bad",
                            "art://poster/bb/BREAKING BAD/0xFF142A18/0xFF46D369",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jfd1"
                        ),
                        samplePosterItem(
                            "d2",
                            "Better Call Saul",
                            "art://poster/bcs/BETTER CALL SAUL/0xFF332210/0xFFFFB300",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jfd2"
                        ),
                        samplePosterItem(
                            "d3",
                            "Stranger Things",
                            "art://poster/st/STRANGER THINGS/0xFF2A090D/0xFFE50914",
                            hd = AvailabilityTier.AVAILABLE,
                            uhd = AvailabilityTier.AVAILABLE,
                            jfId = "jfd3"
                        ),
                        samplePosterItem(
                            "d4",
                            "The Last of Us",
                            "art://poster/tlou/THE LAST OF US/0xFF243016/0xFFD99B38",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jfd4",
                            isTop10 = true
                        ),
                        samplePosterItem(
                            "d5",
                            "Andor",
                            "art://poster/andor/ANDOR/0xFF1F242D/0xFFFF7043",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jfd5"
                        )
                    )
                )
            )
        )

        snapshotScreen("home_netflix_curated") {
            HomeContent(
                state = state,
                onOpenDetails = {},
                onPlayDirect = {},
                onOpenSearch = {},
                onOpenRequests = {},
                onSwitchProfile = {},
                onOpenSettings = {},
                onSelectTab = {},
                onRefresh = {},
                onTogglePreviewMute = {},
                onItemFocused = {}
            )
        }
    }

    @Test
    fun homeNetflixExpandedCard() {
        val expandedItem = samplePosterItem(
            "x2", "Stranger Things", "art://poster/st/STRANGER THINGS/0xFF2A090D/0xFFE50914",
            hd = AvailabilityTier.AVAILABLE, uhd = AvailabilityTier.AVAILABLE, jfId = "jfx2",
            backdropUrl = "art://backdrop/st/STRANGER THINGS/0xFF2A090D/0xFFE50914",
            isTop10 = true, netflixBadgeLabel = "New Season"
        ).copy(
            releaseYear = "2016",
            maturityRating = "TV-14",
            voteAverage = 8.6,
            runtimeMinutes = 51,
            mediaBadges = listOf("4K")
        )
        val items = listOf(
            samplePosterItem(
                "x1",
                "Severance",
                "art://poster/sev/SEVERANCE/0xFF0E3A4C/0xFF1CC8B8",
                hd = AvailabilityTier.AVAILABLE,
                jfId = "jfx1"
            ),
            expandedItem,
            samplePosterItem(
                "x3",
                "One Piece",
                "art://poster/op/ONE PIECE/0xFF4D2908/0xFFFFC107",
                hd = AvailabilityTier.AVAILABLE,
                jfId = "jfx3",
                netflixBadgeLabel = "Recently Added"
            ),
            samplePosterItem(
                "x4",
                "Arcane",
                "art://poster/arcane/ARCANE/0xFF1D1038/0xFFE91E63",
                hd = AvailabilityTier.AVAILABLE,
                jfId = "jfx4"
            ),
            samplePosterItem(
                "x5",
                "Andor",
                "art://poster/andor/ANDOR/0xFF1F242D/0xFFFF7043",
                hd = AvailabilityTier.AVAILABLE,
                jfId = "jfx5"
            )
        )
        snapshotScreen("home_netflix_expanded_card") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SeerflixTokens.colors.background)
                    .padding(start = 48.dp, top = 160.dp)
            ) {
                Column {
                    androidx.compose.material3.Text(
                        text = "Today's Top Picks for You",
                        color = SeerflixTokens.colors.textPrimary,
                        fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items.forEach { item ->
                            NetflixPosterCard(
                                item = item,
                                onFocus = {},
                                onClick = {},
                                expandOnFocus = true,
                                expandedPreview = item.id == "x2"
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun collections() {
        val state = HomeUiState(
            activeTab = HomeTab.COLLECTIONS,
            profile = UserProfile("1", "Prerak", "1", "token", avatarColorHex = 0xFFE50914),
            activeDownloadCount = 2,
            isLoading = false,
            collections = listOf(
                CollectionSummary(
                    id = "box_dune",
                    tmdbCollectionId = 726871,
                    name = "Dune Collection",
                    backdropUrl = "art://backdrop/dune/DUNE COLLECTION/0xFF5D2906/0xFFFF9800",
                    ownedCount = 2,
                    totalCount = 3
                ),
                CollectionSummary(
                    id = "box_lotr",
                    tmdbCollectionId = 119,
                    name = "The Lord of the Rings",
                    backdropUrl = "art://backdrop/lotr/MIDDLE EARTH/0xFF1D3524/0xFFD4AF37",
                    ownedCount = 3,
                    totalCount = 3
                ),
                CollectionSummary(
                    id = "box_sv",
                    tmdbCollectionId = 573436,
                    name = "Spider-Verse Collection",
                    backdropUrl = "art://backdrop/spiderverse/SPIDER-VERSE/0xFF2B0A2B/0xFFE50914",
                    ownedCount = 2,
                    totalCount = 3
                ),
                CollectionSummary(
                    id = "box_jw",
                    tmdbCollectionId = 404609,
                    name = "John Wick Collection",
                    backdropUrl = "art://backdrop/johnwick/JOHN WICK/0xFF14182B/0xFF00E5FF",
                    ownedCount = 4,
                    totalCount = 4
                ),
                CollectionSummary(
                    id = "box_br",
                    tmdbCollectionId = 422837,
                    name = "Blade Runner Collection",
                    backdropUrl = "art://backdrop/bladerunner/BLADE RUNNER/0xFF3E1810/0xFFFF9800",
                    ownedCount = 2,
                    totalCount = 2
                ),
                CollectionSummary(
                    id = "box_alien",
                    tmdbCollectionId = 8091,
                    name = "Alien Anthology",
                    backdropUrl = "art://backdrop/alien/ALIEN/0xFF0D2329/0xFF66BB6A",
                    ownedCount = 5,
                    totalCount = 7
                )
            )
        )

        snapshotScreen("collections") {
            HomeContent(
                state = state,
                onOpenDetails = {},
                onPlayDirect = {},
                onOpenSearch = {},
                onOpenRequests = {},
                onSwitchProfile = {},
                onOpenSettings = {},
                onSelectTab = {},
                onRefresh = {},
                onTogglePreviewMute = {},
                onItemFocused = {}
            )
        }
    }

    @Test
    fun homeAppleTv() {
        val state = sampleHomeState(UiPreset.APPLE_TV)
        snapshotScreen("home_apple_tv", preset = UiPreset.APPLE_TV) {
            HomeContent(
                state = state,
                onOpenDetails = {},
                onPlayDirect = {},
                onOpenSearch = {},
                onOpenRequests = {},
                onSwitchProfile = {},
                onOpenSettings = {},
                onSelectTab = {},
                onRefresh = {},
                onTogglePreviewMute = {},
                onItemFocused = {}
            )
        }
    }

    @Test
    fun homeDisneyPlus() {
        val state = sampleHomeState(UiPreset.DISNEY_PLUS)
        snapshotScreen("home_disney_plus", preset = UiPreset.DISNEY_PLUS) {
            HomeContent(
                state = state,
                onOpenDetails = {},
                onPlayDirect = {},
                onOpenSearch = {},
                onOpenRequests = {},
                onSwitchProfile = {},
                onOpenSettings = {},
                onSelectTab = {},
                onRefresh = {},
                onTogglePreviewMute = {},
                onItemFocused = {}
            )
        }
    }

    @Test
    fun appearancePicker() {
        snapshotScreen("appearance_picker", preset = UiPreset.APPLE_TV) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SeerflixTokens.colors.background),
                contentAlignment = Alignment.Center
            ) {
                UiPresetPickerCard(
                    profileName = "Prerak",
                    currentPreset = UiPreset.APPLE_TV,
                    onSelectPreset = {},
                    onDismiss = {}
                )
            }
        }
    }

    private fun sampleHomeState(preset: UiPreset): HomeUiState {
        val dune = sampleDune()
        return HomeUiState(
            activeTab = HomeTab.HOME,
            profile = UserProfile("1", "Prerak", "1", "token", avatarColorHex = 0xFFE50914, uiPreset = preset),
            featuredItem = dune,
            activeDownloadCount = 2,
            isLoading = false,
            rows = listOf(
                CatalogRow(
                    id = "continue_watching",
                    title = "Continue Watching for Prerak",
                    style = RowStyle.CONTINUE_WATCHING,
                    items = listOf(
                        UnifiedMediaItem(
                            id = "cw_sev",
                            tmdbId = 95396,
                            jellyfinId = "jf_sev_ep",
                            mediaType = MediaType.SERIES,
                            title = "Severance",
                            episodeLabel = "S2 • E4",
                            backdropUrl = "art://backdrop/severance/SEVERANCE/0xFF0E3A4C/0xFF1CC8B8",
                            runtimeTicks = 30_000_000_000L,
                            resumePositionTicks = 18_600_000_000L,
                            hdStatus = AvailabilityTier.AVAILABLE,
                            uhdStatus = AvailabilityTier.AVAILABLE
                        ),
                        UnifiedMediaItem(
                            id = "cw_tlou",
                            tmdbId = 100088,
                            jellyfinId = "jf_tlou_ep",
                            mediaType = MediaType.SERIES,
                            title = "The Last of Us",
                            episodeLabel = "S2 • E1",
                            backdropUrl = "art://backdrop/tlou/THE LAST OF US/0xFF283518/0xFFD99B38",
                            runtimeTicks = 36_000_000_000L,
                            resumePositionTicks = 12_600_000_000L,
                            hdStatus = AvailabilityTier.AVAILABLE
                        ),
                        UnifiedMediaItem(
                            id = "cw_arc",
                            tmdbId = 94605,
                            jellyfinId = "jf_arc_ep",
                            mediaType = MediaType.SERIES,
                            title = "Arcane",
                            episodeLabel = "S2 • E7",
                            backdropUrl = "art://backdrop/arcane/ARCANE/0xFF20133A/0xFFE91E63",
                            runtimeTicks = 24_000_000_000L,
                            resumePositionTicks = 19_200_000_000L,
                            hdStatus = AvailabilityTier.AVAILABLE,
                            uhdStatus = AvailabilityTier.AVAILABLE
                        )
                    )
                ),
                CatalogRow(
                    id = "top_10_movies",
                    title = "Top 10 Movies on Lumen Today",
                    style = RowStyle.TOP_10,
                    items = listOf(
                        dune,
                        samplePosterItem(
                            "m2",
                            "Interstellar",
                            "art://poster/interstellar/INTERSTELLAR/0xFF0E1B38/0xFFF4B942",
                            uhd = AvailabilityTier.AVAILABLE,
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jf2",
                            backdropUrl = "art://backdrop/interstellar/INTERSTELLAR/0xFF0E1B38/0xFFF4B942"
                        ),
                        samplePosterItem(
                            "m3",
                            "The Brutalist",
                            "art://poster/brutalist/THE BRUTALIST/0xFF292421/0xFFE07A5F",
                            hd = AvailabilityTier.PROCESSING,
                            hdDl = DownloadProgressInfo(
                                false,
                                "downloading",
                                "2160p",
                                100L,
                                11L,
                                89f,
                                "~2m left",
                                null
                            ),
                            backdropUrl = "art://backdrop/brutalist/THE BRUTALIST/0xFF292421/0xFFE07A5F"
                        ),
                        samplePosterItem(
                            "m4",
                            "Blade Runner 2049",
                            "art://poster/br2049/BLADE RUNNER/0xFF3E1810/0xFFFF9800",
                            uhd = AvailabilityTier.AVAILABLE,
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jf4",
                            backdropUrl = "art://backdrop/br2049/BLADE RUNNER/0xFF3E1810/0xFFFF9800"
                        )
                    )
                ),
                CatalogRow(
                    id = "trending",
                    title = "Trending Now",
                    style = RowStyle.POSTER,
                    items = listOf(
                        samplePosterItem(
                            "t1",
                            "Severance",
                            "art://poster/sev/SEVERANCE/0xFF0E3A4C/0xFF1CC8B8",
                            hd = AvailabilityTier.AVAILABLE,
                            uhd = AvailabilityTier.AVAILABLE,
                            jfId = "jft1",
                            backdropUrl = "art://backdrop/sev/SEVERANCE/0xFF0E3A4C/0xFF1CC8B8"
                        ),
                        samplePosterItem(
                            "t2",
                            "Cyberpunk: Edgerunners",
                            "art://poster/cp/EDGERUNNERS/0xFF1E133D/0xFF00E5FF",
                            hd = AvailabilityTier.AVAILABLE,
                            jfId = "jft2",
                            backdropUrl = "art://backdrop/cp/EDGERUNNERS/0xFF1E133D/0xFF00E5FF"
                        ),
                        samplePosterItem(
                            "t3",
                            "Daredevil: Born Again",
                            "art://poster/dd/DAREDEVIL/0xFF3D0A0E/0xFFE50914",
                            hd = AvailabilityTier.PENDING,
                            backdropUrl = "art://backdrop/dd/DAREDEVIL/0xFF3D0A0E/0xFFE50914"
                        ),
                        samplePosterItem(
                            "t4",
                            "Shōgun",
                            "art://poster/shogun/SHOGUN/0xFF2B1B17/0xFFD4AF37",
                            hd = AvailabilityTier.AVAILABLE,
                            uhd = AvailabilityTier.AVAILABLE,
                            jfId = "jft4",
                            backdropUrl = "art://backdrop/shogun/SHOGUN/0xFF2B1B17/0xFFD4AF37"
                        )
                    )
                )
            )
        )
    }

    // ---- Playback polish (pause screen, More Like This, segments & chapters, recent searches) ----

    private fun playerSession() = PlaybackSessionData(
        itemId = "movie1",
        title = "Dune: Part Two",
        subtitle = "2024",
        streamUrl = "http://example/stream",
        isHls = false,
        mediaSourceId = "src",
        playSessionId = "sess",
        resumeTicks = 0L,
        runtimeTicks = 99_600_000_000L,
        overview = "Paul Atreides unites with Chani and the Fremen while seeking " +
            "revenge against the conspirators who destroyed his family. Facing a choice between the love of " +
            "his life and the fate of the universe, he must prevent a terrible future only he can foresee."
    )

    @androidx.compose.runtime.Composable
    private fun VideoFrame(
        content: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            com.seerflix.tv.ui.components.SizedAsyncImage(
                url = "art://backdrop/dune2/ /0xFF3A2410/0xFFE0A050",
                contentDescription = null,
                width = 1920.dp,
                height = 1080.dp,
                modifier = Modifier.fillMaxSize()
            )
            content()
        }
    }

    @Test
    fun playerPauseScreen() {
        snapshotScreen("player_pause_screen") {
            VideoFrame { com.seerflix.tv.feature.player.PauseInfoOverlay(session = playerSession()) }
        }
    }

    @Test
    fun playerMoreLikeThis() {
        val items = listOf(
            samplePosterItem(
                "m2",
                "Interstellar",
                "art://poster/interstellar/INTERSTELLAR/0xFF0E1B38/0xFFF4B942",
                hd = AvailabilityTier.AVAILABLE,
                uhd = AvailabilityTier.AVAILABLE,
                jfId = "jf2"
            ),
            samplePosterItem(
                "m3",
                "Arrival",
                "art://poster/arrival/ARRIVAL/0xFF1F2A38/0xFF90CAF9",
                hd = AvailabilityTier.AVAILABLE,
                jfId = "jf3"
            ),
            samplePosterItem(
                "m4",
                "Blade Runner 2049",
                "art://poster/br2049/BLADE RUNNER/0xFF3E1810/0xFFFF9800",
                hd = AvailabilityTier.AVAILABLE,
                uhd = AvailabilityTier.AVAILABLE,
                jfId = "jf4"
            ),
            samplePosterItem(
                "m5",
                "Dune",
                "art://poster/dune1/DUNE/0xFF3A2410/0xFFE0A050",
                hd = AvailabilityTier.AVAILABLE,
                uhd = AvailabilityTier.AVAILABLE,
                jfId = "jf5"
            ),
            samplePosterItem(
                "m6",
                "Sicario",
                "art://poster/sicario/SICARIO/0xFF2B1B17/0xFFD4AF37",
                hd = AvailabilityTier.AVAILABLE,
                jfId = "jf6"
            ),
            samplePosterItem(
                "m7",
                "Prisoners",
                "art://poster/prisoners/PRISONERS/0xFF1B2E3C/0xFF90A4AE",
                hd = AvailabilityTier.AVAILABLE,
                jfId = "jf7"
            ),
            samplePosterItem(
                "m8",
                "Enemy",
                "art://poster/enemy/ENEMY/0xFF3D2A0A/0xFFFFD54F",
                hd = AvailabilityTier.AVAILABLE,
                jfId = "jf8"
            )
        )
        snapshotScreen("player_more_like_this") {
            VideoFrame {
                com.seerflix.tv.feature.player.PostPlayOverlay(
                    items = items,
                    ended = false,
                    onPlay = {},
                    onDismiss = {}
                )
            }
        }
    }

    @Test
    fun playerSegmentsAndChapters() {
        fun sec(s: Long) = s * 10_000_000L
        val chapters = listOf(
            com.seerflix.tv.core.model.ChapterMarker(
                "Cold Open",
                0L,
                imageUrl = "art://still/c1/ /0xFF3A2410/0xFFE0A050"
            ),
            com.seerflix.tv.core.model.ChapterMarker(
                "Welcome Back",
                300_000L,
                imageUrl = "art://still/c2/ /0xFF4A3010/0xFFF0B060"
            ),
            com.seerflix.tv.core.model.ChapterMarker(
                "The Retreat",
                900_000L,
                imageUrl = "art://still/c3/ /0xFF1F2A38/0xFF90CAF9"
            ),
            com.seerflix.tv.core.model.ChapterMarker(
                "Woe's Hollow",
                1_500_000L,
                imageUrl = "art://still/c4/ /0xFF3E1810/0xFFFF9800"
            ),
            com.seerflix.tv.core.model.ChapterMarker(
                "The Cave",
                2_100_000L,
                imageUrl = "art://still/c5/ /0xFF2B1B17/0xFFD4AF37"
            ),
            com.seerflix.tv.core.model.ChapterMarker(
                "Revelation",
                2_700_000L,
                imageUrl = "art://still/c6/ /0xFF3D0A0E/0xFFE50914"
            )
        )
        val segments = listOf(
            com.seerflix.tv.core.player.SkipSegment(
                com.seerflix.tv.core.player.SkipSegmentType.INTRO,
                sec(60),
                sec(150)
            ),
            com.seerflix.tv.core.player.SkipSegment(
                com.seerflix.tv.core.player.SkipSegmentType.COMMERCIAL,
                sec(1200),
                sec(1380)
            ),
            com.seerflix.tv.core.player.SkipSegment(
                com.seerflix.tv.core.player.SkipSegmentType.CREDITS,
                sec(2760),
                sec(3000)
            )
        )
        val loader = com.seerflix.tv.core.player.TrickplayThumbnailLoader(okhttp3.OkHttpClient())
        snapshotScreen("player_segments_chapters") {
            VideoFrame {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.44f)
                        .padding(start = 48.dp, bottom = 40.dp)
                ) {
                    com.seerflix.tv.ui.components.HeroPillButton(
                        text = "Skip Ad Break",
                        icon = androidx.compose.material.icons.Icons.Filled.SkipNext,
                        isPrimary = true,
                        onClick = {}
                    )
                    Spacer(Modifier.height(24.dp))
                    com.seerflix.tv.feature.player.OsdSeekBar(
                        positionMs = { 1_250_000L },
                        durationMs = { 3_000_000L },
                        scrubPreviewMs = { null },
                        trickplayInfo = null,
                        trickplayLoader = loader,
                        chapters = chapters,
                        skipSegments = segments,
                        onScrub = {},
                        onScrubFinished = {}
                    )
                }
                com.seerflix.tv.feature.player.ChaptersSideSheet(
                    chapters = chapters,
                    trickplayInfo = null,
                    trickplayLoader = loader,
                    positionMs = { 1_250_000L },
                    onJumpToChapter = {},
                    onClose = {}
                )
            }
        }
    }

    @Test
    fun searchRecent() {
        val state = SearchUiState(
            query = "",
            recentSearches = listOf("Severance", "Denis Villeneuve", "Shōgun", "Studio Ghibli", "The Bear"),
            trendingItems = listOf(
                sampleDune(),
                samplePosterItem(
                    "m2",
                    "Interstellar",
                    "art://poster/interstellar/INTERSTELLAR/0xFF0E1B38/0xFFF4B942",
                    uhd = AvailabilityTier.AVAILABLE,
                    hd = AvailabilityTier.AVAILABLE,
                    jfId = "jf2"
                ),
                samplePosterItem(
                    "m3",
                    "Arrival",
                    "art://poster/arrival/ARRIVAL/0xFF1F2A38/0xFF90CAF9",
                    hd = AvailabilityTier.AVAILABLE,
                    jfId = "jf3"
                ),
                samplePosterItem(
                    "m4",
                    "Blade Runner 2049",
                    "art://poster/br2049/BLADE RUNNER/0xFF3E1810/0xFFFF9800",
                    uhd = AvailabilityTier.AVAILABLE,
                    hd = AvailabilityTier.AVAILABLE,
                    jfId = "jf4"
                ),
                samplePosterItem(
                    "t4",
                    "Shōgun",
                    "art://poster/shogun/SHOGUN/0xFF2B1B17/0xFFD4AF37",
                    hd = AvailabilityTier.AVAILABLE,
                    jfId = "jft4"
                ),
                samplePosterItem(
                    "t5",
                    "Fallout",
                    "art://poster/fallout/FALLOUT/0xFF1B2E3C/0xFFFFD54F",
                    hd = AvailabilityTier.AVAILABLE,
                    jfId = "jft5"
                )
            )
        )
        snapshotScreen("search_recent") {
            SearchContent(
                state = state,
                onBack = {},
                onQueryChange = {},
                onVoiceSearch = {},
                onSelectGenre = {},
                onSelectPerson = {},
                onClearFilter = {},
                onOpenDetails = {}
            )
        }
    }

    private fun snapshotScreen(
        name: String,
        preset: UiPreset = UiPreset.NETFLIX,
        textScale: Float = 1f,
        accessibility: com.seerflix.tv.ui.theme.AccessibilityPrefs = com.seerflix.tv.ui.theme.AccessibilityPrefs(),
        content: @androidx.compose.runtime.Composable () -> Unit
    ) {
        paparazzi.snapshot(name = name) {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalAsyncImagePreviewHandler provides artworkPreviewHandler
            ) {
                SeerflixTheme(preset = preset, textScale = textScale, accessibility = accessibility) {
                    content()
                }
            }
        }
    }

    private fun sampleDune() = UnifiedMediaItem(
        id = "tmdb_movie_693134",
        tmdbId = 693134,
        jellyfinId = "jf_dune_2",
        mediaType = MediaType.MOVIE,
        title = "Dune: Part Two",
        overview = "Paul Atreides unites with Chani and the Fremen while seeking " +
            "revenge against the conspirators who destroyed his family.",
        releaseYear = "2024",
        runtimeMinutes = 166,
        maturityRating = "PG-13",
        voteAverage = 8.4,
        genres = listOf("Sci-Fi", "Adventure"),
        posterUrl = "art://poster/dune2/DUNE PART TWO/0xFF5D2906/0xFFFF9800",
        backdropUrl = "art://backdrop/dune2/DUNE PART TWO/0xFF4A1E08/0xFFFFA726",
        hdStatus = AvailabilityTier.AVAILABLE,
        uhdStatus = AvailabilityTier.AVAILABLE,
        isInMyList = true,
        mediaBadges = listOf("4K", "Dolby Vision", "Dolby Atmos", "CC"),
        resumePositionTicks = 42_000_000_000L,
        runtimeTicks = 99_600_000_000L
    )

    private fun samplePosterItem(
        id: String,
        title: String,
        posterUrl: String,
        hd: AvailabilityTier = AvailabilityTier.UNKNOWN,
        uhd: AvailabilityTier = AvailabilityTier.UNKNOWN,
        jfId: String? = null,
        hdDl: DownloadProgressInfo? = null,
        backdropUrl: String? = null,
        isTop10: Boolean = false,
        netflixBadgeLabel: String? = null
    ) = UnifiedMediaItem(
        id = id,
        tmdbId = abs(id.hashCode()),
        jellyfinId = jfId,
        mediaType = MediaType.MOVIE,
        title = title,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        hdStatus = hd,
        uhdStatus = uhd,
        hdDownload = hdDl,
        isTop10 = isTop10,
        netflixBadgeLabel = netflixBadgeLabel
    )

    private fun renderSyntheticArtwork(uri: String): Bitmap {
        val parts = uri.removePrefix("art://").split("/")
        val kind = parts.getOrElse(0) { "poster" }
        val label = parts.getOrElse(2) { "LUMEN" }
        val primary = parts.getOrNull(3)?.removePrefix("0x")?.toLongOrNull(16)?.toInt() ?: 0xFF1F2937.toInt()
        val accent = parts.getOrNull(4)?.removePrefix("0x")?.toLongOrNull(16)?.toInt() ?: 0xFFE50914.toInt()

        val (w, h) = when (kind) {
            "backdrop" -> 960 to 540
            "still" -> 480 to 270
            "cast" -> 220 to 220
            else -> 360 to 540
        }

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Rich atmospheric gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0xFF0A0A0C.toInt(), primary, 0xFF0E0E12.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Dramatic lighting orb / horizon glow
        val glowX = if (kind == "backdrop") w * 0.72f else w * 0.52f
        val glowY = if (kind == "backdrop") h * 0.36f else h * 0.38f
        val glowRadius = maxOf(w, h) * 0.55f
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                glowX, glowY, glowRadius,
                intArrayOf(
                    (accent and 0x00FFFFFF) or 0xAA000000.toInt(),
                    (primary and 0x00FFFFFF) or 0x44000000,
                    0x00000000
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(glowX, glowY, glowRadius, glowPaint)

        // Stylized silhouette shapes for depth
        val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33000000
        }
        if (kind == "backdrop") {
            canvas.drawOval(RectF(w * 0.48f, h * 0.58f, w * 1.15f, h * 1.25f), shapePaint)
            canvas.drawOval(RectF(w * 0.32f, h * 0.68f, w * 0.85f, h * 1.2f), shapePaint)
        } else if (kind == "cast") {
            // Stylized portrait silhouette
            val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF }
            canvas.drawCircle(w * 0.5f, h * 0.38f, w * 0.17f, headPaint)
            canvas.drawOval(RectF(w * 0.24f, h * 0.60f, w * 0.76f, h * 1.05f), headPaint)
        } else if (kind == "still") {
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x22FFFFFF
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawRect(10f, 10f, w - 10f, h - 10f, framePaint)
        } else {
            // Cinematic poster graphic & title treatment
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x22FFFFFF
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawRect(14f, 14f, w - 14f, h - 14f, framePaint)

            val displayLabel = label.take(14)
            val scaleFactor = if (displayLabel.length > 10) 0.082f else 0.105f
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xEEFFFFFF.toInt()
                textSize = (w * scaleFactor).coerceAtLeast(20f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.06f
            }
            canvas.drawText(displayLabel, w * 0.5f, h * 0.76f, titlePaint)

            val accentLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                strokeWidth = 4f
            }
            canvas.drawLine(w * 0.28f, h * 0.81f, w * 0.72f, h * 0.81f, accentLine)
        }

        return bitmap
    }
}
