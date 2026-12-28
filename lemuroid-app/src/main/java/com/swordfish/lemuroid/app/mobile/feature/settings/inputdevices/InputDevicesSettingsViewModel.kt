package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.content.Context
import android.view.InputDevice
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerInputMath
import com.swordfish.lemuroid.app.shared.input.GamepadComboMapping
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.app.shared.input.hasGamePadSignal
import com.swordfish.lemuroid.app.shared.input.lemuroiddevice.getLemuroidInputDevice
import com.swordfish.lemuroid.app.shared.settings.GameShortcut
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcut
import com.swordfish.lemuroid.common.kotlin.reverseLookup
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class InputDevicesSettingsViewModel(
    appContext: Context,
    private val inputDeviceManager: InputDeviceManager,
) : ViewModel() {
    class Factory(
        val appContext: Context,
        val inputDeviceManager: InputDeviceManager,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InputDevicesSettingsViewModel(appContext, inputDeviceManager) as T
        }
    }

    data class DeviceView(
        val name: String,
        val key: String,
        val enabledByDefault: Boolean,
    )

    data class BindingsView(
        val keys: Map<RetroKey, InputKey> = emptyMap(),
        val shortcuts: List<GameShortcut> = emptyList(),
        val uiShortcuts: List<UiNavigationShortcut> = emptyList(),
        val combos: List<GamepadComboMapping> = emptyList(),
        val javaPhoneKeys: Map<RetroKey, InputKey> = emptyMap(),
    )

    data class State(
        val devices: List<DeviceView> = emptyList(),
        val bindings: Map<InputDevice, BindingsView> = emptyMap(),
        val isLoaded: Boolean = false,
    )

    private val touchControllerSettingsManager =
        TouchControllerSettingsManager(SharedPreferencesHelper.getSharedPreferences(appContext))

    private val _hudComboTemplates =
        MutableStateFlow<List<TouchControllerSettingsManager.SavedHudComboTemplate>>(emptyList())
    val hudComboTemplates: StateFlow<List<TouchControllerSettingsManager.SavedHudComboTemplate>> =
        _hudComboTemplates.asStateFlow()

    val uiState =
        initializeState(appContext)
            .stateIn(viewModelScope, started = SharingStarted.Lazily, State())

    init {
        refreshHudComboTemplates()
    }

    fun refreshHudComboTemplates() {
        viewModelScope.launch {
            val loaded =
                withContext(Dispatchers.IO) {
                    touchControllerSettingsManager.readAllSavedComboTemplates()
                        .filter { template ->
                            GamepadComboMapping.normalizeGamepadComboOutputKeys(
                                template.config.memberKeys,
                                template.config.isTurboEnabled,
                            ).isNotEmpty()
                        }
                }
            _hudComboTemplates.value = loaded
        }
    }

    fun saveComboMapping(
        device: InputDevice,
        mapping: GamepadComboMapping,
        clearConflicts: Boolean,
    ) {
        viewModelScope.launch {
            inputDeviceManager.assignComboInputKeyWithOverride(
                inputDevice = device,
                mapping = mapping,
                inputKey = InputKey(mapping.inputKeyCode),
                clearConflicts = clearConflicts,
            )
        }
    }

    fun deleteComboMapping(
        device: InputDevice,
        comboId: String,
    ) {
        viewModelScope.launch {
            inputDeviceManager.deleteComboMapping(device, comboId)
        }
    }

    fun resetAllBindings() {
        viewModelScope.launch {
            inputDeviceManager.resetAllBindings()
        }
    }

    private fun initializeState(context: Context): Flow<State> {
        val devicesViews = getEnabledDevicesViews(context)
        val bindingsViews = getDevicesBindingViews()
        return combine(devicesViews, bindingsViews) { devices, bindings -> State(devices, bindings, isLoaded = true) }
    }

    private fun getEnabledDevicesViews(context: Context): Flow<List<DeviceView>> {
        return inputDeviceManager.getDistinctGamePadsObservable()
            .map { devices -> devices.map { buildDeviceView(context, it) } }
    }

    private fun buildDeviceView(
        context: Context,
        device: InputDevice,
    ): DeviceView {
        return DeviceView(
            device.name,
            InputDeviceManager.computeEnabledGamePadPreference(device),
            device.getLemuroidInputDevice().isEnabledByDefault(context),
        )
    }

    private fun getDevicesBindingViews(): Flow<Map<InputDevice, BindingsView>> {
        val devicesFlow = inputDeviceManager.getEnabledInputsObservable()
        val bindingsFlow =
            combine(
                inputDeviceManager.getInputBindingsObservable(),
                inputDeviceManager.getJavaPhoneKeysObservable(),
                ::Pair,
            )
        val shortcutsFlow = inputDeviceManager.getGameShortcutsObservable()
        val uiShortcutsFlow = inputDeviceManager.getUiNavigationShortcutsObservable()
        val combosFlow = inputDeviceManager.getComboMappingsObservable()

        return combine(devicesFlow, bindingsFlow, shortcutsFlow, uiShortcutsFlow, combosFlow) {
                devices, (allBindings, allJavaPhoneKeys), allShortcuts, allUiShortcuts, allCombos ->
            devices.associateWith { device ->
                val shortcuts =
                    allShortcuts[device]?.filter {
                        it.type in device.getLemuroidInputDevice().getSupportedShortcuts()
                    } ?: emptyList()
                val uiShortcuts =
                    if (ControllerInputMath.isGamepadOrJoystick(device.sources) || device.hasGamePadSignal()) {
                        allUiShortcuts.entries
                            .firstOrNull { it.key.descriptor == device.descriptor }
                            ?.value
                            ?: emptyList()
                    } else {
                        emptyList()
                    }
                val combos =
                    allCombos.entries
                        .firstOrNull { it.key.descriptor == device.descriptor }
                        ?.value
                        ?: emptyList()
                val keys = allBindings(device).reverseLookup()

                val javaPhoneKeys = allJavaPhoneKeys(device).reverseLookup()

                BindingsView(keys, shortcuts, uiShortcuts, combos, javaPhoneKeys)
            }
        }
    }
}
