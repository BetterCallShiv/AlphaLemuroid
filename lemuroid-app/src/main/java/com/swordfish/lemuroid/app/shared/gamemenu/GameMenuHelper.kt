package com.swordfish.lemuroid.app.shared.gamemenu

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.widget.Toast
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreference
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.defaultGraphicsApiForScope
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.vulkanUnavailableRes
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.GameSpeed
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.GpuDriverSupport
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.common.graphics.GraphicsUtils
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SaveStateSupportMode
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.SaveInfo
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.saves.StatesPreviewManager
import java.text.SimpleDateFormat
import kotlin.math.roundToInt

object GameMenuHelper {
    fun setupAudioOption(
        screen: PreferenceScreen,
        audioEnabled: Boolean,
    ) {
        val preference = screen.findPreference<SwitchPreference>(MUTE)
        preference?.isChecked = !audioEnabled
    }

    fun setupFastForwardOption(
        screen: PreferenceScreen,
        fastForwardEnabled: Boolean,
        fastForwardSupported: Boolean,
        fastForwardSpeed: Int = 2,
        game: Game? = null,
    ) {
        val isBlocked =
            game != null &&
                GameSpeed.isSlow(fastForwardSpeed) &&
                RetroAchievementsPreferences(screen.context).isHardcoreActiveFor(game.systemId)
        val preference = screen.findPreference<SwitchPreference>(FAST_FORWARD)
        preference?.isChecked = fastForwardEnabled
        preference?.isVisible = fastForwardSupported
        preference?.isEnabled = !isBlocked
        preference?.summary =
            when {
                !fastForwardSupported -> null
                isBlocked -> screen.context.getString(R.string.game_menu_disabled_in_hardcore)
                else -> GameSpeed.label(fastForwardSpeed)
            }
    }

    fun setupDisplayOptions(
        activity: Activity?,
        screen: PreferenceScreen,
        hdMode: Boolean,
        screenFilter: String,
        casSharpening: Boolean = false,
        showFps: Boolean = false,
        aspectRatioMode: String = "original",
        overscanCrop: OverscanCropConfig = OverscanCropConfig(),
        game: Game? = null,
        systemCoreConfig: SystemCoreConfig? = null,
        activeGpuDriverKey: String = VulkanDeviceState.SYSTEM_DRIVER_KEY,
        fastForwardSupported: Boolean = false,
        fastForwardSpeed: Int = 2,
        rewindSupported: Boolean = false,
        rewindEnabled: Boolean = false,
        rewindSpeed: Int = 1,
        rewindMode: String = "hold",
    ) {
        val context = screen.context
        val isGles3 = context.getGLSLVersion() >= 3
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        val globalKeys = SettingsManager.globalDisplayKeys(context)
        val gameplayKeys = SettingsManager.globalGameplayKeys(context)
        val isHardcore =
            game != null &&
                RetroAchievementsPreferences(context).isHardcoreActiveFor(game.systemId)

        val ffSpeedPref = screen.findPreference<ListPreference>(PREF_FAST_FORWARD_SPEED)
        val rewindPref = screen.findPreference<SwitchPreference>(PREF_REWIND)
        val rewindModePref = screen.findPreference<ListPreference>(PREF_REWIND_MODE)
        val rewindSpeedPref = screen.findPreference<ListPreference>(PREF_REWIND_SPEED)
        val hdModePref = screen.findPreference<SwitchPreference>(context.getString(R.string.pref_key_hd_mode))
        val filterPref = screen.findPreference<ListPreference>(context.getString(R.string.pref_key_shader_filter))
        val casPref = screen.findPreference<SwitchPreference>(context.getString(R.string.pref_key_cas_sharpening))
        val fpsPref = screen.findPreference<SwitchPreference>(context.getString(R.string.pref_key_show_fps))
        val aspectPref = screen.findPreference<ListPreference>(context.getString(R.string.pref_key_aspect_ratio_mode))
        val graphicsApiPref = screen.findPreference<ListPreference>(context.getString(R.string.pref_key_graphics_api))
        val vulkanRetryPref = screen.findPreference<Preference>(PREF_VULKAN_TRY_AGAIN)
        val scopePref = screen.findPreference<ListPreference>("pref_game_display_scope")
        val clearPref = screen.findPreference<Preference>("pref_game_display_clear")

        var selectedScope =
            SettingsScope.entries.firstOrNull { it.name == scopePref?.value } ?: SettingsScope.GAME
        var currentDriverKey = activeGpuDriverKey
        val coreId = systemCoreConfig?.coreID

        fun syncPrefsForScope(scope: SettingsScope) {
            currentDriverKey =
                if (game != null) {
                    GpuDriverSupport.driverKeyForScope(context, prefs, scope, game.id, game.systemId)
                } else {
                    activeGpuDriverKey
                }
            val defaultGraphicsApi =
                if (coreId != null) {
                    defaultGraphicsApiForScope(context, coreId, scope, currentDriverKey)
                } else {
                    GameProfileConfig.GRAPHICS_API_OPENGL
                }
            val values =
                if (game != null) {
                    GameProfileConfig.resolveDisplay(
                        prefs = prefs,
                        scope = scope,
                        gameId = game.id,
                        systemId = game.systemId,
                        globalKeys = globalKeys,
                        defaultGraphicsApi = defaultGraphicsApi,
                    )
                } else {
                    GameProfileConfig.DisplayProfileValues(
                        shader = screenFilter,
                        hdMode = hdMode,
                        casSharpening = casSharpening,
                        aspectRatioMode = aspectRatioMode,
                        showFps = showFps,
                        avoidDisplayCutout = true,
                        graphicsApi = defaultGraphicsApi,
                    )
                }

            val gameplayValues =
                if (game != null) {
                    GameProfileConfig.resolveGameplay(
                        prefs = prefs,
                        scope = scope,
                        gameId = game.id,
                        systemId = game.systemId,
                        globalKeys = gameplayKeys,
                    )
                } else {
                    GameProfileConfig.GameplayProfileValues(
                        fastForwardSpeed = fastForwardSpeed,
                        rewindEnabled = rewindEnabled,
                        rewindSpeed = rewindSpeed,
                        rewindMode = rewindMode,
                    )
                }

            ffSpeedPref?.let {
                it.isPersistent = false
                it.isVisible = fastForwardSupported
                val savedSpeed = GameSpeed.nearestOption(gameplayValues.fastForwardSpeed)
                val speeds = GameSpeed.OPTIONS.filter { !isHardcore || !GameSpeed.isSlow(it) || it == savedSpeed }
                it.entries = speeds.map(GameSpeed::label).toTypedArray()
                it.entryValues = speeds.map(Int::toString).toTypedArray()
                it.value = savedSpeed.toString()
            }
            rewindPref?.let {
                it.isPersistent = false
                it.isVisible = rewindSupported
                it.isEnabled = !isHardcore
                it.isChecked = gameplayValues.rewindEnabled && !isHardcore
                it.summary =
                    if (isHardcore) {
                        context.getString(R.string.game_menu_disabled_in_hardcore)
                    } else {
                        null
                    }
            }
            rewindModePref?.let {
                it.isPersistent = false
                it.isVisible = rewindSupported
                it.isEnabled = !isHardcore
                it.value = if (gameplayValues.rewindMode == "toggle") "toggle" else "hold"
                it.summaryProvider =
                    if (isHardcore) {
                        Preference.SummaryProvider<ListPreference> {
                            context.getString(R.string.game_menu_disabled_in_hardcore)
                        }
                    } else {
                        ListPreference.SimpleSummaryProvider.getInstance()
                    }
            }
            rewindSpeedPref?.let {
                it.isPersistent = false
                it.isVisible = rewindSupported
                it.isEnabled = !isHardcore
                it.value = gameplayValues.rewindSpeed.coerceIn(1, 3).toString()
                it.summaryProvider =
                    if (isHardcore) {
                        Preference.SummaryProvider<ListPreference> {
                            context.getString(R.string.game_menu_disabled_in_hardcore)
                        }
                    } else {
                        ListPreference.SimpleSummaryProvider.getInstance()
                    }
            }

            hdModePref?.let {
                it.isPersistent = false
                it.isVisible = game != null
                it.isChecked = values.hdMode
            }
            filterPref?.let {
                it.isPersistent = false
                it.isEnabled = !values.hdMode
                DisplayFilterCatalog.applyDeviceFilter(it, isGles3, values.shader)
                it.summaryProvider =
                    Preference.SummaryProvider<ListPreference> { pref ->
                        if (values.hdMode) {
                            context.getString(R.string.game_menu_display_filter_hd_disabled)
                        } else {
                            ListPreference.SimpleSummaryProvider.getInstance().provideSummary(pref)
                        }
                    }
            }
            casPref?.let {
                it.isPersistent = false
                it.isVisible = isGles3
                it.isChecked = values.casSharpening
            }
            fpsPref?.let {
                it.isPersistent = false
                it.isChecked = values.showFps
            }
            aspectPref?.let {
                it.isPersistent = false
                it.value = values.aspectRatioMode
            }
            graphicsApiPref?.let { pref ->
                pref.isPersistent = false
                if (game != null && coreId != null && VulkanCoreRegistry.isApiChoiceVisible(context, coreId, currentDriverKey)) {
                    pref.isVisible = true
                    val vulkanAvailable =
                        VulkanDeviceState.cachedProbeAvailable(context, currentDriverKey) != false
                    val vulkanBlocked = VulkanDeviceState.isBlocked(context, coreId, currentDriverKey)
                    val entries: Array<CharSequence>
                    val entryValues: Array<CharSequence>
                    val currentChoice: String

                    if (scope == SettingsScope.GLOBAL) {
                        entries =
                            arrayOf(
                                context.getString(R.string.settings_graphics_api_opengl),
                                context.getString(R.string.settings_graphics_api_vulkan),
                            )
                        entryValues =
                            arrayOf(
                                GameProfileConfig.GRAPHICS_API_OPENGL,
                                GameProfileConfig.GRAPHICS_API_VULKAN,
                            )
                        currentChoice = values.graphicsApi
                    } else {
                        val inheritedScope =
                            if (scope == SettingsScope.GAME) SettingsScope.SYSTEM else SettingsScope.GLOBAL
                        val inheritedApi =
                            GameProfileConfig.resolveDisplay(
                                prefs = prefs,
                                scope = inheritedScope,
                                gameId = null,
                                systemId = game.systemId,
                                globalKeys = globalKeys,
                                defaultGraphicsApi =
                                    VulkanCoreRegistry.defaultGraphicsApi(context, coreId, currentDriverKey),
                            ).graphicsApi
                        val inheritedLabel =
                            context.getString(
                                if (inheritedApi == GameProfileConfig.GRAPHICS_API_VULKAN) {
                                    R.string.core_settings_renderer_name_vulkan
                                } else {
                                    R.string.core_settings_renderer_name_opengl
                                },
                            )
                        val hasGlobalOverride =
                            scope == SettingsScope.SYSTEM &&
                                prefs.getString(globalKeys.graphicsApiKey, null) != null
                        val defaultLabel =
                            if (hasGlobalOverride) {
                                context.getString(R.string.core_settings_renderer_global_label, inheritedLabel)
                            } else {
                                context.getString(R.string.core_settings_renderer_default_label, inheritedLabel)
                            }
                        val hasExplicitOverride =
                            GameProfileConfig.hasGraphicsApiOverride(prefs, scope, game.id, game.systemId)

                        entries =
                            arrayOf(
                                defaultLabel,
                                context.getString(R.string.core_settings_renderer_name_opengl),
                                context.getString(R.string.core_settings_renderer_name_vulkan),
                            )
                        entryValues =
                            arrayOf(
                                GRAPHICS_API_DEFAULT_CHOICE,
                                GameProfileConfig.GRAPHICS_API_OPENGL,
                                GameProfileConfig.GRAPHICS_API_VULKAN,
                            )
                        currentChoice = if (!hasExplicitOverride) GRAPHICS_API_DEFAULT_CHOICE else values.graphicsApi
                    }

                    pref.isEnabled = vulkanAvailable
                    pref.entries = entries
                    pref.entryValues = entryValues
                    pref.value = currentChoice
                    pref.summaryProvider =
                        Preference.SummaryProvider<ListPreference> { listPref ->
                            when {
                                !vulkanAvailable -> context.getString(vulkanUnavailableRes(currentDriverKey))
                                vulkanBlocked ->
                                    context.getString(R.string.settings_graphics_api_blocked, coreId.coreDisplayName)
                                else ->
                                    ListPreference.SimpleSummaryProvider.getInstance().provideSummary(listPref)
                            }
                        }

                    vulkanRetryPref?.let { retryPref ->
                        retryPref.isPersistent = false
                        retryPref.isVisible = vulkanAvailable && vulkanBlocked
                    }
                } else {
                    pref.isVisible = false
                    vulkanRetryPref?.isVisible = false
                }
            } ?: run {
                vulkanRetryPref?.isVisible = false
            }
            clearPref?.let {
                it.isPersistent = false
                it.isVisible =
                    game != null &&
                    scope != SettingsScope.GLOBAL &&
                    (
                        GameProfileConfig.hasAnyDisplayOverride(prefs, scope, game.id, game.systemId) ||
                            GameProfileConfig.hasAnyGameplayOverride(prefs, scope, game.id, game.systemId)
                    )
            }
        }

        if (scopePref != null) {
            if (game != null) {
                val systemLabel =
                    GameSystem.findById(game.systemId)
                        ?.let { context.getString(it.shortTitleResId) }
                        ?: game.systemId.uppercase()
                scopePref.isPersistent = false
                scopePref.isVisible = true
                scopePref.entries =
                    arrayOf(
                        context.getString(R.string.profile_scope_game),
                        systemLabel,
                        context.getString(R.string.profile_scope_global),
                    )
                scopePref.entryValues =
                    arrayOf(
                        SettingsScope.GAME.name,
                        SettingsScope.SYSTEM.name,
                        SettingsScope.GLOBAL.name,
                    )
                scopePref.value = selectedScope.name
                scopePref.setOnPreferenceChangeListener { _, newValue ->
                    selectedScope = SettingsScope.valueOf(newValue as String)
                    syncPrefsForScope(selectedScope)
                    true
                }
            } else {
                scopePref.isVisible = false
            }
        }

        syncPrefsForScope(selectedScope)

        clearPref?.setOnPreferenceClickListener {
            if (game != null && selectedScope != SettingsScope.GLOBAL) {
                GameProfileConfig.clearDisplayOverrides(prefs, selectedScope, game.id, game.systemId)
                GameProfileConfig.clearGameplayOverrides(prefs, selectedScope, game.id, game.systemId)
                val resultIntent =
                    Intent().apply {
                        putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true)
                    }
                setResultAndFinish(activity, resultIntent)
            }
            true
        }

        ffSpeedPref?.setOnPreferenceChangeListener { _, newValue ->
            val chosenSpeed = GameSpeed.normalize((newValue as? String)?.toIntOrNull() ?: GameSpeed.DEFAULT)
            val resultIntent =
                if (game != null) {
                    GameProfileConfig.saveFastForwardSpeed(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                        gameplayKeys.fastForwardSpeedKey,
                        chosenSpeed,
                    )
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                } else {
                    Intent().apply { putExtra(GameMenuContract.RESULT_CHANGE_FAST_FORWARD_SPEED, chosenSpeed) }
                }
            setResultAndFinish(activity, resultIntent)
            true
        }

        rewindPref?.setOnPreferenceChangeListener { _, newValue ->
            if (isHardcore) return@setOnPreferenceChangeListener false
            val enabled = newValue as Boolean
            val resultIntent =
                if (game != null) {
                    GameProfileConfig.saveRewindEnabled(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                        gameplayKeys.rewindEnabledKey,
                        enabled,
                    )
                    val effectiveEnabled =
                        GameProfileConfig.resolveGameplay(
                            prefs,
                            SettingsScope.GAME,
                            game.id,
                            game.systemId,
                            gameplayKeys,
                        ).rewindEnabled
                    if (effectiveEnabled == enabled) {
                        val msgRes =
                            if (enabled) R.string.game_toast_rewind_enabled else R.string.game_toast_rewind_disabled
                        Toast.makeText(context, msgRes, Toast.LENGTH_SHORT).show()
                    }
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                } else {
                    Intent().apply { putExtra(GameMenuContract.RESULT_ENABLE_REWIND, enabled) }
                }
            setResultAndFinish(activity, resultIntent)
            true
        }

        rewindModePref?.setOnPreferenceChangeListener { _, newValue ->
            if (isHardcore) return@setOnPreferenceChangeListener false
            val mode = if (newValue == "toggle") "toggle" else "hold"
            val resultIntent =
                if (game != null) {
                    GameProfileConfig.saveRewindMode(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                        gameplayKeys.rewindModeKey,
                        mode,
                    )
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                } else {
                    Intent().apply { putExtra(GameMenuContract.RESULT_CHANGE_REWIND_MODE, mode) }
                }
            setResultAndFinish(activity, resultIntent)
            true
        }

        rewindSpeedPref?.setOnPreferenceChangeListener { _, newValue ->
            if (isHardcore) return@setOnPreferenceChangeListener false
            val speed = (newValue as? String)?.toIntOrNull()?.coerceIn(1, 3) ?: 1
            val resultIntent =
                if (game != null) {
                    GameProfileConfig.saveRewindSpeed(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                        gameplayKeys.rewindSpeedKey,
                        speed,
                    )
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                } else {
                    Intent().apply { putExtra(GameMenuContract.RESULT_CHANGE_REWIND_SPEED, speed) }
                }
            setResultAndFinish(activity, resultIntent)
            true
        }

        hdModePref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            if (game != null) {
                GameProfileConfig.saveHdMode(
                    prefs,
                    selectedScope,
                    game.id,
                    game.systemId,
                    globalKeys.hdModeKey,
                    enabled,
                )
                setResultAndFinish(
                    activity,
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) },
                )
            }
            true
        }

        filterPref?.setOnPreferenceChangeListener { _, newValue ->
            val selected = newValue as String
            val resultIntent =
                if (game != null) {
                    GameProfileConfig.saveShader(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                        globalKeys.shaderKey,
                        selected,
                    )
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                } else {
                    Intent().apply { putExtra(GameMenuContract.RESULT_CHANGE_SCREEN_FILTER, selected) }
                }
            setResultAndFinish(activity, resultIntent)
            true
        }

        casPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            val resultIntent =
                if (game != null) {
                    GameProfileConfig.saveCas(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                        globalKeys.casKey,
                        enabled,
                    )
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                } else {
                    Intent().apply { putExtra(GameMenuContract.RESULT_ENABLE_CAS_SHARPENING, enabled) }
                }
            setResultAndFinish(activity, resultIntent)
            true
        }

        fpsPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            val resultIntent =
                if (game != null) {
                    GameProfileConfig.saveShowFps(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                        globalKeys.showFpsKey,
                        enabled,
                    )
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                } else {
                    Intent().apply { putExtra(GameMenuContract.RESULT_ENABLE_FPS_COUNTER, enabled) }
                }
            setResultAndFinish(activity, resultIntent)
            true
        }

        aspectPref?.setOnPreferenceChangeListener { _, newValue ->
            val mode = newValue as String
            val resultIntent =
                if (game != null) {
                    GameProfileConfig.saveAspectRatio(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                        globalKeys.aspectRatioKey,
                        mode,
                    )
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                } else {
                    Intent().apply { putExtra(GameMenuContract.RESULT_CHANGE_ASPECT_RATIO_MODE, mode) }
                }
            setResultAndFinish(activity, resultIntent)
            true
        }

        graphicsApiPref?.setOnPreferenceChangeListener { _, newValue ->
            val chosen = newValue as String
            if (game != null) {
                if (chosen == GRAPHICS_API_DEFAULT_CHOICE && selectedScope != SettingsScope.GLOBAL) {
                    GameProfileConfig.clearGraphicsApiOverride(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                    )
                } else {
                    GameProfileConfig.saveGraphicsApi(
                        prefs,
                        selectedScope,
                        game.id,
                        game.systemId,
                        globalKeys.graphicsApiKey,
                        chosen,
                    )
                }
                setResultAndFinish(
                    activity,
                    Intent().apply { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) },
                )
            }
            true
        }

        vulkanRetryPref?.setOnPreferenceClickListener {
            if (coreId != null) {
                VulkanDeviceState.clearBlock(context, coreId, currentDriverKey)
                setResultAndFinish(
                    activity,
                    Intent().apply { putExtra(GameMenuContract.RESULT_VULKAN_RETRY, true) },
                )
            }
            true
        }

        val overscanPref = screen.findPreference<ListPreference>("pref_game_overscan_crop")
        if (overscanPref != null) {
            overscanPref.isPersistent = false
            val presets = listOf(0, 2, 4, 5, 6, 8, 10, 12, 15)
            overscanPref.entries =
                presets.map { pct ->
                    if (pct == 0) {
                        context.getString(R.string.overscan_crop_off)
                    } else {
                        context.getString(R.string.overscan_crop_summary_uniform, pct)
                    }
                }.toTypedArray()
            overscanPref.entryValues = presets.map { "$it,$it,$it,$it" }.toTypedArray()
            val serialized = overscanCrop.serialize()
            overscanPref.value =
                if (overscanPref.entryValues.any { it.toString() == serialized }) {
                    serialized
                } else {
                    null
                }
            overscanPref.summaryProvider =
                Preference.SummaryProvider<ListPreference> { pref ->
                    val current = OverscanCropConfig.parse(pref.value ?: serialized)
                    current.formatShortSummary() ?: context.getString(R.string.overscan_crop_off)
                }
            overscanPref.setOnPreferenceChangeListener { _, newValue ->
                val raw = newValue as String
                val parsed = OverscanCropConfig.parse(raw)
                if (game != null) {
                    OverscanCropConfig.saveForGame(
                        SharedPreferencesHelper.getSharedPreferences(context),
                        game.id,
                        game.systemId,
                        parsed,
                    )
                }
                val resultIntent =
                    Intent().apply {
                        putExtra(GameMenuContract.RESULT_CHANGE_OVERSCAN_CROP, parsed.serialize())
                    }
                setResultAndFinish(activity, resultIntent)
                true
            }
        }
    }

    fun setupSaveOption(
        screen: PreferenceScreen,
        systemCoreConfig: SystemCoreConfig,
        statesSupported: Boolean = systemCoreConfig.statesSupported,
    ) {
        val raPrefs = com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences(screen.context)
        val isHardcore = raPrefs.enabled && raPrefs.hardcore

        val savesOption = screen.findPreference<Preference>(SECTION_SAVE_GAME)
        val loadOption = screen.findPreference<Preference>(SECTION_LOAD_GAME)

        val experimentalStates =
            statesSupported &&
                systemCoreConfig.saveStateSupportMode == SaveStateSupportMode.RUNTIME_PROBED
        val unsupportedReasonId =
            if (systemCoreConfig.saveStateSupportMode == SaveStateSupportMode.RUNTIME_PROBED) {
                R.string.game_menu_states_unsupported_mame
            } else {
                R.string.game_menu_states_unsupported_core
            }

        savesOption?.isVisible = true
        loadOption?.isVisible = true

        savesOption?.isEnabled = statesSupported
        savesOption?.summary =
            when {
                !statesSupported -> screen.context.getString(unsupportedReasonId)
                experimentalStates -> screen.context.getString(R.string.game_menu_states_experimental_mame)
                else -> null
            }

        loadOption?.isEnabled = statesSupported && !isHardcore
        loadOption?.summary =
            when {
                !statesSupported -> screen.context.getString(unsupportedReasonId)
                isHardcore -> screen.context.getString(R.string.game_menu_disabled_in_hardcore)
                experimentalStates -> screen.context.getString(R.string.game_menu_states_experimental_mame)
                else -> null
            }
    }

    fun setupSettingsOption(
        screen: PreferenceScreen,
        systemCoreConfig: SystemCoreConfig,
    ) {
        screen.findPreference<Preference>(SECTION_CORE_OPTIONS)?.isVisible =
            sequenceOf(
                systemCoreConfig.exposedSettings.isNotEmpty(),
                systemCoreConfig.exposedAdvancedSettings.isNotEmpty(),
                systemCoreConfig.controllerConfigs.values.any { it.size > 1 },
            ).any { it }
    }

    fun setupChangeDiskOption(
        activity: Activity?,
        screen: PreferenceScreen,
        currentDisk: Int,
        numDisks: Int,
    ) {
        val changeDiskPreference = screen.findPreference<ListPreference>(SECTION_CHANGE_DISK)
        changeDiskPreference?.isVisible = numDisks > 1

        changeDiskPreference?.entries =
            (0 until numDisks)
                .map {
                    screen.context.resources.getString(
                        R.string.game_menu_change_disk_disk,
                        (it + 1).toString(),
                    )
                }
                .toTypedArray()

        changeDiskPreference?.entryValues =
            (0 until numDisks)
                .map { it.toString() }
                .toTypedArray()

        changeDiskPreference?.setValueIndex(currentDisk)
        changeDiskPreference?.setOnPreferenceChangeListener { _, newValue ->
            val resultIntent =
                Intent().apply {
                    putExtra(GameMenuContract.RESULT_CHANGE_DISK, (newValue as String).toInt())
                }
            setResultAndFinish(activity, resultIntent)
            true
        }
    }

    fun addSavePreference(
        screen: PreferenceScreen,
        index: Int,
        saveStateInfo: SaveInfo,
        bitmap: Bitmap?,
    ) {
        val titleText = saveStateInfo.customTitle ?: getDefaultSaveStateTitle(screen.context, index)
        screen.addPreference(
            Preference(screen.context).apply {
                this.key = "pref_game_save_$index"
                this.summary = getSaveStateDescription(saveStateInfo)
                this.title = titleText
                this.icon = BitmapDrawable(screen.context.resources, bitmap)
            },
        )
    }

    fun addLoadPreference(
        screen: PreferenceScreen,
        index: Int,
        saveStateInfo: SaveInfo,
        bitmap: Bitmap?,
    ) {
        val titleText = saveStateInfo.customTitle ?: getDefaultSaveStateTitle(screen.context, index)
        screen.addPreference(
            Preference(screen.context, null).apply {
                this.key = "pref_game_load_$index"
                this.summary = getSaveStateDescription(saveStateInfo)
                this.isEnabled = saveStateInfo.exists
                this.title = titleText
                this.icon = BitmapDrawable(screen.context.resources, bitmap)
            },
        )
    }

    fun onPreferenceTreeClicked(
        activity: Activity?,
        preference: Preference?,
    ): Boolean {
        val key = preference?.key ?: return false
        if (key.startsWith("pref_game_save_")) {
            val index = key.removePrefix("pref_game_save_").toIntOrNull()
            if (index != null) {
                return handleSaveAction(activity, index)
            }
        }
        if (key.startsWith("pref_game_load_")) {
            val index = key.removePrefix("pref_game_load_").toIntOrNull()
            if (index != null) {
                return handleLoadAction(activity, index)
            }
        }
        return when (key) {
            "pref_game_mute" -> {
                val currentValue = (preference as SwitchPreference).isChecked
                val resultIntent =
                    Intent().apply {
                        putExtra(GameMenuContract.RESULT_ENABLE_AUDIO, !currentValue)
                    }
                setResultAndFinish(activity, resultIntent)
                true
            }
            "pref_game_fast_forward" -> {
                val currentValue = (preference as SwitchPreference).isChecked
                val resultIntent =
                    Intent().apply {
                        putExtra(GameMenuContract.RESULT_ENABLE_FAST_FORWARD, currentValue)
                    }
                setResultAndFinish(activity, resultIntent)
                true
            }
            "pref_game_reset" -> {
                val resultIntent =
                    Intent().apply {
                        putExtra(GameMenuContract.RESULT_RESET, true)
                    }
                setResultAndFinish(activity, resultIntent)
                true
            }
            "pref_game_quit" -> {
                val resultIntent =
                    Intent().apply {
                        putExtra(GameMenuContract.RESULT_QUIT, true)
                    }
                setResultAndFinish(activity, resultIntent)
                true
            }
            "pref_game_edit_touch_controls" -> {
                val resultIntent =
                    Intent().apply {
                        putExtra(GameMenuContract.RESULT_EDIT_TOUCH_CONTROLS, true)
                    }
                setResultAndFinish(activity, resultIntent)
                true
            }
            else -> false
        }
    }

    private fun handleSaveAction(
        activity: Activity?,
        index: Int,
    ): Boolean {
        val resultIntent =
            Intent().apply {
                putExtra(GameMenuContract.RESULT_SAVE, index)
            }
        setResultAndFinish(activity, resultIntent)
        return true
    }

    private fun handleLoadAction(
        activity: Activity?,
        index: Int,
    ): Boolean {
        val resultIntent =
            Intent().apply {
                putExtra(GameMenuContract.RESULT_LOAD, index)
            }
        setResultAndFinish(activity, resultIntent)
        return true
    }

    private fun setResultAndFinish(
        activity: Activity?,
        resultIntent: Intent,
    ) {
        if ((activity as? com.swordfish.lemuroid.app.tv.gamemenu.TVGameMenuActivity)?.resetCoreOptionsRequested == true) {
            resultIntent.putExtra(GameMenuContract.RESULT_RESET_CORE_OPTIONS, true)
        }
        activity?.setResult(Activity.RESULT_OK, resultIntent)
        activity?.finish()
    }

    fun getDefaultSaveStateTitle(
        context: Context,
        index: Int,
    ): String =
        if (index == StatesManager.QUICK_SAVE_INDEX) {
            context.getString(R.string.game_menu_state_quick)
        } else {
            context.getString(R.string.game_menu_state, (index + 1).toString())
        }

    fun getSaveStateDescription(saveInfo: SaveInfo): String {
        val formatter = SimpleDateFormat.getDateTimeInstance()
        return if (saveInfo.exists) {
            formatter.format(saveInfo.date)
        } else {
            ""
        }
    }

    suspend fun getSaveStateBitmap(
        context: Context,
        statesPreviewManager: StatesPreviewManager,
        saveStateInfo: SaveInfo,
        game: Game,
        coreID: CoreID,
        index: Int,
    ): Bitmap? {
        if (!saveStateInfo.exists) return null
        val imageSize = GraphicsUtils.convertDpToPixel(96f, context).roundToInt()
        return statesPreviewManager.getPreviewForSlot(game, coreID, index, imageSize)
    }

    const val FAST_FORWARD = "pref_game_fast_forward"
    const val MUTE = "pref_game_mute"
    const val SECTION_CORE_OPTIONS = "pref_game_section_core_options"
    const val SECTION_ALL_CORE_OPTIONS = "pref_game_section_all_core_options"
    const val SECTION_CHANGE_DISK = "pref_game_section_change_disk"
    const val SECTION_SAVE_GAME = "pref_game_section_save"
    const val SECTION_LOAD_GAME = "pref_game_section_load"
    private const val PREF_FAST_FORWARD_SPEED = "pref_game_fast_forward_speed"
    private const val PREF_REWIND = "pref_game_rewind"
    private const val PREF_REWIND_MODE = "pref_game_rewind_mode"
    private const val PREF_REWIND_SPEED = "pref_game_rewind_speed"
    private const val PREF_VULKAN_TRY_AGAIN = "pref_game_vulkan_try_again"
    private const val GRAPHICS_API_DEFAULT_CHOICE = "default"
}
