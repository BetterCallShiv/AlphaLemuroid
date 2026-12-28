package com.swordfish.lemuroid.app.shared.settings

import android.content.SharedPreferences

/**
 * 3-tier settings override resolver and storage helper supporting:
 * This Game (GAME) -> Console (SYSTEM) -> Global (GLOBAL).
 */
object GameProfileConfig {
    private const val DISPLAY_GAME_PREFIX = "profile_display_game_"
    private const val DISPLAY_SYSTEM_PREFIX = "profile_display_system_"
    private const val GAMEPLAY_GAME_PREFIX = "profile_gameplay_game_"
    private const val GAMEPLAY_SYSTEM_PREFIX = "profile_gameplay_system_"

    private const val FIELD_SHADER = "shader"
    private const val FIELD_HD_MODE = "hd_mode"
    private const val FIELD_CAS = "cas"
    private const val FIELD_ASPECT_RATIO = "aspect_ratio"
    private const val FIELD_SHOW_FPS = "show_fps"
    private const val FIELD_AVOID_CUTOUT = "avoid_cutout"
    private const val FIELD_GRAPHICS_API = "graphics_api"
    private const val FIELD_GPU_DRIVER = "gpu_driver"
    private const val FIELD_SCREEN_ROTATION = "screen_rotation"

    const val GRAPHICS_API_OPENGL = "opengl"
    const val GRAPHICS_API_VULKAN = "vulkan"
    const val GPU_DRIVER_SYSTEM = "system"
    const val SCREEN_ROTATION_AUTO = "auto"
    const val SCREEN_ROTATION_PORTRAIT = "portrait"
    const val SCREEN_ROTATION_LANDSCAPE = "landscape"
    const val SCREEN_ROTATION_REVERSE_LANDSCAPE = "reverse_landscape"

    private const val FIELD_FF_SPEED = "ff_speed"
    private const val FIELD_REWIND_ENABLED = "rewind_enabled"
    private const val FIELD_REWIND_SPEED = "rewind_speed"
    private const val FIELD_REWIND_MODE = "rewind_mode"

    private val DISPLAY_FIELDS =
        listOf(
            FIELD_SHADER,
            FIELD_HD_MODE,
            FIELD_CAS,
            FIELD_ASPECT_RATIO,
            FIELD_SHOW_FPS,
            FIELD_AVOID_CUTOUT,
            FIELD_GRAPHICS_API,
            FIELD_GPU_DRIVER,
            FIELD_SCREEN_ROTATION,
        )

    private val GAMEPLAY_FIELDS =
        listOf(
            FIELD_FF_SPEED,
            FIELD_REWIND_ENABLED,
            FIELD_REWIND_SPEED,
            FIELD_REWIND_MODE,
        )

    data class GlobalDisplayKeys(
        val shaderKey: String,
        val defaultShader: String,
        val hdModeKey: String,
        val casKey: String,
        val aspectRatioKey: String,
        val showFpsKey: String,
        val avoidCutoutKey: String,
        val graphicsApiKey: String,
        val gpuDriverKey: String = "",
        val screenRotationKey: String = "",
    )

    data class DisplayProfileValues(
        val shader: String,
        val hdMode: Boolean,
        val casSharpening: Boolean,
        val aspectRatioMode: String,
        val showFps: Boolean,
        val avoidDisplayCutout: Boolean,
        val graphicsApi: String = GRAPHICS_API_OPENGL,
        val gpuDriverId: String = GPU_DRIVER_SYSTEM,
        val screenRotation: String = SCREEN_ROTATION_AUTO,
    )

    data class GlobalGameplayKeys(
        val fastForwardSpeedKey: String,
        val rewindEnabledKey: String,
        val rewindSpeedKey: String,
        val rewindModeKey: String,
    )

    data class GameplayProfileValues(
        val fastForwardSpeed: Int,
        val rewindEnabled: Boolean,
        val rewindSpeed: Int,
        val rewindMode: String,
    )

    private fun displayPrefix(
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ): String? =
        when (scope) {
            SettingsScope.GAME -> gameId?.let { "$DISPLAY_GAME_PREFIX${it}_" }
            SettingsScope.SYSTEM -> systemId?.let { "$DISPLAY_SYSTEM_PREFIX${it}_" }
            SettingsScope.GLOBAL -> null
        }

    private fun gameplayPrefix(
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ): String? =
        when (scope) {
            SettingsScope.GAME -> gameId?.let { "$GAMEPLAY_GAME_PREFIX${it}_" }
            SettingsScope.SYSTEM -> systemId?.let { "$GAMEPLAY_SYSTEM_PREFIX${it}_" }
            SettingsScope.GLOBAL -> null
        }

    private fun scopedDisplayKey(
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        field: String,
        globalKey: String,
    ): String = displayPrefix(scope, gameId, systemId)?.let { "$it$field" } ?: globalKey

    private fun scopedGameplayKey(
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        field: String,
        globalKey: String,
    ): String = gameplayPrefix(scope, gameId, systemId)?.let { "$it$field" } ?: globalKey

    private fun readStringChain(
        prefs: SharedPreferences,
        keys: List<String>,
        defaultValue: String,
    ): String {
        for (key in keys) {
            if (prefs.contains(key)) {
                val value = runCatching { prefs.getString(key, null) }.getOrNull()
                if (!value.isNullOrBlank()) return value
            }
        }
        return defaultValue
    }

    private fun readBooleanChain(
        prefs: SharedPreferences,
        keys: List<String>,
        defaultValue: Boolean,
    ): Boolean {
        for (key in keys) {
            if (prefs.contains(key)) {
                return runCatching { prefs.getBoolean(key, defaultValue) }.getOrDefault(defaultValue)
            }
        }
        return defaultValue
    }

    private fun readIntOrStringIntChain(
        prefs: SharedPreferences,
        keys: List<String>,
        defaultValue: Int,
    ): Int {
        for (key in keys) {
            if (!prefs.contains(key)) continue
            val asInt = runCatching { prefs.getInt(key, Int.MIN_VALUE) }.getOrNull()
            if (asInt != null && asInt != Int.MIN_VALUE) return asInt
            val asStr = runCatching { prefs.getString(key, null) }.getOrNull()?.toIntOrNull()
            if (asStr != null) return asStr
        }
        return defaultValue
    }

    private fun scopesForRead(targetScope: SettingsScope): List<SettingsScope> =
        when (targetScope) {
            SettingsScope.GAME -> listOf(SettingsScope.GAME, SettingsScope.SYSTEM, SettingsScope.GLOBAL)
            SettingsScope.SYSTEM -> listOf(SettingsScope.SYSTEM, SettingsScope.GLOBAL)
            SettingsScope.GLOBAL -> listOf(SettingsScope.GLOBAL)
        }

    fun resolveDisplay(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKeys: GlobalDisplayKeys,
        defaultGraphicsApi: String = GRAPHICS_API_OPENGL,
    ): DisplayProfileValues {
        val tiers = scopesForRead(scope)
        val shaderKeys = tiers.map { scopedDisplayKey(it, gameId, systemId, FIELD_SHADER, globalKeys.shaderKey) }
        val hdModeKeys = tiers.map { scopedDisplayKey(it, gameId, systemId, FIELD_HD_MODE, globalKeys.hdModeKey) }
        val casKeys = tiers.map { scopedDisplayKey(it, gameId, systemId, FIELD_CAS, globalKeys.casKey) }
        val aspectKeys = tiers.map { scopedDisplayKey(it, gameId, systemId, FIELD_ASPECT_RATIO, globalKeys.aspectRatioKey) }
        val fpsKeys = tiers.map { scopedDisplayKey(it, gameId, systemId, FIELD_SHOW_FPS, globalKeys.showFpsKey) }
        val cutoutKeys = tiers.map { scopedDisplayKey(it, gameId, systemId, FIELD_AVOID_CUTOUT, globalKeys.avoidCutoutKey) }
        val graphicsApiKeys = tiers.map { scopedDisplayKey(it, gameId, systemId, FIELD_GRAPHICS_API, globalKeys.graphicsApiKey) }
        val gpuDriverKeys =
            tiers.mapNotNull { tier ->
                val key = scopedDisplayKey(tier, gameId, systemId, FIELD_GPU_DRIVER, globalKeys.gpuDriverKey)
                key.takeIf { it.isNotBlank() }
            }
        val screenRotationKeys =
            tiers.mapNotNull { tier ->
                val key = scopedDisplayKey(tier, gameId, systemId, FIELD_SCREEN_ROTATION, globalKeys.screenRotationKey)
                key.takeIf { it.isNotBlank() }
            }

        return DisplayProfileValues(
            shader = readStringChain(prefs, shaderKeys, globalKeys.defaultShader),
            hdMode = readBooleanChain(prefs, hdModeKeys, false),
            casSharpening = readBooleanChain(prefs, casKeys, false),
            aspectRatioMode = readStringChain(prefs, aspectKeys, "original"),
            showFps = readBooleanChain(prefs, fpsKeys, false),
            avoidDisplayCutout = readBooleanChain(prefs, cutoutKeys, true),
            graphicsApi = readStringChain(prefs, graphicsApiKeys, defaultGraphicsApi).takeIf { it == GRAPHICS_API_VULKAN } ?: GRAPHICS_API_OPENGL,
            gpuDriverId = readStringChain(prefs, gpuDriverKeys, GPU_DRIVER_SYSTEM),
            screenRotation = readStringChain(prefs, screenRotationKeys, SCREEN_ROTATION_AUTO),
        )
    }

    fun resolveGameplay(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKeys: GlobalGameplayKeys,
    ): GameplayProfileValues {
        val tiers = scopesForRead(scope)
        val ffKeys = tiers.map { scopedGameplayKey(it, gameId, systemId, FIELD_FF_SPEED, globalKeys.fastForwardSpeedKey) }
        val rewindEnKeys = tiers.map { scopedGameplayKey(it, gameId, systemId, FIELD_REWIND_ENABLED, globalKeys.rewindEnabledKey) }
        val rewindSpKeys = tiers.map { scopedGameplayKey(it, gameId, systemId, FIELD_REWIND_SPEED, globalKeys.rewindSpeedKey) }
        val rewindMdKeys = tiers.map { scopedGameplayKey(it, gameId, systemId, FIELD_REWIND_MODE, globalKeys.rewindModeKey) }

        return GameplayProfileValues(
            fastForwardSpeed = GameSpeed.normalize(readIntOrStringIntChain(prefs, ffKeys, GameSpeed.DEFAULT)),
            rewindEnabled = readBooleanChain(prefs, rewindEnKeys, false),
            rewindSpeed = readIntOrStringIntChain(prefs, rewindSpKeys, 1).coerceIn(1, 3),
            rewindMode = readStringChain(prefs, rewindMdKeys, "hold"),
        )
    }

    fun saveShader(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        value: String,
    ) {
        prefs.edit().putString(scopedDisplayKey(scope, gameId, systemId, FIELD_SHADER, globalKey), value).apply()
    }

    fun saveHdMode(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        enabled: Boolean,
    ) {
        prefs.edit().putBoolean(scopedDisplayKey(scope, gameId, systemId, FIELD_HD_MODE, globalKey), enabled).apply()
    }

    fun saveCas(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        value: Boolean,
    ) {
        prefs.edit().putBoolean(scopedDisplayKey(scope, gameId, systemId, FIELD_CAS, globalKey), value).apply()
    }

    fun saveAspectRatio(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        value: String,
    ) {
        prefs.edit().putString(scopedDisplayKey(scope, gameId, systemId, FIELD_ASPECT_RATIO, globalKey), value).apply()
    }

    fun saveShowFps(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        value: Boolean,
    ) {
        prefs.edit().putBoolean(scopedDisplayKey(scope, gameId, systemId, FIELD_SHOW_FPS, globalKey), value).apply()
    }

    fun saveAvoidCutout(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        value: Boolean,
    ) {
        prefs.edit().putBoolean(scopedDisplayKey(scope, gameId, systemId, FIELD_AVOID_CUTOUT, globalKey), value).apply()
    }

    fun saveScreenRotation(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        value: String,
    ) {
        prefs.edit().putString(scopedDisplayKey(scope, gameId, systemId, FIELD_SCREEN_ROTATION, globalKey), value).apply()
    }

    fun saveGraphicsApi(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        value: String,
        commit: Boolean = false,
    ) {
        val editor = prefs.edit().putString(scopedDisplayKey(scope, gameId, systemId, FIELD_GRAPHICS_API, globalKey), value)
        if (commit) editor.commit() else editor.apply()
    }

    fun saveGpuDriver(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        driverId: String,
        commit: Boolean = false,
    ) {
        val key = scopedDisplayKey(scope, gameId, systemId, FIELD_GPU_DRIVER, globalKey)
        if (key.isBlank()) return
        val normalized = driverId.ifBlank { GPU_DRIVER_SYSTEM }
        val editor = prefs.edit().putString(key, normalized)
        if (commit) editor.commit() else editor.apply()
    }

    fun saveFastForwardSpeed(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        speed: Int,
    ) {
        prefs.edit()
            .putInt(scopedGameplayKey(scope, gameId, systemId, FIELD_FF_SPEED, globalKey), GameSpeed.normalize(speed))
            .apply()
    }

    fun saveRewindEnabled(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        enabled: Boolean,
    ) {
        prefs.edit().putBoolean(scopedGameplayKey(scope, gameId, systemId, FIELD_REWIND_ENABLED, globalKey), enabled).apply()
    }

    fun saveRewindSpeed(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        speed: Int,
    ) {
        val key = scopedGameplayKey(scope, gameId, systemId, FIELD_REWIND_SPEED, globalKey)
        val clamped = speed.coerceIn(1, 3)
        // Global rewind speed uses String preference in SettingsManager; scoped overrides work identically via Int or String.
        if (scope == SettingsScope.GLOBAL) {
            prefs.edit().putString(key, clamped.toString()).apply()
        } else {
            prefs.edit().putInt(key, clamped).apply()
        }
    }

    fun saveRewindMode(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        mode: String,
    ) {
        prefs.edit().putString(scopedGameplayKey(scope, gameId, systemId, FIELD_REWIND_MODE, globalKey), mode).apply()
    }

    fun promoteDisplayToScope(
        prefs: SharedPreferences,
        targetScope: SettingsScope,
        systemId: String?,
        globalKeys: GlobalDisplayKeys,
        values: DisplayProfileValues,
    ) {
        prefs.edit().apply {
            putString(scopedDisplayKey(targetScope, null, systemId, FIELD_SHADER, globalKeys.shaderKey), values.shader)
            putBoolean(scopedDisplayKey(targetScope, null, systemId, FIELD_HD_MODE, globalKeys.hdModeKey), values.hdMode)
            putBoolean(scopedDisplayKey(targetScope, null, systemId, FIELD_CAS, globalKeys.casKey), values.casSharpening)
            putString(scopedDisplayKey(targetScope, null, systemId, FIELD_ASPECT_RATIO, globalKeys.aspectRatioKey), values.aspectRatioMode)
            putBoolean(scopedDisplayKey(targetScope, null, systemId, FIELD_SHOW_FPS, globalKeys.showFpsKey), values.showFps)
            putBoolean(scopedDisplayKey(targetScope, null, systemId, FIELD_AVOID_CUTOUT, globalKeys.avoidCutoutKey), values.avoidDisplayCutout)
            putString(scopedDisplayKey(targetScope, null, systemId, FIELD_GRAPHICS_API, globalKeys.graphicsApiKey), values.graphicsApi)
            val gpuDriverKey = scopedDisplayKey(targetScope, null, systemId, FIELD_GPU_DRIVER, globalKeys.gpuDriverKey)
            if (gpuDriverKey.isNotBlank()) {
                putString(gpuDriverKey, values.gpuDriverId.ifBlank { GPU_DRIVER_SYSTEM })
            }
            val screenRotationKey = scopedDisplayKey(targetScope, null, systemId, FIELD_SCREEN_ROTATION, globalKeys.screenRotationKey)
            if (screenRotationKey.isNotBlank()) {
                putString(screenRotationKey, values.screenRotation)
            }
        }.apply()
    }

    fun promoteGameplayToScope(
        prefs: SharedPreferences,
        targetScope: SettingsScope,
        systemId: String?,
        globalKeys: GlobalGameplayKeys,
        values: GameplayProfileValues,
    ) {
        val rewindSpeedKey = scopedGameplayKey(targetScope, null, systemId, FIELD_REWIND_SPEED, globalKeys.rewindSpeedKey)
        prefs.edit().apply {
            putInt(
                scopedGameplayKey(targetScope, null, systemId, FIELD_FF_SPEED, globalKeys.fastForwardSpeedKey),
                GameSpeed.normalize(values.fastForwardSpeed),
            )
            putBoolean(scopedGameplayKey(targetScope, null, systemId, FIELD_REWIND_ENABLED, globalKeys.rewindEnabledKey), values.rewindEnabled)
            if (targetScope == SettingsScope.GLOBAL) {
                putString(rewindSpeedKey, values.rewindSpeed.coerceIn(1, 3).toString())
            } else {
                putInt(rewindSpeedKey, values.rewindSpeed.coerceIn(1, 3))
            }
            putString(scopedGameplayKey(targetScope, null, systemId, FIELD_REWIND_MODE, globalKeys.rewindModeKey), values.rewindMode)
        }.apply()
    }

    fun clearDisplayOverrides(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ) {
        val prefix = displayPrefix(scope, gameId, systemId) ?: return
        prefs.edit().apply {
            DISPLAY_FIELDS.forEach { remove("$prefix$it") }
        }.apply()
    }

    fun clearGameplayOverrides(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ) {
        val prefix = gameplayPrefix(scope, gameId, systemId) ?: return
        prefs.edit().apply {
            GAMEPLAY_FIELDS.forEach { remove("$prefix$it") }
        }.apply()
    }

    fun hasAnyDisplayOverride(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ): Boolean {
        val prefix = displayPrefix(scope, gameId, systemId) ?: return false
        return DISPLAY_FIELDS.any { prefs.contains("$prefix$it") }
    }

    fun hasAnyGameplayOverride(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ): Boolean {
        val prefix = gameplayPrefix(scope, gameId, systemId) ?: return false
        return GAMEPLAY_FIELDS.any { prefs.contains("$prefix$it") }
    }

    fun activeDisplayScope(
        prefs: SharedPreferences,
        gameId: Int,
        systemId: String,
    ): SettingsScope =
        when {
            hasAnyDisplayOverride(prefs, SettingsScope.GAME, gameId, systemId) -> SettingsScope.GAME
            hasAnyDisplayOverride(prefs, SettingsScope.SYSTEM, gameId, systemId) -> SettingsScope.SYSTEM
            else -> SettingsScope.GLOBAL
        }

    fun activeGameplayScope(
        prefs: SharedPreferences,
        gameId: Int,
        systemId: String,
    ): SettingsScope =
        when {
            hasAnyGameplayOverride(prefs, SettingsScope.GAME, gameId, systemId) -> SettingsScope.GAME
            hasAnyGameplayOverride(prefs, SettingsScope.SYSTEM, gameId, systemId) -> SettingsScope.SYSTEM
            else -> SettingsScope.GLOBAL
        }

    fun hasFastForwardSpeedOverride(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ): Boolean {
        val prefix = gameplayPrefix(scope, gameId, systemId) ?: return false
        return prefs.contains("$prefix$FIELD_FF_SPEED")
    }

    fun clearFastForwardSpeedOverride(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ) {
        val prefix = gameplayPrefix(scope, gameId, systemId) ?: return
        prefs.edit().remove("$prefix$FIELD_FF_SPEED").apply()
    }

    fun clearRewindOverrides(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ) {
        val prefix = gameplayPrefix(scope, gameId, systemId) ?: return
        prefs.edit()
            .remove("$prefix$FIELD_REWIND_ENABLED")
            .remove("$prefix$FIELD_REWIND_SPEED")
            .remove("$prefix$FIELD_REWIND_MODE")
            .apply()
    }

    fun hasRewindOverride(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ): Boolean {
        val prefix = gameplayPrefix(scope, gameId, systemId) ?: return false
        return prefs.contains("$prefix$FIELD_REWIND_ENABLED") ||
            prefs.contains("$prefix$FIELD_REWIND_SPEED") ||
            prefs.contains("$prefix$FIELD_REWIND_MODE")
    }

    fun hasGraphicsApiOverride(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ): Boolean {
        val prefix = displayPrefix(scope, gameId, systemId) ?: return false
        return prefs.contains("$prefix$FIELD_GRAPHICS_API")
    }

    fun clearGraphicsApiOverride(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        commit: Boolean = false,
    ) {
        val prefix = displayPrefix(scope, gameId, systemId) ?: return
        val key = "$prefix$FIELD_GRAPHICS_API"
        if (prefs.contains(key)) {
            val editor = prefs.edit().remove(key)
            if (commit) editor.commit() else editor.apply()
        }
    }

    fun clearAllGraphicsApiOverrides(prefs: SharedPreferences) {
        val suffix = "_$FIELD_GRAPHICS_API"
        val toRemove =
            prefs.all.keys.filter { key ->
                (key.startsWith(DISPLAY_SYSTEM_PREFIX) || key.startsWith(DISPLAY_GAME_PREFIX)) &&
                    key.endsWith(suffix)
            }
        if (toRemove.isEmpty()) return
        val editor = prefs.edit()
        toRemove.forEach { editor.remove(it) }
        editor.commit()
    }

    fun findGamesWithGraphicsApiOverrides(prefs: SharedPreferences): Set<Int> {
        val suffix = "_$FIELD_GRAPHICS_API"
        val ids = LinkedHashSet<Int>()
        prefs.all.keys.forEach { key ->
            if (!key.startsWith(DISPLAY_GAME_PREFIX) || !key.endsWith(suffix)) return@forEach
            val idStr = key.removePrefix(DISPLAY_GAME_PREFIX).removeSuffix(suffix)
            idStr.toIntOrNull()?.let { ids.add(it) }
        }
        return ids
    }

    fun hasGpuDriverOverride(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ): Boolean {
        val prefix = displayPrefix(scope, gameId, systemId) ?: return false
        return prefs.contains("$prefix$FIELD_GPU_DRIVER")
    }

    fun clearGpuDriverOverride(
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
        commit: Boolean = false,
    ) {
        val prefix = displayPrefix(scope, gameId, systemId) ?: return
        val key = "$prefix$FIELD_GPU_DRIVER"
        if (prefs.contains(key)) {
            val editor = prefs.edit().remove(key)
            if (commit) editor.commit() else editor.apply()
        }
    }

    fun clearGpuDriverOverridesMatching(
        prefs: SharedPreferences,
        globalKey: String,
        deletedDriverId: String,
        commit: Boolean = true,
    ): Int {
        if (deletedDriverId.isBlank() || deletedDriverId == GPU_DRIVER_SYSTEM) return 0
        val suffix = "_$FIELD_GPU_DRIVER"
        val editor = prefs.edit()
        var affected = 0
        if (globalKey.isNotBlank() && prefs.getString(globalKey, null) == deletedDriverId) {
            editor.putString(globalKey, GPU_DRIVER_SYSTEM)
            affected++
        }
        prefs.all.forEach { (key, value) ->
            if ((key.startsWith(DISPLAY_SYSTEM_PREFIX) || key.startsWith(DISPLAY_GAME_PREFIX)) &&
                key.endsWith(suffix) &&
                value == deletedDriverId
            ) {
                editor.remove(key)
                affected++
            }
        }
        if (affected > 0) {
            if (commit) editor.commit() else editor.apply()
        }
        return affected
    }

    fun countGpuDriverReferences(
        prefs: SharedPreferences,
        globalKey: String,
        driverId: String,
    ): Int {
        if (driverId.isBlank() || driverId == GPU_DRIVER_SYSTEM) return 0
        val suffix = "_$FIELD_GPU_DRIVER"
        var count = 0
        if (globalKey.isNotBlank() && prefs.getString(globalKey, null) == driverId) {
            count++
        }
        prefs.all.forEach { (key, value) ->
            if ((key.startsWith(DISPLAY_SYSTEM_PREFIX) || key.startsWith(DISPLAY_GAME_PREFIX)) &&
                key.endsWith(suffix) &&
                value == driverId
            ) {
                count++
            }
        }
        return count
    }

    fun resetEffectiveGpuDriverToSystem(
        prefs: SharedPreferences,
        gameId: Int?,
        systemId: String?,
        globalKey: String,
        failingDriverId: String,
        commit: Boolean = true,
    ) {
        val gameKey = gameId?.let { "$DISPLAY_GAME_PREFIX${it}_$FIELD_GPU_DRIVER" }
        val systemKey = systemId?.let { "$DISPLAY_SYSTEM_PREFIX${it}_$FIELD_GPU_DRIVER" }
        val editor = prefs.edit()
        var clearedGame = false
        var clearedSystem = false

        if (gameKey != null && prefs.getString(gameKey, null) == failingDriverId) {
            editor.remove(gameKey)
            clearedGame = true
        }
        if (systemKey != null && prefs.getString(systemKey, null) == failingDriverId) {
            editor.remove(systemKey)
            clearedSystem = true
        }
        if (globalKey.isNotBlank() && prefs.getString(globalKey, null) == failingDriverId) {
            editor.putString(globalKey, GPU_DRIVER_SYSTEM)
        }
        if (commit) editor.commit() else editor.apply()

        val resolvedKeys =
            listOfNotNull(
                gameKey,
                systemKey,
                globalKey.takeIf { it.isNotBlank() },
            )
        val effective = readStringChain(prefs, resolvedKeys, GPU_DRIVER_SYSTEM)
        if (effective != GPU_DRIVER_SYSTEM) {
            val pinKey =
                when {
                    clearedGame && gameKey != null -> gameKey
                    clearedSystem && systemKey != null -> systemKey
                    gameKey != null -> gameKey
                    systemKey != null -> systemKey
                    globalKey.isNotBlank() -> globalKey
                    else -> null
                }
            if (pinKey != null) {
                val pinEditor = prefs.edit().putString(pinKey, GPU_DRIVER_SYSTEM)
                if (commit) pinEditor.commit() else pinEditor.apply()
            }
        }
    }
}
