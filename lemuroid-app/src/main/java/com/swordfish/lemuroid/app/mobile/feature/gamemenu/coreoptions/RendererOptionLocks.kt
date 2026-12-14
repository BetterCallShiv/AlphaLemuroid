package com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions

import android.content.Context
import android.content.SharedPreferences
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuActivity
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.coreoptions.RendererOnlyOptions
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.lib.core.CoreVariablesManager

fun menuDefaultGraphicsApi(
    context: Context,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    scope: SettingsScope,
): String =
    if (scope == SettingsScope.GLOBAL) {
        GameProfileConfig.GRAPHICS_API_OPENGL
    } else {
        VulkanCoreRegistry.defaultGraphicsApi(context, gameMenuRequest.coreConfig.coreID)
    }

fun isVulkanSelectedForMenu(
    context: Context,
    prefs: SharedPreferences,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    scope: SettingsScope,
): Boolean {
    val graphicsApi =
        GameProfileConfig.resolveDisplay(
            prefs,
            scope,
            gameMenuRequest.game.id,
            gameMenuRequest.game.systemId,
            SettingsManager.globalDisplayKeys(context),
            menuDefaultGraphicsApi(context, gameMenuRequest, scope),
        ).graphicsApi
    return graphicsApi == GameProfileConfig.GRAPHICS_API_VULKAN
}

fun rendererOptionLocks(
    context: Context,
    prefs: SharedPreferences,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    scope: SettingsScope,
): Map<String, Set<RendererOnlyOptions.Renderer>> {
    val coreId = gameMenuRequest.coreConfig.coreID
    val vulkan =
        isVulkanSelectedForMenu(context, prefs, gameMenuRequest, scope) &&
            VulkanCoreRegistry.isSettingVisible(context, coreId)
    val systemId = gameMenuRequest.game.systemId
    val gameId = gameMenuRequest.game.id
    val systemDefaults = gameMenuRequest.coreConfig.defaultSettings.associate { it.key to it.value }
    val coreValues =
        gameMenuRequest.allCoreOptions.associate { it.variable.key to it.variable.value } +
            (gameMenuRequest.coreOptions + gameMenuRequest.advancedCoreOptions)
                .associate { it.getKey() to it.getCurrentValue() }
    return RendererOnlyOptions.lockedOptions(coreId, vulkan) { key ->
        val scopedKey = CoreVariablesManager.computeSharedPreferenceKey(key, systemId, gameId, scope)
        val systemKey = CoreVariablesManager.computeSharedPreferenceKey(key, systemId)
        readCoreValue(prefs, scopedKey)
            ?: (if (scope == SettingsScope.GAME) readCoreValue(prefs, systemKey) else null)
            ?: systemDefaults[key]
            ?: coreValues[key]?.takeIf { it.isNotEmpty() }
    }
}

private fun readCoreValue(
    prefs: SharedPreferences,
    prefKey: String,
): String? =
    when (val value = prefs.all[prefKey]) {
        is Boolean -> if (value) "enabled" else "disabled"
        is String -> value
        else -> null
    }
