package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.widget.Toast
import com.swordfish.lemuroid.common.files.FileUtils
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.extractAllEntries
import com.swordfish.lemuroid.common.kotlin.extractAllForUri
import com.swordfish.lemuroid.common.kotlin.extractEntryForUri
import com.swordfish.lemuroid.common.kotlin.extractEntryToFile
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.patch.IpsPatcher
import com.swordfish.lemuroid.lib.patch.PatchManager
import com.swordfish.lemuroid.lib.patch.RomPatch
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.cache.CacheCleaner
import kotlinx.coroutines.runBlocking
import timber.log.Timber
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

object GameCacheUtils {
    private val DISC_DESCRIPTOR_EXTENSIONS = setOf("cue", "gdi", "ccd", "m3u")
    private val DISC_COMPANION_SBI_EXTENSIONS = setOf("chd", "pbp", "iso", "bin", "img")
    internal const val EXTRACTED_MARKER_NAME = ".extracted_complete"
    private const val CACHE_FREE_SPACE_MARGIN_BYTES = 64L * 1024L * 1024L
    private const val MAX_PATCHABLE_ROM_BYTES = 64L * 1024L * 1024L

    init {
        LibretroDroidSevenZipBackend.ensureRegistered()
    }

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
        getScopedArchiveCacheFileForGame(folderName, context, game)
            .takeIf { it.exists() && it.length() > 0 }
            ?.also { touchFiles(it); return it }
        return getCacheFileForGame(folderName, context, game)
            .takeIf { it.exists() && it.length() > 0 }
            ?.also { touchFiles(it) }
    }

    fun getOrExtractArchivedGameFiles(
        folderName: String,
        context: Context,
        game: Game,
        archiveFormat: ArchiveFormat,
        archiveSourceFile: File? = null,
        archiveUri: Uri = Uri.parse(game.fileUri),
        openZipStream: (() -> ZipInputStream)? = null,
    ): File {
        return when (archiveFormat) {
            ArchiveFormat.ZIP -> {
                val streamOpener =
                    openZipStream ?: {
                        context.openUriInputStream(archiveUri)!!.toBufferedZipInputStream()
                    }
                getOrExtractZippedGameFiles(
                    folderName = folderName,
                    context = context,
                    game = game,
                    zipSourceFile = archiveSourceFile,
                    openZipStream = streamOpener,
                )
            }
            ArchiveFormat.SEVEN_ZIP -> {
                getOrExtractSevenZipGameFiles(
                    folderName = folderName,
                    context = context,
                    game = game,
                    archiveSourceFile = archiveSourceFile,
                    archiveUri = archiveUri,
                )
            }
        }
    }

    private fun ensureCacheSpaceForExtraction(
        context: Context,
        estimatedBytes: Long,
    ) {
        if (estimatedBytes <= 0L) return
        val availableBytes =
            runCatching {
                StatFs(context.cacheDir.absolutePath).availableBytes
            }.getOrDefault(Long.MAX_VALUE)
        val requiredFreeBytes = estimatedBytes + CACHE_FREE_SPACE_MARGIN_BYTES
        if (availableBytes >= requiredFreeBytes) {
            return
        }

        val currentCacheBytes =
            listOf(
                File(context.cacheDir, LocalStorageProvider.LOCAL_STORAGE_CACHE_SUBFOLDER),
                File(context.cacheDir, StorageAccessFrameworkProvider.SAF_CACHE_SUBFOLDER),
            ).sumOf { dir ->
                if (!dir.exists()) {
                    0L
                } else {
                    dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                }
            }
        if (currentCacheBytes <= 0L) return

        val neededToFree = requiredFreeBytes - availableBytes
        val desiredMaxCacheBytes = maxOf(0L, currentCacheBytes - neededToFree)
        val limits = CacheCleaner.getSupportedCacheLimits()
        val targetLimit =
            limits.lastOrNull { it <= desiredMaxCacheBytes }
                ?: limits.first()

        runCatching {
            runBlocking {
                CacheCleaner.clean(context.applicationContext, targetLimit)
            }
        }.onFailure {
            Timber.w(it, "Pre-extraction LRU cache cleanup failed")
        }
    }

    private fun getOrExtractSevenZipGameFiles(
        folderName: String,
        context: Context,
        game: Game,
        archiveSourceFile: File? = null,
        archiveUri: Uri = Uri.parse(game.fileUri),
    ): File {
        val entries =
            runCatching {
                LibretroDroidSevenZipBackend.listEntriesForUri(context, archiveUri)
            }.getOrNull().orEmpty()

        if (!isDiscDescriptorFile(game.fileName)) {
            val cacheFile = getScopedArchiveCacheFileForGame(folderName, context, game)
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                extractCompanionSbiFromSevenZip(context, archiveUri, game.fileName, entries, cacheFile.parentFile)
                touchFiles(cacheFile)
                return cacheFile
            }
            val legacyFile = getCacheFileForGame(folderName, context, game)
            if (legacyFile.exists() && legacyFile.length() > 0L) {
                extractCompanionSbiFromSevenZip(context, archiveUri, game.fileName, entries, legacyFile.parentFile)
                touchFiles(legacyFile)
                return legacyFile
            }

            val targetEntrySize =
                entries.firstOrNull { it.name.equals(game.fileName, ignoreCase = true) }?.size
                    ?: archiveSourceFile?.length()
                    ?: 0L
            ensureCacheSpaceForExtraction(context, targetEntrySize)

            cacheFile.parentFile?.mkdirs()
            val stagingFile = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            stagingFile.delete()
            val extracted =
                try {
                    val ok =
                        LibretroDroidSevenZipBackend.extractEntryForUri(
                            context = context,
                            uri = archiveUri,
                            entryName = game.fileName,
                            destFile = stagingFile,
                        )
                    if (ok && stagingFile.exists() && (stagingFile.length() > 0L || targetEntrySize == 0L)) {
                        if (cacheFile.exists()) cacheFile.delete()
                        stagingFile.renameTo(cacheFile)
                    } else {
                        false
                    }
                } finally {
                    if (stagingFile.exists()) {
                        stagingFile.delete()
                    }
                }
            if (!extracted || !cacheFile.exists()) {
                cacheFile.delete()
                throw FileNotFoundException("Entry '${game.fileName}' not found or failed to extract from 7z archive")
            }
            extractCompanionSbiFromSevenZip(context, archiveUri, game.fileName, entries, cacheFile.parentFile)
            touchFiles(cacheFile)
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

        val estimatedTotalBytes = entries.sumOf { maxOf(it.size, 0L) }.takeIf { it > 0L } ?: archiveSourceFile?.length() ?: 0L
        ensureCacheSpaceForExtraction(context, estimatedTotalBytes)

        val ignoredEntries =
            entries
                .asSequence()
                .filter { !it.isDirectory && DocumentFileParser.isIgnoredEntryName(it.name) }
                .map { it.name }
                .toSet()

        try {
            val extractedList =
                LibretroDroidSevenZipBackend.extractAllForUri(
                    context = context,
                    uri = archiveUri,
                    destDir = archiveDir,
                    ignoredEntries = ignoredEntries,
                )
            if (extractedList == null || !primaryFile.exists()) {
                throw FileNotFoundException("Entry '${game.fileName}' not found or failed to extract from 7z archive")
            }
            marker.createNewFile()
            touchArchiveFiles(paths)
            return primaryFile
        } catch (t: Throwable) {
            archiveDir.deleteRecursively()
            throw t
        }
    }

    fun getOrExtractZippedGameFiles(
        folderName: String,
        context: Context,
        game: Game,
        zipSourceFile: File? = null,
        openZipStream: () -> ZipInputStream,
    ): File {
        if (!isDiscDescriptorFile(game.fileName)) {
            val scopedFile = getScopedArchiveCacheFileForGame(folderName, context, game)
            if (scopedFile.exists() && scopedFile.length() > 0L) {
                extractCompanionSbiFromZipFile(zipSourceFile, game.fileName, scopedFile)
                touchFiles(scopedFile)
                return scopedFile
            }
            val legacyFile = getCacheFileForGame(folderName, context, game)
            if (legacyFile.exists() && legacyFile.length() > 0L) {
                extractCompanionSbiFromZipFile(zipSourceFile, game.fileName, legacyFile)
                touchFiles(legacyFile)
                return legacyFile
            }

            val stagingFile = File(scopedFile.parentFile, "${scopedFile.name}.tmp")
            stagingFile.delete()
            try {
                val extractedWithZipFile =
                    zipSourceFile?.takeIf { it.exists() && it.isFile }?.let { file ->
                        runCatching {
                            ZipFile(file).use { zip ->
                                val ok = zip.extractEntryToFile(game.fileName, stagingFile)
                                if (ok && FileUtils.extractExtension(game.fileName) in DISC_COMPANION_SBI_EXTENSIONS) {
                                    findCompanionSbiEntryName(zip.entries().toList().map { it.name }, game.fileName)
                                        ?.let { sbiEntry ->
                                            val sbiDest = resolveCompanionSbiFile(scopedFile, game.fileName)
                                            zip.extractEntryToFile(sbiEntry, sbiDest)
                                        }
                                }
                                ok
                            }
                        }.getOrDefault(false)
                    } ?: false
                if (!extractedWithZipFile) {
                    openZipStream().extractEntryToFile(game.fileName, stagingFile)
                    extractCompanionSbiFromZipStream(game.fileName, scopedFile, openZipStream)
                }
                if (scopedFile.exists()) scopedFile.delete()
                if (!stagingFile.renameTo(scopedFile)) {
                    throw IOException("Failed to store extracted entry '${game.fileName}'")
                }
            } finally {
                stagingFile.delete()
            }
            return scopedFile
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
        if (dataFiles.isNotEmpty() || isDiscDescriptorFile(game.fileName)) {
            return fallbackResolver()
        }

        val patchesKey =
            activePatches.map { it.id }.sorted().joinToString(",").hashCode().let {
                Integer.toHexString(it)
            }
        val cacheFolder = "$cacheSubfolder-patched-$patchesKey"
        val cacheFile = getCacheFileForGame(cacheFolder, context, game)

        if (!cacheFile.exists()) {
            val romBytes =
                readRomBytesForPatching(context, game, fileUri, isZipped)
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
            return context.openUriInputStream(fileUri)?.use { readBytesUpToLimit(it, MAX_PATCHABLE_ROM_BYTES) }
        }
        if (ExternalStorageHelper.getArchiveFormat(context, fileUri, game.fileName) == ArchiveFormat.SEVEN_ZIP) {
            val tempFile = File.createTempFile("patch_sz_", ".rom", context.cacheDir)
            return try {
                val ok = LibretroDroidSevenZipBackend.extractEntryForUri(context, fileUri, game.fileName, tempFile)
                if (ok && tempFile.exists() && tempFile.length() <= MAX_PATCHABLE_ROM_BYTES) {
                    tempFile.readBytes()
                } else {
                    null
                }
            } finally {
                runCatching { tempFile.delete() }
            }
        }

        val zipFileBytes =
            ExternalStorageHelper.resolveUriToFile(fileUri)
                ?.takeIf { it.isFile }
                ?.let { localFile ->
                    runCatching {
                        ZipFile(localFile).use { zip ->
                            zip.getEntry(game.fileName)?.let { entry ->
                                if (entry.size > MAX_PATCHABLE_ROM_BYTES) {
                                    null
                                } else {
                                    zip.getInputStream(entry).use { readBytesUpToLimit(it, MAX_PATCHABLE_ROM_BYTES) }
                                }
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
                        return@use if (entry.size > MAX_PATCHABLE_ROM_BYTES) {
                            null
                        } else {
                            readBytesUpToLimit(zip, MAX_PATCHABLE_ROM_BYTES)
                        }
                    }
                    entry = zip.nextEntry
                }
                null
            }
        }
    }

    private fun readBytesUpToLimit(
        input: java.io.InputStream,
        maxBytes: Long,
    ): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                Timber.w("Skipping in-memory patching for ROM exceeding $maxBytes bytes")
                return null
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun resolveDiscArchivePaths(
        folderName: String,
        context: Context,
        game: Game,
    ): DiscArchivePaths {
        val archiveDir = File(getCacheDirForGame(folderName, game, context), "disc-${archiveKey(game)}")
        val relativeEntry =
            game.fileName
                .replace('\\', '/')
                .split('/')
                .filter { it.isNotEmpty() && it != "." }
                .joinToString("/")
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

    fun getScopedArchiveCacheFileForGame(
        folderName: String,
        context: Context,
        game: Game,
    ): File {
        val archiveDir = File(getCacheDirForGame(folderName, game, context), "rom-${archiveKey(game)}")
        val leafName = File(game.fileName.replace('\\', '/')).name.ifBlank { "rom" }
        return File(archiveDir, leafName)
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

    private fun resolveCompanionSbiFile(
        primaryCacheFile: File,
        primaryEntryName: String,
    ): File {
        val stem = File(primaryEntryName.replace('\\', '/')).name.substringBeforeLast('.')
        return File(primaryCacheFile.parentFile, "$stem.sbi")
    }

    private fun findCompanionSbiEntryName(
        entryNames: Iterable<String>,
        primaryEntryName: String,
    ): String? {
        val normalizedPrimary = primaryEntryName.replace('\\', '/')
        val primaryStemPath = normalizedPrimary.substringBeforeLast('.')
        val primaryLeafStem = normalizedPrimary.substringAfterLast('/').substringBeforeLast('.')
        return entryNames.firstOrNull { entryName ->
            val normalizedEntry = entryName.replace('\\', '/')
            normalizedEntry.substringBeforeLast('.').equals(primaryStemPath, ignoreCase = true) &&
                normalizedEntry.endsWith(".sbi", ignoreCase = true)
        } ?: entryNames.firstOrNull { entryName ->
            val leaf = entryName.replace('\\', '/').substringAfterLast('/')
            leaf.substringBeforeLast('.').equals(primaryLeafStem, ignoreCase = true) &&
                leaf.endsWith(".sbi", ignoreCase = true)
        }
    }

    private fun extractCompanionSbiFromSevenZip(
        context: Context,
        archiveUri: Uri,
        primaryEntryName: String,
        entries: List<com.swordfish.lemuroid.common.kotlin.ArchiveDirectoryEntry>,
        destDir: File?,
    ) {
        if (destDir == null || FileUtils.extractExtension(primaryEntryName) !in DISC_COMPANION_SBI_EXTENSIONS) return
        val sbiEntry =
            findCompanionSbiEntryName(
                entries.asSequence().filter { !it.isDirectory }.map { it.name }.asIterable(),
                primaryEntryName,
            ) ?: return
        val leafStem = primaryEntryName.replace('\\', '/').substringAfterLast('/').substringBeforeLast('.')
        val sbiFile = File(destDir, "$leafStem.sbi")
        if (sbiFile.exists() && sbiFile.length() > 0L) {
            touchFiles(sbiFile)
            return
        }
        runCatching {
            LibretroDroidSevenZipBackend.extractEntryForUri(
                context = context,
                uri = archiveUri,
                entryName = sbiEntry,
                destFile = sbiFile,
            )
        }.onFailure {
            Timber.w(it, "Failed to extract companion .sbi from 7z archive: $sbiEntry")
        }
    }

    private fun extractCompanionSbiFromZipFile(
        zipSourceFile: File?,
        primaryEntryName: String,
        primaryCacheFile: File,
    ) {
        if (FileUtils.extractExtension(primaryEntryName) !in DISC_COMPANION_SBI_EXTENSIONS) return
        val file = zipSourceFile?.takeIf { it.exists() && it.isFile } ?: return
        val sbiDest = resolveCompanionSbiFile(primaryCacheFile, primaryEntryName)
        if (sbiDest.exists() && sbiDest.length() > 0L) {
            touchFiles(sbiDest)
            return
        }
        runCatching {
            ZipFile(file).use { zip ->
                val sbiEntry =
                    findCompanionSbiEntryName(zip.entries().toList().map { it.name }, primaryEntryName)
                        ?: return@use
                zip.extractEntryToFile(sbiEntry, sbiDest)
            }
        }
    }

    private fun extractCompanionSbiFromZipStream(
        primaryEntryName: String,
        primaryCacheFile: File,
        openZipStream: () -> ZipInputStream,
    ) {
        if (FileUtils.extractExtension(primaryEntryName) !in DISC_COMPANION_SBI_EXTENSIONS) return
        val sbiDest = resolveCompanionSbiFile(primaryCacheFile, primaryEntryName)
        if (sbiDest.exists() && sbiDest.length() > 0L) return
        runCatching {
            val expectedStem = primaryEntryName.replace('\\', '/').substringAfterLast('/').substringBeforeLast('.')
            openZipStream().use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val leaf = entry.name.replace('\\', '/').substringAfterLast('/')
                        if (leaf.endsWith(".sbi", ignoreCase = true) &&
                            leaf.substringBeforeLast('.').equals(expectedStem, ignoreCase = true)
                        ) {
                            sbiDest.parentFile?.mkdirs()
                            sbiDest.outputStream().use { out -> zip.copyTo(out) }
                            break
                        }
                    }
                    entry = zip.nextEntry
                }
            }
        }.onFailure {
            Timber.w(it, "Failed to extract companion .sbi from zip stream for $primaryEntryName")
        }
    }
}
