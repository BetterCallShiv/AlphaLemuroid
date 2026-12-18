package com.swordfish.lemuroid.lib.logging

import android.os.Process
import android.util.Log
import timber.log.Timber
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

class RollingFileTimberTree(
    private val targetFile: File,
    private val maxFileBytes: Long = DEFAULT_MAX_FILE_BYTES,
) : Timber.Tree() {
    private val lock = Any()
    private var writer: OutputStreamWriter? = null
    private var bytesWritten: Long = 0L
    private var writeDisabled: Boolean = false

    private val timestampFormat =
        object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        }

    override fun log(
        priority: Int,
        tag: String?,
        message: String,
        t: Throwable?,
    ) {
        val timestamp = timestampFormat.get()?.format(Date()).orEmpty()
        val pid = Process.myPid()
        val tid = Process.myTid()
        val levelChar = priorityToChar(priority)
        val safeTag = sanitizeTag(tag)
        val normalizedMessage = message.trimEnd('\r', '\n')
        val rawLines =
            if (normalizedMessage.isEmpty()) {
                listOf("")
            } else {
                normalizedMessage.split('\n')
            }
        val lineEntries = ArrayList<Pair<String, Long>>(rawLines.size)
        var totalEntryBytes = 0L
        for (rawLine in rawLines) {
            val cleanLine = rawLine.trimEnd('\r')
            val formatted = "$timestamp $pid-$tid $levelChar/$safeTag: $cleanLine\n"
            val byteCount = formatted.toByteArray(StandardCharsets.UTF_8).size.toLong()
            lineEntries.add(formatted to byteCount)
            totalEntryBytes += byteCount
        }

        synchronized(lock) {
            if (writeDisabled) return
            runCatching {
                ensureWriterLocked()
                if (writeDisabled || writer == null) return
                rotateIfNeededLocked(totalEntryBytes)
                val activeWriter = writer ?: return
                for ((formatted, byteCount) in lineEntries) {
                    activeWriter.write(formatted)
                    bytesWritten += byteCount
                }
                activeWriter.flush()
            }.onFailure {
                runCatching { writer?.close() }
                writer = null
            }
        }
    }

    fun writeRawBanner(
        tag: String,
        message: String,
    ) {
        log(Log.INFO, tag, message, null)
    }

    fun flush() {
        synchronized(lock) {
            runCatching { writer?.flush() }
        }
    }

    fun close() {
        synchronized(lock) {
            runCatching {
                writer?.flush()
                writer?.close()
            }
            writer = null
            bytesWritten = 0L
        }
    }

    private fun ensureWriterLocked() {
        if (writeDisabled || writer != null) return
        targetFile.parentFile?.mkdirs()
        bytesWritten = if (targetFile.exists()) targetFile.length() else 0L
        val stream = BufferedOutputStream(FileOutputStream(targetFile, true), 8192)
        writer = OutputStreamWriter(stream, StandardCharsets.UTF_8)
    }

    private fun rotateIfNeededLocked(incomingBytes: Long) {
        if (bytesWritten == 0L || bytesWritten + incomingBytes <= maxFileBytes) return
        runCatching {
            writer?.flush()
            writer?.close()
        }
        writer = null

        val rotatedFile = File("${targetFile.absolutePath}.1")
        if (rotatedFile.exists() && !rotatedFile.delete()) {
            writeDisabled = true
            bytesWritten = 0L
            return
        }
        if (targetFile.exists() && !targetFile.renameTo(rotatedFile)) {
            if (!targetFile.delete()) {
                writeDisabled = true
                bytesWritten = 0L
                return
            }
        }
        bytesWritten = 0L
        ensureWriterLocked()
    }

    private fun sanitizeTag(tag: String?): String {
        if (!tag.isNullOrBlank()) return tag.replace('\n', ' ').replace('\r', ' ').take(64)
        val stackTrace = Throwable().stackTrace
        for (element in stackTrace) {
            val className = element.className
            if (!className.startsWith("timber.log.") && !className.startsWith(LOG_PKG_PREFIX)) {
                val simple = className.substringAfterLast('.')
                return ANONYMOUS_CLASS.matcher(simple).replaceAll("").ifBlank { DEFAULT_TAG }
            }
        }
        return DEFAULT_TAG
    }

    private fun priorityToChar(priority: Int): Char =
        when (priority) {
            Log.VERBOSE -> 'V'
            Log.DEBUG -> 'D'
            Log.INFO -> 'I'
            Log.WARN -> 'W'
            Log.ERROR -> 'E'
            Log.ASSERT -> 'A'
            else -> '?'
        }

    companion object {
        const val DEFAULT_MAX_FILE_BYTES: Long = 4L * 1024L * 1024L
        private const val DEFAULT_TAG = "AlphaLemuroid"
        private const val LOG_PKG_PREFIX = "com.swordfish.lemuroid.lib.logging."
        private val ANONYMOUS_CLASS = Pattern.compile("(\\$\\d+)+$")
    }
}
