package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.leanback.preference.LeanbackPreferenceFragment
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.isArchive
import com.swordfish.lemuroid.common.kotlin.isSevenZipped
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.common.kotlin.writeToFile
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.patch.PatchManager
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.StorageProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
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

class StorageAccessFrameworkProvider(private val context: Context) : StorageProvider {
    override val id: String = "access_framework"

    override val name: String = context.getString(R.string.local_storage)

    override val uriSchemes = listOf("content")

    override val prefsFragmentClass: Class<LeanbackPreferenceFragment>? = null

    override val enabledByDefault = true

    override fun listBaseStorageFiles(): Flow<List<BaseStorageFile>> {
        val folders = getExternalFolders()
        if (folders.isEmpty()) return emptyFlow()

        return flow {
            val seenDocIds = mutableSetOf<String>()
            for (folder in folders) {
                runCatching {
                    val rootUri = Uri.parse(folder)
                    traverseDirectoryEntries(rootUri).collect { files ->
                        val deduped = files.filter { file ->
                            val docId = runCatching { DocumentsContract.getDocumentId(file.uri) }.getOrNull()
                                ?: file.uri.toString()
                            seenDocIds.add(docId)
                        }
                        if (deduped.isNotEmpty()) {
                            emit(deduped)
                        }
                    }
                }.onFailure {
                    Timber.e(it, "Error while scanning folder: $folder")
                }
            }
        }
    }

    override fun getStorageFile(baseStorageFile: BaseStorageFile): StorageFile? {
        return DocumentFileParser.parseDocumentFile(context, baseStorageFile)
    }

    private fun getExternalFolders(): List<String> {
        return ExternalStorageHelper.getConfiguredExternalFolders(context)
            .filter { it.startsWith("content://", ignoreCase = true) }
            .filter { ExternalStorageHelper.resolveTreeUriToDirectory(context, it) == null }
    }

    private fun traverseDirectoryEntries(rootUri: Uri): Flow<List<BaseStorageFile>> =
        flow {
            val directoryDocumentIds = mutableListOf<String>()
            runCatching {
                DocumentsContract.getTreeDocumentId(rootUri)?.let { directoryDocumentIds.add(it) }
            }.onFailure {
                Timber.e(it, "Cannot get tree document id for: $rootUri")
            }

            while (directoryDocumentIds.isNotEmpty()) {
                val currentDirectoryDocumentId = directoryDocumentIds.removeAt(0)

                val result =
                    runCatching {
                        listBaseStorageFiles(rootUri, currentDirectoryDocumentId)
                    }
                if (result.isFailure) {
                    Timber.e(result.exceptionOrNull(), "Error while listing files")
                }

                val (files, directories) =
                    result.getOrDefault(
                        listOf<BaseStorageFile>() to listOf<String>(),
                    )

                emit(files)
                directoryDocumentIds.addAll(directories)
            }
        }

    private fun listBaseStorageFiles(
        treeUri: Uri,
        rootDocumentId: String,
    ): Pair<List<BaseStorageFile>, List<String>> {
        val resultFiles = mutableListOf<BaseStorageFile>()
        val resultDirectories = mutableListOf<String>()

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocumentId)

        Timber.d("Querying files in directory: $childrenUri")

        val projection =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use {
            while (it.moveToNext()) {
                val documentId = it.getString(0)
                val documentName = it.getString(1)
                val documentSize = it.getLong(2)
                val mimeType = it.getString(3)

                if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                    resultDirectories.add(documentId)
                } else {
                    val ext = documentName.substringAfterLast('.', "").lowercase()
                    if (ext in NON_GAME_EXTENSIONS) {
                        continue
                    }
                    val documentUri =
                        DocumentsContract.buildDocumentUriUsingTree(
                            treeUri,
                            documentId,
                        )
                    resultFiles.add(
                        BaseStorageFile(
                            name = documentName,
                            size = documentSize,
                            uri = documentUri,
                            path = documentUri.path,
                        ),
                    )
                }
            }
        }

        return resultFiles to resultDirectories
    }

    override fun getGameRomFiles(
        game: Game,
        dataFiles: List<DataFile>,
        allowVirtualFiles: Boolean,
    ): RomFiles {
        val originalDocumentUri = Uri.parse(game.fileUri)
        val originalDocument = DocumentFile.fromSingleUri(context, originalDocumentUri)!!

        val archiveFormat =
            ExternalStorageHelper.getArchiveFormat(
                context = context,
                fileUri = originalDocumentUri,
                gameFileName = originalDocument.name ?: "",
            )
        val isArchive = archiveFormat != null && originalDocument.name != game.fileName

        val enabledPatchIds = PatchManager.getEnabledPatchIds(context, game.id)
        if (enabledPatchIds.isNotEmpty()) {
            val availablePatches = PatchManager.discoverPatches(context, game)
            val activePatches = availablePatches.filter { it.isValid && it.id in enabledPatchIds }
            if (activePatches.isNotEmpty()) {
                return GameCacheUtils.getGameRomFilesPatched(
                    cacheSubfolder = SAF_CACHE_SUBFOLDER,
                    context = context,
                    game = game,
                    fileUri = originalDocumentUri,
                    isZipped = isArchive,
                    dataFiles = dataFiles,
                    activePatches = activePatches,
                    dataFileResolver = { getDataFileStandard(game, it) },
                ) {
                    getGameRomFilesStandard(game, dataFiles, originalDocument)
                }
            }
        }

        return when {
            isArchive && dataFiles.isEmpty() -> getGameRomFilesZipped(game, originalDocument, archiveFormat!!)
            allowVirtualFiles -> getGameRomFilesVirtual(game, dataFiles)
            else -> getGameRomFilesStandard(game, dataFiles, originalDocument)
        }
    }

    private fun getGameRomFilesStandard(
        game: Game,
        dataFiles: List<DataFile>,
        originalDocument: DocumentFile,
    ): RomFiles {
        val gameEntry = getGameRomStandard(game, originalDocument)
        val dataEntries = dataFiles.map { getDataFileStandard(game, it) }
        return RomFiles.Standard(listOf(gameEntry) + dataEntries)
    }

    private fun getGameRomFilesZipped(
        game: Game,
        originalDocument: DocumentFile,
        archiveFormat: ArchiveFormat,
    ): RomFiles {
        val cacheFile =
            GameCacheUtils.getOrExtractArchivedGameFiles(
                folderName = SAF_CACHE_SUBFOLDER,
                context = context,
                game = game,
                archiveFormat = archiveFormat,
                archiveUri = originalDocument.uri,
            ) {
                context.contentResolver.openInputStream(originalDocument.uri)!!
                    .toBufferedZipInputStream()
            }
        return RomFiles.Standard(listOf(cacheFile))
    }

    private fun getGameRomFilesVirtual(
        game: Game,
        dataFiles: List<DataFile>,
    ): RomFiles {
        val gameEntry = getGameRomVirtual(game)
        val dataEntries = dataFiles.map { getDataFileVirtual(it) }
        return RomFiles.Virtual(listOf(gameEntry) + dataEntries)
    }

    private fun getDataFileVirtual(dataFile: DataFile): RomFiles.Virtual.Entry {
        return RomFiles.Virtual.Entry(
            "$VIRTUAL_FILE_PATH/${dataFile.fileName}",
            context.contentResolver.openFileDescriptor(Uri.parse(dataFile.fileUri), "r")!!,
        )
    }

    private fun getDataFileStandard(
        game: Game,
        dataFile: DataFile,
    ): File {
        val cacheFile =
            GameCacheUtils.getDataFileForGame(
                SAF_CACHE_SUBFOLDER,
                context,
                game,
                dataFile,
            )

        if (cacheFile.exists()) {
            return cacheFile
        }

        val stream = context.contentResolver.openInputStream(Uri.parse(dataFile.fileUri))!!
        stream.writeToFile(cacheFile)
        return cacheFile
    }

    private fun getGameRomVirtual(game: Game): RomFiles.Virtual.Entry {
        return RomFiles.Virtual.Entry(
            "$VIRTUAL_FILE_PATH/${game.fileName}",
            context.contentResolver.openFileDescriptor(Uri.parse(game.fileUri), "r")!!,
        )
    }

    private fun getGameRomStandard(
        game: Game,
        originalDocument: DocumentFile,
    ): File {
        val cacheFile = GameCacheUtils.getCacheFileForGame(SAF_CACHE_SUBFOLDER, context, game)

        if (cacheFile.exists()) {
            return cacheFile
        }

        val stream = context.contentResolver.openInputStream(originalDocument.uri)!!
        stream.writeToFile(cacheFile)
        return cacheFile
    }

    override fun getInputStream(uri: Uri): InputStream? {
        return context.contentResolver.openInputStream(uri)
    }

    companion object {
        const val SAF_CACHE_SUBFOLDER = "storage-framework-games"
        const val VIRTUAL_FILE_PATH = "/virtual/file/path"
    }
}
