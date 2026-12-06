package com.swordfish.lemuroid.lib.storage

import android.content.Context
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import java.io.File

class DirectoriesManager(private val appContext: Context) {
    enum class DataRootStatus {
        DEFAULT,
        CUSTOM_ACCESSIBLE,
        CUSTOM_MISSING_ALL_FILES_ACCESS,
        CUSTOM_UNAVAILABLE,
    }

    data class ManagedDataDirectories(
        val root: File?,
        val systemDir: File,
        val savesDir: File,
        val statesDir: File,
        val statePreviewsDir: File,
        val mediaDir: File,
        val customCoversDir: File,
        val overlaysDir: File,
    ) {
        val allDirs: List<File>
            get() = listOf(systemDir, savesDir, statesDir, statePreviewsDir, mediaDir, customCoversDir, overlaysDir)

        val entries: List<Pair<String, File>>
            get() =
                listOf(
                    DIR_SYSTEM to systemDir,
                    DIR_SAVES to savesDir,
                    DIR_STATES to statesDir,
                    DIR_STATE_PREVIEWS to statePreviewsDir,
                    DIR_MEDIA to mediaDir,
                    DIR_CUSTOM_COVERS to customCoversDir,
                    DIR_OVERLAYS to overlaysDir,
                )
    }

    private fun externalBaseDir(): File = appContext.getExternalFilesDir(null) ?: appContext.filesDir

    fun getConfiguredCustomDataFolderPath(): String? {
        val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
        val key = appContext.getString(R.string.pref_key_custom_data_folder)
        return prefs.getString(key, null)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun getCustomDataRootStatus(): DataRootStatus {
        val configuredPath = getConfiguredCustomDataFolderPath() ?: return DataRootStatus.DEFAULT
        val targetDir = File(configuredPath)
        if (!ExternalStorageHelper.hasAllFilesAccess(appContext) &&
            !ExternalStorageHelper.isAppOwnedDirectory(appContext, targetDir)
        ) {
            return DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS
        }
        return if (targetDir.exists() && targetDir.isDirectory && targetDir.canRead() && targetDir.canWrite()) {
            DataRootStatus.CUSTOM_ACCESSIBLE
        } else {
            DataRootStatus.CUSTOM_UNAVAILABLE
        }
    }

    fun getCustomDataRootDirectory(): File? {
        val configuredPath = getConfiguredCustomDataFolderPath() ?: return null
        return if (getCustomDataRootStatus() == DataRootStatus.CUSTOM_ACCESSIBLE) {
            File(configuredPath)
        } else {
            null
        }
    }

    fun getDataRootDirectory(): File = getCustomDataRootDirectory() ?: externalBaseDir()

    fun getDefaultManagedDirectories(): ManagedDataDirectories {
        val extBase = externalBaseDir()
        return ManagedDataDirectories(
            root = null,
            systemDir = File(appContext.filesDir, DIR_SYSTEM),
            savesDir = File(extBase, DIR_SAVES),
            statesDir = File(extBase, DIR_STATES),
            statePreviewsDir = File(extBase, DIR_STATE_PREVIEWS),
            mediaDir = File(extBase, DIR_MEDIA),
            customCoversDir = File(extBase, DIR_CUSTOM_COVERS),
            overlaysDir = File(extBase, DIR_OVERLAYS),
        )
    }

    fun resolveManagedDirectoriesForRoot(customRoot: File?): ManagedDataDirectories {
        if (customRoot == null) return getDefaultManagedDirectories()
        return ManagedDataDirectories(
            root = customRoot,
            systemDir = File(customRoot, DIR_SYSTEM),
            savesDir = File(customRoot, DIR_SAVES),
            statesDir = File(customRoot, DIR_STATES),
            statePreviewsDir = File(customRoot, DIR_STATE_PREVIEWS),
            mediaDir = File(customRoot, DIR_MEDIA),
            customCoversDir = File(customRoot, DIR_CUSTOM_COVERS),
            overlaysDir = File(customRoot, DIR_OVERLAYS),
        )
    }

    fun getActiveManagedDirectories(): ManagedDataDirectories =
        resolveManagedDirectoriesForRoot(getCustomDataRootDirectory())

    @Deprecated("Use the external states directory")
    fun getInternalStatesDirectory(): File =
        File(appContext.filesDir, DIR_STATES).apply {
            mkdirs()
        }

    fun getCoresDirectory(): File =
        File(appContext.filesDir, DIR_CORES).apply {
            mkdirs()
        }

    fun getSystemDirectory(): File = ensureManagedDir { it.systemDir }

    fun getStatesDirectory(): File = ensureManagedDir { it.statesDir }

    fun getStatesPreviewDirectory(): File = ensureManagedDir { it.statePreviewsDir }

    fun getSavesDirectory(): File = ensureManagedDir { it.savesDir }

    fun getMediaDirectory(): File = ensureManagedDir { it.mediaDir }

    fun getCustomCoversDirectory(): File = ensureManagedDir { it.customCoversDir }

    fun getOverlaysDirectory(): File = ensureManagedDir { it.overlaysDir }

    fun getInternalRomsDirectory(): File =
        File(externalBaseDir(), DIR_ROMS).apply {
            mkdirs()
        }

    private inline fun ensureManagedDir(selector: (ManagedDataDirectories) -> File): File {
        val managed = getActiveManagedDirectories()
        managed.root?.let { NomediaManager.ensureNomediaInDirectory(it) }
        return selector(managed).apply {
            NomediaManager.ensureNomediaInDirectory(this)
        }
    }

    companion object {
        const val DIR_CORES = "cores"
        const val DIR_SYSTEM = "system"
        const val DIR_STATES = "states"
        const val DIR_STATE_PREVIEWS = "state-previews"
        const val DIR_SAVES = "saves"
        const val DIR_MEDIA = "media"
        const val DIR_CUSTOM_COVERS = "custom-covers"
        const val DIR_OVERLAYS = "overlays"
        const val DIR_ROMS = "roms"
    }
}
