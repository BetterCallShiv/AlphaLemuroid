package com.swordfish.lemuroid.lib.threeds

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.extractAllForUri
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID

class ThreeDsNandManager internal constructor(
    private val savesDirProvider: () -> File,
) {
    constructor(directoriesManager: DirectoriesManager) : this(
        { directoriesManager.getSavesDirectory() },
    )
    enum class KeyboardReadiness {
        READY,
        MISSING_SHARED_FONT,
        ENCRYPTED_DUMP,
        NOT_INSTALLED,
    }

    data class NandStatus(
        val readiness: KeyboardReadiness,
        val keyboardRegions: List<String>,
        val hasSharedFontArchive: Boolean,
        val hasLegacySharedFont: Boolean,
        val hasConfigSavefile: Boolean,
        val hasEncryptedKeyboardContent: Boolean,
        val hasConsoleUniqueData: Boolean,
        val hasClearableSystemFiles: Boolean,
    ) {
        val hasAnySharedFont: Boolean
            get() = hasSharedFontArchive || hasLegacySharedFont

        val hasAnyKeyboardTitle: Boolean
            get() = keyboardRegions.isNotEmpty()
    }

    sealed class ImportResult {
        data class Success(
            val importedFileCount: Int,
            val skippedExistingSaveFiles: Int,
            val status: NandStatus,
        ) : ImportResult()

        data object NoValidFiles : ImportResult()

        data object BlockedByActiveGame : ImportResult()

        data class Failure(val message: String) : ImportResult()
    }

    suspend fun inspectStatusAsync(): NandStatus =
        withContext(Dispatchers.IO) {
            inspectStatus()
        }

    fun inspectStatus(): NandStatus = inspectStatus(savesDirProvider())

    internal fun inspectStatus(savesDir: File): NandStatus {
        val azaharDir = File(savesDir, AZAHAR_USER_DIR)
        val citraDir = File(savesDir, CITRA_USER_DIR)

        val roots = listOf(azaharDir, citraDir).filter { it.exists() }
        val detectedRegions = linkedSetOf<String>()
        var hasEncryptedKeyboard = false

        roots.forEach { root ->
            val swkbdBase = findChildIgnoreCase(File(root, "nand/$SYSTEM_ID/title"), TITLE_HIGH_APPLET)
            if (swkbdBase != null && swkbdBase.isDirectory) {
                SWKBD_TID_TO_REGION.forEach { (tidLow, regionLabel) ->
                    val titleDir = findChildIgnoreCase(swkbdBase, tidLow)
                    val contentDir = titleDir?.let { findChildIgnoreCase(it, "content") }
                    val appFiles =
                        contentDir
                            ?.listFiles()
                            ?.filter { it.isFile && it.extension.lowercase(Locale.US) in NCCH_CONTENT_EXTENSIONS }
                            .orEmpty()
                    if (appFiles.isNotEmpty()) {
                        detectedRegions.add(regionLabel)
                        if (appFiles.any { isPlainEncryptedNcch(it) }) {
                            hasEncryptedKeyboard = true
                        }
                    }
                }
            }
        }

        val hasSharedFontArchive =
            roots.any { root ->
                val sysDataTitleBase = findChildIgnoreCase(File(root, "nand/$SYSTEM_ID/title"), TITLE_HIGH_SYSDATA_ARCHIVE)
                sysDataTitleBase != null &&
                    SHARED_FONT_TID_LOWS.any { tidLow ->
                        val contentDir = findChildIgnoreCase(sysDataTitleBase, tidLow)?.let { findChildIgnoreCase(it, "content") }
                        contentDir?.listFiles()?.any {
                            it.isFile &&
                                it.extension.lowercase(Locale.US) in NCCH_CONTENT_EXTENSIONS &&
                                !isPlainEncryptedNcch(it)
                        } == true
                    }
            }

        val hasLegacySharedFont =
            roots.any { root ->
                val sysDataDir = findChildIgnoreCase(root, "sysdata")
                val file = sysDataDir?.let { findChildIgnoreCase(it, "shared_font.bin") }
                file != null && file.isFile && file.length() > 0L
            }

        val hasConsoleUniqueData =
            roots.any { root ->
                val secureInfo = File(root, "nand/rw/sys/SecureInfo_A")
                val otp = File(root, "sysdata/otp.bin")
                secureInfo.isFile || otp.isFile
            }

        val hasConfigSavefile =
            roots.any { root ->
                File(root, ThreeDsConfigManager.CONFIG_RELATIVE_PATH).isFile
            }

        val hasClearableSystemFiles =
            roots.any { root ->
                hasImportedSystemFiles(root)
            }

        val readiness =
            when {
                detectedRegions.isEmpty() -> KeyboardReadiness.NOT_INSTALLED
                hasEncryptedKeyboard -> KeyboardReadiness.ENCRYPTED_DUMP
                !hasSharedFontArchive && !hasLegacySharedFont -> KeyboardReadiness.MISSING_SHARED_FONT
                else -> KeyboardReadiness.READY
            }

        return NandStatus(
            readiness = readiness,
            keyboardRegions = detectedRegions.toList(),
            hasSharedFontArchive = hasSharedFontArchive,
            hasLegacySharedFont = hasLegacySharedFont,
            hasConfigSavefile = hasConfigSavefile,
            hasEncryptedKeyboardContent = hasEncryptedKeyboard,
            hasConsoleUniqueData = hasConsoleUniqueData,
            hasClearableSystemFiles = hasClearableSystemFiles,
        )
    }

    suspend fun containsSystemFiles(
        context: Context,
        archiveUri: Uri,
    ): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                when (ExternalStorageHelper.getArchiveFormat(context, archiveUri, "")) {
                    ArchiveFormat.ZIP ->
                        context.openUriInputStream(archiveUri)?.toBufferedZipInputStream()?.use { zip ->
                            generateSequence { zip.nextEntry }.any { isSystemFileEntry(it.name, it.isDirectory) }
                        } ?: false
                    ArchiveFormat.SEVEN_ZIP -> {
                        LibretroDroidSevenZipBackend.ensureRegistered()
                        LibretroDroidSevenZipBackend.listEntriesForUri(context, archiveUri).orEmpty()
                            .any { isSystemFileEntry(it.name, it.isDirectory) }
                    }
                    null -> false
                }
            }.getOrDefault(false)
        }

    private fun isSystemFileEntry(
        entryName: String,
        isDirectory: Boolean,
    ): Boolean = !isDirectory && ThreeDsNandPathNormalizer.normalizeRelativePath(entryName) != null

    suspend fun importFromUris(
        context: Context,
        uris: List<Uri>,
        isBlockedByActiveGame: Boolean = false,
    ): ImportResult =
        withContext(Dispatchers.IO) {
            if (isBlockedByActiveGame) {
                return@withContext ImportResult.BlockedByActiveGame
            }
            if (uris.isEmpty()) {
                return@withContext ImportResult.NoValidFiles
            }

            val savesDir = savesDirProvider().apply { mkdirs() }
            pruneStaleStagingDirs(savesDir)
            val stagingDir = File(savesDir, "$STAGING_DIR_PREFIX${UUID.randomUUID()}")
            stagingDir.mkdirs()

            try {
                var stagedFiles = 0
                var totalBytes = 0L

                for (uri in uris) {
                    val displayName =
                        runCatching { DocumentFile.fromSingleUri(context, uri)?.name }.getOrNull()
                            ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast('\\')
                            ?: "file"
                    val archiveFormat = ExternalStorageHelper.getArchiveFormat(context, uri, displayName)
                    val delta =
                        when (archiveFormat) {
                            ArchiveFormat.ZIP -> stageZipUri(context, uri, stagingDir, stagedFiles, totalBytes)
                            ArchiveFormat.SEVEN_ZIP -> stageSevenZipUri(context, uri, stagingDir, stagedFiles, totalBytes)
                            null -> stageSingleFileUri(context, uri, displayName, stagingDir, stagedFiles, totalBytes)
                        }
                    stagedFiles += delta.first
                    totalBytes += delta.second
                }

                if (stagedFiles == 0) {
                    return@withContext ImportResult.NoValidFiles
                }

                val targetRoot = File(savesDir, AZAHAR_USER_DIR)
                val (installedCount, skippedSaveCount) = commitStagedTree(stagingDir, targetRoot)
                if (installedCount == 0 && skippedSaveCount == 0) {
                    return@withContext ImportResult.NoValidFiles
                }
                ImportResult.Success(
                    importedFileCount = installedCount,
                    skippedExistingSaveFiles = skippedSaveCount,
                    status = inspectStatus(),
                )
            } catch (e: Throwable) {
                Timber.e(e, "Failed importing 3DS NAND/sysdata from URIs")
                ImportResult.Failure(e.message ?: "Failed importing 3DS system files.")
            } finally {
                stagingDir.deleteRecursively()
            }
        }

    suspend fun importFromFolderUri(
        context: Context,
        treeUri: Uri,
        isBlockedByActiveGame: Boolean = false,
    ): ImportResult =
        withContext(Dispatchers.IO) {
            if (isBlockedByActiveGame) {
                return@withContext ImportResult.BlockedByActiveGame
            }

            val sourceDoc =
                DocumentFile.fromTreeUri(context, treeUri)
                    ?: return@withContext ImportResult.Failure("Could not open selected folder.")

            val savesDir = savesDirProvider().apply { mkdirs() }
            pruneStaleStagingDirs(savesDir)
            val stagingDir = File(savesDir, "$STAGING_DIR_PREFIX${UUID.randomUUID()}")
            stagingDir.mkdirs()

            try {
                var stagedFiles = 0
                var totalBytes = 0L
                val rootPrefix = sourceDoc.name?.takeIf { it.isNotBlank() }

                fun walkTree(
                    doc: DocumentFile,
                    relSegments: List<String>,
                    depth: Int,
                ) {
                    if (depth > MAX_TREE_DEPTH || stagedFiles >= MAX_IMPORT_ENTRIES) return
                    doc.listFiles().forEach { child ->
                        if (stagedFiles >= MAX_IMPORT_ENTRIES) return
                        val name = child.name ?: return@forEach
                        if (name.contains("..") || name.contains('/') || name.contains('\\')) return@forEach
                        val nextSegments = relSegments + name
                        if (child.isDirectory) {
                            walkTree(child, nextSegments, depth + 1)
                        } else if (child.isFile) {
                            val rawPath =
                                if (rootPrefix != null) {
                                    (listOf(rootPrefix) + nextSegments).joinToString("/")
                                } else {
                                    nextSegments.joinToString("/")
                                }
                            val normalized = ThreeDsNandPathNormalizer.normalizeRelativePath(rawPath) ?: return@forEach
                            val destFile = resolveSafeChild(stagingDir, normalized) ?: return@forEach
                            val writtenBytes =
                                context.contentResolver.openInputStream(child.uri)?.use { input ->
                                    copyBounded(input, destFile, MAX_SINGLE_FILE_BYTES, MAX_TOTAL_BYTES - totalBytes)
                                } ?: return@forEach
                            stagedFiles++
                            totalBytes += writtenBytes
                        }
                    }
                }

                walkTree(sourceDoc, emptyList(), 0)

                if (stagedFiles == 0) {
                    return@withContext ImportResult.NoValidFiles
                }

                val targetRoot = File(savesDir, AZAHAR_USER_DIR)
                val (installedCount, skippedSaveCount) = commitStagedTree(stagingDir, targetRoot)
                if (installedCount == 0 && skippedSaveCount == 0) {
                    return@withContext ImportResult.NoValidFiles
                }
                ImportResult.Success(
                    importedFileCount = installedCount,
                    skippedExistingSaveFiles = skippedSaveCount,
                    status = inspectStatus(),
                )
            } catch (e: Throwable) {
                Timber.e(e, "Failed importing 3DS NAND/sysdata folder")
                ImportResult.Failure(e.message ?: "Failed importing 3DS system folder.")
            } finally {
                stagingDir.deleteRecursively()
            }
        }

    suspend fun clearImportedSystemFiles(
        isBlockedByActiveGame: Boolean = false,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (isBlockedByActiveGame) return@withContext false
            clearImportedSystemFiles(savesDirProvider())
        }

    internal fun clearImportedSystemFiles(savesDir: File): Boolean {
        var allOk = true
        listOf(AZAHAR_USER_DIR, CITRA_USER_DIR).forEach { dirName ->
            val root = File(savesDir, dirName)
            if (!root.exists()) return@forEach
            systemClearTargets(root).forEach { target ->
                if (target.exists() && !target.deleteRecursively()) {
                    allOk = false
                }
            }
        }
        return allOk
    }

    private fun systemClearTargets(root: File): List<File> =
        listOf(
            File(root, "nand/$SYSTEM_ID/title"),
            File(root, "nand/$SYSTEM_ID/dbs"),
            File(root, "nand/rw"),
            File(root, "nand/private"),
            File(root, "sysdata"),
        )

    private fun pruneStaleStagingDirs(savesDir: File) {
        savesDir.listFiles()?.forEach { child ->
            if (child.isDirectory && child.name.startsWith(STAGING_DIR_PREFIX)) {
                child.deleteRecursively()
            }
        }
    }

    private fun stageZipUri(
        context: Context,
        uri: Uri,
        stagingDir: File,
        currentFiles: Int,
        currentBytes: Long,
    ): Pair<Int, Long> {
        var addedFiles = 0
        var addedBytes = 0L
        val buffer = ByteArray(DEFAULT_COPY_BUFFER_BYTES)

        context.openUriInputStream(uri)?.toBufferedZipInputStream()?.use { zip ->
            while (currentFiles + addedFiles < MAX_IMPORT_ENTRIES) {
                val entry = zip.nextEntry ?: break
                try {
                    if (entry.isDirectory) continue
                    val normalized = ThreeDsNandPathNormalizer.normalizeRelativePath(entry.name) ?: continue
                    val destFile = resolveSafeChild(stagingDir, normalized) ?: continue
                    val remaining = MAX_TOTAL_BYTES - (currentBytes + addedBytes)
                    val written = copyBounded(zip, destFile, MAX_SINGLE_FILE_BYTES, remaining, buffer)
                    addedFiles++
                    addedBytes += written
                } finally {
                    zip.closeEntry()
                }
            }
        }
        return addedFiles to addedBytes
    }

    private fun stageSevenZipUri(
        context: Context,
        uri: Uri,
        stagingDir: File,
        currentFiles: Int,
        currentBytes: Long,
    ): Pair<Int, Long> {
        LibretroDroidSevenZipBackend.ensureRegistered()
        val entries = LibretroDroidSevenZipBackend.listEntriesForUri(context, uri).orEmpty()
        if (entries.isEmpty()) return 0 to 0L

        val mappedByRawLower = HashMap<String, String>()
        val ignoredEntries = HashSet<String>()

        var plannedNewFiles = 0
        var plannedBytes = 0L

        entries.forEach { entry ->
            if (entry.isDirectory) return@forEach
            val normalized = ThreeDsNandPathNormalizer.normalizeRelativePath(entry.name)
            if (normalized == null || entry.size < 0L || entry.size > MAX_SINGLE_FILE_BYTES) {
                ignoredEntries.add(entry.name)
            } else {
                plannedNewFiles++
                plannedBytes += entry.size
                if (currentFiles + plannedNewFiles > MAX_IMPORT_ENTRIES || currentBytes + plannedBytes > MAX_TOTAL_BYTES) {
                    throw IllegalStateException("3DS archive exceeds import size limit.")
                }
                mappedByRawLower[entry.name.replace('\\', '/').trimStart('/').lowercase(Locale.US)] = normalized
            }
        }

        if (mappedByRawLower.isEmpty()) {
            return 0 to 0L
        }

        val rawStageDir = File(stagingDir, ".raw_7z_${UUID.randomUUID()}").apply { mkdirs() }
        var addedFiles = 0
        var addedBytes = 0L

        try {
            val extractedRelPaths =
                LibretroDroidSevenZipBackend.extractAllForUri(
                    context = context,
                    uri = uri,
                    destDir = rawStageDir,
                    ignoredEntries = ignoredEntries,
                ).orEmpty()

            extractedRelPaths.forEach { relPath ->
                if (currentFiles + addedFiles >= MAX_IMPORT_ENTRIES) return@forEach
                val rawFile = resolveSafeChild(rawStageDir, relPath) ?: return@forEach
                if (!rawFile.isFile) return@forEach
                val normalized =
                    mappedByRawLower[relPath.replace('\\', '/').trimStart('/').lowercase(Locale.US)]
                        ?: ThreeDsNandPathNormalizer.normalizeRelativePath(relPath)
                        ?: return@forEach
                val fileLength = rawFile.length()
                if (fileLength > MAX_SINGLE_FILE_BYTES || currentBytes + addedBytes + fileLength > MAX_TOTAL_BYTES) {
                    throw IllegalStateException("3DS archive exceeds import size limit.")
                }
                val destFile = resolveSafeChild(stagingDir, normalized) ?: return@forEach
                moveOrCopyFile(rawFile, destFile)
                addedFiles++
                addedBytes += fileLength
            }
        } finally {
            rawStageDir.deleteRecursively()
        }

        return addedFiles to addedBytes
    }

    private fun stageSingleFileUri(
        context: Context,
        uri: Uri,
        displayName: String,
        stagingDir: File,
        currentFiles: Int,
        currentBytes: Long,
    ): Pair<Int, Long> {
        if (currentFiles >= MAX_IMPORT_ENTRIES) return 0 to 0L
        val normalized = ThreeDsNandPathNormalizer.normalizeRelativePath(displayName) ?: return 0 to 0L
        val destFile = resolveSafeChild(stagingDir, normalized) ?: return 0 to 0L
        val remaining = MAX_TOTAL_BYTES - currentBytes
        val written =
            context.openUriInputStream(uri)?.use { input ->
                copyBounded(input, destFile, MAX_SINGLE_FILE_BYTES, remaining)
            } ?: return 0 to 0L
        return 1 to written
    }

    internal fun commitStagedTree(
        stagingDir: File,
        targetRoot: File,
    ): Pair<Int, Int> {
        var installed = 0
        var skippedExistingSave = 0
        val canonicalStage = stagingDir.canonicalFile
        val prefix = canonicalStage.path.trimEnd(File.separatorChar) + File.separator

        stagingDir
            .walkTopDown()
            .filter { it.isFile }
            .forEach { stagedFile ->
                val canonicalFile = stagedFile.canonicalFile
                if (!canonicalFile.path.startsWith(prefix)) return@forEach
                val relPath = canonicalFile.path.removePrefix(prefix).replace('\\', '/')
                if (!relPath.startsWith("nand/") && !relPath.startsWith("sysdata/")) return@forEach

                val destFile = resolveSafeChild(targetRoot, relPath) ?: return@forEach
                val isSaveData = relPath.startsWith("nand/data/")
                if (isSaveData && destFile.exists() && destFile.length() > 0L) {
                    skippedExistingSave++
                    return@forEach
                }

                val citraSiblingFile =
                    targetRoot.parentFile?.let { savesDir ->
                        val citraRoot = File(savesDir, CITRA_USER_DIR)
                        if (citraRoot.isDirectory) resolveSafeChild(citraRoot, relPath) else null
                    }?.takeIf { !isSaveData && it.isFile }

                if (citraSiblingFile != null) {
                    copyFileAtomically(stagedFile, citraSiblingFile)
                }
                installFileAtomically(stagedFile, destFile)
                installed++
            }

        return installed to skippedExistingSave
    }

    private fun copyFileAtomically(
        srcFile: File,
        destFile: File,
    ) {
        destFile.parentFile?.mkdirs()
        val tempFile = File(destFile.parentFile, "${destFile.name}.part")
        tempFile.safeDelete()
        FileInputStream(srcFile).use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }
        if (!tempFile.renameTo(destFile)) {
            if (destFile.exists()) {
                destFile.safeDelete()
            }
            if (!tempFile.renameTo(destFile)) {
                FileInputStream(tempFile).use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                tempFile.safeDelete()
            }
        }
    }

    private fun installFileAtomically(
        srcFile: File,
        destFile: File,
    ) {
        destFile.parentFile?.mkdirs()
        val tempFile = File(destFile.parentFile, "${destFile.name}.part")
        tempFile.safeDelete()
        if (!srcFile.renameTo(tempFile)) {
            FileInputStream(srcFile).use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
        }
        if (destFile.exists()) {
            destFile.safeDelete()
        }
        if (!tempFile.renameTo(destFile)) {
            FileInputStream(tempFile).use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            tempFile.safeDelete()
        }
    }

    private fun moveOrCopyFile(
        srcFile: File,
        destFile: File,
    ) {
        destFile.parentFile?.mkdirs()
        if (destFile.exists()) {
            destFile.safeDelete()
        }
        if (!srcFile.renameTo(destFile)) {
            FileInputStream(srcFile).use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
        }
    }

    private fun copyBounded(
        input: InputStream,
        destFile: File,
        maxFileBytes: Long,
        maxRemainingTotalBytes: Long,
        buffer: ByteArray = ByteArray(DEFAULT_COPY_BUFFER_BYTES),
    ): Long {
        destFile.parentFile?.mkdirs()
        var total = 0L
        FileOutputStream(destFile).use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxFileBytes || total > maxRemainingTotalBytes) {
                    destFile.safeDelete()
                    throw IllegalStateException("3DS system files exceed maximum import size limit.")
                }
                output.write(buffer, 0, read)
            }
        }
        return total
    }

    private fun resolveSafeChild(
        rootDir: File,
        relativePath: String,
    ): File? {
        val canonicalRoot = rootDir.canonicalFile
        val rootPrefix = canonicalRoot.path.trimEnd(File.separatorChar) + File.separator
        val candidate = File(canonicalRoot, relativePath).canonicalFile
        return if (candidate.path.startsWith(rootPrefix)) candidate else null
    }

    private fun hasAnyRegularFile(dir: File): Boolean =
        dir.exists() && dir.walkTopDown().any { it.isFile }

    private fun hasImportedSystemFiles(root: File): Boolean {
        val coreOwnedSysdataFiles = setOf("mcu.dat", "mac.txt")
        val hasImportedNandDirs =
            listOf(
                File(root, "nand/$SYSTEM_ID/title"),
                File(root, "nand/rw"),
                File(root, "nand/private"),
            ).any { hasAnyRegularFile(it) }
        val sysdataDir = File(root, "sysdata")
        val hasImportedSysdata =
            sysdataDir.exists() &&
                sysdataDir.walkTopDown().any {
                    it.isFile && it.name.lowercase(Locale.US) !in coreOwnedSysdataFiles
                }
        return hasImportedNandDirs || hasImportedSysdata
    }

    private fun findChildIgnoreCase(
        parent: File,
        name: String,
    ): File? {
        if (!parent.exists() || !parent.isDirectory) return null
        val exact = File(parent, name)
        if (exact.exists()) return exact
        return parent.listFiles()?.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }

    companion object {
        const val AZAHAR_USER_DIR = "Azahar"
        const val CITRA_USER_DIR = "Citra"
        const val SYSTEM_ID = "00000000000000000000000000000000"

        private const val TITLE_HIGH_APPLET = "00040030"
        private const val TITLE_HIGH_SYSDATA_ARCHIVE = "0004009b"

        private val SWKBD_TID_TO_REGION =
            linkedMapOf(
                "0000c802" to "USA",
                "0000d002" to "EUR",
                "0000c002" to "JPN / AUS",
                "0000d802" to "CHN",
                "0000de02" to "KOR",
                "0000e402" to "TWN",
            )

        private val SHARED_FONT_TID_LOWS =
            listOf(
                "00014002",
                "00014102",
                "00014202",
                "00014302",
            )

        private val NCCH_CONTENT_EXTENSIONS = setOf("app", "cxi", "zapp", "zcxi")

        private const val MAX_TREE_DEPTH = 12
        private const val MAX_IMPORT_ENTRIES = 16_384
        private const val MAX_SINGLE_FILE_BYTES = 512L * 1024L * 1024L
        private const val MAX_TOTAL_BYTES = 2L * 1024L * 1024L * 1024L
        private const val DEFAULT_COPY_BUFFER_BYTES = 32 * 1024
        private const val STAGING_DIR_PREFIX = ".tmp_3ds_import_"

        fun isPlainEncryptedNcch(file: File): Boolean {
            if (!file.isFile || file.length() < 0x190L) return false
            val header = ByteArray(0x190)
            val read =
                runCatching {
                    FileInputStream(file).use { it.read(header) }
                }.getOrDefault(-1)
            if (read < 0x190) return false
            val isNcch =
                header[0x100] == 'N'.code.toByte() &&
                    header[0x101] == 'C'.code.toByte() &&
                    header[0x102] == 'C'.code.toByte() &&
                    header[0x103] == 'H'.code.toByte()
            if (!isNcch) return false
            val flags = header[0x18F].toInt() and 0xFF
            return (flags and 0x04) == 0
        }
    }
}

object ThreeDsNandPathNormalizer {
    private val EXCLUDED_SEGMENTS =
        setOf("sdmc", "cache", "shaders", "states", "log", "config", "cheats", "icons")

    private val JUNK_FILE_NAMES =
        setOf(".ds_store", "thumbs.db", "desktop.ini")

    private val DIRECT_NAND_CHILDREN =
        setOf(ThreeDsNandManager.SYSTEM_ID, "data", "rw", "private")

    private val DIRECT_SYSTEM_ID_CHILDREN =
        setOf("title", "dbs")

    private val DIRECT_TITLE_HIGH_DIRS =
        setOf("00040030", "0004009b", "00040010", "00040130", "00040138")

    private val STANDALONE_SYSDATA_FILES =
        mapOf(
            "shared_font.bin" to "shared_font.bin",
            "keys.txt" to "keys.txt",
            "aes_keys.txt" to "aes_keys.txt",
            "boot9.bin" to "boot9.bin",
            "otp.bin" to "otp.bin",
            "sector0x96.bin" to "sector0x96.bin",
            "seeddb.bin" to "seeddb.bin",
            "mcu.dat" to "mcu.dat",
        )

    private val STANDALONE_NAND_UNIQUE_FILES =
        mapOf(
            "secureinfo_a" to "nand/rw/sys/SecureInfo_A",
            "localfriendcodeseed_b" to "nand/rw/sys/LocalFriendCodeSeed_B",
            "movable.sed" to "nand/private/movable.sed",
        )

    private val HEX_8_REGEX = Regex("^[0-9a-fA-F]{8}$")

    fun normalizeRelativePath(rawPath: String): String? {
        if (rawPath.isBlank() || rawPath.contains('\u0000') || rawPath.contains(':')) {
            return null
        }
        val segments =
            rawPath
                .replace('\\', '/')
                .split('/')
                .filter { it.isNotEmpty() }

        if (segments.isEmpty()) return null
        if (segments.any { it == "." || it == ".." }) return null
        if (segments.any { it.equals("__MACOSX", ignoreCase = true) }) return null
        if (segments.last().lowercase(Locale.US) in JUNK_FILE_NAMES) return null

        val lower = segments.map { it.lowercase(Locale.US) }

        val nandIdx = lower.indexOf("nand")
        val sysdataIdx = lower.indexOf("sysdata")
        val excludedIdx = lower.indexOfFirst { it in EXCLUDED_SEGMENTS }

        if (excludedIdx >= 0 &&
            (nandIdx < 0 || excludedIdx < nandIdx) &&
            (sysdataIdx < 0 || excludedIdx < sysdataIdx)
        ) {
            return null
        }

        if (nandIdx >= 0 && (sysdataIdx < 0 || nandIdx < sysdataIdx)) {
            val rest = segments.drop(nandIdx + 1)
            if (rest.isEmpty()) return null
            return normalizeNandSuffix(rest)
        }

        if (sysdataIdx >= 0) {
            val rest = segments.drop(sysdataIdx + 1)
            if (rest.isEmpty()) return null
            return "sysdata/${rest.joinToString("/")}"
        }

        val scanLimit = if (excludedIdx >= 0) excludedIdx else segments.size
        for (startIdx in 0 until scanLimit) {
            matchSubRoot(segments.drop(startIdx), allowShortTitles = startIdx <= 1)?.let { return it }
        }
        return null
    }

    private fun matchSubRoot(
        segments: List<String>,
        allowShortTitles: Boolean,
    ): String? {
        if (segments.isEmpty()) return null
        val firstLower = segments[0].lowercase(Locale.US)
        if (firstLower in EXCLUDED_SEGMENTS) return null

        if (segments.size >= 2 && firstLower in DIRECT_NAND_CHILDREN) {
            if (firstLower == ThreeDsNandManager.SYSTEM_ID || allowShortTitles) {
                return normalizeNandSuffix(segments)
            }
        }
        if (segments.size >= 2 && firstLower in DIRECT_SYSTEM_ID_CHILDREN) {
            val isValidTitleTree =
                firstLower == "title" && segments.size >= 3 && HEX_8_REGEX.matches(segments[1])
            val isValidDbsTree =
                firstLower == "dbs" && (allowShortTitles || segments.last().endsWith(".db", ignoreCase = true))
            if (isValidTitleTree || isValidDbsTree) {
                return normalizeNandSuffix(listOf(ThreeDsNandManager.SYSTEM_ID) + segments)
            }
        }
        if (segments.size >= 2 && firstLower in DIRECT_TITLE_HIGH_DIRS) {
            return normalizeNandSuffix(listOf(ThreeDsNandManager.SYSTEM_ID, "title") + segments)
        }
        if (segments.size == 1) {
            STANDALONE_SYSDATA_FILES[firstLower]?.let { return "sysdata/$it" }
            STANDALONE_NAND_UNIQUE_FILES[firstLower]?.let { return it }
        }
        return null
    }

    private fun normalizeNandSuffix(nandRelativeSegments: List<String>): String {
        val out = nandRelativeSegments.toMutableList()
        val firstLower = out[0].lowercase(Locale.US)
        if (firstLower == ThreeDsNandManager.SYSTEM_ID) {
            out[0] = ThreeDsNandManager.SYSTEM_ID
            if (out.size >= 2 && out[1].equals("title", ignoreCase = true)) {
                out[1] = "title"
                if (out.size >= 3 && HEX_8_REGEX.matches(out[2])) {
                    out[2] = out[2].lowercase(Locale.US)
                }
                if (out.size >= 4 && HEX_8_REGEX.matches(out[3])) {
                    out[3] = out[3].lowercase(Locale.US)
                }
                if (out.size >= 5 && out[4].equals("content", ignoreCase = true)) {
                    out[4] = "content"
                }
            } else if (out.size >= 2 && out[1].equals("dbs", ignoreCase = true)) {
                out[1] = "dbs"
            }
        } else if (firstLower == "data" || firstLower == "rw" || firstLower == "private") {
            out[0] = firstLower
            if (firstLower == "data" && out.size >= 2 && out[1].equals(ThreeDsNandManager.SYSTEM_ID, ignoreCase = true)) {
                out[1] = ThreeDsNandManager.SYSTEM_ID
                if (out.size >= 3 && out[2].equals("sysdata", ignoreCase = true)) {
                    out[2] = "sysdata"
                }
            } else if (firstLower == "rw" && out.size >= 2 && out[1].equals("sys", ignoreCase = true)) {
                out[1] = "sys"
            }
        }
        return "nand/${out.joinToString("/")}"
    }
}
