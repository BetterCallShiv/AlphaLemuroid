package com.swordfish.lemuroid.metadata.libretrodb

import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.metadata.GameMetadata
import com.swordfish.lemuroid.lib.library.metadata.GameMetadataProvider
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.metadata.libretrodb.db.LibretroDBManager
import com.swordfish.lemuroid.metadata.libretrodb.db.LibretroDatabase
import com.swordfish.lemuroid.metadata.libretrodb.db.entity.LibretroRom
import timber.log.Timber
import java.util.Locale

class LibretroDBMetadataProvider(private val ovgdbManager: LibretroDBManager) :
    GameMetadataProvider {
    companion object {
        // Unused now that Libretro box-art URL building is disabled
        // private val THUMB_REPLACE = Regex("[&*/:`<>?\\\\|]")
        private val NORMALIZE_FOLDER_REGEX = Regex("[\\-_]+|\\s+")

        private val SYSTEM_FOLDER_ALIASES =
            mapOf(
                "nes" to listOf("nes", "famicom", "nintendo", "nintendo entertainment system"),
                "snes" to listOf("snes", "sfc", "super nintendo", "super famicom", "super nes"),
                "sms" to listOf("sms", "master system", "sega master system"),
                "md" to listOf("genesis", "md", "megadrive", "mega drive", "sega genesis", "sega mega drive"),
                "scd" to listOf("scd", "segacd", "sega cd", "megacd", "mega cd"),
                "gg" to listOf("gg", "gamegear", "game gear", "sega game gear"),
                "gb" to listOf("gb", "gameboy", "game boy"),
                "gbc" to listOf("gbc", "gameboy color", "game boy color"),
                "gba" to listOf("gba", "gameboy advance", "game boy advance"),
                "n64" to listOf("n64", "nintendo 64"),
                "psx" to listOf("psx", "ps1", "psone", "ps one", "playstation", "sony playstation"),
                "psp" to listOf("psp", "playstation portable", "sony playstation portable"),
                "nds" to listOf("nds", "ds", "nintendo ds"),
                "atari2600" to listOf("atari2600", "atari 2600", "a2600", "2600"),
                "atari5200" to listOf("atari5200", "atari 5200", "a5200", "5200"),
                "atari7800" to listOf("atari7800", "atari 7800", "a7800", "7800"),
                "atari800" to listOf("atari800", "atari 800", "atari8bit", "atari 8bit", "atari 8 bit", "a800", "atarixl", "atari xl", "atarixe", "atari xe", "xegs", "800xl", "130xe"),
                "lynx" to listOf("lynx", "atari lynx"),
                "pce" to listOf("pce", "pcengine", "pc engine", "turbografx", "turbografx 16", "tg16"),
                "pcecd" to listOf("pcecd", "pce cd", "pcenginecd", "pc engine cd", "pc engine cd rom", "tgcd", "tg cd", "tg16cd", "turbografxcd", "turbografx cd", "turbografx 16 cd"),
                "ngp" to listOf("ngp", "neo geo pocket", "neogeo pocket"),
                "ngc" to listOf("ngc", "ngpc", "neo geo pocket color", "neogeo pocket color"),
                "ws" to listOf("ws", "wonderswan", "wonder swan"),
                "wsc" to listOf("wsc", "wonderswan color", "wonder swan color"),
                "dos" to listOf("dos", "msdos", "ms dos"),
                "3ds" to listOf("3ds", "n3ds", "nintendo 3ds"),
                "32x" to listOf("32x", "sega32x", "sega 32x"),
                "sg1000" to listOf("sg1000", "sg 1000"),
                "sgx" to listOf("sgx", "supergrafx", "super grafx"),
                "vb" to listOf("vb", "virtualboy", "virtual boy", "vboy"),
                "pokemini" to listOf("pokemini", "pokemon mini", "pokemonmini", "poke mini"),
                "vectrex" to listOf("vectrex", "vecx"),
                "dreamcast" to listOf("dreamcast", "dc", "sega dreamcast"),
                "saturn" to listOf("saturn", "sega saturn", "ss"),
                "coleco" to listOf("coleco", "colecovision", "coleco vision"),
                "3do" to listOf("3do", "panasonic 3do", "3do interactive multiplayer"),
                "atarijaguar" to listOf("atarijaguar", "atari jaguar", "jaguar", "jaguar cd", "atari jaguar cd"),
                "msx" to listOf("msx", "msx1", "msx 1", "microsoft msx"),
                "msx2" to listOf("msx2", "msx 2", "msx2plus", "msx2+", "msx 2+", "msxturbor", "microsoft msx2"),
                "gc" to listOf("gc", "gamecube", "game cube", "nintendo gamecube"),
                "wii" to listOf("wii", "nintendo wii", "wiiware"),
                "psvita" to listOf("psvita", "ps vita", "vita", "playstation vita"),
                "ps2" to listOf("ps2", "playstation 2", "playstation2", "sony playstation 2"),
                "fbneo" to listOf("fbneo", "finalburn neo", "final burn neo", "fba", "neogeo", "neo geo", "cps1", "cps2", "cps3"),
                "mame2003plus" to listOf("mame2003plus", "mame2003 plus", "mame 2003 plus", "mame2003", "mame"),
            )

        private val GENERIC_ARCADE_FOLDERS = setOf("arcade")
        private val EXACT_ONLY_ALIASES = setOf("neogeo", "neo geo", "nintendo wii")

        private val UNSUPPORTED_PLAYSTATION_FOLDERS =
            setOf(
                "ps3",
                "playstation 3",
                "playstation3",
                "sony playstation 3",
            )

        private val DISC_NUMBER_REGEX = Regex("\\((?:Disc|Disk|CD) ?(\\d+)", RegexOption.IGNORE_CASE)
    }

    private val sortedSystemIds: List<String> by lazy {
        SystemID.values()
            .map { it.dbname }
            .sortedByDescending { it.length }
    }

    override suspend fun retrieveMetadata(storageFile: StorageFile): GameMetadata? {
        val db = ovgdbManager.dbInstance

        Timber.d("Looking metadata for file: $storageFile")

        val metadata =
            runCatching {
                findByArchiveCRC(storageFile, db)
                    ?: findByCRC(storageFile, db)
                    ?: findBySerial(storageFile, db)
                    ?: findByFilename(db, storageFile)
                    ?: findByPathAndFilename(db, storageFile)
                    ?: findByKnownSystem(storageFile)
                    ?: findByPathAndSupportedExtension(storageFile)
                    ?: findByUniqueExtension(storageFile)
            }.getOrElse {
                Timber.e("Error in retrieving $storageFile metadata: $it... Skipping.")
                null
            }

        val resolved =
            if (metadata?.system == SystemID.PSX.dbname && isInUnsupportedPlaystationFolder(storageFile.path)) {
                Timber.d("Ignoring ${storageFile.name} detected as PSX inside unsupported PlayStation folder")
                null
            } else if (metadata?.system == SystemID.PSX.dbname && isUnprovenPS1InPS2Folder(storageFile)) {
                findByPathAndSupportedExtension(storageFile)?.takeIf { it.system == SystemID.PS2.dbname }
            } else if (metadata?.system == SystemID.PSP.dbname && isUnprovenPSPInPS2Folder(storageFile)) {
                findByPathAndSupportedExtension(storageFile)?.takeIf { it.system == SystemID.PS2.dbname } ?: metadata
            } else {
                metadata
            }

        resolved?.let { Timber.d("Metadata retrieved for item: $it") }

        return resolved
    }

    private fun isUnprovenPS1InPS2Folder(file: StorageFile): Boolean {
        val isProven = file.systemID == SystemID.PSX && file.serial != null
        return !isProven &&
            matchAliasLength(file.path, SystemID.PS2.dbname) > matchAliasLength(file.path, SystemID.PSX.dbname)
    }

    private fun isUnprovenPSPInPS2Folder(file: StorageFile): Boolean {
        return file.extension == "cso" &&
            file.systemID == SystemID.PSP &&
            file.serial == null &&
            matchAliasLength(file.path, SystemID.PS2.dbname) > matchAliasLength(file.path, SystemID.PSP.dbname)
    }

    private fun isInUnsupportedPlaystationFolder(path: String?): Boolean {
        val segments =
            path?.lowercase(Locale.getDefault())
                ?.split('/', '\\', ':')
                ?.filter { it.isNotBlank() }
                ?.map { normalizeFolderSegment(it) }
                ?: return false
        val parentSegments = if (segments.size > 1) segments.dropLast(1) else emptyList()
        return parentSegments.any { it in UNSUPPORTED_PLAYSTATION_FOLDERS }
    }

    private fun convertToGameMetadata(rom: LibretroRom): GameMetadata {
        return GameMetadata(
            name = rom.name,
            romName = rom.romName,
            // Skip Libretro thumbnail URLs -- they often grab low-res or wrong box art and hit the network even when users only want custom covers.
            // thumbnail = computeCoverUrl(GameSystem.findById(rom.system!!), rom.name),
            thumbnail = null,
            system = rom.system,
            developer = rom.developer,
        )
    }

    private suspend fun findAllByFileNameOrBare(
        db: LibretroDatabase,
        file: StorageFile,
    ): List<LibretroRom> {
        val exact = db.gameDao().findAllByFileName(file.name)
        if (exact.isNotEmpty()) return exact
        val bareName = file.name.substringAfterLast('/').substringAfterLast('\\')
        return if (bareName != file.name) db.gameDao().findAllByFileName(bareName) else emptyList()
    }

    private suspend fun findByFilename(
        db: LibretroDatabase,
        file: StorageFile,
    ): GameMetadata? {
        val candidates =
            findAllByFileNameOrBare(db, file)
                .filter { extractGameSystem(it).scanOptions.scanByFilename }
        if (candidates.isEmpty()) return null
        val matched =
            if (candidates.size == 1) {
                candidates.first()
            } else {
                candidates
                    .map { rom -> rom to matchAliasLength(file.path, extractGameSystem(rom).id.dbname) }
                    .filter { (_, score) -> score > 0 }
                    .maxByOrNull { (_, score) -> score }
                    ?.first
                    ?: candidates.first()
            }
        return convertToGameMetadata(matched)
    }

    private suspend fun findByPathAndFilename(
        db: LibretroDatabase,
        file: StorageFile,
    ): GameMetadata? {
        val candidates =
            findAllByFileNameOrBare(db, file)
                .filter { extractGameSystem(it).scanOptions.scanByPathAndFilename }
        if (candidates.isEmpty()) return null
        val matched =
            candidates
                .map { rom -> rom to matchAliasLength(file.path, extractGameSystem(rom).id.dbname) }
                .filter { (_, score) -> score > 0 }
                .maxByOrNull { (_, score) -> score }
                ?.first
                ?: if (isArcadeFolder(file.path)) {
                    candidates.firstOrNull { it.system == SystemID.FBNEO.dbname }
                        ?: candidates.firstOrNull { it.system == SystemID.MAME2003PLUS.dbname }
                } else {
                    null
                }
        return matched?.let { convertToGameMetadata(it) }
    }

    private fun isGenericArcadeFolder(path: String?): Boolean {
        val segments =
            path?.lowercase(Locale.getDefault())
                ?.split('/', '\\', ':')
                ?.filter { it.isNotBlank() }
                ?.map { normalizeFolderSegment(it) }
                ?: return false
        val parentSegments = if (segments.size > 1) segments.dropLast(1) else emptyList()
        val directParent = parentSegments.lastOrNull() ?: return false
        return parentSegments.any { it in GENERIC_ARCADE_FOLDERS } ||
            GENERIC_ARCADE_FOLDERS.any { alias ->
                directParent.startsWith("$alias ") ||
                    directParent.endsWith(" $alias") ||
                    directParent.contains(" $alias ")
            }
    }

    private fun isArcadeFolder(path: String?): Boolean {
        return isGenericArcadeFolder(path) ||
            matchAliasLength(path, SystemID.FBNEO.dbname) > 0 ||
            matchAliasLength(path, SystemID.MAME2003PLUS.dbname) > 0
    }

    private fun findByPathAndSupportedExtension(file: StorageFile): GameMetadata? {
        val system =
            sortedSystemIds
                .map { dbname -> dbname to matchAliasLength(file.path, dbname) }
                .filter { (_, score) -> score > 0 }
                .sortedByDescending { (_, score) -> score }
                .map { (dbname, _) -> GameSystem.findById(dbname) }
                .filter { it.scanOptions.scanByPathAndSupportedExtensions }
                .firstOrNull { it.supportedExtensions.contains(file.extension) }

        return system?.let {
            GameMetadata(
                name = displayNameFor(file),
                romName = file.name,
                thumbnail = null,
                system = it.id.dbname,
                developer = null,
            )
        }
    }

    private fun displayNameFor(file: StorageFile): String {
        val bareName = file.extensionlessName.substringAfterLast('/').substringAfterLast('\\')
        val path = file.path
        if (
            file.extension in setOf("cue", "gdi") &&
            bareName.equals("disc", ignoreCase = true) &&
            path != null &&
            (path.endsWith(".zip", ignoreCase = true) || path.endsWith(".7z", ignoreCase = true))
        ) {
            return path.substringAfterLast('/').substringAfterLast('\\').substringAfterLast(':').substringBeforeLast('.')
        }
        return bareName
    }

    private fun matchAliasLength(
        parent: String?,
        dbname: String,
    ): Int {
        val normalized = parent?.toLowerCase(Locale.getDefault()) ?: return 0
        val aliases = SYSTEM_FOLDER_ALIASES[dbname]
        if (aliases != null) {
            val segments = normalized.split('/', '\\', ':').filter { it.isNotBlank() }
            val rawParentSegments = if (segments.size > 1) segments.dropLast(1) else segments
            val parentSegments = rawParentSegments.map { normalizeFolderSegment(it) }
            var bestMatch = 0
            for ((index, segment) in parentSegments.withIndex()) {
                for (alias in aliases) {
                    val matched =
                        if (alias.length <= 3 || alias in EXACT_ONLY_ALIASES) {
                            segment == alias
                        } else {
                            segment == alias ||
                                segment.startsWith("$alias ") ||
                                segment.endsWith(" $alias") ||
                                segment.contains(" $alias ")
                        }
                    if (matched) {
                        val score = (index + 1) * 1000 + alias.length
                        if (score > bestMatch) {
                            bestMatch = score
                        }
                    }
                }
            }
            return bestMatch
        }
        return if (normalized.contains(dbname)) dbname.length else 0
    }

    private fun normalizeFolderSegment(segment: String): String {
        return segment.replace(NORMALIZE_FOLDER_REGEX, " ").trim()
    }

    private suspend fun findByArchiveCRC(
        file: StorageFile,
        db: LibretroDatabase,
    ): GameMetadata? {
        return file.archiveCrc
            ?.let { db.gameDao().findByCRC(it) }
            ?.takeIf { extractGameSystem(it).scanOptions.scanByPathAndFilename }
            ?.let { convertToGameMetadata(it) }
    }

    private suspend fun findByCRC(
        file: StorageFile,
        db: LibretroDatabase,
    ): GameMetadata? {
        if (file.crc == null || file.crc == "0") return null
        return file.crc?.let { crc32 -> db.gameDao().findByCRC(crc32) }
            ?.let { convertToGameMetadata(it) }
    }

    private suspend fun findBySerial(
        file: StorageFile,
        db: LibretroDatabase,
    ): GameMetadata? {
        val serial = file.serial ?: return null
        val expectedSystem = file.systemID?.dbname
        val candidates = db.gameDao().findAllBySerial(serial)
        val matched =
            if (expectedSystem != null) {
                candidates.firstOrNull { it.system == expectedSystem }
                    ?: if (expectedSystem == SystemID.NINTENDO_3DS.dbname && serial.contains('-')) {
                        val shortSerial = serial.substringAfterLast('-')
                        if (shortSerial.length == 4) {
                            db.gameDao().findAllBySerial(shortSerial)
                                .firstOrNull { it.system == expectedSystem }
                        } else {
                            null
                        }
                    } else {
                        null
                    }
            } else {
                candidates.firstOrNull()
            }
        return matched
            ?.takeUnless { file.extension == "chd" && hasOtherDiscNumber(file.name, it.name) }
            ?.let { convertToGameMetadata(it) }
    }

    private fun hasOtherDiscNumber(
        fileName: String,
        title: String?,
    ): Boolean {
        val fileDisc = DISC_NUMBER_REGEX.find(fileName)?.groupValues?.get(1)?.toIntOrNull() ?: return false
        val titleDisc = title?.let { DISC_NUMBER_REGEX.find(it) }?.groupValues?.get(1)?.toIntOrNull()
        return fileDisc != titleDisc
    }

    private fun findByKnownSystem(file: StorageFile): GameMetadata? {
        if (file.systemID == null) return null

        return GameMetadata(
            name = file.title ?: displayNameFor(file),
            romName = file.name,
            thumbnail = null,
            system = file.systemID!!.dbname,
            developer = file.developer,
        )
    }

    private fun findByUniqueExtension(file: StorageFile): GameMetadata? {
        val system = GameSystem.findByUniqueFileExtension(file.extension)

        if (system?.scanOptions?.scanByUniqueExtension == false) {
            return null
        }

        val result =
            system?.let {
                GameMetadata(
                    name = displayNameFor(file),
                    romName = file.name,
                    thumbnail = null,
                    system = it.id.dbname,
                    developer = null,
                )
            }

        return result
    }

    private fun extractGameSystem(rom: LibretroRom): GameSystem {
        return GameSystem.findById(rom.system!!)
    }

    // Disabled Libretro box-art scraping (raw.githubusercontent.com/libretro/libretro-thumbnails)
    // to stop fetching low-res/wrong thumbnails on scan; system/title/developer matching still uses LibretroDB.
    // private fun computeCoverUrl(
    //     system: GameSystem,
    //     name: String?,
    // ): String? {
    //     var systemName = system.libretroFullName
    //
    //     // Specific mame version don't have any thumbnails in Libretro database
    //     if (system.id == SystemID.MAME2003PLUS) {
    //         systemName = "MAME"
    //     }
    //
    //     if (name == null) {
    //         return null
    //     }
    //
    //     val imageType = "Named_Boxarts"
    //
    //     val thumbGameName = name.replace(THUMB_REPLACE, "_")
    //
    //     return "https://raw.githubusercontent.com/libretro/libretro-thumbnails/master/$systemName/$imageType/$thumbGameName.png"
    // }
}
