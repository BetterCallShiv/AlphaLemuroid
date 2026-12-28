package com.swordfish.lemuroid.lib.storage.scanner

import timber.log.Timber

internal object PlayStationDisc {
    enum class Kind {
        PS1,
        PS2,
        UNKNOWN,
    }

    data class Boot(
        val kind: Kind,
        val serial: String?,
    )

    data class Ps2Identity(
        val serial: String?,
        val elfCrc: String?,
    )

    private class Layout(
        val sectorSize: Int,
        val dataOffset: Int,
    )

    private class FileEntry(
        val name: String,
        val sector: Long,
        val size: Long,
        val isDirectory: Boolean,
    )

    private const val DATA_SIZE = 2048
    private const val VOLUME_SECTOR = 16L
    private const val ROOT_RECORD_OFFSET = 156
    private const val MIN_RECORD_SIZE = 34
    private const val FLAGS_OFFSET = 25
    private const val DIR_FLAG = 0x02
    private const val NAME_LENGTH_OFFSET = 32
    private const val NAME_OFFSET = 33
    private const val MAX_DIR_SECTORS = 32
    private const val MAX_ELF_BYTES = 64L * 1024L * 1024L
    private const val ELF_CHUNK_SECTORS = 32
    private const val CONFIG_FILE_NAME = "SYSTEM.CNF"
    private const val PBP_HEADER_SIZE = 0x28
    private const val PBP_ICON_START_OFFSET = 0x0C
    private const val PBP_ICON_END_OFFSET = 0x10
    private val PBP_MAGIC = byteArrayOf(0x00, 0x50, 0x42, 0x50)
    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val VOLUME_MAGIC = byteArrayOf(1) + "CD001".toByteArray(Charsets.US_ASCII)
    private val LAYOUTS =
        listOf(
            Layout(2048, 0),
            Layout(2352, 24),
            Layout(2352, 16),
            Layout(2448, 24),
            Layout(2448, 16),
        )
    private val CONFIG_REGEX_OPTIONS = setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE)
    private val PS2_BOOT_REGEX = Regex("^\\s*BOOT2\\s*=\\s*(\\S+)", CONFIG_REGEX_OPTIONS)
    private val PS1_BOOT_REGEX = Regex("^\\s*BOOT\\s*=\\s*(\\S+)", CONFIG_REGEX_OPTIONS)
    private val EXECUTABLE_REGEX = Regex("^([A-Z]{4})[_-]?(\\d{3})\\.?(\\d{2})(?:;\\d+)?$", RegexOption.IGNORE_CASE)
    private val PS2_ONLY_SERIAL_REGEX = Regex("^(?:SLUS-2|SLES-[58]|SCES-[58]|SLPM-[567]|SLPS-[27])\\d{4}$")

    fun readBoot(source: DiscSource): Boot? {
        val layout = LAYOUTS.firstOrNull { isVolumeDescriptor(readSector(source, it, VOLUME_SECTOR)) } ?: return null
        val volume = readSector(source, layout, VOLUME_SECTOR) ?: return null
        val files = readRootFiles(source, layout, volume)
        val rootSerial = files.firstNotNullOfOrNull { parseSerial(it.name) }

        val configEntry =
            files.firstOrNull { it.name.substringBefore(';').equals(CONFIG_FILE_NAME, ignoreCase = true) }
                ?: return Boot(Kind.UNKNOWN, rootSerial)
        val configBytes = readSector(source, layout, configEntry.sector)
        val config = configBytes?.let { parseConfig(it) }
        if (configBytes == null) {
            Timber.w("PlayStation disc has SYSTEM.CNF at sector %d but sector could not be read (rootSerial=%s)", configEntry.sector, rootSerial)
        } else if (config == null) {
            Timber.w("PlayStation disc has SYSTEM.CNF at sector %d but failed to parse boot entry (rootSerial=%s)", configEntry.sector, rootSerial)
        }
        return when {
            config != null -> config.copy(serial = config.serial ?: rootSerial)
            rootSerial != null && PS2_ONLY_SERIAL_REGEX.matches(rootSerial) -> Boot(Kind.PS2, rootSerial)
            else -> Boot(Kind.UNKNOWN, rootSerial)
        }
    }

    fun readPs2Identity(source: DiscSource): Ps2Identity? {
        val layout = LAYOUTS.firstOrNull { isVolumeDescriptor(readSector(source, it, VOLUME_SECTOR)) } ?: return null
        val volume = readSector(source, layout, VOLUME_SECTOR) ?: return null
        val files = readRootFiles(source, layout, volume)
        val rootSerial = files.firstNotNullOfOrNull { parseSerial(it.name) }

        val configEntry =
            files.firstOrNull { it.name.substringBefore(';').equals(CONFIG_FILE_NAME, ignoreCase = true) }
        val configBytes = configEntry?.let { readSector(source, layout, it.sector) }
        val bootPath = configBytes?.let { parsePs2BootPath(it) }
        val serial = bootPath?.let { parseSerial(it) } ?: rootSerial
        val elfCrc = bootPath?.let { computeElfCrc(source, layout, volume, it) }
        if (serial == null && elfCrc == null) return null
        return Ps2Identity(serial = serial, elfCrc = elfCrc)
    }

    fun readPs2ElfCrc(source: DiscSource): String? = readPs2Identity(source)?.elfCrc

    fun readFile(
        source: DiscSource,
        path: String,
        maxBytes: Int,
    ): ByteArray? {
        if (maxBytes <= 0) return null
        val layout = LAYOUTS.firstOrNull { isVolumeDescriptor(readSector(source, it, VOLUME_SECTOR)) } ?: return null
        val volume = readSector(source, layout, VOLUME_SECTOR) ?: return null
        val entry = resolveIsoFile(source, layout, volume, path) ?: return null
        if (entry.isDirectory || entry.size <= 0L || entry.size > maxBytes.toLong()) return null

        val totalSize = entry.size.toInt()
        val result = ByteArray(totalSize)
        var written = 0
        var sector = entry.sector
        val canBatch = layout.sectorSize == DATA_SIZE && layout.dataOffset == 0

        while (written < totalSize) {
            val remaining = totalSize - written
            val sectorsNeeded = (remaining + DATA_SIZE - 1) / DATA_SIZE
            val batchCount = if (canBatch) minOf(sectorsNeeded, ELF_CHUNK_SECTORS) else 1
            val block =
                if (batchCount > 1) {
                    source.read(sector * DATA_SIZE.toLong(), batchCount * DATA_SIZE)
                        ?: readSector(source, layout, sector)
                } else {
                    readSector(source, layout, sector)
                        ?: if (canBatch && remaining < DATA_SIZE) {
                            source.read(sector * DATA_SIZE.toLong(), remaining)
                        } else {
                            null
                        }
                } ?: return null
            if (block.isEmpty()) return null
            val copyCount = minOf(remaining, block.size)
            block.copyInto(result, written, 0, copyCount)
            written += copyCount
            sector += maxOf(1, block.size / DATA_SIZE)
        }
        return result
    }

    internal data class ResolvedEntry(
        val sector: Long,
        val size: Long,
    )

    fun findRootFile(
        source: DiscSource,
        fileName: String,
        baseSector: Long = 0L,
    ): ResolvedEntry? {
        if (baseSector < 0L) return null
        val volumeSector = baseSector + VOLUME_SECTOR
        val layout = LAYOUTS.firstOrNull { isVolumeDescriptor(readSector(source, it, volumeSector, baseSector)) } ?: return null
        val volume = readSector(source, layout, volumeSector, baseSector) ?: return null
        val entry =
            readRootFiles(source, layout, volume, baseSector).firstOrNull {
                !it.isDirectory && it.name.substringBefore(';').equals(fileName, ignoreCase = true)
            } ?: return null
        return ResolvedEntry(entry.sector, entry.size)
    }

    fun readFileAt(
        source: DiscSource,
        entrySector: Long,
        entrySize: Long,
        maxBytes: Int,
        sectorSize: Int,
        dataOffset: Int,
        baseSector: Long,
    ): ByteArray? {
        if (entrySize <= 0L || entrySize > maxBytes.toLong() || entrySector < baseSector) return null
        val layout = Layout(sectorSize, dataOffset)
        val totalSize = entrySize.toInt()
        val result = ByteArray(totalSize)
        var written = 0
        var sector = entrySector
        val canBatch = sectorSize == DATA_SIZE && dataOffset == 0
        while (written < totalSize) {
            val remaining = totalSize - written
            val sectorsNeeded = (remaining + DATA_SIZE - 1) / DATA_SIZE
            val batchCount = if (canBatch) minOf(sectorsNeeded, ELF_CHUNK_SECTORS) else 1
            val relativeSector = sector - baseSector
            if (relativeSector < 0L) return null
            val block =
                if (batchCount > 1) {
                    source.read(relativeSector * DATA_SIZE.toLong(), batchCount * DATA_SIZE)
                        ?: readSector(source, layout, sector, baseSector)
                } else {
                    readSector(source, layout, sector, baseSector)
                } ?: return null
            if (block.isEmpty()) return null
            val copyCount = minOf(remaining, block.size)
            block.copyInto(result, written, 0, copyCount)
            written += copyCount
            sector += maxOf(1, block.size / DATA_SIZE)
        }
        return result
    }

    fun readPbpIcon(
        source: DiscSource,
        maxBytes: Int,
    ): ByteArray? {
        if (maxBytes < PNG_MAGIC.size) return null
        val header = source.read(0L, PBP_HEADER_SIZE) ?: return null
        if (header.size < PBP_HEADER_SIZE || !header.copyOf(PBP_MAGIC.size).contentEquals(PBP_MAGIC)) {
            return null
        }
        val iconStart = header.readLittleEndianInt(PBP_ICON_START_OFFSET)
        val iconEnd = header.readLittleEndianInt(PBP_ICON_END_OFFSET)
        val iconSize = iconEnd - iconStart
        if (iconStart < PBP_HEADER_SIZE.toLong() || iconSize !in PNG_MAGIC.size.toLong()..maxBytes.toLong()) {
            return null
        }
        val bytes = source.read(iconStart, iconSize.toInt()) ?: return null
        return bytes.takeIf { it.size == iconSize.toInt() && isPng(it) }
    }

    fun isPng(bytes: ByteArray): Boolean =
        bytes.size >= PNG_MAGIC.size && bytes.copyOf(PNG_MAGIC.size).contentEquals(PNG_MAGIC)

    private fun parseConfig(bytes: ByteArray): Boot? {
        val text = String(bytes, Charsets.ISO_8859_1).substringBefore('\u0000')
        PS2_BOOT_REGEX.find(text)?.let { return Boot(Kind.PS2, parseSerial(it.groupValues[1])) }
        PS1_BOOT_REGEX.find(text)?.let { return Boot(Kind.PS1, parseSerial(it.groupValues[1])) }
        return null
    }

    private fun parsePs2BootPath(bytes: ByteArray): String? {
        val text = String(bytes, Charsets.ISO_8859_1).substringBefore('\u0000')
        return PS2_BOOT_REGEX.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun computeElfCrc(
        source: DiscSource,
        layout: Layout,
        volume: ByteArray,
        bootPath: String,
    ): String? {
        val entry = resolveIsoFile(source, layout, volume, bootPath) ?: return null
        if (entry.isDirectory || entry.size <= 0L || entry.size > MAX_ELF_BYTES) return null

        var crc = 0
        var remaining = entry.size
        var sector = entry.sector
        val canBatch = layout.sectorSize == DATA_SIZE && layout.dataOffset == 0

        while (remaining >= 4L) {
            val sectorsNeeded = ((remaining + DATA_SIZE - 1L) / DATA_SIZE).toInt()
            val batchCount = if (canBatch) minOf(sectorsNeeded, ELF_CHUNK_SECTORS) else 1
            val block =
                if (batchCount > 1) {
                    source.read(sector * DATA_SIZE.toLong(), batchCount * DATA_SIZE)
                        ?: readSector(source, layout, sector)
                } else {
                    readSector(source, layout, sector)
                } ?: return null

            val sectorsRead = maxOf(1, block.size / DATA_SIZE)
            val usable = minOf(remaining, block.size.toLong()).toInt() and 0x7FFFFFFC
            var i = 0
            while (i < usable) {
                val word =
                    (block[i].toInt() and 0xFF) or
                        ((block[i + 1].toInt() and 0xFF) shl 8) or
                        ((block[i + 2].toInt() and 0xFF) shl 16) or
                        ((block[i + 3].toInt() and 0xFF) shl 24)
                crc = crc xor word
                i += 4
            }
            sector += sectorsRead
            remaining -= block.size.toLong()
        }
        return "%08X".format(crc)
    }

    private fun resolveIsoFile(
        source: DiscSource,
        layout: Layout,
        volume: ByteArray,
        bootPath: String,
    ): FileEntry? {
        val relativePath = bootPath.substringAfter(':', bootPath).replace('\\', '/')
        val segments = relativePath.split('/').map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) return null

        var currentEntries = readRootFiles(source, layout, volume)
        for (segmentIndex in 0 until segments.lastIndex) {
            val dirName = segments[segmentIndex].substringBefore(';')
            val dirEntry =
                currentEntries.firstOrNull {
                    it.isDirectory && it.name.substringBefore(';').equals(dirName, ignoreCase = true)
                } ?: return null
            currentEntries = readDirectoryFiles(source, layout, dirEntry.sector, dirEntry.size)
        }

        val targetName = segments.last().substringBefore(';')
        return currentEntries.firstOrNull {
            !it.isDirectory && it.name.substringBefore(';').equals(targetName, ignoreCase = true)
        }
    }

    private fun parseSerial(path: String): String? {
        val fileName = path.substringAfterLast('\\').substringAfterLast('/').substringAfterLast(':')
        val groups = EXECUTABLE_REGEX.find(fileName)?.groupValues ?: return null
        return "${groups[1].uppercase()}-${groups[2]}${groups[3]}"
    }

    private fun readRootFiles(
        source: DiscSource,
        layout: Layout,
        volume: ByteArray,
        baseSector: Long = 0L,
    ): List<FileEntry> {
        val firstSector = volume.readLittleEndianInt(ROOT_RECORD_OFFSET + 2)
        val size = volume.readLittleEndianInt(ROOT_RECORD_OFFSET + 10)
        return readDirectoryFiles(source, layout, firstSector, size, baseSector)
    }

    private fun readDirectoryFiles(
        source: DiscSource,
        layout: Layout,
        firstSector: Long,
        size: Long,
        baseSector: Long = 0L,
    ): List<FileEntry> {
        val sectorCount = minOf((size + DATA_SIZE - 1) / DATA_SIZE, MAX_DIR_SECTORS.toLong()).toInt()
        val files = mutableListOf<FileEntry>()
        for (index in 0 until sectorCount) {
            val sector = readSector(source, layout, firstSector + index, baseSector) ?: break
            var position = 0
            while (position + MIN_RECORD_SIZE <= sector.size) {
                val recordSize = sector[position].toInt() and 0xFF
                val nameLength = sector[position + NAME_LENGTH_OFFSET].toInt() and 0xFF
                if (recordSize < NAME_OFFSET + nameLength || position + recordSize > sector.size) break
                val nameStart = position + NAME_OFFSET
                val name = String(sector, nameStart, nameLength, Charsets.ISO_8859_1)
                val entrySector = sector.readLittleEndianInt(position + 2)
                val entrySize = sector.readLittleEndianInt(position + 10)
                val isDir = (sector[position + FLAGS_OFFSET].toInt() and DIR_FLAG) != 0
                files.add(FileEntry(name, entrySector, entrySize, isDir))
                position += recordSize
            }
        }
        return files
    }

    private fun readSector(
        source: DiscSource,
        layout: Layout,
        sector: Long,
        baseSector: Long = 0L,
    ): ByteArray? {
        val relativeSector = sector - baseSector
        if (relativeSector < 0L) return null
        return source.read(relativeSector * layout.sectorSize + layout.dataOffset, DATA_SIZE)
    }

    private fun isVolumeDescriptor(sector: ByteArray?): Boolean {
        return sector != null && sector.copyOf(VOLUME_MAGIC.size).contentEquals(VOLUME_MAGIC)
    }
}
