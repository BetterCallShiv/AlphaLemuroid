package com.swordfish.lemuroid.metadata.libretrodb

import com.swordfish.lemuroid.common.kotlin.filterNullable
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
        private val THUMB_REPLACE = Regex("[&*/:`<>?\\\\|]")

        private val SYSTEM_FOLDER_ALIASES =
            mapOf(
                "pce" to listOf("pce", "pcengine", "pc-engine", "pc engine", "turbografx", "tg16"),
                "32x" to listOf("32x", "sega32x", "sega 32x", "sega-32x"),
                "sg1000" to listOf("sg1000", "sg-1000", "sg 1000"),
                "sgx" to listOf("sgx", "supergrafx", "super grafx"),
                "vb" to listOf("vb", "virtualboy", "virtual boy", "virtual-boy", "vboy"),
                "pokemini" to listOf("pokemini", "pokemon mini", "pokemonmini", "pokemon-mini", "poke mini"),
                "vectrex" to listOf("vectrex", "vecx"),
                "dreamcast" to listOf("dreamcast", "dc", "sega dreamcast", "sega-dreamcast"),
                "saturn" to listOf("saturn", "sega saturn", "sega-saturn", "ss"),
            )

        private val UNSUPPORTED_PLAYSTATION_FOLDERS =
            setOf("ps2", "playstation 2", "playstation2", "ps-2", "ps3", "playstation 3", "playstation3", "ps-3")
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
                findByCRC(storageFile, db)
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
            } else {
                metadata
            }

        resolved?.let { Timber.d("Metadata retrieved for item: $it") }

        return resolved
    }

    private fun isInUnsupportedPlaystationFolder(path: String?): Boolean {
        val segments =
            path?.lowercase(Locale.getDefault())
                ?.split('/', '\\', ':')
                ?.filter { it.isNotBlank() }
                ?: return false
        val parentSegments = if (segments.size > 1) segments.dropLast(1) else emptyList()
        return parentSegments.any { it in UNSUPPORTED_PLAYSTATION_FOLDERS }
    }

    private fun convertToGameMetadata(rom: LibretroRom): GameMetadata {
        val system = GameSystem.findById(rom.system!!)
        return GameMetadata(
            name = rom.name,
            romName = rom.romName,
            thumbnail = computeCoverUrl(system, rom.name),
            system = rom.system,
            developer = rom.developer,
        )
    }

    private suspend fun findByFilename(
        db: LibretroDatabase,
        file: StorageFile,
    ): GameMetadata? {
        return db.gameDao().findByFileName(file.name)
            .filterNullable { extractGameSystem(it).scanOptions.scanByFilename }
            ?.let { convertToGameMetadata(it) }
    }

    private suspend fun findByPathAndFilename(
        db: LibretroDatabase,
        file: StorageFile,
    ): GameMetadata? {
        return db.gameDao().findByFileName(file.name)
            .filterNullable { extractGameSystem(it).scanOptions.scanByPathAndFilename }
            .filterNullable { parentContainsSystem(file.path, extractGameSystem(it).id.dbname) }
            ?.let { convertToGameMetadata(it) }
    }

    private fun findByPathAndSupportedExtension(file: StorageFile): GameMetadata? {
        val system =
            sortedSystemIds
                .filter { parentContainsSystem(file.path, it) }
                .map { GameSystem.findById(it) }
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

    private fun parentContainsSystem(
        parent: String?,
        dbname: String,
    ): Boolean {
        val normalized = parent?.toLowerCase(Locale.getDefault()) ?: return false
        val aliases = SYSTEM_FOLDER_ALIASES[dbname]
        if (aliases != null) {
            val segments = normalized.split('/', '\\', ':').filter { it.isNotBlank() }
            val parentSegments = if (segments.size > 1) segments.dropLast(1) else segments
            return parentSegments.any { segment ->
                aliases.any { alias ->
                    if (alias.length <= 3) segment == alias else segment.contains(alias)
                }
            }
        }
        return normalized.contains(dbname)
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
        if (file.serial == null) return null
        return db.gameDao().findBySerial(file.serial!!)
            ?.let { convertToGameMetadata(it) }
    }

    private fun findByKnownSystem(file: StorageFile): GameMetadata? {
        if (file.systemID == null) return null

        return GameMetadata(
            name = displayNameFor(file),
            romName = file.name,
            thumbnail = null,
            system = file.systemID!!.dbname,
            developer = null,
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

    private fun computeCoverUrl(
        system: GameSystem,
        name: String?,
    ): String? {
        var systemName = system.libretroFullName

        // Specific mame version don't have any thumbnails in Libretro database
        if (system.id == SystemID.MAME2003PLUS) {
            systemName = "MAME"
        }

        if (name == null) {
            return null
        }

        val imageType = "Named_Boxarts"

        val thumbGameName = name.replace(THUMB_REPLACE, "_")

        return "https://raw.githubusercontent.com/libretro/libretro-thumbnails/master/$systemName/$imageType/$thumbGameName.png"
    }
}
