package com.swordfish.lemuroid.lib.game

import android.content.Context
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlin.math.absoluteValue

class JavaGameChoice(context: Context, game: Game) {
    private val preferences = SharedPreferencesHelper.getSharedPreferences(context)
    private val key = "$PREF_KEY_PREFIX${game.id}"

    val lastNumber: Int
        get() = preferences.getInt(key, 0).absoluteValue

    val isRemembered: Boolean
        get() = preferences.getInt(key, 0) > 0

    fun store(
        number: Int,
        remember: Boolean,
    ) {
        preferences.edit().putInt(key, if (remember) number else -number).commit()
    }

    companion object {
        const val PREF_KEY_PREFIX = "java_game_choice_game_"
    }
}
