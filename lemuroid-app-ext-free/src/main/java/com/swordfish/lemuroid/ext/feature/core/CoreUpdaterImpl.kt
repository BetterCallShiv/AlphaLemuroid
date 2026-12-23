/*
 * CoreManager.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.swordfish.lemuroid.ext.feature.core

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Process
import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.common.kotlin.writeToFile
import com.swordfish.lemuroid.lib.core.CoreAbiArtifact
import com.swordfish.lemuroid.lib.core.CoreManifestEntry
import com.swordfish.lemuroid.lib.core.CoreUpdateManifest
import com.swordfish.lemuroid.lib.core.CoreUpdateStorage
import com.swordfish.lemuroid.lib.core.CoreDownload
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach
import retrofit2.Retrofit
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class CoreUpdaterImpl(
    private val directoriesManager: DirectoriesManager,
    retrofit: Retrofit,
) : CoreUpdater {
    companion object {
        private const val CORES_BRANCH = "main"
    }

    private val baseUri = Uri.parse("https://github.com/BetterCallShiv/AlphaLemuroidCores/")

    private val api = retrofit.create(CoreUpdater.CoreManagerApi::class.java)

    override fun supportsInAppUpdates(): Boolean = true

    override suspend fun fetchUpdateManifest(context: Context): CoreUpdateManifest {
        return CoreUpdateStorage.fetchAndCacheManifest(api, context, directoriesManager)
    }

    override suspend fun updateCore(
        context: Context,
        coreID: CoreID,
        artifact: CoreAbiArtifact,
        entry: CoreManifestEntry,
        onProgress: (Long, Long) -> Unit,
    ): File {
        val sharedPreferences = SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
        retrieveAssets(coreID, sharedPreferences)
        return CoreUpdater.downloadVerifiedCoreFromArtifact(
            api = api,
            context = context.applicationContext,
            directoriesManager = directoriesManager,
            coreID = coreID,
            artifact = artifact,
            entry = entry,
            onProgress = onProgress,
        )
    }

    override suspend fun downloadCores(
        context: Context,
        coreIDs: List<CoreID>,
        onCoreDownload: suspend (CoreDownload) -> Unit,
    ) {
        val sharedPreferences = SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
        val missingCores = CoreUpdater.findMissingCores(context, directoriesManager, coreIDs)
        coreIDs.asFlow()
            .onEach { CoreUpdater.reportCoreDownload(it, missingCores, onCoreDownload) }
            .onEach { retrieveAssets(it, sharedPreferences) }
            .onEach { retrieveFile(context, it) }
            .collect()
    }

    private suspend fun retrieveFile(
        context: Context,
        coreID: CoreID,
    ) {
        CoreUpdater.findBundledLibrary(context, coreID) ?: when {
            coreID.remoteRepoZipPath != null -> {
                CoreUpdater.downloadCoreFromRemoteRepo(api, directoriesManager, coreID)
            }
            coreID.buildbotZipName != null -> {
                CoreUpdater.downloadCoreFromBuildbot(api, directoriesManager, coreID)
            }
            else -> {
                downloadCoreFromGithub(coreID)
            }
        }
    }

    private suspend fun retrieveAssets(
        coreID: CoreID,
        sharedPreferences: SharedPreferences,
    ) {
        CoreID.getAssetManager(coreID)
            .retrieveAssetsIfNeeded(api, directoriesManager, sharedPreferences)
    }

    private suspend fun downloadCoreFromGithub(coreID: CoreID): File {
        Timber.i("Downloading core $coreID from github")

        val mainCoresDirectory = directoriesManager.getCoresDirectory()
        val coresDirectory =
            File(mainCoresDirectory, CoreUpdater.CORES_CACHE_VERSION).apply {
                mkdirs()
            }

        val libFileName = coreID.libretroFileName
        val destFile = File(coresDirectory, libFileName)

        if (CoreUpdater.isValidCoreLibraryFile(destFile)) {
            return destFile
        }

        runCatching {
            CoreUpdater.deleteOutdatedCores(mainCoresDirectory, CoreUpdater.CORES_CACHE_VERSION)
        }

        val abi = CoreUpdater.resolveProcessAbi()
        val uri =
            baseUri.buildUpon()
                .appendEncodedPath("raw/$CORES_BRANCH/lemuroid_core_${coreID.coreName}/src/main/jniLibs/")
                .appendPath(abi)
                .appendPath(libFileName)
                .build()

        val tempFile = File.createTempFile("${coreID.coreName}_${Process.myPid()}_", ".tmp", coresDirectory)
        return try {
            downloadFile(uri, tempFile)
            if (!CoreUpdater.isValidCoreLibraryFile(tempFile)) {
                throw IOException("Downloaded core $coreID failed ELF validation")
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
            destFile
        } catch (e: Throwable) {
            Timber.e(e, "Failed downloading core %s", coreID.coreName)
            tempFile.safeDelete()
            destFile.safeDelete()
            throw e
        }
    }

    private suspend fun downloadFile(
        uri: Uri,
        destFile: File,
    ) {
        val response = api.downloadFile(uri.toString())

        if (!response.isSuccessful) {
            Timber.e("Download core response was unsuccessful (${response.code()})")
            throw IOException(response.errorBody()?.string() ?: "Download error (${response.code()})")
        }

        response.body()?.writeToFile(destFile) ?: throw IOException("Empty response body")
    }
}
