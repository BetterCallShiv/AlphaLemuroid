package com.swordfish.touchinput.radial.controls

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.radial.LocalBeanShoulderButtons
import com.swordfish.touchinput.radial.LocalComboPressedKeys
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.GlassSurfaceShape
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import gg.padkit.PadKitScope
import gg.padkit.controls.ControlButton
import gg.padkit.ids.Id
import gg.padkit.layouts.radial.secondarydials.LayoutRadialSecondaryDialsScope

context(PadKitScope)
@Composable
fun LemuroidControlButton(
    modifier: Modifier = Modifier,
    id: Id.Key,
    label: String? = null,
    icon: Int? = null,
    imageVector: ImageVector? = null,
    active: Boolean = false,
    shape: GlassSurfaceShape = GlassSurfaceShape.PILL,
    tiltDegrees: Float = 0f,
) {
    val theme = LocalLemuroidPadTheme.current
    val comboPressedKeys = LocalComboPressedKeys.current
    val controlModifier =
        if (tiltDegrees != 0f) {
            modifier.graphicsLayer { rotationZ = tiltDegrees }
        } else {
            modifier
        }
    ControlButton(
        modifier = controlModifier.padding(theme.padding),
        id = id,
        foreground = { pressState ->
            val pressedNow = pressState.value || active || id in comboPressedKeys
            val isPressed = rememberUpdatedState(pressedNow)
            LemuroidButtonForeground(
                pressed = isPressed,
                icon = icon,
                imageVector = imageVector,
                label = label,
                shape = shape,
                labelRotationDegrees = -tiltDegrees,
            )
        },
        background = {
            if (!theme.isGlass && !theme.isFlat) {
                LemuroidControlBackground(shape = shape)
            }
        },
    )
}

context(PadKitScope)
@Composable
fun LemuroidShoulderButton(
    modifier: Modifier = Modifier,
    id: Id.Key,
    label: String,
    isLeft: Boolean,
    widthScale: Float = 1.48f,
    heightScale: Float = 0.84f,
    tiltDegrees: Float = if (isLeft) -10f else 10f,
    inwardShiftFraction: Float = 0f,
    controlId: String? = null,
    flatOnly: Boolean = false,
) {
    val isFlat = LocalLemuroidPadTheme.current.isFlat
    val isBean = !flatOnly && LocalBeanShoulderButtons.current
    if (!isFlat && !isBean) {
        LemuroidControlButton(
            modifier = modifier.let { if (controlId != null) it.trackHudBounds(controlId) else it },
            id = id,
            label = label,
        )
        return
    }
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val baseSize = minOf(maxWidth, maxHeight)
        val shiftX = baseSize * (if (isLeft) inwardShiftFraction else -inwardShiftFraction)
        LemuroidControlButton(
            modifier =
                Modifier
                    .offset(x = shiftX)
                    .requiredSize(
                        width = baseSize * widthScale,
                        height = baseSize * if (isFlat && !isBean) minOf(heightScale, 0.80f) else heightScale,
                    )
                    .let { if (controlId != null) it.trackHudBounds(controlId) else it },
            id = id,
            label = label,
            shape = if (isBean) GlassSurfaceShape.BEAN else GlassSurfaceShape.RECTANGLE,
            tiltDegrees = if (isBean) tiltDegrees else 0f,
        )
    }
}

context(PadKitScope, LayoutRadialSecondaryDialsScope)
@Composable
fun LemuroidSecondaryShoulderButton(
    normalAngleDegrees: Float,
    beanAngleDegrees: Float,
    controlId: String,
    id: Id.Key,
    label: String,
    flatAngleDegrees: Float = beanAngleDegrees,
    flatWidthScale: Float = 1.36f,
    flatHeightScale: Float = 0.76f,
    flatOnly: Boolean = false,
    flatInwardShiftFraction: Float = if (flatOnly) 0f else 0.18f,
) {
    val isFlat = LocalLemuroidPadTheme.current.isFlat
    val isBean = !flatOnly && LocalBeanShoulderButtons.current
    if (!isFlat && !isBean) {
        LemuroidControlButton(
            modifier = Modifier.radialPosition(normalAngleDegrees).trackHudBounds(controlId),
            id = id,
            label = label,
        )
        return
    }
    val useFlatRect = isFlat && !isBean
    val angleDegrees = if (useFlatRect) flatAngleDegrees else beanAngleDegrees
    BoxWithConstraints(
        modifier = Modifier.radialPosition(angleDegrees),
        contentAlignment = Alignment.Center,
    ) {
        val dialSize = minOf(maxWidth, maxHeight)
        val shiftDirection =
            when {
                angleDegrees > 95f -> 1f
                angleDegrees < 85f -> -1f
                else -> 0f
            }
        val shiftX = if (useFlatRect) dialSize * flatInwardShiftFraction * shiftDirection else 0.dp
        LemuroidControlButton(
            modifier =
                Modifier
                    .offset(x = shiftX)
                    .requiredSize(
                        width = dialSize * if (useFlatRect) flatWidthScale else 1.54f,
                        height = dialSize * if (useFlatRect) flatHeightScale else 0.86f,
                    )
                    .trackHudBounds(controlId),
            id = id,
            label = label,
            shape = if (isBean) GlassSurfaceShape.BEAN else GlassSurfaceShape.RECTANGLE,
            tiltDegrees = if (isBean) 90f - beanAngleDegrees else 0f,
        )
    }
}
