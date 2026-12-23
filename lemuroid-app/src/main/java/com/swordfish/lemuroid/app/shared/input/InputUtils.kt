package com.swordfish.lemuroid.app.shared.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.swordfish.lemuroid.app.shared.input.inputclass.getInputClass
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import kotlin.math.abs

internal const val AXIS_PRESS_THRESHOLD = 0.5f

internal fun MotionEvent.resolvePressedMotionKeys(): Set<Int> {
    return buildSet {
        device.getInputClass().getAxesMap().entries
            .forEach { (axis, keyCode) ->
                if (getAxisValue(axis) > AXIS_PRESS_THRESHOLD) {
                    add(keyCode)
                }
            }

        val hatX = getAxisValue(MotionEvent.AXIS_HAT_X)
        if (hatX < -AXIS_PRESS_THRESHOLD) add(KeyEvent.KEYCODE_DPAD_LEFT)
        if (hatX > AXIS_PRESS_THRESHOLD) add(KeyEvent.KEYCODE_DPAD_RIGHT)

        val hatY = getAxisValue(MotionEvent.AXIS_HAT_Y)
        if (hatY < -AXIS_PRESS_THRESHOLD) add(KeyEvent.KEYCODE_DPAD_UP)
        if (hatY > AXIS_PRESS_THRESHOLD) add(KeyEvent.KEYCODE_DPAD_DOWN)
    }
}

internal fun MotionEvent.resolveRightStickKey(): Int? {
    val xAxis = getAxisValue(MotionEvent.AXIS_Z)
    val yAxis = getAxisValue(MotionEvent.AXIS_RZ)
    if (maxOf(abs(xAxis), abs(yAxis)) <= AXIS_PRESS_THRESHOLD) return null
    return if (abs(yAxis) >= abs(xAxis)) {
        if (yAxis < 0f) {
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP
        } else {
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN
        }
    } else {
        if (xAxis < 0f) {
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT
        } else {
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT
        }
    }
}

internal fun inputKeySetOf(vararg keyCodes: Int) = inputKeysOf(*keyCodes).toSet()

internal fun inputKeysOf(vararg keyCodes: Int) = keyCodes.map(::InputKey)

internal fun retroKeysOf(vararg keyCodes: Int) = keyCodes.map(::RetroKey)

internal fun bindingsOf(vararg bindings: Pair<Int, Int>) =
    bindings.associate {
        InputKey(it.first) to RetroKey(it.second)
    }

fun InputDevice.supportsAllKeys(inputKeys: List<InputKey>): Boolean {
    val supportedKeyCodes =
        inputKeys
            .map { it.keyCode }
            .toIntArray()

    return this.hasKeys(*supportedKeyCodes).all { it }
}

fun InputDevice.supportsAnyKey(inputKeys: List<InputKey>): Boolean {
    if (inputKeys.isEmpty()) return false
    val keyCodes = inputKeys.map { it.keyCode }.toIntArray()
    return this.hasKeys(*keyCodes).any { it }
}

fun InputDevice.countSupportedKeys(inputKeys: List<InputKey>): Int {
    if (inputKeys.isEmpty()) return 0
    val keyCodes = inputKeys.map { it.keyCode }.toIntArray()
    return this.hasKeys(*keyCodes).count { it }
}

private val GAMEPAD_DETECTION_KEYS =
    inputKeysOf(
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_BUTTON_SELECT,
        KeyEvent.KEYCODE_BUTTON_L1,
        KeyEvent.KEYCODE_BUTTON_R1,
        KeyEvent.KEYCODE_BUTTON_C,
        KeyEvent.KEYCODE_BUTTON_Z,
    )

// Linux BTN_0..BTN_4 (mapped to BUTTON_1..4 in Generic.kl) are also exposed by
// non-gamepad kernel devices such as headset audio button jacks (e.g. "Button Jack").
// Only treat them as gamepad controls when paired with gamepad/joystick capabilities.
private val NUMBERED_GAMEPAD_KEYS =
    inputKeysOf(
        KeyEvent.KEYCODE_BUTTON_1,
        KeyEvent.KEYCODE_BUTTON_2,
        KeyEvent.KEYCODE_BUTTON_3,
        KeyEvent.KEYCODE_BUTTON_4,
    )

private val GAMEPAD_DETECTION_AXES =
    setOf(
        MotionEvent.AXIS_X,
        MotionEvent.AXIS_Y,
        MotionEvent.AXIS_HAT_X,
        MotionEvent.AXIS_HAT_Y,
        MotionEvent.AXIS_Z,
        MotionEvent.AXIS_RZ,
    )

fun InputDevice.hasJoystickAxes(): Boolean = motionRanges.any { it.axis in GAMEPAD_DETECTION_AXES }

fun InputDevice.hasGamePadSignal(): Boolean {
    if (isVirtual) return false
    if ((sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) return true
    if (supportsAnyKey(GAMEPAD_DETECTION_KEYS)) return true
    if ((sources and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) return false

    return controllerNumber > 0 || hasJoystickAxes() || supportsAnyKey(NUMBERED_GAMEPAD_KEYS)
}

fun InputDevice.hasAnyGamepadKeys(): Boolean {
    if (supportsAnyKey(GAMEPAD_DETECTION_KEYS)) return true
    val hasControllerSource =
        (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            controllerNumber > 0
    return hasControllerSource && supportsAnyKey(NUMBERED_GAMEPAD_KEYS)
}
