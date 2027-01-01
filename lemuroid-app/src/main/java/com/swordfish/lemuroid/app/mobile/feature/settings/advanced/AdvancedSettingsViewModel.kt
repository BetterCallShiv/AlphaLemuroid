package com.swordfish.lemuroid.app.mobile.feature.settings.advanced

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.logging.DiagnosticsExporter
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.logging.LiveLogReader
import com.swordfish.lemuroid.lib.logging.LiveLogSnapshot
import com.swordfish.lemuroid.lib.storage.cache.CacheCleaner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdvancedSettingsViewModel(
    appContext: Context,
    private val settingsInteractor: SettingsInteractor,
) : ViewModel() {
    class Factory(
        private val appContext: Context,
        private val settingsInteractor: SettingsInteractor,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AdvancedSettingsViewModel(appContext, settingsInteractor) as T
        }
    }

    data class CacheState(
        val default: String,
        val values: List<String>,
        val displayNames: List<String>,
    )

    data class State(val cache: CacheState)

    sealed interface LoggingUiEvent {
        data class ShowToast(val message: String) : LoggingUiEvent

        data class LaunchShareIntent(val intent: Intent) : LoggingUiEvent
    }

    private val context = appContext.applicationContext

    val uiState =
        initializeState(context)
            .stateIn(viewModelScope, started = SharingStarted.Lazily, null)

    val loggingStatus: StateFlow<AppLoggingManager.LoggingStatus> = AppLoggingManager.statusFlow

    val liveLogs: StateFlow<LiveLogSnapshot> =
        LiveLogReader.observe(context)
            .stateIn(viewModelScope, started = SharingStarted.WhileSubscribed(5000L), LiveLogSnapshot())

    private val _isExportingLogs = MutableStateFlow(false)
    val isExportingLogs: StateFlow<Boolean> = _isExportingLogs.asStateFlow()

    private val _loggingEvents = MutableSharedFlow<LoggingUiEvent>(extraBufferCapacity = 8)
    val loggingEvents: SharedFlow<LoggingUiEvent> = _loggingEvents.asSharedFlow()

    init {
        AppLoggingManager.refreshStatus(context)
    }

    private fun initializeState(appContext: Context): Flow<State?> =
        flow {
            val supportedCacheValues = CacheCleaner.getSupportedCacheLimits()
            val default = CacheCleaner.getDefaultCacheLimit().toString()
            val displayNames = supportedCacheValues.map { getSizeLabel(appContext, it) }
            val values = supportedCacheValues.map { it.toString() }
            emit(State(CacheState(default, values, displayNames)))
        }

    private fun getSizeLabel(
        appContext: Context,
        size: Long,
    ): String {
        return Formatter.formatShortFileSize(appContext, size)
    }

    fun formatSize(bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

    fun refreshLoggingStatus() {
        AppLoggingManager.refreshStatus(context)
    }

    fun startLogging() {
        AppLoggingManager.setLoggingEnabled(context, true)
    }

    fun stopLogging() {
        AppLoggingManager.setLoggingEnabled(context, false)
    }

    fun toggleLogging() {
        AppLoggingManager.setLoggingEnabled(context, !AppLoggingManager.isLoggingEnabled())
    }

    fun setVerboseNativeLogging(enabled: Boolean) {
        AppLoggingManager.setVerboseNativeEnabled(context, enabled)
    }

    fun clearStoredLogs() {
        viewModelScope.launch {
            AppLoggingManager.clearAllLogs(context)
            _loggingEvents.emit(LoggingUiEvent.ShowToast(context.getString(R.string.logging_cleared_toast)))
        }
    }

    fun exportLogsToUri(
        uri: Uri,
        fileNameHint: String = DiagnosticsExporter.defaultZipFileName(),
    ) {
        if (_isExportingLogs.value) return
        viewModelScope.launch {
            _isExportingLogs.value = true
            try {
                val summary = DiagnosticsExporter.exportZipToUri(context, uri, fileNameHint)
                AppLoggingManager.refreshStatus(context)
                _loggingEvents.emit(
                    LoggingUiEvent.ShowToast(context.getString(R.string.logging_saved_toast, summary.fileName)),
                )
            } catch (t: Throwable) {
                _loggingEvents.emit(
                    LoggingUiEvent.ShowToast(
                        context.getString(R.string.logging_export_failed, t.message ?: context.getString(R.string.backup_unknown_error)),
                    ),
                )
            } finally {
                _isExportingLogs.value = false
            }
        }
    }

    fun shareLogs() {
        if (_isExportingLogs.value) return
        viewModelScope.launch {
            _isExportingLogs.value = true
            try {
                val (intent, _) = DiagnosticsExporter.createShareIntent(context)
                AppLoggingManager.refreshStatus(context)
                _loggingEvents.emit(LoggingUiEvent.LaunchShareIntent(intent))
            } catch (t: Throwable) {
                _loggingEvents.emit(
                    LoggingUiEvent.ShowToast(
                        context.getString(R.string.logging_export_failed, t.message ?: context.getString(R.string.backup_unknown_error)),
                    ),
                )
            } finally {
                _isExportingLogs.value = false
            }
        }
    }

    fun resetAllSettings() {
        settingsInteractor.resetAllSettings()
    }
}
