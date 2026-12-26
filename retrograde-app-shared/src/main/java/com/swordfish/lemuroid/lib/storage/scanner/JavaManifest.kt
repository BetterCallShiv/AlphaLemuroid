package com.swordfish.lemuroid.lib.storage.scanner

import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

internal class JavaManifest private constructor(private val fields: Map<String, String?>) {
    operator fun get(key: String): String? = fields[key.lowercase()]

    val mainClassEntry: String?
        get() = classEntryOf(1)

    val iconEntries: List<String>
        get() =
            (listOf(this[KEY_ICON]) + midletNumbers.map { iconOf(it) })
                .mapNotNull { it?.trim()?.trimStart('/')?.takeIf { name -> name.isNotEmpty() } }

    val midletNumbers: List<Int>
        get() = fields.keys.mapNotNull { MIDLET_KEY_REGEX.matchEntire(it)?.groupValues?.get(1)?.toInt() }.sorted()

    fun classEntryOf(midletNumber: Int): String? =
        this["$KEY_MIDLET_PREFIX$midletNumber"]
            ?.split(',', limit = 3)
            ?.getOrNull(2)
            ?.trim()
            ?.removePrefix("/")
            ?.takeIf { it.isNotEmpty() }
            ?.let { "${it.replace('.', '/')}.class" }

    fun nameOf(midletNumber: Int): String? = this["$KEY_MIDLET_PREFIX$midletNumber"]?.substringBefore(',')

    private fun iconOf(midletNumber: Int): String? =
        this["$KEY_MIDLET_PREFIX$midletNumber"]?.split(',', limit = 3)?.getOrNull(1)

    companion object {
        const val ENTRY_NAME = "META-INF/MANIFEST.MF"
        const val MAX_SIZE = 65535
        const val KEY_FIRST_MIDLET = "MIDlet-1"
        private const val KEY_MIDLET_PREFIX = "MIDlet-"
        const val KEY_NAME = "MIDlet-Name"
        const val KEY_VENDOR = "MIDlet-Vendor"
        const val KEY_ICON = "MIDlet-Icon"
        const val KEY_PROFILE = "MicroEdition-Profile"
        const val KEY_JAR_URL = "MIDlet-Jar-URL"
        const val KEY_JAR_SIZE = "MIDlet-Jar-Size"

        private val MIDLET_KEY_REGEX = Regex("midlet-([1-9]\\d{0,2})")
        private const val LINE_FEED = '\n'.code.toByte()
        private const val CARRIAGE_RETURN = '\r'.code.toByte()
        private const val COLON = ':'.code.toByte()
        private const val SPACE = ' '.code.toByte()
        private const val REPLACED_CHARACTER = '\uFFFD'
        private val UTF8_MARK = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

        fun parse(bytes: ByteArray): JavaManifest {
            val lines = ArrayList<ByteArray>()
            var start = if (bytes.copyOf(UTF8_MARK.size).contentEquals(UTF8_MARK)) UTF8_MARK.size else 0
            while (start < bytes.size) {
                var end = start
                while (end < bytes.size && bytes[end] != LINE_FEED && bytes[end] != CARRIAGE_RETURN) end++
                if (end > start) {
                    if (bytes[start] == SPACE && lines.isNotEmpty()) {
                        lines[lines.lastIndex] = lines.last() + bytes.copyOfRange(start + 1, end)
                    } else {
                        lines.add(bytes.copyOfRange(start, end))
                    }
                }
                start = end + 1
            }

            val fields = HashMap<String, String?>()
            for (line in lines) {
                val colon = line.indexOf(COLON)
                if (colon <= 0) continue
                val key = String(line, 0, colon, Charsets.ISO_8859_1).trim().lowercase()
                if (key !in fields) {
                    val value = line.copyOfRange(colon + 1, line.size)
                    fields[key] = decode(value) ?: value.takeIf { MIDLET_KEY_REGEX.matches(key) }?.let(::decodeAscii)
                    if (fields[key] == null) {
                        Timber.d("Java manifest: ignored %s, it is not valid UTF-8", key)
                    } else if (REPLACED_CHARACTER in fields[key].orEmpty()) {
                        Timber.d("Java manifest: %s is not valid UTF-8, only its ASCII part is used", key)
                    }
                }
            }
            return JavaManifest(fields)
        }

        private fun decodeAscii(bytes: ByteArray): String = String(bytes, Charsets.US_ASCII).trimStart()

        private fun decode(bytes: ByteArray): String? =
            try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().trimStart()
            } catch (_: CharacterCodingException) {
                null
            }
    }
}
