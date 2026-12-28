package com.swordfish.lemuroid.app.mobile.feature.main

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.core.CoreDownloadMessages
import com.swordfish.lemuroid.app.shared.core.MissingCoresPrefs
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.lib.core.CoreDownloadError
import com.swordfish.lemuroid.lib.core.CoreDownloadFailure
import com.swordfish.lemuroid.lib.core.CoreUpdateManifest
import com.swordfish.lemuroid.lib.core.CoreUpdateStorage
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.core.MissingCoreInfo
import com.swordfish.lemuroid.lib.core.MissingCores
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.findByName
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.updater.AppUpdateCheckResult
import com.swordfish.lemuroid.lib.updater.AppUpdateChecker
import com.swordfish.lemuroid.lib.updater.AvailableAppUpdate
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.swordfish.lemuroid.app.shared.library.CoreUpdateWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.UUID

sealed interface UpdateCheckFeedback {
    data object UpToDate : UpdateCheckFeedback

    data object NoReleasesFound : UpdateCheckFeedback

    data class Error(val detail: String) : UpdateCheckFeedback
}

data class MissingCoresDialogState(
    val missingCores: List<MissingCoreInfo> = emptyList(),
    val manifestError: String? = null,
    val visible: Boolean = false,
)

class MainViewModel(
    appContext: Context,
    private val saveSyncManager: SaveSyncManager,
    private val appUpdateChecker: AppUpdateChecker,
    private val settingsManager: SettingsManager,
    private val retrogradeDb: RetrogradeDatabase,
    private val coresSelection: CoresSelection,
    private val coreUpdater: CoreUpdater,
    private val directoriesManager: DirectoriesManager,
) : ViewModel() {
    class Factory(
        private val appContext: Context,
        private val saveSyncManager: SaveSyncManager,
        private val appUpdateChecker: AppUpdateChecker,
        private val settingsManager: SettingsManager,
        private val retrogradeDb: RetrogradeDatabase,
        private val coresSelection: CoresSelection,
        private val coreUpdater: CoreUpdater,
        private val directoriesManager: DirectoriesManager,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                appContext,
                saveSyncManager,
                appUpdateChecker,
                settingsManager,
                retrogradeDb,
                coresSelection,
                coreUpdater,
                directoriesManager,
            ) as T
        }
    }

    data class UiState(
        val operationInProgress: Boolean = false,
        val gameBlockingOperationInProgress: Boolean = false,
        val libraryStep: PendingOperationsMonitor.LibraryStep? = null,
        val saveSyncEnabled: Boolean = false,
        val displaySearch: Boolean = false,
        val searchQuery: String = "",
    )

    private val applicationContext = appContext.applicationContext
    private val isTV = TVHelper.isTV(applicationContext)
    private val pendingOperationsMonitor = PendingOperationsMonitor(applicationContext)
    private val currentRouteFlow = MutableStateFlow(MainRoute.HOME)
    private val saveSyncEnabledFlow = MutableStateFlow(false)
    private val operationInProgressFlow = pendingOperationsMonitor.anyOperationInProgress()
    private val gameBlockingOperationInProgressFlow =
        pendingOperationsMonitor.anyGameBlockingOperationInProgress()
    private val libraryStepFlow = pendingOperationsMonitor.currentLibraryStep()
    private val searchQueryFlow = MutableStateFlow("")
    private val _availableUpdate = MutableStateFlow<AvailableAppUpdate?>(null)
    val availableUpdate: StateFlow<AvailableAppUpdate?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _missingCoresDialogState = MutableStateFlow(MissingCoresDialogState())
    val missingCoresDialogState: StateFlow<MissingCoresDialogState> = _missingCoresDialogState.asStateFlow()

    private val _missingCoresCardCount = MutableStateFlow(0)
    val missingCoresCardCount: StateFlow<Int> = _missingCoresCardCount.asStateFlow()

    private val _coreUpdatesCardCount = MutableStateFlow(0)
    val coreUpdatesCardCount: StateFlow<Int> = _coreUpdatesCardCount.asStateFlow()

    private val _coreDownloadFailures = MutableStateFlow<List<CoreDownloadFailure>>(emptyList())
    val coreDownloadFailures: StateFlow<List<CoreDownloadFailure>> = _coreDownloadFailures.asStateFlow()

    private var startupUpdateCheckStarted = false
    private var coreUpdateCheckAttemptedThisSession = false
    private var cachedMissingCores: List<MissingCoreInfo> = emptyList()
    private var currentCoreUpdateReleaseKey: String? = null
    private var isScanRunningNow = false
    private var isCoreUpdateActiveNow = false
    private var hidDialogForActiveWork = false
    private val trackedCoreWorkIds = LinkedHashSet<UUID>()
    private val userInitiatedCoreWorkIds = HashSet<UUID>()
    private var lastRequestedDownloadCores: List<CoreID> = emptyList()
    private var lastScanRunning: Boolean? = null

    val state = buildStateFlow()

    init {
        if (!isTV) {
            observeScanState()
            observeCoreUpdateWork()
        }
    }

    private fun observeScanState() {
        viewModelScope.launch {
            pendingOperationsMonitor.isDirectoryScanInProgress()
                .distinctUntilChanged()
                .collect { scanning ->
                    val previous = lastScanRunning
                    lastScanRunning = scanning
                    isScanRunningNow = scanning
                    if (scanning) {
                        _missingCoresDialogState.value = _missingCoresDialogState.value.copy(visible = false)
                    } else if (previous == null || previous) {
                        refreshCorePrompts(
                            triggerDialog = true,
                            fetchManifestIfNeeded = true,
                            checkCoreUpdatesIfDue = true,
                        )
                    }
                }
        }
    }

    private fun observeCoreUpdateWork() {
        viewModelScope.launch {
            WorkManager.getInstance(applicationContext)
                .getWorkInfosForUniqueWorkFlow(LibraryIndexScheduler.CORE_UPDATE_WORK_ID)
                .collect { workInfos ->
                    val activeJobs =
                        workInfos.filter {
                            it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
                        }
                    activeJobs.forEach { trackedCoreWorkIds.add(it.id) }
                    val runningOrEnqueued = activeJobs.isNotEmpty()
                    val wasActive = isCoreUpdateActiveNow
                    isCoreUpdateActiveNow = runningOrEnqueued
                    if (runningOrEnqueued) {
                        val hasExternalWork = activeJobs.any { it.id !in userInitiatedCoreWorkIds }
                        if (hasExternalWork && (_missingCoresDialogState.value.visible || (!wasActive && !isScanRunningNow))) {
                            hidDialogForActiveWork = true
                        }
                        _missingCoresDialogState.value = _missingCoresDialogState.value.copy(visible = false)
                        _missingCoresCardCount.value = 0
                        return@collect
                    }

                    val finishedTracked =
                        workInfos.filter { it.state.isFinished && it.id in trackedCoreWorkIds }
                    if (finishedTracked.isEmpty()) {
                        if (wasActive) {
                            val shouldTriggerDialog = hidDialogForActiveWork
                            hidDialogForActiveWork = false
                            refreshCorePrompts(
                                triggerDialog = shouldTriggerDialog,
                                fetchManifestIfNeeded = shouldTriggerDialog,
                                checkCoreUpdatesIfDue = false,
                            )
                        }
                        return@collect
                    }

                    finishedTracked.forEach {
                        trackedCoreWorkIds.remove(it.id)
                        userInitiatedCoreWorkIds.remove(it.id)
                    }
                    val shouldTriggerDialog = hidDialogForActiveWork
                    hidDialogForActiveWork = false

                    val collectedFailures = ArrayList<CoreDownloadFailure>()
                    val seenFailedCores = HashSet<CoreID>()
                    for (workInfo in finishedTracked) {
                        val failedNames =
                            workInfo.outputData.getStringArray(CoreUpdateWork.OUTPUT_FAILED_CORES)
                        val failedErrors =
                            workInfo.outputData.getStringArray(CoreUpdateWork.OUTPUT_FAILED_ERRORS)
                        if (!failedNames.isNullOrEmpty()) {
                            failedNames.forEachIndexed { index, name ->
                                val coreID = findByName(name) ?: return@forEachIndexed
                                if (seenFailedCores.add(coreID)) {
                                    val errorName = failedErrors?.getOrNull(index)
                                    val error =
                                        errorName?.let { runCatching { CoreDownloadError.valueOf(it) }.getOrNull() }
                                            ?: CoreDownloadError.SERVER
                                    collectedFailures.add(CoreDownloadFailure(coreID, error, error.name))
                                }
                            }
                        } else if (workInfo.state == WorkInfo.State.FAILED) {
                            lastRequestedDownloadCores.forEach { coreID ->
                                if (seenFailedCores.add(coreID)) {
                                    collectedFailures.add(
                                        CoreDownloadFailure(coreID, CoreDownloadError.SERVER, CoreDownloadError.SERVER.name),
                                    )
                                }
                            }
                        }
                    }
                    if (collectedFailures.isNotEmpty()) {
                        _coreDownloadFailures.value = collectedFailures
                    }

                    refreshCorePrompts(
                        triggerDialog = shouldTriggerDialog,
                        fetchManifestIfNeeded = shouldTriggerDialog,
                        checkCoreUpdatesIfDue = false,
                    )
                }
        }
    }

    fun refreshCorePromptsOnResume() {
        if (isTV) return
        refreshCorePrompts(
            triggerDialog = false,
            fetchManifestIfNeeded = false,
            checkCoreUpdatesIfDue = false,
        )
    }

    fun retryMissingCoresManifest() {
        if (isTV) return
        refreshCorePrompts(
            triggerDialog = true,
            fetchManifestIfNeeded = true,
            forceRefreshManifest = true,
            checkCoreUpdatesIfDue = true,
        )
    }

    fun onMissingCoresDownload(
        selected: List<CoreID>,
        unselected: List<CoreID>,
    ) {
        val selectedNames = selected.map { it.coreName }
        val unselectedNames = unselected.map { it.coreName }
        MissingCoresPrefs.removeDismissedDialogCores(applicationContext, selectedNames)
        MissingCoresPrefs.removeDismissedHomeCardCores(applicationContext, selectedNames)
        MissingCoresPrefs.addDismissedDialogCores(applicationContext, unselectedNames)
        _missingCoresDialogState.value = _missingCoresDialogState.value.copy(visible = false)
        if (selected.isNotEmpty()) {
            enqueueCoresDownload(selected)
        }
        updateMissingCoresCardCount(cachedMissingCores)
    }

    fun onMissingCoresLater() {
        val names = cachedMissingCores.map { it.coreID.coreName }
        MissingCoresPrefs.addDismissedDialogCores(applicationContext, names)
        _missingCoresDialogState.value = _missingCoresDialogState.value.copy(visible = false)
        updateMissingCoresCardCount(cachedMissingCores)
    }

    fun onDownloadMissingCoresFromCard() {
        if (isCoreUpdateActiveNow) return
        val missing = cachedMissingCores
        if (missing.isEmpty()) return
        val names = missing.map { it.coreID.coreName }
        MissingCoresPrefs.removeDismissedDialogCores(applicationContext, names)
        MissingCoresPrefs.removeDismissedHomeCardCores(applicationContext, names)
        _missingCoresDialogState.value = _missingCoresDialogState.value.copy(visible = false)
        _missingCoresCardCount.value = 0
        enqueueCoresDownload(missing.map { it.coreID })
    }

    fun onDismissMissingCoresCard() {
        val names = cachedMissingCores.map { it.coreID.coreName }
        MissingCoresPrefs.addDismissedHomeCardCores(applicationContext, names)
        _missingCoresCardCount.value = 0
    }

    fun onDismissCoreUpdatesCard() {
        currentCoreUpdateReleaseKey?.let {
            MissingCoresPrefs.dismissCoreUpdateRelease(applicationContext, it)
        }
        _coreUpdatesCardCount.value = 0
    }

    fun onRetryFailedCoreDownloads(coreIDs: List<CoreID>) {
        _coreDownloadFailures.value = emptyList()
        enqueueCoresDownload(coreIDs)
    }

    fun onDismissCoreDownloadFailures() {
        _coreDownloadFailures.value = emptyList()
    }

    private fun enqueueCoresDownload(coreIDs: List<CoreID>) {
        if (coreIDs.isEmpty()) return
        val distinct = coreIDs.distinct()
        lastRequestedDownloadCores = distinct
        _coreDownloadFailures.value = emptyList()
        val request =
            OneTimeWorkRequestBuilder<CoreUpdateWork>()
                .setInputData(CoreUpdateWork.createInputData(distinct))
                .build()
        trackedCoreWorkIds.add(request.id)
        userInitiatedCoreWorkIds.add(request.id)
        isCoreUpdateActiveNow = true
        _missingCoresCardCount.value = 0
        WorkManager.getInstance(applicationContext)
            .beginUniqueWork(
                LibraryIndexScheduler.CORE_UPDATE_WORK_ID,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request,
            )
            .enqueue()
    }

    private fun updateMissingCoresCardCount(missing: List<MissingCoreInfo>) {
        if (isCoreUpdateActiveNow) {
            _missingCoresCardCount.value = 0
            return
        }
        val dismissedHome = MissingCoresPrefs.getDismissedHomeCardCores(applicationContext)
        val hasUndismissed = missing.any { it.coreID.coreName !in dismissedHome }
        _missingCoresCardCount.value = if (hasUndismissed) missing.size else 0
    }

    private fun refreshCorePrompts(
        triggerDialog: Boolean,
        fetchManifestIfNeeded: Boolean,
        forceRefreshManifest: Boolean = false,
        checkCoreUpdatesIfDue: Boolean,
    ) {
        viewModelScope.launch {
            var fetchedManifest: CoreUpdateManifest? = null
            var networkFetchedManifest: CoreUpdateManifest? = null
            var manifestError: String? = null

            val initialMissing =
                MissingCores.find(
                    context = applicationContext,
                    retrogradeDatabase = retrogradeDb,
                    coresSelection = coresSelection,
                    directoriesManager = directoriesManager,
                    manifest = null,
                )
            val stillMissingNames = initialMissing.map { it.coreID.coreName }.toSet()
            MissingCoresPrefs.pruneDismissedDialogCores(applicationContext, stillMissingNames)
            MissingCoresPrefs.pruneDismissedHomeCardCores(applicationContext, stillMissingNames)

            val dismissedDialog = MissingCoresPrefs.getDismissedDialogCores(applicationContext)
            val shouldShowDialogForMissing =
                triggerDialog && initialMissing.any { it.coreID.coreName !in dismissedDialog }

            if (fetchManifestIfNeeded && coreUpdater.supportsInAppUpdates() && (shouldShowDialogForMissing || forceRefreshManifest)) {
                val cachedManifest =
                    CoreUpdateStorage.loadCachedManifest(applicationContext, directoriesManager)?.first
                if (cachedManifest != null && !forceRefreshManifest) {
                    fetchedManifest = cachedManifest
                } else {
                    val manifestFetch =
                        viewModelScope.async {
                            runCatching { coreUpdater.fetchUpdateManifest(applicationContext) }
                        }
                    val result =
                        if (forceRefreshManifest) {
                            manifestFetch.await()
                        } else {
                            withTimeoutOrNull(MANIFEST_WAIT_MS) { manifestFetch.await() }
                        }
                    fetchedManifest = result?.getOrNull()
                    networkFetchedManifest = fetchedManifest
                    result?.exceptionOrNull()?.let { error ->
                        Timber.w(error, "Failed to fetch manifest for missing cores dialog")
                        manifestError = CoreDownloadMessages.messageForThrowable(applicationContext, error)
                    }
                }
            }

            val missing =
                if (fetchedManifest != null) {
                    MissingCores.find(
                        context = applicationContext,
                        retrogradeDatabase = retrogradeDb,
                        coresSelection = coresSelection,
                        directoriesManager = directoriesManager,
                        manifest = fetchedManifest,
                    )
                } else {
                    initialMissing
                }

            cachedMissingCores = missing
            updateMissingCoresCardCount(missing)

            if (missing.isEmpty()) {
                _missingCoresDialogState.value = MissingCoresDialogState()
            } else {
                val currentDialog = _missingCoresDialogState.value
                val wantsDialog =
                    shouldShowDialogForMissing || (currentDialog.visible && !forceRefreshManifest) || forceRefreshManifest
                if (wantsDialog && isCoreUpdateActiveNow && trackedCoreWorkIds.any { it !in userInitiatedCoreWorkIds }) {
                    hidDialogForActiveWork = true
                }
                val shouldBeVisible =
                    !isScanRunningNow &&
                        !isCoreUpdateActiveNow &&
                        wantsDialog
                _missingCoresDialogState.value =
                    MissingCoresDialogState(
                        missingCores = missing,
                        manifestError = if (fetchedManifest != null) null else (manifestError ?: currentDialog.manifestError),
                        visible = shouldBeVisible,
                    )
            }

            if (checkCoreUpdatesIfDue) {
                refreshCoreUpdatesCardInternal(prefetchedManifest = networkFetchedManifest, allowNetwork = true)
            } else {
                refreshCoreUpdatesCardInternal(prefetchedManifest = null, allowNetwork = false)
            }
        }
    }

    private suspend fun refreshCoreUpdatesCardInternal(
        prefetchedManifest: CoreUpdateManifest?,
        allowNetwork: Boolean,
    ) {
        if (isTV || !coreUpdater.supportsInAppUpdates()) {
            _coreUpdatesCardCount.value = 0
            return
        }
        if (!settingsManager.autoCheckCoreUpdates()) {
            _coreUpdatesCardCount.value = 0
            return
        }

        val appVersionCode = CoreUpdateStorage.resolveAppVersionCode(applicationContext)
        val shouldFetch =
            allowNetwork &&
                !coreUpdateCheckAttemptedThisSession &&
                MissingCoresPrefs.shouldCheckCoreUpdates(applicationContext, appVersionCode)

        val manifest =
            when {
                shouldFetch -> {
                    coreUpdateCheckAttemptedThisSession = true
                    try {
                        val loaded = prefetchedManifest ?: coreUpdater.fetchUpdateManifest(applicationContext)
                        if (loaded != null) {
                            MissingCoresPrefs.recordCoreUpdateCheck(applicationContext, appVersionCode)
                        }
                        loaded
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Timber.w(e, "Failed periodic core update check")
                        CoreUpdateStorage.loadCachedManifest(applicationContext, directoriesManager)?.first
                    }
                }
                else -> prefetchedManifest ?: CoreUpdateStorage.loadCachedManifest(applicationContext, directoriesManager)?.first
            }

        if (manifest == null) {
            _coreUpdatesCardCount.value = 0
            return
        }

        val releaseKey = manifest.baseUrl.ifBlank { manifest.generatedAt }
        currentCoreUpdateReleaseKey = releaseKey
        if (releaseKey.isNotBlank() && releaseKey == MissingCoresPrefs.getDismissedCoreUpdateRelease(applicationContext)) {
            _coreUpdatesCardCount.value = 0
            return
        }

        val updateCount =
            withContext(Dispatchers.IO) {
                val abi = CoreUpdater.resolveProcessAbi()
                val installedCores =
                    GameSystem.all()
                        .flatMap { CoresSelection.supportedCoreConfigs(it) }
                        .map { it.coreID }
                        .distinct()
                var count = 0
                for (coreID in installedCores) {
                    val artifact = manifest.cores[coreID.coreName]?.abis?.get(abi) ?: continue
                    val downloaded = CoreUpdater.findDownloadedLibrary(directoriesManager, coreID)
                    val bundled = if (downloaded == null) CoreUpdater.findBundledLibrary(applicationContext, coreID) else null
                    val installedSha =
                        when {
                            downloaded != null ->
                                CoreUpdateStorage.resolveDownloadedSha256(applicationContext, directoriesManager, coreID, downloaded)
                            bundled != null ->
                                CoreUpdateStorage.resolveBundledSha256(applicationContext, coreID, bundled)
                            else -> null
                        } ?: continue
                    if (CoreUpdateStorage.isCoreUpdateAvailable(installedSha, artifact)) {
                        count++
                    }
                }
                count
            }
        _coreUpdatesCardCount.value = updateCount
    }

    private fun buildStateFlow(): StateFlow<UiState> {
        val combinedFlows =
            combine(
                currentRouteFlow,
                saveSyncEnabledFlow,
                combine(operationInProgressFlow, gameBlockingOperationInProgressFlow) { any, blocking -> any to blocking },
                searchQueryFlow,
                libraryStepFlow,
            ) { currentRoute, saveSyncEnabled, ops, searchQuery, libraryStep ->
                UiState(
                    operationInProgress = ops.first,
                    gameBlockingOperationInProgress = ops.second,
                    libraryStep = libraryStep,
                    saveSyncEnabled = saveSyncEnabled,
                    displaySearch = currentRoute == MainRoute.SEARCH,
                    searchQuery = searchQuery,
                )
            }

        return combinedFlows
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Lazily,
                initialValue = UiState(),
            )
    }

    fun checkForUpdatesOnStartup() {
        if (startupUpdateCheckStarted) return
        startupUpdateCheckStarted = true

        if (BuildConfig.DEBUG || BuildConfig.FLAVOR_brand != "alpha") return

        viewModelScope.launch {
            if (!settingsManager.autoCheckUpdates()) return@launch
            val result = appUpdateChecker.checkForUpdates(BuildConfig.VERSION_NAME, isManual = false)
            if (result is AppUpdateCheckResult.UpdateAvailable) {
                _availableUpdate.value = result.update
            }
        }
    }

    fun checkForUpdatesManual(onFeedback: (UpdateCheckFeedback) -> Unit) {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            try {
                when (
                    val result =
                        appUpdateChecker.checkForUpdates(BuildConfig.VERSION_NAME, isManual = true)
                ) {
                    is AppUpdateCheckResult.UpdateAvailable -> {
                        _availableUpdate.value = result.update
                    }
                    AppUpdateCheckResult.UpToDate -> {
                        onFeedback(UpdateCheckFeedback.UpToDate)
                    }
                    AppUpdateCheckResult.NoReleasesFound -> {
                        onFeedback(UpdateCheckFeedback.NoReleasesFound)
                    }
                    is AppUpdateCheckResult.Error -> {
                        onFeedback(UpdateCheckFeedback.Error(result.message))
                    }
                }
            } finally {
                _isCheckingUpdates.value = false
            }
        }
    }

    fun skipAvailableUpdate() {
        _availableUpdate.value?.let { update ->
            appUpdateChecker.skipVersion(update.tagName)
        }
        _availableUpdate.value = null
    }

    fun dismissAvailableUpdate() {
        _availableUpdate.value = null
    }

    fun changeRoute(currentRoute: MainRoute) {
        val current = saveSyncManager.isSupported() && saveSyncManager.isConfigured()
        saveSyncEnabledFlow.value = current

        currentRouteFlow.value = currentRoute
    }

    fun changeQueryString(newSearchQuery: String) {
        searchQueryFlow.value = newSearchQuery
    }

    private companion object {
        const val MANIFEST_WAIT_MS = 5_000L
    }
}
