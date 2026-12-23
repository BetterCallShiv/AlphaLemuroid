package com.swordfish.lemuroid.lib.storage.scanner

import timber.log.Timber
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.zip.Inflater

internal interface DiscSource {
    fun read(
        offset: Long,
        size: Int,
    ): ByteArray?
}

internal class FileDiscSource(private val channel: FileChannel) : DiscSource {
    override fun read(
        offset: Long,
        size: Int,
    ): ByteArray? {
        if (offset < 0L || size <= 0) return null
        val buffer = ByteBuffer.allocate(size)
        while (buffer.hasRemaining()) {
            val count = channel.read(buffer, offset + buffer.position())
            if (count <= 0) return null
        }
        return buffer.array()
    }

    companion object {
        fun from(inputStream: InputStream): FileDiscSource? {
            return (inputStream as? FileInputStream)?.channel?.let { FileDiscSource(it) }
        }
    }
}

internal class StreamDiscSource(
    private val head: ByteArray,
    private val stream: InputStream,
    private var position: Long,
) : DiscSource {
    override fun read(
        offset: Long,
        size: Int,
    ): ByteArray? {
        if (offset < 0L || size <= 0 || offset + size > MAX_OFFSET) {
            Timber.d("StreamDiscSource out of range (offset=%d, size=%d, max=%d)", offset, size, MAX_OFFSET)
            return null
        }
        if (offset + size <= head.size) {
            return head.copyOfRange(offset.toInt(), offset.toInt() + size)
        }
        if (offset < position) {
            Timber.d("StreamDiscSource cannot seek backward (offset=%d, pos=%d)", offset, position)
            return null
        }

        val scratch = ByteArray(SCRATCH_SIZE)
        while (position < offset) {
            val count = stream.read(scratch, 0, minOf(scratch.size.toLong(), offset - position).toInt())
            if (count <= 0) return null
            position += count
        }

        val result = ByteArray(size)
        var done = 0
        while (done < size) {
            val count = stream.read(result, done, size - done)
            if (count <= 0) return null
            done += count
            position += count
        }
        return result
    }

    companion object {
        private const val MAX_OFFSET = 4L * 1024L * 1024L
        private const val SCRATCH_SIZE = 16 * 1024
    }
}

internal class CompressedDiscSource private constructor(
    private val source: DiscSource,
    private val isLz4: Boolean,
    private val indexOffset: Long,
    private val blockSize: Int,
    private val totalBytes: Long,
    private val align: Int,
) : DiscSource {
    override fun read(
        offset: Long,
        size: Int,
    ): ByteArray? {
        if (offset < 0L || size <= 0) return null
        val result = ByteArray(size)
        var done = 0
        while (done < size) {
            val position = offset + done
            val block = readBlock(position / blockSize) ?: return null
            val start = (position % blockSize).toInt()
            if (start >= block.size) return null
            val count = minOf(size - done, block.size - start)
            block.copyInto(result, done, start, start + count)
            done += count
        }
        return result
    }

    private fun readBlock(index: Long): ByteArray? {
        val unpackedSize = minOf(blockSize.toLong(), totalBytes - index * blockSize).toInt()
        if (unpackedSize <= 0) return null
        val entries = source.read(indexOffset + index * INDEX_ENTRY_SIZE, INDEX_ENTRY_SIZE * 2) ?: return null
        val entry = entries.readLittleEndianInt(0)
        val start = (entry and OFFSET_MASK) shl align
        val length = ((entries.readLittleEndianInt(INDEX_ENTRY_SIZE) and OFFSET_MASK) shl align) - start
        val isStored = (entry and STORED_FLAG) != 0L
        if (length <= 0L || length > blockSize * 2L || (isStored && length < unpackedSize)) {
            Timber.w(
                "CompressedDiscSource invalid block %d (length=%d, blockSize=%d, stored=%s)",
                index,
                length,
                blockSize,
                isStored,
            )
            return null
        }

        val packed = source.read(start, length.toInt()) ?: return null
        return when {
            isStored -> packed.copyOf(unpackedSize)
            isLz4 -> Lz4Block.decode(packed, unpackedSize)
            else -> inflate(packed, unpackedSize)
        }
    }

    private fun inflate(
        packed: ByteArray,
        unpackedSize: Int,
    ): ByteArray? {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(packed)
            val result = ByteArray(unpackedSize)
            var done = 0
            while (done < unpackedSize) {
                val count = inflater.inflate(result, done, unpackedSize - done)
                if (count <= 0) return null
                done += count
            }
            result
        } finally {
            inflater.end()
        }
    }

    companion object {
        private const val HEADER_SIZE = 24
        private const val MAX_HEADER_SIZE = 4096
        private const val INDEX_ENTRY_SIZE = 4
        private const val STORED_FLAG = 0x80000000L
        private const val OFFSET_MASK = 0x7FFFFFFFL
        private const val MAX_ALIGN = 15
        private val BLOCK_SIZE_RANGE = 512..65536
        private val CSO_MAGIC = "CISO".toByteArray(Charsets.US_ASCII)
        private val ZSO_MAGIC = "ZISO".toByteArray(Charsets.US_ASCII)

        fun open(source: DiscSource): CompressedDiscSource? {
            val header = source.read(0L, HEADER_SIZE) ?: return null
            val magic = header.copyOf(CSO_MAGIC.size)
            val isLz4 = magic.contentEquals(ZSO_MAGIC)
            if (!isLz4 && !magic.contentEquals(CSO_MAGIC)) return null

            val headerSize = header.readLittleEndianInt(4)
            val totalBytes = header.readLittleEndianInt(8) or (header.readLittleEndianInt(12) shl 32)
            val blockSize = header.readLittleEndianInt(16)
            val version = header[20].toInt() and 0xFF
            val align = header[21].toInt() and 0xFF
            if (blockSize !in BLOCK_SIZE_RANGE || totalBytes <= 0L || version > 1 ||
                align > MAX_ALIGN || headerSize > MAX_HEADER_SIZE
            ) {
                Timber.w(
                    "Rejected %s header (version=%d, blockSize=%d, totalBytes=%d, align=%d, headerSize=%d)",
                    if (isLz4) "ZSO" else "CSO",
                    version,
                    blockSize,
                    totalBytes,
                    align,
                    headerSize,
                )
                return null
            }
            return CompressedDiscSource(
                source = source,
                isLz4 = isLz4,
                indexOffset = maxOf(headerSize, HEADER_SIZE.toLong()),
                blockSize = blockSize.toInt(),
                totalBytes = totalBytes,
                align = align,
            )
        }
    }
}

internal object Lz4Block {
    private const val MIN_MATCH = 4
    private const val LONG_LENGTH = 15
    private const val MAX_LENGTH = 1 shl 20

    fun decode(
        source: ByteArray,
        targetSize: Int,
    ): ByteArray? {
        val target = ByteArray(targetSize)
        var read = 0
        var written = 0

        fun readLength(start: Int): Int {
            var length = start
            if (start != LONG_LENGTH) return length
            while (read < source.size) {
                val value = source[read++].toInt() and 0xFF
                length += value
                if (length > MAX_LENGTH) return -1
                if (value != 0xFF) return length
            }
            return -1
        }

        while (read < source.size && written < targetSize) {
            val token = source[read++].toInt() and 0xFF
            val storedLiterals = readLength(token ushr 4)
            val literals = minOf(storedLiterals, targetSize - written)
            if (literals < 0 || literals > source.size - read) return null
            source.copyInto(target, written, read, read + literals)
            read += literals
            written += literals
            if (written == targetSize) break

            if (source.size - read < 2) return null
            val distance = (source[read].toInt() and 0xFF) or ((source[read + 1].toInt() and 0xFF) shl 8)
            read += 2
            val matchBase = readLength(token and LONG_LENGTH)
            if (matchBase < 0 || distance == 0 || distance > written) return null
            val matchEnd = minOf(written + matchBase + MIN_MATCH, targetSize)
            while (written < matchEnd) {
                target[written] = target[written - distance]
                written++
            }
        }
        return target.takeIf { written == targetSize }
    }
}

internal fun ByteArray.readLittleEndianInt(offset: Int): Long {
    return (this[offset].toLong() and 0xFFL) or
        ((this[offset + 1].toLong() and 0xFFL) shl 8) or
        ((this[offset + 2].toLong() and 0xFFL) shl 16) or
        ((this[offset + 3].toLong() and 0xFFL) shl 24)
}
