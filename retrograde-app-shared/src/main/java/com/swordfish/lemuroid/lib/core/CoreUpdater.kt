package com.swordfish.lemuroid.lib.core

import android.content.Context
import android.net.Uri
import android.os.Build
import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Streaming
import retrofit2.http.Url
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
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
        private val BUILDBOT_BASE_URI = Uri.parse("https://buildbot.libretro.com/nightly/android/latest/")

        suspend fun findBundledLibrary(
            context: Context,
            coreID: CoreID,
        ): File? =
            withContext(Dispatchers.IO) {
                File(context.applicationInfo.nativeLibraryDir)
                    .walkBottomUp()
                    .firstOrNull { it.name == coreID.libretroFileName }
            }

        suspend fun downloadCoreFromBuildbot(
            api: CoreManagerApi,
            directoriesManager: DirectoriesManager,
            coreID: CoreID,
            versionDirectoryName: String = "buildbot",
        ): File =
            withContext(Dispatchers.IO) {
                val zipName = requireNotNull(coreID.buildbotZipName) {
                    "Core $coreID does not define a buildbotZipName"
                }
                val mainCoresDirectory = directoriesManager.getCoresDirectory()
                val coresDirectory = File(mainCoresDirectory, versionDirectoryName).apply { mkdirs() }
                val destFile = File(coresDirectory, coreID.libretroFileName)
                if (destFile.exists() && destFile.length() > 0L) {
                    return@withContext destFile
                }

                val abi = Build.SUPPORTED_ABIS.first()
                val uri =
                    BUILDBOT_BASE_URI.buildUpon()
                        .appendPath(abi)
                        .appendPath(zipName)
                        .build()

                try {
                    val response = api.downloadFile(uri.toString())
                    if (!response.isSuccessful) {
                        Timber.e("Download core from buildbot failed (${response.code()}) for $uri")
                        throw Exception(response.errorBody()?.string() ?: "Download error")
                    }
                    val body = response.body() ?: throw Exception("Empty response body")
                    var extracted = false
                    ZipInputStream(body).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory && entry.name.endsWith(".so")) {
                                FileOutputStream(destFile).buffered().use { out ->
                                    zip.copyTo(out)
                                }
                                extracted = true
                                break
                            }
                            entry = zip.nextEntry
                        }
                    }
                    if (!extracted || !destFile.exists() || destFile.length() == 0L) {
                        throw Exception("Core binary missing inside $zipName")
                    }
                    destFile
                } catch (e: Throwable) {
                    destFile.safeDelete()
                    throw e
                }
            }
    }
}
