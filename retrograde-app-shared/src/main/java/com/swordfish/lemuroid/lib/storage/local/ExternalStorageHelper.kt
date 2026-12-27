package com.swordfish.lemuroid.lib.storage.local

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.detectArchiveFormat
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import java.io.File

object ExternalStorageHelper {
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    private const val PREF_LAST_ALL_FILES_ACCESS_GRANTED = "pref_key_last_all_files_access_granted"

    fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val readGranted =
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                ) == PackageManager.PERMISSION_GRANTED
            val writeGranted =
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) == PackageManager.PERMISSION_GRANTED
            readGranted && writeGranted
        }
    }

    fun hasReadExternalStorage(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun createManageAllFilesIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun createManageAllFilesFallbackIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
    }

    fun getConfiguredExternalFolders(context: Context): List<String> {
        val prefString = context.getString(R.string.pref_key_external_folders)
        val legacyKey = context.getString(R.string.pref_key_legacy_external_folder)
        val preferenceManager = SharedPreferencesHelper.getLegacySharedPreferences(context)
        val storedFolders = preferenceManager.getStringSet(prefString, emptySet()) ?: emptySet()
        val mergedFolders = storedFolders.toMutableSet()
        var changed = false

        if (mergedFolders.isEmpty()) {
            val singleKey = context.getString(R.string.pref_key_extenral_folder)
            val oldFolder = preferenceManager.getString(singleKey, null)
            if (!oldFolder.isNullOrBlank()) {
                mergedFolders.add(oldFolder)
                changed = true
            }
        }

        val legacyFolder = preferenceManager.getString(legacyKey, null)
        if (!legacyFolder.isNullOrBlank()) {
            val normalized =
                if (legacyFolder.startsWith("file://", ignoreCase = true) ||
                    legacyFolder.startsWith("content://", ignoreCase = true)
                ) {
                    legacyFolder
                } else {
                    Uri.fromFile(File(legacyFolder)).toString()
                }
            mergedFolders.add(normalized)
            changed = true
        }

        if (changed) {
            preferenceManager.edit()
                .putStringSet(prefString, mergedFolders)
                .remove(legacyKey)
                .apply()
        }

        return mergedFolders.toList()
    }

    fun resolveUriToFile(uri: Uri?): File? {
        if (uri == null) return null
        val path =
            when {
                uri.scheme.equals("file", ignoreCase = true) -> uri.path
                uri.scheme == null -> uri.path ?: uri.toString().takeIf { it.startsWith("/") }
                else -> null
            } ?: return null
        return File(path).takeIf { it.exists() }
    }

    fun resolveTreeUriRawDirectory(
        context: Context,
        folderUriString: String,
    ): File? {
        if (folderUriString.isBlank()) return null

        return if (folderUriString.startsWith("/")) {
            File(folderUriString)
        } else {
            val parsed = runCatching { Uri.parse(folderUriString) }.getOrNull() ?: return null
            when {
                parsed.scheme.equals("file", ignoreCase = true) ->
                    parsed.path?.let { File(it) }
                parsed.scheme == "content" && parsed.authority == EXTERNAL_STORAGE_AUTHORITY ->
                    resolveExternalStorageDocumentTree(context, parsed)
                else -> null
            }
        }
    }

    fun resolveTreeUriToDirectory(
        context: Context,
        folderUriString: String,
    ): File? {
        val directFile = resolveTreeUriRawDirectory(context, folderUriString) ?: return null

        val isDirectFileEntry =
            folderUriString.startsWith("/") || folderUriString.startsWith("file://", ignoreCase = true)
        val hasDirectReadAccess =
            hasAllFilesAccess(context) ||
                isAppOwnedDirectory(context, directFile) ||
                (isDirectFileEntry && Build.VERSION.SDK_INT < Build.VERSION_CODES.R && hasReadExternalStorage(context))

        if (!hasDirectReadAccess) {
            return null
        }

        return directFile.takeIf {
            it.exists() && it.isDirectory && it.canRead() && it.listFiles() != null
        }
    }

    fun getArchiveFormat(
        context: Context,
        fileUri: Uri,
        gameFileName: String,
    ): ArchiveFormat? {
        detectArchiveFormat(fileName = gameFileName)?.let { return it }
        detectArchiveFormat(fileName = fileUri.toString())?.let { return it }
        if (fileUri.scheme == "content") {
            runCatching {
                DocumentFile.fromSingleUri(context, fileUri)?.let { doc ->
                    detectArchiveFormat(fileName = doc.name, mimeType = doc.type)
                }
            }.getOrNull()?.let { return it }
        } else {
            resolveUriToFile(fileUri)?.let { file ->
                detectArchiveFormat(fileName = file.name)?.let { return it }
            }
        }
        val header =
            runCatching {
                context.openUriInputStream(fileUri)?.use { stream ->
                    val buf = ByteArray(6)
                    val len = stream.read(buf)
                    if (len > 0) buf to len else null
                }
            }.getOrNull()
        return header?.let { (bytes, len) ->
            detectArchiveFormat(fileName = null, headerBytes = bytes, headerLength = len)
        }
    }

    fun isZippedGameSource(
        context: Context,
        fileUri: Uri,
        gameFileName: String,
    ): Boolean {
        return getArchiveFormat(context, fileUri, gameFileName) != null
    }

    fun consumePermissionTransitionRequiringRescan(context: Context): Boolean {
        val current = hasAllFilesAccess(context)
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        synchronized(this) {
            val previous =
                if (prefs.contains(PREF_LAST_ALL_FILES_ACCESS_GRANTED)) {
                    prefs.getBoolean(PREF_LAST_ALL_FILES_ACCESS_GRANTED, current)
                } else {
                    prefs.edit().putBoolean(PREF_LAST_ALL_FILES_ACCESS_GRANTED, current).apply()
                    return false
                }
            if (previous == current) {
                return false
            }
            prefs.edit().putBoolean(PREF_LAST_ALL_FILES_ACCESS_GRANTED, current).apply()
            return getConfiguredExternalFolders(context).isNotEmpty()
        }
    }

    private fun resolveExternalStorageDocumentTree(
        context: Context,
        treeUri: Uri,
    ): File? {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val colonIndex = docId.indexOf(':')
        val rootId = if (colonIndex >= 0) docId.substring(0, colonIndex) else docId
        val subPath = if (colonIndex >= 0) docId.substring(colonIndex + 1).trimStart('/', '\\') else ""

        val baseDir =
            when {
                rootId.equals("primary", ignoreCase = true) ->
                    Environment.getExternalStorageDirectory()
                rootId.equals("home", ignoreCase = true) ->
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
                else -> resolveRemovableVolumeRoot(context, rootId)
            } ?: return null

        return if (subPath.isEmpty()) baseDir else File(baseDir, subPath)
    }

    private fun resolveRemovableVolumeRoot(
        context: Context,
        volumeId: String,
    ): File? {
        val marker = "/$volumeId/"
        context.getExternalFilesDirs(null).filterNotNull().forEach { appDir ->
            val path = appDir.absolutePath
            val idx = path.indexOf(marker, ignoreCase = true)
            if (idx >= 0) {
                val root = File(path.substring(0, idx + volumeId.length + 1))
                if (root.exists() && root.isDirectory) {
                    return root
                }
            }
        }
        return File("/storage/$volumeId").takeIf { it.exists() && it.isDirectory }
    }

    fun isAppOwnedDirectory(
        context: Context,
        dir: File,
    ): Boolean {
        val canonicalDir = runCatching { dir.canonicalPath }.getOrNull() ?: return false
        val appRoots =
            listOfNotNull(
                context.filesDir,
                context.cacheDir,
                context.getExternalFilesDir(null),
            ).mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
        return appRoots.any { root ->
            canonicalDir == root || canonicalDir.startsWith("$root${File.separator}")
        }
    }
}
