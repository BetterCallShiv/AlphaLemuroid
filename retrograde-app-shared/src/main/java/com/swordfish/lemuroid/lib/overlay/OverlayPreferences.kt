package com.swordfish.lemuroid.lib.overlay

import android.content.Context
import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OverlayScope {
    GAME,
    SYSTEM,
    GLOBAL,
}

data class OverlaySettings(
    val enabled: Boolean = true,
    val opacity: Float = DEFAULT_BEZEL_OPACITY,
    val effectOpacity: Float = DEFAULT_EFFECT_OPACITY,
    val scale: Float = DEFAULT_SCALE,
    val autoFitCutout: Boolean = true,
    val avoidDisplayCutout: Boolean = true,
    val hideBuiltInTouchControls: Boolean = true,
    val hideWhenGamepadConnected: Boolean = true,
    val showBezelWhenGamepadConnected: Boolean = true,
    val showOnTv: Boolean = true,
) {
    companion object {
        const val MIN_OPACITY = 0.1f
        const val MAX_OPACITY = 1.0f
        const val DEFAULT_BEZEL_OPACITY = 1.0f
        const val DEFAULT_EFFECT_OPACITY = 0.55f
        const val DEFAULT_INTERACTIVE_OPACITY = 1.0f
        const val MIN_SCALE = 0.5f
        const val MAX_SCALE = 1.5f
        const val DEFAULT_SCALE = 1.0f
    }
}

data class ResolvedOverlayStack(
    val touchOverlayId: String?,
    val bezelOverlayId: String?,
    val effectOverlayId: String?,
    val settings: OverlaySettings,
) {
    val activeIds: List<String>
        get() = listOfNotNull(touchOverlayId, bezelOverlayId, effectOverlayId)

    fun idForRole(role: OverlayKind): String? =
        when (role) {
            OverlayKind.INTERACTIVE -> touchOverlayId
            OverlayKind.BEZEL -> bezelOverlayId
            OverlayKind.EFFECT -> effectOverlayId
        }
}

class OverlayPreferences(
    private val sharedPreferences: SharedPreferences,
) {
    constructor(context: Context) : this(SharedPreferencesHelper.getSharedPreferences(context))

    fun needsLegacyMigration(): Boolean {
        return !sharedPreferences.getBoolean(KEY_LEGACY_MIGRATED, false)
    }

    fun collectLegacyOverlayIds(): Set<String> {
        val ids = HashSet<String>()
        sharedPreferences.getString(KEY_GLOBAL_OVERLAY, null)
            ?.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
            ?.let { ids.add(it) }
        sharedPreferences.all.forEach { (key, value) ->
            val raw = value as? String ?: return@forEach
            if ((key.startsWith(PREFIX_SYSTEM) || key.startsWith(PREFIX_GAME)) &&
                raw != SENTINEL_NONE &&
                raw.isNotBlank()
            ) {
                ids.add(raw)
            }
        }
        return ids
    }

    fun migrateLegacyIfNeeded(classify: (String) -> OverlayKind?) {
        if (sharedPreferences.getBoolean(KEY_LEGACY_MIGRATED, false)) return
        val editor = sharedPreferences.edit()
        var modified = false

        sharedPreferences.getString(KEY_GLOBAL_OVERLAY, null)?.let { legacyGlobal ->
            val id = legacyGlobal.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
            if (id != null) {
                val role = classify(id) ?: OverlayKind.BEZEL
                val targetKey = roleGlobalKey(role)
                if (!sharedPreferences.contains(targetKey)) {
                    editor.putString(targetKey, id)
                    modified = true
                }
            }
            editor.remove(KEY_GLOBAL_OVERLAY)
            modified = true
        }

        sharedPreferences.all.entries.toList().forEach { (key, value) ->
            val raw = value as? String ?: return@forEach
            when {
                key.startsWith(PREFIX_SYSTEM) -> {
                    val sys = key.removePrefix(PREFIX_SYSTEM)
                    val id = raw.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
                    if (id != null) {
                        val role = classify(id) ?: OverlayKind.BEZEL
                        val targetKey = roleSystemKey(role, sys)
                        if (!sharedPreferences.contains(targetKey)) {
                            editor.putString(targetKey, id)
                            modified = true
                        }
                    }
                    editor.remove(key)
                    modified = true
                }
                key.startsWith(PREFIX_GAME) -> {
                    val gameId = key.removePrefix(PREFIX_GAME).toIntOrNull()
                    if (gameId != null) {
                        if (raw == SENTINEL_NONE) {
                            OverlayKind.entries.forEach { role ->
                                val targetKey = roleGameKey(role, gameId)
                                if (!sharedPreferences.contains(targetKey)) {
                                    editor.putString(targetKey, SENTINEL_NONE)
                                }
                            }
                            modified = true
                        } else if (raw.isNotBlank()) {
                            val role = classify(raw) ?: OverlayKind.BEZEL
                            val targetKey = roleGameKey(role, gameId)
                            if (!sharedPreferences.contains(targetKey)) {
                                editor.putString(targetKey, raw)
                                modified = true
                            }
                        }
                    }
                    editor.remove(key)
                    modified = true
                }
            }
        }

        editor.putBoolean(KEY_LEGACY_MIGRATED, true)
        editor.apply()
        if (modified) {
            notifyChanged()
        }
    }

    fun resolveStackForGame(
        gameId: Int,
        systemId: String,
    ): ResolvedOverlayStack {
        val settings = getSettings()
        return ResolvedOverlayStack(
            touchOverlayId = resolveRoleForGame(OverlayKind.INTERACTIVE, gameId, systemId),
            bezelOverlayId = resolveRoleForGame(OverlayKind.BEZEL, gameId, systemId),
            effectOverlayId = resolveRoleForGame(OverlayKind.EFFECT, gameId, systemId),
            settings = settings,
        )
    }

    private fun resolveRoleForGame(
        role: OverlayKind,
        gameId: Int,
        systemId: String,
    ): String? {
        val gameValue = sharedPreferences.getString(roleGameKey(role, gameId), null)
        if (gameValue != null) {
            return gameValue.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
        }
        val systemValue = sharedPreferences.getString(roleSystemKey(role, systemId), null)
        if (systemValue != null) {
            return systemValue.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
        }
        val globalValue = sharedPreferences.getString(roleGlobalKey(role), null)
        return globalValue?.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
    }

    fun getEffectiveRolesForScope(
        scope: OverlayScope,
        gameId: Int? = null,
        systemId: String? = null,
    ): Map<OverlayKind, String?> {
        return OverlayKind.entries.associateWith { role ->
            when (scope) {
                OverlayScope.GAME ->
                    if (gameId != null && systemId != null) {
                        resolveRoleForGame(role, gameId, systemId)
                    } else {
                        null
                    }
                OverlayScope.SYSTEM -> systemId?.let { getRoleSystemOverlayId(role, it) }
                OverlayScope.GLOBAL -> getRoleGlobalOverlayId(role)
            }
        }
    }

    fun hasAnyExplicitOverrideForScope(
        scope: OverlayScope,
        gameId: Int? = null,
        systemId: String? = null,
    ): Boolean {
        return OverlayKind.entries.any { role ->
            when (scope) {
                OverlayScope.GAME ->
                    gameId != null && sharedPreferences.getString(roleGameKey(role, gameId), null)
                        ?.let { it != SENTINEL_NONE && it.isNotBlank() } == true
                OverlayScope.SYSTEM -> systemId != null && getRoleSystemOverlayId(role, systemId) != null
                OverlayScope.GLOBAL -> getRoleGlobalOverlayId(role) != null
            }
        }
    }

    fun getRoleGlobalOverlayId(role: OverlayKind): String? {
        return sharedPreferences.getString(roleGlobalKey(role), null)
            ?.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
    }

    fun getRoleSystemOverlayId(
        role: OverlayKind,
        systemId: String,
    ): String? {
        return sharedPreferences.getString(roleSystemKey(role, systemId), null)
            ?.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
    }

    fun getRoleGameOverlayId(
        role: OverlayKind,
        gameId: Int,
    ): String? {
        return sharedPreferences.getString(roleGameKey(role, gameId), null)
            ?.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
    }

    fun setOverlayForRole(
        role: OverlayKind,
        scope: OverlayScope,
        overlayId: String?,
        gameId: Int? = null,
        systemId: String? = null,
    ) {
        val editor = sharedPreferences.edit()
        when (scope) {
            OverlayScope.GAME -> {
                val id = gameId ?: return
                if (overlayId == null) {
                    editor.putString(roleGameKey(role, id), SENTINEL_NONE)
                } else {
                    editor.putString(roleGameKey(role, id), overlayId)
                }
            }
            OverlayScope.SYSTEM -> {
                val sys = systemId ?: return
                if (overlayId == null) {
                    editor.remove(roleSystemKey(role, sys))
                } else {
                    editor.putString(roleSystemKey(role, sys), overlayId)
                }
                if (gameId != null) {
                    editor.remove(roleGameKey(role, gameId))
                }
            }
            OverlayScope.GLOBAL -> {
                if (overlayId == null) {
                    editor.remove(roleGlobalKey(role))
                } else {
                    editor.putString(roleGlobalKey(role), overlayId)
                }
                if (gameId != null) {
                    editor.remove(roleGameKey(role, gameId))
                }
            }
        }
        editor.apply()
        notifyChanged()
    }

    fun clearAllOverlaysForScope(
        scope: OverlayScope,
        gameId: Int? = null,
        systemId: String? = null,
    ) {
        val editor = sharedPreferences.edit()
        OverlayKind.entries.forEach { role ->
            when (scope) {
                OverlayScope.GAME -> {
                    val id = gameId ?: return@forEach
                    editor.putString(roleGameKey(role, id), SENTINEL_NONE)
                }
                OverlayScope.SYSTEM -> {
                    val sys = systemId ?: return@forEach
                    editor.remove(roleSystemKey(role, sys))
                    if (gameId != null) {
                        editor.remove(roleGameKey(role, gameId))
                    }
                }
                OverlayScope.GLOBAL -> {
                    editor.remove(roleGlobalKey(role))
                    if (gameId != null) {
                        editor.remove(roleGameKey(role, gameId))
                    }
                }
            }
        }
        editor.apply()
        notifyChanged()
    }

    fun clearDeletedOverlayReferences(deletedOverlayId: String) {
        val editor = sharedPreferences.edit()
        var modified = false
        sharedPreferences.all.forEach { (key, value) ->
            if (isOverlaySlotKey(key) && value == deletedOverlayId) {
                editor.remove(key)
                modified = true
            }
        }
        if (modified) {
            editor.apply()
            notifyChanged()
        }
    }

    fun getSettings(): OverlaySettings {
        val rawOpacity =
            sharedPreferences
                .getFloat(KEY_OPACITY, OverlaySettings.DEFAULT_BEZEL_OPACITY)
                .takeIf { it.isFinite() } ?: OverlaySettings.DEFAULT_BEZEL_OPACITY
        val rawEffectOpacity =
            sharedPreferences
                .getFloat(KEY_EFFECT_OPACITY, OverlaySettings.DEFAULT_EFFECT_OPACITY)
                .takeIf { it.isFinite() } ?: OverlaySettings.DEFAULT_EFFECT_OPACITY
        val rawScale =
            sharedPreferences
                .getFloat(KEY_SCALE, OverlaySettings.DEFAULT_SCALE)
                .takeIf { it.isFinite() } ?: OverlaySettings.DEFAULT_SCALE
        return OverlaySettings(
            enabled = sharedPreferences.getBoolean(KEY_ENABLED, true),
            opacity = rawOpacity.coerceIn(OverlaySettings.MIN_OPACITY, OverlaySettings.MAX_OPACITY),
            effectOpacity = rawEffectOpacity.coerceIn(OverlaySettings.MIN_OPACITY, OverlaySettings.MAX_OPACITY),
            scale = rawScale.coerceIn(OverlaySettings.MIN_SCALE, OverlaySettings.MAX_SCALE),
            autoFitCutout = sharedPreferences.getBoolean(KEY_AUTO_FIT_CUTOUT, true),
            avoidDisplayCutout = sharedPreferences.getBoolean(KEY_AVOID_DISPLAY_CUTOUT, true),
            hideBuiltInTouchControls = sharedPreferences.getBoolean(KEY_HIDE_BUILTIN_CONTROLS, true),
            hideWhenGamepadConnected = sharedPreferences.getBoolean(KEY_HIDE_INTERACTIVE_ON_GAMEPAD, true),
            showBezelWhenGamepadConnected = sharedPreferences.getBoolean(KEY_SHOW_BEZEL_ON_GAMEPAD, true),
            showOnTv = sharedPreferences.getBoolean(KEY_SHOW_ON_TV, true),
        )
    }

    fun updateSettings(transform: (OverlaySettings) -> OverlaySettings) {
        val next = transform(getSettings())
        val safeOpacity =
            next.opacity.takeIf { it.isFinite() } ?: OverlaySettings.DEFAULT_BEZEL_OPACITY
        val safeEffectOpacity =
            next.effectOpacity.takeIf { it.isFinite() } ?: OverlaySettings.DEFAULT_EFFECT_OPACITY
        val safeScale =
            next.scale.takeIf { it.isFinite() } ?: OverlaySettings.DEFAULT_SCALE
        sharedPreferences
            .edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putFloat(KEY_OPACITY, safeOpacity.coerceIn(OverlaySettings.MIN_OPACITY, OverlaySettings.MAX_OPACITY))
            .putFloat(
                KEY_EFFECT_OPACITY,
                safeEffectOpacity.coerceIn(OverlaySettings.MIN_OPACITY, OverlaySettings.MAX_OPACITY),
            )
            .putFloat(KEY_SCALE, safeScale.coerceIn(OverlaySettings.MIN_SCALE, OverlaySettings.MAX_SCALE))
            .putBoolean(KEY_AUTO_FIT_CUTOUT, next.autoFitCutout)
            .putBoolean(KEY_AVOID_DISPLAY_CUTOUT, next.avoidDisplayCutout)
            .putBoolean(KEY_HIDE_BUILTIN_CONTROLS, next.hideBuiltInTouchControls)
            .putBoolean(KEY_HIDE_INTERACTIVE_ON_GAMEPAD, next.hideWhenGamepadConnected)
            .putBoolean(KEY_SHOW_BEZEL_ON_GAMEPAD, next.showBezelWhenGamepadConnected)
            .putBoolean(KEY_SHOW_ON_TV, next.showOnTv)
            .apply()
        notifyChanged()
    }

    fun resetAdjustments() {
        updateSettings { current ->
            current.copy(
                opacity = OverlaySettings.DEFAULT_BEZEL_OPACITY,
                effectOpacity = OverlaySettings.DEFAULT_EFFECT_OPACITY,
                scale = OverlaySettings.DEFAULT_SCALE,
                autoFitCutout = true,
                avoidDisplayCutout = true,
            )
        }
    }

    companion object {
        const val KEY_GLOBAL_OVERLAY = "pref_overlay_global_id"
        const val PREFIX_SYSTEM = "pref_overlay_system_"
        const val PREFIX_GAME = "pref_overlay_game_"
        private const val KEY_LEGACY_MIGRATED = "pref_overlay_roles_migrated_v1"

        private const val ROLE_GLOBAL_TOUCH = "pref_overlay_touch_global"
        private const val ROLE_SYSTEM_TOUCH = "pref_overlay_touch_system_"
        private const val ROLE_GAME_TOUCH = "pref_overlay_touch_game_"

        private const val ROLE_GLOBAL_BEZEL = "pref_overlay_bezel_global"
        private const val ROLE_SYSTEM_BEZEL = "pref_overlay_bezel_system_"
        private const val ROLE_GAME_BEZEL = "pref_overlay_bezel_game_"

        private const val ROLE_GLOBAL_EFFECT = "pref_overlay_effect_global"
        private const val ROLE_SYSTEM_EFFECT = "pref_overlay_effect_system_"
        private const val ROLE_GAME_EFFECT = "pref_overlay_effect_game_"

        const val KEY_ENABLED = "pref_overlay_enabled"
        const val KEY_OPACITY = "pref_overlay_opacity"
        const val KEY_EFFECT_OPACITY = "pref_overlay_effect_opacity"
        const val KEY_SCALE = "pref_overlay_scale"
        const val KEY_AUTO_FIT_CUTOUT = "pref_overlay_auto_fit_cutout"
        const val KEY_AVOID_DISPLAY_CUTOUT = "pref_overlay_avoid_cutout"
        const val KEY_HIDE_BUILTIN_CONTROLS = "pref_overlay_hide_builtin_controls"
        const val KEY_HIDE_INTERACTIVE_ON_GAMEPAD = "pref_overlay_hide_interactive_on_gamepad"
        const val KEY_SHOW_BEZEL_ON_GAMEPAD = "pref_overlay_show_bezel_on_gamepad"
        const val KEY_SHOW_ON_TV = "pref_overlay_show_on_tv"
        const val SENTINEL_NONE = "__none__"

        private val _revision = MutableStateFlow(0L)
        val revision: StateFlow<Long> = _revision.asStateFlow()

        fun notifyChanged() {
            _revision.value = _revision.value + 1L
        }

        private fun roleGlobalKey(role: OverlayKind): String =
            when (role) {
                OverlayKind.INTERACTIVE -> ROLE_GLOBAL_TOUCH
                OverlayKind.BEZEL -> ROLE_GLOBAL_BEZEL
                OverlayKind.EFFECT -> ROLE_GLOBAL_EFFECT
            }

        private fun roleSystemKey(
            role: OverlayKind,
            systemId: String,
        ): String =
            when (role) {
                OverlayKind.INTERACTIVE -> "$ROLE_SYSTEM_TOUCH$systemId"
                OverlayKind.BEZEL -> "$ROLE_SYSTEM_BEZEL$systemId"
                OverlayKind.EFFECT -> "$ROLE_SYSTEM_EFFECT$systemId"
            }

        private fun roleGameKey(
            role: OverlayKind,
            gameId: Int,
        ): String =
            when (role) {
                OverlayKind.INTERACTIVE -> "$ROLE_GAME_TOUCH$gameId"
                OverlayKind.BEZEL -> "$ROLE_GAME_BEZEL$gameId"
                OverlayKind.EFFECT -> "$ROLE_GAME_EFFECT$gameId"
            }

        private fun isOverlaySlotKey(key: String): Boolean {
            return key == KEY_GLOBAL_OVERLAY ||
                key.startsWith(PREFIX_SYSTEM) ||
                key.startsWith(PREFIX_GAME) ||
                key == ROLE_GLOBAL_TOUCH ||
                key.startsWith(ROLE_SYSTEM_TOUCH) ||
                key.startsWith(ROLE_GAME_TOUCH) ||
                key == ROLE_GLOBAL_BEZEL ||
                key.startsWith(ROLE_SYSTEM_BEZEL) ||
                key.startsWith(ROLE_GAME_BEZEL) ||
                key == ROLE_GLOBAL_EFFECT ||
                key.startsWith(ROLE_SYSTEM_EFFECT) ||
                key.startsWith(ROLE_GAME_EFFECT)
        }
    }
}
