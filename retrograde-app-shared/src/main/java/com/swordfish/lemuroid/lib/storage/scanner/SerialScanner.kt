package com.swordfish.lemuroid.lib.storage.scanner

import com.swordfish.lemuroid.common.files.FileUtils
import com.swordfish.lemuroid.common.kotlin.indexOf
import com.swordfish.lemuroid.common.kotlin.kiloBytes
import com.swordfish.lemuroid.common.kotlin.megaBytes
import com.swordfish.lemuroid.common.kotlin.startsWithAny
import com.swordfish.lemuroid.lib.library.SystemID
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.Inflater
import kotlin.math.ceil
import kotlin.math.roundToInt

object SerialScanner {
    private val READ_BUFFER_SIZE = 64.kiloBytes()

    data class DiskInfo(val serial: String?, val systemID: SystemID?)

    @ExperimentalUnsignedTypes
    private val MAGIC_NUMBERS =
        listOf(
            MagicNumber(
                0x0010,
                ubyteArrayOf(
                    0x53U,
                    0x45U,
                    0x47U,
                    0x41U,
                    0x44U,
                    0x49U,
                    0x53U,
                    0x43U,
                    0x53U,
                    0x59U,
                    0x53U,
                    0x54U,
                    0x45U,
                    0x4dU,
                ).toByteArray(),
                SystemID.SEGACD,
            ),
            MagicNumber(
                0x8008,
                ubyteArrayOf(
                    0x50U,
                    0x4cU,
                    0x41U,
                    0x59U,
                    0x53U,
                    0x54U,
                    0x41U,
                    0x54U,
                    0x49U,
                    0x4fU,
                    0x4eU,
                ).toByteArray(),
                SystemID.PSX,
            ),
            MagicNumber(
                0x9320,
                ubyteArrayOf(
                    0x50U,
                    0x4cU,
                    0x41U,
                    0x59U,
                    0x53U,
                    0x54U,
                    0x41U,
                    0x54U,
                    0x49U,
                    0x4fU,
                    0x4eU,
                ).toByteArray(),
                SystemID.PSX,
            ),
            MagicNumber(
                0x8008,
                ubyteArrayOf(0x50U, 0x53U, 0x50U, 0x20U, 0x47U, 0x41U, 0x4dU, 0x45U).toByteArray(),
                SystemID.PSP,
            ),
        )

    private val SEGA_CD_REGEX = Regex("([A-Z]+)?-?([0-9]+) ?-?([0-9]*)")

    private val PS_SERIAL_REGEX = Regex("^([A-Z]+)-?([0-9]+)")
    private val PS_SERIAL_REGEX2 = Regex("^([A-Z]+)_?([0-9]{3})\\.([0-9]{2})")

    private const val PS_SERIAL_MAX_SIZE = 12
    private const val MAX_CDROM_VOLUME_BLOCKS = 450_000L
    private const val PS2_BOOT_MARKER_TEXT = "BOOT2"
    private val ISO9660_MAGIC = "CD001".toByteArray(Charsets.US_ASCII)
    private val PS2_BOOT_MARKER = PS2_BOOT_MARKER_TEXT.toByteArray(Charsets.US_ASCII)
    private val CISO_MAGIC = "CISO".toByteArray(Charsets.US_ASCII)
    private val NCSD_MAGIC = "NCSD".toByteArray(Charsets.US_ASCII)
    private val NCCH_MAGIC = "NCCH".toByteArray(Charsets.US_ASCII)
    private val UDF_DESCRIPTOR_SECTOR_OFFSETS = listOf(0x8800, 0x9000, 0x9800, 0xA000, 0xA800)
    private val UDF_DESCRIPTOR_IDS =
        listOf("BEA01", "NSR02", "NSR03", "TEA01").map { it.toByteArray(Charsets.US_ASCII) }

    private val PSX_BASE_SERIALS =
        listOf(
            "CPCS",
            "SCES",
            "SIPS",
            "SLKA",
            "SLPS",
            "SLUS",
            "ESPM",
            "SLED",
            "SCPS",
            "SCAJ",
            "PAPX",
            "SLES",
            "HPS",
            "LSP",
            "SLPM",
            "SCUS",
            "SCED",
        )

    private val PSP_BASE_SERIALS =
        listOf(
            "ULES",
            "ULUS",
            "ULJS",
            "ULEM",
            "ULUM",
            "ULJM",
            "ULKS",
            "ULAS",
            "UCES",
            "UCUS",
            "UCJS",
            "UCAS",
            "NPEH",
            "NPUH",
            "NPJH",
            "NPEG",
            "NPEX",
            "NPUG",
            "NPJG",
            "NPJJ",
            "NPHG",
            "NPEZ",
            "NPUZ",
            "NPJZ",
            "NPUF",
            "NPUZ",
            "NPUG",
            "NPUX",
        )

    fun extractInfo(
        fileName: String,
        inputStream: InputStream,
    ): DiskInfo {
        Timber.d("Extracting disk info for $fileName")
        inputStream.buffered(READ_BUFFER_SIZE).use {
            return when (FileUtils.extractExtension(fileName)) {
                "pbp" -> extractInfoForPBP(it)
                "iso", "bin" -> standardExtractInfo(it)
                "cso" -> extractInfoForCSO(it)
                "3ds", "cci", "cxi", "app" -> extractInfoFor3DS(it)
                else -> DiskInfo(null, null)
            }
        }
    }

    private fun standardExtractInfo(openedStream: InputStream): DiskInfo {
        openedStream.mark(READ_BUFFER_SIZE)
        val header = readByteArray(openedStream, ByteArray(READ_BUFFER_SIZE))

        val detectedSystem =
            MAGIC_NUMBERS
                .firstOrNull {
                    header.matchesMagicAt(it.offset, it.numbers)
                }
                ?.systemID

        Timber.d("SystemID detected via magic numbers: $detectedSystem")

        openedStream.reset()

        return when (detectedSystem) {
            SystemID.SEGACD ->
                runCatching { extractInfoForSegaCD(openedStream) }
                    .getOrDefault(DiskInfo(null, SystemID.SEGACD))

            SystemID.PSX ->
                if (isPS2DiscImage(header)) {
                    Timber.d("Ignoring PS2 disc image matched by PLAYSTATION header")
                    DiskInfo(null, null)
                } else {
                    runCatching { extractInfoForPSX(openedStream) }
                        .getOrDefault(DiskInfo(null, SystemID.PSX))
                }

            SystemID.PSP ->
                runCatching { extractInfoForPSP(openedStream) }
                    .getOrDefault(DiskInfo(null, SystemID.PSP))

            else -> DiskInfo(null, null)
        }
    }

    private fun isPS2DiscImage(header: ByteArray): Boolean {
        if (header.size >= 0x8054 &&
            header.copyOfRange(0x8001, 0x8006).contentEquals(ISO9660_MAGIC)
        ) {
            val volumeBlocks =
                (header[0x8050].toLong() and 0xFFL) or
                    ((header[0x8051].toLong() and 0xFFL) shl 8) or
                    ((header[0x8052].toLong() and 0xFFL) shl 16) or
                    ((header[0x8053].toLong() and 0xFFL) shl 24)
            if (volumeBlocks > MAX_CDROM_VOLUME_BLOCKS) {
                return true
            }
        }

        for (sectorOffset in UDF_DESCRIPTOR_SECTOR_OFFSETS) {
            if (header.size >= sectorOffset + 6) {
                val id = header.copyOfRange(sectorOffset + 1, sectorOffset + 6)
                if (UDF_DESCRIPTOR_IDS.any { id.contentEquals(it) }) {
                    return true
                }
            }
        }

        return header.indexOf(PS2_BOOT_MARKER) >= 0
    }

    private fun extractInfoFor3DS(openedStream: InputStream): DiskInfo {
        Timber.d("Parsing 3DS game")
        val header = readByteArray(openedStream, ByteArray(0x2000))
        val serialOffset =
            when {
                header.matchesMagicAt(0x1100, NCCH_MAGIC) || header.matchesMagicAt(0x100, NCSD_MAGIC) -> 0x1150
                header.matchesMagicAt(0x100, NCCH_MAGIC) -> 0x150
                else -> return DiskInfo(null, null)
            }
        if (header.size < serialOffset + 10) {
            return DiskInfo(null, SystemID.NINTENDO_3DS)
        }
        val rawSerial =
            String(header.copyOfRange(serialOffset, serialOffset + 10), Charsets.US_ASCII)
                .trim('\u0000', ' ')
                .takeIf { it.isNotEmpty() }

        Timber.d("Found 3DS serial: $rawSerial")
        return DiskInfo(rawSerial, SystemID.NINTENDO_3DS)
    }

    private fun extractInfoForCSO(openedStream: InputStream): DiskInfo {
        return runCatching {
            val header = readByteArray(openedStream, ByteArray(24))
            if (header.size < 24 || !header.matchesMagicAt(0, CISO_MAGIC)) {
                return@runCatching DiskInfo(null, null)
            }

            val headerSize = readUInt32LE(header, 4).toInt()
            val totalBytes = readUInt64LE(header, 8)
            val blockSize = readUInt32LE(header, 16).toInt()
            val version = header[20].toInt() and 0xFF
            val align = header[21].toInt() and 0xFF

            if (blockSize !in 512..65536 || totalBytes <= 0L || version > 1) {
                return@runCatching DiskInfo(null, SystemID.PSP)
            }

            val totalBlocksLong = totalBytes / blockSize
            if (totalBlocksLong <= 0L || totalBlocksLong > 4_000_000L) {
                return@runCatching DiskInfo(null, SystemID.PSP)
            }
            val totalBlocks = totalBlocksLong.toInt()
            val blocksNeeded = minOf(totalBlocks, (READ_BUFFER_SIZE + blockSize - 1) / blockSize)

            val effectiveHeaderSize = maxOf(headerSize, 24)
            if (effectiveHeaderSize > 4096) {
                return@runCatching DiskInfo(null, SystemID.PSP)
            }

            val extraHeaderBytes = effectiveHeaderSize - 24
            if (extraHeaderBytes > 0 && !skipFully(openedStream, extraHeaderBytes.toLong())) {
                return@runCatching DiskInfo(null, SystemID.PSP)
            }

            val indexBytes = readByteArray(openedStream, ByteArray((blocksNeeded + 1) * 4))
            if (indexBytes.size < (blocksNeeded + 1) * 4) {
                return@runCatching DiskInfo(null, SystemID.PSP)
            }

            val remainingIndexEntries = (totalBlocks - blocksNeeded) * 4L
            if (remainingIndexEntries > 0 && !skipFully(openedStream, remainingIndexEntries)) {
                return@runCatching DiskInfo(null, SystemID.PSP)
            }

            var currentOffset = effectiveHeaderSize.toLong() + (totalBlocks + 1L) * 4L
            val decompressed = ByteArrayOutputStream(blocksNeeded * blockSize)
            val inflateBuffer = ByteArray(blockSize)

            for (i in 0 until blocksNeeded) {
                val entry = readUInt32LE(indexBytes, i * 4)
                val nextEntry = readUInt32LE(indexBytes, (i + 1) * 4)
                val isUncompressed = (entry and 0x80000000L) != 0L
                val blockStart = (entry and 0x7FFFFFFFL) shl align
                val blockEnd = (nextEntry and 0x7FFFFFFFL) shl align
                val blockLenLong = blockEnd - blockStart
                if (blockLenLong <= 0L || blockLenLong > blockSize * 2L || blockStart < currentOffset) {
                    break
                }
                val blockLen = blockLenLong.toInt()
                if (blockStart > currentOffset) {
                    if (!skipFully(openedStream, blockStart - currentOffset)) break
                    currentOffset = blockStart
                }
                val rawBlock = readByteArray(openedStream, ByteArray(blockLen))
                if (rawBlock.size != blockLen) break
                currentOffset += rawBlock.size

                if (isUncompressed) {
                    decompressed.write(rawBlock, 0, minOf(rawBlock.size, blockSize))
                } else {
                    val inflater = Inflater(true)
                    try {
                        inflater.setInput(rawBlock)
                        val inflated = inflater.inflate(inflateBuffer)
                        if (inflated > 0) {
                            decompressed.write(inflateBuffer, 0, inflated)
                        }
                    } finally {
                        inflater.end()
                    }
                }
            }

            val decompressedBytes = decompressed.toByteArray()
            if (decompressedBytes.size >= 0x8010) {
                if (isPS2DiscImage(decompressedBytes)) {
                    Timber.d("Ignoring PS2 CSO image matched by PS2 header")
                    DiskInfo(null, null)
                } else {
                    val info = standardExtractInfo(ByteArrayInputStream(decompressedBytes))
                    DiskInfo(info.serial, info.systemID ?: SystemID.PSP)
                }
            } else {
                DiskInfo(null, SystemID.PSP)
            }
        }.getOrDefault(DiskInfo(null, SystemID.PSP))
    }

    private fun ByteArray.matchesMagicAt(
        offset: Int,
        magic: ByteArray,
    ): Boolean {
        if (offset < 0 || size < offset + magic.size) return false
        for (i in magic.indices) {
            if (this[offset + i] != magic[i]) return false
        }
        return true
    }

    private fun readUInt32LE(
        bytes: ByteArray,
        offset: Int,
    ): Long {
        return (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
    }

    private fun readUInt64LE(
        bytes: ByteArray,
        offset: Int,
    ): Long {
        return readUInt32LE(bytes, offset) or (readUInt32LE(bytes, offset + 4) shl 32)
    }

    private fun extractInfoForSegaCD(openedStream: InputStream): DiskInfo {
        Timber.d("Parsing SegaCD game")
        openedStream.mark(20000)
        if (!skipFully(openedStream, 0x193)) return DiskInfo(null, SystemID.SEGACD)

        val rawSerial = String(readByteArray(openedStream, ByteArray(16)), Charsets.US_ASCII)

        Timber.d("Detected SegaCD raw serial read: $rawSerial")

        openedStream.reset()
        if (!skipFully(openedStream, 0x200)) return DiskInfo(null, SystemID.SEGACD)

        val regionID = String(readByteArray(openedStream, ByteArray(1)), Charsets.US_ASCII)

        Timber.d("Detected SegaCD region: $regionID")

        val groups = SEGA_CD_REGEX.find(rawSerial)?.groupValues

        // The following rules come from here: https://github.com/libretro/RetroArch/pull/11719/files
        // and some guess work. They are by no means complete.
        val prefix = groups?.get(1)
        val num = groups?.get(2)
        var postfix = groups?.get(3)

        if (regionID == "E") {
            postfix = "50"
        }

        if (postfix == "00") {
            postfix = null
        }

        val finalSerial =
            sequenceOf(prefix, num, postfix)
                .filterNotNull()
                .filter { it.isNotBlank() }
                .joinToString("-") { it.trim() }

        Timber.i("SegaCD final serial: $finalSerial")
        return DiskInfo(finalSerial, SystemID.SEGACD)
    }

    private fun extractInfoForPSX(openedStream: InputStream): DiskInfo {
        val headerSize = 64.kiloBytes()

        var foundPS2Marker = false
        var detectedSerial: String? = null
        textSearch(
            PSX_BASE_SERIALS + listOf(PS2_BOOT_MARKER_TEXT),
            openedStream,
            PS_SERIAL_MAX_SIZE,
            headerSize,
        ).forEach { match ->
            if (match.startsWith(PS2_BOOT_MARKER_TEXT)) {
                foundPS2Marker = true
            } else if (detectedSerial == null) {
                detectedSerial = parsePSXSerial(match)
            }
        }

        if (foundPS2Marker) {
            return DiskInfo(null, null)
        }

        return DiskInfo(detectedSerial, SystemID.PSX)
    }

    private fun extractInfoForPSP(openedStream: InputStream): DiskInfo {
        val headerSize = 64.kiloBytes()

        return textSearch(PSP_BASE_SERIALS, openedStream, PS_SERIAL_MAX_SIZE, headerSize)
            .mapNotNull { serial -> parsePSXSerial(serial) }
            .mapNotNull { serial -> DiskInfo(serial, SystemID.PSP) }
            .firstOrNull() ?: DiskInfo(null, SystemID.PSP)
    }

    private fun extractInfoForPBP(openedStream: InputStream): DiskInfo {
        val headerSize = 2.megaBytes()

        val queries = (PSP_BASE_SERIALS + PSX_BASE_SERIALS)

        return textSearch(queries, openedStream, PS_SERIAL_MAX_SIZE, headerSize)
            .mapNotNull { serial -> parsePSXSerial(serial) }
            .mapNotNull { serial ->
                when {
                    serial.startsWithAny(PSX_BASE_SERIALS) -> DiskInfo(serial, SystemID.PSX)
                    serial.startsWithAny(PSP_BASE_SERIALS) -> DiskInfo(serial, SystemID.PSP)
                    else -> DiskInfo(serial, null)
                }
            }
            .firstOrNull() ?: DiskInfo(null, null)
    }

    private fun parsePSXSerial(serial: String): String? {
        return sequenceOf(
            PS_SERIAL_REGEX.find(serial)?.groupValues?.let { "${it[1]}-${it[2]}" },
            PS_SERIAL_REGEX2.find(serial)?.groupValues?.let { "${it[1]}-${it[2]}${it[3]}" },
        ).filter { it != null }
            .firstOrNull()
    }

    private fun textSearch(
        queries: List<String>,
        openedStream: InputStream,
        resultSize: Int,
        streamSize: Int,
        windowSize: Int = 8.kiloBytes(),
        skipSize: Int = windowSize - resultSize,
        charset: Charset = Charsets.US_ASCII,
    ): Sequence<String> {
        val byteQueries = queries.map { it.toByteArray(charset) }
        return movingWidnowSequence(openedStream, windowSize, (skipSize).toLong())
            .take(ceil(streamSize.toDouble() / skipSize.toDouble()).roundToInt())
            .flatMap { serial ->
                byteQueries.asSequence()
                    .map { serial.indexOf(it) }
                    .filter { it >= 0 }
                    .map { serial to it }
            }
            .map { (bytes, index) ->
                val serialBytes = bytes.copyOfRange(index, index + resultSize)
                String(serialBytes, charset)
            }
            .filterNotNull()
    }

    private fun movingWidnowSequence(
        inputStream: InputStream,
        windowSize: Int,
        windowSkip: Long,
    ) = sequence {
        val buffer = ByteArray(windowSize)
        do {
            inputStream.mark(windowSize)
            val chunk = readByteArray(inputStream, buffer)
            if (chunk.isEmpty()) break
            yield(chunk)
            inputStream.reset()
        } while (skipFully(inputStream, windowSkip))
    }

    private fun skipFully(
        inputStream: InputStream,
        bytesToSkip: Long,
    ): Boolean {
        if (bytesToSkip <= 0L) return true
        var remaining = bytesToSkip
        val scratch = ByteArray(minOf(remaining, 4096L).toInt())
        while (remaining > 0L) {
            val skipped = inputStream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
                continue
            }
            val toRead = minOf(remaining, scratch.size.toLong()).toInt()
            val read = inputStream.read(scratch, 0, toRead)
            if (read < 0) return false
            remaining -= read
        }
        return true
    }

    private fun readByteArray(
        inputStream: InputStream,
        byteArray: ByteArray,
    ): ByteArray {
        var totalRead = 0
        while (totalRead < byteArray.size) {
            val read = inputStream.read(byteArray, totalRead, byteArray.size - totalRead)
            if (read <= 0) break
            totalRead += read
        }
        return if (totalRead < byteArray.size) {
            byteArray.copyOf(totalRead)
        } else {
            byteArray
        }
    }
}
