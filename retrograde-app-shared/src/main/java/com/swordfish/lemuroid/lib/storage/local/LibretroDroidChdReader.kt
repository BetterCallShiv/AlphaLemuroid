package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.storage.scanner.ChdScanner
import com.swordfish.lemuroid.lib.storage.scanner.SerialScanner
import com.swordfish.libretrodroid.LibretroDroid

internal object LibretroDroidChdReader {
    fun extractInfo(
        context: Context,
        uri: Uri,
    ): SerialScanner.DiskInfo? {
        return runCatching {
            openDescriptor(context, uri)?.use { descriptor ->
                AppLoggingManager.ensureNativeLoggingConfigured()
                ChdScanner.extractInfo { dataTrack, firstSector, sectorCount ->
                    LibretroDroid.readChdDataSectors(descriptor.fd, dataTrack, firstSector, sectorCount)
                }
            }
        }.getOrNull()
    }

    private fun openDescriptor(
        context: Context,
        uri: Uri,
    ): ParcelFileDescriptor? {
        val file = ExternalStorageHelper.resolveUriToFile(uri)?.takeIf { it.isFile }
        return if (file != null) {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } else {
            context.contentResolver.openFileDescriptor(uri, "r")
        }
    }
}
