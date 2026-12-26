package com.swordfish.lemuroid.lib.storage.scanner

import android.content.Context
import android.net.Uri
import com.swordfish.lemuroid.common.kotlin.ZipDirectoryEntry
import com.swordfish.lemuroid.common.kotlin.readZipDirectory
import java.io.FileInputStream
import java.nio.channels.FileChannel
import java.util.zip.Inflater

internal class JarReader private constructor(
    private val source: DiscSource,
    val fileSize: Long,
    val entries: List<ZipDirectoryEntry>,
) {
    fun findEntry(name: String): ZipDirectoryEntry? =
        entries.firstOrNull { it.name == name } ?: entries.firstOrNull { it.name.equals(name, ignoreCase = true) }

    fun hasEntry(name: String): Boolean = entries.any { it.name == name }

    fun read(
        entry: ZipDirectoryEntry,
        maxBytes: Int,
    ): ByteArray? {
        if (entry.size <= 0L || entry.compressedSize <= 0L || entry.compressedSize > fileSize) return null
        val header = source.read(entry.headerOffset, LOCAL_HEADER_SIZE) ?: return null
        if (header.readLittleEndianInt(0) != LOCAL_HEADER_MAGIC) return null
        val lengths = header.readLittleEndianInt(NAME_LENGTH_OFFSET)
        val dataOffset = entry.headerOffset + LOCAL_HEADER_SIZE + (lengths and 0xFFFFL) + (lengths ushr 16)
        val wantedSize = minOf(entry.size, maxBytes.toLong()).toInt()
        return when (entry.method) {
            METHOD_STORED -> source.read(dataOffset, minOf(wantedSize.toLong(), entry.compressedSize).toInt())
            METHOD_DEFLATED -> {
                val packedSize = minOf(entry.compressedSize, wantedSize.toLong() * 2 + PACKED_MARGIN).toInt()
                source.read(dataOffset, packedSize)?.let { inflate(it, wantedSize) }
            }
            else -> null
        }
    }

    private fun inflate(
        packed: ByteArray,
        size: Int,
    ): ByteArray? {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(packed)
            val result = ByteArray(size)
            var done = 0
            while (done < size) {
                val count = inflater.inflate(result, done, size - done)
                if (count <= 0) return null
                done += count
            }
            result
        } finally {
            inflater.end()
        }
    }

    companion object {
        private const val LOCAL_HEADER_SIZE = 30
        private const val LOCAL_HEADER_MAGIC = 0x04034b50L
        private const val NAME_LENGTH_OFFSET = 26
        private const val METHOD_STORED = 0
        private const val METHOD_DEFLATED = 8
        private const val PACKED_MARGIN = 1024L

        fun open(channel: FileChannel): JarReader? {
            val entries = readZipDirectory(channel)?.takeIf { it.isNotEmpty() } ?: return null
            return JarReader(FileDiscSource(channel), channel.size(), entries)
        }

        fun <T> use(
            context: Context,
            uri: Uri,
            block: (JarReader) -> T?,
        ): T? =
            context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { stream -> open(stream.channel)?.let(block) }
            }
    }
}
