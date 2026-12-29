package com.swordfish.lemuroid.lib.cheats.sync

import android.content.Context
import com.swordfish.lemuroid.lib.cheats.GameIdentityResolver
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.RomFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.Locale

data class NativeCheatSyncResult(
    val extraCoreVariables: List<CoreVariable> = emptyList(),
    val syncedFilePath: String? = null,
    val missingIdentity: Boolean = false,
)

object NativeCheatSyncManager {
    private const val PREF_RA_ENABLED = "pref_retroachievements_enabled"
    private const val PREF_RA_HARDCORE = "pref_retroachievements_hardcore"
    private const val PREF_RA_SPECTATOR = "pref_retroachievements_spectator"
    val MANAGED_CORE_OPTION_KEYS =
        setOf(
            Ps2CheatSync.CORE_OPTION_CHEATS,
            "dolphin_cheats_enabled",
            "dolphin_cheats_import",
        )

    fun isRetroAchievementsHardcoreActive(context: Context): Boolean {
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        return prefs.getBoolean(PREF_RA_ENABLED, false) &&
            prefs.getBoolean(PREF_RA_HARDCORE, false) &&
            !prefs.getBoolean(PREF_RA_SPECTATOR, false)
    }

    suspend fun syncForGame(
        context: Context,
        game: Game,
        coreId: CoreID?,
        systemDir: File,
        savesDir: File,
        cheats: List<Cheat>,
        hardcoreActive: Boolean,
        dataFiles: List<DataFile> = emptyList(),
        romFiles: RomFiles? = null,
    ): NativeCheatSyncResult =
        withContext(Dispatchers.IO) {
            val isPs2 =
                coreId == CoreID.ARMSX2 ||
                    (coreId == null && game.systemId.equals(SystemID.PS2.dbname, ignoreCase = true))
            val isDolphin =
                coreId == CoreID.DOLPHIN ||
                    (coreId == null &&
                        (game.systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
                            game.systemId.equals(SystemID.WII.dbname, ignoreCase = true)))
            val isThreeDs =
                coreId == CoreID.AZAHAR ||
                    coreId == CoreID.CITRA ||
                    (coreId == null && game.systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true))

            when {
                isPs2 ->
                    runCatching {
                        val identity = GameIdentityResolver.resolve(context, game, dataFiles, romFiles)
                        Ps2CheatSync.sync(
                            systemDir = systemDir,
                            game = game,
                            identity = identity,
                            cheats = cheats,
                            hardcoreActive = hardcoreActive,
                        )
                    }.onFailure {
                        Timber.e(it, "PS2 native cheat sync failed for game %d (%s)", game.id, game.fileName)
                    }.getOrDefault(
                        NativeCheatSyncResult(
                            extraCoreVariables = listOf(CoreVariable(Ps2CheatSync.CORE_OPTION_CHEATS, "disabled")),
                        ),
                    )

                isDolphin ->
                    runCatching {
                        val identity = GameIdentityResolver.resolve(context, game, dataFiles, romFiles)
                        DolphinCheatSync.sync(
                            savesDir = savesDir,
                            game = game,
                            identity = identity,
                            cheats = cheats,
                            hardcoreActive = hardcoreActive,
                        )
                    }.onFailure {
                        Timber.e(it, "Dolphin native cheat sync failed for game %d (%s)", game.id, game.fileName)
                    }.getOrDefault(
                        NativeCheatSyncResult(
                            extraCoreVariables =
                                listOf(
                                    CoreVariable(DolphinCheatSync.CORE_OPTION_CHEATS_ENABLED, "disabled"),
                                    CoreVariable(DolphinCheatSync.CORE_OPTION_CHEATS_IMPORT, "disabled"),
                                ),
                        ),
                    )

                isThreeDs ->
                    runCatching {
                        val identity = GameIdentityResolver.resolve(context, game, dataFiles, romFiles)
                        ThreeDsModManager.syncForLaunch(
                            savesDir = savesDir,
                            titleId = identity.threeDsTitleId,
                            coreId = coreId ?: CoreID.AZAHAR,
                            hardcoreActive = hardcoreActive,
                        )
                        ThreeDsCheatSync.sync(
                            savesDir = savesDir,
                            coreId = coreId ?: CoreID.AZAHAR,
                            game = game,
                            identity = identity,
                            cheats = cheats,
                            hardcoreActive = hardcoreActive,
                        )
                    }.onFailure {
                        Timber.e(it, "3DS native cheat sync failed for game %d (%s)", game.id, game.fileName)
                    }.getOrDefault(NativeCheatSyncResult())

                else -> NativeCheatSyncResult()
            }
        }

    fun mergeCoreVariables(
        base: Array<CoreVariable>,
        overrides: List<CoreVariable>,
    ): Array<CoreVariable> {
        if (overrides.isEmpty()) return base
        val merged = LinkedHashMap<String, String>(base.size + overrides.size)
        for (variable in base) {
            merged[variable.key] = variable.value
        }
        for (variable in overrides) {
            merged[variable.key] = variable.value
        }
        return merged.entries.map { CoreVariable(it.key, it.value) }.toTypedArray()
    }
}
