package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.ResponsivePadContainer
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import gg.padkit.PadKitScope
import gg.padkit.ids.Id

@Composable
fun PadKitScope.VBLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isFfEnabled = LocalFastForwardEnabled.current

    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = -1,
        desiredRowWidthDp = 172.dp,
    ) { dims ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.width(dims.rowWidth),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.swordfish.touchinput.radial.controls.LemuroidShoulderButton(
                    modifier = Modifier.size(dims.buttonSize).aspectRatio(1f),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
                    label = "L",
                    isLeft = true,
                    widthScale = 1.24f,
                    heightScale = 0.80f,
                    tiltDegrees = -6f,
                    controlId = HudControlIds.BTN_L,
                )
                LemuroidControlButton(
                    modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                    id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                    icon = R.drawable.button_fast_forward,
                    active = isFfEnabled,
                )
                LemuroidControlButton(
                    modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_SELECT),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
                    icon = R.drawable.button_select,
                )
            }
            Spacer(modifier = Modifier.height(14.dp * dims.normScale))
            LemuroidControlCross(
                modifier = Modifier.size(dims.primarySize).aspectRatio(1f).trackHudBounds(HudControlIds.LEFT_DPAD),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
            )
            Spacer(modifier = Modifier.height(12.dp * dims.normScale))
            Box(
                modifier = Modifier.width(dims.rowWidth),
                contentAlignment = Alignment.CenterEnd,
            ) {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .padding(end = 22.dp * dims.normScale)
                            .size(dims.buttonSize)
                            .aspectRatio(1f)
                            .trackHudBounds(HudControlIds.BTN_B),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_B),
                    label = "B",
                )
            }
        }
    }
}

@Composable
fun PadKitScope.VBRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 1,
        desiredRowWidthDp = 172.dp,
    ) { dims ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.width(dims.rowWidth),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LemuroidControlButton(
                    modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_START),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
                    icon = R.drawable.button_start,
                )
                LemuroidControlButton(
                    modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_MENU),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
                    icon = R.drawable.button_menu,
                )
                com.swordfish.touchinput.radial.controls.LemuroidShoulderButton(
                    modifier = Modifier.size(dims.buttonSize).aspectRatio(1f),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
                    label = "R",
                    isLeft = false,
                    widthScale = 1.24f,
                    heightScale = 0.80f,
                    tiltDegrees = 6f,
                    controlId = HudControlIds.BTN_R,
                )
            }
            Spacer(modifier = Modifier.height(14.dp * dims.normScale))
            LemuroidControlCross(
                modifier = Modifier.size(dims.primarySize).aspectRatio(1f).trackHudBounds(HudControlIds.RIGHT_DPAD),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD),
            )
            Spacer(modifier = Modifier.height(12.dp * dims.normScale))
            Box(
                modifier = Modifier.width(dims.rowWidth),
                contentAlignment = Alignment.CenterStart,
            ) {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .padding(start = 22.dp * dims.normScale)
                            .size(dims.buttonSize)
                            .aspectRatio(1f)
                            .trackHudBounds(HudControlIds.BTN_A),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                    label = "A",
                )
            }
        }
    }
}

@Composable
fun PadKitScope.VBCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isPortrait = rememberIsPortraitScreen()
    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 0,
        desiredRowWidthDp = 172.dp,
        maxButtonsInRow = 3,
        isCenterFullWidthPortrait = true,
    ) { dims ->
        if (!LocalHideScreenshotButton.current) {
            if (isPortrait) {
                Box(
                    modifier = Modifier.height(dims.buttonSize + 12.dp * dims.normScale + dims.primarySize),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                        icon = R.drawable.button_screenshot,
                    )
                }
            } else {
                LemuroidControlButton(
                    modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                    id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                    icon = R.drawable.button_screenshot,
                )
            }
        }
    }
}
