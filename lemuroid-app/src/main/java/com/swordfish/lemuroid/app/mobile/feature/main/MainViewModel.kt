package com.swordfish.lemuroid.app.mobile.feature.main

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.updater.AppUpdateCheckResult
import com.swordfish.lemuroid.lib.updater.AppUpdateChecker
import com.swordfish.lemuroid.lib.updater.AvailableAppUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UpdateCheckFeedback {
    data object UpToDate : UpdateCheckFeedback

    data object NoReleasesFound : UpdateCheckFeedback

    data class Error(val detail: String) : UpdateCheckFeedback
}

class MainViewModel(
    appContext: Context,
    private val saveSyncManager: SaveSyncManager,
    private val appUpdateChecker: AppUpdateChecker,
    private val settingsManager: SettingsManager,
) : ViewModel() {
    class Factory(
        private val appContext: Context,
        private val saveSyncManager: SaveSyncManager,
        private val appUpdateChecker: AppUpdateChecker,
        private val settingsManager: SettingsManager,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(appContext, saveSyncManager, appUpdateChecker, settingsManager) as T
        }
    }

    data class UiState(
        val operationInProgress: Boolean = false,
        val libraryStep: PendingOperationsMonitor.LibraryStep? = null,
        val saveSyncEnabled: Boolean = false,
        val displaySearch: Boolean = false,
        val searchQuery: String = "",
    )

    private val currentRouteFlow = MutableStateFlow(MainRoute.HOME)
    private val saveSyncEnabledFlow = MutableStateFlow(false)
    private val operationInProgressFlow = PendingOperationsMonitor(appContext).anyOperationInProgress()
    private val libraryStepFlow = PendingOperationsMonitor(appContext).currentLibraryStep()
    private val searchQueryFlow = MutableStateFlow("")
    private val _availableUpdate = MutableStateFlow<AvailableAppUpdate?>(null)
    val availableUpdate: StateFlow<AvailableAppUpdate?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private var startupUpdateCheckStarted = false

    val state = buildStateFlow()

    private fun buildStateFlow(): StateFlow<UiState> {
        val combinedFlows =
            combine(
                currentRouteFlow,
                saveSyncEnabledFlow,
                operationInProgressFlow,
                searchQueryFlow,
                libraryStepFlow,
            ) { currentRoute, saveSyncEnabled, operationInProgress, searchQuery, libraryStep ->
                UiState(
                    operationInProgress = operationInProgress,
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
}
