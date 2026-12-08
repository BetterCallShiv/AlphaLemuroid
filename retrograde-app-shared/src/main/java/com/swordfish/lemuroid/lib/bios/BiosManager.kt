package com.swordfish.lemuroid.lib.bios

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.associateByNotNull
import com.swordfish.lemuroid.common.kotlin.extractEntryForUri
import com.swordfish.lemuroid.common.kotlin.extractEntryToFile
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.common.kotlin.toStringCRC32
import com.swordfish.lemuroid.common.kotlin.writeToFile
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.CRC32

class BiosManager(private val directoriesManager: DirectoriesManager) {
    private val crcLookup = SUPPORTED_BIOS.associateByNotNull { it.externalCRC32?.uppercase() }
    private val nameLookup: Map<String, Bios> =
        buildMap {
            SUPPORTED_BIOS.forEach { bios ->
                val canonicalName = bios.libretroFileName.substringAfterLast('/').lowercase()
                putIfAbsent(canonicalName, bios)
                bios.externalName?.lowercase()?.let { putIfAbsent(it, bios) }
                bios.externalAliases.forEach { alias -> putIfAbsent(alias.lowercase(), bios) }
            }
        }

    fun getMissingBiosFiles(
        coreConfig: SystemCoreConfig,
        game: Game,
    ): List<String> {
        val regionalBiosFiles = coreConfig.regionalBIOSFiles
        val systemDir = directoriesManager.getSystemDirectory()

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
                .filter { !File(systemDir, it).exists() }

        val missingAlternativeGroups =
            coreConfig.alternativeBIOSFiles
                .filter { group -> group.none { File(systemDir, it).exists() } }
                .map { it.joinToString(" / ") }

        return missingDirectFiles + missingRegionalFiles + missingAlternativeGroups
    }

    private fun extractRegionKeys(
        title: String,
        fileName: String,
        supportedKeys: Set<String>,
    ): Set<String> {
        if (supportedKeys.isEmpty()) return emptySet()
        val rawTokens =
            REGION_BRACKET_REGEX.findAll("$title $fileName")
                .flatMap { match ->
                    match.groupValues[1]
                        .split(',', '/', '+', ';', '|')
                        .asSequence()
                        .map { it.trim().lowercase() }
                        .filter { it.isNotEmpty() }
                }

        val resolved = linkedSetOf<String>()
        for (token in rawTokens) {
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

    fun deleteBiosBefore(timestampMs: Long) {
        Timber.i("Pruning old bios files")
        SUPPORTED_BIOS
            .map { File(directoriesManager.getSystemDirectory(), it.libretroFileName) }
            .filter { it.lastModified() < normalizeTimestamp(timestampMs) }
            .forEach {
                Timber.d("Pruning old bios file: ${it.path}")
                it.safeDelete()
            }
    }

    @Deprecated("Use the suspend variant")
    fun getBiosInfo(): BiosInfo {
        val bios =
            SUPPORTED_BIOS.groupBy {
                File(directoriesManager.getSystemDirectory(), it.libretroFileName).exists()
            }.withDefault { listOf() }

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
        val bios = findBiosMatch(storageFile.name, storageFile.crc) ?: return false

        Timber.i("Importing bios file: $bios from ${baseStorageFile.name}")

        val biosFile = File(directoriesManager.getSystemDirectory(), bios.libretroFileName)
        val sizeMatches = storageFile.size <= 0L || biosFile.length() == storageFile.size
        if (biosFile.exists() && biosFile.length() > 0L && sizeMatches && biosFile.setLastModified(normalizeTimestamp(timestampMs))) {
            Timber.d("Bios file already present. Updated last modification date.")
            return true
        }

        biosFile.parentFile?.mkdirs()
        val isNestedArchiveEntry = !baseStorageFile.name.equals(storageFile.name, ignoreCase = true)
        val archiveFormat =
            if (isNestedArchiveEntry) {
                ExternalStorageHelper.getArchiveFormat(context, storageFile.uri, baseStorageFile.name)
            } else {
                null
            }

        val tempFile = createTempBiosFile(biosFile)
        return try {
            val written =
                when (archiveFormat) {
                    ArchiveFormat.ZIP -> {
                        openRawStream()?.toBufferedZipInputStream()?.use { zipStream ->
                            zipStream.extractEntryToFile(storageFile.name, tempFile)
                            true
                        } ?: false
                    }
                    ArchiveFormat.SEVEN_ZIP -> {
                        LibretroDroidSevenZipBackend.ensureRegistered()
                        LibretroDroidSevenZipBackend.extractEntryForUri(
                            context = context,
                            uri = storageFile.uri,
                            entryName = storageFile.name,
                            destFile = tempFile,
                        )
                    }
                    null -> {
                        openRawStream()?.use { stream ->
                            stream.writeToFile(tempFile)
                            true
                        } ?: false
                    }
                }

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

    suspend fun importBiosFromUris(
        context: Context,
        uris: List<Uri>,
    ): List<Bios> =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext emptyList()
            val imported = linkedMapOf<String, Bios>()
            val timestampMs = System.currentTimeMillis()
            uris.forEach { uri ->
                runCatching {
                    importBiosFromUri(context, uri, timestampMs)
                }.onFailure {
                    Timber.e(it, "Failed to import BIOS from URI: $uri")
                }.getOrDefault(emptyList()).forEach { bios ->
                    imported.putIfAbsent(bios.libretroFileName, bios)
                }
            }
            imported.values.toList()
        }

    private fun importBiosFromUri(
        context: Context,
        uri: Uri,
        timestampMs: Long,
    ): List<Bios> {
        val displayName =
            runCatching { DocumentFile.fromSingleUri(context, uri)?.name }.getOrNull()
                ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast('\\')
                ?: "bios.bin"

        val archiveFormat = ExternalStorageHelper.getArchiveFormat(context, uri, displayName)
        return when (archiveFormat) {
            ArchiveFormat.ZIP -> importBiosFromZipUri(context, uri, timestampMs)
            ArchiveFormat.SEVEN_ZIP -> importBiosFromSevenZipUri(context, uri, timestampMs)
            null -> importRawBiosUri(context, uri, displayName, timestampMs)
        }
    }

    private fun importRawBiosUri(
        context: Context,
        uri: Uri,
        displayName: String,
        timestampMs: Long,
    ): List<Bios> {
        val tempFile = createTempBiosFile()
        return try {
            val copied =
                context.openUriInputStream(uri)?.use { stream ->
                    copyStreamWithCrc32(stream, tempFile, MAX_IMPORT_ENTRY_BYTES)
                } ?: return emptyList()

            val (_, crcHex) = copied
            val bios = findBiosMatch(displayName, crcHex) ?: return emptyList()
            if (installTempBiosFile(tempFile, bios, timestampMs)) listOf(bios) else emptyList()
        } finally {
            tempFile.safeDelete()
        }
    }

    private fun importBiosFromZipUri(
        context: Context,
        uri: Uri,
        timestampMs: Long,
    ): List<Bios> {
        val imported = mutableListOf<Bios>()
        context.openUriInputStream(uri)?.toBufferedZipInputStream()?.use { zipStream ->
            while (true) {
                val entry = zipStream.nextEntry ?: break
                try {
                    if (entry.isDirectory) continue
                    if (entry.size > MAX_IMPORT_ENTRY_BYTES) continue
                    val tempFile = createTempBiosFile()
                    try {
                        val copied = copyStreamWithCrc32(zipStream, tempFile, MAX_IMPORT_ENTRY_BYTES) ?: continue
                        val (_, crcHex) = copied
                        val bios = findBiosMatch(entry.name, crcHex) ?: continue
                        if (installTempBiosFile(tempFile, bios, timestampMs)) {
                            imported.add(bios)
                        }
                    } finally {
                        tempFile.safeDelete()
                    }
                } finally {
                    zipStream.closeEntry()
                }
            }
        }
        return imported
    }

    private fun importBiosFromSevenZipUri(
        context: Context,
        uri: Uri,
        timestampMs: Long,
    ): List<Bios> {
        LibretroDroidSevenZipBackend.ensureRegistered()
        val entries = LibretroDroidSevenZipBackend.listEntriesForUri(context, uri).orEmpty()
        val imported = mutableListOf<Bios>()
        entries.forEach { entry ->
            if (entry.isDirectory || entry.size <= 0L || entry.size > MAX_IMPORT_ENTRY_BYTES) return@forEach
            val crcHex = entry.crc?.takeIf { it >= 0L }?.toStringCRC32()?.uppercase()
            val bios = findBiosMatch(entry.name, crcHex) ?: return@forEach
            val tempFile = createTempBiosFile()
            try {
                val extracted =
                    LibretroDroidSevenZipBackend.extractEntryForUri(
                        context = context,
                        uri = uri,
                        entryName = entry.name,
                        destFile = tempFile,
                    )
                if (extracted && installTempBiosFile(tempFile, bios, timestampMs)) {
                    imported.add(bios)
                }
            } finally {
                tempFile.safeDelete()
            }
        }
        return imported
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
        Timber.i("Installed bios file: ${bios.libretroFileName}")
        return true
    }

    private fun copyStreamWithCrc32(
        input: InputStream,
        destFile: File,
        maxBytes: Long,
    ): Pair<Long, String>? {
        val crc = CRC32()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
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

    companion object {
        private const val MAX_IMPORT_ENTRY_BYTES = 16L * 1024L * 1024L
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
            )
    }
}
