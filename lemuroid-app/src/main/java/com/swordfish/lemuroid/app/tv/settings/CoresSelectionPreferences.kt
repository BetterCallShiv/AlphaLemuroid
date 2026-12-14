package com.swordfish.lemuroid.app.tv.settings

import android.content.Context
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

class CoresSelectionPreferences {
    fun addCoresSelectionPreferences(preferenceScreen: PreferenceScreen) {
        val context = preferenceScreen.context
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        CoresSelection.migrateDefault3dsCore(prefs)

        GameSystem.all()
            .filter { CoresSelection.supportedCoreConfigs(it).size > 1 }
            .forEach {
                preferenceScreen.addPreference(createPreference(context, it))
            }
    }

    private fun createPreference(
        context: Context,
        system: GameSystem,
    ): Preference {
        val preference = ListPreference(context)
        preference.key = CoresSelection.computeSystemPreferenceKey(system.id)
        preference.title = context.getString(system.titleResId)
        preference.isIconSpaceReserved = false
        preference.summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
        val coreConfigs = CoresSelection.supportedCoreConfigs(system)
        preference.setDefaultValue(coreConfigs.map { it.coreID.coreName }.first())
        preference.isEnabled = coreConfigs.size > 1

        preference.entries =
            coreConfigs
                .map { it.coreID.coreDisplayName }
                .toTypedArray()

        preference.entryValues =
            coreConfigs
                .map { it.coreID.coreName }
                .toTypedArray()

        preference.setOnPreferenceChangeListener { _, _ ->
            LibraryIndexScheduler.scheduleCoreUpdate(context.applicationContext)
            true
        }

        return preference
    }
}
