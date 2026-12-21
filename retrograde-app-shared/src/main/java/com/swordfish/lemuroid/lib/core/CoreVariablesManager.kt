package com.swordfish.lemuroid.lib.core

import android.content.SharedPreferences
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

class CoreVariablesManager(
    private val sharedPreferences: Lazy<SharedPreferences>,
    private val directoriesManager: DirectoriesManager,
) {
    suspend fun getOptionsForCore(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
        gameId: Int? = null,
    ): List<CoreVariable> {
        val defaultMap =
            resolveDefaultSettings(systemID, systemCoreConfig).let { base ->
                if (systemID == SystemID.PSX &&
                    systemCoreConfig.coreID == CoreID.SWANSTATION &&
                    sharedPreferences.get().getBoolean("psx_left_joystick", false)
                ) {
                    base +
                        ("swanstation_Controller1_ForceAnalog" to "true") +
                        ("swanstation_Controller1_AnalogDPadInDigitalMode" to "false")
                } else {
                    base
                }
            }
        val systemVariables = retrieveCustomCoreVariables(computeSharedPreferencesPrefix(systemID.dbname))
        val gameVariables =
            if (gameId != null) {
                retrieveCustomCoreVariables(computeGameSharedPreferencesPrefix(gameId))
            } else {
                emptyList()
            }
        val coreVariablesMap =
            defaultMap +
                convertCoreVariablesToMap(systemVariables) +
                convertCoreVariablesToMap(gameVariables) +
                convertCoreVariablesToMap(systemCoreConfig.fixedSettings)
        val normalizedVariablesMap =
            if (systemID == SystemID.NINTENDO_3DS) {
                normalize3dsCoreVariables(systemCoreConfig.coreID, coreVariablesMap)
            } else {
                coreVariablesMap
            }
        return convertMapToCoreVariables(normalizedVariablesMap)
    }

    private fun normalize3dsCoreVariables(
        coreID: CoreID,
        variables: Map<String, String>,
    ): Map<String, String> {
        val toAzahar = coreID == CoreID.AZAHAR
        val result = variables.toMutableMap()
        result["citra_layout_option"]?.let { layout ->
            val mapped =
                if (toAzahar) {
                    CITRA_TO_AZAHAR_LAYOUTS[layout]
                } else {
                    CITRA_TO_AZAHAR_LAYOUTS.entries.firstOrNull { it.value == layout }?.key
                }
            if (mapped != null) result["citra_layout_option"] = mapped
        }
        result["citra_resolution_factor"]?.let { factor ->
            val digits = factor.takeWhile { it.isDigit() }.toIntOrNull() ?: return@let
            result["citra_resolution_factor"] =
                if (toAzahar) {
                    digits.coerceIn(1, AZAHAR_MAX_RESOLUTION_FACTOR).toString()
                } else {
                    val clamped = digits.coerceIn(1, CITRA_MAX_RESOLUTION_FACTOR)
                    if (clamped == 1) "1x (Native)" else "${clamped}x"
                }
        }
        result["citra_texture_filter"]?.let { filter ->
            val mapped =
                if (toAzahar) {
                    CITRA_TO_AZAHAR_TEXTURE_FILTERS[filter]
                } else {
                    CITRA_TO_AZAHAR_TEXTURE_FILTERS.entries.firstOrNull { it.value == filter }?.key
                }
            if (mapped != null) result["citra_texture_filter"] = mapped
        }
        val languageKey = if (toAzahar) "citra_language_value" else "citra_language"
        val otherLanguageKey = if (toAzahar) "citra_language" else "citra_language_value"
        if (languageKey !in result) {
            result[otherLanguageKey]?.let { result[languageKey] = it }
        }
        return result
    }

    suspend fun resolveDefaultSettings(
        systemID: SystemID,
        systemCoreConfig: SystemCoreConfig,
    ): Map<String, String> =
        withContext(Dispatchers.IO) {
            val baseDefaults = convertCoreVariablesToMap(systemCoreConfig.defaultSettings)
            when {
                systemID == SystemID.ATARI5200 && "a5200_bios" !in baseDefaults -> {
                    val hasOfficialBios = File(directoriesManager.getSystemDirectory(), "5200.rom").exists()
                    val selected = if (hasOfficialBios) "official" else "internal"
                    Timber.i("Resolved default a5200_bios=%s", selected)
                    baseDefaults + ("a5200_bios" to selected)
                }
                systemID == SystemID.THREE_DO && "opera_bios" !in baseDefaults -> {
                    val systemDir = directoriesManager.getSystemDirectory()
                    val preferredBios =
                        THREE_DO_BIOS_PRIORITY.firstOrNull { File(systemDir, it).exists() }
                    if (preferredBios != null) {
                        Timber.i("Resolved default opera_bios=%s", preferredBios)
                        baseDefaults + ("opera_bios" to preferredBios)
                    } else {
                        baseDefaults
                    }
                }
                systemCoreConfig.coreID == CoreID.SWANSTATION -> {
                    val systemDir = directoriesManager.getSystemDirectory()
                    if (!File(systemDir, "psxonpsp660.bin").exists()) {
                        baseDefaults
                    } else {
                        val fallbackRegions = ArrayList<String>(3)
                        val resolved =
                            buildMap {
                                putAll(baseDefaults)
                                if (!File(systemDir, "scph5500.bin").exists()) {
                                    put("swanstation_BIOS_PathNTSCJ", "psxonpsp660.bin")
                                    fallbackRegions.add("NTSCJ")
                                }
                                if (!File(systemDir, "scph5501.bin").exists()) {
                                    put("swanstation_BIOS_PathNTSCU", "psxonpsp660.bin")
                                    fallbackRegions.add("NTSCU")
                                }
                                if (!File(systemDir, "scph5502.bin").exists()) {
                                    put("swanstation_BIOS_PathPAL", "psxonpsp660.bin")
                                    fallbackRegions.add("PAL")
                                }
                            }
                        if (fallbackRegions.isNotEmpty()) {
                            Timber.i("Using psxonpsp660.bin fallback for SwanStation regions: %s", fallbackRegions.joinToString(","))
                        }
                        resolved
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

    private suspend fun retrieveCustomCoreVariables(prefix: String): List<CoreVariable> =
        withContext(Dispatchers.IO) {
            sharedPreferences.get().all
                .filterKeys { it.startsWith(prefix) }
                .mapNotNull { (key, value) ->
                    val result =
                        when (value) {
                            is Boolean -> if (value) "enabled" else "disabled"
                            is String -> value
                            else -> return@mapNotNull null
                        }
                    CoreVariable(key.removePrefix(prefix), result)
                }
        }

    companion object {
        private const val RETRO_OPTION_PREFIX = "cv"
        private const val AZAHAR_MAX_RESOLUTION_FACTOR = 18
        private const val CITRA_MAX_RESOLUTION_FACTOR = 10
        private val CITRA_TO_AZAHAR_LAYOUTS =
            mapOf(
                "Default Top-Bottom Screen" to "default",
                "Single Screen Only" to "single_screen",
                "Large Screen, Small Screen" to "large_screen",
                "Side by Side" to "side_by_side",
            )
        private val CITRA_TO_AZAHAR_TEXTURE_FILTERS =
            mapOf(
                "Anime4K Ultrafast" to "Anime4K",
            )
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

        fun normalize3dsCoreVariableEntry(
            targetCoreID: CoreID,
            rawKey: String,
            rawValue: Any,
        ): Pair<String, Any> {
            val toAzahar = targetCoreID == CoreID.AZAHAR
            val normalizedKey =
                when (rawKey) {
                    "citra_language", "citra_language_value" ->
                        if (toAzahar) "citra_language_value" else "citra_language"
                    else -> rawKey
                }
            if (rawValue !is String) {
                return normalizedKey to rawValue
            }
            val normalizedValue =
                when (normalizedKey) {
                    "citra_layout_option" ->
                        if (toAzahar) {
                            CITRA_TO_AZAHAR_LAYOUTS[rawValue] ?: rawValue
                        } else {
                            CITRA_TO_AZAHAR_LAYOUTS.entries.firstOrNull { it.value == rawValue }?.key ?: rawValue
                        }
                    "citra_resolution_factor" -> {
                        val digits = rawValue.takeWhile { it.isDigit() }.toIntOrNull()
                        if (digits == null) {
                            rawValue
                        } else if (toAzahar) {
                            digits.coerceIn(1, AZAHAR_MAX_RESOLUTION_FACTOR).toString()
                        } else {
                            val clamped = digits.coerceIn(1, CITRA_MAX_RESOLUTION_FACTOR)
                            if (clamped == 1) "1x (Native)" else "${clamped}x"
                        }
                    }
                    "citra_texture_filter" ->
                        if (toAzahar) {
                            CITRA_TO_AZAHAR_TEXTURE_FILTERS[rawValue] ?: rawValue
                        } else {
                            CITRA_TO_AZAHAR_TEXTURE_FILTERS.entries.firstOrNull { it.value == rawValue }?.key ?: rawValue
                        }
                    else -> rawValue
                }
            return normalizedKey to normalizedValue
        }

        fun computeSharedPreferenceKey(
            retroVariableName: String,
            systemID: String,
            gameId: Int? = null,
            scope: SettingsScope = SettingsScope.SYSTEM,
        ): String {
            return if (scope == SettingsScope.GAME && gameId != null) {
                "${computeGameSharedPreferencesPrefix(gameId)}$retroVariableName"
            } else {
                "${computeSharedPreferencesPrefix(systemID)}$retroVariableName"
            }
        }

        fun computeOriginalKey(
            sharedPreferencesKey: String,
            systemID: String,
        ): String {
            return sharedPreferencesKey.removePrefix(computeSharedPreferencesPrefix(systemID))
        }

        fun hasGameOverrides(
            sharedPreferences: SharedPreferences,
            gameId: Int,
        ): Boolean {
            val prefix = computeGameSharedPreferencesPrefix(gameId)
            return sharedPreferences.all.keys.any { it.startsWith(prefix) }
        }

        fun hasSystemOverrides(
            sharedPreferences: SharedPreferences,
            systemID: String,
        ): Boolean {
            val prefix = computeSharedPreferencesPrefix(systemID)
            return sharedPreferences.all.keys.any { it.startsWith(prefix) }
        }

        fun promoteGameOverridesToSystem(
            sharedPreferences: SharedPreferences,
            systemID: String,
            gameId: Int,
        ): Boolean {
            val gamePrefix = computeGameSharedPreferencesPrefix(gameId)
            val entries = sharedPreferences.all.filterKeys { it.startsWith(gamePrefix) }
            if (entries.isEmpty()) return false
            val editor = sharedPreferences.edit()
            entries.forEach { (key, value) ->
                val rawKey = key.removePrefix(gamePrefix)
                val targetKey = computeSharedPreferenceKey(rawKey, systemID)
                when (value) {
                    is Boolean -> editor.putBoolean(targetKey, value)
                    is String -> editor.putString(targetKey, value)
                }
            }
            return editor.commit()
        }

        fun clearCustomCoreVariables(
            sharedPreferences: SharedPreferences,
            systemID: String,
            gameId: Int? = null,
            scope: SettingsScope = SettingsScope.SYSTEM,
        ) {
            val prefix =
                if (scope == SettingsScope.GAME && gameId != null) {
                    computeGameSharedPreferencesPrefix(gameId)
                } else {
                    computeSharedPreferencesPrefix(systemID)
                }
            val keysToRemove = sharedPreferences.all.keys.filter { it.startsWith(prefix) }
            if (keysToRemove.isEmpty()) return
            val editor = sharedPreferences.edit()
            keysToRemove.forEach { editor.remove(it) }
            editor.commit()
        }

        fun getCustomCoreVariablesSync(
            sharedPreferences: SharedPreferences,
            systemID: String,
            gameId: Int? = null,
            scope: SettingsScope = SettingsScope.SYSTEM,
        ): Map<String, String> {
            return getTypedCoreVariablesSync(sharedPreferences, systemID, gameId, scope)
                .mapValues { (_, value) ->
                    when (value) {
                        is Boolean -> if (value) "enabled" else "disabled"
                        else -> value.toString()
                    }
                }
        }

        fun getTypedCoreVariablesSync(
            sharedPreferences: SharedPreferences,
            systemID: String,
            gameId: Int? = null,
            scope: SettingsScope = SettingsScope.SYSTEM,
        ): Map<String, Any> {
            val prefix =
                if (scope == SettingsScope.GAME && gameId != null) {
                    computeGameSharedPreferencesPrefix(gameId)
                } else {
                    computeSharedPreferencesPrefix(systemID)
                }
            val result = LinkedHashMap<String, Any>()
            sharedPreferences.all.forEach { (key, value) ->
                if (!key.startsWith(prefix)) return@forEach
                if (value is Boolean || value is String) {
                    result[key.removePrefix(prefix)] = value
                }
            }
            return result
        }

        fun putTypedCoreVariables(
            sharedPreferences: SharedPreferences,
            systemID: String,
            gameId: Int? = null,
            scope: SettingsScope = SettingsScope.SYSTEM,
            entries: Map<String, Any>,
            commit: Boolean = true,
        ): Boolean {
            val validEntries = entries.filterKeys { it.isNotBlank() }
            if (validEntries.isEmpty()) return true
            val editor = sharedPreferences.edit()
            validEntries.forEach { (rawKey, value) ->
                val prefKey = computeSharedPreferenceKey(rawKey, systemID, gameId, scope)
                when (value) {
                    is Boolean -> editor.putBoolean(prefKey, value)
                    is String -> editor.putString(prefKey, value)
                }
            }
            return if (commit) {
                editor.commit()
            } else {
                editor.apply()
                true
            }
        }

        fun removeCustomCoreVariable(
            sharedPreferences: SharedPreferences,
            prefKey: String,
        ): Boolean = sharedPreferences.edit().remove(prefKey).commit()

        fun findGamesWithCoreOverrides(sharedPreferences: SharedPreferences): Set<Int> {
            val prefix = "${RETRO_OPTION_PREFIX}_game_"
            val ids = LinkedHashSet<Int>()
            sharedPreferences.all.keys.forEach { key ->
                if (!key.startsWith(prefix)) return@forEach
                val rest = key.removePrefix(prefix)
                val underscore = rest.indexOf('_')
                if (underscore <= 0) return@forEach
                val id = rest.substring(0, underscore).toIntOrNull() ?: return@forEach
                ids.add(id)
            }
            return ids
        }

        fun clearCoreSpecificVariables(
            sharedPreferences: SharedPreferences,
            systemID: String,
            coreKeys: Set<String>,
            corePrefixes: List<String>,
            excludedKeys: Set<String> = emptySet(),
            siblingPrefixes: List<String> = emptyList(),
            gameIds: List<Int> = emptyList(),
            includeSystemScope: Boolean = true,
            includeGameScope: Boolean = false,
            clearAllForSystemIfUnmatched: Boolean = false,
        ) {
            fun matchesCore(rawKey: String): Boolean {
                if (rawKey in excludedKeys) return false
                if (siblingPrefixes.any { rawKey.startsWith(it) && rawKey !in coreKeys }) return false
                if (clearAllForSystemIfUnmatched) return true
                if (rawKey in coreKeys) return true
                return corePrefixes.any { rawKey.startsWith(it) }
            }

            val toRemove = ArrayList<String>()
            val allKeys = sharedPreferences.all.keys
            if (includeSystemScope) {
                val sysPrefix = computeSharedPreferencesPrefix(systemID)
                allKeys.forEach { key ->
                    if (key.startsWith(sysPrefix) && matchesCore(key.removePrefix(sysPrefix))) {
                        toRemove.add(key)
                    }
                }
            }
            if (includeGameScope) {
                gameIds.forEach { gameId ->
                    val gamePrefix = computeGameSharedPreferencesPrefix(gameId)
                    allKeys.forEach { key ->
                        if (key.startsWith(gamePrefix) && matchesCore(key.removePrefix(gamePrefix))) {
                            toRemove.add(key)
                        }
                    }
                }
            }
            if (toRemove.isEmpty()) return
            val editor = sharedPreferences.edit()
            toRemove.forEach { editor.remove(it) }
            editor.commit()
        }

        fun clearAllCoreOverrides(sharedPreferences: SharedPreferences) {
            val prefix = "${RETRO_OPTION_PREFIX}_"
            val keysToRemove = sharedPreferences.all.keys.filter { it.startsWith(prefix) }
            if (keysToRemove.isEmpty()) return
            val editor = sharedPreferences.edit()
            keysToRemove.forEach { editor.remove(it) }
            editor.commit()
        }

        private fun computeSharedPreferencesPrefix(systemID: String): String {
            return "${RETRO_OPTION_PREFIX}_${systemID}_"
        }

        private fun computeGameSharedPreferencesPrefix(gameId: Int): String {
            return "${RETRO_OPTION_PREFIX}_game_${gameId}_"
        }
    }
}
