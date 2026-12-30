package com.swordfish.lemuroid.app.mobile.feature.settings.general

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.SystemClock
import android.text.format.Formatter
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.scraper.BatchScraperScheduler
import com.swordfish.lemuroid.app.shared.playactivity.PlayActivityThumbnailManager
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.app.shared.settings.StorageFrameworkPickerLauncher
import com.swordfish.lemuroid.lib.backup.BackupManager
import com.swordfish.lemuroid.lib.library.LemuroidLibrary
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DataFolderMigrationManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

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
        val isInspecting: Boolean = false,
        val inspectingFileCount: Int = 0,
        val pendingPlan: DataFolderMigrationManager.MigrationPlan? = null,
        val pendingUnreachableSwitch: DataFolderMigrationManager.PreflightResult.UnreachableCustomSource? = null,
        val isMigrating: Boolean = false,
        val isCancellingMigration: Boolean = false,
        val migrationProgress: DataFolderMigrationManager.MigrationProgress? = null,
        val estimatedRemainingSeconds: Long = -1L,
        val errorMessage: String? = null,
        val successMessage: String? = null,
    )

    data class MediaClearUiState(
        val isClearing: Boolean = false,
        val deletedFiles: Int = 0,
        val totalFiles: Int = 0,
        val clearCompletedTick: Int = 0,
    )

    val indexingInProgress = PendingOperationsMonitor(context).anyLibraryOperationInProgress()

    val anyBackgroundOperationInProgress = PendingOperationsMonitor(context).anyOperationInProgress()

    val directoryScanInProgress = PendingOperationsMonitor(context).isDirectoryScanInProgress()

    private val hasAllFilesAccessState =
        MutableStateFlow(ExternalStorageHelper.hasAllFilesAccess(context))

    private val dataFolderRefreshTick = MutableStateFlow(0)

    private val _dataFolderUiState = MutableStateFlow(DataFolderUiState())
    val dataFolderUiState: StateFlow<DataFolderUiState> = _dataFolderUiState.asStateFlow()
    private val _mediaClearUiState = MutableStateFlow(MediaClearUiState())
    val mediaClearUiState: StateFlow<MediaClearUiState> = _mediaClearUiState.asStateFlow()
    private val _isUpdatingPlayHistory = MutableStateFlow(false)
    val isUpdatingPlayHistory: StateFlow<Boolean> = _isUpdatingPlayHistory.asStateFlow()
    private var inspectJob: Job? = null
    private val migrationCancelRequested = AtomicBoolean(false)
    private val migrationCopyStartElapsedMs = AtomicLong(0L)

    private fun observeFolders(): Flow<Set<String>> =
        callbackFlow {
            val prefs = SharedPreferencesHelper.getLegacySharedPreferences(context)
            val foldersKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_external_folders)
            val singleKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_extenral_folder)
            val legacyKey = context.getString(com.swordfish.lemuroid.lib.R.string.pref_key_legacy_external_folder)

            fun currentFolders(): Set<String> {
                return ExternalStorageHelper.getConfiguredExternalFolders(context).toSet()
            }

            trySend(currentFolders())

            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == foldersKey || key == singleKey || key == legacyKey) {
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
        val current = _dataFolderUiState.value
        if (current.isMigrating || current.isInspecting) return
        _dataFolderUiState.value =
            current.copy(
                isInspecting = true,
                inspectingFileCount = 0,
                pendingPlan = null,
                pendingUnreachableSwitch = null,
                errorMessage = null,
            )
        inspectJob =
            viewModelScope.launch {
                try {
                    if (isAnyBusyOperationActive()) {
                        _dataFolderUiState.value =
                            _dataFolderUiState.value.copy(
                                isInspecting = false,
                                inspectingFileCount = 0,
                                errorMessage = context.getString(R.string.data_folder_error_busy),
                            )
                        return@launch
                    }
                    when (
                        val result =
                            dataFolderMigrationManager.inspectChangeTarget(
                                targetTreeUri = targetUri,
                                isGameRunning = { GameProcessLock.isHeldByAnotherProcess(context) },
                                onScanProgress = { scannedCount ->
                                    _dataFolderUiState.update { state ->
                                        if (state.isInspecting) state.copy(inspectingFileCount = scannedCount) else state
                                    }
                                },
                            )
                    ) {
                        is DataFolderMigrationManager.PreflightResult.Ready -> {
                            _dataFolderUiState.value =
                                _dataFolderUiState.value.copy(
                                    isInspecting = false,
                                    inspectingFileCount = 0,
                                    pendingPlan = result.plan,
                                    pendingUnreachableSwitch = null,
                                    errorMessage = null,
                                )
                        }

                        is DataFolderMigrationManager.PreflightResult.UnreachableCustomSource -> {
                            _dataFolderUiState.value =
                                _dataFolderUiState.value.copy(
                                    isInspecting = false,
                                    inspectingFileCount = 0,
                                    pendingPlan = null,
                                    pendingUnreachableSwitch = result,
                                    errorMessage = null,
                                )
                        }

                        DataFolderMigrationManager.PreflightResult.NeedsAllFilesAccess -> {
                            _dataFolderUiState.value =
                                _dataFolderUiState.value.copy(
                                    isInspecting = false,
                                    inspectingFileCount = 0,
                                    showAllFilesRequiredDialog = true,
                                )
                        }

                        is DataFolderMigrationManager.PreflightResult.Rejected -> {
                            _dataFolderUiState.value =
                                _dataFolderUiState.value.copy(
                                    isInspecting = false,
                                    inspectingFileCount = 0,
                                    errorMessage = formatRejectionMessage(result),
                                )
                        }
                    }
                } catch (_: CancellationException) {
                    _dataFolderUiState.value =
                        _dataFolderUiState.value.copy(
                            isInspecting = false,
                            inspectingFileCount = 0,
                        )
                }
            }
    }

    fun cancelPendingMigration() {
        inspectJob?.cancel()
        inspectJob = null
        _dataFolderUiState.value =
            _dataFolderUiState.value.copy(
                isInspecting = false,
                inspectingFileCount = 0,
                pendingPlan = null,
                pendingUnreachableSwitch = null,
            )
    }

    fun confirmUnreachableSwitch() {
        val pending = _dataFolderUiState.value.pendingUnreachableSwitch ?: return
        migrationCopyStartElapsedMs.set(0L)
        _dataFolderUiState.value =
            _dataFolderUiState.value.copy(
                pendingUnreachableSwitch = null,
                isMigrating = true,
                migrationProgress = DataFolderMigrationManager.MigrationProgress(DataFolderMigrationManager.MigrationPhase.PREPARING),
                estimatedRemainingSeconds = -1L,
                errorMessage = null,
            )

        viewModelScope.launch {
            if (isAnyBusyOperationActive()) {
                _dataFolderUiState.value =
                    _dataFolderUiState.value.copy(
                        isMigrating = false,
                        migrationProgress = null,
                        estimatedRemainingSeconds = -1L,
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
                    _dataFolderUiState.update { state ->
                        state.copy(
                            isMigrating = false,
                            isCancellingMigration = false,
                            migrationProgress = null,
                            estimatedRemainingSeconds = -1L,
                            successMessage = context.getString(R.string.data_folder_success_empty_toast),
                        )
                    }
                }

                is DataFolderMigrationManager.MigrationResult.Cancelled -> {
                    _dataFolderUiState.update { state ->
                        state.copy(
                            isMigrating = false,
                            isCancellingMigration = false,
                            migrationProgress = null,
                            estimatedRemainingSeconds = -1L,
                        )
                    }
                }

                is DataFolderMigrationManager.MigrationResult.Failure -> {
                    _dataFolderUiState.update { state ->
                        state.copy(
                            isMigrating = false,
                            isCancellingMigration = false,
                            migrationProgress = null,
                            estimatedRemainingSeconds = -1L,
                            errorMessage = context.getString(R.string.data_folder_error_generic, result.message),
                        )
                    }
                }
            }
        }
    }

    fun cancelRunningMigration() {
        if (!_dataFolderUiState.value.isMigrating) return
        migrationCancelRequested.set(true)
        _dataFolderUiState.update { state ->
            if (state.isMigrating) {
                state.copy(
                    isCancellingMigration = true,
                    estimatedRemainingSeconds = -1L,
                )
            } else {
                state
            }
        }
    }

    fun confirmPendingMigration(conflictResolution: DataFolderMigrationManager.ConflictResolution) {
        val plan = _dataFolderUiState.value.pendingPlan ?: return
        migrationCancelRequested.set(false)
        migrationCopyStartElapsedMs.set(0L)
        _dataFolderUiState.update { state ->
            state.copy(
                pendingPlan = null,
                isMigrating = true,
                isCancellingMigration = false,
                migrationProgress = DataFolderMigrationManager.MigrationProgress(DataFolderMigrationManager.MigrationPhase.PREPARING),
                estimatedRemainingSeconds = -1L,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            if (isAnyBusyOperationActive()) {
                _dataFolderUiState.update { state ->
                    state.copy(
                        isMigrating = false,
                        isCancellingMigration = false,
                        migrationProgress = null,
                        estimatedRemainingSeconds = -1L,
                        errorMessage = context.getString(R.string.data_folder_error_busy),
                    )
                }
                return@launch
            }
            val result =
                dataFolderMigrationManager.executeMigration(
                    plan = plan,
                    conflictResolution = conflictResolution,
                    isGameRunning = { GameProcessLock.isHeldByAnotherProcess(context) },
                    archiveRemapper = { oldMediaDir, newMediaDir, oldCustomCoversDir, newCustomCoversDir ->
                        lemuroidLibrary.remapArchivedMediaUris(
                            oldMediaDir = oldMediaDir,
                            newMediaDir = newMediaDir,
                            oldCustomCoversDir = oldCustomCoversDir,
                            newCustomCoversDir = newCustomCoversDir,
                        )
                    },
                    isCancelled = { migrationCancelRequested.get() },
                    onProgress = { progress ->
                        val remainingSeconds =
                            if (progress.phase == DataFolderMigrationManager.MigrationPhase.COPYING &&
                                !migrationCancelRequested.get() &&
                                progress.totalBytes > 0L
                            ) {
                                val now = SystemClock.elapsedRealtime()
                                migrationCopyStartElapsedMs.compareAndSet(0L, now)
                                val startedAt = migrationCopyStartElapsedMs.get()
                                val elapsedSeconds = (now - startedAt) / 1000.0
                                if (elapsedSeconds > 1.5 && progress.fraction > 0f && progress.fraction < 1f) {
                                    (elapsedSeconds * (1f - progress.fraction) / progress.fraction)
                                        .toLong()
                                        .coerceIn(1L, 3600L)
                                } else {
                                    -1L
                                }
                            } else {
                                -1L
                            }
                        _dataFolderUiState.update { state ->
                            state.copy(
                                migrationProgress = progress,
                                estimatedRemainingSeconds = remainingSeconds,
                            )
                        }
                    },
                )

            migrationCopyStartElapsedMs.set(0L)

            when (result) {
                is DataFolderMigrationManager.MigrationResult.Success -> {
                    runCatching { context.imageLoader.memoryCache?.clear() }
                    dataFolderRefreshTick.value += 1
                    val successMsg =
                        when {
                            result.movedFilesCount > 0 && result.cleanedInBackground ->
                                context.getString(
                                    R.string.data_folder_success_background_cleanup_toast,
                                    result.movedFilesCount,
                                )
                            result.movedFilesCount > 0 ->
                                context.getString(R.string.data_folder_success_toast, result.movedFilesCount)
                            else ->
                                context.getString(R.string.data_folder_success_empty_toast)
                        }
                    _dataFolderUiState.update { state ->
                        state.copy(
                            isMigrating = false,
                            isCancellingMigration = false,
                            migrationProgress = null,
                            estimatedRemainingSeconds = -1L,
                            successMessage = successMsg,
                        )
                    }
                }

                is DataFolderMigrationManager.MigrationResult.Cancelled -> {
                    runCatching { context.imageLoader.memoryCache?.clear() }
                    dataFolderRefreshTick.value += 1
                    _dataFolderUiState.update { state ->
                        state.copy(
                            isMigrating = false,
                            isCancellingMigration = false,
                            migrationProgress = null,
                            estimatedRemainingSeconds = -1L,
                            successMessage = context.getString(R.string.data_folder_cancelled_toast),
                        )
                    }
                }

                is DataFolderMigrationManager.MigrationResult.Failure -> {
                    _dataFolderUiState.update { state ->
                        state.copy(
                            isMigrating = false,
                            isCancellingMigration = false,
                            migrationProgress = null,
                            estimatedRemainingSeconds = -1L,
                            errorMessage = context.getString(R.string.data_folder_error_generic, result.message),
                        )
                    }
                }
            }
        }
    }

    fun dismissError() {
        _dataFolderUiState.value = _dataFolderUiState.value.copy(errorMessage = null)
    }

    suspend fun countScrapedMetadata(): Int =
        runCatching { lemuroidLibrary.countScrapedMetadata() }.getOrDefault(0)

    suspend fun clearScrapedMetadata() {
        lemuroidLibrary.clearScrapedMetadata()
    }

    fun resetTotalPlayTime() =
        runPlayHistoryMutation(
            successMessageRes = R.string.toast_playtime_reset,
            mutation = {
                lemuroidLibrary.resetTotalPlayTime()
                PlayActivityThumbnailManager.pruneOrphaned(context, emptySet())
            },
        )

    fun clearRecentPlayHistory() =
        runPlayHistoryMutation(
            successMessageRes = R.string.toast_recent_history_cleared,
            mutation = { lemuroidLibrary.clearRecentPlayHistory() },
        )

    private fun runPlayHistoryMutation(
        @StringRes successMessageRes: Int,
        mutation: suspend () -> Unit,
    ) {
        if (!_isUpdatingPlayHistory.compareAndSet(expect = false, update = true)) return

        viewModelScope.launch {
            try {
                if (anyBackgroundOperationInProgress.first()) {
                    Toast.makeText(
                        context,
                        R.string.settings_play_history_busy_background,
                        Toast.LENGTH_SHORT,
                    ).show()
                    return@launch
                }
                withContext(NonCancellable) {
                    mutation()
                    withContext(Dispatchers.Main.immediate) {
                        Toast.makeText(context, successMessageRes, Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    Toast.makeText(
                        context,
                        R.string.toast_play_history_action_failed,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            } finally {
                _isUpdatingPlayHistory.value = false
            }
        }
    }

    fun startMediaClear(
        totalFilesHint: Int = 0,
        cancelBackgroundScraper: Boolean = false,
        action: suspend (onFilesDeleted: (Int) -> Unit) -> Boolean,
    ) {
        if (_mediaClearUiState.value.isClearing) return
        if (cancelBackgroundScraper) {
            BatchScraperScheduler.cancelBatchScrape(context.applicationContext)
        }
        _mediaClearUiState.update { state ->
            state.copy(
                isClearing = true,
                deletedFiles = 0,
                totalFiles = totalFilesHint.coerceAtLeast(0),
            )
        }
        viewModelScope.launch {
            var completedOk = true
            try {
                completedOk =
                    withContext(Dispatchers.IO) {
                        action { deleted ->
                            _mediaClearUiState.update { state ->
                                if (state.isClearing) state.copy(deletedFiles = deleted) else state
                            }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                completedOk = false
            } finally {
                _mediaClearUiState.update { state ->
                    state.copy(
                        isClearing = false,
                        deletedFiles = 0,
                        totalFiles = 0,
                        clearCompletedTick = state.clearCompletedTick + 1,
                    )
                }
            }
            val msgRes = if (completedOk) R.string.toast_media_cleared else R.string.toast_media_clear_failed
            Toast.makeText(context, context.getString(msgRes), Toast.LENGTH_SHORT).show()
        }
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
