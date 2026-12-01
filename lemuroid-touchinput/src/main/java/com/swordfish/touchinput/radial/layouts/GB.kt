package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonMenu
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonMenuPlaceholder
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonScreenshot
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonSelect
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonStart
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.layouts.shared.rememberPortraitSplitDimensions
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

@Composable
fun PadKitScope.GBLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (!rememberIsPortraitScreen()) {
        BaseLayoutLeft(
            settings = settings,
            modifier = modifier,
            primaryDial = { LemuroidControlCross(id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD)) },
            secondaryDials = {
                SecondaryButtonSelect()
                SecondaryButtonMenuPlaceholder(settings)
            },
        )
        return
    }

    val isFfEnabled = LocalFastForwardEnabled.current
    BoxWithConstraints(modifier = modifier) {
        val halfW = maxWidth
        val dims = rememberPortraitSplitDimensions(settings = settings, halfWidthDp = halfW)
        val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
        val dpadX =
            (halfW * 0.49f - dims.primarySize / 2f + marginShift)
                .coerceIn(0.dp, (halfW - dims.primarySize).coerceAtLeast(0.dp))

        Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = halfW * 0.20f - dims.buttonSize / 2f, y = 0.dp)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_SELECT),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
                icon = R.drawable.button_select,
            )
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = halfW * 0.60f - dims.buttonSize / 2f, y = 0.dp)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                icon = R.drawable.button_fast_forward,
                active = isFfEnabled,
            )
            LemuroidControlCross(
                modifier =
                    Modifier
                        .offset(x = dpadX, y = dims.buttonSize + dims.topGap)
                        .size(dims.primarySize)
                        .trackHudBounds(HudControlIds.LEFT_DPAD),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
            )
        }
    }
}

@Composable
fun PadKitScope.GBCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (!rememberIsPortraitScreen()) return

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        val dims = rememberPortraitSplitDimensions(settings = settings, halfWidthDp = maxWidth / 2f)
        Box(
            modifier =
                Modifier
                    .absolutePadding(bottom = dims.bottomOffset + dims.primarySize + dims.topGap)
                    .size(dims.buttonSize),
            contentAlignment = Alignment.Center,
        ) {
            LemuroidControlButton(
                modifier = Modifier.fillMaxSize().trackHudBounds(HudControlIds.BTN_START),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
                icon = R.drawable.button_start,
            )
        }
    }
}

@Composable
fun PadKitScope.GBRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (!rememberIsPortraitScreen()) {
        BaseLayoutRight(
            settings = settings,
            modifier = modifier,
            primaryDial = {
                LemuroidControlFaceButtons(
                    rotationInDegrees = -30f,
                    ids =
                        persistentListOf(
                            Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                            Id.Key(KeyEvent.KEYCODE_BUTTON_B),
                        ),
                    idsForegrounds =
                        persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                            Id.Key(KeyEvent.KEYCODE_BUTTON_A) to {
                                LemuroidButtonForeground(pressed = it, label = "A")
                            },
                            Id.Key(KeyEvent.KEYCODE_BUTTON_B) to {
                                LemuroidButtonForeground(pressed = it, label = "B")
                            },
                        ),
                )
            },
            secondaryDials = {
                SecondaryButtonStart()
                SecondaryButtonMenu(settings)
                SecondaryButtonScreenshot(angleDegrees = -120f, rotationMultiplier = 2f, settings = settings)
            },
        )
        return
    }

    BoxWithConstraints(modifier = modifier) {
        val halfW = maxWidth
        val dims = rememberPortraitSplitDimensions(settings = settings, halfWidthDp = halfW)
        val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
        val faceX =
            (halfW * 0.51f - dims.primarySize / 2f - marginShift)
                .coerceIn(0.dp, (halfW - dims.primarySize).coerceAtLeast(0.dp))

        Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = halfW * 0.40f - dims.buttonSize / 2f, y = 0.dp)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                icon = R.drawable.button_screenshot,
            )
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = halfW * 0.80f - dims.buttonSize / 2f, y = 0.dp)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_MENU),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
                icon = R.drawable.button_menu,
            )
            LemuroidControlFaceButtons(
                modifier =
                    Modifier
                        .offset(x = faceX, y = dims.buttonSize + dims.topGap)
                        .size(dims.primarySize)
                        .trackHudBounds(HudControlIds.RIGHT_FACE),
                rotationInDegrees = -30f,
                ids =
                    persistentListOf(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
                    ),
                idsForegrounds =
                    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "A") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "B") },
                    ),
            )
        }
    }
}
