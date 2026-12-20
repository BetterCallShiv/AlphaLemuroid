package com.swordfish.lemuroid.app.shared.settings

import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ControllerConfigsManager(private val sharedPreferences: Lazy<SharedPreferences>) {
    suspend fun getControllerConfigs(
        systemId: SystemID,
        systemCoreConfig: SystemCoreConfig,
        gameId: Int? = null,
    ): Map<Int, ControllerConfig> =
        withContext(Dispatchers.IO) {
            systemCoreConfig.controllerConfigs.entries
                .associate { (port, controllers) ->
                    port to
                        resolveControllerConfig(
                            prefs = sharedPreferences.get(),
                            systemId = systemId.dbname,
                            coreID = systemCoreConfig.coreID,
                            port = port,
                            controllers = controllers,
                            gameId = gameId,
                        )
                }
        }

    companion object {
        const val CONTROLLER_PREFIX = "pref_key_controller_type_"
        private const val CONTROLLER_GAME_PREFIX = "${CONTROLLER_PREFIX}game_"
        const val KEY_PSX_LEFT_JOYSTICK = "psx_left_joystick"
        const val KEY_SWAP_3DS_DPAD_JOYSTICK = "swap_3ds_dpad_joystick"

        fun getSharedPreferencesId(
            systemId: String,
            coreID: CoreID,
            port: Int,
            gameId: Int? = null,
            scope: SettingsScope = SettingsScope.SYSTEM,
        ): String =
            if (scope == SettingsScope.GAME && gameId != null) {
                "${gamePrefix(gameId)}${coreID.coreName}_$port"
            } else {
                "${CONTROLLER_PREFIX}${systemId}_${coreID.coreName}_$port"
            }

        private fun gamePrefix(gameId: Int) = "${CONTROLLER_GAME_PREFIX}${gameId}_"

        fun resolveControllerConfig(
            prefs: SharedPreferences,
            systemId: String,
            coreID: CoreID,
            port: Int,
            controllers: List<ControllerConfig>,
            gameId: Int? = null,
        ): ControllerConfig {
            val gameName =
                gameId?.let {
                    prefs.getString(getSharedPreferencesId(systemId, coreID, port, it, SettingsScope.GAME), null)
                }
            val systemName = prefs.getString(getSharedPreferencesId(systemId, coreID, port), null)
            return controllers.firstOrNull { it.name == gameName }
                ?: controllers.firstOrNull { it.name == systemName }
                ?: controllers.first()
        }

        fun hasGameControllerOverrides(
            prefs: SharedPreferences,
            gameId: Int,
            coreID: CoreID? = null,
        ): Boolean {
            val prefix = gamePrefix(gameId) + coreID?.let { "${it.coreName}_" }.orEmpty()
            return prefs.all.keys.any { it.startsWith(prefix) }
        }

        fun findGamesWithControllerOverrides(prefs: SharedPreferences): Set<Int> =
            prefs.all.keys
                .filter { it.startsWith(CONTROLLER_GAME_PREFIX) }
                .mapNotNull { it.removePrefix(CONTROLLER_GAME_PREFIX).substringBefore('_').toIntOrNull() }
                .toSet()

        fun clearGameControllerConfigs(
            prefs: SharedPreferences,
            gameIds: Collection<Int>,
            coreID: CoreID? = null,
        ) {
            val prefixes = gameIds.map { id -> gamePrefix(id) + coreID?.let { "${it.coreName}_" }.orEmpty() }
            val keysToRemove = prefs.all.keys.filter { key -> prefixes.any { key.startsWith(it) } }
            if (keysToRemove.isEmpty()) return
            val editor = prefs.edit()
            keysToRemove.forEach { editor.remove(it) }
            editor.commit()
        }

        fun promoteGameControllersToSystem(
            prefs: SharedPreferences,
            systemId: String,
            gameId: Int,
        ) {
            val prefix = gamePrefix(gameId)
            val entries = prefs.all.filterKeys { it.startsWith(prefix) }
            if (entries.isEmpty()) return
            val editor = prefs.edit()
            entries.forEach { (key, value) ->
                if (value is String) {
                    editor.putString("${CONTROLLER_PREFIX}${systemId}_${key.removePrefix(prefix)}", value)
                }
            }
            editor.commit()
        }

        fun hasControllerOverridesForCore(
            prefs: SharedPreferences,
            systemId: String,
            coreID: CoreID,
        ): Boolean {
            val prefix = "${CONTROLLER_PREFIX}${systemId}_${coreID.coreName}_"
            return prefs.all.keys.any { it.startsWith(prefix) }
        }

        fun clearControllerConfigsForCore(
            prefs: SharedPreferences,
            systemId: String,
            coreID: CoreID,
        ) {
            val prefix = "${CONTROLLER_PREFIX}${systemId}_${coreID.coreName}_"
            val keysToRemove = prefs.all.keys.filter { it.startsWith(prefix) }
            if (keysToRemove.isEmpty()) return
            val editor = prefs.edit()
            keysToRemove.forEach { editor.remove(it) }
            editor.commit()
        }

        fun clearAllControllerConfigs(prefs: SharedPreferences) {
            val keysToRemove =
                prefs.all.keys.filter {
                    it.startsWith(CONTROLLER_PREFIX) ||
                        it == KEY_PSX_LEFT_JOYSTICK ||
                        it == KEY_SWAP_3DS_DPAD_JOYSTICK
                }
            if (keysToRemove.isEmpty()) return
            val editor = prefs.edit()
            keysToRemove.forEach { editor.remove(it) }
            editor.commit()
        }
    }
}
