package com.swordfish.lemuroid.app.shared.settings

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.input.InputKey

data class GameShortcut(
    val type: GameShortcutType,
    val keys: Set<Int>,
) {
    val name: String = keys.joinToString(" + ") { InputKey(it).displayName() }

    companion object {
        fun getDefault(
            inputDevice: InputDevice,
            type: GameShortcutType,
        ): GameShortcut? {
            if (type != GameShortcutType.MENU) return null
            return if (inputDevice.hasKeys(KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR).all { it }) {
                GameShortcut(keys = setOf(KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR), type = type)
            } else if (inputDevice.hasKeys(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START).all { it }) {
                GameShortcut(keys = setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START), type = type)
            } else {
                null
            }
        }
    }
}

enum class GameShortcutType {
    MENU,
    QUICK_LOAD,
    QUICK_SAVE,
    TOGGLE_FAST_FORWARD,
    REWIND,
    QUIT,
    EXIT_APP,
    RESET,
    CAPTURE_SCREENSHOT,
    TOGGLE_AUDIO_MUTE,
    ;

    fun displayName(context: Context): String =
        context.getString(
            when (this) {
                MENU -> R.string.game_shortcut_menu
                QUICK_LOAD -> R.string.game_shortcut_quick_load
                QUICK_SAVE -> R.string.game_menu_state_quick
                TOGGLE_FAST_FORWARD -> R.string.game_shortcut_toggle_speed
                REWIND -> R.string.game_menu_rewind
                QUIT -> R.string.game_shortcut_quit
                EXIT_APP -> R.string.game_shortcut_exit_app
                RESET -> R.string.game_shortcut_reset
                CAPTURE_SCREENSHOT -> R.string.game_shortcut_capture_screenshot
                TOGGLE_AUDIO_MUTE -> R.string.game_shortcut_toggle_audio_mute
            },
        )
}
