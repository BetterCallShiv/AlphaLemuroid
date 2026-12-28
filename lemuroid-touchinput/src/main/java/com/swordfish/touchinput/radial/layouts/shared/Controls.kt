package com.swordfish.touchinput.radial.layouts.shared

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.LocalRewindActive
import com.swordfish.touchinput.radial.LocalRewindEnabled
import com.swordfish.touchinput.radial.controls.LemuroidControlAnalog
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.layouts.RADIAL_SECONDARY_SCALE
import com.swordfish.touchinput.radial.layouts.RadialDialSpec
import com.swordfish.touchinput.radial.layouts.computeRadialPrimarySize
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import gg.padkit.layouts.radial.secondarydials.LayoutRadialSecondaryDialsScope

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonSelect(position: Int = 0) {
    LemuroidControlButton(
        modifier = Modifier.radialPosition(120f - 30f * position).trackHudBounds(HudControlIds.BTN_SELECT),
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
        icon = R.drawable.button_select,
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonL1() {
    com.swordfish.touchinput.radial.controls.LemuroidSecondaryShoulderButton(
        normalAngleDegrees = 90f,
        beanAngleDegrees = 90f,
        flatAngleDegrees = 90f,
        flatWidthScale = 1.12f,
        flatHeightScale = 0.76f,
        flatOnly = true,
        controlId = HudControlIds.BTN_L1,
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
        label = "L1",
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonL2() {
    com.swordfish.touchinput.radial.controls.LemuroidSecondaryShoulderButton(
        normalAngleDegrees = 120f,
        beanAngleDegrees = 120f,
        flatAngleDegrees = 126f,
        flatWidthScale = 1.12f,
        flatHeightScale = 0.76f,
        flatOnly = true,
        controlId = HudControlIds.BTN_L2,
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_L2),
        label = "L2",
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonR1() {
    com.swordfish.touchinput.radial.controls.LemuroidSecondaryShoulderButton(
        normalAngleDegrees = 90f,
        beanAngleDegrees = 90f,
        flatAngleDegrees = 90f,
        flatWidthScale = 1.12f,
        flatHeightScale = 0.76f,
        flatOnly = true,
        controlId = HudControlIds.BTN_R1,
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
        label = "R1",
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonR2() {
    com.swordfish.touchinput.radial.controls.LemuroidSecondaryShoulderButton(
        normalAngleDegrees = 60f,
        beanAngleDegrees = 60f,
        flatAngleDegrees = 54f,
        flatWidthScale = 1.12f,
        flatHeightScale = 0.76f,
        flatOnly = true,
        controlId = HudControlIds.BTN_R2,
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_R2),
        label = "R2",
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonL() {
    com.swordfish.touchinput.radial.controls.LemuroidSecondaryShoulderButton(
        normalAngleDegrees = 120f,
        beanAngleDegrees = 128f,
        flatAngleDegrees = 126f,
        flatWidthScale = 1.12f,
        flatHeightScale = 0.70f,
        flatInwardShiftFraction = 0f,
        controlId = HudControlIds.BTN_L,
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
        label = "L",
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonR() {
    com.swordfish.touchinput.radial.controls.LemuroidSecondaryShoulderButton(
        normalAngleDegrees = 60f,
        beanAngleDegrees = 52f,
        flatAngleDegrees = 54f,
        flatWidthScale = 1.12f,
        flatHeightScale = 0.70f,
        flatInwardShiftFraction = 0f,
        controlId = HudControlIds.BTN_R,
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
        label = "R",
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonStart(position: Int = 0) {
    LemuroidControlButton(
        modifier = Modifier.radialPosition(60f + 30f * position).trackHudBounds(HudControlIds.BTN_START),
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
        icon = R.drawable.button_start,
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonMenu(settings: TouchControllerSettingsManager.Settings) {
    LemuroidControlButton(
        modifier = Modifier.radialPosition(-60f + 2f * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION).trackHudBounds(HudControlIds.BTN_MENU),
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
        icon = R.drawable.button_menu,
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonFastForward(settings: TouchControllerSettingsManager.Settings) {
    val isFfEnabled = LocalFastForwardEnabled.current
    LemuroidControlButton(
        modifier = Modifier.radialPosition(-120f - 2f * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION).trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
        id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
        icon = R.drawable.button_fast_forward,
        active = isFfEnabled,
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonFastForwardRight(settings: TouchControllerSettingsManager.Settings) {
    val isFfEnabled = LocalFastForwardEnabled.current
    LemuroidControlButton(
        modifier = Modifier.radialPosition(-120f + 2f * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION).trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
        id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
        icon = R.drawable.button_fast_forward,
        active = isFfEnabled,
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonMenuPlaceholder(settings: TouchControllerSettingsManager.Settings) {
    SecondaryButtonFastForward(settings)
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonPortraitRewind(settings: TouchControllerSettingsManager.Settings) {
    if (!rememberIsPortraitScreen() || !LocalRewindEnabled.current) return
    LemuroidControlButton(
        modifier =
            Modifier
                .radialPosition(-60f - 2f * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION)
                .trackHudBounds(HudControlIds.BTN_REWIND),
        id = Id.Key(KeyEvent.KEYCODE_MEDIA_REWIND),
        icon = R.drawable.button_rewind,
        active = LocalRewindActive.current,
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryAnalogLeft() {
    LemuroidControlAnalog(
        modifier =
            Modifier
                .radialPosition(-80f)
                .radialScale(2.0f)
                .trackHudBounds(HudControlIds.LEFT_ANALOG),
        id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK),
        analogPressId = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBL),
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryAnalogRight() {
    LemuroidControlAnalog(
        modifier =
            Modifier
                .radialPosition(+80f - 180f)
                .radialScale(2.0f)
                .trackHudBounds(HudControlIds.RIGHT_ANALOG),
        id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK),
        analogPressId = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBR),
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonCoin() {
    LemuroidControlButton(
        modifier = Modifier.radialPosition(120f).trackHudBounds(HudControlIds.BTN_SELECT),
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
        icon = R.drawable.button_coin,
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun SecondaryButtonScreenshot(
    angleDegrees: Float = -120f,
    rotationMultiplier: Float = 0f,
    settings: TouchControllerSettingsManager.Settings? = null,
) {
    if (LocalHideScreenshotButton.current) return
    val rotationOffset =
        if (settings != null && rotationMultiplier != 0f) {
            rotationMultiplier * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION
        } else {
            0f
        }
    LemuroidControlButton(
        modifier =
            Modifier
                .radialPosition(angleDegrees + rotationOffset)
                .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
        icon = R.drawable.button_screenshot,
    )
}

@Composable
fun PadKitScope.RadialCenterScreenshotButton(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    portraitCenterFractionOfPrimary: Float = 0.736f,
    dials: List<RadialDialSpec> = emptyList(),
) {
    if (LocalHideScreenshotButton.current) return
    val theme = LocalLemuroidPadTheme.current

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        val isPortrait = maxWidth <= maxHeight
        val sidePadMaxWidth = if (isPortrait) maxWidth / 2f else maxWidth
        val radialAvailableWidth =
            (sidePadMaxWidth - TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX - theme.padding * 2)
                .coerceAtLeast(0.dp)
        val radialAvailableHeight =
            (maxHeight - TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY - theme.padding * 2)
                .coerceAtLeast(0.dp)
        val effectiveDials =
            if (dials.isNotEmpty()) {
                dials
            } else {
                listOf(
                    RadialDialSpec(60f),
                    RadialDialSpec(-60f + 2f * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION),
                )
            }
        val clampedPrimarySize =
            computeRadialPrimarySize(
                settings = settings,
                availableWidth = radialAvailableWidth,
                availableHeight = radialAvailableHeight,
                baseRotationDegrees = -settings.rotation * TouchControllerSettingsManager.MAX_ROTATION,
                dials = effectiveDials,
            )
        val buttonSize = clampedPrimarySize * RADIAL_SECONDARY_SCALE
        val extraBottom =
            if (isPortrait) {
                theme.padding + clampedPrimarySize * (portraitCenterFractionOfPrimary - RADIAL_SECONDARY_SCALE / 2f)
            } else {
                12.dp
            }

        Box(
            modifier =
                Modifier
                    .absolutePadding(
                        bottom = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY + extraBottom,
                    )
                    .size(buttonSize),
            contentAlignment = Alignment.Center,
        ) {
            LemuroidControlButton(
                modifier = Modifier.fillMaxSize().trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                icon = R.drawable.button_screenshot,
            )
        }
    }
}

object ComposeTouchLayouts {
    const val MOTION_SOURCE_DPAD = 0
    const val MOTION_SOURCE_LEFT_STICK = 1
    const val MOTION_SOURCE_RIGHT_STICK = 2
    const val MOTION_SOURCE_DPAD_AND_LEFT_STICK = 3
    const val MOTION_SOURCE_RIGHT_DPAD = 4

    const val VIRTUAL_KEY_ARCADE_DPAD_UP = -1001
    const val VIRTUAL_KEY_ARCADE_DPAD_DOWN = -1002
    const val VIRTUAL_KEY_ARCADE_DPAD_LEFT = -1003
    const val VIRTUAL_KEY_ARCADE_DPAD_RIGHT = -1004

    const val VIRTUAL_KEY_RIGHT_DPAD_UP = -1011
    const val VIRTUAL_KEY_RIGHT_DPAD_DOWN = -1012
    const val VIRTUAL_KEY_RIGHT_DPAD_LEFT = -1013
    const val VIRTUAL_KEY_RIGHT_DPAD_RIGHT = -1014

    const val VIRTUAL_KEY_SCREENSHOT = -1020

    const val VIRTUAL_KEY_COLECO_9 = -1021
    const val VIRTUAL_KEY_COLECO_0 = -1022
    const val VIRTUAL_KEY_COLECO_KEYPAD_TOGGLE = -1023

    const val VIRTUAL_KEY_ATARI5200_2 = -1024
    const val VIRTUAL_KEY_ATARI5200_4 = -1025
    const val VIRTUAL_KEY_ATARI5200_6 = -1026
    const val VIRTUAL_KEY_ATARI5200_8 = -1027
    const val VIRTUAL_KEY_ATARI5200_9 = -1028
    const val VIRTUAL_KEY_ATARI5200_KEYPAD_TOGGLE = -1029

    const val VIRTUAL_KEY_JAGUAR_7 = -1030
    const val VIRTUAL_KEY_JAGUAR_8 = -1031
    const val VIRTUAL_KEY_JAGUAR_9 = -1032
    const val VIRTUAL_KEY_JAGUAR_STAR = -1033
    const val VIRTUAL_KEY_JAGUAR_HASH = -1034
    const val VIRTUAL_KEY_JAGUAR_KEYPAD_TOGGLE = -1035

    const val VIRTUAL_KEY_J2ME_KEYPAD_TOGGLE = -1036

    const val VIRTUAL_KEY_J2ME_UP_LEFT = -1037
    const val VIRTUAL_KEY_J2ME_UP_RIGHT = -1038
    const val VIRTUAL_KEY_J2ME_DOWN_LEFT = -1039
    const val VIRTUAL_KEY_J2ME_DOWN_RIGHT = -1040

    const val VIRTUAL_KEY_QUICK_SAVE = -1041
    const val VIRTUAL_KEY_QUICK_LOAD = -1042

    const val VIRTUAL_KEY_COMBO_BASE = -1100
    const val MAX_COMBO_BUTTONS = 8

    fun diagonalKeys(keyCode: Int): List<Int>? =
        when (keyCode) {
            VIRTUAL_KEY_J2ME_UP_LEFT -> listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT)
            VIRTUAL_KEY_J2ME_UP_RIGHT -> listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_RIGHT)
            VIRTUAL_KEY_J2ME_DOWN_LEFT -> listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT)
            VIRTUAL_KEY_J2ME_DOWN_RIGHT -> listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)
            else -> null
        }

    fun comboVirtualKey(slotIndex: Int): Int = VIRTUAL_KEY_COMBO_BASE - slotIndex

    fun comboSlotIndexFromVirtualKey(keyCode: Int): Int? {
        val index = VIRTUAL_KEY_COMBO_BASE - keyCode
        return index.takeIf { it in 0 until MAX_COMBO_BUTTONS }
    }
}
