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
    val scale: Float = DEFAULT_SCALE,
    val autoFitCutout: Boolean = true,
    val hideBuiltInTouchControls: Boolean = true,
    val hideWhenGamepadConnected: Boolean = true,
    val showBezelWhenGamepadConnected: Boolean = true,
    val showOnTv: Boolean = true,
) {
    companion object {
        const val MIN_OPACITY = 0.1f
        const val MAX_OPACITY = 1.0f
        const val DEFAULT_BEZEL_OPACITY = 1.0f
        const val DEFAULT_INTERACTIVE_OPACITY = 1.0f
        const val MIN_SCALE = 0.5f
        const val MAX_SCALE = 1.5f
        const val DEFAULT_SCALE = 1.0f
    }
}

data class ResolvedOverlaySelection(
    val overlayId: String?,
    val sourceScope: OverlayScope?,
    val settings: OverlaySettings,
)

class OverlayPreferences(
    private val sharedPreferences: SharedPreferences,
) {
    constructor(context: Context) : this(SharedPreferencesHelper.getSharedPreferences(context))

    fun resolveForGame(
        gameId: Int,
        systemId: String,
    ): ResolvedOverlaySelection {
        val settings = getSettings()
        val gameValue = sharedPreferences.getString(keyForGame(gameId), null)
        if (gameValue != null) {
            return ResolvedOverlaySelection(
                overlayId = gameValue.takeIf { it != SENTINEL_NONE && it.isNotBlank() },
                sourceScope = OverlayScope.GAME,
                settings = settings,
            )
        }
        val systemValue = sharedPreferences.getString(keyForSystem(systemId), null)
        if (systemValue != null) {
            return ResolvedOverlaySelection(
                overlayId = systemValue.takeIf { it != SENTINEL_NONE && it.isNotBlank() },
                sourceScope = OverlayScope.SYSTEM,
                settings = settings,
            )
        }
        val globalValue = sharedPreferences.getString(KEY_GLOBAL_OVERLAY, null)
        return ResolvedOverlaySelection(
            overlayId = globalValue?.takeIf { it != SENTINEL_NONE && it.isNotBlank() },
            sourceScope = if (globalValue != null) OverlayScope.GLOBAL else null,
            settings = settings,
        )
    }

    fun getGlobalOverlayId(): String? {
        return sharedPreferences.getString(KEY_GLOBAL_OVERLAY, null)
            ?.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
    }

    fun getSystemOverlayId(systemId: String): String? {
        return sharedPreferences.getString(keyForSystem(systemId), null)
            ?.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
    }

    fun getGameOverlayId(gameId: Int): String? {
        return sharedPreferences.getString(keyForGame(gameId), null)
            ?.takeIf { it != SENTINEL_NONE && it.isNotBlank() }
    }

    fun setOverlayForScope(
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
                    editor.putString(keyForGame(id), SENTINEL_NONE)
                } else {
                    editor.putString(keyForGame(id), overlayId)
                }
            }
            OverlayScope.SYSTEM -> {
                val sys = systemId ?: return
                if (overlayId == null) {
                    editor.remove(keyForSystem(sys))
                } else {
                    editor.putString(keyForSystem(sys), overlayId)
                }
                if (gameId != null) {
                    editor.remove(keyForGame(gameId))
                }
            }
            OverlayScope.GLOBAL -> {
                if (overlayId == null) {
                    editor.remove(KEY_GLOBAL_OVERLAY)
                } else {
                    editor.putString(KEY_GLOBAL_OVERLAY, overlayId)
                }
                if (gameId != null) {
                    editor.remove(keyForGame(gameId))
                }
            }
        }
        editor.apply()
        notifyChanged()
    }

    fun clearGameOverride(gameId: Int) {
        sharedPreferences.edit().remove(keyForGame(gameId)).apply()
        notifyChanged()
    }

    fun clearDeletedOverlayReferences(deletedOverlayId: String) {
        val editor = sharedPreferences.edit()
        var modified = false
        sharedPreferences.all.forEach { (key, value) ->
            if ((key == KEY_GLOBAL_OVERLAY || key.startsWith(PREFIX_SYSTEM) || key.startsWith(PREFIX_GAME)) &&
                value == deletedOverlayId
            ) {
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
        val rawScale =
            sharedPreferences
                .getFloat(KEY_SCALE, OverlaySettings.DEFAULT_SCALE)
                .takeIf { it.isFinite() } ?: OverlaySettings.DEFAULT_SCALE
        return OverlaySettings(
            enabled = sharedPreferences.getBoolean(KEY_ENABLED, true),
            opacity = rawOpacity.coerceIn(OverlaySettings.MIN_OPACITY, OverlaySettings.MAX_OPACITY),
            scale = rawScale.coerceIn(OverlaySettings.MIN_SCALE, OverlaySettings.MAX_SCALE),
            autoFitCutout = sharedPreferences.getBoolean(KEY_AUTO_FIT_CUTOUT, true),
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
        val safeScale =
            next.scale.takeIf { it.isFinite() } ?: OverlaySettings.DEFAULT_SCALE
        sharedPreferences
            .edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putFloat(KEY_OPACITY, safeOpacity.coerceIn(OverlaySettings.MIN_OPACITY, OverlaySettings.MAX_OPACITY))
            .putFloat(KEY_SCALE, safeScale.coerceIn(OverlaySettings.MIN_SCALE, OverlaySettings.MAX_SCALE))
            .putBoolean(KEY_AUTO_FIT_CUTOUT, next.autoFitCutout)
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
                scale = OverlaySettings.DEFAULT_SCALE,
                autoFitCutout = true,
            )
        }
    }

    companion object {
        const val KEY_GLOBAL_OVERLAY = "pref_overlay_global_id"
        const val PREFIX_SYSTEM = "pref_overlay_system_"
        const val PREFIX_GAME = "pref_overlay_game_"
        const val KEY_ENABLED = "pref_overlay_enabled"
        const val KEY_OPACITY = "pref_overlay_opacity"
        const val KEY_SCALE = "pref_overlay_scale"
        const val KEY_AUTO_FIT_CUTOUT = "pref_overlay_auto_fit_cutout"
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

        fun keyForSystem(systemId: String): String = "$PREFIX_SYSTEM$systemId"

        fun keyForGame(gameId: Int): String = "$PREFIX_GAME$gameId"
    }
}
