package com.swordfish.touchinput.radial.settings

import android.view.KeyEvent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalActiveComboIds
import com.swordfish.touchinput.radial.LocalCurrentFps
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalKeypadVisible
import com.swordfish.touchinput.radial.LocalRewindActive
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.LocalPsxLeftJoystick
import com.swordfish.touchinput.radial.LocalSwapThreeDsDpadJoystick
import com.swordfish.touchinput.radial.controls.LemuroidControlAnalog
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.layouts.Atari5200KeypadPanel
import com.swordfish.touchinput.radial.layouts.AtariJaguarKeypadPanel
import com.swordfish.touchinput.radial.layouts.ColecoKeypadPanel
import com.swordfish.touchinput.radial.layouts.FpsCounterHudBadge
import com.swordfish.touchinput.radial.layouts.J2ME_ARROW_ROWS
import com.swordfish.touchinput.radial.layouts.J2ME_KEYPAD_ROWS
import com.swordfish.touchinput.radial.layouts.J2meArrowButton
import com.swordfish.touchinput.radial.layouts.J2meArrowsPanel
import com.swordfish.touchinput.radial.layouts.J2meKeypadPanel
import com.swordfish.touchinput.radial.layouts.PHONE_OK_FRACTION
import com.swordfish.touchinput.radial.layouts.PhoneDirectionPad
import com.swordfish.touchinput.radial.layouts.PhoneKeypad
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.ui.FlatCrossArmButton
import com.swordfish.touchinput.radial.ui.FlatCrossArmDirection
import com.swordfish.touchinput.radial.ui.GlassSurfaceShape
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import com.swordfish.touchinput.radial.ui.LemuroidCentralButton
import com.swordfish.touchinput.radial.ui.LemuroidCrossForegroundAlternate
import com.swordfish.touchinput.radial.utils.FACE_ANCHOR_UNIT_FRACTION
import com.swordfish.touchinput.radial.utils.buildCentral6ButtonsAnchors
import com.swordfish.touchinput.radial.utils.buildGameCubeFaceAnchors
import com.swordfish.touchinput.radial.utils.buildSaturn6ButtonsAnchors
import com.swordfish.touchinput.radial.utils.n64FaceRotationDegrees
import gg.padkit.PadKitScope
import gg.padkit.anchors.Anchor
import gg.padkit.ids.Id
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlin.math.cos
import kotlin.math.sin

object HudControlIds {
    const val LEFT_DPAD = "left_dpad"
    const val RIGHT_FACE = "right_face"
    const val LEFT_ANALOG = "left_analog"
    const val RIGHT_ANALOG = "right_analog"
    const val RIGHT_C_PAD = "right_c_pad"
    const val RIGHT_DPAD = "right_dpad"

    const val DPAD_UP = "dpad_up"
    const val DPAD_DOWN = "dpad_down"
    const val DPAD_LEFT = "dpad_left"
    const val DPAD_RIGHT = "dpad_right"

    const val ALT_DPAD_UP = "alt_dpad_up"
    const val ALT_DPAD_DOWN = "alt_dpad_down"
    const val DPAD_UP_LEFT = "dpad_up_left"
    const val DPAD_UP_RIGHT = "dpad_up_right"
    const val DPAD_DOWN_LEFT = "dpad_down_left"
    const val DPAD_DOWN_RIGHT = "dpad_down_right"
    const val ALT_DPAD_LEFT = "alt_dpad_left"
    const val ALT_DPAD_RIGHT = "alt_dpad_right"

    const val BTN_A = "btn_a"
    const val BTN_B = "btn_b"
    const val BTN_L = "btn_l"
    const val BTN_R = "btn_r"
    const val BTN_L1 = "btn_l1"
    const val BTN_L2 = "btn_l2"
    const val BTN_R1 = "btn_r1"
    const val BTN_R2 = "btn_r2"
    const val BTN_EXTRA_C = "btn_extra_c"
    const val BTN_Z = "btn_z"
    const val BTN_ZL = "btn_zl"
    const val BTN_ZR = "btn_zr"
    const val BTN_1 = "btn_1"
    const val BTN_2 = "btn_2"
    const val BTN_HOME = "btn_home"
    const val BTN_SHAKE = "btn_shake"
    const val BTN_START = "btn_start"
    const val BTN_SELECT = "btn_select"
    const val BTN_MENU = "btn_menu"
    const val BTN_FAST_FORWARD = "btn_fast_forward"
    const val BTN_REWIND = "btn_rewind"
    const val BTN_SCREENSHOT = "btn_screenshot"
    const val BTN_QUICK_SAVE = "btn_quick_save"
    const val BTN_QUICK_LOAD = "btn_quick_load"
    const val FPS_COUNTER = "fps_counter"
    const val BTN_MIC = "btn_mic"
    const val BTN_CLOSE_SCREEN = "btn_close_screen"
    const val BTN_KEYBOARD = "btn_keyboard"
    const val BTN_KEYPAD_TOGGLE = "btn_keypad_toggle"
    const val COLECO_KEYPAD = "coleco_keypad"
    const val ATARI5200_KEYPAD = "atari5200_keypad"
    const val JAGUAR_KEYPAD = "jaguar_keypad"
    const val J2ME_KEYPAD = "j2me_keypad"
    const val J2ME_ARROWS = "j2me_arrows"
    const val PHONE_KEYPAD = "phone_keypad"
    const val BTN_OK = "btn_ok"
    const val BTN_CLEAR = "btn_clear"
    const val BTN_SOFT_LEFT = "btn_soft_left"
    const val BTN_SOFT_RIGHT = "btn_soft_right"

    val dpadChildIds = setOf(DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT)
    val diagonalChildIds = setOf(DPAD_UP_LEFT, DPAD_UP_RIGHT, DPAD_DOWN_LEFT, DPAD_DOWN_RIGHT)
    val secondaryDpadChildIds = setOf(ALT_DPAD_UP, ALT_DPAD_DOWN, ALT_DPAD_LEFT, ALT_DPAD_RIGHT)

    fun faceButtonId(index: Int): String = "face_btn_$index"

    fun isFaceChildId(id: String): Boolean = id.startsWith("face_btn_")

    fun phoneKeyId(keyCode: Int): String = keyCodeToPortableName(keyCode).lowercase()

    fun arrowKeyId(keyCode: Int): String =
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> DPAD_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> DPAD_DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> DPAD_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> DPAD_RIGHT
            ComposeTouchLayouts.VIRTUAL_KEY_J2ME_UP_LEFT -> DPAD_UP_LEFT
            ComposeTouchLayouts.VIRTUAL_KEY_J2ME_UP_RIGHT -> DPAD_UP_RIGHT
            ComposeTouchLayouts.VIRTUAL_KEY_J2ME_DOWN_LEFT -> DPAD_DOWN_LEFT
            ComposeTouchLayouts.VIRTUAL_KEY_J2ME_DOWN_RIGHT -> DPAD_DOWN_RIGHT
            else -> BTN_OK
        }

    fun isKeypadControlId(id: String): Boolean =
        id == COLECO_KEYPAD || id == ATARI5200_KEYPAD || id == JAGUAR_KEYPAD

    fun isOldJavaKeypad(
        controllerId: TouchControllerID,
        controls: Map<String, *>,
    ): Boolean =
        controllerId == TouchControllerID.J2ME_KEYPAD &&
            J2ME_ARROWS !in controls &&
            diagonalChildIds.none { it in controls }

    fun isKeptFromOldJavaKeypad(id: String): Boolean = isComboControlId(id) || id == FPS_COUNTER

    fun isQuickStateControlId(id: String): Boolean = id == BTN_QUICK_SAVE || id == BTN_QUICK_LOAD

    fun addedQuickStateIds(settings: TouchControllerSettingsManager.Settings): Set<String> =
        settings.controlOverrides.keys.filterTo(mutableSetOf(), ::isQuickStateControlId)

    private const val COMBO_ID_PREFIX = "combo_"

    fun comboButtonId(slotIndex: Int): String = "$COMBO_ID_PREFIX${slotIndex + 1}"

    fun isComboControlId(id: String): Boolean = id.startsWith(COMBO_ID_PREFIX)

    fun comboSlotIndex(id: String): Int? {
        if (!id.startsWith(COMBO_ID_PREFIX)) return null
        val number = id.removePrefix(COMBO_ID_PREFIX).toIntOrNull() ?: return null
        return (number - 1).takeIf { it in 0 until ComposeTouchLayouts.MAX_COMBO_BUTTONS }
    }
}

data class HudToggleableMember(
    val childControlId: String,
    val keyCode: Int,
    val label: String,
    val iconRes: Int? = null,
)

data class HudControlSpec(
    val id: String,
    val label: String,
    val baseSizeDp: Float,
    val defaultXFraction: Float,
    val defaultYFraction: Float,
    val canHide: Boolean = true,
    val widthAspect: Float = 1.0f,
    val heightAspect: Float = 1.0f,
    val maxWidthFraction: Float? = null,
    val maxPortraitHeightFraction: Float? = null,
    val flatAspect: Pair<Float, Float>? = null,
    val toggleKeyCode: Int? = null,
    val toggleMembers: List<HudToggleableMember> = emptyList(),
    val supportsHoldToLock: Boolean = false,
    val content: @Composable PadKitScope.() -> Unit,
)

private data class FaceButtonItem(
    val keyCode: Int,
    val editorLabel: String,
    val buttonText: String? = null,
    val iconRes: Int? = null,
)

private data class DirectionalButtonItem(
    val controlId: String,
    val label: String,
    val keyCode: Int,
    val unitOffsetX: Float,
    val unitOffsetY: Float,
    val arrowVector: ImageVector,
    val altIconRes: Int,
    val flatArmDirection: FlatCrossArmDirection,
)

private const val DEFAULT_GROUP_OFFSET_X = 0.066f
private const val DEFAULT_GROUP_OFFSET_Y = 0.088f
private const val SPLIT_STANDARD_BUTTON_DP = 54f
private const val SPLIT_CENTRAL6_BUTTON_DP = 48f
private const val SPLIT_CPAD_BUTTON_DP = 42f
internal const val HUD_GROUP_RADIAL_UNIT_OFFSET = 0.66f

private const val J2ME_BLOCK_SIZE_DP = 196f
private const val J2ME_BLOCK_HEIGHT_ASPECT = 1.30f
private const val J2ME_BLOCK_WIDTH_FRACTION = 0.48f
private const val J2ME_BLOCK_HEIGHT_FRACTION = 0.35f
private const val J2ME_CELL_FRACTION = 0.295f
private const val J2ME_TILE_FRACTION = 0.315f
private const val J2ME_TOUCH_MARGIN_FRACTION = 0.01f / J2ME_TILE_FRACTION
private const val J2ME_STEP_X = 0.1512f
private const val J2ME_STEP_Y = 0.0680f

private const val PHONE_KEYPAD_SIZE_DP = 330f
private const val PHONE_KEYPAD_HEIGHT_ASPECT = 0.70f
private const val PHONE_DIRECTION_PAD_SIZE_DP = 148f
internal const val PHONE_ARROW_FRACTION = 0.31f

val LocalHudControlBoundsRecorder = compositionLocalOf<((String, Rect) -> Unit)?> { null }

@Composable
fun Modifier.trackHudBounds(controlId: String): Modifier {
    val recorder = LocalHudControlBoundsRecorder.current ?: return this
    return this.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            recorder(controlId, coordinates.boundsInRoot())
        }
    }
}

fun getHudControlSpecs(
    controllerId: TouchControllerID,
    settings: TouchControllerSettingsManager.Settings,
    includeFpsCounter: Boolean = false,
    includeRewind: Boolean = true,
    psxLeftJoystick: Boolean = false,
    swapThreeDsDpadJoystick: Boolean = false,
    includeQuickState: Boolean = true,
): List<HudControlSpec> {
    val screenshotSpec =
        when (controllerId) {
            TouchControllerID.GB,
            TouchControllerID.NES,
            TouchControllerID.PCE,
            TouchControllerID.ATARI7800,
            -> screenshotButtonSpec(defaultX = 0.70f, defaultY = 0.66f)

            TouchControllerID.SNES,
            TouchControllerID.GBA,
            -> screenshotButtonSpec(defaultX = 0.70f, defaultY = 0.56f)

            TouchControllerID.SMS,
            TouchControllerID.GG,
            TouchControllerID.NGP,
            -> screenshotButtonSpec(defaultX = 0.60f, defaultY = 0.66f)

            TouchControllerID.N64 -> screenshotButtonSpec(defaultX = 0.2963f, defaultY = 0.5458f)

            TouchControllerID.DESMUME,
            TouchControllerID.MELONDS,
            TouchControllerID.PSP,
            TouchControllerID.NINTENDO_3DS,
            TouchControllerID.PSVITA,
            -> screenshotButtonSpec(defaultX = 0.78f, defaultY = 0.56f)

            TouchControllerID.PSX_DUALSHOCK,
            TouchControllerID.PS2,
            TouchControllerID.DOS,
            TouchControllerID.ATARI800,
            TouchControllerID.MSX,
            TouchControllerID.MSX_KEYBOARD,
            TouchControllerID.POKEMINI,
            TouchControllerID.VB,
            -> screenshotButtonSpec(defaultX = 0.50f, defaultY = 0.72f)

            TouchControllerID.COLECOVISION,
            TouchControllerID.ATARI5200,
            TouchControllerID.ATARI5200_ANALOG,
            TouchControllerID.ATARI_JAGUAR,
            -> screenshotButtonSpec(defaultX = 0.0926f, defaultY = 0.5688f)

            TouchControllerID.J2ME_PHONE -> screenshotButtonSpec(defaultX = 0.7770f, defaultY = 0.6334f)

            TouchControllerID.J2ME_KEYPAD -> screenshotButtonSpec(defaultX = 0.62f, defaultY = 0.615f)

            TouchControllerID.THREE_DO -> screenshotButtonSpec(defaultX = 0.70f, defaultY = 0.575f)

            TouchControllerID.GAMECUBE -> screenshotButtonSpec(defaultX = 0.2963f, defaultY = 0.5628f)

            TouchControllerID.WII_NUNCHUK -> screenshotButtonSpec(defaultX = 0.7108f, defaultY = 0.9247f)

            TouchControllerID.WII_SIDEWAYS,
            TouchControllerID.WII_UPRIGHT,
            -> screenshotButtonSpec(defaultX = 0.7037f, defaultY = 0.603f)

            TouchControllerID.WII_CLASSIC,
            TouchControllerID.WII_CLASSIC_PRO,
            -> screenshotButtonSpec(defaultX = 0.0926f, defaultY = 0.477f)

            else -> screenshotButtonSpec(defaultX = 0.74f, defaultY = 0.86f)
        }
    val rewindSpecs = if (includeRewind) listOf(rewindButtonSpec()) else emptyList()
    val quickSpecs = if (includeQuickState) quickStateSpecs(settings) else emptyList()
    val fpsSpecs = if (includeFpsCounter) listOf(fpsCounterSpec()) else emptyList()
    return getBaseHudControlSpecs(
        controllerId,
        settings,
        psxLeftJoystick = psxLeftJoystick,
        swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
    ) +
        screenshotSpec +
        rewindSpecs +
        quickSpecs +
        fpsSpecs +
        comboButtonSpecs(controllerId, settings)
}

private fun formatComboButtonFaceText(
    controllerId: TouchControllerID,
    config: TouchControllerSettingsManager.HudComboButtonConfig,
): String {
    val custom = sanitizeComboLabel(config.customLabel)
    if (custom != null) return custom
    val byKey = getBindableButtonsForController(controllerId).associateBy { it.keyCode }
    val glyphs = config.memberKeys.distinct().mapNotNull { byKey[it]?.compactGlyph }
    if (config.isTurboEnabled && glyphs.size == 1) {
        return "T·${glyphs.first()}"
    }
    val joined = glyphs.joinToString("+")
    if (joined.length <= 5 || glyphs.size < 3) return joined
    val splitAt = (glyphs.size + 1) / 2
    val firstLine = glyphs.take(splitAt).joinToString("+")
    val secondLine = glyphs.drop(splitAt).joinToString("+")
    return "$firstLine\n$secondLine"
}

private fun comboButtonSpecs(
    controllerId: TouchControllerID,
    settings: TouchControllerSettingsManager.Settings,
): List<HudControlSpec> {
    val sanitized = sanitizeComboButtons(controllerId, settings.comboButtons)
    if (sanitized.isEmpty()) return emptyList()
    return sanitized.mapNotNull { combo ->
        val slotIndex = HudControlIds.comboSlotIndex(combo.id) ?: return@mapNotNull null
        val (defaultX, defaultY) = defaultComboSpawnPosition(slotIndex)
        val faceText = formatComboButtonFaceText(controllerId, combo)
        val editorTitle = formatComboEditorTitle(controllerId, combo)
        val virtualKey = ComposeTouchLayouts.comboVirtualKey(slotIndex)
        HudControlSpec(
            id = combo.id,
            label = editorTitle,
            baseSizeDp = 58f,
            defaultXFraction = defaultX,
            defaultYFraction = defaultY,
            canHide = true,
        ) {
            val activeIds = LocalActiveComboIds.current
            LemuroidControlButton(
                modifier = Modifier.fillMaxSize(),
                id = Id.Key(virtualKey),
                label = faceText,
                active = combo.id in activeIds,
            )
        }
    }
}

private fun getBaseHudControlSpecs(
    controllerId: TouchControllerID,
    settings: TouchControllerSettingsManager.Settings,
    psxLeftJoystick: Boolean = false,
    swapThreeDsDpadJoystick: Boolean = false,
): List<HudControlSpec> {
    val primaryDpad =
        dpadSpecs(
            motionSource =
                when (controllerId) {
                    TouchControllerID.ARCADE_4,
                    TouchControllerID.ARCADE_6,
                    -> ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK
                    else -> ComposeTouchLayouts.MOTION_SOURCE_DPAD
                },
            ungrouped = settings.ungroupDpad,
        )

    val twoButtonUtilitySpecs: (Boolean) -> List<HudControlSpec> = { hasSelect ->
        if (hasSelect) {
            listOf(
                iconButtonSpec(
                    id = HudControlIds.BTN_SELECT,
                    label = "Select",
                    keyCode = KeyEvent.KEYCODE_BUTTON_SELECT,
                    iconRes = R.drawable.button_select,
                    defaultX = 0.10f,
                    defaultY = 0.66f,
                ),
                fastForwardButtonSpec(defaultX = 0.30f, defaultY = 0.66f),
                startButtonSpec(defaultX = 0.50f, defaultY = 0.66f),
                menuButtonSpec(defaultX = 0.90f, defaultY = 0.66f),
            )
        } else {
            listOf(
                fastForwardButtonSpec(defaultX = 0.20f, defaultY = 0.66f),
                startButtonSpec(defaultX = 0.40f, defaultY = 0.66f),
                menuButtonSpec(defaultX = 0.80f, defaultY = 0.66f),
            )
        }
    }

    val twoButtonSpecs: (List<FaceButtonItem>, Boolean) -> List<HudControlSpec> = { faceItems, hasSelect ->
        dpadSpecs(
            motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
            defaultX = 0.245f,
            defaultY = 0.825f,
            baseSizeDp = 170f,
            ungrouped = settings.ungroupDpad,
        ) +
            faceSpecs(
                ungrouped = settings.ungroupFaceButtons,
                rotation = -30f,
                defaultX = 0.755f,
                defaultY = 0.825f,
                baseSizeDp = 170f,
                items = faceItems,
            ) +
            twoButtonUtilitySpecs(hasSelect)
    }

    return when (controllerId) {
        TouchControllerID.GB,
        TouchControllerID.NES,
        ->
            twoButtonSpecs(
                listOf(
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "A", buttonText = "A"),
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                ),
                true,
            )

        TouchControllerID.SMS,
        TouchControllerID.ATARI7800,
        TouchControllerID.GG,
        ->
            twoButtonSpecs(
                listOf(
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "2", buttonText = "2"),
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "1", buttonText = "1"),
                ),
                controllerId == TouchControllerID.ATARI7800,
            )

        TouchControllerID.NGP ->
            twoButtonSpecs(
                listOf(
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "B", buttonText = "B"),
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "A", buttonText = "A"),
                ),
                false,
            )

        TouchControllerID.PCE ->
            twoButtonSpecs(
                listOf(
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "I", buttonText = "I"),
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "II", buttonText = "II"),
                ),
                true,
            )

        TouchControllerID.WS_LANDSCAPE ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    rotation = -30f,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "A", buttonText = "A"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                        ),
                ) +
                listOf(
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.WS_PORTRAIT ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "X3", buttonText = "X3"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "X4", buttonText = "X4"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "X1", buttonText = "X1"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "X2", buttonText = "X2"),
                        ),
                ) +
                listOf(
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.GENESIS_3 ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    rotation = -30f,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "C", buttonText = "C"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "A", buttonText = "A"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                        ),
                ) +
                listOf(
                    selectButtonSpec(),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.GENESIS_6 ->
            primaryDpad +
                central6FaceSpecs(
                    label = "A / B / X / Y",
                    rotation = settings.rotation,
                    ungrouped = settings.ungroupFaceButtons,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "Y", buttonText = "Y"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_L1, "X", buttonText = "X"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "A", buttonText = "A"),
                        ),
                ) +
                listOf(
                    textButtonSpec(HudControlIds.BTN_EXTRA_C, "C", KeyEvent.KEYCODE_BUTTON_A, "C", 0.72f, 0.56f),
                    textButtonSpec(HudControlIds.BTN_R1, "Z", KeyEvent.KEYCODE_BUTTON_R1, "Z", 0.86f, 0.50f),
                    selectButtonSpec(),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.ATARI2600 ->
            primaryDpad +
                faceSpecs(
                    ungrouped = false,
                    label = "Fire",
                    includeComposite = false,
                    items = listOf(FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "Fire")),
                ) +
                listOf(
                    textButtonSpec(HudControlIds.BTN_L1, "DIFF.A", KeyEvent.KEYCODE_BUTTON_L1, "DIFF.A", 0.14f, 0.52f),
                    textButtonSpec(HudControlIds.BTN_L2, "DIFF.B", KeyEvent.KEYCODE_BUTTON_L2, "DIFF.B", 0.25f, 0.52f),
                    textButtonSpec(HudControlIds.BTN_SELECT, "SELECT", KeyEvent.KEYCODE_BUTTON_SELECT, "SELECT", 0.75f, 0.52f),
                    textButtonSpec(HudControlIds.BTN_START, "RESET", KeyEvent.KEYCODE_BUTTON_START, "RESET", 0.86f, 0.52f),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.LYNX ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    rotation = -15f,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "A", buttonText = "A"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                        ),
                ) +
                listOf(
                    textButtonSpec(HudControlIds.BTN_L1, "OPTION 1", KeyEvent.KEYCODE_BUTTON_L1, "OPTION 1", 0.14f, 0.52f),
                    textButtonSpec(HudControlIds.BTN_R1, "OPTION 2", KeyEvent.KEYCODE_BUTTON_R1, "OPTION 2", 0.14f, 0.86f),
                    startButtonSpec(),
                    fastForwardButtonSpec(defaultX = 0.50f, defaultY = 0.86f),
                    menuButtonSpec(),
                )

        TouchControllerID.GBA ->
            dpadSpecs(
                motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                defaultX = 0.24f,
                defaultY = 0.86f,
                baseSizeDp = 170f,
                ungrouped = settings.ungroupDpad,
            ) +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    rotation = -30f,
                    defaultX = 0.76f,
                    defaultY = 0.86f,
                    baseSizeDp = 170f,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "A", buttonText = "A"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                        ),
                ) +
                listOf(
                    lButtonSpec(defaultX = 0.10f, defaultY = 0.68f),
                    rButtonSpec(defaultX = 0.90f, defaultY = 0.68f),
                    iconButtonSpec(HudControlIds.BTN_SELECT, "Select", KeyEvent.KEYCODE_BUTTON_SELECT, R.drawable.button_select, 0.10f, 0.56f),
                    fastForwardButtonSpec(defaultX = 0.30f, defaultY = 0.56f),
                    startButtonSpec(defaultX = 0.50f, defaultY = 0.56f),
                    menuButtonSpec(defaultX = 0.90f, defaultY = 0.56f),
                )

        TouchControllerID.SNES ->
            dpadSpecs(
                motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                defaultX = 0.245f,
                defaultY = 0.825f,
                baseSizeDp = 170f,
                ungrouped = settings.ungroupDpad,
            ) +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    defaultX = 0.755f,
                    defaultY = 0.825f,
                    baseSizeDp = 170f,
                    items = abxyItems(),
                ) +
                listOf(
                    lButtonSpec(defaultX = 0.10f, defaultY = 0.675f),
                    rButtonSpec(defaultX = 0.90f, defaultY = 0.675f),
                    iconButtonSpec(HudControlIds.BTN_SELECT, "Select", KeyEvent.KEYCODE_BUTTON_SELECT, R.drawable.button_select, 0.10f, 0.575f),
                    fastForwardButtonSpec(defaultX = 0.30f, defaultY = 0.575f),
                    startButtonSpec(defaultX = 0.50f, defaultY = 0.575f),
                    menuButtonSpec(defaultX = 0.90f, defaultY = 0.575f),
                )

        TouchControllerID.THREE_DO ->
            dpadSpecs(
                motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                defaultX = 0.245f,
                defaultY = 0.825f,
                baseSizeDp = 170f,
                ungrouped = settings.ungroupDpad,
            ) +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    rotation = -30f,
                    defaultX = 0.755f,
                    defaultY = 0.825f,
                    baseSizeDp = 170f,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "C", buttonText = "C"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "A", buttonText = "A"),
                        ),
                ) +
                listOf(
                    lButtonSpec(defaultX = 0.10f, defaultY = 0.675f),
                    rButtonSpec(defaultX = 0.90f, defaultY = 0.675f),
                    iconButtonSpec(HudControlIds.BTN_SELECT, "Select", KeyEvent.KEYCODE_BUTTON_SELECT, R.drawable.button_select, 0.10f, 0.575f),
                    fastForwardButtonSpec(defaultX = 0.30f, defaultY = 0.575f),
                    startButtonSpec(defaultX = 0.50f, defaultY = 0.575f),
                    menuButtonSpec(defaultX = 0.90f, defaultY = 0.575f),
                )

        TouchControllerID.DESMUME ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items = abxyItems(),
                ) +
                listOf(
                    lButtonSpec(),
                    rButtonSpec(),
                    selectButtonSpec(),
                    startButtonSpec(),
                    iconButtonSpec(HudControlIds.BTN_MIC, "Mic", KeyEvent.KEYCODE_BUTTON_THUMBL, R.drawable.button_mic, 0.12f, 0.86f),
                    iconButtonSpec(HudControlIds.BTN_CLOSE_SCREEN, "Close Lid", KeyEvent.KEYCODE_BUTTON_L2, R.drawable.button_close_screen, 0.24f, 0.86f),
                    fastForwardButtonSpec(defaultX = 0.76f, defaultY = 0.86f),
                    menuButtonSpec(),
                )

        TouchControllerID.MELONDS ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items = abxyItems(),
                ) +
                listOf(
                    lButtonSpec(),
                    rButtonSpec(),
                    selectButtonSpec(),
                    startButtonSpec(),
                    iconButtonSpec(HudControlIds.BTN_MIC, "Mic", KeyEvent.KEYCODE_BUTTON_L2, R.drawable.button_mic, 0.12f, 0.86f),
                    iconButtonSpec(HudControlIds.BTN_CLOSE_SCREEN, "Close Lid", KeyEvent.KEYCODE_BUTTON_THUMBL, R.drawable.button_close_screen, 0.24f, 0.86f),
                    fastForwardButtonSpec(defaultX = 0.76f, defaultY = 0.86f),
                    menuButtonSpec(),
                )

        TouchControllerID.PSX ->
            psxLeftSpecs(settings.ungroupDpad, psxLeftJoystick) +
                psxFaceSpecs(settings.ungroupFaceButtons) +
                listOf(
                    l1ButtonSpec(),
                    l2ButtonSpec(),
                    r1ButtonSpec(),
                    r2ButtonSpec(),
                    selectButtonSpec(),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.PSX_DUALSHOCK,
        TouchControllerID.PS2,
        ->
            primaryDpad +
                psxFaceSpecs(settings.ungroupFaceButtons) +
                listOf(
                    leftAnalogSpec(),
                    rightAnalogSpec(),
                    l1ButtonSpec(),
                    l2ButtonSpec(),
                    r1ButtonSpec(),
                    r2ButtonSpec(),
                    selectButtonSpec(),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.N64 ->
            dpadSpecs(
                motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                defaultX = 0.1989f,
                defaultY = 0.6833f,
                baseSizeDp = 156.2f,
                ungrouped = settings.ungroupDpad,
            ) +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    label = "A / B / Z",
                    rotation = n64FaceRotationDegrees(settings.rotation),
                    defaultX = 0.8011f,
                    defaultY = 0.6833f,
                    baseSizeDp = 156.2f,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "A", buttonText = "A"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "B", buttonText = "B"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_L2, "Z", buttonText = "Z"),
                        ),
                ) +
                listOf(
                    leftAnalogSpec(
                        baseSizeDp = 145.2f,
                        defaultXFraction = 0.1944f,
                        defaultYFraction = 0.8896f,
                    ),
                ) +
                n64CPadSpecs(
                    ungrouped = settings.ungroupSecondaryDpad,
                    defaultX = 0.8056f,
                    defaultY = 0.8667f,
                    baseSizeDp = 149.3f,
                ) +
                listOf(
                    lButtonSpec(defaultX = 0.0926f, defaultY = 0.5458f),
                    rButtonSpec(defaultX = 0.9074f, defaultY = 0.5458f),
                    startButtonSpec(defaultX = 0.50f, defaultY = 0.5458f),
                    fastForwardButtonSpec(defaultX = 0.50f, defaultY = 0.7979f),
                    menuButtonSpec(defaultX = 0.7037f, defaultY = 0.5458f),
                )

        TouchControllerID.PSP ->
            primaryDpad +
                psxFaceSpecs(settings.ungroupFaceButtons) +
                listOf(
                    leftAnalogSpec(),
                    lButtonSpec(),
                    rButtonSpec(),
                    selectButtonSpec(),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.PSVITA ->
            primaryDpad +
                psxFaceSpecs(settings.ungroupFaceButtons) +
                listOf(
                    leftAnalogSpec(analogPressId = null),
                    rightAnalogSpec(analogPressId = null),
                    lButtonSpec(),
                    rButtonSpec(),
                    textButtonSpec(HudControlIds.BTN_L2, "Rear Touch", KeyEvent.KEYCODE_BUTTON_L2, "Rear", 0.24f, 0.54f),
                    selectButtonSpec(),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.NINTENDO_3DS -> {
            val leftAnalog = leftAnalogSpec()
            val groupedDpad = primaryDpad.singleOrNull()
            val mainAnalog = leftAnalogSpec(analogPressId = null)
            val dpadSlot =
                groupedDpad?.let { listOf(threeDsSwappableSpec(it, mainAnalog, "D-Pad / Joystick", swapThreeDsDpadJoystick)) } ?: primaryDpad
            val analogSlot =
                groupedDpad?.let { threeDsSwappableSpec(leftAnalog, it, "Joystick / D-Pad", swapThreeDsDpadJoystick) } ?: leftAnalog
            dpadSlot +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items = abxyItems(),
                ) +
                listOf(
                    analogSlot,
                    lButtonSpec(),
                    rButtonSpec(),
                    selectButtonSpec(),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )
        }

        TouchControllerID.ARCADE_4 ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "Button 1"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "Button 2"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "Button 3"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "Button 4"),
                        ),
                ) +
                listOf(
                    coinButtonSpec(),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.ARCADE_6 ->
            primaryDpad +
                central6FaceSpecs(
                    label = "Face Buttons",
                    rotation = settings.rotation,
                    ungrouped = settings.ungroupFaceButtons,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "Button 1"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "Button 2"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "Button 3"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "Button 4"),
                        ),
                ) +
                listOf(
                    textButtonSpec(HudControlIds.BTN_L1, "Button 5", KeyEvent.KEYCODE_BUTTON_L1, null, 0.72f, 0.56f),
                    textButtonSpec(HudControlIds.BTN_R1, "Button 6", KeyEvent.KEYCODE_BUTTON_R1, null, 0.86f, 0.50f),
                    coinButtonSpec(),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.DOS ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items = abxyItems(),
                ) +
                listOf(
                    leftAnalogSpec(),
                    rightAnalogSpec(),
                    l1ButtonSpec(),
                    l2ButtonSpec(),
                    r1ButtonSpec(),
                    r2ButtonSpec(),
                    selectButtonSpec(),
                    startButtonSpec(),
                    iconButtonSpec(HudControlIds.BTN_KEYBOARD, "Keyboard", KeyEvent.KEYCODE_BUTTON_THUMBL, R.drawable.button_keyboard, 0.12f, 0.86f),
                    fastForwardButtonSpec(defaultX = 0.76f, defaultY = 0.86f),
                    menuButtonSpec(),
                )

        TouchControllerID.VB ->
            dpadSpecs(
                motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                defaultX = 0.211f,
                defaultY = 0.646f,
                ungrouped = settings.ungroupDpad,
            ) +
                dpadSpecs(
                    motionSource = ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD,
                    groupId = HudControlIds.RIGHT_DPAD,
                    groupLabel = "Right D-Pad",
                    childLabelPrefix = "R-",
                    defaultX = 0.789f,
                    defaultY = 0.646f,
                    isSecondary = true,
                    ungrouped = settings.ungroupSecondaryDpad,
                ) +
                listOf(
                    textButtonSpec(HudControlIds.BTN_L, "L", KeyEvent.KEYCODE_BUTTON_L1, "L", 0.093f, 0.454f, flatShoulderWidthAspect = 1.48f),
                    fastForwardButtonSpec(defaultX = 0.245f, defaultY = 0.454f),
                    iconButtonSpec(HudControlIds.BTN_SELECT, "Select", KeyEvent.KEYCODE_BUTTON_SELECT, R.drawable.button_select, 0.398f, 0.454f),
                    iconButtonSpec(HudControlIds.BTN_START, "Start", KeyEvent.KEYCODE_BUTTON_START, R.drawable.button_start, 0.602f, 0.454f),
                    iconButtonSpec(HudControlIds.BTN_MENU, "Menu", KeyEvent.KEYCODE_BUTTON_MODE, R.drawable.button_menu, 0.755f, 0.454f, canHide = false),
                    textButtonSpec(HudControlIds.BTN_R, "R", KeyEvent.KEYCODE_BUTTON_R1, "R", 0.907f, 0.454f, flatShoulderWidthAspect = 1.48f),
                    textButtonSpec(HudControlIds.BTN_B, "B", KeyEvent.KEYCODE_BUTTON_B, "B", 0.30f, 0.798f),
                    textButtonSpec(HudControlIds.BTN_A, "A", KeyEvent.KEYCODE_BUTTON_A, "A", 0.70f, 0.798f),
                )

        TouchControllerID.POKEMINI ->
            dpadSpecs(
                motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                defaultX = 0.250f,
                defaultY = 0.720f,
                ungrouped = settings.ungroupDpad,
            ) +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    rotation = -30f,
                    defaultX = 0.750f,
                    defaultY = 0.720f,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "A", buttonText = "A"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                        ),
                ) +
                listOf(
                    textButtonSpec(HudControlIds.BTN_L, "Shake", KeyEvent.KEYCODE_BUTTON_L1, "SHAKE", 0.094f, 0.546f),
                    textButtonSpec(HudControlIds.BTN_SELECT, "Power", KeyEvent.KEYCODE_BUTTON_SELECT, "PWR", 0.296f, 0.546f),
                    iconButtonSpec(HudControlIds.BTN_MENU, "Menu", KeyEvent.KEYCODE_BUTTON_MODE, R.drawable.button_menu, 0.500f, 0.546f, canHide = false),
                    fastForwardButtonSpec(defaultX = 0.704f, defaultY = 0.546f),
                    textButtonSpec(HudControlIds.BTN_R, "C", KeyEvent.KEYCODE_BUTTON_R1, "C", 0.900f, 0.546f),
                )

        TouchControllerID.VECTREX ->
            listOf(
                leftAnalogSpec(
                    label = "Analog Stick",
                    baseSizeDp = 160f,
                    defaultXFraction = 0.18f,
                    defaultYFraction = 0.72f,
                ),
            ) +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "1", buttonText = "1"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "2", buttonText = "2"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "3", buttonText = "3"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "4", buttonText = "4"),
                        ),
                ) +
                listOf(
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.DREAMCAST ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "B", buttonText = "B"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "A", buttonText = "A"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "X", buttonText = "X"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "Y", buttonText = "Y"),
                        ),
                ) +
                listOf(
                    leftAnalogSpec(),
                    textButtonSpec(HudControlIds.BTN_L2, "L", KeyEvent.KEYCODE_BUTTON_L2, "L", 0.11f, 0.54f, flatShoulderWidthAspect = 1.48f),
                    textButtonSpec(HudControlIds.BTN_R2, "R", KeyEvent.KEYCODE_BUTTON_R2, "R", 0.89f, 0.54f, flatShoulderWidthAspect = 1.48f),
                    startButtonSpec(),
                    fastForwardButtonSpec(),
                    menuButtonSpec(),
                )

        TouchControllerID.GAMECUBE ->
            stickDpadSpecs(settings.ungroupDpad) +
                gameCubeFaceSpecs(
                    rotation = settings.rotation,
                    ungrouped = settings.ungroupFaceButtons,
                    defaultX = 0.8011f,
                    defaultY = 0.6985f,
                    baseSizeDp = 150f,
                ) +
                listOf(
                    rightAnalogSpec(
                        label = "C-Stick",
                        baseSizeDp = 150f,
                        defaultXFraction = 0.8011f,
                        defaultYFraction = 0.884f,
                        analogPressId = null,
                    ),
                    textButtonSpec(HudControlIds.BTN_L, "L", KeyEvent.KEYCODE_BUTTON_L2, "L", 0.0926f, 0.5628f, flatShoulderWidthAspect = 1.48f),
                    textButtonSpec(HudControlIds.BTN_Z, "Z", KeyEvent.KEYCODE_BUTTON_R1, "Z", 0.7037f, 0.5628f, flatShoulderWidthAspect = 1.22f),
                    textButtonSpec(HudControlIds.BTN_R, "R", KeyEvent.KEYCODE_BUTTON_R2, "R", 0.9074f, 0.5628f, flatShoulderWidthAspect = 1.48f),
                    startButtonSpec(defaultX = 0.50f, defaultY = 0.5628f),
                    menuButtonSpec(defaultX = 0.50f, defaultY = 0.6985f),
                    fastForwardButtonSpec(defaultX = 0.50f, defaultY = 0.8703f),
                )

        TouchControllerID.WII_NUNCHUK ->
            stickDpadSpecs(settings.ungroupDpad) +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    rotation = -30f,
                    defaultX = 0.8011f,
                    defaultY = 0.6985f,
                    baseSizeDp = 150f,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "A", buttonText = "A"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                        ),
                ) +
                listOf(
                    textButtonSpec(HudControlIds.BTN_Z, "Z", KeyEvent.KEYCODE_BUTTON_Y, "Z", 0.0926f, 0.5628f, flatShoulderWidthAspect = 1.28f),
                    textButtonSpec(HudControlIds.BTN_EXTRA_C, "C", KeyEvent.KEYCODE_BUTTON_X, "C", 0.2963f, 0.5628f),
                    textButtonSpec(HudControlIds.BTN_SELECT, "Minus", KeyEvent.KEYCODE_BUTTON_L1, "−", 0.50f, 0.5628f),
                    wiiHomeSpec(defaultX = 0.7037f, defaultY = 0.5628f),
                    textButtonSpec(HudControlIds.BTN_START, "Plus", KeyEvent.KEYCODE_BUTTON_R1, "+", 0.9074f, 0.5628f),
                    wiiShakeSpec(defaultX = 0.7108f, defaultY = 0.8433f),
                    textButtonSpec(HudControlIds.BTN_1, "1", KeyEvent.KEYCODE_BUTTON_START, "1", 0.8914f, 0.8433f),
                    textButtonSpec(HudControlIds.BTN_2, "2", KeyEvent.KEYCODE_BUTTON_SELECT, "2", 0.8914f, 0.9247f),
                    menuButtonSpec(defaultX = 0.50f, defaultY = 0.6985f),
                    fastForwardButtonSpec(defaultX = 0.50f, defaultY = 0.8703f),
                )

        TouchControllerID.WII_SIDEWAYS ->
            wiiRemoteSpecs(
                settings = settings,
                primaryLabels = "2" to "1",
                secondarySpecs =
                    listOf(
                        textButtonSpec(HudControlIds.BTN_A, "A", KeyEvent.KEYCODE_BUTTON_X, "A", 0.7037f, 0.689f),
                        textButtonSpec(HudControlIds.BTN_B, "B", KeyEvent.KEYCODE_BUTTON_Y, "B", 0.9074f, 0.689f),
                    ),
            )

        TouchControllerID.WII_UPRIGHT ->
            wiiRemoteSpecs(
                settings = settings,
                primaryLabels = "A" to "B",
                secondarySpecs =
                    listOf(
                        textButtonSpec(HudControlIds.BTN_1, "1", KeyEvent.KEYCODE_BUTTON_X, "1", 0.7037f, 0.689f),
                        textButtonSpec(HudControlIds.BTN_2, "2", KeyEvent.KEYCODE_BUTTON_Y, "2", 0.9074f, 0.689f),
                    ),
            )

        TouchControllerID.WII_CLASSIC,
        TouchControllerID.WII_CLASSIC_PRO,
        -> {
            val isPro = controllerId == TouchControllerID.WII_CLASSIC_PRO
            val lKey = if (isPro) KeyEvent.KEYCODE_BUTTON_L1 else KeyEvent.KEYCODE_BUTTON_L2
            val rKey = if (isPro) KeyEvent.KEYCODE_BUTTON_R1 else KeyEvent.KEYCODE_BUTTON_R2
            val zlKey = if (isPro) KeyEvent.KEYCODE_BUTTON_L2 else KeyEvent.KEYCODE_BUTTON_L1
            val zrKey = if (isPro) KeyEvent.KEYCODE_BUTTON_R2 else KeyEvent.KEYCODE_BUTTON_R1
            dpadSpecs(
                motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                defaultX = 0.1989f,
                defaultY = 0.6985f,
                baseSizeDp = 150f,
                ungrouped = settings.ungroupDpad,
            ) +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    defaultX = 0.8011f,
                    defaultY = 0.6985f,
                    baseSizeDp = 150f,
                    items = abxyItems(),
                ) +
                listOf(
                    leftAnalogSpec(
                        baseSizeDp = 150f,
                        defaultXFraction = 0.1989f,
                        defaultYFraction = 0.884f,
                        analogPressId = null,
                    ),
                    rightAnalogSpec(
                        baseSizeDp = 150f,
                        defaultXFraction = 0.8011f,
                        defaultYFraction = 0.884f,
                        analogPressId = null,
                    ),
                    textButtonSpec(HudControlIds.BTN_L, "L", lKey, "L", 0.0926f, 0.5628f, flatShoulderWidthAspect = 1.48f),
                    textButtonSpec(HudControlIds.BTN_ZL, "ZL", zlKey, "ZL", 0.2963f, 0.5628f, flatShoulderWidthAspect = 1.22f),
                    textButtonSpec(HudControlIds.BTN_ZR, "ZR", zrKey, "ZR", 0.7037f, 0.5628f, flatShoulderWidthAspect = 1.22f),
                    textButtonSpec(HudControlIds.BTN_R, "R", rKey, "R", 0.9074f, 0.5628f, flatShoulderWidthAspect = 1.48f),
                    textButtonSpec(HudControlIds.BTN_SELECT, "Minus", KeyEvent.KEYCODE_BUTTON_SELECT, "−", 0.2963f, 0.477f),
                    wiiHomeSpec(defaultX = 0.50f, defaultY = 0.477f),
                    textButtonSpec(HudControlIds.BTN_START, "Plus", KeyEvent.KEYCODE_BUTTON_START, "+", 0.7037f, 0.477f),
                    menuButtonSpec(defaultX = 0.9074f, defaultY = 0.477f),
                    fastForwardButtonSpec(defaultX = 0.50f, defaultY = 0.5628f),
                )
        }

        TouchControllerID.SATURN,
        TouchControllerID.SATURN_3D,
        -> {
            val analogList =
                if (controllerId == TouchControllerID.SATURN_3D) {
                    listOf(leftAnalogSpec(defaultXFraction = 0.25f, defaultYFraction = 0.60f))
                } else {
                    emptyList()
                }
            val saturnDpad =
                dpadSpecs(
                    motionSource =
                        if (controllerId == TouchControllerID.SATURN) {
                            ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK
                        } else {
                            ComposeTouchLayouts.MOTION_SOURCE_DPAD
                        },
                    defaultX = 0.25f,
                    defaultY = 0.77f,
                    ungrouped = settings.ungroupDpad,
                )
            saturnDpad +
                central6FaceSpecs(
                    label = "X / Y / Z / A / B / C",
                    rotation = settings.rotation,
                    ungrouped = settings.ungroupFaceButtons,
                    defaultX = 0.68f,
                    defaultY = 0.69f,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "X", buttonText = "X"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "Y", buttonText = "Y"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_R1, "Z", buttonText = "Z"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "A", buttonText = "A"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "B", buttonText = "B"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_L1, "C", buttonText = "C"),
                        ),
                ) +
                analogList +
                listOf(
                    textButtonSpec(HudControlIds.BTN_L2, "L", KeyEvent.KEYCODE_BUTTON_L2, "L", 0.09f, 0.475f, flatShoulderWidthAspect = 1.48f),
                    fastForwardButtonSpec(defaultX = 0.295f, defaultY = 0.475f),
                    startButtonSpec(defaultX = 0.50f, defaultY = 0.475f),
                    menuButtonSpec(defaultX = 0.705f, defaultY = 0.475f),
                    textButtonSpec(HudControlIds.BTN_R2, "R", KeyEvent.KEYCODE_BUTTON_R2, "R", 0.91f, 0.475f, flatShoulderWidthAspect = 1.48f),
                )
        }

        TouchControllerID.COLECOVISION ->
            keypadConsoleSpecs(
                primaryLeft =
                    dpadSpecs(
                        motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                        defaultX = 0.1944f,
                        defaultY = 0.8667f,
                        baseSizeDp = 148f,
                        ungrouped = settings.ungroupDpad,
                    ),
                faceItems =
                    listOf(
                        FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "R Fire", buttonText = "R"),
                        FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "L Fire", buttonText = "L"),
                    ),
                ungroupFaceButtons = settings.ungroupFaceButtons,
                selectLabel = "#",
                selectText = "#",
                selectDefaultX = 0.10f,
                selectDefaultY = 0.47f,
                startSpec = textButtonSpec(HudControlIds.BTN_START, "*", KeyEvent.KEYCODE_BUTTON_START, "*", 0.9074f, 0.5917f),
                keypadToggleId = ComposeTouchLayouts.VIRTUAL_KEY_COLECO_KEYPAD_TOGGLE,
                keypadId = HudControlIds.COLECO_KEYPAD,
                keypadContent = { ColecoKeypadPanel(modifier = Modifier.fillMaxSize()) },
            )

        TouchControllerID.ATARI5200 ->
            atari5200Specs(useAnalogStick = false, settings = settings)

        TouchControllerID.ATARI5200_ANALOG ->
            atari5200Specs(useAnalogStick = true, settings = settings)

        TouchControllerID.ATARI_JAGUAR ->
            keypadConsoleSpecs(
                primaryLeft =
                    dpadSpecs(
                        motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                        defaultX = 0.1944f,
                        defaultY = 0.8667f,
                        baseSizeDp = 148f,
                        ungrouped = settings.ungroupDpad,
                    ),
                faceItems =
                    listOf(
                        FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "A", buttonText = "A"),
                        FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
                        FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "C", buttonText = "C"),
                    ),
                ungroupFaceButtons = settings.ungroupFaceButtons,
                selectLabel = "Pause",
                selectText = "II",
                selectDefaultX = 0.0926f,
                selectDefaultY = 0.6605f,
                startSpec = startButtonSpec(defaultX = 0.9074f, defaultY = 0.5688f),
                keypadToggleId = ComposeTouchLayouts.VIRTUAL_KEY_JAGUAR_KEYPAD_TOGGLE,
                keypadId = HudControlIds.JAGUAR_KEYPAD,
                keypadContent = { AtariJaguarKeypadPanel(modifier = Modifier.fillMaxSize()) },
            )

        TouchControllerID.J2ME_PHONE -> j2mePhoneSpecs(settings)

        TouchControllerID.J2ME_KEYPAD -> j2meKeypadSpecs(settings)

        TouchControllerID.ATARI800 ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "Fire 2", buttonText = "F2"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "Fire", buttonText = "FIRE"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "Space", buttonText = "SPC"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "Return", buttonText = "RET"),
                        ),
                ) +
                listOf(
                    textButtonSpec(HudControlIds.BTN_L2, "Esc", KeyEvent.KEYCODE_BUTTON_L2, "ESC", 0.12f, 0.52f),
                    textButtonSpec(HudControlIds.BTN_L1, "Option", KeyEvent.KEYCODE_BUTTON_L1, "OPT", 0.24f, 0.52f),
                    iconButtonSpec(HudControlIds.BTN_SELECT, "Select", KeyEvent.KEYCODE_BUTTON_SELECT, R.drawable.button_select, 0.36f, 0.52f),
                    iconButtonSpec(HudControlIds.BTN_KEYBOARD, "Keyboard", KeyEvent.KEYCODE_BUTTON_THUMBL, R.drawable.button_keyboard, 0.12f, 0.86f),
                    textButtonSpec(HudControlIds.BTN_R2, "Help", KeyEvent.KEYCODE_BUTTON_R2, "HELP", 0.88f, 0.52f),
                    startButtonSpec(defaultX = 0.76f, defaultY = 0.52f),
                    fastForwardButtonSpec(defaultX = 0.76f, defaultY = 0.86f),
                    menuButtonSpec(),
                )

        TouchControllerID.MSX ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "Button 1", buttonText = "1"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "Button 2", buttonText = "2"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "Button 3", buttonText = "3"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "Button 4", buttonText = "4"),
                        ),
                ) +
                listOf(
                    iconButtonSpec(HudControlIds.BTN_KEYBOARD, "Keyboard", KeyEvent.KEYCODE_BUTTON_SELECT, R.drawable.button_keyboard, 0.12f, 0.86f),
                    startButtonSpec(defaultX = 0.76f, defaultY = 0.52f),
                    fastForwardButtonSpec(defaultX = 0.76f, defaultY = 0.86f),
                    menuButtonSpec(),
                )

        TouchControllerID.MSX_KEYBOARD ->
            primaryDpad +
                faceSpecs(
                    ungrouped = settings.ungroupFaceButtons,
                    items =
                        listOf(
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "Return", buttonText = "RET"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "Space", buttonText = "SPC"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "Graph", buttonText = "GRPH"),
                            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "Ctrl", buttonText = "CTRL"),
                        ),
                ) +
                listOf(
                    iconButtonSpec(HudControlIds.BTN_KEYBOARD, "Keyboard", KeyEvent.KEYCODE_BUTTON_SELECT, R.drawable.button_keyboard, 0.12f, 0.86f),
                    fastForwardButtonSpec(defaultX = 0.76f, defaultY = 0.86f),
                    menuButtonSpec(),
                )
    }
}

private fun atari5200Specs(
    useAnalogStick: Boolean,
    settings: TouchControllerSettingsManager.Settings,
): List<HudControlSpec> {
    val leftControl =
        if (useAnalogStick) {
            listOf(
                leftAnalogSpec(
                    baseSizeDp = 148f,
                    defaultXFraction = 0.1944f,
                    defaultYFraction = 0.8667f,
                    analogPressId = null,
                ),
            )
        } else {
            dpadSpecs(
                motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
                defaultX = 0.1944f,
                defaultY = 0.8667f,
                baseSizeDp = 148f,
                ungrouped = settings.ungroupDpad,
            )
        }

    return keypadConsoleSpecs(
        primaryLeft = leftControl,
        faceItems =
            listOf(
                FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "1", buttonText = "1"),
                FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "2", buttonText = "2"),
            ),
        ungroupFaceButtons = settings.ungroupFaceButtons,
        selectLabel = "Pause",
        selectText = "II",
        selectDefaultX = 0.0926f,
        selectDefaultY = 0.6605f,
        startSpec = startButtonSpec(defaultX = 0.9074f, defaultY = 0.5688f),
        keypadToggleId = ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_KEYPAD_TOGGLE,
        keypadId = HudControlIds.ATARI5200_KEYPAD,
        keypadContent = { Atari5200KeypadPanel(modifier = Modifier.fillMaxSize()) },
    )
}

private fun keypadConsoleSpecs(
    primaryLeft: List<HudControlSpec>,
    faceItems: List<FaceButtonItem>,
    ungroupFaceButtons: Boolean,
    selectLabel: String,
    selectText: String,
    selectDefaultX: Float,
    selectDefaultY: Float,
    startSpec: HudControlSpec,
    keypadToggleId: Int,
    keypadId: String,
    keypadContent: @Composable PadKitScope.() -> Unit,
): List<HudControlSpec> =
    primaryLeft +
        faceSpecs(
            ungrouped = ungroupFaceButtons,
            rotation = -30f,
            defaultX = 0.8056f,
            defaultY = 0.8667f,
            baseSizeDp = 148f,
            items = faceItems,
        ) +
        listOf(
            textButtonSpec(HudControlIds.BTN_SELECT, selectLabel, KeyEvent.KEYCODE_BUTTON_SELECT, selectText, selectDefaultX, selectDefaultY),
            fastForwardButtonSpec(defaultX = 0.0926f, defaultY = 0.4771f),
            HudControlSpec(
                id = HudControlIds.BTN_KEYPAD_TOGGLE,
                label = "Keypad Toggle (123)",
                baseSizeDp = 56f,
                defaultXFraction = 0.1435f,
                defaultYFraction = 0.5688f,
                canHide = true,
            ) {
                LemuroidControlButton(
                    modifier = Modifier.fillMaxSize(),
                    id = Id.Key(keypadToggleId),
                    label = "123",
                    active = LocalKeypadVisible.current,
                )
            },
            iconButtonSpec(HudControlIds.BTN_MENU, "Menu", KeyEvent.KEYCODE_BUTTON_MODE, R.drawable.button_menu, 0.9074f, 0.4771f, canHide = false),
            startSpec,
            HudControlSpec(
                id = keypadId,
                label = "Keypad (0-9, *, #)",
                baseSizeDp = 140f,
                defaultXFraction = 0.50f,
                defaultYFraction = 0.60f,
                canHide = true,
                widthAspect = 1.0f,
                heightAspect = 1.30f,
                maxPortraitHeightFraction = if (keypadId == HudControlIds.COLECO_KEYPAD) 0.215f else 0.268f,
                content = keypadContent,
            ),
        )

private fun j2mePhoneSpecs(settings: TouchControllerSettingsManager.Settings): List<HudControlSpec> =
    listOf(
        phoneSoftKeySpec(HudControlIds.BTN_SOFT_LEFT, "Left Soft Key", KeyEvent.KEYCODE_BUTTON_Y, "L", 0.1600f, 0.5441f),
        phoneSoftKeySpec(HudControlIds.BTN_SOFT_RIGHT, "Right Soft Key", KeyEvent.KEYCODE_BUTTON_A, "R", 0.8400f, 0.5441f),
        menuButtonSpec(defaultX = 0.9150f, defaultY = 0.6334f),
        fastForwardButtonSpec(defaultX = 0.2230f, defaultY = 0.6334f),
        textButtonSpec(HudControlIds.BTN_CLEAR, "Clear", KeyEvent.KEYCODE_BUTTON_X, "C", 0.0850f, 0.6334f),
    ) +
        phoneKeypadSpecs(ungrouped = settings.ungroupKeypad) +
        phoneDirectionPadSpecs(ungrouped = settings.ungroupDpad)

private fun phoneKeypadSpecs(ungrouped: Boolean): List<HudControlSpec> {
    if (ungrouped) {
        return keypadKeySpecs(centerX = 0.50f, centerY = 0.8465f, stepX = 0.2676f, stepY = 0.0648f) {
                id,
                label,
                keyCode,
                x,
                y,
            ->
            HudControlSpec(
                id = id,
                label = label,
                baseSizeDp = PHONE_KEYPAD_SIZE_DP / 3f,
                defaultXFraction = x,
                defaultYFraction = y,
                heightAspect = PHONE_KEYPAD_HEIGHT_ASPECT * 3f / 4f,
                toggleKeyCode = keyCode,
            ) {
                LemuroidControlButton(
                    modifier = Modifier.fillMaxSize(),
                    id = Id.Key(keyCode),
                    label = label,
                    shape = GlassSurfaceShape.RECTANGLE,
                )
            }
        }
    }
    return listOf(
        HudControlSpec(
            id = HudControlIds.PHONE_KEYPAD,
            label = "Keypad (0-9, *, #)",
            baseSizeDp = PHONE_KEYPAD_SIZE_DP,
            defaultXFraction = 0.50f,
            defaultYFraction = 0.8465f,
            canHide = true,
            widthAspect = 1.0f,
            heightAspect = PHONE_KEYPAD_HEIGHT_ASPECT,
            toggleMembers = phoneKeypadToggleMembers(),
        ) {
            PhoneKeypad(modifier = Modifier.fillMaxSize())
        },
    )
}

private fun phoneDirectionPadSpecs(ungrouped: Boolean): List<HudControlSpec> {
    if (!ungrouped) {
        return listOf(
            HudControlSpec(
                id = HudControlIds.LEFT_DPAD,
                label = "D-Pad + OK",
                baseSizeDp = PHONE_DIRECTION_PAD_SIZE_DP,
                defaultXFraction = 0.50f,
                defaultYFraction = 0.6025f,
                toggleMembers = phoneDirectionToggleMembers(),
            ) {
                PhoneDirectionPad(modifier = Modifier.fillMaxSize())
            },
        )
    }
    val arrows = directionalItemsFor(ComposeTouchLayouts.MOTION_SOURCE_DPAD, isSecondary = false, labelPrefix = "")
    return arrows.map { item ->
        HudControlSpec(
            id = item.controlId,
            label = item.label,
            baseSizeDp = PHONE_DIRECTION_PAD_SIZE_DP * PHONE_ARROW_FRACTION,
            defaultXFraction = 0.50f + item.unitOffsetX / HUD_GROUP_RADIAL_UNIT_OFFSET * 0.1240f,
            defaultYFraction = 0.6025f + item.unitOffsetY / HUD_GROUP_RADIAL_UNIT_OFFSET * 0.0573f,
            toggleKeyCode = item.keyCode,
        ) {
            LemuroidControlButton(
                modifier = Modifier.fillMaxSize(),
                id = Id.Key(item.keyCode),
                icon = item.altIconRes,
            )
        }
    } +
        HudControlSpec(
            id = HudControlIds.BTN_OK,
            label = "OK",
            baseSizeDp = PHONE_DIRECTION_PAD_SIZE_DP * PHONE_OK_FRACTION,
            defaultXFraction = 0.50f,
            defaultYFraction = 0.6025f,
            toggleKeyCode = KeyEvent.KEYCODE_BUTTON_B,
        ) {
            LemuroidControlButton(
                modifier = Modifier.fillMaxSize(),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_B),
                label = "OK",
            )
        }
}

private fun keypadKeySpecs(
    centerX: Float,
    centerY: Float,
    stepX: Float,
    stepY: Float,
    spec: (id: String, label: String, keyCode: Int, x: Float, y: Float) -> HudControlSpec,
): List<HudControlSpec> =
    J2ME_KEYPAD_ROWS.flatMapIndexed { row, keys ->
        keys.mapIndexed { column, (label, keyCode) ->
            spec(
                HudControlIds.phoneKeyId(keyCode),
                label,
                keyCode,
                centerX + (column - 1f) * stepX,
                centerY + (row - 1.5f) * stepY,
            )
        }
    }

private fun phoneSoftKeySpec(
    id: String,
    label: String,
    keyCode: Int,
    buttonText: String,
    defaultX: Float,
    defaultY: Float,
) = HudControlSpec(
    id = id,
    label = label,
    baseSizeDp = 100f,
    defaultXFraction = defaultX,
    defaultYFraction = defaultY,
    widthAspect = 1.0f,
    heightAspect = 0.50f,
    toggleKeyCode = keyCode,
) {
    LemuroidControlButton(
        modifier = Modifier.fillMaxSize(),
        id = Id.Key(keyCode),
        label = buttonText,
        shape = com.swordfish.touchinput.radial.ui.GlassSurfaceShape.RECTANGLE,
    )
}

private fun phoneKeypadToggleMembers(): List<HudToggleableMember> =
    J2ME_KEYPAD_ROWS.flatten().map { (label, keyCode) ->
        HudToggleableMember(
            childControlId = HudControlIds.phoneKeyId(keyCode),
            keyCode = keyCode,
            label = label,
        )
    }

private fun j2meKeypadSpecs(settings: TouchControllerSettingsManager.Settings): List<HudControlSpec> =
    listOf(
        textButtonSpec(HudControlIds.BTN_CLEAR, "Clear", KeyEvent.KEYCODE_BUTTON_X, "C", 0.14f, 0.615f),
        fastForwardButtonSpec(defaultX = 0.38f, defaultY = 0.615f),
        menuButtonSpec(defaultX = 0.86f, defaultY = 0.615f),
    ) +
        j2meKeypadBlockSpecs(ungrouped = settings.ungroupKeypad) +
        j2meArrowsBlockSpecs(ungrouped = settings.ungroupDpad)

private fun j2meKeypadBlockSpecs(ungrouped: Boolean): List<HudControlSpec> {
    if (ungrouped) {
        return keypadKeySpecs(centerX = 0.25f, centerY = 0.835f, stepX = J2ME_STEP_X, stepY = J2ME_STEP_Y) {
                id,
                label,
                keyCode,
                x,
                y,
            ->
            j2meBlockKeySpec(id, label, J2ME_CELL_FRACTION, x, y, keyCode) {
                LemuroidControlButton(
                    modifier = Modifier.fillMaxSize(),
                    id = Id.Key(keyCode),
                    label = label,
                )
            }
        }
    }
    return listOf(
        HudControlSpec(
            id = HudControlIds.J2ME_KEYPAD,
            label = "Keypad (0-9, *, #)",
            baseSizeDp = J2ME_BLOCK_SIZE_DP,
            defaultXFraction = 0.25f,
            defaultYFraction = 0.835f,
            heightAspect = J2ME_BLOCK_HEIGHT_ASPECT,
            maxWidthFraction = J2ME_BLOCK_WIDTH_FRACTION,
            maxPortraitHeightFraction = J2ME_BLOCK_HEIGHT_FRACTION,
            toggleMembers = phoneKeypadToggleMembers(),
        ) {
            J2meKeypadPanel(modifier = Modifier.fillMaxSize())
        },
    )
}

private fun j2meArrowsBlockSpecs(ungrouped: Boolean): List<HudControlSpec> {
    if (ungrouped) {
        return j2meSoftKeyMembers().mapIndexed { index, member ->
            j2meBlockKeySpec(
                id = member.childControlId,
                label = member.label,
                sizeFraction = J2ME_CELL_FRACTION,
                defaultX = 0.75f + (index * 2 - 1) * J2ME_STEP_X,
                defaultY = 0.835f - 1.5f * J2ME_STEP_Y,
                toggleKeyCode = member.keyCode,
            ) {
                LemuroidControlButton(
                    modifier = Modifier.fillMaxSize(),
                    id = Id.Key(member.keyCode),
                    label = if (index == 0) "L" else "R",
                )
            }
        } +
            J2ME_ARROW_ROWS.flatMapIndexed { row, keyCodes ->
                keyCodes.mapIndexed { column, keyCode ->
                    j2meBlockKeySpec(
                        id = HudControlIds.arrowKeyId(keyCode),
                        label = j2meArrowLabel(keyCode),
                        sizeFraction = J2ME_TILE_FRACTION,
                        defaultX = 0.75f + (column - 1f) * J2ME_STEP_X,
                        defaultY = 0.835f + (row - 0.5f) * J2ME_STEP_Y,
                        toggleKeyCode = keyCode.takeIf { ComposeTouchLayouts.diagonalKeys(it) == null },
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            J2meArrowButton(
                                keyCode = keyCode,
                                touchMargin = maxWidth * J2ME_TOUCH_MARGIN_FRACTION,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
    }
    return listOf(
        HudControlSpec(
            id = HudControlIds.J2ME_ARROWS,
            label = "Arrows + OK + Soft Keys",
            baseSizeDp = J2ME_BLOCK_SIZE_DP,
            defaultXFraction = 0.75f,
            defaultYFraction = 0.835f,
            heightAspect = J2ME_BLOCK_HEIGHT_ASPECT,
            maxWidthFraction = J2ME_BLOCK_WIDTH_FRACTION,
            maxPortraitHeightFraction = J2ME_BLOCK_HEIGHT_FRACTION,
            toggleMembers = phoneDirectionToggleMembers() + j2meSoftKeyMembers(),
        ) {
            J2meArrowsPanel(modifier = Modifier.fillMaxSize())
        },
    )
}

private fun j2meBlockKeySpec(
    id: String,
    label: String,
    sizeFraction: Float,
    defaultX: Float,
    defaultY: Float,
    toggleKeyCode: Int?,
    content: @Composable PadKitScope.() -> Unit,
) = HudControlSpec(
    id = id,
    label = label,
    baseSizeDp = J2ME_BLOCK_SIZE_DP * sizeFraction,
    defaultXFraction = defaultX,
    defaultYFraction = defaultY,
    maxWidthFraction = J2ME_BLOCK_WIDTH_FRACTION * sizeFraction,
    maxPortraitHeightFraction = J2ME_BLOCK_HEIGHT_FRACTION / J2ME_BLOCK_HEIGHT_ASPECT * sizeFraction,
    toggleKeyCode = toggleKeyCode,
    content = content,
)

private fun j2meArrowLabel(keyCode: Int): String =
    when (keyCode) {
        ComposeTouchLayouts.VIRTUAL_KEY_J2ME_UP_LEFT -> "Up Left"
        ComposeTouchLayouts.VIRTUAL_KEY_J2ME_UP_RIGHT -> "Up Right"
        ComposeTouchLayouts.VIRTUAL_KEY_J2ME_DOWN_LEFT -> "Down Left"
        ComposeTouchLayouts.VIRTUAL_KEY_J2ME_DOWN_RIGHT -> "Down Right"
        else -> phoneDirectionToggleMembers().first { it.keyCode == keyCode }.label
    }

private fun j2meSoftKeyMembers(): List<HudToggleableMember> =
    listOf(
        HudToggleableMember(
            childControlId = HudControlIds.BTN_SOFT_LEFT,
            keyCode = KeyEvent.KEYCODE_BUTTON_Y,
            label = "Left Soft Key",
        ),
        HudToggleableMember(
            childControlId = HudControlIds.BTN_SOFT_RIGHT,
            keyCode = KeyEvent.KEYCODE_BUTTON_A,
            label = "Right Soft Key",
        ),
    )

private fun phoneDirectionToggleMembers(): List<HudToggleableMember> =
    directionalItemsFor(ComposeTouchLayouts.MOTION_SOURCE_DPAD, isSecondary = false, labelPrefix = "").map { item ->
        HudToggleableMember(
            childControlId = item.controlId,
            keyCode = item.keyCode,
            label = item.label,
        )
    } +
        HudToggleableMember(
            childControlId = HudControlIds.BTN_OK,
            keyCode = KeyEvent.KEYCODE_BUTTON_B,
            label = "OK",
        )

private fun abxyItems(): List<FaceButtonItem> =
    listOf(
        FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "A", buttonText = "A"),
        FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
        FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "Y", buttonText = "Y"),
        FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "X", buttonText = "X"),
    )

private fun directionalItemsFor(
    motionSource: Int,
    isSecondary: Boolean,
    labelPrefix: String,
): List<DirectionalButtonItem> {
    val (upKey, downKey, leftKey, rightKey) =
        when (motionSource) {
            ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK ->
                listOf(
                    ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_UP,
                    ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_DOWN,
                    ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_LEFT,
                    ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_RIGHT,
                )
            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD,
            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK,
            ->
                listOf(
                    ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP,
                    ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN,
                    ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT,
                    ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT,
                )
            else ->
                listOf(
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT,
                )
        }

    val (upId, downId, leftId, rightId) =
        if (isSecondary) {
            listOf(
                HudControlIds.ALT_DPAD_UP,
                HudControlIds.ALT_DPAD_DOWN,
                HudControlIds.ALT_DPAD_LEFT,
                HudControlIds.ALT_DPAD_RIGHT,
            )
        } else {
            listOf(
                HudControlIds.DPAD_UP,
                HudControlIds.DPAD_DOWN,
                HudControlIds.DPAD_LEFT,
                HudControlIds.DPAD_RIGHT,
            )
        }

    return listOf(
        DirectionalButtonItem(
            controlId = upId,
            label = "${labelPrefix}Up",
            keyCode = upKey,
            unitOffsetX = 0f,
            unitOffsetY = -HUD_GROUP_RADIAL_UNIT_OFFSET,
            arrowVector = Icons.Default.KeyboardArrowUp,
            altIconRes = R.drawable.direction_alt_foreground_up,
            flatArmDirection = FlatCrossArmDirection.UP,
        ),
        DirectionalButtonItem(
            controlId = downId,
            label = "${labelPrefix}Down",
            keyCode = downKey,
            unitOffsetX = 0f,
            unitOffsetY = HUD_GROUP_RADIAL_UNIT_OFFSET,
            arrowVector = Icons.Default.KeyboardArrowDown,
            altIconRes = R.drawable.direction_alt_foreground_down,
            flatArmDirection = FlatCrossArmDirection.DOWN,
        ),
        DirectionalButtonItem(
            controlId = leftId,
            label = "${labelPrefix}Left",
            keyCode = leftKey,
            unitOffsetX = -HUD_GROUP_RADIAL_UNIT_OFFSET,
            unitOffsetY = 0f,
            arrowVector = Icons.Default.KeyboardArrowLeft,
            altIconRes = R.drawable.direction_alt_foreground_left,
            flatArmDirection = FlatCrossArmDirection.LEFT,
        ),
        DirectionalButtonItem(
            controlId = rightId,
            label = "${labelPrefix}Right",
            keyCode = rightKey,
            unitOffsetX = HUD_GROUP_RADIAL_UNIT_OFFSET,
            unitOffsetY = 0f,
            arrowVector = Icons.Default.KeyboardArrowRight,
            altIconRes = R.drawable.direction_alt_foreground_right,
            flatArmDirection = FlatCrossArmDirection.RIGHT,
        ),
    )
}

private fun threeDsSwappableSpec(
    spec: HudControlSpec,
    other: HudControlSpec,
    label: String,
    swapped: Boolean = false,
): HudControlSpec =
    spec.copy(
        label = label,
        toggleKeyCode = if (swapped) other.toggleKeyCode else spec.toggleKeyCode,
        toggleMembers = if (swapped) other.toggleMembers else spec.toggleMembers,
        supportsHoldToLock = if (swapped) other.supportsHoldToLock else spec.supportsHoldToLock,
        content = {
            if (LocalSwapThreeDsDpadJoystick.current) {
                other.content(this)
            } else {
                spec.content(this)
            }
        },
    )

private fun psxLeftSpecs(
    ungrouped: Boolean,
    leftJoystick: Boolean = false,
): List<HudControlSpec> {
    if (ungrouped) {
        return dpadSpecs(
            motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
            ungrouped = true,
        )
    }
    val items = directionalItemsFor(ComposeTouchLayouts.MOTION_SOURCE_DPAD, isSecondary = false, labelPrefix = "")
    return listOf(
        HudControlSpec(
            id = HudControlIds.LEFT_DPAD,
            label = "D-Pad / Joystick",
            baseSizeDp = 160f,
            defaultXFraction = 0.18f,
            defaultYFraction = 0.72f,
            supportsHoldToLock = leftJoystick,
            toggleMembers =
                if (leftJoystick) {
                    emptyList()
                } else {
                    items.map { item ->
                        HudToggleableMember(
                            childControlId = item.controlId,
                            keyCode = item.keyCode,
                            label = item.label,
                        )
                    }
                },
        ) {
            if (LocalPsxLeftJoystick.current) {
                LemuroidControlAnalog(
                    modifier = Modifier.fillMaxSize(),
                    id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK),
                )
            } else {
                LemuroidControlCross(
                    modifier = Modifier.fillMaxSize(),
                    id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
                    allowDiagonals = true,
                    foreground = {
                        com.swordfish.touchinput.radial.ui.LemuroidCrossForeground(
                            allowDiagonals = true,
                            directionState = it,
                        )
                    },
                )
            }
        },
    )
}

private fun dpadSpecs(
    motionSource: Int,
    groupId: String = HudControlIds.LEFT_DPAD,
    groupLabel: String = "D-Pad",
    childLabelPrefix: String = "",
    defaultX: Float = 0.18f,
    defaultY: Float = 0.72f,
    baseSizeDp: Float = 160f,
    childSizeDp: Float = SPLIT_STANDARD_BUTTON_DP,
    allowDiagonals: Boolean = true,
    isSecondary: Boolean = false,
    alternateStyle: Boolean = false,
    ungrouped: Boolean = false,
): List<HudControlSpec> {
    val directionalItems = directionalItemsFor(motionSource, isSecondary, childLabelPrefix)
    if (!ungrouped) {
        return listOf(
            HudControlSpec(
                id = groupId,
                label = groupLabel,
                baseSizeDp = baseSizeDp,
                defaultXFraction = defaultX,
                defaultYFraction = defaultY,
                toggleMembers =
                    directionalItems.map { item ->
                        HudToggleableMember(
                            childControlId = item.controlId,
                            keyCode = item.keyCode,
                            label = item.label,
                        )
                    },
            ) {
                LemuroidControlCross(
                    modifier = Modifier.fillMaxSize(),
                    id = Id.DiscreteDirection(motionSource),
                    allowDiagonals = allowDiagonals,
                    foreground = {
                        if (alternateStyle) {
                            LemuroidCrossForegroundAlternate(it)
                        } else {
                            com.swordfish.touchinput.radial.ui.LemuroidCrossForeground(
                                allowDiagonals = allowDiagonals,
                                directionState = it,
                            )
                        }
                    },
                )
            },
        )
    }

    val scaleRatio = baseSizeDp / 160f
    return directionalItems.map { item ->
        val normX = item.unitOffsetX / HUD_GROUP_RADIAL_UNIT_OFFSET
        val normY = item.unitOffsetY / HUD_GROUP_RADIAL_UNIT_OFFSET
        val isVerticalArm =
            item.flatArmDirection == FlatCrossArmDirection.UP ||
                item.flatArmDirection == FlatCrossArmDirection.DOWN
        HudControlSpec(
            id = item.controlId,
            label = item.label,
            baseSizeDp = childSizeDp,
            defaultXFraction = (defaultX + normX * DEFAULT_GROUP_OFFSET_X * scaleRatio).coerceIn(0.04f, 0.96f),
            defaultYFraction = (defaultY + normY * DEFAULT_GROUP_OFFSET_Y * scaleRatio).coerceIn(0.04f, 0.96f),
            flatAspect = if (isVerticalArm) 0.84f to 1.24f else 1.24f to 0.84f,
            toggleKeyCode = item.keyCode,
        ) {
            val theme = LocalLemuroidPadTheme.current
            if (theme.isFlat) {
                FlatCrossArmButton(
                    modifier = Modifier.fillMaxSize(),
                    id = Id.Key(item.keyCode),
                    direction = item.flatArmDirection,
                )
            } else {
                val useTriangleArrows = alternateStyle || theme.isOutlineOrGlass
                LemuroidControlButton(
                    modifier = Modifier.fillMaxSize(),
                    id = Id.Key(item.keyCode),
                    icon = if (useTriangleArrows) item.altIconRes else null,
                    imageVector = if (useTriangleArrows) null else item.arrowVector,
                )
            }
        }
    }
}

private fun faceSpecs(
    ungrouped: Boolean,
    label: String = "Face Buttons",
    rotation: Float = 0f,
    defaultX: Float = 0.82f,
    defaultY: Float = 0.72f,
    baseSizeDp: Float = 160f,
    includeComposite: Boolean = true,
    items: List<FaceButtonItem>,
): List<HudControlSpec> {
    if (!ungrouped || items.size <= 1) {
        val ids = items.map { Id.Key(it.keyCode) }.toPersistentList()
        val foregrounds =
            items.associate { item ->
                val fg: @Composable (State<Boolean>) -> Unit = {
                    LemuroidButtonForeground(
                        pressed = it,
                        label = item.buttonText,
                        icon = item.iconRes,
                    )
                }
                Id.Key(item.keyCode) to fg
            }.toPersistentMap()

        val toggleMembers =
            if (items.size > 1) {
                items.mapIndexed { index, item ->
                    HudToggleableMember(
                        childControlId = HudControlIds.faceButtonId(index),
                        keyCode = item.keyCode,
                        label = item.editorLabel,
                        iconRes = item.iconRes,
                    )
                }
            } else {
                emptyList()
            }

        return listOf(
            HudControlSpec(
                id = HudControlIds.RIGHT_FACE,
                label = label,
                baseSizeDp = baseSizeDp,
                defaultXFraction = defaultX,
                defaultYFraction = defaultY,
                toggleKeyCode = if (items.size == 1) items.first().keyCode else null,
                toggleMembers = toggleMembers,
            ) {
                LemuroidControlFaceButtons(
                    modifier = Modifier.fillMaxSize(),
                    rotationInDegrees = rotation,
                    ids = ids,
                    includeComposite = includeComposite,
                    idsForegrounds = foregrounds,
                )
            },
        )
    }

    val count = items.size.coerceAtLeast(1)
    return items.mapIndexed { index, item ->
        val angleRad = Math.toRadians((index * (360f / count) + rotation).toDouble())
        val dx = cos(angleRad).toFloat()
        val dy = sin(angleRad).toFloat()
        HudControlSpec(
            id = HudControlIds.faceButtonId(index),
            label = item.editorLabel,
            baseSizeDp = SPLIT_STANDARD_BUTTON_DP,
            defaultXFraction = (defaultX + dx * DEFAULT_GROUP_OFFSET_X).coerceIn(0.04f, 0.96f),
            defaultYFraction = (defaultY + dy * DEFAULT_GROUP_OFFSET_Y).coerceIn(0.04f, 0.96f),
            toggleKeyCode = item.keyCode,
        ) {
            LemuroidControlButton(
                modifier = Modifier.fillMaxSize(),
                id = Id.Key(item.keyCode),
                label = item.buttonText,
                icon = item.iconRes,
            )
        }
    }
}

private fun psxFaceSpecs(ungrouped: Boolean) =
    faceSpecs(
        ungrouped = ungrouped,
        label = "Face Buttons",
        items =
            listOf(
                FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "Circle", iconRes = R.drawable.psx_circle),
                FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "Cross", iconRes = R.drawable.psx_cross),
                FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "Square", iconRes = R.drawable.psx_square),
                FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "Triangle", iconRes = R.drawable.psx_triangle),
            ),
    )

private fun resolveCentral6Anchors(
    rotation: Float,
    keyCodes: List<Int>,
): List<Anchor<Id.Key>> {
    return if (keyCodes.size == 6) {
        buildSaturn6ButtonsAnchors(rotation, keyCodes)
    } else {
        buildCentral6ButtonsAnchors(rotation, keyCodes[0], keyCodes[1], keyCodes[2], keyCodes[3])
    }
}

private fun central6FaceSpecs(
    label: String,
    rotation: Float,
    ungrouped: Boolean,
    defaultX: Float = 0.82f,
    defaultY: Float = 0.72f,
    items: List<FaceButtonItem>,
): List<HudControlSpec> {
    if (!ungrouped) {
        val foregrounds =
            items.associate { item ->
                val fg: @Composable (State<Boolean>) -> Unit = {
                    LemuroidCentralButton(pressedState = it, label = item.buttonText)
                }
                Id.Key(item.keyCode) to fg
            }.toPersistentMap()

        return listOf(
            HudControlSpec(
                id = HudControlIds.RIGHT_FACE,
                label = label,
                baseSizeDp = 160f,
                defaultXFraction = defaultX,
                defaultYFraction = defaultY,
                toggleMembers =
                    items.mapIndexed { index, item ->
                        HudToggleableMember(
                            childControlId = HudControlIds.faceButtonId(index),
                            keyCode = item.keyCode,
                            label = item.editorLabel,
                            iconRes = item.iconRes,
                        )
                    },
            ) {
                val anchors =
                    remember(rotation, items) {
                        resolveCentral6Anchors(rotation, items.map { it.keyCode }).toPersistentList()
                    }
                LemuroidControlFaceButtons(
                    modifier = Modifier.fillMaxSize(),
                    primaryAnchors = anchors,
                    background = { },
                    applyPadding = false,
                    idsForegrounds = foregrounds,
                )
            },
        )
    }

    val anchors = resolveCentral6Anchors(rotation, items.map { it.keyCode })
    val scaleX = if (items.size == 6) 0.145f else 0.085f
    val scaleY = if (items.size == 6) 0.110f else 0.115f
    return items.mapIndexed { index, item ->
        val pos = anchors[index].position
        HudControlSpec(
            id = HudControlIds.faceButtonId(index),
            label = item.editorLabel,
            baseSizeDp = SPLIT_CENTRAL6_BUTTON_DP,
            defaultXFraction = (defaultX + pos.x * scaleX).coerceIn(0.04f, 0.96f),
            defaultYFraction = (defaultY + pos.y * scaleY).coerceIn(0.04f, 0.96f),
            toggleKeyCode = item.keyCode,
        ) {
            LemuroidControlButton(
                modifier = Modifier.fillMaxSize(),
                id = Id.Key(item.keyCode),
                label = item.buttonText,
            )
        }
    }
}

private fun stickDpadSpecs(ungrouped: Boolean): List<HudControlSpec> =
    listOf(
        leftAnalogSpec(
            label = "Stick",
            baseSizeDp = 150f,
            defaultXFraction = 0.1989f,
            defaultYFraction = 0.6985f,
            analogPressId = null,
        ),
    ) +
        dpadSpecs(
            motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
            defaultX = 0.1989f,
            defaultY = 0.884f,
            baseSizeDp = 150f,
            ungrouped = ungrouped,
        )

private fun gameCubeFaceSpecs(
    rotation: Float,
    ungrouped: Boolean,
    defaultX: Float,
    defaultY: Float,
    baseSizeDp: Float,
): List<HudControlSpec> {
    val items =
        listOf(
            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, "A", buttonText = "A"),
            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, "B", buttonText = "B"),
            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_X, "X", buttonText = "X"),
            FaceButtonItem(KeyEvent.KEYCODE_BUTTON_Y, "Y", buttonText = "Y"),
        )
    val anchors = buildGameCubeFaceAnchors(rotation)
    if (!ungrouped) {
        val foregrounds =
            items.associate { item ->
                val fg: @Composable (State<Boolean>) -> Unit = {
                    LemuroidCentralButton(pressedState = it, label = item.buttonText)
                }
                Id.Key(item.keyCode) to fg
            }.toPersistentMap()

        return listOf(
            HudControlSpec(
                id = HudControlIds.RIGHT_FACE,
                label = "A / B / X / Y",
                baseSizeDp = baseSizeDp,
                defaultXFraction = defaultX,
                defaultYFraction = defaultY,
                toggleMembers =
                    items.mapIndexed { index, item ->
                        HudToggleableMember(
                            childControlId = HudControlIds.faceButtonId(index),
                            keyCode = item.keyCode,
                            label = item.editorLabel,
                            iconRes = item.iconRes,
                        )
                    },
            ) {
                LemuroidControlFaceButtons(
                    modifier = Modifier.fillMaxSize(),
                    primaryAnchors = anchors,
                    background = { },
                    applyPadding = false,
                    idsForegrounds = foregrounds,
                )
            },
        )
    }

    return items.mapIndexed { index, item ->
        val anchor = anchors[index]
        HudControlSpec(
            id = HudControlIds.faceButtonId(index),
            label = item.editorLabel,
            baseSizeDp = baseSizeDp * anchor.size * 0.85f,
            defaultXFraction = (defaultX + anchor.position.x * 0.122f).coerceIn(0.04f, 0.96f),
            defaultYFraction = (defaultY + anchor.position.y * 0.055f).coerceIn(0.04f, 0.96f),
            toggleKeyCode = item.keyCode,
        ) {
            LemuroidControlButton(
                modifier = Modifier.fillMaxSize(),
                id = Id.Key(item.keyCode),
                label = item.buttonText,
            )
        }
    }
}

private fun wiiRemoteSpecs(
    settings: TouchControllerSettingsManager.Settings,
    primaryLabels: Pair<String, String>,
    secondarySpecs: List<HudControlSpec>,
): List<HudControlSpec> =
    dpadSpecs(
        motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD,
        defaultX = 0.2036f,
        defaultY = 0.8305f,
        baseSizeDp = 160f,
        ungrouped = settings.ungroupDpad,
    ) +
        faceSpecs(
            ungrouped = settings.ungroupFaceButtons,
            rotation = -30f,
            defaultX = 0.7964f,
            defaultY = 0.8305f,
            baseSizeDp = 160f,
            items =
                listOf(
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_A, primaryLabels.first, buttonText = primaryLabels.first),
                    FaceButtonItem(KeyEvent.KEYCODE_BUTTON_B, primaryLabels.second, buttonText = primaryLabels.second),
                ),
        ) +
        secondarySpecs +
        listOf(
            textButtonSpec(HudControlIds.BTN_SELECT, "Minus", KeyEvent.KEYCODE_BUTTON_SELECT, "−", 0.0926f, 0.603f),
            wiiHomeSpec(defaultX = 0.2963f, defaultY = 0.603f),
            textButtonSpec(HudControlIds.BTN_START, "Plus", KeyEvent.KEYCODE_BUTTON_START, "+", 0.50f, 0.603f),
            menuButtonSpec(defaultX = 0.9074f, defaultY = 0.603f),
            fastForwardButtonSpec(defaultX = 0.0926f, defaultY = 0.689f),
            wiiShakeSpec(defaultX = 0.50f, defaultY = 0.8305f),
        )

private fun wiiHomeSpec(
    defaultX: Float,
    defaultY: Float,
) = textButtonSpec(HudControlIds.BTN_HOME, "Home", KeyEvent.KEYCODE_BUTTON_THUMBR, "HOME", defaultX, defaultY)

private fun wiiShakeSpec(
    defaultX: Float,
    defaultY: Float,
) = textButtonSpec(HudControlIds.BTN_SHAKE, "Shake", KeyEvent.KEYCODE_BUTTON_R2, "SHAKE", defaultX, defaultY)

private fun n64CPadSpecs(
    ungrouped: Boolean,
    defaultX: Float = 0.72f,
    defaultY: Float = 0.82f,
    baseSizeDp: Float = 112f,
) = dpadSpecs(
    motionSource = ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK,
    groupId = HudControlIds.RIGHT_C_PAD,
    groupLabel = "C-Buttons",
    childLabelPrefix = "C-",
    defaultX = defaultX,
    defaultY = defaultY,
    baseSizeDp = baseSizeDp,
    childSizeDp = SPLIT_CPAD_BUTTON_DP,
    allowDiagonals = false,
    isSecondary = true,
    alternateStyle = true,
    ungrouped = ungrouped,
)

internal fun getGroupChildUnitOffsets(
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
    rotation: Float,
): List<Pair<String, Pair<Float, Float>>> {
    return when (kind) {
        HudControlGroupKind.DPAD ->
            listOf(
                HudControlIds.DPAD_UP to (0f to -HUD_GROUP_RADIAL_UNIT_OFFSET),
                HudControlIds.DPAD_DOWN to (0f to HUD_GROUP_RADIAL_UNIT_OFFSET),
                HudControlIds.DPAD_LEFT to (-HUD_GROUP_RADIAL_UNIT_OFFSET to 0f),
                HudControlIds.DPAD_RIGHT to (HUD_GROUP_RADIAL_UNIT_OFFSET to 0f),
            )

        HudControlGroupKind.SECONDARY_DPAD ->
            listOf(
                HudControlIds.ALT_DPAD_UP to (0f to -HUD_GROUP_RADIAL_UNIT_OFFSET),
                HudControlIds.ALT_DPAD_DOWN to (0f to HUD_GROUP_RADIAL_UNIT_OFFSET),
                HudControlIds.ALT_DPAD_LEFT to (-HUD_GROUP_RADIAL_UNIT_OFFSET to 0f),
                HudControlIds.ALT_DPAD_RIGHT to (HUD_GROUP_RADIAL_UNIT_OFFSET to 0f),
            )

        HudControlGroupKind.KEYPAD -> emptyList()

        HudControlGroupKind.FACE_BUTTONS -> {
            if (
                controllerId == TouchControllerID.SATURN ||
                controllerId == TouchControllerID.SATURN_3D
            ) {
                val anchors = buildSaturn6ButtonsAnchors(rotation, listOf(0, 1, 2, 3, 4, 5))
                anchors.mapIndexed { index, anchor ->
                    HudControlIds.faceButtonId(index) to (anchor.position.x to anchor.position.y)
                }
            } else if (controllerId == TouchControllerID.GAMECUBE) {
                buildGameCubeFaceAnchors(rotation).mapIndexed { index, anchor ->
                    val offset = anchor.position * FACE_ANCHOR_UNIT_FRACTION
                    HudControlIds.faceButtonId(index) to (offset.x to offset.y)
                }
            } else if (
                controllerId == TouchControllerID.GENESIS_6 ||
                controllerId == TouchControllerID.ARCADE_6
            ) {
                val anchors = buildCentral6ButtonsAnchors(rotation, 0, 1, 2, 3)
                anchors.mapIndexed { index, anchor ->
                    HudControlIds.faceButtonId(index) to (anchor.position.x to anchor.position.y)
                }
            } else {
                val (count, faceRotation) =
                    when (controllerId) {
                        TouchControllerID.GB,
                        TouchControllerID.NES,
                        TouchControllerID.GG,
                        TouchControllerID.NGP,
                        TouchControllerID.SMS,
                        TouchControllerID.ATARI7800,
                        TouchControllerID.PCE,
                        TouchControllerID.WS_LANDSCAPE,
                        TouchControllerID.GBA,
                        TouchControllerID.POKEMINI,
                        TouchControllerID.COLECOVISION,
                        TouchControllerID.ATARI5200,
                        TouchControllerID.ATARI5200_ANALOG,
                        TouchControllerID.WII_NUNCHUK,
                        TouchControllerID.WII_SIDEWAYS,
                        TouchControllerID.WII_UPRIGHT,
                        -> 2 to -30f
                        TouchControllerID.LYNX -> 2 to -15f
                        TouchControllerID.GENESIS_3 -> 3 to -30f
                        TouchControllerID.THREE_DO,
                        TouchControllerID.ATARI_JAGUAR,
                        -> 3 to -30f
                        TouchControllerID.N64 -> 3 to n64FaceRotationDegrees(rotation)
                        TouchControllerID.ATARI2600 -> 1 to 0f
                        TouchControllerID.VB -> 0 to 0f
                        else -> 4 to 0f
                    }
                (0 until count).map { index ->
                    val angleRad = Math.toRadians((index * (360f / count) + faceRotation).toDouble())
                    val ux = cos(angleRad).toFloat() * HUD_GROUP_RADIAL_UNIT_OFFSET
                    val uy = sin(angleRad).toFloat() * HUD_GROUP_RADIAL_UNIT_OFFSET
                    HudControlIds.faceButtonId(index) to (ux to uy)
                }
            }
        }
    }
}

private fun leftAnalogSpec(
    label: String = "Left Analog",
    baseSizeDp: Float = 112f,
    defaultXFraction: Float = 0.28f,
    defaultYFraction: Float = 0.82f,
    analogPressId: Id.Key? = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBL),
) = HudControlSpec(
    id = HudControlIds.LEFT_ANALOG,
    label = label,
    baseSizeDp = baseSizeDp,
    defaultXFraction = defaultXFraction,
    defaultYFraction = defaultYFraction,
    supportsHoldToLock = true,
) {
    LemuroidControlAnalog(
        modifier = Modifier.fillMaxSize(),
        id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK),
        analogPressId = analogPressId,
    )
}

private fun rightAnalogSpec(
    label: String = "Right Analog",
    baseSizeDp: Float = 112f,
    defaultXFraction: Float = 0.72f,
    defaultYFraction: Float = 0.82f,
    analogPressId: Id.Key? = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBR),
) = HudControlSpec(
    id = HudControlIds.RIGHT_ANALOG,
    label = label,
    baseSizeDp = baseSizeDp,
    defaultXFraction = defaultXFraction,
    defaultYFraction = defaultYFraction,
    supportsHoldToLock = true,
) {
    LemuroidControlAnalog(
        modifier = Modifier.fillMaxSize(),
        id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK),
        analogPressId = analogPressId,
    )
}

private fun textButtonSpec(
    id: String,
    label: String,
    keyCode: Int,
    buttonText: String?,
    defaultX: Float,
    defaultY: Float,
    flatShoulderWidthAspect: Float? = null,
) = HudControlSpec(
    id = id,
    label = label,
    baseSizeDp = 56f,
    defaultXFraction = defaultX,
    defaultYFraction = defaultY,
    flatAspect = flatShoulderWidthAspect?.let { it to 0.78f },
    toggleKeyCode = keyCode,
) {
    val isFlat = LocalLemuroidPadTheme.current.isFlat
    val isBeanShoulder =
        com.swordfish.touchinput.radial.LocalBeanShoulderButtons.current &&
            (id == HudControlIds.BTN_L || id == HudControlIds.BTN_R) &&
            (buttonText == "L" || buttonText == "R")
    val isFlatShoulder = isFlat && !isBeanShoulder && flatShoulderWidthAspect != null
    LemuroidControlButton(
        modifier = Modifier.fillMaxSize(),
        id = Id.Key(keyCode),
        label = buttonText,
        shape =
            when {
                isBeanShoulder -> com.swordfish.touchinput.radial.ui.GlassSurfaceShape.BEAN
                isFlatShoulder -> com.swordfish.touchinput.radial.ui.GlassSurfaceShape.RECTANGLE
                else -> com.swordfish.touchinput.radial.ui.GlassSurfaceShape.PILL
            },
        tiltDegrees =
            if (isBeanShoulder) {
                if (id == HudControlIds.BTN_L) -10f else 10f
            } else {
                0f
            },
    )
}

private fun iconButtonSpec(
    id: String,
    label: String,
    keyCode: Int,
    iconRes: Int,
    defaultX: Float,
    defaultY: Float,
    canHide: Boolean = true,
) = HudControlSpec(
    id = id,
    label = label,
    baseSizeDp = 56f,
    defaultXFraction = defaultX,
    defaultYFraction = defaultY,
    canHide = canHide,
    toggleKeyCode = keyCode.takeIf { id != HudControlIds.BTN_MENU && id != HudControlIds.BTN_KEYBOARD },
) {
    LemuroidControlButton(
        modifier = Modifier.fillMaxSize(),
        id = Id.Key(keyCode),
        icon = iconRes,
    )
}

private fun lButtonSpec(
    defaultX: Float = 0.12f,
    defaultY: Float = 0.54f,
) = textButtonSpec(HudControlIds.BTN_L, "L", KeyEvent.KEYCODE_BUTTON_L1, "L", defaultX, defaultY, flatShoulderWidthAspect = 1.48f)

private fun rButtonSpec(
    defaultX: Float = 0.88f,
    defaultY: Float = 0.54f,
) = textButtonSpec(HudControlIds.BTN_R, "R", KeyEvent.KEYCODE_BUTTON_R1, "R", defaultX, defaultY, flatShoulderWidthAspect = 1.48f)

private fun l1ButtonSpec() = textButtonSpec(HudControlIds.BTN_L1, "L1", KeyEvent.KEYCODE_BUTTON_L1, "L1", 0.20f, 0.52f, flatShoulderWidthAspect = 1.22f)

private fun l2ButtonSpec() = textButtonSpec(HudControlIds.BTN_L2, "L2", KeyEvent.KEYCODE_BUTTON_L2, "L2", 0.11f, 0.54f, flatShoulderWidthAspect = 1.22f)

private fun r1ButtonSpec() = textButtonSpec(HudControlIds.BTN_R1, "R1", KeyEvent.KEYCODE_BUTTON_R1, "R1", 0.80f, 0.52f, flatShoulderWidthAspect = 1.22f)

private fun r2ButtonSpec() = textButtonSpec(HudControlIds.BTN_R2, "R2", KeyEvent.KEYCODE_BUTTON_R2, "R2", 0.89f, 0.54f, flatShoulderWidthAspect = 1.22f)

private fun selectButtonSpec() = iconButtonSpec(HudControlIds.BTN_SELECT, "Select", KeyEvent.KEYCODE_BUTTON_SELECT, R.drawable.button_select, 0.34f, 0.86f)

private fun coinButtonSpec() = iconButtonSpec(HudControlIds.BTN_SELECT, "Coin", KeyEvent.KEYCODE_BUTTON_SELECT, R.drawable.button_coin, 0.14f, 0.54f)

private fun startButtonSpec(
    defaultX: Float = 0.66f,
    defaultY: Float = 0.86f,
) = iconButtonSpec(
    id = HudControlIds.BTN_START,
    label = "Start",
    keyCode = KeyEvent.KEYCODE_BUTTON_START,
    iconRes = R.drawable.button_start,
    defaultX = defaultX,
    defaultY = defaultY,
)

private fun menuButtonSpec(
    defaultX: Float = 0.88f,
    defaultY: Float = 0.86f,
) = iconButtonSpec(
    id = HudControlIds.BTN_MENU,
    label = "Menu",
    keyCode = KeyEvent.KEYCODE_BUTTON_MODE,
    iconRes = R.drawable.button_menu,
    defaultX = defaultX,
    defaultY = defaultY,
    canHide = false,
)

private fun fastForwardButtonSpec(
    defaultX: Float = 0.12f,
    defaultY: Float = 0.86f,
) = HudControlSpec(
    id = HudControlIds.BTN_FAST_FORWARD,
    label = "Fast Forward",
    baseSizeDp = 56f,
    defaultXFraction = defaultX,
    defaultYFraction = defaultY,
) {
    LemuroidControlButton(
        modifier = Modifier.fillMaxSize(),
        id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
        icon = R.drawable.button_fast_forward,
        active = LocalFastForwardEnabled.current,
    )
}

private fun rewindButtonSpec(
    defaultX: Float = 0.50f,
    defaultY: Float = 0.86f,
) = HudControlSpec(
    id = HudControlIds.BTN_REWIND,
    label = "Rewind",
    baseSizeDp = 56f,
    defaultXFraction = defaultX,
    defaultYFraction = defaultY,
) {
    LemuroidControlButton(
        modifier = Modifier.fillMaxSize(),
        id = Id.Key(KeyEvent.KEYCODE_MEDIA_REWIND),
        icon = R.drawable.button_rewind,
        active = LocalRewindActive.current,
    )
}

private fun screenshotButtonSpec(
    defaultX: Float = 0.74f,
    defaultY: Float = 0.86f,
) = HudControlSpec(
    id = HudControlIds.BTN_SCREENSHOT,
    label = "Screenshot",
    baseSizeDp = 56f,
    defaultXFraction = defaultX,
    defaultYFraction = defaultY,
) {
    LemuroidControlButton(
        modifier = Modifier.fillMaxSize(),
        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
        icon = R.drawable.button_screenshot,
    )
}

private fun quickStateSpecs(settings: TouchControllerSettingsManager.Settings): List<HudControlSpec> =
    listOf(
        quickStateButtonSpec(
            id = HudControlIds.BTN_QUICK_SAVE,
            label = "Quick Save",
            keyCode = ComposeTouchLayouts.VIRTUAL_KEY_QUICK_SAVE,
            iconRes = R.drawable.button_quick_save,
            defaultX = 0.38f,
        ),
        quickStateButtonSpec(
            id = HudControlIds.BTN_QUICK_LOAD,
            label = "Quick Load",
            keyCode = ComposeTouchLayouts.VIRTUAL_KEY_QUICK_LOAD,
            iconRes = R.drawable.button_quick_load,
            defaultX = 0.62f,
        ),
    ).filter { it.id in settings.controlOverrides }

private fun quickStateButtonSpec(
    id: String,
    label: String,
    keyCode: Int,
    iconRes: Int,
    defaultX: Float,
    defaultY: Float = 0.56f,
) = HudControlSpec(
    id = id,
    label = label,
    baseSizeDp = 56f,
    defaultXFraction = defaultX,
    defaultYFraction = defaultY,
) {
    LemuroidControlButton(
        modifier = Modifier.fillMaxSize(),
        id = Id.Key(keyCode),
        icon = iconRes,
    )
}

private fun fpsCounterSpec(
    defaultX: Float = 0.10f,
    defaultY: Float = 0.05f,
) = HudControlSpec(
    id = HudControlIds.FPS_COUNTER,
    label = "FPS",
    baseSizeDp = 58f,
    defaultXFraction = defaultX,
    defaultYFraction = defaultY,
    canHide = false,
    widthAspect = 1.0f,
    heightAspect = 0.40f,
) {
    val theme = LocalLemuroidPadTheme.current
    FpsCounterHudBadge(
        fps = LocalCurrentFps.current,
        opacity = theme.opacity,
        style = theme.style,
        modifier = Modifier.fillMaxSize(),
    )
}
