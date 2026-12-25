package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinApi
import com.seerflix.tv.core.network.JellyfinAuthResult
import com.seerflix.tv.core.network.JellyfinPublicSystemInfo
import com.seerflix.tv.core.network.JellyfinUserDto
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrStatusDto
import com.seerflix.tv.core.network.SeerrUserDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Proxy

/** Server setup and sign-in must never leave the app pointed at a dead server or past a PIN lock. */
class AuthRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val jellyfin = mutableMapOf<String, () -> Any?>()
    private val seerr = mutableMapOf<String, () -> Any?>()

    private lateinit var prefs: SessionPreferences
    private lateinit var repository: AuthRepository

    @Before
    fun setUp() {
        prefs = SessionPreferences(tempFolder.newFile("session.preferences_pb"), json)
        repository = AuthRepository(prefs, fakeApi<JellyfinApi>(jellyfin), fakeApi<SeerrApi>(seerr))
    }

    @Test
    fun `reachable servers are saved with normalized URLs`() = runTest {
        jellyfin["getPublicSystemInfo"] = { JellyfinPublicSystemInfo(serverName = "Living Room") }
        seerr["getStatus"] = { SeerrStatusDto(version = "3.0.1") }

        val result = repository.testAndSaveServers(
            jellyfinUrl = "jf.example.com/",
            seerrUrl = "https://seerr.example.com/",
            seerrApiKey = " key "
        )

        assertEquals("Living Room" to "3.0.1", result.getOrThrow())
        val saved = prefs.serverConfigFlow.first()
        assertEquals("http://jf.example.com", saved.jellyfinUrl)
        assertEquals("https://seerr.example.com", saved.seerrUrl)
        assertEquals("key", saved.seerrApiKey)
    }

    @Test
    fun `Jellyfin-only setup never contacts Seerr`() = runTest {
        jellyfin["getPublicSystemInfo"] = { JellyfinPublicSystemInfo() }

        val result = repository.testAndSaveServers(jellyfinUrl = JELLYFIN_URL, seerrUrl = "")

        assertEquals("Jellyfin", result.getOrThrow().first)
        val saved = prefs.serverConfigFlow.first()
        assertTrue(saved.isJellyfinConfigured)
        assertFalse(saved.isSeerrConfigured)
    }

    @Test
    fun `failed first-time setup leaves the app unconfigured`() = runTest {
        jellyfin["getPublicSystemInfo"] = { error("connection refused") }

        val result = repository.testAndSaveServers(jellyfinUrl = "http://typo.invalid", seerrUrl = "")

        assertEquals("connection refused", result.exceptionOrNull()?.message)
        assertFalse(prefs.serverConfigFlow.first().isJellyfinConfigured)
    }

    @Test
    fun `failed server change restores the previous working servers`() = runTest {
        jellyfin["getPublicSystemInfo"] = { JellyfinPublicSystemInfo(serverName = "Home") }
        seerr["getStatus"] = { SeerrStatusDto(version = "3.0.1") }
        repository.testAndSaveServers(
            jellyfinUrl = JELLYFIN_URL,
            seerrUrl = SEERR_URL,
            trustSelfSignedCerts = true,
            seerrApiKey = "key"
        ).getOrThrow()
        val working = prefs.serverConfigFlow.first()

        // Jellyfin answers at the new address but Seerr does not: nothing of the change may stick.
        seerr["getStatus"] = { error("timeout") }
        val result = repository.testAndSaveServers(
            jellyfinUrl = "http://new-jellyfin:8096",
            seerrUrl = "http://new-seerr:5055",
            seerrApiKey = "other"
        )

        assertTrue(result.isFailure)
        assertEquals(working, prefs.serverConfigFlow.first())
        assertEquals(JELLYFIN_URL, prefs.cachedJellyfinUrl)
        assertEquals(SEERR_URL, prefs.cachedSeerrUrl)
    }

    @Test
    fun `password sign-in stores and activates the new profile`() = runTest {
        configureServers()
        jellyfin["authenticateByName"] = { JellyfinAuthResult(JellyfinUserDto(id = "u1", name = "Alex"), "token-1") }
        seerr["loginWithJellyfin"] = { SeerrUserDto(id = SEERR_USER_ID) }

        val profile = repository.signInWithPassword(" Alex ", "pw").getOrThrow()

        assertEquals("u1", profile.id)
        assertEquals(SEERR_USER_ID, profile.seerrUserId)
        assertEquals("u1", prefs.activeProfileFlow.first()?.id)
        assertEquals("token-1", prefs.activeProfileFlow.first()?.jellyfinToken)
    }

    @Test
    fun `Seerr being down does not block a Jellyfin sign-in`() = runTest {
        configureServers()
        jellyfin["authenticateByName"] = { JellyfinAuthResult(JellyfinUserDto(id = "u1", name = "Alex"), "token-1") }
        seerr["loginWithJellyfin"] = { error("502") }

        val profile = repository.signInWithPassword("Alex", "pw").getOrThrow()

        assertNull(profile.seerrUserId)
        assertEquals("u1", prefs.activeProfileFlow.first()?.id)
    }

    @Test
    fun `signing in as a PIN-locked profile does not open it`() = runTest {
        configureServers()
        val pinHash = SessionPreferences.hashPin("4821")
        prefs.upsertAndActivateProfile(storedProfile("parent", pinHash = pinHash))
        prefs.upsertAndActivateProfile(storedProfile("kid"))
        prefs.setImmediateSeerrCookie("kid-cookie")
        jellyfin["authenticateByName"] = {
            JellyfinAuthResult(JellyfinUserDto(id = "parent", name = "Parent"), "fresh-token")
        }
        seerr["loginWithJellyfin"] = { SeerrUserDto(id = SEERR_USER_ID) }

        val profile = repository.signInWithPassword("Parent", "pw").getOrThrow()

        // The caller gets the locked profile back so it can ask for the PIN; the kid stays active
        // and keeps their own Seerr session.
        assertTrue(profile.hasPin)
        assertEquals(pinHash, profile.pinHash)
        assertEquals("kid", prefs.activeProfileFlow.first()?.id)
        assertEquals("kid-cookie", prefs.cachedSeerrCookie)
    }

    @Test
    fun `failed sign-in keeps the active profile and its Seerr session`() = runTest {
        configureServers()
        prefs.upsertAndActivateProfile(storedProfile("kid"))
        prefs.setImmediateSeerrCookie("kid-cookie")
        jellyfin["authenticateByName"] = { error("HTTP 401") }

        val result = repository.signInWithPassword("Parent", "wrong")

        assertEquals("HTTP 401", result.exceptionOrNull()?.message)
        assertEquals("kid", prefs.activeProfileFlow.first()?.id)
        assertEquals("kid-cookie", prefs.cachedSeerrCookie)
    }

    @Test
    fun `switching and clearing the active profile`() = runTest {
        prefs.upsertAndActivateProfile(storedProfile("a"))
        prefs.upsertAndActivateProfile(storedProfile("b"))

        repository.switchProfile("a")
        assertEquals("a", prefs.activeProfileFlow.first()?.id)

        repository.clearActiveProfile()
        assertNull(prefs.activeProfileFlow.first())

        repository.removeProfile("a")
        assertEquals(listOf("b"), prefs.profilesFlow.first().map { it.id })
    }

    @Test
    fun `a failed or cancelled test keeps the certificates of the working servers`() = runBlocking {
        jellyfin["getPublicSystemInfo"] = { JellyfinPublicSystemInfo() }
        connect(JELLYFIN_URL).getOrThrow()
        assertTrue(prefs.acceptsSelfSignedCertificate("192.168.1.50", "home-cert"))

        // Same address, but the test fails, having met another certificate on the way.
        jellyfin["getPublicSystemInfo"] = {
            prefs.acceptsSelfSignedCertificate("192.168.1.50", "impostor")
            error("timeout")
        }
        assertTrue(connect(JELLYFIN_URL).isFailure)
        assertFalse(prefs.acceptsSelfSignedCertificate("192.168.1.50", "impostor"))
        assertTrue(prefs.acceptsSelfSignedCertificate("192.168.1.50", "home-cert"))

        // Backing out while a test is running.
        val testing = CompletableDeferred<Unit>()
        jellyfin["getPublicSystemInfo"] = {
            testing.complete(Unit)
            Thread.sleep(100)
            throw kotlinx.coroutines.CancellationException("Back")
        }
        val job = launch { connect(JELLYFIN_URL) }
        testing.await()
        job.cancelAndJoin()
        assertFalse(prefs.acceptsSelfSignedCertificate("192.168.1.50", "impostor"))

        // A test that succeeds does accept the server's new certificate.
        jellyfin["getPublicSystemInfo"] = { JellyfinPublicSystemInfo() }
        connect(JELLYFIN_URL).getOrThrow()
        assertTrue(prefs.acceptsSelfSignedCertificate("192.168.1.50", "renewed-cert"))
    }

    private suspend fun connect(url: String) =
        repository.testAndSaveServers(jellyfinUrl = url, seerrUrl = "", trustSelfSignedCerts = true)

    private suspend fun configureServers() {
        prefs.saveServerUrls(jellyfinUrl = JELLYFIN_URL, seerrUrl = SEERR_URL, seerrApiKey = "key")
    }

    private fun storedProfile(id: String, pinHash: String? = null) = UserProfile(
        id = id,
        name = id,
        jellyfinUserId = id,
        jellyfinToken = "token-$id",
        pinHash = pinHash
    )

    /** Answers the named calls; anything else is a request the scenario should not have made. */
    private inline fun <reified T : Any> fakeApi(answers: Map<String, () -> Any?>): T = Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java)
    ) { _, method, _ ->
        val answer = answers[method.name] ?: error("Unexpected ${T::class.java.simpleName}.${method.name} call")
        answer()
    } as T

    private companion object {
        const val JELLYFIN_URL = "http://192.168.1.50:8096"
        const val SEERR_URL = "http://192.168.1.50:5055"
        const val SEERR_USER_ID = 7
    }
}
