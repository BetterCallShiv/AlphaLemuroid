package com.swordfish.lemuroid.lib.library

import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.core.CoreVariable
import java.io.Serializable

enum class SaveStateSupportMode {
    SUPPORTED,
    RUNTIME_PROBED,
    UNSUPPORTED,
}

data class SystemCoreConfig(
    val coreID: CoreID,
    val controllerConfigs: HashMap<Int, ArrayList<ControllerConfig>>,
    val exposedSettings: List<ExposedSetting> = listOf(),
    val exposedAdvancedSettings: List<ExposedSetting> = listOf(),
    val defaultSettings: List<CoreVariable> = listOf(),
    val statesSupported: Boolean = true,
    val rumbleSupported: Boolean = false,
    val requiredBIOSFiles: List<String> = listOf(),
    val regionalBIOSFiles: Map<String, String> = mapOf(),
    val alternativeBIOSFiles: List<List<String>> = listOf(),
    val statesVersion: Int = 0,
    val supportsLibretroVFS: Boolean = false,
    val skipDuplicateFrames: Boolean = true,
    val supportedOnlyArchitectures: Set<String>? = null,
    val supportsMicrophone: Boolean = false,
    val saveStateSupportMode: SaveStateSupportMode =
        if (statesSupported) SaveStateSupportMode.SUPPORTED else SaveStateSupportMode.UNSUPPORTED,
    val autoSaveSupported: Boolean = statesSupported,
    val backgroundAutoSaveSupported: Boolean = autoSaveSupported,
    val rewindSupported: Boolean = statesSupported,
    val fixedSettings: List<CoreVariable> = listOf(),
    val hiddenOptionPrefixes: List<String> = listOf(),
    val coreMessagesSupported: Boolean = false,
    val motionSensorsSupported: Boolean = false,
    val multiTouchSupported: Boolean = false,
) : Serializable {
    fun isOptionHidden(key: String): Boolean =
        fixedSettings.any { it.key == key } || hiddenOptionPrefixes.any { key.startsWith(it) }
}
