package com.seerflix.tv.core.data

import com.seerflix.tv.BuildConfig
import com.seerflix.tv.core.model.AppUpdateInfo
import com.seerflix.tv.core.network.GeneralClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList(),
    val prerelease: Boolean = false,
    val draft: Boolean = false
)

sealed interface AppUpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckResult
    data object UpToDate : AppUpdateCheckResult
    data object Failed : AppUpdateCheckResult
}

@Singleton
class AppUpdateChecker @Inject constructor(
    @GeneralClient private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): AppUpdateInfo? = when (val result = checkForUpdateResult(currentVersion)) {
        is AppUpdateCheckResult.UpdateAvailable -> result.info
        AppUpdateCheckResult.UpToDate,
        AppUpdateCheckResult.Failed -> null
    }

    suspend fun checkForUpdateResult(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use AppUpdateCheckResult.Failed
                val body = response.body?.string() ?: return@use AppUpdateCheckResult.Failed
                val parsed = parseRelease(body, currentVersion)
                if (parsed != null) {
                    AppUpdateCheckResult.UpdateAvailable(parsed)
                } else {
                    AppUpdateCheckResult.UpToDate
                }
            }
        }.getOrElse { AppUpdateCheckResult.Failed }
    }

    fun parseRelease(rawJson: String, currentVersion: String): AppUpdateInfo? {
        val dto = runCatchingCancellable {
            json.decodeFromString<GitHubReleaseDto>(rawJson)
        }.getOrNull() ?: return null

        if (dto.draft || dto.prerelease) return null
        val latest = dto.tagName.trim()
        if (latest.isBlank() || !isNewerVersion(currentVersion, latest)) return null

        val packages = dto.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        val apkAsset = packages.firstOrNull { it.name.equals("lumen-tv-$latest.apk", ignoreCase = true) }
            ?: packages.firstOrNull()
        val checksums = dto.assets.filter { it.name.endsWith(".sha256", ignoreCase = true) }
        val checksum = checksums.firstOrNull { it.name.equals("${apkAsset?.name}.sha256", ignoreCase = true) }
            ?: checksums.singleOrNull()?.takeIf { packages.size == 1 }
        val sha256Url = checksum?.browserDownloadUrl?.takeIf { it.isNotBlank() }
        // Preserve older releases without checksums. Ambiguous metadata only offers the release page.
        val apkUrl = apkAsset?.browserDownloadUrl?.takeIf { checksums.isEmpty() || sha256Url != null }
        return AppUpdateInfo(
            latestVersion = latest,
            releaseNotes = dto.body?.trim().orEmpty(),
            downloadUrl = apkUrl,
            htmlUrl = dto.htmlUrl.ifBlank { FALLBACK_RELEASES_URL },
            sha256Url = sha256Url
        )
    }

    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/prerakchavda/Lumen/releases/latest"
        private const val FALLBACK_RELEASES_URL =
            "https://github.com/prerakchavda/Lumen/releases"

        fun isNewerVersion(current: String, latest: String): Boolean {
            val curParts = parseVersionParts(current)
            val latParts = parseVersionParts(latest)
            val maxLen = maxOf(curParts.size, latParts.size)
            for (i in 0 until maxLen) {
                val c = curParts.getOrElse(i) { 0 }
                val l = latParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }

        private fun parseVersionParts(raw: String): List<Int> {
            return raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .split(".")
                .mapNotNull { it.trim().toIntOrNull() }
        }
    }
}
