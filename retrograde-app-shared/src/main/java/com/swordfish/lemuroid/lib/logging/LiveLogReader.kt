package com.swordfish.lemuroid.lib.logging

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

enum class LogLevel(val code: Char) {
    VERBOSE('V'),
    DEBUG('D'),
    INFO('I'),
    WARN('W'),
    ERROR('E'),
    FATAL('F'),
    UNKNOWN('?'),
    ;

    companion object {
        fun fromChar(ch: Char): LogLevel =
            when (ch) {
                'V' -> VERBOSE
                'D' -> DEBUG
                'I' -> INFO
                'W' -> WARN
                'E' -> ERROR
                'F', 'A' -> FATAL
                else -> UNKNOWN
            }
    }
}

data class LogLineEntry(
    val id: Long,
    val timestamp: String,
    val pidTid: String,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val stream: LogSourceStream,
    val rawLine: String,
)

data class LiveLogSnapshot(
    val entries: List<LogLineEntry> = emptyList(),
    val totalBytes: Long = 0L,
    val truncatedCount: Int = 0,
)

object LiveLogReader {
    private const val TAIL_BYTES_PER_FILE = 256L * 1024L
    private const val MAX_MERGED_LINES = 2500
    private const val POLL_INTERVAL_MS = 400L

    private val LINE_REGEX =
        Regex("""^(\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3})\s+(\d+-\d+)\s+([VDIWEFA?])/([^:]+):\s?(.*)$""")

    private val CRASH_HEADER_REGEX =
        Regex("""^===\s+UNCAUGHT EXCEPTION\s+(\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3})\s+\((.+)\)\s+===$""")

    fun observe(context: Context): Flow<LiveLogSnapshot> {
        val app = context.applicationContext
        val ticker =
            flow {
                while (currentCoroutineContext().isActive) {
                    emit(Unit)
                    delay(if (AppLoggingManager.isLoggingEnabled()) POLL_INTERVAL_MS else 1000L)
                }
            }
        val statusSignals = AppLoggingManager.statusFlow.map { }
        return flow {
            var lastFingerprint = ""
            merge(ticker, statusSignals).collect {
                val fingerprint = computeFingerprint(app)
                if (fingerprint != lastFingerprint) {
                    lastFingerprint = fingerprint
                    emit(readSnapshot(app))
                }
            }
        }.flowOn(Dispatchers.IO)
    }

    fun readSnapshot(context: Context): LiveLogSnapshot {
        val dir = LogProcessPaths.logsDirectory(context)
        if (!dir.isDirectory) {
            return LiveLogSnapshot()
        }

        val collected = ArrayList<LogLineEntry>(512)
        var nextId = 1L

        for (stream in LogSourceStream.entries) {
            val primary = File(dir, stream.primaryFileName)
            val linesToParse = readTailWithBackup(primary, File(dir, "${stream.primaryFileName}.1"))
            var lastTimestamp = ""
            var lastPidTid = ""
            var lastLevel = if (stream == LogSourceStream.CRASHES) LogLevel.ERROR else LogLevel.INFO
            var lastTag = stream.displayLabel

            for (raw in linesToParse) {
                val match = LINE_REGEX.matchEntire(raw)
                if (match != null) {
                    val (ts, pidTid, lvl, tag, msg) = match.destructured
                    lastTimestamp = ts
                    lastPidTid = pidTid
                    lastLevel = LogLevel.fromChar(lvl.firstOrNull() ?: '?')
                    lastTag = tag.trim()
                    collected.add(
                        LogLineEntry(
                            id = nextId++,
                            timestamp = ts,
                            pidTid = pidTid,
                            level = lastLevel,
                            tag = lastTag,
                            message = msg,
                            stream = stream,
                            rawLine = raw,
                        ),
                    )
                    continue
                }

                val crashMatch = CRASH_HEADER_REGEX.matchEntire(raw)
                if (crashMatch != null) {
                    val (ts, details) = crashMatch.destructured
                    lastTimestamp = ts
                    lastPidTid = details
                    lastLevel = LogLevel.ERROR
                    lastTag = "CrashHandler"
                    collected.add(
                        LogLineEntry(
                            id = nextId++,
                            timestamp = ts,
                            pidTid = details,
                            level = LogLevel.ERROR,
                            tag = "CrashHandler",
                            message = raw,
                            stream = stream,
                            rawLine = raw,
                        ),
                    )
                    continue
                }

                if (raw.isNotBlank() && lastTimestamp.isNotEmpty()) {
                    collected.add(
                        LogLineEntry(
                            id = nextId++,
                            timestamp = lastTimestamp,
                            pidTid = lastPidTid,
                            level = lastLevel,
                            tag = lastTag,
                            message = raw,
                            stream = stream,
                            rawLine = raw,
                        ),
                    )
                }
            }
        }

        collected.sortWith(compareBy<LogLineEntry> { it.timestamp }.thenBy { it.id })
        val totalBytes = LogProcessPaths.totalLogBytes(context)
        val overflow = (collected.size - MAX_MERGED_LINES).coerceAtLeast(0)
        val trimmed =
            if (overflow > 0) {
                collected.subList(overflow, collected.size).toList()
            } else {
                collected
            }

        return LiveLogSnapshot(
            entries = trimmed,
            totalBytes = totalBytes,
            truncatedCount = overflow,
        )
    }

    private fun readTailWithBackup(
        primary: File,
        backup: File,
    ): List<String> {
        val primaryBytes = if (primary.isFile) primary.length() else 0L
        if (primaryBytes >= TAIL_BYTES_PER_FILE) {
            return readFileTailLines(primary, TAIL_BYTES_PER_FILE)
        }
        val remaining = TAIL_BYTES_PER_FILE - primaryBytes
        val out = ArrayList<String>()
        if (backup.isFile && backup.length() > 0L && remaining > 0L) {
            out.addAll(readFileTailLines(backup, remaining))
        }
        if (primaryBytes > 0L) {
            out.addAll(readFileTailLines(primary, TAIL_BYTES_PER_FILE))
        }
        return out
    }

    private fun readFileTailLines(
        file: File,
        maxBytes: Long,
    ): List<String> {
        if (!file.isFile || file.length() == 0L) return emptyList()
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length()
                val startOffset = (len - maxBytes).coerceAtLeast(0L)
                raf.seek(startOffset)
                val toRead = (len - startOffset).toInt().coerceAtLeast(0)
                val buf = ByteArray(toRead)
                raf.readFully(buf)
                var text = String(buf, StandardCharsets.UTF_8)
                if (startOffset > 0L) {
                    val firstNewline = text.indexOf('\n')
                    text = if (firstNewline >= 0) text.substring(firstNewline + 1) else ""
                }
                if (text.isEmpty()) emptyList() else text.split('\n').map { it.trimEnd('\r') }
            }
        }.getOrDefault(emptyList())
    }

    private fun computeFingerprint(context: Context): String {
        val dir = LogProcessPaths.logsDirectory(context)
        if (!dir.isDirectory) return "missing:${AppLoggingManager.isLoggingEnabled()}"
        return buildString {
            append(AppLoggingManager.isLoggingEnabled())
            append(':')
            append(AppLoggingManager.statusFlow.value.revision)
            for (stream in LogSourceStream.entries) {
                val f = File(dir, stream.primaryFileName)
                val b = File(dir, "${stream.primaryFileName}.1")
                append('|')
                append(if (f.isFile) "${f.length()}:${f.lastModified()}" else "0")
                append(',')
                append(if (b.isFile) "${b.length()}:${b.lastModified()}" else "0")
            }
        }
    }
}
