package com.swordfish.lemuroid.lib.storage

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import androidx.room.withTransaction
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.JavaGameSaves
import com.swordfish.lemuroid.lib.saves.Ps2MemoryCards
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

class DataFolderMigrationManager(
    private val appContext: Context,
    private val directoriesManager: DirectoriesManager,
    private val retrogradeDatabase: RetrogradeDatabase,
) {
    enum class MigrationPhase {
        PREPARING,
        COPYING,
        VERIFYING,
        UPDATING_DATABASE,
        CLEANING_OLD,
        CANCELLING,
    }

    enum class ConflictResolution {
        KEEP_EXISTING,
        OVERWRITE_FROM_SOURCE,
    }

    enum class RejectionReason {
        UNSUPPORTED_URI,
        DISALLOWED_SYSTEM_PATH,
        SAME_AS_CURRENT,
        OVERLAPS_CURRENT_DATA,
        OVERLAPS_ROM_FOLDER,
        NOT_WRITABLE,
        INSUFFICIENT_SPACE,
        ALREADY_DEFAULT,
    }

    data class MigrationPlan(
        val sourceDirectories: DirectoriesManager.ManagedDataDirectories,
        val destinationDirectories: DirectoriesManager.ManagedDataDirectories,
        val targetCustomPath: String?,
        val usedAutoSubfolder: Boolean,
        val sourceFileCount: Int,
        val sourceTotalBytes: Long,
        val destinationAvailableBytes: Long,
        val conflictingFileCount: Int,
        val destinationExistingFileCount: Int,
    )

    sealed class PreflightResult {
        data class Ready(val plan: MigrationPlan) : PreflightResult()

        data class UnreachableCustomSource(
            val unavailablePath: String,
            val targetCustomPath: String?,
            val usedAutoSubfolder: Boolean = false,
        ) : PreflightResult()

        data object NeedsAllFilesAccess : PreflightResult()

        data class Rejected(
            val reason: RejectionReason,
            val detailPath: String? = null,
            val requiredBytes: Long = 0L,
            val availableBytes: Long = 0L,
        ) : PreflightResult()
    }

    data class MigrationProgress(
        val phase: MigrationPhase,
        val currentFileName: String = "",
        val processedFiles: Int = 0,
        val totalFiles: Int = 0,
        val copiedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val fraction: Float = 0f,
    )

    sealed class MigrationResult {
        data class Success(
            val movedFilesCount: Int,
            val movedBytes: Long,
            val skippedConflictsCount: Int,
            val newCustomPath: String?,
            val cleanedInBackground: Boolean = false,
        ) : MigrationResult()

        data object Cancelled : MigrationResult()

        data class Failure(
            val message: String,
            val cause: Throwable? = null,
        ) : MigrationResult()
    }

    private class MigrationCancelledException : RuntimeException("Data folder migration cancelled")

    private data class PlannedCopy(
        val sourceFile: File,
        val destFile: File,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
        val syncOnWrite: Boolean,
        val preserveModifiedTime: Boolean,
        val existsAtDestination: Boolean,
    )

    private data class PlannedCollection(
        val copies: List<PlannedCopy>,
        val destExistingCount: Int,
    )

    private class CachedScan(
        val sourcePaths: List<String>,
        val destPaths: List<String>,
        val copies: List<PlannedCopy>,
    )

    @Volatile
    private var lastCachedScan: CachedScan? = null

    suspend fun inspectChangeTarget(
        targetTreeUri: Uri?,
        isGameRunning: () -> Boolean,
        onScanProgress: (Int) -> Unit = {},
    ): PreflightResult =
        withContext(Dispatchers.IO) {
            if (isGameRunning()) {
                return@withContext PreflightResult.Rejected(
                    reason = RejectionReason.NOT_WRITABLE,
                    detailPath = "Active game session",
                )
            }

            val currentStatus = directoriesManager.getCustomDataRootStatus()
            val currentConfiguredPath = directoriesManager.getConfiguredCustomDataFolderPath()

            if (targetTreeUri == null) {
                if (currentConfiguredPath == null) {
                    return@withContext PreflightResult.Rejected(RejectionReason.ALREADY_DEFAULT)
                }
                if (currentStatus == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS) {
                    return@withContext PreflightResult.NeedsAllFilesAccess
                }
                if (currentStatus == DirectoriesManager.DataRootStatus.CUSTOM_UNAVAILABLE) {
                    return@withContext PreflightResult.UnreachableCustomSource(
                        unavailablePath = currentConfiguredPath,
                        targetCustomPath = null,
                    )
                }
                val sourceManaged = directoriesManager.getActiveManagedDirectories()
                val destManaged = directoriesManager.getDefaultManagedDirectories()
                val minAvailableDefault =
                    minOf(
                        queryAvailableBytes(appContext.filesDir),
                        queryAvailableBytes(destManaged.savesDir.parentFile ?: appContext.filesDir),
                    )
                return@withContext buildPlan(
                    sourceManaged = sourceManaged,
                    destManaged = destManaged,
                    targetCustomPath = null,
                    usedAutoSubfolder = false,
                    availableBytesOverride = minAvailableDefault,
                    spaceCheckPath = destManaged.savesDir.parentFile ?: appContext.filesDir,
                    onScanProgress = onScanProgress,
                )
            }

            val rawPickedDir =
                ExternalStorageHelper.resolveTreeUriRawDirectory(appContext, targetTreeUri.toString())
                    ?: return@withContext PreflightResult.Rejected(
                        reason = RejectionReason.UNSUPPORTED_URI,
                        detailPath = targetTreeUri.toString(),
                    )

            val needsAllFiles = !ExternalStorageHelper.isAppOwnedDirectory(appContext, rawPickedDir)
            if (needsAllFiles && !ExternalStorageHelper.hasAllFilesAccess(appContext)) {
                return@withContext PreflightResult.NeedsAllFilesAccess
            }

            val (resolvedRoot, autoSubfolder) = normalizeTargetRoot(rawPickedDir)
            val resolvedCanonical = canonicalize(resolvedRoot)

            if (isForbiddenPrivateOrSystemDir(resolvedCanonical)) {
                return@withContext PreflightResult.Rejected(
                    reason = RejectionReason.DISALLOWED_SYSTEM_PATH,
                    detailPath = resolvedCanonical.absolutePath,
                )
            }

            val sourceManaged = directoriesManager.getActiveManagedDirectories()
            if (sourceManaged.root != null && samePath(canonicalize(sourceManaged.root), resolvedCanonical)) {
                return@withContext PreflightResult.Rejected(
                    reason = RejectionReason.SAME_AS_CURRENT,
                    detailPath = resolvedCanonical.absolutePath,
                )
            }

            val overlapsSource =
                sourceManaged.allDirs.any { srcDir ->
                    val srcCanon = canonicalize(srcDir)
                    pathsOverlap(srcCanon, resolvedCanonical)
                } || (sourceManaged.root != null && pathsOverlap(canonicalize(sourceManaged.root), resolvedCanonical))

            if (overlapsSource) {
                return@withContext PreflightResult.Rejected(
                    reason = RejectionReason.OVERLAPS_CURRENT_DATA,
                    detailPath = resolvedCanonical.absolutePath,
                )
            }

            val configuredRomDirs =
                ExternalStorageHelper.getConfiguredExternalFolders(appContext)
                    .mapNotNull { ExternalStorageHelper.resolveTreeUriRawDirectory(appContext, it) }
                    .map { canonicalize(it) }
            val internalRomsCanon = canonicalize(directoriesManager.getInternalRomsDirectory())

            val overlapsRomFolder =
                (configuredRomDirs + internalRomsCanon).any { romDir ->
                    samePath(romDir, resolvedCanonical) || isAncestorOf(resolvedCanonical, romDir)
                }
            if (overlapsRomFolder) {
                return@withContext PreflightResult.Rejected(
                    reason = RejectionReason.OVERLAPS_ROM_FOLDER,
                    detailPath = resolvedCanonical.absolutePath,
                )
            }

            if (!probeDirectoryWritable(resolvedCanonical)) {
                return@withContext PreflightResult.Rejected(
                    reason = RejectionReason.NOT_WRITABLE,
                    detailPath = resolvedCanonical.absolutePath,
                )
            }

            if (currentStatus == DirectoriesManager.DataRootStatus.CUSTOM_UNAVAILABLE && currentConfiguredPath != null) {
                return@withContext PreflightResult.UnreachableCustomSource(
                    unavailablePath = currentConfiguredPath,
                    targetCustomPath = resolvedCanonical.absolutePath,
                    usedAutoSubfolder = autoSubfolder,
                )
            }

            val destManaged = directoriesManager.resolveManagedDirectoriesForRoot(resolvedCanonical)
            buildPlan(
                sourceManaged = sourceManaged,
                destManaged = destManaged,
                targetCustomPath = resolvedCanonical.absolutePath,
                usedAutoSubfolder = autoSubfolder,
                spaceCheckPath = resolvedCanonical,
                onScanProgress = onScanProgress,
            )
        }

    suspend fun executeMigration(
        plan: MigrationPlan,
        conflictResolution: ConflictResolution,
        isGameRunning: () -> Boolean,
        archiveRemapper: (
            suspend (
                oldMediaDir: File,
                newMediaDir: File,
                oldCustomCoversDir: File,
                newCustomCoversDir: File,
            ) -> Unit
        )? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: (MigrationProgress) -> Unit = {},
    ): MigrationResult =
        migrationMutex.withLock {
            withContext(Dispatchers.IO) {
                if (isGameRunning()) {
                    return@withContext MigrationResult.Failure(
                        "Cannot move Data Folder while a game is running.",
                    )
                }

                onProgress(MigrationProgress(phase = MigrationPhase.PREPARING))

                val tempFilesCreated = Collections.synchronizedList(mutableListOf<File>())
                val newDestFilesCreated = Collections.synchronizedList(mutableListOf<File>())
                val createdDirs = Collections.synchronizedList(mutableListOf<File>())
                val copiedItems = Collections.synchronizedList(mutableListOf<PlannedCopy>())
                val skippedItems = Collections.synchronizedList(mutableListOf<PlannedCopy>())
                val ensuredParentDirs = Collections.synchronizedSet(hashSetOf<String>())
                val copiedBytesSoFar = AtomicLong(0L)
                var totalCopyBytes = 0L
                val previousConfiguredPath = directoriesManager.getConfiguredCustomDataFolderPath()
                var dbRemapped = false
                var prefCommitted = false

                try {
                    checkCancelled(isCancelled)
                    DataFolderCleanupWork.awaitAndCleanOverlapping(appContext, plan.destinationDirectories)
                    checkCancelled(isCancelled)
                    Ps2MemoryCards.ejectCard(plan.sourceDirectories.systemDir)
                    Ps2MemoryCards.ejectCard(plan.destinationDirectories.systemDir)

                    val destRoot = plan.destinationDirectories.root
                    if (destRoot != null && !mkdirsTracking(destRoot, createdDirs)) {
                        rollbackDestinationChanges(
                            tempFilesCreated = tempFilesCreated,
                            newDestFilesCreated = newDestFilesCreated,
                            createdDirs = createdDirs,
                            includeCreatedDestFiles = true,
                        )
                        return@withContext MigrationResult.Failure(
                            "Unable to create target Data Folder: ${destRoot.absolutePath}",
                        )
                    }
                    for (dir in plan.destinationDirectories.allDirs) {
                        if (!mkdirsTracking(dir, createdDirs)) {
                            rollbackDestinationChanges(
                                tempFilesCreated = tempFilesCreated,
                                newDestFilesCreated = newDestFilesCreated,
                                createdDirs = createdDirs,
                                includeCreatedDestFiles = true,
                            )
                            return@withContext MigrationResult.Failure(
                                "Unable to create directory: ${dir.absolutePath}",
                            )
                        }
                    }

                    if (destRoot != null && NomediaManager.ensureNomediaInDirectory(destRoot)) {
                        newDestFilesCreated.add(File(destRoot, NomediaManager.NOMEDIA_FILE_NAME))
                    }

                    checkCancelled(isCancelled)

                    val cached = lastCachedScan
                    lastCachedScan = null
                    val srcPaths = plan.sourceDirectories.allDirs.map { it.path }
                    val dstPaths = plan.destinationDirectories.allDirs.map { it.path }
                    val allPlannedCopies =
                        if (cached != null && cached.sourcePaths == srcPaths && cached.destPaths == dstPaths) {
                            cached.copies
                        } else {
                            collectPlannedCopies(plan.sourceDirectories, plan.destinationDirectories).copies
                        }

                    checkCancelled(isCancelled)

                    val javaConflicts = findJavaSaveConflicts(plan, allPlannedCopies)
                    val plannedCopies =
                        if (conflictResolution == ConflictResolution.KEEP_EXISTING) {
                            val keptFolders = javaConflicts.mapTo(hashSetOf()) { it.destFolder }
                            allPlannedCopies.filter {
                                it.existsAtDestination ||
                                    keptFolders.isEmpty() ||
                                    javaSaveFolderOf(plan.destinationDirectories, it.destFile) !in keptFolders
                            }
                        } else {
                            allPlannedCopies
                        }
                    val lostJavaSaves =
                        javaConflicts.map {
                            when (conflictResolution) {
                                ConflictResolution.KEEP_EXISTING -> it.sourceFolder
                                ConflictResolution.OVERWRITE_FROM_SOURCE -> it.destFolder
                            }
                        }

                    val filesToCopy =
                        plannedCopies.filterNot { item ->
                            item.existsAtDestination && conflictResolution == ConflictResolution.KEEP_EXISTING
                        }
                    val bytesRequiredForCopies = filesToCopy.sumOf { it.sizeBytes }
                    val totalWork = copyWorkOf(filesToCopy.size, bytesRequiredForCopies)

                    val lostPs2Cards = findLostPs2Cards(plan, plannedCopies, conflictResolution)
                    val bytesRequired =
                        bytesRequiredForCopies +
                            lostPs2Cards.sumOf { it.length() } +
                            lostJavaSaves.sumOf { folder -> JavaGameSaves.filesOf(folder).sumOf { it.length() } }

                    val spaceCheckDir = destRoot ?: plan.destinationDirectories.savesDir
                    val availableBytes = queryAvailableBytes(spaceCheckDir)
                    if (bytesRequired > 0L && availableBytes < bytesRequired + SAFETY_BUFFER_BYTES) {
                        rollbackDestinationChanges(
                            tempFilesCreated = tempFilesCreated,
                            newDestFilesCreated = newDestFilesCreated,
                            createdDirs = createdDirs,
                            includeCreatedDestFiles = true,
                        )
                        return@withContext MigrationResult.Failure(
                            "Insufficient free storage at destination.",
                        )
                    }

                    totalCopyBytes = bytesRequiredForCopies

                    val replacedPs2Cards = Ps2MemoryCards.ReplacedCards(plan.destinationDirectories.systemDir)
                    lostPs2Cards.forEach { replacedPs2Cards.keepCopy(it, lostPs2CardsDirectory(plan, conflictResolution)) }

                    val replacedJavaSaves = JavaGameSaves.ReplacedSaves(plan.destinationDirectories.savesDir)
                    lostJavaSaves.forEach { replacedJavaSaves.keepCopy(it) }

                    val unfinishedCopies = rememberUnfinishedCopies(plannedCopies.filterNot { it.existsAtDestination })

                    val totalItems = plannedCopies.size
                    val nextCopyIndex = AtomicInteger(0)
                    val processedCount = AtomicInteger(0)
                    val copiedCountSoFar = AtomicInteger(0)
                    val lastProgressMs = AtomicLong(0L)
                    val progressLock = Any()

                    fun reportCopyProgress(fileName: String, force: Boolean = false) {
                        if (isCancelled()) return
                        val done = processedCount.get()
                        val now = SystemClock.elapsedRealtime()
                        if (!force && done > 1 && done < totalItems && now - lastProgressMs.get() < PROGRESS_THROTTLE_MS) {
                            return
                        }
                        synchronized(progressLock) {
                            if (isCancelled()) return
                            val currentDone = processedCount.get()
                            if (force || currentDone == 1 || currentDone == totalItems || now - lastProgressMs.get() >= PROGRESS_THROTTLE_MS) {
                                lastProgressMs.set(now)
                                onProgress(
                                    MigrationProgress(
                                        phase = MigrationPhase.COPYING,
                                        currentFileName = fileName,
                                        processedFiles = (currentDone - 1).coerceAtLeast(0),
                                        totalFiles = totalItems,
                                        copiedBytes = copiedBytesSoFar.get(),
                                        totalBytes = totalCopyBytes,
                                        fraction = copyWorkOf(copiedCountSoFar.get(), copiedBytesSoFar.get()) / totalWork,
                                    ),
                                )
                            }
                        }
                    }

                    val workers = minOf(PARALLEL_WORKERS, totalItems.coerceAtLeast(1))
                    if (totalItems > 0) {
                        coroutineScope {
                            repeat(workers) {
                                launch(Dispatchers.IO) {
                                    val workerBuffer = ByteArray(COPY_BUFFER_BYTES)
                                    val localCopied = mutableListOf<PlannedCopy>()
                                    val localSkipped = mutableListOf<PlannedCopy>()
                                    while (true) {
                                        coroutineContext.ensureActive()
                                        checkCancelled(isCancelled)
                                        val idx = nextCopyIndex.getAndIncrement()
                                        if (idx >= totalItems) break
                                        val item = plannedCopies[idx]
                                        if (item.existsAtDestination && conflictResolution == ConflictResolution.KEEP_EXISTING) {
                                            localSkipped.add(item)
                                            processedCount.incrementAndGet()
                                            reportCopyProgress(item.sourceFile.name)
                                            continue
                                        }
                                        copyPlannedFile(
                                            item = item,
                                            tempFilesCreated = tempFilesCreated,
                                            newDestFilesCreated = newDestFilesCreated,
                                            ensuredDirs = ensuredParentDirs,
                                            createdDirs = createdDirs,
                                            buffer = workerBuffer,
                                            isCancelled = isCancelled,
                                        )
                                        localCopied.add(item)
                                        copiedBytesSoFar.addAndGet(item.sizeBytes)
                                        copiedCountSoFar.incrementAndGet()
                                        processedCount.incrementAndGet()
                                        reportCopyProgress(item.sourceFile.name)
                                    }
                                    copiedItems.addAll(localCopied)
                                    skippedItems.addAll(localSkipped)
                                }
                            }
                        }
                    }

                    checkCancelled(isCancelled)

                    val totalCopiedBytesFinal = copiedBytesSoFar.get()
                    onProgress(
                        MigrationProgress(
                            phase = MigrationPhase.VERIFYING,
                            processedFiles = plannedCopies.size,
                            totalFiles = plannedCopies.size,
                            copiedBytes = totalCopiedBytesFinal,
                            totalBytes = totalCopyBytes,
                        ),
                    )

                    val copiedCount = copiedItems.size
                    if (copiedCount > 0) {
                        val verifyIndex = AtomicInteger(0)
                        coroutineScope {
                            repeat(minOf(PARALLEL_WORKERS, copiedCount)) {
                                launch(Dispatchers.IO) {
                                    while (true) {
                                        coroutineContext.ensureActive()
                                        checkCancelled(isCancelled)
                                        val idx = verifyIndex.getAndIncrement()
                                        if (idx >= copiedCount) break
                                        val item = copiedItems[idx]
                                        if (!item.destFile.isFile || item.destFile.length() != item.sizeBytes) {
                                            throw IllegalStateException(
                                                "Verification failed for migrated file: ${item.destFile.absolutePath}",
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val skippedCount = skippedItems.size
                    if (skippedCount > 0) {
                        val skipVerifyIndex = AtomicInteger(0)
                        coroutineScope {
                            repeat(minOf(PARALLEL_WORKERS, skippedCount)) {
                                launch(Dispatchers.IO) {
                                    while (true) {
                                        coroutineContext.ensureActive()
                                        checkCancelled(isCancelled)
                                        val idx = skipVerifyIndex.getAndIncrement()
                                        if (idx >= skippedCount) break
                                        val item = skippedItems[idx]
                                        if (!item.destFile.isFile) {
                                            throw IllegalStateException(
                                                "Verification failed for preserved destination file: ${item.destFile.absolutePath}",
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    writeCachesToDisk()
                    checkCancelled(isCancelled)
                    unfinishedCopies.delete()

                    if (conflictResolution == ConflictResolution.OVERWRITE_FROM_SOURCE) {
                        javaConflicts.forEach { it.deleteLeftoverFiles() }
                    }

                    onProgress(
                        MigrationProgress(
                            phase = MigrationPhase.UPDATING_DATABASE,
                            processedFiles = plannedCopies.size,
                            totalFiles = plannedCopies.size,
                            copiedBytes = totalCopiedBytesFinal,
                            totalBytes = totalCopyBytes,
                        ),
                    )

                    remapDatabaseAndArchiveUris(
                        oldManaged = plan.sourceDirectories,
                        newManaged = plan.destinationDirectories,
                        archiveRemapper = archiveRemapper,
                    )
                    dbRemapped = true

                    commitConfiguredPath(plan.targetCustomPath)
                    prefCommitted = true
                    writeCachesToDisk()

                    val previousNomediaPaths =
                        buildList {
                            plan.sourceDirectories.root?.let { add(it.absolutePath) }
                            plan.sourceDirectories.allDirs.forEach { add(it.absolutePath) }
                        }

                    NomediaManager.ensureAllProtectedNomedia(appContext, forceMediaScan = true)

                    val cleanedInBackground =
                        if (plannedCopies.size > SYNC_CLEANUP_FILE_LIMIT) {
                            scheduleBackgroundCleanupOfOldManagedDirectories(
                                oldManaged = plan.sourceDirectories,
                                previousNomediaPaths = previousNomediaPaths,
                            )
                        } else {
                            onProgress(
                                MigrationProgress(
                                    phase = MigrationPhase.CLEANING_OLD,
                                    processedFiles = plannedCopies.size,
                                    totalFiles = plannedCopies.size,
                                    copiedBytes = totalCopiedBytesFinal,
                                    totalBytes = totalCopyBytes,
                                ),
                            )
                            cleanupOldManagedDirectories(plan.sourceDirectories, plannedCopies)
                            NomediaManager.scanPaths(appContext, previousNomediaPaths)
                            false
                        }

                    MigrationResult.Success(
                        movedFilesCount = copiedItems.size,
                        movedBytes = totalCopiedBytesFinal,
                        skippedConflictsCount = skippedItems.size,
                        newCustomPath = plan.targetCustomPath,
                        cleanedInBackground = cleanedInBackground,
                    )
                } catch (_: MigrationCancelledException) {
                    Timber.i("Data folder migration cancelled by user; rolling back partial destination changes")
                    withContext(NonCancellable) {
                        onProgress(
                            MigrationProgress(
                                phase = MigrationPhase.CANCELLING,
                                processedFiles = copiedItems.size,
                                totalFiles = copiedItems.size,
                                copiedBytes = copiedBytesSoFar.get(),
                                totalBytes = totalCopyBytes,
                            ),
                        )
                        rollbackDestinationChanges(
                            tempFilesCreated = tempFilesCreated,
                            newDestFilesCreated = newDestFilesCreated,
                            createdDirs = createdDirs,
                            includeCreatedDestFiles = !dbRemapped,
                        )
                    }
                    MigrationResult.Cancelled
                } catch (t: Throwable) {
                    Timber.e(t, "Data folder migration failed; rolling back state")
                    withContext(NonCancellable) {
                        var rollbackSucceeded = true
                        if (prefCommitted) {
                            runCatching { commitConfiguredPath(previousConfiguredPath) }
                                .onFailure { rollbackSucceeded = false }
                        }
                        if (dbRemapped) {
                            runCatching {
                                remapDatabaseAndArchiveUris(
                                    oldManaged = plan.destinationDirectories,
                                    newManaged = plan.sourceDirectories,
                                    archiveRemapper = archiveRemapper,
                                )
                            }.onFailure { rollbackSucceeded = false }
                        }
                        rollbackDestinationChanges(
                            tempFilesCreated = tempFilesCreated,
                            newDestFilesCreated = newDestFilesCreated,
                            createdDirs = createdDirs,
                            includeCreatedDestFiles = !dbRemapped || rollbackSucceeded,
                        )
                    }
                    MigrationResult.Failure(
                        message = t.message ?: "Migration failed",
                        cause = t,
                    )
                }
            }
        }

    suspend fun switchTargetWithoutSourceMigration(
        targetCustomPath: String?,
        isGameRunning: () -> Boolean,
    ): MigrationResult =
        migrationMutex.withLock {
            withContext(Dispatchers.IO) {
                if (isGameRunning()) {
                    return@withContext MigrationResult.Failure(
                        "Cannot change Data Folder while a game is running.",
                    )
                }
                runCatching {
                    val destManaged =
                        directoriesManager.resolveManagedDirectoriesForRoot(
                            targetCustomPath?.let { File(it) },
                        )
                    DataFolderCleanupWork.awaitAndCleanOverlapping(appContext, destManaged)
                    deleteUnfinishedCopies()
                    destManaged.root?.let { root ->
                        if (!root.exists() && !root.mkdirs()) {
                            throw IllegalStateException("Unable to create target Data Folder: ${root.absolutePath}")
                        }
                    }
                    destManaged.allDirs.forEach { dir ->
                        if (!dir.exists() && !dir.mkdirs()) {
                            throw IllegalStateException("Unable to create directory: ${dir.absolutePath}")
                        }
                    }
                    commitConfiguredPath(targetCustomPath)
                    NomediaManager.ensureAllProtectedNomedia(appContext, forceMediaScan = true)
                    MigrationResult.Success(
                        movedFilesCount = 0,
                        movedBytes = 0L,
                        skippedConflictsCount = 0,
                        newCustomPath = targetCustomPath,
                    )
                }.getOrElse { t ->
                    MigrationResult.Failure(t.message ?: "Failed switching Data Folder", t)
                }
            }
        }

    private suspend fun buildPlan(
        sourceManaged: DirectoriesManager.ManagedDataDirectories,
        destManaged: DirectoriesManager.ManagedDataDirectories,
        targetCustomPath: String?,
        usedAutoSubfolder: Boolean,
        spaceCheckPath: File,
        availableBytesOverride: Long? = null,
        onScanProgress: (Int) -> Unit = {},
    ): PreflightResult {
        DataFolderCleanupWork.awaitAndCleanOverlapping(appContext, destManaged)
        deleteUnfinishedCopies()
        runCatching {
            Ps2MemoryCards.ejectCard(sourceManaged.systemDir)
            Ps2MemoryCards.ejectCard(destManaged.systemDir)
        }.onFailure { Timber.w(it, "Failed to eject the PS2 memory card") }
        val collection = collectPlannedCopies(sourceManaged, destManaged, onScanProgress)
        val plannedCopies = collection.copies
        lastCachedScan =
            CachedScan(
                sourcePaths = sourceManaged.allDirs.map { it.path },
                destPaths = destManaged.allDirs.map { it.path },
                copies = plannedCopies,
            )
        val totalBytes = plannedCopies.sumOf { it.sizeBytes }
        val conflictCount = plannedCopies.count { it.existsAtDestination }
        val destExistingCount = collection.destExistingCount
        val availableBytes = availableBytesOverride ?: queryAvailableBytes(spaceCheckPath)

        val spaceNeeded =
            if (totalBytes > 0L) {
                totalBytes + SAFETY_BUFFER_BYTES
            } else {
                0L
            }
        if (spaceNeeded > availableBytes) {
            return PreflightResult.Rejected(
                reason = RejectionReason.INSUFFICIENT_SPACE,
                detailPath = spaceCheckPath.absolutePath,
                requiredBytes = spaceNeeded,
                availableBytes = availableBytes,
            )
        }

        return PreflightResult.Ready(
            MigrationPlan(
                sourceDirectories = sourceManaged,
                destinationDirectories = destManaged,
                targetCustomPath = targetCustomPath,
                usedAutoSubfolder = usedAutoSubfolder,
                sourceFileCount = plannedCopies.size,
                sourceTotalBytes = totalBytes,
                destinationAvailableBytes = availableBytes,
                conflictingFileCount = conflictCount,
                destinationExistingFileCount = destExistingCount,
            ),
        )
    }

    private data class ScannedManagedFile(
        val file: File,
        val relativePath: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
    )

    private suspend fun collectPlannedCopies(
        sourceManaged: DirectoriesManager.ManagedDataDirectories,
        destManaged: DirectoriesManager.ManagedDataDirectories,
        onScanProgress: (Int) -> Unit = {},
    ): PlannedCollection =
        coroutineScope {
            val destByName = destManaged.entries.toMap()
            val scannedCount = AtomicInteger(0)
            val lastProgressMs = AtomicLong(0L)

            fun notifyScanned(force: Boolean = false) {
                val count = scannedCount.get()
                val now = SystemClock.elapsedRealtime()
                if (force || now - lastProgressMs.get() >= PROGRESS_THROTTLE_MS) {
                    lastProgressMs.set(now)
                    onScanProgress(count)
                }
            }

            val destIndexJobs =
                destManaged.entries.map { (dirName, destDir) ->
                    dirName to
                        async(Dispatchers.IO) {
                            coroutineContext.ensureActive()
                            if (!destDir.exists() || !destDir.isDirectory) {
                                emptySet<String>()
                            } else {
                                scanManagedFiles(destDir, scannedCount = null) { }
                                    .mapTo(hashSetOf()) { it.relativePath }
                            }
                        }
                }.toMap()

            val sourceJobs =
                sourceManaged.entries.map { (dirName, srcDir) ->
                    async(Dispatchers.IO) {
                        coroutineContext.ensureActive()
                        if (!srcDir.exists() || !srcDir.isDirectory) return@async emptyList()
                        val destDir = destByName[dirName] ?: return@async emptyList()
                        val destExistingSet = destIndexJobs[dirName]?.await().orEmpty()
                        val syncOnWrite =
                            dirName == DirectoriesManager.DIR_SAVES ||
                                dirName == DirectoriesManager.DIR_STATES
                        val preserveModified =
                            syncOnWrite || dirName == DirectoriesManager.DIR_SYSTEM
                        val sourceFiles =
                            scanManagedFiles(srcDir, scannedCount) {
                                notifyScanned()
                            }
                        sourceFiles.map { entry ->
                            PlannedCopy(
                                sourceFile = entry.file,
                                destFile = File(destDir, entry.relativePath),
                                sizeBytes = entry.sizeBytes,
                                lastModifiedMs = entry.lastModifiedMs,
                                syncOnWrite = syncOnWrite || Ps2MemoryCards.isCardPath(entry.relativePath),
                                preserveModifiedTime = preserveModified,
                                existsAtDestination = entry.relativePath in destExistingSet,
                            )
                        }
                    }
                }

            val items = sourceJobs.awaitAll().flatten()
            val destExistingTotal = destIndexJobs.values.sumOf { it.await().size }
            notifyScanned(force = true)
            PlannedCollection(copies = items, destExistingCount = destExistingTotal)
        }

    private suspend fun scanManagedFiles(
        rootDir: File,
        scannedCount: AtomicInteger?,
        onProgressTick: () -> Unit,
    ): List<ScannedManagedFile> {
        val result = mutableListOf<ScannedManagedFile>()
        val job = coroutineContext[kotlinx.coroutines.Job]
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val rootPath = rootDir.toPath()
            runCatching {
                Files.walkFileTree(
                    rootPath,
                    object : SimpleFileVisitor<Path>() {
                        override fun visitFile(
                            file: Path,
                            attrs: BasicFileAttributes,
                        ): FileVisitResult {
                            if (job?.isActive == false) {
                                return FileVisitResult.TERMINATE
                            }
                            if (attrs.isRegularFile) {
                                val name = file.fileName?.toString().orEmpty()
                                if (name != NomediaManager.NOMEDIA_FILE_NAME && !name.endsWith(TEMP_SUFFIX)) {
                                    val rel = rootPath.relativize(file).toString().replace('\\', '/')
                                    result.add(
                                        ScannedManagedFile(
                                            file = file.toFile(),
                                            relativePath = rel,
                                            sizeBytes = attrs.size(),
                                            lastModifiedMs = attrs.lastModifiedTime().toMillis(),
                                        ),
                                    )
                                    scannedCount?.incrementAndGet()
                                    if (scannedCount != null && scannedCount.get() % SCAN_PROGRESS_BATCH == 0) {
                                        onProgressTick()
                                    }
                                }
                            }
                            return FileVisitResult.CONTINUE
                        }

                        override fun visitFileFailed(
                            file: Path,
                            exc: java.io.IOException?,
                        ): FileVisitResult = FileVisitResult.CONTINUE
                    },
                )
            }
            coroutineContext.ensureActive()
        } else {
            val stack = ArrayDeque<Pair<File, String>>()
            stack.addLast(rootDir to "")
            while (stack.isNotEmpty()) {
                coroutineContext.ensureActive()
                val (dir, relPrefix) = stack.removeLast()
                val children = dir.listFiles() ?: continue
                for (child in children) {
                    val name = child.name
                    val rel = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                    if (child.isDirectory) {
                        stack.addLast(child to rel)
                    } else if (child.isFile && name != NomediaManager.NOMEDIA_FILE_NAME && !name.endsWith(TEMP_SUFFIX)) {
                        result.add(
                            ScannedManagedFile(
                                file = child,
                                relativePath = rel,
                                sizeBytes = child.length(),
                                lastModifiedMs = child.lastModified(),
                            ),
                        )
                        scannedCount?.incrementAndGet()
                        if (scannedCount != null && scannedCount.get() % SCAN_PROGRESS_BATCH == 0) {
                            onProgressTick()
                        }
                    }
                }
            }
        }
        return result
    }

    private fun lostPs2CardsDirectory(
        plan: MigrationPlan,
        conflictResolution: ConflictResolution,
    ): File =
        when (conflictResolution) {
            ConflictResolution.KEEP_EXISTING -> plan.sourceDirectories.systemDir
            ConflictResolution.OVERWRITE_FROM_SOURCE -> plan.destinationDirectories.systemDir
        }

    private fun findLostPs2Cards(
        plan: MigrationPlan,
        plannedCopies: List<PlannedCopy>,
        conflictResolution: ConflictResolution,
    ): List<File> {
        val lostDirectory = lostPs2CardsDirectory(plan, conflictResolution)
        val losesSource = conflictResolution == ConflictResolution.KEEP_EXISTING
        return plannedCopies
            .filter { it.existsAtDestination }
            .mapNotNull { item ->
                val lostFile = if (losesSource) item.sourceFile else item.destFile
                Ps2MemoryCards.findCard(lostDirectory, lostFile)
                    ?.takeUnless { Ps2MemoryCards.hasSameContent(item.sourceFile, item.destFile) }
            }
            .distinct()
    }

    private class JavaSaveConflict(
        val sourceFolder: File,
        val destFolder: File,
    ) {
        fun deleteLeftoverFiles() {
            JavaGameSaves.filesOf(destFolder)
                .filterNot { File(sourceFolder, it.relativeTo(destFolder).path).isFile }
                .forEach { it.delete() }
        }
    }

    private fun javaSaveFolderOf(
        directories: DirectoriesManager.ManagedDataDirectories,
        file: File,
    ): File? = JavaGameSaves.findFolder(directories.savesDir, file)

    private fun findJavaSaveConflicts(
        plan: MigrationPlan,
        plannedCopies: List<PlannedCopy>,
    ): List<JavaSaveConflict> =
        plannedCopies
            .mapNotNull { item ->
                val destFolder = javaSaveFolderOf(plan.destinationDirectories, item.destFile)
                val sourceFolder = javaSaveFolderOf(plan.sourceDirectories, item.sourceFile)
                if (sourceFolder != null && destFolder != null) sourceFolder to destFolder else null
            }
            .distinct()
            .filter { (sourceFolder, destFolder) ->
                JavaGameSaves.filesOf(destFolder).isNotEmpty() && !JavaGameSaves.hasSameFiles(sourceFolder, destFolder)
            }
            .map { (sourceFolder, destFolder) -> JavaSaveConflict(sourceFolder, destFolder) }

    private fun copyWorkOf(
        fileCount: Int,
        bytes: Long,
    ): Float = (fileCount * WORK_BYTES_PER_FILE + bytes).toFloat()

    private fun checkCancelled(isCancelled: () -> Boolean) {
        if (isCancelled()) {
            throw MigrationCancelledException()
        }
    }

    private fun ensureParentDir(
        parent: File,
        ensuredDirs: MutableSet<String>,
        createdDirs: MutableList<File>,
    ) {
        val path = parent.path
        if (ensuredDirs.contains(path)) return
        synchronized(createdDirs) {
            if (ensuredDirs.contains(path)) return
            mkdirsTracking(parent, createdDirs)
            if (!parent.isDirectory) {
                throw IllegalStateException("Cannot create directory ${parent.absolutePath}")
            }
            ensuredDirs.add(path)
        }
    }

    private fun mkdirsTracking(
        targetDir: File,
        createdDirs: MutableList<File>,
    ): Boolean {
        if (targetDir.exists()) return targetDir.isDirectory
        val missingChain = ArrayList<File>()
        var current: File? = targetDir
        while (current != null && !current.exists()) {
            missingChain.add(current)
            current = current.parentFile
        }
        val created = targetDir.mkdirs()
        if (created || targetDir.isDirectory) {
            for (i in missingChain.lastIndex downTo 0) {
                val dir = missingChain[i]
                if (dir.isDirectory) {
                    createdDirs.add(dir)
                }
            }
            return true
        }
        return false
    }

    private fun copyPlannedFile(
        item: PlannedCopy,
        tempFilesCreated: MutableList<File>,
        newDestFilesCreated: MutableList<File>,
        ensuredDirs: MutableSet<String>,
        createdDirs: MutableList<File>,
        buffer: ByteArray,
        isCancelled: () -> Boolean,
    ) {
        checkCancelled(isCancelled)
        val sourceFile = item.sourceFile
        val destFile = item.destFile
        val parent = destFile.parentFile ?: throw IllegalStateException("Missing parent for ${destFile.path}")
        ensureParentDir(parent, ensuredDirs, createdDirs)

        val writtenFile =
            if (item.existsAtDestination) {
                File(parent, "${destFile.name}$TEMP_SUFFIX").also { tempFilesCreated.add(it) }
            } else {
                destFile.also { newDestFilesCreated.add(it) }
            }

        FileInputStream(sourceFile).use { input ->
            FileOutputStream(writtenFile, false).use { output ->
                var chunk = 0
                while (true) {
                    if ((chunk++ and 7) == 0 && isCancelled()) {
                        throw MigrationCancelledException()
                    }
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
                output.flush()
                if (item.syncOnWrite) {
                    runCatching { output.fd.sync() }
                }
            }
        }

        checkCancelled(isCancelled)

        if (item.existsAtDestination) {
            replaceDestinationFile(item, writtenFile, buffer, isCancelled)
        }

        if (item.preserveModifiedTime && item.lastModifiedMs > 0L) {
            runCatching { destFile.setLastModified(item.lastModifiedMs) }
        }
    }

    private fun replaceDestinationFile(
        item: PlannedCopy,
        writtenFile: File,
        buffer: ByteArray,
        isCancelled: () -> Boolean,
    ) {
        val destFile = item.destFile
        var renamed = writtenFile.renameTo(destFile)
        if (!renamed && destFile.exists()) {
            if (!destFile.delete()) {
                throw IllegalStateException("Cannot replace existing file ${destFile.absolutePath}")
            }
            renamed = writtenFile.renameTo(destFile)
        }

        if (!renamed) {
            FileInputStream(writtenFile).use { input ->
                FileOutputStream(destFile, false).use { output ->
                    var chunk = 0
                    while (true) {
                        if ((chunk++ and 7) == 0 && isCancelled()) {
                            throw MigrationCancelledException()
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                    if (item.syncOnWrite) {
                        runCatching { output.fd.sync() }
                    }
                }
            }
            writtenFile.delete()
        }
    }

    private fun rememberUnfinishedCopies(copies: List<PlannedCopy>): File {
        val listsDir = File(appContext.filesDir, UNFINISHED_COPIES_DIR_NAME)
        listsDir.mkdirs()
        val list = File(listsDir, System.currentTimeMillis().toString())
        FileOutputStream(list, false).use { output ->
            val entries = copies.joinToString("") { "${it.sizeBytes}|${it.destFile.path}$UNFINISHED_COPIES_SEPARATOR" }
            output.write(entries.toByteArray())
            output.fd.sync()
        }
        return list
    }

    private fun deleteUnfinishedCopies() {
        val lists = File(appContext.filesDir, UNFINISHED_COPIES_DIR_NAME).listFiles() ?: return
        val activeDirs = directoriesManager.getActiveManagedDirectories().allDirs
        lists.forEach { list ->
            val remaining =
                list.readText().split(UNFINISHED_COPIES_SEPARATOR).dropLast(1).count { entry ->
                    val file = File(entry.substringAfter('|'))
                    val isActive = activeDirs.any { isAncestorOf(it, file) }
                    !isActive && !deleteIfUnfinished(file, entry.substringBefore('|').toLong())
                }
            if (remaining == 0) {
                list.delete()
            }
        }
    }

    private fun deleteIfUnfinished(
        file: File,
        expectedBytes: Long,
    ): Boolean {
        val isReachable = generateSequence(file.parentFile) { it.parentFile }.first { it.exists() }.canWrite()
        if (!isReachable) return false
        return !file.isFile || file.length() >= expectedBytes || file.delete()
    }

    private suspend fun remapDatabaseAndArchiveUris(
        oldManaged: DirectoriesManager.ManagedDataDirectories,
        newManaged: DirectoriesManager.ManagedDataDirectories,
        archiveRemapper: (
            suspend (
                oldMediaDir: File,
                newMediaDir: File,
                oldCustomCoversDir: File,
                newCustomCoversDir: File,
            ) -> Unit
        )?,
    ) {
        val gameDao = retrogradeDatabase.gameDao()
        val detailsDao = retrogradeDatabase.gameDetailsDao()
        val mediaMapper = MediaUriRemapper.PrefixMapper(oldManaged.mediaDir, newManaged.mediaDir)
        val customCoverMapper = MediaUriRemapper.PrefixMapper(oldManaged.customCoversDir, newManaged.customCoversDir)

        retrogradeDatabase.withTransaction {
            val gamesToUpdate =
                gameDao.selectGamesWithUrls().mapNotNull { game ->
                    val updated =
                        MediaUriRemapper.remapGameUrls(
                            game = game,
                            oldMediaDir = oldManaged.mediaDir,
                            newMediaDir = newManaged.mediaDir,
                            oldCustomCoversDir = oldManaged.customCoversDir,
                            newCustomCoversDir = newManaged.customCoversDir,
                            mediaMapper = mediaMapper,
                            customCoverMapper = customCoverMapper,
                        )
                    updated.takeIf { it != game }
                }
            if (gamesToUpdate.isNotEmpty()) {
                gameDao.update(gamesToUpdate)
            }

            val detailsToUpdate =
                detailsDao.getDetailsWithUrls().mapNotNull { details ->
                    val updated =
                        MediaUriRemapper.remapGameDetailsUrls(
                            details = details,
                            oldMediaDir = oldManaged.mediaDir,
                            newMediaDir = newManaged.mediaDir,
                            mediaMapper = mediaMapper,
                            oldCustomCoversDir = oldManaged.customCoversDir,
                            newCustomCoversDir = newManaged.customCoversDir,
                            customCoverMapper = customCoverMapper,
                        )
                    updated.takeIf { it != details }
                }
            if (detailsToUpdate.isNotEmpty()) {
                detailsDao.updateAll(detailsToUpdate)
            }
        }

        archiveRemapper?.invoke(
            oldManaged.mediaDir,
            newManaged.mediaDir,
            oldManaged.customCoversDir,
            newManaged.customCoversDir,
        )
    }

    private fun commitConfiguredPath(customPath: String?) {
        val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
        val key = appContext.getString(R.string.pref_key_custom_data_folder)
        val committed =
            prefs.edit().apply {
                if (customPath.isNullOrBlank()) {
                    remove(key)
                } else {
                    putString(key, customPath)
                }
            }.commit()
        if (!committed) {
            throw IllegalStateException("Failed to persist custom Data Folder preference.")
        }
    }

    private fun writeCachesToDisk() {
        runCatching { Runtime.getRuntime().exec("sync").waitFor() }
            .onFailure { Timber.w(it, "Failed writing caches to disk") }
    }

    private suspend fun deleteFilesInParallel(
        count: Int,
        fileAt: (Int) -> File,
    ) {
        if (count <= 0) return
        val index = AtomicInteger(0)
        coroutineScope {
            repeat(minOf(CLEANUP_WORKERS, count)) {
                launch(Dispatchers.IO) {
                    while (true) {
                        val idx = index.getAndIncrement()
                        if (idx >= count) break
                        runCatching { fileAt(idx).delete() }
                    }
                }
            }
        }
    }

    private suspend fun rollbackDestinationChanges(
        tempFilesCreated: List<File>,
        newDestFilesCreated: List<File>,
        createdDirs: List<File>,
        includeCreatedDestFiles: Boolean,
    ) {
        deleteFilesInParallel(tempFilesCreated.size) { tempFilesCreated[it] }
        if (includeCreatedDestFiles) {
            deleteFilesInParallel(newDestFilesCreated.size) { newDestFilesCreated[it] }
            val dirsByDepth =
                createdDirs
                    .distinctBy { it.path }
                    .sortedByDescending { it.path.length }
            dirsByDepth.forEach { dir ->
                if (dir.isDirectory && dir.listFiles().isNullOrEmpty()) {
                    runCatching { dir.delete() }
                }
            }
        }
        runCatching { deleteUnfinishedCopies() }
            .onFailure { Timber.w(it, "Failed deleting unfinished copies") }
    }

    private fun scheduleBackgroundCleanupOfOldManagedDirectories(
        oldManaged: DirectoriesManager.ManagedDataDirectories,
        previousNomediaPaths: List<String>,
    ): Boolean {
        val dirsToDelete = mutableListOf<File>()
        val emptyRootsToPrune = mutableListOf<File>()

        if (oldManaged.root == null) {
            val batchId = "batch_${System.currentTimeMillis()}_${System.nanoTime()}"
            if (oldManaged.systemDir.exists()) {
                val internalBatch = File(appContext.cacheDir, "$CLEANUP_STAGING_DIR_NAME/$batchId")
                val stagedSystem = File(internalBatch, oldManaged.systemDir.name)
                internalBatch.mkdirs()
                NomediaManager.ensureNomediaInDirectory(internalBatch)
                if (!stagedSystem.exists() && oldManaged.systemDir.renameTo(stagedSystem)) {
                    dirsToDelete.add(stagedSystem)
                    emptyRootsToPrune.add(internalBatch)
                } else {
                    DataFolderCleanupWork.pruneEmptyRootWithNomedia(internalBatch)
                    dirsToDelete.add(oldManaged.systemDir)
                }
            }

            val extBase = oldManaged.savesDir.parentFile
            val extCache = appContext.externalCacheDir
            val extManagedDirs =
                listOf(
                    oldManaged.savesDir,
                    oldManaged.statesDir,
                    oldManaged.statePreviewsDir,
                    oldManaged.mediaDir,
                    oldManaged.customCoversDir,
                ).filter { it.exists() }
            if (extManagedDirs.isNotEmpty()) {
                val canStageExternal =
                    extCache != null &&
                        extBase != null &&
                        extCache.parentFile?.path == extBase.parentFile?.path
                val extBatch =
                    if (canStageExternal) {
                        File(extCache, "$CLEANUP_STAGING_DIR_NAME/$batchId").also {
                            it.mkdirs()
                            NomediaManager.ensureNomediaInDirectory(it)
                        }
                    } else {
                        null
                    }
                var stagedAnyExt = false
                extManagedDirs.forEach { dir ->
                    val staged = extBatch?.let { File(it, dir.name) }
                    if (staged != null && !staged.exists() && dir.renameTo(staged)) {
                        dirsToDelete.add(staged)
                        stagedAnyExt = true
                    } else {
                        dirsToDelete.add(dir)
                    }
                }
                if (extBatch != null) {
                    if (stagedAnyExt) {
                        emptyRootsToPrune.add(extBatch)
                    } else {
                        DataFolderCleanupWork.pruneEmptyRootWithNomedia(extBatch)
                    }
                }
            }
        } else {
            oldManaged.allDirs.forEach { dir ->
                if (dir.exists()) {
                    dirsToDelete.add(dir)
                }
            }
            emptyRootsToPrune.add(oldManaged.root)
        }

        if (dirsToDelete.isEmpty() && emptyRootsToPrune.isEmpty()) {
            NomediaManager.scanPaths(appContext, previousNomediaPaths)
            return false
        }

        DataFolderCleanupWork.enqueueCleanup(
            context = appContext,
            targetDirs = dirsToDelete,
            emptyRootsToPrune = emptyRootsToPrune,
            nomediaScanPaths = previousNomediaPaths,
        )
        return true
    }

    private suspend fun cleanupOldManagedDirectories(
        oldManaged: DirectoriesManager.ManagedDataDirectories,
        migratedItems: List<PlannedCopy>,
    ) {
        deleteFilesInParallel(migratedItems.size) { migratedItems[it].sourceFile }

        val existingDirs = oldManaged.allDirs.filter { it.exists() }
        if (existingDirs.isNotEmpty()) {
            coroutineScope {
                existingDirs.forEach { dir ->
                    launch(Dispatchers.IO) {
                        runCatching { DataFolderCleanupWork.deleteDirectoryTreeFast(dir) }
                            .onFailure { Timber.w(it, "Failed cleaning old managed dir ${dir.absolutePath}") }
                    }
                }
            }
        }
        oldManaged.root?.let { oldRoot ->
            DataFolderCleanupWork.pruneEmptyRootWithNomedia(oldRoot)
        }
    }

    private fun normalizeTargetRoot(rawDir: File): Pair<File, Boolean> {
        val canon = canonicalize(rawDir)
        val isVolumeRoot = isStorageVolumeRoot(canon)
        val isProtectedTopLevelBucket = isProtectedSharedTopLevelBucket(canon)
        return if (isVolumeRoot || isProtectedTopLevelBucket) {
            File(canon, AUTO_SUBFOLDER_NAME) to true
        } else {
            canon to false
        }
    }

    private fun isStorageVolumeRoot(dir: File): Boolean {
        val primaryRoot = runCatching { Environment.getExternalStorageDirectory().canonicalPath }.getOrNull()
        val path = dir.path
        if (primaryRoot != null && path == primaryRoot) return true
        return dir.parentFile?.path == "/storage"
    }

    private fun isProtectedSharedTopLevelBucket(dir: File): Boolean {
        val parent = dir.parentFile ?: return false
        if (!isStorageVolumeRoot(parent)) return false
        val protectedNames = setOf(
            Environment.DIRECTORY_DCIM,
            Environment.DIRECTORY_PICTURES,
            Environment.DIRECTORY_MOVIES,
            Environment.DIRECTORY_MUSIC,
            Environment.DIRECTORY_DOWNLOADS,
            Environment.DIRECTORY_DOCUMENTS,
            "Android",
        )
        return dir.name in protectedNames
    }

    private fun isForbiddenPrivateOrSystemDir(dir: File): Boolean {
        val path = dir.path
        val privateRoots =
            listOfNotNull(
                appContext.filesDir,
                appContext.cacheDir,
                appContext.getExternalFilesDir(null),
            ).map { canonicalize(it) }

        if (privateRoots.any { priv -> samePath(dir, priv) || isAncestorOf(priv, dir) || isAncestorOf(dir, priv) }) {
            return true
        }

        val forbiddenPrefixes = listOf("/system", "/vendor", "/product", "/data")
        if (path == "/" || path == "/storage" || path == "/storage/emulated") return true
        if (forbiddenPrefixes.any { prefix -> path == prefix || path.startsWith("$prefix/") }) {
            return true
        }

        val androidSegment = "${File.separator}Android${File.separator}"
        return path.contains(androidSegment) && !ExternalStorageHelper.isAppOwnedDirectory(appContext, dir)
    }

    private fun probeDirectoryWritable(targetDir: File): Boolean {
        return runCatching {
            var probeBase = targetDir
            if (!targetDir.exists()) {
                var current: File? = targetDir.parentFile
                while (current != null && !current.exists()) {
                    current = current.parentFile
                }
                if (current == null || !current.isDirectory || !current.canWrite()) {
                    return false
                }
                probeBase = current
            } else if (!targetDir.isDirectory || !targetDir.canWrite()) {
                return false
            }

            val probeFile = File(probeBase, ".alpha_lemuroid_probe_${System.currentTimeMillis()}")
            if (!probeFile.createNewFile()) {
                return false
            }
            val written = runCatching {
                FileOutputStream(probeFile).use { it.write(byteArrayOf(1)) }
                true
            }.getOrDefault(false)
            probeFile.delete()
            written
        }.getOrDefault(false)
    }

    private fun queryAvailableBytes(dir: File): Long {
        var existing: File? = dir
        while (existing != null && !existing.exists()) {
            existing = existing.parentFile
        }
        val target = existing ?: return 0L
        return runCatching {
            val stat = StatFs(target.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
    }

    private fun canonicalize(file: File): File =
        runCatching { file.canonicalFile }.getOrElse { file.absoluteFile }

    private fun samePath(a: File, b: File): Boolean = a.path == b.path

    private fun isAncestorOf(ancestor: File, child: File): Boolean =
        child.path.startsWith("${ancestor.path.trimEnd(File.separatorChar)}${File.separatorChar}")

    private fun pathsOverlap(a: File, b: File): Boolean =
        samePath(a, b) || isAncestorOf(a, b) || isAncestorOf(b, a)

    companion object {
        private const val AUTO_SUBFOLDER_NAME = "AlphaLemuroid"
        private const val CLEANUP_STAGING_DIR_NAME = "data_folder_cleanup"
        private const val TEMP_SUFFIX = ".migrating.tmp"
        private const val UNFINISHED_COPIES_DIR_NAME = "unfinished_data_folder_copies"
        private const val UNFINISHED_COPIES_SEPARATOR = '\u0000'
        private const val WORK_BYTES_PER_FILE = 2L * 1024L * 1024L
        private const val COPY_BUFFER_BYTES = 128 * 1024
        private const val PARALLEL_WORKERS = 4
        private const val CLEANUP_WORKERS = 4
        private const val SYNC_CLEANUP_FILE_LIMIT = 150
        private const val PROGRESS_THROTTLE_MS = 80L
        private const val SCAN_PROGRESS_BATCH = 50
        private const val SAFETY_BUFFER_BYTES = 32L * 1024L * 1024L
        private val migrationMutex = Mutex()
    }
}
