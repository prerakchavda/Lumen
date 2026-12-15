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
import com.seerflix.tv.core.model.UiPreset

enum class NavLayoutStyle {
    /** Modern Netflix: text tabs across the top, over the banner; hides once you scroll into the rows. */
    TOP_TEXT_TABS,
    TOP_GLASS_PILL,
    TOP_HEADER_BAR
}

enum class CardPresentationStyle {
    PORTRAIT_2_3,
    WIDESCREEN_16_9
}

enum class Top10Style {
    OUTLINED_NUMERAL,
    CORNER_PILL_BADGE,
    SAPPHIRE_BADGE
}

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
    val preset: UiPreset,
    val navStyle: NavLayoutStyle,
    val cardStyle: CardPresentationStyle,
    val top10Style: Top10Style,
    val heroHeightDp: Int,
    val cardCornerRadiusDp: Int,
    val buttonCornerRadiusDp: Int,
    val dialogCornerRadiusDp: Int,
    val showBrandMicroMark: Boolean,
    val contentStartPaddingDp: Int,
    /** Whether vertical portrait poster cards render a text title underneath the artwork. */
    val showPosterTitleBelow: Boolean = true
)

fun colorsForPreset(preset: UiPreset): SeerflixColors = when (preset) {
    UiPreset.NETFLIX -> NetflixPresetColors
    UiPreset.APPLE_TV -> AppleTvPresetColors
    UiPreset.DISNEY_PLUS -> DisneyPlusPresetColors
}

fun specForPreset(preset: UiPreset): SeerflixUiSpec = when (preset) {
    UiPreset.NETFLIX -> SeerflixUiSpec(
        preset = UiPreset.NETFLIX,
        navStyle = NavLayoutStyle.TOP_TEXT_TABS,
        cardStyle = CardPresentationStyle.PORTRAIT_2_3,
        top10Style = Top10Style.OUTLINED_NUMERAL,
        heroHeightDp = 320,
        cardCornerRadiusDp = 6,
        buttonCornerRadiusDp = 6,
        dialogCornerRadiusDp = 12,
        showBrandMicroMark = true,
        contentStartPaddingDp = 48,
        showPosterTitleBelow = false
    )
    UiPreset.APPLE_TV -> SeerflixUiSpec(
        preset = UiPreset.APPLE_TV,
        navStyle = NavLayoutStyle.TOP_GLASS_PILL,
        cardStyle = CardPresentationStyle.WIDESCREEN_16_9,
        top10Style = Top10Style.CORNER_PILL_BADGE,
        heroHeightDp = 310,
        cardCornerRadiusDp = 12,
        buttonCornerRadiusDp = 24,
        dialogCornerRadiusDp = 18,
        showBrandMicroMark = false,
        contentStartPaddingDp = 44,
        showPosterTitleBelow = true
    )
    UiPreset.DISNEY_PLUS -> SeerflixUiSpec(
        preset = UiPreset.DISNEY_PLUS,
        navStyle = NavLayoutStyle.TOP_HEADER_BAR,
        cardStyle = CardPresentationStyle.PORTRAIT_2_3,
        top10Style = Top10Style.SAPPHIRE_BADGE,
        heroHeightDp = 205,
        cardCornerRadiusDp = 10,
        buttonCornerRadiusDp = 8,
        dialogCornerRadiusDp = 14,
        showBrandMicroMark = false,
        contentStartPaddingDp = 44,
        showPosterTitleBelow = true
    )
}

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
val LocalSeerflixSpec = staticCompositionLocalOf { specForPreset(UiPreset.NETFLIX) }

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

private const val HIGH_CONTRAST_RING_SCALE = 1.6f
private const val MIN_TEXT_SCALE = 0.8f
private const val MAX_TEXT_SCALE = 1.6f
private const val FOCUS_YELLOW = 0xFFFFE000

/** The focus ring width to draw: [base], or wider with high-contrast focus on. */
@Composable
@ReadOnlyComposable
fun focusRing(base: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp =
    if (LocalAccessibilityPrefs.current.highContrastFocus) {
        maxOf(base * HIGH_CONTRAST_RING_SCALE, 4.dp)
    } else {
        base
    }

/** [focusedScale] when focused, unless reduce motion is on. */
@Composable
@ReadOnlyComposable
fun focusScale(focused: Boolean, focusedScale: Float): Float =
    if (focused && !LocalAccessibilityPrefs.current.reduceMotion) focusedScale else 1f

/** High-visibility focus colour used with high-contrast focus. */
private val HIGH_CONTRAST_FOCUS = Color(FOCUS_YELLOW)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SeerflixPresetTheme(
    preset: UiPreset = UiPreset.NETFLIX,
    uiLanguage: String = "en",
    /** App-wide text size multiplier (on top of the TV's own font scale). */
    textScale: Float = 1f,
    accessibility: AccessibilityPrefs = AccessibilityPrefs(),
    content: @Composable () -> Unit
) {
    val baseColors = colorsForPreset(preset)
    val colors = remember(baseColors, accessibility.highContrastFocus) {
        if (accessibility.highContrastFocus) baseColors.copy(focusBorder = HIGH_CONTRAST_FOCUS) else baseColors
    }
    val systemDensity = androidx.compose.ui.platform.LocalDensity.current
    val density = remember(systemDensity, textScale) {
        androidx.compose.ui.unit.Density(
            systemDensity.density,
            systemDensity.fontScale * textScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        )
    }
    // Avoid re-allocating spec / strings / color scheme on every root recomposition.
    val spec = remember(preset) { specForPreset(preset) }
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
