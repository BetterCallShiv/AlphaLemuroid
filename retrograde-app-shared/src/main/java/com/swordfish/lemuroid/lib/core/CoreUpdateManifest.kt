package com.swordfish.lemuroid.lib.core

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.lib.BuildConfig
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest

@Serializable
data class CoreUpdateManifest(
    val schema: Int = 1,
    val generatedAt: String = "",
    val baseUrl: String = "",
    val cores: Map<String, CoreManifestEntry> = emptyMap(),
)

@Serializable
data class CoreManifestEntry(
    val kind: String = "",
    val updatedAt: String = "",
    val version: String? = null,
    val changelogUrl: String? = null,
    val changes: List<String> = emptyList(),
    val abis: Map<String, CoreAbiArtifact> = emptyMap(),
)

@Serializable
data class CoreAbiArtifact(
    val sha256: String,
    val soSize: Long = 0L,
    val downloadSize: Long = 0L,
    val urlPath: String,
    val isZip: Boolean = false,
)

@Serializable
data class InstalledCoreMetadata(
    val sha256: String,
    val fileSize: Long,
    val lastModified: Long,
    val version: String? = null,
    val updatedAt: String? = null,
    val bundledSha256AtDownload: String? = null,
    val appVersionCodeAtDownload: Int = 0,
)

object CoreUpdateStorage {
    const val REMOTE_MANIFEST_URL =
        "https://github.com/BetterCallShiv/AlphaLemuroidCores/releases/latest/download/cores_manifest.json"
    private const val REMOTE_RELEASES_DOWNLOAD_BASE =
        "https://github.com/BetterCallShiv/AlphaLemuroidCores/releases/download/"
    const val PREF_DEBUG_MANIFEST_OVERRIDE = "pref_key_debug_cores_manifest_override"
    private val ALLOWED_BASE_URL_PREFIXES =
        listOf(
            "https://github.com/BetterCallShiv/",
            "https://raw.githubusercontent.com/BetterCallShiv/",
        )
    private val DEBUG_LOCAL_SERVER_REGEX = Regex("^http://(10\\.0\\.2\\.2|127\\.0\\.0\\.1):\\d{1,5}/[A-Za-z0-9._/-]*$")
    private val DEBUG_TAG_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")
    private const val MANIFEST_FILE_NAME = "cores_manifest.json"
    private const val MANIFEST_CACHE_FILE_NAME = "manifest_cache.json"
    private const val PREF_MANIFEST_CHECKED_AT = "pref_key_cores_manifest_checked_at"
    private const val PREF_BUNDLED_SHA_PREFIX = "pref_key_bundled_core_sha256_"
    private const val MAX_MANIFEST_BYTES = 2 * 1024 * 1024

    private val json =
        Json {
            ignoreUnknownKeys = true
            prettyPrint = false
        }

    fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.startsWith("\\") || path.contains("://")) {
            return false
        }
        val normalized = path.replace('\\', '/')
        return normalized.split('/').none { it == ".." || it.isEmpty() }
    }

    fun isAllowedDebugLocalUrl(url: String): Boolean {
        if (url.contains("..") || !DEBUG_LOCAL_SERVER_REGEX.matches(url)) {
            return false
        }
        val hostAndPort = url.removePrefix("http://").substringBefore('/')
        val portStr = hostAndPort.substringAfter(':', "")
        val port = portStr.toIntOrNull() ?: return false
        return port in 1..65535
    }

    fun resolveDebugManifestOverride(
        overrideValue: String,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
    ): String {
        if (!isDebugBuild) {
            throw SecurityException("Debug manifest override is not allowed in release builds")
        }
        val trimmed = overrideValue.trim()
        if (isAllowedDebugLocalUrl(trimmed)) {
            return if (trimmed.endsWith(".json")) {
                trimmed
            } else {
                val base = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
                "$base$MANIFEST_FILE_NAME"
            }
        }
        if (!trimmed.contains("..") && DEBUG_TAG_REGEX.matches(trimmed)) {
            return "$REMOTE_RELEASES_DOWNLOAD_BASE$trimmed/$MANIFEST_FILE_NAME"
        }
        throw IllegalArgumentException("Invalid debug manifest override: $trimmed")
    }

    fun resolveManifestUrl(
        context: Context,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
    ): String {
        if (!isDebugBuild) {
            return REMOTE_MANIFEST_URL
        }
        val raw =
            SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
                .getString(PREF_DEBUG_MANIFEST_OVERRIDE, null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: return REMOTE_MANIFEST_URL
        return resolveDebugManifestOverride(raw, isDebugBuild = true)
    }

    fun isAllowedBaseUrl(
        baseUrl: String,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
    ): Boolean {
        val normalized = baseUrl.trim()
        if (normalized.isBlank() || !normalized.endsWith("/")) {
            return false
        }
        if (normalized.contains("..") || normalized.contains('?') || normalized.contains('#') || normalized.contains('@')) {
            return false
        }
        if (ALLOWED_BASE_URL_PREFIXES.any { normalized.startsWith(it) }) {
            return true
        }
        return isDebugBuild && isAllowedDebugLocalUrl(normalized)
    }

    fun buildArtifactUrl(
        baseUrl: String,
        artifact: CoreAbiArtifact,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
    ): String {
        val normalizedBase = baseUrl.trim()
        require(isAllowedBaseUrl(normalizedBase, isDebugBuild)) {
            "Disallowed or missing core baseUrl: $baseUrl"
        }
        require(isSafeRelativePath(artifact.urlPath)) {
            "Unsafe core artifact path: ${artifact.urlPath}"
        }
        return normalizedBase + artifact.urlPath.replace('\\', '/')
    }

    fun isCoreUpdateAvailable(
        installedSha256: String?,
        remoteArtifact: CoreAbiArtifact?,
    ): Boolean {
        if (installedSha256.isNullOrBlank() || remoteArtifact == null) return false
        return !installedSha256.equals(remoteArtifact.sha256, ignoreCase = true)
    }

    fun shouldPruneStaleOverride(
        meta: InstalledCoreMetadata?,
        currentBundledSha256: String,
        currentAppVersionCode: Int,
    ): Boolean {
        if (meta == null) return false
        if (!meta.bundledSha256AtDownload.isNullOrBlank()) {
            return !meta.bundledSha256AtDownload.equals(currentBundledSha256, ignoreCase = true)
        }
        return meta.appVersionCodeAtDownload in 1 until currentAppVersionCode
    }

    suspend fun fetchAndCacheManifest(
        api: CoreUpdater.CoreManagerApi,
        context: Context,
        directoriesManager: DirectoriesManager,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
    ): CoreUpdateManifest =
        withContext(Dispatchers.IO) {
            val url = resolveManifestUrl(context, isDebugBuild)
            val response = api.downloadFileNoCache(url)
            if (!response.isSuccessful) {
                response.errorBody()?.close()
                throw CoreDownloadException(
                    CoreDownloadError.SERVER,
                    "Failed to fetch core manifest (HTTP ${response.code()})",
                )
            }
            val rawBytes =
                response.body()?.use { stream ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_MANIFEST_BYTES) {
                            throw CoreDownloadException(
                                CoreDownloadError.MANIFEST,
                                "Core manifest exceeded size limit",
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                    output.toByteArray()
                } ?: throw CoreDownloadException(CoreDownloadError.MANIFEST, "Empty core manifest response")

            val text = rawBytes.toString(Charsets.UTF_8)
            val parsed =
                runCatching { parseManifest(text) }.getOrElse {
                    throw CoreDownloadException(CoreDownloadError.MANIFEST, "Invalid core manifest", it)
                }
            if (parsed.schema < 1 || parsed.cores.isEmpty()) {
                throw CoreDownloadException(
                    CoreDownloadError.MANIFEST,
                    "Core manifest is empty or unsupported (schema=${parsed.schema})",
                )
            }
            if (!isAllowedBaseUrl(parsed.baseUrl, isDebugBuild)) {
                throw CoreDownloadException(
                    CoreDownloadError.MANIFEST,
                    "Core manifest baseUrl is missing or not allowed: ${parsed.baseUrl}",
                )
            }

            val cacheFile = manifestCacheFile(directoriesManager)
            cacheFile.parentFile?.mkdirs()
            val tempFile = File(cacheFile.parentFile, "$MANIFEST_CACHE_FILE_NAME.tmp")
            tempFile.writeText(text, Charsets.UTF_8)
            if (!tempFile.renameTo(cacheFile)) {
                Timber.w("Atomic rename failed for core manifest cache; writing directly")
                cacheFile.writeText(text, Charsets.UTF_8)
                tempFile.safeDelete()
            }

            SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
                .edit()
                .putLong(PREF_MANIFEST_CHECKED_AT, System.currentTimeMillis())
                .apply()

            Timber.i(
                "Fetched core manifest (schema=%d, cores=%d, bytes=%d, generatedAt=%s)",
                parsed.schema,
                parsed.cores.size,
                rawBytes.size,
                parsed.generatedAt,
            )
            parsed
        }

    fun parseManifest(rawJson: String): CoreUpdateManifest {
        return json.decodeFromString(CoreUpdateManifest.serializer(), rawJson)
    }

    suspend fun loadCachedManifest(
        context: Context,
        directoriesManager: DirectoriesManager,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
    ): Pair<CoreUpdateManifest, Long>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = manifestCacheFile(directoriesManager)
                if (!file.isFile) return@withContext null
                val manifest = parseManifest(file.readText(Charsets.UTF_8))
                if (manifest.cores.isEmpty() || !isAllowedBaseUrl(manifest.baseUrl, isDebugBuild)) {
                    return@withContext null
                }
                val checkedAt =
                    SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
                        .getLong(PREF_MANIFEST_CHECKED_AT, file.lastModified())
                Timber.d("Loaded cached core manifest (cores=%d)", manifest.cores.size)
                manifest to checkedAt
            }.onFailure {
                Timber.w(it, "Failed to load cached core manifest")
            }.getOrNull()
        }

    fun sidecarFile(
        directoriesManager: DirectoriesManager,
        coreID: CoreID,
        versionDirectoryName: String = CoreUpdater.CORES_CACHE_VERSION,
    ): File = File(File(directoriesManager.getCoresDirectory(), versionDirectoryName), "${coreID.coreName}.meta.json")

    fun readSidecar(
        directoriesManager: DirectoriesManager,
        coreID: CoreID,
        versionDirectoryName: String = CoreUpdater.CORES_CACHE_VERSION,
    ): InstalledCoreMetadata? {
        val file = sidecarFile(directoriesManager, coreID, versionDirectoryName)
        if (!file.isFile) return null
        return runCatching {
            json.decodeFromString(InstalledCoreMetadata.serializer(), file.readText(Charsets.UTF_8))
        }.onFailure {
            Timber.w(it, "Failed to parse core sidecar for %s", coreID.coreName)
        }.getOrNull()
    }

    fun writeSidecar(
        directoriesManager: DirectoriesManager,
        coreID: CoreID,
        metadata: InstalledCoreMetadata,
        versionDirectoryName: String = CoreUpdater.CORES_CACHE_VERSION,
    ) {
        val file = sidecarFile(directoriesManager, coreID, versionDirectoryName)
        file.parentFile?.mkdirs()
        val tempFile = File(file.parentFile, "${file.name}.tmp")
        val encoded = json.encodeToString(InstalledCoreMetadata.serializer(), metadata)
        tempFile.writeText(encoded, Charsets.UTF_8)
        if (!tempFile.renameTo(file)) {
            Timber.w("Atomic rename failed for sidecar %s; writing directly", coreID.coreName)
            file.writeText(encoded, Charsets.UTF_8)
            tempFile.safeDelete()
        }
    }

    fun deleteSidecar(
        directoriesManager: DirectoriesManager,
        coreID: CoreID,
    ) {
        val coresDir = directoriesManager.getCoresDirectory()
        coresDir.walkBottomUp()
            .filter { it.isFile && it.name == "${coreID.coreName}.meta.json" }
            .forEach { it.safeDelete() }
    }

    suspend fun resolveDownloadedSha256(
        context: Context,
        directoriesManager: DirectoriesManager,
        coreID: CoreID,
        downloadedFile: File,
    ): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val versionDir = downloadedFile.parentFile?.name ?: CoreUpdater.CORES_CACHE_VERSION
                val length = downloadedFile.length()
                val modified = downloadedFile.lastModified()
                val existing = readSidecar(directoriesManager, coreID, versionDir)
                if (existing != null &&
                    existing.fileSize == length &&
                    existing.lastModified == modified &&
                    existing.sha256.isNotBlank()
                ) {
                    return@withContext existing.sha256
                }
                val computed = computeFileSha256(downloadedFile)
                writeSidecar(
                    directoriesManager,
                    coreID,
                    InstalledCoreMetadata(
                        sha256 = computed,
                        fileSize = length,
                        lastModified = modified,
                        version = existing?.version,
                        updatedAt = existing?.updatedAt,
                        bundledSha256AtDownload = existing?.bundledSha256AtDownload,
                        appVersionCodeAtDownload =
                            existing?.appVersionCodeAtDownload ?: resolveAppVersionCode(context),
                    ),
                    versionDir,
                )
                computed
            }.getOrElse {
                Timber.w(it, "Failed to hash downloaded core %s", coreID.coreName)
                null
            }
        }

    suspend fun resolveBundledSha256(
        context: Context,
        coreID: CoreID,
        bundledFile: File,
    ): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val stamp = resolveAppInstallStamp(appContext)
                val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
                val key = "$PREF_BUNDLED_SHA_PREFIX${coreID.coreName}"
                val cached = prefs.getString(key, null)
                if (cached != null) {
                    val separator = cached.indexOf('|')
                    if (separator > 0 && cached.substring(0, separator) == stamp) {
                        return@withContext cached.substring(separator + 1)
                    }
                }
                val computed = computeFileSha256(bundledFile)
                prefs.edit().putString(key, "$stamp|$computed").apply()
                computed
            }.getOrElse {
                Timber.w(it, "Failed to hash bundled core %s", coreID.coreName)
                null
            }
        }

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        FileInputStream(file).buffered().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun resolveAppVersionCode(context: Context): Int =
        runCatching {
            val info = getPackageInfo(context.applicationContext)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        }.getOrDefault(0)

    private fun resolveAppInstallStamp(context: Context): String =
        runCatching {
            val info = getPackageInfo(context)
            val code =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
            "${code}_${info.lastUpdateTime}"
        }.getOrDefault("0_0")

    private fun getPackageInfo(context: Context) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }

    private fun manifestCacheFile(directoriesManager: DirectoriesManager): File =
        File(directoriesManager.getCoresDirectory(), MANIFEST_CACHE_FILE_NAME)
}
