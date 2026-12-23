package com.swordfish.lemuroid.lib.patch

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.readEntryHeadForUri
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import timber.log.Timber
import java.io.File
import java.util.zip.ZipFile

object PatchManager {
    private const val PREFS_PATCHES_PREFIX = "pref_key_game_patches_"
    private const val MAX_IN_ARCHIVE_PATCH_BYTES = 32 * 1024 * 1024

    init {
        LibretroDroidSevenZipBackend.ensureRegistered()
    }

    private val NON_PATCHABLE_SYSTEMS = setOf(
        SystemID.FBNEO.dbname,
        SystemID.MAME2003PLUS.dbname,
        SystemID.PSX.dbname,
        SystemID.PSP.dbname,
        SystemID.SEGACD.dbname,
        SystemID.NDS.dbname,
        SystemID.NINTENDO_3DS.dbname,
        SystemID.DOS.dbname,
        SystemID.DREAMCAST.dbname,
        SystemID.SATURN.dbname,
        SystemID.THREE_DO.dbname,
        SystemID.PC_ENGINE_CD.dbname,
        SystemID.GAMECUBE.dbname,
        SystemID.WII.dbname,
        SystemID.PSVITA.dbname,
        SystemID.PS2.dbname,
        SystemID.J2ME.dbname,
    )

    fun getEnabledPatchIds(
        context: Context,
        gameId: Int,
        availablePatches: List<RomPatch> = emptyList(),
    ): Set<String> {
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        val key = "$PREFS_PATCHES_PREFIX$gameId"
        if (prefs.contains(key)) {
            return prefs.getStringSet(key, emptySet()) ?: emptySet()
        }
        return emptySet()
    }

    fun setEnabledPatchIds(context: Context, gameId: Int, enabledIds: Set<String>) {
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        prefs.edit().putStringSet("$PREFS_PATCHES_PREFIX$gameId", enabledIds).apply()
    }

    fun disablePatch(context: Context, gameId: Int, patchId: String) {
        val current = getEnabledPatchIds(context, gameId).toMutableSet()
        if (current.remove(patchId)) {
            setEnabledPatchIds(context, gameId, current)
        }
    }

    fun discoverPatches(context: Context, game: Game): List<RomPatch> {
        if (game.systemId.lowercase() in NON_PATCHABLE_SYSTEMS) {
            return emptyList()
        }

        val patches = mutableListOf<RomPatch>()
        val fileUri = Uri.parse(game.fileUri)
        val archiveFormat = ExternalStorageHelper.getArchiveFormat(context, fileUri, game.fileName)
        val localFile = ExternalStorageHelper.resolveUriToFile(fileUri)

        if (archiveFormat == ArchiveFormat.SEVEN_ZIP) {
            runCatching {
                val entries = LibretroDroidSevenZipBackend.listEntriesForUri(context, fileUri).orEmpty()
                for (entry in entries) {
                    if (!entry.isDirectory && entry.name.endsWith(".ips", ignoreCase = true)) {
                        val patchBytes =
                            LibretroDroidSevenZipBackend.readEntryHeadForUri(
                                context = context,
                                uri = fileUri,
                                entryName = entry.name,
                                maxBytes = MAX_IN_ARCHIVE_PATCH_BYTES,
                            ) ?: continue
                        addZipPatch(context, patches, entry.name, entry.size, patchBytes)
                    }
                }
            }.onFailure {
                Timber.e(it, "Failed to scan in-7z patches for game ${game.id}")
            }
        } else if (archiveFormat == ArchiveFormat.ZIP) {
            runCatching {
                if (localFile != null && localFile.isFile) {
                    ZipFile(localFile).use { zip ->
                        val entries = zip.entries()
                        while (entries.hasMoreElements()) {
                            val entry = entries.nextElement()
                            if (!entry.isDirectory && entry.name.endsWith(".ips", ignoreCase = true)) {
                                val patchBytes = zip.getInputStream(entry).use { it.readBytes() }
                                addZipPatch(context, patches, entry.name, entry.size, patchBytes)
                            }
                        }
                    }
                } else {
                    context.openUriInputStream(fileUri)?.use { input ->
                        input.toBufferedZipInputStream().use { zip ->
                            var entry = zip.nextEntry
                            while (entry != null) {
                                if (!entry.isDirectory && entry.name.endsWith(".ips", ignoreCase = true)) {
                                    val patchBytes = zip.readBytes()
                                    addZipPatch(context, patches, entry.name, entry.size, patchBytes)
                                }
                                entry = zip.nextEntry
                            }
                        }
                    }
                }
            }.onFailure {
                Timber.e(it, "Failed to scan in-zip patches for game ${game.id}")
            }
        }

        if (localFile != null) {
            runCatching {
                val romBaseName = localFile.nameWithoutExtension
                val parent = localFile.parentFile
                if (parent != null && parent.isDirectory) {
                    parent.listFiles()
                        ?.filter { it.isFile && it.name.endsWith(".ips", ignoreCase = true) }
                        ?.forEach { child ->
                            val childBase = child.nameWithoutExtension
                            if (matchesRomBaseName(childBase, romBaseName)) {
                                val isValid = hasValidIpsHeader(child.inputStream())
                                patches.add(
                                    RomPatch(
                                        id = "local:${child.absolutePath}",
                                        name = child.name,
                                        source = PatchSource.EXTERNAL_FILE,
                                        location = Uri.fromFile(child).toString(),
                                        sizeBytes = child.length(),
                                        isValid = isValid,
                                        validationError =
                                            if (!isValid) {
                                                context.getString(com.swordfish.lemuroid.lib.R.string.game_patch_invalid_header)
                                            } else {
                                                null
                                            },
                                    ),
                                )
                            }
                        }
                }
            }.onFailure {
                Timber.e(it, "Failed to scan local external patches for game ${game.id}")
            }
        } else {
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
                                    val childSize = cursor.getLong(2)
                                    if (childName != null && childName.endsWith(".ips", ignoreCase = true)) {
                                        val childBase = childName.substringBeforeLast('.')
                                        if (matchesRomBaseName(childBase, romBaseName)) {
                                            val childUri = DocumentsContract.buildDocumentUriUsingTree(rootUri, childDocId)
                                            val isValid =
                                                runCatching {
                                                    context.contentResolver.openInputStream(childUri)?.let {
                                                        hasValidIpsHeader(it)
                                                    } ?: false
                                                }.getOrDefault(false)

                                            patches.add(
                                                RomPatch(
                                                    id = "file:$childDocId",
                                                    name = childName,
                                                    source = PatchSource.EXTERNAL_FILE,
                                                    location = childUri.toString(),
                                                    sizeBytes = childSize,
                                                    isValid = isValid,
                                                    validationError =
                                                        if (!isValid) {
                                                            context.getString(com.swordfish.lemuroid.lib.R.string.game_patch_invalid_header)
                                                        } else {
                                                            null
                                                        },
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }.onFailure {
                Timber.e(it, "Failed to scan external patches for game ${game.id}")
            }
        }

        return patches.distinctBy { it.id }
    }

    private fun addZipPatch(
        context: Context,
        patches: MutableList<RomPatch>,
        entryName: String,
        entrySize: Long,
        patchBytes: ByteArray,
    ) {
        val isValid = IpsPatcher.isValidIps(patchBytes)
        val simpleName = File(entryName).name
        patches.add(
            RomPatch(
                id = "zip:$entryName",
                name = simpleName,
                source = PatchSource.IN_ZIP,
                location = entryName,
                sizeBytes = if (entrySize > 0) entrySize else patchBytes.size.toLong(),
                isValid = isValid,
                validationError =
                    if (!isValid) {
                        context.getString(com.swordfish.lemuroid.lib.R.string.game_patch_invalid_header)
                    } else {
                        null
                    },
            ),
        )
    }

    private fun matchesRomBaseName(
        childBase: String,
        romBaseName: String,
    ): Boolean {
        return childBase.equals(romBaseName, ignoreCase = true) ||
            (childBase.startsWith(romBaseName, ignoreCase = true) &&
                childBase.length > romBaseName.length &&
                !childBase[romBaseName.length].isLetterOrDigit())
    }

    private fun hasValidIpsHeader(stream: java.io.InputStream): Boolean {
        return stream.use { s ->
            val header = ByteArray(5)
            s.read(header) == 5 && header.contentEquals(byteArrayOf(0x50, 0x41, 0x54, 0x43, 0x48))
        }
    }

    fun loadPatchBytes(context: Context, game: Game, patch: RomPatch): ByteArray? {
        return runCatching {
            when (patch.source) {
                PatchSource.IN_ZIP -> {
                    val gameUri = Uri.parse(game.fileUri)
                    if (ExternalStorageHelper.getArchiveFormat(context, gameUri, game.fileName) == ArchiveFormat.SEVEN_ZIP) {
                        return@runCatching LibretroDroidSevenZipBackend.readEntryHeadForUri(
                            context = context,
                            uri = gameUri,
                            entryName = patch.location,
                            maxBytes = MAX_IN_ARCHIVE_PATCH_BYTES,
                        )
                    }
                    val localFile = ExternalStorageHelper.resolveUriToFile(gameUri)
                    if (localFile != null && localFile.isFile) {
                        ZipFile(localFile).use { zip ->
                            val entry = zip.getEntry(patch.location) ?: return@use null
                            return@use zip.getInputStream(entry).use { it.readBytes() }
                        }
                    } else {
                        context.openUriInputStream(gameUri)?.use { input ->
                            input.toBufferedZipInputStream().use { zip ->
                                var entry = zip.nextEntry
                                while (entry != null) {
                                    if (entry.name == patch.location) {
                                        return zip.readBytes()
                                    }
                                    entry = zip.nextEntry
                                }
                            }
                        }
                        null
                    }
                }
                PatchSource.EXTERNAL_FILE -> {
                    context.openUriInputStream(Uri.parse(patch.location))?.use {
                        it.readBytes()
                    }
                }
            }
        }.getOrNull()
    }
}
