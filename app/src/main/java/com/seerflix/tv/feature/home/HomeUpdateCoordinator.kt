package com.seerflix.tv.feature.home

import com.seerflix.tv.core.data.AppUpdateChecker
import com.seerflix.tv.core.data.AppUpdateInstallState
import com.seerflix.tv.core.data.AppUpdateInstaller
import com.seerflix.tv.core.data.runCatchingCancellable
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.AppUpdateInfo
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Coordinates update checks, download lifecycle, and installer prompts within Home's scope. */
internal class HomeUpdateCoordinator(
    private val scope: CoroutineScope,
    private val uiStateFlow: MutableStateFlow<HomeUiState>,
    private val prefs: SessionPreferences,
    private val appUpdateChecker: AppUpdateChecker,
    private val appUpdateInstaller: AppUpdateInstaller,
    private val screenVisible: () -> Boolean
) {
    private val strings get() = stringsForLanguage(prefs.cachedUiLanguage)
    private val isScreenVisible get() = screenVisible()
    private var appUpdateJob: Job? = null

    /** Version we already auto-triggered during this session so dismissing "Later" won't re-nag. */
    private var autoUpdateTriggeredForVersion: String? = null

    /** True when an auto-update APK finished downloading while Home was hidden; prompt on return. */
    private var pendingAutoUpdateReady = false

    fun start() {
        scope.launch {
            prefs.autoUpdateEnabledFlow.collect { enabled ->
                uiStateFlow.update { it.copy(autoUpdateEnabled = enabled) }
            }
        }
        scope.launch(Dispatchers.IO) {
            // Defer update network check until Home has settled so it doesn't compete with launch.
            delay(4_500L)
            val upd = runCatchingCancellable { appUpdateChecker.checkForUpdate() }.getOrNull()
            if (upd != null) {
                uiStateFlow.update { it.copy(updateInfo = upd) }
                val autoEnabled = runCatchingCancellable { prefs.autoUpdateEnabledFlow.first() }.getOrDefault(false)
                if (autoEnabled && !upd.downloadUrl.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        maybeTriggerAutoUpdate(upd)
                    }
                }
            } else {
                // Up to date (e.g. right after installing an update): reclaim cached APK space.
                runCatchingCancellable { appUpdateInstaller.cleanupCachedApks() }
            }
        }
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        scope.launch {
            prefs.setAutoUpdateEnabled(enabled)
        }
    }

    private fun maybeTriggerAutoUpdate(upd: AppUpdateInfo) {
        if (autoUpdateTriggeredForVersion == upd.latestVersion) return
        if (uiStateFlow.value.profile?.isRestricted == true) return
        autoUpdateTriggeredForVersion = upd.latestVersion
        if (isScreenVisible) {
            uiStateFlow.update { it.copy(showUpdateDialog = true) }
            startAppUpdate(silentBackground = false)
        } else {
            // User already navigated away (e.g. straight into a video): silently pre-download
            // the APK so it's ready to install the moment they return to Home.
            startAppUpdate(silentBackground = true)
        }
    }

    fun openUpdateDialog() {
        pendingAutoUpdateReady = false
        uiStateFlow.update { it.copy(showUpdateDialog = true) }
    }

    fun dismissUpdateDialog() {
        pendingAutoUpdateReady = false
        val currentState = uiStateFlow.value.updateInstallState
        if (currentState is AppUpdateInstallState.Downloading) {
            appUpdateJob?.cancel()
            appUpdateJob = null
        }
        uiStateFlow.update {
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

    fun startAppUpdate() = startAppUpdate(silentBackground = false)

    private fun startAppUpdate(silentBackground: Boolean) {
        val currentState = uiStateFlow.value.updateInstallState
        if (currentState is AppUpdateInstallState.Downloading) return

        val existingPath = when (currentState) {
            is AppUpdateInstallState.ReadyToInstall -> currentState.apkPath
            is AppUpdateInstallState.NeedsInstallPermission -> currentState.apkPath
            else -> null
        }
        if (existingPath != null && File(existingPath).isFile) {
            if (silentBackground && !isScreenVisible) {
                pendingAutoUpdateReady = true
            } else {
                triggerInstallOrPermission(existingPath)
            }
            return
        }

        val info = uiStateFlow.value.updateInfo ?: return
        appUpdateJob?.cancel()
        uiStateFlow.update { it.copy(updateInstallState = AppUpdateInstallState.Downloading(0L, -1L)) }
        appUpdateJob = scope.launch(Dispatchers.IO) {
            try {
                val apkFile = appUpdateInstaller.downloadApk(info) { bytesRead, totalBytes ->
                    uiStateFlow.update {
                        it.copy(
                            updateInstallState = AppUpdateInstallState.Downloading(
                                bytesRead = bytesRead,
                                totalBytes = totalBytes
                            )
                        )
                    }
                }
                withContext(Dispatchers.Main) {
                    val canPromptNow = isScreenVisible &&
                        (
                            !silentBackground ||
                                (uiStateFlow.value.autoUpdateEnabled && uiStateFlow.value.profile?.isRestricted != true)
                            )
                    if (canPromptNow) {
                        if (!uiStateFlow.value.showUpdateDialog) {
                            uiStateFlow.update { it.copy(showUpdateDialog = true) }
                        }
                        triggerInstallOrPermission(apkFile.absolutePath)
                    } else {
                        // Don't interrupt playback on another screen; keep cached APK ready for Home.
                        uiStateFlow.update {
                            it.copy(updateInstallState = AppUpdateInstallState.ReadyToInstall(apkFile.absolutePath))
                        }
                        if (uiStateFlow.value.autoUpdateEnabled) {
                            pendingAutoUpdateReady = true
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                uiStateFlow.update {
                    it.copy(
                        updateInstallState = if (silentBackground && !it.showUpdateDialog) {
                            AppUpdateInstallState.Idle
                        } else {
                            AppUpdateInstallState.Failed(
                                e.message?.takeIf { msg -> msg.isNotBlank() } ?: strings.updateDownloadFailed
                            )
                        }
                    )
                }
            }
        }
    }

    fun cancelAppUpdate() {
        pendingAutoUpdateReady = false
        appUpdateJob?.cancel()
        appUpdateJob = null
        uiStateFlow.update { it.copy(updateInstallState = AppUpdateInstallState.Idle) }
    }

    fun onResumeAppUpdateDialog() {
        val state = uiStateFlow.value.updateInstallState
        if (state is AppUpdateInstallState.NeedsInstallPermission &&
            appUpdateInstaller.canRequestPackageInstalls()
        ) {
            triggerInstallOrPermission(state.apkPath)
        }
    }

    private fun triggerInstallOrPermission(apkPath: String) {
        if (appUpdateInstaller.canRequestPackageInstalls()) {
            if (appUpdateInstaller.launchInstaller(apkPath)) {
                uiStateFlow.update { it.copy(updateInstallState = AppUpdateInstallState.ReadyToInstall(apkPath)) }
            } else {
                uiStateFlow.update {
                    it.copy(updateInstallState = AppUpdateInstallState.Failed(strings.updateInstallerUnavailable))
                }
            }
            return
        }
        if (appUpdateInstaller.openUnknownAppSourcesSettings()) {
            uiStateFlow.update { it.copy(updateInstallState = AppUpdateInstallState.NeedsInstallPermission(apkPath)) }
        } else if (appUpdateInstaller.launchInstaller(apkPath)) {
            // Some Android TV / Fire TV boxes omit ACTION_MANAGE_UNKNOWN_APP_SOURCES and prompt
            // for unknown-sources permission inline when the package installer launches.
            uiStateFlow.update { it.copy(updateInstallState = AppUpdateInstallState.ReadyToInstall(apkPath)) }
        } else {
            uiStateFlow.update { it.copy(updateInstallState = AppUpdateInstallState.NeedsInstallPermission(apkPath)) }
        }
    }

    fun onScreenResumed() {
        if (pendingAutoUpdateReady &&
            uiStateFlow.value.autoUpdateEnabled &&
            uiStateFlow.value.profile?.isRestricted != true
        ) {
            val ready = uiStateFlow.value.updateInstallState as? AppUpdateInstallState.ReadyToInstall
            if (ready != null && File(ready.apkPath).isFile) {
                pendingAutoUpdateReady = false
                uiStateFlow.update { it.copy(showUpdateDialog = true) }
                triggerInstallOrPermission(ready.apkPath)
            } else {
                pendingAutoUpdateReady = false
            }
        }
    }
}
