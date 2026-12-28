package com.swordfish.lemuroid.app.shared.settings

import android.view.InputDevice
import android.view.KeyEvent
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

    fun displayName(): String =
        when (this) {
            PREVIOUS_TAB -> "Previous Tab"
            NEXT_TAB -> "Next Tab"
            QUICK_JUMP_PREV -> "Quick Jump Back (A-Z)"
            QUICK_JUMP_NEXT -> "Quick Jump Forward (A-Z)"
            HOME -> "Home"
            SEARCH -> "Search"
            FAVORITES -> "Favorites"
            SYSTEMS -> "Systems"
            SETTINGS -> "Settings"
            GAME_DETAILS -> "Game Details"
        }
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
