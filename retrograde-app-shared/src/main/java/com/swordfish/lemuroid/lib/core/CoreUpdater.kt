package com.swordfish.lemuroid.lib.core

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Process
import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Streaming
import retrofit2.http.Url
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.channels.FileLock
import java.util.zip.ZipInputStream

interface CoreUpdater {
    suspend fun downloadCores(
        context: Context,
        coreIDs: List<CoreID>,
    )

    interface CoreManagerApi {
        @GET
        @Streaming
        suspend fun downloadFile(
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
                var deletedAny = false
                directoriesManager.getCoresDirectory()
                    .walkBottomUp()
                    .filter { it.isFile && it.name == coreID.libretroFileName }
                    .forEach { file ->
                        file.safeDelete()
                        deletedAny = true
                    }
                if (deletedAny && context != null) {
                    CoreOptionCatalog.clearCore(context, coreID)
                }
                deletedAny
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

                val lockFile = File(mainCoresDirectory, ".${coreID.coreName}.lock")
                FileOutputStream(lockFile).channel.use { channel ->
                    var lock: FileLock? = null
                    try {
                        lock = channel.lock()
                        if (isValidCoreLibraryFile(destFile)) {
                            return@withContext destFile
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
                                    val msg = "Download failed (${response.code()}) for $uri"
                                    Timber.e(msg)
                                    throw IOException(msg)
                                }
                                val body = response.body() ?: throw IOException("Empty response body for $uri")
                                var extracted = false
                                ZipInputStream(body).use { zip ->
                                    var entry = zip.nextEntry
                                    while (entry != null) {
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
                                return@withContext destFile
                            } catch (e: Throwable) {
                                tempFile.safeDelete()
                                destFile.safeDelete()
                                lastError = e
                                if (attempt < DOWNLOAD_MAX_ATTEMPTS) {
                                    delay(attempt * 1000L)
                                }
                            }
                        }
                        throw lastError ?: IOException("Failed to download core $coreID")
                    } finally {
                        runCatching { lock?.release() }
                    }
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
