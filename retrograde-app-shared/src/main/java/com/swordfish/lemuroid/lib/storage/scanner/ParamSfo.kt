package com.swordfish.lemuroid.lib.storage.scanner

object ParamSfo {
    const val MAX_SIZE = 64 * 1024

    private const val HEADER_SIZE = 0x14
    private const val INDEX_ENTRY_SIZE = 0x10
    private const val FORMAT_UTF8_SPECIAL = 0x0004L
    private const val FORMAT_UTF8 = 0x0204L
    private const val KEY_TITLE_ID = "TITLE_ID"
    private const val KEY_TITLE = "TITLE"
    private const val KEY_SHORT_TITLE = "STITLE"
    private const val KEY_CATEGORY = "CATEGORY"
    private val KEYS = setOf(KEY_TITLE_ID, KEY_TITLE, KEY_SHORT_TITLE, KEY_CATEGORY)
    private val MAGIC = byteArrayOf(0x00, 0x50, 0x53, 0x46)
    private val TITLE_ID_REGEX = Regex("[A-Z0-9]{9}")
    private val WHITESPACE_REGEX = Regex("\\s+")

    data class Info(
        val titleId: String?,
        val title: String?,
        val category: String?,
    ) {
        val isUpdate: Boolean
            get() = category?.contains("gp", ignoreCase = true) == true

        val isAdditionalContent: Boolean
            get() = category?.contains("ac", ignoreCase = true) == true

        val isGame: Boolean
            get() = !isUpdate && !isAdditionalContent
    }

    fun isTitleId(value: String?): Boolean = value != null && TITLE_ID_REGEX.matches(value)

    fun parse(bytes: ByteArray): Info? {
        if (bytes.size < HEADER_SIZE || bytes.size > MAX_SIZE) return null
        for (i in MAGIC.indices) {
            if (bytes[i] != MAGIC[i]) return null
        }

        val keyTable = readUInt32LE(bytes, 0x08)
        val dataTable = readUInt32LE(bytes, 0x0C)
        val count = readUInt32LE(bytes, 0x10)
        if (keyTable >= bytes.size || dataTable > bytes.size) return null
        if (count > (bytes.size - HEADER_SIZE) / INDEX_ENTRY_SIZE) return null

        val values = HashMap<String, String>()
        for (i in 0 until count.toInt()) {
            val entry = HEADER_SIZE + i * INDEX_ENTRY_SIZE
            val format = readUInt16LE(bytes, entry + 2)
            if (format != FORMAT_UTF8 && format != FORMAT_UTF8_SPECIAL) continue
            val key = readCString(bytes, keyTable + readUInt16LE(bytes, entry)) ?: continue
            if (key !in KEYS) continue
            val length = readUInt32LE(bytes, entry + 4)
            val dataOffset = dataTable + readUInt32LE(bytes, entry + 0x0C)
            if (dataOffset + length > bytes.size) continue
            values[key] =
                String(bytes, dataOffset.toInt(), length.toInt(), Charsets.UTF_8)
                    .substringBefore('\u0000')
        }

        val titleId = values[KEY_TITLE_ID]?.trim()?.takeIf { isTitleId(it) }
        val title = cleanTitle(values[KEY_TITLE]) ?: cleanTitle(values[KEY_SHORT_TITLE])
        val category = values[KEY_CATEGORY]?.trim()?.takeIf { it.isNotEmpty() }
        if (titleId == null && title == null && category == null) return null
        return Info(titleId, title, category)
    }

    private fun cleanTitle(value: String?): String? = value?.replace(WHITESPACE_REGEX, " ")?.trim()?.takeIf { it.isNotEmpty() }

    private fun readCString(
        bytes: ByteArray,
        offset: Long,
    ): String? {
        if (offset < 0L || offset >= bytes.size) return null
        val start = offset.toInt()
        var end = start
        while (end < bytes.size && bytes[end] != 0.toByte()) end++
        if (end == bytes.size) return null
        return String(bytes, start, end - start, Charsets.US_ASCII)
    }

    private fun readUInt16LE(
        bytes: ByteArray,
        offset: Int,
    ): Long {
        return (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8)
    }

    private fun readUInt32LE(
        bytes: ByteArray,
        offset: Int,
    ): Long {
        return readUInt16LE(bytes, offset) or (readUInt16LE(bytes, offset + 2) shl 16)
    }
}
