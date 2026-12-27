/*
 * FileKt.kt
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

package com.swordfish.lemuroid.common.kotlin

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.AtomicFile
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

private const val CRC32_BYTE_ARRAY_SIZE = 128 * 1024
private const val GZIP_INPUT_STREAM_BUFFER_SIZE = 8 * 1024
private const val FILE_IO_BUFFER_SIZE = 256 * 1024
private const val ZIP_INPUT_BUFFER_SIZE = 128 * 1024
private const val MAX_BYTE_ARRAY_SIZE = Int.MAX_VALUE - 8L

fun InputStream.calculateCrc32(): String =
    this.use { fileStream ->
        val buffer = ByteArray(CRC32_BYTE_ARRAY_SIZE)
        return CheckedInputStream(fileStream, CRC32()).use { crcStream ->
            while (crcStream.read(buffer) != -1) {
                // Read file in completely
            }
            crcStream.checksum.value.toStringCRC32()
        }
    }

private val NON_ROM_ZIP_EXTENSIONS =
    setOf(
        "txt", "nfo", "diz", "jpg", "jpeg", "png", "bmp", "gif", "xml", "pdf", "html", "htm",
        "ips", "ups", "bps", "xdelta", "cht", "sav", "srm", "state", "url", "cue",
        "rtf", "doc", "docx", "sfv", "md5", "sha1", "log"
    )

private val NON_ROM_DOC_FILENAMES =
    setOf(
        "readme.md", "changelog.md", "license.md", "credits.md", "notes.md"
    )


fun Context.openUriInputStream(uri: Uri): InputStream? {
    if (uri.scheme == null || uri.scheme.equals("file", ignoreCase = true)) {
        val directPath = uri.path ?: uri.toString().takeIf { it.startsWith("/") }
        val file = directPath?.let { File(it) }
        if (file != null && file.exists() && file.isFile) {
            return file.inputStream()
        }
    }
    return contentResolver.openInputStream(uri)
}

data class RomHashInfo(
    val crc32: String,
    val uncompressedBytes: Long?,
)

fun InputStream.calculateRomCrc32(
    fileName: String,
    isArcadeZip: Boolean = false,
    isZipArchive: Boolean = false,
    targetEntryName: String? = null,
): String = calculateRomHashInfo(
    fileName = fileName,
    isArcadeZip = isArcadeZip,
    isZipArchive = isZipArchive,
    targetEntryName = targetEntryName,
).crc32

private fun normalizeZipEntryPath(name: String): String = name.replace('\\', '/')

private fun isIgnoredZipEntryName(name: String): Boolean {
    val normalized = normalizeZipEntryPath(name)
    val fileName = normalized.substringAfterLast('/')
    return normalized.startsWith("__MACOSX/", ignoreCase = true) ||
        normalized.contains("/__MACOSX/", ignoreCase = true) ||
        fileName.startsWith("._")
}

private fun isMatchingTargetZipEntry(
    entryName: String,
    targetEntryName: String?,
): Boolean {
    if (targetEntryName == null) return false
    val normalizedEntry = normalizeZipEntryPath(entryName)
    val normalizedTarget = normalizeZipEntryPath(targetEntryName)
    if (normalizedEntry == normalizedTarget) return true
    return !normalizedTarget.contains('/') && normalizedEntry.substringAfterLast('/') == normalizedTarget
}

private fun isNonRomZipEntry(entryName: String): Boolean {
    val entryFileName = normalizeZipEntryPath(entryName).substringAfterLast('/')
    val ext = entryFileName.substringAfterLast('.', "").lowercase()
    return ext in NON_ROM_ZIP_EXTENSIONS || entryFileName.lowercase() in NON_ROM_DOC_FILENAMES
}

private fun File.hasZipMagicHeader(): Boolean {
    if (!exists() || !isFile || length() < 4L) return false
    return runCatching {
        inputStream().use { stream ->
            val header = ByteArray(4)
            stream.read(header) == 4 &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }
    }.getOrDefault(false)
}

private fun InputStream.computeCrc32AndSize(): Pair<String, Long> {
    val buffer = ByteArray(FILE_IO_BUFFER_SIZE)
    val crc = CRC32()
    var totalBytes = 0L
    var read = this.read(buffer)
    while (read != -1) {
        crc.update(buffer, 0, read)
        totalBytes += read
        read = this.read(buffer)
    }
    return crc.value.toStringCRC32().uppercase() to totalBytes
}

fun File.calculateZipRomHashInfo(
    @Suppress("UNUSED_PARAMETER") fileName: String,
    isArcadeZip: Boolean = false,
    targetEntryName: String? = null,
): RomHashInfo? {
    if (!exists() || !isFile) return null
    if (isArcadeZip || !hasZipMagicHeader()) {
        return inputStream().use { stream ->
            val (crc, totalBytes) = stream.computeCrc32AndSize()
            RomHashInfo(
                crc32 = crc,
                uncompressedBytes = totalBytes.takeIf { it > 0L },
            )
        }
    }

    return runCatching {
        ZipFile(this).use { zip ->
            var bestCrc: String? = null
            var bestSize = -1L
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || isIgnoredZipEntryName(entry.name)) {
                    continue
                }
                val matchesTarget = isMatchingTargetZipEntry(entry.name, targetEntryName)
                if (!matchesTarget && isNonRomZipEntry(entry.name)) {
                    continue
                }
                val (entryCrc, entryBytes) =
                    if (entry.crc >= 0L && entry.size >= 0L) {
                        entry.crc.toStringCRC32().uppercase() to entry.size
                    } else {
                        zip.getInputStream(entry).use { it.computeCrc32AndSize() }
                    }

                if (matchesTarget) {
                    bestCrc = entryCrc
                    bestSize = entryBytes
                    break
                }
                if (entryBytes > bestSize) {
                    bestSize = entryBytes
                    bestCrc = entryCrc
                }
            }
            RomHashInfo(
                crc32 = bestCrc ?: "",
                uncompressedBytes = bestSize.takeIf { it > 0L },
            )
        }
    }.getOrNull()
}

fun Context.calculateRomHashInfoForUri(
    uri: Uri,
    fileName: String,
    isArcadeZip: Boolean = false,
    isZipArchive: Boolean = false,
    targetEntryName: String? = null,
): RomHashInfo? {
    val looksSevenZip =
        fileName.endsWith(".7z", ignoreCase = true) ||
            uri.toString().endsWith(".7z", ignoreCase = true) ||
            hasSevenZipMagicHeader(uri)

    if (!isArcadeZip && looksSevenZip) {
        calculateSevenZipRomHashInfo(uri, targetEntryName)?.let { return it }
    }

    if (uri.scheme == null || uri.scheme.equals("file", ignoreCase = true)) {
        val directPath = uri.path ?: uri.toString().takeIf { it.startsWith("/") }
        val localFile = directPath?.let { File(it) }
        if (localFile != null && localFile.exists() && localFile.isFile) {
            if (!isArcadeZip && isZipArchive) {
                localFile.calculateZipRomHashInfo(
                    fileName = fileName,
                    isArcadeZip = false,
                    targetEntryName = targetEntryName,
                )?.let { return it }
            }
        }
    }
    return openUriInputStream(uri)?.use { stream ->
        stream.calculateRomHashInfo(
            fileName = fileName,
            isArcadeZip = isArcadeZip,
            isZipArchive = isZipArchive,
            targetEntryName = targetEntryName,
        )
    }
}

private fun Context.calculateSevenZipRomHashInfo(
    uri: Uri,
    targetEntryName: String?,
): RomHashInfo? {
    val backend = SevenZipEngine.backend ?: return null
    val entries = runCatching { backend.listEntriesForUri(this, uri) }.getOrNull() ?: return null
    var bestEntry: ArchiveDirectoryEntry? = null
    for (entry in entries) {
        if (entry.isDirectory || isIgnoredZipEntryName(entry.name)) {
            continue
        }
        val matchesTarget = isMatchingTargetZipEntry(entry.name, targetEntryName)
        if (!matchesTarget && isNonRomZipEntry(entry.name)) {
            continue
        }
        if (matchesTarget) {
            bestEntry = entry
            break
        }
        if (bestEntry == null || entry.size > bestEntry.size) {
            bestEntry = entry
        }
    }
    val selected = bestEntry ?: return null
    val entryCrc = selected.crc
    if (entryCrc != null && entryCrc >= 0L && selected.size > 0L) {
        return RomHashInfo(
            crc32 = entryCrc.toStringCRC32().uppercase(),
            uncompressedBytes = selected.size,
        )
    }
    val tempFile = File.createTempFile("sz_hash_", ".rom", cacheDir)
    return try {
        val extracted = backend.extractEntryForUri(this, uri, selected.name, tempFile)
        if (!extracted || !tempFile.exists() || tempFile.length() == 0L) {
            null
        } else {
            val (crc, totalBytes) = tempFile.inputStream().use { it.computeCrc32AndSize() }
            RomHashInfo(
                crc32 = crc,
                uncompressedBytes = totalBytes.takeIf { it > 0L },
            )
        }
    } finally {
        runCatching { tempFile.delete() }
    }
}

fun InputStream.calculateRomHashInfo(
    @Suppress("UNUSED_PARAMETER") fileName: String,
    isArcadeZip: Boolean = false,
    @Suppress("UNUSED_PARAMETER") isZipArchive: Boolean = false,
    targetEntryName: String? = null,
): RomHashInfo {
    return this.use { rawStream ->
        val pushback = PushbackInputStream(rawStream, 4)
        val header = ByteArray(4)
        val headerLen = pushback.read(header)
        if (headerLen > 0) {
            pushback.unread(header, 0, headerLen)
        }
        val hasZipMagic = headerLen == 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()

        if (isArcadeZip || !hasZipMagic) {
            val (crc, totalBytes) = pushback.computeCrc32AndSize()
            return RomHashInfo(
                crc32 = crc,
                uncompressedBytes = totalBytes.takeIf { it > 0L },
            )
        }

        var bestCrc: String? = null
        var bestSize = -1L

        ZipInputStream(pushback).use { zipStream ->
            var entry = zipStream.nextEntry
            while (entry != null) {
                val entryName = entry.name
                val isMeta = entry.isDirectory || isIgnoredZipEntryName(entryName)

                if (!isMeta) {
                    val matchesTarget = isMatchingTargetZipEntry(entryName, targetEntryName)
                    val isNonRom = !matchesTarget && isNonRomZipEntry(entryName)

                    if (!isNonRom) {
                        val (entryCrc, entryBytes) = zipStream.computeCrc32AndSize()

                        if (matchesTarget) {
                            bestCrc = entryCrc
                            bestSize = entryBytes
                            break
                        }

                        if (entryBytes > bestSize) {
                            bestSize = entryBytes
                            bestCrc = entryCrc
                        }
                    }
                }
                zipStream.closeEntry()
                entry = zipStream.nextEntry
            }
        }
        RomHashInfo(
            crc32 = bestCrc ?: "",
            uncompressedBytes = bestSize.takeIf { it > 0L },
        )
    }
}

fun File.calculateMd5(): String {
    val bytes =
        MessageDigest
            .getInstance("MD5")
            .digest(this.readBytes())
    return bytes.toHexString()
}

fun InputStream.toBufferedZipInputStream(): ZipInputStream =
    ZipInputStream(this.buffered(ZIP_INPUT_BUFFER_SIZE))

private fun InputStream.copyBufferedTo(destFile: File) {
    destFile.outputStream().buffered(FILE_IO_BUFFER_SIZE).use { output ->
        this.copyTo(output, FILE_IO_BUFFER_SIZE)
    }
}

fun InputStream.writeToFile(file: File) {
    this.use { inputStream ->
        inputStream.copyBufferedTo(file)
    }
}

private val ZIP_MIME_TYPES =
    setOf(
        "application/zip",
        "application/x-zip-compressed",
        "application/x-zip",
    )

private fun ZipEntry.isTargetGameEntry(targetEntryName: String): Boolean =
    !isDirectory && !isIgnoredZipEntryName(name) && isMatchingTargetZipEntry(name, targetEntryName)

fun ZipInputStream.moveToGameEntry(entryName: String) {
    while (true) {
        val entry =
            nextEntry
                ?: throw FileNotFoundException("Entry '$entryName' not found in zip archive")
        if (entry.isTargetGameEntry(entryName)) {
            break
        }
    }
}

fun ZipInputStream.extractEntryToFile(
    entryName: String,
    gameFile: File,
) {
    this.use { inputStream ->
        inputStream.moveToGameEntry(entryName)
        gameFile.parentFile?.mkdirs()
        try {
            inputStream.writeToFile(gameFile)
        } catch (t: Throwable) {
            gameFile.delete()
            throw t
        }
    }
}

fun ZipFile.extractEntryToFile(
    entryName: String,
    gameFile: File,
): Boolean {
    val entry =
        getEntry(entryName) ?: run {
            val all = entries()
            var match: ZipEntry? = null
            while (all.hasMoreElements()) {
                val candidate = all.nextElement()
                if (candidate.isTargetGameEntry(entryName)) {
                    match = candidate
                    break
                }
            }
            match
        } ?: return false

    gameFile.parentFile?.mkdirs()
    try {
        getInputStream(entry).writeToFile(gameFile)
    } catch (t: Throwable) {
        gameFile.delete()
        throw t
    }
    return true
}

private fun writeZipEntryToDirectory(
    entryName: String,
    destDir: File,
    canonicalDestPrefix: String,
    stream: InputStream,
) {
    val outFile = File(destDir, entryName)
    if (!outFile.canonicalPath.startsWith(canonicalDestPrefix)) {
        throw SecurityException("Blocked unsafe zip entry path: $entryName")
    }
    outFile.parentFile?.mkdirs()
    stream.copyBufferedTo(outFile)
}

fun ZipFile.extractAllEntries(
    destDir: File,
    shouldSkip: (String) -> Boolean = { false },
) {
    destDir.mkdirs()
    val canonicalDestPrefix = destDir.canonicalPath + File.separator
    val entries = entries()
    while (entries.hasMoreElements()) {
        val entry = entries.nextElement()
        if (!entry.isDirectory && !shouldSkip(entry.name)) {
            getInputStream(entry).use { entryStream ->
                writeZipEntryToDirectory(entry.name, destDir, canonicalDestPrefix, entryStream)
            }
        }
    }
}

data class ZipDirectoryEntry(
    val name: String,
    val size: Long,
    val compressedSize: Long,
    val crc: Long,
    val method: Int,
    val year: Int,
    val headerOffset: Long,
)

fun readZipDirectory(pfd: ParcelFileDescriptor): List<ZipDirectoryEntry>? {
    return runCatching {
        pfd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { fis ->
                readZipDirectory(fis.channel)
            }
        }
    }.getOrNull()
}

private fun readFullyAt(
    channel: FileChannel,
    offset: Long,
    size: Int,
): ByteBuffer? {
    if (offset < 0L || size <= 0) return null
    val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
    var pos = offset
    while (buffer.hasRemaining()) {
        val read = channel.read(buffer, pos)
        if (read <= 0) return null
        pos += read
    }
    buffer.flip()
    return buffer
}

private fun findEocdIndex(
    tail: ByteBuffer,
    tailSize: Int,
): Int {
    var fallback = -1
    var index = tailSize - 22
    while (index >= 0) {
        if (tail.getInt(index) == 0x06054b50) {
            val diskNum = tail.getShort(index + 4).toInt() and 0xFFFF
            val cdStartDisk = tail.getShort(index + 6).toInt() and 0xFFFF
            val commentLen = tail.getShort(index + 20).toInt() and 0xFFFF
            val isSingleDiskOrZip64 =
                (diskNum == 0 || diskNum == 0xFFFF) &&
                    (cdStartDisk == 0 || cdStartDisk == 0xFFFF)
            if (isSingleDiskOrZip64 && index + 22 + commentLen == tailSize) {
                return index
            }
            if (isSingleDiskOrZip64 && fallback < 0 && index + 22 + commentLen <= tailSize) {
                fallback = index
            }
        }
        index--
    }
    return fallback
}

private fun readZip64DirectoryBounds(
    channel: FileChannel,
    eocdFilePos: Long,
    classicTotalEntries: Long,
    classicCdSize: Long,
    classicCdOffset: Long,
): Triple<Long, Long, Long>? {
    val locatorOffset = eocdFilePos - 20L
    val locator = readFullyAt(channel, locatorOffset, 20) ?: return null
    if (locator.getInt(0) != 0x07064b50) return null
    val locatorDisk = locator.getInt(4)
    val totalDisks = locator.getInt(16)
    if (locatorDisk != 0 || totalDisks > 1) return null

    val zip64EocdOffset = locator.getLong(8)
    if (zip64EocdOffset < 0L || locatorOffset < 56L || zip64EocdOffset > locatorOffset - 56L) return null

    val zip64Eocd = readFullyAt(channel, zip64EocdOffset, 56) ?: return null
    if (zip64Eocd.getInt(0) != 0x06064b50) return null
    if (zip64Eocd.getInt(16) != 0 || zip64Eocd.getInt(20) != 0) return null

    val totalEntries64 = zip64Eocd.getLong(32)
    val cdSize64 = zip64Eocd.getLong(40)
    val cdOffset64 = zip64Eocd.getLong(48)

    return Triple(
        if (classicTotalEntries == 0xFFFFL) totalEntries64 else classicTotalEntries,
        if (classicCdSize == 0xFFFFFFFFL) cdSize64 else classicCdSize,
        if (classicCdOffset == 0xFFFFFFFFL) cdOffset64 else classicCdOffset,
    )
}

private fun applyZip64EntrySizes(
    cd: ByteBuffer,
    extraStart: Int,
    extraLen: Int,
    initialSize: Long,
    initialCompressedSize: Long,
): Pair<Long, Long> {
    var size = initialSize
    var compressedSize = initialCompressedSize
    val extraEnd = minOf(extraStart + extraLen, cd.limit())
    var pos = extraStart
    while (pos + 4 <= extraEnd) {
        val tag = cd.getShort(pos).toInt() and 0xFFFF
        val blockSize = cd.getShort(pos + 2).toInt() and 0xFFFF
        val dataStart = pos + 4
        val dataEnd = dataStart + blockSize
        if (dataEnd > extraEnd) break
        if (tag == 0x0001) {
            var fieldPos = dataStart
            if (size == 0xFFFFFFFFL && fieldPos + 8 <= dataEnd) {
                val size64 = cd.getLong(fieldPos)
                if (size64 >= 0L) {
                    size = size64
                }
                fieldPos += 8
            }
            if (compressedSize == 0xFFFFFFFFL && fieldPos + 8 <= dataEnd) {
                val compressed64 = cd.getLong(fieldPos)
                if (compressed64 >= 0L) {
                    compressedSize = compressed64
                }
            }
            break
        }
        pos = dataEnd
    }
    return size to compressedSize
}

fun readZipDirectory(channel: FileChannel): List<ZipDirectoryEntry>? {
    val fileSize = channel.size()
    if (fileSize < 22L) return null

    val tailSize = minOf(fileSize, 65_557L).toInt()
    val tailStart = fileSize - tailSize
    val tail = readFullyAt(channel, tailStart, tailSize) ?: return null

    val eocdIndex = findEocdIndex(tail, tailSize)
    if (eocdIndex < 0) return null

    var totalEntries = (tail.getShort(eocdIndex + 10).toInt() and 0xFFFF).toLong()
    var cdSize = tail.getInt(eocdIndex + 12).toLong() and 0xFFFFFFFFL
    var cdOffset = tail.getInt(eocdIndex + 16).toLong() and 0xFFFFFFFFL

    if (totalEntries == 0xFFFFL || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) {
        val bounds =
            readZip64DirectoryBounds(
                channel = channel,
                eocdFilePos = tailStart + eocdIndex.toLong(),
                classicTotalEntries = totalEntries,
                classicCdSize = cdSize,
                classicCdOffset = cdOffset,
            ) ?: return null
        totalEntries = bounds.first
        cdSize = bounds.second
        cdOffset = bounds.third
    }

    if (totalEntries < 0L || totalEntries > Int.MAX_VALUE.toLong()) return null
    if (cdOffset < 0L || cdSize < 0L || cdSize > 32L * 1024L * 1024L || cdOffset > fileSize - cdSize) {
        return null
    }
    if (cdSize == 0L) return emptyList()

    val cd = readFullyAt(channel, cdOffset, cdSize.toInt()) ?: return null

    val expectedEntries = totalEntries.toInt()
    val entries = ArrayList<ZipDirectoryEntry>(minOf(expectedEntries, 4096))
    while (cd.remaining() >= 46 && entries.size < expectedEntries) {
        val headerStart = cd.position()
        if (cd.getInt() != 0x02014b50) break

        val flags = cd.getShort(headerStart + 8).toInt() and 0xFFFF
        val method = cd.getShort(headerStart + 10).toInt() and 0xFFFF
        val year = 1980 + ((cd.getShort(headerStart + 14).toInt() and 0xFFFF) shr 9)
        val headerOffset = cd.getInt(headerStart + 42).toLong() and 0xFFFFFFFFL
        val crc = cd.getInt(headerStart + 16).toLong() and 0xFFFFFFFFL
        val rawCompressedSize = cd.getInt(headerStart + 20).toLong() and 0xFFFFFFFFL
        val rawSize = cd.getInt(headerStart + 24).toLong() and 0xFFFFFFFFL
        val nameLen = cd.getShort(headerStart + 28).toInt() and 0xFFFF
        val extraLen = cd.getShort(headerStart + 30).toInt() and 0xFFFF
        val commentLen = cd.getShort(headerStart + 32).toInt() and 0xFFFF

        val nextPos = headerStart + 46 + nameLen + extraLen + commentLen
        if (nextPos > cd.limit()) break

        val (size, compressedSize) =
            if ((rawSize == 0xFFFFFFFFL || rawCompressedSize == 0xFFFFFFFFL) && extraLen > 0) {
                applyZip64EntrySizes(
                    cd = cd,
                    extraStart = headerStart + 46 + nameLen,
                    extraLen = extraLen,
                    initialSize = rawSize,
                    initialCompressedSize = rawCompressedSize,
                )
            } else {
                rawSize to rawCompressedSize
            }

        val nameBytes = ByteArray(nameLen)
        cd.position(headerStart + 46)
        cd.get(nameBytes)
        val charset = if ((flags and 0x0800) != 0) Charsets.UTF_8 else Charsets.ISO_8859_1
        entries.add(ZipDirectoryEntry(String(nameBytes, charset), size, compressedSize, crc, method, year, headerOffset))
        cd.position(nextPos)
    }

    return entries
}

fun ZipInputStream.extractAllEntries(
    destDir: File,
    shouldSkip: (String) -> Boolean = { false },
) {
    destDir.mkdirs()
    val canonicalDestPrefix = destDir.canonicalPath + File.separator
    this.use { inputStream ->
        var entry = inputStream.nextEntry
        while (entry != null) {
            if (!entry.isDirectory && !shouldSkip(entry.name)) {
                writeZipEntryToDirectory(entry.name, destDir, canonicalDestPrefix, inputStream)
            }
            inputStream.closeEntry()
            entry = inputStream.nextEntry
        }
    }
}

fun File.isZipped() = extension.equals("zip", ignoreCase = true)

fun DocumentFile.isZipped() =
    type?.lowercase() in ZIP_MIME_TYPES ||
        name?.endsWith(".zip", ignoreCase = true) == true

private fun InputStream.uncompressedInputStream(): InputStream {
    val pb = PushbackInputStream(this, 2)
    val signature = ByteArray(2)
    val len = pb.read(signature)
    pb.unread(signature, 0, len)
    return if (signature[0] == 0x1f.toByte() && signature[1] == 0x8b.toByte()) {
        GZIPInputStream(pb, GZIP_INPUT_STREAM_BUFFER_SIZE)
    } else {
        pb
    }
}

private fun FileInputStream.expectedUncompressedSize(): Int {
    val fileSize = channel.size()
    val isGzip = readFullyAt(channel, 0L, 2)?.getShort(0) == GZIPInputStream.GZIP_MAGIC.toShort()
    val uncompressedSize =
        if (isGzip) {
            readFullyAt(channel, fileSize - 4L, 4)?.getInt(0)?.toLong()?.and(0xFFFFFFFFL) ?: 0L
        } else {
            fileSize
        }
    return uncompressedSize.takeIf { it <= MAX_BYTE_ARRAY_SIZE }?.toInt() ?: 0
}

private fun readBytesUncompressedStream(
    inputStream: InputStream,
    expectedSize: Int,
): ByteArray =
    inputStream.use { input ->
        val bytes = ByteArray(expectedSize)
        var count = 0
        while (count < expectedSize) {
            val read = input.read(bytes, count, expectedSize - count)
            if (read == -1) return bytes.copyOf(count)
            count += read
        }
        val extraByte = input.read()
        if (extraByte == -1) return bytes

        val os = ByteArrayOutputStream()
        os.write(bytes)
        os.write(extraByte)
        input.copyTo(os, GZIP_INPUT_STREAM_BUFFER_SIZE)
        return os.toByteArray()
    }

fun File.writeBytesAtomic(data: ByteArray) {
    val atomicFile = AtomicFile(this)
    val outputStream = atomicFile.startWrite()
    try {
        outputStream.use { it.write(data) }
        atomicFile.finishWrite(outputStream)
    } catch (e: Throwable) {
        atomicFile.failWrite(outputStream)
        throw e
    }
}

fun File.readTextAtomic(): String {
    val atomicFile = AtomicFile(this)
    return atomicFile.openRead().bufferedReader().use { it.readText() }
}

fun File.writeTextAtomic(text: String) {
    val atomicFile = AtomicFile(this)
    val outputStream = atomicFile.startWrite()
    try {
        outputStream.writer().use { it.write(text) }
        atomicFile.finishWrite(outputStream)
    } catch (e: Throwable) {
        atomicFile.failWrite(outputStream)
        throw e
    }
}

fun File.writeBytesCompressedAtomic(array: ByteArray) {
    val atomicFile = AtomicFile(this)
    val outputStream = atomicFile.startWrite()
    try {
        ByteArrayInputStream(array).use { input ->
            GZIPOutputStream(outputStream).use { usedOutput ->
                input.copyTo(usedOutput)
            }
        }
        atomicFile.finishWrite(outputStream)
    } catch (e: Throwable) {
        atomicFile.failWrite(outputStream)
        throw e
    }
}

fun File.readBytesUncompressedAtomic(): ByteArray {
    val atomicFile = AtomicFile(this)
    return atomicFile.openRead().use { input ->
        val expectedSize = input.expectedUncompressedSize()
        readBytesUncompressedStream(input.uncompressedInputStream(), expectedSize)
    }
}
