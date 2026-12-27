package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.controls.LemuroidShoulderButton
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonFastForwardRight
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonL
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonMenu
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonR
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonScreenshot
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonSelect
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonStart
import com.swordfish.touchinput.radial.layouts.shared.TopRowPortraitStartCenter
import com.swordfish.touchinput.radial.layouts.shared.coerceInSafe
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.layouts.shared.rememberTopRowPortraitDimensions
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

@Composable
fun PadKitScope.DesmumeLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isFfEnabled = LocalFastForwardEnabled.current
    if (rememberIsPortraitScreen()) {
        BoxWithConstraints(modifier = modifier) {
            val halfW = maxWidth
            val dims =
                rememberTopRowPortraitDimensions(
                    settings = settings,
                    halfWidthDp = halfW,
                    row1Count = 5,
                    row2Count = 4,
                    hasLeftStick = false,
                )
            val maxBtnX = (halfW - dims.buttonSize).coerceAtLeast(0.dp)
            val selectX = (halfW * 0.20f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val ffX = (halfW * 0.60f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val lX = (dims.buttonSize * 0.56f + 4.dp - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val micX = (halfW - dims.buttonSize * 0.56f - 2.dp - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val row2Y = dims.row2CenterY - dims.buttonSize / 2f
            val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
            val dpadX =
                (halfW * 0.49f - dims.primarySize / 2f + marginShift)
                    .coerceInSafe(0.dp, halfW - dims.primarySize)

            Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .absoluteOffset(x = selectX, y = 0.dp)
                            .size(dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_SELECT),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
                    icon = R.drawable.button_select,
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
                LemuroidShoulderButton(
                    modifier =
                        Modifier
                            .absoluteOffset(x = lX, y = row2Y)
                            .size(dims.buttonSize),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
                    label = "L",
                    isLeft = true,
                    widthScale = 1.24f,
                    heightScale = 0.80f,
                    inwardShiftFraction = 0.08f,
                    controlId = HudControlIds.BTN_L,
                )
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .absoluteOffset(x = micX, y = row2Y)
                            .size(dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_MIC),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBL),
                    icon = R.drawable.button_mic,
                )
                LemuroidControlCross(
                    modifier =
                        Modifier
                            .absoluteOffset(x = dpadX, y = dims.primaryCenterY - dims.primarySize / 2f)
                            .size(dims.primarySize)
                            .trackHudBounds(HudControlIds.LEFT_DPAD),
                    id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
                )
            }
        }
    } else {
        BaseLayoutLeft(
            settings = settings,
            modifier = modifier,
            primaryDial = { LemuroidControlCross(id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD)) },
            secondaryDials = {
                SecondaryButtonL()
                Box(modifier = Modifier.radialPosition(90f))
                SecondaryButtonSelect(position = 2)
                LemuroidControlButton(
                    modifier = Modifier.radialPosition(-120f).trackHudBounds(HudControlIds.BTN_MIC),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBL),
                    icon = R.drawable.button_mic,
                )
                LemuroidControlButton(
                    modifier = Modifier.radialPosition(-60f).trackHudBounds(HudControlIds.BTN_CLOSE_SCREEN),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_L2),
                    icon = R.drawable.button_close_screen,
                )
            },
        )
    }
}

@Composable
fun PadKitScope.DesmumeRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val faceIds =
        persistentListOf(
            Id.Key(KeyEvent.KEYCODE_BUTTON_A),
            Id.Key(KeyEvent.KEYCODE_BUTTON_B),
            Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
            Id.Key(KeyEvent.KEYCODE_BUTTON_X),
        )
    val faceForegrounds =
        persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
            Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "A") },
            Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "B") },
            Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidButtonForeground(pressed = it, label = "Y") },
            Id.Key(KeyEvent.KEYCODE_BUTTON_X) to { LemuroidButtonForeground(pressed = it, label = "X") },
        )

    if (rememberIsPortraitScreen()) {
        BoxWithConstraints(modifier = modifier) {
            val halfW = maxWidth
            val dims =
                rememberTopRowPortraitDimensions(
                    settings = settings,
                    halfWidthDp = halfW,
                    row1Count = 5,
                    row2Count = 4,
                    hasLeftStick = false,
                )
            val maxBtnX = (halfW - dims.buttonSize).coerceAtLeast(0.dp)
            val ssX = (halfW * 0.40f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val menuX = (halfW * 0.80f - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val lidX = (dims.buttonSize * 0.56f + 2.dp - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val rX = (halfW - (dims.buttonSize * 0.56f + 4.dp) - dims.buttonSize / 2f).coerceInSafe(0.dp, maxBtnX)
            val row2Y = dims.row2CenterY - dims.buttonSize / 2f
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
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .absoluteOffset(x = lidX, y = row2Y)
                            .size(dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_CLOSE_SCREEN),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_L2),
                    icon = R.drawable.button_close_screen,
                )
                LemuroidShoulderButton(
                    modifier =
                        Modifier
                            .absoluteOffset(x = rX, y = row2Y)
                            .size(dims.buttonSize),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
                    label = "R",
                    isLeft = false,
                    widthScale = 1.24f,
                    heightScale = 0.80f,
                    inwardShiftFraction = 0.08f,
                    controlId = HudControlIds.BTN_R,
                )
                LemuroidControlFaceButtons(
                    modifier =
                        Modifier
                            .absoluteOffset(x = faceX, y = dims.primaryCenterY - dims.primarySize / 2f)
                            .size(dims.primarySize)
                            .trackHudBounds(HudControlIds.RIGHT_FACE),
                    ids = faceIds,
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
                    ids = faceIds,
                    idsForegrounds = faceForegrounds,
                )
            },
            secondaryDials = {
                SecondaryButtonR()
                SecondaryButtonScreenshot(angleDegrees = 90f)
                SecondaryButtonStart(position = 2)
                SecondaryButtonMenu(settings)
                SecondaryButtonFastForwardRight(settings)
            },
        )
    }
}

@Composable
fun PadKitScope.DesmumeCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    TopRowPortraitStartCenter(
        modifier = modifier,
        settings = settings,
        row1Count = 5,
        row2Count = 4,
        hasLeftStick = false,
    )
}
