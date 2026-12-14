package com.swordfish.lemuroid.lib.core.assetsmanager

import android.content.Context
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

object BlueMSXAssetsManager {
    private const val ASSET_ZIP_NAME = "bluemsx-assets.zip"
    private const val MARKER_FILE_NAME = ".bluemsx_assets_v1"

    fun ensureInstalled(
        context: Context,
        systemDirectory: File,
    ) {
        val markerFile = File(systemDirectory, "Machines/$MARKER_FILE_NAME")
        val romDbFile = File(systemDirectory, "Databases/msxromdb.xml")
        val cbiosFile = File(systemDirectory, "Machines/MSX2+ - C-BIOS/cbios_main_msx2+.rom")
        if (markerFile.isFile && romDbFile.isFile && cbiosFile.isFile) {
            return
        }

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
        }.onFailure {
            Timber.e(it, "Failed to extract blueMSX assets")
        }
    }
}
