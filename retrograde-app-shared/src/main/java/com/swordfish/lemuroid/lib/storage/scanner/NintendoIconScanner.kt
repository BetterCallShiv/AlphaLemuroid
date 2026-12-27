package com.swordfish.lemuroid.lib.storage.scanner

import java.nio.ByteBuffer
import java.nio.ByteOrder

object NintendoIconScanner {
    class Icon(
        val side: Int,
        val pixels: IntArray,
    )

    fun interface Source {
        fun read(
            offset: Long,
            size: Int,
        ): ByteArray?
    }

    private const val HEADER_SIZE = 0x200
    private const val BLOCK_SIZE = 0x200L
    private const val TILE_SIDE = 8

    private const val DS_BANNER_POINTER = 0x68
    private const val DS_ICON_SIDE = 32
    private const val DS_TILES_OFFSET = 0x20
    private const val DS_PALETTE_OFFSET = 0x220
    private const val DS_BANNER_SIZE = 0x240
    private val DS_BANNER_VERSIONS = setOf(1, 2, 3, 0x103)

    private const val CONTAINER_MAGIC_OFFSET = 0x100
    private const val CARTRIDGE_MAGIC = "NCSD"
    private const val PROGRAM_MAGIC = "NCCH"
    private const val HOMEBREW_MAGIC = "3DSX"
    private const val METADATA_MAGIC = "SMDH"
    private const val FIRST_PARTITION_POINTER = 0x120
    private const val FILES_POINTER = 0x1A0
    private const val FILES_COUNT = 10
    private const val FILES_ENTRY_SIZE = 16
    private const val FILES_NAME_SIZE = 8
    private const val ICON_FILE_NAME = "icon"
    private const val HOMEBREW_HEADER_SIZE_OFFSET = 4
    private const val HOMEBREW_METADATA_POINTER = 0x20
    private const val METADATA_SIZE = 0x36C0
    private const val LARGE_ICON_SIDE = 48
    private const val LARGE_ICON_OFFSET = 0x24C0

    fun read(source: Source): Icon? {
        val header = source.read(0, HEADER_SIZE) ?: return null
        return when {
            header.hasText(CONTAINER_MAGIC_OFFSET, CARTRIDGE_MAGIC) ->
                readProgramIcon(source, header.uint(FIRST_PARTITION_POINTER) * BLOCK_SIZE)
            header.hasText(CONTAINER_MAGIC_OFFSET, PROGRAM_MAGIC) -> readProgramIcon(source, 0)
            header.hasText(0, HOMEBREW_MAGIC) -> readHomebrewIcon(source, header)
            else -> readDsIcon(source, header)
        }
    }

    private fun readDsIcon(
        source: Source,
        header: ByteArray,
    ): Icon? {
        val bannerOffset = header.uint(DS_BANNER_POINTER)
        if (bannerOffset < HEADER_SIZE) return null
        val banner = source.read(bannerOffset, DS_BANNER_SIZE) ?: return null
        if (banner.ushort(0) !in DS_BANNER_VERSIONS) return null
        val palette =
            IntArray(16) { index ->
                if (index == 0) 0 else fromBgr555(banner.ushort(DS_PALETTE_OFFSET + index * 2))
            }
        val pixels = IntArray(DS_ICON_SIDE * DS_ICON_SIDE)
        val tilesPerRow = DS_ICON_SIDE / TILE_SIDE
        for (index in pixels.indices) {
            val tile = index / (TILE_SIDE * TILE_SIDE)
            val inTile = index % (TILE_SIDE * TILE_SIDE)
            val packed = banner[DS_TILES_OFFSET + index / 2].toInt() and 0xFF
            val color = if (index % 2 == 0) packed and 0x0F else packed shr 4
            val x = (tile % tilesPerRow) * TILE_SIDE + inTile % TILE_SIDE
            val y = (tile / tilesPerRow) * TILE_SIDE + inTile / TILE_SIDE
            pixels[y * DS_ICON_SIDE + x] = palette[color]
        }
        return Icon(DS_ICON_SIDE, pixels).takeIf { pixels.any { it != 0 } }
    }

    private fun readProgramIcon(
        source: Source,
        programOffset: Long,
    ): Icon? {
        val program = source.read(programOffset, HEADER_SIZE) ?: return null
        if (!program.hasText(CONTAINER_MAGIC_OFFSET, PROGRAM_MAGIC)) return null
        val filesOffset = programOffset + program.uint(FILES_POINTER) * BLOCK_SIZE
        if (filesOffset <= programOffset) return null
        val files = source.read(filesOffset, HEADER_SIZE) ?: return null
        val entry =
            (0 until FILES_COUNT)
                .map { it * FILES_ENTRY_SIZE }
                .firstOrNull { files.hasText(it, ICON_FILE_NAME.padEnd(FILES_NAME_SIZE, '\u0000')) }
                ?: return null
        return readMetadataIcon(source, filesOffset + HEADER_SIZE + files.uint(entry + FILES_NAME_SIZE))
    }

    private fun readHomebrewIcon(
        source: Source,
        header: ByteArray,
    ): Icon? {
        if (header.ushort(HOMEBREW_HEADER_SIZE_OFFSET) <= HOMEBREW_METADATA_POINTER) return null
        return readMetadataIcon(source, header.uint(HOMEBREW_METADATA_POINTER))
    }

    private fun readMetadataIcon(
        source: Source,
        offset: Long,
    ): Icon? {
        val metadata = source.read(offset, METADATA_SIZE) ?: return null
        if (!metadata.hasText(0, METADATA_MAGIC)) return null
        val pixels = IntArray(LARGE_ICON_SIDE * LARGE_ICON_SIDE)
        val tilesPerRow = LARGE_ICON_SIDE / TILE_SIDE
        for (index in pixels.indices) {
            val tile = index / (TILE_SIDE * TILE_SIDE)
            val inTile = index % (TILE_SIDE * TILE_SIDE)
            val x = (tile % tilesPerRow) * TILE_SIDE + everySecondBit(inTile)
            val y = (tile / tilesPerRow) * TILE_SIDE + everySecondBit(inTile shr 1)
            pixels[y * LARGE_ICON_SIDE + x] = fromRgb565(metadata.ushort(LARGE_ICON_OFFSET + index * 2))
        }
        return Icon(LARGE_ICON_SIDE, pixels)
    }

    private fun everySecondBit(value: Int): Int =
        (value and 1) or (value shr 1 and 2) or (value shr 2 and 4)

    private fun fromBgr555(color: Int): Int =
        argb(
            red = (color and 0x1F) * 255 / 31,
            green = (color shr 5 and 0x1F) * 255 / 31,
            blue = (color shr 10 and 0x1F) * 255 / 31,
        )

    private fun fromRgb565(color: Int): Int =
        argb(
            red = (color shr 11 and 0x1F) * 255 / 31,
            green = (color shr 5 and 0x3F) * 255 / 63,
            blue = (color and 0x1F) * 255 / 31,
        )

    private fun argb(
        red: Int,
        green: Int,
        blue: Int,
    ): Int = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

    private fun ByteArray.hasText(
        offset: Int,
        text: String,
    ): Boolean = String(this, offset, text.length, Charsets.ISO_8859_1) == text

    private fun ByteArray.ushort(offset: Int): Int =
        ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).getShort(offset).toInt() and 0xFFFF

    private fun ByteArray.uint(offset: Int): Long =
        ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).getInt(offset).toLong() and 0xFFFFFFFFL
}
