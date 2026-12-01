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

private const val CRC32_BYTE_ARRAY_SIZE = 16 * 1024
private const val GZIP_INPUT_STREAM_BUFFER_SIZE = 8 * 1024
private const val FILE_IO_BUFFER_SIZE = 256 * 1024
private const val ZIP_INPUT_BUFFER_SIZE = 128 * 1024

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
        "ips", "ups", "bps", "xdelta", "cht", "sav", "srm", "state", "url", "cue"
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

private fun isIgnoredZipEntryName(name: String): Boolean {
    val fileName = name.substringAfterLast('/')
    return name.startsWith("__MACOSX/", ignoreCase = true) ||
        name.contains("/__MACOSX/", ignoreCase = true) ||
        fileName.startsWith("._")
}

private fun isMatchingTargetZipEntry(
    entryName: String,
    targetEntryName: String?,
): Boolean {
    if (targetEntryName == null) return false
    val entryFileName = entryName.substringAfterLast('/')
    return entryName == targetEntryName || entryFileName == targetEntryName
}

private fun isNonRomZipEntry(entryName: String): Boolean {
    val entryFileName = entryName.substringAfterLast('/')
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

fun ZipInputStream.extractEntryToFile(
    entryName: String,
    gameFile: File,
) {
    this.use { inputStream ->
        while (true) {
            val entry = inputStream.nextEntry
                ?: throw FileNotFoundException("Entry '$entryName' not found in zip archive")
            if (entry.name == entryName) break
        }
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
                if (!candidate.isDirectory && candidate.name.substringAfterLast('/') == entryName) {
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

private fun readZipDirectory(channel: FileChannel): List<ZipDirectoryEntry>? {
    val fileSize = channel.size()
    if (fileSize < 22L) return null

    val tailSize = minOf(fileSize, 65_557L).toInt()
    val tail = ByteBuffer.allocate(tailSize).order(ByteOrder.LITTLE_ENDIAN)
    var pos = fileSize - tailSize
    while (tail.hasRemaining()) {
        val read = channel.read(tail, pos)
        if (read <= 0) return null
        pos += read
    }

    var eocdIndex = tailSize - 22
    while (eocdIndex >= 0) {
        if (tail.getInt(eocdIndex) == 0x06054b50) break
        eocdIndex--
    }
    if (eocdIndex < 0) return null

    val totalEntries = tail.getShort(eocdIndex + 10).toInt() and 0xFFFF
    val cdSize = tail.getInt(eocdIndex + 12).toLong() and 0xFFFFFFFFL
    val cdOffset = tail.getInt(eocdIndex + 16).toLong() and 0xFFFFFFFFL

    if (totalEntries == 0xFFFF || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) return null
    if (cdSize > 16L * 1024L * 1024L || cdOffset + cdSize > fileSize) return null

    val cd = ByteBuffer.allocate(cdSize.toInt()).order(ByteOrder.LITTLE_ENDIAN)
    var cdPos = cdOffset
    while (cd.hasRemaining()) {
        val read = channel.read(cd, cdPos)
        if (read <= 0) return null
        cdPos += read
    }
    cd.flip()

    val entries = ArrayList<ZipDirectoryEntry>(totalEntries)
    while (cd.remaining() >= 46 && entries.size < totalEntries) {
        val headerStart = cd.position()
        if (cd.getInt() != 0x02014b50) break

        val flags = cd.getShort(headerStart + 8).toInt() and 0xFFFF
        val crc = cd.getInt(headerStart + 16).toLong() and 0xFFFFFFFFL
        val compressedSize = cd.getInt(headerStart + 20).toLong() and 0xFFFFFFFFL
        val size = cd.getInt(headerStart + 24).toLong() and 0xFFFFFFFFL
        val nameLen = cd.getShort(headerStart + 28).toInt() and 0xFFFF
        val extraLen = cd.getShort(headerStart + 30).toInt() and 0xFFFF
        val commentLen = cd.getShort(headerStart + 32).toInt() and 0xFFFF

        val nextPos = headerStart + 46 + nameLen + extraLen + commentLen
        if (nextPos > cd.limit()) break

        val nameBytes = ByteArray(nameLen)
        cd.position(headerStart + 46)
        cd.get(nameBytes)
        val charset = if ((flags and 0x0800) != 0) Charsets.UTF_8 else Charsets.ISO_8859_1
        entries.add(ZipDirectoryEntry(String(nameBytes, charset), size, compressedSize, crc))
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

private fun readBytesUncompressedStream(inputStream: InputStream): ByteArray =
    inputStream.use { input ->
        val b = ByteArray(GZIP_INPUT_STREAM_BUFFER_SIZE)
        val os = ByteArrayOutputStream()
        os.use { usedOutputStream ->
            var c: Int
            while (input.read(b).also { c = it } != -1) {
                usedOutputStream.write(b, 0, c)
            }
        }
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
        readBytesUncompressedStream(input.uncompressedInputStream())
    }
}
