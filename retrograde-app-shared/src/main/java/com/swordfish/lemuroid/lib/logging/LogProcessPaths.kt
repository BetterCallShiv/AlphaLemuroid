package com.swordfish.lemuroid.lib.logging

import android.content.Context
import java.io.File

enum class LogSourceStream(
    val primaryFileName: String,
    val displayLabel: String,
    val isNative: Boolean,
) {
    APP_MAIN("app-main.log", "APP", isNative = false),
    APP_GAME("app-game.log", "GAME", isNative = false),
    NATIVE_MAIN("native-main.log", "CORE-MAIN", isNative = true),
    NATIVE_GAME("native-game.log", "NATIVE", isNative = true),
    CRASHES("crashes.log", "CRASH", isNative = false),
}

object LogProcessPaths {
    private const val LOGS_DIR_NAME = "logs"

    fun logsDirectory(context: Context): File = File(context.applicationContext.filesDir, LOGS_DIR_NAME)

    fun appLogFile(
        context: Context,
        isMainProcess: Boolean,
    ): File {
        val stream = if (isMainProcess) LogSourceStream.APP_MAIN else LogSourceStream.APP_GAME
        return File(logsDirectory(context), stream.primaryFileName)
    }

    fun nativeLogFile(
        context: Context,
        isMainProcess: Boolean,
    ): File {
        val stream = if (isMainProcess) LogSourceStream.NATIVE_MAIN else LogSourceStream.NATIVE_GAME
        return File(logsDirectory(context), stream.primaryFileName)
    }

    fun crashLogFile(context: Context): File = File(logsDirectory(context), LogSourceStream.CRASHES.primaryFileName)

    fun allExistingLogFiles(context: Context): List<File> {
        val dir = logsDirectory(context)
        if (!dir.isDirectory) return emptyList()
        return LogSourceStream.entries.flatMap { stream ->
            listOf(
                File(dir, "${stream.primaryFileName}.1"),
                File(dir, stream.primaryFileName),
            )
        }.filter { it.isFile && it.length() > 0L }
    }

    fun totalLogBytes(context: Context): Long = allExistingLogFiles(context).sumOf { it.length() }

    fun clearAllLogs(context: Context) {
        allExistingLogFiles(context).forEach { file ->
            runCatching { file.delete() }
        }
    }
}
