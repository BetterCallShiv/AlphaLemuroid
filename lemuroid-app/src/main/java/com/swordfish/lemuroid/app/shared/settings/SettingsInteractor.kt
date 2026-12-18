package com.swordfish.lemuroid.app.shared.settings

import android.content.Context
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.storage.cache.CacheCleanerWork
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager

class SettingsInteractor(
    private val context: Context,
    private val directoriesManager: DirectoriesManager,
) {
    fun changeLocalStorageFolder() {
        StorageFrameworkPickerLauncher.pickFolder(context)
    }

    fun resetAllSettings() {
        val harmonyPrefs = SharedPreferencesHelper.getSharedPreferences(context)
        val dataFolderKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_custom_data_folder)
        val preservedDataFolder = harmonyPrefs.getString(dataFolderKey, null)

        SharedPreferencesHelper.getLegacySharedPreferences(context).edit().clear().apply()
        harmonyPrefs.edit().apply {
            clear()
            if (!preservedDataFolder.isNullOrBlank()) {
                putString(dataFolderKey, preservedDataFolder)
            }
        }.commit()

        AppLoggingManager.setLoggingEnabled(context, false)
        AppLoggingManager.setVerboseNativeEnabled(context, false)

        LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
        CacheCleanerWork.enqueueCleanCacheAll(context.applicationContext)
        deleteDownloadedCores()
    }

    private fun deleteDownloadedCores() {
        directoriesManager.getCoresDirectory()
            .listFiles()
            ?.forEach { runCatching { it.deleteRecursively() } }
    }
}
