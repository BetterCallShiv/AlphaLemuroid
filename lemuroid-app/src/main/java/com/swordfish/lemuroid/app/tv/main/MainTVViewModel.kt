package com.swordfish.lemuroid.app.tv.main

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.swordfish.lemuroid.app.mobile.feature.main.MissingCoresDialogState
import com.swordfish.lemuroid.app.shared.core.CoreDownloadMessages
import com.swordfish.lemuroid.app.shared.core.MissingCoresPrefs
import com.swordfish.lemuroid.app.shared.library.CoreUpdateWork
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.lib.core.CoreDownloadError
import com.swordfish.lemuroid.lib.core.CoreDownloadFailure
import com.swordfish.lemuroid.lib.core.CoreUpdateManifest
import com.swordfish.lemuroid.lib.core.CoreUpdateStorage
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.core.MissingCoreInfo
import com.swordfish.lemuroid.lib.core.MissingCores
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.findByName
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.UUID

class MainTVViewModel(
    appContext: Context,
    private val retrogradeDb: RetrogradeDatabase,
    private val coresSelection: CoresSelection,
    private val coreUpdater: CoreUpdater,
    private val directoriesManager: DirectoriesManager,
) : ViewModel() {
    class Factory(
        private val appContext: Context,
        private val retrogradeDb: RetrogradeDatabase,
        private val coresSelection: CoresSelection,
        private val coreUpdater: CoreUpdater,
        private val directoriesManager: DirectoriesManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainTVViewModel(
                appContext,
                retrogradeDb,
                coresSelection,
                coreUpdater,
                directoriesManager,
            ) as T
        }
    }

    private val applicationContext = appContext.applicationContext
    private val pendingOperationsMonitor = PendingOperationsMonitor(applicationContext)

    val inProgress: StateFlow<Boolean> =
        pendingOperationsMonitor
            .anyOperationInProgress()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Lazily,
                initialValue = false,
            )

    val libraryStep: StateFlow<PendingOperationsMonitor.LibraryStep?> =
        pendingOperationsMonitor
            .currentLibraryStep()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Lazily,
                initialValue = null,
            )

    private val _missingCoresDialogState = MutableStateFlow(MissingCoresDialogState())
    val missingCoresDialogState: StateFlow<MissingCoresDialogState> = _missingCoresDialogState.asStateFlow()

    private val _coreDownloadFailures = MutableStateFlow<List<CoreDownloadFailure>>(emptyList())
    val coreDownloadFailures: StateFlow<List<CoreDownloadFailure>> = _coreDownloadFailures.asStateFlow()

    private var cachedMissingCores: List<MissingCoreInfo> = emptyList()
    private var isScanRunningNow = false
    private var isCoreUpdateActiveNow = false
    private var hidDialogForActiveWork = false
    private var lastScanRunning: Boolean? = null
    private val trackedCoreWorkIds = LinkedHashSet<UUID>()
    private val userInitiatedCoreWorkIds = HashSet<UUID>()
    private var lastRequestedDownloadCores: List<CoreID> = emptyList()

    init {
        observeScanState()
        observeCoreUpdateWork()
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
                        refreshMissingCoresPrompt(
                            triggerDialog = true,
                            fetchManifestIfNeeded = true,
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
                        return@collect
                    }

                    val finishedTracked =
                        workInfos.filter { it.state.isFinished && it.id in trackedCoreWorkIds }
                    if (finishedTracked.isEmpty()) {
                        if (wasActive) {
                            val shouldTriggerDialog = hidDialogForActiveWork
                            hidDialogForActiveWork = false
                            refreshMissingCoresPrompt(
                                triggerDialog = shouldTriggerDialog,
                                fetchManifestIfNeeded = shouldTriggerDialog,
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

                    refreshMissingCoresPrompt(
                        triggerDialog = shouldTriggerDialog,
                        fetchManifestIfNeeded = shouldTriggerDialog,
                    )
                }
        }
    }

    fun refreshOnResume() {
        refreshMissingCoresPrompt(
            triggerDialog = false,
            fetchManifestIfNeeded = false,
        )
    }

    fun retryMissingCoresManifest() {
        refreshMissingCoresPrompt(
            triggerDialog = true,
            fetchManifestIfNeeded = true,
            forceRefreshManifest = true,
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
    }

    fun onMissingCoresLater() {
        val names = cachedMissingCores.map { it.coreID.coreName }
        MissingCoresPrefs.addDismissedDialogCores(applicationContext, names)
        _missingCoresDialogState.value = _missingCoresDialogState.value.copy(visible = false)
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
        WorkManager.getInstance(applicationContext)
            .beginUniqueWork(
                LibraryIndexScheduler.CORE_UPDATE_WORK_ID,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request,
            )
            .enqueue()
    }

    private fun refreshMissingCoresPrompt(
        triggerDialog: Boolean,
        fetchManifestIfNeeded: Boolean,
        forceRefreshManifest: Boolean = false,
    ) {
        viewModelScope.launch {
            var fetchedManifest: CoreUpdateManifest? = null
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
                    result?.exceptionOrNull()?.let { error ->
                        Timber.w(error, "Failed to fetch manifest for TV missing cores dialog")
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
        }
    }

    private companion object {
        const val MANIFEST_WAIT_MS = 5_000L
    }
}
