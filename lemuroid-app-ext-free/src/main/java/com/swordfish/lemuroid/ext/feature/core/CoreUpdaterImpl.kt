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
import com.swordfish.lemuroid.lib.core.CoreAbiArtifact
import com.swordfish.lemuroid.lib.core.CoreDownload
import com.swordfish.lemuroid.lib.core.CoreDownloadError
import com.swordfish.lemuroid.lib.core.CoreDownloadFailure
import com.swordfish.lemuroid.lib.core.CoreDownloadResult
import com.swordfish.lemuroid.lib.core.CoreManifestEntry
import com.swordfish.lemuroid.lib.core.CoreUpdateManifest
import com.swordfish.lemuroid.lib.core.CoreUpdateStorage
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.assetsmanager.PPSSPPAssetsManager
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.CancellationException
import retrofit2.Retrofit
import timber.log.Timber
import java.io.File

class CoreUpdaterImpl(
    private val directoriesManager: DirectoriesManager,
    retrofit: Retrofit,
) : CoreUpdater {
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
        baseUrl: String,
        onProgress: (Long, Long) -> Unit,
    ): File {
        val appContext = context.applicationContext
        val sharedPreferences = SharedPreferencesHelper.getSharedPreferences(appContext)
        retrieveAssets(appContext, coreID, sharedPreferences)
        return CoreUpdater.downloadVerifiedCoreFromArtifact(
            api = api,
            context = appContext,
            directoriesManager = directoriesManager,
            coreID = coreID,
            artifact = artifact,
            entry = entry,
            baseUrl = baseUrl,
            onProgress = onProgress,
        )
    }

    override suspend fun downloadCores(
        context: Context,
        coreIDs: List<CoreID>,
        onCoreDownload: suspend (CoreDownload) -> Unit,
    ): CoreDownloadResult {
        val uniqueCores = coreIDs.distinct()
        if (uniqueCores.isEmpty()) return CoreDownloadResult()

        val appContext = context.applicationContext
        val sharedPreferences = SharedPreferencesHelper.getSharedPreferences(appContext)
        uniqueCores.forEach { coreID ->
            retrieveAssets(appContext, coreID, sharedPreferences)
        }

        val missingCores = CoreUpdater.findMissingCores(appContext, directoriesManager, uniqueCores)
        if (missingCores.isEmpty()) return CoreDownloadResult()

        var manifest =
            try {
                fetchUpdateManifest(appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Timber.e(e, "Failed to fetch core manifest")
                val error = CoreUpdater.classifyDownloadError(e)
                val message = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                return CoreDownloadResult(
                    failures = missingCores.map { CoreDownloadFailure(it, error, message) },
                )
            }

        val abi = CoreUpdater.resolveProcessAbi()
        val totalExpectedBytes =
            missingCores.sumOf { coreID ->
                manifest.cores[coreID.coreName]?.abis?.get(abi)?.downloadSize?.coerceAtLeast(0L) ?: 0L
            }
        var completedBytes = 0L
        var manifestGeneration = 0
        val downloaded = ArrayList<CoreID>()
        val failures = ArrayList<CoreDownloadFailure>()

        missingCores.forEachIndexed { index, coreID ->
            var lastReportedPercent = -1
            val startPercent =
                if (totalExpectedBytes > 0L) {
                    ((completedBytes * 100L) / totalExpectedBytes).toInt().coerceIn(0, 100)
                } else {
                    ((index * 100) / missingCores.size).coerceIn(0, 100)
                }
            onCoreDownload(CoreDownload(coreID.coreDisplayName, index + 1, missingCores.size, startPercent))
            lastReportedPercent = startPercent

            val coreStartGeneration = manifestGeneration
            var retriedAfterRefresh = false
            var coreSize = manifest.cores[coreID.coreName]?.abis?.get(abi)?.downloadSize?.coerceAtLeast(0L) ?: 0L

            while (true) {
                val entry = manifest.cores[coreID.coreName]
                val artifact = entry?.abis?.get(abi)
                if (entry == null || artifact == null) {
                    if (!retriedAfterRefresh && manifestGeneration == coreStartGeneration) {
                        val refreshed =
                            try {
                                fetchUpdateManifest(appContext)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Throwable) {
                                null
                            }
                        if (refreshed != null) {
                            manifest = refreshed
                            manifestGeneration++
                            retriedAfterRefresh = true
                            continue
                        }
                    }
                    failures.add(
                        CoreDownloadFailure(
                            coreID = coreID,
                            error = CoreDownloadError.NOT_FOUND,
                            message = "Core ${coreID.coreDisplayName} is not available for $abi",
                        ),
                    )
                    break
                }

                coreSize = artifact.downloadSize.coerceAtLeast(0L)
                try {
                    CoreUpdater.downloadVerifiedCoreFromArtifact(
                        api = api,
                        context = appContext,
                        directoriesManager = directoriesManager,
                        coreID = coreID,
                        artifact = artifact,
                        entry = entry,
                        baseUrl = manifest.baseUrl,
                        onProgress = { bytesRead, bytesTotal ->
                            val percent =
                                if (totalExpectedBytes > 0L) {
                                    (((completedBytes + bytesRead.coerceAtMost(coreSize.ifZero(bytesTotal))) * 100L) / totalExpectedBytes)
                                        .toInt()
                                        .coerceIn(0, 100)
                                } else if (bytesTotal > 0L) {
                                    (((index + (bytesRead.toDouble() / bytesTotal).coerceIn(0.0, 1.0)) * 100.0) / missingCores.size)
                                        .toInt()
                                        .coerceIn(0, 100)
                                } else {
                                    -1
                                }
                            if (percent != lastReportedPercent && percent >= 0) {
                                lastReportedPercent = percent
                                onCoreDownload(
                                    CoreDownload(
                                        coreID.coreDisplayName,
                                        index + 1,
                                        missingCores.size,
                                        percent,
                                    ),
                                )
                            }
                        },
                    )
                    downloaded.add(coreID)
                    completedBytes += coreSize
                    val donePercent =
                        if (totalExpectedBytes > 0L) {
                            ((completedBytes * 100L) / totalExpectedBytes).toInt().coerceIn(0, 100)
                        } else {
                            (((index + 1) * 100) / missingCores.size).coerceIn(0, 100)
                        }
                    onCoreDownload(CoreDownload(coreID.coreDisplayName, index + 1, missingCores.size, donePercent))
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    val errorType = CoreUpdater.classifyDownloadError(e)
                    if (errorType == CoreDownloadError.NOT_FOUND && !retriedAfterRefresh) {
                        Timber.w(e, "Core %s returned 404; refreshing manifest once", coreID.coreName)
                        val refreshed =
                            try {
                                fetchUpdateManifest(appContext)
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (refreshError: Throwable) {
                                Timber.e(refreshError, "Failed to refresh manifest after 404")
                                null
                            }
                        if (refreshed != null) {
                            manifest = refreshed
                            manifestGeneration++
                            retriedAfterRefresh = true
                            continue
                        }
                    }
                    Timber.e(e, "Failed downloading core %s (%s)", coreID.coreName, errorType)
                    val message = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    failures.add(CoreDownloadFailure(coreID, errorType, message))
                    completedBytes += coreSize
                    break
                }
            }
        }

        return CoreDownloadResult(downloadedCores = downloaded, failures = failures)
    }

    private fun Long.ifZero(fallback: Long): Long = if (this > 0L) this else fallback

    private suspend fun retrieveAssets(
        context: Context,
        coreID: CoreID,
        sharedPreferences: SharedPreferences,
    ) {
        if (coreID == CoreID.PPSSPP &&
            PPSSPPAssetsManager.ensureInstalled(context, directoriesManager.getSystemDirectory())
        ) {
            return
        }
        CoreID.getAssetManager(coreID)
            .retrieveAssetsIfNeeded(api, directoriesManager, sharedPreferences)
    }
}
