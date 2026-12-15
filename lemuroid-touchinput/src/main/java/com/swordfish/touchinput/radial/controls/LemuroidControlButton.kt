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
            if (!theme.isGlass) {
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
) {
    if (!LocalBeanShoulderButtons.current) {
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
                    .requiredSize(width = baseSize * widthScale, height = baseSize * heightScale)
                    .let { if (controlId != null) it.trackHudBounds(controlId) else it },
            id = id,
            label = label,
            shape = GlassSurfaceShape.BEAN,
            tiltDegrees = tiltDegrees,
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
) {
    if (!LocalBeanShoulderButtons.current) {
        LemuroidControlButton(
            modifier = Modifier.radialPosition(normalAngleDegrees).trackHudBounds(controlId),
            id = id,
            label = label,
        )
        return
    }
    BoxWithConstraints(
        modifier = Modifier.radialPosition(beanAngleDegrees),
        contentAlignment = Alignment.Center,
    ) {
        val dialSize = minOf(maxWidth, maxHeight)
        LemuroidControlButton(
            modifier =
                Modifier
                    .requiredSize(width = dialSize * 1.54f, height = dialSize * 0.86f)
                    .trackHudBounds(controlId),
            id = id,
            label = label,
            shape = GlassSurfaceShape.BEAN,
            tiltDegrees = 90f - beanAngleDegrees,
        )
    }
}
