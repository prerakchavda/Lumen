package com.seerflix.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class TvFocusNavigationTest {
    @get:Rule val composeRule = createComposeRule()

    private fun showFilters(initial: RequestFilter) {
        composeRule.setContent {
            var selected by remember { mutableStateOf(initial) }
            SeerflixTheme {
                RequestsContent(
                    state = RequestsUiState(filter = selected, isLoading = false),
                    onBack = {},
                    onRefresh = {},
                    onSelectFilter = { selected = it },
                    onOpenRequestDetails = { _, _ -> }
                )
            }
        }
    }

    private fun chip(filter: RequestFilter) = composeRule.onNodeWithText(filter.label)

    @Test fun movingFocusDoesNotChangeSelectionUntilCenter() {
        showFilters(RequestFilter.ALL)
        chip(RequestFilter.ALL).assertIsSelected().assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        chip(RequestFilter.DOWNLOADING).assertIsFocused().assertIsNotSelected()
            .performKeyInput { pressKey(Key.DirectionCenter) }
        chip(RequestFilter.DOWNLOADING).assertIsSelected().assertIsFocused()
        chip(RequestFilter.ALL).assertIsNotSelected()
    }

    @Test fun restoredSelectionSupportsLeftAndCenter() {
        showFilters(RequestFilter.PENDING)
        chip(RequestFilter.PENDING).assertIsFocused().performKeyInput { pressKey(Key.DirectionLeft) }
        chip(RequestFilter.DOWNLOADING).assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        chip(RequestFilter.DOWNLOADING).assertIsSelected()
        chip(RequestFilter.PENDING).assertIsNotSelected()
    }
}
