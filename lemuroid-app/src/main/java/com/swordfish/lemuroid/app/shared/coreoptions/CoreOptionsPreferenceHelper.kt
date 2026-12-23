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
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.game.JavaGameFiles
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.VitaInstallation
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

object CoreOptionsPreferenceHelper {
    val BOOLEAN_SET = setOf("enabled", "disabled")
    private const val CUSTOM_SIZE_ENTRY = "custom"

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
    ) {
        if (baseOptions.isEmpty() && advancedOptions.isEmpty()) {
            return
        }

        val context = preferenceScreen.context
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)

        if (gameId != null && onScopeChanged != null) {
            val systemLabel =
                GameSystem.findById(systemID)
                    ?.let { context.getString(it.shortTitleResId) }
                    ?: systemID.uppercase()
            val scopePref = ListPreference(context).apply {
                key = "pref_tv_core_options_scope"
                title = context.getString(R.string.profile_tv_scope_title)
                entries = arrayOf(context.getString(R.string.profile_scope_game), systemLabel)
                entryValues = arrayOf(SettingsScope.GAME.name, SettingsScope.SYSTEM.name)
                value = scope.name
                isPersistent = false
                isIconSpaceReserved = false
                summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
                setOnPreferenceChangeListener { _, newValue ->
                    onScopeChanged(SettingsScope.valueOf(newValue as String))
                    true
                }
            }
            preferenceScreen.addPreference(scopePref)

            val hasOverrides =
                if (scope == SettingsScope.GAME) {
                    CoreVariablesManager.hasGameOverrides(prefs, gameId) ||
                        ControllerConfigsManager.hasGameControllerOverrides(prefs, gameId)
                } else {
                    CoreVariablesManager.hasSystemOverrides(prefs, systemID)
                }
            if (hasOverrides && onClearScope != null) {
                val clearPref = Preference(context).apply {
                    key = "pref_tv_core_options_clear"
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

        val title = context.getString(R.string.core_settings_category_preferences)
        val preferencesCategory = createCategory(preferenceScreen.context, preferenceScreen, title)

        addPreferences(
            context,
            preferencesCategory,
            baseOptions + advancedOptions,
            systemID,
            gameId,
            scope,
            prefs,
            vitaInstalled,
            hardcoreLocks,
        )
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
    ) {
        options.forEach { option ->
            val preference = convertToPreference(context, option, systemID, gameId, scope, prefs, vitaInstalled)
            if (option.getKey() in hardcoreLocks) {
                preference.isEnabled = false
                preference.summaryProvider = null
                preference.summary = context.getString(R.string.game_menu_disabled_in_hardcore)
            }
            preferenceGroup.addPreference(preference)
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
    ): Preference {
        return if (it.getEntriesValues().toSet() == BOOLEAN_SET) {
            buildSwitchPreference(context, it, systemID, gameId, scope, prefs)
        } else {
            buildListPreference(context, it, systemID, gameId, scope, prefs, vitaInstalled)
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
    ): ListPreference {
        val prefKey = CoreVariablesManager.computeSharedPreferenceKey(it.getKey(), systemID, gameId, scope)
        val systemKey = CoreVariablesManager.computeSharedPreferenceKey(it.getKey(), systemID)
        val gameKey = gameId?.let { id ->
            CoreVariablesManager.computeSharedPreferenceKey(it.getKey(), systemID, id, SettingsScope.GAME)
        }
        val hasGameKeyOverride = gameKey != null && readPrefCoreValue(prefs, gameKey) != null
        val entryValuesList = it.getEntriesValues()
        val fallbackValue =
            readPrefCoreValue(prefs, prefKey)
                ?: (if (scope == SettingsScope.GAME) readPrefCoreValue(prefs, systemKey) else null)
                ?: (if (!hasGameKeyOverride) it.getCurrentValue().takeIf { v -> v.isNotEmpty() } else null)
                ?: entryValuesList.first()
        if (it.getKey() == JavaGameFiles.SCREEN_KEY) {
            return buildJavaScreenSizePreference(context, it, prefKey, fallbackValue)
        }
        val resolvedDefault = fallbackValue.takeIf { v -> v in entryValuesList } ?: entryValuesList.first()

        val preference = ListPreference(context)
        preference.key = prefKey
        preference.title = it.getDisplayName(context)
        val showInstalled = vitaInstalled && scope == SettingsScope.GAME && it.getKey() == VitaInstallation.RUN_MODE_KEY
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
    ): SwitchPreference {
        val prefKey = CoreVariablesManager.computeSharedPreferenceKey(it.getKey(), systemID, gameId, scope)
        val systemKey = CoreVariablesManager.computeSharedPreferenceKey(it.getKey(), systemID)
        val gameKey = gameId?.let { id ->
            CoreVariablesManager.computeSharedPreferenceKey(it.getKey(), systemID, id, SettingsScope.GAME)
        }
        val hasGameKeyOverride = gameKey != null && readPrefCoreValue(prefs, gameKey) != null
        val fallbackValue =
            readPrefCoreValue(prefs, prefKey)
                ?: (if (scope == SettingsScope.GAME) readPrefCoreValue(prefs, systemKey) else null)
                ?: (if (!hasGameKeyOverride) it.getCurrentValue().takeIf { v -> v.isNotEmpty() } else null)
                ?: "disabled"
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
