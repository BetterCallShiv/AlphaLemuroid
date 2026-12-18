package com.swordfish.lemuroid.lib.storage.local

import android.os.ParcelFileDescriptor
import com.swordfish.lemuroid.common.kotlin.ArchiveDirectoryEntry
import com.swordfish.lemuroid.common.kotlin.SevenZipBackend
import com.swordfish.lemuroid.common.kotlin.SevenZipEngine
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.libretrodroid.LibretroDroid
import java.io.File

object LibretroDroidSevenZipBackend : SevenZipBackend {
    fun ensureRegistered() {
        if (SevenZipEngine.backend == null) {
            SevenZipEngine.backend = this
        }
    }

    override fun listEntries(pfd: ParcelFileDescriptor): List<ArchiveDirectoryEntry>? {
        AppLoggingManager.ensureNativeLoggingConfigured()
        val entries = LibretroDroid.listSevenZipEntries(pfd.fd) ?: return null
        return entries.map { entry ->
            ArchiveDirectoryEntry(
                name = entry.name,
                size = entry.size,
                compressedSize = null,
                crc = entry.crc.takeIf { it >= 0L },
                isDirectory = entry.isDirectory,
            )
        }
    }

    override fun readEntryHead(
        pfd: ParcelFileDescriptor,
        entryName: String,
        maxBytes: Int,
    ): ByteArray? {
        AppLoggingManager.ensureNativeLoggingConfigured()
        return LibretroDroid.readSevenZipEntryHead(pfd.fd, entryName, maxBytes)
    }

    override fun extractEntry(
        pfd: ParcelFileDescriptor,
        entryName: String,
        destFile: File,
    ): Boolean {
        destFile.parentFile?.mkdirs()
        AppLoggingManager.ensureNativeLoggingConfigured()
        return LibretroDroid.extractSevenZipEntry(pfd.fd, entryName, destFile.absolutePath)
    }

    override fun extractAll(
        pfd: ParcelFileDescriptor,
        destDir: File,
        ignoredEntries: Set<String>,
    ): List<String>? {
        destDir.mkdirs()
        AppLoggingManager.ensureNativeLoggingConfigured()
        return LibretroDroid.extractSevenZipAll(
            pfd.fd,
            destDir.absolutePath,
            ignoredEntries.toTypedArray(),
        )?.toList()
    }
}
