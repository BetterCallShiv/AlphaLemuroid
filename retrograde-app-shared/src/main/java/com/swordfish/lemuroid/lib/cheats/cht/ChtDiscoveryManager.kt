package com.swordfish.lemuroid.lib.cheats.cht

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.readEntryHeadForUri
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.cheats.CheatValidator
import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.GameIdentityResolver
import com.swordfish.lemuroid.lib.cheats.ValidationResult
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.dao.CheatDao
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import com.swordfish.lemuroid.lib.storage.scanner.JarReader
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

data class DiscoveredCht(
    val id: String,
    val name: String,
    val source: ChtSource,
    val content: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as DiscoveredCht
        return id == other.id
    }

    override fun hashCode(): Int {
        return id.hashCode()
    }
}

enum class ChtSource {
    IN_ZIP,
    EXTERNAL_FILE,
}

object ChtDiscoveryManager {
    private const val PREFS_AUTO_CHT_HASH_PREFIX = "pref_key_game_auto_cht_hash_"
    private const val MAX_IN_ARCHIVE_CHT_BYTES = 2 * 1024 * 1024
    private val MASTER_CODE_REGEX =
        Regex("""\b(Master\s*Code|\(M\)|\[M\]|Enable\s*Code)\b""", RegexOption.IGNORE_CASE)

    init {
        LibretroDroidSevenZipBackend.ensureRegistered()
    }

    fun discoverChtFiles(
        context: Context,
        game: Game,
        identity: GameIdentity? = GameIdentityResolver.getCached(context, game),
    ): List<DiscoveredCht> {
        val results = mutableListOf<DiscoveredCht>()
        val fileUri = Uri.parse(game.fileUri)
        val archiveFormat = ExternalStorageHelper.getArchiveFormat(context, fileUri, game.fileName)
        val localFile = ExternalStorageHelper.resolveUriToFile(fileUri)

        if (archiveFormat == ArchiveFormat.SEVEN_ZIP) {
            runCatching {
                val entries = LibretroDroidSevenZipBackend.listEntriesForUri(context, fileUri).orEmpty()
                for (entry in entries) {
                    if (!entry.isDirectory && isSupportedCheatFile(entry.name, game.systemId)) {
                        val bytes =
                            LibretroDroidSevenZipBackend.readEntryHeadForUri(
                                context = context,
                                uri = fileUri,
                                entryName = entry.name,
                                maxBytes = MAX_IN_ARCHIVE_CHT_BYTES,
                            ) ?: continue
                        val simpleName = File(entry.name).name
                        results.add(
                            DiscoveredCht(
                                id = "7z:${entry.name}",
                                name = simpleName,
                                source = ChtSource.IN_ZIP,
                                content = bytes,
                            ),
                        )
                    }
                }
            }.onFailure {
                Timber.e(it, "Failed to scan in-7z .cht files for game ${game.id}")
            }
        } else if (archiveFormat == ArchiveFormat.ZIP) {
            runCatching {
                if (localFile != null && localFile.isFile) {
                    ZipFile(localFile).use { zip ->
                        val entries = zip.entries()
                        while (entries.hasMoreElements()) {
                            val entry = entries.nextElement()
                            if (!entry.isDirectory && isSupportedCheatFile(entry.name, game.systemId)) {
                                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                                val simpleName = File(entry.name).name
                                results.add(
                                    DiscoveredCht(
                                        id = "zip:${entry.name}",
                                        name = simpleName,
                                        source = ChtSource.IN_ZIP,
                                        content = bytes,
                                    ),
                                )
                            }
                        }
                    }
                } else {
                    val cheatFiles =
                        readZippedCheatFiles(context, fileUri, game.systemId)
                            ?: streamZippedCheatFiles(context, fileUri, game.systemId)
                    cheatFiles.mapTo(results) { (entryName, bytes) ->
                        DiscoveredCht(
                            id = "zip:$entryName",
                            name = File(entryName).name,
                            source = ChtSource.IN_ZIP,
                            content = bytes,
                        )
                    }
                }
            }.onFailure {
                Timber.e(it, "Failed to scan in-zip .cht files for game ${game.id}")
            }
        }

        if (localFile == null) {
            runCatching {
                val romDoc = DocumentFile.fromSingleUri(context, fileUri)
                val romBaseName = (romDoc?.name ?: game.fileName).substringBeforeLast('.')

                val docId = runCatching { DocumentsContract.getDocumentId(fileUri) }.getOrNull()
                if (docId != null && (docId.contains('/') || docId.contains(':'))) {
                    val parentDocId =
                        if (docId.contains('/')) {
                            docId.substringBeforeLast('/')
                        } else {
                            docId.substringBeforeLast(':') + ":"
                        }

                    val externalFolders = ExternalStorageHelper.getConfiguredExternalFolders(context)
                    for (folder in externalFolders) {
                        val rootUri = Uri.parse(folder)
                        runCatching {
                            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(rootUri, parentDocId)
                            val projection =
                                arrayOf(
                                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                    DocumentsContract.Document.COLUMN_SIZE,
                                )
                            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                                while (cursor.moveToNext()) {
                                    val childDocId = cursor.getString(0)
                                    val childName = cursor.getString(1)
                                    if (childName != null && isSupportedCheatFile(childName, game.systemId)) {
                                        val childBase = childName.substringBeforeLast('.')
                                        if (matchesGameCheatFile(childBase, romBaseName, identity)) {
                                            val childUri = DocumentsContract.buildDocumentUriUsingTree(rootUri, childDocId)
                                            val bytes = context.contentResolver.openInputStream(childUri)?.use { it.readBytes() }
                                            if (bytes != null && bytes.isNotEmpty()) {
                                                results.add(
                                                    DiscoveredCht(
                                                        id = "file:$childDocId",
                                                        name = childName,
                                                        source = ChtSource.EXTERNAL_FILE,
                                                        content = bytes,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }.onFailure {
                Timber.e(it, "Failed to scan external .cht files for game ${game.id}")
            }
        }

        if (localFile != null) {
            runCatching {
                val romBaseName = localFile.nameWithoutExtension
                val parent = localFile.parentFile
                if (parent != null && parent.isDirectory) {
                    parent.listFiles()?.filter { it.isFile && isSupportedCheatFile(it.name, game.systemId) }?.forEach { child ->
                        val childBase = child.nameWithoutExtension
                        if (matchesGameCheatFile(childBase, romBaseName, identity)) {
                            val bytes = child.readBytes()
                            if (bytes.isNotEmpty()) {
                                results.add(
                                    DiscoveredCht(
                                        id = "local:${child.absolutePath}",
                                        name = child.name,
                                        source = ChtSource.EXTERNAL_FILE,
                                        content = bytes,
                                    ),
                                )
                            }
                        }
                    }
                }
            }.onFailure {
                Timber.e(it, "Failed to scan local file .cht files for game ${game.id}")
            }
        }

        return results.distinctBy { it.id }
    }

    private fun readZippedCheatFiles(
        context: Context,
        uri: Uri,
        systemId: String,
    ): List<Pair<String, ByteArray>>? =
        runCatching {
            JarReader.use(context, uri) { reader ->
                reader.entries
                    .filter { it.size > 0L && isSupportedCheatFile(it.name, systemId) }
                    .map { it.name to (reader.read(it, MAX_IN_ARCHIVE_CHT_BYTES) ?: return@use null) }
            }
        }.getOrNull()

    private fun streamZippedCheatFiles(
        context: Context,
        uri: Uri,
        systemId: String,
    ): List<Pair<String, ByteArray>> {
        val cheatFiles = mutableListOf<Pair<String, ByteArray>>()
        context.openUriInputStream(uri)?.toBufferedZipInputStream()?.use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && isSupportedCheatFile(entry.name, systemId)) {
                    cheatFiles.add(entry.name to zip.readBytes())
                }
                entry = zip.nextEntry
            }
        }
        return cheatFiles
    }

    suspend fun syncDiscoveredCheats(
        context: Context,
        game: Game,
        cheatDao: CheatDao,
    ): Int {
        if (!CheatSupport.isSystemSupported(game.systemId)) {
            return 0
        }

        val identity =
            if (CheatSupport.isFileBackedSystem(game.systemId)) {
                runCatching { GameIdentityResolver.resolve(context, game) }.getOrNull()
            } else {
                GameIdentityResolver.getCached(context, game)
            }
        val discovered = discoverChtFiles(context, game, identity)
        if (discovered.isEmpty()) {
            return 0
        }

        val digest = MessageDigest.getInstance("SHA-256")
        discovered.sortedBy { it.id }.forEach { cht ->
            digest.update(cht.id.toByteArray(Charsets.UTF_8))
            digest.update(cht.content)
        }
        val currentHash = digest.digest().joinToString("") { "%02x".format(it) }

        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        val prefKey = "$PREFS_AUTO_CHT_HASH_PREFIX${game.id}"
        val savedHash = prefs.getString(prefKey, null)
        if (savedHash == currentHash) {
            return 0
        }

        val existingCheats = cheatDao.getCheatsForGameSync(game.id)
        val existingNormalizedCodes = existingCheats.map { ChtImportManager.normalizeCode(it.code) }.toMutableSet()
        val seenCodesInBatch = mutableSetOf<String>()

        val newCheatsToInsert = mutableListOf<Cheat>()
        var currentOrderIndex = existingCheats.size

        for (discoveredFile in discovered) {
            val chtFile = runCatching {
                val text = discoveredFile.content.toString(Charsets.UTF_8)
                val preferredFormat = inferFormatForDiscoveredFile(game.systemId, discoveredFile.name, text)
                ChtParser.parse(text, preferredFormat)
            }.getOrNull() ?: continue

            for (entry in chtFile.entries) {
                val formattedCode = CheatFormatter.normalizeEntryCode(game.systemId, entry.code)
                if (formattedCode.isEmpty()) continue

                val normalized = ChtImportManager.normalizeCode(formattedCode)
                if (existingNormalizedCodes.contains(normalized) || seenCodesInBatch.contains(normalized)) {
                    continue
                }

                val hintedType =
                    entry.extraFields[EXTRA_CHEAT_TYPE_HINT]
                        ?.let { com.swordfish.lemuroid.lib.cheats.CheatType.findById(it) }
                        ?.takeIf { it.systemIds.contains(game.systemId.lowercase()) }
                val detectedType = hintedType ?: CheatValidator.detectType(game.systemId, formattedCode) ?: continue
                val validation = CheatValidator.validate(detectedType, formattedCode, game.systemId)
                if (validation !is ValidationResult.Valid) continue

                val title = entry.description.trim().ifEmpty { "Cheat ${entry.index}" }
                val isMaster = MASTER_CODE_REGEX.containsMatchIn(title)

                seenCodesInBatch.add(normalized)
                val parsedDesc = ChtImportManager.formatEntryDescription(entry)
                val autoDesc = context.getString(com.swordfish.lemuroid.lib.R.string.cheat_auto_discovered_desc, discoveredFile.name)
                newCheatsToInsert.add(
                    Cheat(
                        gameId = game.id,
                        title = title,
                        description = parsedDesc ?: autoDesc,
                        systemId = game.systemId,
                        cheatType = detectedType.id,
                        code = formattedCode,
                        enabled = false,
                        isMasterCode = isMaster,
                        masterCodeId = null,
                        orderIndex = currentOrderIndex++,
                    ),
                )
            }
        }

        if (newCheatsToInsert.isNotEmpty()) {
            cheatDao.insertCheats(newCheatsToInsert)
            Timber.i("Auto-discovered and imported ${newCheatsToInsert.size} cheats for game ${game.id} (${game.title})")
        }

        prefs.edit().putString(prefKey, currentHash).apply()
        return newCheatsToInsert.size
    }

    fun clearAutoChtHash(context: Context, gameId: Int) {
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        prefs.edit().remove("$PREFS_AUTO_CHT_HASH_PREFIX$gameId").apply()
    }

    private fun inferFormatForDiscoveredFile(
        systemId: String,
        fileName: String,
        content: String,
    ): CheatEntryFormat? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            systemId.equals(SystemID.PS2.dbname, ignoreCase = true) && ext == "pnach" ->
                CheatEntryFormat.PS2_PNACH
            systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
                systemId.equals(SystemID.WII.dbname, ignoreCase = true) -> {
                when {
                    ext == "ini" || DolphinIniParser.looksLikeDolphinIni(content) -> CheatEntryFormat.DOLPHIN_INI
                    ext == "txt" -> CheatEntryFormat.DOLPHIN_WIIRD_TXT
                    else -> null
                }
            }
            systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true) && ext == "txt" ->
                CheatEntryFormat.N3DS_GATEWAY_TXT
            else -> null
        }
    }

    private fun isSupportedCheatFile(fileName: String, systemId: String): Boolean {
        return fileName.endsWith(".cht", ignoreCase = true) ||
            (systemId.equals(SystemID.PSP.dbname, ignoreCase = true) && fileName.endsWith(".ini", ignoreCase = true)) ||
            (systemId.equals(SystemID.PS2.dbname, ignoreCase = true) && fileName.endsWith(".pnach", ignoreCase = true)) ||
            ((systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
                systemId.equals(SystemID.WII.dbname, ignoreCase = true)) &&
                (fileName.endsWith(".ini", ignoreCase = true) || fileName.endsWith(".txt", ignoreCase = true))) ||
            (systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true) && fileName.endsWith(".txt", ignoreCase = true))
    }

    private fun matchesGameCheatFile(
        childBase: String,
        romBaseName: String,
        identity: GameIdentity?,
    ): Boolean {
        if (matchesRomBaseName(childBase, romBaseName)) return true
        val serial = identity?.serial?.takeIf { it.isNotBlank() }
        if (serial != null && matchesRomBaseName(childBase, serial)) return true
        val crc = identity?.ps2ElfCrc?.takeIf { it.isNotBlank() }
        if (crc != null &&
            (childBase.equals(crc, ignoreCase = true) || childBase.endsWith("_$crc", ignoreCase = true))
        ) {
            return true
        }
        val nintendoId6 = identity?.nintendoGameId6?.takeIf { it.length == 6 }
        if (nintendoId6 != null &&
            (childBase.equals(nintendoId6, ignoreCase = true) ||
                childBase.equals(nintendoId6.take(4), ignoreCase = true) ||
                childBase.equals(nintendoId6.take(3), ignoreCase = true))
        ) {
            return true
        }
        val threeDsTitleId = identity?.threeDsTitleId?.takeIf { it.length == 16 }
        if (threeDsTitleId != null && childBase.equals(threeDsTitleId, ignoreCase = true)) {
            return true
        }
        return false
    }

    private fun matchesRomBaseName(childBase: String, romBaseName: String): Boolean {
        return childBase.equals(romBaseName, ignoreCase = true) ||
            (childBase.startsWith(romBaseName, ignoreCase = true) &&
                childBase.length > romBaseName.length &&
                !childBase[romBaseName.length].isLetterOrDigit())
    }
}
