package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import com.swordfish.lemuroid.common.kotlin.ArchiveDirectoryEntry
import com.swordfish.lemuroid.common.kotlin.calculateCrc32
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.readEntryHeadForUri
import com.swordfish.lemuroid.common.kotlin.readZipDirectory
import com.swordfish.lemuroid.common.kotlin.toStringCRC32
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.scanner.SerialScanner
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

object DocumentFileParser {
    private const val MAX_CHECKED_ENTRIES = 5
    private const val MAX_DISC_CHECKED_ENTRIES = 128
    private const val MAX_SIZE_CRC32 = 1_000_000_000
    private const val SINGLE_ROM_SIZE_RATIO = 0.9f
    private const val SERIAL_SCAN_MAX_BYTES_ISO = 64 * 1024
    private const val SERIAL_SCAN_MAX_BYTES_PBP = 2 * 1024 * 1024

    init {
        LibretroDroidSevenZipBackend.ensureRegistered()
    }

    private val ARCADE_SYSTEM_FOLDERS = setOf(
        SystemID.FBNEO.dbname.lowercase(),
        SystemID.MAME2003PLUS.dbname.lowercase(),
    )

    private val NON_ROM_EXTENSIONS = setOf(
        "ips", "ups", "bps", "xdelta", "cht", "txt", "nfo", "diz",
        "xml", "htm", "html", "png", "jpg", "jpeg", "bmp", "gif",
        "pdf", "sav", "srm", "state", "url", "zip", "rar", "7z", "tar", "gz"
    )

    private val DISC_DESCRIPTOR_EXTENSIONS = setOf("cue", "gdi")

    private val DISC_TRACK_EXTENSIONS = setOf(
        "bin", "raw", "iso", "img", "wav", "sub", "ccd", "cue", "gdi", "chd", "cdi"
    )

    private val SERIAL_SCAN_EXTENSIONS = setOf("pbp", "iso", "bin", "3ds")

    private val KNOWN_ROM_EXTENSIONS = setOf(
        "gb", "gbc", "gba", "nes", "sfc", "smc", "gen", "smd", "md",
        "sms", "gg", "n64", "z64", "v64", "nds", "a26", "a78", "lnx",
        "pce", "ngp", "ngc", "ws", "wsc", "dosz", "3ds", "iso", "cso",
        "chd", "pbp", "32x", "sg", "sgx", "vb", "vboy", "min", "vec", "cdi", "gdi", "cue"
    )

    fun parseDocumentFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile {
        val isZip = baseStorageFile.extension.equals("zip", ignoreCase = true)
        val isSevenZip = baseStorageFile.extension.equals("7z", ignoreCase = true)
        return when {
            isZip && isArcadeArchive(baseStorageFile) -> parseArcadeFile(baseStorageFile)
            isSevenZip && isArcadeArchive(baseStorageFile) -> {
                Timber.d("Skipping unsupported .7z in arcade folder: ${baseStorageFile.name}")
                parseArcadeFile(baseStorageFile)
            }
            isZip -> {
                Timber.d("Detected zip file. ${baseStorageFile.name}")
                parseZipFile(context, baseStorageFile)
            }
            isSevenZip -> {
                Timber.d("Detected 7z file. ${baseStorageFile.name}")
                parseSevenZipFile(context, baseStorageFile)
            }
            else -> {
                Timber.d("Detected standard file. ${baseStorageFile.name}")
                parseStandardFile(context, baseStorageFile)
            }
        }
    }

    private fun parseArcadeFile(baseStorageFile: BaseStorageFile): StorageFile {
        Timber.d("Detected arcade archive. ${baseStorageFile.name}")
        return StorageFile(
            name = baseStorageFile.name,
            size = baseStorageFile.size,
            crc = null,
            serial = null,
            uri = baseStorageFile.uri,
            path = baseStorageFile.uri.path,
            systemID = null,
        )
    }

    internal fun isArcadeArchive(baseStorageFile: BaseStorageFile): Boolean {
        return isArcadePath(baseStorageFile.path) || isArcadePath(baseStorageFile.uri.path)
    }

    internal fun isArcadePath(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val segments = path.lowercase()
            .split('/', '\\', ':')
            .filter { it.isNotBlank() }
        if (segments.size <= 1) return false
        return segments.dropLast(1).any { it in ARCADE_SYSTEM_FOLDERS }
    }

    private fun parseSevenZipFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile {
        val directoryEntries =
            runCatching {
                LibretroDroidSevenZipBackend.listEntriesForUri(context, baseStorageFile.uri)
            }.getOrNull()

        val selected =
            directoryEntries?.let { entries ->
                selectBestArchiveEntry(entries, baseStorageFile.size, useCompressedSizeRatio = false)
            }

        if (selected != null) {
            Timber.d("Handling 7z file as compressed game: ${baseStorageFile.name} -> ${selected.name}")
            val ext = entryExt(selected.name)
            val diskInfo =
                if (ext in SERIAL_SCAN_EXTENSIONS) {
                    val maxBytes =
                        if (ext == "pbp") SERIAL_SCAN_MAX_BYTES_PBP else SERIAL_SCAN_MAX_BYTES_ISO
                    runCatching {
                        LibretroDroidSevenZipBackend.readEntryHeadForUri(
                            context = context,
                            uri = baseStorageFile.uri,
                            entryName = selected.name,
                            maxBytes = maxBytes,
                        )?.let { headBytes ->
                            ByteArrayInputStream(headBytes).use { stream ->
                                SerialScanner.extractInfo(selected.name, stream)
                            }
                        }
                    }.getOrNull()
                } else {
                    null
                }

            return StorageFile(
                name = selected.name,
                size = selected.size,
                crc = selected.crc?.takeIf { it >= 0L }?.toStringCRC32(),
                serial = diskInfo?.serial,
                uri = baseStorageFile.uri,
                path = baseStorageFile.uri.path,
                systemID = diskInfo?.systemID,
            )
        }

        Timber.d("Handling 7z file without valid ROM entry as non-ROM: ${baseStorageFile.name}")
        return StorageFile(
            name = baseStorageFile.name,
            size = baseStorageFile.size,
            crc = null,
            serial = null,
            uri = baseStorageFile.uri,
            path = baseStorageFile.uri.path,
            systemID = null,
        )
    }

    private fun parseZipFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile {
        val directoryEntries =
            runCatching {
                context.contentResolver.openFileDescriptor(baseStorageFile.uri, "r")
                    ?.let { readZipDirectory(it) }
                    ?.map {
                        ArchiveDirectoryEntry(
                            name = it.name,
                            size = it.size,
                            compressedSize = it.compressedSize,
                            crc = it.crc,
                            isDirectory = it.name.endsWith("/"),
                        )
                    }
            }.getOrNull()

        if (directoryEntries != null) {
            val selected = selectBestArchiveEntry(directoryEntries, baseStorageFile.size, useCompressedSizeRatio = true)
            return if (selected != null) {
                Timber.d("Handing zip file as compressed game: ${baseStorageFile.name}")
                parseCompressedDirectoryEntry(context, baseStorageFile, selected)
            } else {
                Timber.d("Handing zip file as standard: ${baseStorageFile.name}")
                parseStandardFile(context, baseStorageFile)
            }
        }

        val inputStream = context.contentResolver.openInputStream(baseStorageFile.uri)
        return ZipInputStream(inputStream).use {
            val gameEntry = findGameEntry(it, baseStorageFile.size)
            if (gameEntry != null) {
                Timber.d("Handing zip file as compressed game: ${baseStorageFile.name}")
                parseCompressedGame(baseStorageFile, gameEntry, it)
            } else {
                Timber.d("Handing zip file as standard: ${baseStorageFile.name}")
                parseStandardFile(context, baseStorageFile)
            }
        }
    }

    private fun parseCompressedDirectoryEntry(
        context: Context,
        baseStorageFile: BaseStorageFile,
        entry: ArchiveDirectoryEntry,
    ): StorageFile {
        val ext = entry.name.substringAfterLast('.', "").lowercase()
        val diskInfo =
            if (ext in SERIAL_SCAN_EXTENSIONS) {
                val localFile = ExternalStorageHelper.resolveUriToFile(baseStorageFile.uri)
                if (localFile != null && localFile.isFile) {
                    runCatching {
                        ZipFile(localFile).use { zip ->
                            zip.getEntry(entry.name)?.let { zipEntry ->
                                zip.getInputStream(zipEntry).use { stream ->
                                    SerialScanner.extractInfo(entry.name, stream)
                                }
                            }
                        }
                    }.getOrNull()
                } else {
                    context.openUriInputStream(baseStorageFile.uri)?.let { raw ->
                        ZipInputStream(raw).use { zip ->
                            var current = zip.nextEntry
                            while (current != null && current.name != entry.name) {
                                zip.closeEntry()
                                current = zip.nextEntry
                            }
                            if (current != null) {
                                SerialScanner.extractInfo(entry.name, zip)
                            } else {
                                null
                            }
                        }
                    }
                }
            } else {
                null
            }

        return StorageFile(
            entry.name,
            entry.size,
            entry.crc?.takeIf { it >= 0L }?.toStringCRC32(),
            diskInfo?.serial,
            baseStorageFile.uri,
            baseStorageFile.uri.path,
            diskInfo?.systemID,
        )
    }

    private fun selectBestArchiveEntry(
        entries: List<ArchiveDirectoryEntry>,
        fileSize: Long,
        useCompressedSizeRatio: Boolean,
    ): ArchiveDirectoryEntry? {
        val valid =
            entries.filterNot { entry ->
                entry.isDirectory || entry.name.endsWith("/") || isIgnoredEntryName(entry.name)
            }
        val totalUncompressedSize = valid.sumOf { maxOf(it.size, 0L) }
        return valid.firstOrNull { entryExt(it.name) in DISC_DESCRIPTOR_EXTENSIONS }
            ?: valid.firstOrNull { entryExt(it.name) !in NON_ROM_EXTENSIONS && entryExt(it.name) in KNOWN_ROM_EXTENSIONS }
            ?: valid.firstOrNull { entry ->
                val ext = entryExt(entry.name)
                if (ext in NON_ROM_EXTENSIONS) {
                    false
                } else if (useCompressedSizeRatio && fileSize > 0 && (entry.compressedSize ?: 0L) > 0L) {
                    ((entry.compressedSize ?: 0L).toFloat() / fileSize.toFloat()) > SINGLE_ROM_SIZE_RATIO
                } else if (totalUncompressedSize > 0L && entry.size > 0L) {
                    (entry.size.toFloat() / totalUncompressedSize.toFloat()) > SINGLE_ROM_SIZE_RATIO
                } else {
                    false
                }
            }
    }

    private fun parseCompressedGame(
        baseStorageFile: BaseStorageFile,
        entry: ZipEntry,
        zipInputStream: ZipInputStream,
    ): StorageFile {
        Timber.d("Processing zipped entry: ${entry.name}")

        val diskInfo = SerialScanner.extractInfo(entry.name, zipInputStream)

        return StorageFile(
            entry.name,
            entry.size,
            entry.crc.toStringCRC32(),
            diskInfo.serial,
            baseStorageFile.uri,
            baseStorageFile.uri.path,
            diskInfo.systemID,
        )
    }

    private fun parseStandardFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile {
        val diskInfo =
            context.openUriInputStream(baseStorageFile.uri)
                ?.let { inputStream -> SerialScanner.extractInfo(baseStorageFile.name, inputStream) }

        val crc32 =
            if (baseStorageFile.size < MAX_SIZE_CRC32 && diskInfo?.serial == null) {
                context.openUriInputStream(baseStorageFile.uri)?.calculateCrc32()
            } else {
                null
            }

        Timber.d("Parsed standard file: $baseStorageFile")

        return StorageFile(
            baseStorageFile.name,
            baseStorageFile.size,
            crc32,
            diskInfo?.serial,
            baseStorageFile.uri,
            baseStorageFile.uri.path,
            diskInfo?.systemID,
        )
    }

    fun findGameEntry(
        openedInputStream: ZipInputStream,
        fileSize: Long = -1,
    ): ZipEntry? {
        var checkedEntries = 0
        var allDiscCandidates = true
        var firstKnownEntry: ZipEntry? = null
        while (checkedEntries < (if (allDiscCandidates) MAX_DISC_CHECKED_ENTRIES else MAX_CHECKED_ENTRIES)) {
            val entry = openedInputStream.nextEntry ?: break
            if (isIgnoredEntry(entry)) continue
            checkedEntries++
            val ext = entryExt(entry.name)
            if (ext !in DISC_TRACK_EXTENSIONS && ext !in NON_ROM_EXTENSIONS) {
                allDiscCandidates = false
            }
            if (ext in DISC_DESCRIPTOR_EXTENSIONS) {
                return entry
            }
            if (firstKnownEntry == null && isGameEntry(entry, fileSize)) {
                firstKnownEntry = entry
                if (!allDiscCandidates) {
                    return firstKnownEntry
                }
            }
        }
        return firstKnownEntry
    }

    internal fun isIgnoredEntryName(name: String): Boolean {
        return name.startsWith("__MACOSX/", ignoreCase = true) ||
            name.contains("/__MACOSX/", ignoreCase = true) ||
            name.substringAfterLast('/').startsWith("._")
    }

    private fun entryExt(name: String): String = name.substringAfterLast('.', "").lowercase()

    private fun isIgnoredEntry(entry: ZipEntry): Boolean {
        if (entry.isDirectory) return true
        return isIgnoredEntryName(entry.name)
    }

    private fun isGameEntry(
        entry: ZipEntry,
        fileSize: Long,
    ): Boolean {
        if (isIgnoredEntry(entry)) return false
        val ext = entry.name.substringAfterLast('.', "").lowercase()
        if (ext in NON_ROM_EXTENSIONS) {
            return false
        }
        if (ext in KNOWN_ROM_EXTENSIONS) {
            return true
        }
        if (fileSize > 0 && entry.compressedSize > 0) {
            return (entry.compressedSize.toFloat() / fileSize.toFloat()) > SINGLE_ROM_SIZE_RATIO
        }
        return false
    }
}
