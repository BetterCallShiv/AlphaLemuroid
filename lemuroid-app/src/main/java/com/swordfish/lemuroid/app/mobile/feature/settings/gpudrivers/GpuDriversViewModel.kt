package com.swordfish.lemuroid.app.mobile.feature.settings.gpudrivers

import android.app.Application
import android.content.SharedPreferences
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.deviceVulkanVersion
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.GpuDriverSupport
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDriverProbeClient
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.vulkan.GpuDriverImportResult
import com.swordfish.lemuroid.lib.vulkan.GpuDriverManager
import com.swordfish.lemuroid.lib.vulkan.InstalledGpuDriver
import com.swordfish.libretrodroid.VulkanSupportInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GpuDriversViewModel(application: Application) : AndroidViewModel(application) {
    data class UiState(
        val isDeviceEligible: Boolean = false,
        val drivers: List<InstalledGpuDriver> = emptyList(),
        val selectedGlobalDriverId: String = GameProfileConfig.GPU_DRIVER_SYSTEM,
        val systemGpuName: String = "",
        val systemGpuDetail: String = "",
        val systemDriverShortLabel: String = "",
        val isImporting: Boolean = false,
        val isProbingSystem: Boolean = false,
        val testingDriverId: String? = null,
        val toastMessage: String? = null,
    )

    private val appContext = application.applicationContext
    private val manager = GpuDriverManager(appContext)
    private val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
    private val globalDriverKey = appContext.getString(R.string.pref_key_gpu_driver)

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val prefListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == null || changedKey == globalDriverKey) {
                refresh()
            }
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        refresh()
        probeSystemGpuIfNeeded()
    }

    override fun onCleared() {
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        super.onCleared()
    }

    private data class SystemGpuDisplay(
        val name: String,
        val detail: String,
        val shortLabel: String,
    )

    private data class RefreshSnapshot(
        val eligible: Boolean,
        val drivers: List<InstalledGpuDriver>,
        val selectedId: String,
        val systemGpu: SystemGpuDisplay,
    )

    fun refresh() {
        viewModelScope.launch {
            val snapshot =
                withContext(Dispatchers.IO) {
                    val eligible = GpuDriverSupport.isDeviceEligible(appContext)
                    val drivers = manager.listDrivers()
                    val selected =
                        prefs.getString(globalDriverKey, GameProfileConfig.GPU_DRIVER_SYSTEM)
                            ?.takeIf { id ->
                                id == GameProfileConfig.GPU_DRIVER_SYSTEM || drivers.any { it.id == id }
                            }
                            ?: GameProfileConfig.GPU_DRIVER_SYSTEM
                    RefreshSnapshot(
                        eligible = eligible,
                        drivers = drivers,
                        selectedId = selected,
                        systemGpu = buildSystemGpuDisplay(),
                    )
                }
            _uiState.update {
                it.copy(
                    isDeviceEligible = snapshot.eligible,
                    drivers = snapshot.drivers,
                    selectedGlobalDriverId = snapshot.selectedId,
                    systemGpuName = snapshot.systemGpu.name,
                    systemGpuDetail = snapshot.systemGpu.detail,
                    systemDriverShortLabel = snapshot.systemGpu.shortLabel,
                )
            }
        }
    }

    private fun probeSystemGpuIfNeeded() {
        viewModelScope.launch {
            val needsProbe =
                withContext(Dispatchers.IO) {
                    VulkanDeviceState.cachedProbeDriverInfo(appContext) == null
                }
            if (!needsProbe) return@launch
            _uiState.update { it.copy(isProbingSystem = true) }
            VulkanDriverProbeClient.probeDriver(appContext, null)
            _uiState.update { it.copy(isProbingSystem = false) }
            refresh()
        }
    }

    fun selectGlobalDriver(driverId: String) {
        GameProfileConfig.saveGpuDriver(
            prefs = prefs,
            scope = SettingsScope.GLOBAL,
            gameId = null,
            systemId = null,
            globalKey = globalDriverKey,
            driverId = driverId,
            commit = true,
        )
        _uiState.update { it.copy(selectedGlobalDriverId = driverId) }
    }

    fun importDriver(uri: Uri) {
        if (_uiState.value.isImporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            val result = withContext(Dispatchers.IO) { manager.importDriverZip(uri) }
            val message =
                when (result) {
                    is GpuDriverImportResult.Success ->
                        appContext.getString(R.string.settings_gpu_driver_import_success, result.driver.name)
                    is GpuDriverImportResult.Duplicate ->
                        appContext.getString(R.string.settings_gpu_driver_import_duplicate, result.existing.name)
                    is GpuDriverImportResult.InvalidArchive ->
                        appContext.getString(R.string.settings_gpu_driver_import_invalid, result.reason)
                    is GpuDriverImportResult.UnsupportedApi ->
                        appContext.getString(
                            R.string.settings_gpu_driver_import_unsupported_api,
                            result.minApi,
                            result.deviceApi,
                        )
                    is GpuDriverImportResult.UnsupportedBinary ->
                        appContext.getString(R.string.settings_gpu_driver_import_unsupported_binary, result.reason)
                    is GpuDriverImportResult.IoError ->
                        appContext.getString(R.string.settings_gpu_driver_import_error, result.message)
                }
            _uiState.update { it.copy(isImporting = false, toastMessage = message) }
            refresh()
        }
    }

    fun testDriver(driver: InstalledGpuDriver) {
        if (_uiState.value.testingDriverId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(testingDriverId = driver.id) }
            val outcome = VulkanDriverProbeClient.probeDriver(appContext, driver.id)
            val message =
                when (outcome) {
                    is VulkanDriverProbeClient.ProbeOutcome.Success -> {
                        val apiVer =
                            VulkanSupportInfo.versionName(
                                outcome.info.deviceApiVersion.takeIf { it > 0 }
                                    ?: outcome.info.effectiveApiVersion,
                            )
                        val label =
                            outcome.info.driverName.ifBlank { outcome.info.deviceName }.ifBlank { driver.name }
                        appContext.getString(R.string.settings_gpu_driver_test_passed, label, apiVer)
                    }
                    is VulkanDriverProbeClient.ProbeOutcome.Failed ->
                        appContext.getString(R.string.settings_gpu_driver_test_failed, outcome.reason)
                    VulkanDriverProbeClient.ProbeOutcome.Crashed ->
                        appContext.getString(R.string.settings_gpu_driver_test_crashed)
                    VulkanDriverProbeClient.ProbeOutcome.TimedOut ->
                        appContext.getString(R.string.settings_gpu_driver_test_timeout)
                }
            _uiState.update { it.copy(testingDriverId = null, toastMessage = message) }
            refresh()
        }
    }

    fun countDriverReferences(driverId: String): Int =
        GameProfileConfig.countGpuDriverReferences(prefs, globalDriverKey, driverId)

    fun deleteDriver(driver: InstalledGpuDriver) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                manager.deleteDriver(driver.id, prefs, globalDriverKey)
                VulkanDeviceState.clearDriverState(appContext, driver.cacheKey)
            }
            refresh()
        }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun buildSystemGpuDisplay(): SystemGpuDisplay {
        val cached = VulkanDeviceState.cachedProbeDriverInfo(appContext)
        if (cached != null && cached.available && cached.deviceName.isNotBlank()) {
            val api =
                (cached.deviceApiVersion?.takeIf { it > 0 } ?: cached.effectiveApiVersion)
                    ?.let { "Vulkan ${VulkanSupportInfo.versionName(it)}" }
            val detail =
                listOfNotNull(
                    api,
                    cached.driverName.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
            val shortLabel =
                listOfNotNull(
                    cached.deviceName,
                    api,
                ).joinToString(" · ")
            return SystemGpuDisplay(
                name = cached.deviceName,
                detail = detail,
                shortLabel = shortLabel,
            )
        }
        val sysVk = deviceVulkanVersion(appContext)
        val fallback =
            if (sysVk != null) {
                appContext.getString(R.string.settings_graphics_api_device_vulkan, "${sysVk.first}.${sysVk.second}")
            } else {
                appContext.getString(R.string.settings_gpu_driver_system)
            }
        return SystemGpuDisplay(name = fallback, detail = "", shortLabel = fallback)
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = GpuDriversViewModel(application) as T
    }
}
