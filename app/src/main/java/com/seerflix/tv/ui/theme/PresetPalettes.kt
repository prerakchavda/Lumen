package com.seerflix.tv.ui.theme

import androidx.compose.ui.graphics.Color

private object NetflixPalette {
    const val BACKGROUND_GLOW = 0xFF1F0A0D
    const val SURFACE = 0xFF161616
    const val SURFACE_ELEVATED = 0xFF262626
    const val DIALOG_SURFACE = 0xF0141414
    const val BRAND = 0xFFE50914
    const val ACCENT_DARK = 0xFFB20710
    const val PRIMARY_BUTTON_FG = 0xFF0A0A0A
    const val SECONDARY_BUTTON_BG = 0x8C3D3D3D
    const val SECONDARY_BUTTON_FOCUSED_BG = 0xCC5C5C5C
    const val TEXT_PRIMARY = 0xFFF5F5F5
    const val TEXT_SECONDARY = 0xFFB3B3B3
    const val TEXT_MUTED = 0xFF808080
    const val MATCH_GREEN = 0xFF46D369
    const val DOWNLOADING_BLUE = 0xFF2B8AFF
    const val PENDING_AMBER = 0xFFF5A623
    const val BADGE_BORDER = 0x55FFFFFF
    const val NAV_BAR_BACKGROUND = 0xEB050505
    const val NAV_BAR_BORDER = 0x22FFFFFF
}

val NetflixPresetColors = SeerflixColors(
    background = Color.Black,
    backgroundGlow = Color(NetflixPalette.BACKGROUND_GLOW),
    deepBlack = Color.Black,
    surface = Color(NetflixPalette.SURFACE),
    surfaceElevated = Color(NetflixPalette.SURFACE_ELEVATED),
    dialogSurface = Color(NetflixPalette.DIALOG_SURFACE),
    accent = Color(NetflixPalette.BRAND),
    accentDark = Color(NetflixPalette.ACCENT_DARK),
    primaryButtonBg = Color.White,
    primaryButtonFg = Color(NetflixPalette.PRIMARY_BUTTON_FG),
    primaryButtonFocusBorder = Color(NetflixPalette.BRAND),
    secondaryButtonBg = Color(NetflixPalette.SECONDARY_BUTTON_BG),
    secondaryButtonFocusedBg = Color(NetflixPalette.SECONDARY_BUTTON_FOCUSED_BG),
    white = Color.White,
    textPrimary = Color(NetflixPalette.TEXT_PRIMARY),
    textSecondary = Color(NetflixPalette.TEXT_SECONDARY),
    textMuted = Color(NetflixPalette.TEXT_MUTED),
    matchGreen = Color(NetflixPalette.MATCH_GREEN),
    downloadingBlue = Color(NetflixPalette.DOWNLOADING_BLUE),
    pendingAmber = Color(NetflixPalette.PENDING_AMBER),
    badgeBorder = Color(NetflixPalette.BADGE_BORDER),
    navBarBackground = Color(NetflixPalette.NAV_BAR_BACKGROUND),
    navBarBorder = Color(NetflixPalette.NAV_BAR_BORDER),
    focusBorder = Color.White,
    progressFill = Color(NetflixPalette.BRAND)
)

private object AppleTvPalette {
    const val CANVAS = 0xFF050507
    const val BACKGROUND_GLOW = 0xFF131824
    const val SURFACE = 0xFF141418
    const val SURFACE_ELEVATED = 0xFF222228
    const val DIALOG_SURFACE = 0xEE18181D
    const val BRAND = 0xFF0A84FF
    const val ACCENT_DARK = 0xFF0060DF
    const val FOREGROUND = 0xFFF5F5F7
    const val SECONDARY_BUTTON_BG = 0x662C2C32
    const val SECONDARY_BUTTON_FOCUSED_BG = 0xB3464652
    const val TEXT_SECONDARY = 0xFFA1A1AA
    const val TEXT_MUTED = 0xFF6E6E73
    const val MATCH_GREEN = 0xFF30D158
    const val PENDING_AMBER = 0xFFFFD60A
    const val BADGE_BORDER = 0x44FFFFFF
    const val NAV_BAR_BACKGROUND = 0xCC16161B
    const val NAV_BAR_BORDER = 0x38FFFFFF
}

val AppleTvPresetColors = SeerflixColors(
    background = Color(AppleTvPalette.CANVAS),
    backgroundGlow = Color(AppleTvPalette.BACKGROUND_GLOW),
    deepBlack = Color.Black,
    surface = Color(AppleTvPalette.SURFACE),
    surfaceElevated = Color(AppleTvPalette.SURFACE_ELEVATED),
    dialogSurface = Color(AppleTvPalette.DIALOG_SURFACE),
    accent = Color(AppleTvPalette.BRAND),
    accentDark = Color(AppleTvPalette.ACCENT_DARK),
    primaryButtonBg = Color(AppleTvPalette.FOREGROUND),
    primaryButtonFg = Color(AppleTvPalette.CANVAS),
    primaryButtonFocusBorder = Color(AppleTvPalette.BRAND),
    secondaryButtonBg = Color(AppleTvPalette.SECONDARY_BUTTON_BG),
    secondaryButtonFocusedBg = Color(AppleTvPalette.SECONDARY_BUTTON_FOCUSED_BG),
    white = Color.White,
    textPrimary = Color(AppleTvPalette.FOREGROUND),
    textSecondary = Color(AppleTvPalette.TEXT_SECONDARY),
    textMuted = Color(AppleTvPalette.TEXT_MUTED),
    matchGreen = Color(AppleTvPalette.MATCH_GREEN),
    downloadingBlue = Color(AppleTvPalette.BRAND),
    pendingAmber = Color(AppleTvPalette.PENDING_AMBER),
    badgeBorder = Color(AppleTvPalette.BADGE_BORDER),
    navBarBackground = Color(AppleTvPalette.NAV_BAR_BACKGROUND),
    navBarBorder = Color(AppleTvPalette.NAV_BAR_BORDER),
    focusBorder = Color(AppleTvPalette.FOREGROUND),
    progressFill = Color(AppleTvPalette.FOREGROUND)
)

private object DisneyPlusPalette {
    const val CANVAS = 0xFF0B0D17
    const val BACKGROUND_GLOW = 0xFF102454
    const val DEEP_BLACK = 0xFF06080F
    const val SURFACE = 0xFF141827
    const val SURFACE_ELEVATED = 0xFF1F263D
    const val DIALOG_SURFACE = 0xF0121626
    const val BRAND = 0xFF0063E5
    const val ACCENT_DARK = 0xFF004BB5
    const val FOCUS_ACCENT = 0xFF00D2FF
    const val SECONDARY_BUTTON_BG = 0x991E2438
    const val SECONDARY_BUTTON_FOCUSED_BG = 0xCC2C3654
    const val TEXT_PRIMARY = 0xFFF9FAFB
    const val TEXT_SECONDARY = 0xFFA8B3CF
    const val TEXT_MUTED = 0xFF6C7896
    const val MATCH_GREEN = 0xFF34D399
    const val PENDING_AMBER = 0xFFFBBF24
    const val BADGE_BORDER = 0x5575A8FF
    const val NAV_BAR_BACKGROUND = 0xEB0B0E1A
    const val NAV_BAR_BORDER = 0x3360A5FA
    const val FOCUS_BORDER = 0xFF67E8F9
}

val DisneyPlusPresetColors = SeerflixColors(
    background = Color(DisneyPlusPalette.CANVAS),
    backgroundGlow = Color(DisneyPlusPalette.BACKGROUND_GLOW),
    deepBlack = Color(DisneyPlusPalette.DEEP_BLACK),
    surface = Color(DisneyPlusPalette.SURFACE),
    surfaceElevated = Color(DisneyPlusPalette.SURFACE_ELEVATED),
    dialogSurface = Color(DisneyPlusPalette.DIALOG_SURFACE),
    accent = Color(DisneyPlusPalette.BRAND),
    accentDark = Color(DisneyPlusPalette.ACCENT_DARK),
    primaryButtonBg = Color(DisneyPlusPalette.BRAND),
    primaryButtonFg = Color.White,
    primaryButtonFocusBorder = Color(DisneyPlusPalette.FOCUS_ACCENT),
    secondaryButtonBg = Color(DisneyPlusPalette.SECONDARY_BUTTON_BG),
    secondaryButtonFocusedBg = Color(DisneyPlusPalette.SECONDARY_BUTTON_FOCUSED_BG),
    white = Color.White,
    textPrimary = Color(DisneyPlusPalette.TEXT_PRIMARY),
    textSecondary = Color(DisneyPlusPalette.TEXT_SECONDARY),
    textMuted = Color(DisneyPlusPalette.TEXT_MUTED),
    matchGreen = Color(DisneyPlusPalette.MATCH_GREEN),
    downloadingBlue = Color(DisneyPlusPalette.FOCUS_ACCENT),
    pendingAmber = Color(DisneyPlusPalette.PENDING_AMBER),
    badgeBorder = Color(DisneyPlusPalette.BADGE_BORDER),
    navBarBackground = Color(DisneyPlusPalette.NAV_BAR_BACKGROUND),
    navBarBorder = Color(DisneyPlusPalette.NAV_BAR_BORDER),
    focusBorder = Color(DisneyPlusPalette.FOCUS_BORDER),
    progressFill = Color(DisneyPlusPalette.FOCUS_ACCENT)
)
