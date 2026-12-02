package com.swordfish.lemuroid.lib.storage

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.room.withTransaction
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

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
    )

    sealed class MigrationResult {
        data class Success(
            val movedFilesCount: Int,
            val movedBytes: Long,
            val skippedConflictsCount: Int,
            val newCustomPath: String?,
        ) : MigrationResult()

        data class Failure(
            val message: String,
            val cause: Throwable? = null,
        ) : MigrationResult()
    }

    private data class PlannedCopy(
        val sourceFile: File,
        val destFile: File,
        val sizeBytes: Long,
        val existsAtDestination: Boolean,
    )

    suspend fun inspectChangeTarget(
        targetTreeUri: Uri?,
        isGameRunning: () -> Boolean,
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
            )
        }

    suspend fun executeMigration(
        plan: MigrationPlan,
        conflictResolution: ConflictResolution,
        isGameRunning: () -> Boolean,
        archiveRemapper: (suspend (oldMediaDir: File, newMediaDir: File) -> Unit)? = null,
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

                val destRoot = plan.destinationDirectories.root
                if (destRoot != null && !destRoot.exists() && !destRoot.mkdirs()) {
                    return@withContext MigrationResult.Failure(
                        "Unable to create target Data Folder: ${destRoot.absolutePath}",
                    )
                }
                plan.destinationDirectories.allDirs.forEach { dir ->
                    if (!dir.exists() && !dir.mkdirs()) {
                        return@withContext MigrationResult.Failure(
                            "Unable to create directory: ${dir.absolutePath}",
                        )
                    }
                }

                val plannedCopies = collectPlannedCopies(plan.sourceDirectories, plan.destinationDirectories)
                val bytesRequiredForCopies =
                    plannedCopies.sumOf { item ->
                        if (item.existsAtDestination && conflictResolution == ConflictResolution.KEEP_EXISTING) {
                            0L
                        } else {
                            item.sizeBytes
                        }
                    }

                val spaceCheckDir = destRoot ?: plan.destinationDirectories.savesDir
                val availableBytes = queryAvailableBytes(spaceCheckDir)
                if (bytesRequiredForCopies > 0L && availableBytes < bytesRequiredForCopies + SAFETY_BUFFER_BYTES) {
                    return@withContext MigrationResult.Failure(
                        "Insufficient free storage at destination.",
                    )
                }

                val tempFilesCreated = mutableListOf<File>()
                val copiedItems = mutableListOf<PlannedCopy>()
                val skippedItems = mutableListOf<PlannedCopy>()
                var copiedBytesSoFar = 0L
                val totalCopyBytes = bytesRequiredForCopies
                val previousConfiguredPath = directoriesManager.getConfiguredCustomDataFolderPath()
                var dbRemapped = false
                var prefCommitted = false

                try {
                    plannedCopies.forEachIndexed { index, item ->
                        onProgress(
                            MigrationProgress(
                                phase = MigrationPhase.COPYING,
                                currentFileName = item.sourceFile.name,
                                processedFiles = index,
                                totalFiles = plannedCopies.size,
                                copiedBytes = copiedBytesSoFar,
                                totalBytes = totalCopyBytes,
                            ),
                        )

                        if (item.existsAtDestination && conflictResolution == ConflictResolution.KEEP_EXISTING) {
                            skippedItems.add(item)
                            return@forEachIndexed
                        }

                        copyFileAtomically(item.sourceFile, item.destFile, tempFilesCreated)
                        copiedItems.add(item)
                        copiedBytesSoFar += item.sizeBytes
                    }

                    onProgress(
                        MigrationProgress(
                            phase = MigrationPhase.VERIFYING,
                            processedFiles = plannedCopies.size,
                            totalFiles = plannedCopies.size,
                            copiedBytes = copiedBytesSoFar,
                            totalBytes = totalCopyBytes,
                        ),
                    )

                    for (item in copiedItems) {
                        if (!item.destFile.exists() || !item.destFile.isFile || item.destFile.length() != item.sizeBytes) {
                            throw IllegalStateException(
                                "Verification failed for migrated file: ${item.destFile.absolutePath}",
                            )
                        }
                    }
                    for (item in skippedItems) {
                        if (!item.destFile.exists() || !item.destFile.isFile) {
                            throw IllegalStateException(
                                "Verification failed for preserved destination file: ${item.destFile.absolutePath}",
                            )
                        }
                    }

                    onProgress(
                        MigrationProgress(
                            phase = MigrationPhase.UPDATING_DATABASE,
                            processedFiles = plannedCopies.size,
                            totalFiles = plannedCopies.size,
                            copiedBytes = copiedBytesSoFar,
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

                    val previousNomediaPaths =
                        buildList {
                            plan.sourceDirectories.root?.let { add(it.absolutePath) }
                            plan.sourceDirectories.allDirs.forEach { add(it.absolutePath) }
                        }

                    NomediaManager.ensureAllProtectedNomedia(appContext, forceMediaScan = true)

                    onProgress(
                        MigrationProgress(
                            phase = MigrationPhase.CLEANING_OLD,
                            processedFiles = plannedCopies.size,
                            totalFiles = plannedCopies.size,
                            copiedBytes = copiedBytesSoFar,
                            totalBytes = totalCopyBytes,
                        ),
                    )

                    cleanupOldManagedDirectories(plan.sourceDirectories)
                    NomediaManager.scanPaths(appContext, previousNomediaPaths)

                    MigrationResult.Success(
                        movedFilesCount = copiedItems.size,
                        movedBytes = copiedBytesSoFar,
                        skippedConflictsCount = skippedItems.size,
                        newCustomPath = plan.targetCustomPath,
                    )
                } catch (t: Throwable) {
                    Timber.e(t, "Data folder migration failed; rolling back state")
                    tempFilesCreated.forEach { runCatching { if (it.exists()) it.delete() } }
                    if (prefCommitted) {
                        runCatching { commitConfiguredPath(previousConfiguredPath) }
                    }
                    if (dbRemapped) {
                        runCatching {
                            remapDatabaseAndArchiveUris(
                                oldManaged = plan.destinationDirectories,
                                newManaged = plan.sourceDirectories,
                                archiveRemapper = archiveRemapper?.let { remapper ->
                                    { newMediaDir, oldMediaDir -> remapper(newMediaDir, oldMediaDir) }
                                },
                            )
                        }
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

    private fun buildPlan(
        sourceManaged: DirectoriesManager.ManagedDataDirectories,
        destManaged: DirectoriesManager.ManagedDataDirectories,
        targetCustomPath: String?,
        usedAutoSubfolder: Boolean,
        spaceCheckPath: File,
        availableBytesOverride: Long? = null,
    ): PreflightResult {
        val plannedCopies = collectPlannedCopies(sourceManaged, destManaged)
        val totalBytes = plannedCopies.sumOf { it.sizeBytes }
        val conflictCount = plannedCopies.count { it.existsAtDestination }
        val destExistingCount = countExistingManagedFiles(destManaged)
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

    private fun collectPlannedCopies(
        sourceManaged: DirectoriesManager.ManagedDataDirectories,
        destManaged: DirectoriesManager.ManagedDataDirectories,
    ): List<PlannedCopy> {
        val destByName = destManaged.entries.toMap()
        val items = mutableListOf<PlannedCopy>()

        sourceManaged.entries.forEach { (dirName, srcDir) ->
            if (!srcDir.exists() || !srcDir.isDirectory) return@forEach
            val destDir = destByName[dirName] ?: return@forEach

            srcDir.walkTopDown()
                .filter { it.isFile && !NomediaManager.isNomediaFile(it) && !it.name.endsWith(TEMP_SUFFIX) }
                .forEach { srcFile ->
                    val rel = srcFile.relativeTo(srcDir).path
                    val dstFile = File(destDir, rel)
                    items.add(
                        PlannedCopy(
                            sourceFile = srcFile,
                            destFile = dstFile,
                            sizeBytes = srcFile.length(),
                            existsAtDestination = dstFile.exists() && dstFile.isFile,
                        ),
                    )
                }
        }
        return items
    }

    private fun countExistingManagedFiles(managed: DirectoriesManager.ManagedDataDirectories): Int {
        return managed.allDirs.sumOf { dir ->
            if (!dir.exists() || !dir.isDirectory) {
                0
            } else {
                dir.walkTopDown().count { it.isFile && !NomediaManager.isNomediaFile(it) && !it.name.endsWith(TEMP_SUFFIX) }
            }
        }
    }

    private fun copyFileAtomically(
        sourceFile: File,
        destFile: File,
        tempFilesCreated: MutableList<File>,
    ) {
        val parent = destFile.parentFile ?: throw IllegalStateException("Missing parent for ${destFile.path}")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("Cannot create directory ${parent.absolutePath}")
        }

        val tmpFile = File(parent, "${destFile.name}$TEMP_SUFFIX")
        tempFilesCreated.add(tmpFile)
        if (tmpFile.exists()) {
            tmpFile.delete()
        }

        FileInputStream(sourceFile).use { input ->
            FileOutputStream(tmpFile, false).use { output ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
                output.flush()
                runCatching { output.fd.sync() }
            }
        }

        var renamed = tmpFile.renameTo(destFile)
        if (!renamed && destFile.exists()) {
            if (!destFile.delete()) {
                throw IllegalStateException("Cannot replace existing file ${destFile.absolutePath}")
            }
            renamed = tmpFile.renameTo(destFile)
        }

        if (!renamed) {
            FileInputStream(tmpFile).use { input ->
                FileOutputStream(destFile, false).use { output ->
                    input.copyTo(output, COPY_BUFFER_BYTES)
                    output.flush()
                    runCatching { output.fd.sync() }
                }
            }
            tmpFile.delete()
        }

        runCatching {
            val modified = sourceFile.lastModified()
            if (modified > 0L) {
                destFile.setLastModified(modified)
            }
        }
    }

    private suspend fun remapDatabaseAndArchiveUris(
        oldManaged: DirectoriesManager.ManagedDataDirectories,
        newManaged: DirectoriesManager.ManagedDataDirectories,
        archiveRemapper: (suspend (oldMediaDir: File, newMediaDir: File) -> Unit)?,
    ) {
        val gameDao = retrogradeDatabase.gameDao()
        val detailsDao = retrogradeDatabase.gameDetailsDao()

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
                        )
                    updated.takeIf { it != game }
                }
            if (gamesToUpdate.isNotEmpty()) {
                gameDao.update(gamesToUpdate)
            }

            val detailsToUpdate =
                detailsDao.getAllDetails().mapNotNull { details ->
                    val updated =
                        MediaUriRemapper.remapGameDetailsUrls(
                            details = details,
                            oldMediaDir = oldManaged.mediaDir,
                            newMediaDir = newManaged.mediaDir,
                        )
                    updated.takeIf { it != details }
                }
            if (detailsToUpdate.isNotEmpty()) {
                detailsDao.insertOrUpdateAll(detailsToUpdate)
            }
        }

        archiveRemapper?.invoke(oldManaged.mediaDir, newManaged.mediaDir)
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

    private fun cleanupOldManagedDirectories(oldManaged: DirectoriesManager.ManagedDataDirectories) {
        oldManaged.allDirs.forEach { dir ->
            if (dir.exists()) {
                runCatching { dir.deleteRecursively() }
                    .onFailure { Timber.w(it, "Failed cleaning old managed dir ${dir.absolutePath}") }
            }
        }
        oldManaged.root?.let { oldRoot ->
            val nomedia = File(oldRoot, NomediaManager.NOMEDIA_FILE_NAME)
            if (nomedia.exists()) {
                runCatching { nomedia.delete() }
            }
            if (oldRoot.exists() && oldRoot.isDirectory && oldRoot.listFiles().isNullOrEmpty()) {
                runCatching { oldRoot.delete() }
            }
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
        private const val TEMP_SUFFIX = ".migrating.tmp"
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private const val SAFETY_BUFFER_BYTES = 32L * 1024L * 1024L
        private val migrationMutex = Mutex()
    }
}
