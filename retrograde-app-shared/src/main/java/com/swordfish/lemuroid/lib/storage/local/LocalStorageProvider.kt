/*
 * LocalGameLibraryProvider.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.leanback.preference.LeanbackPreferenceFragment
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.isArchive
import com.swordfish.lemuroid.common.kotlin.isSevenZipped
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.patch.PatchManager
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.StorageProvider
import com.swordfish.lemuroid.lib.storage.scanner.VitaScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import timber.log.Timber
import java.io.File
import java.io.InputStream

private val NON_GAME_EXTENSIONS = setOf(
    "ips", "ups", "bps", "xdelta", "cht", "pnach", "sav", "srm", "state",
    "txt", "nfo", "xml", "diz", "jpg", "jpeg", "png", "bmp", "gif", "webp", "pdf", "html", "htm",
    "mp4", "mkv", "avi", "mov", "webm", "apk", "rar", "tar", "gz", "bz2", "xz",
    "doc", "docx", "rtf", "log", "md5", "sha1", "sfv", "url", "ini", "cfg", "json",
)

class LocalStorageProvider(
    private val context: Context,
    private val directoriesManager: DirectoriesManager,
) : StorageProvider {
    override val id: String = "local"

    override val name: String = context.getString(R.string.local_storage)

    override val uriSchemes = listOf("file")

    override val prefsFragmentClass: Class<LeanbackPreferenceFragment>? = null

    override val enabledByDefault = true

    override fun listBaseStorageFiles(): Flow<List<BaseStorageFile>> {
        val seenPaths = mutableSetOf<String>()
        val flows = getRootDirectories().map { walkDirectory(it, seenPaths) }
        return flow {
            for (rootFlow in flows) {
                rootFlow.collect { files ->
                    if (files.isNotEmpty()) {
                        emit(files)
                    }
                }
            }
        }
    }

    override fun getStorageFile(baseStorageFile: BaseStorageFile): StorageFile? {
        return DocumentFileParser.parseDocumentFile(context, baseStorageFile)
    }

    private fun getRootDirectories(): List<File> {
        val resolvedExternalDirs =
            ExternalStorageHelper.getConfiguredExternalFolders(context)
                .mapNotNull {
                    ExternalStorageHelper.resolveTreeUriToDirectory(context, it).also { resolved ->
                        if (resolved == null) {
                            Timber.w("Failed resolving configured external ROM folder: %s", it)
                        }
                    }
                }

        val rawRoots =
            if (resolvedExternalDirs.isNotEmpty()) {
                resolvedExternalDirs
            } else {
                listOf(getExternalFolder() ?: directoriesManager.getInternalRomsDirectory())
            }

        return deduplicateDirectories(rawRoots).also {
            Timber.i("LocalStorageProvider resolved %d readable ROM root(s)", it.size)
        }
    }

    private fun deduplicateDirectories(directories: List<File>): List<File> {
        val canonicalRoots =
            directories
                .mapNotNull { dir ->
                    runCatching { dir.canonicalFile }.getOrNull()
                        ?.takeIf { it.exists() && it.isDirectory && it.canRead() }
                }
                .distinctBy { it.path }
                .sortedBy { it.path.length }

        val accepted = mutableListOf<File>()
        for (candidate in canonicalRoots) {
            val isSubdirOfAccepted =
                accepted.any { parent ->
                    candidate.path == parent.path ||
                        candidate.path.startsWith("${parent.path}${File.separator}")
                }
            if (!isSubdirOfAccepted) {
                accepted.add(candidate)
            }
        }
        return accepted
    }

    private fun getExternalFolder(): File? {
        val prefString = context.getString(R.string.pref_key_legacy_external_folder)
        val preferenceManager = SharedPreferencesHelper.getLegacySharedPreferences(context)
        return preferenceManager.getString(prefString, null)?.let { File(it) }
    }

    private fun walkDirectory(
        rootDirectory: File,
        seenPaths: MutableSet<String>,
    ): Flow<List<BaseStorageFile>> =
        flow {
            val excludedDataRoot =
                directoriesManager.getCustomDataRootDirectory()
                    ?.let { runCatching { it.canonicalPath }.getOrNull() ?: it.absolutePath }
            val directories = mutableListOf(rootDirectory)

            while (directories.isNotEmpty()) {
                val directory = directories.removeAt(0)
                val directoryCanonical =
                    runCatching { directory.canonicalPath }.getOrNull() ?: directory.absolutePath
                if (excludedDataRoot != null &&
                    (directoryCanonical == excludedDataRoot || directoryCanonical.startsWith("$excludedDataRoot${File.separator}"))
                ) {
                    continue
                }
                val groups =
                    directory.listFiles()
                        ?.filterNot { it.name.startsWith(".") }
                        ?.groupBy { it.isDirectory } ?: mapOf()

                val isVitaContentFolder =
                    directory != rootDirectory &&
                        (groups[true] ?: listOf())
                            .firstOrNull { it.name.equals("sce_sys", ignoreCase = true) }
                            ?.listFiles()
                            ?.any { it.isFile && it.name.equals("param.sfo", ignoreCase = true) } == true
                val newDirectories =
                    (groups[true] ?: listOf())
                        .filterNot { isVitaContentFolder }
                        .filterNot { subdir ->
                            val subdirCanonical =
                                runCatching { subdir.canonicalPath }.getOrNull() ?: subdir.absolutePath
                            excludedDataRoot != null &&
                                (subdirCanonical == excludedDataRoot || subdirCanonical.startsWith("$excludedDataRoot${File.separator}"))
                        }
                val newFiles =
                    (groups[false] ?: listOf())
                        .filter { !isVitaContentFolder || VitaScanner.isEboot(it.name) }
                        .filterNot { it.extension.lowercase() in NON_GAME_EXTENSIONS }
                        .filter { file ->
                            val canonical = runCatching { file.canonicalPath }.getOrNull() ?: file.absolutePath
                            seenPaths.add(canonical)
                        }

                directories.addAll(newDirectories)
                if (newFiles.isNotEmpty()) {
                    emit(newFiles.map { BaseStorageFile(it.name, it.length(), it.toUri(), it.path) })
                }
            }
        }

    // There is no need to handle anything. Data file have to be in the same directory for detection we expect them
    // to still be there.
    private fun getDataFile(dataFile: DataFile): File {
        val dataFilePath = Uri.parse(dataFile.fileUri).path!!
        return File(dataFilePath)
    }

    private fun getGameRom(game: Game): File {
        val gamePath = Uri.parse(game.fileUri).path!!
        val originalFile = File(gamePath)
        if (!originalFile.isArchive() || originalFile.name == game.fileName) {
            return originalFile
        }

        val archiveFormat =
            if (originalFile.isSevenZipped()) ArchiveFormat.SEVEN_ZIP else ArchiveFormat.ZIP

        return GameCacheUtils.getOrExtractArchivedGameFiles(
            folderName = LOCAL_STORAGE_CACHE_SUBFOLDER,
            context = context,
            game = game,
            archiveFormat = archiveFormat,
            archiveSourceFile = originalFile,
        ) {
            originalFile.inputStream().toBufferedZipInputStream()
        }
    }

    override fun getGameRomFiles(
        game: Game,
        dataFiles: List<DataFile>,
        allowVirtualFiles: Boolean,
    ): RomFiles {
        val originalUri = Uri.parse(game.fileUri)
        val originalFile = ExternalStorageHelper.resolveUriToFile(originalUri)
        val isZipped = originalFile != null && originalFile.isArchive() && originalFile.name != game.fileName

        val enabledPatchIds = PatchManager.getEnabledPatchIds(context, game.id)
        if (enabledPatchIds.isNotEmpty()) {
            val availablePatches = PatchManager.discoverPatches(context, game)
            val activePatches = availablePatches.filter { it.isValid && it.id in enabledPatchIds }
            if (activePatches.isNotEmpty()) {
                return GameCacheUtils.getGameRomFilesPatched(
                    cacheSubfolder = LOCAL_STORAGE_CACHE_SUBFOLDER,
                    context = context,
                    game = game,
                    fileUri = originalUri,
                    isZipped = isZipped,
                    dataFiles = dataFiles,
                    activePatches = activePatches,
                    dataFileResolver = ::getDataFile,
                ) {
                    RomFiles.Standard(listOf(getGameRom(game)) + dataFiles.map { getDataFile(it) })
                }
            }
        }

        return RomFiles.Standard(listOf(getGameRom(game)) + dataFiles.map { getDataFile(it) })
    }

    override fun getInputStream(uri: Uri): InputStream? {
        return ExternalStorageHelper.resolveUriToFile(uri)?.takeIf { it.isFile }?.inputStream()
    }

    companion object {
        const val LOCAL_STORAGE_CACHE_SUBFOLDER = "local-storage-games"
    }
}
