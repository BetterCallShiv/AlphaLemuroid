package com.swordfish.lemuroid.app.shared.input

import android.content.Context
import android.view.KeyEvent
import com.swordfish.lemuroid.R
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts

object JavaPhoneKeys {
    const val NO_KEY = -1040

    val STICK_DIRECTIONS: List<Int> =
        listOf(
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP,
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN,
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT,
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT,
        )

    val ALL: List<RetroKey> =
        retroKeysOf(
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_1,
            KeyEvent.KEYCODE_2,
            KeyEvent.KEYCODE_3,
            KeyEvent.KEYCODE_4,
            KeyEvent.KEYCODE_5,
            KeyEvent.KEYCODE_6,
            KeyEvent.KEYCODE_7,
            KeyEvent.KEYCODE_8,
            KeyEvent.KEYCODE_9,
            KeyEvent.KEYCODE_STAR,
            KeyEvent.KEYCODE_0,
            KeyEvent.KEYCODE_POUND,
        )

    private val DEFAULT_KEYS: Map<Int, Int> =
        mapOf(
            KeyEvent.KEYCODE_BUTTON_B to KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_Y to KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_A to KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_X to KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_L1 to KeyEvent.KEYCODE_1,
            KeyEvent.KEYCODE_BUTTON_R1 to KeyEvent.KEYCODE_3,
            KeyEvent.KEYCODE_BUTTON_START to KeyEvent.KEYCODE_5,
            KeyEvent.KEYCODE_BUTTON_L2 to KeyEvent.KEYCODE_7,
            KeyEvent.KEYCODE_BUTTON_R2 to KeyEvent.KEYCODE_9,
            KeyEvent.KEYCODE_BUTTON_THUMBL to KeyEvent.KEYCODE_STAR,
            KeyEvent.KEYCODE_BUTTON_SELECT to KeyEvent.KEYCODE_0,
            KeyEvent.KEYCODE_BUTTON_THUMBR to KeyEvent.KEYCODE_POUND,
        )

    private val DEFAULT_STICK_KEYS: Map<InputKey, RetroKey> =
        bindingsOf(
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP to KeyEvent.KEYCODE_2,
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN to KeyEvent.KEYCODE_8,
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT to KeyEvent.KEYCODE_4,
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT to KeyEvent.KEYCODE_6,
        )

    fun defaultKeys(padBindings: Map<InputKey, RetroKey>): Map<InputKey, RetroKey> =
        defaultButtonKeys(padBindings) + DEFAULT_STICK_KEYS

    fun gameBindings(
        padBindings: Map<InputKey, RetroKey>,
        phoneKeys: Map<InputKey, RetroKey>,
    ): Map<InputKey, RetroKey> {
        val unusedInputs = defaultKeys(padBindings).keys - phoneKeys.keys
        return padBindings + unusedInputs.associateWith { RetroKey(NO_KEY) } + phoneKeys
    }

    fun assign(
        currentKeys: Map<InputKey, RetroKey>,
        phoneKey: RetroKey,
        inputKey: InputKey,
    ): Map<InputKey, RetroKey> {
        val previousInput = currentKeys.entries.firstOrNull { it.value == phoneKey }?.key
        val displacedKey = currentKeys[inputKey]?.takeIf { it != phoneKey }
        val updatedKeys = currentKeys.filterValues { it != phoneKey }.toMutableMap()
        if (previousInput != null && displacedKey != null) {
            updatedKeys[previousInput] = displacedKey
        }
        updatedKeys[inputKey] = phoneKey
        return updatedKeys
    }

    fun displayName(
        context: Context,
        phoneKey: RetroKey,
    ): String =
        when (phoneKey.keyCode) {
            KeyEvent.KEYCODE_BUTTON_B -> context.getString(R.string.java_phone_key_ok)
            KeyEvent.KEYCODE_BUTTON_Y -> context.getString(R.string.java_phone_key_left_soft)
            KeyEvent.KEYCODE_BUTTON_A -> context.getString(R.string.java_phone_key_right_soft)
            KeyEvent.KEYCODE_BUTTON_X -> context.getString(R.string.java_phone_key_clear)
            KeyEvent.KEYCODE_STAR -> "*"
            KeyEvent.KEYCODE_POUND -> "#"
            else -> InputKey(phoneKey.keyCode).displayName()
        }

    private fun defaultButtonKeys(padBindings: Map<InputKey, RetroKey>): Map<InputKey, RetroKey> =
        (padBindings.keys + DEFAULT_KEYS.keys.map(::InputKey))
            .mapNotNull { inputKey ->
                val padKey =
                    padBindings[inputKey]?.keyCode?.takeUnless { it == KeyEvent.KEYCODE_UNKNOWN }
                        ?: inputKey.keyCode
                DEFAULT_KEYS[padKey]?.let { inputKey to RetroKey(it) }
            }
            .toMap()
}
