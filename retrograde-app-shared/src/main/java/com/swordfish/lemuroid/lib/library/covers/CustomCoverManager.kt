package com.swordfish.lemuroid.lib.library.covers

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameDetails
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.MediaUriRemapper
import com.swordfish.lemuroid.lib.storage.NomediaManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Manages custom cover artwork files stored in the app's private external storage.
 *
 * Images are copied into [getCoversDirectory] with a deterministic filename based on the
 * game's database id so that:
 *   - The URI never expires (it's a local file we own).
 *   - Cleanup is trivial: delete the file when the game or the custom artwork is removed.
 */
class CustomCoverManager(private val appContext: Context) {

    /** Returns (and creates if necessary) the directory for custom covers. */
    fun getCoversDirectory(): File = DirectoriesManager(appContext).getCustomCoversDirectory()

    /**
     * Resolves a file extension from the source URI's MIME type.
     * Falls back to "png" if the type can't be determined.
     */
    private fun extensionForUri(sourceUri: Uri): String {
        val mimeType = appContext.contentResolver.getType(sourceUri)
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        return ext ?: "png"
    }

    /** Build the cover file path for a given game id and extension. */
    private fun coverFileForGame(gameId: Int, extension: String): File =
        File(getCoversDirectory(), "cover_$gameId.$extension")

    /**
     * Copies the image at [sourceUri] into private storage and returns the local
     * file:// URI string that should be persisted in [Game.customCoverUri].
     *
     * Any previously stored cover for this game is deleted first so that
     * switching from e.g. a .jpg to a .webp doesn't leave an orphan.
     */
    suspend fun importCover(gameId: Int, sourceUri: Uri): String =
        withContext(Dispatchers.IO) {
            val ext = extensionForUri(sourceUri)
            val destFile = coverFileForGame(gameId, ext)
            writeUriToDestAtomically(sourceUri, destFile) {
                deleteFrontCoversForGameId(gameId)
            }
            Uri.fromFile(destFile).toString()
        }

    fun deleteFrontCover(gameId: Int) {
        deleteFrontCoversForGameId(gameId)
    }

    fun deleteDetailMediaForGame(gameId: Int) {
        val detailRegex = Regex("^custom_[^_]+_${gameId}_.*")
        getCoversDirectory().listFiles()
            ?.filter { detailRegex.matches(it.name) }
            ?.forEach { it.delete() }
    }

    /** Deletes the locally-stored cover for [gameId], regardless of extension. */
    fun deleteCover(gameId: Int) {
        deleteCoversForGameId(gameId)
    }

    /** Batch-deletes covers for a list of games. Called during library cleanup. */
    fun deleteCoversForGames(games: List<Game>) {
        if (games.isEmpty()) return
        val ids = games.map { it.id.toString() }.toHashSet()
        getCoversDirectory().listFiles()?.forEach { file ->
            val matchedId =
                when {
                    file.name.startsWith("cover_") ->
                        file.name.removePrefix("cover_").substringBefore('.', "")
                    file.name.startsWith("custom_") ->
                        extractCustomDetailGameId(file.name)
                    else -> null
                }
            if (matchedId != null && matchedId in ids) {
                file.delete()
            }
        }
    }

    fun getArchivedCoversDirectory(): File =
        File(appContext.filesDir, "archived-covers").apply {
            NomediaManager.ensureNomediaInDirectory(this)
        }

    fun migrateCover(oldGameId: Int, newGameId: Int): String? {
        if (oldGameId == newGameId) {
            return findCoverFileForGameId(oldGameId)?.let { Uri.fromFile(it).toString() }
        }
        val sourceFile = findCoverFileForGameId(oldGameId) ?: return null
        return copyCoverToGame(sourceFile, newGameId)
    }

    fun archiveCover(gameId: Int, archiveKey: String): Boolean {
        val sourceFile = findCoverFileForGameId(gameId) ?: return false
        deleteArchivedCoversForKey(archiveKey)
        val ext = sourceFile.extension.ifBlank { "png" }
        val destFile = File(getArchivedCoversDirectory(), "archive_${archiveKey}.$ext")
        return runCatching {
            sourceFile.copyTo(destFile, overwrite = true)
            true
        }.onFailure {
            Timber.e(it, "Failed to archive custom cover for game $gameId")
        }.getOrDefault(false)
    }

    fun restoreArchivedCover(archiveKey: String, newGameId: Int): String? {
        val prefix = "archive_${archiveKey}."
        val sourceFile = getArchivedCoversDirectory().listFiles()
            ?.firstOrNull { it.name.startsWith(prefix) }
            ?: return null
        return copyCoverToGame(sourceFile, newGameId)?.also {
            sourceFile.delete()
        }
    }

    fun importCoverFile(gameId: Int, sourceFile: File): String? {
        if (!sourceFile.exists() || !sourceFile.isFile) return null
        return copyCoverToGame(sourceFile, gameId)
    }

    fun migrateDetailMedia(
        oldGameId: Int,
        newGameId: Int,
        details: GameDetails,
    ): GameDetails {
        if (oldGameId == newGameId) return details
        fun remapSlot(uriString: String?, slotHint: String?): String? {
            val sourceFile = resolveOwnedCustomFile(uriString) ?: return uriString
            if (sourceFile.name.startsWith("cover_")) {
                return findCoverFileForGameId(newGameId)?.let { Uri.fromFile(it).toString() }
                    ?: copyCoverToGame(sourceFile, newGameId)
            }
            return importRestoredCustomDetailFile(newGameId, sourceFile, slotHint) ?: uriString
        }
        val mappedShots =
            MediaUriRemapper.remapScreenshotsJson(details.screenshotUrlsJson) { uri ->
                remapSlot(uri, SLOT_SCREENSHOT)
            }
        return details.copy(
            bannerUrl = remapSlot(details.bannerUrl, SLOT_BANNER),
            logoUrl = remapSlot(details.logoUrl, SLOT_LOGO),
            boxArtFrontUrl = remapSlot(details.boxArtFrontUrl, null),
            boxArtBackUrl = remapSlot(details.boxArtBackUrl, SLOT_BACK),
            screenshotUrlsJson = mappedShots,
        )
    }

    fun archiveDetailMedia(
        archiveKey: String,
        details: GameDetails,
    ): GameDetails {
        val archivedDir = getArchivedCoversDirectory()
        var shotIdx = 0
        fun archiveSlot(uriString: String?, slotHint: String): String? {
            val sourceFile = resolveOwnedCustomFile(uriString) ?: return uriString
            if (sourceFile.name.startsWith("cover_")) return uriString
            val slot = extractCustomDetailSlot(sourceFile.name) ?: slotHint
            val ext = sourceFile.extension.ifBlank { "png" }
            val unique = if (slot == SLOT_SCREENSHOT) "${shotIdx++}" else slot
            val destFile = File(archivedDir, "archive_detail_${archiveKey}_${slot}_${unique}.$ext")
            return runCatching {
                sourceFile.copyTo(destFile, overwrite = true)
                Uri.fromFile(destFile).toString()
            }.getOrNull() ?: uriString
        }
        val archivedShots =
            MediaUriRemapper.remapScreenshotsJson(details.screenshotUrlsJson) { uri ->
                archiveSlot(uri, SLOT_SCREENSHOT)
            }
        return details.copy(
            bannerUrl = archiveSlot(details.bannerUrl, SLOT_BANNER),
            logoUrl = archiveSlot(details.logoUrl, SLOT_LOGO),
            boxArtBackUrl = archiveSlot(details.boxArtBackUrl, SLOT_BACK),
            screenshotUrlsJson = archivedShots,
        )
    }

    fun restoreArchivedDetailMedia(
        archiveKey: String,
        newGameId: Int,
        details: GameDetails,
    ): GameDetails {
        val archivedDir = getArchivedCoversDirectory()
        val detailPrefix = "archive_detail_${archiveKey}_"
        fun restoreSlot(uriString: String?, slotHint: String?): String? {
            if (uriString.isNullOrBlank()) return uriString
            val path =
                when {
                    uriString.startsWith("/") -> uriString
                    uriString.startsWith("file:", ignoreCase = true) ->
                        runCatching { Uri.parse(uriString).path }.getOrNull()
                    else -> null
                } ?: return uriString
            val file = File(path)
            if (file.name.startsWith("cover_") && path.replace('\\', '/').contains("/${DirectoriesManager.DIR_CUSTOM_COVERS}/")) {
                return findCoverFileForGameId(newGameId)?.let { Uri.fromFile(it).toString() } ?: uriString
            }
            if (!file.exists() || !file.isFile) return uriString
            if (file.parentFile?.absolutePath != archivedDir.absolutePath) return uriString
            if (file.name.startsWith("archive_${archiveKey}.")) {
                return findCoverFileForGameId(newGameId)?.let { Uri.fromFile(it).toString() }
            }
            if (!file.name.startsWith(detailPrefix)) return uriString
            return importRestoredCustomDetailFile(newGameId, file, slotHint)?.also {
                file.delete()
            } ?: uriString
        }
        val restoredShots =
            MediaUriRemapper.remapScreenshotsJson(details.screenshotUrlsJson) { uri ->
                restoreSlot(uri, SLOT_SCREENSHOT)
            }
        return details.copy(
            bannerUrl = restoreSlot(details.bannerUrl, SLOT_BANNER),
            logoUrl = restoreSlot(details.logoUrl, SLOT_LOGO),
            boxArtFrontUrl = restoreSlot(details.boxArtFrontUrl, null),
            boxArtBackUrl = restoreSlot(details.boxArtBackUrl, SLOT_BACK),
            screenshotUrlsJson = restoredShots,
        )
    }

    fun deleteArchivedCoversForKey(archiveKey: String) {
        val coverPrefix = "archive_${archiveKey}."
        val detailPrefix = "archive_detail_${archiveKey}_"
        getArchivedCoversDirectory().listFiles()
            ?.filter { it.name.startsWith(coverPrefix) || it.name.startsWith(detailPrefix) }
            ?.forEach { it.delete() }
    }

    fun findCoverFileForGameId(gameId: Int): File? {
        val prefix = "cover_${gameId}."
        return getCoversDirectory().listFiles()
            ?.firstOrNull { it.name.startsWith(prefix) }
    }

    suspend fun importDetailMedia(
        gameId: Int,
        slot: String,
        sourceUri: Uri,
    ): String =
        withContext(Dispatchers.IO) {
            val ext = extensionForUri(sourceUri)
            val token = UUID.randomUUID().toString().take(8)
            val destFile = File(getCoversDirectory(), "custom_${slot}_${gameId}_${token}.$ext")
            writeUriToDestAtomically(sourceUri, destFile) {
                if (slot != SLOT_SCREENSHOT) {
                    deleteDetailSlotFiles(gameId, slot)
                }
            }
            Uri.fromFile(destFile).toString()
        }

    fun resolveOwnedCustomFile(uriString: String?): File? {
        if (uriString.isNullOrBlank()) return null
        val path =
            when {
                uriString.startsWith("/") -> uriString
                uriString.startsWith("file:", ignoreCase = true) ->
                    runCatching { Uri.parse(uriString).path }.getOrNull()
                else -> null
            } ?: return null
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        val coversDir = getCoversDirectory()
        val coversCanonical = runCatching { coversDir.canonicalPath }.getOrNull() ?: coversDir.absolutePath
        val fileCanonical = runCatching { file.canonicalPath }.getOrNull() ?: file.absolutePath
        return if (fileCanonical.startsWith("$coversCanonical${File.separator}") ||
            file.parentFile?.absolutePath == coversDir.absolutePath
        ) {
            file
        } else {
            null
        }
    }

    fun deleteOwnedCustomFile(uriString: String?): Boolean {
        val file = resolveOwnedCustomFile(uriString) ?: return false
        return runCatching { file.delete() }.getOrDefault(false)
    }

    fun importRestoredCustomDetailFile(
        targetGameId: Int,
        stagedFile: File,
        slotHint: String? = null,
    ): String? {
        if (!stagedFile.exists() || !stagedFile.isFile) return null
        val parsedSlot = slotHint ?: extractCustomDetailSlot(stagedFile.name) ?: "asset"
        if (parsedSlot != SLOT_SCREENSHOT) {
            deleteDetailSlotFiles(targetGameId, parsedSlot)
        }
        val ext = stagedFile.extension.ifBlank { "png" }
        val token = UUID.randomUUID().toString().take(8)
        val destFile = File(getCoversDirectory(), "custom_${parsedSlot}_${targetGameId}_${token}.$ext")
        return runCatching {
            stagedFile.copyTo(destFile, overwrite = true)
            Uri.fromFile(destFile).toString()
        }.onFailure {
            Timber.e(it, "Failed to restore custom detail media ${stagedFile.name} for game $targetGameId")
        }.getOrNull()
    }

    private fun extractCustomDetailSlot(fileName: String): String? {
        if (!fileName.startsWith("custom_")) return null
        val rest = fileName.removePrefix("custom_")
        val slot = rest.substringBefore('_', "")
        return slot.takeIf { it.isNotBlank() }
    }

    private fun deleteDetailSlotFiles(
        gameId: Int,
        slot: String,
    ) {
        val prefix = "custom_${slot}_${gameId}_"
        getCoversDirectory().listFiles()
            ?.filter { it.name.startsWith(prefix) }
            ?.forEach { file -> file.delete() }
    }

    private fun extractCustomDetailGameId(fileName: String): String? {
        if (!fileName.startsWith("custom_")) return null
        val rest = fileName.removePrefix("custom_")
        val afterSlot = rest.substringAfter('_', "")
        val gameId = afterSlot.substringBefore('_', "")
        return gameId.takeIf { it.isNotEmpty() && it.all { ch -> ch in '0'..'9' } }
    }

    private fun writeUriToDestAtomically(
        sourceUri: Uri,
        destFile: File,
        cleanupBeforeReplace: () -> Unit,
    ) {
        val parent = destFile.parentFile ?: getCoversDirectory()
        val tmpFile = File(parent, ".tmp_${UUID.randomUUID().toString().take(8)}")
        try {
            var copiedBytes = 0L
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    copiedBytes = input.copyTo(output)
                }
            } ?: throw IllegalStateException("Cannot open input stream for $sourceUri")
            if (copiedBytes <= 0L) {
                throw IllegalStateException("Empty image stream for $sourceUri")
            }
            cleanupBeforeReplace()
            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
            }
        } finally {
            if (tmpFile.exists()) tmpFile.delete()
        }
    }

    private fun copyCoverToGame(sourceFile: File, targetGameId: Int): String? {
        val ext = sourceFile.extension.ifBlank { "png" }
        val destFile = coverFileForGame(targetGameId, ext)
        if (sourceFile.absolutePath == destFile.absolutePath) {
            return Uri.fromFile(destFile).toString()
        }
        val tmpFile = File(getCoversDirectory(), ".tmp_${UUID.randomUUID().toString().take(8)}")
        return try {
            sourceFile.copyTo(tmpFile, overwrite = true)
            deleteFrontCoversForGameId(targetGameId)
            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
            }
            Uri.fromFile(destFile).toString()
        } catch (t: Throwable) {
            Timber.e(t, "Failed to store custom cover for game $targetGameId")
            null
        } finally {
            if (tmpFile.exists()) tmpFile.delete()
        }
    }

    private fun deleteFrontCoversForGameId(gameId: Int) {
        val coverPrefix = "cover_${gameId}."
        getCoversDirectory().listFiles()
            ?.filter { file -> file.name.startsWith(coverPrefix) }
            ?.forEach { file ->
                val deleted = file.delete()
                Timber.d("Deleted custom front cover ${file.name}: $deleted")
            }
    }

    /**
     * Deletes any file matching cover_<gameId>.* in the covers directory.
     * This ensures cleanup works regardless of which image format was used.
     */
    private fun deleteCoversForGameId(gameId: Int) {
        val coverPrefix = "cover_${gameId}."
        val detailRegex = Regex("^custom_[^_]+_${gameId}_.*")
        getCoversDirectory().listFiles()
            ?.filter { file ->
                file.name.startsWith(coverPrefix) || detailRegex.matches(file.name)
            }
            ?.forEach { file ->
                val deleted = file.delete()
                Timber.d("Deleted custom cover ${file.name}: $deleted")
            }
    }

    companion object {
        const val SLOT_BANNER = "banner"
        const val SLOT_BACK = "back"
        const val SLOT_LOGO = "logo"
        const val SLOT_SCREENSHOT = "ss"
    }
}
