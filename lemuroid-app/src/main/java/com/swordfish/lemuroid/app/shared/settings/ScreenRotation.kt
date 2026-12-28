package com.swordfish.lemuroid.app.shared.settings

import android.app.Activity
import android.content.pm.ActivityInfo
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

object ScreenRotation {
    fun apply(
        activity: Activity,
        game: Game? = null,
    ) {
        if (TVHelper.isTV(activity)) return
        val display =
            GameProfileConfig.resolveDisplay(
                prefs = SharedPreferencesHelper.getSharedPreferences(activity),
                scope = if (game != null) SettingsScope.GAME else SettingsScope.GLOBAL,
                gameId = game?.id,
                systemId = game?.systemId,
                globalKeys = SettingsManager.globalDisplayKeys(activity),
            )
        activity.requestedOrientation =
            when (display.screenRotation) {
                GameProfileConfig.SCREEN_ROTATION_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                GameProfileConfig.SCREEN_ROTATION_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                GameProfileConfig.SCREEN_ROTATION_REVERSE_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
    }
}
