package com.swordfish.lemuroid.app.shared.logging

import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Locale

object NativeCrashReport {
    private const val UNREADABLE = "Crash report could not be read.\n"

    private const val TOMBSTONE_TID = 6
    private const val TOMBSTONE_SIGNAL = 10
    private const val TOMBSTONE_ABORT_MESSAGE = 14
    private const val TOMBSTONE_CAUSES = 15
    private const val TOMBSTONE_THREADS = 16

    private const val SIGNAL_NUMBER = 1
    private const val SIGNAL_NAME = 2
    private const val SIGNAL_CODE_NAME = 4
    private const val SIGNAL_FAULT_ADDRESS = 9

    private const val MAP_KEY = 1
    private const val MAP_VALUE = 2

    private const val THREAD_NAME = 2
    private const val THREAD_BACKTRACE = 4

    private const val FRAME_REL_PC = 1
    private const val FRAME_FUNCTION = 4
    private const val FRAME_FUNCTION_OFFSET = 5
    private const val FRAME_FILE = 6
    private const val FRAME_BUILD_ID = 8

    fun describe(input: InputStream): String =
        runCatching { describe(Message.parse(input.readBytes())) }.getOrDefault(UNREADABLE)

    private fun describe(tombstone: Message): String =
        buildString {
            tombstone.message(TOMBSTONE_SIGNAL)?.let { signal ->
                val address = String.format(Locale.US, "0x%x", signal.number(SIGNAL_FAULT_ADDRESS))
                appendLine(
                    "Signal: ${signal.text(SIGNAL_NAME)} (${signal.number(SIGNAL_NUMBER)}), " +
                        "${signal.text(SIGNAL_CODE_NAME)}, fault address $address",
                )
            }
            tombstone.text(TOMBSTONE_ABORT_MESSAGE).takeIf { it.isNotBlank() }?.let { appendLine("Abort message: $it") }
            tombstone.messages(TOMBSTONE_CAUSES).forEach { appendLine("Cause: ${it.text(1)}") }

            val crashedTid = tombstone.number(TOMBSTONE_TID)
            val thread =
                tombstone.messages(TOMBSTONE_THREADS)
                    .firstOrNull { it.number(MAP_KEY) == crashedTid }
                    ?.message(MAP_VALUE)
            if (thread == null) {
                appendLine("Thread: $crashedTid, no backtrace")
                return@buildString
            }
            appendLine("Thread: ${thread.text(THREAD_NAME)} ($crashedTid)")
            thread.messages(THREAD_BACKTRACE).forEachIndexed { index, frame ->
                append(String.format(Locale.US, "  #%02d pc %016x  %s", index, frame.number(FRAME_REL_PC), frame.text(FRAME_FILE)))
                val function = frame.text(FRAME_FUNCTION)
                if (function.isNotBlank()) append(" ($function+${frame.number(FRAME_FUNCTION_OFFSET)})")
                val buildId = frame.text(FRAME_BUILD_ID)
                if (buildId.isNotBlank()) append(" (BuildId: $buildId)")
                appendLine()
            }
        }

    private class Field(val number: Int, val value: Long, val data: ByteArray?)

    private class Message(private val fields: List<Field>) {
        fun number(field: Int): Long = fields.lastOrNull { it.number == field }?.value ?: 0L

        fun text(field: Int): String =
            fields.lastOrNull { it.number == field }?.data?.let { String(it, StandardCharsets.UTF_8) }.orEmpty()

        fun messages(field: Int): List<Message> =
            fields.filter { it.number == field }.mapNotNull { entry -> entry.data?.let { parse(it) } }

        fun message(field: Int): Message? = messages(field).lastOrNull()

        companion object {
            private const val TYPE_VARINT = 0
            private const val TYPE_FIXED_64 = 1
            private const val TYPE_DATA = 2
            private const val TYPE_FIXED_32 = 5

            fun parse(bytes: ByteArray): Message {
                val fields = mutableListOf<Field>()
                var position = 0

                fun readVarint(): Long {
                    var result = 0L
                    var shift = 0
                    while (true) {
                        val next = bytes[position++].toInt()
                        result = result or ((next and 0x7F).toLong() shl shift)
                        if (next and 0x80 == 0) return result
                        shift += 7
                    }
                }

                while (position < bytes.size) {
                    val tag = readVarint().toInt()
                    val number = tag ushr 3
                    when (tag and 7) {
                        TYPE_VARINT -> fields.add(Field(number, readVarint(), null))
                        TYPE_FIXED_64 -> position += 8
                        TYPE_FIXED_32 -> position += 4
                        TYPE_DATA -> {
                            val size = readVarint().toInt()
                            fields.add(Field(number, 0L, bytes.copyOfRange(position, position + size)))
                            position += size
                        }
                        else -> throw IllegalArgumentException("Unknown field type in $tag")
                    }
                }
                return Message(fields)
            }
        }
    }
}
