package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.controls.LemuroidShoulderButton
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
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidCentralButton
import com.swordfish.touchinput.radial.utils.buildGameCubeFaceAnchors
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentMapOf

private val GAMECUBE_FACE_FOREGROUNDS =
    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidCentralButton(pressedState = it, label = "A") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidCentralButton(pressedState = it, label = "B") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_X) to { LemuroidCentralButton(pressedState = it, label = "X") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidCentralButton(pressedState = it, label = "Y") },
    )

@Composable
fun PadKitScope.GameCubeLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    StackedPadSide(
        modifier = modifier,
        settings = settings,
        style = StackedPadStyle.TWO_DIALS,
        isLeft = true,
    ) { dims ->
        StackedPadShoulder(dims, dims.topRowY, KeyEvent.KEYCODE_BUTTON_L2, isLeft = true)
        if (dims.isPortrait) {
            StackedPadScreenshot(dims, dims.middleX, dims.topRowY)
        } else {
            GameCubeStart(dims)
            StackedPadFastForward(dims, dims.notchX, dims.notchY)
        }
        StackedPadLeftStick(dims, dims.upperDialY)
        StackedPadCross(dims, dims.lowerDialY)
    }
}

@Composable
fun PadKitScope.GameCubeCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        StackedPadPortraitCenter(
            modifier = modifier,
            settings = settings,
            style = StackedPadStyle.TWO_DIALS,
        ) { dims ->
            GameCubeStart(dims)
            StackedPadCenterColumn(dims)
        }
    }
}

@Composable
fun PadKitScope.GameCubeRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val faceAnchors = remember(settings.rotation) { buildGameCubeFaceAnchors(settings.rotation) }

    StackedPadSide(
        modifier = modifier,
        settings = settings,
        style = StackedPadStyle.TWO_DIALS,
        isLeft = false,
    ) { dims ->
        LemuroidShoulderButton(
            modifier = dims.placement(dims.middleX, dims.topRowY, dims.buttonSize),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
            label = "Z",
            isLeft = false,
            widthScale = if (dims.isPortrait) 0.96f else 0.84f,
            heightScale = 0.68f,
            inwardShiftFraction = 0.04f,
            controlId = HudControlIds.BTN_Z,
            flatOnly = true,
        )
        StackedPadShoulder(dims, dims.topRowY, KeyEvent.KEYCODE_BUTTON_R2, isLeft = false)
        if (!dims.isPortrait) {
            StackedPadScreenshot(dims, dims.innerX, dims.topRowY)
            StackedPadMenu(dims, dims.notchX, dims.notchY)
        }
        LemuroidControlFaceButtons(
            modifier =
                dims
                    .placement(dims.dialX, dims.upperDialY, dims.dialSize)
                    .trackHudBounds(HudControlIds.RIGHT_FACE),
            primaryAnchors = faceAnchors,
            background = { },
            applyPadding = false,
            idsForegrounds = GAMECUBE_FACE_FOREGROUNDS,
        )
        StackedPadRightStick(dims, dims.lowerDialY)
    }
}

@Composable
private fun PadKitScope.GameCubeStart(dims: StackedPadDimensions) {
    StackedPadButton(
        dims = dims,
        centerX = dims.innerX,
        centerY = dims.topRowY,
        controlId = HudControlIds.BTN_START,
        keyCode = KeyEvent.KEYCODE_BUTTON_START,
        icon = R.drawable.button_start,
    )
}
