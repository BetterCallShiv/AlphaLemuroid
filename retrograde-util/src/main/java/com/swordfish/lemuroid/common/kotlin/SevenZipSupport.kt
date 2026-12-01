package com.swordfish.lemuroid.common.kotlin

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.InputStream

enum class ArchiveFormat {
    ZIP,
    SEVEN_ZIP,
}

data class ArchiveDirectoryEntry(
    val name: String,
    val size: Long,
    val compressedSize: Long? = null,
    val crc: Long? = null,
    val isDirectory: Boolean = false,
)

interface SevenZipBackend {
    fun listEntries(pfd: ParcelFileDescriptor): List<ArchiveDirectoryEntry>?

    fun readEntryHead(
        pfd: ParcelFileDescriptor,
        entryName: String,
        maxBytes: Int,
    ): ByteArray?

    fun extractEntry(
        pfd: ParcelFileDescriptor,
        entryName: String,
        destFile: File,
    ): Boolean

    fun extractAll(
        pfd: ParcelFileDescriptor,
        destDir: File,
        ignoredEntries: Set<String>,
    ): List<String>?
}

object SevenZipEngine {
    @Volatile
    var backend: SevenZipBackend? = null
}

private val SEVEN_ZIP_MIME_TYPES =
    setOf(
        "application/x-7z-compressed",
        "application/x-7z",
    )

private val SEVEN_ZIP_MAGIC =
    byteArrayOf(
        0x37,
        0x7A,
        0xBC.toByte(),
        0xAF.toByte(),
        0x27,
        0x1C,
    )

fun isSevenZipMagicBytes(
    header: ByteArray,
    length: Int = header.size,
): Boolean {
    if (length < SEVEN_ZIP_MAGIC.size || header.size < SEVEN_ZIP_MAGIC.size) return false
    for (i in SEVEN_ZIP_MAGIC.indices) {
        if (header[i] != SEVEN_ZIP_MAGIC[i]) return false
    }
    return true
}

fun isZipMagicBytes(
    header: ByteArray,
    length: Int = header.size,
): Boolean {
    return length >= 4 &&
        header.size >= 4 &&
        header[0] == 0x50.toByte() &&
        header[1] == 0x4B.toByte() &&
        header[2] == 0x03.toByte() &&
        header[3] == 0x04.toByte()
}

fun detectArchiveFormat(
    fileName: String?,
    mimeType: String? = null,
    headerBytes: ByteArray? = null,
    headerLength: Int = headerBytes?.size ?: 0,
): ArchiveFormat? {
    if (headerBytes != null) {
        if (isSevenZipMagicBytes(headerBytes, headerLength)) return ArchiveFormat.SEVEN_ZIP
        if (isZipMagicBytes(headerBytes, headerLength)) return ArchiveFormat.ZIP
    }
    val lowerMime = mimeType?.lowercase()
    if (lowerMime != null) {
        if (lowerMime in SEVEN_ZIP_MIME_TYPES) return ArchiveFormat.SEVEN_ZIP
        if (lowerMime in setOf("application/zip", "application/x-zip-compressed", "application/x-zip")) {
            return ArchiveFormat.ZIP
        }
    }
    val lowerName = fileName?.lowercase() ?: return null
    return when {
        lowerName.endsWith(".7z") -> ArchiveFormat.SEVEN_ZIP
        lowerName.endsWith(".zip") -> ArchiveFormat.ZIP
        else -> null
    }
}

fun File.isSevenZipped(): Boolean = extension.equals("7z", ignoreCase = true)

fun File.isArchive(): Boolean = isZipped() || isSevenZipped()

fun DocumentFile.isSevenZipped(): Boolean =
    type?.lowercase() in SEVEN_ZIP_MIME_TYPES ||
        name?.endsWith(".7z", ignoreCase = true) == true

fun DocumentFile.isArchive(): Boolean = isZipped() || isSevenZipped()

fun File.hasSevenZipMagicHeader(): Boolean {
    if (!exists() || !isFile || length() < SEVEN_ZIP_MAGIC.size.toLong()) return false
    return runCatching {
        inputStream().use { stream ->
            val header = ByteArray(SEVEN_ZIP_MAGIC.size)
            val read = stream.read(header)
            isSevenZipMagicBytes(header, read)
        }
    }.getOrDefault(false)
}

fun Context.hasSevenZipMagicHeader(uri: Uri): Boolean {
    return runCatching {
        openUriInputStream(uri)?.use { stream ->
            val header = ByteArray(SEVEN_ZIP_MAGIC.size)
            val read = stream.read(header)
            isSevenZipMagicBytes(header, read)
        } ?: false
    }.getOrDefault(false)
}

fun safeResolveArchiveEntryFile(
    destDir: File,
    entryName: String,
): File {
    val normalized = entryName.replace('\\', '/').trimStart('/')
    if (normalized.isEmpty() || normalized.contains('\u0000')) {
        throw SecurityException("Blocked unsafe archive entry path: $entryName")
    }
    val outFile = File(destDir, normalized)
    val baseCanonical = destDir.canonicalPath
    val canonicalPrefix =
        if (baseCanonical.endsWith(File.separator)) baseCanonical else baseCanonical + File.separator
    if (!outFile.canonicalPath.startsWith(canonicalPrefix)) {
        throw SecurityException("Blocked unsafe archive entry path: $entryName")
    }
    return outFile
}

private fun ParcelFileDescriptor.isSeekable(): Boolean {
    return runCatching {
        val size = Os.lseek(fileDescriptor, 0L, OsConstants.SEEK_END)
        Os.lseek(fileDescriptor, 0L, OsConstants.SEEK_SET)
        size > 0L
    }.getOrDefault(false)
}

fun <T> Context.withSeekableSevenZipPfd(
    uri: Uri,
    block: (ParcelFileDescriptor) -> T,
): T? {
    val localPath =
        when {
            uri.scheme == null || uri.scheme.equals("file", ignoreCase = true) ->
                uri.path ?: uri.toString().takeIf { it.startsWith("/") }
            else -> null
        }

    if (localPath != null) {
        val file = File(localPath)
        if (!file.exists() || !file.isFile) return null
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use(block)
    }

    val pfd = runCatching { contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
    if (pfd != null) {
        pfd.use { descriptor ->
            if (descriptor.isSeekable()) {
                return block(descriptor)
            }
        }
    }

    val tempFile = File.createTempFile("saf_sz_", ".7z", cacheDir)
    return try {
        val copied =
            openUriInputStream(uri)?.use { input ->
                input.writeToFile(tempFile)
                true
            } ?: false
        if (!copied || !tempFile.exists() || tempFile.length() == 0L) {
            null
        } else {
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use(block)
        }
    } finally {
        runCatching { tempFile.delete() }
    }
}

fun SevenZipBackend.listEntriesForUri(
    context: Context,
    uri: Uri,
): List<ArchiveDirectoryEntry>? {
    return context.withSeekableSevenZipPfd(uri) { pfd ->
        listEntries(pfd)
    }
}

fun SevenZipBackend.readEntryHeadForUri(
    context: Context,
    uri: Uri,
    entryName: String,
    maxBytes: Int,
): ByteArray? {
    return context.withSeekableSevenZipPfd(uri) { pfd ->
        readEntryHead(pfd, entryName, maxBytes)
    }
}

fun SevenZipBackend.extractEntryForUri(
    context: Context,
    uri: Uri,
    entryName: String,
    destFile: File,
): Boolean {
    return context.withSeekableSevenZipPfd(uri) { pfd ->
        extractEntry(pfd, entryName, destFile)
    } ?: false
}

fun SevenZipBackend.extractAllForUri(
    context: Context,
    uri: Uri,
    destDir: File,
    ignoredEntries: Set<String>,
): List<String>? {
    return context.withSeekableSevenZipPfd(uri) { pfd ->
        extractAll(pfd, destDir, ignoredEntries)
    }
}

fun ArchiveDirectoryEntry.matchesEntryName(targetEntryName: String): Boolean {
    val normEntry = name.replace('\\', '/').trimStart('/')
    val normTarget = targetEntryName.replace('\\', '/').trimStart('/')
    return normEntry.equals(normTarget, ignoreCase = true) ||
        normEntry.substringAfterLast('/').equals(normTarget.substringAfterLast('/'), ignoreCase = true)
}

internal fun InputStream.toByteArraySafe(): ByteArray = readBytes()
