package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.storage.scanner.ChdScanner
import com.swordfish.lemuroid.lib.storage.scanner.DiscSource
import com.swordfish.lemuroid.lib.storage.scanner.PlayStationDisc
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

    fun readPs2Identity(
        context: Context,
        uri: Uri,
    ): PlayStationDisc.Ps2Identity? {
        return runCatching {
            openDescriptor(context, uri)?.use { descriptor ->
                AppLoggingManager.ensureNativeLoggingConfigured()
                ChdScanner.readPs2Identity { dataTrack, firstSector, sectorCount ->
                    LibretroDroid.readChdDataSectors(descriptor.fd, dataTrack, firstSector, sectorCount)
                }
            }
        }.getOrNull()
    }

    fun readPs2Identity(descriptor: ParcelFileDescriptor): PlayStationDisc.Ps2Identity? {
        return runCatching {
            AppLoggingManager.ensureNativeLoggingConfigured()
            ChdScanner.readPs2Identity { dataTrack, firstSector, sectorCount ->
                LibretroDroid.readChdDataSectors(descriptor.fd, dataTrack, firstSector, sectorCount)
            }
        }.getOrNull()
    }

    fun readFile(
        descriptor: ParcelFileDescriptor,
        path: String,
        maxBytes: Int,
    ): ByteArray? {
        return runCatching {
            AppLoggingManager.ensureNativeLoggingConfigured()
            ChdScanner.readFile(
                reader = { dataTrack, firstSector, sectorCount ->
                    LibretroDroid.readChdDataSectors(descriptor.fd, dataTrack, firstSector, sectorCount)
                },
                path = path,
                maxBytes = maxBytes,
            )
        }.getOrNull()
    }

    fun readGdRomFile(
        descriptor: ParcelFileDescriptor,
        chdFile: DiscSource,
        fileName: String,
        maxBytes: Int,
        gameTrackStart: Long,
    ): ByteArray? {
        return runCatching {
            AppLoggingManager.ensureNativeLoggingConfigured()
            ChdScanner.readGdRomFile(
                reader = { dataTrack, firstSector, sectorCount ->
                    LibretroDroid.readChdDataSectors(descriptor.fd, dataTrack, firstSector, sectorCount)
                },
                chdFile = chdFile,
                fileName = fileName,
                maxBytes = maxBytes,
                gameTrackStart = gameTrackStart,
            )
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
