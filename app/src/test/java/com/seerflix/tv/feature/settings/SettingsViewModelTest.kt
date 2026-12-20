package com.seerflix.tv.feature.settings

import android.content.ContextWrapper
import androidx.lifecycle.viewModelScope
import com.seerflix.tv.core.data.AppUpdateChecker
import com.seerflix.tv.core.data.AppUpdateInstallState
import com.seerflix.tv.core.data.AppUpdateInstaller
import com.seerflix.tv.core.data.AuthRepository
import com.seerflix.tv.core.data.PinAttemptThrottle
import com.seerflix.tv.core.data.ServerAccountRepository
import com.seerflix.tv.core.data.TasteData
import com.seerflix.tv.core.data.TraktAccount
import com.seerflix.tv.core.data.UnifiedCatalogRepository
import com.seerflix.tv.core.diagnostics.CrashRecorder
import com.seerflix.tv.core.diagnostics.DiagnosticsRepository
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.FrameRateMatchMode
import com.seerflix.tv.core.model.JellyfinServer
import com.seerflix.tv.core.model.ServerHealth
import com.seerflix.tv.core.model.SubtitleEdgeStyle
import com.seerflix.tv.core.model.SubtitlePosition
import com.seerflix.tv.core.model.SubtitleTextColor
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinClientLogResponse
import com.seerflix.tv.core.network.JellyfinServers
import com.seerflix.tv.core.network.JellyfinSocketClient
import com.seerflix.tv.core.network.SessionPreferences
import com.seerflix.tv.core.network.TraktApi
import com.seerflix.tv.core.network.TraktDeviceCodeDto
import com.seerflix.tv.core.network.TraktTokenDto
import com.seerflix.tv.core.player.DeviceCapabilityProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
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
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds
import retrofit2.Response as RetrofitResponse

/**
 * Settings is where a profile's playback choices are saved and where the server settings (Seerr
 * API key, adding and removing servers) sit behind a parent's PIN, so both are exercised against
 * the real preferences store, throttle and repositories. Only the network edges are faked.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val strings = stringsForLanguage("en")
    private var now = START_TIME_MS

    private val jellyfin = mutableMapOf<String, () -> Any?>()
    private val trakt = mutableMapOf<String, () -> Any?>()
    private var traktConfigured = true
    private var release: () -> Pair<Int, String> = { HTTP_OK to """{"tag_name":"v0.0.1"}""" }
    private val releaseRequests = AtomicInteger()

    private lateinit var prefs: SessionPreferences
    private lateinit var context: FakeContext
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
        context = FakeContext(tempFolder.newFolder("app"))
    }

    @After
    fun tearDown() {
        // Let background work of the screen wind down while the main dispatcher is still in place.
        if (::viewModel.isInitialized) runBlocking { closeScreen() }
        Dispatchers.resetMain()
    }

    @Test
    fun `device-wide switches are saved and shown`() = runBlocking {
        start(profile("alex"))

        viewModel.setMatchDeviceCapabilities(false)
        viewModel.setSoftwareAudioDecoding(false)
        viewModel.setAllowRemoteControl(false)
        viewModel.setAutoUpdateEnabled(true)

        awaitState {
            !it.matchDeviceCapabilities && !it.softwareAudioDecoding && !it.allowRemoteControl && it.autoUpdateEnabled
        }
        assertFalse(prefs.matchDeviceCapabilitiesFlow.first())
        assertFalse(prefs.softwareAudioDecodingFlow.first())
        assertFalse(prefs.allowRemoteControlFlow.first())
        assertTrue(prefs.autoUpdateEnabledFlow.first())
    }

    @Test
    fun `playback choices are saved on the active profile only`() = runBlocking {
        start(profile("other"), profile("alex"))
        val otherBefore = storedProfile("other")

        viewModel.setAutoSkipIntro(true).join()
        viewModel.setFrameRateMatch(FrameRateMatchMode.ALWAYS).join()
        viewModel.setBingeLimitEpisodes(BINGE_LIMIT).join()
        viewModel.setReduceMotion(true).join()
        viewModel.setUiTextScale(LARGE_TEXT).join()
        viewModel.setPreferredAudioLanguage("de").join()

        val shown = awaitState { it.profile?.preferredAudioLang == "de" }.profile
        val saved = storedProfile("alex")
        assertEquals(saved, shown)
        assertTrue(saved.autoSkipIntro)
        assertEquals(FrameRateMatchMode.ALWAYS, saved.frameRateMatchMode)
        assertEquals(BINGE_LIMIT, saved.bingeLimitEpisodes)
        assertTrue(saved.reduceMotion)
        assertEquals(LARGE_TEXT, saved.uiTextScale)
        assertEquals(otherBefore, storedProfile("other"))
    }

    @Test
    fun `subtitle changes made back to back are all kept`() = runBlocking {
        start(profile("alex"))

        // No waiting in between: each change must be applied to the stored profile, not to the
        // snapshot the screen was showing when the button was pressed.
        val changes = listOf(
            viewModel.setSubtitleSize(LARGE_TEXT),
            viewModel.setSubtitleBackground(HALF_OPAQUE),
            viewModel.setSubtitleColor(SubtitleTextColor.YELLOW),
            viewModel.setSubtitleEdge(SubtitleEdgeStyle.DROP_SHADOW),
            viewModel.setSubtitlePosition(SubtitlePosition.HIGH)
        )
        changes.forEach { it.join() }

        val saved = storedProfile("alex")
        assertEquals(LARGE_TEXT, saved.subtitleFontScale)
        assertEquals(HALF_OPAQUE, saved.subtitleBackgroundAlpha)
        assertEquals(SubtitleTextColor.YELLOW, saved.subtitleTextColor)
        assertEquals(SubtitleEdgeStyle.DROP_SHADOW, saved.subtitleEdgeStyle)
        assertEquals(SubtitlePosition.HIGH, saved.subtitlePosition)
        awaitState { it.profile == saved }
        Unit
    }

    @Test
    fun `profile settings do nothing when nobody is signed in`() = runBlocking {
        prefs.upsertAndActivateProfile(profile("alex"))
        prefs.setActiveProfile(null)
        start()

        viewModel.setReduceMotion(true).join()
        viewModel.setSubtitleSize(LARGE_TEXT).join()
        viewModel.resetRecommendations()
        viewModel.onTraktPressed()

        val saved = storedProfile("alex")
        assertFalse(saved.reduceMotion)
        assertEquals(profile("alex").subtitleFontScale, saved.subtitleFontScale)
        assertFalse(viewModel.uiState.value.tasteResetPending)
        assertNull(viewModel.uiState.value.traktCode)
        assertNull(viewModel.uiState.value.traktMessage)
    }

    @Test
    fun `recommendations are only reset on the second press`() = runBlocking {
        val alex = profile("alex")
        prefs.updateTaste(alex.jellyfinUserId) { TasteData(rowOpens = mapOf("continue-watching" to ROW_OPENS)) }
        start(alex)

        viewModel.resetRecommendations()
        assertTrue(viewModel.uiState.value.tasteResetPending)
        assertFalse(viewModel.uiState.value.tasteResetDone)
        assertEquals(ROW_OPENS, prefs.getTaste(alex.jellyfinUserId).rowOpens["continue-watching"])

        viewModel.resetRecommendations()
        awaitState { it.tasteResetDone && !it.tasteResetPending }
        assertEquals(TasteData(), prefs.getTaste(alex.jellyfinUserId))
    }

    @Test
    fun `server settings open directly when no parent has a PIN`() = runBlocking {
        start(profile("kid", pin = KID_PIN, kidsMode = true), profile("teen"))
        val opened = CompletableDeferred<Unit>()

        viewModel.requestServerAccess { opened.complete(Unit) }

        awaitSignal(opened)
        assertNull(viewModel.uiState.value.serverPinInput)
    }

    @Test
    fun `server settings open directly for a parent who is already signed in`() = runBlocking {
        start(profile("teen"), profile("parent", pin = PARENT_PIN))
        val opened = CompletableDeferred<Unit>()

        viewModel.requestServerAccess { opened.complete(Unit) }

        awaitSignal(opened)
        assertNull(viewModel.uiState.value.serverPinInput)
    }

    @Test
    fun `server settings asked for before the profiles are read still wait for the parent's PIN`() = onPausedMain {
        store(profile("parent", pin = PARENT_PIN), profile("teen"))
        open()
        var opened = 0

        // Nothing the screen queued on the main thread has run yet, so no profile has been read.
        viewModel.requestServerAccess { opened++ }
        viewModel.requestServerAccess { opened++ }
        assertEquals(0, opened)
        assertNull(viewModel.uiState.value.serverPinInput)

        viewModel.uiState.first { it.serverPinInput == "" }
        assertEquals(0, opened)
    }

    @Test
    fun `another profile needs a parent's PIN for server settings, then stays unlocked`() = runBlocking {
        start(profile("parent", pin = PARENT_PIN), profile("kid", pin = KID_PIN, kidsMode = true), profile("teen"))
        val opened = CompletableDeferred<Unit>()

        viewModel.requestServerAccess { opened.complete(Unit) }
        awaitState { it.serverPinInput == "" }
        assertFalse(opened.isCompleted)

        // A Kids profile's own PIN is not a parent PIN.
        enterServerPin(KID_PIN)
        awaitState { it.serverPinError == strings.profilePinIncorrect }
        assertEquals("", viewModel.uiState.value.serverPinInput)
        assertFalse(opened.isCompleted)

        enterServerPin(PARENT_PIN)
        awaitSignal(opened)
        assertNull(viewModel.uiState.value.serverPinInput)
        assertNull(viewModel.uiState.value.serverPinError)

        var openedAgain = 0
        viewModel.requestServerAccess { openedAgain++ }
        assertEquals(1, openedAgain)
        assertNull(viewModel.uiState.value.serverPinInput)
    }

    @Test
    fun `five wrong parent PINs lock server settings even against the right PIN`() = runBlocking {
        start(profile("parent", pin = PARENT_PIN), profile("teen"))
        val opened = CompletableDeferred<Unit>()
        viewModel.requestServerAccess { opened.complete(Unit) }

        repeat(PinAttemptThrottle.MAX_ATTEMPTS - 1) {
            enterServerPin(WRONG_PIN)
            awaitState { it.serverPinError == strings.profilePinIncorrect }
            viewModel.clearServerPin()
        }
        enterServerPin(WRONG_PIN)
        val lockedOut = strings.profilePinLockedOut.format(FIRST_LOCKOUT_SECONDS)
        awaitState { it.serverPinError == lockedOut }

        viewModel.clearServerPin()
        enterServerPin(PARENT_PIN)
        awaitState { it.serverPinError == lockedOut }
        assertFalse(opened.isCompleted)

        now += FIRST_LOCKOUT_SECONDS * MS_PER_SECOND
        enterServerPin(PARENT_PIN)
        awaitSignal(opened)
        assertNull(viewModel.uiState.value.serverPinInput)
    }

    @Test
    fun `dismissing the PIN prompt drops the request and ignores further digits`() = runBlocking {
        start(profile("parent", pin = PARENT_PIN), profile("teen"))
        var abandoned = 0
        viewModel.requestServerAccess { abandoned++ }
        awaitState { it.serverPinInput == "" }

        "48".forEach { viewModel.appendServerPinDigit(it.toString()) }
        assertEquals("48", viewModel.uiState.value.serverPinInput)
        viewModel.backspaceServerPin()
        assertEquals("4", viewModel.uiState.value.serverPinInput)
        viewModel.clearServerPin()
        viewModel.backspaceServerPin()
        assertEquals("", viewModel.uiState.value.serverPinInput)

        viewModel.dismissServerPin()
        PARENT_PIN.forEach { viewModel.appendServerPinDigit(it.toString()) }
        viewModel.clearServerPin()
        assertNull(viewModel.uiState.value.serverPinInput)

        // Unlocking later for something else must not run the abandoned request.
        val opened = CompletableDeferred<Unit>()
        viewModel.requestServerAccess { opened.complete(Unit) }
        enterServerPin(PARENT_PIN)
        awaitSignal(opened)
        assertEquals(0, abandoned)
    }

    @Test
    fun `an extra server is only removed on the second press on that server`() = runBlocking {
        prefs.upsertServer(extraServer("s1"))
        prefs.upsertServer(extraServer("s2"))
        start(profile("alex"))
        awaitState { it.servers.size == 2 }
        assertTrue(viewModel.uiState.value.servers.all { it.health == ServerHealth.NOT_SIGNED_IN })

        viewModel.removeServer("s1")
        assertEquals("s1", viewModel.uiState.value.pendingRemoveServerId)
        // Moving to another server re-arms for that one instead of removing anything.
        viewModel.removeServer("s2")
        assertEquals("s2", viewModel.uiState.value.pendingRemoveServerId)
        assertEquals(listOf("s1", "s2"), storedExtraServerIds())

        viewModel.removeServer("s2")
        assertNull(viewModel.uiState.value.pendingRemoveServerId)
        val left = awaitState { it.servers.size == 1 }.servers.single()
        assertEquals("s1", left.server.id)
        assertEquals(listOf("s1"), storedExtraServerIds())
    }

    @Test
    fun `a streaming bitrate cap is saved on its server and can be lifted`() = runBlocking {
        prefs.upsertServer(extraServer("s1"))
        prefs.upsertServer(extraServer("s2"))
        start(profile("alex"))
        awaitState { it.servers.size == 2 }

        viewModel.setServerBitrateCap("s1", BITRATE_CAP_BPS)
        viewModel.setServerBitrateCap("missing", BITRATE_CAP_BPS)
        val capped = awaitState { state -> state.servers.any { it.server.maxStreamingBitrateBps == BITRATE_CAP_BPS } }
        assertEquals(listOf(BITRATE_CAP_BPS, null), capped.servers.map { it.server.maxStreamingBitrateBps })
        assertEquals(BITRATE_CAP_BPS, prefs.serversFlow.first().first { it.id == "s1" }.maxStreamingBitrateBps)

        viewModel.setServerBitrateCap("s1", null)
        awaitState { state -> state.servers.all { it.server.maxStreamingBitrateBps == null } }

        val home = checkNotNull(viewModel.uiState.value.homeServer)
        viewModel.setServerBitrateCap(home.id, BITRATE_CAP_BPS)
        awaitState { it.homeServer?.maxStreamingBitrateBps == BITRATE_CAP_BPS }
        assertTrue(viewModel.uiState.value.servers.all { it.server.maxStreamingBitrateBps == null })
        assertEquals(listOf("s1", "s2"), storedExtraServerIds())
    }

    @Test
    fun `sending logs reports the file name and clears the stored crash`() = runBlocking {
        val crash = CrashRecorder.crashFile(context)
        crash.parentFile?.mkdirs()
        crash.writeText("Lumen crash report")
        var uploads = 0
        jellyfin["uploadClientLog"] = {
            uploads++
            JellyfinClientLogResponse(fileName = "upload_lumen.log")
        }
        start(profile("alex"))
        awaitState { it.hasPendingCrash }

        viewModel.sendLogs()
        // A second press while the upload runs must not send the report twice.
        viewModel.sendLogs()

        val done = awaitState { it.logUploadMessage != null }
        assertEquals("uploaded:upload_lumen.log", done.logUploadMessage)
        assertFalse(done.logUploadInProgress)
        assertFalse(done.hasPendingCrash)
        assertFalse(crash.exists())
        assertEquals(1, uploads)
    }

    @Test
    fun `a failed log upload says why and keeps the crash for the next try`() = runBlocking {
        val crash = CrashRecorder.crashFile(context)
        crash.parentFile?.mkdirs()
        crash.writeText("Lumen crash report")
        jellyfin["uploadClientLog"] = {
            throw HttpException(RetrofitResponse.error<Any>(HTTP_FORBIDDEN, "".toResponseBody()))
        }
        start(profile("alex"))

        viewModel.sendLogs()
        assertEquals("disabled", awaitState { it.logUploadMessage != null }.logUploadMessage)
        assertTrue(viewModel.uiState.value.hasPendingCrash)

        jellyfin["uploadClientLog"] = { error("connection reset") }
        viewModel.sendLogs()
        val failed = awaitState { it.logUploadMessage == "failed:connection reset" }
        assertFalse(failed.logUploadInProgress)
        assertTrue(failed.hasPendingCrash)
        assertTrue(crash.exists())
    }

    @Test
    fun `update check reports a failure and then that the app is up to date`() = runBlocking {
        start(profile("alex"))
        val staleApk = File(context.cacheDir, "updates/lumen-tv-old.apk")
        staleApk.parentFile?.mkdirs()
        staleApk.writeText("old download")

        release = { HTTP_UNAVAILABLE to "" }
        viewModel.checkForUpdates()
        val failed = awaitState { it.updateCheckFailed }
        assertFalse(failed.checkingForUpdate)
        assertFalse(failed.updateUpToDate)
        assertFalse(failed.showUpdateDialog)
        assertTrue(staleApk.exists())

        release = { HTTP_OK to """{"tag_name":"v0.0.1"}""" }
        viewModel.checkForUpdates()
        val upToDate = awaitState { it.updateUpToDate }
        assertFalse(upToDate.checkingForUpdate)
        assertFalse(upToDate.updateCheckFailed)
        assertNull(upToDate.updateInfo)
        // Nothing left to install: earlier downloads are cleaned up.
        assertFalse(staleApk.exists())
    }

    @Test
    fun `a found update opens the dialog and a failed download can be dismissed`() = runBlocking {
        start(profile("alex"))
        release = { HTTP_OK to """{"tag_name":"v999.0.0","body":" Fixes ","assets":[]}""" }

        viewModel.checkForUpdates()
        val found = awaitState { it.showUpdateDialog }
        assertEquals("v999.0.0", found.updateInfo?.latestVersion)
        assertEquals("Fixes", found.updateInfo?.releaseNotes)

        // The release has no APK attached, so the download fails without touching the network.
        viewModel.startAppUpdate()
        val failed = awaitState { it.updateInstallState is AppUpdateInstallState.Failed }
        assertEquals(
            AppUpdateInstallState.Failed("Release does not include an APK asset."),
            failed.updateInstallState
        )

        viewModel.dismissUpdateDialog()
        assertFalse(viewModel.uiState.value.showUpdateDialog)
        assertEquals(AppUpdateInstallState.Idle, viewModel.uiState.value.updateInstallState)

        // Pressing "Check for updates" again re-opens the dialog without asking GitHub again.
        viewModel.checkForUpdates()
        assertTrue(viewModel.uiState.value.showUpdateDialog)
        assertEquals(1, releaseRequests.get())
    }

    @Test
    fun `Trakt is not offered in a build without Trakt keys`() = runBlocking {
        traktConfigured = false
        start(profile("alex"))
        assertFalse(viewModel.uiState.value.traktAvailable)

        viewModel.onTraktPressed()

        val state = awaitState { it.traktMessage != null }
        assertEquals(strings.settingsTraktFailed.format("Trakt isn't set up in this build"), state.traktMessage)
        assertNull(state.traktCode)
        assertFalse(state.traktConnected)
    }

    @Test
    fun `Trakt sign-in shows a code, pressing again hides it, and a failed start is reported`() = runBlocking {
        trakt["deviceCode"] = { TraktDeviceCodeDto(deviceCode = "device-code", userCode = "ABCD1234") }
        start(profile("alex"))
        awaitState { it.traktAvailable }

        viewModel.onTraktPressed()
        assertEquals("ABCD1234", awaitState { it.traktCode != null }.traktCode?.userCode)

        viewModel.onTraktPressed()
        assertNull(viewModel.uiState.value.traktCode)
        assertNull(viewModel.uiState.value.traktMessage)
        assertFalse(viewModel.uiState.value.traktConnected)

        trakt["deviceCode"] = { error("HTTP 503") }
        viewModel.onTraktPressed()
        val failed = awaitState { it.traktMessage != null }
        assertEquals(strings.settingsTraktFailed.format("HTTP 503"), failed.traktMessage)
        assertNull(failed.traktCode)
    }

    @Test
    fun `a cancelled Trakt sign-in never asks Trakt for a token`() = onPausedMain {
        val code = TraktDeviceCodeDto(deviceCode = "device-code", userCode = "ABCD1234")
        val tokenRequests = AtomicInteger()
        trakt["deviceCode"] = { code }
        trakt["deviceToken"] = {
            tokenRequests.incrementAndGet()
            RetrofitResponse.success(TraktTokenDto(accessToken = "test-access"))
        }
        store(profile("alex"))
        open()
        viewModel.uiState.first { it.traktAvailable }

        viewModel.onTraktPressed()
        viewModel.uiState.first { it.traktCode != null }
        viewModel.onTraktPressed()
        // Well past every moment the sign-in would have asked Trakt whether the code was approved.
        testScheduler.advanceTimeBy(code.expiresIn * MS_PER_SECOND)
        testScheduler.runCurrent()

        assertEquals(0, tokenRequests.get())
        assertNull(viewModel.uiState.value.traktCode)
        assertNull(viewModel.uiState.value.traktMessage)
        assertFalse(viewModel.uiState.value.traktConnected)
    }

    @Test
    fun `an approved Trakt code connects the profile at the first poll`() = onPausedMain {
        val alex = profile("alex")
        val code = TraktDeviceCodeDto(deviceCode = "device-code", userCode = "ABCD1234")
        val tokenRequests = AtomicInteger()
        trakt["deviceCode"] = { code }
        trakt["deviceToken"] = {
            tokenRequests.incrementAndGet()
            RetrofitResponse.success(TraktTokenDto(accessToken = "test-access"))
        }
        store(alex)
        open()
        viewModel.uiState.first { it.traktAvailable }

        viewModel.onTraktPressed()
        viewModel.uiState.first { it.traktCode != null }
        // Trakt is not asked before its polling interval has passed.
        testScheduler.advanceTimeBy(code.interval * MS_PER_SECOND - 1)
        assertEquals(0, tokenRequests.get())

        val state = viewModel.uiState.first { it.traktConnected }
        assertEquals(1, tokenRequests.get())
        assertNull(state.traktCode)
        assertEquals("test-access", prefs.getTraktToken(alex.jellyfinUserId)?.accessToken)
    }

    @Test
    fun `pressing Trakt while connected disconnects this profile's account`() = runBlocking {
        val alex = profile("alex")
        prefs.saveTraktToken(alex.jellyfinUserId, TraktTokenDto(accessToken = "test-access"))
        start(alex)
        awaitState { it.traktConnected }

        viewModel.onTraktPressed()

        awaitState { !it.traktConnected }
        assertNull(prefs.getTraktToken(alex.jellyfinUserId))
        assertNull(viewModel.uiState.value.traktCode)
    }

    /** Stores [profiles] (the last one ends up signed in) and opens Settings. */
    private suspend fun start(vararg profiles: UserProfile) {
        store(*profiles)
        open()
        val active = profiles.lastOrNull()
        if (active != null) awaitState { it.profile?.id == active.id }
    }

    private suspend fun store(vararg profiles: UserProfile) {
        profiles.forEach { prefs.upsertAndActivateProfile(it) }
    }

    private fun open() {
        val servers = JellyfinServers(prefs, unusedApi(), { unusedApi() })
        val traktAccount = TraktAccount(
            api = fakeApi<TraktApi>(trakt),
            prefs = prefs,
            clientId = if (traktConfigured) "test-client-id" else "",
            clientSecret = if (traktConfigured) "test-client-secret" else ""
        ) { now }
        viewModel = SettingsViewModel(
            authRepository = AuthRepository(prefs, unusedApi(), unusedApi()),
            prefs = prefs,
            capabilityProvider = DeviceCapabilityProvider.Permissive,
            diagnostics = DiagnosticsRepository(context, fakeApi(jellyfin), DeviceCapabilityProvider.Permissive),
            socketClient = JellyfinSocketClient(OkHttpClient(), prefs, unusedApi(), json),
            serverAccounts = ServerAccountRepository(
                prefs,
                servers,
                UnifiedCatalogRepository(unusedApi(), unusedApi(), prefs)
            ),
            pinThrottle = PinAttemptThrottle(prefs) { now },
            traktAccount = traktAccount,
            appUpdateChecker = AppUpdateChecker(gitHub(), json),
            appUpdateInstaller = AppUpdateInstaller(context, OkHttpClient())
        )
    }

    /**
     * Runs [test] with a main thread that only moves when the test waits and whose clock is
     * virtual: nothing the screen starts runs until the test suspends, and a delay takes no real
     * time. Waiting inside must not use a timeout, which would run on that same virtual clock.
     */
    private fun onPausedMain(test: suspend TestScope.() -> Unit) {
        Dispatchers.setMain(StandardTestDispatcher())
        runTest(timeout = TIMEOUT_MS.milliseconds) {
            try {
                test()
            } finally {
                // Only this test's scheduler can run the screen's coroutines to their end.
                if (::viewModel.isInitialized) closeScreen()
            }
        }
    }

    private suspend fun closeScreen() {
        viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
    }

    /**
     * Types [pin] into the prompt. Digits are ignored while the previous PIN check is finishing,
     * which can still be the case for an instant after its result is on screen, so the first
     * digit is repeated until it shows; no new check starts before the fourth.
     */
    private suspend fun enterServerPin(pin: String) {
        awaitState { it.serverPinInput == "" }
        val first = pin.take(1)
        withTimeout(TIMEOUT_MS) {
            viewModel.appendServerPinDigit(first)
            while (viewModel.uiState.value.serverPinInput != first) {
                delay(POLL_MS)
                viewModel.appendServerPinDigit(first)
            }
        }
        pin.drop(1).forEach { viewModel.appendServerPinDigit(it.toString()) }
    }

    private suspend fun awaitState(predicate: (SettingsUiState) -> Boolean): SettingsUiState =
        withTimeout(TIMEOUT_MS) { viewModel.uiState.first(predicate) }

    private suspend fun awaitSignal(signal: CompletableDeferred<Unit>) = withTimeout(TIMEOUT_MS) { signal.await() }

    private suspend fun storedProfile(id: String): UserProfile = prefs.profilesFlow.first().first { it.id == id }

    private suspend fun storedExtraServerIds(): List<String> =
        prefs.serversFlow.first().filterNot { it.isHome }.map { it.id }

    private fun profile(id: String, pin: String? = null, kidsMode: Boolean = false) = UserProfile(
        id = id,
        name = id,
        jellyfinUserId = "jf-$id",
        jellyfinToken = "token-$id",
        pinHash = pin?.let(SessionPreferences::hashPin),
        kidsMode = kidsMode
    )

    private fun extraServer(id: String) = JellyfinServer(id = id, name = id, remoteUrl = "http://$id.invalid:8096")

    /** Answers the GitHub "latest release" request from [release]; nothing leaves the JVM. */
    private fun gitHub(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            releaseRequests.incrementAndGet()
            val (code, body) = release()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("test")
                .body(body.toResponseBody())
                .build()
        }
        .build()

    /** Answers the named calls; anything else is a request the scenario should not have made. */
    private inline fun <reified T : Any> fakeApi(answers: Map<String, () -> Any?>): T = Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java)
    ) { _, method, _ ->
        val answer = answers[method.name] ?: error("Unexpected ${T::class.java.simpleName}.${method.name} call")
        answer()
    } as T

    private inline fun <reified T : Any> unusedApi(): T = fakeApi(emptyMap())

    /** Just the app-private directories: the crash report and downloaded updates live there. */
    private class FakeContext(private val root: File) : ContextWrapper(null) {
        override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }
        override fun getCacheDir(): File = File(root, "cache").apply { mkdirs() }
    }

    private companion object {
        const val START_TIME_MS = 1_000_000L
        const val TIMEOUT_MS = 15_000L
        const val POLL_MS = 5L
        const val MS_PER_SECOND = 1_000L
        const val FIRST_LOCKOUT_SECONDS = 30L
        const val PARENT_PIN = "4821"
        const val KID_PIN = "1111"
        const val WRONG_PIN = "0000"
        const val BINGE_LIMIT = 3
        const val ROW_OPENS = 4
        const val LARGE_TEXT = 1.3f
        const val HALF_OPAQUE = 0.5f
        const val BITRATE_CAP_BPS = 8_000_000L
        const val HTTP_OK = 200
        const val HTTP_FORBIDDEN = 403
        const val HTTP_UNAVAILABLE = 503
    }
}
