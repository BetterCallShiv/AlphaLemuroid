package com.swordfish.touchinput.radial.settings

import android.view.KeyEvent
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.layouts.J2ME_KEYPAD_ROWS
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import java.util.Locale

enum class HudBindableCategory {
    PRIMARY,
    DIRECTIONAL_AND_SYSTEM,
}

data class HudBindableButton(
    val keyCode: Int,
    val portableKey: String,
    val displayLabel: String,
    val compactGlyph: String,
    val iconRes: Int? = null,
    val category: HudBindableCategory = HudBindableCategory.PRIMARY,
)

const val MIN_COMBO_MEMBER_KEYS = 2
const val MIN_TURBO_MEMBER_KEYS = 1
const val MAX_COMBO_MEMBER_KEYS = 4
const val MAX_COMBO_CUSTOM_LABEL_LENGTH = 6

fun minMemberKeysForCombo(turboEnabled: Boolean): Int =
    if (turboEnabled) {
        MIN_TURBO_MEMBER_KEYS
    } else {
        MIN_COMBO_MEMBER_KEYS
    }

fun turboRateHz(speed: Float): Int =
    when ((TouchControllerSettingsManager.quantizeTurboSpeed(speed) * 4f).toInt()) {
        0 -> 5
        1 -> 10
        2 -> 15
        3 -> 20
        else -> 30
    }

fun turboHalfPeriodMillis(speed: Float): Long =
    when (turboRateHz(speed)) {
        5 -> 100L
        10 -> 50L
        15 -> 33L
        20 -> 25L
        else -> 17L
    }

private val PORTABLE_KEY_NAMES =
    mapOf(
        KeyEvent.KEYCODE_BUTTON_A to "BUTTON_A",
        KeyEvent.KEYCODE_BUTTON_B to "BUTTON_B",
        KeyEvent.KEYCODE_BUTTON_X to "BUTTON_X",
        KeyEvent.KEYCODE_BUTTON_Y to "BUTTON_Y",
        KeyEvent.KEYCODE_BUTTON_L1 to "BUTTON_L1",
        KeyEvent.KEYCODE_BUTTON_R1 to "BUTTON_R1",
        KeyEvent.KEYCODE_BUTTON_L2 to "BUTTON_L2",
        KeyEvent.KEYCODE_BUTTON_R2 to "BUTTON_R2",
        KeyEvent.KEYCODE_BUTTON_THUMBL to "BUTTON_THUMBL",
        KeyEvent.KEYCODE_BUTTON_THUMBR to "BUTTON_THUMBR",
        KeyEvent.KEYCODE_BUTTON_SELECT to "BUTTON_SELECT",
        KeyEvent.KEYCODE_BUTTON_START to "BUTTON_START",
        KeyEvent.KEYCODE_DPAD_UP to "DPAD_UP",
        KeyEvent.KEYCODE_DPAD_DOWN to "DPAD_DOWN",
        KeyEvent.KEYCODE_DPAD_LEFT to "DPAD_LEFT",
        KeyEvent.KEYCODE_DPAD_RIGHT to "DPAD_RIGHT",
        ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_UP to "ARCADE_DPAD_UP",
        ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_DOWN to "ARCADE_DPAD_DOWN",
        ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_LEFT to "ARCADE_DPAD_LEFT",
        ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_RIGHT to "ARCADE_DPAD_RIGHT",
        ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP to "RIGHT_DPAD_UP",
        ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN to "RIGHT_DPAD_DOWN",
        ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT to "RIGHT_DPAD_LEFT",
        ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT to "RIGHT_DPAD_RIGHT",
        KeyEvent.KEYCODE_0 to "PHONE_0",
        KeyEvent.KEYCODE_1 to "PHONE_1",
        KeyEvent.KEYCODE_2 to "PHONE_2",
        KeyEvent.KEYCODE_3 to "PHONE_3",
        KeyEvent.KEYCODE_4 to "PHONE_4",
        KeyEvent.KEYCODE_5 to "PHONE_5",
        KeyEvent.KEYCODE_6 to "PHONE_6",
        KeyEvent.KEYCODE_7 to "PHONE_7",
        KeyEvent.KEYCODE_8 to "PHONE_8",
        KeyEvent.KEYCODE_9 to "PHONE_9",
        KeyEvent.KEYCODE_STAR to "PHONE_STAR",
        KeyEvent.KEYCODE_POUND to "PHONE_POUND",
    )

private val PORTABLE_KEY_CODES: Map<String, Int> =
    PORTABLE_KEY_NAMES.entries.associate { (code, name) -> name to code }

fun keyCodeToPortableName(keyCode: Int): String =
    PORTABLE_KEY_NAMES[keyCode] ?: keyCode.toString()

fun portableNameToKeyCode(raw: String): Int? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val normalized = trimmed.uppercase(Locale.US)
    return PORTABLE_KEY_CODES[normalized] ?: trimmed.toIntOrNull()
}

private fun bindable(
    keyCode: Int,
    displayLabel: String,
    compactGlyph: String = displayLabel,
    iconRes: Int? = null,
    category: HudBindableCategory = HudBindableCategory.PRIMARY,
): HudBindableButton =
    HudBindableButton(
        keyCode = keyCode,
        portableKey = keyCodeToPortableName(keyCode),
        displayLabel = displayLabel,
        compactGlyph = compactGlyph,
        iconRes = iconRes,
        category = category,
    )

private fun standardDpadButtons(): List<HudBindableButton> =
    listOf(
        bindable(KeyEvent.KEYCODE_DPAD_UP, "Up", "▲", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
        bindable(KeyEvent.KEYCODE_DPAD_DOWN, "Down", "▼", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
        bindable(KeyEvent.KEYCODE_DPAD_LEFT, "Left", "◀", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
        bindable(KeyEvent.KEYCODE_DPAD_RIGHT, "Right", "▶", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
    )

private fun arcadeDpadButtons(): List<HudBindableButton> =
    listOf(
        bindable(ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_UP, "Up", "▲", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
        bindable(ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_DOWN, "Down", "▼", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
        bindable(ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_LEFT, "Left", "◀", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
        bindable(ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_RIGHT, "Right", "▶", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
    )

private fun rightDpadButtons(
    prefix: String,
    category: HudBindableCategory,
): List<HudBindableButton> =
    listOf(
        bindable(ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP, "${prefix}Up", "${prefix}▲", category = category),
        bindable(ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN, "${prefix}Down", "${prefix}▼", category = category),
        bindable(ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT, "${prefix}Left", "${prefix}◀", category = category),
        bindable(ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT, "${prefix}Right", "${prefix}▶", category = category),
    )

private fun abxyPrimary(): List<HudBindableButton> =
    listOf(
        bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
        bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
        bindable(KeyEvent.KEYCODE_BUTTON_X, "X"),
        bindable(KeyEvent.KEYCODE_BUTTON_Y, "Y"),
    )

private fun psxFacePrimary(): List<HudBindableButton> =
    listOf(
        bindable(KeyEvent.KEYCODE_BUTTON_B, "Cross", "✕", iconRes = R.drawable.psx_cross),
        bindable(KeyEvent.KEYCODE_BUTTON_A, "Circle", "○", iconRes = R.drawable.psx_circle),
        bindable(KeyEvent.KEYCODE_BUTTON_Y, "Square", "□", iconRes = R.drawable.psx_square),
        bindable(KeyEvent.KEYCODE_BUTTON_X, "Triangle", "△", iconRes = R.drawable.psx_triangle),
    )

private fun selectSystemButton(
    label: String = "Select",
    compact: String = "SEL",
): HudBindableButton =
    bindable(KeyEvent.KEYCODE_BUTTON_SELECT, label, compact, category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM)

private fun startSystemButton(
    label: String = "Start",
    compact: String = "STR",
): HudBindableButton =
    bindable(KeyEvent.KEYCODE_BUTTON_START, label, compact, category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM)

private fun wiiShakeButton(): HudBindableButton = bindable(KeyEvent.KEYCODE_BUTTON_R2, "Shake", "SHK")

private fun wiiSystemButtons(
    minusKey: Int = KeyEvent.KEYCODE_BUTTON_SELECT,
    plusKey: Int = KeyEvent.KEYCODE_BUTTON_START,
): List<HudBindableButton> =
    listOf(
        bindable(minusKey, "−", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
        bindable(plusKey, "+", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
        bindable(KeyEvent.KEYCODE_BUTTON_THUMBR, "Home", "HOME", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
    )

fun getBindableButtonsForController(controllerId: TouchControllerID): List<HudBindableButton> =
    when (controllerId) {
        TouchControllerID.GB,
        TouchControllerID.NES,
        ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                selectSystemButton(),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.SMS,
        TouchControllerID.GG,
        ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "2"),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.ATARI7800 ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "2"),
                selectSystemButton(),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.NGP ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "B"),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.PCE ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "I"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "II"),
                selectSystemButton(),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.WS_LANDSCAPE ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.WS_PORTRAIT ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "X1"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "X2"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "X3"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "X4"),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.GENESIS_3 ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "C"),
                selectSystemButton(),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.GENESIS_6 ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "C"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "X"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "Y"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "Z"),
                selectSystemButton(),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.ATARI2600 ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "Fire", "FIRE"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "DIFF.A", "DA"),
                bindable(KeyEvent.KEYCODE_BUTTON_L2, "DIFF.B", "DB"),
                selectSystemButton(),
                startSystemButton(label = "Reset", compact = "RST"),
            ) + standardDpadButtons()

        TouchControllerID.LYNX ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "OPT 1", "O1"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "OPT 2", "O2"),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.GBA ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
                selectSystemButton(),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.SNES,
        TouchControllerID.NINTENDO_3DS,
        ->
            abxyPrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
                    selectSystemButton(),
                    startSystemButton(),
                ) + standardDpadButtons()

        TouchControllerID.THREE_DO ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "C"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
                selectSystemButton(),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.DESMUME ->
            abxyPrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
                    selectSystemButton(),
                    startSystemButton(),
                    bindable(KeyEvent.KEYCODE_BUTTON_THUMBL, "Mic", "MIC", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
                    bindable(KeyEvent.KEYCODE_BUTTON_L2, "Lid", "LID", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
                ) + standardDpadButtons()

        TouchControllerID.MELONDS ->
            abxyPrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
                    selectSystemButton(),
                    startSystemButton(),
                    bindable(KeyEvent.KEYCODE_BUTTON_L2, "Mic", "MIC", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
                    bindable(KeyEvent.KEYCODE_BUTTON_THUMBL, "Lid", "LID", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
                ) + standardDpadButtons()

        TouchControllerID.PSX ->
            psxFacePrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "L1"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "R1"),
                    bindable(KeyEvent.KEYCODE_BUTTON_L2, "L2"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R2, "R2"),
                    selectSystemButton(),
                    startSystemButton(),
                ) + standardDpadButtons()

        TouchControllerID.PSX_DUALSHOCK,
        TouchControllerID.PS2,
        ->
            psxFacePrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "L1"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "R1"),
                    bindable(KeyEvent.KEYCODE_BUTTON_L2, "L2"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R2, "R2"),
                    bindable(KeyEvent.KEYCODE_BUTTON_THUMBL, "L3"),
                    bindable(KeyEvent.KEYCODE_BUTTON_THUMBR, "R3"),
                    selectSystemButton(),
                    startSystemButton(),
                ) + standardDpadButtons()

        TouchControllerID.PSP ->
            psxFacePrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
                    selectSystemButton(),
                    startSystemButton(),
                ) + standardDpadButtons()

        TouchControllerID.PSVITA ->
            psxFacePrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
                    selectSystemButton(),
                    startSystemButton(),
                    bindable(KeyEvent.KEYCODE_BUTTON_L2, "Rear Touch", "REAR", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
                ) + standardDpadButtons()

        TouchControllerID.N64 ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_L2, "Z"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
            ) +
                rightDpadButtons(prefix = "C", category = HudBindableCategory.PRIMARY) +
                listOf(startSystemButton()) +
                standardDpadButtons()

        TouchControllerID.ARCADE_4 ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "2"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "3"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "4"),
                selectSystemButton(label = "Coin", compact = "COIN"),
                startSystemButton(),
            ) + arcadeDpadButtons()

        TouchControllerID.ARCADE_6 ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_X, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "2"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "3"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "4"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "5"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "6"),
                selectSystemButton(label = "Coin", compact = "COIN"),
                startSystemButton(),
            ) + arcadeDpadButtons()

        TouchControllerID.DOS ->
            abxyPrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "L1"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "R1"),
                    bindable(KeyEvent.KEYCODE_BUTTON_L2, "L2"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R2, "R2"),
                    selectSystemButton(),
                    startSystemButton(),
                ) + standardDpadButtons()

        TouchControllerID.VB ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
                selectSystemButton(),
                startSystemButton(),
            ) +
                standardDpadButtons() +
                rightDpadButtons(prefix = "R", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM)

        TouchControllerID.POKEMINI ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "C"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "Shake", "SHK"),
                selectSystemButton(label = "Power", compact = "PWR"),
            ) + standardDpadButtons()

        TouchControllerID.VECTREX ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "2"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "3"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "4"),
            )

        TouchControllerID.DREAMCAST ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "X"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "Y"),
                bindable(KeyEvent.KEYCODE_BUTTON_L2, "L"),
                bindable(KeyEvent.KEYCODE_BUTTON_R2, "R"),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.SATURN ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "C"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "X"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "Y"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "Z"),
                bindable(KeyEvent.KEYCODE_BUTTON_L2, "L"),
                bindable(KeyEvent.KEYCODE_BUTTON_R2, "R"),
                startSystemButton(),
            ) + arcadeDpadButtons()

        TouchControllerID.SATURN_3D ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "C"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "X"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "Y"),
                bindable(KeyEvent.KEYCODE_BUTTON_R1, "Z"),
                bindable(KeyEvent.KEYCODE_BUTTON_L2, "L"),
                bindable(KeyEvent.KEYCODE_BUTTON_R2, "R"),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.COLECOVISION ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "L Fire", "L"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "R Fire", "R"),
                startSystemButton(label = "*", compact = "*"),
                selectSystemButton(label = "#", compact = "#"),
            ) + standardDpadButtons()

        TouchControllerID.ATARI5200 ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "2"),
                selectSystemButton(label = "Pause", compact = "II"),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.ATARI5200_ANALOG ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "2"),
                selectSystemButton(label = "Pause", compact = "II"),
                startSystemButton(),
            )

        TouchControllerID.ATARI_JAGUAR ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "C"),
                selectSystemButton(label = "Pause", compact = "II"),
                startSystemButton(),
            ) + standardDpadButtons()

        TouchControllerID.ATARI800 ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "Fire", "FIRE"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "Fire 2", "F2"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "Space", "SPC"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "Return", "RET"),
                bindable(KeyEvent.KEYCODE_BUTTON_L1, "Option", "OPT"),
                bindable(KeyEvent.KEYCODE_BUTTON_L2, "Esc", "ESC"),
                bindable(KeyEvent.KEYCODE_BUTTON_R2, "Help", "HLP"),
                selectSystemButton(),
                startSystemButton(),
                bindable(KeyEvent.KEYCODE_BUTTON_THUMBL, "Keyboard", "KBD", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
            ) + standardDpadButtons()

        TouchControllerID.MSX ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "Button 1", "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "Button 2", "2"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "Button 3", "3"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "Button 4", "4"),
                startSystemButton(),
                bindable(KeyEvent.KEYCODE_BUTTON_SELECT, "Keyboard", "KBD", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
            ) + standardDpadButtons()

        TouchControllerID.MSX_KEYBOARD ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "Return", "RET"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "Space", "SPC"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "Graph", "GRP"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "Ctrl", "CTL"),
                bindable(KeyEvent.KEYCODE_BUTTON_SELECT, "Keyboard", "KBD", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM),
            ) + standardDpadButtons()

        TouchControllerID.J2ME_PHONE,
        TouchControllerID.J2ME_KEYPAD,
        ->
            J2ME_KEYPAD_ROWS.flatten().map { (label, keyCode) -> bindable(keyCode, label) } +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_B, "OK"),
                    bindable(KeyEvent.KEYCODE_BUTTON_Y, "Left soft key", "L"),
                    bindable(KeyEvent.KEYCODE_BUTTON_A, "Right soft key", "R"),
                    bindable(KeyEvent.KEYCODE_BUTTON_X, "Clear", "C"),
                ) + standardDpadButtons()

        TouchControllerID.GAMECUBE ->
            abxyPrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L2, "L"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R2, "R"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "Z"),
                    bindable(KeyEvent.KEYCODE_BUTTON_THUMBL, "L Half", "L½"),
                    bindable(KeyEvent.KEYCODE_BUTTON_THUMBR, "R Half", "R½"),
                    startSystemButton(),
                ) +
                standardDpadButtons() +
                rightDpadButtons(prefix = "C", category = HudBindableCategory.DIRECTIONAL_AND_SYSTEM)

        TouchControllerID.WII_NUNCHUK ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "C"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "Z"),
                bindable(KeyEvent.KEYCODE_BUTTON_START, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_SELECT, "2"),
                wiiShakeButton(),
                bindable(KeyEvent.KEYCODE_BUTTON_L2, "Shake Nunchuk", "NSHK"),
            ) +
                wiiSystemButtons(
                    minusKey = KeyEvent.KEYCODE_BUTTON_L1,
                    plusKey = KeyEvent.KEYCODE_BUTTON_R1,
                ) + standardDpadButtons()

        TouchControllerID.WII_SIDEWAYS ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_B, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_A, "2"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "B"),
                wiiShakeButton(),
            ) + wiiSystemButtons() + standardDpadButtons()

        TouchControllerID.WII_UPRIGHT ->
            listOf(
                bindable(KeyEvent.KEYCODE_BUTTON_A, "A"),
                bindable(KeyEvent.KEYCODE_BUTTON_B, "B"),
                bindable(KeyEvent.KEYCODE_BUTTON_X, "1"),
                bindable(KeyEvent.KEYCODE_BUTTON_Y, "2"),
                wiiShakeButton(),
            ) + wiiSystemButtons() + standardDpadButtons()

        TouchControllerID.WII_CLASSIC ->
            abxyPrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L2, "L"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R2, "R"),
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "ZL"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "ZR"),
                ) + wiiSystemButtons() + standardDpadButtons()

        TouchControllerID.WII_CLASSIC_PRO ->
            abxyPrimary() +
                listOf(
                    bindable(KeyEvent.KEYCODE_BUTTON_L1, "L"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R1, "R"),
                    bindable(KeyEvent.KEYCODE_BUTTON_L2, "ZL"),
                    bindable(KeyEvent.KEYCODE_BUTTON_R2, "ZR"),
                ) + wiiSystemButtons() + standardDpadButtons()
    }

fun formatComboAutoLabel(
    controllerId: TouchControllerID,
    memberKeys: List<Int>,
): String {
    val byKey = getBindableButtonsForController(controllerId).associateBy { it.keyCode }
    val glyphs = memberKeys.distinct().mapNotNull { byKey[it]?.compactGlyph }
    return glyphs.joinToString("+")
}

fun resolveComboDisplayLabel(
    controllerId: TouchControllerID,
    config: TouchControllerSettingsManager.HudComboButtonConfig,
): String {
    val custom = config.customLabel?.trim()?.take(MAX_COMBO_CUSTOM_LABEL_LENGTH)
    if (!custom.isNullOrEmpty()) return custom
    val auto = formatComboAutoLabel(controllerId, config.memberKeys)
    if (config.isTurboEnabled &&
        config.memberKeys.distinct().size == 1 &&
        auto.isNotEmpty()
    ) {
        return "T·$auto"
    }
    return auto
}

fun formatComboEditorTitle(
    controllerId: TouchControllerID,
    config: TouchControllerSettingsManager.HudComboButtonConfig,
): String {
    val slotNumber = (HudControlIds.comboSlotIndex(config.id) ?: 0) + 1
    val label = resolveComboDisplayLabel(controllerId, config)
    val prefix =
        if (config.isTurboEnabled) {
            "Turbo $slotNumber"
        } else {
            "Combo $slotNumber"
        }
    return if (label.isNotEmpty()) {
        "$prefix ($label)"
    } else {
        prefix
    }
}

fun sanitizeComboLabel(raw: String?): String? =
    raw?.trim()?.take(MAX_COMBO_CUSTOM_LABEL_LENGTH)?.takeIf { it.isNotEmpty() }

fun sanitizeComboButtons(
    controllerId: TouchControllerID,
    combos: List<TouchControllerSettingsManager.HudComboButtonConfig>,
): List<TouchControllerSettingsManager.HudComboButtonConfig> {
    if (combos.isEmpty()) return emptyList()
    val validKeys = getBindableButtonsForController(controllerId).mapTo(mutableSetOf()) { it.keyCode }
    val seenIds = mutableSetOf<String>()
    val result = mutableListOf<TouchControllerSettingsManager.HudComboButtonConfig>()
    for (combo in combos) {
        if (result.size >= ComposeTouchLayouts.MAX_COMBO_BUTTONS) break
        val slotIndex = HudControlIds.comboSlotIndex(combo.id) ?: continue
        val canonicalId = HudControlIds.comboButtonId(slotIndex)
        if (!seenIds.add(canonicalId)) continue
        val normalizedTurbo = combo.isTurboEnabled
        val normalizedHoldMode = combo.effectiveTriggerMode
        val filteredKeys = combo.memberKeys.distinct().filter { it in validKeys }.take(MAX_COMBO_MEMBER_KEYS)
        if (filteredKeys.size < minMemberKeysForCombo(normalizedTurbo)) continue
        result.add(
            combo.copy(
                id = canonicalId,
                memberKeys = filteredKeys,
                customLabel = sanitizeComboLabel(combo.customLabel),
                holdMode = normalizedHoldMode,
                turboEnabled = normalizedTurbo,
                turboSpeed = TouchControllerSettingsManager.quantizeTurboSpeed(combo.turboSpeed),
            ),
        )
    }
    return result
}

fun nextAvailableComboId(
    existing: List<TouchControllerSettingsManager.HudComboButtonConfig>,
): String? {
    val usedSlots = existing.mapNotNull { HudControlIds.comboSlotIndex(it.id) }.toSet()
    val freeSlot = (0 until ComposeTouchLayouts.MAX_COMBO_BUTTONS).firstOrNull { it !in usedSlots } ?: return null
    return HudControlIds.comboButtonId(freeSlot)
}

fun defaultComboSpawnPosition(slotIndex: Int): Pair<Float, Float> {
    val col = slotIndex % 2
    val row = slotIndex / 2
    val x = (0.76f - col * 0.14f).coerceIn(0.12f, 0.88f)
    val y = (0.56f - row * 0.12f).coerceIn(0.14f, 0.86f)
    return x to y
}
