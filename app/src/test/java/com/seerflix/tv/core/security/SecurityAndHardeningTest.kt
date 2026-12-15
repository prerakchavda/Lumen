package com.seerflix.tv.core.security

import com.seerflix.tv.core.data.AppUpdateInstaller
import com.seerflix.tv.core.diagnostics.DiagnosticsRepository
import com.seerflix.tv.core.network.CompanionFormResult
import com.seerflix.tv.core.network.SecretCipher
import com.seerflix.tv.core.network.SetupCompanionServer
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.spec.SecretKeySpec

class SecurityAndHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        SecretCipher.keyOverrideForTesting = null
    }

    @Test
    fun `SecretCipher encrypts with unique IVs, decrypts round-trip, and passes legacy plaintext through`() {
        SecretCipher.keyOverrideForTesting = SecretKeySpec(ByteArray(32) { (it + 7).toByte() }, "AES")

        val secret = "super-secret-seerr-api-key-12345"
        val enc1 = SecretCipher.encrypt(secret)
        val enc2 = SecretCipher.encrypt(secret)

        assertTrue(enc1.startsWith("enc:v1:"))
        assertNotEquals(enc1, enc2)
        assertEquals(secret, SecretCipher.decrypt(enc1))
        assertEquals(secret, SecretCipher.decrypt(enc2))

        // Legacy unencrypted values stored before encryption was introduced must still read transparently.
        assertEquals("legacy-plaintext-token", SecretCipher.decrypt("legacy-plaintext-token"))
        assertEquals("", SecretCipher.decrypt(""))
        assertEquals("", SecretCipher.decrypt(null))

        // Tampered ciphertext returns empty rather than crashing or leaking garbage.
        val tampered = enc1.dropLast(4) + "AAAA"
        assertEquals("", SecretCipher.decrypt(tampered))
    }

    @Test
    fun `Diagnostics redacts Bearer tokens, encoded api_key, Emby headers, and JSON secret fields`() {
        val raw = """
            GET http://jf.local:8096/Items?api_key=abc123&next=http%3A%2F%2Fjf%2F%3Fapi_key%3DencodedSecret99
            Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig
            X-Emby-Token: deadbeef9999
            X-Lumen-User-Token: tok_user_secret
            {"seerrApiKey":"my-seerr-key","jellyfinToken":"my-jf-tok","password":"hunter2"}
        """.trimIndent()

        val redacted = DiagnosticsRepository.redact(raw)

        assertFalse(redacted.contains("abc123"))
        assertFalse(redacted.contains("encodedSecret99"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("deadbeef9999"))
        assertFalse(redacted.contains("tok_user_secret"))
        assertFalse(redacted.contains("my-seerr-key"))
        assertFalse(redacted.contains("my-jf-tok"))
        assertFalse(redacted.contains("hunter2"))
    }

    @Test
    fun `installer checks GitHub origin, SHA-256 and ZIP integrity`() = runTest {
        // Repo scoping: other GitHub repos must be rejected!
        assertTrue(
            AppUpdateInstaller.isTrustedReleaseUrl(
                "https://github.com/prerakchavda/Lumen/releases/download/v1.0.0/lumen.apk"
            )
        )
        assertFalse(
            AppUpdateInstaller.isTrustedReleaseUrl("https://github.com/attacker/evil/releases/download/v1.0.0/evil.apk")
        )
        assertFalse(
            AppUpdateInstaller.isTrustedReleaseUrl(
                "https://github.com/prerakchavda/other-repo/releases/download/v1.0.0/x.apk"
            )
        )

        // Truncated ZIP with only PK magic must fail isCompleteZipArchive
        val truncated = File(tempFolder.root, "truncated.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00))
        }
        assertFalse(AppUpdateInstaller.isCompleteZipArchive(truncated))

        // Valid ZIP archive with SHA-256 verification
        val validZipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.setLevel(Deflater.NO_COMPRESSION)
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write(ByteArray(70_000) { i -> (i % 199).toByte() })
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val expectedSha = MessageDigest.getInstance("SHA-256")
            .digest(validZipBytes)
            .joinToString("") { "%02x".format(it) }

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(validZipBytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                    .build()
            }
            .build()

        val updatesDir = tempFolder.newFolder("sha_updates")
        val url = "https://github.com/prerakchavda/Lumen/releases/download/v1.0.0/lumen-tv-v1.0.0.apk"

        // Mismatched SHA-256 must fail and clean up
        try {
            AppUpdateInstaller.downloadApkToFile(
                client = client,
                rawUrl = url,
                targetDir = updatesDir,
                version = "v1.0.0",
                expectedSha256 = "0".repeat(64)
            )
            fail("Expected IOException for SHA-256 mismatch")
        } catch (_: IOException) {
            // expected
        }

        // Matching SHA-256 succeeds
        val okFile = AppUpdateInstaller.downloadApkToFile(
            client = client,
            rawUrl = url,
            targetDir = updatesDir,
            version = "v1.0.0",
            expectedSha256 = expectedSha
        )
        assertTrue(okFile.isFile)
        assertTrue(AppUpdateInstaller.isCompleteZipArchive(okFile))
    }

    @Test
    fun `setup checks host and UTF-8 length, sets headers and expires saved token`() {
        val received = mutableListOf<CompanionFormResult>()
        val server = SetupCompanionServer()
        val urlStr = server.start(
            currentValues = CompanionFormResult(
                jellyfinUrl = "http://192.168.1.10:8096",
                seerrUrl = "http://192.168.1.10:5055"
            ),
            onSubmitted = { received += it }
        )
        try {
            if (urlStr == null) return // Skip gracefully if VM has no non-loopback LAN interface
            val parsed = URL(urlStr)
            val token = parsed.path.trim('/')
            val host = parsed.host
            val port = parsed.port

            // 1. Invalid Host header (DNS rebinding) -> 403 Forbidden
            Socket(host, port).use { sock ->
                val out = sock.getOutputStream()
                out.write(
                    "GET /$token/ HTTP/1.1\r\nHost: evil.attacker.test\r\nConnection: close\r\n\r\n".toByteArray()
                )
                out.flush()
                val resp = sock.getInputStream().bufferedReader().readText()
                assertTrue("Expected 403 for forged Host header, got: $resp", resp.startsWith("HTTP/1.1 403"))
            }

            // 2. Negative Content-Length -> 400 Bad Request
            Socket(host, port).use { sock ->
                val out = sock.getOutputStream()
                out.write(
                    (
                        "POST /$token/save HTTP/1.1\r\nHost: $host:$port\r\n" +
                            "Content-Length: -5\r\nConnection: close\r\n\r\n"
                        ).toByteArray()
                )
                out.flush()
                val resp = sock.getInputStream().bufferedReader().readText()
                assertTrue("Expected 400 for negative Content-Length, got: $resp", resp.startsWith("HTTP/1.1 400"))
            }

            // 3. Valid GET returns security headers
            val getConn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
            }
            assertEquals(200, getConn.responseCode)
            assertEquals("no-store", getConn.getHeaderField("Cache-Control"))
            assertEquals("DENY", getConn.getHeaderField("X-Frame-Options"))
            assertEquals("no-referrer", getConn.getHeaderField("Referrer-Policy"))
            getConn.disconnect()

            // 4. Valid POST with multi-byte UTF-8 body succeeds and consumes single-use token
            val form = "jellyfinUrl=http%3A%2F%2F192.168.1.99%3A8096" +
                "&seerrUrl=http%3A%2F%2F192.168.1.99%3A5055" +
                "&seerrApiKey=caf%C3%A9"
            val bodyBytes = form.toByteArray(Charsets.UTF_8)
            val postConn = (URL("http://$host:$port/$token/save").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
                setRequestProperty("Content-Length", bodyBytes.size.toString())
                outputStream.use { it.write(bodyBytes) }
            }
            assertEquals(200, postConn.responseCode)
            postConn.disconnect()
            assertEquals(1, received.size)
            assertEquals("http://192.168.1.99:8096", received.first().jellyfinUrl)
            assertEquals("café", received.first().seerrApiKey)

            // 5. Replaying the same token after successful save must be rejected (404)
            val replayConn = (URL("http://$host:$port/$token/save").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                outputStream.use { it.write(bodyBytes) }
            }
            assertEquals(404, replayConn.responseCode)
            replayConn.disconnect()
        } finally {
            server.close()
        }
    }
}
