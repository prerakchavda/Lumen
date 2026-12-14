package com.seerflix.tv.feature.player

import android.view.KeyEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.seerflix.tv.core.model.SleepTimerOption
import com.seerflix.tv.core.model.VideoResizeMode
import com.seerflix.tv.feature.settings.localized
import com.seerflix.tv.core.i18n.UiStrings
import com.seerflix.tv.core.model.AssSubtitleMode
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.QualityPreset
import kotlinx.coroutines.flow.first

/** A playing live stream stuck buffering this long is reopened. */
internal const val LIVE_STALL_MS = 8_000L
/** Before the first frame: how long a channel may take to open before it counts as stuck. */
internal const val LIVE_FIRST_FRAME_STALL_MS = 12_000L
internal const val SUBTITLE_OFFSET_RELOAD_DEBOUNCE_MS = 800L
internal const val SCRUB_SEEK_DEBOUNCE_MS = 300L
/** How long the end of a movie waits for its "More Like This" titles before leaving the player. */
internal const val POST_PLAY_WAIT_MS = 4_000L
/** Keys the post-play row handles itself instead of the player's hidden-controls shortcuts. */
internal val POST_PLAY_NAV_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER
)
/** How long a pause lasts with no key presses before the "You're watching" screen appears. */
internal const val PAUSE_INFO_DELAY_MS = 8_000L
/** Previous restarts the current title after this much playback, otherwise goes to the previous item. */
internal const val PREVIOUS_RESTARTS_AFTER_MS = 5_000L
/** SyncPlay: skip a corrective seek when already this close to the group position. */
internal const val SYNCPLAY_DRIFT_TOLERANCE_MS = 300L
internal const val ASS_TICK_MS = 100L
internal const val PROGRESS_REPORT_INTERVAL_MS = 10_000L

internal val OSD_TOP_SCRIM = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent))
internal val OSD_BOTTOM_SCRIM = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))

internal fun QualityPreset.localized(s: UiStrings): String = when (this) {
    QualityPreset.AUTO -> s.qualityAuto
    else -> label
}

internal fun AssSubtitleMode.localized(s: UiStrings): String = when (this) {
    AssSubtitleMode.STYLED -> s.assStyled
    AssSubtitleMode.BURN_IN -> s.assBurnIn
    AssSubtitleMode.PLAIN -> s.assPlain
}

internal fun FrameRateMatchMode.localized(s: UiStrings): String = when (this) {
    FrameRateMatchMode.OFF -> s.optionOff
    FrameRateMatchMode.SEAMLESS_ONLY -> s.frameRateSeamless
    FrameRateMatchMode.ALWAYS -> s.frameRateAlways
}

internal fun VideoResizeMode.localized(s: UiStrings): String = when (this) {
    VideoResizeMode.FIT -> s.resizeModeFit
    VideoResizeMode.FILL -> s.resizeModeFill
    VideoResizeMode.STRETCH -> s.resizeModeStretch
}

internal fun SleepTimerOption.localized(s: UiStrings, isLiveTv: Boolean = false): String = when (this) {
    SleepTimerOption.OFF -> s.optionOff
    SleepTimerOption.MIN_15 -> s.sleepTimerMinutesShort.format(15)
    SleepTimerOption.MIN_30 -> s.sleepTimerMinutesShort.format(30)
    SleepTimerOption.MIN_45 -> s.sleepTimerMinutesShort.format(45)
    SleepTimerOption.MIN_60 -> s.sleepTimerMinutesShort.format(60)
    SleepTimerOption.END_OF_VIDEO -> if (isLiveTv) s.sleepTimerEndOfProgramme else s.sleepTimerEndOfVideo
}

internal fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
