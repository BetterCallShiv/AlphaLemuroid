package com.swordfish.lemuroid.lib.bios

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.associateByNotNull
import com.swordfish.lemuroid.common.kotlin.detectArchiveFormat
import com.swordfish.lemuroid.common.kotlin.extractEntryForUri
import com.swordfish.lemuroid.common.kotlin.extractEntryToFile
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.common.kotlin.toStringCRC32
import com.swordfish.lemuroid.common.kotlin.writeToFile
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.zip.CRC32
import java.util.zip.ZipInputStream

class BiosManager(private val directoriesManager: DirectoriesManager) {
    private val crcLookup =
        SUPPORTED_BIOS.associateByNotNull { it.externalCRC32?.uppercase() } +
            SUPPORTED_BIOS.flatMap { bios -> bios.alternativeCRC32s.map { it.uppercase() to bios } }
    private val nameLookup: Map<String, Bios> =
        buildMap {
            SUPPORTED_BIOS.filterNot { it.matchByCRC32Only }.forEach { bios ->
                val canonicalName = bios.libretroFileName.substringAfterLast('/').lowercase()
                putIfAbsent(canonicalName, bios)
                bios.externalName?.lowercase()?.let { putIfAbsent(it, bios) }
                bios.externalAliases.forEach { alias -> putIfAbsent(alias.lowercase(), bios) }
            }
        }

    private val fileNameLookup = SUPPORTED_BIOS.associateBy { it.libretroFileName }

    fun getMissingBiosFiles(
        coreConfig: SystemCoreConfig,
        game: Game,
    ): List<String> {
        val regionalBiosFiles = coreConfig.regionalBIOSFiles
        val systemDir = directoriesManager.getSystemDirectory()
        val ps2BiosFiles = lazy { Ps2Bios.findInstalled(systemDir) }

        val matchedRegions = extractRegionKeys(game.title, game.fileName, regionalBiosFiles.keys)
        Timber.d("Matched regional keys for ${game.title}: $matchedRegions")

        val missingRegionalFiles =
            when {
                regionalBiosFiles.isEmpty() -> emptyList()
                matchedRegions.size == 1 -> {
                    val fileName = regionalBiosFiles.getValue(matchedRegions.first())
                    if (File(systemDir, fileName).exists()) emptyList() else listOf(fileName)
                }
                else -> {
                    val candidateKeys = matchedRegions.ifEmpty { regionalBiosFiles.keys }
                    val candidates = candidateKeys.mapNotNull { regionalBiosFiles[it] }.distinct()
                    if (candidates.any { File(systemDir, it).exists() }) {
                        emptyList()
                    } else if (candidates.size > 1) {
                        listOf(candidates.joinToString(" / "))
                    } else {
                        candidates
                    }
                }
            }

        val missingDirectFiles =
            coreConfig.requiredBIOSFiles
                .filter { !isBiosPresent(systemDir, it, ps2BiosFiles) }

        val missingAlternativeGroups =
            coreConfig.alternativeBIOSFiles
                .filter { group -> group.none { isBiosPresent(systemDir, it, ps2BiosFiles) } }
                .map { it.joinToString(" / ") }

        return missingDirectFiles + missingRegionalFiles + missingAlternativeGroups
    }

    fun findPs2BiosName(game: Game): String? {
        val installed = Ps2Bios.findInstalled(directoriesManager.getSystemDirectory())
        val countryRegions =
            extractRegionTokens(game.title, game.fileName).mapNotNull { Ps2Bios.REGIONS_BY_COUNTRY[it] }
        val regions = extractRegionKeys(game.title, game.fileName, Ps2Bios.FILES_BY_REGION.keys) + countryRegions
        val selected =
            regions.firstNotNullOfOrNull { installed[Ps2Bios.FILES_BY_REGION[it]] }
                ?: installed.values.firstOrNull()
        Timber.i("Selected PS2 BIOS %s for regions %s", selected?.name, regions)
        return selected?.name
    }

    fun getMissingInstallSpace(coreConfig: SystemCoreConfig): Pair<Long, Long>? {
        if (coreConfig.coreID != CoreID.VITA3K) return null
        val systemDir = directoriesManager.getSystemDirectory()
        if (!VitaFirmware.hasPendingInstall(systemDir)) return null
        val available = runCatching { StatFs(systemDir.path).availableBytes }.getOrNull() ?: return null
        return if (available < VitaFirmware.INSTALL_BYTES) VitaFirmware.INSTALL_BYTES to available else null
    }

    private fun isBiosPresent(
        systemDir: File,
        fileName: String,
        ps2BiosFiles: Lazy<Map<String, File>>,
    ): Boolean {
        return when {
            VitaFirmware.isFirmwareFile(fileName) -> VitaFirmware.isAvailable(systemDir, fileName)
            Ps2Bios.isBiosFile(fileName) -> fileName in ps2BiosFiles.value
            else -> File(systemDir, fileName).exists()
        }
    }

    private fun isSystemSupportedOnDevice(systemID: SystemID): Boolean =
        GameSystem.findById(systemID.dbname).systemCoreConfigs
            .any { CoresSelection.isCoreConfigSupportedOnDevice(it) }

    private fun extractRegionKeys(
        title: String,
        fileName: String,
        supportedKeys: Set<String>,
    ): Set<String> {
        if (supportedKeys.isEmpty()) return emptySet()

        val resolved = linkedSetOf<String>()
        for (token in extractRegionTokens(title, fileName)) {
            val mapped =
                when (token) {
                    "u", "us", "usa", "ntsc-u", "ntsc u", "america", "north america" -> listOf("USA")
                    "e", "eu", "eur", "europe", "pal", "uk", "au", "australia", "france", "germany", "spain", "italy" ->
                        listOf("Europe")
                    "j", "jp", "jpn", "japan", "ntsc-j", "ntsc j" -> listOf("Japan")
                    "w", "world", "export" -> listOf("USA", "Europe", "Japan")
                    else -> emptyList()
                }
            mapped.filterTo(resolved) { it in supportedKeys }
        }
        return resolved
    }

    private fun extractRegionTokens(
        title: String,
        fileName: String,
    ): Sequence<String> {
        return REGION_BRACKET_REGEX.findAll("$title $fileName")
            .flatMap { match ->
                match.groupValues[1]
                    .split(',', '/', '+', ';', '|')
                    .asSequence()
                    .map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() }
            }
    }

    fun deleteBiosBefore(timestampMs: Long) {
        Timber.i("Pruning old bios files")
        val importedFileNames = readImportedBiosFileNames()
        val systemDir = directoriesManager.getSystemDirectory()
        SUPPORTED_BIOS
            .filterNot { it.libretroFileName in importedFileNames || Ps2Bios.isBiosFile(it.libretroFileName) }
            .filter { !VitaFirmware.isFirmwareFile(it.libretroFileName) || VitaFirmware.isInstalled(systemDir, it.libretroFileName) }
            .flatMap { it.installedFileNames() }
            .map { File(directoriesManager.getSystemDirectory(), it) }
            .filter { it.lastModified() < normalizeTimestamp(timestampMs) }
            .forEach {
                Timber.d("Pruning old bios file: ${it.path}")
                it.safeDelete()
            }
    }

    @Deprecated("Use the suspend variant")
    fun getBiosInfo(): BiosInfo {
        val systemDir = directoriesManager.getSystemDirectory()
        val hiddenSystems = listOf(SystemID.PSVITA, SystemID.PS2).filterNot { isSystemSupportedOnDevice(it) }
        val ps2BiosFiles = lazy { Ps2Bios.findInstalled(systemDir) }
        val bios =
            SUPPORTED_BIOS
                .filter { it.systemID !in hiddenSystems }
                .groupBy { isBiosPresent(systemDir, it.libretroFileName, ps2BiosFiles) }
                .withDefault { listOf() }

        return BiosInfo(bios.getValue(true), bios.getValue(false))
    }

    suspend fun getBiosInfoAsync(): BiosInfo =
        withContext(Dispatchers.IO) {
            getBiosInfo()
        }

    fun isKnownBiosFileName(fileName: String): Boolean {
        return findBiosMatch(fileName, null) != null
    }

    fun isBiosFile(storageFile: StorageFile): Boolean {
        return findBiosMatch(storageFile.name, storageFile.crc) != null
    }

    fun tryAddBiosFromBaseFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
        storageFile: StorageFile,
        openRawStream: () -> InputStream?,
        timestampMs: Long,
    ): Boolean {
        val isNestedArchiveEntry = !baseStorageFile.name.equals(storageFile.name, ignoreCase = true)
        if (tryAddPs2Bios(context, baseStorageFile, storageFile, isNestedArchiveEntry, openRawStream, timestampMs)) {
            return true
        }
        val bios =
            findBiosMatch(storageFile.name, storageFile.crc)
                ?: findVitaFirmware(storageFile.name.takeUnless { isNestedArchiveEntry }, openRawStream)
                ?: return false

        Timber.i("Importing bios file: $bios from ${baseStorageFile.name}")

        val systemDirectory = directoriesManager.getSystemDirectory()
        if (VitaFirmware.isInstalled(systemDirectory, bios.libretroFileName)) {
            Timber.d("Firmware part already installed: ${bios.libretroFileName}")
            return true
        }
        val alreadyPresent =
            bios.installedFileNames().all {
                refreshExistingBiosFile(File(systemDirectory, it), storageFile.size, timestampMs)
            }
        if (alreadyPresent) {
            Timber.d("Bios file already present. Updated last modification date.")
            return true
        }

        val biosFile = File(systemDirectory, bios.libretroFileName)
        biosFile.parentFile?.mkdirs()

        val tempFile = createTempBiosFile(biosFile)
        return try {
            val written =
                copyBiosToFile(
                    context = context,
                    baseStorageFile = baseStorageFile,
                    storageFile = storageFile,
                    isNestedArchiveEntry = isNestedArchiveEntry,
                    openRawStream = openRawStream,
                    destFile = tempFile,
                    maxRawBytes =
                        VitaFirmware.MAX_PUP_BYTES.takeIf { VitaFirmware.isFirmwareFile(bios.libretroFileName) },
                )

            if (!written) {
                Timber.w("Failed importing bios file: ${bios.libretroFileName} from ${baseStorageFile.name}")
                false
            } else {
                installTempBiosFile(tempFile, bios, timestampMs)
            }
        } catch (e: Throwable) {
            Timber.e(e, "Failed importing bios file: ${bios.libretroFileName}")
            false
        } finally {
            tempFile.safeDelete()
        }
    }

    private fun copyBiosToFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
        storageFile: StorageFile,
        isNestedArchiveEntry: Boolean,
        openRawStream: () -> InputStream?,
        destFile: File,
        maxRawBytes: Long?,
    ): Boolean {
        val archiveFormat =
            if (isNestedArchiveEntry) {
                ExternalStorageHelper.getArchiveFormat(context, storageFile.uri, baseStorageFile.name)
            } else {
                null
            }
        return when (archiveFormat) {
            ArchiveFormat.ZIP -> {
                openRawStream()?.toBufferedZipInputStream()?.use { zipStream ->
                    zipStream.extractEntryToFile(storageFile.name, destFile)
                    true
                } ?: false
            }
            ArchiveFormat.SEVEN_ZIP -> {
                LibretroDroidSevenZipBackend.ensureRegistered()
                LibretroDroidSevenZipBackend.extractEntryForUri(
                    context = context,
                    uri = storageFile.uri,
                    entryName = storageFile.name,
                    destFile = destFile,
                )
            }
            null -> {
                openRawStream()?.use { stream ->
                    if (maxRawBytes != null) {
                        copyStreamBounded(stream, destFile, maxRawBytes)
                    } else {
                        stream.writeToFile(destFile)
                        true
                    }
                } ?: false
            }
        }
    }

    private fun tryAddPs2Bios(
        context: Context,
        baseStorageFile: BaseStorageFile,
        storageFile: StorageFile,
        isNestedArchiveEntry: Boolean,
        openRawStream: () -> InputStream?,
        timestampMs: Long,
    ): Boolean {
        if (storageFile.size !in Ps2Bios.SIZE_RANGE) return false
        val systemDirectory = directoriesManager.getSystemDirectory()
        if (!isNestedArchiveEntry) {
            val inspection = runCatching { openRawStream()?.use { Ps2Bios.inspect(it) } }.getOrNull()
            if (inspection !is Ps2Bios.Inspection.Valid) return false
            if (inspection.fileName in Ps2Bios.findInstalled(systemDirectory)) return true
        }

        val tempFile = createTempBiosFile()
        return try {
            val written =
                copyBiosToFile(
                    context = context,
                    baseStorageFile = baseStorageFile,
                    storageFile = storageFile,
                    isNestedArchiveEntry = isNestedArchiveEntry,
                    openRawStream = openRawStream,
                    destFile = tempFile,
                    maxRawBytes = Ps2Bios.SIZE_RANGE.last,
                )
            val inspection = if (written) Ps2Bios.inspect(tempFile) else null
            when {
                inspection !is Ps2Bios.Inspection.Valid -> false
                inspection.fileName in Ps2Bios.findInstalled(systemDirectory) -> true
                else -> installTempBiosFile(tempFile, fileNameLookup.getValue(inspection.fileName), timestampMs)
            }
        } catch (e: Throwable) {
            Timber.e(e, "Failed importing PS2 bios file from ${baseStorageFile.name}")
            false
        } finally {
            tempFile.safeDelete()
        }
    }

    suspend fun importBiosFromUris(
        context: Context,
        uris: List<Uri>,
        importNestedArchive: suspend (Uri) -> Unit = {},
    ): ImportResult =
        withContext(Dispatchers.IO + NonCancellable) {
            if (uris.isEmpty()) return@withContext ImportResult(emptyList(), null)
            val ps2Import = Ps2Import()
            val imported = linkedMapOf<String, Bios>()
            val timestampMs = System.currentTimeMillis()
            uris.forEach { uri ->
                runCatching {
                    importBiosFromUri(context, uri, timestampMs, ps2Import, imported, importNestedArchive)
                }.onFailure {
                    Timber.e(it, "Failed to import BIOS from URI: $uri")
                }
            }
            ps2Import.installed.keys.forEach { imported.putIfAbsent(it, fileNameLookup.getValue(it)) }
            rememberImportedBiosFileNames(imported.keys)
            ImportResult(imported.values.toList(), ps2Import.refusal)
        }

    private fun installPs2Bios(
        tempFile: File,
        inspection: Ps2Bios.Inspection.Valid,
        timestampMs: Long,
        ps2Import: Ps2Import,
    ): Bios? {
        val bios = fileNameLookup.getValue(inspection.fileName)
        val previous = ps2Import.installed[inspection.fileName]
        if (previous != null && !previous.isOlderThan(inspection)) return bios
        if (!installTempBiosFile(tempFile, bios, timestampMs)) return null
        ps2Import.installed[inspection.fileName] = inspection
        return bios
    }

    private fun installImportedFile(
        tempFile: File,
        fileName: String,
        crcHex: String?,
        timestampMs: Long,
        ps2Import: Ps2Import,
    ): Bios? {
        when (val inspection = Ps2Bios.inspect(tempFile)) {
            is Ps2Bios.Inspection.Valid -> return installPs2Bios(tempFile, inspection, timestampMs, ps2Import)
            is Ps2Bios.Inspection.Refused -> ps2Import.refusal = ps2Import.refusal ?: inspection.reason
            null -> Unit
        }
        val bios = findBiosMatch(fileName, crcHex) ?: return null
        return bios.takeIf { installTempBiosFile(tempFile, it, timestampMs) }
    }

    private fun importedBiosListFile() = File(directoriesManager.getSystemDirectory(), IMPORTED_BIOS_LIST_FILE_NAME)

    private fun readImportedBiosFileNames(): Set<String> {
        val listFile = importedBiosListFile()
        return if (listFile.exists()) listFile.readLines().toSet() else emptySet()
    }

    private fun rememberImportedBiosFileNames(fileNames: Set<String>) {
        if (fileNames.isEmpty()) return
        runCatching {
            importedBiosListFile().writeText((readImportedBiosFileNames() + fileNames).joinToString("\n"))
        }.onFailure {
            Timber.e(it, "Failed to remember imported bios files")
        }
    }

    private suspend fun importBiosFromUri(
        context: Context,
        uri: Uri,
        timestampMs: Long,
        ps2Import: Ps2Import,
        imported: MutableMap<String, Bios>,
        importNestedArchive: suspend (Uri) -> Unit,
    ) {
        val displayName =
            runCatching { DocumentFile.fromSingleUri(context, uri)?.name }.getOrNull()
                ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast('\\')
                ?: "bios.bin"

        val archiveFormat = ExternalStorageHelper.getArchiveFormat(context, uri, displayName)
        if (archiveFormat != null) {
            importBiosFromArchive(context, uri, archiveFormat, timestampMs, ps2Import, imported, importNestedArchive, 0)
        } else {
            importRawBiosUri(context, uri, displayName, timestampMs, ps2Import)
                .forEach { imported.putIfAbsent(it.libretroFileName, it) }
        }
    }

    private suspend fun importBiosFromArchive(
        context: Context,
        uri: Uri,
        format: ArchiveFormat,
        timestampMs: Long,
        ps2Import: Ps2Import,
        imported: MutableMap<String, Bios>,
        importNestedArchive: suspend (Uri) -> Unit,
        depth: Int,
    ) {
        val importEntry: suspend (File, String, String?) -> Unit = { tempFile, entryName, crcHex ->
            runCatching {
                val nestedFormat = detectArchiveFormat(fileName = entryName)
                if (nestedFormat != null) {
                    val nestedUri = Uri.fromFile(tempFile)
                    importBiosFromArchive(
                        context,
                        nestedUri,
                        nestedFormat,
                        timestampMs,
                        ps2Import,
                        imported,
                        importNestedArchive,
                        depth + 1,
                    )
                    importNestedArchive(nestedUri)
                } else {
                    installArchiveEntry(tempFile, entryName, crcHex, timestampMs, ps2Import)
                        ?.let { imported.putIfAbsent(it.libretroFileName, it) }
                }
            }.onFailure {
                Timber.e(it, "Failed to import BIOS archive entry: $entryName")
            }
        }
        when (format) {
            ArchiveFormat.ZIP -> importBiosFromZipUri(context, uri, depth, importEntry)
            ArchiveFormat.SEVEN_ZIP -> importBiosFromSevenZipUri(context, uri, depth, importEntry)
        }
    }

    private fun installArchiveEntry(
        tempFile: File,
        entryName: String,
        crcHex: String?,
        timestampMs: Long,
        ps2Import: Ps2Import,
    ): Bios? {
        if (!VitaFirmware.isPupName(entryName)) {
            return installImportedFile(tempFile, entryName, crcHex, timestampMs, ps2Import)
        }
        val bios = findVitaFirmware(entryName) { tempFile.inputStream() } ?: return null
        return bios.takeIf { installTempBiosFile(tempFile, it, timestampMs) }
    }

    private fun maxImportEntryBytes(
        entryName: String,
        depth: Int,
    ): Long =
        when {
            VitaFirmware.isPupName(entryName) -> VitaFirmware.MAX_PUP_BYTES
            detectArchiveFormat(fileName = entryName) != null ->
                if (depth < MAX_NESTED_ARCHIVE_DEPTH) MAX_NESTED_ARCHIVE_BYTES else 0L
            else -> MAX_IMPORT_ENTRY_BYTES
        }

    private fun importRawBiosUri(
        context: Context,
        uri: Uri,
        displayName: String,
        timestampMs: Long,
        ps2Import: Ps2Import,
    ): List<Bios> {
        if (VitaFirmware.isPupName(displayName)) {
            return importVitaFirmwareUri(context, uri, displayName, timestampMs)
        }
        val tempFile = createTempBiosFile()
        return try {
            val copied =
                context.openUriInputStream(uri)?.use { stream ->
                    copyStreamWithCrc32(stream, tempFile, MAX_IMPORT_ENTRY_BYTES)
                } ?: return emptyList()

            val (_, crcHex) = copied
            listOfNotNull(installImportedFile(tempFile, displayName, crcHex, timestampMs, ps2Import))
        } finally {
            tempFile.safeDelete()
        }
    }

    private fun importVitaFirmwareUri(
        context: Context,
        uri: Uri,
        displayName: String,
        timestampMs: Long,
    ): List<Bios> {
        val bios = findVitaFirmware(displayName) { context.openUriInputStream(uri) } ?: return emptyList()
        val biosFile = File(directoriesManager.getSystemDirectory(), bios.libretroFileName)
        val tempFile = createTempBiosFile(biosFile)
        return try {
            val copied =
                context.openUriInputStream(uri)?.use { stream ->
                    copyStreamBounded(stream, tempFile, VitaFirmware.MAX_PUP_BYTES)
                } ?: false
            if (copied && installTempBiosFile(tempFile, bios, timestampMs)) listOf(bios) else emptyList()
        } finally {
            tempFile.safeDelete()
        }
    }

    private fun findVitaFirmware(
        fileName: String?,
        openStream: () -> InputStream?,
    ): Bios? {
        if (fileName == null || !VitaFirmware.isPupName(fileName)) return null
        val detected =
            runCatching {
                openStream()?.use { VitaFirmware.detect(fileName, it) }
            }.getOrNull() ?: return null
        return fileNameLookup[detected]
    }

    private suspend fun importBiosFromZipUri(
        context: Context,
        uri: Uri,
        depth: Int,
        importEntry: suspend (File, String, String?) -> Unit,
    ) {
        context.openUriInputStream(uri)?.let { LargeBufferZipInputStream(it) }?.use { zipStream ->
            while (true) {
                val entry = zipStream.nextEntry ?: break
                try {
                    if (entry.isDirectory) continue
                    val maxBytes = maxImportEntryBytes(entry.name, depth)
                    if (entry.size > maxBytes) continue
                    val tempFile = createTempBiosFile()
                    try {
                        val copied = copyStreamWithCrc32(zipStream, tempFile, maxBytes) ?: continue
                        val (_, crcHex) = copied
                        importEntry(tempFile, entry.name, crcHex)
                    } finally {
                        tempFile.safeDelete()
                    }
                } finally {
                    zipStream.closeEntry()
                }
            }
        }
    }

    private suspend fun importBiosFromSevenZipUri(
        context: Context,
        uri: Uri,
        depth: Int,
        importEntry: suspend (File, String, String?) -> Unit,
    ) {
        LibretroDroidSevenZipBackend.ensureRegistered()
        val entries = LibretroDroidSevenZipBackend.listEntriesForUri(context, uri).orEmpty()
        entries.forEach { entry ->
            if (entry.isDirectory || entry.size <= 0L || entry.size > maxImportEntryBytes(entry.name, depth)) return@forEach
            val crcHex = entry.crc?.takeIf { it >= 0L }?.toStringCRC32()?.uppercase()
            val isCandidate =
                findBiosMatch(entry.name, crcHex) != null ||
                    entry.size in Ps2Bios.INSPECTED_SIZE_RANGE ||
                    VitaFirmware.isPupName(entry.name) ||
                    detectArchiveFormat(fileName = entry.name) != null
            if (!isCandidate) return@forEach
            val tempFile = createTempBiosFile()
            try {
                val extracted =
                    LibretroDroidSevenZipBackend.extractEntryForUri(
                        context = context,
                        uri = uri,
                        entryName = entry.name,
                        destFile = tempFile,
                    )
                if (extracted) {
                    importEntry(tempFile, entry.name, crcHex)
                }
            } finally {
                tempFile.safeDelete()
            }
        }
    }

    private fun refreshExistingBiosFile(
        biosFile: File,
        expectedSize: Long,
        timestampMs: Long,
    ): Boolean {
        val sizeMatches = expectedSize <= 0L || biosFile.length() == expectedSize
        return biosFile.exists() &&
            biosFile.length() > 0L &&
            sizeMatches &&
            biosFile.setLastModified(normalizeTimestamp(timestampMs))
    }

    private fun createTempBiosFile(targetFile: File? = null): File {
        val parent = targetFile?.parentFile ?: directoriesManager.getSystemDirectory()
        parent.mkdirs()
        return File.createTempFile("bios_", ".tmp", parent)
    }

    private fun installTempBiosFile(
        tempFile: File,
        bios: Bios,
        timestampMs: Long,
    ): Boolean {
        if (!tempFile.exists() || tempFile.length() == 0L) {
            Timber.w("Failed importing bios file: ${bios.libretroFileName}")
            return false
        }
        val biosFile = File(directoriesManager.getSystemDirectory(), bios.libretroFileName)
        biosFile.parentFile?.mkdirs()
        if (biosFile.exists()) {
            biosFile.safeDelete()
        }
        if (!tempFile.renameTo(biosFile)) {
            tempFile.inputStream().writeToFile(biosFile)
        }
        biosFile.setLastModified(normalizeTimestamp(timestampMs))
        bios.mirrorFileNames.forEach {
            val mirrorFile = File(directoriesManager.getSystemDirectory(), it)
            biosFile.copyTo(mirrorFile, overwrite = true)
            mirrorFile.setLastModified(normalizeTimestamp(timestampMs))
        }
        Timber.i("Installed bios file: ${bios.libretroFileName}")
        return true
    }

    private fun copyStreamBounded(
        input: InputStream,
        destFile: File,
        maxBytes: Long,
    ): Boolean {
        val buffer = ByteArray(IMPORT_BUFFER_BYTES)
        var totalBytes = 0L
        FileOutputStream(destFile).use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                totalBytes += read
                if (totalBytes > maxBytes) {
                    return false
                }
                output.write(buffer, 0, read)
            }
        }
        return totalBytes > 0L
    }

    private fun copyStreamWithCrc32(
        input: InputStream,
        destFile: File,
        maxBytes: Long,
    ): Pair<Long, String>? {
        val crc = CRC32()
        val buffer = ByteArray(IMPORT_BUFFER_BYTES)
        var totalBytes = 0L
        FileOutputStream(destFile).use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                totalBytes += read
                if (totalBytes > maxBytes) {
                    return null
                }
                crc.update(buffer, 0, read)
                output.write(buffer, 0, read)
            }
        }
        return if (totalBytes > 0L) {
            totalBytes to crc.value.toStringCRC32().uppercase()
        } else {
            null
        }
    }

    private fun findBiosMatch(
        fileName: String?,
        crcHex: String?,
    ): Bios? {
        crcHex?.uppercase()?.let { crcLookup[it] }?.let { return it }
        if (fileName.isNullOrBlank()) return null
        val exact = nameLookup[fileName.lowercase()]
        if (exact != null) return exact
        val bareName = fileName.substringAfterLast('/').substringAfterLast('\\').lowercase()
        return nameLookup[bareName]
    }

    fun tryAddBiosAfter(
        storageFile: StorageFile,
        inputStream: InputStream,
        timestampMs: Long,
    ): Boolean {
        val bios = findBiosMatch(storageFile.name, storageFile.crc) ?: return false

        Timber.i("Importing bios file: $bios")

        val biosFile = File(directoriesManager.getSystemDirectory(), bios.libretroFileName)
        val sizeMatches = storageFile.size <= 0L || biosFile.length() == storageFile.size
        if (biosFile.exists() && biosFile.length() > 0L && sizeMatches && biosFile.setLastModified(normalizeTimestamp(timestampMs))) {
            Timber.d("Bios file already present. Updated last modification date.")
        } else {
            Timber.d("Bios file not available. Copying new file.")
            biosFile.parentFile?.mkdirs()
            inputStream.writeToFile(biosFile)
        }
        return true
    }

    private fun normalizeTimestamp(timestamp: Long) = (timestamp / 1000) * 1000

    data class BiosInfo(val detected: List<Bios>, val notDetected: List<Bios>)

    data class ImportResult(val imported: List<Bios>, val ps2Refusal: Ps2Bios.Refusal?)

    private class LargeBufferZipInputStream(input: InputStream) :
        ZipInputStream(input.buffered(IMPORT_BUFFER_BYTES)) {
        init {
            buf = ByteArray(IMPORT_BUFFER_BYTES)
            `in` = PushbackInputStream(`in`, IMPORT_BUFFER_BYTES)
        }
    }

    private class Ps2Import {
        val installed = linkedMapOf<String, Ps2Bios.Inspection.Valid>()
        var refusal: Ps2Bios.Refusal? = null
    }

    companion object {
        private const val IMPORT_BUFFER_BYTES = 64 * 1024
        private const val MAX_IMPORT_ENTRY_BYTES = 16L * 1024L * 1024L
        private const val MAX_NESTED_ARCHIVE_BYTES = 512L * 1024L * 1024L
        private const val MAX_NESTED_ARCHIVE_DEPTH = 2
        private const val IMPORTED_BIOS_LIST_FILE_NAME = ".imported_bios"
        private val REGION_BRACKET_REGEX = Regex("[\\(\\[]([^\\)\\]]+)[\\)\\]]")

        private val SUPPORTED_BIOS =
            listOf(
                Bios(
                    "scph101.bin",
                    "6E3735FF4C7DC899EE98981385F6F3D0",
                    "PS One 4.5 NTSC-U/C",
                    SystemID.PSX,
                    "171BDCEC",
                ),
                Bios(
                    "scph7001.bin",
                    "1E68C231D0896B7EADCAD1D7D8E76129",
                    "PS Original 4.1 NTSC-U/C",
                    SystemID.PSX,
                    "502224B6",
                ),
                Bios(
                    "scph5501.bin",
                    "490F666E1AFB15B7362B406ED1CEA246",
                    "PS Original 3.0 NTSC-U/C",
                    SystemID.PSX,
                    "8D8CB7E4",
                ),
                Bios(
                    "scph5500.bin",
                    "8DD7D5296A650FAC7319BCE665A6A53C",
                    "PS Original 3.0 NTSC-J",
                    SystemID.PSX,
                ),
                Bios(
                    "scph5502.bin",
                    "32736F17079D0B2B7024407C39BD3050",
                    "PS Original 3.0 PAL",
                    SystemID.PSX,
                ),
                Bios(
                    "scph1001.bin",
                    "924E392ED05558FFDB115408C263DCCF",
                    "PS Original 2.2 NTSC-U/C",
                    SystemID.PSX,
                    "37157331",
                ),
                Bios(
                    "psxonpsp660.bin",
                    "C53CA5908936D412331790F4426C6C33",
                    "PS on PSP 6.60 BIOS",
                    SystemID.PSX,
                ),
                Bios(
                    "lynxboot.img",
                    "FCD403DB69F54290B51035D82F835E7B",
                    "Lynx Boot Image",
                    SystemID.LYNX,
                    "0D973C9D",
                ),
                Bios(
                    "bios_CD_E.bin",
                    "E66FA1DC5820D254611FDCDBA0662372",
                    "Sega CD E",
                    SystemID.SEGACD,
                    "529AC15A",
                ),
                Bios(
                    "bios_CD_J.bin",
                    "278A9397D192149E84E820AC621A8EDD",
                    "Sega CD J",
                    SystemID.SEGACD,
                    "9D2DA8F2",
                ),
                Bios(
                    "bios_CD_U.bin",
                    "2EFD74E3232FF260E371B99F84024F7F",
                    "Sega CD U",
                    SystemID.SEGACD,
                    "C6D10268",
                ),
                Bios(
                    "bios7.bin",
                    "DF692A80A5B1BC90728BC3DFC76CD948",
                    "Nintendo DS ARM7",
                    SystemID.NDS,
                    "1280F0D5",
                ),
                Bios(
                    "bios9.bin",
                    "A392174EB3E572FED6447E956BDE4B25",
                    "Nintendo DS ARM9",
                    SystemID.NDS,
                    "2AB23573",
                ),
                Bios(
                    "firmware.bin",
                    "E45033D9B0FA6B0DE071292BBA7C9D13",
                    "Nintendo DS Firmware",
                    SystemID.NDS,
                    "945F9DC9",
                    "nds_firmware.bin",
                    externalAliases = setOf("firmware.bin", "firmware.rom"),
                ),
                Bios(
                    "sega_101.bin",
                    "85EC9CA47D8F6807718151CBCCA8B964",
                    "Sega Saturn BIOS (Japan)",
                    SystemID.SATURN,
                    "224B752C",
                    "sega_101.bin",
                ),
                Bios(
                    "mpr-17933.bin",
                    "3240872C70984B6CBFDA1586CAB68DBE",
                    "Sega Saturn BIOS (USA/Europe)",
                    SystemID.SATURN,
                    "4AFCF0FA",
                    "mpr-17933.bin",
                ),
                Bios(
                    "saturn_bios.bin",
                    "AF5828FDFF51384F99B3C4926BE27762",
                    "Sega Saturn BIOS",
                    SystemID.SATURN,
                    "2ABA43C2",
                    "saturn_bios.bin",
                ),
                Bios(
                    "dc/dc_boot.bin",
                    "E10C53C2F8B90BAB96EAD2D368858623",
                    "Dreamcast BIOS",
                    SystemID.DREAMCAST,
                    "89F2B1A1",
                    "dc_boot.bin",
                ),
                Bios(
                    "dc/dc_flash.bin",
                    "0A93F7940C455905BEA6E392DFDE92A4",
                    "Dreamcast Flash",
                    SystemID.DREAMCAST,
                    "C611B498",
                    "dc_flash.bin",
                ),
                Bios(
                    "colecovision.rom",
                    "2C66F5911E5B42B8EBE113403548EEE7",
                    "ColecoVision OS-7 BIOS",
                    SystemID.COLECOVISION,
                    "3AA93EF3",
                    "colecovision.rom",
                    externalAliases = setOf("coleco.rom", "os7.u2", "colecovision.bin", "coleco.bin"),
                ),
                Bios(
                    "5200.rom",
                    "281F20EA4320404EC820FB7EC0693B38",
                    "Atari 5200 BIOS",
                    SystemID.ATARI5200,
                    "4248D3E3",
                    "5200.rom",
                    externalAliases = setOf("atari5200.rom", "atari5200.bin", "5200.bin"),
                ),
                Bios(
                    "panafz1.bin",
                    "F47264DD47FE30F73AB3C010015C155B",
                    "3DO Panasonic FZ-1 (U)",
                    SystemID.THREE_DO,
                    "C8C8FF89",
                    "panafz1.bin",
                ),
                Bios(
                    "panafz10.bin",
                    "51F2F43AE2F3508A14D9F56597E2D3CE",
                    "3DO Panasonic FZ-10 (U)",
                    SystemID.THREE_DO,
                    "58242CEE",
                    "panafz10.bin",
                ),
                Bios(
                    "panafz10-norsa.bin",
                    "1477BDA80DC33731A65468C1F5BCBEE9",
                    "3DO Panasonic FZ-10 [No RSA]",
                    SystemID.THREE_DO,
                    "230E6FEB",
                    "panafz10-norsa.bin",
                ),
                Bios(
                    "panafz10e-anvil.bin",
                    "A48E6746BD7EDEC0F40CFF078F0BB19F",
                    "3DO Panasonic FZ-10 (E)",
                    SystemID.THREE_DO,
                    "2495C500",
                    "panafz10e-anvil.bin",
                ),
                Bios(
                    "goldstar.bin",
                    "8639FD5E549BD6238CFEE79E3E749114",
                    "3DO GoldStar GDO-101M",
                    SystemID.THREE_DO,
                    "B6F5028B",
                    "goldstar.bin",
                ),
                Bios(
                    "panafz1j.bin",
                    "A496CFDDED3DA562759BE3561317B605",
                    "3DO Panasonic FZ-1 (J)",
                    SystemID.THREE_DO,
                    "D9493ADC",
                    "panafz1j.bin",
                ),
                Bios(
                    "sanyotry.bin",
                    "35FA1A1EBAAEEA286DC5CD15487C13EA",
                    "3DO Sanyo Try IMP-21J",
                    SystemID.THREE_DO,
                    "D5CBC509",
                    "sanyotry.bin",
                ),
                Bios(
                    "ATARIXL.ROM",
                    "06DAAC977823773A3EEA3422FD26A703",
                    "Atari XL/XE OS (Rev. 2)",
                    SystemID.ATARI800,
                    "1F9CD270",
                    "ATARIXL.ROM",
                    externalAliases = setOf("atarixl.rom", "atari_xl.rom"),
                ),
                Bios(
                    "ATARIOSB.ROM",
                    "4177F386A3BAC989A981D3FE3388CB6C",
                    "Atari 400/800 OS (Rev. B NTSC)",
                    SystemID.ATARI800,
                    "0E86D61D",
                    "ATARIOSB.ROM",
                    externalAliases = setOf("atariosb.rom", "atari_osb.rom"),
                ),
                Bios(
                    "ATARIOSA.ROM",
                    "EB1F32F5D9F382DB1BBFB8D7F9CB343A",
                    "Atari 400/800 OS (Rev. A PAL)",
                    SystemID.ATARI800,
                    "72B3FED4",
                    "ATARIOSA.ROM",
                    externalAliases = setOf("atariosa.rom", "atari_osa.rom"),
                ),
                Bios(
                    "ATARIBAS.ROM",
                    "0BAC0C6A50104045D902DF4503A4C30B",
                    "Atari BASIC (Rev. C)",
                    SystemID.ATARI800,
                    "7D684184",
                    "ATARIBAS.ROM",
                    externalAliases = setOf("ataribas.rom", "atari_basic.rom"),
                ),
                Bios(
                    "BB01R4_OS.ROM",
                    "B7A2A04677D34F069EEB643D5238BF86",
                    "Atari XEGS OS (Rev. 4)",
                    SystemID.ATARI800,
                    "1EAF4002",
                    "BB01R4_OS.ROM",
                    externalAliases = setOf("bb01r4_os.rom"),
                ),
                Bios(
                    "XEGAME.ROM",
                    "D7EB37AEC6960CBA36BC500E0E5D00BC",
                    "Atari XEGS Built-in Game",
                    SystemID.ATARI800,
                    "BDCA01FB",
                    "XEGAME.ROM",
                    externalAliases = setOf("xegame.rom"),
                ),
                Bios(
                    "syscard3.pce",
                    "38179DF8F4AC870017DB21EBCBF53114",
                    "PC Engine Super CD-ROM2 System v3.0",
                    SystemID.PC_ENGINE_CD,
                    "6D9A73EF",
                    "syscard3.pce",
                    externalAliases =
                        setOf(
                            "syscard3u.pce",
                            "syscard3.bin",
                            "[bios] super cd-rom system (japan) (v3.0).pce",
                            "[bios] super cd-rom system (usa) (v3.0).pce",
                        ),
                ),
                Bios(
                    "Machines/Shared Roms/MSX.rom",
                    "364A1A579FE5CB8DBA54519BCFCDAC0D",
                    "MSX1 BIOS",
                    SystemID.MSX,
                    "A317E6B4",
                    "MSX.rom",
                ),
                Bios(
                    "Machines/Shared Roms/PHILIPSDISK.rom",
                    "01DD1D72ED9BB6AFE8A9B441C198A1CD",
                    "MSX Philips Disk ROM",
                    SystemID.MSX,
                    "CA3307D3",
                    "PHILIPSDISK.rom",
                ),
                Bios(
                    "Machines/Shared Roms/MSX2.rom",
                    "EC3A01C91F24FBDDCBCAB0AD301BC9EF",
                    "MSX2 BIOS",
                    SystemID.MSX2,
                    "6CDAF3A5",
                    "MSX2.rom",
                ),
                Bios(
                    "Machines/Shared Roms/MSX2EXT.rom",
                    "2183C2AFF17CF4297BDB496DE78C2E8A",
                    "MSX2 Extended BIOS",
                    SystemID.MSX2,
                    "66237ECF",
                    "MSX2EXT.rom",
                ),
                Bios(
                    "Machines/Shared Roms/MSX2P.rom",
                    "847CC025FFAE665487940FF2639540E5",
                    "MSX2+ BIOS",
                    SystemID.MSX2,
                    "19771608",
                    "MSX2P.rom",
                ),
                Bios(
                    "Machines/Shared Roms/MSX2PEXT.rom",
                    "7C8243C71D8F143B2531F01AFA6A05DC",
                    "MSX2+ Extended BIOS",
                    SystemID.MSX2,
                    "B8BA44D3",
                    "MSX2PEXT.rom",
                ),
                Bios(
                    "Machines/Shared Roms/MSX2PMUS.rom",
                    "F877F32E6D8687474AC5EE83E40DE23B",
                    "MSX2+ FM-PAC Music ROM",
                    SystemID.MSX2,
                    "456E494E",
                    "MSX2PMUS.rom",
                ),
                Bios(
                    "Machines/Shared Roms/PANASONICDISK.rom",
                    "00AA02B6077DE40A0B51D71A3C3E1D5F",
                    "MSX2+ Panasonic Disk ROM",
                    SystemID.MSX2,
                    "17FA392B",
                    "PANASONICDISK.rom",
                ),
                Bios(
                    "Machines/Shared Roms/XBASIC2.rom",
                    "0B6120F289336538BC564548109F97C6",
                    "MSX2 X-BASIC ROM",
                    SystemID.MSX2,
                    "2825B1A0",
                    "XBASIC2.rom",
                ),
                Bios(
                    "Machines/Shared Roms/KANJI.rom",
                    "ACF53887C2D2783DC059A9B442C86B90",
                    "MSX2+ Kanji Font ROM",
                    SystemID.MSX2,
                    "1F6406FB",
                    "KANJI.rom",
                ),
                Bios(
                    "Machines/Shared Roms/MSXKANJI.rom",
                    "9DFDEBFAA6B547222A40AAB8BB2E29F8",
                    "MSX2+ Kanji BASIC ROM",
                    SystemID.MSX2,
                    "B4FC574D",
                    "MSXKANJI.rom",
                ),
                Bios(
                    "Machines/Shared Roms/MOONSOUND.rom",
                    "42AF93619160EF2116416F74A6CB12F2",
                    "MSX MoonSound Wave ROM",
                    SystemID.MSX2,
                    "2A9D8D43",
                    "MOONSOUND.rom",
                ),
                Bios(
                    "dolphin-emu/Sys/GC/USA/IPL.bin",
                    "B17148254A5799684C7D783206504926",
                    "GameCube BIOS (USA/Japan)",
                    SystemID.GAMECUBE,
                    "86573808",
                    "IPL.bin",
                    alternativeCRC32s = setOf("6DAC1F2A", "D5E6FEEA", "D235E3F9", "667D0B64"),
                    mirrorFileNames = setOf("dolphin-emu/Sys/GC/JAP/IPL.bin"),
                    matchByCRC32Only = true,
                ),
                Bios(
                    "dolphin-emu/Sys/GC/EUR/IPL.bin",
                    "DB92574CAAB77A7EC99D4605FD6F2450",
                    "GameCube BIOS (Europe)",
                    SystemID.GAMECUBE,
                    "AD1B7F16",
                    "IPL.bin",
                    alternativeCRC32s = setOf("4F319F43"),
                    matchByCRC32Only = true,
                ),
                Bios(
                    VitaFirmware.FIRMWARE,
                    "",
                    "PS Vita System Firmware (Required)",
                    SystemID.PSVITA,
                    externalName = "firmware.pup",
                    matchByCRC32Only = true,
                ),
                Bios(
                    VitaFirmware.PREINST,
                    "",
                    "PS Vita Preinstalled Package (Required)",
                    SystemID.PSVITA,
                    externalName = "preinst.pup",
                    matchByCRC32Only = true,
                ),
                Bios(
                    VitaFirmware.FONT,
                    "",
                    "PS Vita Font Package (Required)",
                    SystemID.PSVITA,
                    externalName = "font.pup",
                    matchByCRC32Only = true,
                ),
                Bios(
                    Ps2Bios.USA,
                    "",
                    "PS2 BIOS (USA)",
                    SystemID.PS2,
                    externalName = "ps2-usa.bin",
                    matchByCRC32Only = true,
                ),
                Bios(
                    Ps2Bios.EUROPE,
                    "",
                    "PS2 BIOS (Europe)",
                    SystemID.PS2,
                    externalName = "ps2-europe.bin",
                    matchByCRC32Only = true,
                ),
                Bios(
                    Ps2Bios.JAPAN,
                    "",
                    "PS2 BIOS (Japan)",
                    SystemID.PS2,
                    externalName = "ps2-japan.bin",
                    matchByCRC32Only = true,
                ),
                Bios(
                    Ps2Bios.ASIA,
                    "",
                    "PS2 BIOS (Asia)",
                    SystemID.PS2,
                    externalName = "ps2-asia.bin",
                    matchByCRC32Only = true,
                ),
            )
    }
}
