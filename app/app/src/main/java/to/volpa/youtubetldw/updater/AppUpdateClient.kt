package to.volpa.youtubetldw.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import to.volpa.youtubetldw.gemini.GeminiSseParser
import to.volpa.youtubetldw.gemini.OkHttpGeminiClient
import java.io.File
import java.io.IOException

internal data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String? = null,
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name")
    val tagName: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val body: String? = null,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url")
    val downloadUrl: String = "",
)

/**
 * Checks GitHub Releases for newer `v*` releases of YouTube TL;DW (ignoring `cobalt-v*` releases)
 * and downloads the signed release APK for in-app installation on Android TV.
 */
internal class AppUpdateClient(
    private val httpClient: OkHttpClient = OkHttpGeminiClient.defaultHttpClient(),
    private val releasesUrl: String = DEFAULT_RELEASES_URL,
) {
    /**
     * Queries GitHub Releases and returns an [AppReleaseInfo] if a newer `v*` release with an APK
     * asset is available, or `null` if [currentVersion] is already up to date.
     *
     * @throws IOException if the GitHub API request fails or returns a non-2xx status.
     */
    suspend fun checkForUpdate(currentVersion: String): AppReleaseInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(releasesUrl)
            .header("Accept", "application/vnd.github+json")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Update check failed (HTTP ${response.code}).")
            }
            val bodyText = response.body.string()
            val releases = GeminiSseParser.json.decodeFromString<List<GitHubReleaseDto>>(bodyText)

            val candidate = releases.firstOrNull { release ->
                !release.draft &&
                    !release.prerelease &&
                    release.tagName.startsWith("v") &&
                    release.assets.any { it.name.endsWith(".apk") && it.downloadUrl.isNotBlank() }
            } ?: return@withContext null

            val latestVersion = candidate.tagName.removePrefix("v")
            if (!isNewerVersion(latest = latestVersion, current = currentVersion)) {
                return@withContext null
            }

            val apkAsset = candidate.assets.first { it.name.endsWith(".apk") && it.downloadUrl.isNotBlank() }
            AppReleaseInfo(
                tagName = candidate.tagName,
                versionName = latestVersion,
                apkUrl = apkAsset.downloadUrl,
                releaseNotes = candidate.body?.trim()?.takeIf { it.isNotEmpty() },
            )
        }
    }

    /**
     * Downloads [apkUrl] atomically into [destinationFile].
     *
     * @throws IOException on network or HTTP failure.
     */
    suspend fun downloadApk(apkUrl: String, destinationFile: File): File = withContext(Dispatchers.IO) {
        destinationFile.parentFile?.mkdirs()
        val tempFile = File(destinationFile.parentFile, "${destinationFile.name}.tmp")

        val request = Request.Builder().url(apkUrl).get().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to download update APK (HTTP ${response.code}).")
            }
            response.body.byteStream().use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }

        if (destinationFile.exists()) {
            destinationFile.delete()
        }
        if (!tempFile.renameTo(destinationFile)) {
            throw IOException("Failed to finalize downloaded APK file.")
        }
        destinationFile
    }

    companion object {
        const val DEFAULT_RELEASES_URL =
            "https://api.github.com/repos/NiltonVolpato/youtube-tldw/releases"

        fun isNewerVersion(latest: String, current: String): Boolean {
            val latestParts = parseSemver(latest) ?: return false
            val currentParts = parseSemver(current) ?: return false
            val maxLen = maxOf(latestParts.size, currentParts.size)
            for (index in 0 until maxLen) {
                val l = latestParts.getOrElse(index) { 0 }
                val c = currentParts.getOrElse(index) { 0 }
                if (l != c) return l > c
            }
            return false
        }

        private fun parseSemver(version: String): List<Int>? {
            val cleaned = version.trim().removePrefix("v").substringBefore('-')
            if (cleaned.isEmpty()) return null
            val parts = cleaned.split('.')
            val parsed = parts.map { it.toIntOrNull() ?: return null }
            return parsed.takeIf { it.isNotEmpty() }
        }
    }
}
