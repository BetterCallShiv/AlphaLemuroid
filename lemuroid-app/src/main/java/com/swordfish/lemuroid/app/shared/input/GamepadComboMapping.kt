package com.swordfish.lemuroid.app.shared.input

import android.view.KeyEvent
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.settings.MAX_COMBO_CUSTOM_LABEL_LENGTH
import com.swordfish.touchinput.radial.settings.MAX_COMBO_MEMBER_KEYS
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.minMemberKeysForCombo
import com.swordfish.touchinput.radial.settings.turboRateHz
import kotlinx.serialization.Serializable

@Serializable
enum class GamepadComboTriggerMode {
    HOLD,
    TOGGLE,
}

@Serializable
data class GamepadComboMapping(
    val id: String,
    val inputKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN,
    val outputKeyCodes: List<Int>,
    val triggerMode: GamepadComboTriggerMode = GamepadComboTriggerMode.HOLD,
    val turboEnabled: Boolean = false,
    val turboSpeed: Float = TouchControllerSettingsManager.DEFAULT_TURBO_SPEED,
    val customLabel: String? = null,
) {
    val isBound: Boolean
        get() = inputKeyCode != KeyEvent.KEYCODE_UNKNOWN && normalizedOutputs.isNotEmpty()

    val normalizedOutputs: List<Int>
        get() = normalizeGamepadComboOutputKeys(outputKeyCodes, turboEnabled)

    fun sanitized(): GamepadComboMapping {
        val normalizedKeys =
            outputKeyCodes
                .mapNotNull(::normalizeGamepadOutputKeyCode)
                .distinct()
                .take(MAX_COMBO_MEMBER_KEYS)
        return copy(
            outputKeyCodes = normalizedKeys,
            turboSpeed = TouchControllerSettingsManager.quantizeTurboSpeed(turboSpeed),
            customLabel = customLabel?.trim()?.take(MAX_COMBO_CUSTOM_LABEL_LENGTH)?.takeIf { it.isNotEmpty() },
        )
    }

    fun formatOutputsLabel(): String {
        val keys = outputKeyCodes.mapNotNull(::normalizeGamepadOutputKeyCode).distinct()
        if (keys.isEmpty()) return ""
        return keys.joinToString(" + ") { formatGamepadComboOutputLabel(it) }
    }

    fun displayTitle(): String {
        val cleanCustom = customLabel?.trim()?.take(MAX_COMBO_CUSTOM_LABEL_LENGTH)?.takeIf { it.isNotEmpty() }
        val outputs = formatOutputsLabel()
        val baseTitle =
            when {
                cleanCustom != null && outputs.isNotEmpty() -> "$cleanCustom ($outputs)"
                cleanCustom != null -> cleanCustom
                outputs.isNotEmpty() -> outputs
                else -> "Combo"
            }
        val badges =
            buildList {
                if (triggerMode == GamepadComboTriggerMode.TOGGLE) {
                    add("Toggle")
                }
                if (turboEnabled) {
                    add("Turbo ${turboRateHz(turboSpeed)}Hz")
                }
            }
        return if (badges.isEmpty()) {
            baseTitle
        } else {
            "$baseTitle • ${badges.joinToString(" • ")}"
        }
    }

    fun inputKeyDisplayName(): String = InputKey(inputKeyCode).displayName()

    companion object {
        val PRIMARY_OUTPUT_KEY_CODES: List<Int> =
            listOf(
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y,
                KeyEvent.KEYCODE_BUTTON_L1,
                KeyEvent.KEYCODE_BUTTON_R1,
                KeyEvent.KEYCODE_BUTTON_L2,
                KeyEvent.KEYCODE_BUTTON_R2,
                KeyEvent.KEYCODE_BUTTON_THUMBL,
                KeyEvent.KEYCODE_BUTTON_THUMBR,
            )

        val SECONDARY_OUTPUT_KEY_CODES: List<Int> =
            listOf(
                KeyEvent.KEYCODE_BUTTON_SELECT,
                KeyEvent.KEYCODE_BUTTON_START,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP,
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN,
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT,
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT,
            )

        val SUPPORTED_OUTPUT_KEY_CODES: Set<Int> =
            (PRIMARY_OUTPUT_KEY_CODES + SECONDARY_OUTPUT_KEY_CODES).toSet()

        fun normalizeGamepadOutputKeyCode(rawKeyCode: Int): Int? {
            val mapped =
                when (rawKeyCode) {
                    ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_UP -> KeyEvent.KEYCODE_DPAD_UP
                    ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
                    ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
                    ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
                    KeyEvent.KEYCODE_0 -> KeyEvent.KEYCODE_BUTTON_SELECT
                    KeyEvent.KEYCODE_1 -> KeyEvent.KEYCODE_BUTTON_L1
                    KeyEvent.KEYCODE_2 -> ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP
                    KeyEvent.KEYCODE_3 -> KeyEvent.KEYCODE_BUTTON_R1
                    KeyEvent.KEYCODE_4 -> ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT
                    KeyEvent.KEYCODE_5 -> KeyEvent.KEYCODE_BUTTON_START
                    KeyEvent.KEYCODE_6 -> ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT
                    KeyEvent.KEYCODE_7 -> KeyEvent.KEYCODE_BUTTON_L2
                    KeyEvent.KEYCODE_8 -> ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN
                    KeyEvent.KEYCODE_9 -> KeyEvent.KEYCODE_BUTTON_R2
                    KeyEvent.KEYCODE_STAR -> KeyEvent.KEYCODE_BUTTON_THUMBL
                    KeyEvent.KEYCODE_POUND -> KeyEvent.KEYCODE_BUTTON_THUMBR
                    else -> rawKeyCode
                }
            return mapped.takeIf { it in SUPPORTED_OUTPUT_KEY_CODES }
        }

        fun normalizeGamepadComboOutputKeys(
            rawKeys: List<Int>,
            turboEnabled: Boolean,
        ): List<Int> {
            val normalized = rawKeys.mapNotNull(::normalizeGamepadOutputKeyCode).distinct().take(MAX_COMBO_MEMBER_KEYS)
            return if (normalized.size >= minMemberKeysForCombo(turboEnabled)) {
                normalized
            } else {
                emptyList()
            }
        }

        fun formatGamepadComboOutputLabel(keyCode: Int): String =
            when (normalizeGamepadOutputKeyCode(keyCode) ?: keyCode) {
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP -> "R-Up"
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN -> "R-Down"
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT -> "R-Left"
                ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT -> "R-Right"
                else -> InputKey(keyCode).displayName()
            }

        fun isRightDpadVirtualKey(keyCode: Int): Boolean =
            keyCode == ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP ||
                keyCode == ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN ||
                keyCode == ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT ||
                keyCode == ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT
    }
}
