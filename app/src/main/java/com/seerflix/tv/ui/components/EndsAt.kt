package com.seerflix.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.seerflix.tv.core.i18n.AppStrings
import com.seerflix.tv.core.model.MS_PER_MINUTE
import kotlinx.coroutines.delay
import java.util.Date

/**
 * "Ends at 10:42 PM" for something with [remainingMs] left at [speed], in the TV's 12 / 24-hour
 * setting; refreshed every minute. Null when nothing is left.
 */
@Composable
fun rememberEndsAtLabel(remainingMs: Long, speed: Float = 1f): String? {
    if (remainingMs <= 0L) return null
    val context = LocalContext.current
    val strings = AppStrings.current
    val nowMs by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(MS_PER_MINUTE - System.currentTimeMillis() % MS_PER_MINUTE)
            value = System.currentTimeMillis()
        }
    }
    val endMs = nowMs + (remainingMs / speed.coerceAtLeast(0.25f)).toLong()
    return strings.playerEndsAt.format(android.text.format.DateFormat.getTimeFormat(context).format(Date(endMs)))
}
