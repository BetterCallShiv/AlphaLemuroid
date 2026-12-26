package com.swordfish.lemuroid.lib.cheats.cht

import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.sources.Ps2TitleCatalog
import com.swordfish.lemuroid.lib.library.SystemID
import java.util.Locale

data class CheatVersionMismatch(
    val cheatsFor: String,
    val game: String,
) {
    companion object {
        fun find(
            systemId: String,
            entry: OnlineCheatEntry,
            identity: GameIdentity,
        ): CheatVersionMismatch? =
            when (systemId.lowercase(Locale.ROOT)) {
                SystemID.PS2.dbname -> findPs2(entry, identity)
                SystemID.PSP.dbname -> compare(entry.resolvedGameCode, identity.serial)
                SystemID.NINTENDO_3DS.dbname -> compare(entry.resolvedGameCode, identity.threeDsTitleId)
                SystemID.GAMECUBE.dbname,
                SystemID.WII.dbname,
                -> compare(entry.fileName.substringBeforeLast('.'), identity.nintendoGameId6)
                else -> null
            }

        private fun findPs2(
            entry: OnlineCheatEntry,
            identity: GameIdentity,
        ): CheatVersionMismatch? {
            val (serial, crc) = Ps2TitleCatalog.parseEntryName(entry.fileName)
            val mismatch =
                if (crc != null && !identity.ps2ElfCrc.isNullOrBlank()) {
                    compare(crc, identity.ps2ElfCrc)
                } else {
                    compare(serial, identity.serial)
                }
            return mismatch?.copy(
                cheatsFor = listOfNotNull(serial, crc).joinToString("_"),
                game = listOfNotNull(identity.serial, identity.ps2ElfCrc).joinToString("_").uppercase(Locale.ROOT),
            )
        }

        private fun compare(
            cheatCode: String?,
            gameCode: String?,
        ): CheatVersionMismatch? {
            val cheatsFor = cheatCode?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
            val game = gameCode?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
            val sameGame = game.replace("-", "").startsWith(cheatsFor.replace("-", ""))
            return if (sameGame) null else CheatVersionMismatch(cheatsFor, game)
        }
    }
}
