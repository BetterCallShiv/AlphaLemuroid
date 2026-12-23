package com.swordfish.lemuroid.lib.storage.scanner

import java.nio.channels.FileChannel
import kotlin.math.ln
import kotlin.math.ln1p

object JavaScreenSize {
    private const val MAX_ENTRY_BYTES = 4 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 24L * 1024L * 1024L
    private const val PNG_HEADER_SIZE = 24
    private const val CLASS_MAGIC = 0xCAFEBABEL
    private const val PUSH_SHORT = 0x11.toByte()
    private const val MIDP1 = "MIDP-1.0"
    private const val TYPICAL_JAR_BYTES = 160_000.0
    private const val NARROW_PICTURES = 0.6
    private val VALID_SIDE = 64..1024
    private val USABLE_YEARS = 2000..2020

    private const val WEIGHT_WIDTH_IN_NAME = 5.1
    private const val WEIGHT_FULL_PICTURE = 1.9
    private const val WEIGHT_PICTURE_WIDTH = 1.1
    private const val WEIGHT_CODE_WIDTH = 0.4
    private const val WEIGHT_CODE_HEIGHT = 0.5
    private const val WEIGHT_NARROW_PICTURES = -0.5
    private const val CLOSE_SCORE = 0.5

    private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val SIZE_REGEX = Regex("(?<!\\d)(\\d{2,4})\\s?[xX*,]\\s?(\\d{2,4})(?!\\d)")
    private val NAMED_SIZE_REGEX = Regex("(?<!\\d)(\\d{2,3})[xX_*](\\d{2,3})(?!\\d)")
    private val VERSION_REGEX = Regex("[vV]?\\d+(?:\\.\\d+)+")
    private val NUMBER_REGEX = Regex("(?<!\\d)\\d{2,3}(?!\\d)")

    private val MANIFEST_SIZE_KEYS =
        listOf(
            "SEMC-Screen-Size",
            "Nokia-MIDlet-Original-Display-Size",
            "Nokia-MIDlet-Target-Display-Size",
            "MIDxlet-Application-Resolution",
            "MIDxlet-ScreenSize",
        )

    private val MANIFEST_SIDE_KEYS =
        listOf(
            "MPP-Width" to "MPP-Height",
            "LGE-MIDlet-TargetLCD-Width" to "LGE-MIDlet-TargetLCD-Height",
            "Gamelet-Width" to "Gamelet-Height",
        )

    data class Size(val width: Int, val height: Int) {
        override fun toString(): String = "${width}x$height"
    }

    private class Profile(
        width: Int,
        height: Int,
        val base: Double,
        val midp1: Double,
        val jarSize: Double,
        val until2003: Double,
        val in2004And2005: Double,
        val in2006: Double,
        val since2007: Double,
    ) {
        val size = Size(width, height)
    }

    private val PROFILES =
        listOf(
            Profile(240, 320, 2.9, -0.3, 0.3, -0.9, 0.4, 1.6, 1.9),
            Profile(176, 208, 3.5, 0.0, -0.3, 0.2, 0.5, 0.5, -0.2),
            Profile(128, 128, -0.9, 1.3, -1.7, 1.1, 0.8, 0.4, 0.1),
            Profile(176, 220, 1.9, -0.6, -0.5, -0.6, 1.0, 1.1, 0.4),
            Profile(128, 160, 0.4, -0.5, -0.7, 0.5, 0.3, -0.2, -0.3),
            Profile(96, 65, -1.2, 1.3, -1.3, 1.1, -0.2, -1.4, -0.5),
            Profile(132, 176, 0.4, 0.1, -0.2, -1.4, 0.7, 0.4, -0.7),
            Profile(208, 208, 0.6, -0.3, -0.1, -0.5, 0.9, 0.4, 0.3),
            Profile(320, 240, -0.3, 0.2, 0.7, -0.5, -0.8, -0.2, 1.4),
            Profile(240, 240, -0.6, 0.1, -0.3, -0.1, -0.7, -0.1, -0.1),
            Profile(176, 144, -0.8, 1.0, -0.2, 0.8, -0.2, -0.9, -1.1),
            Profile(360, 640, -0.8, -0.9, 2.0, -0.1, -0.3, -0.3, 0.1),
            Profile(352, 416, 0.3, 0.2, 0.9, -0.6, -0.2, 0.8, 0.4),
            Profile(640, 360, -0.8, -0.3, 1.9, -0.1, -0.3, -0.3, 0.1),
            Profile(240, 400, -1.0, -0.9, 0.4, -0.2, -0.5, -0.5, 0.3),
            Profile(128, 96, -1.2, 0.0, -0.7, 0.7, -0.2, -0.2, -1.0),
            Profile(95, 95, -1.2, 0.1, -1.5, 0.6, -0.9, -1.0, -0.7),
            Profile(480, 800, -0.9, -0.4, 1.2, -0.1, -0.3, -0.2, -0.3),
        )

    private val NAMED_SIZES =
        PROFILES.map { it.size }.toSet() +
            setOf(
                Size(120, 160),
                Size(160, 128),
                Size(176, 204),
                Size(208, 176),
                Size(220, 176),
                Size(240, 432),
                Size(320, 480),
                Size(400, 240),
                Size(480, 320),
                Size(480, 854),
                Size(800, 480),
            )

    private class Traces {
        val pictures = HashSet<Size>()
        val pictureWidths = HashMap<Int, Int>()
        val codeNumbers = IntArray(VALID_SIDE.last + 1)
    }

    fun detect(
        channel: FileChannel,
        filePath: String,
    ): String? {
        val jar = JarReader.open(channel) ?: return null
        val manifest = JavaScanner.readManifest(jar) ?: return null
        val size = findInManifest(manifest) ?: findInPath(filePath) ?: estimate(jar, manifest, filePath)
        return size.toString()
    }

    internal fun removeSizes(text: String): String =
        NAMED_SIZE_REGEX.replace(text) { if (toNamedSize(it) != null) " " else it.value }

    private fun findInManifest(manifest: JavaManifest): Size? =
        MANIFEST_SIZE_KEYS.firstNotNullOfOrNull { key ->
            manifest[key]?.let { SIZE_REGEX.find(it) }?.let { toSize(it) }?.takeIf { isValid(it) }
        } ?: MANIFEST_SIDE_KEYS.firstNotNullOfOrNull { (widthKey, heightKey) ->
            val width = manifest[widthKey]?.trim()?.toIntOrNull()
            val height = manifest[heightKey]?.trim()?.toIntOrNull()
            if (width != null && height != null) Size(width, height).takeIf { isValid(it) } else null
        }

    private fun findInPath(filePath: String): Size? =
        filePath.split('/', '\\', ':')
            .asReversed()
            .firstNotNullOfOrNull { segment ->
                NAMED_SIZE_REGEX.findAll(segment).firstNotNullOfOrNull { toNamedSize(it) }
            }

    private fun toNamedSize(match: MatchResult): Size? = toSize(match).takeIf { it in NAMED_SIZES }

    private fun toSize(match: MatchResult): Size = Size(match.groupValues[1].toInt(), match.groupValues[2].toInt())

    private fun isValid(size: Size): Boolean = size.width in VALID_SIDE && size.height in VALID_SIDE

    private fun estimate(
        jar: JarReader,
        manifest: JavaManifest,
        filePath: String,
    ): Size {
        val traces = collectTraces(jar)
        val widestPicture = traces.pictureWidths.keys.maxOrNull() ?: 0
        val fileName = filePath.substringAfterLast('/').substringBeforeLast('.')
        val nameNumbers = NUMBER_REGEX.findAll(VERSION_REGEX.replace(fileName, " ")).map { it.value.toInt() }.toSet()
        val isMidp1 = manifest[JavaManifest.KEY_PROFILE]?.contains(MIDP1) == true
        val jarSize = ln(jar.fileSize / TYPICAL_JAR_BYTES)
        val year = mostFrequentYear(jar)

        val scores = PROFILES.associate { profile ->
            val (width, height) = profile.size
            var score = profile.base + profile.jarSize * jarSize
            if (isMidp1) score += profile.midp1
            score +=
                when (year) {
                    in 2001..2003 -> profile.until2003
                    in 2004..2005 -> profile.in2004And2005
                    2006 -> profile.in2006
                    in 2007..USABLE_YEARS.last -> profile.since2007
                    else -> 0.0
                }
            if (width in nameNumbers) score += WEIGHT_WIDTH_IN_NAME
            if (profile.size in traces.pictures) score += WEIGHT_FULL_PICTURE
            score += WEIGHT_PICTURE_WIDTH * ln1p((traces.pictureWidths[width] ?: 0).toDouble())
            score += WEIGHT_CODE_WIDTH * ln1p(traces.codeNumbers[width].toDouble())
            score += WEIGHT_CODE_HEIGHT * ln1p(traces.codeNumbers[height].toDouble())
            if (widestPicture > 0 && widestPicture < width * NARROW_PICTURES) score += WEIGHT_NARROW_PICTURES
            profile.size to score
        }
        val bestScore = scores.values.max()
        return scores.filterValues { it >= bestScore - CLOSE_SCORE }.keys.maxBy { it.width * it.height }
    }

    private fun mostFrequentYear(jar: JarReader): Int? =
        jar.entries
            .map { it.year }
            .filter { it in USABLE_YEARS }
            .groupingBy { it }
            .eachCount()
            .entries
            .maxWithOrNull(compareBy({ it.value }, { -it.key }))
            ?.key

    private fun collectTraces(jar: JarReader): Traces {
        val traces = Traces()
        var totalBytes = 0L
        for (entry in jar.entries) {
            if (totalBytes >= MAX_TOTAL_BYTES) break
            val data = jar.read(entry, MAX_ENTRY_BYTES) ?: continue
            totalBytes += data.size
            if (data.size >= Int.SIZE_BYTES && readBigEndianInt(data, 0) == CLASS_MAGIC) {
                countCodeNumbers(data, traces)
            } else {
                collectPictures(data, traces)
            }
        }
        return traces
    }

    private fun countCodeNumbers(
        data: ByteArray,
        traces: Traces,
    ) {
        for (i in 0 until data.size - 2) {
            if (data[i] != PUSH_SHORT) continue
            val value = (data[i + 1].toInt() shl 8) or (data[i + 2].toInt() and 0xFF)
            if (value in VALID_SIDE) traces.codeNumbers[value]++
        }
    }

    private fun collectPictures(
        data: ByteArray,
        traces: Traces,
    ) {
        for (i in 0..data.size - PNG_HEADER_SIZE) {
            if (data[i] != PNG_SIGNATURE[0] || !isPngAt(data, i)) continue
            val width = readBigEndianInt(data, i + 16).toInt()
            val height = readBigEndianInt(data, i + 20).toInt()
            if (width !in 1..Short.MAX_VALUE || height !in 1..Short.MAX_VALUE) continue
            traces.pictures.add(Size(width, height))
            traces.pictureWidths[width] = (traces.pictureWidths[width] ?: 0) + 1
        }
    }

    private fun isPngAt(
        data: ByteArray,
        offset: Int,
    ): Boolean {
        for (i in PNG_SIGNATURE.indices) {
            if (data[offset + i] != PNG_SIGNATURE[i]) return false
        }
        return true
    }

    private fun readBigEndianInt(
        data: ByteArray,
        offset: Int,
    ): Long =
        ((data[offset].toLong() and 0xFFL) shl 24) or
            ((data[offset + 1].toLong() and 0xFFL) shl 16) or
            ((data[offset + 2].toLong() and 0xFFL) shl 8) or
            (data[offset + 3].toLong() and 0xFFL)
}
