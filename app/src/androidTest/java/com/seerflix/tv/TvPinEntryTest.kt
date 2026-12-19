package com.seerflix.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.seerflix.tv.feature.profiles.PinEntryCard
import com.seerflix.tv.ui.theme.SeerflixTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PIN_LENGTH = 4
private const val FILLED_DOT = "●"

/** The PIN pad guards profiles and server settings, and has to work from a D-pad alone. */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class TvPinEntryTest {
    @get:Rule val composeRule = createComposeRule()

    private var pin by mutableStateOf("")
    private var dismissed = false

    private fun showPinPad(error: String? = null) {
        composeRule.setContent {
            SeerflixTheme {
                PinEntryCard(
                    profileName = "Sam",
                    pinInput = pin,
                    errorMessage = error,
                    onDigit = { if (pin.length < PIN_LENGTH) pin += it },
                    onBackspace = { pin = pin.dropLast(1) },
                    onClear = { pin = "" },
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun press(keys: List<Key>) = keys.forEach { key ->
        composeRule.onRoot().performKeyInput { pressKey(key) }
        composeRule.waitForIdle()
    }

    private fun assertFilledDots(count: Int) =
        composeRule.onAllNodesWithText(FILLED_DOT).assertCountEquals(count)

    @Test fun focusStartsOnOneAndTheDpadTypesDigits() {
        showPinPad()
        composeRule.onNodeWithText("Enter PIN for Sam").assertIsDisplayed()
        composeRule.onNodeWithText("1").assertIsFocused()

        press(listOf(Key.DirectionCenter, Key.DirectionRight, Key.DirectionCenter))
        press(listOf(Key.DirectionDown, Key.DirectionCenter))

        composeRule.onNodeWithText("5").assertIsFocused()
        composeRule.runOnIdle { assertEquals("125", pin) }
        assertFilledDots(3)
    }

    @Test fun backspaceAndClearAreReachableWithTheDpad() {
        pin = "12"
        showPinPad()

        press(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        composeRule.onNodeWithText("CLR").assertIsFocused()
        press(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionCenter))
        composeRule.runOnIdle { assertEquals("1", pin) }
        assertFilledDots(1)

        press(listOf(Key.DirectionLeft, Key.DirectionLeft, Key.DirectionCenter))
        composeRule.runOnIdle { assertEquals("", pin) }
        assertFilledDots(0)
    }

    @Test fun aRemoteWithNumberKeysTypesWithoutMovingFocus() {
        showPinPad()

        press(listOf(Key.Seven, Key.Zero, Key.Backspace, Key.Nine))

        composeRule.runOnIdle { assertEquals("79", pin) }
        composeRule.onNodeWithText("1").assertIsFocused()
    }

    @Test fun aWrongPinMessageShowsAndCancelDismisses() {
        showPinPad(error = "Incorrect PIN")
        composeRule.onNodeWithText("Incorrect PIN").assertIsDisplayed()

        press(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        composeRule.onNodeWithText("Cancel").assertIsFocused()
        press(listOf(Key.DirectionCenter))

        composeRule.runOnIdle { assertTrue(dismissed) }
    }
}
