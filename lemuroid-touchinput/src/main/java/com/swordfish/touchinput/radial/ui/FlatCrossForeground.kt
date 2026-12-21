package com.swordfish.touchinput.radial.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.radial.LocalComboPressedKeys
import com.swordfish.touchinput.radial.LocalLatchHapticEnabled
import com.swordfish.touchinput.radial.LocalLatchHoldProgress
import com.swordfish.touchinput.radial.LocalLatchedKeys
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.controls.drawLatchProgressPath
import gg.padkit.PadKitScope
import gg.padkit.controls.ControlButton
import gg.padkit.ids.Id
import kotlin.math.abs

private const val DIRECTION_THRESHOLD = 0.5f
private const val INV_SQRT_2 = 0.70710677f

enum class FlatCrossArmDirection(val rotationDegrees: Float) {
    UP(0f),
    RIGHT(90f),
    DOWN(180f),
    LEFT(270f),
}

private fun buildChevronArmPath(
    cx: Float,
    yTop: Float,
    yTip: Float,
    hw: Float,
    rOut: Float,
    rCorner: Float,
    rTip: Float,
): Path {
    val yShoulder = (yTip - hw).coerceAtLeast(yTop + hw * 0.35f)
    val clampedRCorner = rCorner.coerceAtMost((yShoulder - yTop - rOut).coerceAtLeast(0f) * 0.4f)
    return Path().apply {
        moveTo(cx - hw + rOut, yTop)
        lineTo(cx + hw - rOut, yTop)
        quadraticTo(cx + hw, yTop, cx + hw, yTop + rOut)
        lineTo(cx + hw, yShoulder - clampedRCorner)
        quadraticTo(
            cx + hw,
            yShoulder,
            cx + hw - clampedRCorner * INV_SQRT_2,
            yShoulder + clampedRCorner * INV_SQRT_2,
        )
        lineTo(cx + rTip * INV_SQRT_2, yTip - rTip * INV_SQRT_2)
        quadraticTo(cx, yTip, cx - rTip * INV_SQRT_2, yTip - rTip * INV_SQRT_2)
        lineTo(cx - hw + clampedRCorner * INV_SQRT_2, yShoulder + clampedRCorner * INV_SQRT_2)
        quadraticTo(cx - hw, yShoulder, cx - hw, yShoulder - clampedRCorner)
        lineTo(cx - hw, yTop + rOut)
        quadraticTo(cx - hw, yTop, cx - hw + rOut, yTop)
        close()
    }
}

context(PadKitScope)
@Composable
fun FlatCrossArmButton(
    modifier: Modifier = Modifier,
    id: Id.Key,
    direction: FlatCrossArmDirection,
) {
    val theme = LocalLemuroidPadTheme.current
    val comboPressedKeys = LocalComboPressedKeys.current
    val latchedKeys = LocalLatchedKeys.current
    val latchHoldProgress = LocalLatchHoldProgress.current[id] ?: 0f
    val isLatched = id in latchedKeys
    val latchHapticEnabled = LocalLatchHapticEnabled.current
    val haptic = LocalHapticFeedback.current
    var wasLatched by remember(id) { mutableStateOf(isLatched) }
    LaunchedEffect(isLatched, latchHapticEnabled) {
        if (isLatched && !wasLatched && latchHapticEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasLatched = isLatched
    }
    val accentColor = MaterialTheme.colorScheme.primary
    ControlButton(
        modifier = modifier.padding(theme.padding),
        id = id,
        background = { },
        foreground = { pressState ->
            val pressed = pressState.value || id in comboPressedKeys || isLatched
            val fill = theme.foregroundFill(pressed)
            val border = theme.foregroundBorder(pressed)
            val borderWidthDp = theme.flatDpadBorderWidth

            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = borderWidthDp.toPx()
                val isHorizontal =
                    direction == FlatCrossArmDirection.LEFT || direction == FlatCrossArmDirection.RIGHT
                val armWidth = (if (isHorizontal) size.height else size.width) - strokePx * 1.4f
                val armLength = (if (isHorizontal) size.width else size.height) - strokePx * 1.4f
                if (armWidth <= 2f || armLength <= 2f) return@Canvas

                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val hw = armWidth * 0.5f
                val yTop = cy - armLength * 0.5f
                val yTip = cy + armLength * 0.5f
                val rOut = (armWidth * 0.14f).coerceAtMost(hw * 0.45f)
                val rCorner = armWidth * 0.055f
                val rTip = (armWidth * 0.065f).coerceAtMost(hw * 0.3f)

                val armPath =
                    buildChevronArmPath(
                        cx = cx,
                        yTop = yTop,
                        yTip = yTip,
                        hw = hw,
                        rOut = rOut,
                        rCorner = rCorner,
                        rTip = rTip,
                    )
                val strokeStyle = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                rotate(degrees = direction.rotationDegrees, pivot = Offset(cx, cy)) {
                    if (fill.alpha > 0.005f) {
                        drawPath(path = armPath, color = fill, style = Fill)
                    }
                    if (border.alpha > 0.005f) {
                        drawPath(path = armPath, color = border, style = strokeStyle)
                    }
                    if (latchHoldProgress > 0.01f) {
                        drawLatchProgressPath(
                            path = armPath,
                            progress = latchHoldProgress,
                            color = accentColor,
                            strokePx = maxOf(strokePx, 3.dp.toPx()),
                        )
                    }
                }
            }
        },
    )
}

@Composable
fun FlatCrossForeground(
    allowDiagonals: Boolean,
    directionState: State<Offset>,
    modifier: Modifier = Modifier,
    upProgress: Float = 0f,
    rightProgress: Float = 0f,
    downProgress: Float = 0f,
    leftProgress: Float = 0f,
) {
    val theme = LocalLemuroidPadTheme.current
    val accentColor = MaterialTheme.colorScheme.primary
    val rawOffset = directionState.value
    val dx = if (rawOffset.x.isFinite()) rawOffset.x else 0f
    val dy = if (rawOffset.y.isFinite()) rawOffset.y else 0f

    val (upPressed, rightPressed, downPressed, leftPressed) =
        if (allowDiagonals) {
            listOf(
                dy > DIRECTION_THRESHOLD,
                dx > DIRECTION_THRESHOLD,
                dy < -DIRECTION_THRESHOLD,
                dx < -DIRECTION_THRESHOLD,
            )
        } else {
            val absX = abs(dx)
            val absY = abs(dy)
            when {
                absX <= DIRECTION_THRESHOLD && absY <= DIRECTION_THRESHOLD ->
                    listOf(false, false, false, false)
                absY >= absX ->
                    listOf(dy > DIRECTION_THRESHOLD, false, dy < -DIRECTION_THRESHOLD, false)
                else ->
                    listOf(false, dx > DIRECTION_THRESHOLD, false, dx < -DIRECTION_THRESHOLD)
            }
        }

    val idleFill = theme.foregroundFill(false)
    val pressedFill = theme.foregroundFill(true)
    val idleBorder = theme.foregroundBorder(false)
    val pressedBorder = theme.foregroundBorder(true)
    val borderWidthDp = theme.flatDpadBorderWidth

    Canvas(modifier = modifier.fillMaxSize()) {
        val side = minOf(size.width, size.height)
        if (side <= 2f) return@Canvas

        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val strokePx = borderWidthDp.toPx()
        val strokeStyle = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val outerPad = maxOf(side * 0.025f, strokePx * 0.65f)
        val hw = side * 0.145f
        val centerGap = side * 0.011f + strokePx * 0.85f
        val yTop = cy - side * 0.5f + outerPad
        val yTip = cy - centerGap
        val yShoulder = (yTip - hw).coerceAtLeast(yTop + hw * 0.4f)
        val rOut = (side * 0.036f).coerceAtMost(hw * 0.45f)
        val rCorner = (side * 0.014f).coerceAtMost((yShoulder - yTop - rOut).coerceAtLeast(0f) * 0.4f)
        val rTip = (side * 0.016f).coerceAtMost(hw * 0.3f)

        val armPath =
            buildChevronArmPath(
                cx = cx,
                yTop = yTop,
                yTip = yTip,
                hw = hw,
                rOut = rOut,
                rCorner = rCorner,
                rTip = rTip,
            )

        val arms =
            listOf(
                Triple(0f, upPressed, upProgress),
                Triple(90f, rightPressed, rightProgress),
                Triple(180f, downPressed, downProgress),
                Triple(270f, leftPressed, leftProgress),
            )

        val progressStrokePx = maxOf(strokePx, 3.dp.toPx())
        arms.forEach { (angle, pressed, progress) ->
            rotate(degrees = angle, pivot = Offset(cx, cy)) {
                val fill = if (pressed) pressedFill else idleFill
                val border = if (pressed) pressedBorder else idleBorder
                if (fill.alpha > 0.005f) {
                    drawPath(path = armPath, color = fill, style = Fill)
                }
                if (border.alpha > 0.005f) {
                    drawPath(path = armPath, color = border, style = strokeStyle)
                }
                if (progress > 0.01f) {
                    drawLatchProgressPath(
                        path = armPath,
                        progress = progress,
                        color = accentColor,
                        strokePx = progressStrokePx,
                    )
                }
            }
        }
    }
}
