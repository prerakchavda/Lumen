package com.seerflix.tv.feature.profiles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.ContentRatingLimit
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.HomeTabId
import com.seerflix.tv.core.model.MS_PER_MINUTE
import com.seerflix.tv.core.model.UiPreset
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.model.WatchTimeRules
import com.seerflix.tv.ui.components.TvTextFieldContainer
import com.seerflix.tv.ui.components.tvFocusScale
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing

@Composable
fun ProfilePickerScreen(
    onProfileSelected: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: ProfilePickerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Back leaves "Manage Profiles" mode first instead of popping (or exiting) the whole screen.
    BackHandler(enabled = state.isManageMode && state.editingProfile == null && state.pinChallengeProfile == null) {
        viewModel.toggleManageMode()
    }
    ProfilePickerContent(
        state = state,
        onOpenSettings = { viewModel.openServers(onOpenSettings) },
        onSelectProfile = { profile -> viewModel.selectProfile(profile, onProfileSelected) },
        onOpenAddProfile = { viewModel.openAddProfile(onProfileSelected) },
        onCloseAuthDialog = viewModel::closeAuthDialog,
        onUpdateUsername = viewModel::updateUsername,
        onUpdatePassword = viewModel::updatePassword,
        onSignInWithPassword = { viewModel.signInWithPassword(onProfileSelected) },
        onToggleAuthMode = { usePassword -> viewModel.toggleAuthMode(usePassword, onProfileSelected) },
        onToggleManageMode = viewModel::toggleManageMode,
        onAppendPinDigit = { d -> viewModel.appendPinDigit(d, onProfileSelected) },
        onBackspacePin = viewModel::backspacePin,
        onClearPinInput = viewModel::clearPinInput,
        onDismissPinChallenge = viewModel::dismissPinChallenge,
        onCloseProfileSettings = viewModel::closeProfileSettings,
        onSaveProfilePreferences = viewModel::saveProfilePreferences,
        onRemoveProfile = viewModel::removeProfile
    )
}

@Composable
fun ProfilePickerContent(
    state: ProfilePickerUiState,
    onOpenSettings: () -> Unit,
    onSelectProfile: (UserProfile) -> Unit,
    onOpenAddProfile: () -> Unit,
    onCloseAuthDialog: () -> Unit,
    onUpdateUsername: (String) -> Unit,
    onUpdatePassword: (String) -> Unit,
    onSignInWithPassword: () -> Unit,
    onToggleAuthMode: (Boolean) -> Unit,
    onToggleManageMode: () -> Unit = {},
    onAppendPinDigit: (String) -> Unit = {},
    onBackspacePin: () -> Unit = {},
    onClearPinInput: () -> Unit = {},
    onDismissPinChallenge: () -> Unit = {},
    onCloseProfileSettings: () -> Unit = {},
    onSaveProfilePreferences: (UserProfile, String, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onRemoveProfile: (String) -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val firstTileFocusRequester = remember { FocusRequester() }
    LaunchedEffect(
        state.profiles.size,
        state.showAuthDialog,
        state.pinChallengeProfile == null,
        state.editingProfile == null
    ) {
        if (!state.showAuthDialog && state.pinChallengeProfile == null && state.editingProfile == null) {
            // The tile may not be attached on the very first frame (it was landing on "Servers"
            // instead); retry for a few frames until the request sticks.
            repeat(5) {
                androidx.compose.runtime.withFrameNanos { }
                if (runCatching {
                        firstTileFocusRequester.requestFocus(FocusDirection.Enter)
                    }.getOrDefault(false)
                ) {
                    return@LaunchedEffect
                }
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Top-right Manage Profiles & Server Settings buttons
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(32.dp)
        ) {
            if (state.profiles.isNotEmpty()) {
                TopCornerButton(
                    icon = if (state.isManageMode) Icons.Filled.Check else Icons.Filled.Edit,
                    label = if (state.isManageMode) strings.profileDone else strings.profileManage,
                    active = state.isManageMode,
                    onClick = onToggleManageMode
                )
            }
            TopCornerButton(
                icon = Icons.Filled.Settings,
                label = strings.homeServers,
                active = false,
                onClick = onOpenSettings
            )
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (state.isManageMode) strings.profileManage else strings.profileWhoIsWatching,
                color = colors.white,
                fontSize = 38.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (state.isManageMode) strings.profileManageHint else strings.profileSelectHint,
                color = colors.textSecondary,
                fontSize = 15.sp
            )

            Spacer(Modifier.height(32.dp))

            // Scrollable so households with many profiles don't push tiles (and "Add Profile")
            // off-screen where D-pad focus can reach them but the user can't see them. The inner
            // padding leaves room for the 1.08x focus scale so edge tiles aren't clipped.
            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                // Top: a line under one name (time left today) mustn't shift that tile up.
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 48.dp, vertical = 12.dp)
            ) {
                state.profiles.forEachIndexed { idx, profile ->
                    NetflixAvatarTile(
                        profile = profile,
                        isManageMode = state.isManageMode,
                        onClick = { onSelectProfile(profile) },
                        modifier = if (idx == 0) Modifier.focusRequester(firstTileFocusRequester) else Modifier
                    )
                }

                AddProfileTile(
                    onClick = onOpenAddProfile,
                    modifier = if (state.profiles.isEmpty()) {
                        Modifier.focusRequester(
                            firstTileFocusRequester
                        )
                    } else {
                        Modifier
                    }
                )
            }
        }
    }

    state.pinChallengeProfile?.let { profile ->
        PinEntryDialog(
            profileName = if (state.pinChallengeGuardian) AppStrings.current.profileParentPinName else profile.name,
            pinInput = state.pinEntryInput,
            errorMessage = state.pinError,
            onDigit = onAppendPinDigit,
            onBackspace = onBackspacePin,
            onClear = onClearPinInput,
            onDismiss = onDismissPinChallenge
        )
    }

    state.editingProfile?.let { profile ->
        // Kids Mode and rating limits only hold when another, unrestricted profile has a PIN.
        val parentPinExists = state.profiles.any { it.id != profile.id && it.hasPin && !it.needsGuardianToEdit }
        androidx.compose.runtime.CompositionLocalProvider(LocalParentPinExists provides parentPinExists) {
            ProfileSettingsDialog(
                profile = profile,
                onSave = onSaveProfilePreferences,
                onRemove = { onRemoveProfile(profile.id) },
                onDismiss = onCloseProfileSettings
            )
        }
    }

    if (state.showAuthDialog) {
        val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
        val authFocusRequester = remember { FocusRequester() }
        Dialog(onDismissRequest = onCloseAuthDialog) {
            // Requested from inside the dialog's own composition so the target exists in the
            // dialog window when focus is requested.
            LaunchedEffect(state.usePasswordMode) {
                runCatching { authFocusRequester.requestFocus() }
            }
            Column(
                modifier = Modifier
                    .width(480.dp)
                    .clip(dialogShape)
                    .background(colors.dialogSurface)
                    .border(1.dp, colors.badgeBorder, dialogShape)
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = if (state.usePasswordMode) strings.profileSignInPassword else strings.profileQuickConnect,
                    color = colors.white,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )

                if (!state.usePasswordMode) {
                    Text(
                        text = strings.profileQuickConnectHint,
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )

                    if (state.quickConnectCode != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.accent, RoundedCornerShape(8.dp))
                                .padding(horizontal = 32.dp, vertical = 18.dp)
                        ) {
                            Text(
                                text = state.quickConnectCode!!,
                                color = colors.white,
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 8.sp
                            )
                        }
                        Text(
                            text = strings.profileWaitingApproval,
                            color = colors.matchGreen,
                            fontSize = 13.sp
                        )
                    } else if (state.isAuthenticating) {
                        CircularProgressIndicator(color = colors.accent)
                    }
                } else {
                    if (state.publicUsers.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = strings.profileDetectedAccounts,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                state.publicUsers.take(4).forEach { user ->
                                    PrefChip(
                                        label = user,
                                        selected = state.username.equals(user, ignoreCase = true),
                                        onClick = { onUpdateUsername(user) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    TvTextFieldContainer(
                        modifier = Modifier.fillMaxWidth(),
                        focusRingColor = colors.accent
                    ) { fieldModifier ->
                        OutlinedTextField(
                            value = state.username,
                            onValueChange = onUpdateUsername,
                            label = { Text(strings.profileUsername) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.white,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.badgeBorder
                            ),
                            modifier = fieldModifier.fillMaxWidth()
                        )
                    }
                    TvTextFieldContainer(
                        modifier = Modifier.fillMaxWidth(),
                        focusRingColor = colors.accent
                    ) { fieldModifier ->
                        OutlinedTextField(
                            value = state.password,
                            onValueChange = onUpdatePassword,
                            label = { Text(strings.profilePassword) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            // Password keyboard (no suggestions) and "Done" submits straight from the IME.
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { onSignInWithPassword() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.white,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.badgeBorder
                            ),
                            modifier = fieldModifier.fillMaxWidth()
                        )
                    }
                    DialogButton(
                        text = if (state.isAuthenticating) strings.profileSigningIn else strings.profileSignIn,
                        isPrimary = true,
                        onClick = onSignInWithPassword,
                        modifier = Modifier.fillMaxWidth().focusRequester(authFocusRequester)
                    )
                }

                state.errorMessage?.let { err ->
                    Text(text = err, color = colors.accent, fontSize = 13.sp)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DialogButton(
                        text = if (state.usePasswordMode) {
                            strings.profileUseQuickConnect
                        } else {
                            strings.profileUsePassword
                        },
                        isPrimary = false,
                        onClick = { onToggleAuthMode(!state.usePasswordMode) },
                        modifier = Modifier
                            .weight(1f)
                            .then(if (!state.usePasswordMode) Modifier.focusRequester(authFocusRequester) else Modifier)
                    )
                    DialogButton(
                        text = AppStrings.current.actionCancel,
                        isPrimary = false,
                        onClick = onCloseAuthDialog,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TopCornerButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    active -> colors.white
                    focused -> colors.surfaceElevated
                    else -> colors.surface
                }
            )
            .then(if (focused) Modifier.border(2.dp, colors.accent, RoundedCornerShape(6.dp)) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (active) colors.deepBlack else colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            color = if (active) colors.deepBlack else colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun PinEntryDialog(
    profileName: String,
    pinInput: String,
    errorMessage: String?,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        PinEntryCard(
            profileName = profileName,
            pinInput = pinInput,
            errorMessage = errorMessage,
            onDigit = onDigit,
            onBackspace = onBackspace,
            onClear = onClear,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun PinEntryCard(
    profileName: String,
    pinInput: String,
    errorMessage: String?,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val firstKeyFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstKeyFocusRequester.requestFocus() }
    }
    Column(
        modifier = Modifier
            .width(380.dp)
            .clip(dialogShape)
            .background(colors.dialogSurface)
            .border(1.dp, colors.badgeBorder, dialogShape)
            // Accept the remote's number keys (and Del) directly, not just the on-screen keypad.
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val digit = when (event.key) {
                    Key.Zero, Key.NumPad0 -> "0"
                    Key.One, Key.NumPad1 -> "1"
                    Key.Two, Key.NumPad2 -> "2"
                    Key.Three, Key.NumPad3 -> "3"
                    Key.Four, Key.NumPad4 -> "4"
                    Key.Five, Key.NumPad5 -> "5"
                    Key.Six, Key.NumPad6 -> "6"
                    Key.Seven, Key.NumPad7 -> "7"
                    Key.Eight, Key.NumPad8 -> "8"
                    Key.Nine, Key.NumPad9 -> "9"
                    else -> null
                }
                when {
                    digit != null -> {
                        onDigit(digit)
                        true
                    }
                    event.key == Key.Backspace -> {
                        onBackspace()
                        true
                    }
                    else -> false
                }
            }
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.accent, modifier = Modifier.size(28.dp))
        Text(
            strings.profileEnterPin.format(profileName),
            color = colors.white,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { idx ->
                val filled = idx < pinInput.length
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceElevated)
                        .border(
                            1.5.dp,
                            if (filled) colors.white else colors.badgeBorder,
                            RoundedCornerShape(8.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (filled) "●" else "",
                        color = colors.white,
                        fontSize = 22.sp
                    )
                }
            }
        }

        errorMessage?.let {
            Text(it, color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        // D-pad friendly numeric keypad
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("CLR", "0", "⌫")
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowKeys ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowKeys.forEach { key ->
                        DialogButton(
                            text = key,
                            isPrimary = false,
                            onClick = {
                                when (key) {
                                    "CLR" -> onClear()
                                    "⌫" -> onBackspace()
                                    else -> onDigit(key)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .then(if (key == "1") Modifier.focusRequester(firstKeyFocusRequester) else Modifier)
                        )
                    }
                }
            }
        }

        DialogButton(
            text = AppStrings.current.actionCancel,
            isPrimary = false,
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Whether a parent's PIN protects the limits of the profile being edited. */
private val LocalParentPinExists = androidx.compose.runtime.compositionLocalOf { true }

@Composable
private fun ProfileSettingsDialog(
    profile: UserProfile,
    /** Updated profile, new PIN, clear PIN, reset today's watch time. */
    onSave: (UserProfile, String, Boolean, Boolean) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val saveFocusRequester = remember { FocusRequester() }

    var activeSection by remember(profile.id) { mutableStateOf(0) } // 0=Appearance, 1=Theater, 2=Kids&PIN

    var selectedPreset by remember(profile.id) { mutableStateOf(profile.uiPreset) }
    var uiLanguage by remember(profile.id) { mutableStateOf(profile.uiLanguage) }
    var metadataLanguage by remember(profile.id) { mutableStateOf(profile.metadataLanguage) }
    var defaultStartupTab by remember(profile.id) { mutableStateOf(profile.defaultStartupTab) }

    var autoplayNext by remember(profile.id) { mutableStateOf(profile.autoplayNextEpisode) }
    var autoplayPreviews by remember(profile.id) { mutableStateOf(profile.autoplayPreviews) }
    var autoSkipIntro by remember(profile.id) { mutableStateOf(profile.autoSkipIntro) }
    var autoSkipRecap by remember(profile.id) { mutableStateOf(profile.autoSkipRecap) }
    var frameRateMatchMode by remember(profile.id) { mutableStateOf(profile.frameRateMatchMode) }
    var audioPassthrough by remember(profile.id) { mutableStateOf(profile.audioPassthroughEnabled) }
    var stereoDownmix by remember(profile.id) { mutableStateOf(profile.stereoDownmixEnabled) }
    var assSubtitleMode by remember(profile.id) { mutableStateOf(profile.assSubtitleMode) }
    var audioLang by remember(profile.id) { mutableStateOf(profile.preferredAudioLang) }
    var subLang by remember(profile.id) { mutableStateOf(profile.preferredSubtitleLang) }
    var subtitleSelectionMode by remember(profile.id) { mutableStateOf(profile.subtitleSelectionMode) }

    var kidsMode by remember(profile.id) { mutableStateOf(profile.kidsMode) }
    var maxContentRating by remember(profile.id) { mutableStateOf(profile.maxContentRating) }
    var allowKidsRequests by remember(profile.id) { mutableStateOf(profile.allowKidsRequests) }
    var dailyWatchLimit by remember(profile.id) { mutableStateOf(profile.dailyWatchLimitMinutes) }
    var bedtimeHour by remember(profile.id) { mutableStateOf(profile.bedtimeHour) }
    var resetWatchToday by remember(profile.id) { mutableStateOf(false) }
    var pinCode by remember(profile.id) { mutableStateOf("") }
    var clearPin by remember(profile.id) { mutableStateOf(false) }
    var pinValidationError by remember(profile.id) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(profile.id) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        // Requested from inside the dialog's own composition so the Save button exists in the
        // dialog window when focus is requested.
        LaunchedEffect(Unit) {
            runCatching { saveFocusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(620.dp)
                .clip(dialogShape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogShape)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.profileSettingsTitle.format(profile.name),
                color = colors.white,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            // Section tabs
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    strings.profileTabAppearance,
                    strings.profileTabTheater,
                    strings.profileTabKids
                ).forEachIndexed { idx, title ->
                    PrefChip(
                        label = title,
                        selected = activeSection == idx,
                        onClick = { activeSection = idx },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when (activeSection) {
                0 -> {
                    Text(
                        strings.profileUiPreset,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UiPreset.entries.forEach { preset ->
                            PrefChip(
                                label = preset.displayName,
                                selected = selectedPreset == preset,
                                onClick = { selectedPreset = preset },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = selectedPreset.localizedSubtitle(strings),
                        color = colors.textMuted,
                        fontSize = 11.sp
                    )

                    Text(
                        strings.profileAppLanguage,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.seerflix.tv.core.i18n.SupportedLanguages.forEach { (code, label) ->
                            PrefChip(
                                label = label,
                                selected = uiLanguage == code,
                                onClick = { uiLanguage = code },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        strings.profileMetadataLanguage,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.seerflix.tv.core.i18n.SupportedLanguages.forEach { (code, label) ->
                            PrefChip(
                                label = label,
                                selected = metadataLanguage == code,
                                onClick = { metadataLanguage = code },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        strings.customizeStartupTab,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val tabList = com.seerflix.tv.core.model.HomeTabId.entries
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tabList.take(4).forEach { tab ->
                            PrefChip(
                                label = tab.localized(strings),
                                selected = defaultStartupTab == tab,
                                onClick = { defaultStartupTab = tab },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tabList.drop(4).forEach { tab ->
                            PrefChip(
                                label = tab.localized(strings),
                                selected = defaultStartupTab == tab,
                                onClick = { defaultStartupTab = tab },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                1 -> {
                    PreferenceSwitchRow(
                        label = strings.settingsAutoplayNextTitle,
                        checked = autoplayNext,
                        onToggle = { autoplayNext = !autoplayNext }
                    )
                    PreferenceSwitchRow(
                        label = strings.profileAutoplayPreviews,
                        checked = autoplayPreviews,
                        onToggle = { autoplayPreviews = !autoplayPreviews }
                    )
                    PreferenceSwitchRow(
                        label = strings.settingsAutoSkipIntroTitle,
                        checked = autoSkipIntro,
                        onToggle = { autoSkipIntro = !autoSkipIntro }
                    )
                    PreferenceSwitchRow(
                        label = strings.settingsAutoSkipRecapTitle,
                        checked = autoSkipRecap,
                        onToggle = { autoSkipRecap = !autoSkipRecap }
                    )
                    PreferenceSwitchRow(
                        label = strings.profilePassthrough,
                        checked = audioPassthrough,
                        onToggle = { audioPassthrough = !audioPassthrough }
                    )
                    PreferenceSwitchRow(
                        label = strings.profileDownmix,
                        checked = stereoDownmix,
                        onToggle = { stereoDownmix = !stereoDownmix }
                    )

                    Text(
                        strings.profileAssSubtitles,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.seerflix.tv.core.model.AssSubtitleMode.entries.forEach { mode ->
                            PrefChip(
                                label = mode.localized(strings),
                                selected = assSubtitleMode == mode,
                                onClick = { assSubtitleMode = mode },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        strings.settingsFrameRateTitle,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.seerflix.tv.core.model.FrameRateMatchMode.entries.forEach { mode ->
                            PrefChip(
                                label = mode.localized(strings),
                                selected = frameRateMatchMode == mode,
                                onClick = { frameRateMatchMode = mode },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        strings.profilePreferredLanguage,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            null to strings.commonDefault,
                            "eng" to "Eng",
                            "spa" to "Spa",
                            "fra" to "Fra",
                            "deu" to "Deu",
                            "jpn" to "Jpn"
                        ).forEach { (code, label) ->
                            PrefChip(
                                label = strings.profileAudioChip.format(label),
                                selected = audioLang == code,
                                onClick = { audioLang = code },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            null to strings.commonDefault,
                            "off" to strings.optionOff,
                            "eng" to "Eng",
                            "spa" to "Spa",
                            "fra" to "Fra",
                            "deu" to "Deu",
                            "jpn" to "Jpn"
                        ).forEach { (code, label) ->
                            PrefChip(
                                label = strings.profileSubtitleChip.format(label),
                                selected = subLang == code,
                                onClick = { subLang = code },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        strings.settingsSubtitleModeTitle,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.seerflix.tv.core.model.SubtitleSelectionMode.entries.forEach { mode ->
                            PrefChip(
                                label = mode.localized(strings),
                                selected = subtitleSelectionMode == mode,
                                onClick = { subtitleSelectionMode = mode },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                2 -> {
                    PreferenceSwitchRow(
                        label = strings.profileKidsMode,
                        checked = kidsMode,
                        onToggle = {
                            kidsMode = !kidsMode
                            if (kidsMode && maxContentRating == com.seerflix.tv.core.model.ContentRatingLimit.ALL) {
                                maxContentRating = com.seerflix.tv.core.model.ContentRatingLimit.PG
                            }
                        }
                    )
                    if (kidsMode && !LocalParentPinExists.current) {
                        Text(
                            text = strings.profileNoParentPinWarning,
                            color = colors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (kidsMode) {
                        PreferenceSwitchRow(
                            label = strings.profileAllowKidsRequests,
                            checked = allowKidsRequests,
                            onToggle = { allowKidsRequests = !allowKidsRequests }
                        )
                    }

                    Text(
                        strings.profileMaxRating,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.seerflix.tv.core.model.ContentRatingLimit.entries.forEach { limit ->
                            PrefChip(
                                label = limit.localized(strings),
                                selected = maxContentRating == limit,
                                onClick = { maxContentRating = limit },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Text(
                        strings.profileWatchTimeSection,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(strings.profileDailyLimit, color = colors.textMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatchTimeRules.LIMIT_CHOICES_MINUTES.forEach { minutes ->
                            PrefChip(
                                label = if (minutes == 0) {
                                    strings.optionOff
                                } else {
                                    WatchTimeRules.formatDuration(
                                        minutes.toLong(),
                                        strings
                                    )
                                },
                                selected = dailyWatchLimit == minutes,
                                onClick = { dailyWatchLimit = minutes },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        strings.profileBedtime.format(WatchTimeRules.formatHour(WatchTimeRules.BEDTIME_END_HOUR)),
                        color = colors.textMuted,
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatchTimeRules.BEDTIME_CHOICES.forEach { hour ->
                            PrefChip(
                                label = if (hour < 0) strings.optionOff else WatchTimeRules.formatHour(hour),
                                selected = bedtimeHour == hour,
                                onClick = { bedtimeHour = hour },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    val usedTodayMinutes = remember(profile) {
                        WatchTimeRules.usedTodayMs(profile, java.time.LocalDateTime.now()) / MS_PER_MINUTE
                    }
                    if (dailyWatchLimit > 0 || usedTodayMinutes > 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.profileWatchedToday.format(
                                    WatchTimeRules.formatDuration(
                                        if (resetWatchToday) 0L else usedTodayMinutes,
                                        strings
                                    )
                                ),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (usedTodayMinutes > 0 && !resetWatchToday) {
                                DialogButton(
                                    text = strings.profileResetWatchToday,
                                    isPrimary = false,
                                    onClick = {
                                        resetWatchToday = true
                                        runCatching { saveFocusRequester.requestFocus() }
                                    },
                                    modifier = Modifier.width(200.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = if (profile.hasPin && !clearPin) strings.profilePinLocked else strings.profileSetPin,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvTextFieldContainer(
                            modifier = Modifier.weight(1f),
                            focusRingColor = colors.accent
                        ) { fieldModifier ->
                            OutlinedTextField(
                                value = pinCode,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(4)
                                    pinCode = digits
                                    pinValidationError = null
                                    if (digits.isNotEmpty()) clearPin = false
                                },
                                placeholder = {
                                    Text(
                                        if (profile.hasPin &&
                                            !clearPin
                                        ) {
                                            strings.profilePinNewPlaceholder
                                        } else {
                                            strings.profilePinPlaceholder
                                        }
                                    )
                                },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = colors.white,
                                    unfocusedTextColor = colors.textPrimary,
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.badgeBorder
                                ),
                                modifier = fieldModifier.fillMaxWidth()
                            )
                        }
                        if (profile.hasPin && !clearPin) {
                            DialogButton(
                                text = strings.profileRemovePin,
                                isPrimary = false,
                                onClick = {
                                    clearPin = true
                                    pinCode = ""
                                    pinValidationError = null
                                    // This button disappears once clicked; move focus to Save
                                    // instead of leaving the remote with nothing focused.
                                    runCatching { saveFocusRequester.requestFocus() }
                                },
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }
                    pinValidationError?.let { err ->
                        Text(err, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton(
                    text = strings.commonSave,
                    isPrimary = true,
                    onClick = {
                        // Previously a 1–3 digit PIN was silently ignored on save, leaving the
                        // profile unlocked while the user believed it was protected.
                        if (pinCode.isNotEmpty() && pinCode.length != 4) {
                            pinValidationError = strings.profilePinInvalid
                            activeSection = 2
                            return@DialogButton
                        }
                        val trackPrefsChanged = audioLang != profile.preferredAudioLang ||
                            subLang != profile.preferredSubtitleLang ||
                            subtitleSelectionMode != profile.subtitleSelectionMode
                        val updated = profile.copy(
                            autoplayNextEpisode = autoplayNext,
                            autoplayPreviews = autoplayPreviews,
                            autoSkipIntro = autoSkipIntro,
                            autoSkipRecap = autoSkipRecap,
                            frameRateMatchMode = frameRateMatchMode,
                            audioPassthroughEnabled = audioPassthrough,
                            stereoDownmixEnabled = stereoDownmix,
                            assSubtitleMode = assSubtitleMode,
                            preferredAudioLang = audioLang,
                            preferredSubtitleLang = subLang,
                            subtitleSelectionMode = subtitleSelectionMode,
                            hasLocalTrackPreferenceOverride = profile.hasLocalTrackPreferenceOverride ||
                                trackPrefsChanged,
                            uiPreset = selectedPreset,
                            uiLanguage = uiLanguage,
                            metadataLanguage = metadataLanguage,
                            defaultStartupTab = defaultStartupTab,
                            kidsMode = kidsMode,
                            maxContentRating = maxContentRating,
                            allowKidsRequests = allowKidsRequests,
                            dailyWatchLimitMinutes = dailyWatchLimit,
                            bedtimeHour = bedtimeHour
                        )
                        onSave(updated, pinCode, clearPin, resetWatchToday)
                    },
                    modifier = Modifier.weight(1f).focusRequester(saveFocusRequester)
                )
                // Two-step delete: one stray OK press shouldn't wipe a profile and its My List.
                DialogButton(
                    text = if (confirmDelete) strings.profileConfirmDelete else strings.profileDelete,
                    isPrimary = false,
                    onClick = {
                        if (confirmDelete) onRemove() else confirmDelete = true
                    },
                    modifier = Modifier.weight(1f)
                )
                DialogButton(
                    text = AppStrings.current.actionCancel,
                    isPrimary = false,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                role = androidx.compose.ui.semantics.Role.Switch
                toggleableState = if (checked) {
                    androidx.compose.ui.state.ToggleableState.On
                } else {
                    androidx.compose.ui.state.ToggleableState.Off
                }
            }
            .clip(RoundedCornerShape(6.dp))
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .then(
                if (focused) {
                    Modifier.border(
                        focusRing(2.dp),
                        colors.focusBorder,
                        RoundedCornerShape(6.dp)
                    )
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, color = colors.white, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedThumbColor = colors.white, checkedTrackColor = colors.accent)
        )
    }
}

@Composable
private fun PrefChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    selected -> colors.white
                    focused -> colors.surfaceElevated
                    else -> colors.surface
                }
            )
            .then(if (focused) Modifier.border(2.dp, colors.accent, RoundedCornerShape(6.dp)) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) colors.deepBlack else colors.white,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun NetflixAvatarTile(
    profile: UserProfile,
    isManageMode: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    var focused by remember { mutableStateOf(false) }
    val shape = remember { RoundedCornerShape(8.dp) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .tvFocusScale(
                focusedScale = 1.08f,
                reduceMotion = reduceMotion,
                onFocusStateChanged = { focused = it }
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(shape)
                .background(Color(profile.avatarColorHex))
                .then(
                    if (focused) {
                        Modifier.border(focusRing(3.dp), colors.focusBorder, shape)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!profile.avatarUrl.isNullOrBlank()) {
                com.seerflix.tv.ui.components.SizedAsyncImage(
                    url = profile.avatarUrl,
                    contentDescription = profile.name,
                    width = 132.dp,
                    height = 132.dp,
                    maxRequestWidthPx = 240,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = profile.name.take(1).uppercase(),
                    color = colors.white,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Black
                )
            }

            if (isManageMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.deepBlack.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(colors.background.copy(alpha = 0.96f))
                            .border(1.5.dp, colors.white.copy(alpha = 0.9f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = AppStrings.current.profileEdit,
                            tint = colors.white,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            } else if (profile.hasPin) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(colors.background.copy(alpha = 0.8f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = AppStrings.current.profilePinProtected,
                        tint = colors.white,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = profile.name,
            color = if (focused) colors.white else colors.textSecondary,
            fontSize = 16.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal
        )
        // Watch-time limits: what's left today, or that it's bedtime / time's up.
        if (!isManageMode && WatchTimeRules.hasRules(profile)) {
            val strings = AppStrings.current
            // Refreshed every minute so "45 min left" turns into "Bedtime" on time.
            val minuteTick by androidx.compose.runtime.produceState(System.currentTimeMillis() / MS_PER_MINUTE) {
                while (true) {
                    kotlinx.coroutines.delay(MS_PER_MINUTE - System.currentTimeMillis() % MS_PER_MINUTE)
                    value = System.currentTimeMillis() / MS_PER_MINUTE
                }
            }
            val note = remember(profile, minuteTick, strings) {
                val now = java.time.LocalDateTime.now()
                when (WatchTimeRules.block(profile, now)) {
                    WatchTimeRules.Block.BEDTIME -> strings.profileBedtimeNow
                    WatchTimeRules.Block.DAILY_LIMIT -> strings.profileTimeUpToday
                    null -> WatchTimeRules.minutesLeftToday(profile, now)?.let { left ->
                        strings.watchTimeLeftToday.format(WatchTimeRules.formatDuration(left, strings))
                    }
                }
            }
            note?.let {
                Spacer(Modifier.height(2.dp))
                Text(text = it, color = colors.textMuted, fontSize = 11.sp)
            }
        }
        if (isManageMode) {
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(Color(profile.uiPreset.accentHex).copy(alpha = 0.22f))
                    .border(1.dp, Color(profile.uiPreset.accentHex).copy(alpha = 0.6f), shape)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = profile.uiPreset.shortLabel,
                    color = colors.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun AddProfileTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    var focused by remember { mutableStateOf(false) }
    val shape = remember { RoundedCornerShape(8.dp) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .tvFocusScale(
                focusedScale = 1.08f,
                reduceMotion = reduceMotion,
                onFocusStateChanged = { focused = it }
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(shape)
                .background(if (focused) colors.surfaceElevated else colors.surface)
                .then(
                    if (focused) {
                        Modifier.border(focusRing(3.dp), colors.focusBorder, shape)
                    } else {
                        Modifier.border(1.dp, colors.badgeBorder, shape)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = AppStrings.current.profileAdd,
                tint = colors.textSecondary,
                modifier = Modifier.size(52.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = AppStrings.current.profileAdd,
            color = if (focused) colors.white else colors.textSecondary,
            fontSize = 16.sp
        )
    }
}

@Composable
private fun DialogButton(
    text: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    isPrimary -> colors.accent
                    focused -> colors.surfaceElevated
                    else -> colors.surface
                }
            )
            .then(
                if (focused) {
                    Modifier.border(
                        focusRing(2.dp),
                        colors.focusBorder,
                        RoundedCornerShape(6.dp)
                    )
                } else {
                    Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = colors.white, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

private fun UiPreset.localizedSubtitle(s: UiStrings): String = when (this) {
    UiPreset.NETFLIX -> s.presetNetflixDesc
    UiPreset.APPLE_TV -> s.presetAppleTvDesc
    UiPreset.DISNEY_PLUS -> s.presetDisneyDesc
}

private fun HomeTabId.localized(s: UiStrings): String = when (this) {
    HomeTabId.HOME -> s.navHome
    HomeTabId.SHOWS -> s.navShows
    HomeTabId.MOVIES -> s.navMovies
    HomeTabId.COLLECTIONS -> s.navCollections
    HomeTabId.LIVE_TV -> s.navLiveTv
    HomeTabId.NEW_AND_POPULAR -> s.navNewAndPopular
    HomeTabId.MY_LIST -> s.navMyList
}

private fun AssSubtitleMode.localized(s: UiStrings): String = when (this) {
    AssSubtitleMode.STYLED -> s.assStyled
    AssSubtitleMode.BURN_IN -> s.assBurnIn
    AssSubtitleMode.PLAIN -> s.assPlain
}

private fun FrameRateMatchMode.localized(s: UiStrings): String = when (this) {
    FrameRateMatchMode.OFF -> s.optionOff
    FrameRateMatchMode.SEAMLESS_ONLY -> s.frameRateSeamless
    FrameRateMatchMode.ALWAYS -> s.frameRateAlways
}

private fun ContentRatingLimit.localized(s: UiStrings): String = when (this) {
    ContentRatingLimit.ALL -> s.ratingAll
    ContentRatingLimit.PG_13 -> s.ratingTeen
    ContentRatingLimit.PG -> s.ratingFamily
    ContentRatingLimit.G -> s.ratingKids
}

private fun com.seerflix.tv.core.model.SubtitleSelectionMode.localized(s: UiStrings): String = when (this) {
    com.seerflix.tv.core.model.SubtitleSelectionMode.DEFAULT -> s.subtitleModeDefault
    com.seerflix.tv.core.model.SubtitleSelectionMode.SMART -> s.subtitleModeSmart
    com.seerflix.tv.core.model.SubtitleSelectionMode.ONLY_FORCED -> s.subtitleModeOnlyForced
    com.seerflix.tv.core.model.SubtitleSelectionMode.ALWAYS -> s.subtitleModeAlways
    com.seerflix.tv.core.model.SubtitleSelectionMode.NONE -> s.subtitleModeNone
}
