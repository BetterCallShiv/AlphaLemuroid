package com.swordfish.lemuroid.app.shared.logging

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.core.content.FileProvider
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.bios.Ps2Bios
import com.swordfish.lemuroid.lib.bios.VitaFirmware
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.logging.LogProcessPaths
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object DiagnosticsExporter {
    data class ExportSummary(
        val fileCount: Int,
        val totalZipBytes: Long,
        val fileName: String,
    )

    private const val SHARED_LOGS_SUBDIR = "shared_logs"
    private const val MAX_LOGCAT_LINES = 50_000
    private const val LOGCAT_TIMEOUT_MS = 20_000L
    private const val MAX_TRACE_BYTES = 64 * 1024
    private const val MAX_CORE_LOG_BYTES = 256 * 1024
    private val CORE_LOG_RELATIVE_PATHS =
        listOf(
            "pcsx2/logs/emulog.txt",
            "pcsx2/emulog.txt",
            "dolphin-emu/User/Logs/dolphin.log",
            "dolphin-emu/Logs/dolphin.log",
            "vita3k/vita3k.log",
            "vita3k/logs/vita3k.log",
            "Citra/log/azahar_log.txt",
            "azahar/log/azahar_log.txt",
            "Azahar/log/azahar_log.txt",
        )

    fun defaultZipFileName(now: Date = Date()): String {
        val stamp = SimpleDateFormat("yyyyMMddHHmm", Locale.US).format(now)
        return "AlphaLemuroid-logs-$stamp.zip"
    }

    suspend fun exportZipToUri(
        context: Context,
        uri: Uri,
        fileNameHint: String = defaultZipFileName(),
    ): ExportSummary =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            AppLoggingManager.flushAll()
            val outStream =
                app.contentResolver.openOutputStream(uri)
                    ?: error("Unable to open output stream for $uri")
            var writtenEntries = 0
            outStream.use { raw ->
                writtenEntries = writeBundleToZip(app, raw)
            }
            val size =
                runCatching {
                    app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
                }.getOrNull()?.takeIf { it >= 0L } ?: 0L
            ExportSummary(
                fileCount = writtenEntries,
                totalZipBytes = size,
                fileName = fileNameHint,
            )
        }

    suspend fun createShareIntent(context: Context): Pair<Intent, ExportSummary> =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            AppLoggingManager.flushAll()

            val shareDir = File(app.cacheDir, SHARED_LOGS_SUBDIR).apply { mkdirs() }
            shareDir.listFiles()?.forEach { runCatching { it.delete() } }

            val fileName = defaultZipFileName()
            val outFile = File(shareDir, fileName)
            val entriesCount =
                FileOutputStream(outFile).use { fos ->
                    writeBundleToZip(app, fos)
                }

            val authority = "${app.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(app, authority, outFile)

            val shareIntent =
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(Intent.EXTRA_SUBJECT, "AlphaLemuroid Diagnostic Logs ($fileName)")
                    clipData = ClipData.newRawUri(fileName, contentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

            val chooser =
                Intent.createChooser(
                    shareIntent,
                    app.getString(R.string.logging_share_logs),
                ).apply {
                    clipData = shareIntent.clipData
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            chooser to
                ExportSummary(
                    fileCount = entriesCount,
                    totalZipBytes = outFile.length(),
                    fileName = fileName,
                )
        }

    private fun writeBundleToZip(
        context: Context,
        outputStream: OutputStream,
    ): Int {
        var entryCount = 0
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
            val logFiles = LogProcessPaths.allExistingLogFiles(context)
            val buf = ByteArray(16 * 1024)
            for (file in logFiles) {
                runCatching {
                    zip.putNextEntry(ZipEntry("logs/${file.name}"))
                    FileInputStream(file).use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            zip.write(buf, 0, read)
                        }
                    }
                    zip.closeEntry()
                    entryCount++
                }
            }

            addTextEntry(zip, "device-info.txt", buildDeviceInfoReport(context))
            entryCount++

            addTextEntry(zip, "exit-reasons.txt", collectExitReasons(context))
            entryCount++

            addTextEntry(zip, "logcat-snapshot.txt", captureLogcatSnapshot())
            entryCount++

            val systemDir = DirectoriesManager(context).getSystemDirectory()
            val seenCoreLogs = mutableSetOf<String>()
            for (relativePath in CORE_LOG_RELATIVE_PATHS) {
                val coreLog = File(systemDir, relativePath)
                if (!coreLog.isFile || coreLog.length() <= 0L) continue
                runCatching {
                    if (!seenCoreLogs.add(coreLog.canonicalPath.lowercase(Locale.ROOT))) return@runCatching
                    val bytes = readTailBytes(coreLog, MAX_CORE_LOG_BYTES)
                    if (bytes.isNotEmpty()) {
                        zip.putNextEntry(ZipEntry("core-logs/$relativePath"))
                        zip.write(bytes)
                        zip.closeEntry()
                        entryCount++
                    }
                }
            }
        }
        return entryCount
    }

    private fun addTextEntry(
        zip: ZipOutputStream,
        entryName: String,
        content: String,
    ) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildDeviceInfoReport(context: Context): String {
        val sb = StringBuilder()
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        sb.appendLine("AlphaLemuroid Diagnostics Bundle")
        sb.appendLine("Generated: $now")
        sb.appendLine("Package: ${context.packageName}")

        val pkgInfo =
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        context.packageName,
                        PackageManager.PackageInfoFlags.of(0L),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0)
                }
            }.getOrNull()
        val versionCode =
            if (pkgInfo == null) {
                -1L
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
        sb.appendLine("Version: ${pkgInfo?.versionName ?: "?"} ($versionCode)")
        sb.appendLine(
            "BuildConfig: DEBUG=${BuildConfig.DEBUG}, " +
                "FLAVOR=${BuildConfig.FLAVOR}, TYPE=${BuildConfig.BUILD_TYPE}",
        )
        sb.appendLine()

        sb.appendLine("[Device]")
        sb.appendLine("Manufacturer: ${Build.MANUFACTURER}")
        sb.appendLine("Brand: ${Build.BRAND}")
        sb.appendLine("Model: ${Build.MODEL}")
        sb.appendLine("Device/Board: ${Build.DEVICE} / ${Build.BOARD}")
        sb.appendLine("Hardware: ${Build.HARDWARE}")
        sb.appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine("Supported ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
        sb.appendLine("CPU Cores: ${Runtime.getRuntime().availableProcessors()}")

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            sb.appendLine(
                "Memory: total=${Formatter.formatShortFileSize(context, memInfo.totalMem)}, " +
                    "avail=${Formatter.formatShortFileSize(context, memInfo.availMem)}, lowMemory=${memInfo.lowMemory}",
            )
        }
        val metrics = context.resources.displayMetrics
        sb.appendLine("Display: ${metrics.widthPixels}x${metrics.heightPixels}, densityDpi=${metrics.densityDpi}")
        sb.appendLine()

        sb.appendLine("[Logging & Key Settings (Credentials Excluded)]")
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        sb.appendLine("In-App Logging Active: ${AppLoggingManager.isLoggingEnabled()}")
        sb.appendLine("Verbose Native/GLES Logging: ${AppLoggingManager.isVerboseNativeEnabled()}")
        sb.appendLine(
            "Graphics API pref: ${prefs.getString(context.getString(R.string.pref_key_graphics_api), "default")}",
        )
        sb.appendLine(
            "Custom GPU Driver pref: ${prefs.getString(context.getString(R.string.pref_key_gpu_driver), "system")}",
        )
        sb.appendLine(
            "Shader Filter pref: ${prefs.getString(context.getString(R.string.pref_key_shader_filter), "default")}",
        )
        sb.appendLine("HD Mode: ${prefs.getBoolean(context.getString(R.string.pref_key_hd_mode), false)}")
        sb.appendLine(
            "Low Latency Audio: ${prefs.getBoolean(context.getString(R.string.pref_key_low_latency_audio), true)}",
        )
        sb.appendLine(
            "Low Latency Video: ${prefs.getBoolean(context.getString(R.string.pref_key_low_latency_video), false)}",
        )
        sb.appendLine(
            "Direct Game Load: " +
                "${prefs.getBoolean(context.getString(R.string.pref_key_allow_direct_game_load), true)}",
        )
        sb.appendLine(
            "Avoid Display Cutout: " +
                "${prefs.getBoolean(context.getString(R.string.pref_key_avoid_display_cutout), true)}",
        )

        val dirs = DirectoriesManager(context)
        sb.appendLine("Custom Data Folder Set: ${!dirs.getConfiguredCustomDataFolderPath().isNullOrBlank()}")
        val coreFiles = dirs.getCoresDirectory().listFiles()?.sortedBy { it.name }.orEmpty()
        sb.appendLine("Downloaded Core Files (${coreFiles.size}):")
        coreFiles.forEach { file ->
            sb.appendLine("  - ${file.name} (${file.length()} bytes)")
        }

        val systemDir = dirs.getSystemDirectory()
        val ps2Bios = runCatching { Ps2Bios.findInstalled(systemDir) }.getOrDefault(emptyMap())
        val vitaFirmwarePresent = VitaFirmware.ALL.filter { File(systemDir, it).let { f -> f.isFile && f.length() > 0L } }
        sb.appendLine()
        sb.appendLine("[System Firmware Status]")
        sb.appendLine("PS2 BIOS (${ps2Bios.size}/${Ps2Bios.ALL.size}): ${ps2Bios.keys.joinToString().ifEmpty { "none" }}")
        sb.appendLine(
            "Vita Firmware (${vitaFirmwarePresent.size}/${VitaFirmware.ALL.size}): " +
                vitaFirmwarePresent.joinToString().ifEmpty { "none" },
        )

        val vulkanPrefs = context.getSharedPreferences("vulkan_device_state", Context.MODE_PRIVATE)
        if (vulkanPrefs.all.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("[Vulkan State]")
            vulkanPrefs.all.entries
                .sortedBy { it.key }
                .forEach { (k, v) -> sb.appendLine("$k = $v") }
        }
        return sb.toString()
    }

    private fun collectExitReasons(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return "ApplicationExitInfo requires Android 11 (SDK 30); device SDK is ${Build.VERSION.SDK_INT}.\n"
        }
        val am =
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return "ActivityManager unavailable.\n"
        return runCatching {
            val exits = am.getHistoricalProcessExitReasons(context.packageName, 0, 15)
            if (exits.isEmpty()) {
                return@runCatching "No historical process exit reasons recorded.\n"
            }
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            buildString {
                for (info in exits) {
                    appendLine("Time: ${fmt.format(Date(info.timestamp))}")
                    appendLine("Process: ${info.processName} (pid=${info.pid})")
                    appendLine(
                        "Reason: ${exitReasonName(info.reason)} (${info.reason}), " +
                            "status=${info.status}, importance=${info.importance}",
                    )
                    appendLine("Description: ${info.description ?: "none"}")
                    runCatching {
                        info.traceInputStream?.use { traceStream ->
                            if (info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) {
                                appendLine("--- Native Crash ---")
                                append(NativeCrashReport.describe(traceStream))
                                return@use
                            }
                            val bytes = readBoundedBytes(traceStream, MAX_TRACE_BYTES)
                            if (bytes.isNotEmpty()) {
                                appendLine("--- Trace Excerpt ---")
                                appendLine(String(bytes, StandardCharsets.UTF_8))
                            }
                        }
                    }
                    appendLine("--------------------------------------------------")
                }
            }
        }.getOrElse { err ->
            "Failed to read ApplicationExitInfo: ${err.message}\n"
        }
    }

    private fun exitReasonName(reason: Int): String =
        when (reason) {
            1 -> "EXIT_SELF"
            2 -> "SIGNALED"
            3 -> "LOW_MEMORY"
            4 -> "CRASH"
            5 -> "CRASH_NATIVE"
            6 -> "ANR"
            7 -> "INITIALIZATION_FAILURE"
            8 -> "PERMISSION_CHANGE"
            9 -> "EXCESSIVE_RESOURCE_USAGE"
            10 -> "USER_REQUESTED"
            11 -> "USER_STOPPED"
            12 -> "DEPENDENCY_DIED"
            13 -> "OTHER"
            else -> "UNKNOWN"
        }

    private fun captureLogcatSnapshot(): String {
        return runCatching {
            val process =
                ProcessBuilder(
                    "logcat",
                    "-d",
                    "-v",
                    "threadtime",
                    "-t",
                    MAX_LOGCAT_LINES.toString(),
                    "StrictMode:S",
                    "*:V",
                )
                    .redirectErrorStream(true)
                    .start()
            var captured = ByteArray(0)
            val readerThread =
                Thread {
                    runCatching {
                        process.inputStream.use { stream ->
                            captured = stream.readBytes()
                        }
                    }
                }.apply {
                    isDaemon = true
                    start()
                }

            val finished =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    process.waitFor(LOGCAT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                } else {
                    val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(LOGCAT_TIMEOUT_MS)
                    var exited = false
                    while (System.nanoTime() < deadline) {
                        val running =
                            runCatching {
                                process.exitValue()
                                false
                            }.getOrElse { true }
                        if (!running) {
                            exited = true
                            break
                        }
                        runCatching { Thread.sleep(50L) }
                    }
                    exited
                }

            if (!finished) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    process.destroyForcibly()
                } else {
                    process.destroy()
                }
            }
            readerThread.join(500L)
            if (readerThread.isAlive) {
                readerThread.interrupt()
            }
            val output = String(captured, StandardCharsets.UTF_8)
            output.ifBlank { "No logcat lines captured.\n" }
        }.getOrElse { err ->
            "Failed to capture logcat snapshot: ${err.message}\n"
        }
    }

    private fun readBoundedBytes(
        input: java.io.InputStream,
        maxBytes: Int,
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var remaining = maxBytes
        while (remaining > 0) {
            val read = input.read(buf, 0, minOf(buf.size, remaining))
            if (read <= 0) break
            out.write(buf, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    private fun readTailBytes(
        file: File,
        maxBytes: Int,
    ): ByteArray {
        RandomAccessFile(file, "r").use { raf ->
            val fileLength = raf.length()
            if (fileLength <= 0L) return ByteArray(0)
            val start = maxOf(0L, fileLength - maxBytes.toLong())
            val size = (fileLength - start).toInt()
            raf.seek(start)
            val data = ByteArray(size)
            raf.readFully(data)
            if (start > 0L) {
                val newlineIndex = data.indexOf('\n'.code.toByte())
                if (newlineIndex >= 0 && newlineIndex + 1 < data.size) {
                    return data.copyOfRange(newlineIndex + 1, data.size)
                }
            }
            return data
        }
    }
}
