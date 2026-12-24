package com.swordfish.lemuroid.app.mobile.feature.settings.coreselection

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.core.CoreDownloadMessages
import com.swordfish.lemuroid.app.shared.core.MissingCoresPrefs
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.lib.core.CoreAbiArtifact
import com.swordfish.lemuroid.lib.core.CoreDownloadError
import com.swordfish.lemuroid.lib.core.CoreDownloadException
import com.swordfish.lemuroid.lib.core.CoreManifestEntry
import com.swordfish.lemuroid.lib.core.CoreUpdateManifest
import com.swordfish.lemuroid.lib.core.CoreUpdateStorage
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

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

    sealed interface CoreStatus {
        object NotDownloaded : CoreStatus

        object UpToDate : CoreStatus

        object UpdateAvailable : CoreStatus

        data class Downloading(
            val progress: Float?,
            val isUpdate: Boolean = false,
        ) : CoreStatus

        data class Error(val message: String?) : CoreStatus
    }

    data class CoreManagerItem(
        val coreID: CoreID,
        val isBundled: Boolean,
        val isDownloaded: Boolean,
        val isRemoteOnly: Boolean,
        val installedVersionLabel: String?,
        val remoteEntry: CoreManifestEntry?,
        val remoteArtifact: CoreAbiArtifact?,
        val status: CoreStatus,
    ) {
        val hasOverride: Boolean
            get() = isBundled && isDownloaded

        val canRevert: Boolean
            get() = hasOverride && status !is CoreStatus.Downloading

        val canDeleteRemote: Boolean
            get() = isRemoteOnly && isDownloaded && status !is CoreStatus.Downloading

        val downloadSizeBytes: Long
            get() = remoteArtifact?.downloadSize ?: 0L

        val remoteVersionLabel: String?
            get() =
                remoteEntry?.version?.takeIf { it.isNotBlank() }
                    ?: remoteEntry?.updatedAt?.takeIf { it.isNotBlank() }?.take(10)

        val hasChangelog: Boolean
            get() =
                remoteEntry != null &&
                    (remoteEntry.changes.isNotEmpty() || !remoteEntry.changelogUrl.isNullOrBlank())
    }

    data class CoreUpdatesUiState(
        val isChecking: Boolean = false,
        val isUpdatingAll: Boolean = false,
        val isGameRunning: Boolean = false,
        val lastCheckedAtMs: Long? = null,
        val checkError: String? = null,
        val manifestLoaded: Boolean = false,
        val items: List<CoreManagerItem> = emptyList(),
    ) {
        val updateAvailableItems: List<CoreManagerItem>
            get() = items.filter { it.status is CoreStatus.UpdateAvailable }

        val updateCount: Int
            get() = updateAvailableItems.size

        val totalUpdateBytes: Long
            get() = updateAvailableItems.sumOf { it.downloadSizeBytes }

        val anyDownloading: Boolean
            get() = isUpdatingAll || items.any { it.status is CoreStatus.Downloading }
    }

    class Factory(
        val context: Context,
        val coresSelection: CoresSelection,
        val coreUpdater: CoreUpdater,
        val directoriesManager: DirectoriesManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CoresSelectionViewModel(context, coresSelection, coreUpdater, directoriesManager) as T
        }
    }

    val supportsInAppUpdates: Boolean = coreUpdater.supportsInAppUpdates()

    private val appContext = context.applicationContext
    private val processAbi: String = CoreUpdater.resolveProcessAbi()

    private val managedCoreIds: List<CoreID> =
        GameSystem.all()
            .flatMap { CoresSelection.supportedCoreConfigs(it) }
            .map { it.coreID }
            .distinct()
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.coreDisplayName })

    private val downloadableCoreIds = managedCoreIds

    private val _remoteCoreStates = MutableStateFlow<Map<CoreID, RemoteCoreStatus>>(emptyMap())
    val remoteCoreStates: StateFlow<Map<CoreID, RemoteCoreStatus>> = _remoteCoreStates.asStateFlow()

    private val _updatesState = MutableStateFlow(CoreUpdatesUiState())
    val updatesState: StateFlow<CoreUpdatesUiState> = _updatesState.asStateFlow()

    private var cachedManifest: CoreUpdateManifest? = null

    val indexingInProgress = PendingOperationsMonitor(context).anyLibraryOperationInProgress()

    init {
        viewModelScope.launch {
            val cached = CoreUpdateStorage.loadCachedManifest(appContext, directoriesManager)
            if (cached != null) {
                cachedManifest = cached.first
                _updatesState.update {
                    it.copy(
                        lastCheckedAtMs = cached.second,
                        manifestLoaded = true,
                    )
                }
            }
            refreshAllStates()
            if (supportsInAppUpdates) {
                checkForUpdates()
            }
        }
    }

    fun getSelectedCores() = coresSelection.getSelectedCores()

    fun refreshGameRunningState() {
        val running = GameProcessLock.isHeldByAnotherProcess(appContext)
        _updatesState.update { it.copy(isGameRunning = running) }
    }

    fun changeCore(
        system: GameSystem,
        coreConfig: SystemCoreConfig,
        context: Context,
    ) {
        viewModelScope.launch {
            Timber.i("Switching core for %s to %s", system.id.dbname, coreConfig.coreID.coreName)
            coresSelection.updateCoreConfigForSystem(system, coreConfig.coreID)
            if (CoreUpdater.findBundledLibrary(appContext, coreConfig.coreID) == null) {
                val existing = CoreUpdater.findDownloadedLibrary(directoriesManager, coreConfig.coreID)
                if (existing == null) {
                    if (_updatesState.value.isUpdatingAll || isCoreDownloading(coreConfig.coreID)) {
                        Timber.i("Skipping auto-download for %s: update already in progress", coreConfig.coreID.coreName)
                        return@launch
                    }
                    if (!ensureGameNotRunning()) return@launch
                    downloadOrUpdateCoreInternal(coreConfig.coreID)
                } else {
                    _remoteCoreStates.update {
                        it + (coreConfig.coreID to RemoteCoreStatus.Downloaded)
                    }
                }
            }
            if (TVHelper.isTV(context)) {
                LibraryIndexScheduler.scheduleCoreUpdate(context)
            }
        }
    }

    fun checkForUpdates() {
        if (!supportsInAppUpdates) return
        if (_updatesState.value.isChecking || _updatesState.value.anyDownloading) return
        viewModelScope.launch {
            _updatesState.update { it.copy(isChecking = true, checkError = null) }
            try {
                val manifest = coreUpdater.fetchUpdateManifest(appContext)
                if (manifest != null) {
                    cachedManifest = manifest
                    _updatesState.update {
                        it.copy(
                            lastCheckedAtMs = System.currentTimeMillis(),
                            manifestLoaded = true,
                            checkError = null,
                        )
                    }
                } else {
                    _updatesState.update {
                        it.copy(
                            checkError =
                                appContext.getString(
                                    R.string.settings_core_updates_check_failed,
                                    appContext.getString(R.string.core_download_error_manifest),
                                ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Timber.e(e, "Failed to check core updates")
                val reason = CoreDownloadMessages.messageForThrowable(appContext, e)
                _updatesState.update {
                    it.copy(
                        checkError = appContext.getString(R.string.settings_core_updates_check_failed, reason),
                    )
                }
            } finally {
                _updatesState.update { it.copy(isChecking = false) }
                refreshAllStates()
                Timber.i(
                    "Core update check finished (manifestCores=%d, updatesAvailable=%d)",
                    cachedManifest?.cores?.size ?: 0,
                    _updatesState.value.updateCount,
                )
            }
        }
    }

    fun updateCore(coreID: CoreID) {
        if (!supportsInAppUpdates) return
        if (_updatesState.value.isUpdatingAll || isCoreDownloading(coreID)) return
        if (!ensureGameNotRunning()) return
        setCoreDownloading(coreID, progress = null)
        viewModelScope.launch {
            downloadOrUpdateCoreInternal(coreID)
        }
    }

    fun updateAll() {
        if (!supportsInAppUpdates) return
        if (_updatesState.value.anyDownloading || _updatesState.value.isChecking) return
        if (!ensureGameNotRunning()) return
        val targets = _updatesState.value.updateAvailableItems.map { it.coreID }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            Timber.i("Starting Update All for %d cores", targets.size)
            _updatesState.update { it.copy(isUpdatingAll = true) }
            try {
                for (coreID in targets) {
                    if (!ensureGameNotRunning()) {
                        Timber.w("Stopping Update All: game process is active")
                        break
                    }
                    if (isCoreDownloading(coreID)) continue
                    downloadOrUpdateCoreInternal(coreID)
                }
            } finally {
                _updatesState.update { it.copy(isUpdatingAll = false) }
                Timber.i("Finished Update All (remainingUpdates=%d)", _updatesState.value.updateCount)
            }
        }
    }

    fun downloadRemoteCore(
        coreID: CoreID,
        @Suppress("UNUSED_PARAMETER") context: Context,
    ) {
        if (coreID !in downloadableCoreIds) return
        if (_updatesState.value.isUpdatingAll || isCoreDownloading(coreID)) return
        if (!ensureGameNotRunning()) return
        setCoreDownloading(coreID, progress = null)
        viewModelScope.launch {
            downloadOrUpdateCoreInternal(coreID)
        }
    }

    fun deleteRemoteCore(coreID: CoreID) {
        if (coreID !in downloadableCoreIds) return
        if (_updatesState.value.isUpdatingAll || isCoreDownloading(coreID)) return
        if (!ensureGameNotRunning()) return
        viewModelScope.launch {
            val deleted = CoreUpdater.deleteDownloadedCore(directoriesManager, coreID, appContext)
            if (deleted && !TVHelper.isTV(appContext)) {
                MissingCoresPrefs.addDismissedDialogCores(appContext, listOf(coreID.coreName))
            }
            Timber.i("Deleted remote core %s (deleted=%s)", coreID.coreName, deleted)
            refreshSingleCoreState(coreID)
        }
    }

    fun revertBundledCore(coreID: CoreID) {
        if (_updatesState.value.isUpdatingAll || isCoreDownloading(coreID)) return
        if (!ensureGameNotRunning()) return
        viewModelScope.launch {
            val isBundled = CoreUpdater.findBundledLibrary(appContext, coreID) != null
            if (!isBundled) return@launch
            val deleted = CoreUpdater.deleteDownloadedCore(directoriesManager, coreID, appContext)
            Timber.i("Reverted core %s to bundled (deleted=%s)", coreID.coreName, deleted)
            refreshSingleCoreState(coreID)
        }
    }

    private fun isCoreDownloading(coreID: CoreID): Boolean =
        _updatesState.value.items.any { it.coreID == coreID && it.status is CoreStatus.Downloading } ||
            _remoteCoreStates.value[coreID] is RemoteCoreStatus.Downloading

    private fun ensureGameNotRunning(): Boolean {
        val running = GameProcessLock.isHeldByAnotherProcess(appContext)
        _updatesState.update { it.copy(isGameRunning = running) }
        return !running
    }

    private suspend fun downloadOrUpdateCoreInternal(coreID: CoreID) {
        setCoreDownloading(coreID, progress = null)
        try {
            val remoteEntry = cachedManifest?.cores?.get(coreID.coreName)
            val remoteArtifact = remoteEntry?.abis?.get(processAbi)
            if (supportsInAppUpdates && remoteEntry != null && remoteArtifact != null) {
                val progressCallback: (Long, Long) -> Unit = { downloaded, total ->
                    val progress =
                        if (total > 0L) {
                            (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        } else {
                            null
                        }
                    setCoreDownloading(coreID, progress)
                }
                try {
                    coreUpdater.updateCore(
                        context = appContext,
                        coreID = coreID,
                        artifact = remoteArtifact,
                        entry = remoteEntry,
                        baseUrl = cachedManifest?.baseUrl.orEmpty(),
                        onProgress = progressCallback,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (CoreUpdater.classifyDownloadError(e) != CoreDownloadError.NOT_FOUND) {
                        throw e
                    }
                    Timber.w(e, "Core %s returned 404; refreshing manifest once", coreID.coreName)
                    val refreshed = coreUpdater.fetchUpdateManifest(appContext)
                        ?: throw e
                    cachedManifest = refreshed
                    _updatesState.update {
                        it.copy(
                            lastCheckedAtMs = System.currentTimeMillis(),
                            manifestLoaded = true,
                        )
                    }
                    val refreshedEntry = refreshed.cores[coreID.coreName]
                    val refreshedArtifact = refreshedEntry?.abis?.get(processAbi)
                    if (refreshedEntry == null || refreshedArtifact == null) {
                        throw CoreDownloadException(
                            CoreDownloadError.NOT_FOUND,
                            "Core ${coreID.coreDisplayName} is not available for $processAbi",
                        )
                    }
                    coreUpdater.updateCore(
                        context = appContext,
                        coreID = coreID,
                        artifact = refreshedArtifact,
                        entry = refreshedEntry,
                        baseUrl = refreshed.baseUrl,
                        onProgress = progressCallback,
                    )
                }
            } else {
                val result = coreUpdater.downloadCores(appContext, listOf(coreID))
                val failure = result.failures.firstOrNull()
                if (failure != null) {
                    throw CoreDownloadException(failure.error, failure.message)
                }
            }
            refreshSingleCoreState(coreID)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.e(e, "Failed updating core %s", coreID.coreName)
            val reason = CoreDownloadMessages.messageForThrowable(appContext, e)
            _updatesState.update { state ->
                state.copy(
                    items =
                        state.items.map { item ->
                            if (item.coreID == coreID) {
                                item.copy(status = CoreStatus.Error(reason))
                            } else {
                                item
                            }
                        },
                )
            }
            if (coreID in downloadableCoreIds) {
                _remoteCoreStates.update { it + (coreID to RemoteCoreStatus.Error) }
            }
        }
    }

    private fun setCoreDownloading(
        coreID: CoreID,
        progress: Float?,
    ) {
        _updatesState.update { state ->
            state.copy(
                items =
                    state.items.map { item ->
                        if (item.coreID == coreID) {
                            val wasUpdate =
                                item.status is CoreStatus.UpdateAvailable ||
                                    (item.status as? CoreStatus.Downloading)?.isUpdate == true
                            item.copy(status = CoreStatus.Downloading(progress, isUpdate = wasUpdate))
                        } else {
                            item
                        }
                    },
            )
        }
        if (coreID in downloadableCoreIds) {
            _remoteCoreStates.update { it + (coreID to RemoteCoreStatus.Downloading) }
        }
    }

    private suspend fun refreshAllStates() {
        val running = GameProcessLock.isHeldByAnotherProcess(appContext)
        val builtItems =
            withContext(Dispatchers.IO) {
                managedCoreIds.map { buildCoreItem(it) }
            }
        val remoteMap =
            builtItems
                .filter { it.coreID in downloadableCoreIds }
                .associate { item ->
                    item.coreID to
                        when {
                            item.isDownloaded -> RemoteCoreStatus.Downloaded
                            else -> RemoteCoreStatus.NotDownloaded
                        }
                }
        _updatesState.update { state ->
            val inFlightByCore =
                state.items
                    .filter { it.status is CoreStatus.Downloading }
                    .associate { it.coreID to it.status }
            state.copy(
                isGameRunning = running,
                items =
                    builtItems.map { item ->
                        val active = inFlightByCore[item.coreID]
                        if (active != null) item.copy(status = active) else item
                    },
            )
        }
        _remoteCoreStates.update { existing ->
            remoteMap.mapValues { (coreId, status) ->
                if (existing[coreId] is RemoteCoreStatus.Downloading) {
                    RemoteCoreStatus.Downloading
                } else {
                    status
                }
            }
        }
    }

    private suspend fun refreshSingleCoreState(coreID: CoreID) {
        val built = withContext(Dispatchers.IO) { buildCoreItem(coreID) }
        _updatesState.update { state ->
            val updated =
                if (state.items.any { it.coreID == coreID }) {
                    state.items.map { if (it.coreID == coreID) built else it }
                } else {
                    (state.items + built).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.coreID.coreDisplayName })
                }
            state.copy(
                isGameRunning = GameProcessLock.isHeldByAnotherProcess(appContext),
                items = updated,
            )
        }
        if (coreID in downloadableCoreIds) {
            _remoteCoreStates.update {
                it +
                    (
                        coreID to
                            if (built.isDownloaded) {
                                RemoteCoreStatus.Downloaded
                            } else {
                                RemoteCoreStatus.NotDownloaded
                            }
                    )
            }
        }
    }

    private suspend fun buildCoreItem(coreID: CoreID): CoreManagerItem {
        val bundledFile = CoreUpdater.findBundledLibrary(appContext, coreID)
        var downloadedFile = CoreUpdater.findDownloadedLibrary(directoriesManager, coreID)
        val bundledSha =
            bundledFile?.let { CoreUpdateStorage.resolveBundledSha256(appContext, coreID, it) }
        if (downloadedFile != null && bundledFile != null && bundledSha != null) {
            val versionDir = downloadedFile.parentFile?.name ?: CoreUpdater.CORES_CACHE_VERSION
            val meta = CoreUpdateStorage.readSidecar(directoriesManager, coreID, versionDir)
            val appVersionCode = CoreUpdateStorage.resolveAppVersionCode(appContext)
            if (CoreUpdateStorage.shouldPruneStaleOverride(meta, bundledSha, appVersionCode)) {
                Timber.i("Pruning stale override for bundled core %s after app upgrade", coreID.coreName)
                CoreUpdater.deleteDownloadedCore(directoriesManager, coreID, appContext)
                downloadedFile = null
            }
        }
        val activeFile = downloadedFile ?: bundledFile
        val isBundled = bundledFile != null
        val isDownloaded = downloadedFile != null
        val isRemoteOnly = !isBundled

        val remoteEntry = cachedManifest?.cores?.get(coreID.coreName)
        val remoteArtifact = remoteEntry?.abis?.get(processAbi)

        val installedSha =
            when {
                downloadedFile != null ->
                    CoreUpdateStorage.resolveDownloadedSha256(appContext, directoriesManager, coreID, downloadedFile)
                bundledFile != null -> bundledSha
                else -> null
            }

        val sidecar =
            if (downloadedFile != null) {
                CoreUpdateStorage.readSidecar(
                    directoriesManager,
                    coreID,
                    downloadedFile.parentFile?.name ?: CoreUpdater.CORES_CACHE_VERSION,
                )
            } else {
                null
            }

        val installedVersionLabel =
            when {
                sidecar?.version?.isNotBlank() == true -> sidecar.version
                sidecar?.updatedAt?.isNotBlank() == true -> sidecar.updatedAt?.take(10)
                downloadedFile != null -> appContext.getString(R.string.settings_core_status_updated_override)
                bundledFile != null -> appContext.getString(R.string.settings_core_status_bundled)
                else -> null
            }

        val status =
            when {
                activeFile == null -> CoreStatus.NotDownloaded
                CoreUpdateStorage.isCoreUpdateAvailable(installedSha, remoteArtifact) -> CoreStatus.UpdateAvailable
                else -> CoreStatus.UpToDate
            }

        return CoreManagerItem(
            coreID = coreID,
            isBundled = isBundled,
            isDownloaded = isDownloaded,
            isRemoteOnly = isRemoteOnly,
            installedVersionLabel = installedVersionLabel,
            remoteEntry = remoteEntry,
            remoteArtifact = remoteArtifact,
            status = status,
        )
    }
}
