package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.controls.LemuroidSecondaryShoulderButton
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.SecondaryAnalogLeft
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonMenu
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonScreenshot
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonStart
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
fun PadKitScope.SaturnLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    BaseLayoutLeft(
        settings = settings,
        modifier = modifier,
        primaryDial = {
            LemuroidControlCross(id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK))
        },
        secondaryDials = {
            SaturnLeftTopButtons()
        },
    )
}

@Composable
fun PadKitScope.Saturn3DLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    BaseLayoutLeft(
        settings = settings,
        modifier = modifier,
        primaryDial = { LemuroidControlCross(id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD)) },
        secondaryDials = {
            SaturnLeftTopButtons()
            SecondaryAnalogLeft()
        },
    )
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
private fun SaturnLeftTopButtons() {
    val isFfEnabled = LocalFastForwardEnabled.current
    LemuroidSecondaryShoulderButton(
        normalAngleDegrees = 120f,
        beanAngleDegrees = 135f,
        flatInwardShiftFraction = 0.18f,
        flatOnly = true,
        controlId = HudControlIds.BTN_L2,
        id = Id.Key(KeyEvent.KEYCODE_BUTTON_L2),
        label = "L",
    )
    LemuroidControlButton(
        modifier = Modifier.radialPosition(60f).trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
        id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
        icon = R.drawable.button_fast_forward,
        active = isFfEnabled,
    )
}

@Composable
fun PadKitScope.SaturnRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val centralAnchors = rememberCentralAnchorsForSaturnSixButtons(settings.rotation)

    BaseLayoutRight(
        settings = settings,
        modifier = modifier,
        primaryDial = {
            LemuroidControlFaceButtons(
                primaryAnchors = centralAnchors,
                background = { },
                applyPadding = false,
                idsForegrounds =
                    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidCentralButton(pressedState = it, label = "X") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_X) to { LemuroidCentralButton(pressedState = it, label = "Y") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_R1) to { LemuroidCentralButton(pressedState = it, label = "Z") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidCentralButton(pressedState = it, label = "A") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidCentralButton(pressedState = it, label = "B") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_L1) to { LemuroidCentralButton(pressedState = it, label = "C") },
                    ),
            )
        },
        secondaryDials = {
            LemuroidSecondaryShoulderButton(
                normalAngleDegrees = 60f,
                beanAngleDegrees = 45f,
                flatInwardShiftFraction = 0.18f,
                flatOnly = true,
                controlId = HudControlIds.BTN_R2,
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_R2),
                label = "R",
            )
            SecondaryButtonStart(position = 2)
            SecondaryButtonMenu(settings)
            SecondaryButtonScreenshot(angleDegrees = -120f, rotationMultiplier = 2f, settings = settings)
        },
    )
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
