package com.seerflix.tv.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.ui.theme.SeerflixTokens
import kotlinx.coroutines.delay

/** Full-screen "time's up" / "it's bedtime" message with only a way back (watch-time limits). */
@Composable
fun WatchTimeBlockedScreen(message: String, onBack: () -> Unit) {
    val colors = SeerflixTokens.colors
    val strings = AppStrings.current
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { backFocus.requestFocus() }
    }
    BackHandler(onBack = onBack)
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(horizontal = 96.dp)
        ) {
            Icon(Icons.Filled.Bedtime, contentDescription = null, tint = colors.textSecondary)
            Text(message, color = colors.white, fontSize = 18.sp, textAlign = TextAlign.Center)
            HeroPillButton(
                text = strings.commonBack,
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                isPrimary = true,
                onClick = onBack,
                modifier = Modifier.focusRequester(backFocus)
            )
        }
    }
}
