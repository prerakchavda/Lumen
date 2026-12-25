package com.seerflix.tv.feature.setup

import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AppUpdateChecker
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinDiscoveryClient
import com.seerflix.tv.core.network.JellyfinPublicSystemInfo
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrStatusDto
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.SetupCompanionServer
import com.seerflix.tv.core.player.FakeRetrofitApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** First-time setup, typed on the TV or sent from a phone. */
@OptIn(ExperimentalCoroutinesApi::class)
class SetupViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }
    private val strings = stringsForLanguage("en")
    private val jellyfin = FakeRetrofitApi("Jellyfin")
    private val seerr = FakeRetrofitApi("Seerr")
    private lateinit var prefs: SessionPreferences
    private lateinit var viewModel: SetupViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
        jellyfin.on("getPublicSystemInfo") { JellyfinPublicSystemInfo(serverName = "Living Room") }
        seerr.on("getStatus") { SeerrStatusDto(version = "3.0.1") }
        val offline = OkHttpClient.Builder().addInterceptor { throw IOException("offline") }.build()
        viewModel = SetupViewModel(
            AuthRepository(prefs, jellyfin.create<JellyfinApi>(), seerr.create<SeerrApi>()),
            JellyfinDiscoveryClient(json, broadcastAddress = LOOPBACK),
            AppUpdateChecker(offline, json),
            prefs,
            SetupCompanionServer { LOOPBACK }
        )
    }

    @After
    fun tearDown() {
        viewModel.onScreenStopped()
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `values sent from a phone fill the form and replace the spent QR code`() = runBlocking {
        val shown = awaitState { it.companionUrl != null }.companionUrl!!

        assertEquals(200, submit(shown, "jellyfinUrl=http%3A%2F%2Fjf&seerrUrl=http%3A%2F%2Fseerr&seerrApiKey=key"))

        val state = awaitState { it.companionUpdateCount == 1 }
        assertEquals("http://jf", state.jellyfinUrl)
        assertEquals("http://seerr", state.seerrUrl)
        assertEquals("key", state.seerrApiKey)
        assertEquals(strings.setupCompanionReceived, state.statusMessage)
        // The code on screen works; the one that was scanned is gone.
        assertNotEquals(shown, state.companionUrl)
        assertEquals(404, open(shown).responseCode)
        assertEquals(200, open(state.companionUrl!!).responseCode)

        // A correction sent with the new form: a blank key keeps the one entered before.
        assertEquals(200, submit(state.companionUrl, "jellyfinUrl=http%3A%2F%2Fjf2&seerrUrl=&seerrApiKey="))
        val corrected = awaitState { it.companionUpdateCount == 2 }
        assertEquals("http://jf2", corrected.jellyfinUrl)
        assertEquals("key", corrected.seerrApiKey)
        assertTrue(corrected.jellyfinOnlyMode)
    }

    @Test
    fun `the phone form is only offered while the screen is visible`() = runBlocking {
        val shown = awaitState { it.companionUrl != null }.companionUrl!!

        viewModel.onScreenStopped()
        assertNull(viewModel.uiState.value.companionUrl)
        assertTrue(runCatching { open(shown).responseCode }.exceptionOrNull() is IOException)

        viewModel.onScreenStarted()
        assertEquals(200, open(viewModel.uiState.value.companionUrl!!).responseCode)
    }

    @Test
    fun `both addresses are asked for unless Seerr is skipped`() = runBlocking {
        awaitState { it.companionUrl != null }

        viewModel.connectAndContinue { error("must not continue") }
        assertEquals(strings.setupNeedJellyfinUrl, viewModel.uiState.value.errorMessage)

        viewModel.updateJellyfinUrl("jf.example.com")
        assertNull(viewModel.uiState.value.errorMessage)
        viewModel.connectAndContinue { error("must not continue") }
        assertEquals(strings.setupNeedSeerrUrl, viewModel.uiState.value.errorMessage)

        val continued = CompletableDeferred<Unit>()
        viewModel.toggleJellyfinOnlyMode()
        viewModel.connectAndContinue { continued.complete(Unit) }
        // The last thing connecting does; the state is published before it.
        withTimeout(TIMEOUT_MS) { continued.await() }
        val connected = strings.setupConnected.format("Living Room", strings.homeJellyfinOnlyMode)
        assertEquals(connected, viewModel.uiState.value.statusMessage)
        assertTrue(seerr.callsTo("getStatus").isEmpty())
    }

    @Test
    fun `connecting saves the servers and takes the phone form down`() = runBlocking {
        val shown = awaitState { it.companionUrl != null }.companionUrl!!
        viewModel.updateJellyfinUrl("jf.example.com")
        viewModel.updateSeerrUrl("https://seerr.example.com")
        val continued = CompletableDeferred<Unit>()

        viewModel.connectAndContinue { continued.complete(Unit) }

        withTimeout(TIMEOUT_MS) { continued.await() }
        val state = viewModel.uiState.value
        assertEquals(strings.setupConnected.format("Living Room", "3.0.1"), state.statusMessage)
        assertFalse(state.isTesting)
        assertNull(state.companionUrl)
        assertTrue(runCatching { open(shown).responseCode }.exceptionOrNull() is IOException)
        assertEquals("http://jf.example.com", prefs.serverConfigFlow.first().jellyfinUrl)
    }

    @Test
    fun `a server that does not answer is reported and not saved`() = runBlocking {
        awaitState { it.companionUrl != null }
        jellyfin.on("getPublicSystemInfo") { error("connection refused") }
        viewModel.updateJellyfinUrl("typo.invalid")
        viewModel.toggleJellyfinOnlyMode()

        viewModel.connectAndContinue { error("must not continue") }

        val state = awaitState { it.errorMessage != null }
        assertEquals(strings.setupConnectionFailed.format("connection refused"), state.errorMessage)
        assertFalse(state.isTesting)
        assertFalse(prefs.serverConfigFlow.first().isJellyfinConfigured)
    }

    private suspend fun awaitState(predicate: (SetupUiState) -> Boolean): SetupUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    private fun open(url: String) = URI(url).toURL().openConnection() as HttpURLConnection

    private fun submit(formUrl: String, body: String): Int = open("${formUrl}save").run {
        doOutput = true
        outputStream.use { it.write(body.toByteArray()) }
        responseCode
    }

    private companion object {
        const val LOOPBACK = "127.0.0.1"
        const val TIMEOUT_MS = 10_000L
    }
}
