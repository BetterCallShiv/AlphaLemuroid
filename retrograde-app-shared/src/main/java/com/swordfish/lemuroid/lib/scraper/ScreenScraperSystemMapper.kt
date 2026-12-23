package com.swordfish.lemuroid.lib.scraper

import com.swordfish.lemuroid.lib.library.SystemID

// Maps Lemuroid SystemID to ScreenScraper's numeric systemeid.

object ScreenScraperSystemMapper {
    fun getSystemEid(systemID: SystemID): Int? {
        return when (systemID) {
            SystemID.GENESIS -> 1
            SystemID.SMS -> 2
            SystemID.NES -> 3
            SystemID.SNES -> 4
            SystemID.GB -> 9
            SystemID.GBC -> 10
            SystemID.GBA -> 12
            SystemID.N64 -> 14
            SystemID.NDS -> 15
            SystemID.NINTENDO_3DS -> 17
            SystemID.SEGACD -> 20
            SystemID.GG -> 21
            SystemID.NGP -> 25
            SystemID.ATARI2600 -> 26
            SystemID.LYNX -> 28
            SystemID.PC_ENGINE -> 31
            SystemID.ATARI7800 -> 41
            SystemID.WS -> 45
            SystemID.WSC -> 46
            SystemID.PSX -> 57
            SystemID.PSP -> 61
            SystemID.FBNEO -> 75
            SystemID.MAME2003PLUS -> 75
            SystemID.NGC -> 82
            SystemID.DOS -> 135
            SystemID.SEGA_32X -> 19
            SystemID.SG1000 -> 109
            SystemID.SUPERGRAFX -> 105
            SystemID.VB -> 11
            SystemID.POKEMINI -> 211
            SystemID.VECTREX -> 102
            SystemID.DREAMCAST -> 23
            SystemID.SATURN -> 22
            SystemID.COLECOVISION -> 48
            SystemID.ATARI5200 -> 40
            SystemID.THREE_DO -> 29
            SystemID.ATARI_JAGUAR -> 27
            SystemID.ATARI800 -> 43
            SystemID.PC_ENGINE_CD -> 114
            SystemID.MSX -> 113
            SystemID.MSX2 -> 116
            SystemID.GAMECUBE -> 13
            SystemID.WII -> 16
            SystemID.PSVITA -> 62
            SystemID.PS2 -> 58
            SystemID.J2ME -> 302
        }
    }

    fun getSystemEid(systemIdString: String): Int? {
        val systemID = runCatching {
            SystemID.values().firstOrNull { it.dbname.equals(systemIdString, ignoreCase = true) || it.name.equals(systemIdString, ignoreCase = true) }
        }.getOrNull()
        return systemID?.let { getSystemEid(it) }
    }
}
