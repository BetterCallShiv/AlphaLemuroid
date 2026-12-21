package com.swordfish.lemuroid.lib.core

import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import com.fredporciuncula.flow.preferences.FlowSharedPreferences
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.migration.DesmumeMigrationHandler
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class CoresSelection(
    private val sharedPreferencesFactory: Lazy<SharedPreferences>,
    private val desmumeMigrationHandler: DesmumeMigrationHandler,
) {
    private val sharedPreferences by lazy { sharedPreferencesFactory.get() }

    private val flowSharedPreferences by lazy { FlowSharedPreferences(sharedPreferences) }

    data class SelectedCore(
        val system: GameSystem,
        val coreConfig: SystemCoreConfig,
    )

    fun getSelectedCores(): Flow<List<SelectedCore>> {
        val configurableSystems =
            GameSystem.all()
                .filter { system ->
                    val coreConfigs = supportedCoreConfigs(system)
                    coreConfigs.size > 1 || coreConfigs.any { it.coreID.remoteRepoZipPath != null }
                }

        val configurationFlows =
            configurableSystems.map { system ->
                getSelectedCoreConfigForSystem(system)
                    .map { SelectedCore(system, it) }
            }

        return combine(configurationFlows) { it.toList() }
    }

    suspend fun updateCoreConfigForSystem(
        system: GameSystem,
        coreID: CoreID,
    ) = withContext(Dispatchers.IO) {
        sharedPreferences.edit()
            .apply {
                putString(computeSystemPreferenceKey(system.id), coreID.coreName)
                if (system.id == SystemID.NINTENDO_3DS) {
                    putBoolean(KEY_AZAHAR_DEFAULT_MIGRATED, true)
                }
            }
            .commit()
    }

    suspend fun getCoreConfigForSystem(system: GameSystem): SystemCoreConfig {
        return getSelectedCoreConfigForSystem(system).first()
    }

    private fun getSelectedCoreConfigForSystem(system: GameSystem): Flow<SystemCoreConfig> {
        return getSelectedCoreNameForSystem(system)
            .map { coreName ->
                val candidates = supportedCoreConfigs(system).ifEmpty { system.systemCoreConfigs }
                candidates.firstOrNull { it.coreID.coreName == coreName }
                    ?: candidates.first()
            }
    }

    fun hasExplicitSelection(system: GameSystem): Boolean =
        sharedPreferences.contains(computeSystemPreferenceKey(system.id))

    private fun getSelectedCoreNameForSystem(system: GameSystem): Flow<String> {
        return flow {
            val preferenceKey = computeSystemPreferenceKey(system.id)
            if (system.id == SystemID.NINTENDO_3DS) {
                migrateDefault3dsCore(sharedPreferences)
            }
            val currentValue = flowSharedPreferences.sharedPreferences.getString(preferenceKey, null)
            val defaultValue = currentValue ?: getDefaultCoreForSystem(system)

            val preference =
                flowSharedPreferences.getString(
                    preferenceKey,
                    defaultValue,
                )
            emitAll(preference.asFlow())
        }.flowOn(Dispatchers.IO)
    }

    private fun getDefaultCoreForSystem(system: GameSystem): String {
        if (system.id == SystemID.NDS) {
            return if (desmumeMigrationHandler.hasPendingDesmumeSaves()) {
                CoreID.DESMUME.coreName
            } else {
                CoreID.MELONDS.coreName
            }
        }
        return supportedCoreConfigs(system).firstOrNull()?.coreID?.coreName
            ?: system.systemCoreConfigs.first().coreID.coreName
    }

    companion object {
        private const val CORE_SELECTION_BINDING_PREFERENCE_BASE_KEY = "pref_key_core_selection"
        private const val KEY_AZAHAR_DEFAULT_MIGRATED = "pref_key_azahar_default_migrated"

        fun migrateDefault3dsCore(sharedPreferences: SharedPreferences) {
            if (sharedPreferences.getBoolean(KEY_AZAHAR_DEFAULT_MIGRATED, false)) return
            val preferenceKey = computeSystemPreferenceKey(SystemID.NINTENDO_3DS)
            val azaharConfig =
                GameSystem.findById(SystemID.NINTENDO_3DS.dbname)
                    .systemCoreConfigs
                    .firstOrNull { it.coreID == CoreID.AZAHAR }
            val azaharSupported = azaharConfig != null && isCoreConfigSupportedOnDevice(azaharConfig)
            val saved = sharedPreferences.getString(preferenceKey, null)
            sharedPreferences.edit(commit = true) {
                putBoolean(KEY_AZAHAR_DEFAULT_MIGRATED, true)
                if (azaharSupported && saved == CoreID.CITRA.coreName) {
                    remove(preferenceKey)
                }
            }
        }

        fun computeSystemPreferenceKey(systemID: SystemID) =
            "${CORE_SELECTION_BINDING_PREFERENCE_BASE_KEY}_${systemID.dbname}"

        @Volatile
        var deviceSupportCheck: (CoreID) -> Boolean = { true }

        fun isCoreConfigSupportedOnDevice(coreConfig: SystemCoreConfig): Boolean {
            val requiredAbis = coreConfig.supportedOnlyArchitectures
            if (requiredAbis != null && Build.SUPPORTED_ABIS.none { it in requiredAbis }) return false
            return deviceSupportCheck(coreConfig.coreID)
        }

        fun supportedCoreConfigs(system: GameSystem): List<SystemCoreConfig> =
            system.systemCoreConfigs.filter { isCoreConfigSupportedOnDevice(it) }
    }
}
