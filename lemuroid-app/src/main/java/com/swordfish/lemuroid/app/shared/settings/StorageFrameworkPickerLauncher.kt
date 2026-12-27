package com.swordfish.lemuroid.app.shared.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.tv.folderpicker.TVFolderPickerLauncher
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.app.utils.android.displayErrorDialog
import com.swordfish.lemuroid.lib.android.RetrogradeActivity
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import javax.inject.Inject

class StorageFrameworkPickerLauncher : RetrogradeActivity() {
    @Inject
    lateinit var directoriesManager: DirectoriesManager

    private var isShowingUnsupportedDialog = false
    private var pickerLaunchedAtElapsedMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState != null) {
            if (savedInstanceState.getBoolean(STATE_SHOWING_UNSUPPORTED_DIALOG, false)) {
                showStorageAccessFrameworkNotSupportedDialog()
            }
            return
        }

        val intent = TVHelper.createOpenDocumentTreeIntent()

        val resolved = intent.resolveActivityInfo(packageManager, 0)
        if (resolved != null && (!resolved.exported || TVHelper.isStubDocumentsUiPackage(resolved.packageName))) {
            handleSafPickerUnavailable()
            return
        }

        try {
            pickerLaunchedAtElapsedMs = SystemClock.elapsedRealtime()
            startActivityForResult(intent, REQUEST_CODE_PICK_FOLDER)
        } catch (e: Exception) {
            handleSafPickerUnavailable()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_SHOWING_UNSUPPORTED_DIALOG, isShowingUnsupportedDialog)
        super.onSaveInstanceState(outState)
    }

    private fun handleSafPickerUnavailable() {
        if (TVHelper.isTV(this) &&
            (!TVHelper.isSAFSupported(this) || ExternalStorageHelper.hasAllFilesAccess(this))
        ) {
            TVFolderPickerLauncher.pickFolder(this)
            finish()
            return
        }
        showStorageAccessFrameworkNotSupportedDialog()
    }

    private fun showStorageAccessFrameworkNotSupportedDialog() {
        if (isShowingUnsupportedDialog || isFinishing || isDestroyed) return
        isShowingUnsupportedDialog = true
        val message = getString(R.string.dialog_saf_not_found, directoriesManager.getInternalRomsDirectory())
        val actionLabel = getString(R.string.ok)
        displayErrorDialog(message, actionLabel) {
            isShowingUnsupportedDialog = false
            finish()
        }
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        resultData: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, resultData)

        if (requestCode == REQUEST_CODE_PICK_FOLDER && resultCode == Activity.RESULT_OK) {
            val newValue = resultData?.data

            if (newValue != null) {
                takePersistableUriPermission(newValue)
                addFolder(this, newValue.toString())
            } else {
                startLibraryIndexWork()
            }

            finish()
            return
        }

        if (isShowingUnsupportedDialog) {
            return
        }

        val elapsedSinceLaunchMs = SystemClock.elapsedRealtime() - pickerLaunchedAtElapsedMs
        if (requestCode == REQUEST_CODE_PICK_FOLDER &&
            resultCode == Activity.RESULT_CANCELED &&
            resultData == null &&
            pickerLaunchedAtElapsedMs > 0L &&
            elapsedSinceLaunchMs < IMMEDIATE_CANCEL_THRESHOLD_MS
        ) {
            handleSafPickerUnavailable()
            return
        }

        finish()
    }

    private fun takePersistableUriPermission(uri: Uri) {
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.onFailure {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun startLibraryIndexWork() {
        LibraryIndexScheduler.scheduleLibrarySync(applicationContext)
    }

    companion object {
        private const val REQUEST_CODE_PICK_FOLDER = 1
        private const val STATE_SHOWING_UNSUPPORTED_DIALOG = "state_showing_unsupported_dialog"
        private const val IMMEDIATE_CANCEL_THRESHOLD_MS = 200L

        fun pickFolder(context: Context) {
            context.startActivity(Intent(context, StorageFrameworkPickerLauncher::class.java))
        }

        fun addFolder(context: Context, folderUri: String) {
            val sharedPreferences = SharedPreferencesHelper.getLegacySharedPreferences(context)
            val foldersKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_external_folders)
            val singleKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_extenral_folder)
            val legacyKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_legacy_external_folder)

            val updatedFolders =
                ExternalStorageHelper.getConfiguredExternalFolders(context)
                    .toMutableSet()
                    .apply { add(folderUri) }

            sharedPreferences.edit()
                .putStringSet(foldersKey, updatedFolders)
                .putString(singleKey, folderUri)
                .remove(legacyKey)
                .apply()

            LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
        }

        fun removeFolder(context: Context, folderUri: String) {
            val sharedPreferences = SharedPreferencesHelper.getLegacySharedPreferences(context)
            val foldersKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_external_folders)
            val singleKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_extenral_folder)
            val legacyKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_legacy_external_folder)

            val updatedFolders =
                ExternalStorageHelper.getConfiguredExternalFolders(context)
                    .toMutableSet()
                    .apply { remove(folderUri) }

            val newSingle = updatedFolders.firstOrNull() ?: ""
            sharedPreferences.edit()
                .putStringSet(foldersKey, updatedFolders)
                .putString(singleKey, newSingle)
                .remove(legacyKey)
                .apply()

            runCatching {
                val uri = Uri.parse(folderUri)
                if (uri.scheme.equals("content", ignoreCase = true)) {
                    context.contentResolver.releasePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
            }

            LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
        }

        fun getFolders(context: Context): Set<String> {
            return ExternalStorageHelper.getConfiguredExternalFolders(context).toSet()
        }
    }
}
