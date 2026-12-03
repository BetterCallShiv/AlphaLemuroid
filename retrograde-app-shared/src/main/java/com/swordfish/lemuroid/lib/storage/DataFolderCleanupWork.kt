package com.swordfish.lemuroid.lib.storage

import android.content.Context
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

class DataFolderCleanupWork(
    context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            runCatching {
                runPendingCleanup(applicationContext, filterDirs = null)
            }.onFailure {
                Timber.e(it, "Background data folder cleanup failed")
            }
            Result.success()
        }

    companion object {
        private const val UNIQUE_WORK_ID = "DataFolderCleanupWork"
        private const val PREF_PENDING_DIRS = "data_folder_pending_cleanup_dirs"
        private const val PREF_PENDING_EMPTY_ROOTS = "data_folder_pending_cleanup_roots"
        private const val PREF_PENDING_SCAN_PATHS = "data_folder_pending_cleanup_scan_paths"
        private const val CLEANUP_WORKERS = 4

        private val storeLock = Any()
        private val cleanupMutex = Mutex()

        fun enqueueCleanup(
            context: Context,
            targetDirs: Collection<File>,
            emptyRootsToPrune: Collection<File>,
            nomediaScanPaths: Collection<String>,
        ) {
            val appContext = context.applicationContext
            val dirPaths = targetDirs.map { it.absolutePath }.filter { it.isNotBlank() }
            val rootPaths = emptyRootsToPrune.map { it.absolutePath }.filter { it.isNotBlank() }
            val scanPaths = nomediaScanPaths.filter { it.isNotBlank() }

            if (dirPaths.isEmpty() && rootPaths.isEmpty()) return

            synchronized(storeLock) {
                val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
                val updatedDirs = (prefs.getStringSet(PREF_PENDING_DIRS, null).orEmpty() + dirPaths).toSet()
                val updatedRoots = (prefs.getStringSet(PREF_PENDING_EMPTY_ROOTS, null).orEmpty() + rootPaths).toSet()
                val updatedScans = (prefs.getStringSet(PREF_PENDING_SCAN_PATHS, null).orEmpty() + scanPaths).toSet()
                prefs.edit()
                    .putStringSet(PREF_PENDING_DIRS, updatedDirs)
                    .putStringSet(PREF_PENDING_EMPTY_ROOTS, updatedRoots)
                    .putStringSet(PREF_PENDING_SCAN_PATHS, updatedScans)
                    .commit()
            }

            enqueueWorkRequest(appContext)
        }

        fun scheduleIfPending(context: Context) {
            val appContext = context.applicationContext
            val hasPending =
                synchronized(storeLock) {
                    val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
                    !prefs.getStringSet(PREF_PENDING_DIRS, null).isNullOrEmpty() ||
                        !prefs.getStringSet(PREF_PENDING_EMPTY_ROOTS, null).isNullOrEmpty()
                }
            if (hasPending) {
                enqueueWorkRequest(appContext)
            }
        }

        suspend fun awaitAndCleanOverlapping(
            context: Context,
            targetManaged: DirectoriesManager.ManagedDataDirectories,
        ) {
            val appContext = context.applicationContext
            val targetPaths =
                buildList {
                    targetManaged.root?.let { add(it.path) }
                    targetManaged.allDirs.forEach { add(it.path) }
                }
            if (targetPaths.isEmpty()) return

            val overlaps =
                synchronized(storeLock) {
                    val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
                    val pendingDirs = prefs.getStringSet(PREF_PENDING_DIRS, null).orEmpty()
                    val pendingRoots = prefs.getStringSet(PREF_PENDING_EMPTY_ROOTS, null).orEmpty()
                    val matchingDirs =
                        pendingDirs.filter { pending ->
                            targetPaths.any { target -> pathsOverlap(pending, target) }
                        }
                    val matchingRoots =
                        pendingRoots.filter { pendingRoot ->
                            targetPaths.any { target -> pathsOverlap(pendingRoot, target) }
                        }
                    matchingDirs.isNotEmpty() || matchingRoots.isNotEmpty()
                }

            if (!overlaps) return

            runPendingCleanup(appContext, filterDirs = targetPaths)
        }

        private fun enqueueWorkRequest(appContext: Context) {
            runCatching {
                WorkManager.getInstance(appContext).enqueueUniqueWork(
                    UNIQUE_WORK_ID,
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    OneTimeWorkRequestBuilder<DataFolderCleanupWork>().build(),
                )
            }.onFailure {
                Timber.w(it, "Unable to enqueue DataFolderCleanupWork")
            }
        }

        private suspend fun runPendingCleanup(
            appContext: Context,
            filterDirs: List<String>?,
        ) = cleanupMutex.withLock {
            withContext(Dispatchers.IO) {
                val activeManaged = DirectoriesManager(appContext).getActiveManagedDirectories()
                val (pendingDirs, pendingRoots, pendingScans) = readPendingSnapshot(appContext)
                if (pendingDirs.isEmpty() && pendingRoots.isEmpty()) return@withContext

                val dirsToClean =
                    pendingDirs.filter { path ->
                        filterDirs == null || filterDirs.any { target -> pathsOverlap(path, target) }
                    }

                val finishedDirs = hashSetOf<String>()
                for (dirPath in dirsToClean) {
                    coroutineContext.ensureActive()
                    val dir = File(dirPath)
                    if (isProtectedActivePath(dir, activeManaged)) {
                        finishedDirs.add(dirPath)
                        continue
                    }
                    val deletedAll =
                        deleteDirectoryTreeFast(dir) {
                            coroutineContext[kotlinx.coroutines.Job]?.isActive != false
                        }
                    if (deletedAll || !dir.exists()) {
                        finishedDirs.add(dirPath)
                    }
                }

                val remainingPendingDirs =
                    synchronized(storeLock) {
                        SharedPreferencesHelper.getSharedPreferences(appContext)
                            .getStringSet(PREF_PENDING_DIRS, null)
                            .orEmpty() - finishedDirs
                    }

                val finishedRoots = hashSetOf<String>()
                val rootsToCheck =
                    pendingRoots.filter { rootPath ->
                        (filterDirs == null || filterDirs.any { target -> pathsOverlap(rootPath, target) }) &&
                            remainingPendingDirs.none { dir -> pathsOverlap(dir, rootPath) }
                    }

                for (rootPath in rootsToCheck) {
                    coroutineContext.ensureActive()
                    val rootDir = File(rootPath)
                    if (isProtectedActivePath(rootDir, activeManaged)) {
                        finishedRoots.add(rootPath)
                        continue
                    }
                    pruneEmptyRootWithNomedia(rootDir)
                    finishedRoots.add(rootPath)
                }

                val scanListToDispatch: List<String>
                synchronized(storeLock) {
                    val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
                    val curDirs = prefs.getStringSet(PREF_PENDING_DIRS, null).orEmpty() - finishedDirs
                    val curRoots = prefs.getStringSet(PREF_PENDING_EMPTY_ROOTS, null).orEmpty() - finishedRoots
                    val curScans = prefs.getStringSet(PREF_PENDING_SCAN_PATHS, null).orEmpty()
                    val allDone = curDirs.isEmpty() && curRoots.isEmpty()
                    scanListToDispatch = if (allDone) curScans.toList() else emptyList()

                    prefs.edit()
                        .apply {
                            if (curDirs.isEmpty()) remove(PREF_PENDING_DIRS) else putStringSet(PREF_PENDING_DIRS, curDirs)
                            if (curRoots.isEmpty()) remove(PREF_PENDING_EMPTY_ROOTS) else putStringSet(PREF_PENDING_EMPTY_ROOTS, curRoots)
                            if (allDone) remove(PREF_PENDING_SCAN_PATHS)
                        }.commit()
                }

                if (scanListToDispatch.isNotEmpty()) {
                    NomediaManager.scanPaths(appContext, scanListToDispatch)
                }
            }
        }

        private fun readPendingSnapshot(appContext: Context): Triple<List<String>, List<String>, List<String>> =
            synchronized(storeLock) {
                val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
                Triple(
                    prefs.getStringSet(PREF_PENDING_DIRS, null).orEmpty().toList(),
                    prefs.getStringSet(PREF_PENDING_EMPTY_ROOTS, null).orEmpty().toList(),
                    prefs.getStringSet(PREF_PENDING_SCAN_PATHS, null).orEmpty().toList(),
                )
            }

        private fun isProtectedActivePath(
            candidate: File,
            activeManaged: DirectoriesManager.ManagedDataDirectories,
        ): Boolean {
            val candidatePath = candidate.path
            val activePaths =
                buildList {
                    activeManaged.root?.let { add(it.path) }
                    activeManaged.allDirs.forEach { add(it.path) }
                }
            return activePaths.any { activePath -> pathsOverlap(candidatePath, activePath) }
        }

        private fun pathsOverlap(aPath: String, bPath: String): Boolean {
            if (aPath == bPath) return true
            val sep = File.separatorChar
            val aPrefix = aPath.trimEnd(sep) + sep
            val bPrefix = bPath.trimEnd(sep) + sep
            return bPath.startsWith(aPrefix) || aPath.startsWith(bPrefix)
        }

        fun pruneEmptyRootWithNomedia(rootDir: File) {
            if (!rootDir.exists()) return
            val nomedia = File(rootDir, NomediaManager.NOMEDIA_FILE_NAME)
            if (nomedia.exists()) {
                runCatching { nomedia.delete() }
            }
            if (rootDir.exists() && rootDir.isDirectory && rootDir.listFiles().isNullOrEmpty()) {
                runCatching { rootDir.delete() }
            }
        }

        suspend fun deleteDirectoryTreeFast(
            dir: File,
            isActiveCheck: () -> Boolean = { true },
        ): Boolean {
            if (!dir.exists()) return true
            if (!dir.isDirectory) {
                return runCatching { dir.delete() }.getOrDefault(false)
            }

            val topChildren = dir.listFiles().orEmpty()
            val workItems =
                buildList {
                    topChildren.forEach { child ->
                        if (child.isDirectory && dir.name == DirectoriesManager.DIR_MEDIA) {
                            val nested = child.listFiles().orEmpty()
                            if (nested.isNotEmpty()) {
                                addAll(nested)
                            } else {
                                add(child)
                            }
                        } else {
                            add(child)
                        }
                    }
                }

            val total = workItems.size
            if (total > 0) {
                val index = AtomicInteger(0)
                coroutineScope {
                    repeat(minOf(CLEANUP_WORKERS, total)) {
                        launch(Dispatchers.IO) {
                            while (true) {
                                coroutineContext.ensureActive()
                                if (!isActiveCheck()) break
                                val idx = index.getAndIncrement()
                                if (idx >= total) break
                                deleteSubtreeSinglePass(workItems[idx], isActiveCheck)
                            }
                        }
                    }
                }
            }

            if (!isActiveCheck()) return false
            return deleteSubtreeSinglePass(dir, isActiveCheck)
        }

        private fun deleteSubtreeSinglePass(
            target: File,
            isActiveCheck: () -> Boolean,
        ): Boolean {
            if (!target.exists()) return true
            if (!target.isDirectory) {
                return runCatching { target.delete() }.getOrDefault(false)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    Files.walkFileTree(
                        target.toPath(),
                        object : SimpleFileVisitor<Path>() {
                            override fun visitFile(
                                file: Path,
                                attrs: BasicFileAttributes,
                            ): FileVisitResult {
                                if (!isActiveCheck()) return FileVisitResult.TERMINATE
                                runCatching { Files.deleteIfExists(file) }
                                return FileVisitResult.CONTINUE
                            }

                            override fun visitFileFailed(
                                file: Path,
                                exc: IOException?,
                            ): FileVisitResult =
                                if (isActiveCheck()) FileVisitResult.CONTINUE else FileVisitResult.TERMINATE

                            override fun postVisitDirectory(
                                dirPath: Path,
                                exc: IOException?,
                            ): FileVisitResult {
                                if (!isActiveCheck()) return FileVisitResult.TERMINATE
                                runCatching { Files.deleteIfExists(dirPath) }
                                return FileVisitResult.CONTINUE
                            }
                        },
                    )
                }
                return !target.exists()
            }

            val stack = ArrayDeque<Pair<File, Boolean>>()
            stack.addLast(target to false)
            while (stack.isNotEmpty()) {
                if (!isActiveCheck()) return false
                val (current, visited) = stack.removeLast()
                if (!current.exists()) continue
                if (visited || !current.isDirectory) {
                    runCatching { current.delete() }
                } else {
                    stack.addLast(current to true)
                    current.listFiles()?.forEach { child ->
                        stack.addLast(child to false)
                    }
                }
            }
            return !target.exists()
        }
    }
}
