package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.iptv.IPTV_CARD
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.player.YouTubeTrailerResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Owns focus dwell, metadata enrichment, and cancellable trailer preview work for Home. */
internal class HomeHeroPreviewCoordinator(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<HomeUiState>,
    private val featuredStateFlow: MutableStateFlow<FeaturedHeroState>,
    private val catalogRepository: UnifiedCatalogRepository,
    private val trailerResolver: YouTubeTrailerResolver
) {
    @Volatile private var focusPreviewJob: Job? = null

    /** The item the hero is showing or about to show (the target of [focusPreviewJob]). */
    @Volatile private var focusTargetId: String? = null

    /** False while Home is scrolled into the rows (the hero, and so its trailer, is off screen). */
    @Volatile private var heroVisible = true

    fun setHeroVisible(visible: Boolean) {
        if (heroVisible == visible) return
        heroVisible = visible
        if (visible) {
            // Back at the top: resolve the trailer that was skipped while scrolled away.
            val featured = featuredStateFlow.value.featuredItem ?: uiStateFlow.value.featuredItem ?: return
            val state = uiStateFlow.value
            if (featuredStateFlow.value.previewStream == null && state.profile?.let {
                    it.autoplayPreviews && !it.reduceMotion
                } == true
            ) {
                onItemFocused(featured, force = true)
            }
        }
    }

    /** Cancel outstanding work before changing profile or parental constraints. */
    fun reset() {
        focusPreviewJob?.cancel()
        focusTargetId = null
    }

    fun onItemFocused(item: UnifiedMediaItem, force: Boolean = false) {
        if (!force) {
            if (focusTargetId == item.id) return
            if (featuredStateFlow.value.featuredItem?.id == item.id) {
                // Back on the featured card (A -> B -> A) before B's delayed switch fired:
                // cancel it, or the hero would change to B while A is focused.
                focusPreviewJob?.cancel()
                focusTargetId = item.id
                return
            }
        }
        focusTargetId = item.id
        focusPreviewJob?.cancel()
        focusPreviewJob = scope.launch(Dispatchers.IO) {
            if (!force) {
                delay(160L)
            }
            // Only update featuredStateFlow so Home rows, nav bar, and LazyColumn never recompose on focus moves.
            featuredStateFlow.update { it.copy(featuredItem = item, previewStream = null) }

            if (item.boxSetId != null || item.id.startsWith(IPTV_CARD)) return@launch
            val profile = uiStateFlow.value.profile ?: return@launch

            val needsMetadataEnrichment = item.overview.isBlank() ||
                (item.backdropUrl == null && item.posterUrl == null)
            val needsTrailerEnrichment = heroVisible && profile.autoplayPreviews && !profile.reduceMotion &&
                item.youtubeTrailerKey == null &&
                item.localTrailerItemId == null

            // Extra dwell before firing network detail enrichment so rapid D-pad scanning never
            // spams HTTP requests or GC allocations on titles the user only passed through.
            if (!force && (needsMetadataEnrichment || needsTrailerEnrichment)) {
                delay(320L)
            }

            val mergedFeatured: UnifiedMediaItem? = if (needsMetadataEnrichment || needsTrailerEnrichment) {
                val enriched = catalogRepository.loadFullDetails(
                    userId = profile.jellyfinUserId,
                    tmdbId = item.tmdbId,
                    jellyfinId = item.jellyfinId,
                    mediaType = item.mediaType
                ).getOrNull()

                ensureActive()
                enriched?.copy(
                    id = item.id,
                    jellyfinId = if (item.mediaType == MediaType.EPISODE && !item.jellyfinId.isNullOrBlank()) {
                        item.jellyfinId
                    } else {
                        enriched.jellyfinId ?: item.jellyfinId
                    },
                    episodeLabel = item.episodeLabel ?: enriched.episodeLabel,
                    resumePositionTicks = if (item.resumePositionTicks > 0L) {
                        item.resumePositionTicks
                    } else {
                        enriched.resumePositionTicks
                    }
                )?.also { merged ->
                    featuredStateFlow.update { state ->
                        if (state.featuredItem?.id == item.id) {
                            state.copy(featuredItem = merged)
                        } else {
                            state
                        }
                    }
                }
            } else {
                item
            }

            if (!profile.autoplayPreviews || profile.reduceMotion || !heroVisible) return@launch

            delay(1400L)
            if (!heroVisible) return@launch
            val target = mergedFeatured ?: item
            val stream = trailerResolver.resolvePreview(
                localTrailerId = target.localTrailerItemId,
                youtubeKey = target.youtubeTrailerKey
            )
            ensureActive()
            if (stream != null) {
                featuredStateFlow.update { state ->
                    if (state.featuredItem?.id == item.id) {
                        state.copy(previewStream = stream)
                    } else {
                        state
                    }
                }
            }
        }
    }
}
