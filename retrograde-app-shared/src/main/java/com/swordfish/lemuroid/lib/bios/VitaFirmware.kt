package com.swordfish.lemuroid.lib.bios

import timber.log.Timber
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object VitaFirmware {
    private const val FOLDER = "vita3k"
    const val FIRMWARE = "$FOLDER/firmware.pup"
    const val PREINST = "$FOLDER/preinst.pup"
    const val FONT = "$FOLDER/font.pup"
    const val MAX_PUP_BYTES = 512L * 1024L * 1024L
    const val INSTALL_BYTES = 350L * 1024L * 1024L

    private const val HEADER_BYTES = 0x80
    private const val SEGMENT_BYTES = 0x20
    private const val MAX_SEGMENTS = 512
    private const val PUP_VERSION = 2L
    private const val SYSTEM_ONLY_SEGMENT = 0x221L
    private const val SYSTEM_MIN_SEGMENTS = 30
    private const val FONT_MAX_DATA_BYTES = 96L * 1024L * 1024L
    private val MAGIC = byteArrayOf(0x53, 0x43, 0x45, 0x55, 0x46, 0x00, 0x00, 0x01)
    private val ROOT_FIRMWARE_NAMES = setOf("psp2updat.pup", "psvupdat.pup")

    val ALL = listOf(FIRMWARE, PREINST, FONT)

    fun isFirmwareFile(fileName: String): Boolean = fileName in ALL

    fun isPupName(name: String): Boolean = bareName(name).endsWith(".pup")

    fun detect(
        name: String,
        input: InputStream,
    ): String? {
        val header = readHeader(input) ?: return null
        val byName = partFromName(name)
        return when {
            SYSTEM_ONLY_SEGMENT in header.segmentIds || header.segmentIds.size >= SYSTEM_MIN_SEGMENTS -> FIRMWARE
            byName != null -> byName
            header.dataLength < FONT_MAX_DATA_BYTES -> FONT
            else -> PREINST
        }
    }

    fun isInstalled(
        systemDir: File,
        fileName: String,
    ): Boolean {
        val root = File(systemDir, FOLDER)
        val (partDir, part) =
            when (fileName) {
                FIRMWARE -> File(root, "vs0/sys/external") to "firmware"
                PREINST -> File(root, "pd0") to "preinst"
                FONT -> File(root, "sa0") to "font"
                else -> return false
            }
        if (File(root, "ux0/libretro_pkg/pup_$part").exists()) return false
        return partDir.list()?.isNotEmpty() == true
    }

    fun isAvailable(
        systemDir: File,
        fileName: String,
    ): Boolean = isInstalled(systemDir, fileName) || hasPup(systemDir, fileName)

    fun hasPendingInstall(systemDir: File): Boolean = ALL.any { !isInstalled(systemDir, it) && hasPup(systemDir, it) }

    private fun hasPup(
        systemDir: File,
        fileName: String,
    ): Boolean {
        val inFolder =
            File(systemDir, FOLDER).listFiles().orEmpty().any {
                it.isFile && it.length() > 0L && isPupName(it.name) && corePartFromName(it.name) == fileName
            }
        if (inFolder || fileName != FIRMWARE) return inFolder
        return systemDir.listFiles().orEmpty().any {
            it.isFile && it.length() > 0L && it.name.lowercase() in ROOT_FIRMWARE_NAMES
        }
    }

    private fun corePartFromName(name: String): String {
        val lower = bareName(name)
        return when {
            "preinst" in lower -> PREINST
            "font" in lower -> FONT
            else -> FIRMWARE
        }
    }

    private fun partFromName(name: String): String? {
        val lower = bareName(name)
        return when {
            "preinst" in lower -> PREINST
            "font" in lower -> FONT
            "firmware" in lower -> FIRMWARE
            else -> null
        }
    }

    private fun bareName(name: String): String = name.substringAfterLast('/').substringAfterLast('\\').lowercase()

    private fun readHeader(input: InputStream): Header? {
        val data = DataInputStream(input)
        val header = ByteArray(HEADER_BYTES)
        runCatching { data.readFully(header) }.getOrElse {
            Timber.w(it, "Failed reading Vita PUP header")
            return null
        }
        if (!header.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            Timber.w("Rejected Vita PUP: invalid magic header")
            return null
        }
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val version = buffer.getLong(0x08)
        if (version != PUP_VERSION) {
            Timber.w("Rejected Vita PUP: unsupported version %d", version)
            return null
        }
        val count = buffer.getLong(0x18)
        if (count <= 0L || count > MAX_SEGMENTS) {
            Timber.w("Rejected Vita PUP: invalid segment count %d", count)
            return null
        }
        val dataLength = buffer.getLong(0x28)
        if (dataLength <= 0L) {
            Timber.w("Rejected Vita PUP: invalid data length %d", dataLength)
            return null
        }
        val segments = ByteArray(count.toInt() * SEGMENT_BYTES)
        runCatching { data.readFully(segments) }.getOrElse {
            Timber.w(it, "Failed reading Vita PUP segment table (count=%d)", count)
            return null
        }
        val segmentBuffer = ByteBuffer.wrap(segments).order(ByteOrder.LITTLE_ENDIAN)
        val ids = (0 until count.toInt()).map { segmentBuffer.getLong(it * SEGMENT_BYTES) }.toSet()
        return Header(ids, dataLength)
    }

    private class Header(val segmentIds: Set<Long>, val dataLength: Long)
}
