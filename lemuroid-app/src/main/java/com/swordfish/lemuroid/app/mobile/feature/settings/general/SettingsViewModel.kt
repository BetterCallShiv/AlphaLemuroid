package com.swordfish.lemuroid.app.mobile.feature.settings.general

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.text.format.Formatter
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.app.shared.settings.StorageFrameworkPickerLauncher
import com.swordfish.lemuroid.lib.backup.BackupManager
import com.swordfish.lemuroid.lib.library.LemuroidLibrary
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DataFolderMigrationManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val context: Context,
    private val settingsInteractor: SettingsInteractor,
    saveSyncManager: SaveSyncManager,
    private val directoriesManager: DirectoriesManager,
    private val dataFolderMigrationManager: DataFolderMigrationManager,
    private val lemuroidLibrary: LemuroidLibrary,
) : ViewModel() {
    class Factory(
        private val context: Context,
        private val settingsInteractor: SettingsInteractor,
        private val saveSyncManager: SaveSyncManager,
        private val directoriesManager: DirectoriesManager,
        private val dataFolderMigrationManager: DataFolderMigrationManager,
        private val lemuroidLibrary: LemuroidLibrary,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                context,
                settingsInteractor,
                saveSyncManager,
                directoriesManager,
                dataFolderMigrationManager,
                lemuroidLibrary,
            ) as T
        }
    }

    data class State(
        val currentDirectories: Set<String> = emptySet(),
        val isSaveSyncSupported: Boolean = false,
        val hasAllFilesAccess: Boolean = false,
        val customDataFolderPath: String? = null,
        val dataRootStatus: DirectoriesManager.DataRootStatus = DirectoriesManager.DataRootStatus.DEFAULT,
    )

    data class DataFolderUiState(
        val showAllFilesRequiredDialog: Boolean = false,
        val pendingPlan: DataFolderMigrationManager.MigrationPlan? = null,
        val pendingUnreachableSwitch: DataFolderMigrationManager.PreflightResult.UnreachableCustomSource? = null,
        val isMigrating: Boolean = false,
        val migrationProgress: DataFolderMigrationManager.MigrationProgress? = null,
        val errorMessage: String? = null,
        val successMessage: String? = null,
    )

    val indexingInProgress = PendingOperationsMonitor(context).anyLibraryOperationInProgress()

    val anyBackgroundOperationInProgress = PendingOperationsMonitor(context).anyOperationInProgress()

    val directoryScanInProgress = PendingOperationsMonitor(context).isDirectoryScanInProgress()

    private val hasAllFilesAccessState =
        MutableStateFlow(ExternalStorageHelper.hasAllFilesAccess(context))

    private val dataFolderRefreshTick = MutableStateFlow(0)

    private val _dataFolderUiState = MutableStateFlow(DataFolderUiState())
    val dataFolderUiState: StateFlow<DataFolderUiState> = _dataFolderUiState.asStateFlow()

    private fun observeFolders(): Flow<Set<String>> =
        callbackFlow {
            val prefs = SharedPreferencesHelper.getLegacySharedPreferences(context)
            val foldersKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_external_folders)
            val singleKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_extenral_folder)

            fun currentFolders(): Set<String> {
                val folders = prefs.getStringSet(foldersKey, emptySet()) ?: emptySet()
                if (folders.isEmpty()) {
                    val old = prefs.getString(singleKey, null)
                    return if (!old.isNullOrBlank()) setOf(old) else emptySet()
                }
                return folders
            }

            trySend(currentFolders())

            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == foldersKey || key == singleKey) {
                    trySend(currentFolders())
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }

    private fun observeCustomDataFolderPath(): Flow<String?> =
        callbackFlow {
            val prefs = SharedPreferencesHelper.getSharedPreferences(context)
            val dataKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_custom_data_folder)

            fun readPath(): String? = prefs.getString(dataKey, null)?.trim()?.takeIf { it.isNotEmpty() }

            trySend(readPath())

            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == dataKey) {
                    trySend(readPath())
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }

    val uiState =
        combine(
            observeFolders()
                .flowOn(Dispatchers.IO)
                .stateIn(viewModelScope, SharingStarted.Lazily, emptySet()),
            hasAllFilesAccessState,
            observeCustomDataFolderPath()
                .flowOn(Dispatchers.IO)
                .stateIn(viewModelScope, SharingStarted.Lazily, directoriesManager.getConfiguredCustomDataFolderPath()),
            dataFolderRefreshTick,
        ) { directories, hasAllFilesAccess, customDataPath, _ ->
            State(
                currentDirectories = directories,
                isSaveSyncSupported = saveSyncManager.isSupported(),
                hasAllFilesAccess = hasAllFilesAccess,
                customDataFolderPath = customDataPath,
                dataRootStatus = directoriesManager.getCustomDataRootStatus(),
            )
        }

    fun updatePermissions() {
        hasAllFilesAccessState.value = ExternalStorageHelper.hasAllFilesAccess(context)
        dataFolderRefreshTick.value += 1
        if (ExternalStorageHelper.consumePermissionTransitionRequiringRescan(context)) {
            LibraryIndexScheduler.scheduleLibrarySync(context.applicationContext)
        }
    }

    fun changeLocalStorageFolder() {
        settingsInteractor.changeLocalStorageFolder()
    }

    fun removeFolder(folderUri: String) {
        StorageFrameworkPickerLauncher.removeFolder(context, folderUri)
    }

    fun requestAllFilesDialog() {
        _dataFolderUiState.value = _dataFolderUiState.value.copy(showAllFilesRequiredDialog = true)
    }

    fun dismissAllFilesDialog() {
        _dataFolderUiState.value = _dataFolderUiState.value.copy(showAllFilesRequiredDialog = false)
    }

    fun onChangeDataFolderPicked(targetUri: Uri) {
        inspectTarget(targetUri)
    }

    fun onDataFolderPickerUnavailable() {
        _dataFolderUiState.value =
            _dataFolderUiState.value.copy(
                errorMessage = context.getString(R.string.data_folder_error_unsupported),
            )
    }

    fun requestResetDataFolderToDefault() {
        inspectTarget(null)
    }

    private suspend fun isAnyBusyOperationActive(): Boolean {
        return BackupManager.isOperationInProgress() ||
            PendingOperationsMonitor(context).isAnyOperationInProgressNow()
    }

    private fun inspectTarget(targetUri: Uri?) {
        if (_dataFolderUiState.value.isMigrating) return
        viewModelScope.launch {
            if (isAnyBusyOperationActive()) {
                _dataFolderUiState.value =
                    _dataFolderUiState.value.copy(errorMessage = context.getString(R.string.data_folder_error_busy))
                return@launch
            }
            when (
                val result =
                    dataFolderMigrationManager.inspectChangeTarget(
                        targetTreeUri = targetUri,
                        isGameRunning = { GameProcessLock.isHeldByAnotherProcess(context) },
                    )
            ) {
                is DataFolderMigrationManager.PreflightResult.Ready -> {
                    _dataFolderUiState.value =
                        _dataFolderUiState.value.copy(
                            pendingPlan = result.plan,
                            pendingUnreachableSwitch = null,
                            errorMessage = null,
                        )
                }

                is DataFolderMigrationManager.PreflightResult.UnreachableCustomSource -> {
                    _dataFolderUiState.value =
                        _dataFolderUiState.value.copy(
                            pendingPlan = null,
                            pendingUnreachableSwitch = result,
                            errorMessage = null,
                        )
                }

                DataFolderMigrationManager.PreflightResult.NeedsAllFilesAccess -> {
                    _dataFolderUiState.value =
                        _dataFolderUiState.value.copy(showAllFilesRequiredDialog = true)
                }

                is DataFolderMigrationManager.PreflightResult.Rejected -> {
                    _dataFolderUiState.value =
                        _dataFolderUiState.value.copy(errorMessage = formatRejectionMessage(result))
                }
            }
        }
    }

    fun cancelPendingMigration() {
        _dataFolderUiState.value =
            _dataFolderUiState.value.copy(
                pendingPlan = null,
                pendingUnreachableSwitch = null,
            )
    }

    fun confirmUnreachableSwitch() {
        val pending = _dataFolderUiState.value.pendingUnreachableSwitch ?: return
        _dataFolderUiState.value =
            _dataFolderUiState.value.copy(
                pendingUnreachableSwitch = null,
                isMigrating = true,
                migrationProgress = DataFolderMigrationManager.MigrationProgress(DataFolderMigrationManager.MigrationPhase.PREPARING),
                errorMessage = null,
            )

        viewModelScope.launch {
            if (isAnyBusyOperationActive()) {
                _dataFolderUiState.value =
                    _dataFolderUiState.value.copy(
                        isMigrating = false,
                        migrationProgress = null,
                        errorMessage = context.getString(R.string.data_folder_error_busy),
                    )
                return@launch
            }
            when (
                val result =
                    dataFolderMigrationManager.switchTargetWithoutSourceMigration(
                        targetCustomPath = pending.targetCustomPath,
                        isGameRunning = { GameProcessLock.isHeldByAnotherProcess(context) },
                    )
            ) {
                is DataFolderMigrationManager.MigrationResult.Success -> {
                    runCatching { context.imageLoader.memoryCache?.clear() }
                    dataFolderRefreshTick.value += 1
                    _dataFolderUiState.value =
                        _dataFolderUiState.value.copy(
                            isMigrating = false,
                            migrationProgress = null,
                            successMessage = context.getString(R.string.data_folder_success_empty_toast),
                        )
                }

                is DataFolderMigrationManager.MigrationResult.Failure -> {
                    _dataFolderUiState.value =
                        _dataFolderUiState.value.copy(
                            isMigrating = false,
                            migrationProgress = null,
                            errorMessage = context.getString(R.string.data_folder_error_generic, result.message),
                        )
                }
            }
        }
    }

    fun confirmPendingMigration(conflictResolution: DataFolderMigrationManager.ConflictResolution) {
        val plan = _dataFolderUiState.value.pendingPlan ?: return
        _dataFolderUiState.value =
            _dataFolderUiState.value.copy(
                pendingPlan = null,
                isMigrating = true,
                migrationProgress = DataFolderMigrationManager.MigrationProgress(DataFolderMigrationManager.MigrationPhase.PREPARING),
                errorMessage = null,
            )

        viewModelScope.launch {
            if (isAnyBusyOperationActive()) {
                _dataFolderUiState.value =
                    _dataFolderUiState.value.copy(
                        isMigrating = false,
                        migrationProgress = null,
                        errorMessage = context.getString(R.string.data_folder_error_busy),
                    )
                return@launch
            }
            val result =
                dataFolderMigrationManager.executeMigration(
                    plan = plan,
                    conflictResolution = conflictResolution,
                    isGameRunning = { GameProcessLock.isHeldByAnotherProcess(context) },
                    archiveRemapper = { oldMediaDir, newMediaDir ->
                        lemuroidLibrary.remapArchivedMediaUris(oldMediaDir, newMediaDir)
                    },
                    onProgress = { progress ->
                        _dataFolderUiState.value = _dataFolderUiState.value.copy(migrationProgress = progress)
                    },
                )

            when (result) {
                is DataFolderMigrationManager.MigrationResult.Success -> {
                    runCatching { context.imageLoader.memoryCache?.clear() }
                    dataFolderRefreshTick.value += 1
                    val successMsg =
                        if (result.movedFilesCount > 0) {
                            context.getString(R.string.data_folder_success_toast, result.movedFilesCount)
                        } else {
                            context.getString(R.string.data_folder_success_empty_toast)
                        }
                    _dataFolderUiState.value =
                        _dataFolderUiState.value.copy(
                            isMigrating = false,
                            migrationProgress = null,
                            successMessage = successMsg,
                        )
                }

                is DataFolderMigrationManager.MigrationResult.Failure -> {
                    _dataFolderUiState.value =
                        _dataFolderUiState.value.copy(
                            isMigrating = false,
                            migrationProgress = null,
                            errorMessage = context.getString(R.string.data_folder_error_generic, result.message),
                        )
                }
            }
        }
    }

    fun dismissError() {
        _dataFolderUiState.value = _dataFolderUiState.value.copy(errorMessage = null)
    }

    fun consumeSuccessMessage() {
        _dataFolderUiState.value = _dataFolderUiState.value.copy(successMessage = null)
    }

    private fun formatRejectionMessage(rejected: DataFolderMigrationManager.PreflightResult.Rejected): String {
        val path = rejected.detailPath.orEmpty()
        return when (rejected.reason) {
            DataFolderMigrationManager.RejectionReason.UNSUPPORTED_URI ->
                context.getString(R.string.data_folder_error_unsupported)
            DataFolderMigrationManager.RejectionReason.DISALLOWED_SYSTEM_PATH ->
                context.getString(R.string.data_folder_error_disallowed)
            DataFolderMigrationManager.RejectionReason.SAME_AS_CURRENT ->
                context.getString(R.string.data_folder_error_same)
            DataFolderMigrationManager.RejectionReason.OVERLAPS_CURRENT_DATA ->
                context.getString(R.string.data_folder_error_overlap_data)
            DataFolderMigrationManager.RejectionReason.OVERLAPS_ROM_FOLDER ->
                context.getString(R.string.data_folder_error_overlap_rom)
            DataFolderMigrationManager.RejectionReason.NOT_WRITABLE ->
                context.getString(R.string.data_folder_error_not_writable, path)
            DataFolderMigrationManager.RejectionReason.INSUFFICIENT_SPACE ->
                context.getString(
                    R.string.data_folder_error_space,
                    path,
                    Formatter.formatShortFileSize(context, rejected.requiredBytes),
                    Formatter.formatShortFileSize(context, rejected.availableBytes),
                )
            DataFolderMigrationManager.RejectionReason.ALREADY_DEFAULT ->
                context.getString(R.string.data_folder_error_already_default)
        }
    }
}
