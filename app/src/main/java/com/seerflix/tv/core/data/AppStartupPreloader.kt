package com.seerflix.tv.core.data

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.seerflix.tv.core.model.AvailabilityFilter
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.GenreFilterOption
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.ServerConfig
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.feature.home.HomeTab
import com.seerflix.tv.feature.home.toHomeTab
import com.seerflix.tv.ui.components.TOP10_POSTER_HEIGHT
import com.seerflix.tv.ui.components.TOP10_POSTER_WIDTH
import com.seerflix.tv.ui.components.WIDESCREEN_CARD_WIDTH
import com.seerflix.tv.ui.components.buildSizedImageRequest
import com.seerflix.tv.ui.theme.CardPresentationStyle
import com.seerflix.tv.ui.theme.Top10Style
import com.seerflix.tv.ui.theme.specForPreset
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Coordinates cold-start preloading while the animated splash screen is visible so that Home
 * (or the profile picker) opens with its rows, library index, and first-screen artwork already
 * resident in memory — eliminating the initial spinner flash and poster pop-in/jank.
 */
@Singleton
class AppStartupPreloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authRepository: AuthRepository,
    private val catalogRepository: UnifiedCatalogRepository,
    private val homeContentCache: HomeContentCache,
    private val prefs: SessionPreferences
) {
    enum class StartRoute {
        SETUP,
        PROFILES,
        HOME
    }

    data class PreloadedHomeData(
        val profileId: String,
        val tab: HomeTab,
        val cacheKey: HomeContentCache.Key?,
        val rows: List<CatalogRow>,
        val featured: UnifiedMediaItem?,
        val fromNetwork: Boolean
    )

    data class StartupResult(
        val route: StartRoute,
        val activeProfile: UserProfile?,
        val hasPreloadedHome: Boolean
    )

    private val handoff = StartupHomeHandoff()

    /**
     * One-shot handoff to [com.seerflix.tv.feature.home.HomeViewModel] so it can paint the
     * preloaded rows on frame 0 without flashing a loading spinner.
     */
    fun consumePreloadedHome(profileId: String, tab: HomeTab): PreloadedHomeData? =
        handoff.consume(profileId, tab)

    /**
     * Peek without consuming (used by HomeViewModel to initialize its StateFlow synchronously
     * before the first composition frame).
     */
    fun peekPreloadedHome(): PreloadedHomeData? = handoff.peek()

    /**
     * Warms DataStore, Coil's [ImageLoader], the disk library index, Home rows, and first-screen
     * artwork within a strict time budget so startup stays brisk even on slow or offline servers.
     */
    suspend fun preload(
        screenWidthDp: Int,
        density: Float
    ): StartupResult = withContext(Dispatchers.IO) {
        authRepository.warmup()
        val config = authRepository.serverConfigFlow.first()
        val activeProfile = authRepository.activeProfileFlow.first()
        val imageLoader by lazy { SingletonImageLoader.get(context) }

        val route = when {
            !config.isConfigured -> StartRoute.SETUP
            activeProfile == null || activeProfile.hasPin -> StartRoute.PROFILES
            else -> StartRoute.HOME
        }

        when (route) {
            StartRoute.SETUP -> StartupResult(route, activeProfile, hasPreloadedHome = false)
            StartRoute.PROFILES -> {
                // Warm profile avatars so the profile picker paints instantly.
                val profiles = runCatching { authRepository.profilesFlow.first() }.getOrDefault(emptyList())
                val avatarPx = (132f * density).roundToInt().coerceAtLeast(1)
                withTimeoutOrNull(PRELOAD_IMAGE_BUDGET_MS) {
                    coroutineScope {
                        val gate = Semaphore(4)
                        profiles.mapNotNull { it.avatarUrl?.takeIf(String::isNotBlank) }
                            .distinct()
                            .take(8)
                            .map { url ->
                                async {
                                    gate.withPermit {
                                        runCatching {
                                            imageLoader.execute(
                                                buildSizedImageRequest(
                                                    context,
                                                    url,
                                                    avatarPx,
                                                    avatarPx,
                                                    maxRequestWidthPx = 240
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            .awaitAll()
                    }
                }
                StartupResult(route, activeProfile, hasPreloadedHome = false)
            }
            StartRoute.HOME -> {
                val profile = activeProfile!!
                val preloaded = preloadHome(profile, config, imageLoader, screenWidthDp, density)
                StartupResult(route, profile, hasPreloadedHome = preloaded != null)
            }
        }
    }

    /** Background scope for fire-and-forget cache writes and index warmups that may outlive splash. */
    private val backgroundScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
    )

    private suspend fun preloadHome(
        profile: UserProfile,
        config: ServerConfig,
        imageLoader: ImageLoader,
        screenWidthDp: Int,
        density: Float
    ): PreloadedHomeData? = coroutineScope {
        // Warm the library index from disk concurrently on backgroundScope (not this coroutineScope)
        // The index is optional. Do not extend the splash once visible content is ready.
        backgroundScope.launch {
            runCatching { catalogRepository.warmLibraryIndexFromDisk(profile.jellyfinUserId) }
        }

        val rawStartTab = profile.defaultStartupTab.toHomeTab()
        val startTab = if (profile.isRestricted &&
            (rawStartTab == HomeTab.LIVE_TV || rawStartTab == HomeTab.COLLECTIONS)
        ) {
            HomeTab.HOME
        } else {
            rawStartTab
        }
        val cacheKey = prefs.homeCacheKeyFor(
            profile,
            startTab,
            GenreFilterOption.ALL_GENRES.first(),
            AvailabilityFilter.ALL,
            config
        )
        val jfBase = prefs.cachedResolvedJellyfinUrl.ifBlank { prefs.cachedJellyfinUrl }
        val extraBases = prefs.extraServers.associate { it.id to prefs.resolvedUrlFor(it.id) }

        // 1. Instant path: read cached Home rows from disk (~15-30 ms).
        var rows: List<CatalogRow>? = cacheKey?.let { key ->
            runCatching { homeContentCache.read(key, jfBase, extraBases) }.getOrNull()
        }?.takeIf { it.isNotEmpty() }
        var fromNetwork = false

        // 2. Cold first-run path (no disk cache yet): fetch Home rows while splash plays, up to budget.
        if (rows == null && startTab != HomeTab.COLLECTIONS && startTab != HomeTab.LIVE_TV) {
            val fetched = withTimeoutOrNull(COLD_NETWORK_BUDGET_MS) {
                runCatching {
                    when (startTab) {
                        HomeTab.NEW_AND_POPULAR -> catalogRepository.loadNewAndPopular(
                            userId = profile.jellyfinUserId,
                            availabilityFilter = AvailabilityFilter.ALL,
                            activeProfile = profile,
                            forceRefresh = false
                        )
                        HomeTab.MY_LIST -> {
                            val listItems = catalogRepository.loadMyList(profile.jellyfinUserId)
                            if (listItems.isEmpty()) {
                                emptyList()
                            } else {
                                listOf(CatalogRow("my_list_page", "My List", RowStyle.POSTER, listItems))
                            }
                        }
                        else -> catalogRepository.loadHomeRows(
                            userId = profile.jellyfinUserId,
                            filterType = startTab.filter,
                            genreFilter = null,
                            availabilityFilter = AvailabilityFilter.ALL,
                            activeProfile = profile,
                            forceRefresh = false
                        )
                    }
                }.getOrNull()
            }
            if (!fetched.isNullOrEmpty()) {
                rows = fetched
                fromNetwork = true
                if (cacheKey != null) {
                    backgroundScope.launch {
                        runCatching {
                            homeContentCache.write(
                                cacheKey,
                                fetched,
                                jfBase,
                                extraBases
                            )
                        }
                    }
                }
            }
        }

        val resolvedRows = rows ?: return@coroutineScope null

        val featured = resolvedRows.firstOrNull { it.id != "continue_watching" }?.items?.firstOrNull()
            ?: resolvedRows.firstOrNull()?.items?.firstOrNull()
        val preloaded = PreloadedHomeData(
            profileId = profile.id,
            tab = startTab,
            cacheKey = cacheKey,
            rows = resolvedRows,
            featured = featured,
            fromNetwork = fromNetwork
        )
        handoff.put(preloaded)

        // 3. Pre-decode the hero backdrop + first two rows' visible cards into Coil's memory cache
        //    at the exact pixel dimensions SizedAsyncImage will request on frame 0.
        val imageBudget = if (fromNetwork) 650L else PRELOAD_IMAGE_BUDGET_MS
        withTimeoutOrNull(imageBudget) {
            preloadVisibleArtwork(
                imageLoader = imageLoader,
                preset = profile.uiPreset,
                featured = featured,
                rows = resolvedRows,
                screenWidthDp = screenWidthDp,
                density = density
            )
        }
        preloaded
    }

    private suspend fun preloadVisibleArtwork(
        imageLoader: ImageLoader,
        preset: UiPreset,
        featured: UnifiedMediaItem?,
        rows: List<CatalogRow>,
        screenWidthDp: Int,
        density: Float
    ) = coroutineScope {
        val spec = specForPreset(preset)
        val requests = ArrayList<coil3.request.ImageRequest>(20)
        val seenKeys = HashSet<String>(24)

        fun addRequest(url: String?, widthDp: Float, heightDp: Float, maxWidthPx: Int = 1280) {
            if (url.isNullOrBlank()) return
            val wPx = (widthDp * density).roundToInt().coerceAtLeast(1)
            val hPx = (heightDp * density).roundToInt().coerceAtLeast(1)
            val dedupe = "$url|$wPx|$hPx"
            if (!seenKeys.add(dedupe)) return
            requests += buildSizedImageRequest(context, url, wPx, hPx, maxRequestWidthPx = maxWidthPx)
        }

        // Hero backdrop & clear logo first (highest visual impact on frame 0).
        if (featured != null) {
            addRequest(
                url = featured.backdropUrl ?: featured.posterUrl,
                widthDp = screenWidthDp.toFloat().coerceAtLeast(960f),
                heightDp = spec.heroHeightDp.toFloat(),
                maxWidthPx = 1280
            )
            featured.clearLogoUrl?.takeIf { it.isNotBlank() }?.let { logo ->
                val logoH = when (preset) {
                    UiPreset.APPLE_TV -> 66f
                    UiPreset.NETFLIX -> 64f
                    else -> 56f
                }
                addRequest(logo, widthDp = screenWidthDp * 0.46f, heightDp = logoH, maxWidthPx = 480)
            }
        }

        // First 2 rows: ~7 cards for row 0, ~6 cards for row 1 (exact sizes matching MediaCard.kt).
        rows.take(2).forEachIndexed { rowIdx, row ->
            val count = if (rowIdx == 0) 7 else 6
            row.items.take(count).forEach { item ->
                when (row.style) {
                    RowStyle.CONTINUE_WATCHING -> {
                        val w = if (preset == UiPreset.APPLE_TV) 228f else 212f
                        addRequest(item.backdropUrl ?: item.posterUrl, w, w * 9f / 16f)
                    }
                    RowStyle.TOP_10 -> when (spec.top10Style) {
                        Top10Style.CORNER_PILL_BADGE ->
                            addRequest(item.backdropUrl ?: item.posterUrl, 232f, 232f * 9f / 16f)
                        Top10Style.SAPPHIRE_BADGE ->
                            addRequest(item.posterUrl ?: item.backdropUrl, 146f, 219f)
                        Top10Style.OUTLINED_NUMERAL ->
                            addRequest(
                                item.posterUrl ?: item.backdropUrl,
                                TOP10_POSTER_WIDTH.value,
                                TOP10_POSTER_HEIGHT.value
                            )
                    }
                    else -> {
                        if (spec.cardStyle == CardPresentationStyle.WIDESCREEN_16_9) {
                            val w = WIDESCREEN_CARD_WIDTH.value
                            addRequest(item.backdropUrl ?: item.posterUrl, w, w * 9f / 16f)
                        } else {
                            val w = if (preset == UiPreset.DISNEY_PLUS) 142f else 136f
                            addRequest(item.posterUrl ?: item.backdropUrl, w, w * 1.5f)
                        }
                    }
                }
            }
        }

        // Decode with bounded concurrency so we fill memory cache quickly without saturating CPU.
        val gate = Semaphore(4)
        requests.map { req ->
            async {
                gate.withPermit {
                    runCatching { imageLoader.execute(req) }
                }
            }
        }.awaitAll()
    }

    companion object {
        private const val PRELOAD_IMAGE_BUDGET_MS = 1_500L
        private const val COLD_NETWORK_BUDGET_MS = 2_300L
    }
}

/** Thread-safe one-shot handoff from the startup splash preloader to HomeViewModel. */
internal class StartupHomeHandoff {
    @Volatile
    private var pending: AppStartupPreloader.PreloadedHomeData? = null

    fun put(data: AppStartupPreloader.PreloadedHomeData) {
        pending = data
    }

    fun peek(): AppStartupPreloader.PreloadedHomeData? = pending

    @Synchronized
    fun consume(profileId: String, tab: HomeTab): AppStartupPreloader.PreloadedHomeData? {
        val current = pending ?: return null
        if (current.profileId != profileId || current.tab != tab) return null
        pending = null
        return current
    }
}
