package com.seerflix.tv.feature.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.ui.components.FOCUS_SETTLE_MS
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SignInForm(state: IptvUiState, viewModel: IptvViewModel, fullScreen: Boolean) {
    val colors = SeerflixTokens.colors
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { first.requestFocus() }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .then(if (fullScreen) Modifier.padding(horizontal = 64.dp, vertical = 36.dp) else Modifier)
            .widthIn(max = 760.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            S.iptvConnectTitle,
            color = colors.white,
            fontSize = if (fullScreen) 30.sp else 22.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            S.iptvConnectDesc,
            color = colors.textSecondary,
            fontSize = 15.sp,
            lineHeight = 21.sp
        )
        FormField(
            state.formServer,
            viewModel::updateServer,
            S.iptvServerAddress,
            "http://line.example.com:8080",
            KeyboardType.Uri,
            focusRequester = first
        )
        FormField(state.formUsername, viewModel::updateUsername, S.iptvUsername, "")
        FormField(
            state.formPassword,
            viewModel::updatePassword,
            S.iptvPassword,
            "",
            KeyboardType.Password,
            isPassword = true
        )
        FormField(state.formUserAgent, viewModel::updateUserAgent, S.iptvUserAgent, S.iptvUserAgentHint)
        state.formError?.let { Text(it, color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        ActionButton(if (state.signingIn) S.iptvChecking else S.iptvSignIn, primary = true, onClick = viewModel::signIn)
    }
}

@Composable
internal fun AccountDialog(state: IptvUiState, viewModel: IptvViewModel) {
    val colors = SeerflixTokens.colors
    var editing by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    if (showHidden) {
        HiddenCategoriesDialog(
            hidden = state.hiddenCategories,
            onUnhide = viewModel::unhideCategory,
            onDismiss = { showHidden = false }
        )
    }
    SideDrawerDialog(onDismiss = { viewModel.showAccount(false) }, width = 480.dp) {
        LaunchedEffect(editing) {
            delay(FOCUS_SETTLE_MS)
            if (!editing) runCatching { first.requestFocus() }
        }
        if (editing) {
            SignInForm(state, viewModel, fullScreen = false)
            ActionButton(S.iptvCancel, primary = false, modifier = Modifier.fillMaxWidth()) { editing = false }
            return@SideDrawerDialog
        }
        DialogHeader(AppStrings.current.iptvSettingsHeader, colors.accent)
        Text(S.iptvAccountTitle, color = TiviPalette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TiviPalette.hairline))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TiviPalette.cardSurface)
                .border(1.dp, TiviPalette.hairline, RoundedCornerShape(10.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                state.formServer,
                color = TiviPalette.textSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                S.iptvUser.format(state.formUsername),
                color = TiviPalette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            state.accountInfo?.let { info ->
                val expiry = info.expiresAtEpochSec?.let {
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it * MS_PER_SECOND))
                } ?: S.iptvNever
                Text(
                    S.iptvStatusExpires.format(info.status, expiry),
                    color = TiviPalette.textSecondary,
                    fontSize = 13.sp
                )
                if (info.maxConnections != null) {
                    Text(
                        S.iptvConnections.format(info.activeConnections ?: 0, info.maxConnections),
                        color = TiviPalette.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ToggleRow(
                S.iptvHideAdult,
                checked = state.hideAdult,
                modifier = Modifier.focusRequester(first),
                onToggle = { viewModel.setHideAdult(!state.hideAdult) }
            )
            ToggleRow(
                S.iptvPreviewSetting,
                checked = state.previewEnabled,
                description = S.iptvPreviewSettingDesc,
                onToggle = { viewModel.setPreviewEnabled(!state.previewEnabled) }
            )
            ActionButton(
                S.iptvHiddenCategories.format(state.hiddenCategories.size),
                primary = false,
                modifier = Modifier.fillMaxWidth()
            ) {
                showHidden = true
            }
            Text(S.iptvCategoryHint, color = TiviPalette.textMuted, fontSize = 12.sp)
            ActionButton(S.iptvChangeLogin, primary = false, modifier = Modifier.fillMaxWidth()) { editing = true }
            ActionButton(S.iptvSignOut, primary = false, modifier = Modifier.fillMaxWidth()) { viewModel.signOut() }
        }
        ActionButton(S.iptvClose, primary = true, modifier = Modifier.fillMaxWidth()) { viewModel.showAccount(false) }
    }
}

// ---- Small building blocks ------------------------------------------------------------------------------

@Composable
private fun DialogHeader(title: String, color: androidx.compose.ui.graphics.Color) {
    Text(text = title.uppercase(), color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
}
