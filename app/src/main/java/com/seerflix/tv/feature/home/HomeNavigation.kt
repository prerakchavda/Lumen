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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.ui.components.TabularNumbers
import com.seerflix.tv.ui.components.tvFocusScale
import com.seerflix.tv.ui.theme.SeerflixTokens

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun NetflixTopTabBar(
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
    enterable: Boolean = true,
    hideLiveTv: Boolean = false,
    showIptv: Boolean = false,
    onOpenIptv: () -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    // No bar of its own: a fade from black keeps the tabs readable over the banner artwork.
    val scrim = remember(colors.deepBlack) {
        Brush.verticalGradient(listOf(colors.deepBlack.copy(alpha = 0.8f), Color.Transparent))
    }
    val currentEnterable by rememberUpdatedState(enterable)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(NETFLIX_TOP_TABS_HEIGHT)
            .background(scrim)
            .onNavDown(onMoveDown)
            // Up from the banner lands on the tab you are on; while the tabs are faded out over
            // the rows, directional entry is cancelled (Back still focuses them explicitly).
            .focusProperties {
                enter = {
                    if (!currentEnterable) {
                        FocusRequester.Cancel
                    } else {
                        activeTabFocusRequester ?: FocusRequester.Default
                    }
                }
            }
            .focusGroup()
            .padding(start = spec.contentStartPaddingDp.dp - 12.dp, end = 36.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "L",
            color = colors.accent,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Spacer(Modifier.width(16.dp))
        NetflixTopTab(
            label = strings.navSearch,
            icon = Icons.Filled.Search,
            selected = false,
            onClick = onOpenSearch
        )
        NAV_DESTINATIONS.forEach { tab ->
            if (hideLiveTv && tab == HomeTab.LIVE_TV) return@forEach
            val isActive = tab.isActiveFor(activeTab)
            NetflixTopTab(
                label = tab.navLabel(strings),
                selected = isActive,
                onClick = { onSelectTab(tab) },
                onFocused = { onTabFocused(tab) },
                modifier = activeTabModifier(isActive, activeTabFocusRequester)
            )
        }
        if (showIptv) {
            NetflixTopTab(label = "IPTV", selected = false, onClick = onOpenIptv)
        }
        Spacer(Modifier.weight(1f))
        if (isSeerrConfigured) {
            TopBarUtilityIcon(
                Icons.Filled.CloudDownload,
                strings.navRequests,
                badgeCount = activeDownloadCount,
                onClick = onOpenRequests
            )
            Spacer(Modifier.width(14.dp))
        }
        // Everything that is an action rather than a place lives in the profile menu.
        TopBarProfileButton(
            profileName = profileName,
            showDot = profileHasAlert,
            onClick = onOpenProfileMenu
        )
    }
}

/**
 * A Netflix top tab: grey text, white for the page you are on, and a solid white pill
 * with black text while focused. Uses a constant FontWeight so moving focus across tabs
 * never shifts sibling tab widths horizontally.
 */
@Composable
private fun NetflixTopTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onFocused: () -> Unit = {}
) {
    val colors = SeerflixTokens.colors
    val reduceMotion = com.seerflix.tv.ui.theme.LocalAccessibilityPrefs.current.reduceMotion
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    val colorAnimSpec = if (reduceMotion) snap<Color>() else tween(120, easing = FastOutSlowInEasing)
    val fg by animateColorAsState(
        targetValue = when {
            focused -> colors.deepBlack
            selected -> colors.white
            else -> colors.textSecondary
        },
        animationSpec = colorAnimSpec,
        label = "netflixTabFg"
    )
    val bg by animateColorAsState(
        targetValue = if (focused) colors.white else Color.Transparent,
        animationSpec = colorAnimSpec,
        label = "netflixTabBg"
    )
    val underlineColor by animateColorAsState(
        targetValue = if (selected && !focused) colors.accent else Color.Transparent,
        animationSpec = colorAnimSpec,
        label = "netflixTabUnderline"
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Same height as the underline below, so labels stay level with the logo.
        Spacer(Modifier.height(5.dp))
        Box(
            modifier = modifier
                .tvFocusScale(focusedScale = 1.05f, reduceMotion = reduceMotion)
                .clip(shape)
                .background(bg)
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
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = fg,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Text(
                    text = label,
                    color = fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(underlineColor)
        )
    }
}

/** Places in the nav, in order. Collections lives inside Movies (chip on the Movies tab). */
internal val NAV_DESTINATIONS = listOf(
    HomeTab.HOME,
    HomeTab.NEW_AND_POPULAR,
    HomeTab.SHOWS,
    HomeTab.MOVIES,
    HomeTab.LIVE_TV,
    HomeTab.MY_LIST
)

/** Collections is reached from Movies, so Movies stays highlighted while it is open. */
internal fun HomeTab.isActiveFor(active: HomeTab): Boolean =
    this == active || (this == HomeTab.MOVIES && active == HomeTab.COLLECTIONS)

internal fun HomeTab.navLabel(strings: UiStrings): String = when (this) {
    HomeTab.HOME -> strings.navHome
    HomeTab.SHOWS -> strings.navShows
    HomeTab.MOVIES -> strings.navMovies
    HomeTab.COLLECTIONS -> strings.navCollections
    HomeTab.LIVE_TV -> strings.navLiveTv
    HomeTab.NEW_AND_POPULAR -> strings.navNewAndPopular
    HomeTab.MY_LIST -> strings.navMyList
}

/**
 * The profile menu: one place for everything in the nav that is an action rather than a
 * destination, shared by all three presets.
 */
@Composable
internal fun ProfileMenuDialog(
    profileName: String,
    isKidsMode: Boolean,
    activeSyncPlayName: String?,
    hasUpdate: Boolean,
    onOpenLibraries: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onSwitchProfile: () -> Unit,
    onOpenSyncPlay: () -> Unit,
    onOpenCustomizeHome: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenUpdate: () -> Unit,
    onRefresh: () -> Unit,
    onOpenIptv: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = SeerflixTokens.colors
    val spec = SeerflixTokens.spec
    val strings = AppStrings.current
    val dialogShape = RoundedCornerShape(spec.dialogCornerRadiusDp.dp)
    val firstActionFocusRequester = remember { FocusRequester() }
    fun run(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { firstActionFocusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(380.dp)
                .clip(dialogShape)
                .background(colors.dialogSurface)
                .border(1.dp, colors.badgeBorder, dialogShape)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileInitialAvatar(name = profileName, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = profileName,
                        color = colors.white,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val status = listOfNotNull(
                        strings.homeKidsModeActive.takeIf { isKidsMode },
                        activeSyncPlayName?.let { strings.homeSyncPlayChip.format(it) }
                    ).joinToString(" · ")
                    if (status.isNotEmpty()) {
                        Text(
                            status,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            if (hasUpdate) {
                ContextActionRow(
                    Icons.Filled.SystemUpdate,
                    strings.homeAppUpdate,
                    run(onOpenUpdate),
                    modifier = Modifier.focusRequester(firstActionFocusRequester),
                    highlighted = true
                )
            }
            ContextActionRow(
                Icons.Filled.SwitchAccount,
                strings.profileMenuSwitchProfile,
                run(onSwitchProfile),
                modifier = if (hasUpdate) Modifier else Modifier.focusRequester(firstActionFocusRequester)
            )
            ContextActionRow(Icons.Filled.Folder, strings.actionLibraries, run(onOpenLibraries))
            if (onOpenIptv != null) ContextActionRow(Icons.Filled.Tv, "IPTV", run(onOpenIptv))
            ContextActionRow(
                Icons.Filled.Groups,
                activeSyncPlayName?.let { strings.homeSyncPlayChip.format(it) } ?: strings.actionWatchTogether,
                run(onOpenSyncPlay),
                highlighted = activeSyncPlayName != null
            )
            ContextActionRow(Icons.Filled.Tune, strings.actionCustomizeHome, run(onOpenCustomizeHome))
            ContextActionRow(Icons.Filled.Palette, strings.homeAppearance, run(onOpenAppearance))
            ContextActionRow(Icons.Filled.Refresh, strings.commonRefresh, run(onRefresh))
            ContextActionRow(Icons.Filled.Settings, strings.navSettings, run(onOpenSettings))
        }
    }
}

/** Round avatar with the profile's first letter, used by the nav and the profile menu. */
@Composable
internal fun ProfileInitialAvatar(name: String, size: androidx.compose.ui.unit.Dp, showDot: Boolean = false) {
    val colors = SeerflixTokens.colors
    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(colors.accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.trim().take(1).uppercase().ifEmpty { "?" },
                color = colors.white,
                fontSize = (size.value * 0.45f).sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(size * 0.3f)
                    .clip(CircleShape)
                    .background(colors.downloadingBlue)
                    .border(1.5.dp, colors.background, CircleShape)
            )
        }
    }
}

@Composable
internal fun NavRailItem(
    icon: ImageVector,
    label: String,
    expanded: Boolean,
    selected: Boolean,
    badgeCount: Int = 0,
    showDot: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SeerflixTokens.colors
    var focused by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    focused -> colors.white
                    selected -> colors.surface
                    else -> Color.Transparent
                }
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected && !focused) colors.accent else Color.Transparent)
        )
        Spacer(Modifier.width(8.dp))
        val tint = when {
            focused -> colors.deepBlack
            selected -> colors.white
            else -> colors.textSecondary
        }
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            if (badgeCount > 0 && !expanded) {
                val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-5).dp)
                        .height(16.dp)
                        .widthIn(min = 16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.downloadingBlue)
                        .border(1.5.dp, colors.background, RoundedCornerShape(8.dp))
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
            } else if (showDot && !expanded) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(colors.downloadingBlue)
                )
            }
        }
        if (expanded) {
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                color = tint,
                fontSize = 15.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (badgeCount > 0) {
                val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .height(20.dp)
                        .widthIn(min = 20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.downloadingBlue)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeText,
                        color = colors.white,
                        fontSize = 10.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        style = TabularNumbers.merge(
                            TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                        )
                    )
                }
            }
        }
    }
}
