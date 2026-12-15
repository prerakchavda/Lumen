package com.seerflix.tv.feature.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AvailabilityTier
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.TICKS_PER_MINUTE
import com.seerflix.tv.core.model.TICKS_PER_MS
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.components.TitleMetaLine
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import kotlinx.coroutines.delay
import androidx.compose.material.icons.outlined.ThumbUp as OutlinedThumbUp

@Composable
internal fun DetailsHeaderSection(
    item: UnifiedMediaItem,
    hasPlayableEpisode: Boolean,
    isRefining: Boolean,
    focusMemory: DetailsFocusMemory,
    isSeerrConfigured: Boolean,
    has4kServer: Boolean,
    canSubmitRequests: Boolean,
    feedbackBanner: String?,
    feedbackIsError: Boolean = false,
    onBack: () -> Unit,
    canDeleteItems: Boolean = true,
    onPlay: () -> Unit,
    onShuffleSeries: () -> Unit = {},
    onPlayFromBeginning: () -> Unit = {},
    onRequestClick: () -> Unit,
    onWatchTrailer: () -> Unit,
    onToggleMyList: () -> Unit,
    onToggleReminder: () -> Unit,
    onToggleWatched: () -> Unit,
    onOpenExternalPlayer: () -> Unit,
    onOpenReportIssue: () -> Unit,
    onRemoveFromContinueWatching: () -> Unit,
    onCancelRequest: (Int) -> Unit,
    onOpenPlaylistDialog: () -> Unit = {},
    onOpenMediaInfo: () -> Unit = {},
    onOpenTrackPicker: () -> Unit = {},
    onOpenDeleteConfirm: () -> Unit = {},
    tasteRating: com.seerflix.tv.core.data.TasteRating? = null,
    onOpenRateMenu: () -> Unit = {},
    iptvLink: IptvDetailsLink? = null,
    onPlayIptv: (fromStart: Boolean) -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val backCorner = remember(spec.buttonCornerRadiusDp) { RoundedCornerShape(spec.buttonCornerRadiusDp.dp) }
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(400.dp)
    ) {
        com.seerflix.tv.ui.components.SizedAsyncImage(
            url = item.backdropUrl ?: item.posterUrl,
            contentDescription = item.title,
            width = screenWidthDp,
            height = 400.dp,
            maxRequestWidthPx = 1280,
            keepPreviousWhileLoading = true,
            modifier = Modifier.fillMaxSize()
        )
        val headerBg = colors.background
        val headerBlack = colors.deepBlack
        val horizontalScrim = com.seerflix.tv.ui.theme.startToEndHorizontalGradient(
            0.0f to headerBg.copy(alpha = 0.98f),
            0.45f to headerBg.copy(alpha = 0.85f),
            1.0f to headerBg.copy(alpha = 0.2f)
        )
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val vertical = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to headerBlack.copy(alpha = 0.4f),
                            0.60f to Color.Transparent,
                            1.0f to headerBg
                        )
                    )
                    onDrawBehind {
                        drawRect(horizontalScrim)
                        drawRect(vertical)
                    }
                }
        )

        // Back button top-left
        var backFocused by remember { mutableStateOf(false) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 48.dp, top = 28.dp)
                .clip(backCorner)
                .background(if (backFocused) colors.secondaryButtonFocusedBg else colors.secondaryButtonBg)
                .then(if (backFocused) Modifier.border(focusRing(2.dp), colors.focusBorder, backCorner) else Modifier)
                .onFocusChanged { backFocused = it.isFocused }
                // When Details opens, Compose/the View system hands focus to the first focusable,
                // which is this button (top-left). An OK press meant for Play then went Back. Keep it
                // out of focus until the primary action has been focused.
                .focusProperties { canFocus = focusMemory.initialFocusDone }
                .clickable(onClick = onBack)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = strings.commonBack,
                tint = colors.white,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(strings.commonBack, color = colors.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 48.dp, end = 160.dp, bottom = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isRefining) {
                    // The card's per-tier status may be stale/incomplete; wait for the real one.
                    SkeletonBlock(96.dp, 20.dp, corner = 4.dp)
                    SkeletonBlock(96.dp, 20.dp, corner = 4.dp)
                } else {
                    val hasAnyTierPill = (item.hdDownload == null && item.hdStatus != AvailabilityTier.UNKNOWN) ||
                        (item.uhdDownload == null && item.uhdStatus != AvailabilityTier.UNKNOWN)
                    if (item.hdDownload == null && item.hdStatus != AvailabilityTier.UNKNOWN) {
                        TierPill("HD", item.hdStatus, item)
                    }
                    if (item.uhdDownload == null && item.uhdStatus != AvailabilityTier.UNKNOWN) {
                        TierPill("4K", item.uhdStatus, item)
                    }
                    // When not yet requested and not in library, tell the viewer clearly if it
                    // isn't released yet or is still in theaters only.
                    if (!hasAnyTierPill && !item.isPlayable) {
                        if (item.isUnreleased()) {
                            val dateLabel = com.seerflix.tv.core.data.UpcomingDateFormatter.formatReleaseDateLabel(
                                item.releaseDate,
                                strings
                            )
                            ReleaseStatusPill(
                                icon = Icons.Filled.Event,
                                label = if (dateLabel != null) {
                                    strings.statusNotReleasedWithDate.format(
                                        dateLabel
                                    )
                                } else {
                                    strings.statusNotReleasedYet
                                },
                                accentColor = Color(0xFFB39DDB)
                            )
                        } else if (item.isTheatricalOnly) {
                            val homeLabel = com.seerflix.tv.core.data.UpcomingDateFormatter.formatReleaseDateLabel(
                                item.homeReleaseDate,
                                strings
                            )
                            ReleaseStatusPill(
                                icon = Icons.Filled.Theaters,
                                label = if (homeLabel != null) {
                                    strings.statusInTheatersWithDate.format(
                                        homeLabel
                                    )
                                } else {
                                    strings.statusInTheaters
                                },
                                accentColor = Color(0xFFB39DDB)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (!item.clearLogoUrl.isNullOrBlank()) {
                val logoCtx = LocalContext.current
                val logoDensity = androidx.compose.ui.platform.LocalDensity.current
                val logoW = with(logoDensity) { (screenWidthDp * 0.5f).roundToPx() }.coerceAtLeast(1)
                val logoH = with(logoDensity) { 72.dp.roundToPx() }.coerceAtLeast(1)
                val logoReq = remember(item.clearLogoUrl, logoW, logoH) {
                    com.seerflix.tv.ui.components.buildSizedImageRequest(
                        context = logoCtx,
                        url = item.clearLogoUrl,
                        widthPx = logoW,
                        heightPx = logoH,
                        maxRequestWidthPx = 480
                    )
                }
                AsyncImage(
                    model = logoReq,
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier
                        .height(72.dp)
                        .fillMaxWidth(0.6f)
                )
            } else {
                Text(
                    text = item.title,
                    color = colors.white,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(10.dp))

            // Rating, year, maturity, runtime, genres, format badges — same line as the banner.
            // Movies in the library: when it would end if started (or resumed) now.
            val remainingMs = if (item.mediaType == MediaType.MOVIE && item.jellyfinId != null) {
                val runtimeTicks = item.runtimeTicks.takeIf { it > 0L }
                    ?: ((item.runtimeMinutes ?: 0) * TICKS_PER_MINUTE)
                ((runtimeTicks - item.resumePositionTicks) / TICKS_PER_MS).coerceAtLeast(0L)
            } else {
                0L
            }
            val endsAt = com.seerflix.tv.ui.components.rememberEndsAtLabel(remainingMs)
            TitleMetaLine(
                item = item,
                fontSize = 14.sp,
                maxBadges = 3,
                extraText = item.genres.take(3) + listOfNotNull(endsAt)
            )

            if (item.overview.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = item.overview,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Live Seerr Download Progress & ETA Bars (HD & 4K independently!)
            item.hdDownload?.let { dl ->
                Spacer(Modifier.height(10.dp))
                DownloadProgressCard(dl)
            }
            item.uhdDownload?.let { dl ->
                Spacer(Modifier.height(8.dp))
                DownloadProgressCard(dl)
            }

            feedbackBanner?.let { msg ->
                Spacer(Modifier.height(10.dp))
                val bannerColor = if (feedbackIsError) colors.accent else colors.matchGreen
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(bannerColor.copy(alpha = 0.16f))
                        .border(1.dp, bannerColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = if (feedbackIsError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = bannerColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(msg, color = colors.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(16.dp))

            val primaryActionFocusRequester = remember { FocusRequester() }
            // Play works from the seed alone (a jellyfinId is enough; for a series the playback
            // manager resolves next-up). Everything that depends on real availability / user data
            // (request, My List, watched, reminder, issue, cancel) waits for the full load.
            val canPlay = item.isPlayable || hasPlayableEpisode
            val actionsReady = !isRefining
            val hasUnownedSeasons = item.mediaType == MediaType.SERIES &&
                (item.seasons.isEmpty() || item.seasons.any { !it.isPlayable })
            val canRequestAnything = item.canRequestHd || (has4kServer && item.canRequest4k) || hasUnownedSeasons
            val showReqButton = actionsReady && isSeerrConfigured && item.tmdbId != null && canRequestAnything
            val showMyList = actionsReady
            val showWatched = actionsReady && item.jellyfinId != null
            val showRemind = actionsReady && !canPlay && item.overallAvailability == AvailabilityTier.UNKNOWN &&
                item.tmdbId != null
            val showTrailer = actionsReady &&
                (!item.youtubeTrailerKey.isNullOrBlank() || !item.localTrailerItemId.isNullOrBlank())
            val showIssue = actionsReady && isSeerrConfigured && canPlay && item.tmdbId != null
            val showRmProgress = actionsReady && item.resumePositionTicks > 0L && item.jellyfinId != null
            val pendingReqId = item.uhdRequestId ?: item.hdRequestId
            val showCancelReq = actionsReady && pendingReqId != null && !canPlay &&
                item.overallAvailability.isRequestedOrDownloading
            // Not playable from Jellyfin but on the user's IPTV provider: that's the main action.
            // (When Jellyfin can play it, the IPTV copy is offered under More.)
            val showIptvButton = actionsReady && !canPlay && iptvLink != null
            val showIptvInMore = actionsReady && canPlay && iptvLink != null
            // Which button carries primaryActionFocusRequester (mirrors the modifiers below);
            // null for the seed of a not-yet-playable title, where nothing is actionable yet.
            val primaryKey: String? = when {
                canPlay -> "act_play"
                showIptvButton -> "act_iptv"
                showReqButton -> "act_req"
                showMyList -> "act_mylist"
                else -> null
            }

            // Several actions remove their own button (Remove Progress, Cancel Request, Request once
            // fulfilled, or a live-poll status change). When the focused button vanishes the remote
            // is left with nothing focused, so hand focus back to the primary action. A plain var
            // (not state) tracks the focused key so focus callbacks don't trigger recomposition.
            val focusTracker = remember { ActionFocusTracker() }
            // Initial focus: once, as soon as a primary action exists (seed or full data). Keyed on
            // the primary button rather than item.id, so the seed -> full swap (whose id can differ)
            // and later poll updates never pull focus back after the user has moved it.
            LaunchedEffect(primaryKey, focusMemory.refocusHeaderRequests) {
                if (primaryKey == null || focusMemory.initialFocusDone) return@LaunchedEffect
                // Up to ~1.5 s: on a slow box (or a cold start) the button may attach late.
                repeat(30) { attempt ->
                    delay(if (attempt == 0) 60L else 50L)
                    if (focusMemory.initialFocusDone) return@LaunchedEffect
                    if (focusMemory.userMovedFocus) {
                        // The user already navigated somewhere; leave focus there.
                        focusMemory.initialFocusDone = true
                        return@LaunchedEffect
                    }
                    // Throws until the requester's node is attached; retry briefly.
                    // requestFocus() returns false (no longer throws) while the node isn't attached.
                    if (runCatching { primaryActionFocusRequester.requestFocus() }.getOrDefault(false)) {
                        focusMemory.initialFocusDone = true
                        return@LaunchedEffect
                    }
                }
                // Never leave Back unfocusable.
                focusMemory.initialFocusDone = true
            }
            val hasMoreActions = actionsReady && (
                canPlay || showWatched || showRemind || showTrailer ||
                    showIssue || showRmProgress || showCancelReq
                )
            val visibleActionKeys = buildSet {
                if (canPlay) add("act_play")
                if (showIptvButton) add("act_iptv")
                if (showReqButton) add("act_req")
                if (showMyList) add("act_mylist")
                if (hasMoreActions) add("act_more")
            }
            val lostFocusKey = focusTracker.focusedKey?.takeIf { it !in visibleActionKeys }
            LaunchedEffect(lostFocusKey) {
                if (lostFocusKey != null) {
                    focusTracker.focusedKey = null
                    runCatching { primaryActionFocusRequester.requestFocus() }
                }
            }
            fun Modifier.trackActionFocus(key: String): Modifier = onFocusChanged { fs ->
                if (fs.isFocused) {
                    focusTracker.focusedKey = key
                } else if (focusTracker.focusedKey == key) {
                    focusTracker.focusedKey = null
                }
            }
            var showMoreMenu by remember { mutableStateOf(false) }
            val moreFocusRequester = remember { FocusRequester() }

            // Three main actions (Play / Request / My List) and a "More" menu for the rest, so the
            // row always fits on screen instead of scrolling buttons off the right edge.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canPlay) {
                    HeroPillButton(
                        text = if (item.resumePositionTicks > 0L) strings.actionResume else strings.actionPlay,
                        icon = Icons.Filled.PlayArrow,
                        isPrimary = true,
                        onClick = onPlay,
                        modifier = Modifier
                            .focusRequester(primaryActionFocusRequester)
                            .trackActionFocus("act_play")
                    )
                }

                if (showIptvButton) {
                    val resumable = iptvLink.movie != null && iptvLink.resumePositionMs > 0L
                    HeroPillButton(
                        text = when {
                            iptvLink.seriesId != null -> strings.detailsEpisodesOnIptv
                            resumable -> strings.detailsResumeOnIptv
                            else -> strings.detailsPlayOnIptv
                        },
                        icon = Icons.Filled.LiveTv,
                        isPrimary = true,
                        onClick = { onPlayIptv(false) },
                        modifier = Modifier
                            .focusRequester(primaryActionFocusRequester)
                            .trackActionFocus("act_iptv")
                    )
                }

                if (showReqButton) {
                    val reqModifier = (
                        if (!canPlay && !showIptvButton) {
                            Modifier.focusRequester(
                                primaryActionFocusRequester
                            )
                        } else {
                            Modifier
                        }
                        )
                        .trackActionFocus("act_req")
                    if (canSubmitRequests) {
                        val reqLabel = when {
                            !canPlay && item.isWaitingForRelease() -> strings.detailsRequestForRelease
                            !canPlay -> strings.detailsRequestHd4k
                            hasUnownedSeasons &&
                                !(has4kServer && item.canRequest4k) -> strings.detailsRequestMoreSeasons
                            has4kServer && item.canRequest4k && !hasUnownedSeasons -> strings.actionRequest4k
                            else -> strings.detailsRequest4kMore
                        }
                        HeroPillButton(
                            text = reqLabel,
                            icon = if (!canPlay && item.isWaitingForRelease()) Icons.Filled.Event else Icons.Filled.Add,
                            isPrimary = !canPlay && !showIptvButton,
                            onClick = onRequestClick,
                            modifier = reqModifier
                        )
                    } else {
                        HeroPillButton(
                            text = strings.labelKidsLocked,
                            icon = Icons.Filled.Lock,
                            isPrimary = false,
                            onClick = onRequestClick,
                            modifier = reqModifier
                        )
                    }
                }

                if (showMyList) {
                    HeroPillButton(
                        text = if (item.isInMyList) strings.detailsInMyList else strings.navMyList,
                        icon = if (item.isInMyList) Icons.Filled.Check else Icons.Filled.Add,
                        isPrimary = false,
                        onClick = onToggleMyList,
                        modifier = (
                            if (!canPlay && !showIptvButton && !showReqButton) {
                                Modifier.focusRequester(
                                    primaryActionFocusRequester
                                )
                            } else {
                                Modifier
                            }
                            )
                            .trackActionFocus("act_mylist")
                    )
                }

                if (!isRefining) {
                    RateCircleButton(
                        rating = tasteRating,
                        onClick = onOpenRateMenu,
                        modifier = Modifier.trackActionFocus("act_rate")
                    )
                }

                if (isRefining) {
                    // Request / My List / More take these slots once availability is known.
                    SkeletonPill(if (canPlay) 120.dp else 170.dp)
                    SkeletonPill(120.dp)
                }

                if (hasMoreActions) {
                    HeroPillButton(
                        text = strings.detailsMore,
                        icon = Icons.Filled.MoreHoriz,
                        isPrimary = false,
                        onClick = { showMoreMenu = true },
                        modifier = Modifier
                            .focusRequester(moreFocusRequester)
                            .trackActionFocus("act_more")
                    )
                }
            }

            if (showMoreMenu) {
                val close: (() -> Unit) -> () -> Unit = { action ->
                    {
                        showMoreMenu = false
                        action()
                    }
                }
                val showTrackPicker = canPlay &&
                    (item.availableAudioTracks.size > 1 || item.availableSubtitleTracks.isNotEmpty())
                val showMediaInfo = item.jellyfinId != null &&
                    (
                        item.mediaStreamSpecs.isNotEmpty() || !item.mediaFilePath.isNullOrBlank() ||
                            !item.mediaContainer.isNullOrBlank()
                        )
                val showAddToPlaylist = item.jellyfinId != null
                DetailsMoreMenu(
                    title = item.title,
                    actions = buildList {
                        if (canPlay && item.resumePositionTicks > 0L) {
                            add(
                                MoreAction(
                                    Icons.Filled.Replay,
                                    strings.actionPlayFromBeginning,
                                    close(onPlayFromBeginning)
                                )
                            )
                        }
                        if (showTrackPicker) {
                            add(MoreAction(Icons.Filled.Subtitles, strings.actionTrackPicker, close(onOpenTrackPicker)))
                        }
                        if (canPlay && item.mediaType == MediaType.SERIES && item.jellyfinId != null) {
                            add(MoreAction(Icons.Filled.Shuffle, strings.actionShuffleSeries, close(onShuffleSeries)))
                        }
                        if (showTrailer) {
                            add(
                                MoreAction(Icons.Filled.Theaters, strings.actionTrailer, close(onWatchTrailer))
                            )
                        }
                        if (canPlay) {
                            add(
                                MoreAction(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    strings.actionExternalPlayer,
                                    close(onOpenExternalPlayer)
                                )
                            )
                        }
                        if (showIptvInMore) {
                            val label = when {
                                iptvLink.seriesId != null -> strings.detailsEpisodesOnIptv
                                iptvLink.resumePositionMs > 0L -> strings.detailsResumeOnIptv
                                else -> strings.detailsPlayOnIptv
                            }
                            add(MoreAction(Icons.Filled.LiveTv, label, close { onPlayIptv(false) }))
                        }
                        if (showAddToPlaylist) {
                            add(
                                MoreAction(
                                    Icons.AutoMirrored.Filled.PlaylistAdd,
                                    strings.actionAddToPlaylist,
                                    close(onOpenPlaylistDialog)
                                )
                            )
                        }
                        if (showWatched) {
                            add(
                                MoreAction(
                                    if (item.isWatched) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    if (item.isWatched) strings.actionMarkUnwatched else strings.actionMarkWatched,
                                    close(onToggleWatched)
                                )
                            )
                        }
                        if (showRemind) {
                            add(
                                MoreAction(
                                    if (item.isReminderSet) {
                                        Icons.Filled.NotificationsActive
                                    } else {
                                        Icons.Filled.Notifications
                                    },
                                    if (item.isReminderSet) strings.detailsReminderSet else strings.detailsRemindMe,
                                    close(onToggleReminder)
                                )
                            )
                        }
                        if (showRmProgress) {
                            add(
                                MoreAction(
                                    Icons.Filled.DeleteOutline,
                                    strings.detailsRemoveProgress,
                                    close(onRemoveFromContinueWatching)
                                )
                            )
                        }
                        if (showMediaInfo) {
                            add(MoreAction(Icons.Filled.Info, strings.actionMediaInfo, close(onOpenMediaInfo)))
                        }
                        if (showIssue) {
                            add(
                                MoreAction(Icons.Filled.Flag, strings.actionReportIssue, close(onOpenReportIssue))
                            )
                        }
                        if (showCancelReq) {
                            add(
                                MoreAction(
                                    Icons.Filled.Close,
                                    strings.detailsCancelRequest,
                                    close { onCancelRequest(pendingReqId) }
                                )
                            )
                        }
                        if (canDeleteItems && item.canDelete && item.jellyfinId != null) {
                            add(
                                MoreAction(
                                    Icons.Filled.DeleteOutline,
                                    strings.actionDeleteItem,
                                    close(onOpenDeleteConfirm)
                                )
                            )
                        }
                    },
                    onDismiss = {
                        showMoreMenu = false
                        runCatching { moreFocusRequester.requestFocus() }
                    }
                )
            }
        }
    }
}

internal class MoreAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** Netflix-style thumbs button: shows the current rating, opens the rating menu. */
@Composable
private fun RateCircleButton(
    rating: com.seerflix.tv.core.data.TasteRating?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    var focused by remember { mutableStateOf(false) }
    val icon = when (rating) {
        com.seerflix.tv.core.data.TasteRating.LOVE -> Icons.Filled.Favorite
        com.seerflix.tv.core.data.TasteRating.DISLIKE -> Icons.Filled.ThumbDown
        com.seerflix.tv.core.data.TasteRating.LIKE -> Icons.Filled.ThumbUp
        null -> Icons.Outlined.OutlinedThumbUp
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (focused) colors.secondaryButtonFocusedBg else colors.secondaryButtonBg)
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) colors.focusBorder else colors.badgeBorder.copy(alpha = 0.65f),
                CircleShape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(onClick = onClick)
    ) {
        Icon(icon, contentDescription = strings.rateTitle, tint = colors.white, modifier = Modifier.size(20.dp))
    }
}

/** The rating choices, in the same focus-trapped menu style as "More". */
@Composable
internal fun DetailsRateMenu(
    title: String,
    current: com.seerflix.tv.core.data.TasteRating?,
    onRate: (com.seerflix.tv.core.data.TasteRating?) -> Unit,
    onNotInterested: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = AppStrings.current
    fun iconFor(
        r: com.seerflix.tv.core.data.TasteRating,
        base: ImageVector
    ) = if (current == r) Icons.Filled.Check else base
    DetailsMoreMenu(
        title = title,
        actions = buildList {
            add(
                MoreAction(
                    iconFor(com.seerflix.tv.core.data.TasteRating.DISLIKE, Icons.Filled.ThumbDown),
                    strings.rateNotForMe
                ) {
                    onRate(com.seerflix.tv.core.data.TasteRating.DISLIKE)
                }
            )
            add(
                MoreAction(
                    iconFor(com.seerflix.tv.core.data.TasteRating.LIKE, Icons.Filled.ThumbUp),
                    strings.rateLike
                ) {
                    onRate(com.seerflix.tv.core.data.TasteRating.LIKE)
                }
            )
            add(
                MoreAction(
                    iconFor(com.seerflix.tv.core.data.TasteRating.LOVE, Icons.Filled.Favorite),
                    strings.rateLove
                ) {
                    onRate(com.seerflix.tv.core.data.TasteRating.LOVE)
                }
            )
            if (current != null) add(MoreAction(Icons.Filled.Close, strings.rateClear) { onRate(null) })
            add(MoreAction(Icons.Filled.Block, strings.actionNotInterested, onNotInterested))
        },
        onDismiss = onDismiss
    )
}

/** The Details "More" menu: every secondary action in one focus-trapped list. */
@Composable
internal fun DetailsMoreMenu(
    title: String,
    actions: List<MoreAction>,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val shape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val firstFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            delay(30L)
            runCatching { firstFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(400.dp)
                .heightIn(max = 520.dp)
                .clip(shape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, shape)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                title,
                color = colors.white,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            actions.forEachIndexed { index, action ->
                var focused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = (if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (focused) colors.white else colors.surface)
                        .onFocusChanged { focused = it.isFocused }
                        .clickable(onClick = action.onClick)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    val fg = if (focused) colors.deepBlack else colors.white
                    Icon(action.icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(action.label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
