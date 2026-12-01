package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.swordfish.lemuroid.common.files.FileUtils
import com.swordfish.lemuroid.common.kotlin.extractAllEntries
import com.swordfish.lemuroid.common.kotlin.extractEntryToFile
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.patch.IpsPatcher
import com.swordfish.lemuroid.lib.patch.PatchManager
import com.swordfish.lemuroid.lib.patch.RomPatch
import com.swordfish.lemuroid.lib.storage.RomFiles
import timber.log.Timber
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

object GameCacheUtils {
    private val DISC_DESCRIPTOR_EXTENSIONS = setOf("cue", "gdi")
    internal const val EXTRACTED_MARKER_NAME = ".extracted_complete"

    private data class DiscArchivePaths(
        val archiveDir: File,
        val primaryFile: File,
        val marker: File,
    )

    fun isDiscDescriptorFile(fileName: String): Boolean =
        FileUtils.extractExtension(fileName) in DISC_DESCRIPTOR_EXTENSIONS

    private fun touchFiles(vararg files: File) {
        val now = System.currentTimeMillis()
        files.forEach { file ->
            if (file.exists()) {
                file.setLastModified(now)
            }
        }
    }

    private fun touchArchiveFiles(paths: DiscArchivePaths) {
        val now = System.currentTimeMillis()
        paths.archiveDir.listFiles()?.forEach { file ->
            file.setLastModified(now)
        }
    }

    fun findCachedGameFile(
        folderName: String,
        context: Context,
        game: Game,
    ): File? {
        if (isDiscDescriptorFile(game.fileName)) {
            val paths = resolveDiscArchivePaths(folderName, context, game)
            if (paths.marker.exists() && paths.primaryFile.exists() && paths.primaryFile.length() > 0) {
                touchArchiveFiles(paths)
                return paths.primaryFile
            }
        }
        return getCacheFileForGame(folderName, context, game)
            .takeIf { it.exists() && it.length() > 0 }
            ?.also { touchFiles(it) }
    }

    fun getOrExtractZippedGameFiles(
        folderName: String,
        context: Context,
        game: Game,
        zipSourceFile: File? = null,
        openZipStream: () -> ZipInputStream,
    ): File {
        if (!isDiscDescriptorFile(game.fileName)) {
            val cacheFile = getCacheFileForGame(folderName, context, game)
            if (!cacheFile.exists()) {
                val extractedWithZipFile =
                    zipSourceFile?.takeIf { it.exists() && it.isFile }?.let { file ->
                        runCatching {
                            ZipFile(file).use { zip -> zip.extractEntryToFile(game.fileName, cacheFile) }
                        }.getOrDefault(false)
                    } ?: false
                if (!extractedWithZipFile) {
                    openZipStream().extractEntryToFile(game.fileName, cacheFile)
                }
            } else {
                touchFiles(cacheFile)
            }
            return cacheFile
        }

        val paths = resolveDiscArchivePaths(folderName, context, game)
        val (archiveDir, primaryFile, marker) = paths
        if (marker.exists() && primaryFile.exists()) {
            touchArchiveFiles(paths)
            return primaryFile
        }

        if (archiveDir.exists()) {
            archiveDir.deleteRecursively()
        }

        try {
            val extractedWithZipFile =
                zipSourceFile?.takeIf { it.exists() && it.isFile }?.let { file ->
                    runCatching {
                        ZipFile(file).use { zip ->
                            zip.extractAllEntries(archiveDir) { entryName ->
                                DocumentFileParser.isIgnoredEntryName(entryName)
                            }
                        }
                        true
                    }.getOrDefault(false)
                } ?: false
            if (!extractedWithZipFile) {
                openZipStream().extractAllEntries(archiveDir) { entryName ->
                    DocumentFileParser.isIgnoredEntryName(entryName)
                }
            }
            if (!primaryFile.exists()) {
                throw FileNotFoundException("Entry '${game.fileName}' not found in zip archive")
            }
            marker.createNewFile()
            return primaryFile
        } catch (t: Throwable) {
            archiveDir.deleteRecursively()
            throw t
        }
    }

    fun getGameRomFilesPatched(
        cacheSubfolder: String,
        context: Context,
        game: Game,
        fileUri: Uri,
        isZipped: Boolean,
        dataFiles: List<DataFile>,
        activePatches: List<RomPatch>,
        dataFileResolver: (DataFile) -> File,
        fallbackResolver: () -> RomFiles,
    ): RomFiles {
        val patchesKey =
            activePatches.map { it.id }.sorted().joinToString(",").hashCode().let {
                Integer.toHexString(it)
            }
        val cacheFolder = "$cacheSubfolder-patched-$patchesKey"
        val cacheFile = getCacheFileForGame(cacheFolder, context, game)

        if (!cacheFile.exists()) {
            val romBytes = readRomBytesForPatching(context, game, fileUri, isZipped)
                ?: return fallbackResolver()

            var currentBytes = romBytes
            for (patch in activePatches) {
                val patchBytes = PatchManager.loadPatchBytes(context, game, patch)
                if (patchBytes != null) {
                    try {
                        currentBytes = IpsPatcher.applyPatch(currentBytes, patchBytes)
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to apply patch: ${patch.name}")
                        PatchManager.disablePatch(context, game.id, patch.id)
                        Handler(Looper.getMainLooper()).post {
                            Toast.makeText(
                                context,
                                "Patch '${patch.name}' is invalid or incompatible and was disabled.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }
            }

            cacheFile.parentFile?.mkdirs()
            cacheFile.writeBytes(currentBytes)
        } else {
            touchFiles(cacheFile)
        }

        val dataEntries = dataFiles.map(dataFileResolver)
        return RomFiles.Standard(listOf(cacheFile) + dataEntries)
    }

    private fun readRomBytesForPatching(
        context: Context,
        game: Game,
        fileUri: Uri,
        isZipped: Boolean,
    ): ByteArray? {
        if (!isZipped) {
            return context.openUriInputStream(fileUri)?.use { it.readBytes() }
        }

        val zipFileBytes =
            ExternalStorageHelper.resolveUriToFile(fileUri)
                ?.takeIf { it.isFile }
                ?.let { localFile ->
                    runCatching {
                        ZipFile(localFile).use { zip ->
                            zip.getEntry(game.fileName)?.let { entry ->
                                zip.getInputStream(entry).use { it.readBytes() }
                            }
                        }
                    }.getOrNull()
                }
        if (zipFileBytes != null) {
            return zipFileBytes
        }

        return context.openUriInputStream(fileUri)?.use { input ->
            input.toBufferedZipInputStream().use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == game.fileName) {
                        return@use zip.readBytes()
                    }
                    entry = zip.nextEntry
                }
                null
            }
        }
    }

    private fun resolveDiscArchivePaths(
        folderName: String,
        context: Context,
        game: Game,
    ): DiscArchivePaths {
        val archiveDir = File(getCacheDirForGame(folderName, game, context), "disc-${archiveKey(game)}")
        val relativeEntry = game.fileName.trimStart('/', '\\')
        val primaryFile = File(archiveDir, relativeEntry)
        val canonicalDirPrefix = archiveDir.canonicalPath + File.separator
        if (!primaryFile.canonicalPath.startsWith(canonicalDirPrefix)) {
            throw SecurityException("Blocked unsafe game entry path: ${game.fileName}")
        }
        val marker = File(archiveDir, EXTRACTED_MARKER_NAME)
        return DiscArchivePaths(archiveDir, primaryFile, marker)
    }

    private fun archiveKey(game: Game): String {
        val digest =
            MessageDigest.getInstance("SHA-256")
                .digest(game.fileUri.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun getDataFileForGame(
        folderName: String,
        context: Context,
        game: Game,
        dataFile: DataFile,
    ): File {
        val gamesCacheDir = getCacheDirForGame(folderName, game, context)
        return File(gamesCacheDir, dataFile.fileName)
    }

    fun getCacheFileForGame(
        folderName: String,
        context: Context,
        game: Game,
    ): File {
        val gamesCacheDir = getCacheDirForGame(folderName, game, context)
        return File(gamesCacheDir, game.fileName)
    }

    private fun getCacheDirForGame(
        folderName: String,
        game: Game,
        context: Context,
    ): File {
        val gamesCachePath = buildPath(folderName, game.systemId)
        val gamesCacheDir = File(context.cacheDir, gamesCachePath)
        gamesCacheDir.mkdirs()
        return gamesCacheDir
    }

    private fun buildPath(vararg chunks: String): String {
        return chunks.joinToString(separator = File.separator)
    }
}
