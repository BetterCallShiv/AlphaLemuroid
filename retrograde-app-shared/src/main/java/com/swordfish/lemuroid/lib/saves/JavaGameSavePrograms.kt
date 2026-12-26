package com.swordfish.lemuroid.lib.saves

import android.content.Context
import android.net.Uri
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser

object JavaGameSavePrograms {
    private const val PREF_KEY_PREFIX = "java_game_saves_program_"

    fun remember(
        context: Context,
        game: Game,
    ) {
        val preferences = SharedPreferencesHelper.getSharedPreferences(context)
        val key = keyOf(game.fileName)
        val program = readProgram(context, game)
        if (preferences.getString(key, null) == program) return
        preferences.edit()
            .apply { if (program == null) remove(key) else putString(key, program) }
            .commit()
    }

    fun isSameProgram(
        context: Context,
        oldFileName: String,
        game: Game,
    ): Boolean {
        val oldProgram =
            SharedPreferencesHelper.getSharedPreferences(context).getString(keyOf(oldFileName), null) ?: return false
        return readProgram(context, game) == oldProgram
    }

    private fun readProgram(
        context: Context,
        game: Game,
    ): String? = DocumentFileParser.readJavaProgram(context, Uri.parse(game.fileUri), game.fileName)

    private fun keyOf(fileName: String): String = PREF_KEY_PREFIX + JavaGameSaves.folderNameOf(fileName)
}
