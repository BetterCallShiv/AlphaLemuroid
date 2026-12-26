package com.swordfish.lemuroid.lib.cheats.cht

import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.io.OutputStream

class ChtExportManager {
    fun export(
        outputStream: OutputStream,
        cheats: List<Cheat>,
        systemId: String? = cheats.firstOrNull()?.systemId,
    ) {
        when {
            systemId.equals(SystemID.PS2.dbname, ignoreCase = true) ->
                ChtSerializer.serializePnach(outputStream, cheats)
            systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
                systemId.equals(SystemID.WII.dbname, ignoreCase = true) ->
                ChtSerializer.serializeDolphinIni(outputStream, cheats)
            systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true) ->
                ChtSerializer.serializeThreeDsGateway(outputStream, cheats)
            else ->
                ChtSerializer.serialize(outputStream, cheats)
        }
    }

    companion object {
        fun buildSafeExportFileName(game: Game): String {
            val safeTitle =
                game.title
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    .trim()
                    .ifEmpty { "game" }
            val ext =
                when {
                    game.systemId.equals(SystemID.PS2.dbname, ignoreCase = true) -> "pnach"
                    game.systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
                        game.systemId.equals(SystemID.WII.dbname, ignoreCase = true) -> "ini"
                    game.systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true) -> "txt"
                    else -> "cht"
                }
            return "$safeTitle.$ext"
        }
    }
}
