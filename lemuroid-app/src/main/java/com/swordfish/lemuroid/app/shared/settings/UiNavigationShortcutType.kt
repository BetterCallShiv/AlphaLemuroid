package com.swordfish.lemuroid.app.shared.settings

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerInputMath
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.hasGamePadSignal
import kotlinx.serialization.Serializable

@Serializable
enum class UiNavigationShortcutType {
    PREVIOUS_TAB,
    NEXT_TAB,
    QUICK_JUMP_PREV,
    QUICK_JUMP_NEXT,
    SEARCH,
    HOME,
    FAVORITES,
    SYSTEMS,
    SETTINGS,
    GAME_DETAILS;

    fun displayName(context: Context): String =
        context.getString(
            when (this) {
                PREVIOUS_TAB -> R.string.ui_shortcut_previous_tab
                NEXT_TAB -> R.string.ui_shortcut_next_tab
                QUICK_JUMP_PREV -> R.string.ui_shortcut_quick_jump_back
                QUICK_JUMP_NEXT -> R.string.ui_shortcut_quick_jump_forward
                HOME -> R.string.title_home
                SEARCH -> R.string.title_search
                FAVORITES -> R.string.favorites
                SYSTEMS -> R.string.title_systems
                SETTINGS -> R.string.title_settings
                GAME_DETAILS -> R.string.ui_shortcut_game_details
            },
        )
}

data class UiNavigationShortcut(
    val type: UiNavigationShortcutType,
    val keys: Set<Int>,
) {
    val name: String = keys.joinToString(" + ") { InputKey(it).displayName() }

    companion object {
        fun getDefault(
            inputDevice: InputDevice,
            type: UiNavigationShortcutType,
        ): UiNavigationShortcut? {
            val defaultKey =
                when (type) {
                    UiNavigationShortcutType.PREVIOUS_TAB -> KeyEvent.KEYCODE_BUTTON_L1
                    UiNavigationShortcutType.NEXT_TAB -> KeyEvent.KEYCODE_BUTTON_R1
                    UiNavigationShortcutType.QUICK_JUMP_PREV -> KeyEvent.KEYCODE_BUTTON_L2
                    UiNavigationShortcutType.QUICK_JUMP_NEXT -> KeyEvent.KEYCODE_BUTTON_R2
                    UiNavigationShortcutType.SEARCH -> KeyEvent.KEYCODE_BUTTON_START
                    UiNavigationShortcutType.HOME -> KeyEvent.KEYCODE_BUTTON_SELECT
                    UiNavigationShortcutType.GAME_DETAILS -> KeyEvent.KEYCODE_BUTTON_X
                    UiNavigationShortcutType.FAVORITES,
                    UiNavigationShortcutType.SYSTEMS,
                    UiNavigationShortcutType.SETTINGS,
                    -> return null
                }
            val isGamepad =
                ControllerInputMath.isGamepadOrJoystick(inputDevice.sources) ||
                    inputDevice.hasGamePadSignal()
            if (!isGamepad && !inputDevice.hasKeys(defaultKey).all { it }) {
                return null
            }
            return UiNavigationShortcut(type = type, keys = setOf(defaultKey))
        }
    }
}
