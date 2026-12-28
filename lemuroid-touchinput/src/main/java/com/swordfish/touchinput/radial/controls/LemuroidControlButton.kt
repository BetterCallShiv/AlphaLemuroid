package com.swordfish.touchinput.radial.controls

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.radial.LocalBeanShoulderButtons
import com.swordfish.touchinput.radial.LocalComboPressedKeys
import com.swordfish.touchinput.radial.LocalLatchHapticEnabled
import com.swordfish.touchinput.radial.LocalLatchHoldProgress
import com.swordfish.touchinput.radial.LocalLatchedKeys
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.LocalSlowMotionLabel
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.GlassSurfaceShape
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import com.swordfish.touchinput.radial.ui.buildBeanPath
import com.swordfish.touchinput.radial.ui.computeBeanGeometry
import gg.padkit.PadKitScope
import gg.padkit.controls.ControlButton
import gg.padkit.ids.Id
import gg.padkit.layouts.radial.secondarydials.LayoutRadialSecondaryDialsScope

internal fun DrawScope.drawLatchProgressPath(
    path: Path,
    progress: Float,
    color: Color,
    strokePx: Float,
) {
    val clamped = progress.coerceIn(0f, 1f)
    if (clamped <= 0.01f) return
    drawPath(
        path = path,
        color = color.copy(alpha = 0.28f),
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    val measure = PathMeasure().apply { setPath(path, forceClosed = true) }
    val segment = Path()
    if (measure.getSegment(0f, measure.length * clamped, segment, startWithMoveTo = true)) {
        drawPath(
            path = segment,
            color = color.copy(alpha = 0.95f),
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
internal fun LatchProgressOverlay(
    progress: Float,
    modifier: Modifier = Modifier,
    shape: GlassSurfaceShape = GlassSurfaceShape.PILL,
    forceCircle: Boolean = false,
) {
    val clamped = progress.coerceIn(0f, 1f)
    if (clamped <= 0.01f) return
    val accentColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val strokePx = 3.dp.toPx()
        if (size.width <= strokePx || size.height <= strokePx) return@Canvas
        val inset = strokePx * 0.5f
        val drawW = (size.width - strokePx).coerceAtLeast(1f)
        val drawH = (size.height - strokePx).coerceAtLeast(1f)
        val beanPath =
            if (!forceCircle && shape == GlassSurfaceShape.BEAN) {
                computeBeanGeometry(size.width, size.height, inset = inset)?.let(::buildBeanPath)
            } else {
                null
            }
        when {
            beanPath != null -> {
                drawLatchProgressPath(
                    path = beanPath,
                    progress = clamped,
                    color = accentColor,
                    strokePx = strokePx,
                )
            }
            !forceCircle && (shape == GlassSurfaceShape.RECTANGLE || (shape == GlassSurfaceShape.PILL && maxOf(drawW, drawH) > minOf(drawW, drawH) * 1.1f)) -> {
                val baseRadius =
                    if (shape == GlassSurfaceShape.RECTANGLE) {
                        minOf(size.width, size.height) * 0.22f
                    } else {
                        minOf(size.width, size.height) * 0.5f
                    }
                val radius = (baseRadius - inset).coerceAtLeast(0f)
                val fullPath =
                    Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = inset,
                                top = inset,
                                right = inset + drawW,
                                bottom = inset + drawH,
                                cornerRadius = CornerRadius(radius, radius),
                            ),
                        )
                    }
                drawLatchProgressPath(
                    path = fullPath,
                    progress = clamped,
                    color = accentColor,
                    strokePx = strokePx,
                )
            }
            else -> {
                val diameter = minOf(drawW, drawH)
                val topLeft =
                    Offset(
                        x = (size.width - diameter) * 0.5f,
                        y = (size.height - diameter) * 0.5f,
                    )
                val arcSize = Size(diameter, diameter)
                drawArc(
                    color = accentColor.copy(alpha = 0.28f),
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
                    sweepAngle = clamped * 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
    }
}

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
    iconRotationDegrees: Float = 0f,
    touchMargin: Dp? = null,
) {
    val theme = LocalLemuroidPadTheme.current
    val touchPadding = if (touchMargin == null) theme.padding else 0.dp
    val visualPadding = if (touchMargin == null) 0.dp else theme.padding + touchMargin
    val comboPressedKeys = LocalComboPressedKeys.current
    val latchedKeys = LocalLatchedKeys.current
    val latchHoldProgress = LocalLatchHoldProgress.current[id] ?: 0f
    val isLatched = id in latchedKeys
    val slowMotionLabel = LocalSlowMotionLabel.current.takeIf { id == Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) }
    val latchHapticEnabled = LocalLatchHapticEnabled.current
    val haptic = LocalHapticFeedback.current
    var wasLatched by remember(id) { mutableStateOf(isLatched) }
    LaunchedEffect(isLatched, latchHapticEnabled) {
        if (isLatched && !wasLatched && latchHapticEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasLatched = isLatched
    }
    val controlModifier =
        if (tiltDegrees != 0f) {
            modifier.graphicsLayer { rotationZ = tiltDegrees }
        } else {
            modifier
        }
    ControlButton(
        modifier = controlModifier.padding(touchPadding),
        id = id,
        foreground = { pressState ->
            val pressedNow = pressState.value || active || id in comboPressedKeys || isLatched
            val isPressed = rememberUpdatedState(pressedNow)
            Box(
                modifier = Modifier.fillMaxSize().padding(visualPadding),
                contentAlignment = Alignment.Center,
            ) {
                LemuroidButtonForeground(
                    pressed = isPressed,
                    icon = icon.takeIf { slowMotionLabel == null },
                    imageVector = imageVector,
                    label = slowMotionLabel ?: label,
                    shape = shape,
                    labelRotationDegrees = -tiltDegrees,
                    iconRotationDegrees = iconRotationDegrees,
                )
                if (latchHoldProgress > 0.01f) {
                    LatchProgressOverlay(
                        progress = latchHoldProgress,
                        shape = shape,
                        modifier = Modifier.fillMaxSize().padding(theme.foregroundPadding),
                    )
                }
            }
        },
        background = {
            if (!theme.isGlass && !theme.isFlat) {
                LemuroidControlBackground(modifier = Modifier.padding(visualPadding), shape = shape)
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
                    .absoluteOffset(x = shiftX)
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
    flatWidthScale: Float = 1.12f,
    flatHeightScale: Float = 0.70f,
    flatOnly: Boolean = false,
    flatInwardShiftFraction: Float = 0f,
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
        val shiftX = dialSize * (if (useFlatRect) flatInwardShiftFraction else 0.12f) * shiftDirection
        val shiftY = if (useFlatRect) 0.dp else -dialSize * 0.06f
        LemuroidControlButton(
            modifier =
                Modifier
                    .absoluteOffset(x = shiftX, y = shiftY)
                    .requiredSize(
                        width = dialSize * if (useFlatRect) flatWidthScale else 1.28f,
                        height = dialSize * if (useFlatRect) flatHeightScale else 0.80f,
                    )
                    .trackHudBounds(controlId),
            id = id,
            label = label,
            shape = if (isBean) GlassSurfaceShape.BEAN else GlassSurfaceShape.RECTANGLE,
            tiltDegrees = if (isBean) 90f - beanAngleDegrees else 0f,
        )
    }
}
