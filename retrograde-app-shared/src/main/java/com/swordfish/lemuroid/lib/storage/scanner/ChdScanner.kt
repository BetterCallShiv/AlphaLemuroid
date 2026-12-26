package com.swordfish.lemuroid.lib.storage.scanner

import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.storage.scanner.SerialScanner.DiskInfo
import timber.log.Timber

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
    private const val SATURN_REGION_SIZE = 10
    private const val SATURN_DISC_SIZE = 8
    private const val DREAMCAST_REGION_SIZE = 8
    private const val DREAMCAST_DISC_SIZE = 16

    private val SEGA_CD_MAGIC = "SEGADISCSYSTEM".toByteArray(Charsets.US_ASCII)
    private val SATURN_MAGIC = "SEGA SEGASATURN".toByteArray(Charsets.US_ASCII)
    private val DREAMCAST_MAGIC = "SEGA SEGAKATANA".toByteArray(Charsets.US_ASCII)
    private val THREE_DO_MAGIC = byteArrayOf(0x01, 0x5A, 0x5A, 0x5A, 0x5A, 0x5A, 0x01)
    private val PC_ENGINE_MAGIC = "PC Engine CD-ROM SYSTEM".toByteArray(Charsets.US_ASCII)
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

    private class ChdDiscSource(
        private val head: ByteArray,
        private val reader: SectorReader,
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
            return reader.read(0, sector.toInt(), sectorCount)
        }
    }
}
