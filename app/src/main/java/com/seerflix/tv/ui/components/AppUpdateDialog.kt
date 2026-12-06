package com.seerflix.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.seerflix.tv.core.data.AppUpdateInstallState
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.AppUpdateInfo
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing
import java.util.Locale

/**
 * Shared in-app update dialog used by Home (auto-update & profile menu) and Settings (manual check).
 * Shows release notes, live APK download progress, an inline "Auto-update when Lumen opens" toggle,
 * and automatic resume after returning from Android TV's "Install unknown apps" permission screen.
 */
@Composable
fun AppUpdateDialog(
    updateInfo: AppUpdateInfo,
    installState: AppUpdateInstallState,
    autoUpdateEnabled: Boolean,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onStartUpdate: () -> Unit,
    onCancelUpdate: () -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val strings = AppStrings.current
    val primaryFocusRequester = remember { FocusRequester() }
    val secondaryFocusRequester = remember { FocusRequester() }
    val hasDownloadUrl = !updateInfo.downloadUrl.isNullOrBlank()
    val isDownloading = installState is AppUpdateInstallState.Downloading

    // When returning from TV's "Install unknown apps" settings screen, automatically resume install.
    LifecycleResumeEffect(Unit) {
        onResume()
        onPauseOrDispose { }
    }

    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(isDownloading, hasDownloadUrl) {
            withFrameNanos { }
            val target = if (!isDownloading && hasDownloadUrl) primaryFocusRequester else secondaryFocusRequester
            runCatching { target.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(540.dp)
                .clip(dialogShape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogShape)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = colors.matchGreen,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = strings.updateAvailable.format(updateInfo.latestVersion),
                    color = colors.white,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (updateInfo.releaseNotes.isNotBlank()) {
                Text(
                    text = updateInfo.releaseNotes,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    maxLines = 7,
                    overflow = TextOverflow.Ellipsis
                )
            }

            when (installState) {
                is AppUpdateInstallState.Downloading -> {
                    val progress = installState.progress
                    val statusText = if (progress != null && installState.totalBytes > 0L) {
                        val pct = (progress * 100f).toInt().coerceIn(0, 100)
                        strings.updateDownloadingPercent.format(
                            pct,
                            formatUpdateMegabytes(installState.bytesRead),
                            formatUpdateMegabytes(installState.totalBytes)
                        )
                    } else {
                        strings.updateDownloading
                    }
                    Text(
                        text = statusText,
                        color = colors.downloadingBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = colors.downloadingBlue,
                            trackColor = colors.surface
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = colors.downloadingBlue,
                            trackColor = colors.surface
                        )
                    }
                }

                is AppUpdateInstallState.NeedsInstallPermission -> {
                    Text(
                        text = strings.updatePermissionHint,
                        color = colors.pendingAmber,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                is AppUpdateInstallState.ReadyToInstall -> {
                    Text(
                        text = strings.updateReadyHint,
                        color = colors.matchGreen,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                is AppUpdateInstallState.Failed -> {
                    Text(
                        text = strings.updateFailedPrefix.format(installState.message),
                        color = colors.accent,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                AppUpdateInstallState.Idle -> Unit
            }

            // Inline opt-in / opt-out for automatic updates on startup.
            AutoUpdateToggleRow(
                label = strings.updateAutoToggleLabel,
                description = strings.updateAutoToggleDesc,
                checked = autoUpdateEnabled,
                onLabel = strings.optionOn,
                offLabel = strings.optionOff,
                onToggle = { onToggleAutoUpdate(!autoUpdateEnabled) }
            )

            if (!hasDownloadUrl && updateInfo.htmlUrl.isNotBlank()) {
                Text(
                    text = strings.updateReleaseLink.format(updateInfo.htmlUrl),
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isDownloading && hasDownloadUrl) {
                    val primaryLabel = when (installState) {
                        is AppUpdateInstallState.NeedsInstallPermission -> strings.updateAllowPermission
                        is AppUpdateInstallState.ReadyToInstall -> strings.updateInstallNow
                        is AppUpdateInstallState.Failed -> strings.updateRetry
                        else -> strings.updateDownloadAndInstall
                    }
                    UpdateDialogButton(
                        text = primaryLabel,
                        isPrimary = true,
                        onClick = onStartUpdate,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(primaryFocusRequester)
                    )
                }
                UpdateDialogButton(
                    text = if (isDownloading) strings.actionCancel else strings.updateLater,
                    isPrimary = !hasDownloadUrl || isDownloading,
                    onClick = if (isDownloading) onCancelUpdate else onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(secondaryFocusRequester)
                )
            }
        }
    }
}

@Composable
private fun AutoUpdateToggleRow(
    label: String,
    description: String,
    checked: Boolean,
    onLabel: String,
    offLabel: String,
    onToggle: () -> Unit
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.surfaceElevated else colors.surface)
            .border(
                width = if (focused) focusRing(2.dp) else 1.dp,
                color = if (focused) colors.focusBorder else colors.badgeBorder,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                color = colors.white,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                color = colors.textMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (checked) colors.accent else colors.dialogSurface)
                .border(1.dp, if (checked) colors.accent else colors.badgeBorder, RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (checked) onLabel else offLabel,
                color = if (checked) colors.white else colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun UpdateDialogButton(
    text: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(spec.buttonCornerRadiusDp.dp)
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .background(
                when {
                    focused && isPrimary -> colors.accent
                    focused -> colors.white
                    isPrimary -> colors.white
                    else -> colors.surface
                }
            )
            .border(
                width = if (focused) focusRing(2.dp) else 1.dp,
                color = if (focused) colors.focusBorder else colors.badgeBorder,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = when {
                focused && isPrimary -> colors.white
                focused -> colors.deepBlack
                isPrimary -> colors.deepBlack
                else -> colors.textPrimary
            },
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatUpdateMegabytes(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / (1024f * 1024f)
    return String.format(Locale.US, "%.1f MB", mb)
}
