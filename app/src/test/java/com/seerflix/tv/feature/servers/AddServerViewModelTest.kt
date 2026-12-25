package com.seerflix.tv.feature.servers

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.ServerAccountRepository
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.DiscoveredServer
import com.seerflix.tv.core.model.JellyfinServer
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinAuthRequest
import com.seerflix.tv.core.network.JellyfinAuthResult
import com.seerflix.tv.core.network.JellyfinDiscoveryClient
import com.seerflix.tv.core.network.JellyfinPublicSystemInfo
import com.seerflix.tv.core.network.JellyfinQuickConnectState
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.JellyfinUserDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.SetupCompanionServer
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
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response
import java.lang.reflect.Proxy
import java.net.HttpURLConnection
import java.net.URI

/**
 * Adding a friend's server: the address has to answer as a Jellyfin server that is not the home
 * server, and only a successful sign-in may leave an account behind.
 *
 * Every test opens the screen the way "Sign in again" does (an already saved server), because a
 * fresh "Add server" broadcasts on the LAN to find servers as soon as it opens. The address step is
 * reached from there with Back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddServerViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val strings = stringsForLanguage("en")

    /** Virtual clock for the Quick Connect polling. */
    private val dispatcher = UnconfinedTestDispatcher()

    /** Answers of the home server and of the server being added, by API method. */
    private val home = mutableMapOf<String, (Array<Any?>) -> Any?>()
    private val friend = mutableMapOf<String, (Array<Any?>) -> Any?>()

    private lateinit var prefs: SessionPreferences
    private lateinit var viewModel: AddServerViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
        home["getPublicSystemInfo"] = { JellyfinPublicSystemInfo(serverName = "Home", id = "home-install") }
        friend["getPublicSystemInfo"] = { JellyfinPublicSystemInfo(serverName = "Friend's Jellyfin", id = "friend-1") }
    }

    @After
    fun tearDown() {
        // The address step offers a phone form on the LAN; it must not outlive the test.
        if (::viewModel.isInitialized) {
            viewModel.onScreenStopped()
            viewModel.viewModelScope.cancel()
        }
        Dispatchers.resetMain()
    }

    @Test
    fun `signing in again opens the sign-in step for that server with the profile's name`() = runBlocking {
        start()

        val state = viewModel.uiState.value
        assertEquals(AddServerStep.SIGN_IN, state.step)
        assertTrue(state.isReSignIn)
        assertEquals(FRIEND_ID, state.server?.id)
        assertEquals(FRIEND_URL, state.remoteUrl)
        assertEquals(PROFILE_NAME, state.username)
        assertEquals("", state.password)
        // No phone form and no LAN scan: the address is already known.
        assertNull(state.companionUrl)
        assertFalse(state.isScanning)
    }

    @Test
    fun `an address typed without a scheme is tidied up and leads to sign-in`() = runBlocking {
        startAtAddress()
        viewModel.updateRemoteUrl(" friend2.example.org:8096/ ")
        viewModel.updateLocalUrl("192.168.1.80:8096")
        viewModel.toggleTrustSelfSigned()

        viewModel.testAddress()

        val state = awaitState { it.step == AddServerStep.SIGN_IN }
        val server = state.server!!
        assertEquals("http://friend2.example.org:8096", server.remoteUrl)
        assertEquals("http://192.168.1.80:8096", server.localUrl)
        assertTrue(server.trustSelfSignedCerts)
        assertEquals("Friend's Jellyfin", server.name)
        assertNotEquals(FRIEND_ID, server.id)
        assertFalse(state.isBusy)
        assertNull(state.errorMessage)
        // Reachable for the sign-in request, but not saved until that succeeds.
        assertEquals(server, prefs.serverById(server.id))
        assertFalse(prefs.extraServers.any { it.id == server.id })
    }

    @Test
    fun `reaching sign-in takes the phone form off the screen`() = runBlocking {
        startAtAddress()
        assertNotNull(viewModel.uiState.value.companionUrl)
        viewModel.updateRemoteUrl("friend2.example.org:8096")

        viewModel.testAddress()

        assertNull(awaitState { it.step == AddServerStep.SIGN_IN }.companionUrl)
    }

    @Test
    fun `a server found on the network is added by its LAN address only`() = runBlocking {
        startAtAddress()
        viewModel.updateLocalUrl("192.168.1.80:8096")

        viewModel.selectDiscoveredServer(DiscoveredServer("found-1", "Den", "http://192.168.1.90:8096"))
        assertEquals("http://192.168.1.90:8096", viewModel.uiState.value.remoteUrl)
        assertEquals("", viewModel.uiState.value.localUrl)

        viewModel.testAddress()
        val server = awaitState { it.step == AddServerStep.SIGN_IN }.server!!
        assertEquals("http://192.168.1.90:8096", server.remoteUrl)
        assertEquals("", server.localUrl)
    }

    @Test
    fun `an empty address is refused before anything is contacted`() = runBlocking {
        friend["getPublicSystemInfo"] = { error("must not be contacted") }
        startAtAddress()
        viewModel.updateRemoteUrl("   ")

        viewModel.testAddress()

        val state = awaitState { it.errorMessage != null }
        assertEquals("Enter the server's address", state.errorMessage)
        assertEquals(AddServerStep.ADDRESS, state.step)
        assertFalse(state.isBusy)
        assertNull(state.server)
    }

    @Test
    fun `the home server cannot be added a second time`() = runBlocking {
        startAtAddress()

        // By the address it is already configured with...
        viewModel.updateRemoteUrl(HOME_URL)
        viewModel.testAddress()
        val byAddress = awaitState { it.errorMessage != null }
        assertEquals(HOME_SERVER_MESSAGE, byAddress.errorMessage)
        assertEquals(AddServerStep.ADDRESS, byAddress.step)

        // ...and by another address that turns out to be the same Jellyfin installation.
        friend["getPublicSystemInfo"] = { JellyfinPublicSystemInfo(serverName = "Home", id = "home-install") }
        viewModel.updateRemoteUrl("https://home.example.org")
        assertNull(viewModel.uiState.value.errorMessage)
        viewModel.testAddress()
        val byIdentity = awaitState { it.errorMessage != null }
        assertEquals(HOME_SERVER_MESSAGE, byIdentity.errorMessage)
        assertEquals(AddServerStep.ADDRESS, byIdentity.step)
        assertEquals(listOf(FRIEND_ID), prefs.extraServers.map { it.id })
    }

    @Test
    fun `an address that does not answer stays on the address step with the reason`() = runBlocking {
        startAtAddress()
        friend["getPublicSystemInfo"] = { error("HTTP 502 Bad Gateway") }
        viewModel.updateRemoteUrl("http://typo.invalid")

        viewModel.testAddress()

        val state = awaitState { it.errorMessage != null }
        assertEquals(strings.errorHttpServer.format(HTTP_BAD_GATEWAY), state.errorMessage)
        assertEquals(AddServerStep.ADDRESS, state.step)
        assertFalse(state.isBusy)
        assertNull(state.server)

        // Editing the address clears the old error.
        viewModel.updateRemoteUrl("http://typo.invalid:8096")
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `an address that is already added reuses that server instead of a second entry`() = runBlocking {
        startAtAddress()
        viewModel.updateRemoteUrl("friend.example.org/")

        viewModel.testAddress()

        assertEquals(FRIEND_ID, awaitState { it.step == AddServerStep.SIGN_IN }.server?.id)
    }

    @Test
    fun `signing in to a new server saves it with the account and finishes`() = runBlocking {
        var request: JellyfinAuthRequest? = null
        friend["authenticateByName"] = { args ->
            request = args[0] as JellyfinAuthRequest
            JellyfinAuthResult(JellyfinUserDto(id = "friend-user", name = "Sam"), "fixture-access")
        }
        startAtAddress()
        viewModel.updateRemoteUrl("friend2.example.org")
        viewModel.testAddress()
        val server = awaitState { it.step == AddServerStep.SIGN_IN }.server!!
        viewModel.updateUsername("  Sam ")
        viewModel.updatePassword("fixture-pass")

        viewModel.signIn()

        val done = awaitState { it.step == AddServerStep.DONE }
        assertEquals("", done.password)
        assertFalse(done.isBusy)
        assertNull(done.errorMessage)
        assertEquals(JellyfinAuthRequest(username = "Sam", password = "fixture-pass"), request)
        assertTrue(prefs.extraServers.any { it.id == server.id && it.remoteUrl == "http://friend2.example.org" })
        assertEquals("fixture-access", prefs.tokenFor(server.id))
        assertEquals("friend-user", prefs.userIdFor(server.id))
    }

    @Test
    fun `signing in again replaces the stored account of that server`() = runBlocking {
        friend["authenticateByName"] = {
            JellyfinAuthResult(JellyfinUserDto(id = "friend-user", name = PROFILE_NAME), "fixture-access-2")
        }
        start()
        viewModel.updatePassword("fixture-pass")

        viewModel.signIn()

        awaitState { it.step == AddServerStep.DONE }
        assertEquals("fixture-access-2", prefs.tokenFor(FRIEND_ID))
        assertEquals(listOf(FRIEND_ID), prefs.extraServers.map { it.id })
    }

    @Test
    fun `a rejected password is cleared and nothing is saved`() = runBlocking {
        friend["authenticateByName"] = { throw httpError(HTTP_UNAUTHORIZED) }
        start()
        viewModel.updatePassword("fixture-wrong")

        viewModel.signIn()

        val rejected = awaitState { it.errorMessage != null }
        assertEquals("credentials", rejected.errorMessage)
        assertEquals("", rejected.password)
        assertEquals(AddServerStep.SIGN_IN, rejected.step)
        assertFalse(rejected.isBusy)
        assertNull(prefs.tokenFor(FRIEND_ID))

        // Any other failure is shown as what it is, not as a wrong password.
        friend["authenticateByName"] = { throw httpError(HTTP_BAD_GATEWAY) }
        viewModel.updatePassword("fixture-pass")
        assertNull(viewModel.uiState.value.errorMessage)
        viewModel.signIn()
        val failed = awaitState { it.errorMessage != null }
        assertEquals(strings.errorHttpServer.format(HTTP_BAD_GATEWAY), failed.errorMessage)
        assertEquals("", failed.password)
    }

    @Test
    fun `sign-in asks for a username before calling the server`() = runBlocking {
        friend["authenticateByName"] = { error("must not be contacted") }
        start()
        viewModel.updateUsername("  ")

        viewModel.signIn()

        assertEquals("username", viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isBusy)
        assertEquals(AddServerStep.SIGN_IN, viewModel.uiState.value.step)
    }

    @Test
    fun `Quick Connect shows a code and finishes once it is approved`() = runBlocking {
        var polls = 0
        friend["initiateQuickConnect"] = { JellyfinQuickConnectState(secret = QC_SECRET, code = QC_CODE) }
        friend["checkQuickConnect"] = { args ->
            assertEquals(QC_SECRET, args[0])
            polls++
            JellyfinQuickConnectState(secret = QC_SECRET, code = QC_CODE, authenticated = polls >= 2)
        }
        friend["authenticateWithQuickConnect"] = {
            JellyfinAuthResult(JellyfinUserDto(id = "friend-user", name = PROFILE_NAME), "fixture-access-qc")
        }
        start()

        viewModel.startQuickConnect()
        val waiting = awaitState { it.step == AddServerStep.QUICK_CONNECT }
        assertEquals(QC_CODE, waiting.quickConnectCode)
        assertFalse(waiting.isBusy)
        assertEquals(0, polls)

        // Not approved at the first poll: the code stays up.
        advancePoll()
        assertEquals(1, polls)
        assertEquals(AddServerStep.QUICK_CONNECT, viewModel.uiState.value.step)

        advancePoll()
        val done = awaitState { it.step == AddServerStep.DONE }
        assertNull(done.quickConnectCode)
        assertEquals("fixture-access-qc", prefs.tokenFor(FRIEND_ID))
    }

    @Test
    fun `Quick Connect gives up after repeated failures, not after a single one`() = runBlocking {
        var polls = 0
        friend["initiateQuickConnect"] = { JellyfinQuickConnectState(secret = QC_SECRET, code = QC_CODE) }
        friend["checkQuickConnect"] = {
            polls++
            // One answer in between starts the count again.
            if (polls != 3) throw httpError(HTTP_BAD_GATEWAY)
            JellyfinQuickConnectState(secret = QC_SECRET, code = QC_CODE)
        }
        start()
        viewModel.startQuickConnect()
        awaitState { it.step == AddServerStep.QUICK_CONNECT }

        repeat(8) { advancePoll() }
        assertEquals(AddServerStep.QUICK_CONNECT, viewModel.uiState.value.step)

        repeat(5) { advancePoll() }
        val state = viewModel.uiState.value
        assertEquals(9, polls)
        assertEquals(AddServerStep.SIGN_IN, state.step)
        assertEquals("quickconnect_expired", state.errorMessage)
        assertNull(state.quickConnectCode)
    }

    @Test
    fun `an address sent from a phone replaces the spent QR code`() = runBlocking {
        startAtAddress()
        val shown = viewModel.uiState.value.companionUrl!!

        val sent = (URI("${shown}save").toURL().openConnection() as HttpURLConnection).run {
            doOutput = true
            outputStream.use { it.write("jellyfinUrl=http%3A%2F%2Ffriend2".toByteArray()) }
            responseCode
        }

        assertEquals(200, sent)
        val state = awaitState { it.companionUpdateCount == 1 }
        assertEquals("http://friend2", state.remoteUrl)
        assertNotEquals(shown, state.companionUrl)
        val fresh = URI(state.companionUrl!!).toURL().openConnection() as HttpURLConnection
        assertEquals(200, fresh.responseCode)
    }

    @Test
    fun `leaving Quick Connect returns to the password form and stops polling`() = runBlocking {
        var polls = 0
        friend["initiateQuickConnect"] = { JellyfinQuickConnectState(secret = QC_SECRET, code = QC_CODE) }
        friend["checkQuickConnect"] = {
            polls++
            JellyfinQuickConnectState(secret = QC_SECRET, code = QC_CODE)
        }
        start()
        viewModel.startQuickConnect()
        awaitState { it.step == AddServerStep.QUICK_CONNECT }

        viewModel.cancelQuickConnect()

        val state = viewModel.uiState.value
        assertEquals(AddServerStep.SIGN_IN, state.step)
        assertNull(state.quickConnectCode)
        assertFalse(state.isBusy)
        advancePoll()
        advancePoll()
        assertEquals(0, polls)
        assertNull(prefs.tokenFor(FRIEND_ID))
    }

    @Test
    fun `a server without Quick Connect keeps the password form`() = runBlocking {
        friend["initiateQuickConnect"] = { throw httpError(HTTP_UNAUTHORIZED) }
        start()

        viewModel.startQuickConnect()

        val state = awaitState { it.errorMessage != null }
        assertEquals("quickconnect", state.errorMessage)
        assertEquals(AddServerStep.SIGN_IN, state.step)
        assertFalse(state.isBusy)
        assertNull(state.quickConnectCode)
    }

    @Test
    fun `going back to the address forgets the untested server and the typed password`() = runBlocking {
        startAtAddress()
        viewModel.updateRemoteUrl("friend2.example.org")
        viewModel.testAddress()
        val draft = awaitState { it.step == AddServerStep.SIGN_IN }.server!!
        viewModel.updatePassword("fixture-pass")

        viewModel.backToAddress()

        val state = viewModel.uiState.value
        assertEquals(AddServerStep.ADDRESS, state.step)
        assertNull(state.server)
        assertEquals("", state.password)
        assertEquals("http://friend2.example.org", SessionPreferences.normalizeUrl(state.remoteUrl))
        assertNull(prefs.serverById(draft.id))

        // Sign-in needs a tested server again.
        viewModel.signIn()
        assertEquals(AddServerStep.ADDRESS, viewModel.uiState.value.step)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    /** Opens "Sign in again" for the saved friend's server. */
    private suspend fun start() {
        prefs.saveServerUrls(jellyfinUrl = HOME_URL, seerrUrl = "")
        prefs.upsertAndActivateProfile(
            UserProfile(id = "viewer", name = PROFILE_NAME, jellyfinUserId = "jf-viewer", jellyfinToken = "fixture")
        )
        prefs.upsertServer(JellyfinServer(id = FRIEND_ID, name = "Friend", remoteUrl = FRIEND_URL))
        val homeApi = fakeApi<JellyfinApi>(home)
        val seerr = fakeApi<SeerrApi>(emptyMap())
        val servers = JellyfinServers(prefs, homeApi, { fakeApi<JellyfinApi>(friend) })
        val catalog = UnifiedCatalogRepository(homeApi, seerr, prefs)
        viewModel = AddServerViewModel(
            SavedStateHandle(mapOf("serverId" to FRIEND_ID)),
            AuthRepository(prefs, homeApi, seerr),
            ServerAccountRepository(prefs, servers, catalog),
            JellyfinDiscoveryClient(json, broadcastAddress = "127.0.0.1"),
            SetupCompanionServer { "127.0.0.1" }
        )
        awaitState { it.step == AddServerStep.SIGN_IN }
    }

    private suspend fun startAtAddress() {
        start()
        viewModel.backToAddress()
        assertEquals(AddServerStep.ADDRESS, viewModel.uiState.value.step)
    }

    private suspend fun awaitState(predicate: (AddServerUiState) -> Boolean): AddServerUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    /** Lets one Quick Connect polling interval pass on the virtual clock. */
    private fun advancePoll() {
        dispatcher.scheduler.advanceTimeBy(QUICK_CONNECT_POLL_MS)
        dispatcher.scheduler.runCurrent()
    }

    private fun httpError(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody(null)))

    /** Answers the named calls; anything else is a request the scenario should not have made. */
    private inline fun <reified T : Any> fakeApi(answers: Map<String, (Array<Any?>) -> Any?>): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            val answer = answers[method.name] ?: error("Unexpected ${T::class.java.simpleName}.${method.name} call")
            answer(args ?: emptyArray())
        } as T

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val QUICK_CONNECT_POLL_MS = 2_500L
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_BAD_GATEWAY = 502
        const val PROFILE_NAME = "Alex"
        const val HOME_URL = "http://192.168.1.50:8096"
        const val FRIEND_ID = "s00aa11"
        const val FRIEND_URL = "http://friend.example.org"
        const val QC_SECRET = "fixture-secret"
        const val QC_CODE = "123456"
        const val HOME_SERVER_MESSAGE = "That is your home server; it is already connected"
    }
}
