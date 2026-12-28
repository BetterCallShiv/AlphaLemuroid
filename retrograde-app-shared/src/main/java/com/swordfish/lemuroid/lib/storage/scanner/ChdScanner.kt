package com.swordfish.lemuroid.lib.storage.scanner

import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.storage.scanner.SerialScanner.DiskInfo
import timber.log.Timber
import java.nio.ByteBuffer

internal object ChdScanner {
    fun interface SectorReader {
        fun read(
            dataTrack: Int,
            firstSector: Int,
            sectorCount: Int,
        ): ByteArray?
    }

    private const val SECTOR_SIZE = 2048
    private const val HEAD_SECTORS = 40
    private const val PC_ENGINE_MAGIC_OFFSET = SECTOR_SIZE + 0x20
    private const val DREAMCAST_GAME_TRACK = 1
    private const val SEGA_CD_RAW_SECTOR_HEADER = 0x10
    private const val SATURN_PRODUCT_OFFSET = 0x20
    private const val SATURN_DISC_OFFSET = 0x38
    private const val SATURN_REGION_OFFSET = 0x40
    private const val DREAMCAST_DISC_OFFSET = 0x20
    private const val DREAMCAST_REGION_OFFSET = 0x30
    private const val DREAMCAST_PRODUCT_OFFSET = 0x40
    private const val PRODUCT_SIZE = 10
    private const val CHD_HEADER_SIZE = 64
    private const val CHD_VERSION_OFFSET = 12
    private const val CHD_V4_METADATA_POINTER = 36
    private const val CHD_V5_METADATA_POINTER = 48
    private const val CHD_METADATA_HEADER_SIZE = 16
    private const val MAX_CHD_METADATA_ENTRIES = 256
    private const val MAX_CHD_METADATA_SIZE = 512
    private const val GD_ROM_TRACK_TAG = "CHGD"
    private const val SATURN_REGION_SIZE = 10
    private const val SATURN_DISC_SIZE = 8
    private const val DREAMCAST_REGION_SIZE = 8
    private const val DREAMCAST_DISC_SIZE = 16

    private val SEGA_CD_MAGIC = "SEGADISCSYSTEM".toByteArray(Charsets.US_ASCII)
    private val SATURN_MAGIC = "SEGA SEGASATURN".toByteArray(Charsets.US_ASCII)
    private val DREAMCAST_MAGIC = "SEGA SEGAKATANA".toByteArray(Charsets.US_ASCII)
    private val THREE_DO_MAGIC = byteArrayOf(0x01, 0x5A, 0x5A, 0x5A, 0x5A, 0x5A, 0x01)
    private val PC_ENGINE_MAGIC = "PC Engine CD-ROM SYSTEM".toByteArray(Charsets.US_ASCII)
    private val GD_ROM_TRACK_REGEX = Regex(" TYPE:(\\S+) SUBTYPE:\\S+ FRAMES:(\\d+)")
    private val DISC_NUMBER_REGEX = Regex("(\\d)/(\\d)")
    private val SEGA_PRODUCT_REGEX = Regex("^MK-?(\\d{5})")
    private val LICENSEE_REGEX = Regex("^T-?(\\d+[A-Z]?)(.*)$")

    fun extractInfo(reader: SectorReader): DiskInfo {
        val head =
            reader.read(0, 0, HEAD_SECTORS) ?: run {
                Timber.w("CHD scan failed: unable to read first %d sectors of track 0", HEAD_SECTORS)
                return DiskInfo(null, null)
            }
        return when {
            head.hasBytesAt(0, SEGA_CD_MAGIC) ->
                SerialScanner.extractSegaCDInfo(ByteArray(SEGA_CD_RAW_SECTOR_HEADER) + head)
            head.hasBytesAt(0, SATURN_MAGIC) -> DiskInfo(extractSaturnSerial(head), SystemID.SATURN)
            head.hasBytesAt(0, DREAMCAST_MAGIC) -> DiskInfo(extractDreamcastSerial(head), SystemID.DREAMCAST)
            head.hasBytesAt(0, THREE_DO_MAGIC) -> DiskInfo(null, SystemID.THREE_DO)
            head.hasBytesAt(PC_ENGINE_MAGIC_OFFSET, PC_ENGINE_MAGIC) -> DiskInfo(null, SystemID.PC_ENGINE_CD)
            else -> SerialScanner.extractPlayStationInfo(head, ChdDiscSource(head, reader)) ?: extractGdRomInfo(reader)
        }
    }

    private fun extractGdRomInfo(reader: SectorReader): DiskInfo {
        val sector = reader.read(DREAMCAST_GAME_TRACK, 0, 1)
        return if (sector != null && sector.hasBytesAt(0, DREAMCAST_MAGIC)) {
            DiskInfo(extractDreamcastSerial(sector), SystemID.DREAMCAST)
        } else {
            DiskInfo(null, null)
        }
    }

    private fun extractSaturnSerial(header: ByteArray): String? {
        val product = header.readText(SATURN_PRODUCT_OFFSET, PRODUCT_SIZE)
        val isEuropean = header.readText(SATURN_REGION_OFFSET, SATURN_REGION_SIZE) == "E"
        val segaNumber = SEGA_PRODUCT_REGEX.find(product)?.groupValues?.get(1)
        val serial =
            when {
                product.isEmpty() -> return null
                segaNumber != null -> if (isEuropean) "MK$segaNumber-50" else segaNumber
                isEuropean && !product.endsWith("-50") -> "$product-50"
                else -> product
            }
        return withDiscNumber(serial, header.readText(SATURN_DISC_OFFSET, SATURN_DISC_SIZE))
    }

    private fun extractDreamcastSerial(header: ByteArray): String? {
        val product = header.readText(DREAMCAST_PRODUCT_OFFSET, PRODUCT_SIZE)
        if (product.isEmpty()) return null
        val isEuropean = header.readText(DREAMCAST_REGION_OFFSET, DREAMCAST_REGION_SIZE) == "E"
        val segaNumber = SEGA_PRODUCT_REGEX.find(product)?.groupValues?.get(1)
        val licensee = LICENSEE_REGEX.find(product)?.groupValues
        val serial =
            when {
                licensee != null -> {
                    val suffix = licensee[2].trim(' ', '-')
                    if (suffix.isEmpty()) "T-${licensee[1]}" else "T-${licensee[1]}-$suffix"
                }
                segaNumber != null -> if (isEuropean) "MK-$segaNumber-50" else segaNumber
                else -> product
            }
        return withDiscNumber(serial, header.readText(DREAMCAST_DISC_OFFSET, DREAMCAST_DISC_SIZE))
    }

    private fun withDiscNumber(
        serial: String,
        text: String,
    ): String? {
        val groups = DISC_NUMBER_REGEX.find(text)?.groupValues ?: return null
        val disc = groups[1].toInt()
        val total = groups[2].toInt()
        return if (total > 1) "$serial-${disc - 1}" else serial
    }

    private fun ByteArray.readText(
        offset: Int,
        size: Int,
    ): String {
        return String(this, offset, size, Charsets.US_ASCII).trim('\u0000', ' ')
    }

    private fun ByteArray.hasBytesAt(
        offset: Int,
        expected: ByteArray,
    ): Boolean {
        return size >= offset + expected.size &&
            copyOfRange(offset, offset + expected.size).contentEquals(expected)
    }

    fun readPs2Identity(reader: SectorReader): PlayStationDisc.Ps2Identity? {
        val head = reader.read(0, 0, HEAD_SECTORS) ?: return null
        return PlayStationDisc.readPs2Identity(ChdDiscSource(head, reader))
    }

    fun readFile(
        reader: SectorReader,
        path: String,
        maxBytes: Int,
    ): ByteArray? {
        val head = reader.read(0, 0, HEAD_SECTORS) ?: return null
        return PlayStationDisc.readFile(ChdDiscSource(head, reader), path, maxBytes)
    }

    fun readGdRomFile(
        reader: SectorReader,
        chdFile: DiscSource,
        fileName: String,
        maxBytes: Int,
        gameTrackStart: Long,
    ): ByteArray? {
        val head = reader.read(DREAMCAST_GAME_TRACK, 0, HEAD_SECTORS) ?: return null
        val gameTrack = ChdDiscSource(head, reader, DREAMCAST_GAME_TRACK)
        val entry = PlayStationDisc.findRootFile(gameTrack, fileName, gameTrackStart) ?: return null
        val trackStarts =
            readGdRomDataTrackStarts(chdFile)
                .takeIf { it.getOrNull(DREAMCAST_GAME_TRACK) == gameTrackStart }
                .orEmpty()
        val laterTrack = trackStarts.indexOfLast { it <= entry.sector }.takeIf { it > DREAMCAST_GAME_TRACK }
        return PlayStationDisc.readFileAt(
            source = if (laterTrack != null) ChdDiscSource(ByteArray(0), reader, laterTrack) else gameTrack,
            entrySector = entry.sector,
            entrySize = entry.size,
            maxBytes = maxBytes,
            sectorSize = SECTOR_SIZE,
            dataOffset = 0,
            baseSector = laterTrack?.let { trackStarts[it] } ?: gameTrackStart,
        )
    }

    private fun readGdRomDataTrackStarts(chdFile: DiscSource): List<Long> {
        val header = chdFile.read(0L, CHD_HEADER_SIZE)?.let { ByteBuffer.wrap(it) } ?: return emptyList()
        val metadataPointer =
            when (header.getInt(CHD_VERSION_OFFSET)) {
                5 -> CHD_V5_METADATA_POINTER
                3, 4 -> CHD_V4_METADATA_POINTER
                else -> return emptyList()
            }
        val starts = ArrayList<Long>()
        var nextStart = 0L
        var offset = header.getLong(metadataPointer)
        for (index in 0 until MAX_CHD_METADATA_ENTRIES) {
            if (offset <= 0L) break
            val entry = chdFile.read(offset, CHD_METADATA_HEADER_SIZE) ?: break
            val info = ByteBuffer.wrap(entry)
            val size = info.getInt(4) and 0xFFFFFF
            if (entry.readText(0, 4) == GD_ROM_TRACK_TAG && size in 1..MAX_CHD_METADATA_SIZE) {
                val text = chdFile.read(offset + CHD_METADATA_HEADER_SIZE, size)?.toString(Charsets.US_ASCII) ?: break
                val track = GD_ROM_TRACK_REGEX.find(text) ?: break
                if (track.groupValues[1] != "AUDIO") starts.add(nextStart)
                nextStart += track.groupValues[2].toLongOrNull() ?: break
            }
            offset = info.getLong(8)
        }
        return starts
    }

    private class ChdDiscSource(
        private val head: ByteArray,
        private val reader: SectorReader,
        private val dataTrack: Int = 0,
    ) : DiscSource {
        override fun read(
            offset: Long,
            size: Int,
        ): ByteArray? {
            if (offset < 0L || offset % SECTOR_SIZE != 0L || size <= 0 || size % SECTOR_SIZE != 0) return null
            if (offset + size <= head.size) return head.copyOfRange(offset.toInt(), offset.toInt() + size)
            val sector = offset / SECTOR_SIZE
            val sectorCount = size / SECTOR_SIZE
            if (sector > Int.MAX_VALUE) return null
            return reader.read(dataTrack, sector.toInt(), sectorCount)
        }
    }
}
