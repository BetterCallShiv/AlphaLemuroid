package com.swordfish.lemuroid.lib.cheats

import com.swordfish.lemuroid.lib.library.SystemID

enum class CheatType(
    val id: String,
    val displayName: String,
    val formatHint: String,
    val systemIds: Set<String>,
    val isMultiLineSupported: Boolean = true,
) {
    NES_GAME_GENIE(
        id = "NES_GAME_GENIE",
        displayName = "Game Genie",
        formatHint = "e.g. GZLAUT or YSAOPE (6 or 8 letters)",
        systemIds = setOf(SystemID.NES.dbname),
        isMultiLineSupported = true,
    ),
    NES_PRO_ACTION_REPLAY(
        id = "NES_PRO_ACTION_REPLAY",
        displayName = "Pro Action Replay",
        formatHint = "e.g. 00001099 or 0010:99",
        systemIds = setOf(SystemID.NES.dbname),
        isMultiLineSupported = true,
    ),
    NES_RAW(
        id = "NES_RAW",
        displayName = "Raw",
        formatHint = "e.g. 0010:99 or 0010:99:00",
        systemIds = setOf(SystemID.NES.dbname),
        isMultiLineSupported = true,
    ),

    SNES_GAME_GENIE(
        id = "SNES_GAME_GENIE",
        displayName = "Game Genie",
        formatHint = "e.g. DDF4-0915 (XXXX-XXXX)",
        systemIds = setOf(SystemID.SNES.dbname),
        isMultiLineSupported = true,
    ),
    SNES_PRO_ACTION_REPLAY(
        id = "SNES_PRO_ACTION_REPLAY",
        displayName = "Pro Action Replay",
        formatHint = "e.g. 7E001099 or 7E0010:99",
        systemIds = setOf(SystemID.SNES.dbname),
        isMultiLineSupported = true,
    ),
    SNES_RAW(
        id = "SNES_RAW",
        displayName = "Raw",
        formatHint = "e.g. 7E0010=99",
        systemIds = setOf(SystemID.SNES.dbname),
        isMultiLineSupported = true,
    ),

    GB_GAME_GENIE(
        id = "GB_GAME_GENIE",
        displayName = "Game Genie",
        formatHint = "e.g. 001-23A or 001-23A-456",
        systemIds = setOf(SystemID.GB.dbname, SystemID.GBC.dbname),
        isMultiLineSupported = true,
    ),
    GB_GAMESHARK(
        id = "GB_GAMESHARK",
        displayName = "GameShark",
        formatHint = "e.g. 01034AD1 (8 hex digits)",
        systemIds = setOf(SystemID.GB.dbname, SystemID.GBC.dbname),
        isMultiLineSupported = true,
    ),

    GBA_ACTION_REPLAY_V3(
        id = "GBA_ACTION_REPLAY_V3",
        displayName = "Action Replay / GameShark",
        formatHint = "e.g. 92660A01 9BEE5435 (8+8 hex digits)",
        systemIds = setOf(SystemID.GBA.dbname),
        isMultiLineSupported = true,
    ),
    GBA_CODEBREAKER(
        id = "GBA_CODEBREAKER",
        displayName = "CodeBreaker",
        formatHint = "e.g. 82003884 0001 (8+4 hex digits)",
        systemIds = setOf(SystemID.GBA.dbname),
        isMultiLineSupported = true,
    ),

    GENESIS_GAME_GENIE(
        id = "GENESIS_GAME_GENIE",
        displayName = "Game Genie",
        formatHint = "e.g. ATBT-AA32 (XXXX-XXXX)",
        systemIds = setOf(SystemID.GENESIS.dbname, SystemID.SEGA_32X.dbname),
        isMultiLineSupported = true,
    ),
    GENESIS_ACTION_REPLAY(
        id = "GENESIS_ACTION_REPLAY",
        displayName = "Pro Action Replay",
        formatHint = "e.g. FFE4A2:0020 or FF0000:FFFF",
        systemIds = setOf(SystemID.GENESIS.dbname, SystemID.SEGACD.dbname, SystemID.SEGA_32X.dbname),
        isMultiLineSupported = true,
    ),

    SMS_GAME_GENIE(
        id = "SMS_GAME_GENIE",
        displayName = "Game Genie",
        formatHint = "e.g. 187-456-4CA or XXX-XXX",
        systemIds = setOf(SystemID.SMS.dbname, SystemID.GG.dbname, SystemID.SG1000.dbname),
        isMultiLineSupported = true,
    ),
    SMS_ACTION_REPLAY(
        id = "SMS_ACTION_REPLAY",
        displayName = "Pro Action Replay",
        formatHint = "e.g. 00DF-CE99 or XXXX:YY",
        systemIds = setOf(SystemID.SMS.dbname, SystemID.GG.dbname, SystemID.SG1000.dbname),
        isMultiLineSupported = true,
    ),

    PSX_GAMESHARK(
        id = "PSX_GAMESHARK",
        displayName = "GameShark",
        formatHint = "e.g. 80097C00 423F (8+4 hex digits)",
        systemIds = setOf(SystemID.PSX.dbname),
        isMultiLineSupported = true,
    ),

    N64_GAMESHARK(
        id = "N64_GAMESHARK",
        displayName = "GameShark",
        formatHint = "e.g. 8033B21E 0008 (8+4 hex digits)",
        systemIds = setOf(SystemID.N64.dbname),
        isMultiLineSupported = true,
    ),

    NDS_ACTION_REPLAY(
        id = "NDS_ACTION_REPLAY",
        displayName = "Action Replay",
        formatHint = "e.g. 020F74EC 0098967F (8+8 hex digits)",
        systemIds = setOf(SystemID.NDS.dbname),
        isMultiLineSupported = true,
    ),

    PSP_CWCHEAT(
        id = "PSP_CWCHEAT",
        displayName = "CWCheat",
        formatHint = "e.g. _L 0x20123456 0x00000001",
        systemIds = setOf(SystemID.PSP.dbname),
        isMultiLineSupported = true,
    ),

    SATURN_ACTION_REPLAY(
        id = "SATURN_ACTION_REPLAY",
        displayName = "Action Replay",
        formatHint = "e.g. 16079DF4 0009 (8+4 hex digits)",
        systemIds = setOf(SystemID.SATURN.dbname),
        isMultiLineSupported = true,
    ),

    PC_ENGINE_RAW(
        id = "PC_ENGINE_RAW",
        displayName = "Raw",
        formatHint = "e.g. 1F0820:03 (XXXXXX:YY)",
        systemIds = setOf(SystemID.SUPERGRAFX.dbname),
        isMultiLineSupported = true,
    ),

    PS2_PNACH(
        id = "PS2_PNACH",
        displayName = "PNACH",
        formatHint = "e.g. patch=1,EE,2028F840,extended,24120052",
        systemIds = setOf(SystemID.PS2.dbname),
        isMultiLineSupported = true,
    ),

    DOLPHIN_GECKO(
        id = "DOLPHIN_GECKO",
        displayName = "Gecko",
        formatHint = "e.g. 041C3374 38030000 (8+8 hex digits)",
        systemIds = setOf(SystemID.GAMECUBE.dbname, SystemID.WII.dbname),
        isMultiLineSupported = true,
    ),
    DOLPHIN_ACTION_REPLAY(
        id = "DOLPHIN_ACTION_REPLAY",
        displayName = "Action Replay",
        formatHint = "e.g. 04570958 FFFFFFFF or XXXX-XXXX-XXXXX",
        systemIds = setOf(SystemID.GAMECUBE.dbname, SystemID.WII.dbname),
        isMultiLineSupported = true,
    ),
    DOLPHIN_PATCH(
        id = "DOLPHIN_PATCH",
        displayName = "OnFrame Patch",
        formatHint = "e.g. 0x8003D50C:dword:0x60000000",
        systemIds = setOf(SystemID.GAMECUBE.dbname, SystemID.WII.dbname),
        isMultiLineSupported = true,
    ),

    N3DS_GATEWAY(
        id = "N3DS_GATEWAY",
        displayName = "Gateway / AR",
        formatHint = "e.g. D3000000 30000000 (8+8 hex digits)",
        systemIds = setOf(SystemID.NINTENDO_3DS.dbname),
        isMultiLineSupported = true,
    ),
    ;

    companion object {
        fun findById(id: String): CheatType? {
            return entries.firstOrNull { it.id == id }
        }

        fun getTypesForSystem(systemId: String): List<CheatType> {
            return entries.filter { it.systemIds.contains(systemId) }
        }

        fun defaultForSystem(systemId: String): CheatType {
            return getTypesForSystem(systemId).firstOrNull() ?: NES_GAME_GENIE
        }
    }
}
