package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.controls.LemuroidControlAnalog
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.controls.LemuroidShoulderButton
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.compactSideControlPlacement
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.layouts.shared.rememberLandscapeSideDimensions
import com.swordfish.touchinput.radial.layouts.shared.rememberNormalizedPadScale
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import com.swordfish.touchinput.radial.ui.LemuroidCrossForegroundAlternate
import com.swordfish.touchinput.radial.utils.n64FaceRotationDegrees
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private val N64_FACE_IDS =
    persistentListOf(
        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
        Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
        Id.Key(KeyEvent.KEYCODE_BUTTON_L2),
    )

private val N64_FACE_FOREGROUNDS =
    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "A") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidButtonForeground(pressed = it, label = "B") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_L2) to { LemuroidButtonForeground(pressed = it, label = "Z") },
    )

private data class N64PortraitDimensions(
    val totalHeight: Dp,
    val buttonSize: Dp,
    val primarySize: Dp,
    val stickSize: Dp,
    val cPadSize: Dp,
    val topRowCenterY: Dp,
    val primaryCenterY: Dp,
    val stickCenterY: Dp,
    val cPadCenterY: Dp,
    val ffCenterY: Dp,
)

@Composable
private fun rememberN64PortraitDimensions(
    settings: TouchControllerSettingsManager.Settings,
    halfWidthDp: Dp,
): N64PortraitDimensions {
    val normScale = rememberNormalizedPadScale(settings.scale)
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val view = LocalView.current
    val rootH = if (view.height > 0) with(density) { view.height.toDp().value } else 0f
    val screenH = maxOf(configuration.screenHeightDp.toFloat(), rootH).coerceAtLeast(360f)
    val halfW = halfWidthDp.value
    val screenW = (halfW * 2f).coerceAtLeast(configuration.screenWidthDp.toFloat())

    val rawBtn = minOf(60f * normScale, screenW * 0.17f).coerceAtLeast(36f)
    val rawPrim = minOf(154f * normScale, (halfW - 10f).coerceAtLeast(96f))
    val rawStick = minOf(142f * normScale, (halfW - 12f).coerceAtLeast(90f))
    val rawCPad = minOf(144f * normScale, (halfW - 12f).coerceAtLeast(90f))
    val rawTopPad = 4f * normScale
    val rawGap1 = (screenH * 0.010f).coerceIn(4f, 8f) * normScale
    val rawGap2 = (screenH * 0.010f).coerceIn(4f, 8f) * normScale
    val rawBotClear = (screenH * 0.012f).coerceIn(4f, 10f) * normScale
    val rawLower = maxOf(rawStick, rawCPad)
    val rawContentH = rawTopPad + rawBtn + rawGap1 + rawPrim + rawGap2 + rawLower + rawBotClear

    val maxContentH = screenH * 0.555f
    val scaleFit = if (rawContentH > maxContentH) maxContentH / rawContentH else 1f

    val buttonSize = (rawBtn * scaleFit).dp
    val primarySize = (rawPrim * scaleFit).dp
    val stickSize = (rawStick * scaleFit).dp
    val cPadSize = (rawCPad * scaleFit).dp
    val topPad = (rawTopPad * scaleFit).dp
    val gap1 = (rawGap1 * scaleFit).dp
    val gap2 = (rawGap2 * scaleFit).dp
    val lowerSize = (rawLower * scaleFit).dp
    val bottomInset = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY
    val totalHeight = (rawContentH * scaleFit).dp + bottomInset

    val topRowCenterY = topPad + buttonSize / 2f
    val primaryCenterY = topPad + buttonSize + gap1 + primarySize / 2f
    val lowerCenterY = topPad + buttonSize + gap1 + primarySize + gap2 + lowerSize / 2f
    val ffCenterY = (primaryCenterY + lowerCenterY) / 2f

    return N64PortraitDimensions(
        totalHeight = totalHeight,
        buttonSize = buttonSize,
        primarySize = primarySize,
        stickSize = stickSize,
        cPadSize = cPadSize,
        topRowCenterY = topRowCenterY,
        primaryCenterY = primaryCenterY,
        stickCenterY = lowerCenterY,
        cPadCenterY = lowerCenterY,
        ffCenterY = ffCenterY,
    )
}

private fun Modifier.n64PortraitPlacement(
    containerWidth: Dp,
    containerHeight: Dp,
    centerX: Dp,
    centerY: Dp,
    controlSize: Dp,
): Modifier {
    val x = (centerX - controlSize / 2f).coerceIn(0.dp, (containerWidth - controlSize).coerceAtLeast(0.dp))
    val y = (centerY - controlSize / 2f).coerceIn(0.dp, (containerHeight - controlSize).coerceAtLeast(0.dp))
    return this.absoluteOffset(x = x, y = y).size(controlSize)
}

@Composable
private fun rememberN64LandscapeDimensions(settings: TouchControllerSettingsManager.Settings) =
    rememberLandscapeSideDimensions(
        settings = settings,
        basePrimaryDp = 158.9f,
        baseButtonDp = 62.9f,
        maxSideDp = 186f,
    )

@Composable
fun PadKitScope.N64Left(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        BoxWithConstraints(modifier = modifier) {
            val halfW = maxWidth
            val dims = rememberN64PortraitDimensions(settings = settings, halfWidthDp = halfW)
            val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f

            Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
                LemuroidShoulderButton(
                    modifier =
                        Modifier
                            .n64PortraitPlacement(halfW, dims.totalHeight, halfW * 0.1852f, dims.topRowCenterY, dims.buttonSize),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
                    label = "L",
                    isLeft = true,
                    widthScale = 1.32f,
                    heightScale = 0.80f,
                    inwardShiftFraction = 0.10f,
                    controlId = HudControlIds.BTN_L,
                )
                if (!LocalHideScreenshotButton.current) {
                    LemuroidControlButton(
                        modifier =
                            Modifier
                                .n64PortraitPlacement(halfW, dims.totalHeight, halfW * 0.5926f, dims.topRowCenterY, dims.buttonSize)
                                .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                        icon = R.drawable.button_screenshot,
                    )
                }
                LemuroidControlCross(
                    modifier =
                        Modifier
                            .n64PortraitPlacement(halfW, dims.totalHeight, halfW * 0.3978f + marginShift, dims.primaryCenterY, dims.primarySize)
                            .trackHudBounds(HudControlIds.LEFT_DPAD),
                    id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
                )
                LemuroidControlAnalog(
                    modifier =
                        Modifier
                            .n64PortraitPlacement(halfW, dims.totalHeight, halfW * 0.3888f + marginShift, dims.stickCenterY, dims.stickSize)
                            .trackHudBounds(HudControlIds.LEFT_ANALOG),
                    id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK),
                    analogPressId = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBL),
                )
            }
        }
    } else {
        val isFfEnabled = LocalFastForwardEnabled.current
        val dims = rememberN64LandscapeDimensions(settings)
        val stickSize = minOf(109.3f * dims.normScale, dims.sideWidth.value - 4f, dims.containerHeight.value * 0.35f).dp
        val dpadSize = minOf(157.8f * dims.normScale, dims.sideWidth.value - 2f, dims.containerHeight.value * 0.48f).dp
        val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f

        Box(modifier = modifier.size(dims.sideWidth, dims.containerHeight)) {
            LemuroidShoulderButton(
                modifier =
                    Modifier.compactSideControlPlacement(
                        dims = dims,
                        centerXFromSideLeft = dims.screenWidth * 0.0646f,
                        centerY = dims.containerHeight * 0.1435f,
                        controlSize = dims.buttonSize,
                    ),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
                label = "L",
                isLeft = true,
                widthScale = 1.26f,
                heightScale = 0.80f,
                controlId = HudControlIds.BTN_L,
            )
            LemuroidControlButton(
                modifier =
                    Modifier.compactSideControlPlacement(
                        dims = dims,
                        centerXFromSideLeft = dims.screenWidth * 0.1563f,
                        centerY = dims.containerHeight * 0.0926f,
                        controlSize = dims.buttonSize,
                        controlId = HudControlIds.BTN_START,
                    ),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
                icon = R.drawable.button_start,
            )
            LemuroidControlCross(
                modifier =
                    Modifier.compactSideControlPlacement(
                        dims = dims,
                        centerXFromSideLeft = dims.screenWidth * 0.1104f + marginShift,
                        centerY = dims.containerHeight * 0.4491f - dims.bottomOffset,
                        controlSize = dpadSize,
                        controlId = HudControlIds.LEFT_DPAD,
                    ),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
            )
            LemuroidControlButton(
                modifier =
                    Modifier.compactSideControlPlacement(
                        dims = dims,
                        centerXFromSideLeft = dims.screenWidth * 0.0417f,
                        centerY = dims.containerHeight * 0.7037f - dims.bottomOffset,
                        controlSize = dims.buttonSize,
                        controlId = HudControlIds.BTN_FAST_FORWARD,
                    ),
                id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                icon = R.drawable.button_fast_forward,
                active = isFfEnabled,
            )
            LemuroidControlAnalog(
                modifier =
                    Modifier.compactSideControlPlacement(
                        dims = dims,
                        centerXFromSideLeft = dims.screenWidth * 0.1333f + marginShift,
                        centerY = dims.containerHeight * 0.8565f - dims.bottomOffset,
                        controlSize = stickSize,
                        controlId = HudControlIds.LEFT_ANALOG,
                    ),
                id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK),
                analogPressId = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBL),
            )
        }
    }
}

@Composable
fun PadKitScope.N64Center(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        val isFfEnabled = LocalFastForwardEnabled.current
        BoxWithConstraints(modifier = modifier) {
            val fullW = maxWidth
            val dims = rememberN64PortraitDimensions(settings = settings, halfWidthDp = fullW / 2f)

            Box(modifier = Modifier.size(fullW, dims.totalHeight)) {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .n64PortraitPlacement(fullW, dims.totalHeight, fullW * 0.50f, dims.topRowCenterY, dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_START),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
                    icon = R.drawable.button_start,
                )
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .n64PortraitPlacement(fullW, dims.totalHeight, fullW * 0.50f, dims.ffCenterY, dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                    id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                    icon = R.drawable.button_fast_forward,
                    active = isFfEnabled,
                )
            }
        }
    } else {
        val dims = rememberN64LandscapeDimensions(settings)
        val topPad = (dims.containerHeight * 0.0926f - dims.buttonSize / 2f).coerceAtLeast(4.dp)

        Box(
            modifier = modifier.fillMaxWidth().height(dims.containerHeight),
            contentAlignment = Alignment.TopCenter,
        ) {
            LemuroidControlButton(
                modifier =
                    Modifier
                        .padding(top = topPad)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_MENU),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
                icon = R.drawable.button_menu,
            )
        }
    }
}

@Composable
fun PadKitScope.N64Right(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        BoxWithConstraints(modifier = modifier) {
            val halfW = maxWidth
            val dims = rememberN64PortraitDimensions(settings = settings, halfWidthDp = halfW)
            val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f

            Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .n64PortraitPlacement(halfW, dims.totalHeight, halfW * 0.4074f, dims.topRowCenterY, dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_MENU),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
                    icon = R.drawable.button_menu,
                )
                LemuroidShoulderButton(
                    modifier =
                        Modifier
                            .n64PortraitPlacement(halfW, dims.totalHeight, halfW * 0.8148f, dims.topRowCenterY, dims.buttonSize),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
                    label = "R",
                    isLeft = false,
                    widthScale = 1.32f,
                    heightScale = 0.80f,
                    inwardShiftFraction = 0.10f,
                    controlId = HudControlIds.BTN_R,
                )
                LemuroidControlFaceButtons(
                    modifier =
                        Modifier
                            .n64PortraitPlacement(
                                halfW,
                                dims.totalHeight,
                                halfW * 0.6022f - marginShift,
                                dims.primaryCenterY,
                                dims.primarySize,
                            )
                            .trackHudBounds(HudControlIds.RIGHT_FACE),
                    rotationInDegrees = n64FaceRotationDegrees(settings.rotation),
                    ids = N64_FACE_IDS,
                    idsForegrounds = N64_FACE_FOREGROUNDS,
                )
                LemuroidControlCross(
                    modifier =
                        Modifier
                            .n64PortraitPlacement(halfW, dims.totalHeight, halfW * 0.6112f - marginShift, dims.cPadCenterY, dims.cPadSize)
                            .trackHudBounds(HudControlIds.RIGHT_C_PAD),
                    id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK),
                    allowDiagonals = false,
                    foreground = { LemuroidCrossForegroundAlternate(it) },
                )
            }
        }
    } else {
        val dims = rememberN64LandscapeDimensions(settings)
        val cPadSize = minOf(119.2f * dims.normScale, dims.sideWidth.value - 4f, dims.containerHeight.value * 0.36f).dp
        val faceSize = minOf(159.9f * dims.normScale, dims.sideWidth.value - 2f, dims.containerHeight.value * 0.48f).dp
        val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f

        Box(modifier = modifier.size(dims.sideWidth, dims.containerHeight)) {
            if (!LocalHideScreenshotButton.current) {
                LemuroidControlButton(
                    modifier =
                        Modifier.compactSideControlPlacement(
                            dims = dims,
                            centerXFromSideLeft = dims.sideWidth - dims.screenWidth * 0.1562f,
                            centerY = dims.containerHeight * 0.0926f,
                            controlSize = dims.buttonSize,
                            controlId = HudControlIds.BTN_SCREENSHOT,
                        ),
                    id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                    icon = R.drawable.button_screenshot,
                )
            }
            LemuroidShoulderButton(
                modifier =
                    Modifier.compactSideControlPlacement(
                        dims = dims,
                        centerXFromSideLeft = dims.sideWidth - dims.screenWidth * 0.0646f,
                        centerY = dims.containerHeight * 0.1435f,
                        controlSize = dims.buttonSize,
                    ),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
                label = "R",
                isLeft = false,
                widthScale = 1.26f,
                heightScale = 0.80f,
                controlId = HudControlIds.BTN_R,
            )
            LemuroidControlFaceButtons(
                modifier =
                    Modifier.compactSideControlPlacement(
                        dims = dims,
                        centerXFromSideLeft = dims.sideWidth - dims.screenWidth * 0.1104f - marginShift,
                        centerY = dims.containerHeight * 0.4491f - 5.dp - dims.bottomOffset,
                        controlSize = faceSize,
                        controlId = HudControlIds.RIGHT_FACE,
                    ),
                rotationInDegrees = n64FaceRotationDegrees(settings.rotation),
                ids = N64_FACE_IDS,
                idsForegrounds = N64_FACE_FOREGROUNDS,
            )
            LemuroidControlCross(
                modifier =
                    Modifier.compactSideControlPlacement(
                        dims = dims,
                        centerXFromSideLeft = dims.sideWidth - dims.screenWidth * 0.1104f - marginShift,
                        centerY = dims.containerHeight * 0.8398f - dims.bottomOffset,
                        controlSize = cPadSize,
                        controlId = HudControlIds.RIGHT_C_PAD,
                    ),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK),
                allowDiagonals = false,
                foreground = { LemuroidCrossForegroundAlternate(it) },
            )
        }
    }
}
