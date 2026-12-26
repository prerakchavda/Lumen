package com.seerflix.tv.feature.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.seerflix.tv.core.data.TasteRating
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.HeroPillButton
import kotlinx.coroutines.delay

private const val INITIAL_FOCUS_ATTEMPTS = 30
private const val INITIAL_FOCUS_FIRST_DELAY_MS = 60L
private const val INITIAL_FOCUS_RETRY_DELAY_MS = 50L

@Immutable
internal data class DetailsHeaderActionConfig(
    val item: UnifiedMediaItem,
    val hasPlayableEpisode: Boolean,
    val isRefining: Boolean,
    val isSeerrConfigured: Boolean,
    val has4kServer: Boolean,
    val canSubmitRequests: Boolean,
    val canDeleteItems: Boolean,
    val tasteRating: TasteRating?,
    val iptvLink: IptvDetailsLink?,
    val feedbackBanner: String? = null,
    val feedbackIsError: Boolean = false
)

@Immutable
internal data class DetailsHeaderActionCallbacks(
    val onPlay: () -> Unit,
    val onShuffleSeries: () -> Unit,
    val onPlayFromBeginning: () -> Unit,
    val onRequestClick: () -> Unit,
    val onWatchTrailer: () -> Unit,
    val onToggleMyList: () -> Unit,
    val onToggleReminder: () -> Unit,
    val onToggleWatched: () -> Unit,
    val onOpenExternalPlayer: () -> Unit,
    val onOpenReportIssue: () -> Unit,
    val onRemoveFromContinueWatching: () -> Unit,
    val onCancelRequest: (Int) -> Unit,
    val onOpenPlaylistDialog: () -> Unit,
    val onOpenMediaInfo: () -> Unit,
    val onOpenTrackPicker: () -> Unit,
    val onOpenDeleteConfirm: () -> Unit,
    val onOpenRateMenu: () -> Unit,
    val onPlayIptv: (fromStart: Boolean) -> Unit
)

internal class DetailsHeaderActionFlags(config: DetailsHeaderActionConfig) {
    val item: UnifiedMediaItem = config.item
    val isRefining: Boolean = config.isRefining
    val has4kServer: Boolean = config.has4kServer
    val canSubmitRequests: Boolean = config.canSubmitRequests
    val canDeleteItems: Boolean = config.canDeleteItems
    val tasteRating: TasteRating? = config.tasteRating
    val iptvLink: IptvDetailsLink? = config.iptvLink

    // Play works from the seed alone (a jellyfinId is enough; for a series the playback
    // manager resolves next-up). Everything that depends on real availability / user data
    // (request, My List, watched, reminder, issue, cancel) waits for the full load.
    val canPlay: Boolean = item.isPlayable || config.hasPlayableEpisode
    val actionsReady: Boolean = !config.isRefining
    val hasUnownedSeasons: Boolean = item.mediaType == MediaType.SERIES &&
        (item.seasons.isEmpty() || item.seasons.any { !it.isPlayable })
    val canRequestAnything: Boolean = item.canRequestHd || (has4kServer && item.canRequest4k) || hasUnownedSeasons
    val showReqButton: Boolean = actionsReady && config.isSeerrConfigured && item.tmdbId != null && canRequestAnything
    val showMyList: Boolean = actionsReady
    val showWatched: Boolean = actionsReady && item.jellyfinId != null
    val showRemind: Boolean = actionsReady && !canPlay && item.overallAvailability == AvailabilityTier.UNKNOWN &&
        item.tmdbId != null
    val showTrailer: Boolean = actionsReady &&
        (!item.youtubeTrailerKey.isNullOrBlank() || !item.localTrailerItemId.isNullOrBlank())
    val showIssue: Boolean = actionsReady && config.isSeerrConfigured && canPlay && item.tmdbId != null
    val showRmProgress: Boolean = actionsReady && item.resumePositionTicks > 0L && item.jellyfinId != null
    val pendingReqId: Int? = item.uhdRequestId ?: item.hdRequestId
    val showCancelReq: Boolean = actionsReady && pendingReqId != null && !canPlay &&
        item.overallAvailability.isRequestedOrDownloading

    // Not playable from Jellyfin but on the user's IPTV provider: that's the main action.
    // (When Jellyfin can play it, the IPTV copy is offered under More.)
    val showIptvButton: Boolean = actionsReady && !canPlay && iptvLink != null
    val showIptvInMore: Boolean = actionsReady && canPlay && iptvLink != null
    val showTrackPicker: Boolean = canPlay &&
        (item.availableAudioTracks.size > 1 || item.availableSubtitleTracks.isNotEmpty())
    val showMediaInfo: Boolean = item.jellyfinId != null &&
        (
            item.mediaStreamSpecs.isNotEmpty() || !item.mediaFilePath.isNullOrBlank() ||
                !item.mediaContainer.isNullOrBlank()
            )
    val hasMoreActions: Boolean = actionsReady && (
        canPlay || showWatched || showRemind || showTrailer ||
            showIssue || showRmProgress || showCancelReq
        )

    // Which button carries primaryActionFocusRequester (mirrors the modifiers below);
    // null for the seed of a not-yet-playable title, where nothing is actionable yet.
    val primaryKey: String? = when {
        canPlay -> "act_play"
        showIptvButton -> "act_iptv"
        showReqButton -> "act_req"
        showMyList -> "act_mylist"
        else -> null
    }

    val visibleActionKeys: Set<String> = buildSet {
        if (canPlay) add("act_play")
        if (showIptvButton) add("act_iptv")
        if (showReqButton) add("act_req")
        if (showMyList) add("act_mylist")
        if (!isRefining) add("act_rate")
        if (hasMoreActions) add("act_more")
    }
}

@Composable
internal fun DetailsHeaderActionRow(
    config: DetailsHeaderActionConfig,
    focusMemory: DetailsFocusMemory,
    callbacks: DetailsHeaderActionCallbacks
) {
    val strings = AppStrings.current
    val flags = remember(config) { DetailsHeaderActionFlags(config) }
    val primaryFocusRequester = remember { FocusRequester() }
    val focusTracker = remember { ActionFocusTracker() }
    val moreFocusRequester = remember { FocusRequester() }
    var showMoreMenu by remember { mutableStateOf(false) }
    var pendingMoreFocusRestore by remember { mutableStateOf(false) }

    DetailsInitialFocusEffect(
        primaryKey = flags.primaryKey,
        focusMemory = focusMemory,
        primaryFocusRequester = primaryFocusRequester
    )

    // Several actions remove their own button (Remove Progress, Cancel Request, Request once
    // fulfilled, or a live-poll status change). When the focused button vanishes the remote
    // is left with nothing focused, so hand focus back to the primary action.
    val lostFocusKey = focusTracker.focusedKey?.takeIf { it !in flags.visibleActionKeys }
    LaunchedEffect(lostFocusKey) {
        if (lostFocusKey != null) {
            focusTracker.focusedKey = null
            runCatching { primaryFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(showMoreMenu, pendingMoreFocusRestore) {
        if (!showMoreMenu && pendingMoreFocusRestore) {
            pendingMoreFocusRestore = false
            withFrameNanos { }
            if (!runCatching { moreFocusRequester.requestFocus() }.getOrDefault(false)) {
                delay(FOCUS_SETTLE_MS)
                runCatching { moreFocusRequester.requestFocus() }
            }
        }
    }

    // Three main actions (Play / Request / My List) and a "More" menu for the rest, so the
    // row always fits on screen instead of scrolling buttons off the right edge.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DetailsPrimaryActionButtons(
            flags = flags,
            callbacks = callbacks,
            strings = strings,
            primaryFocusRequester = primaryFocusRequester,
            focusTracker = focusTracker
        )
        DetailsSecondaryActionButtons(
            flags = flags,
            callbacks = callbacks,
            moreFocusRequester = moreFocusRequester,
            focusTracker = focusTracker,
            onOpenMore = { showMoreMenu = true }
        )
    }

    if (showMoreMenu) {
        val wrapClose: (() -> Unit) -> () -> Unit = { action ->
            {
                showMoreMenu = false
                action()
            }
        }
        DetailsMoreMenu(
            title = flags.item.title,
            actions = buildDetailsMoreActions(flags, callbacks, strings, wrapClose),
            onDismiss = {
                showMoreMenu = false
                pendingMoreFocusRestore = true
            }
        )
    }
}

@Composable
private fun DetailsInitialFocusEffect(
    primaryKey: String?,
    focusMemory: DetailsFocusMemory,
    primaryFocusRequester: FocusRequester
) {
    // Initial focus: once, as soon as a primary action exists (seed or full data). Keyed on
    // the primary button rather than item.id, so the seed -> full swap (whose id can differ)
    // and later poll updates never pull focus back after the user has moved it.
    LaunchedEffect(primaryKey, focusMemory.refocusHeaderRequests) {
        if (primaryKey != null && !focusMemory.initialFocusDone) {
            requestInitialPrimaryFocus(focusMemory, primaryFocusRequester)
        }
    }
}

private suspend fun requestInitialPrimaryFocus(
    focusMemory: DetailsFocusMemory,
    primaryFocusRequester: FocusRequester
) {
    // Up to ~1.5 s: on a slow box (or a cold start) the button may attach late.
    for (attempt in 0 until INITIAL_FOCUS_ATTEMPTS) {
        delay(if (attempt == 0) INITIAL_FOCUS_FIRST_DELAY_MS else INITIAL_FOCUS_RETRY_DELAY_MS)
        val stop = focusMemory.initialFocusDone ||
            focusMemory.userMovedFocus ||
            runCatching { primaryFocusRequester.requestFocus() }.getOrDefault(false)
        if (stop) break
    }
    // Never leave Back unfocusable.
    focusMemory.initialFocusDone = true
}

@Composable
private fun DetailsPrimaryActionButtons(
    flags: DetailsHeaderActionFlags,
    callbacks: DetailsHeaderActionCallbacks,
    strings: UiStrings,
    primaryFocusRequester: FocusRequester,
    focusTracker: ActionFocusTracker
) {
    val item = flags.item
    if (flags.canPlay) {
        HeroPillButton(
            text = if (item.resumePositionTicks > 0L) strings.actionResume else strings.actionPlay,
            icon = Icons.Filled.PlayArrow,
            isPrimary = true,
            onClick = callbacks.onPlay,
            modifier = Modifier
                .focusRequester(primaryFocusRequester)
                .trackActionFocus(focusTracker, "act_play")
        )
    }
    val iptvLink = flags.iptvLink
    if (flags.showIptvButton && iptvLink != null) {
        DetailsIptvActionButton(
            iptvLink = iptvLink,
            strings = strings,
            onPlayIptv = { callbacks.onPlayIptv(false) },
            modifier = Modifier
                .focusRequester(primaryFocusRequester)
                .trackActionFocus(focusTracker, "act_iptv")
        )
    }
    if (flags.showReqButton) {
        val isReqPrimary = flags.primaryKey == "act_req"
        DetailsRequestActionButton(
            flags = flags,
            isPrimary = isReqPrimary,
            strings = strings,
            onRequestClick = callbacks.onRequestClick,
            modifier = Modifier
                .optionalFocusRequester(isReqPrimary, primaryFocusRequester)
                .trackActionFocus(focusTracker, "act_req")
        )
    }
    if (flags.showMyList) {
        DetailsMyListActionButton(
            isInMyList = item.isInMyList,
            strings = strings,
            onToggleMyList = callbacks.onToggleMyList,
            modifier = Modifier
                .optionalFocusRequester(flags.primaryKey == "act_mylist", primaryFocusRequester)
                .trackActionFocus(focusTracker, "act_mylist")
        )
    }
}

private fun Modifier.optionalFocusRequester(enabled: Boolean, requester: FocusRequester): Modifier =
    if (enabled) focusRequester(requester) else this

@Composable
private fun DetailsMyListActionButton(
    isInMyList: Boolean,
    strings: UiStrings,
    onToggleMyList: () -> Unit,
    modifier: Modifier = Modifier
) {
    HeroPillButton(
        text = if (isInMyList) strings.detailsInMyList else strings.navMyList,
        icon = if (isInMyList) Icons.Filled.Check else Icons.Filled.Add,
        isPrimary = false,
        onClick = onToggleMyList,
        modifier = modifier
    )
}

@Composable
private fun DetailsIptvActionButton(
    iptvLink: IptvDetailsLink,
    strings: UiStrings,
    onPlayIptv: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resumable = iptvLink.movie != null && iptvLink.resumePositionMs > 0L
    HeroPillButton(
        text = when {
            iptvLink.seriesId != null -> strings.detailsEpisodesOnIptv
            resumable -> strings.detailsResumeOnIptv
            else -> strings.detailsPlayOnIptv
        },
        icon = Icons.Filled.LiveTv,
        isPrimary = true,
        onClick = onPlayIptv,
        modifier = modifier
    )
}

@Composable
private fun DetailsRequestActionButton(
    flags: DetailsHeaderActionFlags,
    isPrimary: Boolean,
    strings: UiStrings,
    onRequestClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val item = flags.item
    if (!flags.canSubmitRequests) {
        HeroPillButton(
            text = strings.labelKidsLocked,
            icon = Icons.Filled.Lock,
            isPrimary = false,
            onClick = onRequestClick,
            modifier = modifier
        )
        return
    }
    val can4k = flags.has4kServer && item.canRequest4k
    val reqLabel = when {
        !flags.canPlay && item.isWaitingForRelease() -> strings.detailsRequestForRelease
        !flags.canPlay -> strings.detailsRequestHd4k
        flags.hasUnownedSeasons && !can4k -> strings.detailsRequestMoreSeasons
        can4k && !flags.hasUnownedSeasons -> strings.actionRequest4k
        else -> strings.detailsRequest4kMore
    }
    HeroPillButton(
        text = reqLabel,
        icon = if (!flags.canPlay && item.isWaitingForRelease()) Icons.Filled.Event else Icons.Filled.Add,
        isPrimary = isPrimary,
        onClick = onRequestClick,
        modifier = modifier
    )
}

@Composable
private fun DetailsSecondaryActionButtons(
    flags: DetailsHeaderActionFlags,
    callbacks: DetailsHeaderActionCallbacks,
    moreFocusRequester: FocusRequester,
    focusTracker: ActionFocusTracker,
    onOpenMore: () -> Unit
) {
    val strings = AppStrings.current
    if (!flags.isRefining) {
        RateCircleButton(
            rating = flags.tasteRating,
            onClick = callbacks.onOpenRateMenu,
            modifier = Modifier.trackActionFocus(focusTracker, "act_rate")
        )
    }
    if (flags.isRefining) {
        // Request / My List / More take these slots once availability is known.
        SkeletonPill(if (flags.canPlay) 120.dp else 170.dp)
        SkeletonPill(120.dp)
    }
    if (flags.hasMoreActions) {
        HeroPillButton(
            text = strings.detailsMore,
            icon = Icons.Filled.MoreHoriz,
            isPrimary = false,
            onClick = onOpenMore,
            modifier = Modifier
                .focusRequester(moreFocusRequester)
                .trackActionFocus(focusTracker, "act_more")
        )
    }
}

private fun Modifier.trackActionFocus(tracker: ActionFocusTracker, key: String): Modifier =
    onFocusChanged { fs ->
        if (fs.isFocused) {
            tracker.focusedKey = key
        } else if (tracker.focusedKey == key) {
            tracker.focusedKey = null
        }
    }
