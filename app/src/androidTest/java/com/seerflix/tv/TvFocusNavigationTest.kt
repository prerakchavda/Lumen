package com.seerflix.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.seerflix.tv.feature.requests.RequestFilter
import com.seerflix.tv.feature.requests.RequestsContent
import com.seerflix.tv.feature.requests.RequestsUiState
import com.seerflix.tv.ui.theme.SeerflixTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented Android TV D-pad focus navigation test covering filter chip traversal and
 * selection semantics on real Android TV / emulator targets.
 */
@RunWith(AndroidJUnit4::class)
class TvFocusNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun requestsFilterChipsSupportDpadRightAndSelect() {
        var selected = RequestFilter.ALL
        composeRule.setContent {
            SeerflixTheme {
                RequestsContent(
                    state = RequestsUiState(
                        filter = selected,
                        isLoading = false,
                        isSeerrConfigured = true
                    ),
                    onBack = {},
                    onRefresh = {},
                    onSelectFilter = { selected = it },
                    onOpenRequestDetails = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("All").assertIsSelected()
        composeRule.onNodeWithText("All").performKeyInput {
            pressKey(Key.DirectionRight)
            pressKey(Key.DirectionCenter)
        }
        assertEquals(RequestFilter.DOWNLOADING, selected)
    }
}
