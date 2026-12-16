package com.swordfish.lemuroid.lib.core.assetsmanager

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.Response
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

class PPSSPPAssetsManager : CoreID.AssetsManager {
    override suspend fun clearAssets(directoriesManager: DirectoriesManager) {
        getAssetsDirectory(directoriesManager).deleteRecursively()
    }

    override suspend fun retrieveAssetsIfNeeded(
        coreUpdaterApi: CoreUpdater.CoreManagerApi,
        directoriesManager: DirectoriesManager,
        sharedPreferences: SharedPreferences,
    ) {
        if (!updatedRequested(directoriesManager, sharedPreferences)) {
            return
        }

        try {
            val response = coreUpdaterApi.downloadZip(PPSSPP_ASSETS_URL.toString())
            handleSuccess(directoriesManager, response, sharedPreferences)
        } catch (e: Throwable) {
            Timber.e(e, "Failed to retrieve PPSSPP assets")
            val dir = getAssetsDirectory(directoriesManager)
            if (!hasRequiredFiles(dir)) {
                dir.deleteRecursively()
            }
        }
    }

    private suspend fun handleSuccess(
        directoriesManager: DirectoriesManager,
        response: Response<ZipInputStream>,
        sharedPreferences: SharedPreferences,
    ) {
        val coreAssetsDirectory = getAssetsDirectory(directoriesManager)
        val installed =
            withContext(Dispatchers.IO) {
                extractMutex.withLock {
                    if (!response.isSuccessful) {
                        return@withLock false
                    }
                    val zipStream = response.body() ?: return@withLock false
                    zipStream.use { stream ->
                        extractZipToDirectory(stream, coreAssetsDirectory, cleanBeforeExtract = true)
                    }
                    if (hasRequiredFiles(coreAssetsDirectory)) {
                        markerFileFor(coreAssetsDirectory).writeText(PPSSPP_ASSETS_VERSION)
                        true
                    } else {
                        false
                    }
                }
            }

        if (installed) {
            sharedPreferences.edit()
                .putString(PPSSPP_ASSETS_VERSION_KEY, PPSSPP_ASSETS_VERSION)
                .apply()
        }
    }

    private suspend fun updatedRequested(
        directoriesManager: DirectoriesManager,
        sharedPreferences: SharedPreferences,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val dir = getAssetsDirectory(directoriesManager)
            if (!hasRequiredFiles(dir)) {
                return@withContext true
            }
            val currentVersion = sharedPreferences.getString(PPSSPP_ASSETS_VERSION_KEY, "none")
            val hasMarker = markerFileFor(dir).isFile
            currentVersion != PPSSPP_ASSETS_VERSION && !hasMarker
        }

    private suspend fun getAssetsDirectory(directoriesManager: DirectoriesManager): File {
        return withContext(Dispatchers.IO) {
            File(directoriesManager.getSystemDirectory(), PPSSPP_ASSETS_FOLDER_NAME)
        }
    }

    companion object {
        const val PPSSPP_ASSETS_VERSION = "1.15"

        val PPSSPP_ASSETS_URL: Uri =
            Uri.parse("https://github.com/Swordfish90/LemuroidCores/")
                .buildUpon()
                .appendEncodedPath("raw/$PPSSPP_ASSETS_VERSION/assets/ppsspp.zip")
                .build()

        const val PPSSPP_ASSETS_VERSION_KEY = "ppsspp_assets_version_key"

        const val PPSSPP_ASSETS_FOLDER_NAME = "PPSSPP"

        private const val BUNDLED_ASSET_ZIP_NAME = "ppsspp-assets.zip"
        private const val MARKER_FILE_NAME = ".ppsspp_assets_v$PPSSPP_ASSETS_VERSION"

        private val extractMutex = Mutex()

        fun hasRequiredFiles(assetsDir: File): Boolean {
            return File(assetsDir, "ppge_atlas.zim").isFile &&
                File(assetsDir, "ppge_atlas.meta").isFile &&
                File(assetsDir, "flash0/font/ltn0.pgf").isFile &&
                File(assetsDir, "lang/en_US.ini").isFile
        }

        fun ensureMemoryStickDirectories(savesDirectory: File) {
            runCatching {
                File(savesDirectory, "PSP/SAVEDATA").mkdirs()
                File(savesDirectory, "PSP/SYSTEM").mkdirs()
                File(savesDirectory, "PSP/COMMON").mkdirs()
                File(savesDirectory, "PSP/Cheats").mkdirs()
            }.onFailure {
                Timber.w(it, "Failed to initialize PSP Memory Stick directories")
            }
        }

        suspend fun ensureInstalled(
            context: Context,
            systemDirectory: File,
        ): Boolean =
            withContext(Dispatchers.IO) {
                extractMutex.withLock {
                    val targetDir = File(systemDirectory, PPSSPP_ASSETS_FOLDER_NAME)
                    if (isReady(targetDir)) {
                        return@withLock true
                    }

                    runCatching {
                        context.assets.open(BUNDLED_ASSET_ZIP_NAME).use { assetStream ->
                            ZipInputStream(assetStream.buffered()).use { zipStream ->
                                extractZipToDirectory(zipStream, targetDir, cleanBeforeExtract = false)
                            }
                        }
                        if (hasRequiredFiles(targetDir)) {
                            markerFileFor(targetDir).writeText(PPSSPP_ASSETS_VERSION)
                            true
                        } else {
                            false
                        }
                    }.onFailure {
                        Timber.e(it, "Failed to extract bundled PPSSPP assets")
                    }.getOrDefault(false)
                }
            }

        private fun markerFileFor(assetsDir: File): File = File(assetsDir, MARKER_FILE_NAME)

        private fun isReady(assetsDir: File): Boolean =
            markerFileFor(assetsDir).isFile && hasRequiredFiles(assetsDir)

        private fun extractZipToDirectory(
            zipInputStream: ZipInputStream,
            targetDir: File,
            cleanBeforeExtract: Boolean,
        ) {
            if (cleanBeforeExtract) {
                targetDir.deleteRecursively()
            }
            targetDir.mkdirs()
            val rootCanonical = targetDir.canonicalPath + File.separator
            while (true) {
                val entry = zipInputStream.nextEntry ?: break
                val destFile = File(targetDir, entry.name)
                val destCanonical = destFile.canonicalPath
                if (!destCanonical.startsWith(rootCanonical)) {
                    zipInputStream.closeEntry()
                    continue
                }
                if (entry.isDirectory) {
                    destFile.mkdirs()
                } else {
                    destFile.parentFile?.mkdirs()
                    val tempFile = File(destFile.parentFile, "${destFile.name}.tmp")
                    try {
                        FileOutputStream(tempFile).buffered().use { out ->
                            zipInputStream.copyTo(out)
                        }
                        if (destFile.exists()) {
                            destFile.delete()
                        }
                        if (!tempFile.renameTo(destFile)) {
                            tempFile.copyTo(destFile, overwrite = true)
                            tempFile.delete()
                        }
                    } finally {
                        if (tempFile.exists()) {
                            tempFile.delete()
                        }
                    }
                }
                zipInputStream.closeEntry()
            }
        }
    }
}
