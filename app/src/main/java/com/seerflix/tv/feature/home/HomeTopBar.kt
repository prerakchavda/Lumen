package com.seerflix.tv.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.ui.components.TabularNumbers
import com.seerflix.tv.ui.components.tvFocusScale
import com.seerflix.tv.ui.theme.SeerflixTokens
import com.seerflix.tv.ui.theme.focusRing

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun AppleTvTopGlassBar(
    activeTab: HomeTab,
    activeDownloadCount: Int,
    isSeerrConfigured: Boolean,
    profileName: String,
    profileHasAlert: Boolean,
    strings: UiStrings,
    onSelectTab: (HomeTab) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenRequests: () -> Unit,
    onOpenProfileMenu: () -> Unit,
    modifier: Modifier = Modifier,
    activeTabFocusRequester: FocusRequester? = null,
    onTabFocused: (HomeTab) -> Unit = {},
    onMoveDown: () -> Boolean = { false },
    hideLiveTv: Boolean = false,
    showIptv: Boolean = false,
    onOpenIptv: () -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onNavDown(onMoveDown)
            // Up from the content lands on the tab you are on.
            .focusProperties { enter = { activeTabFocusRequester ?: FocusRequester.Default } }
            .focusGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left brand capsule
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(colors.navBarBackground)
                .border(1.dp, colors.navBarBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = "tv+",
                color = colors.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "Lumen",
                color = colors.white,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Center floating glass pill tabs
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(28.dp))
                .background(colors.navBarBackground)
                .border(1.dp, colors.navBarBorder, RoundedCornerShape(28.dp))
                .padding(horizontal = 4.dp, vertical = 3.dp)
        ) {
            NAV_DESTINATIONS.forEach { tab ->
                if (hideLiveTv && tab == HomeTab.LIVE_TV) return@forEach
                val isActive = tab.isActiveFor(activeTab)
                TopNavTabPill(
                    label = tab.navLabel(strings),
                    selected = isActive,
                    isGlass = true,
                    onClick = { onSelectTab(tab) },
                    onFocused = { onTabFocused(tab) },
                    modifier = activeTabModifier(isActive, activeTabFocusRequester)
                )
            }
            if (showIptv) {
                TopNavTabPill(label = "IPTV", selected = false, isGlass = true, onClick = onOpenIptv)
            }
        }

        TopBarUtilities(
            activeDownloadCount = activeDownloadCount,
            isSeerrConfigured = isSeerrConfigured,
            profileName = profileName,
            profileHasAlert = profileHasAlert,
            strings = strings,
            onOpenSearch = onOpenSearch,
            onOpenRequests = onOpenRequests,
            onOpenProfileMenu = onOpenProfileMenu
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DisneyTopHeaderBar(
    activeTab: HomeTab,
    activeDownloadCount: Int,
    isSeerrConfigured: Boolean,
    profileName: String,
    profileHasAlert: Boolean,
    strings: UiStrings,
    onSelectTab: (HomeTab) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenRequests: () -> Unit,
    onOpenProfileMenu: () -> Unit,
    activeTabFocusRequester: FocusRequester? = null,
    onTabFocused: (HomeTab) -> Unit = {},
    hideLiveTv: Boolean = false,
    showIptv: Boolean = false,
    onOpenIptv: () -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(colors.navBarBackground)
            .border(1.dp, colors.navBarBorder.copy(alpha = 0.45f))
            .focusProperties { enter = { activeTabFocusRequester ?: FocusRequester.Default } }
            .focusGroup()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "LUMEN+",
                color = colors.white,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.2.sp
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NAV_DESTINATIONS.forEach { tab ->
                    if (hideLiveTv && tab == HomeTab.LIVE_TV) return@forEach
                    val isActive = tab.isActiveFor(activeTab)
                    TopNavTabPill(
                        label = tab.navLabel(strings),
                        selected = isActive,
                        isGlass = false,
                        onClick = { onSelectTab(tab) },
                        onFocused = { onTabFocused(tab) },
                        modifier = activeTabModifier(isActive, activeTabFocusRequester)
                    )
                }
                if (showIptv) {
                    TopNavTabPill(label = "IPTV", selected = false, isGlass = false, onClick = onOpenIptv)
                }
            }
        }

        TopBarUtilities(
            activeDownloadCount = activeDownloadCount,
            isSeerrConfigured = isSeerrConfigured,
            profileName = profileName,
            profileHasAlert = profileHasAlert,
            strings = strings,
            onOpenSearch = onOpenSearch,
            onOpenRequests = onOpenRequests,
            onOpenProfileMenu = onOpenProfileMenu
        )
    }
}

/** Search, Requests and the profile avatar — the only buttons on the right of the top bars. */
@Composable
private fun TopBarUtilities(
    activeDownloadCount: Int,
    isSeerrConfigured: Boolean,
    profileName: String,
    profileHasAlert: Boolean,
    strings: UiStrings,
    onOpenSearch: () -> Unit,
    onOpenRequests: () -> Unit,
    onOpenProfileMenu: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TopBarUtilityIcon(Icons.Filled.Search, strings.navSearch, onClick = onOpenSearch)
        if (isSeerrConfigured) {
            TopBarUtilityIcon(
                Icons.Filled.CloudDownload,
                strings.navRequests,
                badgeCount = activeDownloadCount,
                onClick = onOpenRequests
            )
        }
        TopBarProfileButton(
            profileName = profileName,
            showDot = profileHasAlert,
            onClick = onOpenProfileMenu
        )
    }
}

@Composable
internal fun TopBarProfileButton(profileName: String, showDot: Boolean, onClick: () -> Unit) {
    val colors = SeerflixTokens.colors
    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) colors.focusBorder else Color.Transparent,
        animationSpec = if (reduceMotion) snap() else tween(120, easing = FastOutSlowInEasing),
        label = "profileBorder"
    )
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .tvFocusScale(focusedScale = 1.08f, reduceMotion = reduceMotion)
                .clip(CircleShape)
                .border(2.dp, borderColor, CircleShape)
                .onFocusChanged { focused = it.isFocused || it.hasFocus }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
                .padding(2.dp)
        ) {
            ProfileInitialAvatar(name = profileName, size = 30.dp, showDot = showDot)
        }
        if (focused) {
            TopBarFocusTooltip(
                text = profileName,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .wrapContentSize(unbounded = true)
                    .offset(y = 26.dp)
            )
        }
    }
}

@Composable
private fun TopBarFocusTooltip(
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.dialogSurface.copy(alpha = 0.96f))
            .border(1.dp, colors.badgeBorder, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = colors.white,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

internal fun activeTabModifier(isActive: Boolean, requester: FocusRequester?): Modifier =
    if (isActive && requester != null) Modifier.focusRequester(requester) else Modifier

internal fun focusRestoreModifier(cardKey: String, restoreKey: String?, requester: FocusRequester?): Modifier =
    if (requester != null && restoreKey != null && cardKey == restoreKey) {
        Modifier.focusRequester(
            requester
        )
    } else {
        Modifier
    }

@Composable
private fun TopNavTabPill(
    label: String,
    selected: Boolean,
    isGlass: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    var focused by remember { mutableStateOf(false) }
    val corner = RoundedCornerShape(if (isGlass) 22.dp else 8.dp)
    val colorAnimSpec = if (reduceMotion) snap<Color>() else tween(120, easing = FastOutSlowInEasing)
    val bgColor by animateColorAsState(
        targetValue = when {
            selected && isGlass -> colors.white
            selected -> colors.accent
            focused -> colors.secondaryButtonFocusedBg
            else -> Color.Transparent
        },
        animationSpec = colorAnimSpec,
        label = "tabPillBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) colors.focusBorder else Color.Transparent,
        animationSpec = colorAnimSpec,
        label = "tabPillBorder"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected && isGlass) colors.deepBlack else colors.white,
        animationSpec = colorAnimSpec,
        label = "tabPillFg"
    )

    Box(
        modifier = modifier
            .tvFocusScale(focusedScale = 1.04f, reduceMotion = reduceMotion)
            .clip(corner)
            .background(bgColor)
            .border(focusRing(2.dp), borderColor, corner)
            .onFocusChanged {
                val nowFocused = it.isFocused || it.hasFocus
                if (nowFocused && !focused) onFocused()
                focused = nowFocused
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        // Constant FontWeight prevents text width from shifting sibling tabs on focus changes.
        Text(
            text = label,
            color = fgColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
internal fun TopBarUtilityIcon(
    icon: ImageVector,
    label: String,
    badgeCount: Int = 0,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    var focused by remember { mutableStateOf(false) }
    val colorAnimSpec = if (reduceMotion) snap<Color>() else tween(120, easing = FastOutSlowInEasing)
    val bgColor by animateColorAsState(
        targetValue = when {
            focused -> colors.white
            highlighted -> colors.accent.copy(alpha = 0.25f)
            else -> colors.navBarBackground
        },
        animationSpec = colorAnimSpec,
        label = "utilityBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused -> colors.focusBorder
            highlighted -> colors.accent
            else -> colors.navBarBorder
        },
        animationSpec = colorAnimSpec,
        label = "utilityBorder"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            focused -> colors.deepBlack
            highlighted -> colors.white
            else -> colors.textPrimary
        },
        animationSpec = colorAnimSpec,
        label = "utilityTint"
    )

    Box(contentAlignment = Alignment.Center) {
        // Keep the circular button clip separate from the count pill so the badge sits cleanly
        // outside the top-right edge instead of clipping or overlapping the cloud icon inside.
        Box(
            modifier = Modifier
                .size(36.dp)
                .tvFocusScale(focusedScale = 1.08f, reduceMotion = reduceMotion)
                .clip(CircleShape)
                .background(bgColor)
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = borderColor,
                    shape = CircleShape
                )
                .onFocusChanged { focused = it.isFocused || it.hasFocus }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        if (badgeCount > 0) {
            val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 5.dp, y = (-4).dp)
                    .height(17.dp)
                    .widthIn(min = 17.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.downloadingBlue)
                    .border(1.5.dp, colors.background, RoundedCornerShape(9.dp))
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    color = colors.white,
                    fontSize = 9.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    style = TabularNumbers.merge(
                        TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                    )
                )
            }
        }
        if (focused) {
            TopBarFocusTooltip(
                text = if (badgeCount > 0) "$label ($badgeCount)" else label,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .wrapContentSize(unbounded = true)
                    .offset(y = 26.dp)
            )
        }
    }
}
