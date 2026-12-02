package com.swordfish.lemuroid.app.mobile.feature.settings.bios

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.bios.Bios
import com.swordfish.lemuroid.lib.bios.BiosManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

class BiosSettingsViewModel(private val biosManager: BiosManager) : ViewModel() {
    class Factory
        @Inject
        constructor(private val biosManager: BiosManager) : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BiosSettingsViewModel(biosManager) as T
            }
        }

    data class UiState(
        val detected: List<Bios> = emptyList(),
        val notDetected: List<Bios> = emptyList(),
        val isImporting: Boolean = false,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        refreshBiosInfo()
    }

    fun refreshBiosInfo() {
        viewModelScope.launch {
            val info = biosManager.getBiosInfoAsync()
            _uiState.value =
                _uiState.value.copy(
                    detected = info.detected,
                    notDetected = info.notDetected,
                )
        }
    }

    fun importBiosUris(
        context: Context,
        uris: List<Uri>,
        onComplete: (List<Bios>) -> Unit,
    ) {
        if (uris.isEmpty() || _uiState.value.isImporting) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isImporting = true)
            val imported = biosManager.importBiosFromUris(context.applicationContext, uris)
            val info = biosManager.getBiosInfoAsync()
            _uiState.value =
                UiState(
                    detected = info.detected,
                    notDetected = info.notDetected,
                    isImporting = false,
                )
            onComplete(imported)
        }
    }

    companion object {
        fun formatImportMessage(
            context: Context,
            imported: List<Bios>,
        ): String {
            return when (imported.size) {
                0 -> context.getString(R.string.settings_bios_import_none_found)
                1 -> context.getString(R.string.settings_bios_import_success_single, imported.first().description)
                else -> context.getString(R.string.settings_bios_import_success_multiple, imported.size)
            }
        }
    }
}
