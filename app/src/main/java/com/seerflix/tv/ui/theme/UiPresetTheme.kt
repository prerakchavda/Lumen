package com.seerflix.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

@Immutable
data class SeerflixColors(
    val background: Color,
    val backgroundGlow: Color,
    val deepBlack: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val dialogSurface: Color,
    val accent: Color,
    val accentDark: Color,
    val primaryButtonBg: Color,
    val primaryButtonFg: Color,
    val primaryButtonFocusBorder: Color,
    val secondaryButtonBg: Color,
    val secondaryButtonFocusedBg: Color,
    val white: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val matchGreen: Color,
    val downloadingBlue: Color,
    val pendingAmber: Color,
    val badgeBorder: Color,
    val navBarBackground: Color,
    val navBarBorder: Color,
    val focusBorder: Color,
    val progressFill: Color
)

@Immutable
data class SeerflixUiSpec(
    val heroHeightDp: Int,
    val cardCornerRadiusDp: Int,
    val buttonCornerRadiusDp: Int,
    val dialogCornerRadiusDp: Int,
    val showBrandMicroMark: Boolean,
    val contentStartPaddingDp: Int,
    /** Whether vertical portrait poster cards render a text title underneath the artwork. */
    val showPosterTitleBelow: Boolean = true
)

val NetflixPresetColors = SeerflixColors(
    background = Color(0xFF000000),
    backgroundGlow = Color(0xFF1F0A0D),
    deepBlack = Color(0xFF000000),
    surface = Color(0xFF161616),
    surfaceElevated = Color(0xFF262626),
    dialogSurface = Color(0xF0141414),
    accent = Color(0xFFE50914),
    accentDark = Color(0xFFB20710),
    primaryButtonBg = Color(0xFFFFFFFF),
    primaryButtonFg = Color(0xFF0A0A0A),
    primaryButtonFocusBorder = Color(0xFFE50914),
    secondaryButtonBg = Color(0x8C3D3D3D),
    secondaryButtonFocusedBg = Color(0xCC5C5C5C),
    white = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFF5F5F5),
    textSecondary = Color(0xFFB3B3B3),
    textMuted = Color(0xFF808080),
    matchGreen = Color(0xFF46D369),
    downloadingBlue = Color(0xFF2B8AFF),
    pendingAmber = Color(0xFFF5A623),
    badgeBorder = Color(0x55FFFFFF),
    navBarBackground = Color(0xEB050505),
    navBarBorder = Color(0x22FFFFFF),
    focusBorder = Color(0xFFFFFFFF),
    progressFill = Color(0xFFE50914)
)

/** Lumen's one look: top text tabs, tall billboard, Top 10 numerals, crimson accent. */
val LumenSpec = SeerflixUiSpec(
    heroHeightDp = 320,
    cardCornerRadiusDp = 6,
    buttonCornerRadiusDp = 6,
    dialogCornerRadiusDp = 12,
    showBrandMicroMark = true,
    contentStartPaddingDp = 48,
    showPosterTitleBelow = false
)

@OptIn(ExperimentalTvMaterial3Api::class)
private fun tvColorSchemeFor(colors: SeerflixColors): ColorScheme = darkColorScheme(
    primary = colors.accent,
    onPrimary = colors.white,
    secondary = colors.white,
    onSecondary = colors.deepBlack,
    background = colors.background,
    onBackground = colors.textPrimary,
    surface = colors.surface,
    onSurface = colors.textPrimary,
    surfaceVariant = colors.surfaceElevated,
    onSurfaceVariant = colors.textSecondary
)

val LocalSeerflixColors = staticCompositionLocalOf { NetflixPresetColors }
val LocalSeerflixSpec = staticCompositionLocalOf { LumenSpec }

object SeerflixTokens {
    val colors: SeerflixColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSeerflixColors.current

    val spec: SeerflixUiSpec
        @Composable
        @ReadOnlyComposable
        get() = LocalSeerflixSpec.current
}

/** Per-profile accessibility choices that change how the whole UI draws. */
@Immutable
data class AccessibilityPrefs(
    /** No zoom on focused cards and buttons (and no moving trailer previews, handled by Home). */
    val reduceMotion: Boolean = false,
    /** A thicker, high-visibility focus ring. */
    val highContrastFocus: Boolean = false
)

val LocalAccessibilityPrefs = staticCompositionLocalOf { AccessibilityPrefs() }

/** The focus ring width to draw: [base], or wider with high-contrast focus on. */
@Composable
@ReadOnlyComposable
fun focusRing(base: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp =
    if (LocalAccessibilityPrefs.current.highContrastFocus) maxOf(base * 1.6f, 4.dp) else base

/** [focusedScale] when focused, unless reduce motion is on. */
@Composable
@ReadOnlyComposable
fun focusScale(focused: Boolean, focusedScale: Float): Float =
    if (focused && !LocalAccessibilityPrefs.current.reduceMotion) focusedScale else 1f

/** High-visibility focus colour used with high-contrast focus. */
private val HIGH_CONTRAST_FOCUS = Color(0xFFFFE000)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SeerflixPresetTheme(
    uiLanguage: String = "en",
    /** App-wide text size multiplier (on top of the TV's own font scale). */
    textScale: Float = 1f,
    accessibility: AccessibilityPrefs = AccessibilityPrefs(),
    content: @Composable () -> Unit
) {
    val baseColors = NetflixPresetColors
    val colors = remember(baseColors, accessibility.highContrastFocus) {
        if (accessibility.highContrastFocus) baseColors.copy(focusBorder = HIGH_CONTRAST_FOCUS) else baseColors
    }
    val systemDensity = androidx.compose.ui.platform.LocalDensity.current
    val density = remember(systemDensity, textScale) {
        androidx.compose.ui.unit.Density(systemDensity.density, systemDensity.fontScale * textScale.coerceIn(0.8f, 1.6f))
    }
    // Avoid re-allocating spec / strings / color scheme on every root recomposition.
    val spec = LumenSpec
    val strings = remember(uiLanguage) { com.seerflix.tv.core.i18n.stringsForLanguage(uiLanguage) }
    val tvColorScheme = remember(colors) { tvColorSchemeFor(colors) }
    CompositionLocalProvider(
        LocalSeerflixColors provides colors,
        LocalSeerflixSpec provides spec,
        com.seerflix.tv.core.i18n.LocalStrings provides strings,
        LocalAccessibilityPrefs provides accessibility,
        androidx.compose.ui.platform.LocalDensity provides density
    ) {
        MaterialTheme(
            colorScheme = tvColorScheme,
            typography = SeerflixTypography,
            content = content
        )
    }
}
