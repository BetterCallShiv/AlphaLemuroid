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
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.LocalKeypadVisible
import com.swordfish.touchinput.radial.controls.LemuroidControlAnalog
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.ResponsivePadContainer
import com.swordfish.touchinput.radial.layouts.shared.TouchKeypadPanel
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private val ATARI5200_TOP_GAP = 16.dp
private val ATARI5200_BOTTOM_PADDING = 28.dp
private val ATARI5200_PRIMARY_SIZE = 148.dp
private val ATARI5200_BUTTON_SIZE = 48.dp
private val ATARI5200_KEYPAD_WIDTH = 140.dp
private val ATARI5200_KEYPAD_HEIGHT = 182.dp

private val ATARI5200_KEYPAD_ROWS =
    listOf(
        listOf(
            "1" to KeyEvent.KEYCODE_BUTTON_R2,
            "2" to ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_2,
            "3" to KeyEvent.KEYCODE_BUTTON_L2,
        ),
        listOf(
            "4" to ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_4,
            "5" to KeyEvent.KEYCODE_BUTTON_THUMBR,
            "6" to ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_6,
        ),
        listOf(
            "7" to KeyEvent.KEYCODE_BUTTON_THUMBL,
            "8" to ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_8,
            "9" to ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_9,
        ),
        listOf(
            "*" to KeyEvent.KEYCODE_BUTTON_Y,
            "0" to KeyEvent.KEYCODE_BUTTON_R1,
            "#" to KeyEvent.KEYCODE_BUTTON_X,
        ),
    )

@Composable
fun PadKitScope.Atari5200Left(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    useAnalogStick: Boolean = false,
) {
    val isFfEnabled = LocalFastForwardEnabled.current

    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = -1,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = ATARI5200_PRIMARY_SIZE,
        desiredButtonSizeDp = ATARI5200_BUTTON_SIZE,
        extraBottomPaddingDp = ATARI5200_BOTTOM_PADDING,
        maxButtonsInRow = 2,
    ) { dims ->
        val innerGap = 24.dp * dims.normScale
        val innerReserve = 28.dp * dims.normScale
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.width(dims.rowWidth),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier.padding(end = innerReserve),
                    horizontalArrangement = Arrangement.spacedBy(innerGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_SELECT),
                        id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
                        label = "II",
                    )
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                        id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                        icon = R.drawable.button_fast_forward,
                        active = isFfEnabled,
                    )
                }
            }
            Spacer(modifier = Modifier.height(ATARI5200_TOP_GAP * dims.normScale))
            if (useAnalogStick) {
                LemuroidControlAnalog(
                    modifier = Modifier.size(dims.primarySize).aspectRatio(1f).trackHudBounds(HudControlIds.LEFT_ANALOG),
                    id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK),
                    analogPressId = null,
                )
            } else {
                LemuroidControlCross(
                    modifier = Modifier.size(dims.primarySize).aspectRatio(1f).trackHudBounds(HudControlIds.LEFT_DPAD),
                    id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
                )
            }
        }
    }
}

@Composable
fun PadKitScope.Atari5200Center(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isKeypadVisible = LocalKeypadVisible.current
    val isPortrait = rememberIsPortraitScreen()

    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 0,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = ATARI5200_PRIMARY_SIZE,
        desiredButtonSizeDp = ATARI5200_BUTTON_SIZE,
        extraBottomPaddingDp = ATARI5200_BOTTOM_PADDING,
        maxButtonsInRow = 2,
        isCenterFullWidthPortrait = true,
    ) { dims ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isKeypadVisible) {
                Atari5200KeypadPanel(
                    modifier =
                        Modifier
                            .size(
                                width = ATARI5200_KEYPAD_WIDTH * dims.normScale,
                                height = ATARI5200_KEYPAD_HEIGHT * dims.normScale,
                            )
                            .trackHudBounds(HudControlIds.ATARI5200_KEYPAD),
                )
                Spacer(modifier = Modifier.height(8.dp * dims.normScale))
            }
            if (isPortrait) {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .size(dims.buttonSize)
                            .aspectRatio(1f)
                            .trackHudBounds(HudControlIds.BTN_KEYPAD_TOGGLE),
                    id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_KEYPAD_TOGGLE),
                    label = "123",
                    active = isKeypadVisible,
                )
                Spacer(modifier = Modifier.height(ATARI5200_TOP_GAP * dims.normScale))
                Box(
                    modifier = Modifier.height(dims.primarySize),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (!LocalHideScreenshotButton.current) {
                        LemuroidControlButton(
                            modifier =
                                Modifier
                                    .size(dims.buttonSize)
                                    .aspectRatio(1f)
                                    .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                            id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                            icon = R.drawable.button_screenshot,
                        )
                    }
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp * dims.normScale),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LemuroidControlButton(
                        modifier =
                            Modifier
                                .size(dims.buttonSize)
                                .aspectRatio(1f)
                                .trackHudBounds(HudControlIds.BTN_KEYPAD_TOGGLE),
                        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_KEYPAD_TOGGLE),
                        label = "123",
                        active = isKeypadVisible,
                    )
                    if (!LocalHideScreenshotButton.current) {
                        LemuroidControlButton(
                            modifier =
                                Modifier
                                    .size(dims.buttonSize)
                                    .aspectRatio(1f)
                                    .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                            id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                            icon = R.drawable.button_screenshot,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PadKitScope.Atari5200Right(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 1,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = ATARI5200_PRIMARY_SIZE,
        desiredButtonSizeDp = ATARI5200_BUTTON_SIZE,
        extraBottomPaddingDp = ATARI5200_BOTTOM_PADDING,
        maxButtonsInRow = 2,
    ) { dims ->
        val innerGap = 24.dp * dims.normScale
        val innerReserve = 28.dp * dims.normScale
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.width(dims.rowWidth),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    modifier = Modifier.padding(start = innerReserve),
                    horizontalArrangement = Arrangement.spacedBy(innerGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_MENU),
                        id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
                        icon = R.drawable.button_menu,
                    )
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_START),
                        id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
                        icon = R.drawable.button_start,
                    )
                }
            }
            Spacer(modifier = Modifier.height(ATARI5200_TOP_GAP * dims.normScale))
            LemuroidControlFaceButtons(
                modifier = Modifier.size(dims.primarySize).aspectRatio(1f).trackHudBounds(HudControlIds.RIGHT_FACE),
                rotationInDegrees = -30f,
                ids =
                    persistentListOf(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
                    ),
                idsForegrounds =
                    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "1") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "2") },
                    ),
            )
        }
    }
}

@Composable
fun PadKitScope.Atari5200KeypadPanel(modifier: Modifier = Modifier) {
    TouchKeypadPanel(
        rows = ATARI5200_KEYPAD_ROWS,
        modifier = modifier,
    )
}
