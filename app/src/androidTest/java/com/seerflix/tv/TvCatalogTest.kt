package com.seerflix.tv

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.seerflix.tv.core.model.CatalogRow
import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.model.RowStyle
import com.seerflix.tv.core.model.UnifiedMediaItem
import com.seerflix.tv.feature.home.CatalogRowSection
import com.seerflix.tv.ui.theme.SeerflixTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

private const val ROW_SIZE = 100
private const val SCROLL_STEPS = 12
private const val PERCENTILE = 0.95

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
class TvCatalogTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val titles = List(ROW_SIZE) {
        UnifiedMediaItem(id = it.toString(), mediaType = MediaType.MOVIE, title = "Movie $it")
    }

    @Test fun scrollPastTheFirstScreenAndOpenTheFocusedMovie() {
        val first = FocusRequester()
        var focused: String? = null
        var opened: String? = null
        val row = CatalogRow("sample", "Sample", RowStyle.POSTER, listOf(titles.first()) + titles)
        rule.setContent {
            SeerflixTheme {
                CatalogRowSection(
                    row = row,
                    onItemFocus = { focused = it.id },
                    onItemClick = { opened = it.id },
                    onContinueWatchingOptions = {},
                    onPosterOptions = {},
                    firstCardFocusRequester = first
                )
            }
        }
        rule.runOnIdle { first.requestFocus() }
        rule.runOnIdle { assertEquals("0", focused) }
        val durations = mutableListOf<Long>()
        val frames = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (duration > 0) durations.add(duration)
        }
        val window = rule.activity.window
        rule.runOnIdle { window.addOnFrameMetricsAvailableListener(frames, Handler(Looper.getMainLooper())) }
        try {
            repeat(SCROLL_STEPS) { step ->
                rule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
                rule.runOnIdle { assertEquals((step + 1).toString(), focused) }
            }
            rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
            rule.runOnIdle { assertEquals(SCROLL_STEPS.toString(), opened) }
        } finally {
            rule.runOnIdle {
                window.removeOnFrameMetricsAvailableListener(frames)
                if (durations.isNotEmpty()) {
                    val p95 = durations.sorted()[(durations.lastIndex * PERCENTILE).toInt()]
                    Log.i("LumenPerf", "Catalog frames=${durations.size} p95Ms=${TimeUnit.NANOSECONDS.toMillis(p95)}")
                }
            }
        }
    }
}
