package com.swordfish.lemuroid.lib.backup

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.StatFs
import com.swordfish.lemuroid.lib.bios.Ps2Bios
import com.swordfish.lemuroid.lib.game.JavaGameChoice
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.LibraryGameArchiveManager
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameCollection
import com.swordfish.lemuroid.lib.library.db.entity.GameCollectionCrossRef
import com.swordfish.lemuroid.lib.library.db.entity.GameDetails
import com.swordfish.lemuroid.lib.library.db.entity.PlaySession
import com.swordfish.lemuroid.lib.overlay.BezelCutoutDetector
import com.swordfish.lemuroid.lib.overlay.OverlayPreferences
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.JavaGameSaveOwners
import com.swordfish.lemuroid.lib.saves.JavaGameSaves
import com.swordfish.lemuroid.lib.saves.Ps2MemoryCards
import com.swordfish.lemuroid.lib.scraper.MediaStorageManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.MediaUriRemapper
import com.swordfish.lemuroid.lib.storage.NomediaManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.concurrent.atomic.AtomicInteger

class CountingInputStream(wrapped: InputStream) : FilterInputStream(wrapped) {
    var bytesRead: Long = 0L
        private set

    override fun read(): Int {
        val b = super.read()
        if (b != -1) bytesRead++
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val count = super.read(b, off, len)
        if (count > 0) bytesRead += count
        return count
    }
}

class BackupManager(
    private val appContext: Context,
    private val directoriesManager: DirectoriesManager,
    private val retrogradeDatabase: RetrogradeDatabase,
    private val mediaStorageManager: MediaStorageManager = MediaStorageManager(appContext),
    private val customCoverManager: CustomCoverManager = CustomCoverManager(appContext),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    suspend fun estimateBackup(options: BackupOptions): BackupEstimate = withContext(Dispatchers.IO) {
        var uncompressedBytes = 0L
        var estimatedCompressedBytes = 0L

        var saveCount = 0
        var stateCount = 0
        var mediaCount = 0
        var overlayCount = 0
        var customCoverCount = 0

        if (options.includeSaves) {
            collectSaveFiles(directoriesManager.getSavesDirectory()).forEach { file ->
                saveCount++
                uncompressedBytes += file.length()
                estimatedCompressedBytes += (file.length() * 0.4).toLong()
            }
            collectSystemSaveFiles(directoriesManager.getSystemDirectory()).forEach { file ->
                saveCount++
                uncompressedBytes += file.length()
                estimatedCompressedBytes += (file.length() * 0.4).toLong()
            }
        }

        if (options.includeStates) {
            val statesDir = directoriesManager.getStatesDirectory()
            if (statesDir.exists()) {
                statesDir.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.forEach { file ->
                    stateCount++
                    uncompressedBytes += file.length()
                    estimatedCompressedBytes += (file.length() * 0.95).toLong()
                }
            }
            val previewsDir = directoriesManager.getStatesPreviewDirectory()
            if (previewsDir.exists()) {
                previewsDir.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.forEach { file ->
                    uncompressedBytes += file.length()
                    estimatedCompressedBytes += (file.length() * 0.98).toLong()
                }
            }
        }

        if (options.includeMedia) {
            val mediaStats = mediaStorageManager.calculateStorageStats()
            mediaCount = mediaStats.fileCount
            uncompressedBytes += mediaStats.totalBytes
            estimatedCompressedBytes += (mediaStats.totalBytes * 0.98).toLong()
        }

        if (options.includeOverlays) {
            val overlaysDir = directoriesManager.getOverlaysDirectory()
            if (overlaysDir.exists()) {
                overlaysDir.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.forEach { file ->
                    overlayCount++
                    uncompressedBytes += file.length()
                    estimatedCompressedBytes += (file.length() * 0.92).toLong()
                }
            }
        }

        val allGames = if (options.includeUserData || options.includeCheats) {
            runCatching { retrogradeDatabase.gameDao().selectAllGames() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val userDataCount = if (options.includeUserData) allGames.size else 0
        val allDetails = if (options.includeUserData) {
            runCatching { retrogradeDatabase.gameDetailsDao().getAllDetails() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val gameDetailsCount = allDetails.size
        val collectionCount = if (options.includeUserData) {
            runCatching { retrogradeDatabase.collectionDao().getAllCollectionsSync().size }.getOrDefault(0)
        } else {
            0
        }
        val playSessionCount = if (options.includeUserData) {
            runCatching { retrogradeDatabase.playSessionDao().selectAllSync().size }.getOrDefault(0)
        } else {
            0
        }
        if (options.includeUserData) {
            val sessionThumbsDir = File(appContext.filesDir, SESSION_THUMBS_DIR_NAME)
            if (sessionThumbsDir.isDirectory) {
                sessionThumbsDir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        uncompressedBytes += file.length()
                        estimatedCompressedBytes += (file.length() * 0.98).toLong()
                    }
                }
            }
        }
        if (options.includeUserData) {
            val countedCoverNames = HashSet<String>()
            allGames.forEach { game ->
                if (game.customCoverUri != null) {
                    val coverFile = customCoverManager.findCoverFileForGameId(game.id)
                    if (coverFile != null && countedCoverNames.add(coverFile.name)) {
                        customCoverCount++
                        uncompressedBytes += coverFile.length()
                        estimatedCompressedBytes += (coverFile.length() * 0.98).toLong()
                    }
                }
            }
            allDetails.forEach { details ->
                collectCustomDetailFiles(details).forEach { file ->
                    if (countedCoverNames.add(file.name)) {
                        customCoverCount++
                        uncompressedBytes += file.length()
                        estimatedCompressedBytes += (file.length() * 0.98).toLong()
                    }
                }
            }
        }
        val cheatCount = if (options.includeCheats) {
            runCatching { retrogradeDatabase.cheatDao().selectAllCheats().size }.getOrDefault(0)
        } else {
            0
        }

        val jsonBytes = (userDataCount * 300L) + (gameDetailsCount * 600L) + (collectionCount * 250L) + (playSessionCount * 200L) + (cheatCount * 150L) + 10_000L
        uncompressedBytes += jsonBytes
        estimatedCompressedBytes += (jsonBytes * 0.3).toLong()

        val statPath = directoriesManager.getDataRootDirectory().path
        val availableBytes =
            runCatching {
                val statFs = StatFs(statPath)
                statFs.availableBlocksLong * statFs.blockSizeLong
            }.getOrElse {
                runCatching {
                    val fallback = StatFs(appContext.filesDir.path)
                    fallback.availableBlocksLong * fallback.blockSizeLong
                }.getOrDefault(0L)
            }
        val requiredBytes = (estimatedCompressedBytes * 1.15).toLong().coerceAtLeast(1024L * 1024L)
        val hasEnoughSpace = availableBytes >= requiredBytes

        BackupEstimate(
            uncompressedBytes = uncompressedBytes,
            estimatedCompressedBytes = estimatedCompressedBytes,
            saveCount = saveCount,
            stateCount = stateCount,
            cheatCount = cheatCount,
            userDataCount = userDataCount,
            gameDetailsCount = gameDetailsCount,
            collectionCount = collectionCount,
            playSessionCount = playSessionCount,
            customCoverCount = customCoverCount,
            mediaFileCount = mediaCount,
            overlayFileCount = overlayCount,
            availableBytes = availableBytes,
            hasEnoughSpace = hasEnoughSpace,
        )
    }

    suspend fun createBackup(
        outputUri: Uri,
        options: BackupOptions,
        appVersion: String = resolveAppVersion(),
        onProgress: (step: String, progress: Float, bytesProcessed: Long, totalBytes: Long) -> Unit = { _, _, _, _ -> },
    ): Result<BackupManifest> = withContext(Dispatchers.IO) {
        activeOperationsCount.incrementAndGet()
        try {
        runCatching {
            var saveCount = 0
            var stateCount = 0
            var cheatCount = 0
            var userDataCount = 0
            var gameDetailsCount = 0
            var collectionCount = 0
            var playSessionCount = 0
            var customCoverCount = 0
            var mediaCount = 0
            var totalUncompressedBytes = 0L

            val estimate = estimateBackup(options)
            val totalBytesTarget = estimate.uncompressedBytes.coerceAtLeast(1024L * 1024L)
            var currentProcessedBytes = 0L

            val outputStream = appContext.contentResolver.openOutputStream(outputUri)
                ?: throw IllegalStateException(appContext.getString(com.swordfish.lemuroid.lib.R.string.backup_error_open_dest))

            ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOut ->
                zipOut.setLevel(Deflater.DEFAULT_COMPRESSION)

                val stepSavesAndData = appContext.getString(com.swordfish.lemuroid.lib.R.string.backup_step_saves_data)
                val stepMedia = appContext.getString(com.swordfish.lemuroid.lib.R.string.backup_step_media)
                val stepFinalizing = appContext.getString(com.swordfish.lemuroid.lib.R.string.backup_step_finalizing)

                fun reportProgress(step: String, bytesAdded: Long = 0L) {
                    currentProcessedBytes += bytesAdded
                    totalUncompressedBytes += bytesAdded
                    val p = (currentProcessedBytes.toFloat() / totalBytesTarget).coerceIn(0f, 0.98f)
                    onProgress(step, p, currentProcessedBytes, totalBytesTarget)
                }

                if (options.includeSaves) {
                    reportProgress(stepSavesAndData)
                    val savesDir = directoriesManager.getSavesDirectory()
                    collectSaveFiles(savesDir).forEach { file ->
                        val rel = file.relativeTo(savesDir).path.replace('\\', '/')
                        val bytesWritten = addFileToZip(file, "saves/$rel", zipOut)
                        saveCount++
                        reportProgress(stepSavesAndData, bytesWritten)
                    }
                    val systemDir = directoriesManager.getSystemDirectory()
                    collectSystemSaveFiles(systemDir).forEach { file ->
                        val rel = Ps2MemoryCards.backupPathOf(systemDir, file)
                        val bytesWritten =
                            Ps2MemoryCards.withBackupContent(systemDir, file) {
                                addFileToZip(it, "system-saves/$rel", zipOut)
                            }
                        saveCount++
                        reportProgress(stepSavesAndData, bytesWritten)
                    }
                }

                if (options.includeStates) {
                    reportProgress(stepSavesAndData)
                    val statesDir = directoriesManager.getStatesDirectory()
                    if (statesDir.exists()) {
                        statesDir.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.forEach { file ->
                            val rel = file.relativeTo(statesDir).path.replace('\\', '/')
                            val bytesWritten = addFileToZip(file, "states/$rel", zipOut)
                            stateCount++
                            reportProgress(stepSavesAndData, bytesWritten)
                        }
                    }

                    val previewsDir = directoriesManager.getStatesPreviewDirectory()
                    if (previewsDir.exists()) {
                        previewsDir.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.forEach { file ->
                            val rel = file.relativeTo(previewsDir).path.replace('\\', '/')
                            val bytesWritten = addFileToZip(file, "state-previews/$rel", zipOut)
                            reportProgress(stepSavesAndData, bytesWritten)
                        }
                    }
                }

                if (options.includeMedia) {
                    reportProgress(stepMedia)
                    val mediaDir = mediaStorageManager.rootMediaDir
                    if (mediaDir.exists()) {
                        mediaDir.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.forEach { file ->
                            val rel = file.relativeTo(mediaDir).path.replace('\\', '/')
                            val bytesWritten = addFileToZip(file, "media/$rel", zipOut)
                            mediaCount++
                            reportProgress(stepMedia, bytesWritten)
                        }
                    }
                }

                var overlayCount = 0
                if (options.includeOverlays) {
                    val overlaysDir = directoriesManager.getOverlaysDirectory()
                    if (overlaysDir.exists()) {
                        overlaysDir.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.forEach { file ->
                            val rel = file.relativeTo(overlaysDir).path.replace('\\', '/')
                            val bytesWritten = addFileToZip(file, "overlays/$rel", zipOut)
                            overlayCount++
                            reportProgress(stepSavesAndData, bytesWritten)
                        }
                    }
                }

                val allGames = if (options.includeUserData || options.includeCheats || options.includeSettings) {
                    retrogradeDatabase.gameDao().selectAllGames()
                } else {
                    emptyList()
                }
                val gameIdToGame = allGames.associateBy { it.id }

                if (options.includeUserData) {
                    reportProgress(stepSavesAndData)
                    val exportedCustomCoverNames = HashSet<String>()
                    val exportedUserData = allGames.map { game ->
                        val coverZipEntry = if (game.customCoverUri != null) {
                            customCoverManager.findCoverFileForGameId(game.id)?.let { coverFile ->
                                val zipPath = "custom-covers/${coverFile.name}"
                                if (exportedCustomCoverNames.add(coverFile.name)) {
                                    val bytesWritten = addFileToZip(coverFile, zipPath, zipOut)
                                    customCoverCount++
                                    reportProgress(stepSavesAndData, bytesWritten)
                                }
                                zipPath
                            }
                        } else {
                            null
                        }

                        ExportedGameUserData(
                            fileName = LibraryGameArchiveManager.identityName(game),
                            baseName = LibraryGameArchiveManager.identityBase(game),
                            systemId = game.systemId,
                            title = game.title,
                            developer = game.developer,
                            coverFrontUrl = game.coverFrontUrl,
                            isFavorite = game.isFavorite,
                            totalPlayTimeMs = game.totalPlayTimeMs,
                            lastPlayedAt = game.lastPlayedAt,
                            customName = game.customName,
                            customCoverZipEntry = coverZipEntry,
                        )
                    }
                    userDataCount = exportedUserData.size
                    val userDataJson =
                        json.encodeToString(
                            ListSerializer(ExportedGameUserData.serializer()),
                            exportedUserData,
                        )
                    val udBytes = addTextToZip(userDataJson, BackupManifest.USERDATA_FILE_NAME, zipOut)
                    reportProgress(stepSavesAndData, udBytes)

                    val allDetails = retrogradeDatabase.gameDetailsDao().getAllDetails()
                    val exportedDetails = allDetails.mapNotNull { details ->
                        val game = gameIdToGame[details.gameId] ?: return@mapNotNull null
                        collectCustomDetailFiles(details).forEach { customFile ->
                            if (exportedCustomCoverNames.add(customFile.name)) {
                                val bytesWritten = addFileToZip(customFile, "custom-covers/${customFile.name}", zipOut)
                                customCoverCount++
                                reportProgress(stepSavesAndData, bytesWritten)
                            }
                        }
                        ExportedGameDetails(
                            fileName = LibraryGameArchiveManager.identityName(game),
                            systemId = game.systemId,
                            baseName = LibraryGameArchiveManager.identityBase(game),
                            synopsis = details.synopsis,
                            genres = details.genres,
                            publisher = details.publisher,
                            releaseDate = details.releaseDate,
                            players = details.players,
                            rating = details.rating,
                            ratingCount = details.ratingCount,
                            isTopStaff = details.isTopStaff,
                            bannerUrl = details.bannerUrl,
                            logoUrl = details.logoUrl,
                            boxArtFrontUrl = details.boxArtFrontUrl,
                            boxArtBackUrl = details.boxArtBackUrl,
                            screenshotUrlsJson = details.screenshotUrlsJson,
                            videoUrl = details.videoUrl,
                            families = details.families,
                            manualUrlsJson = details.manualUrlsJson,
                            crc32 = details.crc32,
                            scraperSource = details.scraperSource,
                            lastScrapedAt = details.lastScrapedAt,
                            title = javaCopyTitle(game),
                        )
                    }
                    gameDetailsCount = exportedDetails.size
                    val detailsJson =
                        json.encodeToString(
                            ListSerializer(ExportedGameDetails.serializer()),
                            exportedDetails,
                        )
                    val gdBytes = addTextToZip(detailsJson, BackupManifest.GAMEDETAILS_FILE_NAME, zipOut)
                    reportProgress(stepSavesAndData, gdBytes)

                    val allCollections = retrogradeDatabase.collectionDao().getAllCollectionsSync()
                    val allCrossRefs = retrogradeDatabase.collectionDao().getAllCollectionCrossRefsSync()
                    val refsByCollectionId = allCrossRefs.groupBy { it.collectionId }
                    val exportedCollections = allCollections.map { col ->
                        val gameRefs = refsByCollectionId[col.id].orEmpty().mapNotNull { ref ->
                            val game = gameIdToGame[ref.gameId] ?: return@mapNotNull null
                            ExportedCollectionGameRef(
                                fileName = LibraryGameArchiveManager.identityName(game),
                                systemId = game.systemId,
                                baseName = LibraryGameArchiveManager.identityBase(game),
                                addedAt = ref.addedAt,
                                title = javaCopyTitle(game),
                            )
                        }
                        ExportedCollection(
                            name = col.name,
                            createdAt = col.createdAt,
                            games = gameRefs,
                        )
                    }
                    collectionCount = exportedCollections.size
                    val collectionsJson =
                        json.encodeToString(
                            ListSerializer(ExportedCollection.serializer()),
                            exportedCollections,
                        )
                    val colBytes = addTextToZip(collectionsJson, BackupManifest.COLLECTIONS_FILE_NAME, zipOut)
                    reportProgress(stepSavesAndData, colBytes)

                    val allPlaySessions = retrogradeDatabase.playSessionDao().selectAllSync()
                    val exportedPlaySessions = allPlaySessions.map { session ->
                        val game = session.gameId?.let { gameIdToGame[it] }
                        ExportedPlaySession(
                            fileName = game?.let { LibraryGameArchiveManager.identityName(it) },
                            baseName = game?.let { LibraryGameArchiveManager.identityBase(it) },
                            systemId = session.systemId,
                            gameTitle = game?.displayName() ?: session.gameTitle,
                            startedAt = session.startedAt,
                            endedAt = session.endedAt,
                            durationMs = session.durationMs,
                            title = game?.let { javaCopyTitle(it) },
                            thumbnailKey = session.thumbnailKey,
                        )
                    }
                    playSessionCount = exportedPlaySessions.size
                    if (exportedPlaySessions.isNotEmpty()) {
                        val playSessionsJson =
                            json.encodeToString(
                                ListSerializer(ExportedPlaySession.serializer()),
                                exportedPlaySessions,
                            )
                        val psBytes = addTextToZip(playSessionsJson, BackupManifest.PLAY_SESSIONS_FILE_NAME, zipOut)
                        reportProgress(stepSavesAndData, psBytes)

                        val sessionThumbsDir = File(appContext.filesDir, SESSION_THUMBS_DIR_NAME)
                        if (sessionThumbsDir.isDirectory) {
                            exportedPlaySessions.mapNotNull { it.thumbnailKey }.distinct().forEach { key ->
                                val thumbFile = File(sessionThumbsDir, "$key.webp")
                                if (thumbFile.isFile && thumbFile.length() > 0L) {
                                    addFileToZip(thumbFile, "$SESSION_THUMBS_ZIP_PREFIX$key.webp", zipOut)
                                    reportProgress(stepSavesAndData, thumbFile.length())
                                }
                            }
                        }
                    }
                }

                if (options.includeCheats) {
                    reportProgress(stepSavesAndData)
                    val allCheats = retrogradeDatabase.cheatDao().selectAllCheats()
                    val exportedCheats = allCheats.mapNotNull { cheat ->
                        val game = gameIdToGame[cheat.gameId] ?: return@mapNotNull null
                        ExportedCheat(
                            fileName = LibraryGameArchiveManager.identityName(game),
                            systemId = cheat.systemId,
                            baseName = LibraryGameArchiveManager.identityBase(game),
                            title = cheat.title,
                            description = cheat.description,
                            code = cheat.code,
                            cheatType = cheat.cheatType,
                            enabled = cheat.enabled,
                            isMasterCode = cheat.isMasterCode,
                            orderIndex = cheat.orderIndex,
                            exportId = cheat.id,
                            masterCodeExportId = cheat.masterCodeId,
                        )
                    }
                    cheatCount = exportedCheats.size
                    val cheatsJson =
                        json.encodeToString(
                            ListSerializer(ExportedCheat.serializer()),
                            exportedCheats,
                        )
                    val chBytes = addTextToZip(cheatsJson, BackupManifest.CHEATS_FILE_NAME, zipOut)
                    reportProgress(stepSavesAndData, chBytes)
                }

                if (options.includeSettings) {
                    reportProgress(stepSavesAndData)
                    val settingsJson = exportSettingsToJson(options.includeCredentials, gameIdToGame)
                    val stBytes = addTextToZip(settingsJson, BackupManifest.SETTINGS_FILE_NAME, zipOut)
                    reportProgress(stepSavesAndData, stBytes)
                }

                val manifest = BackupManifest(
                    appVersion = appVersion,
                    createdAt = System.currentTimeMillis(),
                    includesSaves = options.includeSaves,
                    includesStates = options.includeStates,
                    includesUserData = options.includeUserData,
                    includesCheats = options.includeCheats,
                    includesSettings = options.includeSettings,
                    includesCredentials = options.includeCredentials,
                    includesMedia = options.includeMedia,
                    includesOverlays = options.includeOverlays,
                    stats = BackupStats(
                        saveCount = saveCount,
                        stateCount = stateCount,
                        cheatCount = cheatCount,
                        userDataCount = userDataCount,
                        gameDetailsCount = gameDetailsCount,
                        collectionCount = collectionCount,
                        playSessionCount = playSessionCount,
                        customCoverCount = customCoverCount,
                        mediaCount = mediaCount,
                        overlayCount = overlayCount,
                        totalUncompressedBytes = totalUncompressedBytes,
                    ),
                )
                val manifestJson = json.encodeToString(BackupManifest.serializer(), manifest)
                addTextToZip(manifestJson, BackupManifest.MANIFEST_FILE_NAME, zipOut)

                onProgress(stepFinalizing, 1.0f, totalBytesTarget, totalBytesTarget)
                Timber.i(
                    "Backup created: saves=%d states=%d cheats=%d users=%d media=%d overlays=%d",
                    saveCount,
                    stateCount,
                    cheatCount,
                    userDataCount,
                    mediaCount,
                    overlayCount,
                )
                manifest
            }
        }
        } finally {
            activeOperationsCount.decrementAndGet()
        }
    }

    suspend fun inspectBackup(inputUri: Uri): InspectedBackupInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val fileSizeBytes = runCatching {
                appContext.contentResolver.openFileDescriptor(inputUri, "r")?.use { it.statSize }
            }.getOrNull() ?: 0L

            val inputStream = appContext.contentResolver.openInputStream(inputUri) ?: return@runCatching null
            ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
                var hasPs2MemoryCards = false
                var hasJavaSaves = false
                var entry = zipIn.nextEntry
                while (entry != null) {
                    if (Ps2MemoryCards.isCardPath(entry.name.replace('\\', '/').removePrefix("system-saves/"))) {
                        hasPs2MemoryCards = true
                    }
                    if (JavaGameSaves.isSavePath(entry.name.replace('\\', '/').removePrefix("saves/"))) {
                        hasJavaSaves = true
                    }
                    if (entry.name == BackupManifest.MANIFEST_FILE_NAME) {
                        val text = zipIn.bufferedReader().readText()
                        val manifest = json.decodeFromString(BackupManifest.serializer(), text)
                        return@runCatching InspectedBackupInfo(manifest, fileSizeBytes, hasPs2MemoryCards, hasJavaSaves)
                    }
                    zipIn.closeEntry()
                    entry = zipIn.nextEntry
                }
                null
            }
        }.onFailure {
            if (it is CancellationException) throw it
            Timber.w(it, "Failed inspecting backup archive")
        }.getOrNull()
    }

    suspend fun restoreBackup(
        inputUri: Uri,
        overwriteSaves: Boolean = true,
        onProgress: (step: String, progress: Float, bytesProcessed: Long, totalBytes: Long) -> Unit = { _, _, _, _ -> },
    ): RestoreResult = withContext(Dispatchers.IO) {
        var savesRestored = 0
        var statesRestored = 0
        var userDataRestored = 0
        var gameDetailsRestored = 0
        var collectionsRestored = 0
        var playSessionsRestored = 0
        var customCoversRestored = 0
        var cheatsRestored = 0
        var mediaRestored = 0
        var overlaysRestored = 0
        var settingsRestored = false

        val stagingCoversDir = File(appContext.cacheDir, "restore-custom-covers-${System.currentTimeMillis()}")
        var stagedJavaSaves: File? = null
        activeOperationsCount.incrementAndGet()

        try {
            val fileSizeBytes = runCatching {
                appContext.contentResolver.openFileDescriptor(inputUri, "r")?.use { it.statSize }
            }.getOrNull() ?: 0L

            val savesDir = directoriesManager.getSavesDirectory()
            val systemDir = directoriesManager.getSystemDirectory()
            val statesDir = directoriesManager.getStatesDirectory()
            val previewsDir = directoriesManager.getStatesPreviewDirectory()
            val mediaDir = mediaStorageManager.rootMediaDir
            val overlaysDir = directoriesManager.getOverlaysDirectory()
            val stagingJavaSavesDir = File(savesDir, JavaGameSaves.RESTORED_SAVES_TEMP_FOLDER)
            stagedJavaSaves = stagingJavaSavesDir
            stagingJavaSavesDir.deleteRecursively()
            val replacedPs2Cards = Ps2MemoryCards.ReplacedCards(systemDir)
            var ps2CardEjected = false

            var userDataJson: String? = null
            var gameDetailsJson: String? = null
            var collectionsJson: String? = null
            var playSessionsJson: String? = null
            var cheatsJson: String? = null
            var settingsJson: String? = null

            val stepExtracting = appContext.getString(com.swordfish.lemuroid.lib.R.string.backup_step_extracting)
            val stepRestoringMedia = appContext.getString(com.swordfish.lemuroid.lib.R.string.backup_step_restoring_media)
            val stepRestoringData = appContext.getString(com.swordfish.lemuroid.lib.R.string.backup_step_restoring_data)

            onProgress(stepExtracting, 0.05f, 0L, fileSizeBytes)
            val inputStream = appContext.contentResolver.openInputStream(inputUri)
                ?: throw IllegalStateException(appContext.getString(com.swordfish.lemuroid.lib.R.string.backup_error_open_dest))

            val countingIn = CountingInputStream(BufferedInputStream(inputStream))

            ZipInputStream(countingIn).use { zipIn ->
                var entry = zipIn.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')

                    if (entry.isDirectory ||
                        name.contains("..") ||
                        name == NomediaManager.NOMEDIA_FILE_NAME ||
                        name.endsWith("/${NomediaManager.NOMEDIA_FILE_NAME}")
                    ) {
                        zipIn.closeEntry()
                        entry = zipIn.nextEntry
                        continue
                    }

                    val progress = if (fileSizeBytes > 0) {
                        (countingIn.bytesRead.toFloat() / fileSizeBytes).coerceIn(0.05f, 0.75f)
                    } else 0.3f
                    val currentStep = if (name.startsWith("media/")) stepRestoringMedia else stepExtracting
                    onProgress(currentStep, progress, countingIn.bytesRead, fileSizeBytes)

                    when {
                        name == BackupManifest.SETTINGS_FILE_NAME -> {
                            settingsJson = zipIn.bufferedReader().readText()
                        }
                        name == BackupManifest.USERDATA_FILE_NAME -> {
                            userDataJson = zipIn.bufferedReader().readText()
                        }
                        name == BackupManifest.GAMEDETAILS_FILE_NAME -> {
                            gameDetailsJson = zipIn.bufferedReader().readText()
                        }
                        name == BackupManifest.COLLECTIONS_FILE_NAME -> {
                            collectionsJson = zipIn.bufferedReader().readText()
                        }
                        name == BackupManifest.PLAY_SESSIONS_FILE_NAME -> {
                            playSessionsJson = zipIn.bufferedReader().readText()
                        }
                        name.startsWith(SESSION_THUMBS_ZIP_PREFIX) -> {
                            val rel = name.removePrefix(SESSION_THUMBS_ZIP_PREFIX)
                            val dest = resolveSafeZipTarget(File(appContext.filesDir, SESSION_THUMBS_DIR_NAME), rel)
                            if (dest != null && !dest.exists()) {
                                extractEntryToFile(zipIn, dest)
                            }
                        }
                        name == BackupManifest.CHEATS_FILE_NAME -> {
                            cheatsJson = zipIn.bufferedReader().readText()
                        }
                        name.startsWith("saves/") -> {
                            val rel = name.removePrefix("saves/")
                            val isJavaSave = JavaGameSaves.isSavePath(rel)
                            val dest = resolveSafeZipTarget(if (isJavaSave) stagingJavaSavesDir else savesDir, rel)
                            if (dest != null && isJavaSave) {
                                extractEntryToFile(zipIn, dest)
                                if (entry.time > 0L) dest.setLastModified(entry.time)
                            } else if (dest != null && (overwriteSaves || !dest.exists())) {
                                extractEntryToFile(zipIn, dest)
                                savesRestored++
                            }
                        }
                        name.startsWith("system-saves/") -> {
                            val rel = name.removePrefix("system-saves/")
                            val dest = resolveSafeZipTarget(systemDir, rel)
                            val isPs2Card = Ps2MemoryCards.isCardPath(rel)
                            if (isPs2Card && !ps2CardEjected) {
                                Ps2MemoryCards.ejectCard(systemDir)
                                ps2CardEjected = true
                            }
                            if (dest != null && (overwriteSaves || !dest.exists())) {
                                if (isPs2Card) {
                                    replacedPs2Cards.replaceFile(dest) { zipIn.copyTo(it) }
                                } else {
                                    extractEntryToFile(zipIn, dest)
                                }
                                savesRestored++
                            }
                        }
                        name.startsWith("states/") -> {
                            val rel = name.removePrefix("states/")
                            val dest = resolveSafeZipTarget(statesDir, rel)
                            if (dest != null && (overwriteSaves || !dest.exists())) {
                                extractEntryToFile(zipIn, dest)
                                if (rel.startsWith("${CoreID.NANO_J2ME.coreName}/") && entry.time > 0L) {
                                    dest.setLastModified(entry.time)
                                }
                                statesRestored++
                            }
                        }
                        name.startsWith("state-previews/") -> {
                            val rel = name.removePrefix("state-previews/")
                            val dest = resolveSafeZipTarget(previewsDir, rel)
                            if (dest != null && (overwriteSaves || !dest.exists())) {
                                extractEntryToFile(zipIn, dest)
                            }
                        }
                        name.startsWith("media/") -> {
                            val rel = name.removePrefix("media/")
                            val dest = resolveSafeZipTarget(mediaDir, rel)
                            if (dest != null) {
                                extractEntryToFile(zipIn, dest)
                                mediaRestored++
                            }
                        }
                        name.startsWith("overlays/") -> {
                            val rel = name.removePrefix("overlays/")
                            val dest = resolveSafeZipTarget(overlaysDir, rel)
                            if (dest != null) {
                                extractEntryToFile(zipIn, dest)
                                overlaysRestored++
                            }
                        }
                        name.startsWith("custom-covers/") -> {
                            val rel = name.removePrefix("custom-covers/")
                            val dest = resolveSafeZipTarget(stagingCoversDir, rel)
                            if (dest != null) {
                                extractEntryToFile(zipIn, dest)
                            }
                        }
                    }

                    zipIn.closeEntry()
                    entry = zipIn.nextEntry
                }
            }
            savesRestored += JavaGameSaves.restoreFolders(savesDir, overwriteSaves)

            onProgress(stepRestoringData, 0.85f, fileSizeBytes, fileSizeBytes)

            val allGames = if (
                !userDataJson.isNullOrEmpty() ||
                !gameDetailsJson.isNullOrEmpty() ||
                !collectionsJson.isNullOrEmpty() ||
                !playSessionsJson.isNullOrEmpty() ||
                !cheatsJson.isNullOrEmpty() ||
                !settingsJson.isNullOrEmpty()
            ) {
                retrogradeDatabase.gameDao().selectAllGames()
            } else {
                emptyList()
            }
            val gameLookup = GameLookupIndex(allGames)

            val restoredFrontCoverGameIds = HashSet<Int>()

            if (!userDataJson.isNullOrEmpty()) {
                val exportedData = runCatching {
                    json.decodeFromString(
                        ListSerializer(ExportedGameUserData.serializer()),
                        userDataJson!!,
                    )
                }.getOrDefault(emptyList())

                if (exportedData.isNotEmpty()) {
                    val updatedGames = mutableListOf<Game>()
                    for (item in exportedData) {
                        val match = gameLookup.find(
                            fileName = item.fileName,
                            systemId = item.systemId,
                            baseName = item.baseName,
                            title = item.title,
                            allowNormalized = true,
                        )

                        if (match != null) {
                            val restoredCustomCoverUri = item.customCoverZipEntry
                                ?.takeIf { it.isNotBlank() }
                                ?.let { zipPath ->
                                    val rel = zipPath.replace('\\', '/').removePrefix("custom-covers/")
                                    val stagedFile = resolveSafeZipTarget(stagingCoversDir, rel)
                                    if (stagedFile?.exists() == true) {
                                        customCoverManager.importCoverFile(match.id, stagedFile)?.also {
                                            customCoversRestored++
                                            restoredFrontCoverGameIds.add(match.id)
                                        }
                                    } else {
                                        null
                                    }
                                }

                            val restoredCoverFront =
                                MediaUriRemapper.remapRestoredMediaUri(
                                    item.coverFrontUrl,
                                    mediaDir,
                                    onlyIfExistsOnTarget = true,
                                ) ?: match.coverFrontUrl

                            val updated = match.copy(
                                title = item.title.takeIf { it.isNotBlank() } ?: match.title,
                                coverFrontUrl = restoredCoverFront,
                                developer = item.developer ?: match.developer,
                                isFavorite = item.isFavorite,
                                totalPlayTimeMs = item.totalPlayTimeMs.coerceAtLeast(match.totalPlayTimeMs),
                                lastPlayedAt = item.lastPlayedAt ?: match.lastPlayedAt,
                                customName = item.customName ?: match.customName,
                                customCoverUri = restoredCustomCoverUri ?: match.customCoverUri,
                            )
                            updatedGames.add(updated)
                            userDataRestored++
                        }
                    }
                    if (updatedGames.isNotEmpty()) {
                        retrogradeDatabase.gameDao().update(updatedGames)
                    }
                }
            }
            if (!gameDetailsJson.isNullOrEmpty()) {
                val exportedDetails = runCatching {
                    json.decodeFromString(
                        ListSerializer(ExportedGameDetails.serializer()),
                        gameDetailsJson!!,
                    )
                }.getOrDefault(emptyList())

                if (exportedDetails.isNotEmpty()) {
                    val detailsToInsert = mutableListOf<GameDetails>()
                    for (item in exportedDetails) {
                        val match = gameLookup.find(
                            fileName = item.fileName,
                            systemId = item.systemId,
                            baseName = item.baseName ?: item.fileName.substringBeforeLast('.'),
                            title = item.title,
                            allowNormalized = true,
                        )
                        if (match != null) {
                            customCoverManager.deleteDetailMediaForGame(match.id)

                            fun restoreCustomDetailUri(uriString: String?, slotHint: String?): String? {
                                if (uriString.isNullOrBlank()) return uriString
                                val normalizedUri = uriString.replace('\\', '/')
                                if (!normalizedUri.contains("/${DirectoriesManager.DIR_CUSTOM_COVERS}/")) {
                                    return uriString
                                }
                                val baseName = extractFileBaseName(uriString) ?: return null
                                val stagedFile = resolveSafeZipTarget(stagingCoversDir, baseName)
                                if (stagedFile?.exists() != true) {
                                    return null
                                }
                                if (baseName.startsWith("cover_")) {
                                    if (match.id in restoredFrontCoverGameIds) {
                                        customCoverManager.findCoverFileForGameId(match.id)?.let {
                                            return Uri.fromFile(it).toString()
                                        }
                                    }
                                    return customCoverManager.importCoverFile(match.id, stagedFile)?.also {
                                        customCoversRestored++
                                        restoredFrontCoverGameIds.add(match.id)
                                    }
                                }
                                return customCoverManager.importRestoredCustomDetailFile(
                                    targetGameId = match.id,
                                    stagedFile = stagedFile,
                                    slotHint = slotHint,
                                )?.also {
                                    customCoversRestored++
                                }
                            }

                            val customRestoredScreenshots =
                                MediaUriRemapper.remapScreenshotsJson(item.screenshotUrlsJson) { uri ->
                                    restoreCustomDetailUri(uri, CustomCoverManager.SLOT_SCREENSHOT)
                                }

                            val rawDetails = GameDetails(
                                gameId = match.id,
                                synopsis = item.synopsis,
                                genres = item.genres,
                                publisher = item.publisher,
                                releaseDate = item.releaseDate,
                                players = item.players,
                                rating = item.rating,
                                ratingCount = item.ratingCount,
                                isTopStaff = item.isTopStaff,
                                bannerUrl = restoreCustomDetailUri(item.bannerUrl, CustomCoverManager.SLOT_BANNER),
                                logoUrl = restoreCustomDetailUri(item.logoUrl, CustomCoverManager.SLOT_LOGO),
                                boxArtFrontUrl = restoreCustomDetailUri(item.boxArtFrontUrl, null),
                                boxArtBackUrl = restoreCustomDetailUri(item.boxArtBackUrl, CustomCoverManager.SLOT_BACK),
                                screenshotUrlsJson = customRestoredScreenshots,
                                videoUrl = item.videoUrl,
                                families = item.families,
                                manualUrlsJson = item.manualUrlsJson,
                                crc32 = item.crc32,
                                scraperSource = item.scraperSource,
                                lastScrapedAt = item.lastScrapedAt ?: System.currentTimeMillis(),
                            )
                            detailsToInsert.add(
                                MediaUriRemapper.remapGameDetailsUrls(
                                    details = rawDetails,
                                    oldMediaDir = null,
                                    newMediaDir = mediaDir,
                                    onlyIfExistsOnTarget = true,
                                    oldCustomCoversDir = customCoverManager.getCoversDirectory(),
                                    newCustomCoversDir = customCoverManager.getCoversDirectory(),
                                ),
                            )
                            gameDetailsRestored++
                        }
                    }
                    if (detailsToInsert.isNotEmpty()) {
                        retrogradeDatabase.gameDetailsDao().insertOrUpdateAll(detailsToInsert)
                    }
                }
            }
            if (!collectionsJson.isNullOrEmpty()) {
                val exportedCollections = runCatching {
                    json.decodeFromString(
                        ListSerializer(ExportedCollection.serializer()),
                        collectionsJson!!,
                    )
                }.getOrDefault(emptyList())

                if (exportedCollections.isNotEmpty()) {
                    val collectionDao = retrogradeDatabase.collectionDao()
                    val existingByName = collectionDao.getAllCollectionsSync()
                        .associateBy { it.name.trim().lowercase() }
                        .toMutableMap()

                    for (col in exportedCollections) {
                        val trimmedName = col.name.trim()
                        if (trimmedName.isEmpty()) continue
                        val normalizedName = trimmedName.lowercase()
                        val targetCollectionId = existingByName[normalizedName]?.id ?: run {
                            val newCollection = GameCollection(name = trimmedName, createdAt = col.createdAt)
                            val newId = collectionDao.insertCollection(newCollection).toInt()
                            existingByName[normalizedName] = newCollection.copy(id = newId)
                            newId
                        }

                        for (ref in col.games) {
                            val match = gameLookup.find(
                                fileName = ref.fileName,
                                systemId = ref.systemId,
                                baseName = ref.baseName,
                                title = ref.title,
                                allowNormalized = true,
                            )
                            if (match != null) {
                                collectionDao.addGameToCollection(
                                    GameCollectionCrossRef(
                                        collectionId = targetCollectionId,
                                        gameId = match.id,
                                        addedAt = ref.addedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                    ),
                                )
                            }
                        }
                        collectionsRestored++
                    }
                }
            }
            if (!playSessionsJson.isNullOrEmpty()) {
                val exportedPlaySessions = runCatching {
                    json.decodeFromString(
                        ListSerializer(ExportedPlaySession.serializer()),
                        playSessionsJson!!,
                    )
                }.getOrDefault(emptyList())

                if (exportedPlaySessions.isNotEmpty()) {
                    val playSessionDao = retrogradeDatabase.playSessionDao()
                    val existingSessions = playSessionDao.selectAllSync().toMutableList()
                    val toUpsert = mutableListOf<PlaySession>()
                    for (item in exportedPlaySessions) {
                        if (item.durationMs <= 0L) continue
                        val match = item.fileName?.let { fileName ->
                            gameLookup.find(
                                fileName = fileName,
                                systemId = item.systemId,
                                baseName = item.baseName ?: fileName.substringBeforeLast('.'),
                                title = item.title ?: item.gameTitle,
                                allowNormalized = true,
                            )
                        }
                        val resolvedTitle = match?.displayName() ?: item.gameTitle
                        val matchIndex =
                            existingSessions.indexOfFirst { existing ->
                                if (existing.systemId != item.systemId) return@indexOfFirst false
                                val sameGame =
                                    when {
                                        match != null && existing.gameId != null -> existing.gameId == match.id
                                        else ->
                                            existing.gameTitle.equals(resolvedTitle, ignoreCase = true) ||
                                                existing.gameTitle.equals(item.gameTitle, ignoreCase = true)
                                    }
                                if (!sameGame) return@indexOfFirst false
                                existing.startedAt == item.startedAt ||
                                    (existing.startedAt <= item.endedAt && item.startedAt <= existing.endedAt)
                            }
                        if (matchIndex >= 0) {
                            val existing = existingSessions[matchIndex]
                            val mergedStartedAt = minOf(existing.startedAt, item.startedAt)
                            val mergedEndedAt = maxOf(existing.endedAt, item.endedAt)
                            val needsUpgrade =
                                item.durationMs > existing.durationMs ||
                                    mergedStartedAt < existing.startedAt ||
                                    mergedEndedAt > existing.endedAt ||
                                    (existing.gameId == null && match != null) ||
                                    (existing.thumbnailKey == null && item.thumbnailKey != null)
                            if (needsUpgrade) {
                                val upgraded =
                                    existing.copy(
                                        gameId = existing.gameId ?: match?.id,
                                        gameTitle = if (existing.gameId == null && match != null) resolvedTitle else existing.gameTitle,
                                        startedAt = mergedStartedAt,
                                        endedAt = mergedEndedAt,
                                        durationMs = maxOf(existing.durationMs, item.durationMs),
                                        thumbnailKey = existing.thumbnailKey ?: item.thumbnailKey,
                                    )
                                existingSessions[matchIndex] = upgraded
                                val existingUpsertIdx = toUpsert.indexOfFirst { it === existing }
                                if (existingUpsertIdx >= 0) {
                                    toUpsert[existingUpsertIdx] = upgraded
                                } else {
                                    toUpsert.add(upgraded)
                                }
                            }
                            continue
                        }
                        val inserted =
                            PlaySession(
                                gameId = match?.id,
                                gameTitle = resolvedTitle,
                                systemId = item.systemId,
                                startedAt = item.startedAt,
                                endedAt = item.endedAt,
                                durationMs = item.durationMs,
                                thumbnailKey = item.thumbnailKey,
                            )
                        existingSessions.add(inserted)
                        toUpsert.add(inserted)
                    }
                    if (toUpsert.isNotEmpty()) {
                        playSessionDao.insertAll(toUpsert)
                        playSessionsRestored = toUpsert.size
                    }
                }
            }
            if (!cheatsJson.isNullOrEmpty()) {
                val exportedCheats = runCatching {
                    json.decodeFromString(
                        ListSerializer(ExportedCheat.serializer()),
                        cheatsJson!!,
                    )
                }.getOrDefault(emptyList())

                if (exportedCheats.isNotEmpty()) {
                    val exportIdToNewId = mutableMapOf<Long, Long>()
                    val pendingMasterLinks = mutableListOf<Pair<Cheat, Long>>()
                    val existingCheatsByGame = mutableMapOf<Int, MutableList<Cheat>>()

                    for (item in exportedCheats) {
                        val match =
                            gameLookup.find(
                                fileName = item.fileName,
                                systemId = item.systemId,
                                baseName = item.baseName ?: item.fileName.substringBeforeLast('.'),
                                allowNormalized = true,
                            )
                        if (match != null) {
                            val existingForGame =
                                existingCheatsByGame.getOrPut(match.id) {
                                    retrogradeDatabase.cheatDao().getCheatsForGameSync(match.id).toMutableList()
                                }
                            val duplicate =
                                existingForGame.firstOrNull { existing ->
                                    existing.code.trim() == item.code.trim() &&
                                        existing.title.trim() == item.title.trim() &&
                                        existing.cheatType == item.cheatType &&
                                        existing.isMasterCode == item.isMasterCode
                                }
                            if (duplicate != null) {
                                if (item.exportId != null) {
                                    exportIdToNewId[item.exportId] = duplicate.id
                                }
                                if (item.masterCodeExportId != null && duplicate.masterCodeId == null) {
                                    pendingMasterLinks.add(duplicate to item.masterCodeExportId)
                                }
                            } else {
                                val cheat =
                                    Cheat(
                                        gameId = match.id,
                                        title = item.title,
                                        description = item.description,
                                        systemId = item.systemId,
                                        code = item.code,
                                        cheatType = item.cheatType,
                                        enabled = item.enabled,
                                        isMasterCode = item.isMasterCode,
                                        orderIndex = item.orderIndex,
                                    )
                                val newId = retrogradeDatabase.cheatDao().insertCheat(cheat)
                                val insertedCheat = cheat.copy(id = newId)
                                existingForGame.add(insertedCheat)
                                if (item.exportId != null) {
                                    exportIdToNewId[item.exportId] = newId
                                }
                                if (item.masterCodeExportId != null) {
                                    pendingMasterLinks.add(insertedCheat to item.masterCodeExportId)
                                }
                                cheatsRestored++
                            }
                        }
                    }

                    for ((restoredCheat, oldMasterId) in pendingMasterLinks) {
                        val newMasterId = exportIdToNewId[oldMasterId] ?: continue
                        retrogradeDatabase.cheatDao().updateCheat(
                            restoredCheat.copy(masterCodeId = newMasterId),
                        )
                    }
                }
            }
            if (!settingsJson.isNullOrEmpty()) {
                settingsRestored =
                    restoreSettingsFromJson(
                        jsonStr = settingsJson!!,
                        gameLookup = gameLookup,
                        hasTargetLibrary = allGames.isNotEmpty(),
                    )
            }

            if (overlaysRestored > 0) {
                BezelCutoutDetector.clearCache()
            }
            if (overlaysRestored > 0 || settingsRestored) {
                OverlayPreferences.notifyChanged()
            }

            NomediaManager.ensureAllProtectedNomedia(appContext, forceMediaScan = true)

            onProgress(appContext.getString(com.swordfish.lemuroid.lib.R.string.backup_step_restore_complete), 1.0f, fileSizeBytes, fileSizeBytes)

            RestoreResult(
                savesRestored = savesRestored,
                statesRestored = statesRestored,
                userDataRestored = userDataRestored,
                gameDetailsRestored = gameDetailsRestored,
                collectionsRestored = collectionsRestored,
                playSessionsRestored = playSessionsRestored,
                customCoversRestored = customCoversRestored,
                cheatsRestored = cheatsRestored,
                mediaRestored = mediaRestored,
                overlaysRestored = overlaysRestored,
                settingsRestored = settingsRestored,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Error during restoreBackup")
            RestoreResult(
                savesRestored = savesRestored,
                statesRestored = statesRestored,
                userDataRestored = userDataRestored,
                gameDetailsRestored = gameDetailsRestored,
                collectionsRestored = collectionsRestored,
                playSessionsRestored = playSessionsRestored,
                customCoversRestored = customCoversRestored,
                cheatsRestored = cheatsRestored,
                mediaRestored = mediaRestored,
                overlaysRestored = overlaysRestored,
                settingsRestored = settingsRestored,
                error = e.localizedMessage ?: "Unknown restore error",
            )
        } finally {
            activeOperationsCount.decrementAndGet()
            stagingCoversDir.deleteRecursively()
            stagedJavaSaves?.deleteRecursively()
        }
    }

    private fun javaCopyTitle(game: Game): String? = game.title.takeIf { game.systemId == SystemID.J2ME.dbname }

    internal class GameLookupIndex(games: List<Game>) {
        private val bySystemAndFileName = games.associateBy { "${it.systemId}::${LibraryGameArchiveManager.identityName(it)}" }
        private val javaByFileNameAndTitle =
            games.filter { it.systemId == SystemID.J2ME.dbname }.associateBy { it.fileName to it.title }
        private val bySystemAndBase = games.associateBy { "${it.systemId}::${LibraryGameArchiveManager.identityBase(it)}" }
        private val bySystemAndTitle = games.associateBy { "${it.systemId}::${it.title.lowercase().trim()}" }
        private val bySystemAndNormalized = games
            .mapNotNull { game ->
                val key = LibraryGameArchiveManager.normalizeComparableKey(LibraryGameArchiveManager.identityBase(game))
                if (key.isNotEmpty()) "${game.systemId}::$key" to game else null
            }
            .toMap()

        fun find(
            fileName: String,
            systemId: String,
            baseName: String = fileName.substringBeforeLast('.'),
            title: String? = null,
            allowNormalized: Boolean = false,
        ): Game? {
            val javaCopy = if (systemId == SystemID.J2ME.dbname) javaByFileNameAndTitle[fileName to title] else null
            return javaCopy
                ?: bySystemAndFileName["$systemId::$fileName"]
                ?: bySystemAndBase["$systemId::$baseName"]
                ?: title?.let { bySystemAndTitle["$systemId::${it.lowercase().trim()}"] }
                ?: if (allowNormalized) {
                    val normalizedKey = LibraryGameArchiveManager.normalizeComparableKey(baseName)
                    if (normalizedKey.isNotEmpty()) bySystemAndNormalized["$systemId::$normalizedKey"] else null
                } else {
                    null
                }
        }
    }

    internal fun collectSaveFiles(savesDir: File): List<File> {
        if (!savesDir.exists()) return emptyList()
        val skippedDirs = (DOLPHIN_CACHE_DIRS + JAVA_SAVES_WORK_DIRS).map { File(savesDir, it) }

        return savesDir.walkTopDown()
            .onEnter { it !in skippedDirs }
            .filter { it.isFile && !NomediaManager.isNomediaFile(it) }
            .toList()
    }

    internal fun collectSystemSaveFiles(systemDir: File): List<File> {
        if (!systemDir.exists()) return emptyList()
        val result = mutableListOf<File>()

        val dcDir = File(systemDir, "dc")
        if (dcDir.isDirectory) {
            dcDir.listFiles()?.forEach { file ->
                if (file.isFile && !NomediaManager.isNomediaFile(file) && (file.name.startsWith("vmu_save_") || file.name == "dc_nvmem.bin")) {
                    result.add(file)
                }
            }
        }

        listOf(
            "mame2003-plus/hi",
            "mame2003-plus/nvram",
            "mame2003-plus/cfg",
            "fbneo/hi",
            "fbneo/nvram",
        ).forEach { relativePath ->
            val dir = File(systemDir, relativePath)
            if (dir.isDirectory) {
                dir.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.forEach { result.add(it) }
            }
        }

        val fbneoDir = File(systemDir, "fbneo")
        if (fbneoDir.isDirectory) {
            fbneoDir.listFiles()?.forEach { file ->
                if (file.isFile && !NomediaManager.isNomediaFile(file) && file.extension.lowercase() in setOf("fs", "hi", "nv", "eep")) {
                    result.add(file)
                }
            }
        }

        val vitaUserDir = File(systemDir, "vita3k/ux0/user")
        if (vitaUserDir.isDirectory) {
            vitaUserDir.listFiles()?.forEach { userDir ->
                val saveDataDir = File(userDir, "savedata")
                if (userDir.isDirectory && saveDataDir.isDirectory) {
                    saveDataDir.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.forEach { result.add(it) }
                }
            }
        }

        result.addAll(Ps2MemoryCards.collectBackupFiles(systemDir))
        File(systemDir, "pcsx2/bios").listFiles()?.forEach { file ->
            if (file.isFile && file.extension.lowercase() == "nvm" && file.length() !in Ps2Bios.SIZE_RANGE) {
                result.add(file)
            }
        }

        return result
    }

    private fun resolveAppVersion(): String =
        runCatching {
            val packageInfo =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.packageManager.getPackageInfo(
                        appContext.packageName,
                        PackageManager.PackageInfoFlags.of(0),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                }
            packageInfo.versionName?.takeIf { it.isNotBlank() } ?: "unknown"
        }.getOrDefault("unknown")

    private fun addFileToZip(file: File, zipPath: String, zipOut: ZipOutputStream): Long {
        if (!file.exists() || !file.isFile) return 0L
        val entry = ZipEntry(zipPath.replace('\\', '/')).apply {
            time = file.lastModified()
        }
        zipOut.putNextEntry(entry)
        val bytes = file.inputStream().buffered().use { it.copyTo(zipOut) }
        zipOut.closeEntry()
        return bytes
    }

    private fun addTextToZip(text: String, zipPath: String, zipOut: ZipOutputStream): Long {
        val entry = ZipEntry(zipPath.replace('\\', '/'))
        zipOut.putNextEntry(entry)
        val bytes = text.toByteArray(Charsets.UTF_8)
        zipOut.write(bytes)
        zipOut.closeEntry()
        return bytes.size.toLong()
    }

    private fun resolveSafeZipTarget(baseDir: File, relativePath: String): File? {
        if (relativePath.isEmpty()) return null
        val baseCanonical = baseDir.canonicalPath
        val dest = File(baseDir, relativePath)
        val destCanonical = dest.canonicalPath
        if (!destCanonical.startsWith(baseCanonical + File.separator)) {
            Timber.w("Skipping unsafe zip entry path: $relativePath")
            return null
        }
        return dest
    }

    private fun extractEntryToFile(zipIn: ZipInputStream, destFile: File) {
        destFile.parentFile?.mkdirs()
        FileOutputStream(destFile).buffered().use { out ->
            zipIn.copyTo(out)
        }
    }

    private fun prefsToJsonObjects(
        prefs: SharedPreferences,
        includeCredentials: Boolean,
    ): Pair<JsonObject, JsonObject> =
        encodePrefsMap(prefs.all, includeCredentials)

    private fun writeDecodedPrefsToEditor(
        prefs: Map<String, Any>,
        editor: SharedPreferences.Editor,
    ) {
        prefs.forEach { (key, decoded) ->
            when (decoded) {
                is Boolean -> editor.putBoolean(key, decoded)
                is Int -> editor.putInt(key, decoded)
                is Long -> editor.putLong(key, decoded)
                is Float -> editor.putFloat(key, decoded)
                is String -> editor.putString(key, decoded)
                is Set<*> -> editor.putStringSet(key, decoded.map { it.toString() }.toSet())
            }
        }
    }

    private fun exportSettingsToJson(
        includeCredentials: Boolean,
        gameIdToGame: Map<Int, Game> = emptyMap(),
    ): String {
        val harmonyPrefs = SharedPreferencesHelper.getSharedPreferences(appContext)
        val legacyPrefs = SharedPreferencesHelper.getLegacySharedPreferences(appContext)

        val (harmonyValues, harmonyTypes) = prefsToJsonObjects(harmonyPrefs, includeCredentials)
        val (legacyValues, legacyTypes) = prefsToJsonObjects(legacyPrefs, includeCredentials)

        val referencedGameIds = linkedSetOf<Int>()
        (harmonyValues.keys + legacyValues.keys).forEach { key ->
            parseGameScopedPrefKey(key)?.first?.let { referencedGameIds.add(it) }
        }
        val exportedGameIdMap =
            referencedGameIds.mapNotNull { id ->
                val game = gameIdToGame[id] ?: return@mapNotNull null
                ExportedGameIdEntry(
                    gameId = id,
                    fileName = LibraryGameArchiveManager.identityName(game),
                    baseName = LibraryGameArchiveManager.identityBase(game),
                    systemId = game.systemId,
                    title = game.title,
                )
            }

        val root = buildJsonObject {
            put(HARMONY_PREFS_SECTION, harmonyValues)
            put(LEGACY_PREFS_SECTION, legacyValues)
            put(HARMONY_TYPES_SECTION, harmonyTypes)
            put(LEGACY_TYPES_SECTION, legacyTypes)
            if (exportedGameIdMap.isNotEmpty()) {
                put(
                    GAME_ID_MAP_SECTION,
                    json.encodeToJsonElement(
                        ListSerializer(ExportedGameIdEntry.serializer()),
                        exportedGameIdMap,
                    ),
                )
            }
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    private fun buildGameIdRemap(
        jsonObject: JsonObject,
        gameLookup: GameLookupIndex?,
    ): Map<Int, Int?> {
        val rawMap = jsonObject[GAME_ID_MAP_SECTION] ?: return emptyMap()
        val entries =
            runCatching {
                json.decodeFromJsonElement(
                    ListSerializer(ExportedGameIdEntry.serializer()),
                    rawMap,
                )
            }.getOrDefault(emptyList())
        if (entries.isEmpty()) return emptyMap()

        val remap = HashMap<Int, Int?>(entries.size)
        for (entry in entries) {
            val match =
                gameLookup?.find(
                    fileName = entry.fileName,
                    systemId = entry.systemId,
                    baseName = entry.baseName,
                    title = entry.title,
                    allowNormalized = true,
                )
            remap[entry.gameId] = match?.id
        }
        return remap
    }

    private fun restoreSettingsFromJson(
        jsonStr: String,
        gameLookup: GameLookupIndex? = null,
        hasTargetLibrary: Boolean = false,
    ): Boolean {
        return runCatching {
            val jsonObject = json.decodeFromString(JsonObject.serializer(), jsonStr)
            val harmonyPrefs = SharedPreferencesHelper.getSharedPreferences(appContext)
            val legacyPrefs = SharedPreferencesHelper.getLegacySharedPreferences(appContext)
            val gameIdRemap = buildGameIdRemap(jsonObject, gameLookup)

            val harmonySection = jsonObject[HARMONY_PREFS_SECTION] as? JsonObject
            val legacySection = jsonObject[LEGACY_PREFS_SECTION] as? JsonObject
            val harmonyTypes = jsonObject[HARMONY_TYPES_SECTION] as? JsonObject
            val legacyTypes = jsonObject[LEGACY_TYPES_SECTION] as? JsonObject

            if (harmonySection != null || legacySection != null) {
                harmonySection?.let {
                    val decoded = decodePrefsJsonObject(it, harmonyTypes)
                    val remapped = remapGameScopedPrefKeys(decoded, gameIdRemap, hasTargetLibrary)
                    harmonyPrefs.edit().also { editor ->
                        writeDecodedPrefsToEditor(migrateLegacyGameIconPrefs(remapped, editor), editor)
                    }.apply()
                }
                legacySection?.let {
                    val decoded = decodePrefsJsonObject(it, legacyTypes)
                    val remapped = remapGameScopedPrefKeys(decoded, gameIdRemap, hasTargetLibrary)
                    legacyPrefs.edit().also { editor ->
                        writeDecodedPrefsToEditor(remapped, editor)
                    }.apply()
                }
            } else {
                val legacyKeys = setOf(
                    appContext.getString(com.swordfish.lemuroid.lib.R.string.pref_key_external_folders),
                    appContext.getString(com.swordfish.lemuroid.lib.R.string.pref_key_extenral_folder),
                )
                val harmonyEditor = harmonyPrefs.edit()
                val legacyEditor = legacyPrefs.edit()
                val decoded = decodePrefsJsonObject(jsonObject, null)
                val remapped = remapGameScopedPrefKeys(decoded, gameIdRemap, hasTargetLibrary)
                val (legacyDecoded, harmonyDecoded) =
                    remapped.entries.partition { it.key in legacyKeys }
                writeDecodedPrefsToEditor(
                    migrateLegacyGameIconPrefs(harmonyDecoded.associate { it.toPair() }, harmonyEditor),
                    harmonyEditor,
                )
                writeDecodedPrefsToEditor(legacyDecoded.associate { it.toPair() }, legacyEditor)
                harmonyEditor.apply()
                legacyEditor.apply()
            }
            true
        }.getOrDefault(false)
    }

    private fun collectCustomDetailFiles(details: GameDetails): List<File> {
        val result = ArrayList<File>()
        fun addIfOwned(uriString: String?) {
            customCoverManager.resolveOwnedCustomFile(uriString)?.let { result.add(it) }
        }
        addIfOwned(details.bannerUrl)
        addIfOwned(details.logoUrl)
        addIfOwned(details.boxArtFrontUrl)
        addIfOwned(details.boxArtBackUrl)
        val shotsJson = details.screenshotUrlsJson
        if (!shotsJson.isNullOrBlank()) {
            runCatching {
                val arr = json.parseToJsonElement(shotsJson) as? JsonArray
                arr?.forEach { elem ->
                    val uri = (elem as? JsonPrimitive)?.takeIf { it.isString }?.content
                    addIfOwned(uri)
                }
            }
        }
        return result
    }

    private fun extractFileBaseName(uriString: String): String? {
        val path =
            when {
                uriString.startsWith("/") -> uriString
                uriString.startsWith("file:", ignoreCase = true) ->
                    runCatching { Uri.parse(uriString).path }.getOrNull()
                else -> null
            } ?: return null
        val name = File(path).name
        return name.takeIf { it.isNotBlank() }
    }

    companion object {
        private val activeOperationsCount = AtomicInteger(0)

        fun isOperationInProgress(): Boolean = activeOperationsCount.get() > 0

        private const val HARMONY_PREFS_SECTION = "__harmony__"
        private const val LEGACY_PREFS_SECTION = "__legacy__"
        private const val HARMONY_TYPES_SECTION = "__harmony_types__"
        private const val LEGACY_TYPES_SECTION = "__legacy_types__"
        private const val GAME_ID_MAP_SECTION = "__game_id_map__"
        private const val TYPE_BOOLEAN = "boolean"
        private const val TYPE_INT = "int"
        private const val TYPE_LONG = "long"
        private const val TYPE_FLOAT = "float"
        private const val TYPE_STRING = "string"
        private const val TYPE_STRING_SET = "string_set"
        private const val GAME_ICONS_KEY = "game_icons"
        private const val LEGACY_NINTENDO_GAME_ICONS_KEY = "nintendo_game_icons"
        private const val LEGACY_JAVA_GAME_ICONS_KEY = "java_game_icons"
        private const val GAME_ICONS_OPTION_NINTENDO = "nintendo"
        private const val GAME_ICONS_OPTION_JAVA = "java"
        private const val GAME_ICONS_NONE = "__NONE__"
        private const val SESSION_THUMBS_DIR_NAME = "session_thumbs"
        private const val SESSION_THUMBS_ZIP_PREFIX = "session-thumbs/"

        private fun migrateLegacyGameIconPrefs(
            decoded: Map<String, Any>,
            editor: SharedPreferences.Editor,
        ): Map<String, Any> {
            val hasLegacy =
                decoded.containsKey(LEGACY_NINTENDO_GAME_ICONS_KEY) ||
                    decoded.containsKey(LEGACY_JAVA_GAME_ICONS_KEY)
            if (!hasLegacy) return decoded
            val updated = LinkedHashMap(decoded)
            val nintendo = updated.remove(LEGACY_NINTENDO_GAME_ICONS_KEY) as? Boolean ?: false
            val java = updated.remove(LEGACY_JAVA_GAME_ICONS_KEY) as? Boolean ?: false
            editor.remove(LEGACY_NINTENDO_GAME_ICONS_KEY)
            editor.remove(LEGACY_JAVA_GAME_ICONS_KEY)
            if (!updated.containsKey(GAME_ICONS_KEY)) {
                val migrated =
                    buildList {
                        if (nintendo) add(GAME_ICONS_OPTION_NINTENDO)
                        if (java) add(GAME_ICONS_OPTION_JAVA)
                    }
                updated[GAME_ICONS_KEY] = if (migrated.isEmpty()) GAME_ICONS_NONE else migrated.joinToString(",")
            }
            return updated
        }
        private val DOLPHIN_CACHE_DIRS = listOf(
            "User/Cache",
            "User/Dump",
            "User/Logs",
            "User/ScreenShots",
        )
        private val JAVA_SAVES_WORK_DIRS = listOf(
            JavaGameSaves.REPLACED_SAVES_FOLDER,
            JavaGameSaves.COPIED_SAVE_TEMP_FOLDER,
            JavaGameSaves.RESTORED_SAVES_TEMP_FOLDER,
        )
        private val GAME_ID_MIDFIX_PREFIXES = listOf(
            "profile_display_game_",
            "profile_gameplay_game_",
            "cv_game_",
            "pref_key_controller_type_game_",
        )
        private val GAME_ID_SUFFIX_PREFIXES = listOf(
            "overscan_crop_game_",
            "pref_overlay_game_",
            "pref_overlay_touch_game_",
            "pref_overlay_bezel_game_",
            "pref_overlay_effect_game_",
            "pref_key_game_patches_",
            "pref_key_game_auto_cht_hash_",
            JavaGameSaveOwners.PREF_KEY_PREFIX,
            JavaGameChoice.PREF_KEY_PREFIX,
        )

        private fun isDigitsOnlyId(raw: String): Boolean =
            raw.isNotEmpty() && raw.all { it in '0'..'9' }

        internal fun parseGameScopedPrefKey(key: String): Pair<Int, (Int) -> String>? {
            for (prefix in GAME_ID_MIDFIX_PREFIXES) {
                if (key.startsWith(prefix)) {
                    val rest = key.removePrefix(prefix)
                    val underscoreIdx = rest.indexOf('_')
                    if (underscoreIdx > 0) {
                        val idPart = rest.substring(0, underscoreIdx)
                        if (isDigitsOnlyId(idPart)) {
                            val id = idPart.toIntOrNull() ?: return null
                            val tail = rest.substring(underscoreIdx)
                            return id to { newId -> "$prefix$newId$tail" }
                        }
                    }
                    return null
                }
            }
            for (prefix in GAME_ID_SUFFIX_PREFIXES) {
                if (key.startsWith(prefix)) {
                    val idPart = key.removePrefix(prefix)
                    if (isDigitsOnlyId(idPart)) {
                        val id = idPart.toIntOrNull() ?: return null
                        return id to { newId -> "$prefix$newId" }
                    }
                    return null
                }
            }
            return null
        }

        internal fun remapGameScopedPrefKeys(
            decoded: Map<String, Any>,
            gameIdRemap: Map<Int, Int?>,
            hasTargetLibrary: Boolean,
        ): Map<String, Any> {
            if (gameIdRemap.isEmpty()) return decoded
            val result = LinkedHashMap<String, Any>(decoded.size)
            decoded.forEach { (key, value) ->
                val parsed = parseGameScopedPrefKey(key)
                if (parsed == null) {
                    result[key] = value
                } else {
                    val (oldId, rebuildKey) = parsed
                    if (oldId in gameIdRemap) {
                        val newId = gameIdRemap[oldId]
                        if (newId != null) {
                            result[rebuildKey(newId)] = value
                        } else if (!hasTargetLibrary) {
                            result[key] = value
                        }
                    } else {
                        result[key] = value
                    }
                }
            }
            return result
        }
        private val NEVER_BACKED_UP_PREF_KEYS = setOf(
            "cfg_x9k4m2_v1",
            "cfg_p7r3q8_ts",
            "custom_data_folder",
            com.swordfish.lemuroid.lib.updater.AppUpdateChecker.PREF_KEY_LAST_CHECK_MS,
            com.swordfish.lemuroid.lib.updater.AppUpdateChecker.PREF_KEY_ETAG,
            com.swordfish.lemuroid.lib.updater.AppUpdateChecker.PREF_KEY_CACHED_JSON,
            com.swordfish.lemuroid.lib.updater.AppUpdateChecker.PREF_KEY_SKIPPED_TAG,
        )

        internal fun encodePrefsMap(
            allPrefs: Map<String, Any?>,
            includeCredentials: Boolean,
        ): Pair<JsonObject, JsonObject> {
            val valuesMap = mutableMapOf<String, kotlinx.serialization.json.JsonElement>()
            val typesMap = mutableMapOf<String, kotlinx.serialization.json.JsonElement>()
            allPrefs.forEach { (key, value) ->
                if (value == null || isNeverBackedUpKey(key) || (!includeCredentials && isCredentialKey(key))) {
                    return@forEach
                }
                when (value) {
                    is Boolean -> {
                        valuesMap[key] = JsonPrimitive(value)
                        typesMap[key] = JsonPrimitive(TYPE_BOOLEAN)
                    }
                    is Int -> {
                        valuesMap[key] = JsonPrimitive(value)
                        typesMap[key] = JsonPrimitive(TYPE_INT)
                    }
                    is Long -> {
                        valuesMap[key] = JsonPrimitive(value)
                        typesMap[key] = JsonPrimitive(TYPE_LONG)
                    }
                    is Float -> {
                        valuesMap[key] = JsonPrimitive(value)
                        typesMap[key] = JsonPrimitive(TYPE_FLOAT)
                    }
                    is String -> {
                        valuesMap[key] = JsonPrimitive(value)
                        typesMap[key] = JsonPrimitive(TYPE_STRING)
                    }
                    is Set<*> -> {
                        valuesMap[key] = JsonArray(value.map { JsonPrimitive(it.toString()) })
                        typesMap[key] = JsonPrimitive(TYPE_STRING_SET)
                    }
                }
            }
            return JsonObject(valuesMap) to JsonObject(typesMap)
        }

        internal fun decodePrefsJsonObject(
            jsonObject: JsonObject,
            typesObject: JsonObject?,
        ): Map<String, Any> {
            val result = LinkedHashMap<String, Any>()
            jsonObject.forEach { (key, element) ->
                if (isNeverBackedUpKey(key)) return@forEach
                val declaredType = (typesObject?.get(key) as? JsonPrimitive)?.content
                val decoded: Any? =
                    when (declaredType) {
                        TYPE_BOOLEAN -> (element as? JsonPrimitive)?.booleanOrNull
                        TYPE_INT -> (element as? JsonPrimitive)?.intOrNull
                        TYPE_LONG -> (element as? JsonPrimitive)?.longOrNull
                        TYPE_FLOAT -> (element as? JsonPrimitive)?.floatOrNull
                        TYPE_STRING -> (element as? JsonPrimitive)?.content
                        TYPE_STRING_SET -> (element as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }?.toSet()
                        else -> decodeUntypedJsonElement(element)
                    }
                if (decoded != null) {
                    result[key] = decoded
                }
            }
            return result
        }

        private fun decodeUntypedJsonElement(element: kotlinx.serialization.json.JsonElement): Any? {
            return if (element is JsonPrimitive) {
                if (element.isString) {
                    element.content
                } else {
                    element.booleanOrNull
                        ?: element.intOrNull
                        ?: element.longOrNull
                        ?: element.floatOrNull
                        ?: element.content
                }
            } else if (element is JsonArray) {
                element.mapNotNull { (it as? JsonPrimitive)?.content }.toSet()
            } else {
                null
            }
        }

        private fun isNeverBackedUpKey(key: String): Boolean = key in NEVER_BACKED_UP_PREF_KEYS

        private fun isCredentialKey(key: String): Boolean {
            return key.contains("password", ignoreCase = true) ||
                key == "pref_retroachievements_token" ||
                key == "screenscraper_password" ||
                key == "screenscraper_devpassword"
        }
    }
}
