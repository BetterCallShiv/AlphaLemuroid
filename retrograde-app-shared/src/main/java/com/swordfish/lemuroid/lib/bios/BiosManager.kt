package com.swordfish.lemuroid.lib.bios

import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.common.kotlin.associateByNotNull
import com.swordfish.lemuroid.common.kotlin.writeToFile
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.StorageFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.InputStream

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

    fun tryAddBiosAfter(
        storageFile: StorageFile,
        inputStream: InputStream,
        timestampMs: Long,
    ): Boolean {
        val bios = findByCRC(storageFile) ?: findByName(storageFile) ?: return false

        Timber.i("Importing bios file: $bios")

        val biosFile = File(directoriesManager.getSystemDirectory(), bios.libretroFileName)
        if (biosFile.exists() && biosFile.setLastModified(normalizeTimestamp(timestampMs))) {
            Timber.d("Bios file already present. Updated last modification date.")
        } else {
            Timber.d("Bios file not available. Copying new file.")
            biosFile.parentFile?.mkdirs()
            inputStream.writeToFile(biosFile)
        }
        return true
    }

    private fun findByCRC(storageFile: StorageFile): Bios? {
        return crcLookup[storageFile.crc?.uppercase()]
    }

    private fun findByName(storageFile: StorageFile): Bios? {
        val exact = nameLookup[storageFile.name.lowercase()]
        if (exact != null) return exact
        val bareName = storageFile.name.substringAfterLast('/').substringAfterLast('\\').lowercase()
        return nameLookup[bareName]
    }

    private fun normalizeTimestamp(timestamp: Long) = (timestamp / 1000) * 1000

    data class BiosInfo(val detected: List<Bios>, val notDetected: List<Bios>)

    companion object {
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
                    "scph1001.bin",
                    "924E392ED05558FFDB115408C263DCCF",
                    "PS Original 2.2 NTSC-U/C",
                    SystemID.PSX,
                    "37157331",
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
                    "",
                    "Sega Saturn BIOS",
                    SystemID.SATURN,
                    null,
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
            )
    }
}
