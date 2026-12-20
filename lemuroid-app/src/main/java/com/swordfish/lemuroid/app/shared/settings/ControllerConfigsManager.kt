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
    ): Map<Int, ControllerConfig> =
        withContext(Dispatchers.IO) {
            systemCoreConfig.controllerConfigs.entries
                .associate { (port, controllers) ->
                    val currentName =
                        sharedPreferences.get().getString(
                            getSharedPreferencesId(systemId.dbname, systemCoreConfig.coreID, port),
                            null,
                        )

                    val currentController =
                        controllers
                            .firstOrNull { it.name == currentName } ?: controllers.first()

                    port to currentController
                }
        }

    companion object {
        private const val CONTROLLER_PREFIX = "pref_key_controller_type_"
        const val KEY_PSX_LEFT_JOYSTICK = "psx_left_joystick"
        const val KEY_SWAP_3DS_DPAD_JOYSTICK = "swap_3ds_dpad_joystick"

        fun getSharedPreferencesId(
            systemId: String,
            coreID: CoreID,
            port: Int,
        ) = "${CONTROLLER_PREFIX}${systemId}_${coreID.coreName}_$port"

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
