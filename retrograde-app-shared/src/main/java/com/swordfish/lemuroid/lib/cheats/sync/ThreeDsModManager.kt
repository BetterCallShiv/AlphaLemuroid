package com.swordfish.lemuroid.lib.cheats.sync

import com.swordfish.lemuroid.lib.library.CoreID
import timber.log.Timber
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

enum class ThreeDsModKind {
    EXEFS_PATCH,
    MOD_ARCHIVE,
    MANUAL_FILE,
}

data class ThreeDsModEntry(
    val id: String,
    val displayName: String,
    val kind: ThreeDsModKind,
    val enabled: Boolean,
    val fileCount: Int,
    val totalBytes: Long,
    val relativePaths: List<String>,
    val isManaged: Boolean,
)

object ThreeDsModManager {
    private val TITLE_ID_REGEX = Regex("""^[0-9A-Fa-f]{16}$""")
    private const val MODS_SUBDIR = "load/mods"
    private const val MANAGED_DIR_NAME = ".lemuroid_mods"
    private const val MANIFEST_FILE_NAME = "manifest.tsv"
    private const val MANIFEST_HEADER = "#v1"
    private const val DEPLOYED_TRACKER_FILE = "deployed_files.txt"
    private const val OWN_FILES_DIR_NAME = "own_files"
    private const val UNPACKED_DIR_NAME = ".unpacked"
    private const val COMPARE_BUFFER_BYTES = 64 * 1024
    private const val MAX_PATCH_BYTES = 32L * 1024L * 1024L
    private const val MAX_ARCHIVE_BYTES = 256L * 1024L * 1024L
    private const val MAX_ARCHIVE_ENTRIES = 5_000

    private val EXCLUSIVE_CODE_PATCH_PATHS = setOf("exefs/code.ips", "exefs/code.bps")
    private val KNOWN_EXEFS_ROOT_FILES =
        setOf("code.ips", "code.bps", "code.bin", "exheader.bin", "exheader_legacy.bin")
    private val ACTIVE_CODE_PATCH_NAMES = setOf("code.ips", "code.bps")
    private val DISABLED_CODE_PATCH_REGEX =
        Regex("""^(code\.(?:ips|bps))(?:\.(\d+))?\.disabled$""", RegexOption.IGNORE_CASE)

    private data class ManagedModRecord(
        val id: String,
        val displayName: String,
        val kind: ThreeDsModKind,
        val enabled: Boolean,
        val totalBytes: Long,
        val relativePaths: List<String>,
    )

    fun isValidTitleId(titleId: String?): Boolean =
        !titleId.isNullOrBlank() && TITLE_ID_REGEX.matches(titleId.trim())

    fun listMods(
        savesDir: File,
        titleId: String?,
        coreId: CoreID? = CoreID.AZAHAR,
    ): List<ThreeDsModEntry> {
        val normTitleId = normalizeTitleId(titleId) ?: return emptyList()
        val primaryModRoot = primaryModRootDir(savesDir, normTitleId, coreId)
        val managed = readManifest(primaryModRoot)

        val managedOwnedActivePaths =
            managed
                .filter { it.enabled }
                .flatMap { it.relativePaths }
                .map { it.lowercase(Locale.ROOT) }
                .toSet()

        val result = mutableListOf<ThreeDsModEntry>()
        for (record in managed) {
            result.add(
                ThreeDsModEntry(
                    id = record.id,
                    displayName = record.displayName,
                    kind = record.kind,
                    enabled = record.enabled,
                    fileCount = record.relativePaths.size,
                    totalBytes = record.totalBytes,
                    relativePaths = record.relativePaths,
                    isManaged = true,
                ),
            )
        }

        val exefsDir = File(primaryModRoot, "exefs")
        if (exefsDir.isDirectory) {
            exefsDir.listFiles()?.sortedBy { it.name.lowercase(Locale.ROOT) }?.forEach { file ->
                if (!file.isFile) return@forEach
                val disabledMatch = DISABLED_CODE_PATCH_REGEX.matchEntire(file.name)
                val isActivePatch = file.name.lowercase(Locale.ROOT) in ACTIVE_CODE_PATCH_NAMES
                if (disabledMatch == null && !isActivePatch) return@forEach
                val activeName = disabledMatch?.groupValues?.get(1) ?: file.name
                val copyNumber = disabledMatch?.groupValues?.get(2).orEmpty()
                val relPath = "exefs/$activeName"
                if (disabledMatch == null && relPath.lowercase(Locale.ROOT) in managedOwnedActivePaths) {
                    return@forEach
                }
                result.add(
                    ThreeDsModEntry(
                        id = "manual:${file.name}",
                        displayName = if (copyNumber.isEmpty()) activeName else "$activeName ($copyNumber)",
                        kind = ThreeDsModKind.MANUAL_FILE,
                        enabled = disabledMatch == null,
                        fileCount = 1,
                        totalBytes = file.length(),
                        relativePaths = listOf(relPath),
                        isManaged = false,
                    ),
                )
            }
        }

        return result
    }

    fun importMod(
        savesDir: File,
        titleId: String,
        fileName: String,
        inputStream: InputStream,
        coreId: CoreID? = CoreID.AZAHAR,
        hardcoreActive: Boolean = false,
    ): ThreeDsModEntry {
        val normTitleId =
            normalizeTitleId(titleId)
                ?: throw IllegalArgumentException("3DS Title ID could not be resolved for this game")
        val cleanFileName = fileName.substringAfterLast('/').substringAfterLast('\\').trim().ifEmpty { "mod" }
        val ext = cleanFileName.substringAfterLast('.', "").lowercase(Locale.ROOT)

        val primaryModRoot = primaryModRootDir(savesDir, normTitleId, coreId)
        val managedRoot = File(primaryModRoot, MANAGED_DIR_NAME).apply { mkdirs() }
        val modId = UUID.randomUUID().toString().replace("-", "").take(12)
        val stagingDir = File(managedRoot, modId)

        val (kind, relPaths, totalBytes) =
            try {
                when (ext) {
                    "ips", "bps" -> {
                        val targetRel = "exefs/code.$ext"
                        val stagedFile = File(stagingDir, targetRel)
                        stagedFile.parentFile?.mkdirs()
                        val size = copyBounded(inputStream, stagedFile, MAX_PATCH_BYTES, "Patch file")
                        if (size == 0L) {
                            throw IllegalArgumentException("Patch file is empty")
                        }
                        Triple(ThreeDsModKind.EXEFS_PATCH, listOf(targetRel), size)
                    }
                    "zip" -> {
                        extractModArchive(inputStream, stagingDir, normTitleId)
                    }
                    else -> {
                        throw IllegalArgumentException("Unsupported mod file. Choose a .ips, .bps, or .zip mod archive.")
                    }
                }
            } catch (e: Exception) {
                stagingDir.deleteRecursively()
                throw e
            }

        val previous = readManifest(primaryModRoot)
        val current = previous.toMutableList()
        val suppliesExclusiveCodePatch = relPaths.any { it.lowercase(Locale.ROOT) in EXCLUSIVE_CODE_PATCH_PATHS }
        if (suppliesExclusiveCodePatch) {
            for (i in current.indices) {
                if (current[i].enabled && current[i].relativePaths.any { it.lowercase(Locale.ROOT) in EXCLUSIVE_CODE_PATCH_PATHS }) {
                    current[i] = current[i].copy(enabled = false)
                }
            }
            disableManualExclusivePatches(savesDir, normTitleId, coreId)
        }

        val newRecord =
            ManagedModRecord(
                id = modId,
                displayName = cleanFileName,
                kind = kind,
                enabled = true,
                totalBytes = totalBytes,
                relativePaths = relPaths,
            )
        current.add(newRecord)
        writeManifest(primaryModRoot, current)
        try {
            syncDeployedMods(savesDir, normTitleId, coreId, hardcoreActive)
        } catch (e: Exception) {
            writeManifest(primaryModRoot, previous)
            runCatching { syncDeployedMods(savesDir, normTitleId, coreId, hardcoreActive) }
            stagingDir.deleteRecursively()
            throw e
        }

        Timber.i(
            "3DS mod imported: %s (%s, %d files, %d bytes) for TitleID %s",
            cleanFileName,
            kind,
            relPaths.size,
            totalBytes,
            normTitleId,
        )

        return ThreeDsModEntry(
            id = newRecord.id,
            displayName = newRecord.displayName,
            kind = newRecord.kind,
            enabled = newRecord.enabled,
            fileCount = newRecord.relativePaths.size,
            totalBytes = newRecord.totalBytes,
            relativePaths = newRecord.relativePaths,
            isManaged = true,
        )
    }

    fun setModEnabled(
        savesDir: File,
        titleId: String,
        modId: String,
        enabled: Boolean,
        coreId: CoreID? = CoreID.AZAHAR,
        hardcoreActive: Boolean = false,
    ): Boolean {
        val normTitleId = normalizeTitleId(titleId) ?: return false
        if (modId.startsWith("manual:")) {
            val fileName = modId.removePrefix("manual:")
            return setManualModEnabled(savesDir, normTitleId, fileName, enabled, coreId, hardcoreActive)
        }

        val primaryModRoot = primaryModRootDir(savesDir, normTitleId, coreId)
        val records = readManifest(primaryModRoot).toMutableList()
        val index = records.indexOfFirst { it.id == modId }
        if (index < 0) return false

        val target = records[index]
        if (enabled && target.relativePaths.any { it.lowercase(Locale.ROOT) in EXCLUSIVE_CODE_PATCH_PATHS }) {
            for (i in records.indices) {
                if (i != index && records[i].enabled &&
                    records[i].relativePaths.any { it.lowercase(Locale.ROOT) in EXCLUSIVE_CODE_PATCH_PATHS }
                ) {
                    records[i] = records[i].copy(enabled = false)
                }
            }
            disableManualExclusivePatches(savesDir, normTitleId, coreId)
        }

        records[index] = target.copy(enabled = enabled)
        writeManifest(primaryModRoot, records)
        syncDeployedMods(savesDir, normTitleId, coreId, hardcoreActive)
        return true
    }

    fun deleteMod(
        savesDir: File,
        titleId: String,
        modId: String,
        coreId: CoreID? = CoreID.AZAHAR,
        hardcoreActive: Boolean = false,
    ): Boolean {
        val normTitleId = normalizeTitleId(titleId) ?: return false
        if (modId.startsWith("manual:")) {
            val fileName = modId.removePrefix("manual:")
            var deleted = false
            for (modRoot in allModRootDirs(savesDir, normTitleId, coreId)) {
                val file = File(File(modRoot, "exefs"), fileName)
                if (file.isFile && file.delete()) deleted = true
            }
            return deleted
        }

        val primaryModRoot = primaryModRootDir(savesDir, normTitleId, coreId)
        val records = readManifest(primaryModRoot).toMutableList()
        val removed = records.removeAll { it.id == modId }
        if (!removed) return false

        writeManifest(primaryModRoot, records)
        syncDeployedMods(savesDir, normTitleId, coreId, hardcoreActive)
        File(File(primaryModRoot, MANAGED_DIR_NAME), modId).deleteRecursively()
        return true
    }

    fun syncForLaunch(
        savesDir: File,
        titleId: String?,
        coreId: CoreID? = CoreID.AZAHAR,
        hardcoreActive: Boolean,
    ): Boolean {
        val normTitleId = normalizeTitleId(titleId) ?: return false
        val primaryModRoot = primaryModRootDir(savesDir, normTitleId, coreId)
        val records = readManifest(primaryModRoot)
        if (records.isEmpty() && !File(File(primaryModRoot, MANAGED_DIR_NAME), DEPLOYED_TRACKER_FILE).isFile) {
            return false
        }
        syncDeployedMods(savesDir, normTitleId, coreId, hardcoreActive)
        return !hardcoreActive && records.any { it.enabled }
    }

    private fun setManualModEnabled(
        savesDir: File,
        normTitleId: String,
        fileName: String,
        enabled: Boolean,
        coreId: CoreID?,
        hardcoreActive: Boolean,
    ): Boolean {
        val activeName =
            if (enabled) {
                DISABLED_CODE_PATCH_REGEX.matchEntire(fileName)?.groupValues?.get(1) ?: return false
            } else {
                fileName.takeIf { it.lowercase(Locale.ROOT) in ACTIVE_CODE_PATCH_NAMES } ?: return false
            }

        if (enabled) {
            val primaryModRoot = primaryModRootDir(savesDir, normTitleId, coreId)
            val records = readManifest(primaryModRoot).toMutableList()
            var changedManaged = false
            for (i in records.indices) {
                if (records[i].enabled &&
                    records[i].relativePaths.any { it.lowercase(Locale.ROOT) in EXCLUSIVE_CODE_PATCH_PATHS }
                ) {
                    records[i] = records[i].copy(enabled = false)
                    changedManaged = true
                }
            }
            if (changedManaged) {
                writeManifest(primaryModRoot, records)
                syncDeployedMods(savesDir, normTitleId, coreId, hardcoreActive)
            }
        }

        var changed = false
        for (modRoot in allModRootDirs(savesDir, normTitleId, coreId)) {
            val exefsDir = File(modRoot, "exefs")
            val file = File(exefsDir, fileName)
            if (!file.isFile) continue
            val activeFile = File(exefsDir, activeName)
            if (activeFile.isFile && !activeFile.renameTo(freeDisabledFile(activeFile))) continue
            if (!enabled || file.renameTo(activeFile)) changed = true
        }
        return changed
    }

    private fun freeDisabledFile(file: File): File =
        generateSequence(1) { it + 1 }
            .map { number -> if (number == 1) "${file.name}.disabled" else "${file.name}.$number.disabled" }
            .map { File(file.parentFile, it) }
            .first { !it.exists() }

    private fun disableManualExclusivePatches(
        savesDir: File,
        normTitleId: String,
        coreId: CoreID?,
    ) {
        val primaryModRoot = primaryModRootDir(savesDir, normTitleId, coreId)
        val trackerFiles = readDeployedTracker(primaryModRoot).map { it.lowercase(Locale.ROOT) }.toSet()
        for (modRoot in allModRootDirs(savesDir, normTitleId, coreId)) {
            val exefsDir = File(modRoot, "exefs")
            if (!exefsDir.isDirectory) continue
            for (name in listOf("code.ips", "code.bps")) {
                if ("exefs/$name" in trackerFiles) continue
                val file = File(exefsDir, name)
                if (file.isFile) {
                    file.renameTo(freeDisabledFile(file))
                }
            }
        }
    }

    private fun syncDeployedMods(
        savesDir: File,
        normTitleId: String,
        coreId: CoreID?,
        hardcoreActive: Boolean,
    ) {
        val primaryModRoot = primaryModRootDir(savesDir, normTitleId, coreId)
        val managedRoot = File(primaryModRoot, MANAGED_DIR_NAME)
        val records = readManifest(primaryModRoot)
        val previouslyDeployed = readDeployedTracker(primaryModRoot)

        val desiredByRelPath = LinkedHashMap<String, File>()
        if (!hardcoreActive) {
            for (record in records) {
                if (!record.enabled) continue
                val stagingDir = File(managedRoot, record.id)
                for (relPath in record.relativePaths) {
                    val src = resolveSafeChild(stagingDir, relPath) ?: continue
                    if (src.isFile) {
                        desiredByRelPath[relPath] = src
                    }
                }
            }
        }

        if (desiredByRelPath.isNotEmpty()) {
            writeDeployedTracker(primaryModRoot, (previouslyDeployed + desiredByRelPath.keys).distinct())
        }
        val targetModRoots = allModRootDirs(savesDir, normTitleId, coreId)
        for (modRoot in targetModRoots) {
            val userDirName = modRoot.relativeTo(savesDir).invariantSeparatorsPath.substringBefore('/')
            val ownFilesDir = File(File(managedRoot, OWN_FILES_DIR_NAME), userDirName)

            for (oldRel in previouslyDeployed) {
                if (oldRel !in desiredByRelPath) {
                    val oldFile = resolveSafeChild(modRoot, oldRel) ?: continue
                    if (oldFile.isFile && isManagedCopy(managedRoot, oldRel, oldFile)) {
                        oldFile.delete()
                    }
                    restoreOwnFile(ownFilesDir, oldRel, oldFile)
                    pruneEmptyParents(oldFile.parentFile, modRoot)
                }
            }

            for ((relPath, srcFile) in desiredByRelPath) {
                val dstFile = resolveSafeChild(modRoot, relPath) ?: continue
                if (dstFile.isFile) {
                    val wasDeployed = relPath in previouslyDeployed
                    if (wasDeployed && isSameFile(srcFile, dstFile)) {
                        dstFile.setLastModified(srcFile.lastModified())
                        continue
                    }
                    if (!wasDeployed || !isManagedCopy(managedRoot, relPath, dstFile)) {
                        keepOwnFile(ownFilesDir, relPath, dstFile)
                    }
                }
                dstFile.parentFile?.mkdirs()
                copyAtomic(srcFile, dstFile)
            }
        }

        writeDeployedTracker(primaryModRoot, desiredByRelPath.keys.toList())
    }

    private fun isManagedCopy(
        managedRoot: File,
        relPath: String,
        file: File,
    ): Boolean =
        managedRoot.listFiles().orEmpty().any { modDir ->
            modDir.isDirectory && modDir.name != OWN_FILES_DIR_NAME &&
                resolveSafeChild(modDir, relPath)?.let { it.isFile && isSameFile(it, file) } == true
        }

    private fun isSameFile(
        first: File,
        second: File,
    ): Boolean {
        var remaining = first.length()
        if (remaining != second.length()) return false
        if (first.lastModified() == second.lastModified()) return true
        val firstBuffer = ByteArray(COMPARE_BUFFER_BYTES)
        val secondBuffer = ByteArray(COMPARE_BUFFER_BYTES)
        DataInputStream(first.inputStream()).use { firstInput ->
            DataInputStream(second.inputStream()).use { secondInput ->
                while (remaining > 0L) {
                    val size = minOf(remaining, COMPARE_BUFFER_BYTES.toLong()).toInt()
                    firstInput.readFully(firstBuffer, 0, size)
                    secondInput.readFully(secondBuffer, 0, size)
                    if (!firstBuffer.contentEquals(secondBuffer)) return false
                    remaining -= size
                }
            }
        }
        return true
    }

    private fun keepOwnFile(
        ownFilesDir: File,
        relPath: String,
        file: File,
    ) {
        val kept = File(ownFilesDir, relPath)
        kept.parentFile?.mkdirs()
        if (kept.exists()) {
            moveFile(kept, generateSequence(2) { it + 1 }.map { File(kept.path + ".$it") }.first { !it.exists() })
        }
        moveFile(file, kept)
    }

    private fun restoreOwnFile(
        ownFilesDir: File,
        relPath: String,
        file: File,
    ) {
        val kept = File(ownFilesDir, relPath)
        if (!kept.isFile || file.exists()) return
        file.parentFile?.mkdirs()
        moveFile(kept, file)
        pruneEmptyParents(kept.parentFile, ownFilesDir)
    }

    private fun moveFile(
        source: File,
        target: File,
    ) {
        if (source.renameTo(target)) return
        source.copyTo(target)
        source.delete()
    }

    private fun extractModArchive(
        inputStream: InputStream,
        stagingDir: File,
        normTitleId: String,
    ): Triple<ThreeDsModKind, List<String>, Long> {
        val unpackedDir = File(stagingDir, UNPACKED_DIR_NAME).apply { mkdirs() }
        val rawEntries = mutableListOf<Pair<String, File>>()
        var totalBytes = 0L
        var entryCount = 0

        ZipInputStream(inputStream.buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                entryCount++
                if (entryCount > MAX_ARCHIVE_ENTRIES) {
                    throw IOException("Mod archive contains too many files (limit $MAX_ARCHIVE_ENTRIES)")
                }
                val cleanName = sanitizeZipEntryPath(entry.name)
                if (cleanName == null) {
                    zis.closeEntry()
                    continue
                }
                val unpacked = File(unpackedDir, rawEntries.size.toString())
                totalBytes += copyBounded(zis, unpacked, MAX_ARCHIVE_BYTES - totalBytes, "Mod archive")
                rawEntries.add(cleanName to unpacked)
                zis.closeEntry()
            }
        }

        if (rawEntries.isEmpty()) {
            throw IllegalArgumentException("Mod archive is empty")
        }

        val normalizedEntries = normalizeArchiveEntries(rawEntries, normTitleId)
        if (normalizedEntries.isEmpty()) {
            throw IllegalArgumentException(
                "No 3DS exefs/romfs or .ips/.bps mod files found inside archive",
            )
        }

        val writtenPaths = mutableListOf<String>()
        var writtenBytes = 0L
        for ((relPath, unpacked) in normalizedEntries) {
            val outFile =
                resolveSafeChild(stagingDir, relPath)
                    ?: throw IOException("Unsafe mod path: $relPath")
            outFile.parentFile?.mkdirs()
            moveFile(unpacked, outFile)
            writtenPaths.add(relPath)
            writtenBytes += outFile.length()
        }
        unpackedDir.deleteRecursively()

        return Triple(ThreeDsModKind.MOD_ARCHIVE, writtenPaths, writtenBytes)
    }

    internal fun <T> normalizeArchiveEntries(
        rawEntries: List<Pair<String, T>>,
        normTitleId: String,
    ): List<Pair<String, T>> {
        var stripped =
            rawEntries.mapNotNull { (path, content) ->
                val unwrapped = unwrapKnownPrefixes(path, normTitleId)
                if (unwrapped.isEmpty()) null else unwrapped to content
            }

        val firstSegments = stripped.map { it.first.substringBefore('/') }.toSet()
        val allHaveSlash = stripped.all { it.first.contains('/') }
        if (allHaveSlash && firstSegments.size == 1 && firstSegments.first().lowercase(Locale.ROOT) !in setOf("exefs", "romfs")) {
            val prefix = "${firstSegments.first()}/"
            val candidate = stripped.map { it.first.removePrefix(prefix) to it.second }
            if (candidate.any { isRecognizedModEntry(it.first) }) {
                stripped = candidate
            }
        }

        val result = LinkedHashMap<String, T>()
        val looseIps = mutableListOf<Pair<String, T>>()
        val looseBps = mutableListOf<Pair<String, T>>()

        for ((relPath, content) in stripped) {
            val lower = relPath.lowercase(Locale.ROOT)
            when {
                lower.startsWith("exefs/") -> {
                    val sub = relPath.substring("exefs/".length)
                    if (sub.isNotEmpty()) {
                        val subLower = sub.lowercase(Locale.ROOT)
                        if (!sub.contains('/') && subLower.endsWith(".ips") && subLower != "code.ips") {
                            looseIps.add("exefs/$sub" to content)
                        } else if (!sub.contains('/') && subLower.endsWith(".bps") && subLower != "code.bps") {
                            looseBps.add("exefs/$sub" to content)
                        } else {
                            result["exefs/$sub"] = content
                        }
                    }
                }
                lower.startsWith("romfs/") -> {
                    val sub = relPath.substring("romfs/".length)
                    if (sub.isNotEmpty()) {
                        result["romfs/$sub"] = content
                    }
                }
                !relPath.contains('/') && lower in KNOWN_EXEFS_ROOT_FILES -> {
                    result["exefs/$lower"] = content
                }
                !relPath.contains('/') && lower.endsWith(".ips") -> {
                    looseIps.add(relPath to content)
                }
                !relPath.contains('/') && lower.endsWith(".bps") -> {
                    looseBps.add(relPath to content)
                }
            }
        }

        if ("exefs/code.ips" !in result && looseIps.size == 1) {
            result["exefs/code.ips"] = looseIps.first().second
        }
        if ("exefs/code.bps" !in result && looseBps.size == 1) {
            result["exefs/code.bps"] = looseBps.first().second
        }

        return result.entries.map { it.key to it.value }
    }

    private fun unwrapKnownPrefixes(
        path: String,
        normTitleId: String,
    ): String {
        val segments = path.split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return ""
        val titleIdx =
            segments.indexOfFirst { seg ->
                seg.equals(normTitleId, ignoreCase = true) || TITLE_ID_REGEX.matches(seg)
            }
        if (titleIdx >= 0 && titleIdx + 1 < segments.size) {
            return segments.subList(titleIdx + 1, segments.size).joinToString("/")
        }
        return segments.joinToString("/")
    }

    private fun isRecognizedModEntry(relPath: String): Boolean {
        val lower = relPath.lowercase(Locale.ROOT)
        return lower.startsWith("exefs/") ||
            lower.startsWith("romfs/") ||
            (!relPath.contains('/') && (lower in KNOWN_EXEFS_ROOT_FILES || lower.endsWith(".ips") || lower.endsWith(".bps")))
    }

    internal fun sanitizeZipEntryPath(rawEntryName: String): String? {
        val normalized = rawEntryName.replace('\\', '/').trim('/')
        if (normalized.isEmpty()) return null
        val segments = normalized.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." || it.contains(':') || it.startsWith("__MACOSX") }) {
            return null
        }
        if (segments.last().equals(".DS_Store", ignoreCase = true)) return null
        return segments.joinToString("/")
    }

    private fun resolveSafeChild(
        rootDir: File,
        relativePath: String,
    ): File? {
        val clean = sanitizeZipEntryPath(relativePath) ?: return null
        val rootCanonical = runCatching { rootDir.canonicalFile }.getOrNull() ?: return null
        val childCanonical = runCatching { File(rootCanonical, clean).canonicalFile }.getOrNull() ?: return null
        val rootPrefix = rootCanonical.path.trimEnd(File.separatorChar) + File.separatorChar
        return if (childCanonical.path.startsWith(rootPrefix)) childCanonical else null
    }

    private fun copyBounded(
        inputStream: InputStream,
        target: File,
        maxBytes: Long,
        label: String,
    ): Long {
        var total = 0L
        target.outputStream().use { out ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = inputStream.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IOException("$label exceeds maximum supported size")
                }
                out.write(buf, 0, read)
            }
        }
        return total
    }

    private fun normalizeTitleId(titleId: String?): String? {
        return titleId?.trim()?.uppercase(Locale.ROOT)?.takeIf { TITLE_ID_REGEX.matches(it) }
    }

    private fun primaryModRootDir(
        savesDir: File,
        normTitleId: String,
        coreId: CoreID?,
    ): File {
        val primaryUserDir = ThreeDsCheatSync.resolveUserDirs(savesDir, coreId).first()
        return File(File(primaryUserDir, MODS_SUBDIR), normTitleId)
    }

    private fun allModRootDirs(
        savesDir: File,
        normTitleId: String,
        coreId: CoreID?,
    ): List<File> {
        return ThreeDsCheatSync.resolveUserDirs(savesDir, coreId).map { userDir ->
            File(File(userDir, MODS_SUBDIR), normTitleId)
        }
    }

    private fun readManifest(primaryModRoot: File): List<ManagedModRecord> {
        val manifestFile = File(File(primaryModRoot, MANAGED_DIR_NAME), MANIFEST_FILE_NAME)
        if (!manifestFile.isFile) return emptyList()
        return runCatching {
            val lines = manifestFile.readLines(Charsets.UTF_8)
            if (lines.firstOrNull() != MANIFEST_HEADER) return@runCatching emptyList()
            buildList {
                for (i in 1 until lines.size) {
                    val parts = lines[i].split('\t')
                    if (parts.size < 6) continue
                    val id = parts[0].takeIf { it.isNotBlank() } ?: continue
                    val kind =
                        runCatching { ThreeDsModKind.valueOf(parts[1]) }
                            .getOrDefault(ThreeDsModKind.EXEFS_PATCH)
                    val enabled = parts[2].toBooleanStrictOrNull() ?: true
                    val totalBytes = parts[3].toLongOrNull() ?: 0L
                    val displayName = parts[4].takeIf { it.isNotBlank() } ?: id
                    val paths = parts[5].split('|').filter { it.isNotBlank() }
                    if (paths.isNotEmpty()) {
                        add(ManagedModRecord(id, displayName, kind, enabled, totalBytes, paths))
                    }
                }
            }
        }.onFailure {
            Timber.w(it, "Failed to read 3DS mod manifest at %s", manifestFile.absolutePath)
        }.getOrDefault(emptyList())
    }

    private fun writeManifest(
        primaryModRoot: File,
        records: List<ManagedModRecord>,
    ) {
        val managedDir = File(primaryModRoot, MANAGED_DIR_NAME).apply { mkdirs() }
        val manifestFile = File(managedDir, MANIFEST_FILE_NAME)
        val tmp = File(managedDir, "$MANIFEST_FILE_NAME.tmp")
        tmp.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(MANIFEST_HEADER)
            writer.newLine()
            for (record in records) {
                val safeName = record.displayName.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
                val safePaths =
                    record.relativePaths
                        .map { it.replace('\t', ' ').replace('|', '_') }
                        .joinToString("|")
                writer.write(
                    listOf(
                        record.id,
                        record.kind.name,
                        record.enabled.toString(),
                        record.totalBytes.toString(),
                        safeName,
                        safePaths,
                    ).joinToString("\t"),
                )
                writer.newLine()
            }
        }
        if (!tmp.renameTo(manifestFile)) {
            tmp.copyTo(manifestFile, overwrite = true)
            tmp.delete()
        }
    }

    private fun readDeployedTracker(primaryModRoot: File): List<String> {
        val tracker = File(File(primaryModRoot, MANAGED_DIR_NAME), DEPLOYED_TRACKER_FILE)
        if (!tracker.isFile) return emptyList()
        return runCatching { tracker.readLines(Charsets.UTF_8).filter { it.isNotBlank() } }.getOrDefault(emptyList())
    }

    private fun writeDeployedTracker(
        primaryModRoot: File,
        relPaths: List<String>,
    ) {
        val managedDir = File(primaryModRoot, MANAGED_DIR_NAME)
        val tracker = File(managedDir, DEPLOYED_TRACKER_FILE)
        if (relPaths.isEmpty()) {
            if (tracker.isFile) tracker.delete()
            return
        }
        managedDir.mkdirs()
        val tmp = File(managedDir, "$DEPLOYED_TRACKER_FILE.tmp")
        tmp.writeText(relPaths.joinToString("\n"), Charsets.UTF_8)
        if (!tmp.renameTo(tracker)) {
            tmp.copyTo(tracker, overwrite = true)
            tmp.delete()
        }
    }

    private fun copyAtomic(
        src: File,
        dst: File,
    ) {
        val tmp = File(dst.parentFile, "${dst.name}.tmp")
        try {
            src.copyTo(tmp, overwrite = true)
            tmp.setLastModified(src.lastModified())
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
            }
        } finally {
            tmp.delete()
        }
    }

    private fun pruneEmptyParents(
        dir: File?,
        stopAt: File,
    ) {
        var current = dir
        val stopPath = runCatching { stopAt.canonicalPath }.getOrNull() ?: return
        while (current != null) {
            val curPath = runCatching { current.canonicalPath }.getOrNull() ?: break
            if (curPath == stopPath || !curPath.startsWith(stopPath)) break
            val children = current.listFiles()
            if (children != null && children.isEmpty()) {
                current.delete()
                current = current.parentFile
            } else {
                break
            }
        }
    }
}
