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
import java.util.zip.InflaterInputStream
import kotlin.math.ceil
import kotlin.math.roundToInt

object SerialScanner {
    private val READ_BUFFER_SIZE = 64.kiloBytes()
    private val PLAYSTATION_HEAD_SIZE = 80.kiloBytes()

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
    private val PLAYSTATION_MAGIC = "PLAYSTATION".toByteArray(Charsets.US_ASCII)
    private val PLAYSTATION_MAGIC_OFFSETS = listOf(0x8008, 0x9318, 0x9320)
    private val PSP_MAGIC = "PSP GAME".toByteArray(Charsets.US_ASCII)
    private const val PSP_MAGIC_OFFSET = 0x8008
    private val PS3_MAGIC = "PlayStation3".toByteArray(Charsets.US_ASCII)
    private const val PS3_MAGIC_OFFSET = 0x800
    private val PS2_BOOT_MARKER = PS2_BOOT_MARKER_TEXT.toByteArray(Charsets.US_ASCII)
    private val CISO_MAGIC = "CISO".toByteArray(Charsets.US_ASCII)
    private val NCSD_MAGIC = "NCSD".toByteArray(Charsets.US_ASCII)
    private val NCCH_MAGIC = "NCCH".toByteArray(Charsets.US_ASCII)
    private val UDF_DESCRIPTOR_SECTOR_OFFSETS = listOf(0x8800, 0x9000, 0x9800, 0xA000, 0xA800)
    private val UDF_DESCRIPTOR_IDS =
        listOf("BEA01", "NSR02", "NSR03", "TEA01").map { it.toByteArray(Charsets.US_ASCII) }

    internal val NINTENDO_DISC_EXTENSIONS = setOf("iso", "gcm", "tgc", "wbfs", "rvz", "wia", "ciso", "gcz")
    internal val N3DS_EXTENSIONS = setOf("3ds", "cci", "cxi", "app")
    private const val NINTENDO_DISC_HEADER_SIZE = 0x20
    private const val NINTENDO_IMAGE_HEADER_SIZE = 0x80
    private const val NINTENDO_CISO_DISC_OFFSET = 0x8000L
    private const val WIA_DISC_TYPE_OFFSET = 0x48
    private const val WIA_DISC_HEADER_OFFSET = 0x58
    private const val GCZ_HEADER_SIZE = 0x20
    private const val GCZ_BLOCK_ENTRY_SIZE = 12L
    private val WBFS_SECTOR_SHIFT_RANGE = 9..16
    private val NINTENDO_GAME_CODE_REGEX = Regex("[A-Z0-9]{4}")
    private val NINTENDO_GAME_ID6_REGEX = Regex("[A-Z0-9]{6}")
    private const val N3DS_MAGIC_OFFSET = 0x100L
    private const val N3DS_NCSD_TITLE_ID_REL = 0x08
    private const val N3DS_NCSD_PART0_REL = 0x20
    private const val N3DS_NCCH_PROGRAM_ID_REL = 0x18
    private const val N3DS_MEDIA_UNIT_BYTES = 0x200L
    private val WII_DISC_MAGIC = byteArrayOf(0x5D, 0x1C, 0x9E.toByte(), 0xA3.toByte())
    private val GAMECUBE_DISC_MAGIC = byteArrayOf(0xC2.toByte(), 0x33, 0x9F.toByte(), 0x3D)
    private val WBFS_MAGIC = "WBFS".toByteArray(Charsets.US_ASCII)
    private val WIA_MAGIC = byteArrayOf(0x57, 0x49, 0x41, 0x01)
    private val RVZ_MAGIC = byteArrayOf(0x52, 0x56, 0x5A, 0x01)
    private val GCZ_MAGIC = byteArrayOf(0x01, 0xC0.toByte(), 0x0B, 0xB1.toByte())
    private val TGC_MAGIC = byteArrayOf(0xAE.toByte(), 0x0F, 0x38, 0xA2.toByte())
    private val WII_WAD_MAGICS =
        listOf(
            byteArrayOf(0x00, 0x20, 0x49, 0x73),
            byteArrayOf(0x00, 0x20, 0x69, 0x62),
        )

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
        val fileSource = FileDiscSource.from(inputStream)
        inputStream.buffered(READ_BUFFER_SIZE).use {
            return when (FileUtils.extractExtension(fileName)) {
                "pbp" -> extractInfoForPBP(it)
                "iso" -> extractInfoForNintendoDisc(it) ?: standardExtractInfo(it, fileSource)
                "bin" -> standardExtractInfo(it, fileSource)
                "img", "mdf" -> extractInfoForPS2Image(it, fileSource)
                "cso" -> extractInfoForCSO(it, fileSource)
                "zso" -> extractInfoForCompressedPS2(fileSource) ?: DiskInfo(null, null)
                "3ds", "cci", "cxi", "app" -> extractInfoFor3DS(it)
                "gcm", "tgc", "wbfs", "rvz", "wia", "ciso", "gcz" -> extractInfoForNintendoImage(it)
                "wad" -> extractInfoForWAD(it)
                else -> DiskInfo(null, null)
            }
        }
    }

    private fun standardExtractInfo(
        openedStream: InputStream,
        fileSource: DiscSource? = null,
    ): DiskInfo {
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

            SystemID.PSX -> {
                val head = readByteArray(openedStream, ByteArray(PLAYSTATION_HEAD_SIZE))
                val source = fileSource ?: StreamDiscSource(head, openedStream, head.size.toLong())
                extractInfoForPS2(header, source)
                    ?: if (isPS2DiscImage(header)) {
                        Timber.d("Ignoring unidentified disc image matched by PLAYSTATION header")
                        DiskInfo(null, null)
                    } else {
                        runCatching { extractInfoForPSX(ByteArrayInputStream(head)) }
                            .getOrDefault(DiskInfo(null, SystemID.PSX))
                    }
            }

            SystemID.PSP ->
                runCatching { extractInfoForPSP(openedStream) }
                    .getOrDefault(DiskInfo(null, SystemID.PSP))

            else ->
                extractInfoForPS2(header, fileSource ?: StreamDiscSource(header, openedStream, 0L))
                    ?: DiskInfo(null, null)
        }
    }

    internal fun extractPlayStationInfo(
        head: ByteArray,
        source: DiscSource,
    ): DiskInfo? {
        if (head.matchesMagicAt(PSP_MAGIC_OFFSET, PSP_MAGIC)) {
            return extractInfoForPSP(ByteArrayInputStream(head))
        }
        extractInfoForPS2(head, source)?.let { return it }
        if (!isPlayStationDisc(head) || isPS2DiscImage(head)) return null
        val serial = runCatching { PlayStationDisc.readBoot(source) }.getOrNull()?.serial
        return if (serial != null) {
            DiskInfo(serial, SystemID.PSX)
        } else {
            extractInfoForPSX(ByteArrayInputStream(head))
        }
    }

    internal fun extractSegaCDInfo(head: ByteArray): DiskInfo {
        return runCatching { extractInfoForSegaCD(ByteArrayInputStream(head)) }
            .getOrDefault(DiskInfo(null, SystemID.SEGACD))
    }

    private fun extractInfoForPS2Image(
        openedStream: InputStream,
        fileSource: DiscSource?,
    ): DiskInfo {
        val header = readByteArray(openedStream, ByteArray(READ_BUFFER_SIZE))
        val source = fileSource ?: StreamDiscSource(header, openedStream, header.size.toLong())
        return extractInfoForPS2(header, source) ?: DiskInfo(null, null)
    }

    private fun extractInfoForPS2(
        header: ByteArray,
        source: DiscSource,
    ): DiskInfo? {
        if (header.matchesMagicAt(PSP_MAGIC_OFFSET, PSP_MAGIC)) return null
        val boot = runCatching { PlayStationDisc.readBoot(source) }.getOrNull()
        val isPS2 =
            when (boot?.kind) {
                PlayStationDisc.Kind.PS2 -> true
                PlayStationDisc.Kind.PS1 -> false
                else ->
                    isPlayStationDisc(header) &&
                        isPS2DiscImage(header) &&
                        !header.matchesMagicAt(PS3_MAGIC_OFFSET, PS3_MAGIC)
            }
        if (!isPS2) return null
        Timber.d("Found PS2 serial: ${boot?.serial}")
        return DiskInfo(boot?.serial, SystemID.PS2)
    }

    private fun isPlayStationDisc(header: ByteArray): Boolean {
        return PLAYSTATION_MAGIC_OFFSETS.any { header.matchesMagicAt(it, PLAYSTATION_MAGIC) }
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

    private fun extractInfoForNintendoDisc(openedStream: InputStream): DiskInfo? {
        openedStream.mark(NINTENDO_DISC_HEADER_SIZE)
        val header = readByteArray(openedStream, ByteArray(NINTENDO_DISC_HEADER_SIZE))
        openedStream.reset()
        return parseNintendoDiscHeader(header, 0)
    }

    private fun extractInfoForNintendoImage(openedStream: InputStream): DiskInfo {
        Timber.d("Parsing GameCube/Wii image")
        openedStream.mark(NINTENDO_IMAGE_HEADER_SIZE)
        val header = readByteArray(openedStream, ByteArray(NINTENDO_IMAGE_HEADER_SIZE))
        openedStream.reset()
        if (header.size < NINTENDO_IMAGE_HEADER_SIZE) return DiskInfo(null, null)

        return when {
            header.matchesMagicAt(0, WBFS_MAGIC) -> extractInfoForWBFS(header, openedStream)
            header.matchesMagicAt(0, WIA_MAGIC) || header.matchesMagicAt(0, RVZ_MAGIC) -> extractInfoForWIA(header)
            header.matchesMagicAt(0, GCZ_MAGIC) -> extractInfoForGCZ(header, openedStream)
            header.matchesMagicAt(0, TGC_MAGIC) ->
                readNintendoDiscHeader(openedStream, readUInt32BE(header, 0x08))
                    ?: DiskInfo(null, SystemID.GAMECUBE)
            header.matchesMagicAt(0, CISO_MAGIC) ->
                readNintendoDiscHeader(openedStream, NINTENDO_CISO_DISC_OFFSET) ?: DiskInfo(null, null)
            else -> parseNintendoDiscHeader(header, 0) ?: DiskInfo(null, null)
        }
    }

    private fun extractInfoForWBFS(
        header: ByteArray,
        openedStream: InputStream,
    ): DiskInfo {
        val sectorShift = header[0x08].toInt() and 0xFF
        val info =
            if (sectorShift in WBFS_SECTOR_SHIFT_RANGE) {
                readNintendoDiscHeader(openedStream, 1L shl sectorShift)
            } else {
                null
            }
        return info ?: DiskInfo(null, SystemID.WII)
    }

    private fun extractInfoForWIA(header: ByteArray): DiskInfo {
        return parseNintendoDiscHeader(header, WIA_DISC_HEADER_OFFSET)
            ?: when (readUInt32BE(header, WIA_DISC_TYPE_OFFSET)) {
                1L -> DiskInfo(null, SystemID.GAMECUBE)
                2L -> DiskInfo(null, SystemID.WII)
                else -> DiskInfo(null, null)
            }
    }

    private fun extractInfoForGCZ(
        header: ByteArray,
        openedStream: InputStream,
    ): DiskInfo {
        val blockCount = readUInt32LE(header, 0x1C)
        val blockPointer = readUInt64LE(header, GCZ_HEADER_SIZE)
        val isUncompressed = blockPointer < 0L
        val blockOffset =
            GCZ_HEADER_SIZE + blockCount * GCZ_BLOCK_ENTRY_SIZE + (blockPointer and Long.MAX_VALUE)

        val inflater = Inflater()
        val info =
            try {
                runCatching {
                    when {
                        isUncompressed -> readNintendoDiscHeader(openedStream, blockOffset)
                        skipFully(openedStream, blockOffset) ->
                            readNintendoDiscHeader(InflaterInputStream(openedStream, inflater), 0L)
                        else -> null
                    }
                }.getOrNull()
            } finally {
                inflater.end()
            }

        return info
            ?: when (readUInt32LE(header, 0x04)) {
                0L -> DiskInfo(null, SystemID.GAMECUBE)
                1L -> DiskInfo(null, SystemID.WII)
                else -> DiskInfo(null, null)
            }
    }

    private fun extractInfoForWAD(openedStream: InputStream): DiskInfo {
        val header = readByteArray(openedStream, ByteArray(0x20))
        val isWiiPackage = WII_WAD_MAGICS.any { header.matchesMagicAt(0x02, it) }
        return DiskInfo(null, SystemID.WII.takeIf { isWiiPackage })
    }

    private fun readNintendoDiscHeader(
        openedStream: InputStream,
        discOffset: Long,
    ): DiskInfo? {
        return runCatching {
            if (skipFully(openedStream, discOffset)) {
                parseNintendoDiscHeader(readByteArray(openedStream, ByteArray(NINTENDO_DISC_HEADER_SIZE)), 0)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun parseNintendoDiscHeader(
        bytes: ByteArray,
        offset: Int,
    ): DiskInfo? {
        val systemID =
            when {
                bytes.matchesMagicAt(offset + 0x18, WII_DISC_MAGIC) -> SystemID.WII
                bytes.matchesMagicAt(offset + 0x1C, GAMECUBE_DISC_MAGIC) -> SystemID.GAMECUBE
                else -> return null
            }

        val gameCode = String(bytes, offset, 4, Charsets.US_ASCII)
        if (!NINTENDO_GAME_CODE_REGEX.matches(gameCode)) return DiskInfo(null, systemID)

        val discIndex = bytes[offset + 0x06].toInt() and 0xFF
        val serial = if (discIndex > 0) "$gameCode-$discIndex" else gameCode

        Timber.d("Found $systemID serial: $serial")
        return DiskInfo(serial, systemID)
    }

    fun extractNintendoGameId6(
        fileName: String,
        inputStream: InputStream,
    ): String? {
        val ext = FileUtils.extractExtension(fileName)
        if (ext !in NINTENDO_DISC_EXTENSIONS) return null
        return runCatching {
            inputStream.buffered(READ_BUFFER_SIZE).use { stream ->
                val discHeader = readNintendoHeaderBytes(ext, stream) ?: return@use null
                parseNintendoGameId6(discHeader, 0)
            }
        }.getOrNull()
    }

    private fun readNintendoHeaderBytes(
        ext: String,
        openedStream: InputStream,
    ): ByteArray? {
        if (ext == "iso") {
            return readByteArray(openedStream, ByteArray(NINTENDO_DISC_HEADER_SIZE))
        }
        openedStream.mark(NINTENDO_IMAGE_HEADER_SIZE)
        val header = readByteArray(openedStream, ByteArray(NINTENDO_IMAGE_HEADER_SIZE))
        openedStream.reset()
        if (header.size < NINTENDO_IMAGE_HEADER_SIZE) return null

        return when {
            header.matchesMagicAt(0, WBFS_MAGIC) -> {
                val sectorShift = header[0x08].toInt() and 0xFF
                if (sectorShift in WBFS_SECTOR_SHIFT_RANGE && skipFully(openedStream, 1L shl sectorShift)) {
                    readByteArray(openedStream, ByteArray(NINTENDO_DISC_HEADER_SIZE))
                } else {
                    null
                }
            }
            header.matchesMagicAt(0, WIA_MAGIC) || header.matchesMagicAt(0, RVZ_MAGIC) -> {
                if (header.size >= WIA_DISC_HEADER_OFFSET + NINTENDO_DISC_HEADER_SIZE) {
                    header.copyOfRange(WIA_DISC_HEADER_OFFSET, WIA_DISC_HEADER_OFFSET + NINTENDO_DISC_HEADER_SIZE)
                } else {
                    null
                }
            }
            header.matchesMagicAt(0, GCZ_MAGIC) -> {
                val blockCount = readUInt32LE(header, 0x1C)
                val blockPointer = readUInt64LE(header, GCZ_HEADER_SIZE)
                val isUncompressed = blockPointer < 0L
                val blockOffset =
                    GCZ_HEADER_SIZE + blockCount * GCZ_BLOCK_ENTRY_SIZE + (blockPointer and Long.MAX_VALUE)
                val inflater = Inflater()
                try {
                    when {
                        isUncompressed && skipFully(openedStream, blockOffset) ->
                            readByteArray(openedStream, ByteArray(NINTENDO_DISC_HEADER_SIZE))
                        !isUncompressed && skipFully(openedStream, blockOffset) ->
                            readByteArray(InflaterInputStream(openedStream, inflater), ByteArray(NINTENDO_DISC_HEADER_SIZE))
                        else -> null
                    }
                } finally {
                    inflater.end()
                }
            }
            header.matchesMagicAt(0, TGC_MAGIC) -> {
                val discOffset = readUInt32BE(header, 0x08)
                if (skipFully(openedStream, discOffset)) {
                    readByteArray(openedStream, ByteArray(NINTENDO_DISC_HEADER_SIZE))
                } else {
                    null
                }
            }
            header.matchesMagicAt(0, CISO_MAGIC) -> {
                if (skipFully(openedStream, NINTENDO_CISO_DISC_OFFSET)) {
                    readByteArray(openedStream, ByteArray(NINTENDO_DISC_HEADER_SIZE))
                } else {
                    null
                }
            }
            else -> header.copyOfRange(0, minOf(header.size, NINTENDO_DISC_HEADER_SIZE))
        }
    }

    private fun parseNintendoGameId6(
        bytes: ByteArray,
        offset: Int,
    ): String? {
        if (bytes.size < offset + NINTENDO_DISC_HEADER_SIZE) return null
        val isValidDisc =
            bytes.matchesMagicAt(offset + 0x18, WII_DISC_MAGIC) ||
                bytes.matchesMagicAt(offset + 0x1C, GAMECUBE_DISC_MAGIC)
        if (!isValidDisc) return null
        val gameId6 = String(bytes, offset, 6, Charsets.US_ASCII)
        return gameId6.takeIf { NINTENDO_GAME_ID6_REGEX.matches(it) }
    }

    fun extractThreeDsTitleId(
        fileName: String,
        inputStream: InputStream,
    ): String? {
        val ext = FileUtils.extractExtension(fileName)
        if (ext !in N3DS_EXTENSIONS) return null
        return runCatching {
            val fileSource = FileDiscSource.from(inputStream)
            if (fileSource != null) {
                inputStream.use {
                    extractThreeDsTitleId { offset, size -> fileSource.read(offset, size) }
                }
            } else {
                inputStream.buffered(READ_BUFFER_SIZE).use { stream ->
                    val head = readByteArray(stream, ByteArray(READ_BUFFER_SIZE))
                    extractThreeDsTitleId { offset, size ->
                        val start = offset.toInt()
                        if (offset < 0L || offset + size > head.size) null else head.copyOfRange(start, start + size)
                    }
                }
            }
        }.getOrNull()
    }

    internal fun extractThreeDsTitleId(
        readAt: (offset: Long, size: Int) -> ByteArray?,
    ): String? {
        val header = readAt(N3DS_MAGIC_OFFSET, 0x30) ?: return null
        if (header.size < 0x24) return null
        return when {
            header.matchesMagicAt(0, NCCH_MAGIC) -> {
                val programId = readUInt64LE(header, N3DS_NCCH_PROGRAM_ID_REL)
                if (programId != 0L) "%016X".format(programId) else null
            }
            header.matchesMagicAt(0, NCSD_MAGIC) -> {
                val part0Units = readUInt32LE(header, N3DS_NCSD_PART0_REL)
                if (part0Units > 0L) {
                    val partHeader = readAt(part0Units * N3DS_MEDIA_UNIT_BYTES + N3DS_MAGIC_OFFSET, 0x20)
                    if (partHeader != null && partHeader.size >= 0x20 && partHeader.matchesMagicAt(0, NCCH_MAGIC)) {
                        val programId = readUInt64LE(partHeader, N3DS_NCCH_PROGRAM_ID_REL)
                        if (programId != 0L) return "%016X".format(programId)
                    }
                }
                val mediaId = readUInt64LE(header, N3DS_NCSD_TITLE_ID_REL)
                if (mediaId != 0L) "%016X".format(mediaId) else null
            }
            else -> null
        }
    }

    private fun extractInfoForCompressedPS2(fileSource: DiscSource?): DiskInfo? {
        return runCatching {
            val source = fileSource?.let { CompressedDiscSource.open(it) }
            val header = source?.read(0L, READ_BUFFER_SIZE)
            if (source != null && header != null) extractInfoForPS2(header, source) else null
        }.getOrNull()
    }

    private fun extractInfoForCSO(
        openedStream: InputStream,
        fileSource: DiscSource?,
    ): DiskInfo {
        extractInfoForCompressedPS2(fileSource)?.let { return it }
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
                val source = StreamDiscSource(decompressedBytes, ByteArrayInputStream(ByteArray(0)), 0L)
                val ps2Info = extractInfoForPS2(decompressedBytes, source)
                if (ps2Info != null) {
                    ps2Info
                } else if (isPS2DiscImage(decompressedBytes)) {
                    Timber.d("Ignoring unidentified CSO image matched by PS2 header")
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

    private fun readUInt32BE(
        bytes: ByteArray,
        offset: Int,
    ): Long {
        return ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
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
