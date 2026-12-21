package com.swordfish.touchinput.radial.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.radial.LocalAnalogLockStates
import com.swordfish.touchinput.radial.LocalLatchHapticEnabled
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.ui.GlassSurface
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import gg.padkit.PadKitScope
import gg.padkit.controls.ControlAnalog
import gg.padkit.ids.Id
import kotlin.math.sqrt

private const val CONTROL_ANALOG_FOREGROUND_SIZE = 0.66f
private const val CONTROL_ANALOG_TRAVEL_FACTOR = 0.25f

context(PadKitScope)
@Composable
fun LemuroidControlAnalog(
    modifier: Modifier = Modifier,
    analogPressId: Id.Key? = null,
    id: Id.ContinuousDirection,
) {
    val theme = LocalLemuroidPadTheme.current
    val lockState = LocalAnalogLockStates.current[id]
    val lockedOffset = lockState?.lockedOffset
    val lockProgress = lockState?.progress ?: 0f
    val isLocked = lockedOffset != null
    val latchHapticEnabled = LocalLatchHapticEnabled.current
    val haptic = LocalHapticFeedback.current
    val accentColor = MaterialTheme.colorScheme.primary

    var wasLocked by remember(id) { mutableStateOf(isLocked) }
    LaunchedEffect(isLocked, latchHapticEnabled) {
        if (isLocked && !wasLocked && latchHapticEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasLocked = isLocked
    }

    Box(
        modifier = modifier.padding(theme.padding),
        contentAlignment = Alignment.Center,
    ) {
        ControlAnalog(
            id = id,
            analogPressId = analogPressId,
            foregroundSize = CONTROL_ANALOG_FOREGROUND_SIZE,
            background = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (theme.isFlat) {
                        GlassSurface(
                            modifier = Modifier.fillMaxSize(0.95f),
                            fillColor = theme.analogRangeFill,
                            shadowColor = Color.Transparent,
                            shadowWidth = 0.dp,
                            borderColor = theme.analogRangeBorder,
                            borderWidth = theme.analogRangeBorderWidth,
                        )
                    } else {
                        LemuroidControlBackground(Modifier.fillMaxSize(0.8f))
                    }
                    if (isLocked || lockProgress > 0.01f) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val diameter = minOf(size.width, size.height) * 0.94f
                            val strokePx = 3.dp.toPx()
                            val topLeft =
                                Offset(
                                    x = (size.width - diameter) * 0.5f,
                                    y = (size.height - diameter) * 0.5f,
                                )
                            val arcSize = Size(diameter, diameter)
                            if (isLocked) {
                                drawArc(
                                    color = accentColor.copy(alpha = 0.95f),
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx),
                                )
                            } else {
                                drawArc(
                                    color = accentColor.copy(alpha = 0.30f),
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx),
                                )
                                drawArc(
                                    color = accentColor.copy(alpha = 0.95f),
                                    startAngle = -90f,
                                    sweepAngle = (lockProgress.coerceIn(0f, 1f)) * 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                            }
                        }
                    }
                }
            },
            foreground = { pressed ->
                val visuallyActive = pressed.value || isLocked
                val capOffsetModifier =
                    if (lockedOffset != null && !pressed.value) {
                        val sx = lockedOffset.x.coerceIn(-1f, 1f)
                        val sy = lockedOffset.y.coerceIn(-1f, 1f)
                        val mappedX = sx * sqrt((1f - sy * sy * 0.5f).coerceAtLeast(0f))
                        val mappedY = sy * sqrt((1f - sx * sx * 0.5f).coerceAtLeast(0f))
                        Modifier.graphicsLayer {
                            translationX =
                                (size.width / CONTROL_ANALOG_FOREGROUND_SIZE) * CONTROL_ANALOG_TRAVEL_FACTOR * mappedX
                            translationY =
                                (size.height / CONTROL_ANALOG_FOREGROUND_SIZE) * CONTROL_ANALOG_TRAVEL_FACTOR * mappedY
                        }
                    } else {
                        Modifier
                    }
                if (theme.isFlat) {
                    Box(
                        modifier = capOffsetModifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassSurface(
                            modifier = Modifier.fillMaxSize(0.80f),
                            fillColor = theme.analogCapFill(visuallyActive),
                            shadowColor = Color.Transparent,
                            shadowWidth = 0.dp,
                            borderColor = theme.analogCapBorder(visuallyActive),
                            borderWidth = theme.analogCapBorderWidth(visuallyActive),
                        )
                    }
                } else {
                    val visualPressed = rememberUpdatedState(visuallyActive)
                    LemuroidButtonForeground(
                        modifier = capOffsetModifier,
                        pressed = visualPressed,
                    )
                }
            },
        )
    }
}
