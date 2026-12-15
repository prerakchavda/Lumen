package com.seerflix.tv.core.network

import com.seerflix.tv.core.data.AppUpdateChecker
import com.seerflix.tv.core.data.AppUpdateInstaller
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class OnboardingNetworkingAndUpdatesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `JellyfinDiscoveryClient parses full and fallback UDP discovery payloads`() {
        val client = JellyfinDiscoveryClient(json)

        val full = client.parseDiscoveryResponse(
            """{"Id":"srv1","Name":"Living Room JF","Address":"http://192.168.1.42:8096/"}"""
        )
        assertNotNull(full)
        assertEquals("srv1", full!!.id)
        assertEquals("Living Room JF", full.name)
        assertEquals("http://192.168.1.42:8096", full.address)

        val fallback = client.parseDiscoveryResponse(
            """{"Id":"srv2","Name":"NAS"}""",
            fallbackHost = "192.168.1.99"
        )
        assertEquals("http://192.168.1.99:8096", fallback?.address)

        assertNull(client.parseDiscoveryResponse("not-json"))
    }

    @Test
    fun `SetupCompanionServer parseFormBody decodes URLs and self-signed toggle`() {
        val body = "jellyfinUrl=https%3A%2F%2Fjf.example.com%2F" +
            "&jellyfinLocalUrl=http%3A%2F%2F192.168.1.10%3A8096" +
            "&seerrUrl=" +
            "&seerrLocalUrl=http%3A%2F%2F192.168.1.10%3A5055" +
            "&trustSelfSigned=on"
        val parsed = SetupCompanionServer.parseFormBody(body)

        assertEquals("https://jf.example.com/", parsed.jellyfinUrl)
        assertEquals("http://192.168.1.10:8096", parsed.jellyfinLocalUrl)
        assertEquals("", parsed.seerrUrl)
        assertEquals("http://192.168.1.10:5055", parsed.seerrLocalUrl)
        assertTrue(parsed.trustSelfSigned)
    }

    @Test
    fun `SetupCompanionServer only serves paths under its random access token`() {
        val token = SetupCompanionServer.generateAccessToken()
        assertEquals(24, token.length)
        assertFalse(token == SetupCompanionServer.generateAccessToken())

        assertTrue(SetupCompanionServer.isAuthorizedPath("/$token/", token))
        assertTrue(SetupCompanionServer.isAuthorizedPath("/$token/save", token))
        assertTrue(SetupCompanionServer.isAuthorizedPath("/$token", token))
        assertFalse(SetupCompanionServer.isAuthorizedPath("/", token))
        assertFalse(SetupCompanionServer.isAuthorizedPath("/save", token))
        assertFalse(SetupCompanionServer.isAuthorizedPath("/${token}x/save", token))
        assertFalse(SetupCompanionServer.isAuthorizedPath("/anything", ""))
    }

    @Test
    fun `Jellyfin authorization header uses MediaBrowser scheme and only adds Token when present`() {
        val anonymous = buildJellyfinAuthHeader("dev-1", null)
        assertTrue(anonymous.startsWith("MediaBrowser Client=\"Lumen\""))
        assertTrue(anonymous.contains("DeviceId=\"dev-1\""))
        assertFalse(anonymous.contains("Token="))

        val authed = buildJellyfinAuthHeader("dev-1", "abc123")
        assertTrue(authed.endsWith(", Token=\"abc123\""))
    }

    @Test
    fun `AppUpdateChecker compares semantic versions and parses GitHub release APK asset`() {
        assertTrue(AppUpdateChecker.isNewerVersion("0.1.0-beta", "v0.1.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("0.1.0-beta", "v0.2.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0", "v1.2.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.2.0", "2.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.2.0", "v1.2.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("2.0.0", "v1.9.9"))

        val checker = AppUpdateChecker(OkHttpClient(), json)
        val releaseJson = """
            {
              "tag_name": "v1.4.0",
              "body": "Added ASS subtitles and Live TV EPG",
              "html_url": "https://github.com/prerakchavda/Lumen/releases/tag/v1.4.0",
              "prerelease": false,
              "draft": false,
              "assets": [
                {"name": "lumen-tv-v1.4.0.apk", "browser_download_url": "https://github.com/prerakchavda/Lumen/releases/download/v1.4.0/lumen-tv-v1.4.0.apk"}
              ]
            }
        """.trimIndent()

        val update = checker.parseRelease(releaseJson, "1.0.0")
        assertNotNull(update)
        assertEquals("v1.4.0", update!!.latestVersion)
        assertTrue(update.downloadUrl!!.endsWith(".apk"))
        assertNull(checker.parseRelease(releaseJson, "1.4.0"))
    }

    @Test
    fun `stable updater pairs the versioned APK with its own checksum regardless of asset order`() {
        val checker = AppUpdateChecker(OkHttpClient(), json)
        val release = """
            {
              "tag_name": "v0.9.31",
              "assets": [
                {"name": "other.apk.sha256", "browser_download_url": "other-checksum"},
                {"name": "other.apk", "browser_download_url": "other"},
                {"name": "lumen-tv-v0.9.31.apk", "browser_download_url": "release"},
                {"name": "lumen-tv-v0.9.31.apk.sha256", "browser_download_url": "release-checksum"}
              ]
            }
        """.trimIndent()
        val update = requireNotNull(checker.parseRelease(release, "0.9.28"))
        assertEquals("release", update.downloadUrl)
        assertEquals("release-checksum", update.sha256Url)
        assertNull(checker.parseRelease(release, "0.9.31"))
        val ambiguous = release.replace("lumen-tv-v0.9.31.apk.sha256", "unknown.sha256")
        assertNull(requireNotNull(checker.parseRelease(ambiguous, "0.9.28")).downloadUrl)
    }

    @Test
    fun `AppUpdateInstaller validates release URLs, filenames, and APK magic header`() {
        assertTrue(
            AppUpdateInstaller.isTrustedReleaseUrl(
                "https://github.com/prerakchavda/Lumen/releases/download/v0.10.0/lumen-tv-v0.10.0.apk"
            )
        )
        assertTrue(
            AppUpdateInstaller.isTrustedReleaseUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-123/lumen.apk"
            )
        )
        assertFalse(
            AppUpdateInstaller.isTrustedReleaseUrl(
                "http://github.com/prerakchavda/Lumen/releases/download/v0.10.0/lumen.apk"
            )
        )
        assertFalse(AppUpdateInstaller.isTrustedReleaseUrl("https://evil-github.com/lumen.apk"))
        assertFalse(AppUpdateInstaller.isTrustedReleaseUrl("https://example.com/lumen.apk"))

        assertEquals("lumen-update-v0.10.0.apk", AppUpdateInstaller.apkFileNameForVersion("v0.10.0"))
        assertEquals("lumen-update-v0.10.0.apk", AppUpdateInstaller.apkFileNameForVersion("../../v0.10.0"))
        assertEquals("lumen-update-latest.apk", AppUpdateInstaller.apkFileNameForVersion("   "))

        val validApk = File(tempFolder.root, "valid.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
        }
        val htmlPage = File(tempFolder.root, "error.apk").apply {
            writeText("<html>502 Bad Gateway</html>")
        }
        assertTrue(AppUpdateInstaller.hasZipApkMagic(validApk))
        assertFalse(AppUpdateInstaller.hasZipApkMagic(htmlPage))
    }

    @Test
    fun `AppUpdateInstaller downloads, verifies, caches, and cleans up stale APKs`() = runTest {
        val updatesDir = tempFolder.newFolder("updates")
        val staleFile = File(updatesDir, "lumen-update-v0.7.0.apk").apply { writeText("old") }
        val payload = java.io.ByteArrayOutputStream().use { baos ->
            java.util.zip.ZipOutputStream(baos).use { zos ->
                zos.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
                zos.putNextEntry(java.util.zip.ZipEntry("AndroidManifest.xml"))
                zos.write(ByteArray(100_000) { i -> (i % 251).toByte() })
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        var networkCalls = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                networkCalls++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(payload.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                    .build()
            }
            .build()

        val progressEvents = mutableListOf<Pair<Long, Long>>()
        val url = "https://github.com/prerakchavda/Lumen/releases/download/v0.10.0/lumen-tv-v0.10.0.apk"

        val downloaded = AppUpdateInstaller.downloadApkToFile(
            client = client,
            rawUrl = url,
            targetDir = updatesDir,
            version = "v0.10.0"
        ) { read, total -> progressEvents += read to total }

        assertEquals(1, networkCalls)
        assertFalse(staleFile.exists())
        assertTrue(downloaded.isFile)
        assertEquals(payload.size.toLong(), downloaded.length())
        assertTrue(progressEvents.last() == payload.size.toLong() to payload.size.toLong())
        assertFalse(File(updatesDir, "${downloaded.name}.part").exists())

        // Re-running for the same version reuses the verified cached APK without re-downloading.
        val cached = AppUpdateInstaller.downloadApkToFile(
            client = client,
            rawUrl = url,
            targetDir = updatesDir,
            version = "v0.10.0"
        )
        assertEquals(1, networkCalls)
        assertEquals(downloaded.absolutePath, cached.absolutePath)
    }

    @Test
    fun `AppUpdateInstaller rejects non-APK response bodies and removes partial files`() = runTest {
        val updatesDir = tempFolder.newFolder("updates_invalid")
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("<html>Not an APK</html>".toResponseBody("text/html".toMediaType()))
                    .build()
            }
            .build()

        var thrown: IOException? = null
        try {
            AppUpdateInstaller.downloadApkToFile(
                client = client,
                rawUrl = "https://github.com/prerakchavda/Lumen/releases/download/v0.10.0/lumen.apk",
                targetDir = updatesDir,
                version = "v0.10.0"
            )
        } catch (e: IOException) {
            thrown = e
        }

        assertNotNull(thrown)
        assertTrue(updatesDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `AppUpdateChecker checkForUpdateResult distinguishes UpdateAvailable, UpToDate, and Failed`() = runTest {
        val releaseJson = """
            {
              "tag_name": "v2.0.0",
              "body": "Big release",
              "html_url": "https://github.com/prerakchavda/Lumen/releases/tag/v2.0.0",
              "prerelease": false,
              "draft": false,
              "assets": [
                {"name": "lumen-v2.0.0.apk", "browser_download_url": "https://github.com/prerakchavda/Lumen/releases/download/v2.0.0/lumen-v2.0.0.apk"}
              ]
            }
        """.trimIndent()

        val okClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(releaseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val checker = AppUpdateChecker(okClient, json)

        val avail = checker.checkForUpdateResult("1.0.0")
        assertTrue(avail is com.seerflix.tv.core.data.AppUpdateCheckResult.UpdateAvailable)
        assertEquals(
            "v2.0.0",
            (avail as com.seerflix.tv.core.data.AppUpdateCheckResult.UpdateAvailable).info.latestVersion
        )

        val upToDate = checker.checkForUpdateResult("2.0.0")
        assertEquals(com.seerflix.tv.core.data.AppUpdateCheckResult.UpToDate, upToDate)

        val errClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()
        val failed = AppUpdateChecker(errClient, json).checkForUpdateResult("1.0.0")
        assertEquals(com.seerflix.tv.core.data.AppUpdateCheckResult.Failed, failed)
    }

    @Test
    fun `SessionPreferences autoUpdateEnabled defaults to false and persists changes`() = runTest {
        val prefsFile = File(tempFolder.newFolder("prefs_auto_update"), "test.preferences_pb")
        val prefs = SessionPreferences(prefsFile, json)

        assertFalse(prefs.cachedAutoUpdateEnabled)
        assertFalse(prefs.autoUpdateEnabledFlow.first())

        prefs.setAutoUpdateEnabled(true)
        assertTrue(prefs.cachedAutoUpdateEnabled)
        assertTrue(prefs.autoUpdateEnabledFlow.first())

        prefs.setAutoUpdateEnabled(false)
        assertFalse(prefs.cachedAutoUpdateEnabled)
        assertFalse(prefs.autoUpdateEnabledFlow.first())
    }

    @Test
    fun `localized auto-update format strings format safely across all languages`() {
        for (lang in listOf("en", "es", "fr", "de", "ja")) {
            val s = com.seerflix.tv.core.i18n.stringsForLanguage(lang)
            assertTrue(s.settingsCheckUpdatesDesc.format("0.9.10").contains("0.9.10"))
            assertTrue(s.settingsUpdateUpToDate.format("0.9.10").contains("0.9.10"))
            assertTrue(s.settingsUpdateFound.format("v1.0.0").contains("v1.0.0"))
            assertTrue(s.settingsAutoUpdateTitle.isNotBlank())
            assertTrue(s.updateAutoToggleLabel.isNotBlank())
        }
    }
}
