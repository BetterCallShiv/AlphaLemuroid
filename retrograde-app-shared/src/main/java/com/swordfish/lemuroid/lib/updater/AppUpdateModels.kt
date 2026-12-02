package com.swordfish.lemuroid.lib.updater

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val GITHUB_OWNER = "BetterCallShiv"
const val GITHUB_REPO = "AlphaLemuroid"
const val GITHUB_RELEASES_LATEST_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
const val GITHUB_RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

@Serializable
data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String = GITHUB_RELEASES_LATEST_URL,
    @SerialName("published_at") val publishedAt: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList(),
)

@Serializable
data class GitHubReleaseAsset(
    val name: String,
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

data class AvailableAppUpdate(
    val currentVersion: String,
    val latestVersion: String,
    val tagName: String,
    val title: String,
    val changelog: String,
    val releaseUrl: String,
    val publishedAt: String?,
    val apkSizeBytes: Long?,
)

sealed interface AppUpdateCheckResult {
    data class UpdateAvailable(val update: AvailableAppUpdate) : AppUpdateCheckResult

    data object UpToDate : AppUpdateCheckResult

    data object NoReleasesFound : AppUpdateCheckResult

    data class Error(val message: String) : AppUpdateCheckResult
}

internal object AppVersionComparator {
    private val LEADING_PREFIX_REGEX = Regex("^(?:alpha-?v?|v)", RegexOption.IGNORE_CASE)
    private val TRAILING_DEBUG_REGEX = Regex("(?:-debug)+$", RegexOption.IGNORE_CASE)
    private val UNSTABLE_SUFFIX_REGEX = Regex("-(?:alpha|beta|rc|dev|snapshot|pre|debug)", RegexOption.IGNORE_CASE)

    fun normalizeDisplayVersion(rawVersion: String): String {
        return rawVersion
            .trim()
            .replace(LEADING_PREFIX_REGEX, "")
            .replace(TRAILING_DEBUG_REGEX, "")
            .trim()
    }

    fun isNewerStableRelease(
        remoteTag: String,
        currentVersion: String,
    ): Boolean {
        val rawRemoteWithoutPrefix = remoteTag.trim().replace(LEADING_PREFIX_REGEX, "").trim()
        if (rawRemoteWithoutPrefix.isEmpty() || UNSTABLE_SUFFIX_REGEX.containsMatchIn(rawRemoteWithoutPrefix)) {
            return false
        }
        val cleanRemote = normalizeDisplayVersion(remoteTag)
        val cleanCurrent = normalizeDisplayVersion(currentVersion)
        val remoteParts = parseNumericParts(cleanRemote) ?: return false
        val currentParts = parseNumericParts(cleanCurrent) ?: return false

        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val remoteNum = remoteParts.getOrElse(i) { 0 }
            val currentNum = currentParts.getOrElse(i) { 0 }
            if (remoteNum != currentNum) {
                return remoteNum > currentNum
            }
        }
        return false
    }

    private fun parseNumericParts(cleanVersion: String): List<Int>? {
        val corePart = cleanVersion.substringBefore('-').substringBefore('+')
        if (corePart.isEmpty()) return null
        val segments = corePart.split('.')
        val numbers = segments.map { it.toIntOrNull() ?: return null }
        return if (numbers.isEmpty()) null else numbers
    }
}
