package com.seerflix.tv.feature.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.data.UpcomingDateFormatter
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.CollectionSummary
import com.seerflix.tv.core.model.EpisodeSummary
import com.seerflix.tv.core.model.SeasonSummary
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.core.player.QueueEntry
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.components.NetflixPosterCard
import com.seerflix.tv.ui.theme.SeerflixTokens

/** Holds which header action button currently has focus; deliberately not snapshot state. */
internal class ActionFocusTracker {
    var focusedKey: String? = null
}

/** Initial-focus bookkeeping for one Details screen. */
internal class DetailsFocusMemory {
    /** State so the Back button becomes focusable once the primary action has focus. */
    var initialFocusDone: Boolean by mutableStateOf(false)

    /** The user pressed a D-pad direction since the screen opened (not snapshot state). */
    var userMovedFocus: Boolean = false

    /** Selected section tab; state so switching tabs recomposes the list. */
    var section: DetailsSection? by mutableStateOf(null)

    /** The episode last started from the list, so Back from the player lands on it. */
    var lastPlayedEpisodeId: String? = null

    /** Bumped to make the header put focus on its primary action again. */
    var refocusHeaderRequests: Int by mutableStateOf(0)

    companion object {
        val Saver: Saver<DetailsFocusMemory, Any> = listSaver(
            save = { listOf(it.initialFocusDone, it.section?.name.orEmpty(), it.lastPlayedEpisodeId.orEmpty()) },
            restore = { saved ->
                DetailsFocusMemory().apply {
                    val episodeId = (saved[2] as String).takeIf { it.isNotEmpty() }
                    // Re-entering without an episode to return to lets the header focus Play again,
                    // without mutating snapshot state during composition.
                    initialFocusDone = (saved[0] as Boolean) && episodeId != null
                    section = (saved[1] as String).takeIf { it.isNotEmpty() }
                        ?.let { name -> DetailsSection.entries.firstOrNull { it.name == name } }
                    lastPlayedEpisodeId = episodeId
                }
            }
        )
    }
}

internal enum class DetailsSection {
    EPISODES, VERSIONS, EXTRAS, TRAILERS, CAST, COLLECTION, MORE_LIKE_THIS
}

internal fun DetailsSection.label(s: UiStrings): String = when (this) {
    DetailsSection.EPISODES -> s.detailsTabEpisodes
    DetailsSection.VERSIONS -> s.labelVersions
    DetailsSection.EXTRAS -> s.labelExtras
    DetailsSection.TRAILERS -> s.detailsTrailersMore
    DetailsSection.CAST -> s.detailsCast
    DetailsSection.COLLECTION -> s.detailsTabCollection
    DetailsSection.MORE_LIKE_THIS -> s.detailsMoreLikeThis
}

@Immutable
internal data class DetailsEpisodesCallbacks(
    val onSelectSeason: (SeasonSummary) -> Unit,
    val onPlayItem: (String, String?) -> Unit,
    val onOpenRequestModal: () -> Unit,
    val extraActions: DetailsExtraActions
)

internal data class DetailsEpisodesParams(
    val state: DetailsUiState,
    val item: UnifiedMediaItem,
    val playableSeasonEps: List<EpisodeSummary>,
    val focusMemory: DetailsFocusMemory,
    val returnEpisodeFocusRequester: FocusRequester
)

/**
 * Tabs for the sections under the header. A tab is chosen as soon as it is focused, so moving
 * along the tabs previews each section and Down goes straight into it.
 */
@Composable
internal fun DetailsSectionTabs(
    sections: List<DetailsSection>,
    selected: DetailsSection?,
    onSelect: (DetailsSection) -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    if (sections.size == 1) {
        // A single section needs no tabs: just its heading.
        Text(
            text = sections.first().label(strings),
            color = colors.white,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 48.dp, end = 48.dp, top = 14.dp)
        )
        return
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(start = 40.dp, end = 40.dp, top = 8.dp)
    ) {
        items(sections, key = { it.name }) { section ->
            DetailsSectionTabItem(
                label = section.label(strings),
                isSelected = section == selected,
                onSelect = { onSelect(section) }
            )
        }
    }
}

@Composable
private fun DetailsSectionTabItem(
    label: String,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) colors.white else Color.Transparent)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onSelect()
            }
            .clickable(onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = when {
                focused -> colors.deepBlack
                isSelected -> colors.white
                else -> colors.textSecondary
            },
            fontSize = 16.sp,
            fontWeight = if (isSelected || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (isSelected && !focused) colors.accent else Color.Transparent)
        )
    }
}

internal fun LazyListScope.detailsEpisodesSection(
    params: DetailsEpisodesParams,
    callbacks: DetailsEpisodesCallbacks
) {
    val state = params.state
    val item = params.item
    val playableSeasonEps = params.playableSeasonEps
    val focusMemory = params.focusMemory
    val returnEpisodeFocusRequester = params.returnEpisodeFocusRequester

    item(key = "seasons_bar") {
        SeasonsTabBar(
            seasons = item.seasons,
            selectedSeasonNumber = state.selectedSeasonNumber,
            selectedSeasonKey = state.selectedSeasonKey,
            onSelectSeason = callbacks.onSelectSeason
        )
    }

    if (!state.episodesLoading && playableSeasonEps.isNotEmpty()) {
        item(key = "season_actions") {
            SeasonActionsBar(
                playableSeasonEps = playableSeasonEps,
                focusMemory = focusMemory,
                extraActions = callbacks.extraActions
            )
        }
    }

    when {
        state.episodesLoading -> {
            // Static placeholders (no endlessly spinning indicator on a weak SoC).
            items(EPISODE_SKELETON_KEYS, key = { it }) {
                EpisodeRowSkeleton(modifier = Modifier.padding(horizontal = 48.dp, vertical = 6.dp))
            }
        }
        state.episodes.isEmpty() -> {
            item(key = "episodes_empty") {
                val colors = SeerflixTokens.colors
                val strings = AppStrings.current
                Text(
                    text = strings.homeNothingYet,
                    color = colors.textSecondary,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 48.dp, vertical = 20.dp)
                )
            }
        }
        else -> {
            val activeSeason = state.selectedSeasonIn(item.seasons)
            val activeSeasonStatus = when {
                activeSeason == null -> item.overallAvailability
                activeSeason.hdStatus != AvailabilityTier.UNKNOWN -> activeSeason.hdStatus
                activeSeason.uhdStatus != AvailabilityTier.UNKNOWN -> activeSeason.uhdStatus
                else -> item.overallAvailability
            }
            items(state.episodes, key = { it.id }) { ep ->
                val strings = AppStrings.current
                EpisodeRowCard(
                    episode = ep,
                    seasonStatus = activeSeasonStatus,
                    canRequest = state.isSeerrConfigured && state.canSubmitRequests,
                    onClick = {
                        handleEpisodeClick(
                            ep = ep,
                            activeSeasonStatus = activeSeasonStatus,
                            strings = strings,
                            focusMemory = focusMemory,
                            callbacks = callbacks
                        )
                    },
                    onLongClick = if (ep.isAvailableInJellyfin) {
                        { callbacks.extraActions.onOpenEpisodeMenu(ep) }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .then(
                            if (ep.id == focusMemory.lastPlayedEpisodeId) {
                                Modifier.focusRequester(returnEpisodeFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 48.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun handleEpisodeClick(
    ep: EpisodeSummary,
    activeSeasonStatus: AvailabilityTier,
    strings: UiStrings,
    focusMemory: DetailsFocusMemory,
    callbacks: DetailsEpisodesCallbacks
) {
    if (ep.isAvailableInJellyfin) {
        focusMemory.lastPlayedEpisodeId = ep.id
        callbacks.onPlayItem(ep.id, null)
    } else if (ep.isUnreleased() && activeSeasonStatus.isRequestedOrDownloading) {
        val dateLabel = UpcomingDateFormatter.formatReleaseDateLabel(
            ep.airDate,
            strings,
            isEpisode = true
        )
        val msg = if (dateLabel != null) {
            strings.detailsAlreadyRequestedAirs.format(dateLabel)
        } else {
            strings.detailsAlreadyRequestedSoon
        }
        callbacks.extraActions.onShowInfoBanner(msg)
    } else {
        callbacks.onOpenRequestModal()
    }
}

@Composable
private fun SeasonsTabBar(
    seasons: List<SeasonSummary>,
    selectedSeasonNumber: Int,
    selectedSeasonKey: String?,
    onSelectSeason: (SeasonSummary) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Index-qualified key: Jellyfin-only seasons without an IndexNumber
        // all map to seasonNumber 1, and a duplicate key crashes the row.
        itemsIndexed(
            seasons,
            key = { idx, s -> "season_${idx}_${s.seasonNumber}" }
        ) { _, season ->
            SeasonTabChip(
                label = season.name,
                isSelected = selectedSeasonKey?.let { it == seasonSelectionKey(season) }
                    ?: (season.seasonNumber == selectedSeasonNumber),
                isAvailable = season.isPlayable,
                onClick = { onSelectSeason(season) }
            )
        }
    }
}

@Composable
private fun SeasonActionsBar(
    playableSeasonEps: List<EpisodeSummary>,
    focusMemory: DetailsFocusMemory,
    extraActions: DetailsExtraActions
) {
    val strings = AppStrings.current
    val allWatched = remember(playableSeasonEps) { playableSeasonEps.all { it.isWatched } }
    val seasonQueue = remember(playableSeasonEps, strings) {
        playableSeasonEps.map { ep ->
            QueueEntry(
                itemId = ep.id,
                title = strings.episodeCodeTitle.format(ep.seasonNumber, ep.episodeNumber, ep.name)
            )
        }
    }
    Row(
        modifier = Modifier.padding(horizontal = 48.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HeroPillButton(
            text = strings.actionPlayAll,
            icon = Icons.Filled.PlayArrow,
            isPrimary = false,
            onClick = {
                focusMemory.lastPlayedEpisodeId = null
                extraActions.onPlayQueue(seasonQueue, false)
            }
        )
        HeroPillButton(
            text = strings.actionShuffle,
            icon = Icons.Filled.Shuffle,
            isPrimary = false,
            onClick = {
                focusMemory.lastPlayedEpisodeId = null
                extraActions.onPlayQueue(seasonQueue, true)
            }
        )
        HeroPillButton(
            text = if (allWatched) strings.actionMarkSeasonUnwatched else strings.actionMarkSeasonWatched,
            icon = if (allWatched) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            isPrimary = false,
            onClick = extraActions.onToggleSeasonWatched
        )
    }
}

@Composable
internal fun DetailsCollectionSection(
    saga: CollectionSummary,
    canRequest: Boolean,
    onOpenDetails: (UnifiedMediaItem) -> Unit,
    onRequestCollectionItem: (UnifiedMediaItem) -> Unit,
    onRequestAllMissing: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val missingCount = remember(saga.items) { saga.items.count { !it.isPlayable && it.canRequestHd } }
    val sagaFirstFocusRequester = remember { FocusRequester() }
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Weighted so a long saga name ellipsizes instead of pushing the
            // completion badge and "Request Missing" button off-screen.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = strings.detailsPartOf.format(saga.name),
                    color = colors.white,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.secondaryButtonBg)
                        .border(1.dp, colors.badgeBorder, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = UpcomingDateFormatter.collectionCompletionLabel(
                            saga.ownedCount,
                            saga.totalCount,
                            strings
                        ),
                        color = colors.matchGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (missingCount > 0 && canRequest) {
                HeroPillButton(
                    text = strings.detailsRequestMissing.format(missingCount),
                    icon = Icons.Filled.Add,
                    isPrimary = false,
                    onClick = {
                        onRequestAllMissing()
                        // The button disappears once nothing is missing;
                        // move focus into the saga row rather than losing it.
                        runCatching { sagaFirstFocusRequester.requestFocus() }
                    }
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(saga.items, key = { "saga_${it.id}" }) { part ->
                NetflixPosterCard(
                    item = part,
                    onFocus = {},
                    onClick = { onOpenDetails(part) },
                    onOptionsMenu = if (!part.isPlayable && part.canRequestHd && canRequest) {
                        { onRequestCollectionItem(part) }
                    } else {
                        null
                    },
                    modifier = if (part.id == saga.items.firstOrNull()?.id) {
                        Modifier.focusRequester(sagaFirstFocusRequester)
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
}

@Composable
internal fun DetailsMoreLikeThisSection(
    recommendations: List<UnifiedMediaItem>,
    onOpenDetails: (UnifiedMediaItem) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(recommendations, key = { it.id }) { rec ->
            NetflixPosterCard(
                item = rec,
                onFocus = {},
                onClick = { onOpenDetails(rec) }
            )
        }
    }
}
