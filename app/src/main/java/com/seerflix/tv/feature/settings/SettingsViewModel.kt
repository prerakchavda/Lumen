package com.seerflix.tv.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.BuildConfig
import com.seerflix.tv.core.data.AppUpdateCheckResult
import com.seerflix.tv.core.data.AppUpdateChecker
import com.seerflix.tv.core.data.AppUpdateInstallState
import com.seerflix.tv.core.data.AppUpdateInstaller
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.ServerAccountRepository
import com.seerflix.tv.core.model.AppUpdateInfo
import com.seerflix.tv.core.model.ServerStatus
import com.seerflix.tv.core.diagnostics.DiagnosticsRepository
import com.seerflix.tv.core.diagnostics.LogUploadResult
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.SubtitleEdgeStyle
import com.seerflix.tv.core.model.SubtitlePosition
import com.seerflix.tv.core.model.SubtitleTextColor
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinSocketClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.SocketState
import com.seerflix.tv.core.player.DeviceCapabilityProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@androidx.compose.runtime.Immutable
data class SettingsUiState(
    val profile: UserProfile? = null,
    val matchDeviceCapabilities: Boolean = true,
    val softwareAudioDecoding: Boolean = true,
    val capabilitySummary: String = "",
    val allowRemoteControl: Boolean = true,
    val autoUpdateEnabled: Boolean = false,
    val checkingForUpdate: Boolean = false,
    val updateInfo: AppUpdateInfo? = null,
    val updateUpToDate: Boolean = false,
    val updateCheckFailed: Boolean = false,
    val updateInstallState: AppUpdateInstallState = AppUpdateInstallState.Idle,
    val showUpdateDialog: Boolean = false,
    val socketState: SocketState = SocketState.DISCONNECTED,
    val logUploadInProgress: Boolean = false,
    val logUploadMessage: String? = null,
    val hasPendingCrash: Boolean = false,
    val appVersion: String = BuildConfig.VERSION_NAME,
    /** The home Jellyfin server (for configuring its optional streaming bitrate cap). */
    val homeServer: com.seerflix.tv.core.model.JellyfinServer? = null,
    /** The extra Jellyfin servers merged into the library, with their state for this profile. */
    val servers: List<ServerStatus> = emptyList(),
    /** Server whose "Remove" was pressed once; a second press removes it. */
    val pendingRemoveServerId: String? = null,
    /** Parent PIN prompt shown before server settings open (null = no prompt). */
    val serverPinInput: String? = null,
    val serverPinError: String? = null,
    /** "Reset recommendations" was pressed once; a second press resets. */
    val tasteResetPending: Boolean = false,
    val tasteResetDone: Boolean = false,
    /** The build has a Trakt client id + secret ("Connect Trakt" is offered). */
    val traktAvailable: Boolean = false,
    val traktConnected: Boolean = false,
    /** Sign-in in progress: the code and URL to show. */
    val traktCode: com.seerflix.tv.core.network.TraktDeviceCodeDto? = null,
    val traktMessage: String? = null,
    val liveTvSettings: com.seerflix.tv.core.model.LiveTvSettings = com.seerflix.tv.core.model.LiveTvSettings(),
    val backupBusy: Boolean = false,
    val backupMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val prefs: SessionPreferences,
    private val capabilityProvider: DeviceCapabilityProvider,
    private val diagnostics: DiagnosticsRepository,
    private val socketClient: JellyfinSocketClient,
    private val serverAccounts: ServerAccountRepository,
    private val pinThrottle: com.seerflix.tv.core.data.PinAttemptThrottle,
    private val traktAccount: com.seerflix.tv.core.data.TraktAccount,
    private val appUpdateChecker: AppUpdateChecker,
    private val appUpdateInstaller: AppUpdateInstaller,
    private val backupRepository: com.seerflix.tv.core.data.BackupRepository
) : ViewModel() {

    private var profiles: List<UserProfile> = emptyList()
    private var serverAccessUnlocked = false
    private var pendingServerAction: (() -> Unit)? = null

    private val strings: com.seerflix.tv.core.i18n.UiStrings
        get() = com.seerflix.tv.core.i18n.stringsForLanguage(prefs.cachedUiLanguage)

    /** Unrestricted profiles protected by a PIN: one of their PINs unlocks server settings. */
    private fun guardians(): List<UserProfile> = profiles.filter { it.hasPin && !it.isRestricted }

    /**
     * Server settings show the Seerr API key and can repoint, add or remove servers. The profile
     * picker's "Servers" button asks for a parent PIN; Settings must too, or any unrestricted
     * profile without a PIN (a teenager's) could get there from Home.
     */
    fun requestServerAccess(action: () -> Unit) {
        val active = _uiState.value.profile
        val guardians = guardians()
        if (serverAccessUnlocked || guardians.isEmpty() || guardians.any { it.id == active?.id }) {
            action()
            return
        }
        pendingServerAction = action
        _uiState.update { it.copy(serverPinInput = "", serverPinError = null) }
    }

    private var serverPinJob: kotlinx.coroutines.Job? = null

    fun appendServerPinDigit(digit: String) {
        val current = _uiState.value.serverPinInput ?: return
        if (current.length >= 4 || serverPinJob?.isActive == true) return
        val next = current + digit
        _uiState.update { it.copy(serverPinInput = next, serverPinError = null) }
        if (next.length < 4) return
        // Same app-wide, persisted throttle as the profile picker's parent PIN.
        val candidates = guardians()
        val candidateIds = candidates.map { it.id }
        serverPinJob = viewModelScope.launch {
            val lockedMs = pinThrottle.remainingLockoutMs(candidateIds)
            if (lockedMs > 0L) {
                _uiState.update { it.copy(serverPinInput = "", serverPinError = lockoutMessage(lockedMs)) }
                return@launch
            }
            val matched = candidates.firstOrNull { authRepository.verifyProfilePin(it, next) }
            if (matched == null) {
                val lockoutMs = pinThrottle.recordFailure(candidateIds)
                val error = if (lockoutMs > 0L) lockoutMessage(lockoutMs) else strings.profilePinIncorrect
                _uiState.update { it.copy(serverPinInput = "", serverPinError = error) }
                return@launch
            }
            pinThrottle.recordSuccess(matched.id)
            if (_uiState.value.serverPinInput == null) return@launch // dismissed meanwhile
            serverAccessUnlocked = true
            val action = pendingServerAction
            pendingServerAction = null
            _uiState.update { it.copy(serverPinInput = null, serverPinError = null) }
            action?.invoke()
        }
    }

    fun backspaceServerPin() {
        val current = _uiState.value.serverPinInput ?: return
        if (current.isNotEmpty()) _uiState.update { it.copy(serverPinInput = current.dropLast(1), serverPinError = null) }
    }

    fun clearServerPin() {
        if (_uiState.value.serverPinInput != null) _uiState.update { it.copy(serverPinInput = "", serverPinError = null) }
    }

    fun dismissServerPin() {
        pendingServerAction = null
        _uiState.update { it.copy(serverPinInput = null, serverPinError = null) }
    }

    private fun lockoutMessage(remainingMs: Long): String =
        strings.profilePinLockedOut.format((remainingMs + 999L) / 1000L)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.activeProfileFlow.collect { p ->
                _uiState.update { it.copy(profile = p) }
                refreshTraktState()
            }
        }
        viewModelScope.launch {
            authRepository.profilesFlow.collect { profiles = it }
        }
        viewModelScope.launch {
            prefs.matchDeviceCapabilitiesFlow.collect { v -> _uiState.update { it.copy(matchDeviceCapabilities = v) } }
        }
        viewModelScope.launch {
            prefs.softwareAudioDecodingFlow.collect { v -> _uiState.update { it.copy(softwareAudioDecoding = v) } }
        }
        viewModelScope.launch {
            prefs.serversFlow.collect { list ->
                _uiState.update { it.copy(homeServer = list.firstOrNull { s -> s.isHome }) }
            }
        }
        viewModelScope.launch {
            prefs.liveTvSettingsFlow.collect { v -> _uiState.update { it.copy(liveTvSettings = v) } }
        }
        viewModelScope.launch {
            prefs.allowRemoteControlFlow.collect { v -> _uiState.update { it.copy(allowRemoteControl = v) } }
        }
        viewModelScope.launch {
            prefs.autoUpdateEnabledFlow.collect { v -> _uiState.update { it.copy(autoUpdateEnabled = v) } }
        }
        viewModelScope.launch {
            socketClient.state.collect { v -> _uiState.update { it.copy(socketState = v) } }
        }
        viewModelScope.launch {
            serverAccounts.statusFlow.collect { v -> _uiState.update { it.copy(servers = v) } }
        }
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) { runCatching { capabilityProvider.current().summary() }.getOrDefault("") }
            val crash = withContext(Dispatchers.IO) { diagnostics.pendingCrash() != null }
            _uiState.update { it.copy(capabilitySummary = summary, hasPendingCrash = crash) }
        }
    }

    fun setServerBitrateCap(serverId: String, maxBitrateBps: Long?) {
        viewModelScope.launch { serverAccounts.setBitrateCap(serverId, maxBitrateBps) }
    }

    /** First press arms the removal, the second one (on the same server) does it. */
    fun removeServer(serverId: String) {
        if (_uiState.value.pendingRemoveServerId != serverId) {
            _uiState.update { it.copy(pendingRemoveServerId = serverId) }
            return
        }
        _uiState.update { it.copy(pendingRemoveServerId = null) }
        viewModelScope.launch { serverAccounts.removeServer(serverId) }
    }

    fun setMatchDeviceCapabilities(enabled: Boolean) {
        viewModelScope.launch { prefs.setMatchDeviceCapabilities(enabled) }
    }

    fun setSoftwareAudioDecoding(enabled: Boolean) {
        viewModelScope.launch { prefs.setSoftwareAudioDecoding(enabled) }
    }

    fun setAllowRemoteControl(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAllowRemoteControl(enabled)
            // Reconnect so the server learns the new capabilities (a fresh session without them
            // drops this TV from other apps' "Play on" lists).
            socketClient.stop()
            socketClient.start()
        }
    }

    // ---- Live TV ----

    private fun updateLiveTv(transform: (com.seerflix.tv.core.model.LiveTvSettings) -> com.seerflix.tv.core.model.LiveTvSettings) =
        viewModelScope.launch { prefs.updateLiveTvSettings(transform) }

    fun setCatchupMode(mode: com.seerflix.tv.core.model.CatchupMode) = updateLiveTv { it.copy(catchupMode = mode) }
    fun setCatchupDays(days: Int) = updateLiveTv { it.copy(catchupDays = days.coerceIn(1, 7)) }
    fun setCatchupTemplate(template: String) = updateLiveTv { it.copy(catchupTemplate = template.trim()) }
    fun setStreamStabilizer(enabled: Boolean) = updateLiveTv { it.copy(streamStabilizer = enabled) }

    // ---- Backup & restore ----

    private fun runBackup(action: suspend () -> String) {
        if (_uiState.value.backupBusy) return
        _uiState.update { it.copy(backupBusy = true, backupMessage = null) }
        viewModelScope.launch {
            val message = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                strings.backupFailed.format(e.message ?: e.javaClass.simpleName)
            }
            _uiState.update { it.copy(backupBusy = false, backupMessage = message) }
        }
    }

    private fun restoredMessage(count: Int?): String =
        if (count == null) strings.backupNotFound else strings.backupRestored.format(count)

    fun backupToServer() = runBackup {
        val userId = _uiState.value.profile?.jellyfinUserId ?: error("not signed in")
        backupRepository.backupToServer(userId)
        strings.backupSaved
    }

    fun restoreFromServer() = runBackup {
        val userId = _uiState.value.profile?.jellyfinUserId ?: error("not signed in")
        restoredMessage(backupRepository.restoreFromServer(userId))
    }

    fun exportBackupFile() = runBackup {
        strings.backupSavedFile.format(backupRepository.exportToFile())
    }

    fun importBackupFile(uri: android.net.Uri) = runBackup {
        restoredMessage(backupRepository.importFromUri(uri))
    }

    fun showBackupMessage(message: String) = _uiState.update { it.copy(backupMessage = message) }

    fun setAudioPassthrough(enabled: Boolean) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(audioPassthroughEnabled = enabled)
    }

    fun setStereoDownmix(enabled: Boolean) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(stereoDownmixEnabled = enabled)
    }

    fun setFrameRateMatch(mode: FrameRateMatchMode) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(frameRateMatchMode = mode)
    }

    fun setAutoSkipIntro(enabled: Boolean) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(autoSkipIntro = enabled)
    }

    fun setAutoSkipRecap(enabled: Boolean) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(autoSkipRecap = enabled)
    }

    /** One-field change of the active profile (accessibility and segment settings). */
    private fun updateActiveProfile(transform: (com.seerflix.tv.core.model.UserProfile) -> com.seerflix.tv.core.model.UserProfile) =
        viewModelScope.launch {
            val profile = _uiState.value.profile ?: return@launch
            authRepository.updateProfile(profile.id, transform)
        }

    fun setAutoSkipCommercials(enabled: Boolean) = updateActiveProfile { it.copy(autoSkipCommercials = enabled) }
    fun setPreferAudioDescription(enabled: Boolean) = updateActiveProfile { it.copy(preferAudioDescription = enabled) }
    fun setUiTextScale(scale: Float) = updateActiveProfile { it.copy(uiTextScale = scale) }
    fun setReduceMotion(enabled: Boolean) = updateActiveProfile { it.copy(reduceMotion = enabled) }
    fun setShowLiveScores(enabled: Boolean) = updateActiveProfile { it.copy(showLiveScores = enabled) }
    fun setHighContrastFocus(enabled: Boolean) = updateActiveProfile { it.copy(highContrastFocus = enabled) }

    fun setAutoplayNext(enabled: Boolean) = viewModelScope.launch {
        val profile = _uiState.value.profile ?: return@launch
        authRepository.updateProfile(profile.id) { it.copy(autoplayNextEpisode = enabled) }
    }

    fun setSubtitleSelectionMode(mode: com.seerflix.tv.core.model.SubtitleSelectionMode) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(subtitleSelectionMode = mode)
    }

    fun setBingeLimitEpisodes(limit: Int) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(bingeLimitEpisodes = limit)
    }

    fun setScreensaverTimeoutMinutes(minutes: Int) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(screensaverTimeoutMinutes = minutes)
    }

    fun setCinemaIntrosEnabled(enabled: Boolean) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(cinemaIntrosEnabled = enabled)
    }

    fun setThemeSongsEnabled(enabled: Boolean) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(themeSongsEnabled = enabled)
    }

    fun setPreferredAudioLanguage(lang: String?) = updateActiveProfile {
        it.copy(preferredAudioLang = lang)
    }

    fun setPreferredSubtitleLanguage(lang: String?) = updateActiveProfile {
        it.copy(preferredSubtitleLang = lang)
    }

    fun setAssSubtitleMode(mode: com.seerflix.tv.core.model.AssSubtitleMode) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(assSubtitleMode = mode)
    }

    fun setAutoplayPreviews(enabled: Boolean) = updateActiveProfile {
        it.copy(autoplayPreviews = enabled)
    }

    fun resyncSecondaryServers() = viewModelScope.launch(Dispatchers.IO) {
        serverAccounts.syncLibrary()
    }

    private var traktSignInJob: kotlinx.coroutines.Job? = null

    private fun refreshTraktState() {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            val connected = traktAccount.isConnected(profile.jellyfinUserId)
            _uiState.update { it.copy(traktAvailable = traktAccount.isAvailable, traktConnected = connected) }
        }
    }

    /** Connect (shows a code to enter at trakt.tv/activate), cancel a sign-in, or disconnect. */
    fun onTraktPressed() {
        val profile = _uiState.value.profile ?: return
        val userId = profile.jellyfinUserId
        val state = _uiState.value
        when {
            state.traktCode != null -> {
                traktSignInJob?.cancel()
                _uiState.update { it.copy(traktCode = null, traktMessage = null) }
            }
            state.traktConnected -> viewModelScope.launch {
                traktAccount.disconnect(userId)
                _uiState.update { it.copy(traktConnected = false, traktMessage = null) }
            }
            else -> {
                traktSignInJob?.cancel()
                traktSignInJob = viewModelScope.launch {
                    val s = strings
                    val code = traktAccount.startSignIn().getOrElse { err ->
                        _uiState.update { it.copy(traktMessage = s.settingsTraktFailed.format(err.message ?: s.commonError)) }
                        return@launch
                    }
                    _uiState.update { it.copy(traktCode = code, traktMessage = null) }
                    val result = traktAccount.awaitSignIn(userId, code)
                    _uiState.update {
                        when (result) {
                            com.seerflix.tv.core.data.TraktAccount.SignInResult.Connected ->
                                it.copy(traktCode = null, traktConnected = true, traktMessage = null)
                            com.seerflix.tv.core.data.TraktAccount.SignInResult.Expired ->
                                it.copy(traktCode = null, traktMessage = s.settingsTraktExpired)
                            com.seerflix.tv.core.data.TraktAccount.SignInResult.Denied ->
                                it.copy(traktCode = null, traktMessage = s.settingsTraktDenied)
                            is com.seerflix.tv.core.data.TraktAccount.SignInResult.Failed ->
                                it.copy(traktCode = null, traktMessage = s.settingsTraktFailed.format(result.message))
                        }
                    }
                }
            }
        }
    }

    fun setPersonalizedRowOrder(enabled: Boolean) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(personalizedRowOrder = enabled)
    }

    /** First press asks to confirm; the second forgets ratings, "Not interested" and row history. */
    fun resetRecommendations() {
        val profile = _uiState.value.profile ?: return
        if (!_uiState.value.tasteResetPending) {
            _uiState.update { it.copy(tasteResetPending = true, tasteResetDone = false) }
            return
        }
        viewModelScope.launch {
            prefs.updateTaste(profile.jellyfinUserId) { com.seerflix.tv.core.data.TasteData() }
            _uiState.update { it.copy(tasteResetPending = false, tasteResetDone = true) }
        }
    }

    fun setMergeNextUpIntoContinueWatching(enabled: Boolean) = viewModelScope.launch {
        authRepository.updatePlaybackPreferences(mergeNextUpIntoContinueWatching = enabled)
    }

    // Atomic per-field updates: the cached profile snapshot may lag a just-made change to the
    // other field, which would otherwise be written back over it.
    fun setSubtitleSize(scale: Float) = viewModelScope.launch {
        val profile = _uiState.value.profile ?: return@launch
        authRepository.updateProfile(profile.id) { it.copy(subtitleFontScale = scale) }
    }

    fun setSubtitleBackground(alpha: Float) = viewModelScope.launch {
        val profile = _uiState.value.profile ?: return@launch
        authRepository.updateProfile(profile.id) { it.copy(subtitleBackgroundAlpha = alpha) }
    }

    fun setSubtitleColor(color: SubtitleTextColor) = viewModelScope.launch {
        authRepository.updateSubtitleStyle(textColor = color)
    }

    fun setSubtitleEdge(edge: SubtitleEdgeStyle) = viewModelScope.launch {
        authRepository.updateSubtitleStyle(edgeStyle = edge)
    }

    fun setSubtitlePosition(position: SubtitlePosition) = viewModelScope.launch {
        authRepository.updateSubtitleStyle(position = position)
    }

    fun sendLogs() {
        if (_uiState.value.logUploadInProgress) return
        _uiState.update { it.copy(logUploadInProgress = true, logUploadMessage = null) }
        viewModelScope.launch {
            val result = diagnostics.upload()
            // File read: off the main thread, and not inside update's (re-runnable) lambda.
            val hasPendingCrash = withContext(Dispatchers.IO) { diagnostics.pendingCrash() != null }
            _uiState.update {
                it.copy(
                    logUploadInProgress = false,
                    hasPendingCrash = hasPendingCrash,
                    logUploadMessage = when (result) {
                        is LogUploadResult.Uploaded -> "uploaded:${result.fileName}"
                        LogUploadResult.DisabledOnServer -> "disabled"
                        is LogUploadResult.Failed -> "failed:${result.message}"
                    }
                )
            }
        }
    }

    private var appUpdateJob: Job? = null

    fun setAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAutoUpdateEnabled(enabled)
        }
    }

    fun checkForUpdates() {
        val current = _uiState.value
        if (current.checkingForUpdate) return
        // If we already found an update in this session, re-open the dialog immediately.
        if (current.updateInfo != null) {
            _uiState.update { it.copy(showUpdateDialog = true) }
            return
        }
        _uiState.update {
            it.copy(
                checkingForUpdate = true,
                updateUpToDate = false,
                updateCheckFailed = false
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = appUpdateChecker.checkForUpdateResult()) {
                is AppUpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            checkingForUpdate = false,
                            updateInfo = result.info,
                            updateUpToDate = false,
                            updateCheckFailed = false,
                            showUpdateDialog = true
                        )
                    }
                }
                AppUpdateCheckResult.UpToDate -> {
                    runCatching { appUpdateInstaller.cleanupCachedApks() }
                    _uiState.update {
                        it.copy(
                            checkingForUpdate = false,
                            updateInfo = null,
                            updateUpToDate = true,
                            updateCheckFailed = false
                        )
                    }
                }
                AppUpdateCheckResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            checkingForUpdate = false,
                            updateUpToDate = false,
                            updateCheckFailed = true
                        )
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        val currentState = _uiState.value.updateInstallState
        if (currentState is AppUpdateInstallState.Downloading) {
            appUpdateJob?.cancel()
            appUpdateJob = null
        }
        _uiState.update {
            it.copy(
                showUpdateDialog = false,
                updateInstallState = when (currentState) {
                    is AppUpdateInstallState.Downloading,
                    is AppUpdateInstallState.Failed -> AppUpdateInstallState.Idle
                    else -> currentState
                }
            )
        }
    }

    fun startAppUpdate() {
        val currentState = _uiState.value.updateInstallState
        if (currentState is AppUpdateInstallState.Downloading) return

        val existingPath = when (currentState) {
            is AppUpdateInstallState.ReadyToInstall -> currentState.apkPath
            is AppUpdateInstallState.NeedsInstallPermission -> currentState.apkPath
            else -> null
        }
        if (existingPath != null && File(existingPath).isFile) {
            triggerInstallOrPermission(existingPath)
            return
        }

        val info = _uiState.value.updateInfo ?: return
        appUpdateJob?.cancel()
        _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.Downloading(0L, -1L)) }
        appUpdateJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val apkFile = appUpdateInstaller.downloadApk(info) { bytesRead, totalBytes ->
                    _uiState.update {
                        it.copy(
                            updateInstallState = AppUpdateInstallState.Downloading(
                                bytesRead = bytesRead,
                                totalBytes = totalBytes
                            )
                        )
                    }
                }
                withContext(Dispatchers.Main) {
                    triggerInstallOrPermission(apkFile.absolutePath)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        updateInstallState = AppUpdateInstallState.Failed(
                            e.message?.takeIf { msg -> msg.isNotBlank() } ?: strings.updateDownloadFailed
                        )
                    )
                }
            }
        }
    }

    fun cancelAppUpdate() {
        appUpdateJob?.cancel()
        appUpdateJob = null
        _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.Idle) }
    }

    fun onResumeAppUpdateDialog() {
        val state = _uiState.value.updateInstallState
        if (state is AppUpdateInstallState.NeedsInstallPermission &&
            appUpdateInstaller.canRequestPackageInstalls()
        ) {
            triggerInstallOrPermission(state.apkPath)
        }
    }

    private fun triggerInstallOrPermission(apkPath: String) {
        if (appUpdateInstaller.canRequestPackageInstalls()) {
            if (appUpdateInstaller.launchInstaller(apkPath)) {
                _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.ReadyToInstall(apkPath)) }
            } else {
                _uiState.update {
                    it.copy(updateInstallState = AppUpdateInstallState.Failed(strings.updateInstallerUnavailable))
                }
            }
            return
        }
        if (appUpdateInstaller.openUnknownAppSourcesSettings()) {
            _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.NeedsInstallPermission(apkPath)) }
        } else if (appUpdateInstaller.launchInstaller(apkPath)) {
            _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.ReadyToInstall(apkPath)) }
        } else {
            _uiState.update { it.copy(updateInstallState = AppUpdateInstallState.NeedsInstallPermission(apkPath)) }
        }
    }
}
