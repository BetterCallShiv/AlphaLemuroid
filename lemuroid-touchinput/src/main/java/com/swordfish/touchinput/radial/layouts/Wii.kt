package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.controls.LemuroidShoulderButton
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.StackedPadButton
import com.swordfish.touchinput.radial.layouts.shared.StackedPadCenterColumn
import com.swordfish.touchinput.radial.layouts.shared.StackedPadCross
import com.swordfish.touchinput.radial.layouts.shared.StackedPadDimensions
import com.swordfish.touchinput.radial.layouts.shared.StackedPadFastForward
import com.swordfish.touchinput.radial.layouts.shared.StackedPadLeftStick
import com.swordfish.touchinput.radial.layouts.shared.StackedPadMenu
import com.swordfish.touchinput.radial.layouts.shared.StackedPadPortraitCenter
import com.swordfish.touchinput.radial.layouts.shared.StackedPadRightStick
import com.swordfish.touchinput.radial.layouts.shared.StackedPadScreenshot
import com.swordfish.touchinput.radial.layouts.shared.StackedPadShoulder
import com.swordfish.touchinput.radial.layouts.shared.StackedPadSide
import com.swordfish.touchinput.radial.layouts.shared.StackedPadStyle
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.layouts.shared.rememberLandscapeSideDimensions
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private const val WII_PAIR_ROTATION = -30f

private val WII_PAIR_IDS =
    persistentListOf(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
    )

private val WII_AB_FOREGROUNDS =
    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "A") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "B") },
    )

private val WII_SIDEWAYS_FOREGROUNDS =
    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "2") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "1") },
    )

private val WII_CLASSIC_IDS =
    persistentListOf(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
        Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
        Id.Key(KeyEvent.KEYCODE_BUTTON_X),
    )

private val WII_CLASSIC_FOREGROUNDS =
    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "A") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "B") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidButtonForeground(pressed = it, label = "Y") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_X) to { LemuroidButtonForeground(pressed = it, label = "X") },
    )

@Composable
fun PadKitScope.WiiNunchukLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    StackedPadSide(
        modifier = modifier,
        settings = settings,
        style = StackedPadStyle.TWO_DIALS,
        isLeft = true,
    ) { dims ->
        LemuroidShoulderButton(
            modifier = dims.placement(dims.outerX, dims.topRowY, dims.buttonSize),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
            label = "Z",
            isLeft = true,
            widthScale = if (dims.isPortrait) 1.24f else 0.98f,
            heightScale = 0.78f,
            inwardShiftFraction = if (dims.isPortrait) 0.08f else 0.02f,
            controlId = HudControlIds.BTN_Z,
            flatOnly = true,
        )
        WiiButton(dims, dims.middleX, dims.topRowY, HudControlIds.BTN_EXTRA_C, KeyEvent.KEYCODE_BUTTON_X, "C")
        if (!dims.isPortrait) {
            StackedPadFastForward(dims, dims.notchX, dims.notchY)
        }
        StackedPadLeftStick(dims, dims.upperDialY)
        StackedPadCross(dims, dims.lowerDialY)
    }
}

@Composable
fun PadKitScope.WiiNunchukCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        StackedPadPortraitCenter(
            modifier = modifier,
            settings = settings,
            style = StackedPadStyle.TWO_DIALS,
        ) { dims ->
            WiiMinus(dims, dims.innerX, KeyEvent.KEYCODE_BUTTON_L1)
            StackedPadCenterColumn(dims)
        }
    }
}

@Composable
fun PadKitScope.WiiNunchukRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    StackedPadSide(
        modifier = modifier,
        settings = settings,
        style = StackedPadStyle.TWO_DIALS,
        isLeft = false,
    ) { dims ->
        if (!dims.isPortrait) {
            WiiMinus(dims, dims.innerX, KeyEvent.KEYCODE_BUTTON_L1)
            StackedPadMenu(dims, dims.notchX, dims.notchY)
        }
        WiiHome(dims, dims.middleX)
        WiiPlus(dims, dims.outerX, KeyEvent.KEYCODE_BUTTON_R1)
        WiiFaceButtons(dims, dims.upperDialY, WII_PAIR_IDS, WII_AB_FOREGROUNDS, WII_PAIR_ROTATION)

        val step = dims.buttonSize / 2f + 4.dp
        val gridX = if (dims.isPortrait) dims.dialX else dims.dialX + 8.dp
        val firstRowY = dims.lowerDialY - step
        val secondRowY = dims.lowerDialY + step
        WiiShake(dims, gridX - step, firstRowY)
        WiiButton(dims, gridX + step, firstRowY, HudControlIds.BTN_1, KeyEvent.KEYCODE_BUTTON_START, "1")
        StackedPadScreenshot(dims, gridX - step, secondRowY)
        WiiButton(dims, gridX + step, secondRowY, HudControlIds.BTN_2, KeyEvent.KEYCODE_BUTTON_SELECT, "2")
    }
}

@Composable
fun PadKitScope.WiiRemoteLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    StackedPadSide(
        modifier = modifier,
        settings = settings,
        style = StackedPadStyle.ONE_DIAL,
        isLeft = true,
    ) { dims ->
        WiiMinus(dims, dims.outerX, KeyEvent.KEYCODE_BUTTON_SELECT)
        WiiHome(dims, dims.middleX)
        if (dims.isPortrait) {
            StackedPadFastForward(dims, dims.outerX, dims.secondRowY)
        } else {
            WiiPlus(dims, dims.innerX, KeyEvent.KEYCODE_BUTTON_START)
        }
        StackedPadCross(dims, dims.lowerDialY)
    }
}

@Composable
fun PadKitScope.WiiRemoteCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        StackedPadPortraitCenter(
            modifier = modifier,
            settings = settings,
            style = StackedPadStyle.ONE_DIAL,
        ) { dims ->
            WiiPlus(dims, dims.innerX, KeyEvent.KEYCODE_BUTTON_START)
            WiiShake(dims, dims.innerX, dims.lowerDialY)
        }
    }
}

@Composable
fun PadKitScope.WiiRemoteRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    isSideways: Boolean,
) {
    StackedPadSide(
        modifier = modifier,
        settings = settings,
        style = StackedPadStyle.ONE_DIAL,
        isLeft = false,
    ) { dims ->
        StackedPadScreenshot(dims, dims.middleX, dims.topRowY)
        StackedPadMenu(dims, dims.outerX, dims.topRowY)
        if (!dims.isPortrait) {
            StackedPadFastForward(dims, dims.innerX, dims.topRowY)
            WiiShake(dims, dims.innerX, dims.secondRowY)
        }
        WiiButton(
            dims = dims,
            centerX = dims.middleX,
            centerY = dims.secondRowY,
            controlId = if (isSideways) HudControlIds.BTN_A else HudControlIds.BTN_1,
            keyCode = KeyEvent.KEYCODE_BUTTON_X,
            label = if (isSideways) "A" else "1",
        )
        WiiButton(
            dims = dims,
            centerX = dims.outerX,
            centerY = dims.secondRowY,
            controlId = if (isSideways) HudControlIds.BTN_B else HudControlIds.BTN_2,
            keyCode = KeyEvent.KEYCODE_BUTTON_Y,
            label = if (isSideways) "B" else "2",
        )
        WiiFaceButtons(
            dims = dims,
            centerY = dims.lowerDialY,
            ids = WII_PAIR_IDS,
            foregrounds = if (isSideways) WII_SIDEWAYS_FOREGROUNDS else WII_AB_FOREGROUNDS,
            rotationInDegrees = WII_PAIR_ROTATION,
        )
    }
}

@Composable
fun PadKitScope.WiiClassicLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    isPro: Boolean,
) {
    StackedPadSide(
        modifier = modifier,
        settings = settings,
        style = StackedPadStyle.TWO_DIALS_EXTRA_ROW,
        isLeft = true,
    ) { dims ->
        StackedPadShoulder(
            dims = dims,
            centerY = dims.secondRowY,
            keyCode = if (isPro) KeyEvent.KEYCODE_BUTTON_L1 else KeyEvent.KEYCODE_BUTTON_L2,
            isLeft = true,
        )
        LemuroidShoulderButton(
            modifier = dims.placement(dims.middleX, dims.secondRowY, dims.buttonSize),
            id = Id.Key(if (isPro) KeyEvent.KEYCODE_BUTTON_L2 else KeyEvent.KEYCODE_BUTTON_L1),
            label = "ZL",
            isLeft = true,
            widthScale = if (dims.isPortrait) 0.96f else 0.84f,
            heightScale = 0.68f,
            inwardShiftFraction = 0.04f,
            controlId = HudControlIds.BTN_ZL,
            flatOnly = true,
        )
        if (dims.isPortrait) {
            StackedPadScreenshot(dims, dims.outerX, dims.topRowY)
            WiiMinus(dims, dims.middleX, KeyEvent.KEYCODE_BUTTON_SELECT)
        } else {
            WiiMinus(dims, dims.innerX, KeyEvent.KEYCODE_BUTTON_SELECT)
            StackedPadFastForward(dims, dims.notchX, dims.notchY)
        }
        StackedPadCross(dims, dims.upperDialY)
        StackedPadLeftStick(dims, dims.lowerDialY)
    }
}

@Composable
fun PadKitScope.WiiClassicCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        StackedPadPortraitCenter(
            modifier = modifier,
            settings = settings,
            style = StackedPadStyle.TWO_DIALS_EXTRA_ROW,
        ) { dims ->
            WiiHome(dims, dims.innerX)
            StackedPadFastForward(dims, dims.innerX, dims.secondRowY)
        }
    } else {
        val dims = rememberLandscapeSideDimensions(settings = settings)
        Box(
            modifier = modifier.fillMaxWidth().height(dims.containerHeight),
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                modifier = Modifier.padding(top = dims.topOffset),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LemuroidControlButton(
                    modifier = Modifier.size(dims.buttonSize).trackHudBounds(HudControlIds.BTN_HOME),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBR),
                    label = "HOME",
                )
                if (!LocalHideScreenshotButton.current) {
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                        icon = R.drawable.button_screenshot,
                    )
                }
            }
        }
    }
}

@Composable
fun PadKitScope.WiiClassicRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    isPro: Boolean,
) {
    StackedPadSide(
        modifier = modifier,
        settings = settings,
        style = StackedPadStyle.TWO_DIALS_EXTRA_ROW,
        isLeft = false,
    ) { dims ->
        LemuroidShoulderButton(
            modifier = dims.placement(dims.middleX, dims.secondRowY, dims.buttonSize),
            id = Id.Key(if (isPro) KeyEvent.KEYCODE_BUTTON_R2 else KeyEvent.KEYCODE_BUTTON_R1),
            label = "ZR",
            isLeft = false,
            widthScale = if (dims.isPortrait) 0.96f else 0.84f,
            heightScale = 0.68f,
            inwardShiftFraction = 0.04f,
            controlId = HudControlIds.BTN_ZR,
            flatOnly = true,
        )
        StackedPadShoulder(
            dims = dims,
            centerY = dims.secondRowY,
            keyCode = if (isPro) KeyEvent.KEYCODE_BUTTON_R1 else KeyEvent.KEYCODE_BUTTON_R2,
            isLeft = false,
        )
        if (dims.isPortrait) {
            WiiPlus(dims, dims.middleX, KeyEvent.KEYCODE_BUTTON_START)
            StackedPadMenu(dims, dims.outerX, dims.topRowY)
        } else {
            WiiPlus(dims, dims.innerX, KeyEvent.KEYCODE_BUTTON_START)
            StackedPadMenu(dims, dims.notchX, dims.notchY)
        }
        WiiFaceButtons(dims, dims.upperDialY, WII_CLASSIC_IDS, WII_CLASSIC_FOREGROUNDS, 0f)
        StackedPadRightStick(dims, dims.lowerDialY)
    }
}

@Composable
private fun PadKitScope.WiiFaceButtons(
    dims: StackedPadDimensions,
    centerY: Dp,
    ids: PersistentList<Id.Key>,
    foregrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
    rotationInDegrees: Float,
) {
    LemuroidControlFaceButtons(
        modifier = dims.placement(dims.dialX, centerY, dims.dialSize).trackHudBounds(HudControlIds.RIGHT_FACE),
        rotationInDegrees = rotationInDegrees,
        ids = ids,
        idsForegrounds = foregrounds,
    )
}

@Composable
private fun PadKitScope.WiiButton(
    dims: StackedPadDimensions,
    centerX: Dp,
    centerY: Dp,
    controlId: String,
    keyCode: Int,
    label: String,
) {
    StackedPadButton(
        dims = dims,
        centerX = centerX,
        centerY = centerY,
        controlId = controlId,
        keyCode = keyCode,
        label = label,
    )
}

@Composable
private fun PadKitScope.WiiMinus(
    dims: StackedPadDimensions,
    centerX: Dp,
    keyCode: Int,
) {
    WiiButton(dims, centerX, dims.topRowY, HudControlIds.BTN_SELECT, keyCode, "−")
}

@Composable
private fun PadKitScope.WiiPlus(
    dims: StackedPadDimensions,
    centerX: Dp,
    keyCode: Int,
) {
    WiiButton(dims, centerX, dims.topRowY, HudControlIds.BTN_START, keyCode, "+")
}

@Composable
private fun PadKitScope.WiiHome(
    dims: StackedPadDimensions,
    centerX: Dp,
) {
    WiiButton(dims, centerX, dims.topRowY, HudControlIds.BTN_HOME, KeyEvent.KEYCODE_BUTTON_THUMBR, "HOME")
}

@Composable
private fun PadKitScope.WiiShake(
    dims: StackedPadDimensions,
    centerX: Dp,
    centerY: Dp,
) {
    WiiButton(dims, centerX, centerY, HudControlIds.BTN_SHAKE, KeyEvent.KEYCODE_BUTTON_R2, "SHAKE")
}
