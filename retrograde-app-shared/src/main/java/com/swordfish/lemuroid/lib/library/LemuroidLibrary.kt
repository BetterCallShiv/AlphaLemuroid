/*
 * GameLibrary.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.swordfish.lemuroid.lib.library

import android.content.Context
import com.swordfish.lemuroid.common.coroutines.batchWithSizeAndTime
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.metadata.GameMetadata
import com.swordfish.lemuroid.lib.library.metadata.GameMetadataProvider
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.GroupedStorageFiles
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.StorageProvider
import com.swordfish.lemuroid.lib.storage.StorageProviderRegistry
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import timber.log.Timber
import java.util.Collections

class LemuroidLibrary(
    private val appContext: Context,
    private val retrogradedb: RetrogradeDatabase,
    private val storageProviderRegistry: Lazy<StorageProviderRegistry>,
    private val gameMetadataProvider: Lazy<GameMetadataProvider>,
    private val biosManager: BiosManager,
    private val customCoverManager: CustomCoverManager,
) {
    private val archiveManager by lazy {
        LibraryGameArchiveManager(appContext, retrogradedb, customCoverManager)
    }

    fun remapArchivedMediaUris(
        oldMediaDir: java.io.File,
        newMediaDir: java.io.File,
    ) {
        archiveManager.remapArchivedMediaUris(oldMediaDir, newMediaDir)
    }

    suspend fun indexLibrary() {
        val startedAtMs = System.currentTimeMillis()
        val newlyInsertedGameIds = Collections.synchronizedSet(mutableSetOf<Int>())
        val systemSizes = mutableMapOf<String, Long>()
        val knownNoCoverSignatures = loadKnownNoCoverSignatures()
        var completedCleanly = false

        try {
            indexProviders(startedAtMs, newlyInsertedGameIds, systemSizes, knownNoCoverSignatures)
            completedCleanly = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.e(e, "Library indexing stopped due to exception")
        } finally {
            saveKnownNoCoverSignatures(knownNoCoverSignatures)
            if (completedCleanly) {
                cleanUp(startedAtMs, newlyInsertedGameIds)
                val snapshot = synchronized(systemSizes) { HashMap(systemSizes) }
                SystemRomSizeCache.saveSizes(appContext, snapshot)
            }
        }

        val executionTime = System.currentTimeMillis() - startedAtMs
        Timber.i("Library indexing completed in: $executionTime ms")
    }

    @OptIn(FlowPreview::class)
    private suspend fun indexProviders(
        startedAtMs: Long,
        newlyInsertedGameIds: MutableSet<Int>,
        systemSizes: MutableMap<String, Long>,
        knownNoCoverSignatures: MutableSet<String>,
    ) {
        val gameMetadata = gameMetadataProvider.get()
        val enabledProviders = storageProviderRegistry.get().enabledProviders
        enabledProviders.asFlow()
            .flatMapConcat {
                indexSingleProvider(
                    it,
                    startedAtMs,
                    gameMetadata,
                    newlyInsertedGameIds,
                    systemSizes,
                    knownNoCoverSignatures,
                )
            }
            .collect()
    }

    @OptIn(FlowPreview::class)
    private fun indexSingleProvider(
        provider: StorageProvider,
        startedAtMs: Long,
        gameMetadata: GameMetadataProvider,
        newlyInsertedGameIds: MutableSet<Int>,
        systemSizes: MutableMap<String, Long>,
        knownNoCoverSignatures: MutableSet<String>,
    ): Flow<Unit> {
        val scanSemaphore = Semaphore(SCAN_CONCURRENCY)
        return provider.listBaseStorageFiles()
            .flatMapConcat { StorageFilesMerger.mergeDataFiles(provider, it).asFlow() }
            .batchWithSizeAndTime(MAX_BUFFER_SIZE, MAX_TIME)
            .flatMapMerge(concurrency = BATCH_MERGE_CONCURRENCY) {
                processBatch(
                    it,
                    provider,
                    startedAtMs,
                    gameMetadata,
                    newlyInsertedGameIds,
                    systemSizes,
                    knownNoCoverSignatures,
                    scanSemaphore,
                )
            }
    }

    private suspend fun processBatch(
        batch: List<GroupedStorageFiles>,
        provider: StorageProvider,
        startedAtMs: Long,
        gameMetadata: GameMetadataProvider,
        newlyInsertedGameIds: MutableSet<Int>,
        systemSizes: MutableMap<String, Long>,
        knownNoCoverSignatures: MutableSet<String>,
        scanSemaphore: Semaphore,
    ) = flow<Unit> {
        val entries = batch.map { fetchEntriesFromDatabase(it) }

        val (existingBiosEntries, existingGameEntries) =
            entries
                .filterIsInstance<ScanEntry.GameFile>()
                .filterNot { DocumentFileParser.isArcadeBiosArchive(it.file.primaryFile) }
                .partition { entry ->
                    entry.file.dataFiles.isEmpty() &&
                        (
                            biosManager.isKnownBiosFileName(entry.file.primaryFile.name) ||
                                biosManager.isKnownBiosFileName(entry.game.fileName)
                        )
                }

        handleExistingEntries(
            existingGameEntries,
            provider,
            gameMetadata,
            startedAtMs,
            systemSizes,
            knownNoCoverSignatures,
            scanSemaphore,
        )

        val pendingNewEntries = entries.filterIsInstance<ScanEntry.File>()
        val newEntries =
            if (pendingNewEntries.size <= 1) {
                pendingNewEntries.map { buildEntryFromMetadata(it.file, provider, gameMetadata, startedAtMs) }
            } else {
                coroutineScope {
                    pendingNewEntries.map { entry ->
                        async {
                            scanSemaphore.withPermit {
                                buildEntryFromMetadata(entry.file, provider, gameMetadata, startedAtMs)
                            }
                        }
                    }.awaitAll()
                }
            }

        handleNewEntries(
            newEntries,
            startedAtMs,
            provider,
            newlyInsertedGameIds,
            systemSizes,
            knownNoCoverSignatures,
        )

        if (existingBiosEntries.isNotEmpty()) {
            handleUnknownFiles(
                provider,
                existingBiosEntries.map { ScanEntry.File(it.file) },
                startedAtMs,
            )
        }
    }

    private fun fetchEntriesFromDatabase(storageFile: GroupedStorageFiles): ScanEntry {
        Timber.d("Retrieving scan entry for uri: ${storageFile.primaryFile}")
        val game = retrogradedb.gameDao().selectByFileUri(storageFile.primaryFile.uri.toString())
        return buildScanEntry(storageFile, game)
    }

    private fun buildScanEntry(
        storageFile: GroupedStorageFiles,
        game: Game?,
    ): ScanEntry {
        return if (game != null) {
            ScanEntry.GameFile(storageFile, game)
        } else {
            ScanEntry.File(storageFile)
        }
    }

    private fun recordSystemSizes(
        entries: List<ScanEntry.GameFile>,
        systemSizes: MutableMap<String, Long>,
    ) {
        if (entries.isEmpty()) return
        synchronized(systemSizes) {
            for (entry in entries) {
                val bytes = entry.file.allFiles().sumOf { it.size.coerceAtLeast(0L) }
                if (bytes > 0L) {
                    val sysId = entry.game.systemId
                    systemSizes[sysId] = (systemSizes[sysId] ?: 0L) + bytes
                }
            }
        }
    }

    private suspend fun handleExistingEntries(
        entries: List<ScanEntry.GameFile>,
        provider: StorageProvider,
        gameMetadata: GameMetadataProvider,
        startedAtMs: Long,
        systemSizes: MutableMap<String, Long>,
        knownNoCoverSignatures: MutableSet<String>,
        scanSemaphore: Semaphore,
    ) {
        updateGames(entries, provider, gameMetadata, startedAtMs, knownNoCoverSignatures, scanSemaphore)
        updateDataFiles(entries, startedAtMs)
        recordSystemSizes(entries, systemSizes)
    }

    private suspend fun updateGames(
        entries: List<ScanEntry.GameFile>,
        provider: StorageProvider,
        gameMetadata: GameMetadataProvider,
        startedAtMs: Long,
        knownNoCoverSignatures: MutableSet<String>,
        scanSemaphore: Semaphore,
    ) {
        val hasAnyToRefresh =
            entries.any { entry ->
                entry.game.coverFrontUrl == null &&
                    entry.game.customCoverUri == null &&
                    synchronized(knownNoCoverSignatures) {
                        noCoverSignature(entry.file, entry.game.fileUri) !in knownNoCoverSignatures
                    }
            }
        val updatedGames =
            if (!hasAnyToRefresh) {
                entries.map { entry ->
                    val existingGame = entry.game
                    existingGame.copy(
                        systemId = normalizeLegacySystemId(existingGame.systemId),
                        lastIndexedAt = startedAtMs,
                    )
                }
            } else {
                coroutineScope {
                    entries.map { entry ->
                        async {
                            val existingGame = entry.game
                            val normalizedSystemId = normalizeLegacySystemId(existingGame.systemId)
                            if (existingGame.coverFrontUrl == null && existingGame.customCoverUri == null) {
                                val signature = noCoverSignature(entry.file, existingGame.fileUri)
                                val shouldRefresh =
                                    synchronized(knownNoCoverSignatures) {
                                        signature !in knownNoCoverSignatures
                                    }
                                if (shouldRefresh) {
                                    val refreshed =
                                        scanSemaphore.withPermit {
                                            retrieveMetadataForGroup(entry.file, provider, gameMetadata)
                                        }
                                    synchronized(knownNoCoverSignatures) {
                                        if (refreshed?.thumbnail != null) {
                                            knownNoCoverSignatures.remove(signature)
                                        } else {
                                            knownNoCoverSignatures.add(signature)
                                        }
                                    }
                                    existingGame.copy(
                                        systemId = normalizedSystemId,
                                        coverFrontUrl = refreshed?.thumbnail ?: existingGame.coverFrontUrl,
                                        developer = existingGame.developer ?: refreshed?.developer,
                                        lastIndexedAt = startedAtMs,
                                    )
                                } else {
                                    existingGame.copy(
                                        systemId = normalizedSystemId,
                                        lastIndexedAt = startedAtMs,
                                    )
                                }
                            } else {
                                existingGame.copy(
                                    systemId = normalizedSystemId,
                                    lastIndexedAt = startedAtMs,
                                )
                            }
                        }
                    }.awaitAll()
                }
            }

        updatedGames
            .forEach { Timber.d("Updating game: $it") }

        retrogradedb.gameDao().update(updatedGames)
    }

    private fun normalizeLegacySystemId(systemId: String): String {
        return when (systemId) {
            "colecovision" -> SystemID.COLECOVISION.dbname
            "a5200" -> SystemID.ATARI5200.dbname
            "jaguar" -> SystemID.ATARI_JAGUAR.dbname
            "opera" -> SystemID.THREE_DO.dbname
            else -> systemId
        }
    }

    private fun noCoverSignature(
        groupedStorageFiles: GroupedStorageFiles,
        fileUri: String,
    ): String {
        val totalBytes = groupedStorageFiles.allFiles().sumOf { it.size.coerceAtLeast(0L) }
        return "$fileUri|${groupedStorageFiles.primaryFile.name}|$totalBytes"
    }

    private fun loadKnownNoCoverSignatures(): MutableSet<String> {
        val prefs = appContext.getSharedPreferences(NO_COVER_PREFS_NAME, Context.MODE_PRIVATE)
        val cachedVersion = prefs.getLong(KEY_NO_COVER_METADATA_VERSION, -1L)
        if (cachedVersion != METADATA_COVER_CACHE_VERSION) {
            return mutableSetOf()
        }
        return prefs.getStringSet(KEY_NO_COVER_SIGNATURES, emptySet())
            ?.toMutableSet()
            ?: mutableSetOf()
    }

    private fun saveKnownNoCoverSignatures(signatures: MutableSet<String>) {
        val snapshot = synchronized(signatures) { HashSet(signatures) }
        appContext.getSharedPreferences(NO_COVER_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_NO_COVER_METADATA_VERSION, METADATA_COVER_CACHE_VERSION)
            .putStringSet(KEY_NO_COVER_SIGNATURES, snapshot)
            .apply()
    }

    private suspend fun retrieveMetadataForGroup(
        groupedStorageFile: GroupedStorageFiles,
        provider: StorageProvider,
        metadataProvider: GameMetadataProvider,
    ): GameMetadata? {
        return sortedFilesForScanning(groupedStorageFile).asFlow()
            .mapNotNull { safeStorageFile(provider, it) }
            .mapNotNull { metadataProvider.retrieveMetadata(it) }
            .firstOrNull()
    }

    private fun updateDataFiles(
        entries: List<ScanEntry.GameFile>,
        startedAtMs: Long,
    ) {
        val dataFiles =
            entries.flatMap { (storageFile, game) ->
                storageFile.dataFiles.map { convertIntoDataFile(game.id, it, startedAtMs) }
            }

        dataFiles
            .forEach { Timber.d("Updating data file: $it") }

        retrogradedb.dataFileDao().insert(dataFiles)
    }

    private fun convertIntoDataFile(
        gameId: Int,
        baseStorageFile: BaseStorageFile,
        startedAtMs: Long,
    ): DataFile {
        return DataFile(
            gameId = gameId,
            fileUri = baseStorageFile.uri.toString(),
            fileName = baseStorageFile.name,
            lastIndexedAt = startedAtMs,
            path = baseStorageFile.path,
        )
    }

    private suspend fun handleNewEntries(
        entries: List<ScanEntry>,
        startedAtMs: Long,
        provider: StorageProvider,
        newlyInsertedGameIds: MutableSet<Int>,
        systemSizes: MutableMap<String, Long>,
        knownNoCoverSignatures: MutableSet<String>,
    ) {
        val gameFiles =
            entries
                .filterIsInstance<ScanEntry.GameFile>()

        val unknownEntries =
            entries
                .filterIsInstance<ScanEntry.File>()

        handleNewGames(gameFiles, startedAtMs, newlyInsertedGameIds, systemSizes, knownNoCoverSignatures)
        handleUnknownFiles(provider, unknownEntries, startedAtMs)
    }

    private suspend fun handleNewGames(
        pairs: List<ScanEntry.GameFile>,
        startedAtMs: Long,
        newlyInsertedGameIds: MutableSet<Int>,
        systemSizes: MutableMap<String, Long>,
        knownNoCoverSignatures: MutableSet<String>,
    ) {
        recordSystemSizes(pairs, systemSizes)
        synchronized(knownNoCoverSignatures) {
            pairs.forEach { pair ->
                val signature = noCoverSignature(pair.file, pair.game.fileUri)
                if (pair.game.coverFrontUrl == null && pair.game.customCoverUri == null) {
                    knownNoCoverSignatures.add(signature)
                } else {
                    knownNoCoverSignatures.remove(signature)
                }
            }
        }
        val games =
            pairs
                .map { it.game }

        games.forEach { Timber.d("Insert: $it") }

        val gameIds = retrogradedb.gameDao().insert(games)
        val dataFiles =
            pairs
                .map { it.file.dataFiles }
                .zip(gameIds)
                .flatMap { (files, gameId) ->
                    files.map {
                        convertIntoDataFile(gameId.toInt(), it, startedAtMs)
                    }
                }

        retrogradedb.dataFileDao().insert(dataFiles)

        games.zip(gameIds).forEach { (game, insertedId) ->
            val newId = insertedId.toInt()
            newlyInsertedGameIds.add(newId)
            runCatching {
                archiveManager.restoreFromArchiveIfMatched(game.copy(id = newId))
            }.onFailure {
                Timber.e(it, "Failed to restore archived library data for ${game.fileName}")
            }
        }
    }

    private fun handleUnknownFiles(
        provider: StorageProvider,
        entries: List<ScanEntry.File>,
        startedAtMs: Long,
    ) {
        entries.forEach { entry ->
            val cached = entry.parsedFiles
            entry.file.allFiles().forEach { baseStorageFile ->
                val storageFile =
                    if (cached != null && cached.containsKey(baseStorageFile)) {
                        cached[baseStorageFile]
                    } else {
                        safeStorageFile(provider, baseStorageFile)
                    } ?: return@forEach
                biosManager.tryAddBiosFromBaseFile(
                    context = appContext,
                    baseStorageFile = baseStorageFile,
                    storageFile = storageFile,
                    openRawStream = { provider.getInputStream(storageFile.uri) },
                    timestampMs = startedAtMs,
                )
            }
        }
    }

    private suspend fun buildEntryFromMetadata(
        groupedStorageFile: GroupedStorageFiles,
        provider: StorageProvider,
        metadataProvider: GameMetadataProvider,
        startedAtMs: Long,
    ): ScanEntry {
        var matchedBios = false
        val parsedFiles = LinkedHashMap<BaseStorageFile, StorageFile?>()
        val game =
            sortedFilesForScanning(groupedStorageFile).asFlow()
                .mapNotNull { baseFile ->
                    val parsed = safeStorageFile(provider, baseFile)
                    parsedFiles[baseFile] = parsed
                    parsed
                }
                .mapNotNull { storageFile ->
                    if (groupedStorageFile.dataFiles.isEmpty() && biosManager.isBiosFile(storageFile)) {
                        matchedBios = true
                        return@mapNotNull null
                    }
                    val metadata = metadataProvider.retrieveMetadata(storageFile)
                    convertGameMetadataToGame(groupedStorageFile, storageFile, metadata, startedAtMs)
                }
                .firstOrNull()

        return if (!matchedBios && game != null) {
            ScanEntry.GameFile(groupedStorageFile, game)
        } else {
            ScanEntry.File(groupedStorageFile, parsedFiles)
        }
    }

    private fun safeStorageFile(
        provider: StorageProvider,
        baseStorageFile: BaseStorageFile,
    ): StorageFile? {
        return runCatching { provider.getStorageFile(baseStorageFile) }
            .getOrNull()
    }

    private suspend fun cleanUp(
        startedAtMs: Long,
        newlyInsertedGameIds: Set<Int>,
    ) {
        kotlin.runCatching {
            removeDeletedBios(startedAtMs)
        }.onFailure {
            Timber.e(it, "Failed deleting stale BIOS entries")
        }
        kotlin.runCatching {
            removeDeletedGames(startedAtMs, newlyInsertedGameIds)
        }.onFailure {
            Timber.e(it, "Failed removing deleted games")
        }
        kotlin.runCatching {
            removeDeletedDataFiles(startedAtMs)
        }.onFailure {
            Timber.e(it, "Failed deleting stale data files")
        }
    }

    private fun removeDeletedBios(startedAtMs: Long) {
        biosManager.deleteBiosBefore(startedAtMs)
    }

    private fun sortedFilesForScanning(groupedStorageFile: GroupedStorageFiles): List<BaseStorageFile> {
        return groupedStorageFile.dataFiles.sortedBy { it.name } + listOf(groupedStorageFile.primaryFile)
    }

    private fun convertGameMetadataToGame(
        groupedStorageFile: GroupedStorageFiles,
        storageFile: StorageFile,
        gameMetadata: GameMetadata?,
        lastIndexedAt: Long,
    ): Game? {
        if (gameMetadata == null) {
            return null
        }

        val gameSystem = GameSystem.findById(gameMetadata.system!!)

        // If the databased matched a data file (as with bin/cue) we force link the primary filename
        val fileName =
            if (groupedStorageFile.dataFiles.isNotEmpty()) {
                groupedStorageFile.primaryFile.name
            } else {
                storageFile.name
            }

        return Game(
            fileName = fileName,
            fileUri = groupedStorageFile.primaryFile.uri.toString(),
            title = gameMetadata.name ?: groupedStorageFile.primaryFile.name,
            systemId = gameSystem.id.dbname,
            developer = gameMetadata.developer,
            coverFrontUrl = gameMetadata.thumbnail,
            lastIndexedAt = lastIndexedAt,
        )
    }

    private fun removeDeletedDataFiles(startedAtMs: Long) {
        Timber.d("Deleting data files from db before: $startedAtMs")
        val dataFiles = retrogradedb.dataFileDao().selectByLastIndexedAtLessThan(startedAtMs)
        retrogradedb.dataFileDao().delete(dataFiles)
    }

    private suspend fun removeDeletedGames(
        startedAtMs: Long,
        newlyInsertedGameIds: Set<Int>,
    ) {
        Timber.d("Deleting games from db before: $startedAtMs")
        val games = retrogradedb.gameDao().selectByLastIndexedAtLessThan(startedAtMs)
        if (games.isEmpty()) return

        val remainingNewCandidates =
            if (newlyInsertedGameIds.isNotEmpty()) {
                retrogradedb.gameDao()
                    .selectByLastIndexedAtAtLeast(startedAtMs)
                    .filter { it.id in newlyInsertedGameIds }
                    .toMutableList()
            } else {
                mutableListOf()
            }

        val toArchive = mutableListOf<LibraryGameArchiveManager.GameDataSnapshot>()

        for (deletedGame in games) {
            val snapshot = archiveManager.captureSnapshot(deletedGame)
            val replacement = LibraryGameArchiveManager.findReplacementCandidate(deletedGame, remainingNewCandidates)
            if (replacement != null) {
                remainingNewCandidates.remove(replacement)
                if (snapshot.isWorthPreserving() || archiveManager.hasSaveOrStateFiles(deletedGame)) {
                    archiveManager.migrateSnapshotToGame(snapshot, replacement)
                }
            } else if (snapshot.isWorthPreserving() || archiveManager.hasSaveOrStateFiles(deletedGame)) {
                toArchive.add(snapshot)
            }
        }

        if (toArchive.isNotEmpty()) {
            archiveManager.archiveSnapshots(toArchive)
        }

        // Clean up custom cover files before removing the database rows
        customCoverManager.deleteCoversForGames(games)

        retrogradedb.gameDao().delete(games)
    }

    fun getGameFiles(
        game: Game,
        dataFiles: List<DataFile>,
        allowVirtualFiles: Boolean,
    ): RomFiles {
        val provider = storageProviderRegistry.get()
        return provider.getProvider(game).getGameRomFiles(game, dataFiles, allowVirtualFiles)
    }

    private sealed class ScanEntry {
        data class GameFile(val file: GroupedStorageFiles, val game: Game) : ScanEntry()

        data class File(
            val file: GroupedStorageFiles,
            val parsedFiles: Map<BaseStorageFile, StorageFile?>? = null,
        ) : ScanEntry()
    }

    companion object {
        // We batch database updates to avoid unnecessary UI updates.
        const val MAX_BUFFER_SIZE = 200
        const val MAX_TIME = 5000
        private const val SCAN_CONCURRENCY = 4
        private const val BATCH_MERGE_CONCURRENCY = 4
        private const val NO_COVER_PREFS_NAME = "lemuroid_cover_refresh_cache"
        private const val KEY_NO_COVER_METADATA_VERSION = "metadata_cover_cache_version"
        private const val METADATA_COVER_CACHE_VERSION = 3L
        private const val KEY_NO_COVER_SIGNATURES = "checked_no_cover_signatures"
    }
}
