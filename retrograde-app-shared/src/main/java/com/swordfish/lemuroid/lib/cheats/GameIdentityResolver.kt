package com.swordfish.lemuroid.lib.cheats

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.readEntryHeadForUri
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.lib.game.Ps2DiscFiles
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidChdReader
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import com.swordfish.lemuroid.lib.storage.scanner.CompressedDiscSource
import com.swordfish.lemuroid.lib.storage.scanner.FileDiscSource
import com.swordfish.lemuroid.lib.storage.scanner.JarReader
import com.swordfish.lemuroid.lib.storage.scanner.PlayStationDisc
import com.swordfish.lemuroid.lib.storage.scanner.SerialScanner
import com.swordfish.lemuroid.lib.storage.scanner.StreamDiscSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

data class GameIdentity(
    val serial: String? = null,
    val ps2ElfCrc: String? = null,
    val nintendoGameId6: String? = null,
    val threeDsTitleId: String? = null,
) {
    fun hasAnyId(): Boolean =
        !serial.isNullOrBlank() ||
            !ps2ElfCrc.isNullOrBlank() ||
            !nintendoGameId6.isNullOrBlank() ||
            !threeDsTitleId.isNullOrBlank()
}

private data class GameFileStamp(
    val size: Long,
    val lastModified: Long,
)

private data class CachedGameIdentity(
    val identity: GameIdentity,
    val fileStamp: GameFileStamp?,
)

object GameIdentityResolver {
    private const val PREFS_NAME = "game_identity_cache_v2"
    private const val KEY_PREFIX = "game_"
    private val PS2_COMPRESSED_EXTENSIONS = setOf("cso", "zso")
    private val PS2_DESCRIPTOR_EXTENSIONS = setOf("cue", "ccd", "m3u")
    private val PS2_DISC_IMAGE_EXTENSIONS = setOf("iso", "bin", "img", "mdf")
    private const val ARCHIVE_DISC_HEAD_BYTES = 512 * 1024
    private val PSP_SERIAL_IN_NAME_REGEX =
        Regex("""\b([A-Z]{4})[_-]?(\d{5})\b""", RegexOption.IGNORE_CASE)
    private val PS2_SERIAL_IN_NAME_REGEX =
        Regex("""\b(S[LC][UEPJKA][SM]|SCED|SCKA|PAPX|PBPX)[_-]?(\d{3})\.?(\d{2})\b""", RegexOption.IGNORE_CASE)
    private val THREE_DS_TITLE_ID_REGEX = Regex("^[0-9A-Fa-f]{16}$")

    private val memoryCache = ConcurrentHashMap<String, CachedGameIdentity>()

    private fun memoryKey(game: Game): String = "${game.id}:${game.fileUri.hashCode()}:${game.fileName}"

    fun getCached(
        context: Context,
        game: Game,
    ): GameIdentity? = readCache(context, game)?.identity

    private fun readCache(
        context: Context,
        game: Game,
    ): CachedGameIdentity? {
        val mKey = memoryKey(game)
        memoryCache[mKey]?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("$KEY_PREFIX${game.id}", null) ?: return null
        val parsed =
            runCatching {
                val json = JSONObject(raw)
                if (json.optInt("uriHash", Int.MIN_VALUE) != game.fileUri.hashCode() ||
                    json.optString("fileName", "") != game.fileName
                ) {
                    return@runCatching null
                }
                val identity =
                    GameIdentity(
                        serial = json.optString("serial").takeIf { it.isNotBlank() },
                        ps2ElfCrc = json.optString("ps2ElfCrc").takeIf { it.isNotBlank() },
                        nintendoGameId6 = json.optString("nintendoGameId6").takeIf { it.isNotBlank() },
                        threeDsTitleId = json.optString("threeDsTitleId").takeIf { it.isNotBlank() },
                    )
                val fileStamp =
                    if (json.has("fileSize")) {
                        GameFileStamp(json.getLong("fileSize"), json.optLong("fileModified"))
                    } else {
                        null
                    }
                CachedGameIdentity(identity, fileStamp)
            }.getOrNull() ?: return null

        memoryCache[mKey] = parsed
        return parsed
    }

    fun rememberThreeDsTitleId(
        context: Context,
        game: Game,
        titleId: String?,
    ) {
        val normalized = titleId?.trim()?.uppercase(Locale.ROOT) ?: return
        if (!THREE_DS_TITLE_ID_REGEX.matches(normalized)) return
        val existing = getCached(context, game) ?: GameIdentity()
        val updated = existing.copy(threeDsTitleId = normalized)
        saveCache(context, game, updated, readFileStamp(context, game))
    }

    fun clearMemoryCache() {
        memoryCache.clear()
    }

    suspend fun resolve(
        context: Context,
        game: Game,
        dataFiles: List<DataFile> = emptyList(),
        romFiles: RomFiles? = null,
    ): GameIdentity =
        withContext(Dispatchers.IO) {
            val stored = readCache(context, game)
            val fileStamp = readFileStamp(context, game)
            val isSameFile = fileStamp == null || stored?.fileStamp == fileStamp
            val cached = stored?.identity?.takeIf { isSameFile || stored.fileStamp?.size == fileStamp?.size }
            if (isSameFile && cached != null && isSufficientForSystem(game.systemId, cached)) {
                return@withContext cached
            }

            val resolved =
                when (game.systemId.lowercase(Locale.ROOT)) {
                    SystemID.PS2.dbname -> resolvePs2(context, game, dataFiles, romFiles)
                    SystemID.PSP.dbname -> resolvePsp(context, game)
                    SystemID.GAMECUBE.dbname, SystemID.WII.dbname ->
                        resolveNintendo(context, game, dataFiles, romFiles)
                    SystemID.NINTENDO_3DS.dbname -> resolveThreeDs(context, game, cached)
                    else -> GameIdentity()
                }

            val merged =
                GameIdentity(
                    serial = resolved.serial ?: cached?.serial,
                    ps2ElfCrc = resolved.ps2ElfCrc ?: cached?.ps2ElfCrc,
                    nintendoGameId6 = resolved.nintendoGameId6 ?: cached?.nintendoGameId6,
                    threeDsTitleId = resolved.threeDsTitleId ?: cached?.threeDsTitleId,
                )

            if (merged.hasAnyId() || stored != null) {
                saveCache(context, game, merged, fileStamp)
            }
            merged
        }

    private fun readFileStamp(
        context: Context,
        game: Game,
    ): GameFileStamp? {
        val uri = Uri.parse(game.fileUri)
        return runCatching {
            val file =
                ExternalStorageHelper.resolveUriToFile(uri)?.let { DocumentFile.fromFile(it) }
                    ?: DocumentFile.fromSingleUri(context, uri)
            file?.let { GameFileStamp(it.length(), it.lastModified()) }?.takeIf { it.size > 0L }
        }.getOrNull()
    }

    private fun isSufficientForSystem(
        systemId: String,
        identity: GameIdentity,
    ): Boolean =
        when (systemId.lowercase(Locale.ROOT)) {
            SystemID.PS2.dbname -> !identity.serial.isNullOrBlank() && !identity.ps2ElfCrc.isNullOrBlank()
            SystemID.PSP.dbname -> !identity.serial.isNullOrBlank()
            SystemID.GAMECUBE.dbname, SystemID.WII.dbname -> !identity.nintendoGameId6.isNullOrBlank()
            SystemID.NINTENDO_3DS.dbname -> !identity.threeDsTitleId.isNullOrBlank()
            else -> true
        }

    private fun saveCache(
        context: Context,
        game: Game,
        identity: GameIdentity,
        fileStamp: GameFileStamp?,
    ) {
        memoryCache[memoryKey(game)] = CachedGameIdentity(identity, fileStamp)
        runCatching {
            val json =
                JSONObject().apply {
                    put("uriHash", game.fileUri.hashCode())
                    put("fileName", game.fileName)
                    identity.serial?.let { put("serial", it) }
                    identity.ps2ElfCrc?.let { put("ps2ElfCrc", it) }
                    identity.nintendoGameId6?.let { put("nintendoGameId6", it) }
                    identity.threeDsTitleId?.let { put("threeDsTitleId", it) }
                    fileStamp?.let { put("fileSize", it.size).put("fileModified", it.lastModified) }
                }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("$KEY_PREFIX${game.id}", json.toString())
                .apply()
        }.onFailure {
            Timber.w(it, "Failed to persist GameIdentity cache for game %d", game.id)
        }
    }

    private fun resolvePs2(
        context: Context,
        game: Game,
        dataFiles: List<DataFile>,
        romFiles: RomFiles?,
    ): GameIdentity {
        val fromRomFiles = romFiles?.let { extractPs2IdentityFromRomFiles(it) }
        val fromUri =
            if (fromRomFiles?.serial != null && fromRomFiles.elfCrc != null) {
                fromRomFiles
            } else {
                extractPs2IdentityFromUri(context, game, dataFiles) ?: fromRomFiles
            }

        val serial =
            fromUri?.serial
                ?: fromRomFiles?.serial
                ?: extractPs2SerialFromName(game.fileName)
        val crc = fromUri?.elfCrc ?: fromRomFiles?.elfCrc
        Timber.d("Resolved PS2 identity for %s: serial=%s crc=%s", game.fileName, serial, crc)
        return GameIdentity(serial = serial, ps2ElfCrc = crc)
    }

    private fun extractPs2IdentityFromRomFiles(romFiles: RomFiles): PlayStationDisc.Ps2Identity? {
        return runCatching {
            when (romFiles) {
                is RomFiles.Standard -> {
                    val primary = romFiles.files.firstOrNull() ?: return null
                    extractPs2IdentityFromFile(primary)
                }
                is RomFiles.Virtual -> {
                    val entry = romFiles.files.firstOrNull() ?: return null
                    val ext = entry.filePath.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    ParcelFileDescriptor.dup(entry.fd.fileDescriptor).use { dup ->
                        if (ext == "chd") {
                            LibretroDroidChdReader.readPs2Identity(dup)
                        } else {
                            ParcelFileDescriptor.AutoCloseInputStream(dup).use { stream ->
                                readPs2IdentityFromDiscSource(FileDiscSource(stream.channel), ext)
                            }
                        }
                    }
                }
            }
        }.onFailure {
            Timber.w(it, "Failed extracting PS2 identity from RomFiles")
        }.getOrNull()
    }

    private fun extractPs2IdentityFromUri(
        context: Context,
        game: Game,
        dataFiles: List<DataFile>,
    ): PlayStationDisc.Ps2Identity? {
        val uri = Uri.parse(game.fileUri)
        val ext = game.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val archiveFormat = ExternalStorageHelper.getArchiveFormat(context, uri, game.fileName)

        if (archiveFormat == ArchiveFormat.ZIP || archiveFormat == ArchiveFormat.SEVEN_ZIP) {
            extractPs2IdentityFromArchive(context, uri, archiveFormat)?.let { return it }
        }

        if (ext == "chd") {
            return LibretroDroidChdReader.readPs2Identity(context, uri)
        }

        val localFile = ExternalStorageHelper.resolveUriToFile(uri)?.takeIf { it.isFile }
        if (localFile != null) {
            val targetFile =
                if (ext in PS2_DESCRIPTOR_EXTENSIONS) {
                    val resolved = Ps2DiscFiles.resolve(RomFiles.Standard(listOf(localFile)))
                    (resolved as? RomFiles.Standard)?.files?.firstOrNull() ?: localFile
                } else {
                    localFile
                }
            return extractPs2IdentityFromFile(targetFile)
        }

        if (ext in PS2_DESCRIPTOR_EXTENSIONS && dataFiles.isNotEmpty()) {
            val imageDataFile =
                dataFiles.firstOrNull { df ->
                    val dfExt = df.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    dfExt in setOf("bin", "img", "iso", "mdf", "chd", "cso", "zso")
                }
            if (imageDataFile != null) {
                val imageUri = Uri.parse(imageDataFile.fileUri)
                val imageExt = imageDataFile.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                return extractPs2IdentityFromContentUri(context, imageUri, imageExt)
            }
        }

        return extractPs2IdentityFromContentUri(context, uri, ext)
    }

    private fun extractPs2IdentityFromFile(file: File): PlayStationDisc.Ps2Identity? {
        val ext = file.extension.lowercase(Locale.ROOT)
        if (ext == "chd") {
            return runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    LibretroDroidChdReader.readPs2Identity(pfd)
                }
            }.getOrNull()
        }
        return runCatching {
            FileInputStream(file).use { fis ->
                readPs2IdentityFromDiscSource(FileDiscSource(fis.channel), ext)
            }
        }.onFailure {
            Timber.w(it, "Failed reading PS2 identity from file %s", file.name)
        }.getOrNull()
    }

    private fun extractPs2IdentityFromContentUri(
        context: Context,
        uri: Uri,
        ext: String,
    ): PlayStationDisc.Ps2Identity? {
        if (ext == "chd") {
            return LibretroDroidChdReader.readPs2Identity(context, uri)
        }
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { stream ->
                    readPs2IdentityFromDiscSource(FileDiscSource(stream.channel), ext)
                }
            }
        }.onFailure {
            Timber.w(it, "Failed reading PS2 identity from URI %s", uri)
        }.getOrNull()
    }

    private fun readPs2IdentityFromDiscSource(
        fileSource: FileDiscSource,
        ext: String,
    ): PlayStationDisc.Ps2Identity? {
        val source =
            if (ext in PS2_COMPRESSED_EXTENSIONS) {
                CompressedDiscSource.open(fileSource) ?: fileSource
            } else {
                fileSource
            }
        return PlayStationDisc.readPs2Identity(source)
    }

    private fun extractPs2IdentityFromArchive(
        context: Context,
        uri: Uri,
        archiveFormat: ArchiveFormat,
    ): PlayStationDisc.Ps2Identity? {
        return runCatching {
            val (_, headBytes) =
                readArchivedHead(context, uri, archiveFormat, PS2_DISC_IMAGE_EXTENSIONS) ?: return null
            val source = StreamDiscSource(headBytes, ByteArrayInputStream(ByteArray(0)), headBytes.size.toLong())
            val boot = PlayStationDisc.readBoot(source) ?: return null
            val serial = boot.serial ?: return null
            Timber.i("Extracted PS2 serial %s from archived disc head", serial)
            PlayStationDisc.Ps2Identity(serial = serial, elfCrc = null)
        }.onFailure {
            Timber.w(it, "Failed reading PS2 identity from archive %s", uri)
        }.getOrNull()
    }

    private fun readArchivedHead(
        context: Context,
        uri: Uri,
        archiveFormat: ArchiveFormat,
        extensions: Set<String>,
    ): Pair<String, ByteArray>? =
        when (archiveFormat) {
            ArchiveFormat.ZIP -> readHeadFromZip(context, uri, extensions)
            ArchiveFormat.SEVEN_ZIP -> readHeadFromSevenZip(context, uri, extensions)
        }

    private fun readHeadFromZip(
        context: Context,
        uri: Uri,
        extensions: Set<String>,
    ): Pair<String, ByteArray>? {
        val localFile = ExternalStorageHelper.resolveUriToFile(uri)?.takeIf { it.isFile }
        if (localFile != null) {
            ZipFile(localFile).use { zip ->
                val discEntries =
                    zip.entries().toList().filter { !it.isDirectory && hasExtension(it.name, extensions) }
                val bestEntry = discEntries.maxByOrNull { it.size } ?: return null
                return bestEntry.name to zip.getInputStream(bestEntry).use { readUpTo(it, ARCHIVE_DISC_HEAD_BYTES) }
            }
        }
        val heads =
            runCatching {
                JarReader.use(context, uri) { reader ->
                    val head =
                        reader.entries
                            .filter { hasExtension(it.name, extensions) }
                            .sortedByDescending { it.size }
                            .firstNotNullOfOrNull { entry ->
                                reader.read(entry, ARCHIVE_DISC_HEAD_BYTES)?.let { entry.name to it }
                            }
                    listOfNotNull(head)
                }
            }.getOrNull()
        if (heads != null) return heads.firstOrNull()
        return context.openUriInputStream(uri)?.use { raw ->
            raw.toBufferedZipInputStream().use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && hasExtension(entry.name, extensions)) {
                        return@use entry.name to readUpTo(zis, ARCHIVE_DISC_HEAD_BYTES)
                    }
                    entry = zis.nextEntry
                }
                null
            }
        }
    }

    private fun readHeadFromSevenZip(
        context: Context,
        uri: Uri,
        extensions: Set<String>,
    ): Pair<String, ByteArray>? {
        LibretroDroidSevenZipBackend.ensureRegistered()
        val entries = LibretroDroidSevenZipBackend.listEntriesForUri(context, uri).orEmpty()
        val best =
            entries
                .filter { !it.isDirectory && hasExtension(it.name, extensions) }
                .maxByOrNull { it.size }
                ?: return null
        return LibretroDroidSevenZipBackend.readEntryHeadForUri(context, uri, best.name, ARCHIVE_DISC_HEAD_BYTES)
            ?.let { best.name to it }
    }

    private fun hasExtension(
        fileName: String,
        extensions: Set<String>,
    ): Boolean = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT) in extensions

    private fun readUpTo(
        input: InputStream,
        maxBytes: Int,
    ): ByteArray {
        val buffer = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer, total, maxBytes - total)
            if (read <= 0) break
            total += read
        }
        return if (total == maxBytes) buffer else buffer.copyOf(total)
    }

    private fun extractPs2SerialFromName(fileName: String): String? {
        val match = PS2_SERIAL_IN_NAME_REGEX.find(fileName) ?: return null
        return "${match.groupValues[1].uppercase(Locale.ROOT)}-${match.groupValues[2]}${match.groupValues[3]}"
    }

    private fun resolvePsp(
        context: Context,
        game: Game,
    ): GameIdentity {
        val uri = Uri.parse(game.fileUri)
        val ext = game.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val scannedSerial =
            if (ext == "chd") {
                LibretroDroidChdReader.extractInfo(context, uri)?.serial
            } else {
                runCatching {
                    val localFile = ExternalStorageHelper.resolveUriToFile(uri)?.takeIf { it.isFile }
                    if (localFile != null) {
                        FileInputStream(localFile).use { SerialScanner.extractInfo(game.fileName, it).serial }
                    } else {
                        context.openUriInputStream(uri)?.use { SerialScanner.extractInfo(game.fileName, it).serial }
                    }
                }.onFailure {
                    Timber.w(it, "Failed scanning PSP serial for %s", game.fileName)
                }.getOrNull()
            }

        val serial = scannedSerial ?: extractPspSerialFromName(game.fileName)
        Timber.d("Resolved PSP identity for %s: serial=%s", game.fileName, serial)
        return GameIdentity(serial = serial)
    }

    private fun extractPspSerialFromName(fileName: String): String? {
        val match = PSP_SERIAL_IN_NAME_REGEX.find(fileName) ?: return null
        val prefix = match.groupValues[1].uppercase(Locale.ROOT)
        if (!prefix.startsWith("U") && !prefix.startsWith("N")) return null
        return "$prefix-${match.groupValues[2]}"
    }

    private fun resolveNintendo(
        context: Context,
        game: Game,
        dataFiles: List<DataFile>,
        romFiles: RomFiles?,
    ): GameIdentity {
        val readId = SerialScanner::extractNintendoGameId6
        val gameId6 =
            runCatching {
                val unpackedFiles = (romFiles as? RomFiles.Standard)?.files.orEmpty()
                unpackedFiles.firstNotNullOfOrNull { file -> file.inputStream().use { readId(file.name, it) } }
                    ?: readIdFromGameFile(context, game, SerialScanner.NINTENDO_DISC_EXTENSIONS, readId)
                    ?: dataFiles.firstNotNullOfOrNull { file ->
                        context.openUriInputStream(Uri.parse(file.fileUri))?.use { readId(file.fileName, it) }
                    }
            }.onFailure {
                Timber.w(it, "Failed scanning Nintendo GameID6 for %s", game.fileName)
            }.getOrNull()

        Timber.d("Resolved Nintendo identity for %s: gameId6=%s", game.fileName, gameId6)
        return GameIdentity(nintendoGameId6 = gameId6)
    }

    private fun resolveThreeDs(
        context: Context,
        game: Game,
        cached: GameIdentity?,
    ): GameIdentity {
        val titleId = readThreeDsTitleId(context, game) ?: cached?.threeDsTitleId

        Timber.d("Resolved 3DS identity for %s: titleId=%s", game.fileName, titleId)
        return GameIdentity(threeDsTitleId = titleId)
    }

    fun readThreeDsTitleId(
        context: Context,
        game: Game,
    ): String? =
        runCatching {
            readIdFromGameFile(context, game, SerialScanner.N3DS_EXTENSIONS, SerialScanner::extractThreeDsTitleId)
        }.onFailure {
            Timber.w(it, "Failed scanning 3DS TitleID for %s", game.fileName)
        }.getOrNull()

    private fun readIdFromGameFile(
        context: Context,
        game: Game,
        extensions: Set<String>,
        readId: (String, InputStream) -> String?,
    ): String? {
        val uri = Uri.parse(game.fileUri)
        val archiveFormat = ExternalStorageHelper.getArchiveFormat(context, uri, game.fileName)
        if (archiveFormat != null) {
            val (entryName, head) = readArchivedHead(context, uri, archiveFormat, extensions) ?: return null
            return readId(entryName, ByteArrayInputStream(head))
        }
        return context.openUriInputStream(uri)?.use { readId(game.fileName, it) }
    }
}
