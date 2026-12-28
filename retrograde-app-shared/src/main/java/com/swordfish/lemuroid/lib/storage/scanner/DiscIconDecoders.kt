package com.swordfish.lemuroid.lib.storage.scanner

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.hypot

object DiscIconDecoders {
    class DecodedIcon(
        val width: Int,
        val height: Int,
        val pixels: IntArray,
    )

    private const val PVR_MAX_SIDE = 512
    private const val PVR_VQ_CODEBOOK_BYTES = 2048
    private const val GBIX_MAX_PAYLOAD = 64L
    private const val DISC_MAX_RADIUS = 0.51f
    private const val DISC_MIN_RADIUS = 0.4f
    private const val DISC_MIN_HOLE_RADIUS = 0.03f
    private const val DISC_COLOR_TOLERANCE = 16
    private val GBIX_MAGIC = "GBIX".toByteArray(Charsets.US_ASCII)
    private val PVRT_MAGIC = "PVRT".toByteArray(Charsets.US_ASCII)

    private const val GC_HEADER_SIZE = 0x440
    private const val GC_MAGIC_OFFSET = 0x1C
    private const val GC_FST_OFFSET_FIELD = 0x424
    private const val GC_FST_SIZE_FIELD = 0x428
    private const val GC_MAX_FST_BYTES = 4L * 1024L * 1024L
    private const val GC_BNR_WIDTH = 96
    private const val GC_BNR_HEIGHT = 32
    private const val GC_BNR_IMAGE_OFFSET = 0x20
    private const val GC_BNR_MIN_SIZE = GC_BNR_IMAGE_OFFSET + GC_BNR_WIDTH * GC_BNR_HEIGHT * 2
    private val GC_DISC_MAGIC = byteArrayOf(0xC2.toByte(), 0x33, 0x9F.toByte(), 0x3D)
    private val BNR1_MAGIC = "BNR1".toByteArray(Charsets.US_ASCII)
    private val BNR2_MAGIC = "BNR2".toByteArray(Charsets.US_ASCII)

    private const val WII_BANNER_OFFSET = 0xA0
    private const val WII_BANNER_WIDTH = 192
    private const val WII_BANNER_HEIGHT = 64
    private const val WII_BANNER_END = WII_BANNER_OFFSET + WII_BANNER_WIDTH * WII_BANNER_HEIGHT * 2
    private const val WII_ICON_OFFSET = 0x60A0
    private const val WII_ICON_WIDTH = 48
    private const val WII_ICON_HEIGHT = 48
    const val WII_BANNER_READ_LIMIT = WII_ICON_OFFSET + WII_ICON_WIDTH * WII_ICON_HEIGHT * 2
    private val WIBN_MAGIC = "WIBN".toByteArray(Charsets.US_ASCII)

    fun decodePvr(bytes: ByteArray): DecodedIcon? {
        val pvrtOffset = findPvrtOffset(bytes) ?: return null
        if (pvrtOffset + 16 > bytes.size) return null

        val pf = bytes[pvrtOffset + 8].toInt() and 0xFF
        if (pf !in 0..2) return null
        val df = bytes[pvrtOffset + 9].toInt() and 0xFF
        val width = readUShortLE(bytes, pvrtOffset + 12)
        val height = readUShortLE(bytes, pvrtOffset + 14)
        if (width !in 1..PVR_MAX_SIDE || height !in 1..PVR_MAX_SIDE) return null

        val dataOffset = pvrtOffset + 16
        val dataLen = bytes.size - dataOffset
        if (dataLen <= 0) return null

        val pixels =
            when (df) {
                3, 4 -> decodePvrVq(bytes, dataOffset, dataLen, width, height, pf, hasMipmaps = df == 4)
                1 -> decodePvrTwiddled(bytes, dataOffset, dataLen, width, height, pf, mipmapPadding = null)
                2 -> decodePvrTwiddled(bytes, dataOffset, dataLen, width, height, pf, mipmapPadding = 2)
                18 -> decodePvrTwiddled(bytes, dataOffset, dataLen, width, height, pf, mipmapPadding = 6)
                9 -> decodePvrRectangle(bytes, dataOffset, dataLen, width, height, pf)
                else -> null
            } ?: return null

        cutOutDisc(pixels, width, height)
        return DecodedIcon(width, height, pixels).takeIf { hasVisiblePixels(pixels) }
    }

    private fun cutOutDisc(
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        if (width != height || pixels.any { (it ushr 24) != 0xFF }) return
        val background = pixels[0]
        val center = (width - 1) / 2f
        var innerRadius = Float.MAX_VALUE
        var outerRadius = 0f
        val distances = FloatArray(pixels.size)
        for (index in pixels.indices) {
            val distance = hypot(index % width - center, index / width - center)
            distances[index] = distance
            if (!isSimilarColor(pixels[index], background)) {
                innerRadius = minOf(innerRadius, distance)
                outerRadius = maxOf(outerRadius, distance)
            }
        }
        if (outerRadius > width * DISC_MAX_RADIUS || outerRadius < width * DISC_MIN_RADIUS) return
        val holeRadius = if (innerRadius >= width * DISC_MIN_HOLE_RADIUS) innerRadius else 0f
        for (index in pixels.indices) {
            if (distances[index] > outerRadius || distances[index] < holeRadius) pixels[index] = 0
        }
    }

    private fun isSimilarColor(
        first: Int,
        second: Int,
    ): Boolean =
        abs((first shr 16 and 0xFF) - (second shr 16 and 0xFF)) <= DISC_COLOR_TOLERANCE &&
            abs((first shr 8 and 0xFF) - (second shr 8 and 0xFF)) <= DISC_COLOR_TOLERANCE &&
            abs((first and 0xFF) - (second and 0xFF)) <= DISC_COLOR_TOLERANCE

    internal fun readGameCubeOpeningBnr(
        source: DiscSource,
        fileSize: Long,
    ): DecodedIcon? {
        if (fileSize < GC_HEADER_SIZE) return null
        val header = source.read(0L, GC_HEADER_SIZE) ?: return null
        if (header.size < GC_HEADER_SIZE || !matchesAt(header, GC_MAGIC_OFFSET, GC_DISC_MAGIC)) return null

        val fstOffset = readUInt32BE(header, GC_FST_OFFSET_FIELD)
        val fstSize = readUInt32BE(header, GC_FST_SIZE_FIELD)
        if (fstOffset < GC_HEADER_SIZE.toLong() ||
            fstSize !in 12L..GC_MAX_FST_BYTES ||
            fstOffset + fstSize > fileSize
        ) {
            return null
        }

        val fst = source.read(fstOffset, fstSize.toInt()) ?: return null
        if (fst.size < fstSize.toInt()) return null
        val entryCount = readUInt32BE(fst, 8)
        if (entryCount < 1L || entryCount * 12L > fst.size.toLong()) return null

        val stringTableStart = (entryCount * 12L).toInt()
        for (i in 1 until entryCount.toInt()) {
            val entryPos = i * 12
            val flagsAndName = readUInt32BE(fst, entryPos)
            if ((flagsAndName ushr 24) != 0L) continue
            val nameOffset = (flagsAndName and 0x00FFFFFFL).toInt()
            val strStart = stringTableStart + nameOffset
            if (strStart < stringTableStart || strStart >= fst.size) continue
            val strEnd = findZeroByte(fst, strStart, minOf(fst.size, strStart + 256))
            if (strEnd <= strStart) continue
            val name = String(fst, strStart, strEnd - strStart, Charsets.ISO_8859_1)
            if (!name.equals("opening.bnr", ignoreCase = true)) continue

            val bnrOffset = readUInt32BE(fst, entryPos + 4)
            val bnrSize = readUInt32BE(fst, entryPos + 8)
            if (bnrOffset < GC_HEADER_SIZE.toLong() ||
                bnrSize < GC_BNR_MIN_SIZE.toLong() ||
                bnrOffset + GC_BNR_MIN_SIZE.toLong() > fileSize
            ) {
                return null
            }
            val bnr = source.read(bnrOffset, GC_BNR_MIN_SIZE) ?: return null
            if (bnr.size < GC_BNR_MIN_SIZE) return null
            if (!matchesAt(bnr, 0, BNR1_MAGIC) && !matchesAt(bnr, 0, BNR2_MAGIC)) return null
            val pixels = decodeRgb5a3Tiles(bnr, GC_BNR_IMAGE_OFFSET, GC_BNR_WIDTH, GC_BNR_HEIGHT) ?: return null
            return DecodedIcon(GC_BNR_WIDTH, GC_BNR_HEIGHT, pixels).takeIf { hasVisiblePixels(pixels) }
        }
        return null
    }

    fun decodeWiiBanner(bytes: ByteArray): DecodedIcon? {
        if (bytes.size < WII_BANNER_END || !matchesAt(bytes, 0, WIBN_MAGIC)) return null
        if (bytes.size >= WII_BANNER_READ_LIMIT) {
            val iconPixels = decodeRgb5a3Tiles(bytes, WII_ICON_OFFSET, WII_ICON_WIDTH, WII_ICON_HEIGHT)
            if (iconPixels != null && hasVisiblePixels(iconPixels)) {
                return DecodedIcon(WII_ICON_WIDTH, WII_ICON_HEIGHT, iconPixels)
            }
        }
        val bannerPixels = decodeRgb5a3Tiles(bytes, WII_BANNER_OFFSET, WII_BANNER_WIDTH, WII_BANNER_HEIGHT)
            ?: return null
        return DecodedIcon(WII_BANNER_WIDTH, WII_BANNER_HEIGHT, bannerPixels).takeIf { hasVisiblePixels(bannerPixels) }
    }

    private fun findPvrtOffset(bytes: ByteArray): Int? {
        if (matchesAt(bytes, 0, PVRT_MAGIC)) return 0
        if (!matchesAt(bytes, 0, GBIX_MAGIC) || bytes.size < 12) return null
        val gbixSize = bytes.readLittleEndianInt(4)
        if (gbixSize > GBIX_MAX_PAYLOAD) return null
        val pvrtOffset = 8 + gbixSize.toInt()
        if (matchesAt(bytes, pvrtOffset, PVRT_MAGIC)) return pvrtOffset
        if (gbixSize == 4L && matchesAt(bytes, pvrtOffset + 4, PVRT_MAGIC)) return pvrtOffset + 4
        return null
    }

    private fun decodePvrVq(
        bytes: ByteArray,
        dataOffset: Int,
        dataLen: Int,
        width: Int,
        height: Int,
        pf: Int,
        hasMipmaps: Boolean,
    ): IntArray? {
        if (width != height || width < 2 || !isPowerOfTwo(width)) return null
        var ix = PVR_VQ_CODEBOOK_BYTES
        if (hasMipmaps) {
            ix += 1
            var side = 2
            while (side < width) {
                val half = side / 2
                ix += half * half
                side = side shl 1
            }
        }
        val halfW = width / 2
        val halfH = height / 2
        if (ix + halfW * halfH > dataLen) return null

        val codebook = IntArray(256 * 4)
        for (i in 0 until 256) {
            val entryBase = dataOffset + i * 8
            val outBase = i * 4
            for (k in 0 until 4) {
                codebook[outBase + k] = decodePvrColor(readUShortLE(bytes, entryBase + k * 2), pf)
            }
        }

        val pixels = IntArray(width * height)
        val indexBase = dataOffset + ix
        for (y in 0 until halfH) {
            val row0 = (2 * y) * width
            val row1 = (2 * y + 1) * width
            for (x in 0 until halfW) {
                val codeIndex = (bytes[indexBase + twiddle(x, y)].toInt() and 0xFF) * 4
                val col0 = 2 * x
                pixels[row0 + col0] = codebook[codeIndex]
                pixels[row1 + col0] = codebook[codeIndex + 1]
                pixels[row0 + col0 + 1] = codebook[codeIndex + 2]
                pixels[row1 + col0 + 1] = codebook[codeIndex + 3]
            }
        }
        return pixels
    }

    private fun decodePvrTwiddled(
        bytes: ByteArray,
        dataOffset: Int,
        dataLen: Int,
        width: Int,
        height: Int,
        pf: Int,
        mipmapPadding: Int?,
    ): IntArray? {
        if (width != height || !isPowerOfTwo(width)) return null
        var ix = 0
        if (mipmapPadding != null) {
            ix = mipmapPadding
            var side = 1
            while (side < width) {
                ix += 2 * side * side
                side = side shl 1
            }
        }
        if (ix + 2 * width * height > dataLen) return null

        val pixels = IntArray(width * height)
        val pixelBase = dataOffset + ix
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val raw = readUShortLE(bytes, pixelBase + 2 * twiddle(x, y))
                pixels[row + x] = decodePvrColor(raw, pf)
            }
        }
        return pixels
    }

    private fun decodePvrRectangle(
        bytes: ByteArray,
        dataOffset: Int,
        dataLen: Int,
        width: Int,
        height: Int,
        pf: Int,
    ): IntArray? {
        if (2 * width * height > dataLen) return null
        val pixels = IntArray(width * height)
        var pos = dataOffset
        for (i in pixels.indices) {
            pixels[i] = decodePvrColor(readUShortLE(bytes, pos), pf)
            pos += 2
        }
        return pixels
    }

    private fun decodePvrColor(
        v: Int,
        pf: Int,
    ): Int =
        when (pf) {
            0 -> {
                val a = if ((v ushr 15) != 0) 255 else 0
                val r = ((v ushr 10) and 31) * 255 / 31
                val g = ((v ushr 5) and 31) * 255 / 31
                val b = (v and 31) * 255 / 31
                (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            1 -> {
                val r = ((v ushr 11) and 31) * 255 / 31
                val g = ((v ushr 5) and 63) * 255 / 63
                val b = (v and 31) * 255 / 31
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            2 -> {
                val a = ((v ushr 12) and 15) * 17
                val r = ((v ushr 8) and 15) * 17
                val g = ((v ushr 4) and 15) * 17
                val b = (v and 15) * 17
                (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            else -> 0
        }

    private fun twiddle(
        x: Int,
        y: Int,
    ): Int {
        var r = 0
        for (b in 0 until 10) {
            r = r or (((y ushr b) and 1) shl (2 * b)) or (((x ushr b) and 1) shl (2 * b + 1))
        }
        return r
    }

    private fun decodeRgb5a3Tiles(
        data: ByteArray,
        offset: Int,
        width: Int,
        height: Int,
    ): IntArray? {
        if (width <= 0 || height <= 0 || width % 4 != 0 || height % 4 != 0) return null
        val needed = width * height * 2
        if (offset < 0 || offset + needed > data.size) return null
        val pixels = IntArray(width * height)
        var pos = offset
        var ty = 0
        while (ty < height) {
            var tx = 0
            while (tx < width) {
                for (y in 0 until 4) {
                    val row = (ty + y) * width + tx
                    for (x in 0 until 4) {
                        val v = ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
                        pixels[row + x] = decodeRgb5a3(v)
                        pos += 2
                    }
                }
                tx += 4
            }
            ty += 4
        }
        return pixels
    }

    private fun decodeRgb5a3(v: Int): Int =
        if ((v and 0x8000) != 0) {
            val r5 = (v ushr 10) and 31
            val g5 = (v ushr 5) and 31
            val b5 = v and 31
            val r = (r5 shl 3) or (r5 ushr 2)
            val g = (g5 shl 3) or (g5 ushr 2)
            val b = (b5 shl 3) or (b5 ushr 2)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        } else {
            val a3 = (v ushr 12) and 7
            val a = (a3 shl 5) or (a3 shl 2) or (a3 ushr 1)
            val r = ((v ushr 8) and 15) * 17
            val g = ((v ushr 4) and 15) * 17
            val b = (v and 15) * 17
            (a shl 24) or (r shl 16) or (g shl 8) or b
        }

    private fun hasVisiblePixels(pixels: IntArray): Boolean = pixels.any { (it ushr 24) != 0 }

    private fun isPowerOfTwo(value: Int): Boolean = value > 0 && (value and (value - 1)) == 0

    private fun readUShortLE(
        bytes: ByteArray,
        offset: Int,
    ): Int = (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readUInt32BE(
        bytes: ByteArray,
        offset: Int,
    ): Long = ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL

    private fun findZeroByte(
        bytes: ByteArray,
        start: Int,
        end: Int,
    ): Int {
        for (i in start until end) {
            if (bytes[i] == 0.toByte()) return i
        }
        return -1
    }

    private fun matchesAt(
        bytes: ByteArray,
        offset: Int,
        expected: ByteArray,
    ): Boolean {
        if (offset < 0 || offset + expected.size > bytes.size) return false
        for (i in expected.indices) {
            if (bytes[offset + i] != expected[i]) return false
        }
        return true
    }
}
