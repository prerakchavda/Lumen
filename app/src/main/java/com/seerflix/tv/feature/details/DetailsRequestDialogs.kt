package com.seerflix.tv.feature.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.ArrServerOption
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.SeerrIssueType
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.components.HeroPillButton
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import kotlinx.coroutines.delay

private const val DISABLED_ACTION_ALPHA = 0.45f

@Composable
internal fun RequestQualityModal(
    item: UnifiedMediaItem,
    has4kServer: Boolean,
    arrServers: List<ArrServerOption>,
    arrServersLoading: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        requestHd: Boolean,
        request4k: Boolean,
        seasons: List<Int>?,
        hdServerId: Int?,
        hdProfileId: Int?,
        hdRootFolder: String?,
        uhdServerId: Int?,
        uhdProfileId: Int?,
        uhdRootFolder: String?
    ) -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val dialogCorner = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)

    // Movies: a tier that is already requested/downloading (PENDING/PROCESSING) isn't "in library"
    // yet, so the old !hasHd check pre-ticked and allowed re-requesting it (Seerr then 409s).
    // Only offer tiers Seerr will accept. Series keep per-season requests enabled.
    val isSeries = item.mediaType == MediaType.SERIES
    val hdRequestable = if (isSeries) true else item.canRequestHd
    val uhdRequestable = if (isSeries) true else item.canRequest4k
    var requestHd by remember { mutableStateOf(if (isSeries) !item.hasHd else item.canRequestHd) }
    var request4k by remember {
        mutableStateOf(
            if (isSeries) {
                item.hasHd && !item.has4k && has4kServer
            } else {
                !item.canRequestHd && item.canRequest4k && has4kServer
            }
        )
    }

    val hdServers = remember(arrServers) { arrServers.filter { !it.is4k } }
    val uhdServers = remember(arrServers) { arrServers.filter { it.is4k } }

    var selectedHdServer by remember(hdServers) {
        mutableStateOf(hdServers.firstOrNull { it.isDefault } ?: hdServers.firstOrNull())
    }
    var selectedHdProfileId by remember(selectedHdServer) {
        mutableStateOf(selectedHdServer?.initialProfileId)
    }
    var selectedHdRoot by remember(selectedHdServer) {
        mutableStateOf(selectedHdServer?.initialRootFolder)
    }

    var selectedUhdServer by remember(uhdServers) {
        mutableStateOf(uhdServers.firstOrNull { it.isDefault } ?: uhdServers.firstOrNull())
    }
    var selectedUhdProfileId by remember(selectedUhdServer) {
        mutableStateOf(selectedUhdServer?.initialProfileId)
    }
    var selectedUhdRoot by remember(selectedUhdServer) {
        mutableStateOf(selectedUhdServer?.initialRootFolder)
    }

    val selectedSeasons = remember {
        mutableStateListOf<Int>().apply {
            val missing = item.seasons.filter { !it.isPlayable }.map { it.seasonNumber }
            if (missing.isNotEmpty()) addAll(missing) else addAll(item.seasons.map { it.seasonNumber })
        }
    }

    var showAdvancedOptions by remember { mutableStateOf(false) }
    val hasAdvancedOptions = (requestHd && hdServers.isNotEmpty()) ||
        (request4k && has4kServer && uhdServers.isNotEmpty())

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .clip(dialogCorner)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogCorner)
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.detailsRequestTitle.format(item.title),
                color = colors.white,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val introText = when {
                item.isUnreleased() -> {
                    val dateLabel = com.seerflix.tv.core.data.UpcomingDateFormatter.formatReleaseDateLabel(
                        item.releaseDate,
                        strings
                    )
                    if (dateLabel != null) {
                        strings.detailsRequestIntroUnreleased.format(dateLabel)
                    } else {
                        strings.detailsRequestIntroUnreleasedNoDate
                    }
                }
                item.isTheatricalOnly -> strings.detailsRequestIntroTheaters
                else -> strings.detailsRequestIntro
            }
            Text(
                text = introText,
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            // HD Option
            QualityToggleRow(
                title = strings.detailsQualityHd,
                subtitle = when {
                    !isSeries && item.hasHd -> strings.detailsAlreadyInLibrary
                    !hdRequestable -> strings.detailsAlreadyRequested
                    else -> strings.detailsStandardProfile
                },
                checked = requestHd && hdRequestable,
                enabled = hdRequestable,
                onToggle = { requestHd = !requestHd }
            )

            // 4K Option
            if (has4kServer) {
                QualityToggleRow(
                    title = strings.detailsQuality4k,
                    subtitle = when {
                        !isSeries && item.has4k -> strings.detailsAlreadyInLibrary
                        !uhdRequestable -> strings.detailsAlreadyRequested
                        else -> strings.details4kProfile
                    },
                    checked = request4k && uhdRequestable,
                    enabled = uhdRequestable,
                    onToggle = { request4k = !request4k }
                )
            }

            if (item.mediaType == MediaType.SERIES && item.seasons.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.detailsSelectSeasons.format(selectedSeasons.size),
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val missingSeasons =
                        remember(item.seasons) { item.seasons.filter { !it.isPlayable }.map { it.seasonNumber } }
                    if (item.seasons.size > 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (missingSeasons.isNotEmpty() && missingSeasons.size < item.seasons.size) {
                                SeasonTabChip(
                                    label = strings.detailsSelectAllMissing,
                                    isSelected = selectedSeasons.toSet() == missingSeasons.toSet(),
                                    isAvailable = false,
                                    onClick = {
                                        selectedSeasons.clear()
                                        selectedSeasons.addAll(missingSeasons)
                                    }
                                )
                            }
                            SeasonTabChip(
                                label = strings.detailsSelectAllSeasons,
                                isSelected = selectedSeasons.size == item.seasons.size,
                                isAvailable = false,
                                onClick = {
                                    selectedSeasons.clear()
                                    selectedSeasons.addAll(item.seasons.map { it.seasonNumber })
                                }
                            )
                        }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(
                        item.seasons,
                        key = { idx, season -> "req_season_${idx}_${season.seasonNumber}" }
                    ) { _, s ->
                        val isPicked = s.seasonNumber in selectedSeasons
                        SeasonTabChip(
                            label = "S${s.seasonNumber}",
                            isSelected = isPicked,
                            isAvailable = s.isPlayable,
                            onClick = {
                                if (isPicked) {
                                    selectedSeasons.remove(s.seasonNumber)
                                } else {
                                    selectedSeasons.add(s.seasonNumber)
                                }
                            }
                        )
                    }
                }
            }

            // Keep technical Radarr/Sonarr server, profile & root folder overrides tucked away so
            // everyday users get a simple one-click request while admins still have full control.
            if (hasAdvancedOptions || arrServersLoading) {
                var advFocused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (advFocused) colors.surfaceElevated else Color.Transparent)
                        .then(
                            if (advFocused) {
                                Modifier.border(
                                    focusRing(1.5.dp),
                                    colors.focusBorder,
                                    RoundedCornerShape(8.dp)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .onFocusChanged { advFocused = it.isFocused }
                        .clickable { showAdvancedOptions = !showAdvancedOptions }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = if (advFocused) colors.white else colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (showAdvancedOptions) {
                            strings.detailsHideAdvancedOptions
                        } else {
                            strings.detailsAdvancedOptions
                        },
                        color = if (advFocused) colors.white else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = if (showAdvancedOptions) {
                            Icons.Filled.KeyboardArrowUp
                        } else {
                            Icons.Filled.KeyboardArrowDown
                        },
                        contentDescription = null,
                        tint = if (advFocused) colors.white else colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (showAdvancedOptions) {
                    if (arrServersLoading) {
                        Text(strings.detailsLoadingProfiles, color = colors.textMuted, fontSize = 12.sp)
                    }
                    if (requestHd && hdServers.isNotEmpty()) {
                        ArrServerOverrideSection(
                            servers = hdServers,
                            selectedServer = selectedHdServer,
                            selectedProfileId = selectedHdProfileId,
                            selectedRootFolder = selectedHdRoot,
                            onSelectServer = { selectedHdServer = it },
                            onSelectProfile = { selectedHdProfileId = it },
                            onSelectRoot = { selectedHdRoot = it }
                        )
                    }
                    if (request4k && has4kServer && uhdServers.isNotEmpty()) {
                        ArrServerOverrideSection(
                            servers = uhdServers,
                            selectedServer = selectedUhdServer,
                            selectedProfileId = selectedUhdProfileId,
                            selectedRootFolder = selectedUhdRoot,
                            onSelectServer = { selectedUhdServer = it },
                            onSelectProfile = { selectedUhdProfileId = it },
                            onSelectRoot = { selectedUhdRoot = it }
                        )
                    }
                }
            }

            // has4kServer can flip to false after the modal opened (it loads async and defaults to
            // true): never submit a hidden 4K tier. An empty season selection would be sent as
            // "no seasons", which the repository expands to *every* season; require at least one.
            val effectiveHd = requestHd && hdRequestable
            val effective4k = request4k && uhdRequestable && has4kServer
            val seasonsOk = !isSeries || item.seasons.isEmpty() || selectedSeasons.isNotEmpty()
            val canSubmit = !isSubmitting && (effectiveHd || effective4k) && seasonsOk

            val sendRequestFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                delay(FOCUS_SETTLE_MS)
                runCatching { sendRequestFocusRequester.requestFocus() }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                HeroPillButton(
                    text = if (isSubmitting) strings.commonSending else strings.detailsSendRequest,
                    icon = Icons.Filled.Check,
                    isPrimary = canSubmit,
                    onClick = {
                        if (canSubmit) {
                            val seasonsList = if (isSeries) selectedSeasons.toList() else null
                            onSubmit(
                                effectiveHd,
                                effective4k,
                                seasonsList,
                                selectedHdServer?.id,
                                selectedHdProfileId,
                                selectedHdRoot,
                                selectedUhdServer?.id,
                                selectedUhdProfileId,
                                selectedUhdRoot
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (canSubmit) 1f else DISABLED_ACTION_ALPHA)
                        .focusRequester(sendRequestFocusRequester)
                )
                HeroPillButton(
                    text = AppStrings.current.actionCancel,
                    icon = Icons.Filled.Close,
                    isPrimary = false,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ArrServerOverrideSection(
    servers: List<ArrServerOption>,
    selectedServer: ArrServerOption?,
    selectedProfileId: Int?,
    selectedRootFolder: String?,
    onSelectServer: (ArrServerOption) -> Unit,
    onSelectProfile: (Int) -> Unit,
    onSelectRoot: (String) -> Unit
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (servers.size > 1) {
            Text(strings.detailsServer, color = colors.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(servers, key = { "srv_${it.id}" }) { srv ->
                    SeasonTabChip(
                        label = srv.name,
                        isSelected = srv.id == selectedServer?.id,
                        isAvailable = srv.isDefault,
                        onClick = { onSelectServer(srv) }
                    )
                }
            }
        }
        val profiles = selectedServer?.profiles.orEmpty()
        if (profiles.isNotEmpty()) {
            Text(
                strings.detailsQualityProfile,
                color = colors.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(profiles, key = { "prof_${it.id}" }) { prof ->
                    SeasonTabChip(
                        label = prof.name,
                        isSelected = prof.id == selectedProfileId,
                        isAvailable = false,
                        onClick = { onSelectProfile(prof.id) }
                    )
                }
            }
        }
        val roots = selectedServer?.rootFolders.orEmpty()
        if (roots.isNotEmpty()) {
            Text(
                strings.detailsRootFolder,
                color = colors.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(roots, key = { "root_$it" }) { root ->
                    SeasonTabChip(
                        label = root,
                        isSelected = root == selectedRootFolder,
                        isAvailable = false,
                        onClick = { onSelectRoot(root) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReportIssueModal(
    title: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (SeerrIssueType, String) -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val dialogCorner = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val strings = AppStrings.current
    var selectedType by remember { mutableStateOf(SeerrIssueType.VIDEO) }
    var message by remember { mutableStateOf("") }
    val submitIssueFocusRequester = remember { FocusRequester() }

    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            delay(FOCUS_SETTLE_MS)
            runCatching { submitIssueFocusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(500.dp)
                .clip(dialogCorner)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogCorner)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.actionReportIssue, color = colors.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(title, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SeerrIssueType.entries, key = { it.name }) { type ->
                    SeasonTabChip(
                        label = type.localized(strings),
                        isSelected = type == selectedType,
                        isAvailable = false,
                        onClick = { selectedType = type }
                    )
                }
            }

            com.seerflix.tv.ui.components.TvTextFieldContainer(
                modifier = Modifier.fillMaxWidth(),
                focusRingColor = colors.accent
            ) { fieldModifier ->
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text(strings.detailsIssueHint) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.white,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.badgeBorder
                    ),
                    modifier = fieldModifier.fillMaxWidth()
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                HeroPillButton(
                    text = if (isSubmitting) strings.detailsReporting else strings.detailsSubmitIssue,
                    icon = Icons.Filled.Flag,
                    isPrimary = true,
                    onClick = { if (!isSubmitting) onSubmit(selectedType, message) },
                    modifier = Modifier.weight(1f).focusRequester(submitIssueFocusRequester)
                )
                HeroPillButton(
                    text = AppStrings.current.actionCancel,
                    icon = Icons.Filled.Close,
                    isPrimary = false,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun QualityToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val corner = RoundedCornerShape(spec.cardCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(corner)
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(if (focused) Modifier.border(focusRing(2.dp), colors.focusBorder, corner) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.accent,
                uncheckedColor = colors.textSecondary
            )
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                title,
                color = if (enabled) colors.white else colors.textMuted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(subtitle, color = colors.textSecondary, fontSize = 12.sp)
        }
    }
}

private fun SeerrIssueType.localized(s: UiStrings): String = when (this) {
    SeerrIssueType.VIDEO -> s.issueVideo
    SeerrIssueType.AUDIO -> s.issueAudio
    SeerrIssueType.SUBTITLE -> s.issueSubtitle
    SeerrIssueType.OTHER -> s.issueOther
}
