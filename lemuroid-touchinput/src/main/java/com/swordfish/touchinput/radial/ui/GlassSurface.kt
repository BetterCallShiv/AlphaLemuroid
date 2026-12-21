package com.swordfish.touchinput.radial.ui

import android.graphics.BlurMaskFilter
import android.util.LruCache
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

enum class GlassSurfaceShape {
    PILL,
    BEAN,
    RECTANGLE,
}

private const val BEAN_SWEEP_HALF_RAD = 0.55850536f
private const val BEAN_SWEEP_HALF_DEG = 32f

internal data class BeanGeometry(
    val cx: Float,
    val cy: Float,
    val rMid: Float,
    val rIn: Float,
    val rOut: Float,
    val capRadius: Float,
    val outerThickness: Float,
    val archRise: Float,
)

internal fun computeBeanGeometry(
    width: Float,
    height: Float,
    inset: Float = 0f,
): BeanGeometry? {
    if (width <= height * 1.12f || height <= inset * 2f + 4f) return null
    val sinA = sin(BEAN_SWEEP_HALF_RAD)
    val cosA = cos(BEAN_SWEEP_HALF_RAD)
    val oneMinusCos = 1f - cosA
    val denom = sinA - oneMinusCos * 0.5f
    if (denom <= 0f) return null

    val rMid = ((width - height) * 0.5f) / denom
    val outerThickness = height - rMid * oneMinusCos
    val effectiveThickness = outerThickness - inset * 2f
    val capRadius = effectiveThickness * 0.5f
    val rIn = rMid - capRadius
    val rOut = rMid + capRadius
    if (rMid <= 0f || capRadius <= 1.5f || rIn <= 1.5f) return null

    return BeanGeometry(
        cx = width * 0.5f,
        cy = rMid + outerThickness * 0.5f,
        rMid = rMid,
        rIn = rIn,
        rOut = rOut,
        capRadius = capRadius,
        outerThickness = outerThickness,
        archRise = rMid * oneMinusCos,
    )
}

internal fun buildBeanPath(geom: BeanGeometry): Path {
    val sinA = sin(BEAN_SWEEP_HALF_RAD)
    val cosA = cos(BEAN_SWEEP_HALF_RAD)
    val rightCapCx = geom.cx + geom.rMid * sinA
    val leftCapCx = geom.cx - geom.rMid * sinA
    val capCy = geom.cy - geom.rMid * cosA
    return Path().apply {
        arcTo(
            rect = androidx.compose.ui.geometry.Rect(
                geom.cx - geom.rOut,
                geom.cy - geom.rOut,
                geom.cx + geom.rOut,
                geom.cy + geom.rOut,
            ),
            startAngleDegrees = -90f - BEAN_SWEEP_HALF_DEG,
            sweepAngleDegrees = BEAN_SWEEP_HALF_DEG * 2f,
            forceMoveTo = false,
        )
        arcTo(
            rect = androidx.compose.ui.geometry.Rect(
                rightCapCx - geom.capRadius,
                capCy - geom.capRadius,
                rightCapCx + geom.capRadius,
                capCy + geom.capRadius,
            ),
            startAngleDegrees = -90f + BEAN_SWEEP_HALF_DEG,
            sweepAngleDegrees = 180f,
            forceMoveTo = false,
        )
        arcTo(
            rect = androidx.compose.ui.geometry.Rect(
                geom.cx - geom.rIn,
                geom.cy - geom.rIn,
                geom.cx + geom.rIn,
                geom.cy + geom.rIn,
            ),
            startAngleDegrees = -90f + BEAN_SWEEP_HALF_DEG,
            sweepAngleDegrees = -BEAN_SWEEP_HALF_DEG * 2f,
            forceMoveTo = false,
        )
        arcTo(
            rect = androidx.compose.ui.geometry.Rect(
                leftCapCx - geom.capRadius,
                capCy - geom.capRadius,
                leftCapCx + geom.capRadius,
                capCy + geom.capRadius,
            ),
            startAngleDegrees = 90f - BEAN_SWEEP_HALF_DEG,
            sweepAngleDegrees = 180f,
            forceMoveTo = false,
        )
        close()
    }
}

private object ShadowCache {
    private const val MAX_CACHED_SHADOWS = 64
    private val bitmapCache = LruCache<String, ImageBitmap>(MAX_CACHED_SHADOWS)

    fun getOrCreate(
        width: Int,
        height: Int,
        cornerRadius: Float,
        shape: GlassSurfaceShape,
        shadowColor: Color,
        blurRadius: Float,
        padding: Int,
    ): ImageBitmap {
        val key = "$width-$height-$cornerRadius-${shape.name}-${shadowColor.toArgb()}-$blurRadius-$padding"
        synchronized(bitmapCache) {
            bitmapCache.get(key)?.let { return it }
        }
        val bitmapWidth = width + padding * 2
        val bitmapHeight = height + padding * 2
        val bitmap = ImageBitmap(bitmapWidth, bitmapHeight)
        val canvas = Canvas(bitmap)

        val frameworkPaint =
            android.graphics.Paint().apply {
                isAntiAlias = true
                color = shadowColor.toArgb()
                maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
            }

        val beanGeom =
            if (shape == GlassSurfaceShape.BEAN) {
                computeBeanGeometry(width.toFloat(), height.toFloat(), inset = 0f)
            } else {
                null
            }
        if (beanGeom != null) {
            val androidPath = buildBeanPath(beanGeom).asAndroidPath()
            canvas.nativeCanvas.save()
            canvas.nativeCanvas.translate(padding.toFloat(), padding.toFloat())
            canvas.nativeCanvas.drawPath(androidPath, frameworkPaint)
            canvas.nativeCanvas.restore()
        } else {
            canvas.nativeCanvas.drawRoundRect(
                padding.toFloat(),
                padding.toFloat(),
                padding.toFloat() + width.toFloat(),
                padding.toFloat() + height.toFloat(),
                cornerRadius,
                cornerRadius,
                frameworkPaint,
            )
        }

        synchronized(bitmapCache) {
            bitmapCache.put(key, bitmap)
        }
        return bitmap
    }
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = Dp.Infinity,
    shape: GlassSurfaceShape = GlassSurfaceShape.PILL,
    fillColor: Color = Color.White.copy(alpha = 0.15f),
    fillGradient: List<Pair<Float, Color>>? = null,
    shadowColor: Color = Color.Black.copy(alpha = 0.3f),
    shadowWidth: Dp = 1.dp,
    borderColor: Color = Color.Transparent,
    borderGradient: List<Pair<Float, Color>>? = null,
    borderWidth: Dp = 0.dp,
    specularTint: Color = Color.Transparent,
    content: @Composable BoxWithConstraintsScope.() -> Unit = { },
) {
    key(
        cornerRadius,
        shape,
        fillColor,
        fillGradient,
        shadowColor,
        shadowWidth,
        borderColor,
        borderGradient,
        borderWidth,
        specularTint,
    ) {
        GlassSurfaceContent(
            modifier = modifier,
            cornerRadius = cornerRadius,
            shape = shape,
            fillColor = fillColor,
            fillGradient = fillGradient,
            shadowColor = shadowColor,
            shadowWidth = shadowWidth,
            borderColor = borderColor,
            borderGradient = borderGradient,
            borderWidth = borderWidth,
            specularTint = specularTint,
            content = content,
        )
    }
}

@Composable
private fun GlassSurfaceContent(
    modifier: Modifier,
    cornerRadius: Dp,
    shape: GlassSurfaceShape,
    fillColor: Color,
    fillGradient: List<Pair<Float, Color>>?,
    shadowColor: Color,
    shadowWidth: Dp,
    borderColor: Color,
    borderGradient: List<Pair<Float, Color>>?,
    borderWidth: Dp,
    specularTint: Color,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier =
            modifier.drawWithCache {
                val blurRadiusPx = shadowWidth.toPx()

                val expandedWidth = size.width
                val expandedHeight = size.height

                if (expandedWidth <= 0f || expandedHeight <= 0f) {
                    return@drawWithCache onDrawWithContent {
                        drawContent()
                    }
                }

                val expandedSize = Size(expandedWidth, expandedHeight)

                val cornerRadiusPx =
                    when (shape) {
                        GlassSurfaceShape.RECTANGLE -> minOf(cornerRadius.toPx(), expandedSize.minDimension * 0.22f)
                        else -> minOf(cornerRadius.toPx(), expandedSize.minDimension / 2f)
                    }

                val shouldDrawShadow = shadowColor.alpha > 0.005f && blurRadiusPx > 0f
                val shadowPaddingPx = if (shouldDrawShadow) blurRadiusPx else 0f
                val shadowPadding = ceil(shadowPaddingPx).toInt().coerceAtLeast(0)

                val shadowBitmap =
                    if (shouldDrawShadow) {
                        ShadowCache.getOrCreate(
                            width = expandedSize.width.toInt().coerceAtLeast(1),
                            height = expandedSize.height.toInt().coerceAtLeast(1),
                            cornerRadius = cornerRadiusPx,
                            shape = shape,
                            shadowColor = shadowColor,
                            blurRadius = blurRadiusPx,
                            padding = shadowPadding,
                        )
                    } else {
                        null
                    }

                val fillBrush =
                    fillGradient
                        ?.takeIf { it.size >= 2 }
                        ?.let { stops ->
                            Brush.linearGradient(
                                colorStops = stops.toTypedArray(),
                                start = Offset(0f, 0f),
                                end = Offset(expandedWidth, expandedHeight),
                            )
                        }

                val strokePx = borderWidth.toPx()
                val hasBorderGradient = borderGradient != null && borderGradient.size >= 2
                val shouldDrawBorder = (hasBorderGradient || borderColor.alpha > 0.005f) && strokePx > 0f
                val strokeInset = if (shouldDrawBorder) strokePx / 2f else 0f
                val borderBrush =
                    if (shouldDrawBorder && hasBorderGradient) {
                        Brush.linearGradient(
                            colorStops = borderGradient!!.toTypedArray(),
                            start = Offset(strokeInset, strokeInset),
                            end = Offset(
                                (expandedWidth - strokeInset).coerceAtLeast(strokeInset + 1f),
                                (expandedHeight - strokeInset).coerceAtLeast(strokeInset + 1f),
                            ),
                        )
                    } else {
                        null
                    }
                val strokeSpec =
                    if (shouldDrawBorder) {
                        Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    } else {
                        null
                    }
                val strokeCornerRadius =
                    CornerRadius(
                        (cornerRadiusPx - strokeInset).coerceAtLeast(0f),
                        (cornerRadiusPx - strokeInset).coerceAtLeast(0f),
                    )
                val strokeSize =
                    Size(
                        (expandedWidth - strokePx).coerceAtLeast(1f),
                        (expandedHeight - strokePx).coerceAtLeast(1f),
                    )
                val innerBevelWidthPx = 0.75.dp.toPx()
                val innerBevelInset = strokePx + innerBevelWidthPx * 0.5f
                val innerBevelCornerRadius =
                    CornerRadius(
                        (cornerRadiusPx - innerBevelInset).coerceAtLeast(0f),
                        (cornerRadiusPx - innerBevelInset).coerceAtLeast(0f),
                    )
                val innerBevelSize =
                    Size(
                        (expandedWidth - innerBevelInset * 2f).coerceAtLeast(1f),
                        (expandedHeight - innerBevelInset * 2f).coerceAtLeast(1f),
                    )
                val specularBrush =
                    if (specularTint.alpha > 0.005f && innerBevelSize.minDimension > 4f) {
                        Brush.verticalGradient(
                            colorStops =
                                arrayOf(
                                    0.0f to specularTint,
                                    0.28f to specularTint.copy(alpha = specularTint.alpha * 0.28f),
                                    0.55f to Color.Transparent,
                                    1.0f to Color.Transparent,
                                ),
                            startY = innerBevelInset,
                            endY = (expandedHeight - innerBevelInset).coerceAtLeast(innerBevelInset + 1f),
                        )
                    } else {
                        null
                    }
                val specularStroke =
                    if (specularBrush != null) {
                        Stroke(width = innerBevelWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    } else {
                        null
                    }

                val isBean = shape == GlassSurfaceShape.BEAN
                val fillBeanPath =
                    if (isBean) {
                        computeBeanGeometry(expandedWidth, expandedHeight, inset = 0f)?.let(::buildBeanPath)
                    } else {
                        null
                    }
                val specularBeanPath =
                    if (fillBeanPath != null && specularBrush != null && specularStroke != null) {
                        computeBeanGeometry(expandedWidth, expandedHeight, inset = innerBevelInset)?.let(::buildBeanPath)
                    } else {
                        null
                    }
                val borderBeanPath =
                    if (fillBeanPath != null && strokeSpec != null) {
                        computeBeanGeometry(expandedWidth, expandedHeight, inset = strokeInset)?.let(::buildBeanPath)
                    } else {
                        null
                    }

                onDrawWithContent {
                    if (shadowBitmap != null) {
                        val shadowOffset = -Offset(shadowPadding.toFloat(), shadowPadding.toFloat())
                        drawImage(shadowBitmap, topLeft = shadowOffset)
                    }

                    drawGlassShape(
                        beanPath = fillBeanPath,
                        brush = fillBrush,
                        color = fillColor,
                        topLeft = Offset.Zero,
                        size = expandedSize,
                        cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                    )

                    if (specularBrush != null && specularStroke != null) {
                        drawGlassShape(
                            beanPath = specularBeanPath,
                            brush = specularBrush,
                            color = Color.Transparent,
                            topLeft = Offset(innerBevelInset, innerBevelInset),
                            size = innerBevelSize,
                            cornerRadius = innerBevelCornerRadius,
                            style = specularStroke,
                        )
                    }

                    if (strokeSpec != null) {
                        drawGlassShape(
                            beanPath = borderBeanPath,
                            brush = borderBrush,
                            color = borderColor,
                            topLeft = Offset(strokeInset, strokeInset),
                            size = strokeSize,
                            cornerRadius = strokeCornerRadius,
                            style = strokeSpec,
                        )
                    }

                    drawContent()
                }
            },
        content = content,
    )
}

private fun DrawScope.drawGlassShape(
    beanPath: Path?,
    brush: Brush?,
    color: Color,
    topLeft: Offset,
    size: Size,
    cornerRadius: CornerRadius,
    style: DrawStyle = Fill,
) {
    when {
        brush != null && beanPath != null -> drawPath(path = beanPath, brush = brush, style = style)
        brush != null -> drawRoundRect(brush = brush, topLeft = topLeft, size = size, cornerRadius = cornerRadius, style = style)
        color.alpha <= 0.005f -> Unit
        beanPath != null -> drawPath(path = beanPath, color = color, style = style)
        else -> drawRoundRect(color = color, topLeft = topLeft, size = size, cornerRadius = cornerRadius, style = style)
    }
}
