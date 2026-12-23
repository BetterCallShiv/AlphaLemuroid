package com.swordfish.lemuroid.lib.bios

import timber.log.Timber
import java.io.File
import java.io.InputStream

object Ps2Bios {
    private const val FOLDER = "pcsx2/bios"
    const val USA = "$FOLDER/ps2-usa.bin"
    const val EUROPE = "$FOLDER/ps2-europe.bin"
    const val JAPAN = "$FOLDER/ps2-japan.bin"
    const val ASIA = "$FOLDER/ps2-asia.bin"

    val ALL = listOf(USA, EUROPE, JAPAN, ASIA)

    val FILES_BY_REGION =
        mapOf(
            "USA" to USA,
            "Europe" to EUROPE,
            "Japan" to JAPAN,
            "Asia" to ASIA,
        )

    val REGIONS_BY_COUNTRY =
        mapOf(
            "asia" to "Asia",
            "china" to "Asia",
            "hong kong" to "Asia",
            "korea" to "Asia",
            "singapore" to "Asia",
            "taiwan" to "Asia",
            "austria" to "Europe",
            "belgium" to "Europe",
            "denmark" to "Europe",
            "finland" to "Europe",
            "greece" to "Europe",
            "india" to "Europe",
            "netherlands" to "Europe",
            "new zealand" to "Europe",
            "norway" to "Europe",
            "poland" to "Europe",
            "portugal" to "Europe",
            "russia" to "Europe",
            "scandinavia" to "Europe",
            "sweden" to "Europe",
            "switzerland" to "Europe",
            "canada" to "USA",
            "latin america" to "USA",
        )

    private const val MEGABYTE = 1024 * 1024
    private const val MIN_BYTES = 4 * MEGABYTE
    private const val MAX_BYTES = 8 * MEGABYTE
    private const val DIRECTORY_SEARCH_BYTES = MEGABYTE
    private const val PS1_BYTES = 512 * 1024
    private const val ENTRY_BYTES = 16
    private const val ENTRY_NAME_BYTES = 10
    private const val ENTRY_SIZE_OFFSET = 12
    private const val STAMP_OFFSET = 16
    private const val STAMP_BYTES = 15
    private const val VERSION_BYTES = 14
    private const val VERSION_NUMBER_BYTES = 4
    private const val REGION_INDEX = 4
    private const val MODEL_INDEX = 5
    private const val PS3_STAMP = "20111012-094243"
    private val PS1_MARKER = "Sony Computer Entertainment Inc".toByteArray(Charsets.US_ASCII)
    private val VERSION_REGEX = Regex("^\\d{4}[A-Z]{2}\\d{8}$")
    private val FILES_BY_REGION_LETTER =
        mapOf(
            'A' to USA,
            'E' to EUROPE,
            'J' to JAPAN,
            'H' to ASIA,
            'C' to ASIA,
            'K' to ASIA,
            'M' to USA,
            'O' to EUROPE,
            'R' to EUROPE,
        )
    private val NOT_CONSOLE_LETTERS = setOf('T', 'X', 'P')

    val SIZE_RANGE = MIN_BYTES.toLong()..MAX_BYTES.toLong()
    val INSPECTED_SIZE_RANGE = PS1_BYTES.toLong()..2L * MAX_BYTES

    enum class Refusal {
        PS1,
        PS3,
        ARCADE,
        DAMAGED,
    }

    sealed class Inspection {
        data class Valid(
            val fileName: String,
            private val isConsole: Boolean,
            private val version: String,
        ) : Inspection() {
            fun isOlderThan(other: Valid): Boolean {
                return compareValuesBy(this, other, { it.isConsole }, { it.version }) < 0
            }
        }

        data class Refused(val reason: Refusal) : Inspection()
    }

    private class Header(
        val version: String?,
        val stamp: String?,
    )

    fun isBiosFile(fileName: String): Boolean = fileName in ALL

    fun inspect(file: File): Inspection? = file.inputStream().use { inspect(it) }

    fun inspect(input: InputStream): Inspection? {
        val head = readUpTo(input, DIRECTORY_SEARCH_BYTES)
        val directoryStart = findDirectory(head)
        if (directoryStart == null) {
            val isPs1 = head.size == PS1_BYTES && head.contains(PS1_MARKER)
            if (isPs1) {
                Timber.d("Skipped PS1 BIOS image during PS2 BIOS inspection (%d bytes)", head.size)
            }
            return if (isPs1) Inspection.Refused(Refusal.PS1) else null
        }
        val image = head + readUpTo(input, MAX_BYTES + 1 - head.size)
        val header = readHeader(image, directoryStart) ?: run {
            Timber.w("PS2 BIOS directory found at offset %d, but ROMVER header is missing", directoryStart)
            return null
        }
        val version = header.version.orEmpty()
        val regionLetter = version.getOrNull(REGION_INDEX)
        val fileName = FILES_BY_REGION_LETTER[regionLetter]
        return when {
            header.stamp == PS3_STAMP -> {
                Timber.w("Rejected PS2 BIOS candidate: PS3 PS2-emu ROM (version=%s, size=%d)", version, image.size)
                Inspection.Refused(Refusal.PS3)
            }
            !VERSION_REGEX.matches(version) -> {
                Timber.w("Rejected PS2 BIOS candidate: invalid ROMVER '%s' (size=%d)", version, image.size)
                Inspection.Refused(Refusal.DAMAGED)
            }
            regionLetter in NOT_CONSOLE_LETTERS -> {
                Timber.w("Rejected PS2 BIOS candidate: non-console/arcade ROM (version=%s)", version)
                Inspection.Refused(Refusal.ARCADE)
            }
            fileName == null || image.size !in MIN_BYTES..MAX_BYTES -> {
                Timber.w("Rejected PS2 BIOS candidate: unsupported region or size (version=%s, size=%d)", version, image.size)
                Inspection.Refused(Refusal.DAMAGED)
            }
            else ->
                Inspection.Valid(
                    fileName = fileName,
                    isConsole = version[MODEL_INDEX] == 'C',
                    version = version.take(VERSION_NUMBER_BYTES) + version.drop(MODEL_INDEX + 1),
                )
        }
    }

    fun findInstalled(systemDir: File): Map<String, File> {
        val installed = LinkedHashMap<String, File>()
        ALL.forEach { fileName ->
            val file = File(systemDir, fileName)
            if (file.isFile && file.length() in SIZE_RANGE) installed[fileName] = file
        }
        if (installed.size == ALL.size) return installed
        File(systemDir, FOLDER).listFiles().orEmpty()
            .filter { it.isFile && it.length() in SIZE_RANGE && "$FOLDER/${it.name}" !in ALL }
            .sortedBy { it.name }
            .forEach { file ->
                val inspection = runCatching { inspect(file) }.getOrNull() as? Inspection.Valid ?: return@forEach
                if (inspection.fileName !in installed) {
                    Timber.i("Matched non-canonical PS2 BIOS %s as %s", file.name, inspection.fileName)
                    installed[inspection.fileName] = file
                }
            }
        return installed
    }

    private fun findDirectory(image: ByteArray): Int? {
        return (0..image.size - ENTRY_BYTES step ENTRY_BYTES).firstOrNull { readEntryName(image, it) == "RESET" }
    }

    private fun readHeader(
        image: ByteArray,
        directoryStart: Int,
    ): Header? {
        var version: String? = null
        var stamp: String? = null
        var hasVersion = false
        var position = directoryStart
        var fileOffset = 0L
        while (position + ENTRY_BYTES <= image.size) {
            val name = readEntryName(image, position) ?: break
            when (name) {
                "EXTINFO" -> stamp = readText(image, fileOffset + STAMP_OFFSET, STAMP_BYTES)
                "ROMVER" -> {
                    hasVersion = true
                    version = readText(image, fileOffset, VERSION_BYTES)
                }
            }
            val size = readLittleEndianInt(image, position + ENTRY_SIZE_OFFSET)
            fileOffset += (size + ENTRY_BYTES - 1) / ENTRY_BYTES * ENTRY_BYTES
            position += ENTRY_BYTES
        }
        return if (hasVersion) Header(version, stamp) else null
    }

    private fun readEntryName(
        image: ByteArray,
        position: Int,
    ): String? {
        val length = (0 until ENTRY_NAME_BYTES).firstOrNull { image[position + it] == 0.toByte() } ?: return null
        return if (length == 0) null else String(image, position, length, Charsets.ISO_8859_1)
    }

    private fun readText(
        image: ByteArray,
        offset: Long,
        length: Int,
    ): String? {
        return if (offset + length <= image.size) {
            String(image, offset.toInt(), length, Charsets.ISO_8859_1)
        } else {
            null
        }
    }

    private fun readLittleEndianInt(
        image: ByteArray,
        position: Int,
    ): Long {
        return (0 until 4).fold(0L) { value, index ->
            value or ((image[position + index].toLong() and 0xFFL) shl (8 * index))
        }
    }

    private fun readUpTo(
        input: InputStream,
        maxBytes: Int,
    ): ByteArray {
        val buffer = ByteArray(maxBytes)
        var size = 0
        while (size < maxBytes) {
            val count = input.read(buffer, size, maxBytes - size)
            if (count <= 0) break
            size += count
        }
        return if (size == maxBytes) buffer else buffer.copyOf(size)
    }

    private fun ByteArray.contains(expected: ByteArray): Boolean {
        return (0..size - expected.size).any { start -> expected.indices.all { this[start + it] == expected[it] } }
    }
}
