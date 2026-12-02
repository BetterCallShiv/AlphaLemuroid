package com.swordfish.lemuroid.app.shared.game

import android.content.Context
import kotlinx.coroutines.delay
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.channels.FileLock

object GameProcessLock {
    private const val LOCK_FILE_NAME = "game_process.lock"

    @Volatile
    private var channel: FileChannel? = null

    @Volatile
    private var lock: FileLock? = null

    @Synchronized
    fun acquire(appContext: Context) {
        if (lock != null) return
        val lockFile = File(appContext.filesDir, LOCK_FILE_NAME)
        channel = RandomAccessFile(lockFile, "rw").channel
        lock = runCatching { channel?.tryLock() }.getOrNull()
    }

    @Synchronized
    fun release() {
        runCatching { lock?.release() }
        runCatching { channel?.close() }
        lock = null
        channel = null
    }

    fun isHeldByAnotherProcess(appContext: Context): Boolean {
        val lockFile = File(appContext.filesDir, LOCK_FILE_NAME)
        return runCatching {
            RandomAccessFile(lockFile, "rw").channel.use { ch ->
                val testLock = ch.tryLock()
                if (testLock != null) {
                    testLock.release()
                    false
                } else {
                    true
                }
            }
        }.getOrDefault(true)
    }

    suspend fun waitForProcessExit(
        appContext: Context,
        maxWaitMs: Long = 2500L,
        pollIntervalMs: Long = 50L,
    ): Boolean {
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (isHeldByAnotherProcess(appContext)) {
            if (System.currentTimeMillis() >= deadline) {
                return false
            }
            delay(pollIntervalMs)
        }
        return true
    }
}
