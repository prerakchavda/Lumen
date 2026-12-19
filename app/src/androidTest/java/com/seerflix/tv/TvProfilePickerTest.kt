package com.seerflix.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.feature.profiles.ProfilePickerContent
import com.seerflix.tv.feature.profiles.ProfilePickerUiState
import com.seerflix.tv.feature.setup.SetupContent
import com.seerflix.tv.feature.setup.SetupUiState
import com.seerflix.tv.ui.theme.SeerflixTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The first two screens a household sees: connecting to the server and picking who is watching. */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class TvProfilePickerTest {
    @get:Rule val composeRule = createComposeRule()

    private val sam = profile("sam", "Sam")
    private val alex = profile("alex", "Alex")
    private var state by mutableStateOf(ProfilePickerUiState())
    private val selected = mutableListOf<String>()
    private var addProfileOpened = false
    private var typedPin = ""

    private fun showPicker(initial: ProfilePickerUiState) {
        state = initial
        composeRule.setContent {
            SeerflixTheme {
                ProfilePickerContent(
                    state = state,
                    onOpenSettings = {},
                    onSelectProfile = { selected += it.id },
                    onOpenAddProfile = { addProfileOpened = true },
                    onCloseAuthDialog = {},
                    onUpdateUsername = {},
                    onUpdatePassword = {},
                    onSignInWithPassword = {},
                    onToggleAuthMode = {},
                    onAppendPinDigit = { typedPin += it }
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun press(keys: List<Key>) = keys.forEach { key ->
        composeRule.onRoot().performKeyInput { pressKey(key) }
        composeRule.waitForIdle()
    }

    @Test fun theFirstProfileIsFocusedAndRightMovesToTheNext() {
        showPicker(ProfilePickerUiState(profiles = listOf(sam, alex)))
        composeRule.onNodeWithText("Who's watching?").assertIsDisplayed()

        press(listOf(Key.DirectionCenter, Key.DirectionRight, Key.DirectionCenter))

        composeRule.runOnIdle { assertEquals(listOf("sam", "alex"), selected) }
        assertFalse(addProfileOpened)
    }

    @Test fun addProfileSitsAfterTheLastProfile() {
        showPicker(ProfilePickerUiState(profiles = listOf(sam, alex)))

        press(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionCenter))

        composeRule.runOnIdle {
            assertTrue(addProfileOpened)
            assertTrue(selected.isEmpty())
        }
    }

    @Test fun withNoProfilesAddProfileIsFocused() {
        showPicker(ProfilePickerUiState())

        press(listOf(Key.DirectionCenter))

        composeRule.runOnIdle { assertTrue(addProfileOpened) }
    }

    @Test fun aLockedProfileAsksForItsPinAndTakesNumberKeys() {
        showPicker(ProfilePickerUiState(profiles = listOf(sam, alex), pinChallengeProfile = sam))
        composeRule.onNodeWithText("Enter PIN for Sam").assertIsDisplayed()

        // The PIN pad is a dialog with its own window, so keys go to the focused key, not the root.
        listOf(Key.Four, Key.Two).forEach { key ->
            composeRule.onNodeWithText("1").performKeyInput { pressKey(key) }
            composeRule.waitForIdle()
        }

        composeRule.runOnIdle {
            assertEquals("42", typedPin)
            assertTrue(selected.isEmpty())
        }
    }

    @Test fun setupStartsOnConnectAndShowsAConnectionError() {
        var connects = 0
        composeRule.setContent {
            SeerflixTheme {
                SetupContent(
                    state = SetupUiState(errorMessage = "Server unreachable"),
                    onJellyfinUrlChange = {},
                    onSeerrUrlChange = {},
                    onConnectClick = { connects++ }
                )
            }
        }
        composeRule.waitForIdle()
        // Connect is at the bottom of a scrolling column and the error sits just above it: both
        // have to be on screen, or a failed connection looks like nothing happened.
        press(listOf(Key.DirectionCenter))
        composeRule.runOnIdle { assertEquals("Connect did not have focus", 1, connects) }
        val error = composeRule.onNodeWithText("Server unreachable").fetchSemanticsNode()
        val connect = composeRule.onNodeWithText("Connect & Continue").fetchSemanticsNode()
        val root = composeRule.onRoot().fetchSemanticsNode().size
        val where = "error at ${error.positionInRoot} size ${error.size}, " +
            "connect at ${connect.positionInRoot} size ${connect.size}, root $root"
        // Fully on screen: a clipped node reports a visible height smaller than its own.
        assertTrue("Connect is cut off: $where", connect.boundsInWindow.height >= connect.size.height - 1f)
        assertTrue("The error is cut off: $where", error.boundsInWindow.height >= error.size.height - 1f)
    }

    @Test fun connectStaysOnScreenWhenAnErrorAppearsAboveIt() {
        var state by mutableStateOf(SetupUiState())
        composeRule.setContent {
            SeerflixTheme {
                SetupContent(
                    state = state,
                    onJellyfinUrlChange = {},
                    onSeerrUrlChange = {},
                    onConnectClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        // A failed connection inserts its message above Connect and pushes the button down.
        composeRule.runOnIdle {
            state = state.copy(
                errorMessage = "Connection failed: Unable to resolve host \"jellyfin.example.invalid\": " +
                    "No address associated with hostname"
            )
        }
        composeRule.waitForIdle()
        val connect = composeRule.onNodeWithText("Connect & Continue").fetchSemanticsNode()
        val where = "connect at ${connect.positionInRoot} size ${connect.size}, visible ${connect.boundsInWindow}"
        assertTrue("Connect is cut off: $where", connect.boundsInWindow.height >= connect.size.height - 1f)
    }

    private fun profile(id: String, name: String) =
        UserProfile(id = id, name = name, jellyfinUserId = "user-$id", jellyfinToken = "")
}
