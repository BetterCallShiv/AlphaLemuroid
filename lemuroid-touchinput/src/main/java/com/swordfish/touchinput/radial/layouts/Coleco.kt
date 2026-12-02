package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalColecoKeypadVisible
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.ResponsivePadContainer
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.GlassSurface
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private val COLECO_TOP_GAP = 16.dp
private val COLECO_BOTTOM_PADDING = 28.dp
private val COLECO_PRIMARY_SIZE = 148.dp
private val COLECO_BUTTON_SIZE = 48.dp
private val COLECO_KEYPAD_WIDTH = 140.dp
private val COLECO_KEYPAD_HEIGHT = 182.dp

private val COLECO_KEYPAD_ROWS =
    listOf(
        listOf(
            "1" to KeyEvent.KEYCODE_BUTTON_Y,
            "2" to KeyEvent.KEYCODE_BUTTON_X,
            "3" to KeyEvent.KEYCODE_BUTTON_L1,
        ),
        listOf(
            "4" to KeyEvent.KEYCODE_BUTTON_R1,
            "5" to KeyEvent.KEYCODE_BUTTON_L2,
            "6" to KeyEvent.KEYCODE_BUTTON_R2,
        ),
        listOf(
            "7" to KeyEvent.KEYCODE_BUTTON_THUMBL,
            "8" to KeyEvent.KEYCODE_BUTTON_THUMBR,
            "9" to ComposeTouchLayouts.VIRTUAL_KEY_COLECO_9,
        ),
        listOf(
            "*" to KeyEvent.KEYCODE_BUTTON_START,
            "0" to ComposeTouchLayouts.VIRTUAL_KEY_COLECO_0,
            "#" to KeyEvent.KEYCODE_BUTTON_SELECT,
        ),
    )

@Composable
fun PadKitScope.ColecoLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isFfEnabled = LocalFastForwardEnabled.current

    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = -1,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = COLECO_PRIMARY_SIZE,
        desiredButtonSizeDp = COLECO_BUTTON_SIZE,
        extraBottomPaddingDp = COLECO_BOTTOM_PADDING,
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
                        label = "#",
                    )
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                        id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                        icon = R.drawable.button_fast_forward,
                        active = isFfEnabled,
                    )
                }
            }
            Spacer(modifier = Modifier.height(COLECO_TOP_GAP * dims.normScale))
            LemuroidControlCross(
                modifier = Modifier.size(dims.primarySize).aspectRatio(1f).trackHudBounds(HudControlIds.LEFT_DPAD),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
            )
        }
    }
}

@Composable
fun PadKitScope.ColecoCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isKeypadVisible = LocalColecoKeypadVisible.current
    val isPortrait = rememberIsPortraitScreen()

    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 0,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = COLECO_PRIMARY_SIZE,
        desiredButtonSizeDp = COLECO_BUTTON_SIZE,
        extraBottomPaddingDp = COLECO_BOTTOM_PADDING,
        maxButtonsInRow = 2,
        isCenterFullWidthPortrait = true,
    ) { dims ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isKeypadVisible) {
                ColecoKeypadPanel(
                    modifier =
                        Modifier
                            .size(
                                width = COLECO_KEYPAD_WIDTH * dims.normScale,
                                height = COLECO_KEYPAD_HEIGHT * dims.normScale,
                            )
                            .trackHudBounds(HudControlIds.COLECO_KEYPAD),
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
                    id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_COLECO_KEYPAD_TOGGLE),
                    label = "123",
                    active = isKeypadVisible,
                )
                Spacer(modifier = Modifier.height(COLECO_TOP_GAP * dims.normScale))
                Box(
                    modifier = Modifier.height(dims.primarySize),
                    contentAlignment = Alignment.BottomCenter,
                ) {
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
                        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_COLECO_KEYPAD_TOGGLE),
                        label = "123",
                        active = isKeypadVisible,
                    )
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

@Composable
fun PadKitScope.ColecoRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 1,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = COLECO_PRIMARY_SIZE,
        desiredButtonSizeDp = COLECO_BUTTON_SIZE,
        extraBottomPaddingDp = COLECO_BOTTOM_PADDING,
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
                        label = "*",
                    )
                }
            }
            Spacer(modifier = Modifier.height(COLECO_TOP_GAP * dims.normScale))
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
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "R") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "L") },
                    ),
            )
        }
    }
}

@Composable
fun PadKitScope.ColecoKeypadPanel(modifier: Modifier = Modifier) {
    val theme = LocalLemuroidPadTheme.current
    GlassSurface(
        modifier = modifier,
        cornerRadius = 16.dp,
        fillColor =
            if (theme.isOutlineOrGlass) {
                theme.compositeFill(false)
            } else {
                Color.Black.copy(alpha = 0.28f * theme.opacity.coerceIn(0f, 1f))
            },
        fillGradient = theme.compositeFillGradient(false),
        borderColor = theme.compositeBorder(false),
        borderGradient = theme.compositeBorderGradient(false),
        borderWidth = theme.level2BorderWidth,
        shadowColor = theme.level2Shadow,
        shadowWidth = theme.level2ShadowWidth,
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val panelPadding = (maxWidth * 0.03f).coerceIn(3.dp, 8.dp)
            val gridGap = (maxWidth * 0.02f).coerceIn(2.dp, 5.dp)
            val availWidth = (maxWidth - panelPadding * 2 - gridGap * 2).coerceAtLeast(36.dp)
            val availHeight = (maxHeight - panelPadding * 2 - gridGap * 3).coerceAtLeast(48.dp)
            val cellSize = minOf(availWidth / 3f, availHeight / 4f).coerceAtLeast(12.dp)

            Column(
                modifier = Modifier.padding(panelPadding),
                verticalArrangement = Arrangement.spacedBy(gridGap, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                COLECO_KEYPAD_ROWS.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gridGap, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        row.forEach { (label, keyCode) ->
                            LemuroidControlButton(
                                modifier = Modifier.size(cellSize),
                                id = Id.Key(keyCode),
                                label = label,
                            )
                        }
                    }
                }
            }
        }
    }
}
