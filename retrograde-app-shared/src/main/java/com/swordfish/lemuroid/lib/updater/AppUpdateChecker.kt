package com.swordfish.lemuroid.lib.updater

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.util.concurrent.TimeUnit

class AppUpdateChecker(
    private val appContext: Context,
    okHttpClient: OkHttpClient,
    private val sharedPreferences: Lazy<SharedPreferences>,
) {
    private val updateHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(HTTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(HTTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val checkMutex = Mutex()

    suspend fun checkForUpdates(
        currentVersionName: String,
        isManual: Boolean,
    ): AppUpdateCheckResult =
        withContext(Dispatchers.IO) {
            checkMutex.withLock {
                val prefs = sharedPreferences.get()
                val now = System.currentTimeMillis()
                if (!isManual) {
                    val lastCheckMs = prefs.getLong(PREF_KEY_LAST_CHECK_MS, 0L)
                    if (now - lastCheckMs < AUTO_CHECK_COOLDOWN_MS) {
                        return@withLock AppUpdateCheckResult.UpToDate
                    }
                }

                when (val fetchResult = fetchLatestStableRelease(prefs)) {
                    is FetchOutcome.Release -> {
                        prefs.edit().putLong(PREF_KEY_LAST_CHECK_MS, now).apply()
                        val release = fetchResult.release
                        if (release.draft || release.prerelease) {
                            return@withLock AppUpdateCheckResult.NoReleasesFound
                        }
                        if (!AppVersionComparator.isNewerStableRelease(release.tagName, currentVersionName)) {
                            return@withLock AppUpdateCheckResult.UpToDate
                        }
                        if (!isManual) {
                            val skippedTag = prefs.getString(PREF_KEY_SKIPPED_TAG, null)
                            if (skippedTag == release.tagName) {
                                return@withLock AppUpdateCheckResult.UpToDate
                            }
                        }
                        AppUpdateCheckResult.UpdateAvailable(toAvailableUpdate(release, currentVersionName))
                    }
                    FetchOutcome.NotPublished -> {
                        prefs.edit().putLong(PREF_KEY_LAST_CHECK_MS, now).apply()
                        AppUpdateCheckResult.NoReleasesFound
                    }
                    is FetchOutcome.Failure -> {
                        AppUpdateCheckResult.Error(fetchResult.message)
                    }
                }
            }
        }

    fun skipVersion(tagName: String) {
        sharedPreferences.get().edit()
            .putString(PREF_KEY_SKIPPED_TAG, tagName)
            .apply()
    }

    fun clearSkippedVersion() {
        sharedPreferences.get().edit()
            .remove(PREF_KEY_SKIPPED_TAG)
            .apply()
    }

    private fun fetchLatestStableRelease(prefs: SharedPreferences): FetchOutcome {
        return try {
            val cachedEtag = prefs.getString(PREF_KEY_ETAG, null)
            val cachedJson = prefs.getString(PREF_KEY_CACHED_JSON, null)

            val requestBuilder =
                Request.Builder()
                    .url(GITHUB_RELEASES_API_URL)
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .get()

            if (!cachedEtag.isNullOrBlank() && !cachedJson.isNullOrBlank()) {
                requestBuilder.header("If-None-Match", cachedEtag)
            }

            updateHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                when (response.code) {
                    304 -> {
                        val parsed = cachedJson?.let { decodeRelease(it) }
                        if (parsed != null) {
                            FetchOutcome.Release(parsed)
                        } else {
                            FetchOutcome.Failure("Cached release unavailable")
                        }
                    }
                    404 -> FetchOutcome.NotPublished
                    in 200..299 -> {
                        val body = response.body?.string()
                        if (body.isNullOrBlank()) {
                            return FetchOutcome.Failure("Empty response from GitHub")
                        }
                        val parsed = decodeRelease(body)
                            ?: return FetchOutcome.Failure("Invalid release payload")
                        val newEtag = response.header("ETag")
                        prefs.edit().apply {
                            putString(PREF_KEY_CACHED_JSON, body)
                            if (!newEtag.isNullOrBlank()) {
                                putString(PREF_KEY_ETAG, newEtag)
                            } else {
                                remove(PREF_KEY_ETAG)
                            }
                        }.apply()
                        FetchOutcome.Release(parsed)
                    }
                    else -> {
                        Timber.w("GitHub release check failed with HTTP %d", response.code)
                        FetchOutcome.Failure("HTTP ${response.code}")
                    }
                }
            }
        } catch (t: Throwable) {
            Timber.w(t, "Failed to check GitHub releases")
            FetchOutcome.Failure(t.localizedMessage ?: appContext.packageName)
        }
    }

    private fun decodeRelease(rawJson: String): GitHubReleaseResponse? =
        runCatching { json.decodeFromString(GitHubReleaseResponse.serializer(), rawJson) }.getOrNull()

    private fun toAvailableUpdate(
        release: GitHubReleaseResponse,
        currentVersionName: String,
    ): AvailableAppUpdate {
        val currentDisplay = AppVersionComparator.normalizeDisplayVersion(currentVersionName)
        val latestDisplay = AppVersionComparator.normalizeDisplayVersion(release.tagName)
        val releaseUrl = release.htmlUrl.takeIf { it.isNotBlank() } ?: GITHUB_RELEASES_LATEST_URL
        val matchingAsset = selectBestApkAsset(release.assets)
        val title = release.name?.trim().takeIf { !it.isNullOrEmpty() } ?: "AlphaLemuroid v$latestDisplay"
        val changelog = release.body?.trim().orEmpty()

        return AvailableAppUpdate(
            currentVersion = currentDisplay,
            latestVersion = latestDisplay,
            tagName = release.tagName,
            title = title,
            changelog = changelog,
            releaseUrl = releaseUrl,
            publishedAt = release.publishedAt,
            apkSizeBytes = matchingAsset?.size?.takeIf { it > 0L },
        )
    }

    private fun selectBestApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        for (abi in Build.SUPPORTED_ABIS) {
            val match = apks.firstOrNull { matchesAbiAsset(it.name, abi) }
            if (match != null) return match
        }
        return apks.firstOrNull { it.name.contains("universal", ignoreCase = true) } ?: apks.first()
    }

    private sealed interface FetchOutcome {
        data class Release(val release: GitHubReleaseResponse) : FetchOutcome

        data object NotPublished : FetchOutcome

        data class Failure(val message: String) : FetchOutcome
    }

    companion object {
        const val PREF_KEY_LAST_CHECK_MS = "pref_update_last_check_ms"
        const val PREF_KEY_ETAG = "pref_update_etag"
        const val PREF_KEY_CACHED_JSON = "pref_update_cached_json"
        const val PREF_KEY_SKIPPED_TAG = "pref_update_skipped_tag"
        private const val AUTO_CHECK_COOLDOWN_MS = 20L * 60L * 1000L
        private const val HTTP_TIMEOUT_SECONDS = 10L

        internal fun matchesAbiAsset(
            assetName: String,
            abi: String,
        ): Boolean {
            if (abi.equals("x86", ignoreCase = true)) {
                return assetName.replace("x86_64", "", ignoreCase = true)
                    .contains("x86", ignoreCase = true)
            }
            return assetName.contains(abi, ignoreCase = true)
        }
    }
}
