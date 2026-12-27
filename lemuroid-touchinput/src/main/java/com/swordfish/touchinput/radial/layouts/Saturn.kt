package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.controls.LemuroidControlAnalog
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.controls.LemuroidSecondaryShoulderButton
import com.swordfish.touchinput.radial.controls.LemuroidShoulderButton
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.SecondaryAnalogLeft
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonFastForward
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonMenu
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonScreenshot
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonStart
import com.swordfish.touchinput.radial.layouts.shared.coerceInSafe
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.layouts.shared.rememberTopRowPortraitDimensions
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidCentralButton
import com.swordfish.touchinput.radial.utils.buildSaturn6ButtonsAnchors
import gg.padkit.PadKitScope
import gg.padkit.anchors.Anchor
import gg.padkit.ids.Id
import gg.padkit.layouts.radial.secondarydials.LayoutRadialSecondaryDialsScope
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentMapOf

@Composable
private fun PadKitScope.SaturnPortraitLeft(
    modifier: Modifier,
    settings: TouchControllerSettingsManager.Settings,
    is3D: Boolean,
) {
    val isFfEnabled = LocalFastForwardEnabled.current
    BoxWithConstraints(modifier = modifier) {
        val halfW = maxWidth
        val dims =
            rememberTopRowPortraitDimensions(
                settings = settings,
                halfWidthDp = halfW,
                row1Count = 6,
                row2Count = 0,
                hasLeftStick = is3D,
            )
        val maxBtnX = (halfW - dims.buttonSize).coerceAtLeast(0.dp)
        val lX = (halfW / 6f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
        val ffX = (halfW * 0.5f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
        val startX = (halfW * 5f / 6f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
        val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
        val dpadX =
            (halfW * 0.49f - dims.primarySize / 2f + marginShift)
                .coerceInSafe(0.dp, halfW - dims.primarySize)

        Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
            LemuroidShoulderButton(
                modifier =
                    Modifier
                        .absoluteOffset(x = lX, y = 0.dp)
                        .size(dims.buttonSize),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_L2),
                label = "L",
                isLeft = true,
                widthScale = 1.12f,
                heightScale = 0.76f,
                inwardShiftFraction = 0.04f,
                controlId = HudControlIds.BTN_L2,
                flatOnly = true,
            )
            LemuroidControlButton(
                modifier =
                    Modifier
                        .absoluteOffset(x = ffX, y = 0.dp)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                icon = R.drawable.button_fast_forward,
                active = isFfEnabled,
            )
            LemuroidControlButton(
                modifier =
                    Modifier
                        .absoluteOffset(x = startX, y = 0.dp)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_START),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
                icon = R.drawable.button_start,
            )
            LemuroidControlCross(
                modifier =
                    Modifier
                        .absoluteOffset(x = dpadX, y = dims.primaryCenterY - dims.primarySize / 2f)
                        .size(dims.primarySize)
                        .trackHudBounds(HudControlIds.LEFT_DPAD),
                id =
                    Id.DiscreteDirection(
                        if (is3D) {
                            ComposeTouchLayouts.MOTION_SOURCE_DPAD
                        } else {
                            ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK
                        },
                    ),
            )
            if (is3D) {
                val stickX =
                    (dpadX + dims.primarySize / 2f - dims.stickSize / 2f)
                        .coerceInSafe(0.dp, halfW - dims.stickSize)
                LemuroidControlAnalog(
                    modifier =
                        Modifier
                            .absoluteOffset(x = stickX, y = dims.stickCenterY - dims.stickSize / 2f)
                            .size(dims.stickSize)
                            .trackHudBounds(HudControlIds.LEFT_ANALOG),
                    id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK),
                    analogPressId = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBL),
                )
            }
        }
    }
}

@Composable
fun PadKitScope.SaturnLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        SaturnPortraitLeft(modifier = modifier, settings = settings, is3D = false)
    } else {
        BaseLayoutLeft(
            settings = settings,
            modifier = modifier,
            primaryDial = {
                LemuroidControlCross(id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK))
            },
            secondaryDials = {
                SaturnLeftTopButtons(settings)
            },
        )
    }
}

@Composable
fun PadKitScope.Saturn3DLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        SaturnPortraitLeft(modifier = modifier, settings = settings, is3D = true)
    } else {
        BaseLayoutLeft(
            settings = settings,
            modifier = modifier,
            primaryDial = { LemuroidControlCross(id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD)) },
            secondaryDials = {
                SaturnLeftTopButtons(settings)
                SecondaryAnalogLeft()
            },
        )
    }
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
private fun SaturnLeftTopButtons(settings: TouchControllerSettingsManager.Settings) {
    LemuroidSecondaryShoulderButton(
        normalAngleDegrees = 120f,
        beanAngleDegrees = 128f,
        flatAngleDegrees = 126f,
        flatWidthScale = 1.12f,
        flatHeightScale = 0.70f,
        flatInwardShiftFraction = 0f,
        flatOnly = true,
        controlId = HudControlIds.BTN_L2,
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_L2),
        label = "L",
    )
    Box(modifier = Modifier.radialPosition(60f))
    SecondaryButtonFastForward(settings)
}

@Composable
fun PadKitScope.SaturnRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    is3D: Boolean = false,
) {
    val centralAnchors = rememberCentralAnchorsForSaturnSixButtons(settings.rotation)
    val faceForegrounds =
        persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
            Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidCentralButton(pressedState = it, label = "X") },
            Id.Key(KeyEvent.KEYCODE_BUTTON_X) to { LemuroidCentralButton(pressedState = it, label = "Y") },
            Id.Key(KeyEvent.KEYCODE_BUTTON_R1) to { LemuroidCentralButton(pressedState = it, label = "Z") },
            Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidCentralButton(pressedState = it, label = "A") },
            Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidCentralButton(pressedState = it, label = "B") },
            Id.Key(KeyEvent.KEYCODE_BUTTON_L1) to { LemuroidCentralButton(pressedState = it, label = "C") },
        )

    if (rememberIsPortraitScreen()) {
        BoxWithConstraints(modifier = modifier) {
            val halfW = maxWidth
            val dims =
                rememberTopRowPortraitDimensions(
                    settings = settings,
                    halfWidthDp = halfW,
                    row1Count = 6,
                    row2Count = 0,
                    hasLeftStick = is3D,
                )
            val maxBtnX = (halfW - dims.buttonSize).coerceAtLeast(0.dp)
            val ssX = (halfW / 6f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val menuX = (halfW * 0.5f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val rX = (halfW * 5f / 6f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
            val faceX =
                (halfW * 0.51f - dims.primarySize / 2f - marginShift)
                    .coerceInSafe(0.dp, halfW - dims.primarySize)

            Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
                if (!LocalHideScreenshotButton.current) {
                    LemuroidControlButton(
                        modifier =
                            Modifier
                                .absoluteOffset(x = ssX, y = 0.dp)
                                .size(dims.buttonSize)
                                .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                        icon = R.drawable.button_screenshot,
                    )
                }
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .absoluteOffset(x = menuX, y = 0.dp)
                            .size(dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_MENU),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
                    icon = R.drawable.button_menu,
                )
                LemuroidShoulderButton(
                    modifier =
                        Modifier
                            .absoluteOffset(x = rX, y = 0.dp)
                            .size(dims.buttonSize),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_R2),
                    label = "R",
                    isLeft = false,
                    widthScale = 1.12f,
                    heightScale = 0.76f,
                    inwardShiftFraction = 0.04f,
                    controlId = HudControlIds.BTN_R2,
                    flatOnly = true,
                )
                LemuroidControlFaceButtons(
                    modifier =
                        Modifier
                            .absoluteOffset(x = faceX, y = dims.primaryCenterY - dims.primarySize / 2f)
                            .size(dims.primarySize)
                            .trackHudBounds(HudControlIds.RIGHT_FACE),
                    primaryAnchors = centralAnchors,
                    background = { },
                    applyPadding = false,
                    idsForegrounds = faceForegrounds,
                )
            }
        }
    } else {
        BaseLayoutRight(
            settings = settings,
            modifier = modifier,
            primaryDial = {
                LemuroidControlFaceButtons(
                    primaryAnchors = centralAnchors,
                    background = { },
                    applyPadding = false,
                    idsForegrounds = faceForegrounds,
                )
            },
            secondaryDials = {
                LemuroidSecondaryShoulderButton(
                    normalAngleDegrees = 60f,
                    beanAngleDegrees = 52f,
                    flatAngleDegrees = 54f,
                    flatWidthScale = 1.12f,
                    flatHeightScale = 0.70f,
                    flatInwardShiftFraction = 0f,
                    flatOnly = true,
                    controlId = HudControlIds.BTN_R2,
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_R2),
                    label = "R",
                )
                SecondaryButtonStart(position = 2)
                if (is3D) {
                    Box(
                        modifier =
                            Modifier
                                .radialPosition(+80f - 180f)
                                .radialScale(2.0f),
                    )
                }
                SecondaryButtonMenu(settings)
                SecondaryButtonScreenshot(angleDegrees = -120f, rotationMultiplier = 2f, settings = settings)
            },
        )
    }
}

@Composable
private fun rememberCentralAnchorsForSaturnSixButtons(rotation: Float): PersistentList<Anchor<Id.Key>> {
    return remember(rotation) {
        buildSaturn6ButtonsAnchors(
            rotation,
            listOf(
                KeyEvent.KEYCODE_BUTTON_Y,
                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_R1,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_L1,
            ),
        )
    }
}
