package com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions

import android.content.Context
import android.content.SharedPreferences
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuActivity
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.LemuroidCoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.RendererOnlyOptions
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.GpuDriverSupport
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemCoreConfig

fun defaultGraphicsApiForScope(
    context: Context,
    coreId: CoreID,
    scope: SettingsScope,
    driverKey: String,
): String =
    if (scope == SettingsScope.GLOBAL) {
        GameProfileConfig.GRAPHICS_API_OPENGL
    } else {
        VulkanCoreRegistry.defaultGraphicsApi(context, coreId, driverKey)
    }

fun menuDefaultGraphicsApi(
    context: Context,
    prefs: SharedPreferences,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    scope: SettingsScope,
): String {
    val game = gameMenuRequest.game
    val driverKey = GpuDriverSupport.driverKeyForScope(context, prefs, scope, game.id, game.systemId)
    return defaultGraphicsApiForScope(context, gameMenuRequest.coreConfig.coreID, scope, driverKey)
}

fun isVulkanSelectedForScope(
    context: Context,
    prefs: SharedPreferences,
    systemId: String,
    coreId: CoreID,
    gameId: Int?,
    scope: SettingsScope,
): Boolean {
    if (VulkanCoreRegistry.isVulkanOnly(coreId)) return true
    val driverKey = GpuDriverSupport.driverKeyForScope(context, prefs, scope, gameId, systemId)
    val graphicsApi =
        GameProfileConfig.resolveDisplay(
            prefs,
            scope,
            gameId,
            systemId,
            SettingsManager.globalDisplayKeys(context),
            defaultGraphicsApiForScope(context, coreId, scope, driverKey),
        ).graphicsApi
    return graphicsApi == GameProfileConfig.GRAPHICS_API_VULKAN
}

fun isVulkanSelectedForMenu(
    context: Context,
    prefs: SharedPreferences,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    scope: SettingsScope,
): Boolean =
    isVulkanSelectedForScope(
        context = context,
        prefs = prefs,
        systemId = gameMenuRequest.game.systemId,
        coreId = gameMenuRequest.coreConfig.coreID,
        gameId = gameMenuRequest.game.id,
        scope = scope,
    )

fun rendererOptionLocksForCore(
    context: Context,
    prefs: SharedPreferences,
    systemId: String,
    coreConfig: SystemCoreConfig,
    gameId: Int?,
    scope: SettingsScope,
    curatedOptions: List<LemuroidCoreOption>,
    allCoreOptions: List<CoreOption>,
    driverKey: String,
): Map<String, Set<RendererOnlyOptions.Renderer>> {
    val coreId = coreConfig.coreID
    val vulkan =
        isVulkanSelectedForScope(context, prefs, systemId, coreId, gameId, scope) &&
            VulkanCoreRegistry.isSettingVisible(context, coreId, driverKey) &&
            VulkanDeviceState.cachedProbeAvailable(context, driverKey) != false &&
            !VulkanDeviceState.isBlocked(context, coreId, driverKey)
    val systemDefaults = coreConfig.defaultSettings.associate { it.key to it.value }
    val coreValues =
        allCoreOptions.associate { it.variable.key to it.variable.value } +
            curatedOptions.associate { it.getKey() to it.getCurrentValue() }
    return RendererOnlyOptions.lockedOptions(coreId, vulkan) { key ->
        val scopedKey = CoreVariablesManager.computeSharedPreferenceKey(key, systemId, gameId, scope)
        val systemKey = CoreVariablesManager.computeSharedPreferenceKey(key, systemId)
        readCoreOptionValue(prefs, scopedKey)
            ?: (if (scope == SettingsScope.GAME) readCoreOptionValue(prefs, systemKey) else null)
            ?: systemDefaults[key]
            ?: coreValues[key]?.takeIf { it.isNotEmpty() }
    }
}

fun rendererOptionLocks(
    context: Context,
    prefs: SharedPreferences,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    scope: SettingsScope,
): Map<String, Set<RendererOnlyOptions.Renderer>> =
    rendererOptionLocksForCore(
        context = context,
        prefs = prefs,
        systemId = gameMenuRequest.game.systemId,
        coreConfig = gameMenuRequest.coreConfig,
        gameId = gameMenuRequest.game.id,
        scope = scope,
        curatedOptions = gameMenuRequest.coreOptions + gameMenuRequest.advancedCoreOptions,
        allCoreOptions = gameMenuRequest.allCoreOptions,
        driverKey = gameMenuRequest.activeGpuDriverKey,
    )

fun readCoreOptionValue(
    prefs: SharedPreferences,
    prefKey: String,
): String? =
    when (val value = prefs.all[prefKey]) {
        is Boolean -> if (value) "enabled" else "disabled"
        is String -> value
        else -> null
    }
