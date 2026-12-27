package com.swordfish.touchinput.radial.layouts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import gg.padkit.PadKitScope
import gg.padkit.layouts.radial.LayoutRadial
import gg.padkit.layouts.radial.secondarydials.LayoutRadialSecondaryDialsScope
import kotlin.math.cos
import kotlin.math.sin

internal val RADIAL_SECONDARY_SCALE: Float =
    run {
        val sinVal = sin(Math.PI / 12.0).toFloat()
        sinVal / (1f - sinVal)
    }

data class RadialDialSpec(
    val angleDegrees: Float,
    val scale: Float = 1f,
)

internal fun dualAnalogRadialDials(
    settings: TouchControllerSettingsManager.Settings,
    isLeft: Boolean,
    isFlat: Boolean,
): List<RadialDialSpec> {
    val rot = settings.rotation * TouchControllerSettingsManager.MAX_ROTATION
    return if (isLeft) {
        listOf(
            RadialDialSpec(if (isFlat) 126f else 120f),
            RadialDialSpec(90f),
            RadialDialSpec(60f),
            RadialDialSpec(-120f - 2f * rot),
            RadialDialSpec(-80f, scale = 2.0f),
        )
    } else {
        listOf(
            RadialDialSpec(120f),
            RadialDialSpec(90f),
            RadialDialSpec(if (isFlat) 54f else 60f),
            RadialDialSpec(-60f + 2f * rot),
            RadialDialSpec(-100f, scale = 2.0f),
        )
    }
}

internal fun computeRadialPrimarySize(
    settings: TouchControllerSettingsManager.Settings,
    availableWidth: Dp,
    availableHeight: Dp,
    baseRotationDegrees: Float,
    dials: List<RadialDialSpec>,
): Dp {
    val maxPrimarySize =
        160.dp *
            lerp(
                TouchControllerSettingsManager.MIN_SCALE,
                TouchControllerSettingsManager.MAX_SCALE,
                settings.scale,
            )
    var left = -0.5f
    var top = -0.5f
    var right = 0.5f
    var bottom = 0.5f
    for (dial in dials) {
        val effectiveAngle = dial.angleDegrees + baseRotationDegrees
        val rad = Math.toRadians(-effectiveAngle.toDouble())
        val dialScale = RADIAL_SECONDARY_SCALE * dial.scale
        val distance = 0.5f * (1f + dialScale)
        val halfSecondary = dialScale / 2f
        val cx = cos(rad).toFloat() * distance
        val cy = sin(rad).toFloat() * distance
        left = minOf(left, cx - halfSecondary)
        top = minOf(top, cy - halfSecondary)
        right = maxOf(right, cx + halfSecondary)
        bottom = maxOf(bottom, cy + halfSecondary)
    }
    val relativeWidth = (right - left).coerceAtLeast(1f)
    val relativeHeight = (bottom - top).coerceAtLeast(1f)
    return minOf(
        maxPrimarySize,
        availableWidth / relativeWidth,
        availableHeight / relativeHeight,
    ).coerceAtLeast(0.dp)
}

context(PadKitScope)
@Composable
fun BaseLayoutLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    primaryControlId: String = HudControlIds.LEFT_DPAD,
    bottomCornerDials: List<RadialDialSpec> = emptyList(),
    bottomCornerOverlay: (@Composable (buttonSize: Dp) -> Unit)? = null,
    primaryDial: @Composable () -> Unit,
    secondaryDials: @Composable LayoutRadialSecondaryDialsScope.() -> Unit,
) {
    val interpolatedDialSize =
        remember(settings.scale) {
            lerp(
                TouchControllerSettingsManager.MIN_SCALE,
                TouchControllerSettingsManager.MAX_SCALE,
                settings.scale,
            )
        }
    val baseRotationDegrees = settings.rotation * TouchControllerSettingsManager.MAX_ROTATION
    val layoutModifier =
        modifier
            .absolutePadding(
                left = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX,
                bottom = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY,
            )
            .padding(LocalLemuroidPadTheme.current.padding)

    if (bottomCornerOverlay == null) {
        LayoutRadial(
            modifier = layoutModifier,
            primaryDial = {
                Box(
                    modifier = Modifier.trackHudBounds(primaryControlId),
                    contentAlignment = Alignment.Center,
                ) {
                    primaryDial()
                }
            },
            secondaryDials = secondaryDials,
            primaryDialMaxSize = 160.dp * interpolatedDialSize,
            secondaryDialsBaseRotationInDegrees = baseRotationDegrees,
        )
    } else {
        BoxWithConstraints(
            modifier = layoutModifier,
            contentAlignment = Alignment.BottomCenter,
        ) {
            val primarySize =
                computeRadialPrimarySize(
                    settings = settings,
                    availableWidth = maxWidth,
                    availableHeight = maxHeight,
                    baseRotationDegrees = baseRotationDegrees,
                    dials = bottomCornerDials,
                )
            val buttonSize = primarySize * RADIAL_SECONDARY_SCALE
            Box(contentAlignment = AbsoluteAlignment.BottomLeft) {
                LayoutRadial(
                    primaryDial = {
                        Box(
                            modifier = Modifier.trackHudBounds(primaryControlId),
                            contentAlignment = Alignment.Center,
                        ) {
                            primaryDial()
                        }
                    },
                    secondaryDials = secondaryDials,
                    primaryDialMaxSize = 160.dp * interpolatedDialSize,
                    secondaryDialsBaseRotationInDegrees = baseRotationDegrees,
                )
                Box(
                    modifier = Modifier.size(buttonSize),
                    contentAlignment = Alignment.Center,
                ) {
                    bottomCornerOverlay(buttonSize)
                }
            }
        }
    }
}

context(PadKitScope)
@Composable
fun BaseLayoutRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
    bottomCornerDials: List<RadialDialSpec> = emptyList(),
    bottomCornerOverlay: (@Composable (buttonSize: Dp) -> Unit)? = null,
    primaryDial: @Composable () -> Unit,
    secondaryDials: @Composable LayoutRadialSecondaryDialsScope.() -> Unit,
) {
    val interpolatedDialSize =
        remember(settings.scale) {
            lerp(
                TouchControllerSettingsManager.MIN_SCALE,
                TouchControllerSettingsManager.MAX_SCALE,
                settings.scale,
            )
        }
    val baseRotationDegrees = -settings.rotation * TouchControllerSettingsManager.MAX_ROTATION
    val layoutModifier =
        modifier
            .absolutePadding(
                right = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX,
                bottom = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY,
            )
            .padding(LocalLemuroidPadTheme.current.padding)

    if (bottomCornerOverlay == null) {
        LayoutRadial(
            modifier = layoutModifier,
            primaryDial = {
                Box(
                    modifier = Modifier.trackHudBounds(HudControlIds.RIGHT_FACE),
                    contentAlignment = Alignment.Center,
                ) {
                    primaryDial()
                }
            },
            secondaryDials = secondaryDials,
            primaryDialMaxSize = 160.dp * interpolatedDialSize,
            secondaryDialsBaseRotationInDegrees = baseRotationDegrees,
        )
    } else {
        BoxWithConstraints(
            modifier = layoutModifier,
            contentAlignment = Alignment.BottomCenter,
        ) {
            val primarySize =
                computeRadialPrimarySize(
                    settings = settings,
                    availableWidth = maxWidth,
                    availableHeight = maxHeight,
                    baseRotationDegrees = baseRotationDegrees,
                    dials = bottomCornerDials,
                )
            val buttonSize = primarySize * RADIAL_SECONDARY_SCALE
            Box(contentAlignment = AbsoluteAlignment.BottomRight) {
                LayoutRadial(
                    primaryDial = {
                        Box(
                            modifier = Modifier.trackHudBounds(HudControlIds.RIGHT_FACE),
                            contentAlignment = Alignment.Center,
                        ) {
                            primaryDial()
                        }
                    },
                    secondaryDials = secondaryDials,
                    primaryDialMaxSize = 160.dp * interpolatedDialSize,
                    secondaryDialsBaseRotationInDegrees = baseRotationDegrees,
                )
                Box(
                    modifier = Modifier.size(buttonSize),
                    contentAlignment = Alignment.Center,
                ) {
                    bottomCornerOverlay(buttonSize)
                }
            }
        }
    }
}
