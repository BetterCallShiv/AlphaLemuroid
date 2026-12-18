package com.swordfish.lemuroid.lib.overlay

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.NomediaManager
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream

sealed interface OverlayImportResult {
    data class Success(
        val importedEntries: List<OverlayEntry>,
    ) : OverlayImportResult

    data class Failure(
        val reason: String,
    ) : OverlayImportResult
}

class OverlayRepository(
    private val appContext: Context,
    private val directoriesManager: DirectoriesManager,
) {
    private val imageExtensions = setOf("png", "webp", "jpg", "jpeg")

    suspend fun listOverlays(): List<OverlayEntry> =
        withContext(Dispatchers.IO) {
            val root = directoriesManager.getOverlaysDirectory()
            if (!root.exists() || !root.isDirectory) return@withContext emptyList()

            val cfgFiles =
                root
                    .walkTopDown()
                    .maxDepth(6)
                    .filter { it.isFile && it.extension.equals("cfg", ignoreCase = true) }
                    .toList()

            val limiter = Semaphore(4)
            cfgFiles
                .map { cfgFile ->
                    async {
                        limiter.withPermit {
                            buildEntry(cfgFile, root)
                        }
                    }
                }
                .awaitAll()
                .filterNotNull()
                .sortedWith(
                    compareBy<OverlayEntry>(
                        { kindSortOrder(it.kind) },
                        { it.groupName.lowercase(Locale.US) },
                        { it.displayName.lowercase(Locale.US) },
                    ),
                )
        }

    suspend fun loadOverlay(overlayId: String): OverlayConfig? =
        withContext(Dispatchers.IO) {
            if (overlayId.isBlank()) return@withContext null
            val root = directoriesManager.getOverlaysDirectory()
            val cfgFile = resolveOverlayFileById(root, overlayId) ?: return@withContext null
            val parsed = RetroArchOverlayParser.parseFile(cfgFile, root) ?: return@withContext null
            classifyConfig(parsed)
        }

    suspend fun ensureMigrated(preferences: OverlayPreferences) {
        if (!preferences.needsLegacyMigration()) return
        val ids = preferences.collectLegacyOverlayIds()
        val kinds =
            ids.associateWith { id ->
                runCatching { loadOverlay(id)?.kind }.getOrNull()
            }
        preferences.migrateLegacyIfNeeded { id -> kinds[id] }
    }

    suspend fun resolveCutout(config: OverlayConfig, pageIndex: Int): NormalizedRect? =
        withContext(Dispatchers.IO) {
            if (config.kind == OverlayKind.EFFECT) return@withContext null
            if (config.explicitViewport != null) return@withContext config.explicitViewport
            val page = config.pages.getOrNull(pageIndex) ?: config.pages.firstOrNull() ?: return@withContext null
            BezelCutoutDetector.detectPageCutout(page)
        }

    private fun buildEntry(
        cfgFile: File,
        root: File,
    ): OverlayEntry? {
        val parsed = RetroArchOverlayParser.parseFile(cfgFile, root) ?: return null
        val resolved = classifyConfig(parsed)
        return OverlayEntry(
            id = resolved.id,
            displayName = resolved.displayName,
            groupName = resolveGroupName(cfgFile, root),
            cfgFile = cfgFile,
            previewImageFile = findPreviewImage(resolved),
            kind = resolved.kind,
            pageCount = resolved.pages.size,
        )
    }

    private fun classifyConfig(config: OverlayConfig): OverlayConfig {
        if (config.kind == OverlayKind.INTERACTIVE) return config
        val isBezel =
            config.explicitViewport != null ||
                config.pages.any { page ->
                    val analysis = BezelCutoutDetector.analyzePage(page)
                    analysis.isFrameBezel || analysis.cutout != null
                }
        val visualKind = if (isBezel) OverlayKind.BEZEL else OverlayKind.EFFECT
        return config.copy(visualKind = visualKind)
    }

    private fun kindSortOrder(kind: OverlayKind): Int =
        when (kind) {
            OverlayKind.INTERACTIVE -> 0
            OverlayKind.BEZEL -> 1
            OverlayKind.EFFECT -> 2
        }

    suspend fun importFromUri(uri: Uri): OverlayImportResult =
        withContext(Dispatchers.IO) {
            val displayName = queryDisplayName(uri) ?: "overlay"
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
            val mimeType = appContext.contentResolver.getType(uri)?.lowercase(Locale.US).orEmpty()

            when {
                ext == "zip" || mimeType.contains("zip") -> importZipArchive(uri, displayName)
                ext == "cfg" -> importCfgFile(uri, displayName)
                ext in imageExtensions || mimeType.startsWith("image/") -> importStandaloneImage(uri, displayName, ext)
                else -> OverlayImportResult.Failure("Unsupported file type. Select a .zip pack, .cfg overlay, or .png/.webp bezel image.")
            }
        }

    suspend fun importFromFolderUri(treeUri: Uri): OverlayImportResult =
        withContext(Dispatchers.IO) {
            val sourceDoc =
                DocumentFile.fromTreeUri(appContext, treeUri)
                    ?: return@withContext OverlayImportResult.Failure("Could not open selected folder.")
            val root = directoriesManager.getOverlaysDirectory()
            val folderName = sanitizeFolderName(sourceDoc.name ?: "imported-overlay")
            val targetDir = createUniqueDir(root, folderName)
            NomediaManager.ensureNomediaInDirectory(targetDir)

            var copiedCount = 0
            val maxFiles = 2048

            fun copyTree(
                doc: DocumentFile,
                destDir: File,
                depth: Int,
            ) {
                if (depth > 4 || copiedCount >= maxFiles) return
                doc.listFiles().forEach { child ->
                    if (copiedCount >= maxFiles) return
                    val childName = child.name ?: return@forEach
                    if (childName.startsWith(".") || childName.contains("..") || childName.contains("/") || childName.contains("\\")) {
                        return@forEach
                    }
                    if (child.isDirectory) {
                        val subDir = File(destDir, childName)
                        subDir.mkdirs()
                        copyTree(child, subDir, depth + 1)
                    } else if (child.isFile) {
                        val ext = childName.substringAfterLast('.', "").lowercase(Locale.US)
                        if (ext == "cfg" || ext in imageExtensions) {
                            val outFile = File(destDir, childName)
                            appContext.contentResolver.openInputStream(child.uri)?.use { input ->
                                FileOutputStream(outFile).use { output ->
                                    input.copyTo(output)
                                }
                            }
                            copiedCount++
                        }
                    }
                }
            }

            try {
                copyTree(sourceDoc, targetDir, 0)
            } catch (e: Throwable) {
                Timber.e(e, "Failed copying overlay folder")
                targetDir.deleteRecursively()
                return@withContext OverlayImportResult.Failure(e.message ?: "Failed to copy overlay folder.")
            }

            val discovered = discoverOrWrapOverlays(targetDir, root)
            if (discovered.isEmpty()) {
                targetDir.deleteRecursively()
                return@withContext OverlayImportResult.Failure("No valid RetroArch .cfg overlays or bezel images found in folder.")
            }
            OverlayImportResult.Success(discovered)
        }

    suspend fun deleteOverlay(overlayId: String): Boolean =
        withContext(Dispatchers.IO) {
            val root = directoriesManager.getOverlaysDirectory()
            val cfgFile = resolveOverlayFileById(root, overlayId) ?: return@withContext false
            val parentDir = cfgFile.parentFile
            val deleted = cfgFile.delete()
            if (deleted && parentDir != null && parentDir.canonicalFile != root.canonicalFile) {
                val remainingCfgs =
                    parentDir
                        .walkTopDown()
                        .any { it.isFile && it.extension.equals("cfg", ignoreCase = true) }
                if (!remainingCfgs) {
                    parentDir.deleteRecursively()
                }
            }
            BezelCutoutDetector.clearCache()
            deleted
        }

    suspend fun deleteAllOverlays(): Int =
        withContext(Dispatchers.IO) {
            val root = directoriesManager.getOverlaysDirectory()
            if (!root.exists() || !root.isDirectory) return@withContext 0
            var removed = 0
            root.listFiles()?.forEach { child ->
                if (NomediaManager.isNomediaFile(child)) return@forEach
                if (child.deleteRecursively()) {
                    removed++
                }
            }
            BezelCutoutDetector.clearCache()
            removed
        }

    private fun importZipArchive(
        uri: Uri,
        displayName: String,
    ): OverlayImportResult {
        val inputStream =
            appContext.contentResolver.openInputStream(uri)
                ?: return OverlayImportResult.Failure("Could not open selected archive.")

        val root = directoriesManager.getOverlaysDirectory()
        val packBaseName = sanitizeFolderName(displayName.substringBeforeLast('.').ifBlank { "imported-pack" })
        val targetDir = createUniqueDir(root, packBaseName)
        NomediaManager.ensureNomediaInDirectory(targetDir)

        var extractedFiles = 0
        var totalBytes = 0L
        val maxTotalBytes = 512L * 1024L * 1024L
        val maxEntries = 4096

        try {
            ZipInputStream(BufferedInputStream(inputStream)).use { zip ->
                val canonicalTarget = targetDir.canonicalFile
                val canonicalPrefix = canonicalTarget.path.trimEnd(File.separatorChar) + File.separator
                val buffer = ByteArray(16 * 1024)

                while (true) {
                    val entry = zip.nextEntry ?: break
                    val entryName = entry.name.replace('\\', '/').trimStart('/')
                    if (entryName.isEmpty() || entryName.startsWith("__MACOSX/") || entryName.contains("..")) {
                        zip.closeEntry()
                        continue
                    }
                    if (++extractedFiles > maxEntries) {
                        zip.closeEntry()
                        break
                    }
                    val outFile = File(canonicalTarget, entryName).canonicalFile
                    if (!outFile.path.startsWith(canonicalPrefix)) {
                        zip.closeEntry()
                        continue
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        val fileExt = outFile.extension.lowercase(Locale.US)
                        if (fileExt == "cfg" || fileExt in imageExtensions) {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { out ->
                                while (true) {
                                    val read = zip.read(buffer)
                                    if (read <= 0) break
                                    totalBytes += read
                                    if (totalBytes > maxTotalBytes) {
                                        throw IllegalStateException("Archive exceeds size limit.")
                                    }
                                    out.write(buffer, 0, read)
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
        } catch (e: Throwable) {
            Timber.e(e, "Failed extracting overlay archive")
            targetDir.deleteRecursively()
            return OverlayImportResult.Failure(e.message ?: "Failed to extract overlay archive.")
        }

        val discovered = discoverOrWrapOverlays(targetDir, root)
        if (discovered.isEmpty()) {
            targetDir.deleteRecursively()
            return OverlayImportResult.Failure("No valid RetroArch .cfg overlays or bezel images found in archive.")
        }

        return OverlayImportResult.Success(discovered)
    }

    private fun importCfgFile(
        uri: Uri,
        displayName: String,
    ): OverlayImportResult {
        val maxCfgBytes = 4 * 1024 * 1024
        val cfgText =
            runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > maxCfgBytes) {
                            return OverlayImportResult.Failure("Selected .cfg file is too large.")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                }
            }.getOrNull() ?: return OverlayImportResult.Failure("Could not read selected .cfg file.")

        val keyValues = RetroArchOverlayParser.parseKeyValueMap(cfgText)
        val overlayCount = keyValues["overlays"]?.toIntOrNull() ?: 0
        if (overlayCount <= 0) {
            return OverlayImportResult.Failure("Selected .cfg is not a valid RetroArch overlay config.")
        }

        val referencedImages =
            keyValues.entries
                .filter { (k, _) ->
                    k.startsWith("overlay") && k.endsWith("_overlay")
                }
                .mapNotNull { (_, v) -> v.replace('\\', '/').trim().takeIf { it.isNotEmpty() && !it.contains("..") && !it.startsWith("/") } }
                .distinct()

        val sourceCfgFile = resolveDocumentUriToFile(uri)
        val sourceParentDir = sourceCfgFile?.parentFile
        val readableParentDir =
            sourceParentDir?.takeIf { it.exists() && it.isDirectory && it.canRead() }

        val root = directoriesManager.getOverlaysDirectory()
        val baseName = sanitizeFolderName(displayName.substringBeforeLast('.').ifBlank { "imported-cfg" })
        val targetDir = createUniqueDir(root, baseName)
        NomediaManager.ensureNomediaInDirectory(targetDir)

        try {
            val destCfg = File(targetDir, "$baseName.cfg")
            destCfg.writeText(cfgText, Charsets.UTF_8)

            var copiedImages = 0
            if (readableParentDir != null) {
                val canonicalSource = readableParentDir.canonicalFile
                val sourcePrefix = canonicalSource.path.trimEnd(File.separatorChar) + File.separator
                referencedImages.forEach { relImg ->
                    val srcImg = runCatching { File(canonicalSource, relImg).canonicalFile }.getOrNull()
                    if (srcImg != null && srcImg.path.startsWith(sourcePrefix) && srcImg.exists() && srcImg.isFile) {
                        val destImg = File(targetDir, relImg)
                        destImg.parentFile?.mkdirs()
                        srcImg.copyTo(destImg, overwrite = true)
                        copiedImages++
                    }
                }
            }

            if (referencedImages.isNotEmpty() && copiedImages == 0) {
                targetDir.deleteRecursively()
                return OverlayImportResult.Failure(
                    "Android blocks reading sibling PNG images from a single .cfg selection. Use 'Import Folder' and select the folder containing the .cfg and PNG files.",
                )
            }

            val entry =
                buildEntry(destCfg, root)
                    ?: run {
                        targetDir.deleteRecursively()
                        return OverlayImportResult.Failure("Failed to parse imported .cfg overlay.")
                    }

            return OverlayImportResult.Success(listOf(entry))
        } catch (e: Throwable) {
            Timber.e(e, "Failed importing .cfg overlay")
            targetDir.deleteRecursively()
            return OverlayImportResult.Failure(e.message ?: "Failed to import .cfg overlay.")
        }
    }

    private fun resolveDocumentUriToFile(uri: Uri): File? {
        ExternalStorageHelper.resolveUriToFile(uri)?.let { return it }
        if (uri.scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
            val parts = docId.split(':', limit = 2)
            if (parts.size == 2) {
                val volume = parts[0]
                val relPath = parts[1].trimStart('/')
                val file =
                    if (volume.equals("primary", ignoreCase = true)) {
                        File(Environment.getExternalStorageDirectory(), relPath)
                    } else {
                        File("/storage/$volume/$relPath")
                    }
                if (file.exists()) return file
            }
        }
        return null
    }

    private fun discoverOrWrapOverlays(
        targetDir: File,
        root: File,
    ): List<OverlayEntry> {
        val discovered =
            targetDir
                .walkTopDown()
                .filter { it.isFile && it.extension.equals("cfg", ignoreCase = true) }
                .mapNotNull { cfg -> buildEntry(cfg, root) }
                .toList()
        if (discovered.isNotEmpty()) return discovered

        val looseImages =
            targetDir
                .walkTopDown()
                .filter { it.isFile && it.extension.lowercase(Locale.US) in imageExtensions }
                .toList()
        return looseImages.mapNotNull { img ->
            val cfg = writeAutoBezelCfg(img.parentFile ?: targetDir, img)
            buildEntry(cfg, root)
        }
    }

    private fun importStandaloneImage(
        uri: Uri,
        displayName: String,
        ext: String,
    ): OverlayImportResult {
        val inputStream =
            appContext.contentResolver.openInputStream(uri)
                ?: return OverlayImportResult.Failure("Could not open selected image.")

        val root = directoriesManager.getOverlaysDirectory()
        val bezelsRoot = File(root, "custom-bezels").apply { mkdirs() }
        NomediaManager.ensureNomediaInDirectory(bezelsRoot)

        val safeExt = if (ext in imageExtensions) ext else "png"
        val baseName = sanitizeFolderName(displayName.substringBeforeLast('.').ifBlank { "custom-bezel" })
        val targetDir = createUniqueDir(bezelsRoot, baseName)
        val imageFile = File(targetDir, "$baseName.$safeExt")

        try {
            inputStream.use { input ->
                FileOutputStream(imageFile).use { output ->
                    input.copyTo(output)
                }
            }
            val cfgFile = writeAutoBezelCfg(targetDir, imageFile)
            val entry =
                buildEntry(cfgFile, root)
                    ?: run {
                        targetDir.deleteRecursively()
                        return OverlayImportResult.Failure("Failed to create bezel overlay config.")
                    }
            return OverlayImportResult.Success(listOf(entry))
        } catch (e: Throwable) {
            Timber.e(e, "Failed importing bezel image")
            targetDir.deleteRecursively()
            return OverlayImportResult.Failure(e.message ?: "Failed to import bezel image.")
        }
    }

    private fun writeAutoBezelCfg(
        dir: File,
        imageFile: File,
    ): File {
        val baseStem = imageFile.nameWithoutExtension
        var cfgFile = File(dir, "$baseStem.cfg")
        if (cfgFile.exists()) {
            var counter = 2
            while (cfgFile.exists()) {
                cfgFile = File(dir, "${baseStem}_$counter.cfg")
                counter++
            }
        }
        val content =
            buildString {
                appendLine("overlays = 1")
                appendLine("overlay0_overlay = \"${imageFile.name}\"")
                appendLine("overlay0_full_screen = true")
                appendLine("overlay0_descs = 0")
            }
        cfgFile.writeText(content, Charsets.UTF_8)
        return cfgFile
    }

    private fun findPreviewImage(config: OverlayConfig): File? {
        config.pages.forEach { page ->
            if (page.backgroundImageFile != null) return page.backgroundImageFile
        }
        config.pages.forEach { page ->
            page.descriptors.firstOrNull { it.overlayImageFile != null }?.overlayImageFile?.let { return it }
        }
        return null
    }

    private fun resolveGroupName(
        cfgFile: File,
        root: File,
    ): String {
        val rel =
            runCatching {
                cfgFile.canonicalFile.relativeTo(root.canonicalFile).path.replace('\\', '/')
            }.getOrDefault("")
        val segments = rel.split('/').filter { it.isNotBlank() }
        if (segments.size <= 1) return "Custom"
        val parentSegment = segments[segments.size - 2]
        return parentSegment
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { "Custom" }
    }

    private fun resolveOverlayFileById(
        root: File,
        overlayId: String,
    ): File? {
        val sanitized = overlayId.replace('\\', '/').trimStart('/')
        if (sanitized.isEmpty() || sanitized.contains("..")) return null
        val canonicalRoot = runCatching { root.canonicalFile }.getOrNull() ?: return null
        val candidate = runCatching { File(canonicalRoot, sanitized).canonicalFile }.getOrNull() ?: return null
        val rootPrefix = canonicalRoot.path.trimEnd(File.separatorChar) + File.separator
        if (!candidate.path.startsWith(rootPrefix)) return null
        return candidate.takeIf { it.exists() && it.isFile }
    }

    private fun queryDisplayName(uri: Uri): String? {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        return cursor.getString(idx)
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun sanitizeFolderName(raw: String): String {
        val cleaned =
            raw
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_', '.', ' ')
        return cleaned.ifBlank { "overlay" }.take(64)
    }

    private fun createUniqueDir(
        parent: File,
        baseName: String,
    ): File {
        var candidate = File(parent, baseName)
        var counter = 2
        while (candidate.exists()) {
            candidate = File(parent, "${baseName}_$counter")
            counter++
        }
        candidate.mkdirs()
        return candidate
    }
}
