package com.seerflix.tv.core.tv

import android.content.Context
import androidx.work.Data
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.ProgressUpdater
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.impl.utils.taskexecutor.SerialExecutor
import androidx.work.impl.utils.taskexecutor.TaskExecutor
import com.seerflix.tv.core.i18n.stringsForLanguage
import com.seerflix.tv.core.model.UserProfile
import com.seerflix.tv.core.network.JellyfinItemDto
import com.seerflix.tv.core.network.JellyfinItemsResponse
import com.seerflix.tv.core.network.SeerrMediaInfoDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SeerrRequestSummaryDto
import com.seerflix.tv.core.network.SeerrRequestsPageDto
import com.seerflix.tv.core.network.SessionPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.UUID
import java.util.concurrent.Executor
import kotlin.coroutines.EmptyCoroutineContext

/** The background check that puts "your request is ready" on the launcher. */
class RequestReadyWorkerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val androidSdk = AndroidSdkRule()

    private lateinit var app: FakeTvApp

    @Before
    fun setUp() {
        app = FakeTvApp(tempFolder.newFile("session.preferences_pb"))
        app.jellyfin.on("getLibraryItems") {
            val movie = JellyfinItemDto(
                id = "m1",
                name = "The Matrix",
                type = "Movie",
                providerIds = mapOf("Tmdb" to "$TMDB_ID")
            )
            JellyfinItemsResponse(items = listOf(movie), totalRecordCount = 1)
        }
        app.seerr.on("getMovieDetails") { SeerrMovieDetailsDto(id = TMDB_ID, title = "The Matrix") }
    }

    @Test
    fun `a fulfilled request is announced in the profile's language`() = runBlocking {
        signIn(profile(uiLanguage = "de"))
        requestIs(PENDING)
        assertEquals(Result.success(), runWorker())
        assertTrue(app.launcher.watchNext.isEmpty())

        requestIs(AVAILABLE)
        assertEquals(Result.success(), runWorker())

        val row = app.launcher.watchNext.single().values
        assertEquals("The Matrix", row.getAsString("title"))
        assertEquals(stringsForLanguage("de").homeJustArrivedBody, row.getAsString("short_description"))
        assertEquals("seerflix://player/m1", row.getAsString("intent_uri"))

        // Announced once.
        runWorker()
        assertEquals(1, app.launcher.watchNext.size)
    }

    @Test
    fun `a PIN-locked profile's request stays off the launcher`() = runBlocking {
        signIn(profile(pinHash = SessionPreferences.hashPin("4821")))
        // Signing in as a locked profile does not open it; unlocking does.
        app.prefs.setActiveProfile(PROFILE_ID)
        requestIs(PENDING)
        runWorker()
        requestIs(AVAILABLE)

        assertEquals(Result.success(), runWorker())

        assertTrue(app.launcher.watchNext.isEmpty())
    }

    @Test
    fun `an unreachable Seerr is tried again, but not forever`() = runBlocking {
        signIn(profile())
        app.seerr.on("getRequests") { error("timeout") }

        assertEquals(Result.retry(), runWorker(attempt = 0))
        assertEquals(Result.success(), runWorker(attempt = 3))
    }

    private suspend fun signIn(profile: UserProfile) {
        app.prefs.saveServerUrls(
            jellyfinUrl = "http://192.168.1.50:8096",
            seerrUrl = "http://192.168.1.50:5055",
            seerrApiKey = "key"
        )
        app.prefs.upsertAndActivateProfile(profile)
    }

    private fun profile(uiLanguage: String = "en", pinHash: String? = null) = UserProfile(
        id = PROFILE_ID,
        name = "Alex",
        jellyfinUserId = PROFILE_ID,
        jellyfinToken = "token",
        uiLanguage = uiLanguage,
        pinHash = pinHash
    )

    private fun requestIs(mediaStatus: Int) = app.seerr.on("getRequests") {
        val media = SeerrMediaInfoDto(mediaType = "movie", tmdbId = TMDB_ID, status = mediaStatus)
        SeerrRequestsPageDto(results = listOf(SeerrRequestSummaryDto(id = 5, status = 2, media = media)))
    }

    private suspend fun runWorker(attempt: Int = 0): Result = RequestReadyWorker(
        app,
        WorkerParameters(
            UUID.randomUUID(),
            Data.EMPTY,
            emptySet(),
            WorkerParameters.RuntimeExtras(),
            attempt,
            0,
            DirectTaskExecutor.mainThreadExecutor,
            EmptyCoroutineContext,
            DirectTaskExecutor,
            NoWorkerFactory,
            ProgressUpdater { _, _, _ -> error("reports no progress") },
            ForegroundUpdater { _, _, _ -> error("never runs in the foreground") }
        )
    ).doWork()

    private object NoWorkerFactory : WorkerFactory() {
        override fun createWorker(context: Context, name: String, params: WorkerParameters): ListenableWorker? = null
    }

    private object DirectTaskExecutor : TaskExecutor {
        private val direct = object : SerialExecutor {
            override fun execute(command: Runnable) = command.run()
            override fun hasPendingTasks() = false
        }

        override fun getMainThreadExecutor(): Executor = direct
        override fun getSerialTaskExecutor(): SerialExecutor = direct
    }

    private companion object {
        const val PROFILE_ID = "u1"
        const val TMDB_ID = 603
        const val PENDING = 2
        const val AVAILABLE = 5
    }
}
