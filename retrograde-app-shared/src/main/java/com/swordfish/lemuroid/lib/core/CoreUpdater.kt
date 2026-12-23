package com.swordfish.lemuroid.lib.core

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Process
import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Streaming
import retrofit2.http.Url
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.channels.FileLock
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

data class CoreDownload(
    val coreName: String,
    val position: Int,
    val total: Int,
)

interface CoreUpdater {
    suspend fun downloadCores(
        context: Context,
        coreIDs: List<CoreID>,
        onCoreDownload: suspend (CoreDownload) -> Unit = {},
    )

    fun supportsInAppUpdates(): Boolean = false

    suspend fun fetchUpdateManifest(context: Context): CoreUpdateManifest? = null

    suspend fun updateCore(
        context: Context,
        coreID: CoreID,
        artifact: CoreAbiArtifact,
        entry: CoreManifestEntry,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): File {
        throw UnsupportedOperationException("In-app core updates are not supported in this build flavor")
    }

    interface CoreManagerApi {
        @GET
        @Streaming
        suspend fun downloadFile(
            @Url url: String,
        ): Response<InputStream>

        @GET
        @Streaming
        @Headers("Cache-Control: no-cache")
        suspend fun downloadFileNoCache(
            @Url url: String,
        ): Response<InputStream>

        @GET
        @Streaming
        suspend fun downloadZip(
            @Url url: String,
        ): Response<ZipInputStream>
    }

    companion object {
        const val CORES_CACHE_VERSION = "alpha_v1"
        private const val MIN_CORE_LIBRARY_BYTES = 64L * 1024L
        private const val DOWNLOAD_MAX_ATTEMPTS = 3
        private val BUILDBOT_BASE_URI = Uri.parse("https://buildbot.libretro.com/nightly/android/latest/")
        private val REMOTE_CORES_BASE_URI = Uri.parse("https://github.com/BetterCallShiv/AlphaLemuroidCores/")
        private val ABI_TO_ELF_MACHINE =
            mapOf(
                "arm64-v8a" to 183,
                "armeabi-v7a" to 40,
                "x86" to 3,
                "x86_64" to 62,
            )
        private val inProcessCoreLocks = ConcurrentHashMap<CoreID, Mutex>()

        private fun coreMutex(coreID: CoreID): Mutex =
            inProcessCoreLocks.getOrPut(coreID) { Mutex() }

        private suspend fun <T> withCoreLock(
            mainCoresDirectory: File,
            coreID: CoreID,
            block: suspend () -> T,
        ): T =
            coreMutex(coreID).withLock {
                val lockFile = File(mainCoresDirectory, ".${coreID.coreName}.lock")
                FileOutputStream(lockFile).channel.use { channel ->
                    var lock: FileLock? = null
                    try {
                        lock = channel.lock()
                        block()
                    } finally {
                        runCatching { lock?.release() }
                    }
                }
            }

        fun resolveProcessAbi(): String {
            val candidates =
                if (Process.is64Bit()) {
                    Build.SUPPORTED_64_BIT_ABIS
                } else {
                    Build.SUPPORTED_32_BIT_ABIS
                }
            return candidates.firstOrNull { !it.isNullOrBlank() } ?: Build.SUPPORTED_ABIS.first()
        }

        fun expectedElfMachineForAbi(abi: String): Int? = ABI_TO_ELF_MACHINE[abi]

        fun isValidCoreLibraryFile(
            file: File,
            expect64Bit: Boolean = Process.is64Bit(),
            expectedMachine: Int? = expectedElfMachineForAbi(resolveProcessAbi()),
        ): Boolean {
            if (!file.exists() || !file.isFile || file.length() < MIN_CORE_LIBRARY_BYTES) {
                return false
            }
            return runCatching {
                val header = ByteArray(20)
                val read = FileInputStream(file).use { it.read(header) }
                if (read < 20) return@runCatching false
                val validMagic =
                    header[0] == 0x7F.toByte() &&
                        header[1] == 'E'.code.toByte() &&
                        header[2] == 'L'.code.toByte() &&
                        header[3] == 'F'.code.toByte()
                if (!validMagic) return@runCatching false

                val expectedClass = if (expect64Bit) 2 else 1
                if (header[4].toInt() != expectedClass) return@runCatching false

                val elfMachine = (header[18].toInt() and 0xFF) or ((header[19].toInt() and 0xFF) shl 8)
                expectedMachine == null || elfMachine == expectedMachine
            }.getOrDefault(false)
        }

        suspend fun findBundledLibrary(
            context: Context,
            coreID: CoreID,
        ): File? =
            withContext(Dispatchers.IO) {
                File(context.applicationInfo.nativeLibraryDir)
                    .walkBottomUp()
                    .firstOrNull { it.name == coreID.libretroFileName && isValidCoreLibraryFile(it) }
            }

        suspend fun findMissingCores(
            context: Context,
            directoriesManager: DirectoriesManager,
            coreIDs: List<CoreID>,
        ): List<CoreID> =
            withContext(Dispatchers.IO) {
                val coresDirectory = File(directoriesManager.getCoresDirectory(), CORES_CACHE_VERSION)
                coreIDs.filter {
                    findBundledLibrary(context, it) == null &&
                        !isValidCoreLibraryFile(File(coresDirectory, it.libretroFileName))
                }
            }

        suspend fun reportCoreDownload(
            coreID: CoreID,
            missingCores: List<CoreID>,
            onCoreDownload: suspend (CoreDownload) -> Unit,
        ) {
            val index = missingCores.indexOf(coreID)
            if (index < 0) return
            onCoreDownload(CoreDownload(coreID.coreDisplayName, index + 1, missingCores.size))
        }

        suspend fun findDownloadedLibrary(
            directoriesManager: DirectoriesManager,
            coreID: CoreID,
        ): File? =
            withContext(Dispatchers.IO) {
                val coresDir = directoriesManager.getCoresDirectory()
                val candidates =
                    coresDir
                        .walkBottomUp()
                        .filter { it.isFile && it.name == coreID.libretroFileName }
                        .toList()
                        .sortedByDescending { it.parentFile?.name == CORES_CACHE_VERSION }

                for (candidate in candidates) {
                    if (isValidCoreLibraryFile(candidate)) {
                        return@withContext candidate
                    }
                    Timber.w("Removing invalid cached core library: ${candidate.absolutePath}")
                    candidate.safeDelete()
                }
                null
            }

        suspend fun deleteDownloadedCore(
            directoriesManager: DirectoriesManager,
            coreID: CoreID,
            context: Context? = null,
        ): Boolean =
            withContext(Dispatchers.IO) {
                coreMutex(coreID).withLock {
                    var deletedAny = false
                    directoriesManager.getCoresDirectory()
                        .walkBottomUp()
                        .filter { it.isFile && it.name == coreID.libretroFileName }
                        .forEach { file ->
                            file.safeDelete()
                            deletedAny = true
                        }
                    CoreUpdateStorage.deleteSidecar(directoriesManager, coreID)
                    if (deletedAny && context != null) {
                        CoreOptionCatalog.clearCore(context, coreID)
                    }
                    if (deletedAny) {
                        Timber.i("Deleted downloaded core %s", coreID.coreName)
                    }
                    deletedAny
                }
            }

        suspend fun resolveActiveLibrary(
            context: Context,
            directoriesManager: DirectoriesManager,
            coreID: CoreID,
        ): File? {
            val downloaded = findDownloadedLibrary(directoriesManager, coreID)
            val bundled = findBundledLibrary(context, coreID)
            if (downloaded != null && bundled != null) {
                val versionDir = downloaded.parentFile?.name ?: CORES_CACHE_VERSION
                val meta = CoreUpdateStorage.readSidecar(directoriesManager, coreID, versionDir)
                val bundledSha = CoreUpdateStorage.resolveBundledSha256(context, coreID, bundled)
                val appVersionCode = CoreUpdateStorage.resolveAppVersionCode(context)
                if (bundledSha != null &&
                    CoreUpdateStorage.shouldPruneStaleOverride(meta, bundledSha, appVersionCode)
                ) {
                    Timber.i("Pruning stale override for bundled core %s after app upgrade", coreID.coreName)
                    deleteDownloadedCore(directoriesManager, coreID, context)
                    return bundled
                }
                return downloaded
            }
            return downloaded ?: bundled
        }

        suspend fun downloadVerifiedCoreFromArtifact(
            api: CoreManagerApi,
            context: Context,
            directoriesManager: DirectoriesManager,
            coreID: CoreID,
            artifact: CoreAbiArtifact,
            entry: CoreManifestEntry,
            versionDirectoryName: String = CORES_CACHE_VERSION,
            onProgress: (Long, Long) -> Unit = { _, _ -> },
        ): File =
            withContext(Dispatchers.IO) {
                val url = CoreUpdateStorage.buildArtifactUrl(artifact)
                val mainCoresDirectory = directoriesManager.getCoresDirectory()
                val coresDirectory = File(mainCoresDirectory, versionDirectoryName).apply { mkdirs() }
                val destFile = File(coresDirectory, coreID.libretroFileName)

                runCatching {
                    deleteOutdatedCores(mainCoresDirectory, versionDirectoryName)
                }

                withCoreLock(mainCoresDirectory, coreID) {
                    var lastError: Throwable? = null
                    for (attempt in 1..DOWNLOAD_MAX_ATTEMPTS) {
                        val downloadTemp =
                            File.createTempFile(
                                "${coreID.coreName}_${Process.myPid()}_dl_",
                                if (artifact.isZip) ".zip.tmp" else ".so.tmp",
                                coresDirectory,
                            )
                        val soTemp =
                            if (artifact.isZip) {
                                File.createTempFile("${coreID.coreName}_${Process.myPid()}_so_", ".tmp", coresDirectory)
                            } else {
                                downloadTemp
                            }
                        try {
                            Timber.i("Updating core $coreID (attempt $attempt/$DOWNLOAD_MAX_ATTEMPTS) from $url")
                            val response = api.downloadFileNoCache(url)
                            if (!response.isSuccessful) {
                                response.errorBody()?.close()
                                throw IOException("Download failed (HTTP ${response.code()}) for $url")
                            }
                            val body = response.body() ?: throw IOException("Empty response body for $url")
                            val expectedBytes = artifact.downloadSize.coerceAtLeast(0L)
                            copyStreamWithProgress(body, downloadTemp, expectedBytes, onProgress)

                            if (artifact.isZip) {
                                var extracted = false
                                downloadTemp.inputStream().buffered().use { raw ->
                                    ZipInputStream(raw).use { zip ->
                                        var zipEntry = zip.nextEntry
                                        while (zipEntry != null) {
                                            currentCoroutineContext().ensureActive()
                                            if (!zipEntry.isDirectory && zipEntry.name.endsWith(".so")) {
                                                FileOutputStream(soTemp).buffered().use { out ->
                                                    zip.copyTo(out)
                                                }
                                                extracted = true
                                                break
                                            }
                                            zipEntry = zip.nextEntry
                                        }
                                    }
                                }
                                downloadTemp.safeDelete()
                                if (!extracted) {
                                    throw IOException("No .so binary inside downloaded archive from $url")
                                }
                            }

                            if (!isValidCoreLibraryFile(soTemp)) {
                                throw IOException("Downloaded core $coreID failed ELF validation")
                            }
                            val actualSha = CoreUpdateStorage.computeFileSha256(soTemp)
                            if (!actualSha.equals(artifact.sha256, ignoreCase = true)) {
                                throw IOException(
                                    "SHA-256 mismatch for $coreID: expected ${artifact.sha256.take(12)}, got ${actualSha.take(12)}",
                                )
                            }

                            replaceFileAtomically(soTemp, destFile)
                            if (!isValidCoreLibraryFile(destFile)) {
                                throw IOException("Installed core failed ELF validation: ${destFile.name}")
                            }

                            val bundledFile = findBundledLibrary(context, coreID)
                            val bundledSha =
                                bundledFile?.let { CoreUpdateStorage.resolveBundledSha256(context, coreID, it) }
                            CoreUpdateStorage.writeSidecar(
                                directoriesManager,
                                coreID,
                                InstalledCoreMetadata(
                                    sha256 = actualSha,
                                    fileSize = destFile.length(),
                                    lastModified = destFile.lastModified(),
                                    version = entry.version,
                                    updatedAt = entry.updatedAt.takeIf { it.isNotBlank() },
                                    bundledSha256AtDownload = bundledSha,
                                    appVersionCodeAtDownload = CoreUpdateStorage.resolveAppVersionCode(context),
                                ),
                                versionDirectoryName,
                            )
                            CoreOptionCatalog.clearCore(context, coreID)
                            Timber.i(
                                "Installed verified core %s (bytes=%d, sha256=%s, zip=%s, version=%s)",
                                coreID.coreName,
                                destFile.length(),
                                actualSha.take(12),
                                artifact.isZip,
                                entry.version ?: entry.updatedAt.ifBlank { "unknown" },
                            )
                            return@withCoreLock destFile
                        } catch (e: CancellationException) {
                            Timber.i("Cancelled core update for %s", coreID.coreName)
                            downloadTemp.safeDelete()
                            if (soTemp !== downloadTemp) soTemp.safeDelete()
                            throw e
                        } catch (e: Throwable) {
                            Timber.w(
                                e,
                                "Core update attempt %d/%d failed for %s",
                                attempt,
                                DOWNLOAD_MAX_ATTEMPTS,
                                coreID.coreName,
                            )
                            downloadTemp.safeDelete()
                            if (soTemp !== downloadTemp) soTemp.safeDelete()
                            lastError = e
                            if (attempt < DOWNLOAD_MAX_ATTEMPTS) {
                                delay(attempt * 1000L)
                            }
                        }
                    }
                    throw lastError ?: IOException("Failed to update core $coreID")
                }
            }

        private suspend fun copyStreamWithProgress(
            input: InputStream,
            destFile: File,
            expectedBytes: Long,
            onProgress: (Long, Long) -> Unit,
        ) {
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastReportedAt = 0L
            input.use { stream ->
                FileOutputStream(destFile).buffered().use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportedAt >= 80L) {
                            lastReportedAt = now
                            onProgress(downloaded, expectedBytes)
                        }
                    }
                }
            }
            onProgress(downloaded, expectedBytes)
        }

        private fun replaceFileAtomically(
            tempFile: File,
            destFile: File,
        ) {
            if (tempFile.renameTo(destFile)) {
                return
            }
            val backupFile = File(destFile.parentFile, "${destFile.name}.bak")
            backupFile.safeDelete()
            val hadExisting = destFile.exists()
            if (hadExisting && !destFile.renameTo(backupFile)) {
                destFile.safeDelete()
            }
            val installed =
                tempFile.renameTo(destFile) ||
                    runCatching {
                        tempFile.inputStream().use { input ->
                            FileOutputStream(destFile).buffered().use { out ->
                                input.copyTo(out)
                            }
                        }
                        tempFile.safeDelete()
                        true
                    }.getOrDefault(false)
            if (!installed) {
                if (backupFile.exists()) {
                    backupFile.renameTo(destFile)
                }
                throw IOException("Failed to move updated core into place: ${destFile.name}")
            }
            backupFile.safeDelete()
        }

        suspend fun downloadCoreFromRemoteRepo(
            api: CoreManagerApi,
            directoriesManager: DirectoriesManager,
            coreID: CoreID,
            versionDirectoryName: String = CORES_CACHE_VERSION,
        ): File {
            val repoZipPath =
                requireNotNull(coreID.remoteRepoZipPath) {
                    "Core $coreID does not define a remoteRepoZipPath"
                }
            val abi = resolveProcessAbi()
            val uri =
                REMOTE_CORES_BASE_URI.buildUpon()
                    .appendEncodedPath("raw/main/${repoZipPath.trim('/')}")
                    .appendPath(abi)
                    .appendPath("${coreID.coreName}_libretro_android.so.zip")
                    .build()
            return downloadZipCoreFromUri(api, directoriesManager, coreID, uri, versionDirectoryName)
        }

        suspend fun downloadCoreFromBuildbot(
            api: CoreManagerApi,
            directoriesManager: DirectoriesManager,
            coreID: CoreID,
            versionDirectoryName: String = CORES_CACHE_VERSION,
        ): File {
            val zipName =
                requireNotNull(coreID.buildbotZipName) {
                    "Core $coreID does not define a buildbotZipName"
                }
            val abi = resolveProcessAbi()
            val uri =
                BUILDBOT_BASE_URI.buildUpon()
                    .appendPath(abi)
                    .appendPath(zipName)
                    .build()
            return downloadZipCoreFromUri(api, directoriesManager, coreID, uri, versionDirectoryName)
        }

        suspend fun downloadZipCoreFromUri(
            api: CoreManagerApi,
            directoriesManager: DirectoriesManager,
            coreID: CoreID,
            uri: Uri,
            versionDirectoryName: String = CORES_CACHE_VERSION,
        ): File =
            withContext(Dispatchers.IO) {
                val mainCoresDirectory = directoriesManager.getCoresDirectory()
                val coresDirectory = File(mainCoresDirectory, versionDirectoryName).apply { mkdirs() }
                val destFile = File(coresDirectory, coreID.libretroFileName)
                if (isValidCoreLibraryFile(destFile)) {
                    return@withContext destFile
                }

                runCatching {
                    deleteOutdatedCores(mainCoresDirectory, versionDirectoryName)
                }

                withCoreLock(mainCoresDirectory, coreID) {
                    if (isValidCoreLibraryFile(destFile)) {
                        return@withCoreLock destFile
                    }
                    destFile.safeDelete()

                    var lastError: Throwable? = null
                    for (attempt in 1..DOWNLOAD_MAX_ATTEMPTS) {
                        val tempFile =
                            File.createTempFile(
                                "${coreID.coreName}_${Process.myPid()}_",
                                ".tmp",
                                coresDirectory,
                            )
                        try {
                            Timber.i("Downloading core $coreID (attempt $attempt/$DOWNLOAD_MAX_ATTEMPTS) from $uri")
                            val response = api.downloadFile(uri.toString())
                            if (!response.isSuccessful) {
                                response.errorBody()?.close()
                                val msg = "Download failed (${response.code()}) for $uri"
                                Timber.e(msg)
                                throw IOException(msg)
                            }
                            val body = response.body() ?: throw IOException("Empty response body for $uri")
                            var extracted = false
                            ZipInputStream(body).use { zip ->
                                var entry = zip.nextEntry
                                while (entry != null) {
                                    currentCoroutineContext().ensureActive()
                                    if (!entry.isDirectory && entry.name.endsWith(".so")) {
                                        FileOutputStream(tempFile).buffered().use { out ->
                                            zip.copyTo(out)
                                        }
                                        extracted = true
                                        break
                                    }
                                    entry = zip.nextEntry
                                }
                            }
                            if (!extracted || !isValidCoreLibraryFile(tempFile)) {
                                throw IOException("Invalid or missing core ELF binary inside archive from $uri")
                            }
                            if (destFile.exists()) {
                                destFile.safeDelete()
                            }
                            if (!tempFile.renameTo(destFile)) {
                                tempFile.inputStream().use { input ->
                                    FileOutputStream(destFile).buffered().use { out ->
                                        input.copyTo(out)
                                    }
                                }
                                tempFile.safeDelete()
                            }
                            if (!isValidCoreLibraryFile(destFile)) {
                                destFile.safeDelete()
                                throw IOException("Installed core failed ELF validation: ${destFile.name}")
                            }
                            Timber.i("Installed zip core %s (bytes=%d)", coreID.coreName, destFile.length())
                            return@withCoreLock destFile
                        } catch (e: CancellationException) {
                            Timber.i("Cancelled core download for %s", coreID.coreName)
                            tempFile.safeDelete()
                            throw e
                        } catch (e: Throwable) {
                            Timber.w(
                                e,
                                "Core download attempt %d/%d failed for %s",
                                attempt,
                                DOWNLOAD_MAX_ATTEMPTS,
                                coreID.coreName,
                            )
                            tempFile.safeDelete()
                            destFile.safeDelete()
                            lastError = e
                            if (attempt < DOWNLOAD_MAX_ATTEMPTS) {
                                delay(attempt * 1000L)
                            }
                        }
                    }
                    throw lastError ?: IOException("Failed to download core $coreID")
                }
            }

        fun deleteOutdatedCores(
            mainCoresDirectory: File,
            activeVersionDirectory: String,
        ) {
            mainCoresDirectory.listFiles()
                ?.filter { it.isDirectory && it.name != activeVersionDirectory }
                ?.forEach { it.deleteRecursively() }
        }
    }
}
