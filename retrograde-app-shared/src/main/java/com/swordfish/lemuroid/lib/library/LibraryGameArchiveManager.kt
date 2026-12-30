package com.swordfish.lemuroid.lib.library

import android.content.Context
import android.net.Uri
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameCollectionCrossRef
import com.swordfish.lemuroid.lib.library.db.entity.GameDetails
import com.swordfish.lemuroid.lib.saves.JavaGameSavePrograms
import com.swordfish.lemuroid.lib.saves.JavaGameSaves
import com.swordfish.lemuroid.lib.saves.Ps2MemoryCards
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.MediaUriRemapper
import com.swordfish.lemuroid.lib.storage.NomediaManager
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.util.Locale
import java.util.UUID


class LibraryGameArchiveManager(
    private val appContext: Context,
    private val db: RetrogradeDatabase,
    private val customCoverManager: CustomCoverManager,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val lock = Any()
    private val directoriesManager by lazy { DirectoriesManager(appContext) }
    private var cachedArchiveEntries: List<ArchivedGameEntry>? = null
    private var cachedArchiveExists: Boolean = false
    private var cachedArchiveLastModified: Long = -1L
    private var cachedArchiveLength: Long = -1L

    private fun archiveFile(): File = File(appContext.filesDir, ARCHIVE_FILE_NAME)

    data class GameDataSnapshot(
        val game: Game,
        val details: GameDetails?,
        val cheats: List<ArchivedCheat>,
        val collectionIds: List<Int>,
        val playSessionIds: List<Long> = emptyList(),
    ) {
        fun isWorthPreserving(): Boolean {
            return game.isFavorite ||
                game.totalPlayTimeMs > 0L ||
                game.lastPlayedAt != null ||
                !game.customName.isNullOrBlank() ||
                game.customCoverUri != null ||
                details != null ||
                cheats.isNotEmpty() ||
                collectionIds.isNotEmpty() ||
                playSessionIds.isNotEmpty()
        }
    }

    @Serializable
    data class ArchivedGameEntry(
        val archiveId: String,
        val systemId: String,
        val fileName: String,
        val title: String,
        val normalizedTitle: String,
        val normalizedFileBase: String,
        val identityName: String? = null,
        val developer: String? = null,
        val coverFrontUrl: String? = null,
        val lastPlayedAt: Long? = null,
        val totalPlayTimeMs: Long = 0L,
        val isFavorite: Boolean = false,
        val customName: String? = null,
        val hasCustomCover: Boolean = false,
        val details: ArchivedGameDetails? = null,
        val cheats: List<ArchivedCheat> = emptyList(),
        val collectionIds: List<Int> = emptyList(),
        val playSessionIds: List<Long> = emptyList(),
        val archivedAtMs: Long = System.currentTimeMillis(),
    )

    @Serializable
    data class ArchivedGameDetails(
        val synopsis: String? = null,
        val genres: String? = null,
        val publisher: String? = null,
        val releaseDate: String? = null,
        val players: String? = null,
        val rating: Float? = null,
        val ratingCount: Int? = null,
        val isTopStaff: Boolean = false,
        val bannerUrl: String? = null,
        val logoUrl: String? = null,
        val boxArtFrontUrl: String? = null,
        val boxArtBackUrl: String? = null,
        val screenshotUrlsJson: String? = null,
        val videoUrl: String? = null,
        val families: String? = null,
        val manualUrlsJson: String? = null,
        val crc32: String? = null,
        val scraperSource: String? = null,
        val lastScrapedAt: Long? = null,
    )

    @Serializable
    data class ArchivedCheat(
        val title: String,
        val description: String? = null,
        val systemId: String,
        val cheatType: String,
        val code: String,
        val enabled: Boolean = true,
        val isMasterCode: Boolean = false,
        val masterCodeIndex: Int? = null,
        val orderIndex: Int = 0,
    )

    suspend fun captureSnapshot(game: Game): GameDataSnapshot {
        val details = db.gameDetailsDao().getGameDetailsDirect(game.id)
        val rawCheats = db.cheatDao().getCheatsForGameSync(game.id)
        val idToIndex = rawCheats.mapIndexed { index, cheat -> cheat.id to index }.toMap()
        val cheats = rawCheats.map { cheat ->
            ArchivedCheat(
                title = cheat.title,
                description = cheat.description,
                systemId = cheat.systemId,
                cheatType = cheat.cheatType,
                code = cheat.code,
                enabled = cheat.enabled,
                isMasterCode = cheat.isMasterCode,
                masterCodeIndex = cheat.masterCodeId?.let { idToIndex[it] },
                orderIndex = cheat.orderIndex,
            )
        }
        val collectionIds = db.collectionDao().getCollectionIdsForGameSync(game.id)
        val playSessionIds = db.playSessionDao().selectIdsForGameSync(game.id)
        return GameDataSnapshot(
            game = game,
            details = details,
            cheats = cheats,
            collectionIds = collectionIds,
            playSessionIds = playSessionIds,
        )
    }

    suspend fun migrateSnapshotToGame(
        snapshot: GameDataSnapshot,
        targetGame: Game,
    ) {
        val oldGame = snapshot.game
        val sameFileName = identityName(oldGame).equals(identityName(targetGame), ignoreCase = true)
        val migratedCustomCoverUri = if (oldGame.customCoverUri != null) {
            customCoverManager.migrateCover(oldGame.id, targetGame.id) ?: targetGame.customCoverUri
        } else {
            targetGame.customCoverUri
        }

        val wasScraped = isScraped(snapshot.details?.lastScrapedAt, snapshot.details?.scraperSource)
        val updatedGame = targetGame.copy(
            title =
                JavaGameTitles.withSizeOf(
                    targetGame,
                    chooseRestoredTitle(targetGame.title, oldGame.title, wasScraped, sameFileName),
                ),
            developer = targetGame.developer ?: oldGame.developer,
            coverFrontUrl = chooseRestoredCoverUrl(targetGame.coverFrontUrl, oldGame.coverFrontUrl, wasScraped),
            lastPlayedAt = maxNullable(targetGame.lastPlayedAt, oldGame.lastPlayedAt),
            totalPlayTimeMs = targetGame.totalPlayTimeMs + oldGame.totalPlayTimeMs,
            isFavorite = targetGame.isFavorite || oldGame.isFavorite,
            customName = targetGame.customName ?: oldGame.customName,
            customCoverUri = migratedCustomCoverUri,
        )
        db.gameDao().update(updatedGame)

        val migratedDetails =
            snapshot.details?.let { rawDetails ->
                toArchivedDetails(
                    customCoverManager.migrateDetailMedia(oldGame.id, targetGame.id, rawDetails),
                )
            }

        restoreAssociatedEntities(
            targetGameId = targetGame.id,
            sameFileName = sameFileName,
            details = migratedDetails,
            cheats = snapshot.cheats,
            collectionIds = snapshot.collectionIds,
        )

        if (snapshot.playSessionIds.isNotEmpty()) {
            db.playSessionDao().reassignGameId(oldGame.id, targetGame.id, updatedGame.displayName())
        }

        if (!sameFileName) {
            migrateGameSaveFiles(oldGame.systemId, oldGame.fileName, targetGame)
        }

        Timber.i(
            "Migrated library data from '${oldGame.fileName}' (id=${oldGame.id}) " +
                "to '${targetGame.fileName}' (id=${targetGame.id})",
        )
    }

    fun hasSaveOrStateFiles(game: Game): Boolean {
        if (game.systemId == SystemID.PSVITA.dbname) return false
        val baseName = game.fileName.substringBeforeLast(".", game.fileName)
        val savesDir = directoriesManager.getSavesDirectory()
        if (game.systemId == SystemID.J2ME.dbname && JavaGameSaves.hasSaves(savesDir, game.fileName)) return true
        if (SAVE_EXTENSIONS.any { ext ->
                val f = File(savesDir, "$baseName.$ext")
                f.exists() && f.length() > 0L
            }
        ) {
            return true
        }
        val statesDir = directoriesManager.getStatesDirectory()
        val statePrefix = "${game.fileName}."
        return statesDir.listFiles()
            ?.any { coreDir ->
                coreDir.isDirectory &&
                    coreDir.listFiles()?.any {
                        it.isFile && !NomediaManager.isNomediaFile(it) && it.length() > 0L && it.name.startsWith(statePrefix)
                    } == true
            } == true
    }

    private fun migrateGameSaveFiles(
        oldSystemId: String,
        oldFileName: String,
        targetGame: Game,
    ) {
        if (oldSystemId == SystemID.PSVITA.dbname ||
            oldSystemId != targetGame.systemId ||
            oldFileName.equals(targetGame.fileName, ignoreCase = true)
        ) {
            return
        }

        val isJavaGame = oldSystemId == SystemID.J2ME.dbname
        if (isJavaGame && !JavaGameSavePrograms.isSameProgram(appContext, oldFileName, targetGame)) {
            Timber.i("Saves of $oldFileName not used for ${targetGame.fileName}: not known to be the same program")
            return
        }

        val oldBase = oldFileName.substringBeforeLast(".", oldFileName)
        val newBase = targetGame.fileName.substringBeforeLast(".", targetGame.fileName)
        val savesDir = directoriesManager.getSavesDirectory()
        for (ext in SAVE_EXTENSIONS) {
            copyIfMissing(File(savesDir, "$oldBase.$ext"), File(savesDir, "$newBase.$ext"))
        }

        val oldPrefix = "$oldFileName."
        val newPrefix = "${targetGame.fileName}."
        migratePrefixedCoreFiles(directoriesManager.getStatesDirectory(), oldPrefix, newPrefix)
        migratePrefixedCoreFiles(directoriesManager.getStatesPreviewDirectory(), oldPrefix, newPrefix)

        if (oldSystemId == SystemID.PS2.dbname) {
            runCatching {
                Ps2MemoryCards.copyCardForRenamedGame(
                    directoriesManager.getSystemDirectory(),
                    oldFileName,
                    targetGame.fileName,
                )
            }.onFailure {
                Timber.w(it, "Failed migrating PS2 memory card $oldFileName -> ${targetGame.fileName}")
            }
        }

        if (isJavaGame) {
            runCatching {
                JavaGameSaves.copyForRenamedGame(savesDir, oldFileName, targetGame.fileName)
                JavaGameSavePrograms.remember(appContext, targetGame)
            }.onFailure {
                Timber.w(it, "Failed migrating Java save $oldFileName -> ${targetGame.fileName}")
            }
        }
    }

    private fun migratePrefixedCoreFiles(
        rootDir: File,
        oldPrefix: String,
        newPrefix: String,
    ) {
        val coreDirs = rootDir.listFiles() ?: return
        for (coreDir in coreDirs) {
            if (!coreDir.isDirectory) continue
            val files = coreDir.listFiles() ?: continue
            for (src in files) {
                if (!src.isFile || !src.name.startsWith(oldPrefix)) continue
                val suffix = src.name.removePrefix(oldPrefix)
                val stateSuffix = suffix.replaceFirst(JAVA_GAME_NUMBER_REGEX, "")
                if (stateSuffix == "state" ||
                    stateSuffix == "state.metadata" ||
                    STATE_SLOT_SUFFIX_REGEX.matches(stateSuffix) ||
                    PREVIEW_SLOT_SUFFIX_REGEX.matches(stateSuffix)
                ) {
                    copyIfMissing(src, File(coreDir, "$newPrefix$suffix"))
                }
            }
        }
    }

    private fun copyIfMissing(
        src: File,
        dst: File,
    ) {
        if (!src.exists() || src.length() <= 0L) return
        if (dst.exists() && dst.length() > 0L) return
        runCatching {
            src.copyTo(dst, overwrite = true)
            val mtime = src.lastModified()
            if (mtime > 0L) {
                dst.setLastModified(mtime)
            }
        }.onFailure {
            Timber.w(it, "Failed migrating file ${src.name} -> ${dst.name}")
        }
    }

    fun archiveSnapshots(snapshots: List<GameDataSnapshot>) {
        val worthArchiving = snapshots.filter { it.isWorthPreserving() || hasSaveOrStateFiles(it.game) }
        if (worthArchiving.isEmpty()) return

        synchronized(lock) {
            val current = readArchiveLocked().toMutableList()
            val now = System.currentTimeMillis()

            for (snapshot in worthArchiving) {
                val g = snapshot.game
                val gameIdentity = identityName(g)
                val replaced = current.filter {
                    it.systemId == g.systemId && entryIdentityName(it).equals(gameIdentity, ignoreCase = true)
                }
                replaced.forEach { customCoverManager.deleteArchivedCoversForKey(it.archiveId) }
                current.removeAll(replaced)

                val archiveId = UUID.randomUUID().toString()
                val coverArchived = if (g.customCoverUri != null) {
                    customCoverManager.archiveCover(g.id, archiveId)
                } else {
                    false
                }
                val archivedDetails =
                    snapshot.details?.let { rawDetails ->
                        toArchivedDetails(customCoverManager.archiveDetailMedia(archiveId, rawDetails))
                    }

                current.add(
                    ArchivedGameEntry(
                        archiveId = archiveId,
                        systemId = g.systemId,
                        fileName = g.fileName,
                        title = g.title,
                        normalizedTitle = normalizeComparableKey(g.title),
                        normalizedFileBase = normalizeComparableKey(identityBase(g)),
                        identityName = gameIdentity.takeIf { it != g.fileName },
                        developer = g.developer,
                        coverFrontUrl = g.coverFrontUrl,
                        lastPlayedAt = g.lastPlayedAt,
                        totalPlayTimeMs = g.totalPlayTimeMs,
                        isFavorite = g.isFavorite,
                        customName = g.customName,
                        hasCustomCover = coverArchived,
                        details = archivedDetails,
                        cheats = snapshot.cheats,
                        collectionIds = snapshot.collectionIds,
                        playSessionIds = snapshot.playSessionIds,
                        archivedAtMs = now,
                    ),
                )
            }

            if (current.size > MAX_ARCHIVE_ENTRIES) {
                val sorted = current.sortedByDescending { it.archivedAtMs }
                sorted.drop(MAX_ARCHIVE_ENTRIES).forEach {
                    customCoverManager.deleteArchivedCoversForKey(it.archiveId)
                }
                writeArchiveLocked(sorted.take(MAX_ARCHIVE_ENTRIES))
            } else {
                writeArchiveLocked(current)
            }
        }
    }

    suspend fun restoreFromArchiveIfMatched(game: Game): Boolean {
        val matched = synchronized(lock) {
            val entries = readArchiveLocked()
            if (entries.isEmpty()) return@synchronized null

            val found = findArchivedMatch(game, entries) ?: return@synchronized null
            val remaining = entries.filterNot { it.archiveId == found.archiveId }
            writeArchiveLocked(remaining)
            found
        } ?: return false

        val sameFileName = entryIdentityName(matched).equals(identityName(game), ignoreCase = true)
        val restoredCoverUri = if (matched.hasCustomCover) {
            customCoverManager.restoreArchivedCover(matched.archiveId, game.id) ?: game.customCoverUri
        } else {
            game.customCoverUri
        }

        val wasScraped = isScraped(matched.details?.lastScrapedAt, matched.details?.scraperSource)
        val updatedGame = game.copy(
            title =
                JavaGameTitles.withSizeOf(
                    game,
                    chooseRestoredTitle(game.title, matched.title, wasScraped, sameFileName),
                ),
            developer = game.developer ?: matched.developer,
            coverFrontUrl = chooseRestoredCoverUrl(game.coverFrontUrl, matched.coverFrontUrl, wasScraped),
            lastPlayedAt = maxNullable(game.lastPlayedAt, matched.lastPlayedAt),
            totalPlayTimeMs = game.totalPlayTimeMs + matched.totalPlayTimeMs,
            isFavorite = game.isFavorite || matched.isFavorite,
            customName = game.customName ?: matched.customName,
            customCoverUri = restoredCoverUri,
        )
        db.gameDao().update(updatedGame)

        restoreAssociatedEntities(
            targetGameId = game.id,
            sameFileName = sameFileName,
            details = matched.details,
            cheats = matched.cheats,
            collectionIds = matched.collectionIds,
            archiveKey = matched.archiveId,
        )

        if (matched.playSessionIds.isNotEmpty()) {
            matched.playSessionIds.chunked(500).forEach { chunk ->
                db.playSessionDao().relinkOrphanedSessions(chunk, game.id, updatedGame.displayName())
            }
        }

        if (!sameFileName) {
            migrateGameSaveFiles(matched.systemId, matched.fileName, game)
        }

        Timber.i(
            "Restored archived library data from '${matched.fileName}' " +
                "to newly indexed '${game.fileName}' (id=${game.id})",
        )
        return true
    }

    private suspend fun restoreAssociatedEntities(
        targetGameId: Int,
        sameFileName: Boolean,
        details: ArchivedGameDetails?,
        cheats: List<ArchivedCheat>,
        collectionIds: List<Int>,
        archiveKey: String? = null,
    ) {
        if (details != null && db.gameDetailsDao().getGameDetailsDirect(targetGameId) == null) {
            val baseDetails =
                GameDetails(
                    gameId = targetGameId,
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
                    crc32 = if (sameFileName) details.crc32 else null,
                    scraperSource = details.scraperSource,
                    lastScrapedAt = details.lastScrapedAt,
                )
            val restoredDetails =
                if (archiveKey != null) {
                    customCoverManager.restoreArchivedDetailMedia(archiveKey, targetGameId, baseDetails)
                } else {
                    baseDetails
                }
            db.gameDetailsDao().insertOrUpdate(restoredDetails)
        }

        if (cheats.isNotEmpty() && db.cheatDao().getCheatsForGameSync(targetGameId).isEmpty()) {
            val baseEntities = cheats.map { c ->
                Cheat(
                    gameId = targetGameId,
                    title = c.title,
                    description = c.description,
                    systemId = c.systemId,
                    cheatType = c.cheatType,
                    code = c.code,
                    enabled = c.enabled,
                    isMasterCode = c.isMasterCode,
                    masterCodeId = null,
                    orderIndex = c.orderIndex,
                )
            }
            val insertedIds = db.cheatDao().insertCheats(baseEntities)
            cheats.forEachIndexed { index, archivedCheat ->
                val masterIdx = archivedCheat.masterCodeIndex
                if (masterIdx != null && masterIdx in insertedIds.indices && index in insertedIds.indices) {
                    db.cheatDao().updateCheat(
                        baseEntities[index].copy(
                            id = insertedIds[index],
                            masterCodeId = insertedIds[masterIdx],
                        ),
                    )
                }
            }
        }

        if (collectionIds.isNotEmpty()) {
            val validCollectionIds = db.collectionDao().getAllCollectionIdsSync().toHashSet()
            collectionIds.filter { it in validCollectionIds }.forEach { collectionId ->
                db.collectionDao().addGameToCollection(
                    GameCollectionCrossRef(collectionId = collectionId, gameId = targetGameId),
                )
            }
        }
    }

    fun findReplacement(
        deletedGame: Game,
        candidates: List<Game>,
    ): Game? {
        val screenSize = JavaGameTitles.sizeOf(deletedGame.title)
        if (deletedGame.systemId != SystemID.J2ME.dbname || screenSize == null) {
            return findReplacementCandidate(deletedGame, candidates)
        }
        val remaining = candidates.toMutableList()
        var sameFileName: Game? = null
        while (true) {
            val candidate = findReplacementCandidate(deletedGame, remaining) ?: return sameFileName
            val candidateSize = detectJavaScreenSize(candidate)
            if (candidateSize == null || candidateSize == screenSize) return candidate
            if (sameFileName == null && candidate.fileName.equals(deletedGame.fileName, ignoreCase = true)) {
                sameFileName = candidate
            }
            remaining.remove(candidate)
        }
    }

    private fun findArchivedMatch(
        game: Game,
        entries: List<ArchivedGameEntry>,
    ): ArchivedGameEntry? {
        if (game.systemId != SystemID.J2ME.dbname) return findBestArchivedMatch(game, entries)
        val screenSize by lazy { detectJavaScreenSize(game) }
        val remaining = entries.toMutableList()
        while (true) {
            val entry = findBestArchivedMatch(game, remaining) ?: return null
            val entrySize = JavaGameTitles.sizeOf(entry.title)
            if (entrySize == null ||
                entry.fileName.equals(game.fileName, ignoreCase = true) ||
                screenSize == null ||
                screenSize == entrySize
            ) {
                return entry
            }
            remaining.remove(entry)
        }
    }

    private fun detectJavaScreenSize(game: Game): String? =
        DocumentFileParser.detectJavaScreenSize(appContext, Uri.parse(game.fileUri), game.fileName)

    private fun findBestArchivedMatch(
        game: Game,
        entries: List<ArchivedGameEntry>,
    ): ArchivedGameEntry? {
        val sameSystem = entries.filter { it.systemId == game.systemId }
        if (sameSystem.isEmpty()) return null

        val gameIdentity = identityName(game)
        sameSystem.firstOrNull { entryIdentityName(it).equals(gameIdentity, ignoreCase = true) }
            ?.let { return it }

        val keys = candidateKeysForGame(game)
        if (keys.isEmpty()) return null

        sameSystem
            .filter { entry ->
                entry.normalizedTitle in keys || entry.normalizedFileBase in keys
            }
            .maxByOrNull { it.archivedAtMs }
            ?.let { return it }

        if (game.fileName.endsWith(".m3u", ignoreCase = true)) {
            return sameSystem
                .filter { entry ->
                    stripDiscOneSuffix(entry.normalizedTitle) in keys ||
                        stripDiscOneSuffix(entry.normalizedFileBase) in keys
                }
                .maxByOrNull { it.archivedAtMs }
        }

        return null
    }

    private fun isScraped(
        lastScrapedAt: Long?,
        scraperSource: String?,
    ): Boolean {
        return lastScrapedAt != null && lastScrapedAt > 0L && scraperSource != "None" && scraperSource != "Custom"
    }

    private fun chooseRestoredTitle(
        currentTitle: String,
        previousTitle: String,
        wasScraped: Boolean,
        sameFileName: Boolean,
    ): String {
        if ((sameFileName || wasScraped) && previousTitle.isNotBlank()) return previousTitle
        return currentTitle
    }

    private fun chooseRestoredCoverUrl(
        currentCoverUrl: String?,
        previousCoverUrl: String?,
        wasScraped: Boolean,
    ): String? {
        if (wasScraped && !previousCoverUrl.isNullOrBlank()) return previousCoverUrl
        return currentCoverUrl ?: previousCoverUrl
    }

    private fun toArchivedDetails(details: GameDetails) =
        ArchivedGameDetails(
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
        )

    fun remapArchivedMediaUris(
        oldMediaDir: File,
        newMediaDir: File,
        oldCustomCoversDir: File? = null,
        newCustomCoversDir: File? = null,
    ) {
        synchronized(lock) {
            val entries = readArchiveLocked()
            if (entries.isEmpty()) return
            val mediaMapper = MediaUriRemapper.PrefixMapper(oldMediaDir, newMediaDir)
            val customMapper =
                if (oldCustomCoversDir != null && newCustomCoversDir != null) {
                    MediaUriRemapper.PrefixMapper(oldCustomCoversDir, newCustomCoversDir)
                } else {
                    null
                }
            val mapUrl: (String?) -> String? = { value ->
                customMapper?.remapIfMatched(value) ?: mediaMapper.remap(value)
            }
            var changed = false
            val updated =
                entries.map { entry ->
                    val mappedCover = mapUrl(entry.coverFrontUrl)
                    val mappedDetails =
                        entry.details?.let { details ->
                            val banner = mapUrl(details.bannerUrl)
                            val logo = mapUrl(details.logoUrl)
                            val boxFront = mapUrl(details.boxArtFrontUrl)
                            val boxBack = mapUrl(details.boxArtBackUrl)
                            val shots =
                                MediaUriRemapper.remapScreenshotsJson(details.screenshotUrlsJson) {
                                    mapUrl(it)
                                }
                            val video = mapUrl(details.videoUrl)
                            if (
                                banner == details.bannerUrl &&
                                logo == details.logoUrl &&
                                boxFront == details.boxArtFrontUrl &&
                                boxBack == details.boxArtBackUrl &&
                                shots == details.screenshotUrlsJson &&
                                video == details.videoUrl
                            ) {
                                details
                            } else {
                                details.copy(
                                    bannerUrl = banner,
                                    logoUrl = logo,
                                    boxArtFrontUrl = boxFront,
                                    boxArtBackUrl = boxBack,
                                    screenshotUrlsJson = shots,
                                    videoUrl = video,
                                )
                            }
                        }
                    if (mappedCover == entry.coverFrontUrl && mappedDetails == entry.details) {
                        entry
                    } else {
                        changed = true
                        entry.copy(coverFrontUrl = mappedCover, details = mappedDetails)
                    }
                }
            if (changed) {
                writeArchiveLocked(updated)
            }
        }
    }

    private fun readArchiveLocked(): List<ArchivedGameEntry> {
        val file = archiveFile()
        val exists = file.exists()
        val lastModified = if (exists) file.lastModified() else -1L
        val length = if (exists) file.length() else -1L
        val cached = cachedArchiveEntries
        if (cached != null &&
            cachedArchiveExists == exists &&
            cachedArchiveLastModified == lastModified &&
            cachedArchiveLength == length
        ) {
            return cached
        }
        val loaded =
            if (!exists) {
                emptyList()
            } else {
                runCatching {
                    json.decodeFromString<List<ArchivedGameEntry>>(file.readText())
                }.onFailure {
                    Timber.e(it, "Failed to read deleted games archive")
                }.getOrDefault(emptyList())
            }
        cachedArchiveEntries = loaded
        cachedArchiveExists = exists
        cachedArchiveLastModified = lastModified
        cachedArchiveLength = length
        return loaded
    }

    private fun writeArchiveLocked(entries: List<ArchivedGameEntry>) {
        val file = archiveFile()
        runCatching {
            if (entries.isEmpty()) {
                if (file.exists()) file.delete()
            } else {
                file.writeText(json.encodeToString(entries))
            }
            val exists = file.exists()
            cachedArchiveEntries = entries.toList()
            cachedArchiveExists = exists
            cachedArchiveLastModified = if (exists) file.lastModified() else -1L
            cachedArchiveLength = if (exists) file.length() else -1L
        }.onFailure {
            cachedArchiveEntries = null
            Timber.e(it, "Failed to write deleted games archive")
        }
    }

    private fun maxNullable(a: Long?, b: Long?): Long? =
        when {
            a == null -> b
            b == null -> a
            else -> maxOf(a, b)
        }

    companion object {
        private const val ARCHIVE_FILE_NAME = "deleted_games_archive.json"
        private const val VITA_FOLDER_FILE_NAME = "eboot.bin"
        private const val MAX_ARCHIVE_ENTRIES = 1000
        private val SAVE_EXTENSIONS = listOf("srm", "rtc", "dsv", "sav")
        private val JAVA_GAME_NUMBER_REGEX = Regex("^game\\d+\\.")
        private val STATE_SLOT_SUFFIX_REGEX = Regex("^slot\\d+(?:\\.metadata)?$")
        private val PREVIEW_SLOT_SUFFIX_REGEX = Regex("^slot\\d+\\.jpg$")
        private val DISC_ONE_KEY_SUFFIX_REGEX = Regex("\\s+disc\\s+(?:1|a|i)$")

        private val DISC_TOKEN_REGEX = Regex("\\((?:disc|disk)\\s*([a-z0-9]+)\\)", RegexOption.IGNORE_CASE)
        private val TAGS_REGEX = Regex("\\([^)]*\\)|\\[[^\\]]*]")
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

        fun findReplacementCandidate(
            deletedGame: Game,
            candidates: List<Game>,
        ): Game? {
            val sameSystem = candidates.filter { it.systemId == deletedGame.systemId }
            if (sameSystem.isEmpty()) return null

            val deletedIdentity = identityName(deletedGame)
            sameSystem.firstOrNull { identityName(it).equals(deletedIdentity, ignoreCase = true) }
                ?.let { return it }

            val deletedKeys = candidateKeysForGame(deletedGame)
            if (deletedKeys.isEmpty()) return null

            sameSystem.firstOrNull { candidate ->
                candidateKeysForGame(candidate).any { it in deletedKeys }
            }?.let { return it }

            val discOneBaseKeys =
                deletedKeys
                    .mapNotNull(::stripDiscOneSuffix)
                    .toSet()
            if (discOneBaseKeys.isEmpty()) return null

            return sameSystem.firstOrNull { candidate ->
                candidate.fileName.endsWith(".m3u", ignoreCase = true) &&
                    candidateKeysForGame(candidate).any { it in discOneBaseKeys }
            }
        }

        private fun stripDiscOneSuffix(key: String): String? {
            val stripped = DISC_ONE_KEY_SUFFIX_REGEX.replace(key, "").trim()
            return stripped.takeIf { it != key && it.isNotEmpty() }
        }

        fun candidateKeysForGame(game: Game): Set<String> {
            val keys = mutableSetOf<String>()
            val titleKey = normalizeComparableKey(game.title)
            if (titleKey.isNotEmpty()) keys.add(titleKey)
            val fileKey = normalizeComparableKey(identityBase(game))
            if (fileKey.isNotEmpty()) keys.add(fileKey)
            return keys
        }

        private fun isVitaFolderGame(game: Game): Boolean =
            game.systemId == SystemID.PSVITA.dbname && game.fileName.equals(VITA_FOLDER_FILE_NAME, ignoreCase = true)

        fun identityName(game: Game): String {
            if (!isVitaFolderGame(game)) return game.fileName
            val folder = Uri.decode(game.fileUri)
                .split('/', ':')
                .filter { it.isNotEmpty() }
                .dropLast(1)
                .lastOrNull()
            return folder ?: game.fileName
        }

        fun identityBase(game: Game): String {
            val identity = identityName(game)
            return if (identity != game.fileName) identity else game.fileName.substringBeforeLast('.')
        }

        private fun entryIdentityName(entry: ArchivedGameEntry): String = entry.identityName ?: entry.fileName

        fun normalizeComparableKey(raw: String): String {
            if (raw.isBlank()) return ""
            val discSuffix = DISC_TOKEN_REGEX.find(raw)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
            val stripped = TAGS_REGEX.replace(raw, " ")
            val normalized = NON_ALNUM_REGEX.replace(stripped.lowercase(Locale.ROOT), " ").trim()
            return if (discSuffix != null && normalized.isNotEmpty()) {
                "$normalized disc $discSuffix"
            } else {
                normalized
            }
        }
    }
}
