package com.seerflix.tv.feature.home

import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.model.UserProfile

internal fun pickInitialFeatured(rows: List<CatalogRow>): UnifiedMediaItem? =
    rows.firstOrNull { it.id != "continue_watching" }?.items?.firstOrNull()
        ?: rows.firstOrNull()?.items?.firstOrNull()

/** The profile fields that change what Home shows. */
internal fun UserProfile.homeContentSignature(): List<Any?> = listOf(
    id, jellyfinUserId, effectiveRatingLimit, kidsMode, allowKidsRequests, hiddenHomeRowIds, homeRowOrder,
    pinnedLibraryIds, mergeNextUpIntoContinueWatching, metadataLanguage
)
