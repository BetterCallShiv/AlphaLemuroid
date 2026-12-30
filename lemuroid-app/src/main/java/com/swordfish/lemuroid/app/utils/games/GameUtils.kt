package com.swordfish.lemuroid.app.utils.games

import android.content.Context
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.Game

class GameUtils {
    companion object {
        fun getGameSubtitle(
            context: Context,
            game: Game,
            publisher: String? = null,
            includeStudio: Boolean = true,
        ): String {
            val systemName = getSystemNameForGame(context, game)
            if (!includeStudio) return systemName
            val studio = publisher?.trim()?.takeIf { it.isNotEmpty() } ?: game.developer?.trim()?.takeIf { it.isNotEmpty() }
            return if (studio != null) {
                "$systemName • $studio"
            } else {
                systemName
            }
        }

        private fun getSystemNameForGame(
            context: Context,
            game: Game,
        ): String {
            val systemTitleResource = GameSystem.findById(game.systemId).shortTitleResId
            return context.getString(systemTitleResource)
        }
    }
}
