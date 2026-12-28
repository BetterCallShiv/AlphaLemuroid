package com.swordfish.lemuroid.lib.cheats

import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import java.util.Locale

object CheatSupport {
    private const val GAME_GENIE_TYPE_SUFFIX = "_GAME_GENIE"

    private val SUPPORTED_SYSTEMS =
        setOf(
            SystemID.NES.dbname,
            SystemID.SNES.dbname,
            SystemID.GB.dbname,
            SystemID.GBC.dbname,
            SystemID.GBA.dbname,
            SystemID.GENESIS.dbname,
            SystemID.SEGACD.dbname,
            SystemID.SMS.dbname,
            SystemID.GG.dbname,
            SystemID.PSX.dbname,
            SystemID.N64.dbname,
            SystemID.NDS.dbname,
            SystemID.PSP.dbname,
            SystemID.SATURN.dbname,
            SystemID.SEGA_32X.dbname,
            SystemID.SG1000.dbname,
            SystemID.SUPERGRAFX.dbname,
            SystemID.PS2.dbname,
            SystemID.GAMECUBE.dbname,
            SystemID.WII.dbname,
            SystemID.NINTENDO_3DS.dbname,
        )

    private val FILE_BACKED_SYSTEMS =
        setOf(
            SystemID.PS2.dbname,
            SystemID.GAMECUBE.dbname,
            SystemID.WII.dbname,
            SystemID.NINTENDO_3DS.dbname,
        )

    fun isSystemSupported(systemId: String): Boolean {
        return SUPPORTED_SYSTEMS.contains(systemId.lowercase(Locale.ROOT))
    }

    fun getSupportedSystems(): Set<String> = SUPPORTED_SYSTEMS

    fun isFileBackedSystem(systemId: String): Boolean =
        FILE_BACKED_SYSTEMS.contains(systemId.lowercase(Locale.ROOT))

    fun requiresRestartToApply(systemId: String): Boolean =
        isFileBackedSystem(systemId)

    fun canStayInMemory(cheat: Cheat): Boolean =
        !cheat.cheatType.endsWith(GAME_GENIE_TYPE_SUFFIX)

    fun filterApplicableCheats(cheats: List<Cheat>): List<Cheat> {
        val enabledCheats = cheats.filter { it.enabled }
        val enabledMasterCodeIds = enabledCheats.filter { it.isMasterCode }.map { it.id }.toSet()

        val validCheats =
            enabledCheats.filter { cheat ->
                if (cheat.isMasterCode) {
                    true
                } else if (cheat.masterCodeId != null) {
                    enabledMasterCodeIds.contains(cheat.masterCodeId)
                } else {
                    true
                }
            }

        return validCheats.sortedWith(
            compareByDescending<Cheat> { it.isMasterCode }
                .thenBy { it.orderIndex }
                .thenBy { it.id },
        )
    }
}
