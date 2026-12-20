package com.seerflix.tv.feature.profiles

import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.PinAttemptThrottle
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Proxy
import kotlin.time.Duration.Companion.milliseconds

/**
 * The profile picker is the only thing between a child with a remote and a parent's profile,
 * the server settings and Kids Mode, so its PIN gates are exercised against the real
 * preferences store and throttle.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfilePickerViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val strings = stringsForLanguage("en")
    private var now = START_TIME_MS

    private lateinit var prefs: SessionPreferences
    private lateinit var viewModel: ProfilePickerViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) runBlocking { closeScreen() }
        Dispatchers.resetMain()
    }

    @Test
    fun `profile without a PIN signs in directly`() = runBlocking {
        val open = profile("open")
        start(open)
        val signedIn = CompletableDeferred<Unit>()

        viewModel.selectProfile(open) { signedIn.complete(Unit) }

        awaitSignal(signedIn)
        assertNull(viewModel.uiState.value.pinChallengeProfile)
        assertEquals("open", activeProfileId())
    }

    @Test
    fun `PIN-locked profile opens only with its PIN`() = runBlocking {
        val open = profile("open")
        val locked = profile("locked", pin = PARENT_PIN)
        start(locked, open)
        val signedIn = CompletableDeferred<Unit>()

        viewModel.selectProfile(locked) { signedIn.complete(Unit) }
        assertEquals("locked", viewModel.uiState.value.pinChallengeProfile?.id)
        assertFalse(viewModel.uiState.value.pinChallengeForEdit)

        enterPin(WRONG_PIN) { signedIn.complete(Unit) }
        awaitState { it.pinError == strings.profilePinIncorrect }
        assertEquals("", viewModel.uiState.value.pinEntryInput)
        assertFalse(signedIn.isCompleted)
        assertEquals("open", activeProfileId())

        enterPin(PARENT_PIN) { signedIn.complete(Unit) }
        awaitSignal(signedIn)
        assertNull(viewModel.uiState.value.pinChallengeProfile)
        assertEquals("locked", activeProfileId())
    }

    @Test
    fun `five wrong PINs lock the profile even against the right PIN`() = runBlocking {
        val locked = profile("locked", pin = PARENT_PIN)
        start(locked)
        val signedIn = CompletableDeferred<Unit>()
        viewModel.selectProfile(locked) { signedIn.complete(Unit) }

        repeat(MAX_ATTEMPTS - 1) {
            enterPin(WRONG_PIN) { signedIn.complete(Unit) }
            awaitState { it.pinError == strings.profilePinIncorrect }
            viewModel.clearPinInput()
        }
        enterPin(WRONG_PIN) { signedIn.complete(Unit) }
        val lockedOut = strings.profilePinLockedOut.format(FIRST_LOCKOUT_SECONDS)
        awaitState { it.pinError == lockedOut }

        viewModel.clearPinInput()
        enterPin(PARENT_PIN) { signedIn.complete(Unit) }
        awaitState { it.pinError == lockedOut }
        assertFalse(signedIn.isCompleted)

        now += FIRST_LOCKOUT_SECONDS * MS_PER_SECOND
        enterPin(PARENT_PIN) { signedIn.complete(Unit) }
        awaitSignal(signedIn)
        assertEquals("locked", activeProfileId())
    }

    @Test
    fun `editing a PIN-locked profile needs its PIN and does not sign in`() = runBlocking {
        val open = profile("open")
        val locked = profile("locked", pin = PARENT_PIN)
        start(locked, open)
        val signedIn = CompletableDeferred<Unit>()
        viewModel.toggleManageMode()

        viewModel.selectProfile(locked) { signedIn.complete(Unit) }
        assertTrue(viewModel.uiState.value.pinChallengeForEdit)
        assertNull(viewModel.uiState.value.editingProfile)

        enterPin(PARENT_PIN) { signedIn.complete(Unit) }
        awaitState { it.editingProfile?.id == "locked" }
        assertNull(viewModel.uiState.value.pinChallengeProfile)
        assertFalse(signedIn.isCompleted)
        assertEquals("open", activeProfileId())
    }

    @Test
    fun `editing a Kids profile needs a parent's PIN, not the child's`() = runBlocking {
        val parent = profile("parent", pin = PARENT_PIN)
        val kid = profile("kid", pin = KID_PIN, kidsMode = true)
        start(parent, kid)
        viewModel.toggleManageMode()

        viewModel.selectProfile(kid) {}
        val challenge = viewModel.uiState.value
        assertEquals("kid", challenge.pinChallengeProfile?.id)
        assertTrue(challenge.pinChallengeGuardian)
        assertTrue(challenge.pinChallengeForEdit)

        enterPin(KID_PIN) {}
        awaitState { it.pinError == strings.profilePinIncorrect }
        assertNull(viewModel.uiState.value.editingProfile)

        enterPin(PARENT_PIN) {}
        awaitState { it.editingProfile?.id == "kid" }
        assertNull(viewModel.uiState.value.pinChallengeProfile)
    }

    @Test
    fun `Kids profile is editable directly when no parent has set a PIN`() = runBlocking {
        val parent = profile("parent")
        val kid = profile("kid", kidsMode = true)
        start(parent, kid)
        viewModel.toggleManageMode()

        viewModel.selectProfile(kid) {}

        assertEquals("kid", viewModel.uiState.value.editingProfile?.id)
        assertNull(viewModel.uiState.value.pinChallengeProfile)
    }

    @Test
    fun `server settings need a parent's PIN and dismissing drops the request`() = runBlocking {
        val parent = profile("parent", pin = PARENT_PIN)
        val kid = profile("kid", kidsMode = true)
        start(parent, kid)
        var opened = 0

        viewModel.openServers { opened++ }
        assertEquals("parent", viewModel.uiState.value.pinChallengeProfile?.id)
        assertTrue(viewModel.uiState.value.pinChallengeGuardian)
        assertEquals(0, opened)

        viewModel.dismissPinChallenge()
        assertNull(viewModel.uiState.value.pinChallengeProfile)

        // A later sign-in with the same PIN must not run the abandoned "Servers" request.
        val signedIn = CompletableDeferred<Unit>()
        viewModel.selectProfile(parent) { signedIn.complete(Unit) }
        enterPin(PARENT_PIN) { signedIn.complete(Unit) }
        awaitSignal(signedIn)
        assertEquals(0, opened)

        val unlocked = CompletableDeferred<Unit>()
        viewModel.openServers { unlocked.complete(Unit) }
        enterPin(PARENT_PIN) {}
        awaitSignal(unlocked)
        assertNull(viewModel.uiState.value.pinChallengeProfile)
    }

    @Test
    fun `server settings open directly when no parent has a PIN`() = runBlocking {
        start(profile("parent"), profile("kid", kidsMode = true))
        var opened = 0

        viewModel.openServers { opened++ }

        assertEquals(1, opened)
        assertNull(viewModel.uiState.value.pinChallengeProfile)
    }

    @Test
    fun `saving a profile sets, keeps and clears its PIN`() = runBlocking {
        val open = profile("open")
        start(open)

        viewModel.saveProfilePreferences(open, newPin = PARENT_PIN, clearPin = false)
        val withPin = awaitState { it.profiles.single().hasPin }.profiles.single()
        assertFalse(withPin.pinHash.orEmpty().contains(PARENT_PIN))
        assertTrue(SessionPreferences.verifyPin(withPin.pinHash, PARENT_PIN))

        // Too short or non-numeric input is not a PIN change: the existing PIN stays.
        viewModel.saveProfilePreferences(withPin.copy(autoSkipIntro = true), newPin = "12", clearPin = false)
        val kept = awaitState { it.profiles.single().autoSkipIntro }.profiles.single()
        assertEquals(withPin.pinHash, kept.pinHash)
        viewModel.saveProfilePreferences(kept.copy(autoSkipRecap = true), newPin = "12ab", clearPin = false)
        assertEquals(withPin.pinHash, awaitState { it.profiles.single().autoSkipRecap }.profiles.single().pinHash)

        viewModel.saveProfilePreferences(kept, newPin = "", clearPin = true)
        awaitState { !it.profiles.single().hasPin }
        Unit
    }

    @Test
    fun `Servers pressed before the profiles are read still waits for the parent's PIN`() = onPausedMain {
        val parent = profile("parent", pin = PARENT_PIN)
        store(parent, profile("teen"))
        open()
        var opened = 0

        // Nothing the picker queued on the main thread has run yet, so no profile has been read.
        // Pressed twice: the second press must not queue a second run of the action.
        viewModel.openServers { opened++ }
        viewModel.openServers { opened++ }
        assertEquals(0, opened)
        assertNull(viewModel.uiState.value.pinChallengeProfile)

        val state = viewModel.uiState.first { it.pinChallengeProfile != null }
        assertEquals(parent.id, state.pinChallengeProfile?.id)
        assertEquals(0, opened)
    }

    @Test
    fun `backspace and clear edit the PIN being typed`() = runBlocking {
        val locked = profile("locked", pin = PARENT_PIN)
        start(locked)
        viewModel.selectProfile(locked) {}

        "123".forEach { viewModel.appendPinDigit(it.toString()) {} }
        assertEquals("123", viewModel.uiState.value.pinEntryInput)
        viewModel.backspacePin()
        assertEquals("12", viewModel.uiState.value.pinEntryInput)
        viewModel.clearPinInput()
        viewModel.backspacePin()
        assertEquals("", viewModel.uiState.value.pinEntryInput)

        viewModel.submitPinChallenge {}
        assertEquals(strings.profilePinInvalid, viewModel.uiState.value.pinError)
    }

    @Test
    fun `password sign-in asks for a username before calling the server`() = runBlocking {
        start(profile("open"))

        viewModel.signInWithPassword {}

        assertEquals(strings.addServerErrorUsername, viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isAuthenticating)
    }

    private suspend fun start(vararg profiles: UserProfile) {
        store(*profiles)
        open()
        awaitState { it.profiles.size == profiles.size }
    }

    private suspend fun store(vararg profiles: UserProfile) {
        profiles.forEach { prefs.upsertAndActivateProfile(it) }
    }

    private fun open() {
        viewModel = ProfilePickerViewModel(
            AuthRepository(prefs, unusedApi(), unusedApi()),
            prefs,
            PinAttemptThrottle(prefs) { now }
        )
    }

    /**
     * Runs [test] with a main thread that only moves when the test waits: nothing the picker
     * starts runs until the test suspends. Waiting inside must not use a timeout, which would run
     * on that dispatcher's virtual clock.
     */
    private fun onPausedMain(test: suspend TestScope.() -> Unit) {
        Dispatchers.setMain(StandardTestDispatcher())
        runTest(timeout = TIMEOUT_MS.milliseconds) {
            try {
                test()
            } finally {
                // Only this test's scheduler can run the picker's coroutines to their end.
                if (::viewModel.isInitialized) closeScreen()
            }
        }
    }

    private suspend fun closeScreen() {
        viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
    }

    private suspend fun enterPin(pin: String, onSignedIn: () -> Unit) {
        awaitState { it.pinEntryInput.isEmpty() }
        // Digits are ignored while the previous PIN is still being checked, and that check is
        // still finishing for an instant after its result shows: type the first digit until it lands.
        withTimeout(TIMEOUT_MS) {
            while (viewModel.uiState.value.pinEntryInput.isEmpty()) {
                viewModel.appendPinDigit(pin.take(1), onSignedIn)
                if (viewModel.uiState.value.pinEntryInput.isEmpty()) kotlinx.coroutines.delay(2)
            }
        }
        pin.drop(1).forEach { viewModel.appendPinDigit(it.toString(), onSignedIn) }
    }

    private suspend fun awaitState(predicate: (ProfilePickerUiState) -> Boolean): ProfilePickerUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    private suspend fun awaitSignal(signal: CompletableDeferred<Unit>) = withTimeout(TIMEOUT_MS) { signal.await() }

    private suspend fun activeProfileId(): String? = prefs.activeProfileFlow.first()?.id

    private fun profile(id: String, pin: String? = null, kidsMode: Boolean = false) = UserProfile(
        id = id,
        name = id,
        jellyfinUserId = "jf-$id",
        jellyfinToken = "token-$id",
        pinHash = pin?.let(SessionPreferences::hashPin),
        kidsMode = kidsMode
    )

    /** These flows never reach the network; any call is a test failure. */
    private inline fun <reified T : Any> unusedApi(): T = Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java)
    ) { _, method, _ -> error("Unexpected ${T::class.java.simpleName}.${method.name} call") } as T

    private companion object {
        const val START_TIME_MS = 1_000_000L
        const val TIMEOUT_MS = 15_000L
        const val MS_PER_SECOND = 1_000L
        const val MAX_ATTEMPTS = 5
        const val FIRST_LOCKOUT_SECONDS = 30L
        const val PARENT_PIN = "4821"
        const val KID_PIN = "1111"
        const val WRONG_PIN = "0000"
    }
}
