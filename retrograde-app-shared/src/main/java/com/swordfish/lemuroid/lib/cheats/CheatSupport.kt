package com.swordfish.lemuroid.lib.cheats

import com.swordfish.lemuroid.lib.library.SystemID

object CheatSupport {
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
        )

    fun isSystemSupported(systemId: String): Boolean {
        return SUPPORTED_SYSTEMS.contains(systemId)
    }

    fun getSupportedSystems(): Set<String> = SUPPORTED_SYSTEMS
}
