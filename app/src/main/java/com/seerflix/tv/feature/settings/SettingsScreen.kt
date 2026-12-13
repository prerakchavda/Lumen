package com.seerflix.tv.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.CatchupMode
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.JellyfinServer
import com.seerflix.tv.core.model.ServerHealth
import com.seerflix.tv.core.model.SubtitleEdgeStyle
import com.seerflix.tv.core.model.SubtitlePosition
import com.seerflix.tv.core.model.SubtitleTextColor
import com.seerflix.tv.core.network.SocketState
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenServerSettings: () -> Unit,
    onAddServer: () -> Unit = {},
    onSignInToServer: (serverId: String) -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = AppStrings.current
    val colors = SeerflixTokens.colors
    val profile = state.profile
    val firstFocus = remember { FocusRequester() }
    BackHandler(onBack = onBack)
    state.serverPinInput?.let { pin ->
        androidx.compose.ui.window.Dialog(onDismissRequest = viewModel::dismissServerPin) {
            com.seerflix.tv.feature.profiles.PinEntryCard(
                profileName = strings.profileParentPinName,
                pinInput = pin,
                errorMessage = state.serverPinError,
                onDigit = viewModel::appendServerPinDigit,
                onBackspace = viewModel::backspaceServerPin,
                onClear = viewModel::clearServerPin,
                onDismiss = viewModel::dismissServerPin
            )
        }
    }
    if (state.showUpdateDialog && state.updateInfo != null) {
        com.seerflix.tv.ui.components.AppUpdateDialog(
            updateInfo = state.updateInfo!!,
            installState = state.updateInstallState,
            autoUpdateEnabled = state.autoUpdateEnabled,
            onToggleAutoUpdate = viewModel::setAutoUpdateEnabled,
            onStartUpdate = viewModel::startAppUpdate,
            onCancelUpdate = viewModel::cancelAppUpdate,
            onResume = viewModel::onResumeAppUpdateDialog,
            onDismiss = viewModel::dismissUpdateDialog
        )
    }
    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { firstFocus.requestFocus() }
    }
    var editingCatchupTemplate by remember { mutableStateOf(false) }
    if (editingCatchupTemplate) {
        com.seerflix.tv.feature.home.LiveTvNameDialog(
            title = strings.settingsCatchupTemplateTitle,
            initial = state.liveTvSettings.catchupTemplate,
            allowBlank = true,
            maxLength = 600,
            placeholder = "?utc={utc}&lutc={lutc}",
            onSave = {
                viewModel.setCatchupTemplate(it)
                editingCatchupTemplate = false
            },
            onDismiss = { editingCatchupTemplate = false }
        )
    }
    val openBackupFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.importBackupFile(uri) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 64.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(top = 36.dp, bottom = 8.dp)
            ) {
                var backFocused by remember { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (backFocused) colors.surfaceElevated else colors.surface)
                        .then(if (backFocused) Modifier.border(focusRing(2.dp), colors.focusBorder, CircleShape) else Modifier)
                        .onFocusChanged { backFocused = it.isFocused }
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.commonBack,
                        tint = colors.white
                    )
                }
                Text(
                    strings.settingsTitle,
                    color = colors.textPrimary,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // ---- Playback ----
        item { SectionHeader(strings.settingsPlaybackSection) }
        item {
            ToggleRow(
                title = strings.settingsMatchCapsTitle,
                description = strings.settingsMatchCapsDesc +
                    (if (state.capabilitySummary.isNotBlank()) "\n${strings.settingsDetected}: ${state.capabilitySummary}" else ""),
                checked = state.matchDeviceCapabilities,
                onToggle = { viewModel.setMatchDeviceCapabilities(!state.matchDeviceCapabilities) },
                strings = strings,
                modifier = Modifier.focusRequester(firstFocus)
            )
        }
        item {
            ToggleRow(
                title = strings.settingsSoftwareAudioTitle,
                description = strings.settingsSoftwareAudioDesc,
                checked = state.softwareAudioDecoding,
                onToggle = { viewModel.setSoftwareAudioDecoding(!state.softwareAudioDecoding) },
                strings = strings
            )
        }
        if (profile != null) {
            item {
                ToggleRow(
                    strings.settingsPassthroughTitle, strings.settingsPassthroughDesc,
                    profile.audioPassthroughEnabled, { viewModel.setAudioPassthrough(!profile.audioPassthroughEnabled) }, strings
                )
            }
            item {
                ToggleRow(
                    strings.settingsDownmixTitle, strings.settingsDownmixDesc,
                    profile.stereoDownmixEnabled, { viewModel.setStereoDownmix(!profile.stereoDownmixEnabled) }, strings
                )
            }
            item {
                ChoiceRow(
                    title = strings.settingsFrameRateTitle,
                    options = listOf(strings.optionOff, strings.frameRateSeamless, strings.frameRateAlways),
                    selectedIndex = FrameRateMatchMode.entries.indexOf(profile.frameRateMatchMode),
                    onSelect = { viewModel.setFrameRateMatch(FrameRateMatchMode.entries[it]) }
                )
            }
            item {
                ToggleRow(
                    strings.settingsAutoplayNextTitle, null,
                    profile.autoplayNextEpisode, { viewModel.setAutoplayNext(!profile.autoplayNextEpisode) }, strings
                )
            }
            item {
                ChoiceRow(
                    title = strings.settingsBingeLimitTitle,
                    options = BINGE_LIMIT_CHOICES.map { count ->
                        if (count == 0) strings.optionOff else strings.settingsBingeEpisodes.format(count)
                    },
                    selectedIndex = BINGE_LIMIT_CHOICES.indexOf(profile.bingeLimitEpisodes).coerceAtLeast(0),
                    onSelect = { viewModel.setBingeLimitEpisodes(BINGE_LIMIT_CHOICES[it]) }
                )
            }
            item {
                ToggleRow(
                    strings.settingsAutoSkipIntroTitle, null,
                    profile.autoSkipIntro, { viewModel.setAutoSkipIntro(!profile.autoSkipIntro) }, strings
                )
            }
            item {
                ToggleRow(
                    strings.settingsAutoSkipRecapTitle, null,
                    profile.autoSkipRecap, { viewModel.setAutoSkipRecap(!profile.autoSkipRecap) }, strings
                )
            }
            item {
                ToggleRow(
                    strings.settingsAutoSkipCommercialsTitle, null,
                    profile.autoSkipCommercials, { viewModel.setAutoSkipCommercials(!profile.autoSkipCommercials) }, strings
                )
            }
            item {
                ToggleRow(
                    strings.settingsMergeNextUpTitle, strings.settingsMergeNextUpDesc,
                    profile.mergeNextUpIntoContinueWatching,
                    { viewModel.setMergeNextUpIntoContinueWatching(!profile.mergeNextUpIntoContinueWatching) },
                    strings
                )
            }

            // ---- Recommendations (0.9.8) ----
            item { SectionHeader(strings.settingsRecommendationsSection) }
            item {
                ToggleRow(
                    strings.settingsPersonalRowOrderTitle, strings.settingsPersonalRowOrderDesc,
                    profile.personalizedRowOrder,
                    { viewModel.setPersonalizedRowOrder(!profile.personalizedRowOrder) },
                    strings
                )
            }
            item {
                ActionRow(
                    strings.settingsResetTasteTitle,
                    when {
                        state.tasteResetPending -> strings.settingsResetTasteConfirm
                        state.tasteResetDone -> strings.settingsResetTasteDone
                        else -> strings.settingsResetTasteDesc
                    },
                    onClick = viewModel::resetRecommendations
                )
            }
            if (state.traktAvailable) {
                item {
                    val code = state.traktCode
                    ActionRow(
                        strings.settingsTraktTitle,
                        when {
                            code != null -> strings.settingsTraktCode.format(code.verificationUrl, code.userCode)
                            state.traktMessage != null -> state.traktMessage
                            state.traktConnected -> strings.settingsTraktConnected
                            else -> strings.settingsTraktDesc
                        },
                        onClick = viewModel::onTraktPressed
                    )
                }
            }

            // ---- Subtitles & Languages ----
            item(key = "section_subtitles") { SectionHeader(strings.settingsSubtitlesSection) }
            item(key = "pref_audio_lang") {
                val options = remember(strings.commonDefault) {
                    AUDIO_LANGUAGE_CHOICES.map { (code, label) -> if (code == null) strings.commonDefault else label }
                }
                val idx = AUDIO_LANGUAGE_CHOICES.indexOfFirst { it.first == profile.preferredAudioLang }.coerceAtLeast(0)
                ChoiceRow(
                    title = strings.profilePreferredLanguage,
                    options = options,
                    selectedIndex = idx,
                    onSelect = { viewModel.setPreferredAudioLanguage(AUDIO_LANGUAGE_CHOICES[it].first) }
                )
            }
            item(key = "pref_sub_lang") {
                val options = remember(strings.commonDefault, strings.optionOff) {
                    SUBTITLE_LANGUAGE_CHOICES.map { (code, label) ->
                        when (code) {
                            null -> strings.commonDefault
                            "off" -> strings.optionOff
                            else -> label
                        }
                    }
                }
                val idx = SUBTITLE_LANGUAGE_CHOICES.indexOfFirst { it.first == profile.preferredSubtitleLang }.coerceAtLeast(0)
                ChoiceRow(
                    title = "${strings.settingsSubtitlesSection} (${strings.profilePreferredLanguage})",
                    options = options,
                    selectedIndex = idx,
                    onSelect = { viewModel.setPreferredSubtitleLanguage(SUBTITLE_LANGUAGE_CHOICES[it].first) }
                )
            }
            item(key = "subtitle_selection_mode") {
                val options = remember(strings.languageCode) {
                    com.seerflix.tv.core.model.SubtitleSelectionMode.entries.map { it.localized(strings) }
                }
                ChoiceRow(
                    title = strings.settingsSubtitleModeTitle,
                    options = options,
                    selectedIndex = com.seerflix.tv.core.model.SubtitleSelectionMode.entries.indexOf(profile.subtitleSelectionMode),
                    onSelect = { viewModel.setSubtitleSelectionMode(com.seerflix.tv.core.model.SubtitleSelectionMode.entries[it]) }
                )
            }
            item(key = "ass_subtitle_mode") {
                val options = remember(strings.languageCode) {
                    AssSubtitleMode.entries.map { it.localized(strings) }
                }
                ChoiceRow(
                    title = "ASS / SSA",
                    options = options,
                    selectedIndex = AssSubtitleMode.entries.indexOf(profile.assSubtitleMode).coerceAtLeast(0),
                    onSelect = { viewModel.setAssSubtitleMode(AssSubtitleMode.entries[it]) }
                )
            }
            item(key = "subtitle_preview") { SubtitlePreview(profile.subtitleFontScale, profile.subtitleBackgroundAlpha, profile.subtitleTextColor, profile.subtitleEdgeStyle, strings) }
            item(key = "subtitle_size") {
                val options = remember(strings.languageCode) {
                    listOf(strings.sizeSmall, strings.sizeMedium, strings.sizeLarge, strings.sizeExtraLarge)
                }
                ChoiceRow(
                    title = strings.settingsSubtitleSize,
                    options = options,
                    selectedIndex = SUBTITLE_SIZES.indexOfFirst { kotlin.math.abs(it - profile.subtitleFontScale) < 0.05f },
                    onSelect = { viewModel.setSubtitleSize(SUBTITLE_SIZES[it]) }
                )
            }
            item(key = "subtitle_color") {
                val options = remember(strings.languageCode) {
                    SubtitleTextColor.entries.map { it.localized(strings) }
                }
                ChoiceRow(
                    title = strings.settingsSubtitleColor,
                    options = options,
                    selectedIndex = SubtitleTextColor.entries.indexOf(profile.subtitleTextColor),
                    onSelect = { viewModel.setSubtitleColor(SubtitleTextColor.entries[it]) }
                )
            }
            item(key = "subtitle_bg") {
                val options = remember(strings.languageCode) {
                    listOf(strings.backgroundNone, strings.backgroundLight, strings.backgroundMedium, strings.backgroundSolid)
                }
                ChoiceRow(
                    title = strings.settingsSubtitleBackground,
                    options = options,
                    selectedIndex = SUBTITLE_BACKGROUNDS.indexOfFirst { kotlin.math.abs(it - profile.subtitleBackgroundAlpha) < 0.05f },
                    onSelect = { viewModel.setSubtitleBackground(SUBTITLE_BACKGROUNDS[it]) }
                )
            }
            item(key = "subtitle_edge") {
                val options = remember(strings.languageCode) {
                    SubtitleEdgeStyle.entries.map { it.localized(strings) }
                }
                ChoiceRow(
                    title = strings.settingsSubtitleEdge,
                    options = options,
                    selectedIndex = SubtitleEdgeStyle.entries.indexOf(profile.subtitleEdgeStyle),
                    onSelect = { viewModel.setSubtitleEdge(SubtitleEdgeStyle.entries[it]) }
                )
            }
            item(key = "subtitle_position") {
                val options = remember(strings.languageCode) {
                    SubtitlePosition.entries.map { it.localized(strings) }
                }
                ChoiceRow(
                    title = strings.settingsSubtitlePosition,
                    options = options,
                    selectedIndex = SubtitlePosition.entries.indexOf(profile.subtitlePosition),
                    onSelect = { viewModel.setSubtitlePosition(SubtitlePosition.entries[it]) }
                )
            }

            // ---- Accessibility ----
            item { SectionHeader(strings.settingsAccessibilitySection) }
            item {
                ToggleRow(
                    title = strings.settingsAudioDescriptionTitle,
                    description = strings.settingsAudioDescriptionDesc,
                    checked = profile.preferAudioDescription,
                    onToggle = { viewModel.setPreferAudioDescription(!profile.preferAudioDescription) },
                    strings = strings
                )
            }
            item {
                ChoiceRow(
                    title = strings.settingsTextSizeTitle,
                    options = listOf(strings.sizeMedium, strings.sizeLarge, strings.sizeExtraLarge),
                    selectedIndex = UI_TEXT_SCALES.indexOfFirst { kotlin.math.abs(it - profile.uiTextScale) < 0.05f }.coerceAtLeast(0),
                    onSelect = { viewModel.setUiTextScale(UI_TEXT_SCALES[it]) }
                )
            }
            item {
                ToggleRow(
                    title = strings.settingsReduceMotionTitle,
                    description = strings.settingsReduceMotionDesc,
                    checked = profile.reduceMotion,
                    onToggle = { viewModel.setReduceMotion(!profile.reduceMotion) },
                    strings = strings
                )
            }
            item {
                ToggleRow(
                    title = strings.settingsHighContrastTitle,
                    description = strings.settingsHighContrastDesc,
                    checked = profile.highContrastFocus,
                    onToggle = { viewModel.setHighContrastFocus(!profile.highContrastFocus) },
                    strings = strings
                )
            }

            // ---- Living Room ----
            item { SectionHeader(strings.settingsLivingRoomSection) }
            item {
                ChoiceRow(
                    title = strings.settingsScreensaverTitle,
                    options = SCREENSAVER_TIMEOUT_CHOICES.map { mins ->
                        if (mins == 0) strings.optionOff else strings.settingsScreensaverMinutes.format(mins)
                    },
                    selectedIndex = SCREENSAVER_TIMEOUT_CHOICES.indexOf(profile.screensaverTimeoutMinutes).coerceAtLeast(0),
                    onSelect = { viewModel.setScreensaverTimeoutMinutes(SCREENSAVER_TIMEOUT_CHOICES[it]) }
                )
            }
            item {
                ToggleRow(
                    title = strings.settingsCinemaIntrosTitle,
                    description = strings.settingsCinemaIntrosDesc,
                    checked = profile.cinemaIntrosEnabled,
                    onToggle = { viewModel.setCinemaIntrosEnabled(!profile.cinemaIntrosEnabled) },
                    strings = strings
                )
            }
            item(key = "theme_songs") {
                ToggleRow(
                    title = strings.settingsThemeSongsTitle,
                    description = strings.settingsThemeSongsDesc,
                    checked = profile.themeSongsEnabled,
                    onToggle = { viewModel.setThemeSongsEnabled(!profile.themeSongsEnabled) },
                    strings = strings
                )
            }
            item(key = "live_scores") {
                ToggleRow(
                    title = strings.settingsLiveScoresTitle,
                    description = strings.settingsLiveScoresDesc,
                    checked = profile.showLiveScores,
                    onToggle = { viewModel.setShowLiveScores(!profile.showLiveScores) },
                    strings = strings
                )
            }
            item(key = "autoplay_previews") {
                ToggleRow(
                    title = strings.profileAutoplayPreviews,
                    description = null,
                    checked = profile.autoplayPreviews,
                    onToggle = { viewModel.setAutoplayPreviews(!profile.autoplayPreviews) },
                    strings = strings
                )
            }
        }

        // ---- Remote control ----
        item(key = "section_remote") { SectionHeader(strings.settingsRemoteSection) }
        item(key = "allow_remote_control") {
            val status = when (state.socketState) {
                SocketState.CONNECTED -> strings.settingsConnected
                SocketState.CONNECTING -> strings.settingsConnecting
                SocketState.DISCONNECTED -> strings.settingsDisconnected
            }
            ToggleRow(
                strings.settingsRemoteTitle, "${strings.settingsRemoteDesc}\n$status",
                state.allowRemoteControl, { viewModel.setAllowRemoteControl(!state.allowRemoteControl) }, strings
            )
        }

        // ---- Diagnostics ----
        item(key = "section_diagnostics") { SectionHeader(strings.settingsDiagnosticsSection) }
        item(key = "send_logs") {
            val result = state.logUploadMessage?.let { msg ->
                when {
                    msg.startsWith("uploaded:") -> strings.settingsLogsSent.format(msg.removePrefix("uploaded:"))
                    msg == "disabled" -> strings.settingsLogsDisabled
                    else -> strings.settingsLogsFailed.format(msg.removePrefix("failed:"))
                }
            }
            val description = listOfNotNull(
                strings.settingsSendLogsDesc,
                strings.settingsCrashPending.takeIf { state.hasPendingCrash },
                if (state.logUploadInProgress) strings.settingsSendingLogs else result
            ).joinToString("\n")
            ActionRow(strings.settingsSendLogsTitle, description, onClick = viewModel::sendLogs)
        }

        // ---- Server ----
        // Kids / rating-limited profiles don't get server settings: they show the Seerr API key and
        // would let a child repoint or reconfigure the app.
        if (state.profile?.isRestricted != true) {
            item(key = "section_server") { SectionHeader(strings.settingsServerSection) }
            item(key = "server_settings") {
                ActionRow(
                    strings.settingsServerTitle,
                    strings.settingsServerDesc,
                    onClick = { viewModel.requestServerAccess(onOpenServerSettings) }
                )
            }
            state.homeServer?.let { home ->
                item(key = "home_server_bitrate") {
                    val options = remember(strings.languageCode) {
                        JellyfinServer.BITRATE_CHOICES.map { bps ->
                            if (bps == null) strings.serverBitrateNoLimit else JellyfinServer.bitrateLabel(bps)
                        }
                    }
                    ChoiceRow(
                        title = strings.settingsHomeBitrateTitle,
                        options = options,
                        selectedIndex = JellyfinServer.BITRATE_CHOICES.indexOf(home.maxStreamingBitrateBps),
                        onSelect = { viewModel.setServerBitrateCap(com.seerflix.tv.core.model.ServerScopedId.HOME, JellyfinServer.BITRATE_CHOICES[it]) }
                    )
                }
            }

            // ---- Other servers (merged into the same library) ----
            item(key = "section_other_servers") { SectionHeader(strings.serversSection) }
            state.servers.forEach { status ->
                val server = status.server
                val needsSignIn = status.health == ServerHealth.AUTH_REQUIRED || status.health == ServerHealth.NOT_SIGNED_IN
                item(key = "server_${server.id}") {
                    val statusText = when (status.health) {
                        ServerHealth.ONLINE -> "${strings.serverStatusOnline.format(status.userName)} • ${strings.commonRefresh}"
                        ServerHealth.UNREACHABLE -> "${strings.serverStatusOffline} • ${strings.commonRetry}"
                        ServerHealth.AUTH_REQUIRED -> strings.serverStatusAuth
                        ServerHealth.NOT_SIGNED_IN -> strings.serverStatusNotSignedIn
                    }
                    ActionRow(
                        title = server.displayName,
                        description = "${server.remoteUrl.ifBlank { server.localUrl }}\n$statusText",
                        onClick = {
                            if (needsSignIn) onSignInToServer(server.id)
                            else viewModel.resyncSecondaryServers()
                        }
                    )
                }
                item(key = "server_bitrate_${server.id}") {
                    ChoiceRow(
                        title = strings.serverBitrateTitle.format(server.displayName),
                        options = JellyfinServer.BITRATE_CHOICES.map { bps ->
                            if (bps == null) strings.serverBitrateNoLimit else JellyfinServer.bitrateLabel(bps)
                        },
                        selectedIndex = JellyfinServer.BITRATE_CHOICES.indexOf(server.maxStreamingBitrateBps),
                        onSelect = { viewModel.setServerBitrateCap(server.id, JellyfinServer.BITRATE_CHOICES[it]) }
                    )
                }
                item(key = "server_remove_${server.id}") {
                    val armed = state.pendingRemoveServerId == server.id
                    ActionRow(
                        title = if (armed) strings.serverRemoveConfirm.format(server.displayName)
                        else strings.serverRemove.format(server.displayName),
                        description = strings.serverRemoveDesc,
                        onClick = { viewModel.requestServerAccess { viewModel.removeServer(server.id) } }
                    )
                }
            }
            item {
                ActionRow(strings.serversAddTitle, strings.serversAddDesc, onClick = { viewModel.requestServerAccess(onAddServer) })
            }
        }

        if (state.profile?.isRestricted != true) {
            // ---- Live TV ----
            val live = state.liveTvSettings
            item { SectionHeader(strings.settingsLiveTvSection) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ChoiceRow(
                        title = strings.settingsCatchupTitle,
                        options = listOf(strings.optionOff, strings.settingsCatchupAuto, strings.settingsCatchupCustom),
                        selectedIndex = CatchupMode.entries.indexOf(live.catchupMode),
                        onSelect = { viewModel.setCatchupMode(CatchupMode.entries[it]) }
                    )
                    Text(strings.settingsCatchupDesc, color = colors.textSecondary, fontSize = 14.sp)
                }
            }
            if (live.catchupMode != CatchupMode.OFF) {
                item {
                    ChoiceRow(
                        title = strings.settingsCatchupDaysTitle,
                        options = CATCHUP_DAY_CHOICES.map { strings.settingsCatchupDaysValue.format(it) },
                        selectedIndex = CATCHUP_DAY_CHOICES.indexOf(live.catchupDays).coerceAtLeast(0),
                        onSelect = { viewModel.setCatchupDays(CATCHUP_DAY_CHOICES[it]) }
                    )
                }
            }
            if (live.catchupMode == CatchupMode.CUSTOM) {
                item {
                    ActionRow(
                        title = strings.settingsCatchupTemplateTitle,
                        description = live.catchupTemplate.ifBlank { strings.settingsCatchupTemplateDesc },
                        onClick = { editingCatchupTemplate = true }
                    )
                }
            }
            item {
                ToggleRow(
                    title = strings.settingsStreamStabilizerTitle,
                    description = strings.settingsStreamStabilizerDesc,
                    checked = live.streamStabilizer,
                    onToggle = { viewModel.setStreamStabilizer(!live.streamStabilizer) },
                    strings = strings
                )
            }

            // ---- Backup & restore ----
            item { SectionHeader(strings.settingsBackupSection) }
            item {
                Text(
                    state.backupMessage ?: strings.backupDesc,
                    color = if (state.backupMessage != null) colors.textPrimary else colors.textSecondary,
                    fontSize = 15.sp
                )
            }
            item {
                ActionRow(strings.backupToServer, null, onClick = { if (!state.backupBusy) viewModel.backupToServer() })
            }
            item {
                ActionRow(strings.backupRestoreFromServer, null, onClick = {
                    if (!state.backupBusy) viewModel.requestServerAccess { viewModel.restoreFromServer() }
                })
            }
            item {
                ActionRow(strings.backupExportFile, null, onClick = { if (!state.backupBusy) viewModel.exportBackupFile() })
            }
            item {
                ActionRow(strings.backupImportFile, null, onClick = {
                    if (!state.backupBusy) viewModel.requestServerAccess {
                        try {
                            openBackupFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                        } catch (_: android.content.ActivityNotFoundException) {
                            viewModel.showBackupMessage(strings.backupNoFilePicker)
                        }
                    }
                })
            }
        }

        if (state.profile?.isRestricted != true) {
            item { SectionHeader(strings.settingsUpdatesSection) }
            item {
                ToggleRow(
                    title = strings.settingsAutoUpdateTitle,
                    description = strings.settingsAutoUpdateDesc,
                    checked = state.autoUpdateEnabled,
                    onToggle = { viewModel.setAutoUpdateEnabled(!state.autoUpdateEnabled) },
                    strings = strings
                )
            }
            item {
                val updateDesc = when {
                    state.checkingForUpdate -> strings.settingsCheckingUpdates
                    state.updateInfo != null -> strings.settingsUpdateFound.format(state.updateInfo!!.latestVersion)
                    state.updateUpToDate -> strings.settingsUpdateUpToDate.format(state.appVersion)
                    state.updateCheckFailed -> strings.settingsUpdateCheckFailed
                    else -> strings.settingsCheckUpdatesDesc.format(state.appVersion)
                }
                ActionRow(
                    title = strings.settingsCheckUpdatesTitle,
                    description = updateDesc,
                    onClick = viewModel::checkForUpdates
                )
            }
        }

        item { SectionHeader(strings.settingsAboutSection) }
        item {
            Text(
                strings.settingsVersion.format(state.appVersion),
                color = colors.textSecondary,
                fontSize = 15.sp,
                modifier = Modifier.padding(bottom = 48.dp)
            )
        }
    }
}

private val SUBTITLE_SIZES = listOf(0.8f, 1.0f, 1.25f, 1.5f)
private val SUBTITLE_BACKGROUNDS = listOf(0f, 0.3f, 0.6f, 0.9f)
private val CATCHUP_DAY_CHOICES = listOf(1, 2, 3, 5, 7)
private val BINGE_LIMIT_CHOICES = listOf(0, 3, 5, 8)
private val SCREENSAVER_TIMEOUT_CHOICES = listOf(0, 3, 5, 10)
private val AUDIO_LANGUAGE_CHOICES: List<Pair<String?, String>> = listOf(
    null to "Default",
    "eng" to "Eng",
    "spa" to "Spa",
    "fra" to "Fra",
    "deu" to "Deu",
    "jpn" to "Jpn"
)
private val SUBTITLE_LANGUAGE_CHOICES: List<Pair<String?, String>> = listOf(
    null to "Default",
    "off" to "Off",
    "eng" to "Eng",
    "spa" to "Spa",
    "fra" to "Fra",
    "deu" to "Deu",
    "jpn" to "Jpn"
)

private fun AssSubtitleMode.localized(s: UiStrings) = when (this) {
    AssSubtitleMode.STYLED -> s.assStyled
    AssSubtitleMode.PLAIN -> s.assPlain
    AssSubtitleMode.BURN_IN -> s.assBurnIn
}

fun com.seerflix.tv.core.model.SubtitleSelectionMode.localized(s: UiStrings) = when (this) {
    com.seerflix.tv.core.model.SubtitleSelectionMode.DEFAULT -> s.subtitleModeDefault
    com.seerflix.tv.core.model.SubtitleSelectionMode.SMART -> s.subtitleModeSmart
    com.seerflix.tv.core.model.SubtitleSelectionMode.ONLY_FORCED -> s.subtitleModeOnlyForced
    com.seerflix.tv.core.model.SubtitleSelectionMode.ALWAYS -> s.subtitleModeAlways
    com.seerflix.tv.core.model.SubtitleSelectionMode.NONE -> s.subtitleModeNone
}

fun SubtitleTextColor.localized(s: UiStrings) = when (this) {
    SubtitleTextColor.WHITE -> s.colorWhite
    SubtitleTextColor.YELLOW -> s.colorYellow
    SubtitleTextColor.CYAN -> s.colorCyan
    SubtitleTextColor.GREEN -> s.colorGreen
    SubtitleTextColor.GREY -> s.colorGrey
}

fun SubtitleEdgeStyle.localized(s: UiStrings) = when (this) {
    SubtitleEdgeStyle.OUTLINE -> s.edgeOutline
    SubtitleEdgeStyle.DROP_SHADOW -> s.edgeDropShadow
    SubtitleEdgeStyle.RAISED -> s.edgeRaised
    SubtitleEdgeStyle.NONE -> s.edgeNone
}

fun SubtitlePosition.localized(s: UiStrings) = when (this) {
    SubtitlePosition.BOTTOM -> s.positionBottom
    SubtitlePosition.RAISED -> s.positionRaised
    SubtitlePosition.HIGH -> s.positionHigh
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text.uppercase(),
        color = SeerflixTokens.colors.accent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        modifier = Modifier
            .padding(top = 22.dp, bottom = 2.dp)
            .semantics { heading() }
    )
}

@Composable
private fun SettingsCard(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable (focused: Boolean) -> Unit
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 1100.dp)
            .background(if (focused) colors.surfaceElevated else colors.surface, shape)
            .border(2.dp, if (focused) colors.focusBorder else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 22.dp, vertical = 14.dp)
    ) {
        content(focused)
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String?,
    checked: Boolean,
    onToggle: () -> Unit,
    strings: UiStrings,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    SettingsCard(
        onClick = onToggle,
        modifier = modifier.semantics {
            role = Role.Switch
            toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                if (!description.isNullOrBlank()) {
                    Text(description, color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Spacer(Modifier.width(24.dp))
            val pillShape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .background(if (checked) colors.accent else colors.secondaryButtonBg, pillShape)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    if (checked) strings.optionOn else strings.optionOff,
                    color = colors.white,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ActionRow(title: String, description: String?, onClick: () -> Unit) {
    val colors = SeerflixTokens.colors
    SettingsCard(onClick = onClick) {
        Column {
            Text(title, color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (!description.isNullOrBlank()) {
                Text(description, color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** A titled row of option chips; Left/Right moves between options, OK selects. */
@Composable
private fun ChoiceRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val colors = SeerflixTokens.colors
    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 1100.dp)) {
        Text(title, color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.focusGroup()
        ) {
            itemsIndexed(options) { index, label ->
                OptionChip(label = label, selected = index == selectedIndex, onClick = { onSelect(index) })
            }
        }
    }
}

@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(SeerflixTokens.spec.buttonCornerRadiusDp.dp)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .background(
                when {
                    selected -> colors.white
                    focused -> colors.surfaceElevated
                    else -> colors.surface
                },
                shape
            )
            .border(2.dp, if (focused) colors.accent else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp)
    ) {
        Text(
            label,
            color = if (selected) colors.deepBlack else colors.white,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SubtitlePreview(
    fontScale: Float,
    backgroundAlpha: Float,
    textColor: SubtitleTextColor,
    edge: SubtitleEdgeStyle,
    strings: UiStrings
) {
    val shadow = when (edge) {
        SubtitleEdgeStyle.NONE -> null
        SubtitleEdgeStyle.DROP_SHADOW -> Shadow(Color.Black, androidx.compose.ui.geometry.Offset(3f, 3f), 4f)
        SubtitleEdgeStyle.RAISED -> Shadow(Color.Black, androidx.compose.ui.geometry.Offset(-2f, -2f), 2f)
        SubtitleEdgeStyle.OUTLINE -> Shadow(Color.Black, androidx.compose.ui.geometry.Offset(0f, 0f), 6f)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 1100.dp)
            .height(110.dp)
            .background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF2B3A55), Color(0xFF5A3A2E))),
                RoundedCornerShape(10.dp)
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Text(
            strings.settingsSubtitlePreview,
            style = TextStyle(
                color = Color(textColor.argb),
                fontSize = (22f * fontScale).sp,
                fontWeight = FontWeight.Medium,
                shadow = shadow
            ),
            modifier = Modifier
                .padding(bottom = 14.dp)
                .background(Color.Black.copy(alpha = backgroundAlpha), RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/** Text size choices: default, large, extra large. */
private val UI_TEXT_SCALES = listOf(1f, 1.15f, 1.3f)
