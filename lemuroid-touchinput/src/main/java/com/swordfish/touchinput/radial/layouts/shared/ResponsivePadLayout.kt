package com.swordfish.touchinput.radial.layouts.shared

import android.content.res.Configuration
import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlin.math.abs
import kotlin.math.sqrt

internal fun Dp.coerceInSafe(min: Dp, max: Dp): Dp {
    val safeMax = max.coerceAtLeast(0.dp)
    val safeMin = min.coerceAtMost(safeMax)
    return coerceIn(safeMin, safeMax)
}

internal data class ResponsivePadDimensions(
    val buttonSize: Dp,
    val primarySize: Dp,
    val rowWidth: Dp,
    val normScale: Float,
)

internal data class PortraitSplitDimensions(
    val buttonSize: Dp,
    val primarySize: Dp,
    val bottomOffset: Dp,
    val shoulderRowHeight: Dp,
    val topGap: Dp,
    val totalHeight: Dp,
)

@Composable
fun rememberIsPortraitScreen(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.orientation != Configuration.ORIENTATION_LANDSCAPE &&
        configuration.screenWidthDp <= configuration.screenHeightDp
}

@Composable
internal fun rememberPortraitSplitDimensions(
    settings: TouchControllerSettingsManager.Settings,
    halfWidthDp: Dp,
    basePrimaryDp: Float = 170f,
    baseButtonDp: Float = 60f,
    includeShoulders: Boolean = false,
): PortraitSplitDimensions {
    val normScale = rememberNormalizedPadScale(settings.scale)
    val configuration = LocalConfiguration.current
    val screenW = (halfWidthDp.value * 2f).coerceAtLeast(configuration.screenWidthDp.toFloat())
    val screenH = configuration.screenHeightDp.toFloat().coerceAtLeast(320f)
    val buttonSize = minOf(baseButtonDp * normScale, screenW * 0.175f).coerceAtLeast(36f).dp
    val primarySize = minOf(basePrimaryDp * normScale, (halfWidthDp.value - 10f).coerceAtLeast(100f)).dp
    val bottomInset = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY
    val bottomClearance = (screenH * 0.078f).coerceIn(28f, 68f).dp * normScale
    val bottomOffset = bottomInset + bottomClearance
    val topGap = (screenH * 0.033f).coerceIn(14f, 29f).dp * normScale
    val shoulderGap = (screenH * 0.014f).coerceIn(6f, 12f).dp * normScale
    val shoulderRowHeight = if (includeShoulders) buttonSize + shoulderGap else 0.dp
    val totalHeight = bottomOffset + primarySize + topGap + shoulderRowHeight + buttonSize
    return PortraitSplitDimensions(
        buttonSize = buttonSize,
        primarySize = primarySize,
        bottomOffset = bottomOffset,
        shoulderRowHeight = shoulderRowHeight,
        topGap = topGap,
        totalHeight = totalHeight,
    )
}

internal data class LandscapeSideDimensions(
    val sideWidth: Dp,
    val screenWidth: Dp,
    val containerHeight: Dp,
    val buttonSize: Dp,
    val primarySize: Dp,
    val topOffset: Dp,
    val bottomOffset: Dp,
    val normScale: Float,
)

@Composable
internal fun rememberLandscapeSideDimensions(
    settings: TouchControllerSettingsManager.Settings,
    basePrimaryDp: Float = 170f,
    baseButtonDp: Float = 56f,
    maxSideDp: Float = 174f,
): LandscapeSideDimensions {
    val normScale = rememberNormalizedPadScale(settings.scale)
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val view = LocalView.current
    val rootW = if (view.width > 0) with(density) { view.width.toDp().value } else 0f
    val rootH = if (view.height > 0) with(density) { view.height.toDp().value } else 0f
    val screenW = maxOf(configuration.screenWidthDp.toFloat(), rootW).coerceAtLeast(480f)
    val screenH = maxOf(configuration.screenHeightDp.toFloat(), rootH).coerceAtLeast(300f)
    val sideWidth = minOf(maxSideDp * normScale.coerceAtLeast(1f), screenW * 0.24f).dp
    val buttonSize = minOf(baseButtonDp * normScale, sideWidth.value * 0.36f, screenH * 0.16f).coerceAtLeast(36f).dp
    val primarySize =
        minOf(
            basePrimaryDp * normScale,
            (sideWidth.value - 2f).coerceAtLeast(110f),
            (screenH * 0.48f).coerceAtLeast(110f),
        ).dp
    val topOffset = (screenH * 0.025f).coerceIn(8f, 14f).dp
    val bottomOffset = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY * 0.5f
    return LandscapeSideDimensions(
        sideWidth = sideWidth,
        screenWidth = screenW.dp,
        containerHeight = screenH.dp,
        buttonSize = buttonSize,
        primarySize = primarySize,
        topOffset = topOffset,
        bottomOffset = bottomOffset,
        normScale = normScale,
    )
}

@Composable
internal fun PadKitScope.PortraitTwoButtonSplitLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    includeSelect: Boolean = true,
    includeShoulders: Boolean = false,
) {
    val isFfEnabled = LocalFastForwardEnabled.current
    BoxWithConstraints(modifier = modifier) {
        val halfW = maxWidth
        val dims =
            rememberPortraitSplitDimensions(
                settings = settings,
                halfWidthDp = halfW,
                includeShoulders = includeShoulders,
            )
        val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
        val dpadX =
            (halfW * 0.49f - dims.primarySize / 2f + marginShift)
                .coerceInSafe(0.dp, halfW - dims.primarySize)

        Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
            if (includeSelect) {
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
            } else {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .offset(x = halfW * 0.40f - dims.buttonSize / 2f, y = 0.dp)
                            .size(dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                    id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                    icon = R.drawable.button_fast_forward,
                    active = isFfEnabled,
                )
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .offset(x = halfW * 0.80f - dims.buttonSize / 2f, y = 0.dp)
                            .size(dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_START),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
                    icon = R.drawable.button_start,
                )
            }
            if (includeShoulders) {
                com.swordfish.touchinput.radial.controls.LemuroidShoulderButton(
                    modifier =
                        Modifier
                            .offset(
                                x = halfW * 0.24f - dims.buttonSize / 2f,
                                y = dims.buttonSize + dims.topGap,
                            )
                            .size(dims.buttonSize),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
                    label = "L",
                    isLeft = true,
                    inwardShiftFraction = 0.08f,
                    controlId = HudControlIds.BTN_L,
                )
            }
            LemuroidControlCross(
                modifier =
                    Modifier
                        .offset(x = dpadX, y = dims.buttonSize + dims.topGap + dims.shoulderRowHeight)
                        .size(dims.primarySize)
                        .trackHudBounds(HudControlIds.LEFT_DPAD),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
            )
        }
    }
}

@Composable
internal fun PadKitScope.PortraitTwoButtonSplitCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    includeShoulders: Boolean = false,
) {
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        val dims =
            rememberPortraitSplitDimensions(
                settings = settings,
                halfWidthDp = maxWidth / 2f,
                includeShoulders = includeShoulders,
            )
        Box(
            modifier =
                Modifier
                    .absolutePadding(
                        bottom = dims.bottomOffset + dims.primarySize + dims.shoulderRowHeight + dims.topGap,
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

@Composable
internal fun PadKitScope.PortraitTwoButtonSplitRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    faceIds: PersistentList<Id.Key>,
    faceForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
    faceRotationInDegrees: Float = -30f,
    includeSelect: Boolean = true,
    includeShoulders: Boolean = false,
) {
    BoxWithConstraints(modifier = modifier) {
        val halfW = maxWidth
        val dims =
            rememberPortraitSplitDimensions(
                settings = settings,
                halfWidthDp = halfW,
                includeShoulders = includeShoulders,
            )
        val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
        val faceX =
            (halfW * 0.51f - dims.primarySize / 2f - marginShift)
                .coerceInSafe(0.dp, halfW - dims.primarySize)
        val ssCenterFraction = if (includeSelect) 0.40f else 0.20f
        val menuCenterFraction = if (includeSelect) 0.80f else 0.60f

        Box(modifier = Modifier.size(halfW, dims.totalHeight)) {
            if (!LocalHideScreenshotButton.current) {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .offset(x = halfW * ssCenterFraction - dims.buttonSize / 2f, y = 0.dp)
                            .size(dims.buttonSize)
                            .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                    id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                    icon = R.drawable.button_screenshot,
                )
            }
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = halfW * menuCenterFraction - dims.buttonSize / 2f, y = 0.dp)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_MENU),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
                icon = R.drawable.button_menu,
            )
            if (includeShoulders) {
                com.swordfish.touchinput.radial.controls.LemuroidShoulderButton(
                    modifier =
                        Modifier
                            .offset(
                                x = halfW * 0.76f - dims.buttonSize / 2f,
                                y = dims.buttonSize + dims.topGap,
                            )
                            .size(dims.buttonSize),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
                    label = "R",
                    isLeft = false,
                    inwardShiftFraction = 0.08f,
                    controlId = HudControlIds.BTN_R,
                )
            }
            LemuroidControlFaceButtons(
                modifier =
                    Modifier
                        .offset(x = faceX, y = dims.buttonSize + dims.topGap + dims.shoulderRowHeight)
                        .size(dims.primarySize)
                        .trackHudBounds(HudControlIds.RIGHT_FACE),
                rotationInDegrees = faceRotationInDegrees,
                ids = faceIds,
                idsForegrounds = faceForegrounds,
            )
        }
    }
}

@Composable
internal fun PadKitScope.LandscapeTwoButtonSideLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    includeSelect: Boolean = true,
) {
    val isFfEnabled = LocalFastForwardEnabled.current
    val dims = rememberLandscapeSideDimensions(settings = settings)
    val sideW = dims.sideWidth
    val halfH = dims.containerHeight
    val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
    val dpadX =
        ((sideW - dims.primarySize) * 0.5f + marginShift)
            .coerceInSafe(0.dp, sideW - dims.primarySize)

    if (includeSelect) {
        val ffCenterY = maxOf(halfH * 0.097f, dims.topOffset + dims.buttonSize * 0.5f)
        val triRowCenterY =
            minOf(halfH * 0.296f, halfH - dims.primarySize - dims.buttonSize * 0.65f)
                .coerceAtLeast(ffCenterY + dims.buttonSize * 1.15f)
        val dpadY =
            (halfH * 0.653f - dims.primarySize / 2f - dims.bottomOffset)
                .coerceInSafe(triRowCenterY + dims.buttonSize * 0.5f + 10.dp, halfH - dims.primarySize)
        val startCenterX = (sideW * 0.45f).coerceAtLeast(dims.buttonSize * 0.5f)
        val selectCenterX = (sideW * 0.80f).coerceAtMost(sideW - dims.buttonSize * 0.5f)
        val ffCenterX = (startCenterX + selectCenterX) * 0.5f

        Box(modifier = modifier.size(sideW, halfH)) {
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = ffCenterX - dims.buttonSize / 2f, y = ffCenterY - dims.buttonSize / 2f)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                icon = R.drawable.button_fast_forward,
                active = isFfEnabled,
            )
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = startCenterX - dims.buttonSize / 2f, y = triRowCenterY - dims.buttonSize / 2f)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_START),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
                icon = R.drawable.button_start,
            )
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = selectCenterX - dims.buttonSize / 2f, y = triRowCenterY - dims.buttonSize / 2f)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_SELECT),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
                icon = R.drawable.button_select,
            )
            LemuroidControlCross(
                modifier =
                    Modifier
                        .offset(x = dpadX, y = dpadY)
                        .size(dims.primarySize)
                        .trackHudBounds(HudControlIds.LEFT_DPAD),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
            )
        }
    } else {
        val utilityCenterX = (sideW * 0.68f).coerceInSafe(dims.buttonSize * 0.5f, sideW - dims.buttonSize * 0.5f)
        val ffCenterY = maxOf(halfH * 0.097f, dims.topOffset + dims.buttonSize * 0.5f)
        val startCenterY =
            minOf(halfH * 0.296f, halfH - dims.primarySize - dims.buttonSize * 0.65f)
                .coerceAtLeast(ffCenterY + dims.buttonSize * 1.35f)
        val dpadY =
            (halfH * 0.653f - dims.primarySize / 2f - dims.bottomOffset)
                .coerceInSafe(startCenterY + dims.buttonSize * 0.5f + 10.dp, halfH - dims.primarySize)

        Box(modifier = modifier.size(sideW, halfH)) {
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = utilityCenterX - dims.buttonSize / 2f, y = ffCenterY - dims.buttonSize / 2f)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                icon = R.drawable.button_fast_forward,
                active = isFfEnabled,
            )
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = utilityCenterX - dims.buttonSize / 2f, y = startCenterY - dims.buttonSize / 2f)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_START),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
                icon = R.drawable.button_start,
            )
            LemuroidControlCross(
                modifier =
                    Modifier
                        .offset(x = dpadX, y = dpadY)
                        .size(dims.primarySize)
                        .trackHudBounds(HudControlIds.LEFT_DPAD),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
            )
        }
    }
}

@Composable
internal fun PadKitScope.LandscapeTwoButtonSideRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    faceIds: PersistentList<Id.Key>,
    faceForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
    faceRotationInDegrees: Float = -30f,
) {
    val dims = rememberLandscapeSideDimensions(settings = settings)
    val sideW = dims.sideWidth
    val halfH = dims.containerHeight
    val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
    val faceX =
        ((sideW - dims.primarySize) * 0.5f - marginShift)
            .coerceInSafe(0.dp, sideW - dims.primarySize)
    val utilityCenterX = (sideW * 0.32f).coerceInSafe(dims.buttonSize * 0.5f, sideW - dims.buttonSize * 0.5f)
    val ssCenterY = maxOf(halfH * 0.097f, dims.topOffset + dims.buttonSize * 0.5f)
    val menuCenterY =
        minOf(halfH * 0.296f, halfH - dims.primarySize - dims.buttonSize * 0.65f)
            .coerceAtLeast(ssCenterY + dims.buttonSize * 1.35f)
    val faceY =
        (halfH * 0.653f - dims.primarySize / 2f - dims.bottomOffset)
            .coerceInSafe(menuCenterY + dims.buttonSize * 0.5f + 10.dp, halfH - dims.primarySize)

    Box(modifier = modifier.size(sideW, halfH)) {
        if (!LocalHideScreenshotButton.current) {
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = utilityCenterX - dims.buttonSize / 2f, y = ssCenterY - dims.buttonSize / 2f)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                icon = R.drawable.button_screenshot,
            )
        }
        LemuroidControlButton(
            modifier =
                Modifier
                    .offset(x = utilityCenterX - dims.buttonSize / 2f, y = menuCenterY - dims.buttonSize / 2f)
                    .size(dims.buttonSize)
                    .trackHudBounds(HudControlIds.BTN_MENU),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
            icon = R.drawable.button_menu,
        )
        LemuroidControlFaceButtons(
            modifier =
                Modifier
                    .offset(x = faceX, y = faceY)
                    .size(dims.primarySize)
                    .trackHudBounds(HudControlIds.RIGHT_FACE),
            rotationInDegrees = faceRotationInDegrees,
            ids = faceIds,
            idsForegrounds = faceForegrounds,
        )
    }
}

private data class LandscapeShoulderGeometry(
    val padY: Dp,
    val row1CenterY: Dp,
    val row2CenterY: Dp,
    val row3CenterY: Dp,
)

private fun computeLandscapeShoulderGeometry(dims: LandscapeSideDimensions): LandscapeShoulderGeometry {
    val row1CenterY = dims.topOffset + dims.buttonSize * 0.5f
    val minPadY = dims.topOffset + dims.buttonSize * 3f + 22.dp
    val bottomPad = (dims.containerHeight.value * 0.03f).coerceIn(10f, 14f).dp
    val padY =
        (dims.containerHeight - dims.primarySize - bottomPad - dims.bottomOffset)
            .coerceInSafe(minPadY, dims.containerHeight - dims.primarySize)
    val maxSafeRow3CenterY = (padY - 6.dp - dims.buttonSize * 0.5f).coerceAtLeast(row1CenterY)
    val row3CenterY =
        (padY - 10.dp - dims.buttonSize * 0.5f)
            .coerceInSafe(row1CenterY + dims.buttonSize * 2.15f, maxSafeRow3CenterY)
    val row2CenterY = (row1CenterY + row3CenterY) * 0.5f
    return LandscapeShoulderGeometry(
        padY = padY,
        row1CenterY = row1CenterY,
        row2CenterY = row2CenterY,
        row3CenterY = row3CenterY,
    )
}

@Composable
internal fun PadKitScope.LandscapeShoulderSideLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    includeSelect: Boolean = true,
) {
    val isFfEnabled = LocalFastForwardEnabled.current
    val dims = rememberLandscapeSideDimensions(settings = settings)
    val geo = computeLandscapeShoulderGeometry(dims)
    val sideW = dims.sideWidth
    val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
    val dpadX =
        ((sideW - dims.primarySize) * 0.5f + marginShift)
            .coerceInSafe(0.dp, sideW - dims.primarySize)
    val innerCenterX = (sideW * 0.72f).coerceInSafe(dims.buttonSize * 0.5f, sideW - dims.buttonSize * 0.5f)
    val outerCenterX = (sideW * 0.25f).coerceInSafe(dims.buttonSize * 0.5f, sideW - dims.buttonSize * 0.5f)

    Box(modifier = modifier.size(sideW, dims.containerHeight)) {
        LemuroidControlButton(
            modifier =
                Modifier
                    .offset(x = innerCenterX - dims.buttonSize / 2f, y = geo.row1CenterY - dims.buttonSize / 2f)
                    .size(dims.buttonSize)
                    .trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
            id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
            icon = R.drawable.button_fast_forward,
            active = isFfEnabled,
        )
        if (includeSelect) {
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = innerCenterX - dims.buttonSize / 2f, y = geo.row2CenterY - dims.buttonSize / 2f)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_SELECT),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
                icon = R.drawable.button_select,
            )
        }
        LemuroidControlButton(
            modifier =
                Modifier
                    .offset(
                        x = innerCenterX - dims.buttonSize / 2f,
                        y = (if (includeSelect) geo.row3CenterY else geo.row2CenterY) - dims.buttonSize / 2f,
                    )
                    .size(dims.buttonSize)
                    .trackHudBounds(HudControlIds.BTN_START),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
            icon = R.drawable.button_start,
        )
        com.swordfish.touchinput.radial.controls.LemuroidShoulderButton(
            modifier =
                Modifier
                    .offset(x = outerCenterX - dims.buttonSize / 2f, y = geo.row3CenterY - dims.buttonSize / 2f)
                    .size(dims.buttonSize),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
            label = "L",
            isLeft = true,
            controlId = HudControlIds.BTN_L,
        )
        LemuroidControlCross(
            modifier =
                Modifier
                    .offset(x = dpadX, y = geo.padY)
                    .size(dims.primarySize)
                    .trackHudBounds(HudControlIds.LEFT_DPAD),
            id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
        )
    }
}

@Composable
internal fun PadKitScope.LandscapeShoulderSideRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    faceIds: PersistentList<Id.Key>,
    faceForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
    faceRotationInDegrees: Float = 0f,
) {
    val dims = rememberLandscapeSideDimensions(settings = settings)
    val geo = computeLandscapeShoulderGeometry(dims)
    val sideW = dims.sideWidth
    val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f
    val faceX =
        ((sideW - dims.primarySize) * 0.5f - marginShift)
            .coerceInSafe(0.dp, sideW - dims.primarySize)
    val innerCenterX = (sideW * 0.28f).coerceInSafe(dims.buttonSize * 0.5f, sideW - dims.buttonSize * 0.5f)
    val outerCenterX = (sideW * 0.75f).coerceInSafe(dims.buttonSize * 0.5f, sideW - dims.buttonSize * 0.5f)

    Box(modifier = modifier.size(sideW, dims.containerHeight)) {
        if (!LocalHideScreenshotButton.current) {
            LemuroidControlButton(
                modifier =
                    Modifier
                        .offset(x = innerCenterX - dims.buttonSize / 2f, y = geo.row1CenterY - dims.buttonSize / 2f)
                        .size(dims.buttonSize)
                        .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                icon = R.drawable.button_screenshot,
            )
        }
        LemuroidControlButton(
            modifier =
                Modifier
                    .offset(x = innerCenterX - dims.buttonSize / 2f, y = geo.row2CenterY - dims.buttonSize / 2f)
                    .size(dims.buttonSize)
                    .trackHudBounds(HudControlIds.BTN_MENU),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
            icon = R.drawable.button_menu,
        )
        com.swordfish.touchinput.radial.controls.LemuroidShoulderButton(
            modifier =
                Modifier
                    .offset(x = outerCenterX - dims.buttonSize / 2f, y = geo.row3CenterY - dims.buttonSize / 2f)
                    .size(dims.buttonSize),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
            label = "R",
            isLeft = false,
            controlId = HudControlIds.BTN_R,
        )
        LemuroidControlFaceButtons(
            modifier =
                Modifier
                    .offset(x = faceX, y = geo.padY)
                    .size(dims.primarySize)
                    .trackHudBounds(HudControlIds.RIGHT_FACE),
            rotationInDegrees = faceRotationInDegrees,
            ids = faceIds,
            idsForegrounds = faceForegrounds,
        )
    }
}

@Composable
internal fun Modifier.compactSideControlPlacement(
    dims: LandscapeSideDimensions,
    centerXFromSideLeft: Dp,
    centerY: Dp,
    controlSize: Dp,
    controlId: String? = null,
): Modifier {
    val x = (centerXFromSideLeft - controlSize / 2f).coerceInSafe(0.dp, dims.sideWidth - controlSize)
    val y = (centerY - controlSize / 2f).coerceInSafe(0.dp, dims.containerHeight - controlSize)
    return this.offset(x = x, y = y).size(controlSize).let {
        if (controlId != null) it.trackHudBounds(controlId) else it
    }
}

@Composable
internal fun PadKitScope.LandscapeCompactShoulderSideLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isFfEnabled = LocalFastForwardEnabled.current
    val dims =
        rememberLandscapeSideDimensions(
            settings = settings,
            basePrimaryDp = 136f,
            baseButtonDp = 50f,
            maxSideDp = 148f,
        )
    val lSize = minOf(56f * dims.normScale, dims.sideWidth.value * 0.40f, dims.containerHeight.value * 0.18f).dp
    val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f

    Box(modifier = modifier.size(dims.sideWidth, dims.containerHeight)) {
        LemuroidControlButton(
            modifier =
                Modifier.compactSideControlPlacement(
                    dims = dims,
                    centerXFromSideLeft = dims.screenWidth * 0.04f,
                    centerY = dims.containerHeight * 0.10f,
                    controlSize = dims.buttonSize,
                    controlId = HudControlIds.BTN_FAST_FORWARD,
                ),
            id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
            icon = R.drawable.button_fast_forward,
            active = isFfEnabled,
        )
        LemuroidControlButton(
            modifier =
                Modifier.compactSideControlPlacement(
                    dims = dims,
                    centerXFromSideLeft = dims.screenWidth * 0.12f,
                    centerY = dims.containerHeight * 0.09f,
                    controlSize = dims.buttonSize,
                    controlId = HudControlIds.BTN_SELECT,
                ),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
            icon = R.drawable.button_select,
        )
        LemuroidControlButton(
            modifier =
                Modifier.compactSideControlPlacement(
                    dims = dims,
                    centerXFromSideLeft = dims.screenWidth * 0.12f,
                    centerY = dims.containerHeight * 0.28f,
                    controlSize = dims.buttonSize,
                    controlId = HudControlIds.BTN_START,
                ),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
            icon = R.drawable.button_start,
        )
        com.swordfish.touchinput.radial.controls.LemuroidShoulderButton(
            modifier =
                Modifier.compactSideControlPlacement(
                    dims = dims,
                    centerXFromSideLeft = dims.screenWidth * 0.07f,
                    centerY = dims.containerHeight * 0.45f,
                    controlSize = lSize,
                ),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
            label = "L",
            isLeft = true,
            controlId = HudControlIds.BTN_L,
        )
        LemuroidControlCross(
            modifier =
                Modifier.compactSideControlPlacement(
                    dims = dims,
                    centerXFromSideLeft = dims.screenWidth * 0.09f + marginShift,
                    centerY = dims.containerHeight * 0.78f - dims.bottomOffset,
                    controlSize = dims.primarySize,
                    controlId = HudControlIds.LEFT_DPAD,
                ),
            id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
        )
    }
}

@Composable
internal fun PadKitScope.LandscapeCompactShoulderSideRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    faceIds: PersistentList<Id.Key>,
    faceForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
    faceRotationInDegrees: Float = -30f,
) {
    val dims =
        rememberLandscapeSideDimensions(
            settings = settings,
            basePrimaryDp = 136f,
            baseButtonDp = 50f,
            maxSideDp = 148f,
        )
    val marginShift = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX * 0.5f

    Box(modifier = modifier.size(dims.sideWidth, dims.containerHeight)) {
        if (!LocalHideScreenshotButton.current) {
            LemuroidControlButton(
                modifier =
                    Modifier.compactSideControlPlacement(
                        dims = dims,
                        centerXFromSideLeft = dims.sideWidth - dims.screenWidth * 0.05f,
                        centerY = dims.containerHeight * 0.11f,
                        controlSize = dims.buttonSize,
                        controlId = HudControlIds.BTN_SCREENSHOT,
                    ),
                id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                icon = R.drawable.button_screenshot,
            )
        }
        LemuroidControlButton(
            modifier =
                Modifier.compactSideControlPlacement(
                    dims = dims,
                    centerXFromSideLeft = dims.sideWidth - dims.screenWidth * 0.12f,
                    centerY = dims.containerHeight * 0.24f,
                    controlSize = dims.buttonSize,
                    controlId = HudControlIds.BTN_MENU,
                ),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
            icon = R.drawable.button_menu,
        )
        com.swordfish.touchinput.radial.controls.LemuroidShoulderButton(
            modifier =
                Modifier.compactSideControlPlacement(
                    dims = dims,
                    centerXFromSideLeft = dims.sideWidth - dims.screenWidth * 0.08f,
                    centerY = dims.containerHeight * 0.43f,
                    controlSize = dims.buttonSize,
                ),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
            label = "R",
            isLeft = false,
            controlId = HudControlIds.BTN_R,
        )
        LemuroidControlFaceButtons(
            modifier =
                Modifier.compactSideControlPlacement(
                    dims = dims,
                    centerXFromSideLeft = dims.sideWidth - dims.screenWidth * 0.08f - marginShift,
                    centerY = dims.containerHeight * 0.78f - dims.bottomOffset,
                    controlSize = dims.primarySize,
                    controlId = HudControlIds.RIGHT_FACE,
                ),
            rotationInDegrees = faceRotationInDegrees,
            ids = faceIds,
            idsForegrounds = faceForegrounds,
        )
    }
}

internal data class TopRowPortraitDimensions(
    val buttonSize: Dp,
    val primarySize: Dp,
    val stickSize: Dp,
    val row1CenterY: Dp,
    val row2CenterY: Dp,
    val primaryCenterY: Dp,
    val stickCenterY: Dp,
    val totalHeight: Dp,
    val bottomInset: Dp,
)

@Composable
internal fun rememberTopRowPortraitDimensions(
    settings: TouchControllerSettingsManager.Settings,
    halfWidthDp: Dp,
    row1Count: Int,
    row2Count: Int = 0,
    hasLeftStick: Boolean = false,
): TopRowPortraitDimensions {
    val normScale = rememberNormalizedPadScale(settings.scale)
    val configuration = LocalConfiguration.current
    val halfW = halfWidthDp.value
    val screenW = (halfW * 2f).coerceAtLeast(configuration.screenWidthDp.toFloat())
    val screenH = configuration.screenHeightDp.toFloat().coerceAtLeast(320f)
    val s = screenW / 360f
    val hasR2 = row2Count > 0
    val maxBtnR1 = (screenW - 6f * (row1Count + 1)) / row1Count

    val rawBtn: Float
    val rawPrim: Float
    val rawStick: Float
    val rawRowGap: Float
    val rawStickGap: Float
    val rawBotClear: Float
    when {
        hasLeftStick && hasR2 -> {
            rawBtn = minOf(46f * s * normScale, 51f * normScale, maxBtnR1).coerceAtLeast(36f)
            rawPrim = minOf(146f * s * normScale, (halfW - 10f).coerceAtLeast(100f), 160f * normScale)
            rawStick = minOf(102f * s * normScale, rawPrim * 0.70f, 112f * normScale)
            rawRowGap = 2f * normScale
            rawStickGap = 3f * normScale
            rawBotClear = 5f * normScale
        }
        hasLeftStick -> {
            rawBtn = minOf(50f * s * normScale, 54f * normScale, maxBtnR1).coerceAtLeast(36f)
            rawPrim = minOf(152f * s * normScale, (halfW - 10f).coerceAtLeast(100f), 165f * normScale)
            rawStick = minOf(106f * s * normScale, rawPrim * 0.70f, 116f * normScale)
            rawRowGap = 5f * normScale
            rawStickGap = 4f * normScale
            rawBotClear = 6f * normScale
        }
        hasR2 -> {
            rawBtn = minOf(48f * s * normScale, 52f * normScale, maxBtnR1).coerceAtLeast(36f)
            rawPrim = minOf(162f * s * normScale, (halfW - 10f).coerceAtLeast(100f), 174f * normScale)
            rawStick = 0f
            rawRowGap = 4f * normScale
            rawStickGap = 0f
            rawBotClear = 12f * normScale
        }
        else -> {
            rawBtn = minOf(50f * s * normScale, 54f * normScale, maxBtnR1).coerceAtLeast(36f)
            rawPrim = minOf(162f * s * normScale, (halfW - 10f).coerceAtLeast(100f), 174f * normScale)
            rawStick = 0f
            rawRowGap = 6f * normScale
            rawStickGap = 0f
            rawBotClear = 24f * normScale
        }
    }

    val dpadCenterX = halfW * 0.49f
    val rawR1Y = rawBtn / 2f
    val rawR2Y = if (hasR2) rawR1Y + rawBtn + rawRowGap else rawR1Y
    val primR = rawPrim / 2f
    val btnR = rawBtn / 2f
    val minFromR1 = rawR1Y + btnR + primR + (if (hasR2) 2f else rawRowGap)
    val rawPrimY =
        if (hasR2) {
            val need = primR + btnR + 2f
            val outX = if (row2Count == 2) rawBtn * 0.58f + 4f else rawBtn * 0.56f + 4f
            val effDxOut = (abs(outX - dpadCenterX) - rawBtn * 0.18f).coerceAtLeast(0f)
            var minFromR2 = rawR2Y + sqrt((need * need - effDxOut * effDxOut).coerceAtLeast(0f))
            if (row2Count >= 4) {
                val inX = halfW - rawBtn * 0.56f - 2f
                val effDxIn = abs(inX - dpadCenterX)
                minFromR2 = maxOf(minFromR2, rawR2Y + sqrt((need * need - effDxIn * effDxIn).coerceAtLeast(0f)))
            }
            maxOf(minFromR1, minFromR2)
        } else {
            minFromR1
        }
    val rawStickY = if (hasLeftStick) rawPrimY + primR + rawStickGap + rawStick / 2f else rawPrimY
    val rawContentH = (if (hasLeftStick) rawStickY + rawStick / 2f else rawPrimY + primR) + rawBotClear
    val maxContentH = screenH * 0.56f
    val scaleFit = if (rawContentH > maxContentH) maxContentH / rawContentH else 1f
    val bottomInset = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY

    return TopRowPortraitDimensions(
        buttonSize = (rawBtn * scaleFit).dp,
        primarySize = (rawPrim * scaleFit).dp,
        stickSize = (rawStick * scaleFit).dp,
        row1CenterY = (rawR1Y * scaleFit).dp,
        row2CenterY = (rawR2Y * scaleFit).dp,
        primaryCenterY = (rawPrimY * scaleFit).dp,
        stickCenterY = (rawStickY * scaleFit).dp,
        totalHeight = (rawContentH * scaleFit).dp + bottomInset,
        bottomInset = bottomInset,
    )
}

@Composable
internal fun PadKitScope.TopRowPortraitStartCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    row1Count: Int = 5,
    row2Count: Int = 0,
    hasLeftStick: Boolean = false,
) {
    if (!rememberIsPortraitScreen()) return
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        val dims =
            rememberTopRowPortraitDimensions(
                settings = settings,
                halfWidthDp = maxWidth / 2f,
                row1Count = row1Count,
                row2Count = row2Count,
                hasLeftStick = hasLeftStick,
            )
        Box(
            modifier =
                Modifier
                    .absolutePadding(bottom = (dims.totalHeight - dims.buttonSize).coerceAtLeast(0.dp))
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
internal fun rememberNormalizedPadScale(scale: Float): Float =
    remember(scale) {
        val raw =
            lerp(
                TouchControllerSettingsManager.MIN_SCALE,
                TouchControllerSettingsManager.MAX_SCALE,
                scale,
            )
        val defaultRaw =
            lerp(
                TouchControllerSettingsManager.MIN_SCALE,
                TouchControllerSettingsManager.MAX_SCALE,
                TouchControllerSettingsManager.DEFAULT_SCALE,
            )
        raw / defaultRaw
    }

@Composable
internal fun ResponsivePadContainer(
    modifier: Modifier,
    settings: TouchControllerSettingsManager.Settings,
    horizontalSide: Int,
    desiredRowWidthDp: Dp,
    desiredPrimarySizeDp: Dp = 156.dp,
    desiredButtonSizeDp: Dp = 48.dp,
    extraBottomPaddingDp: Dp = 16.dp,
    maxButtonsInRow: Int = 3,
    isCenterFullWidthPortrait: Boolean = false,
    content: @Composable (ResponsivePadDimensions) -> Unit,
) {
    val normScale = rememberNormalizedPadScale(settings.scale)
    val themePadding = LocalLemuroidPadTheme.current.padding
    val leftMargin = if (horizontalSide < 0) TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX else 0.dp
    val rightMargin = if (horizontalSide > 0) TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX else 0.dp
    val bottomMargin =
        TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY + extraBottomPaddingDp * normScale

    BoxWithConstraints(
        modifier =
            modifier
                .absolutePadding(left = leftMargin, right = rightMargin, bottom = bottomMargin)
                .padding(themePadding),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val isPortraitCenter = isCenterFullWidthPortrait && constraints.hasBoundedWidth && maxWidth <= maxHeight
        val boundedHalfWidth =
            when {
                !constraints.hasBoundedWidth -> null
                isPortraitCenter -> maxWidth / 2f
                else -> maxWidth
            }

        val desiredRowWidth = desiredRowWidthDp * normScale
        val effectiveRowWidth =
            if (boundedHalfWidth != null) {
                minOf(desiredRowWidth, (boundedHalfWidth - 4.dp).coerceAtLeast(110.dp))
            } else {
                desiredRowWidth
            }

        val minGap = 6.dp
        val maxCircleForRow =
            ((effectiveRowWidth - minGap * (maxButtonsInRow - 1)) / maxButtonsInRow).coerceAtLeast(32.dp)
        val effectiveButtonSize = minOf(desiredButtonSizeDp * normScale, maxCircleForRow)
        val effectivePrimarySize =
            if (boundedHalfWidth != null) {
                minOf(desiredPrimarySizeDp * normScale, boundedHalfWidth)
            } else {
                desiredPrimarySizeDp * normScale
            }

        content(
            ResponsivePadDimensions(
                buttonSize = effectiveButtonSize,
                primarySize = effectivePrimarySize,
                rowWidth = effectiveRowWidth,
                normScale = normScale,
            ),
        )
    }
}
