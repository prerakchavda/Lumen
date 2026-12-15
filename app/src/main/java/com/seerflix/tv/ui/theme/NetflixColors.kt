package com.seerflix.tv.ui.theme

import androidx.compose.ui.graphics.Color

private const val BACKGROUND_ARGB = 0xFF141414
private const val SURFACE_ARGB = 0xFF1F1F1F
private const val SURFACE_ELEVATED_ARGB = 0xFF2B2B2B
private const val RAIL_BACKGROUND_ARGB = 0xE60B0B0B

object NetflixColors {
    val Background = Color(BACKGROUND_ARGB)
    val DeepBlack = NetflixPresetColors.primaryButtonFg
    val Surface = Color(SURFACE_ARGB)
    val SurfaceElevated = Color(SURFACE_ELEVATED_ARGB)
    val NetflixRed = NetflixPresetColors.accent
    val NetflixRedDark = NetflixPresetColors.accentDark
    val White = NetflixPresetColors.white
    val TextPrimary = NetflixPresetColors.textPrimary
    val TextSecondary = NetflixPresetColors.textSecondary
    val TextMuted = NetflixPresetColors.textMuted
    val MatchGreen = NetflixPresetColors.matchGreen
    val DownloadingBlue = NetflixPresetColors.downloadingBlue
    val PendingAmber = NetflixPresetColors.pendingAmber
    val BadgeBorder = NetflixPresetColors.badgeBorder
    val RailBackground = Color(RAIL_BACKGROUND_ARGB)
}
