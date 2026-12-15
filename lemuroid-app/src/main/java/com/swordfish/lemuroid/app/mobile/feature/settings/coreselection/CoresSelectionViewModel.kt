package com.swordfish.lemuroid.app.mobile.feature.settings.coreselection

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CoresSelectionViewModel(
    context: Context,
    private val coresSelection: CoresSelection,
    private val coreUpdater: CoreUpdater,
    private val directoriesManager: DirectoriesManager,
) : ViewModel() {
    sealed interface RemoteCoreStatus {
        object NotDownloaded : RemoteCoreStatus

        object Downloading : RemoteCoreStatus

        object Downloaded : RemoteCoreStatus

        object Error : RemoteCoreStatus
    }

    class Factory(
        val context: Context,
        val coresSelection: CoresSelection,
        val coreUpdater: CoreUpdater,
        val directoriesManager: DirectoriesManager,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CoresSelectionViewModel(context, coresSelection, coreUpdater, directoriesManager) as T
        }
    }

    private val downloadableCoreIds =
        GameSystem.all()
            .flatMap { CoresSelection.supportedCoreConfigs(it) }
            .map { it.coreID }
            .filter { it.remoteRepoZipPath != null }
            .distinct()

    private val _remoteCoreStates = MutableStateFlow<Map<CoreID, RemoteCoreStatus>>(emptyMap())
    val remoteCoreStates: StateFlow<Map<CoreID, RemoteCoreStatus>> = _remoteCoreStates.asStateFlow()

    private val appContext = context.applicationContext

    val indexingInProgress = PendingOperationsMonitor(context).anyLibraryOperationInProgress()

    init {
        viewModelScope.launch {
            refreshRemoteCoreStatuses()
        }
    }

    fun getSelectedCores() = coresSelection.getSelectedCores()

    fun changeCore(
        system: GameSystem,
        coreConfig: SystemCoreConfig,
        context: Context,
    ) {
        viewModelScope.launch {
            coresSelection.updateCoreConfigForSystem(system, coreConfig.coreID)
            if (coreConfig.coreID.remoteRepoZipPath != null) {
                val existing = CoreUpdater.findDownloadedLibrary(directoriesManager, coreConfig.coreID)
                if (existing == null) {
                    downloadRemoteCoreInternal(coreConfig.coreID, context)
                } else {
                    _remoteCoreStates.update {
                        it + (coreConfig.coreID to RemoteCoreStatus.Downloaded)
                    }
                }
            }
            LibraryIndexScheduler.scheduleCoreUpdate(context)
        }
    }

    fun downloadRemoteCore(
        coreID: CoreID,
        context: Context,
    ) {
        if (coreID.remoteRepoZipPath == null) return
        if (_remoteCoreStates.value[coreID] is RemoteCoreStatus.Downloading) return
        viewModelScope.launch {
            downloadRemoteCoreInternal(coreID, context)
        }
    }

    fun deleteRemoteCore(coreID: CoreID) {
        if (coreID.remoteRepoZipPath == null) return
        viewModelScope.launch {
            CoreUpdater.deleteDownloadedCore(directoriesManager, coreID, appContext)
            refreshRemoteCoreStatuses()
        }
    }

    private suspend fun downloadRemoteCoreInternal(
        coreID: CoreID,
        context: Context,
    ) {
        _remoteCoreStates.update { it + (coreID to RemoteCoreStatus.Downloading) }
        runCatching {
            coreUpdater.downloadCores(context.applicationContext, listOf(coreID))
            val downloaded = CoreUpdater.findDownloadedLibrary(directoriesManager, coreID)
            if (downloaded != null) {
                _remoteCoreStates.update { it + (coreID to RemoteCoreStatus.Downloaded) }
            } else {
                _remoteCoreStates.update { it + (coreID to RemoteCoreStatus.Error) }
            }
        }.onFailure {
            _remoteCoreStates.update {
                it + (coreID to RemoteCoreStatus.Error)
            }
        }
    }

    private suspend fun refreshRemoteCoreStatuses() {
        val updated =
            downloadableCoreIds.associateWith { coreID ->
                val file = CoreUpdater.findDownloadedLibrary(directoriesManager, coreID)
                if (file != null) {
                    RemoteCoreStatus.Downloaded
                } else {
                    RemoteCoreStatus.NotDownloaded
                }
            }
        _remoteCoreStates.value = updated
    }
}
