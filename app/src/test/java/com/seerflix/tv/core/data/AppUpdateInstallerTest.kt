package com.seerflix.tv.core.data

import android.content.Context
import android.content.ContextWrapper
import com.seerflix.tv.core.model.AppUpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** An update is installed only as published, and only one download writes to the cache at a time. */
class AppUpdateInstallerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val apk = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write("fixture".toByteArray())
            zip.closeEntry()
        }
    }.toByteArray()
    private val apkSha256 = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }

    private val requested = CopyOnWriteArrayList<String>()
    private lateinit var updatesDir: File

    @Before
    fun setUp() {
        updatesDir = tempFolder.newFolder("cache", "updates")
    }

    @Test
    fun `an APK that matches its checksum is kept`() = runBlocking {
        val file = download(checksum = { it.answer("$apkSha256  lumen.apk\n".toByteArray()) })

        assertTrue(file.readBytes().contentEquals(apk))
        assertEquals(listOf(SHA_URL, APK_URL), requested.toList())
    }

    @Test
    fun `nothing is downloaded when the published checksum cannot be read`() {
        val unreadable = mapOf<String, (Interceptor.Chain) -> Response>(
            "missing" to { it.answer("Not Found".toByteArray(), code = 404) },
            "not a checksum" to { it.answer("<html>sign in</html>".toByteArray()) },
            "empty" to { it.answer(ByteArray(0)) },
            "offline" to { throw IOException("unreachable") },
            "redirected elsewhere" to {
                it.answer(apkSha256.toByteArray(), from = Request.Builder().url("https://evil.example/x").build())
            }
        )
        unreadable.forEach { (case, answer) -> assertRefused(case) { download(checksum = answer) } }
        assertRefused("untrusted address") { download(shaUrl = "https://evil.example/lumen.apk.sha256") }

        assertFalse(APK_URL in requested)
        assertEquals(emptyList<File>(), updatesDir.listFiles().orEmpty().toList())
    }

    @Test
    fun `a release without a checksum relies on the signature`() = runBlocking {
        assertTrue(download(shaUrl = null).isFile)
        assertRefused("wrong signature") { download(shaUrl = null, isInstallable = { false }) }

        assertEquals(emptyList<File>(), updatesDir.listFiles().orEmpty().toList())
    }

    @Test
    fun `cancelling aborts a stalled checksum request`() = assertCancellable(SHA_URL)

    @Test
    fun `cancelling aborts a stalled download`() = assertCancellable(APK_URL)

    @Test
    fun `automatic and manual downloads take turns`() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val installer = installer { chain ->
            started.countDown()
            release.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            chain.answer(apk)
        }

        // Not signed like the installed app (there is none here), so both end up refused.
        val automatic = async(Dispatchers.IO) { runCatching { installer.downloadApk(release(shaUrl = null)) } }
        assertTrue(started.await(TIMEOUT_MS, TimeUnit.MILLISECONDS))
        val manual = async(Dispatchers.IO) { runCatching { installer.downloadApk(release(shaUrl = null)) } }
        val partial = File(updatesDir, "lumen-update-v9.9.9.apk.part").apply { writeText("first download") }
        delay(SETTLE_MS)

        assertEquals("the second download waits", 1, requested.size)
        installer.cleanupCachedApks()
        assertTrue("cleaning up leaves a running download alone", partial.exists())

        release.countDown()
        assertTrue(automatic.await().exceptionOrNull() is IOException)
        assertTrue(manual.await().exceptionOrNull() is IOException)
        assertEquals(2, requested.size)

        partial.writeText("left over")
        installer.cleanupCachedApks()
        assertFalse(partial.exists())
    }

    @Test
    fun `an APK that cannot be handed over is reported, not thrown`() {
        val file = File(updatesDir, "lumen.apk").apply { writeBytes(apk) }
        assertFalse(installer { it.answer(apk) }.launchInstaller(file.path))
    }

    private fun assertCancellable(stalledUrl: String) = runBlocking {
        val stalled = CountDownLatch(1)
        val client = client { chain ->
            if (chain.request().url.toString() != stalledUrl) return@client chain.answer(apkSha256.toByteArray())
            stalled.countDown()
            while (!chain.call().isCanceled()) Thread.sleep(POLL_MS)
            throw IOException("Canceled")
        }
        var outcome: Throwable? = null
        val job = async(Dispatchers.IO) {
            outcome = runCatching {
                AppUpdateInstaller.downloadVerified(client, release(), updatesDir, isInstallable = { true })
            }.exceptionOrNull()
        }
        assertTrue(stalled.await(TIMEOUT_MS, TimeUnit.MILLISECONDS))

        withTimeout(TIMEOUT_MS) { job.cancelAndJoin() }

        assertTrue("$outcome", outcome is CancellationException)
        assertEquals(emptyList<File>(), updatesDir.listFiles().orEmpty().toList())
    }

    private suspend fun download(
        shaUrl: String? = SHA_URL,
        isInstallable: (File) -> Boolean = { true },
        checksum: (Interceptor.Chain) -> Response = { error("no checksum expected") }
    ): File {
        val client = client { chain ->
            if (chain.request().url.toString() == APK_URL) chain.answer(apk) else checksum(chain)
        }
        return AppUpdateInstaller.downloadVerified(client, release(shaUrl), updatesDir, isInstallable)
    }

    private fun assertRefused(case: String, download: suspend () -> File) = runBlocking {
        val error = runCatching { download() }.exceptionOrNull()
        assertTrue("$case: $error", error is IOException)
    }

    private fun release(shaUrl: String? = SHA_URL) = AppUpdateInfo(
        latestVersion = "v9.9.9",
        releaseNotes = "",
        downloadUrl = APK_URL,
        htmlUrl = "https://github.com/prerakchavda/Lumen/releases/tag/v9.9.9",
        sha256Url = shaUrl
    )

    private fun installer(answer: (Interceptor.Chain) -> Response): AppUpdateInstaller {
        val context: Context = object : ContextWrapper(null) {
            override fun getCacheDir(): File = updatesDir.parentFile!!
            override fun getPackageName(): String = "com.seerflix.tv"
        }
        return AppUpdateInstaller(context, client(answer))
    }

    private fun client(answer: (Interceptor.Chain) -> Response): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            requested += chain.request().url.toString()
            answer(chain)
        }.build()

    private fun Interceptor.Chain.answer(body: ByteArray, code: Int = 200, from: Request = request()): Response =
        Response.Builder().request(from).protocol(Protocol.HTTP_1_1).code(code).message("").body(body.toResponseBody())
            .build()

    private companion object {
        const val APK_URL = "https://github.com/prerakchavda/Lumen/releases/download/v9.9.9/lumen.apk"
        const val SHA_URL = "$APK_URL.sha256"
        const val TIMEOUT_MS = 10_000L
        const val SETTLE_MS = 300L
        const val POLL_MS = 10L
    }
}
