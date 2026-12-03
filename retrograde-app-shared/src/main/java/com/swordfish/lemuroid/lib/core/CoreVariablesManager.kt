package com.swordfish.lemuroid.lib.core

import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.InvalidParameterException

class CoreVariablesManager(
    private val sharedPreferences: Lazy<SharedPreferences>,
    private val directoriesManager: DirectoriesManager,
) {
    suspend fun getOptionsForCore(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
    ): List<CoreVariable> {
        val defaultMap = resolveDefaultSettings(systemID, systemCoreConfig)
        val coreVariables = retrieveCustomCoreVariables(systemID, systemCoreConfig)
        val coreVariablesMap = defaultMap + convertCoreVariablesToMap(coreVariables)
        return convertMapToCoreVariables(coreVariablesMap)
    }

    private suspend fun resolveDefaultSettings(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
    ): Map<String, String> =
        withContext(Dispatchers.IO) {
            val baseDefaults = convertCoreVariablesToMap(systemCoreConfig.defaultSettings)
            when {
                systemID == SystemID.ATARI5200 && "a5200_bios" !in baseDefaults -> {
                    val hasOfficialBios = File(directoriesManager.getSystemDirectory(), "5200.rom").exists()
                    baseDefaults + ("a5200_bios" to if (hasOfficialBios) "official" else "internal")
                }
                systemID == SystemID.THREE_DO && "opera_bios" !in baseDefaults -> {
                    val systemDir = directoriesManager.getSystemDirectory()
                    val preferredBios =
                        THREE_DO_BIOS_PRIORITY.firstOrNull { File(systemDir, it).exists() }
                    if (preferredBios != null) {
                        baseDefaults + ("opera_bios" to preferredBios)
                    } else {
                        baseDefaults
                    }
                }
                else -> baseDefaults
            }
        }

    private fun convertMapToCoreVariables(variablesMap: Map<String, String>): List<CoreVariable> {
        return variablesMap.entries.map { CoreVariable(it.key, it.value) }
    }

    private fun convertCoreVariablesToMap(coreVariables: List<CoreVariable>): Map<String, String> {
        return coreVariables.associate { it.key to it.value }
    }

    private suspend fun retrieveCustomCoreVariables(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
    ): List<CoreVariable> =
        withContext(Dispatchers.IO) {
            val exposedKeys = systemCoreConfig.exposedSettings
            val exposedAdvancedKeys = systemCoreConfig.exposedAdvancedSettings

            val requestedKeys =
                (exposedKeys + exposedAdvancedKeys).map { it.key }
                    .map { computeSharedPreferenceKey(it, systemID.dbname) }

            sharedPreferences.get().all.filter { it.key in requestedKeys }
                .map { (key, value) ->
                    val result =
                        when (value!!) {
                            is Boolean -> if (value as Boolean) "enabled" else "disabled"
                            is String -> value as String
                            else -> throw InvalidParameterException("Invalid setting in SharedPreferences")
                        }
                    CoreVariable(computeOriginalKey(key, systemID.dbname), result)
                }
        }

    companion object {
        private const val RETRO_OPTION_PREFIX = "cv"
        private val THREE_DO_BIOS_PRIORITY =
            listOf(
                "panafz1.bin",
                "panafz10.bin",
                "panafz10-norsa.bin",
                "panafz10e-anvil.bin",
                "goldstar.bin",
                "panafz1j.bin",
                "sanyotry.bin",
            )

        fun computeSharedPreferenceKey(
            retroVariableName: String,
            systemID: String,
        ): String {
            return "${computeSharedPreferencesPrefix(systemID)}$retroVariableName"
        }

        fun computeOriginalKey(
            sharedPreferencesKey: String,
            systemID: String,
        ): String {
            return sharedPreferencesKey.replace(computeSharedPreferencesPrefix(systemID), "")
        }

        private fun computeSharedPreferencesPrefix(systemID: String): String {
            return "${RETRO_OPTION_PREFIX}_${systemID}_"
        }
    }
}
