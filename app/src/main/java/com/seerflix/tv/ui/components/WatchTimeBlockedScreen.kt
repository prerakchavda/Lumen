package com.seerflix.tv.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.MoreTime
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.MS_PER_SECOND
import com.seerflix.tv.core.player.WatchTimeGrantor
import com.seerflix.tv.feature.profiles.PinEntryCard
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen "time's up" / "it's bedtime" message (watch-time limits) with a way back and, when
 * [onGrant] is given, "+15 min" / "+30 min" buttons that ask for a parent's PIN.
 */
@Composable
fun WatchTimeBlockedScreen(
    message: String,
    onBack: () -> Unit,
    onGrant: (suspend (pin: String, minutes: Int) -> WatchTimeGrantor.Result)? = null
) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val backFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var grantMinutes by remember { mutableStateOf<Int?>(null) }
    var pin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    LaunchedEffect(grantMinutes) {
        if (grantMinutes != null) return@LaunchedEffect
        delay(FOCUS_SETTLE_MS)
        runCatching { backFocus.requestFocus() }
    }
    BackHandler {
        if (grantMinutes != null) {
            grantMinutes = null
            pin = ""
            pinError = null
        } else {
            onBack()
        }
    }
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val minutes = grantMinutes
        if (minutes != null && onGrant != null) {
            PinEntryCard(
                profileName = strings.profileParentPinName,
                pinInput = pin,
                errorMessage = pinError,
                onDigit = { digit ->
                    if (checking || pin.length >= 4) return@PinEntryCard
                    pin += digit
                    pinError = null
                    if (pin.length == 4) {
                        checking = true
                        val entered = pin
                        scope.launch {
                            when (val result = onGrant(entered, minutes)) {
                                WatchTimeGrantor.Result.Granted -> grantMinutes = null
                                WatchTimeGrantor.Result.WrongPin -> pinError = strings.profilePinIncorrect
                                is WatchTimeGrantor.Result.LockedOut -> {
                                    val seconds = (result.remainingMs + MS_PER_SECOND - 1) / MS_PER_SECOND
                                    pinError = strings.profilePinLockedOut.format(seconds)
                                }
                            }
                            pin = ""
                            checking = false
                        }
                    }
                },
                onBackspace = { if (!checking) pin = pin.dropLast(1) },
                onClear = { if (!checking) pin = "" },
                onDismiss = {
                    grantMinutes = null
                    pin = ""
                    pinError = null
                }
            )
            return@Box
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(horizontal = 96.dp)
        ) {
            Icon(Icons.Filled.Bedtime, contentDescription = null, tint = colors.textSecondary)
            Text(message, color = colors.white, fontSize = 18.sp, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HeroPillButton(
                    text = strings.commonBack,
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    isPrimary = true,
                    onClick = onBack,
                    modifier = Modifier.focusRequester(backFocus)
                )
                if (onGrant != null) {
                    WatchTimeGrantor.GRANT_CHOICES_MINUTES.forEach { m ->
                        HeroPillButton(
                            text = strings.watchGrantMore.format(m),
                            icon = Icons.Filled.MoreTime,
                            isPrimary = false,
                            onClick = { grantMinutes = m }
                        )
                    }
                }
            }
            if (onGrant != null) {
                Text(strings.watchGrantHint, color = colors.textMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
