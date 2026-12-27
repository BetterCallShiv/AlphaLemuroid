package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonMenu
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonScreenshot
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonStart
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.layouts.shared.rememberNormalizedPadScale
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private data class MSXPortraitDimensions(
    val buttonSize: Dp,
    val primarySize: Dp,
    val rowGap: Dp,
    val bottomOffset: Dp,
    val totalHeight: Dp,
)

@Composable
private fun rememberMSXPortraitDimensions(
    settings: TouchControllerSettingsManager.Settings,
    halfWidthDp: Dp,
    isKeyboardMap: Boolean,
): MSXPortraitDimensions {
    val normScale = rememberNormalizedPadScale(settings.scale)
    val configuration = LocalConfiguration.current
    val halfW = halfWidthDp.value
    val screenW = (halfW * 2f).coerceAtLeast(configuration.screenWidthDp.toFloat())
    val screenH = configuration.screenHeightDp.toFloat().coerceAtLeast(320f)
    val s = screenW / 360f
    val rowCount = if (isKeyboardMap) 4 else 5
    val maxBtnRow = (screenW - 6f * (rowCount + 1)) / rowCount

    val rawBtn: Float
    val rawPrim: Float
    val rawRowGap: Float
    val rawBotClear: Float
    if (isKeyboardMap) {
        rawBtn = minOf(46f * s * normScale, 50f * normScale, maxBtnRow).coerceAtLeast(36f)
        rawPrim = minOf(150f * s * normScale, (halfW - 12f).coerceAtLeast(100f), 162f * normScale)
        rawRowGap = 4f * normScale
        rawBotClear = 20f * normScale
    } else {
        rawBtn = minOf(50f * s * normScale, 54f * normScale, maxBtnRow).coerceAtLeast(36f)
        rawPrim = minOf(162f * s * normScale, (halfW - 10f).coerceAtLeast(100f), 174f * normScale)
        rawRowGap = 6f * normScale
        rawBotClear = 24f * normScale
    }

    val rawContentH = rawBtn + rawRowGap + rawPrim + rawBotClear
    val maxContentH = screenH * 0.56f
    val scaleFit = if (rawContentH > maxContentH) maxContentH / rawContentH else 1f
    val buttonSize = (rawBtn * scaleFit).dp
    val primarySize = (rawPrim * scaleFit).dp
    val rowGap = (rawRowGap * scaleFit).dp
    val bottomClearance = (rawBotClear * scaleFit).dp
    val bottomInset = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY
    val bottomOffset = bottomInset + bottomClearance
    val totalHeight = buttonSize + rowGap + primarySize + bottomOffset

    return MSXPortraitDimensions(
        buttonSize = buttonSize,
        primarySize = primarySize,
        rowGap = rowGap,
        bottomOffset = bottomOffset,
        totalHeight = totalHeight,
    )
}

@Composable
fun PadKitScope.MSXLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    isKeyboardMap: Boolean = false,
) {
    val isFfEnabled = LocalFastForwardEnabled.current
    if (rememberIsPortraitScreen()) {
        BoxWithConstraints(modifier = modifier) {
            val halfW = maxWidth
            val dims =
                rememberMSXPortraitDimensions(
                    settings = settings,
                    halfWidthDp = halfW,
                    isKeyboardMap = isKeyboardMap,
                )
            val maxBtnX = (halfW - dims.buttonSize).coerceAtLeast(0.dp)
            val kbX =
                (halfW * (if (isKeyboardMap) 0.25f else 0.20f) - dims.buttonSize / 2f)
                    .coerceIn(0.dp, maxBtnX)
            val ffX =
                (halfW * (if (isKeyboardMap) 0.75f else 0.60f) - dims.buttonSize / 2f)
                    .coerceIn(0.dp, maxBtnX)
            val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
            val dpadX =
                (halfW * 0.49f - dims.primarySize / 2f + marginShift)
                    .coerceIn(0.dp, (halfW - dims.primarySize).coerceAtLeast(0.dp))

            Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .absoluteOffset(x = kbX, y = 0.dp)
                            .size(dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_KEYBOARD),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
                    icon = R.drawable.button_keyboard,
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
                LemuroidControlCross(
                    modifier =
                        Modifier
                            .absoluteOffset(x = dpadX, y = dims.buttonSize + dims.rowGap)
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
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .radialPosition(if (isKeyboardMap) 120f else 60f)
                            .trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                    id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                    icon = R.drawable.button_fast_forward,
                    active = isFfEnabled,
                )
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .radialPosition(
                                -120f - 2f * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION,
                            )
                            .trackHudBounds(HudControlIds.BTN_KEYBOARD),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
                    icon = R.drawable.button_keyboard,
                )
            },
        )
    }
}

@Composable
fun PadKitScope.MSXRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    isKeyboardMap: Boolean = false,
) {
    val faceIds =
        persistentListOf(
            Id.Key(KeyEvent.KEYCODE_BUTTON_A),
            Id.Key(KeyEvent.KEYCODE_BUTTON_B),
            Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
            Id.Key(KeyEvent.KEYCODE_BUTTON_X),
        )
    val faceForegrounds =
        if (isKeyboardMap) {
            persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "RET") },
                Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "SPC") },
                Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidButtonForeground(pressed = it, label = "GRPH") },
                Id.Key(KeyEvent.KEYCODE_BUTTON_X) to { LemuroidButtonForeground(pressed = it, label = "CTRL") },
            )
        } else {
            persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "1") },
                Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "2") },
                Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidButtonForeground(pressed = it, label = "3") },
                Id.Key(KeyEvent.KEYCODE_BUTTON_X) to { LemuroidButtonForeground(pressed = it, label = "4") },
            )
        }

    if (rememberIsPortraitScreen()) {
        BoxWithConstraints(modifier = modifier) {
            val halfW = maxWidth
            val dims =
                rememberMSXPortraitDimensions(
                    settings = settings,
                    halfWidthDp = halfW,
                    isKeyboardMap = isKeyboardMap,
                )
            val maxBtnX = (halfW - dims.buttonSize).coerceAtLeast(0.dp)
            val ssX =
                (halfW * (if (isKeyboardMap) 0.25f else 0.40f) - dims.buttonSize / 2f)
                    .coerceIn(0.dp, maxBtnX)
            val menuX =
                (halfW * (if (isKeyboardMap) 0.75f else 0.80f) - dims.buttonSize / 2f)
                    .coerceIn(0.dp, maxBtnX)
            val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
            val faceX =
                (halfW * 0.51f - dims.primarySize / 2f - marginShift)
                    .coerceIn(0.dp, (halfW - dims.primarySize).coerceAtLeast(0.dp))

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
                LemuroidControlFaceButtons(
                    modifier =
                        Modifier
                            .absoluteOffset(x = faceX, y = dims.buttonSize + dims.rowGap)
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
                if (isKeyboardMap) {
                    if (LocalHideScreenshotButton.current) {
                        Box(modifier = Modifier.radialPosition(60f))
                    } else {
                        SecondaryButtonScreenshot(angleDegrees = 60f)
                    }
                } else {
                    SecondaryButtonScreenshot(angleDegrees = 120f)
                    SecondaryButtonStart(position = 0)
                }
                SecondaryButtonMenu(settings)
            },
        )
    }
}

@Composable
fun PadKitScope.MSXCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (!rememberIsPortraitScreen()) return
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        val dims =
            rememberMSXPortraitDimensions(
                settings = settings,
                halfWidthDp = maxWidth / 2f,
                isKeyboardMap = false,
            )
        Box(
            modifier =
                Modifier
                    .absolutePadding(
                        bottom = dims.bottomOffset + dims.primarySize + dims.rowGap,
                    )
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
