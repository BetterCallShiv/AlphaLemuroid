package com.swordfish.lemuroid.lib.core.assetsmanager

import android.content.Context
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

object DolphinAssetsManager {
    private const val ASSET_ZIP_NAME = "dolphin-sys.zip"
    private const val SYS_DIRECTORY = "dolphin-emu/Sys"
    private const val MARKER_FILE_NAME = ".dolphin_sys_v1"

    fun ensureInstalled(
        context: Context,
        systemDirectory: File,
    ) {
        val sysDirectory = File(systemDirectory, SYS_DIRECTORY)
        val markerFile = File(sysDirectory, MARKER_FILE_NAME)
        val codeHandlerFile = File(sysDirectory, "codehandler.bin")
        if (markerFile.isFile && codeHandlerFile.isFile) {
            return
        }

        Timber.i("Extracting Dolphin Sys assets from %s", ASSET_ZIP_NAME)
        var extractedFiles = 0
        runCatching {
            systemDirectory.mkdirs()
            val rootCanonical = systemDirectory.canonicalPath + File.separator
            context.assets.open(ASSET_ZIP_NAME).use { assetStream ->
                ZipInputStream(assetStream.buffered()).use { zipStream ->
                    while (true) {
                        val entry = zipStream.nextEntry ?: break
                        val destFile = File(systemDirectory, entry.name)
                        val destCanonical = destFile.canonicalPath
                        if (!destCanonical.startsWith(rootCanonical)) {
                            Timber.w("Skipping unsafe Dolphin Sys archive entry: %s", entry.name)
                            zipStream.closeEntry()
                            continue
                        }
                        if (entry.isDirectory) {
                            destFile.mkdirs()
                        } else {
                            destFile.parentFile?.mkdirs()
                            val tempFile = File(destFile.parentFile, "${destFile.name}.tmp")
                            try {
                                FileOutputStream(tempFile).buffered().use { out ->
                                    zipStream.copyTo(out)
                                }
                                if (destFile.exists()) {
                                    destFile.delete()
                                }
                                if (!tempFile.renameTo(destFile)) {
                                    tempFile.copyTo(destFile, overwrite = true)
                                    tempFile.delete()
                                }
                                extractedFiles++
                            } finally {
                                if (tempFile.exists()) {
                                    tempFile.delete()
                                }
                            }
                        }
                        zipStream.closeEntry()
                    }
                }
            }
            markerFile.parentFile?.mkdirs()
            markerFile.writeText("1")
            Timber.i("Extracted %d Dolphin Sys asset files", extractedFiles)
        }.onFailure {
            Timber.e(it, "Failed to extract Dolphin Sys files")
        }
    }
}
