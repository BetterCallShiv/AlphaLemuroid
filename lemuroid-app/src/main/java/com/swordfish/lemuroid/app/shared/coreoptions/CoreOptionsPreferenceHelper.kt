package com.swordfish.lemuroid.app.shared.coreoptions

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreference
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.JavaCustomScreenSize
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.showJavaScreenSizeDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.findActivity
import com.swordfish.lemuroid.app.shared.gamemenu.GameMenuHelper
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.game.JavaGameFiles
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.VitaInstallation
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import java.util.Locale

object CoreOptionsPreferenceHelper {
    val BOOLEAN_SET = setOf("enabled", "disabled")
    private const val CUSTOM_SIZE_ENTRY = "custom"
    private const val PREF_BANNER_KEY = "pref_tv_core_options_banner"
    private const val PREF_SCOPE_KEY = "pref_tv_core_options_scope"
    private const val PREF_CLEAR_KEY = "pref_tv_core_options_clear"
    private const val PREF_RESET_DEFAULTS_KEY = "pref_tv_core_options_reset_defaults"

    fun addActiveRendererBanner(
        preferenceScreen: PreferenceScreen,
        coreDisplayName: String,
        rendererLabel: String,
    ) {
        val context = preferenceScreen.context
        val banner =
            Preference(context).apply {
                key = PREF_BANNER_KEY
                title = "${context.getString(R.string.core_settings_active_core_label)}: $coreDisplayName"
                summary = rendererLabel
                isPersistent = false
                isSelectable = false
                isIconSpaceReserved = false
            }
        preferenceScreen.addPreference(banner)
    }

    fun addPreferences(
        preferenceScreen: PreferenceScreen,
        systemID: String,
        baseOptions: List<LemuroidCoreOption>,
        advancedOptions: List<LemuroidCoreOption>,
        gameId: Int? = null,
        scope: SettingsScope = SettingsScope.GAME,
        onScopeChanged: ((SettingsScope) -> Unit)? = null,
        onClearScope: (() -> Unit)? = null,
        vitaInstalled: Boolean = false,
        hardcoreLocks: Set<String> = emptySet(),
        lockedKey: String? = null,
        rendererLocks: Map<String, Set<RendererOnlyOptions.Renderer>> = emptyMap(),
        systemDefaultMap: Map<String, String> = emptyMap(),
        hasAnyExtraOptions: Boolean = false,
        hasControllerChoices: Boolean = false,
    ) {
        val hasCurated = baseOptions.isNotEmpty() || advancedOptions.isNotEmpty()
        if (!hasCurated && !hasAnyExtraOptions && !hasControllerChoices) {
            return
        }

        val context = preferenceScreen.context
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)

        if (gameId != null && onScopeChanged != null) {
            val systemLabel =
                GameSystem.findById(systemID)
                    ?.let { context.getString(it.shortTitleResId) }
                    ?: systemID.uppercase()
            val scopePref =
                ListPreference(context).apply {
                    key = PREF_SCOPE_KEY
                    title = context.getString(R.string.profile_tv_scope_title)
                    entries = arrayOf(context.getString(R.string.profile_scope_game), systemLabel)
                    entryValues = arrayOf(SettingsScope.GAME.name, SettingsScope.SYSTEM.name)
                    isPersistent = false
                    isIconSpaceReserved = false
                    summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
                    setOnPreferenceChangeListener { _, newValue ->
                        onScopeChanged(SettingsScope.valueOf(newValue as String))
                        true
                    }
                }
            preferenceScreen.addPreference(scopePref)
            scopePref.value = scope.name

            val hasOverrides =
                if (scope == SettingsScope.GAME) {
                    CoreVariablesManager.hasGameOverrides(prefs, gameId) ||
                        ControllerConfigsManager.hasGameControllerOverrides(prefs, gameId)
                } else {
                    CoreVariablesManager.hasSystemOverrides(prefs, systemID)
                }
            if (hasOverrides && onClearScope != null) {
                val clearPref =
                    Preference(context).apply {
                        key = PREF_CLEAR_KEY
                        title = context.getString(R.string.profile_clear_overrides)
                        isPersistent = false
                        isIconSpaceReserved = false
                        setOnPreferenceClickListener {
                            onClearScope()
                            true
                        }
                    }
                preferenceScreen.addPreference(clearPref)
            }
        }

        if (hasCurated) {
            val title = context.getString(R.string.core_settings_category_preferences)
            val preferencesCategory = createCategory(preferenceScreen.context, preferenceScreen, title)

            addPreferences(
                context = context,
                preferenceGroup = preferencesCategory,
                options = baseOptions + advancedOptions,
                systemID = systemID,
                gameId = gameId,
                scope = scope,
                prefs = prefs,
                vitaInstalled = vitaInstalled,
                hardcoreLocks = hardcoreLocks,
                lockedKey = lockedKey,
                rendererLocks = rendererLocks,
                systemDefaultMap = systemDefaultMap,
            )
        }
    }

    fun addAllCoreOptionsEntry(
        preferenceScreen: PreferenceScreen,
        totalExtraOptions: Int,
    ) {
        if (totalExtraOptions <= 0) return
        val context = preferenceScreen.context
        val subScreen =
            preferenceScreen.preferenceManager.createPreferenceScreen(context).apply {
                key = GameMenuHelper.SECTION_ALL_CORE_OPTIONS
                title = context.getString(R.string.core_settings_all_options_title, totalExtraOptions)
                summary = context.getString(R.string.core_settings_all_options_subtitle)
                isPersistent = false
                isIconSpaceReserved = false
            }
        preferenceScreen.addPreference(subScreen)
    }

    fun addResetDefaultsPreference(
        preferenceScreen: PreferenceScreen,
        onResetDefaults: () -> Unit,
    ) {
        val context = preferenceScreen.context
        val resetPref =
            Preference(context).apply {
                key = PREF_RESET_DEFAULTS_KEY
                title = context.getString(R.string.core_settings_reset_defaults)
                isPersistent = false
                isIconSpaceReserved = false
                setOnPreferenceClickListener {
                    onResetDefaults()
                    true
                }
            }
        preferenceScreen.addPreference(resetPref)
    }

    fun addRawCoreOptions(
        preferenceScreen: PreferenceScreen,
        systemID: String,
        rawOptions: List<CoreOption>,
        gameId: Int?,
        scope: SettingsScope,
        vitaInstalled: Boolean = false,
        hardcoreLocks: Set<String> = emptySet(),
        lockedKey: String? = null,
        rendererLocks: Map<String, Set<RendererOnlyOptions.Renderer>> = emptyMap(),
        systemDefaultMap: Map<String, String> = emptyMap(),
    ) {
        val validOptions = rawOptions.filter { it.optionValues.size >= 2 }
        if (validOptions.isEmpty()) return

        val context = preferenceScreen.context
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        val category =
            createCategory(
                context,
                preferenceScreen,
                context.getString(R.string.core_settings_all_options_title, validOptions.size),
            )

        validOptions.forEach { option ->
            val rawKey = option.variable.key
            val pref =
                buildRawPreference(
                    context = context,
                    option = option,
                    systemID = systemID,
                    gameId = gameId,
                    scope = scope,
                    prefs = prefs,
                    vitaInstalled = vitaInstalled,
                    systemDefaultMap = systemDefaultMap,
                )
            applyLockState(
                context = context,
                preference = pref,
                rawKey = rawKey,
                isBoolean = option.optionValues.toSet() == BOOLEAN_SET,
                lockedKey = lockedKey,
                rendererLocks = rendererLocks,
                hardcoreLocks = hardcoreLocks,
            )
            category.addPreference(pref)
        }
    }

    fun updateLockStatesInPlace(
        preferenceScreen: PreferenceScreen,
        systemID: String,
        gameId: Int?,
        scope: SettingsScope,
        optionKeysWithIsBoolean: List<Pair<String, Boolean>>,
        lockedKey: String?,
        rendererLocks: Map<String, Set<RendererOnlyOptions.Renderer>>,
        hardcoreLocks: Set<String>,
    ) {
        val context = preferenceScreen.context
        optionKeysWithIsBoolean.forEach { (rawKey, isBoolean) ->
            val prefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, scope)
            val preference = preferenceScreen.findPreference<Preference>(prefKey) ?: return@forEach
            applyLockState(
                context = context,
                preference = preference,
                rawKey = rawKey,
                isBoolean = isBoolean,
                lockedKey = lockedKey,
                rendererLocks = rendererLocks,
                hardcoreLocks = hardcoreLocks,
            )
        }
    }

    fun addControllers(
        preferenceScreen: PreferenceScreen,
        systemID: String,
        coreID: CoreID,
        connectedGamePads: Int,
        controllers: Map<Int, List<ControllerConfig>>,
        gameId: Int? = null,
        scope: SettingsScope = SettingsScope.SYSTEM,
    ) {
        val visibleControllers =
            (0 until connectedGamePads)
                .map { it to controllers[it] }
                .filter { (_, controllers) -> controllers != null && controllers.size >= 2 }

        if (visibleControllers.isEmpty()) {
            return
        }

        val context = preferenceScreen.context
        val title = context.getString(R.string.core_settings_category_controllers)
        val category = createCategory(context, preferenceScreen, title)

        visibleControllers
            .forEach { (port, controllers) ->
                val preference = buildControllerPreference(context, systemID, coreID, port, controllers!!, gameId, scope)
                category.addPreference(preference)
            }
    }

    private fun addPreferences(
        context: Context,
        preferenceGroup: PreferenceGroup,
        options: List<LemuroidCoreOption>,
        systemID: String,
        gameId: Int?,
        scope: SettingsScope,
        prefs: SharedPreferences,
        vitaInstalled: Boolean,
        hardcoreLocks: Set<String>,
        lockedKey: String?,
        rendererLocks: Map<String, Set<RendererOnlyOptions.Renderer>>,
        systemDefaultMap: Map<String, String>,
    ) {
        options.forEach { option ->
            val rawKey = option.getKey()
            val isBoolean = option.getEntriesValues().toSet() == BOOLEAN_SET
            val preference =
                convertToPreference(
                    context = context,
                    it = option,
                    systemID = systemID,
                    gameId = gameId,
                    scope = scope,
                    prefs = prefs,
                    vitaInstalled = vitaInstalled,
                    systemDefaultMap = systemDefaultMap,
                )
            applyLockState(
                context = context,
                preference = preference,
                rawKey = rawKey,
                isBoolean = isBoolean,
                lockedKey = lockedKey,
                rendererLocks = rendererLocks,
                hardcoreLocks = hardcoreLocks,
            )
            preferenceGroup.addPreference(preference)
        }
    }

    private fun applyLockState(
        context: Context,
        preference: Preference,
        rawKey: String,
        isBoolean: Boolean,
        lockedKey: String?,
        rendererLocks: Map<String, Set<RendererOnlyOptions.Renderer>>,
        hardcoreLocks: Set<String>,
    ) {
        val hardcoreLocked = rawKey in hardcoreLocks
        val apiLocked = !isBoolean && rawKey == lockedKey
        val rendererOnly = rendererLocks[rawKey]
        val lockMessage =
            when {
                hardcoreLocked -> context.getString(R.string.game_menu_disabled_in_hardcore)
                apiLocked -> context.getString(R.string.core_settings_controlled_by_graphics_api)
                rendererOnly != null -> RendererOnlyOptions.subtitle(context, rendererOnly)
                else -> null
            }

        if (lockMessage != null) {
            preference.isEnabled = false
            preference.summaryProvider = null
            preference.summary = lockMessage
        } else {
            preference.isEnabled = true
            preference.summaryProvider = null
            preference.summary = null
            if (preference is ListPreference) {
                preference.summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
            }
        }
    }

    private fun convertToPreference(
        context: Context,
        it: LemuroidCoreOption,
        systemID: String,
        gameId: Int?,
        scope: SettingsScope,
        prefs: SharedPreferences,
        vitaInstalled: Boolean,
        systemDefaultMap: Map<String, String>,
    ): Preference {
        return if (it.getEntriesValues().toSet() == BOOLEAN_SET) {
            buildSwitchPreference(context, it, systemID, gameId, scope, prefs, systemDefaultMap)
        } else {
            buildListPreference(context, it, systemID, gameId, scope, prefs, vitaInstalled, systemDefaultMap)
        }
    }

    private fun buildRawPreference(
        context: Context,
        option: CoreOption,
        systemID: String,
        gameId: Int?,
        scope: SettingsScope,
        prefs: SharedPreferences,
        vitaInstalled: Boolean,
        systemDefaultMap: Map<String, String>,
    ): Preference {
        val rawKey = option.variable.key
        val entryValuesList = option.optionValues
        val prefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, scope)
        val systemKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID)
        val gameKey =
            gameId?.let { id ->
                CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, id, SettingsScope.GAME)
            }
        val hasGameKeyOverride = gameKey != null && readPrefCoreValue(prefs, gameKey) != null
        val baseDefault =
            systemDefaultMap[rawKey]
                ?: (if (!hasGameKeyOverride) option.variable.value.takeIf { v -> v.isNotEmpty() } else null)
                ?: entryValuesList.first()
        val fallbackValue =
            readPrefCoreValue(prefs, prefKey)
                ?: (if (scope == SettingsScope.GAME) readPrefCoreValue(prefs, systemKey) else null)
                ?: baseDefault

        if (entryValuesList.toSet() == BOOLEAN_SET) {
            val isEnabled = fallbackValue == "enabled"
            return SwitchPreference(context).apply {
                key = prefKey
                title = option.name
                setDefaultValue(isEnabled)
                isChecked = isEnabled
                isIconSpaceReserved = false
            }
        }

        val resolvedDefault = fallbackValue.takeIf { it in entryValuesList } ?: entryValuesList.first()
        val showInstalled = vitaInstalled && scope == SettingsScope.GAME && rawKey == VitaInstallation.RUN_MODE_KEY
        val formattedEntries =
            entryValuesList.map { raw ->
                if (showInstalled && raw == VitaInstallation.RUN_MODE_INSTALL) {
                    context.getString(R.string.vita_run_mode_installed)
                } else {
                    raw.replace('_', ' ').replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
                    }
                }
            }

        return ListPreference(context).apply {
            key = prefKey
            title = option.name
            entries = formattedEntries.toTypedArray()
            entryValues = entryValuesList.toTypedArray()
            setDefaultValue(resolvedDefault)
            setValueIndex(entryValuesList.indexOf(resolvedDefault).coerceAtLeast(0))
            summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
            isIconSpaceReserved = false
        }
    }

    private fun readPrefCoreValue(
        prefs: SharedPreferences,
        prefKey: String,
    ): String? =
        when (val value = prefs.all[prefKey]) {
            is Boolean -> if (value) "enabled" else "disabled"
            is String -> value
            else -> null
        }

    private fun buildListPreference(
        context: Context,
        it: LemuroidCoreOption,
        systemID: String,
        gameId: Int?,
        scope: SettingsScope,
        prefs: SharedPreferences,
        vitaInstalled: Boolean,
        systemDefaultMap: Map<String, String>,
    ): ListPreference {
        val rawKey = it.getKey()
        val prefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, scope)
        val systemKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID)
        val gameKey =
            gameId?.let { id ->
                CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, id, SettingsScope.GAME)
            }
        val hasGameKeyOverride = gameKey != null && readPrefCoreValue(prefs, gameKey) != null
        val entryValuesList = it.getEntriesValues()
        val baseDefault =
            systemDefaultMap[rawKey]
                ?: (if (!hasGameKeyOverride) it.getCurrentValue().takeIf { v -> v.isNotEmpty() } else null)
                ?: entryValuesList.first()
        val fallbackValue =
            readPrefCoreValue(prefs, prefKey)
                ?: (if (scope == SettingsScope.GAME) readPrefCoreValue(prefs, systemKey) else null)
                ?: baseDefault
        if (rawKey == JavaGameFiles.SCREEN_KEY) {
            return buildJavaScreenSizePreference(context, it, prefKey, fallbackValue)
        }
        val resolvedDefault = fallbackValue.takeIf { v -> v in entryValuesList } ?: entryValuesList.first()

        val preference = ListPreference(context)
        preference.key = prefKey
        preference.title = it.getDisplayName(context)
        val showInstalled = vitaInstalled && scope == SettingsScope.GAME && rawKey == VitaInstallation.RUN_MODE_KEY
        preference.entries =
            it.getEntries(context).mapIndexed { index, label ->
                if (showInstalled && entryValuesList.getOrNull(index) == VitaInstallation.RUN_MODE_INSTALL) {
                    context.getString(R.string.vita_run_mode_installed)
                } else {
                    label
                }
            }.toTypedArray()
        preference.entryValues = entryValuesList.toTypedArray()
        preference.setDefaultValue(resolvedDefault)
        preference.setValueIndex(entryValuesList.indexOf(resolvedDefault).coerceAtLeast(0))
        preference.summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
        preference.isIconSpaceReserved = false
        return preference
    }

    private fun buildJavaScreenSizePreference(
        context: Context,
        option: LemuroidCoreOption,
        prefKey: String,
        currentValue: String,
    ): ListPreference {
        val listedValues = option.getEntriesValues()
        val listedEntries = option.getEntries(context)
        val preference = ListPreference(context)

        fun showValue(value: String) {
            val customValue = JavaCustomScreenSize.customValueOf(value, listedValues)
            val customEntry = context.getString(R.string.java_screen_size_custom)
            preference.entries = (listedEntries + listOfNotNull(customValue) + customEntry).toTypedArray()
            preference.entryValues = (listedValues + listOfNotNull(customValue) + CUSTOM_SIZE_ENTRY).toTypedArray()
            preference.value = value.takeIf { it in preference.entryValues } ?: listedValues.first()
        }

        preference.key = prefKey
        preference.title = option.getDisplayName(context)
        showValue(currentValue)
        preference.setDefaultValue(preference.value)
        preference.summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
        preference.isIconSpaceReserved = false
        preference.setOnPreferenceChangeListener { _, newValue ->
            if (newValue == CUSTOM_SIZE_ENTRY) {
                context.findActivity()?.showJavaScreenSizeDialog(preference.value, ::showValue)
            }
            newValue != CUSTOM_SIZE_ENTRY
        }
        return preference
    }

    private fun buildSwitchPreference(
        context: Context,
        it: LemuroidCoreOption,
        systemID: String,
        gameId: Int?,
        scope: SettingsScope,
        prefs: SharedPreferences,
        systemDefaultMap: Map<String, String>,
    ): SwitchPreference {
        val rawKey = it.getKey()
        val prefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, scope)
        val systemKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID)
        val gameKey =
            gameId?.let { id ->
                CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, id, SettingsScope.GAME)
            }
        val hasGameKeyOverride = gameKey != null && readPrefCoreValue(prefs, gameKey) != null
        val baseDefault =
            systemDefaultMap[rawKey]
                ?: (if (!hasGameKeyOverride) it.getCurrentValue().takeIf { v -> v.isNotEmpty() } else null)
                ?: "disabled"
        val fallbackValue =
            readPrefCoreValue(prefs, prefKey)
                ?: (if (scope == SettingsScope.GAME) readPrefCoreValue(prefs, systemKey) else null)
                ?: baseDefault
        val isEnabled = fallbackValue == "enabled"

        val preference = SwitchPreference(context)
        preference.key = prefKey
        preference.title = it.getDisplayName(context)
        preference.setDefaultValue(isEnabled)
        preference.isChecked = isEnabled
        preference.isIconSpaceReserved = false
        return preference
    }

    private fun buildControllerPreference(
        context: Context,
        systemID: String,
        coreID: CoreID,
        port: Int,
        controllerConfigs: List<ControllerConfig>,
        gameId: Int?,
        scope: SettingsScope,
    ): Preference {
        val currentName =
            ControllerConfigsManager.resolveControllerConfig(
                SharedPreferencesHelper.getSharedPreferences(context),
                systemID,
                coreID,
                port,
                controllerConfigs,
                gameId.takeIf { scope == SettingsScope.GAME },
            ).name
        val preference = ListPreference(context)
        preference.key = ControllerConfigsManager.getSharedPreferencesId(systemID, coreID, port, gameId, scope)
        preference.title = context.getString(R.string.core_settings_controller, (port + 1).toString())
        preference.entries = controllerConfigs.map { context.getString(it.displayName) }.toTypedArray()
        preference.entryValues = controllerConfigs.map { it.name }.toTypedArray()
        preference.summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
        preference.isIconSpaceReserved = false
        preference.setDefaultValue(currentName)
        preference.value = currentName
        return preference
    }

    private fun createCategory(
        context: Context,
        preferenceScreen: PreferenceScreen,
        title: String,
    ): PreferenceCategory {
        val category = PreferenceCategory(context)
        preferenceScreen.addPreference(category)
        category.title = title
        category.isIconSpaceReserved = false
        return category
    }
}
