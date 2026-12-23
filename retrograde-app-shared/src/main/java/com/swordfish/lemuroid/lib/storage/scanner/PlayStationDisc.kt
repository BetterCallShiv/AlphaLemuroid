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

    private class Layout(
        val sectorSize: Int,
        val dataOffset: Int,
    )

    private class FileEntry(
        val name: String,
        val sector: Long,
    )

    private const val DATA_SIZE = 2048
    private const val VOLUME_SECTOR = 16L
    private const val ROOT_RECORD_OFFSET = 156
    private const val MIN_RECORD_SIZE = 34
    private const val NAME_LENGTH_OFFSET = 32
    private const val NAME_OFFSET = 33
    private const val MAX_ROOT_SECTORS = 32
    private const val CONFIG_FILE_NAME = "SYSTEM.CNF"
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

    private fun parseConfig(bytes: ByteArray): Boot? {
        val text = String(bytes, Charsets.ISO_8859_1).substringBefore('\u0000')
        PS2_BOOT_REGEX.find(text)?.let { return Boot(Kind.PS2, parseSerial(it.groupValues[1])) }
        PS1_BOOT_REGEX.find(text)?.let { return Boot(Kind.PS1, parseSerial(it.groupValues[1])) }
        return null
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
    ): List<FileEntry> {
        val firstSector = volume.readLittleEndianInt(ROOT_RECORD_OFFSET + 2)
        val size = volume.readLittleEndianInt(ROOT_RECORD_OFFSET + 10)
        val sectorCount = minOf((size + DATA_SIZE - 1) / DATA_SIZE, MAX_ROOT_SECTORS.toLong()).toInt()
        val files = mutableListOf<FileEntry>()
        for (index in 0 until sectorCount) {
            val sector = readSector(source, layout, firstSector + index) ?: break
            var position = 0
            while (position + MIN_RECORD_SIZE <= sector.size) {
                val recordSize = sector[position].toInt() and 0xFF
                val nameLength = sector[position + NAME_LENGTH_OFFSET].toInt() and 0xFF
                if (recordSize < NAME_OFFSET + nameLength || position + recordSize > sector.size) break
                val nameStart = position + NAME_OFFSET
                val name = String(sector, nameStart, nameLength, Charsets.ISO_8859_1)
                files.add(FileEntry(name, sector.readLittleEndianInt(position + 2)))
                position += recordSize
            }
        }
        return files
    }

    private fun readSector(
        source: DiscSource,
        layout: Layout,
        sector: Long,
    ): ByteArray? {
        return source.read(sector * layout.sectorSize + layout.dataOffset, DATA_SIZE)
    }

    private fun isVolumeDescriptor(sector: ByteArray?): Boolean {
        return sector != null && sector.copyOf(VOLUME_MAGIC.size).contentEquals(VOLUME_MAGIC)
    }
}
