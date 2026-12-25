package com.seerflix.tv.core.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.seerflix.tv.core.model.AppUpdateInfo
import com.seerflix.tv.core.network.GeneralClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

@Immutable
sealed interface AppUpdateInstallState {
    data object Idle : AppUpdateInstallState

    data class Downloading(
        val bytesRead: Long,
        val totalBytes: Long
    ) : AppUpdateInstallState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }

    data class NeedsInstallPermission(val apkPath: String) : AppUpdateInstallState

    data class ReadyToInstall(val apkPath: String) : AppUpdateInstallState

    data class Failed(val message: String) : AppUpdateInstallState
}

/**
 * Downloads a GitHub release APK into app-private cache (`cacheDir/updates/`) and hands it to the
 * Android TV package installer via [FileProvider]. Because updates install in-place, the new APK
 * must share the installed app's signing certificate.
 */
@Singleton
class AppUpdateInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    @GeneralClient private val okHttpClient: OkHttpClient
) {
    /**
     * The automatic update check and the button in Settings can both download: they write the same
     * `.part` file. The second one waits, and then finds the finished APK of the first.
     */
    private val downloadMutex = Mutex()

    private val updatesDir: File
        get() = File(context.cacheDir, UPDATES_SUBDIR)

    private val downloadClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.MINUTES)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun downloadApk(
        updateInfo: AppUpdateInfo,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        val url = updateInfo.downloadUrl?.trim().orEmpty()
        if (url.isBlank()) {
            throw IOException("Release does not include an APK asset.")
        }
        downloadMutex.withLock {
            downloadVerified(downloadClient, updateInfo, updatesDir, ::verifyApkMatchesInstalledApp, onProgress)
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    }

    /**
     * Opens Android TV's "Install unknown apps" toggle for Lumen. Returns false when the device's
     * Settings app doesn't expose that activity (some TV boxes prompt inline from the installer
     * instead).
     */
    fun openUnknownAppSourcesSettings(): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            AppRelock.expectReturn()
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** Launches the system package installer for [apkPath] via [FileProvider]. */
    fun launchInstaller(apkPath: String): Boolean {
        val apkFile = File(apkPath)
        if (!hasZipApkMagic(apkFile) || !verifyApkMatchesInstalledApp(apkFile)) return false
        return runCatching {
            // Throws for a file outside the paths the provider shares.
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            AppRelock.expectReturn()
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /**
     * Ensures [apkFile] is a valid archive for our own `applicationId` signed by the same
     * certificate as the currently installed app (so a tampered/mismatched APK is rejected before
     * handing off to Android's package installer).
     */
    private fun verifyApkMatchesInstalledApp(apkFile: File): Boolean {
        return runCatching {
            val pm = context.packageManager
            val flags = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                android.content.pm.PackageManager.GET_SIGNATURES
            }
            val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return false
            if (archiveInfo.packageName != context.packageName) return false
            val installedInfo = pm.getPackageInfo(context.packageName, flags)
            val archiveDigests = signatureDigests(archiveInfo)
            val installedDigests = signatureDigests(installedInfo)
            archiveDigests.isNotEmpty() && archiveDigests == installedDigests
        }.getOrDefault(false)
    }

    private fun signatureDigests(info: android.content.pm.PackageInfo): Set<String> {
        val sigs = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            info.signingInfo?.let { si ->
                if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            info.signatures.orEmpty()
        }
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /** Removes cached update APKs once the app is up to date (saves storage on 8 GB TV sticks). */
    fun cleanupCachedApks() {
        // A download that is running owns the directory; its files are cleaned up another time.
        if (!downloadMutex.tryLock()) return
        try {
            updatesDir.listFiles()?.forEach { file ->
                if (file.isFile) runCatching { file.delete() }
            }
        } finally {
            downloadMutex.unlock()
        }
    }

    companion object {
        private const val UPDATES_SUBDIR = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val PROGRESS_STEP_BYTES = 65_536L
        private const val TRUSTED_REPO_RELEASE_PREFIX = "/prerakchavda/lumen/releases/"

        fun isTrustedReleaseUrl(rawUrl: String): Boolean {
            val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
            if (!parsed.isHttps) return false
            val host = parsed.host.lowercase()
            return when {
                host == "github.com" -> parsed.encodedPath.lowercase().startsWith(TRUSTED_REPO_RELEASE_PREFIX)
                host == "objects.githubusercontent.com" ||
                    host == "release-assets.githubusercontent.com" ||
                    host == "github-releases.githubusercontent.com" -> true
                else -> false
            }
        }

        fun parseSha256Digest(raw: String): String? {
            val token = raw.trim().lineSequence().firstOrNull()?.trim()?.split(Regex("\\s+"))?.firstOrNull().orEmpty()
            return token.lowercase().takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
        }

        fun computeFileSha256(file: File): String {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(16 * 1024)
            file.inputStream().use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n == -1) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        /**
         * The published checksum. A release that has one is only installed when it could be read:
         * this throws instead of letting the download go ahead unchecked.
         */
        internal suspend fun fetchExpectedSha256(client: OkHttpClient, shaUrl: String): String {
            val digest = if (isTrustedReleaseUrl(shaUrl)) {
                val call = client.newCall(Request.Builder().url(shaUrl).build())
                call.cancelledWithCoroutine {
                    call.execute().use { resp ->
                        resp.takeIf { it.isSuccessful && isTrustedReleaseUrl(it.request.url.toString()) }
                            ?.body?.string()?.let(::parseSha256Digest)
                    }
                }
            } else {
                null
            }
            return digest ?: throw IOException("Could not read the update's SHA-256 checksum.")
        }

        /**
         * Runs a blocking [block] on this call so that cancelling the coroutine aborts it, and is
         * reported as a cancellation rather than as the network error it causes.
         */
        private suspend inline fun <T> Call.cancelledWithCoroutine(block: () -> T): T {
            // Fire as soon as the job starts cancelling (not when it completes, which a coroutine
            // blocked inside execute()/read() never would), so Cancel aborts a stalled download.
            @OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
            val cancelHandle = coroutineContext[Job]?.invokeOnCompletion(
                onCancelling = true,
                invokeImmediately = true
            ) { cause ->
                if (cause != null) cancel()
            }
            return try {
                block()
            } catch (e: IOException) {
                coroutineContext.ensureActive()
                throw e
            } finally {
                cancelHandle?.dispose()
            }
        }

        /** Checksum, download and signature check of one release. */
        internal suspend fun downloadVerified(
            client: OkHttpClient,
            updateInfo: AppUpdateInfo,
            targetDir: File,
            isInstallable: (File) -> Boolean,
            onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> }
        ): File {
            val shaUrl = updateInfo.sha256Url?.trim()?.takeIf { it.isNotBlank() }
            val file = downloadApkToFile(
                client = client,
                rawUrl = updateInfo.downloadUrl.orEmpty().trim(),
                targetDir = targetDir,
                version = updateInfo.latestVersion,
                expectedSha256 = shaUrl?.let { fetchExpectedSha256(client, it) },
                onProgress = onProgress
            )
            if (!isInstallable(file)) {
                runCatching { file.delete() }
                throw IOException("Downloaded APK does not match Lumen's package or signing certificate.")
            }
            return file
        }

        fun apkFileNameForVersion(version: String): String {
            val clean = version.trim()
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .trim('_', '.')
            val safe = clean.ifBlank { "latest" }.take(40)
            return "lumen-update-$safe.apk"
        }

        /** APKs are ZIP archives; verifying the local file header catches HTML error pages. */
        fun hasZipApkMagic(file: File): Boolean {
            if (!file.isFile || file.length() < 4L) return false
            val header = ByteArray(4)
            val read = runCatching {
                file.inputStream().use { it.read(header) }
            }.getOrDefault(0)
            return read == 4 &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }

        /** Also checks ZIP central directory structure so truncated APKs aren't reused. */
        internal fun isCompleteZipArchive(file: File): Boolean {
            if (!hasZipApkMagic(file)) return false
            return runCatching {
                java.util.zip.ZipFile(file).use { zip ->
                    zip.getEntry("AndroidManifest.xml") != null || zip.size() > 0
                }
            }.getOrDefault(false)
        }

        internal suspend fun downloadApkToFile(
            client: OkHttpClient,
            rawUrl: String,
            targetDir: File,
            version: String,
            expectedSha256: String? = null,
            onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> }
        ): File {
            if (!isTrustedReleaseUrl(rawUrl)) {
                throw IOException("Untrusted update download URL.")
            }
            if (!targetDir.exists() && !targetDir.mkdirs()) {
                throw IOException("Could not create update cache directory.")
            }

            val targetFile = File(targetDir, apkFileNameForVersion(version))
            // Reuse a complete, verified APK if the user already downloaded this exact version.
            if (isCompleteZipArchive(targetFile) &&
                (expectedSha256 == null || computeFileSha256(targetFile).equals(expectedSha256, ignoreCase = true))
            ) {
                val len = targetFile.length()
                onProgress(len, len)
                return targetFile
            }

            // Remove stale files from earlier versions or interrupted downloads before writing.
            targetDir.listFiles()?.forEach { existing ->
                if (existing.isFile) runCatching { existing.delete() }
            }

            val partFile = File(targetDir, "${targetFile.name}.part")
            val request = Request.Builder()
                .url(rawUrl)
                .header("Accept", "application/octet-stream")
                .build()
            val call = client.newCall(request)
            try {
                return call.cancelledWithCoroutine {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IOException("Download failed (HTTP ${response.code}).")
                        }
                        val finalUrl = response.request.url.toString()
                        if (!isTrustedReleaseUrl(finalUrl)) {
                            throw IOException("Update redirected to an untrusted host.")
                        }
                        val body = response.body ?: throw IOException("Empty download response.")
                        val totalBytes = body.contentLength()
                        onProgress(0L, totalBytes)

                        val buffer = ByteArray(16 * 1024)
                        var bytesRead = 0L
                        var lastReported = 0L
                        val digest = java.security.MessageDigest.getInstance("SHA-256")

                        body.byteStream().use { input ->
                            FileOutputStream(partFile).use { output ->
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val count = input.read(buffer)
                                    if (count == -1) break
                                    output.write(buffer, 0, count)
                                    digest.update(buffer, 0, count)
                                    bytesRead += count
                                    if (bytesRead - lastReported >= PROGRESS_STEP_BYTES) {
                                        lastReported = bytesRead
                                        onProgress(bytesRead, totalBytes)
                                    }
                                }
                                output.fd.sync()
                            }
                        }

                        if (totalBytes > 0L && bytesRead < totalBytes) {
                            throw IOException("Download was interrupted before completing.")
                        }
                        if (!hasZipApkMagic(partFile)) {
                            throw IOException("Downloaded file is not a valid APK.")
                        }
                        if (expectedSha256 != null) {
                            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                            if (!actualSha.equals(expectedSha256, ignoreCase = true)) {
                                throw IOException("Downloaded APK failed SHA-256 integrity check.")
                            }
                        }

                        if (targetFile.exists()) targetFile.delete()
                        if (!partFile.renameTo(targetFile)) {
                            partFile.copyTo(targetFile, overwrite = true)
                            partFile.delete()
                        }
                        onProgress(bytesRead, if (totalBytes > 0L) totalBytes else bytesRead)
                        targetFile
                    }
                }
            } catch (t: Throwable) {
                runCatching { partFile.delete() }
                throw t
            }
        }
    }
}
