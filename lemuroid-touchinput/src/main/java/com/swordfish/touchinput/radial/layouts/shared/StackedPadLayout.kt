package com.swordfish.touchinput.radial.layouts.shared

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import com.swordfish.touchinput.radial.controls.LemuroidShoulderButton
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlin.math.sqrt

internal enum class StackedPadStyle(
    val dialCount: Int,
    val portraitRows: Int,
    val landscapeRows: Int,
) {
    TWO_DIALS(dialCount = 2, portraitRows = 1, landscapeRows = 1),
    TWO_DIALS_EXTRA_ROW(dialCount = 2, portraitRows = 2, landscapeRows = 1),
    ONE_DIAL(dialCount = 1, portraitRows = 2, landscapeRows = 2),
}

internal data class StackedPadDimensions(
    val width: Dp,
    val height: Dp,
    val isPortrait: Boolean,
    val buttonSize: Dp,
    val dialSize: Dp,
    val outerX: Dp,
    val middleX: Dp,
    val innerX: Dp,
    val notchX: Dp,
    val dialX: Dp,
    val topRowY: Dp,
    val secondRowY: Dp,
    val upperDialY: Dp,
    val lowerDialY: Dp,
) {
    val notchY: Dp
        get() = (upperDialY + lowerDialY) / 2f

    fun mirrored(): StackedPadDimensions =
        copy(
            outerX = width - outerX,
            middleX = width - middleX,
            innerX = width - innerX,
            notchX = width - notchX,
            dialX = width - dialX,
        )

    fun placement(
        centerX: Dp,
        centerY: Dp,
        size: Dp,
    ): Modifier {
        val x = (centerX - size / 2f).coerceIn(0.dp, (width - size).coerceAtLeast(0.dp))
        val y = (centerY - size / 2f).coerceIn(0.dp, (height - size).coerceAtLeast(0.dp))
        return Modifier.offset(x = x, y = y).size(size)
    }
}

@Composable
private fun rememberStackedPortraitDimensions(
    settings: TouchControllerSettingsManager.Settings,
    style: StackedPadStyle,
    halfWidth: Dp,
    containerWidth: Dp,
): StackedPadDimensions {
    val normScale = rememberNormalizedPadScale(settings.scale)
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val view = LocalView.current
    val rootH = if (view.height > 0) with(density) { view.height.toDp().value } else 0f
    val screenH = maxOf(configuration.screenHeightDp.toFloat(), rootH).coerceAtLeast(360f)
    val halfW = halfWidth.value
    val hasTwoDials = style.dialCount == 2

    val button = minOf(62.9f * normScale, halfW * 0.32f).coerceAtLeast(36f)
    val gap = (screenH * 0.014f).coerceIn(6f, 12f)
    val topPadding = 6f
    val bottomClearance =
        if (hasTwoDials) {
            (screenH * 0.03f).coerceIn(12f, 28f)
        } else {
            (screenH * 0.078f).coerceIn(28f, 68f)
        }
    val fixedHeight = topPadding + style.portraitRows * (button + gap) + (style.dialCount - 1) * gap + bottomClearance
    val baseDial = if (hasTwoDials) 150f else 160f
    val dial =
        minOf(
            baseDial * normScale,
            halfW - button / 2f - 4f,
            (screenH * 0.62f - fixedHeight) / style.dialCount,
        ).coerceAtLeast(90f)
    val contentHeight = fixedHeight + style.dialCount * dial
    val bottomInset =
        minOf(
            TouchControllerSettingsManager.MAX_MARGINS * settings.marginY,
            (screenH * 0.88f - contentHeight).coerceAtLeast(0f),
        )

    val height = contentHeight + bottomInset
    val lowerDialY = height - bottomInset - bottomClearance - dial / 2f
    val upperDialY = if (hasTwoDials) lowerDialY - dial - gap else lowerDialY
    val secondRowY = upperDialY - dial / 2f - gap - button / 2f
    val topRowY = secondRowY - (style.portraitRows - 1) * (button + gap)

    val marginShift = TouchControllerSettingsManager.MAX_MARGINS * settings.marginX * 0.5f
    val minDialX = dial / 2f
    val maxDialX = (halfW - button / 2f - dial / 2f).coerceAtLeast(minDialX)
    val dialX = (halfW * 0.3978f + marginShift).coerceIn(minDialX, maxDialX)

    return StackedPadDimensions(
        width = containerWidth,
        height = height.dp,
        isPortrait = true,
        buttonSize = button.dp,
        dialSize = dial.dp,
        outerX = halfWidth * 0.1852f,
        middleX = halfWidth * 0.5926f,
        innerX = halfWidth,
        notchX = halfWidth,
        dialX = dialX.dp,
        topRowY = topRowY.dp,
        secondRowY = secondRowY.dp,
        upperDialY = upperDialY.dp,
        lowerDialY = lowerDialY.dp,
    )
}

@Composable
private fun rememberStackedLandscapeDimensions(
    settings: TouchControllerSettingsManager.Settings,
    style: StackedPadStyle,
): StackedPadDimensions {
    val side =
        rememberLandscapeSideDimensions(
            settings = settings,
            basePrimaryDp = 150f,
            baseButtonDp = 56f,
            maxSideDp = 186f,
        )
    val sideW = side.sideWidth.value
    val sideH = side.containerHeight.value
    val top = side.topOffset.value
    val gap = 6f
    val hasTwoDials = style.dialCount == 2
    val bottomClearance = if (hasTwoDials) 8f else 14f

    val button = minOf(side.buttonSize.value, sideW * 0.315f)
    val fixedHeight = top + style.landscapeRows * (button + gap) + (style.dialCount - 1) * gap + bottomClearance
    val dial =
        minOf(
            150f * side.normScale,
            sideW - 4f,
            (sideH - fixedHeight) / style.dialCount,
        ).coerceAtLeast(80f)
    val spareHeight = (sideH - fixedHeight - style.dialCount * dial).coerceAtLeast(0f)
    val lift = minOf(side.bottomOffset.value, spareHeight)

    val lowerDialY = sideH - bottomClearance - lift - dial / 2f
    val upperDialY = if (hasTwoDials) lowerDialY - dial - gap else lowerDialY
    val topRowY = top + button / 2f
    val secondRowY =
        if (style.landscapeRows == 2) {
            lowerDialY - dial / 2f - gap - button / 2f
        } else {
            topRowY
        }

    val reach = (dial + button) / 2f
    val rise = (lowerDialY - upperDialY) / 2f
    val notchShift = sqrt((reach * reach - rise * rise).coerceAtLeast(0f))
    val maxNotchX = sideW - button / 2f
    val marginShift = TouchControllerSettingsManager.MAX_MARGINS * settings.marginX * 0.5f
    val minDialX = dial / 2f + 2f
    val maxDialX = if (hasTwoDials) maxNotchX - notchShift else sideW - dial / 2f
    val dialX = (minDialX + marginShift).coerceIn(minDialX, maxDialX.coerceAtLeast(minDialX))

    return StackedPadDimensions(
        width = side.sideWidth,
        height = side.containerHeight,
        isPortrait = false,
        buttonSize = button.dp,
        dialSize = dial.dp,
        outerX = (button / 2f + 2f).dp,
        middleX = (sideW / 2f).dp,
        innerX = (sideW - button / 2f - 2f).dp,
        notchX = (dialX + notchShift).coerceAtMost(maxNotchX).dp,
        dialX = dialX.dp,
        topRowY = topRowY.dp,
        secondRowY = secondRowY.dp,
        upperDialY = upperDialY.dp,
        lowerDialY = lowerDialY.dp,
    )
}

@Composable
internal fun StackedPadSide(
    modifier: Modifier,
    settings: TouchControllerSettingsManager.Settings,
    style: StackedPadStyle,
    isLeft: Boolean,
    content: @Composable (StackedPadDimensions) -> Unit,
) {
    if (rememberIsPortraitScreen()) {
        BoxWithConstraints(modifier = modifier) {
            val dims =
                rememberStackedPortraitDimensions(
                    settings = settings,
                    style = style,
                    halfWidth = maxWidth,
                    containerWidth = maxWidth,
                )
            Box(modifier = Modifier.size(dims.width, dims.height)) {
                content(if (isLeft) dims else dims.mirrored())
            }
        }
    } else {
        val dims = rememberStackedLandscapeDimensions(settings = settings, style = style)
        Box(modifier = modifier.size(dims.width, dims.height)) {
            content(if (isLeft) dims else dims.mirrored())
        }
    }
}

@Composable
internal fun StackedPadPortraitCenter(
    modifier: Modifier,
    settings: TouchControllerSettingsManager.Settings,
    style: StackedPadStyle,
    content: @Composable (StackedPadDimensions) -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val dims =
            rememberStackedPortraitDimensions(
                settings = settings,
                style = style,
                halfWidth = maxWidth / 2f,
                containerWidth = maxWidth,
            )
        Box(modifier = Modifier.size(dims.width, dims.height)) {
            content(dims)
        }
    }
}

@Composable
internal fun PadKitScope.StackedPadButton(
    dims: StackedPadDimensions,
    centerX: Dp,
    centerY: Dp,
    controlId: String,
    keyCode: Int,
    label: String? = null,
    icon: Int? = null,
    active: Boolean = false,
) {
    LemuroidControlButton(
        modifier = dims.placement(centerX, centerY, dims.buttonSize).trackHudBounds(controlId),
        id = Id.Key(keyCode),
        label = label,
        icon = icon,
        active = active,
    )
}

@Composable
internal fun PadKitScope.StackedPadShoulder(
    dims: StackedPadDimensions,
    centerY: Dp,
    keyCode: Int,
    isLeft: Boolean,
) {
    LemuroidShoulderButton(
        modifier = dims.placement(dims.outerX, centerY, dims.buttonSize),
        id = Id.Key(keyCode),
        label = if (isLeft) "L" else "R",
        isLeft = isLeft,
        widthScale = if (dims.isPortrait) 1.32f else 1.16f,
        heightScale = 0.80f,
        inwardShiftFraction = if (dims.isPortrait) 0.10f else 0.06f,
        controlId = if (isLeft) HudControlIds.BTN_L else HudControlIds.BTN_R,
    )
}

@Composable
internal fun PadKitScope.StackedPadMenu(
    dims: StackedPadDimensions,
    centerX: Dp,
    centerY: Dp,
) {
    StackedPadButton(
        dims = dims,
        centerX = centerX,
        centerY = centerY,
        controlId = HudControlIds.BTN_MENU,
        keyCode = KeyEvent.KEYCODE_BUTTON_MODE,
        icon = R.drawable.button_menu,
    )
}

@Composable
internal fun PadKitScope.StackedPadFastForward(
    dims: StackedPadDimensions,
    centerX: Dp,
    centerY: Dp,
) {
    StackedPadButton(
        dims = dims,
        centerX = centerX,
        centerY = centerY,
        controlId = HudControlIds.BTN_FAST_FORWARD,
        keyCode = KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        icon = R.drawable.button_fast_forward,
        active = LocalFastForwardEnabled.current,
    )
}

@Composable
internal fun PadKitScope.StackedPadScreenshot(
    dims: StackedPadDimensions,
    centerX: Dp,
    centerY: Dp,
) {
    if (LocalHideScreenshotButton.current) return
    StackedPadButton(
        dims = dims,
        centerX = centerX,
        centerY = centerY,
        controlId = HudControlIds.BTN_SCREENSHOT,
        keyCode = ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT,
        icon = R.drawable.button_screenshot,
    )
}

@Composable
internal fun PadKitScope.StackedPadCenterColumn(dims: StackedPadDimensions) {
    StackedPadMenu(dims, dims.innerX, dims.upperDialY)
    StackedPadFastForward(dims, dims.innerX, dims.lowerDialY - 12.dp)
}

@Composable
internal fun PadKitScope.StackedPadCross(
    dims: StackedPadDimensions,
    centerY: Dp,
) {
    LemuroidControlCross(
        modifier = dims.placement(dims.dialX, centerY, dims.dialSize).trackHudBounds(HudControlIds.LEFT_DPAD),
        id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
    )
}

@Composable
internal fun PadKitScope.StackedPadLeftStick(
    dims: StackedPadDimensions,
    centerY: Dp,
) {
    LemuroidControlAnalog(
        modifier = dims.placement(dims.dialX, centerY, dims.dialSize).trackHudBounds(HudControlIds.LEFT_ANALOG),
        id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK),
    )
}

@Composable
internal fun PadKitScope.StackedPadRightStick(
    dims: StackedPadDimensions,
    centerY: Dp,
) {
    LemuroidControlAnalog(
        modifier = dims.placement(dims.dialX, centerY, dims.dialSize).trackHudBounds(HudControlIds.RIGHT_ANALOG),
        id = Id.ContinuousDirection(ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK),
    )
}
