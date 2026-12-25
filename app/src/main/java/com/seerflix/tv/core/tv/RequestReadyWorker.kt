package com.seerflix.tv.core.tv

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.ReadyRequestAlert
import com.seerflix.tv.core.network.SessionPreferences
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first

class RequestReadyWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun preferences(): SessionPreferences
        fun catalogRepository(): UnifiedCatalogRepository
        fun tvChannelSyncManager(): TvChannelSyncManager
    }

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            WorkerEntryPoint::class.java
        )
        val prefs = entryPoint.preferences()
        prefs.warmup()
        if (!prefs.isSeerrConfigured) return Result.success()

        val activeProfile = prefs.activeProfileFlow.first() ?: return Result.success()
        val repo = entryPoint.catalogRepository()
        val tvSync = entryPoint.tvChannelSyncManager()
        // The launcher's Watch Next row is shared by every profile: "Ready" promotions made while
        // an adult profile was active must not stay there for a Kids / rating-limited one.
        if (activeProfile.isRestricted) {
            tvSync.removeReadyPromotions { jfId -> repo.isLibraryTitleAllowed(jfId, activeProfile) }
        }

        // One cheap call first: most runs find nothing new, and then neither the library index
        // nor 50 per-title Seerr lookups are needed.
        val statuses = repo.loadRequestStatuses().getOrNull()
            ?: return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.success()

        val seenOwner = "${activeProfile.id}|${prefs.cachedSeerrLocalUrl}|${prefs.cachedSeerrUrl}"
        val previouslyTracked = prefs.getTrackedPendingRequestIds(seenOwner)
        val previouslySeen = prefs.getSeenRequestIds(seenOwner)
        val currentlyPendingOrProcessing = statuses
            .filter { it.mediaStatus == AvailabilityTier.PENDING || it.mediaStatus == AvailabilityTier.PROCESSING }
            .map { it.requestId }
            .toSet()
        // Pending at the last check and in the library now, or requested *and* fulfilled since
        // the last check (a movie that downloads in minutes never shows up as pending here).
        // (Unseen ones only when fully available: a new season of a partly available show is
        // "partly available" before anything of it has downloaded.)
        val newlyAvailableIds = statuses
            .filter {
                (it.mediaStatus.isInLibrary && it.requestId in previouslyTracked) ||
                    (
                        it.mediaStatus == AvailabilityTier.AVAILABLE && previouslySeen != null &&
                            it.requestId !in previouslySeen
                        )
            }
            .map { it.requestId }
            .toSet()

        val newlyAvailable = if (newlyAvailableIds.isEmpty()) {
            emptyList()
        } else {
            // With the profile: an index rebuilt without it carries no rating cap.
            repo.refreshLibraryIndex(activeProfile.jellyfinUserId, activeProfile = activeProfile)
            repo.loadRequestsHub(onlyRequestIds = newlyAvailableIds).getOrNull()
                ?: return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.success()
        }

        if (newlyAvailable.isNotEmpty()) {
            val alerts = newlyAvailable.map { req ->
                val jfId = repo.findJellyfinIdForTmdb(req.tmdbId, req.mediaType)
                ReadyRequestAlert(
                    requestId = req.requestId,
                    tmdbId = req.tmdbId,
                    jellyfinId = jfId,
                    mediaType = req.mediaType,
                    title = req.title,
                    posterUrl = req.posterUrl,
                    timestampMs = System.currentTimeMillis()
                )
            }
            prefs.addReadyRequestAlerts(alerts)
            // The launcher's Watch Next row is shared by every profile: never put another
            // member's request there while a restricted (Kids / rating-limited) profile is active.
            // A PIN-locked profile's titles stay off it too (the launcher needs no PIN).
            if (!activeProfile.isRestricted && !activeProfile.hasPin) {
                alerts.forEach { tvSync.promoteNewReleaseToWatchNext(it, uiLanguage = activeProfile.uiLanguage) }
            }
        }

        prefs.saveTrackedPendingRequestIds(currentlyPendingOrProcessing, seenOwner)
        // Remembered across runs (not just this page) so requests sliding into the 50-item window
        // from further back aren't mistaken for new ones.
        prefs.saveSeenRequestIds(
            seenOwner,
            ((previouslySeen ?: emptySet()) + statuses.map { it.requestId }).takeLastIds()
        )
        return Result.success()
    }

    private fun Set<Int>.takeLastIds(max: Int = 2_000): Set<Int> =
        if (size <= max) this else sortedDescending().take(max).toSet()

    companion object {
        const val WORK_NAME = "seerflix_request_ready_poll"
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
