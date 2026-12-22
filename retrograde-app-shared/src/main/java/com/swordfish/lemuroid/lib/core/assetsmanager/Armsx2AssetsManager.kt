package com.swordfish.lemuroid.lib.core.assetsmanager

import android.content.Context
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream

object Armsx2AssetsManager {
    private const val ASSET_ZIP_NAME = "armsx2-patches.zip"
    private const val RESOURCES_DIRECTORY = "pcsx2/resources"
    private const val PATCHES_FILE_NAME = "patches.zip"
    private const val MARKER_FILE_NAME = ".armsx2_patches_20261218"
    private const val SETTINGS_FILE = "pcsx2/inis/armsx2-libretro.ini"
    private const val CACHE_DIRECTORY = "pcsx2/cache"
    private const val PIPELINE_CACHE_PREFIX = "vulkan_pipelines"
    private const val NOTICES_SECTION = "[EmuCore/GS]"
    private const val NOTICES_KEY = "OsdMessagesPos"
    private const val NOTICES_HIDDEN_VALUE = "0"

    fun ensureInstalled(
        context: Context,
        systemDirectory: File,
    ) {
        val resourcesDirectory = File(systemDirectory, RESOURCES_DIRECTORY)
        val patchesFile = File(resourcesDirectory, PATCHES_FILE_NAME)
        val markerFile = File(resourcesDirectory, MARKER_FILE_NAME)
        if (markerFile.isFile && patchesFile.isFile) {
            return
        }

        runCatching {
            resourcesDirectory.mkdirs()
            replaceFile(patchesFile) { tempFile ->
                context.assets.open(ASSET_ZIP_NAME).use { assetStream ->
                    FileOutputStream(tempFile).use { out -> assetStream.copyTo(out) }
                }
            }
            markerFile.writeText("1")
            Timber.i("Installed ARMSX2 patches (%d bytes)", patchesFile.length())
        }.onFailure {
            Timber.e(it, "Failed to install ARMSX2 patches")
        }
    }

    fun hideCoreNotices(systemDirectory: File) {
        val settingsFile = File(systemDirectory, SETTINGS_FILE)
        if (!settingsFile.isFile) return
        runCatching {
            val currentText = settingsFile.readText()
            val updatedText = withNoticesHidden(currentText)
            if (updatedText != currentText) {
                replaceFile(settingsFile) { tempFile -> tempFile.writeText(updatedText) }
                Timber.i("Turned off the ARMSX2 on-screen notices")
            }
        }.onFailure {
            Timber.w(it, "Failed to turn off the ARMSX2 on-screen notices")
        }
    }

    fun clearPipelineCache(systemDirectory: File) {
        File(systemDirectory, CACHE_DIRECTORY)
            .listFiles { file -> file.isFile && file.name.startsWith(PIPELINE_CACHE_PREFIX) }
            ?.forEach { file ->
                if (file.delete()) {
                    Timber.i("Removed the ARMSX2 pipeline cache %s", file.name)
                } else {
                    Timber.w("Failed to remove the ARMSX2 pipeline cache %s", file.name)
                }
            }
    }

    private fun withNoticesHidden(text: String): String {
        val lines = text.lines().toMutableList()
        val sectionIndex = lines.indexOfFirst { it.trim().equals(NOTICES_SECTION, ignoreCase = true) }
        if (sectionIndex < 0) return text
        val sectionEnd =
            (sectionIndex + 1 until lines.size).firstOrNull { lines[it].trimStart().startsWith("[") } ?: lines.size
        val keyIndex =
            (sectionIndex + 1 until sectionEnd).firstOrNull {
                lines[it].contains('=') &&
                    lines[it].substringBefore('=').trim().equals(NOTICES_KEY, ignoreCase = true)
            }
        val hiddenLine = "$NOTICES_KEY = $NOTICES_HIDDEN_VALUE"
        when {
            keyIndex == null -> lines.add(sectionIndex + 1, hiddenLine)
            lines[keyIndex].substringAfter('=').trim() == NOTICES_HIDDEN_VALUE -> return text
            else -> lines[keyIndex] = hiddenLine
        }
        return lines.joinToString("\n")
    }

    private fun replaceFile(
        targetFile: File,
        write: (File) -> Unit,
    ) {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        try {
            write(tempFile)
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }
}
