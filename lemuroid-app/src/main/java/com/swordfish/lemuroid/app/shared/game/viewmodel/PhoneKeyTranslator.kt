package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.view.KeyEvent
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.JavaPhoneKeys
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts

internal class PhoneKeyTranslator {
    private val pressedStickKeys = mutableMapOf<Int, Int>()

    fun translateButton(keyCode: Int): Int = PHONE_KEYS_BY_BUTTON[keyCode] ?: keyCode

    fun updateStick(
        xAxis: Float,
        yAxis: Float,
        bindings: Map<InputKey, RetroKey>,
    ): List<Pair<Int, Boolean>> {
        val changes = mutableListOf<Pair<Int, Boolean>>()
        JavaPhoneKeys.STICK_DIRECTIONS.forEach { direction ->
            val value =
                when (direction) {
                    ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP -> -yAxis
                    ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN -> yAxis
                    ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT -> -xAxis
                    else -> xAxis
                }
            val pressedKey = pressedStickKeys[direction]
            if (pressedKey != null && value <= STICK_RELEASE_THRESHOLD) {
                pressedStickKeys.remove(direction)
                changes.add(pressedKey to false)
            } else if (pressedKey == null && value > STICK_PRESS_THRESHOLD) {
                val phoneKey = bindings[InputKey(direction)]?.keyCode
                if (phoneKey != null && phoneKey != JavaPhoneKeys.NO_KEY) {
                    pressedStickKeys[direction] = phoneKey
                    changes.add(phoneKey to true)
                }
            }
        }
        return changes.sortedBy { (_, pressed) -> pressed }
    }

    companion object {
        private const val STICK_PRESS_THRESHOLD = 0.5f
        private const val STICK_RELEASE_THRESHOLD = 0.4f

        private val PHONE_KEYS_BY_BUTTON =
            mapOf(
                KeyEvent.KEYCODE_BUTTON_L2 to KeyEvent.KEYCODE_7,
                KeyEvent.KEYCODE_BUTTON_R2 to KeyEvent.KEYCODE_9,
                KeyEvent.KEYCODE_BUTTON_THUMBL to KeyEvent.KEYCODE_STAR,
                KeyEvent.KEYCODE_BUTTON_THUMBR to KeyEvent.KEYCODE_POUND,
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP to KeyEvent.KEYCODE_2,
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN to KeyEvent.KEYCODE_8,
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT to KeyEvent.KEYCODE_4,
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT to KeyEvent.KEYCODE_6,
                KeyEvent.KEYCODE_NUMPAD_0 to KeyEvent.KEYCODE_0,
                KeyEvent.KEYCODE_NUMPAD_1 to KeyEvent.KEYCODE_1,
                KeyEvent.KEYCODE_NUMPAD_2 to KeyEvent.KEYCODE_2,
                KeyEvent.KEYCODE_NUMPAD_3 to KeyEvent.KEYCODE_3,
                KeyEvent.KEYCODE_NUMPAD_4 to KeyEvent.KEYCODE_4,
                KeyEvent.KEYCODE_NUMPAD_5 to KeyEvent.KEYCODE_5,
                KeyEvent.KEYCODE_NUMPAD_6 to KeyEvent.KEYCODE_6,
                KeyEvent.KEYCODE_NUMPAD_7 to KeyEvent.KEYCODE_7,
                KeyEvent.KEYCODE_NUMPAD_8 to KeyEvent.KEYCODE_8,
                KeyEvent.KEYCODE_NUMPAD_9 to KeyEvent.KEYCODE_9,
                KeyEvent.KEYCODE_NUMPAD_MULTIPLY to KeyEvent.KEYCODE_STAR,
                KeyEvent.KEYCODE_NUMPAD_DIVIDE to KeyEvent.KEYCODE_POUND,
            )

        val KEYBOARD_KEYS: Set<Int> =
            (KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9).toSet() +
                (KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) +
                setOf(
                    KeyEvent.KEYCODE_STAR,
                    KeyEvent.KEYCODE_POUND,
                    KeyEvent.KEYCODE_NUMPAD_MULTIPLY,
                    KeyEvent.KEYCODE_NUMPAD_DIVIDE,
                )
    }
}
