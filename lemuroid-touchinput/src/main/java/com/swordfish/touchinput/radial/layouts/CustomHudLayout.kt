package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.HudVisualStyle
import com.swordfish.touchinput.radial.LemuroidPadTheme
import com.swordfish.touchinput.radial.LocalBeanShoulderButtons
import com.swordfish.touchinput.radial.LocalFpsCounterEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.LocalKeypadVisible
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.LocalPsxLeftJoystick
import com.swordfish.touchinput.radial.LocalRewindEnabled
import com.swordfish.touchinput.radial.LocalSwapThreeDsDpadJoystick
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.HudControlSpec
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.getHudControlSpecs
import com.swordfish.touchinput.radial.settings.isJavaController
import com.swordfish.touchinput.radial.settings.trackHudBounds
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlin.math.abs
import kotlin.math.roundToInt

private const val FREE_POSITION_STEPS = 40

data class HudControlPixelBounds(
    val leftPx: Float,
    val topPx: Float,
    val sizePx: Float,
    val sizeDp: Dp,
    val widthPx: Float = sizePx,
    val heightPx: Float = sizePx,
    val widthDp: Dp = sizeDp,
    val heightDp: Dp = sizeDp,
    val centerXFraction: Float,
    val centerYFraction: Float,
    val scale: Float,
    val visible: Boolean,
    val opacityOverride: Float? = null,
)

fun resolveHudControlVisibility(
    spec: HudControlSpec,
    override: TouchControllerSettingsManager.HudControlOverride?,
    hideScreenshotGlobally: Boolean = false,
): Boolean {
    if (!spec.canHide) return true
    val baseVisible = override?.visible ?: true
    if (spec.id != HudControlIds.BTN_SCREENSHOT) return baseVisible
    if (override?.explicitVisibility == true) return override.visible
    return baseVisible && !hideScreenshotGlobally
}

fun resolveSpecAspect(
    spec: HudControlSpec,
    beanShoulderButtons: Boolean = false,
    hudStyle: HudVisualStyle = HudVisualStyle.DEFAULT,
): Pair<Float, Float> {
    val isBeanShoulder =
        beanShoulderButtons &&
            (spec.id == HudControlIds.BTN_L || spec.id == HudControlIds.BTN_R) &&
            (spec.label == "L" || spec.label == "R")
    if (isBeanShoulder) {
        return 1.48f to 0.84f
    }
    if (hudStyle == HudVisualStyle.FLAT && spec.flatAspect != null) {
        return spec.flatAspect
    }
    return spec.widthAspect to spec.heightAspect
}

internal fun resolveHudBaseSizeDp(
    spec: HudControlSpec,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
    widthAspect: Float = spec.widthAspect,
    heightAspect: Float = spec.heightAspect,
): Float =
    listOfNotNull(
        spec.baseSizeDp,
        spec.maxWidthFraction?.let { canvasWidthPx / densityScale * it / widthAspect },
        spec.maxPortraitHeightFraction
            ?.takeIf { canvasHeightPx > canvasWidthPx }
            ?.let { canvasHeightPx / densityScale * it / heightAspect },
    ).min()

fun resolveHudControlBounds(
    spec: HudControlSpec,
    override: TouchControllerSettingsManager.HudControlOverride?,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
    hideScreenshotGlobally: Boolean = false,
    beanShoulderButtons: Boolean = false,
    hudStyle: HudVisualStyle = HudVisualStyle.DEFAULT,
): HudControlPixelBounds {
    val safeW = canvasWidthPx.coerceAtLeast(1f)
    val safeH = canvasHeightPx.coerceAtLeast(1f)
    val scale =
        (override?.scale ?: 1.0f).coerceIn(
            TouchControllerSettingsManager.MIN_CUSTOM_CONTROL_SCALE,
            TouchControllerSettingsManager.MAX_CUSTOM_CONTROL_SCALE,
        )
    val (effectiveWidthAspect, effectiveHeightAspect) =
        resolveSpecAspect(spec, beanShoulderButtons, hudStyle)
    val sizeDpVal =
        resolveHudBaseSizeDp(
            spec = spec,
            canvasWidthPx = safeW,
            canvasHeightPx = safeH,
            densityScale = densityScale,
            widthAspect = effectiveWidthAspect,
            heightAspect = effectiveHeightAspect,
        ) * scale
    val widthDpVal = sizeDpVal * effectiveWidthAspect
    val heightDpVal = sizeDpVal * effectiveHeightAspect
    val sizePx = sizeDpVal * densityScale
    val widthPx = widthDpVal * densityScale
    val heightPx = heightDpVal * densityScale
    val halfW = (widthPx / 2f).coerceAtMost(safeW / 2f)
    val halfH = (heightPx / 2f).coerceAtMost(safeH / 2f)

    val rawCenterX = (override?.xFraction ?: spec.defaultXFraction) * safeW
    val rawCenterY = (override?.yFraction ?: spec.defaultYFraction) * safeH
    val centerX = rawCenterX.coerceIn(halfW, (safeW - halfW).coerceAtLeast(halfW))
    val centerY = rawCenterY.coerceIn(halfH, (safeH - halfH).coerceAtLeast(halfH))
    val controlOpacityOverride =
        override?.opacity
            ?.takeIf { it.isFinite() }
            ?.let(TouchControllerSettingsManager::quantizeOpacity)

    return HudControlPixelBounds(
        leftPx = centerX - widthPx / 2f,
        topPx = centerY - heightPx / 2f,
        sizePx = maxOf(widthPx, heightPx),
        sizeDp = maxOf(widthDpVal, heightDpVal).dp,
        widthPx = widthPx,
        heightPx = heightPx,
        widthDp = widthDpVal.dp,
        heightDp = heightDpVal.dp,
        centerXFraction = centerX / safeW,
        centerYFraction = centerY / safeH,
        scale = scale,
        visible =
            resolveHudControlVisibility(
                spec = spec,
                override = override,
                hideScreenshotGlobally = hideScreenshotGlobally,
            ),
        opacityOverride = controlOpacityOverride,
    )
}

fun findFreeHudPosition(
    controlId: String,
    controllerId: TouchControllerID,
    settings: TouchControllerSettingsManager.Settings,
    specs: List<HudControlSpec>,
    viewport: TouchControllerSettingsManager.HudViewportRect?,
    cutouts: List<Rect>,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
    hideScreenshotGlobally: Boolean,
    beanShoulderButtons: Boolean,
    hudStyle: HudVisualStyle,
): Pair<Float, Float> {
    val origin = TouchControllerSettingsManager.HudControlOverride(0.5f, 0.5f)
    val spec =
        getHudControlSpecs(
            controllerId,
            settings.copy(controlOverrides = settings.controlOverrides + (controlId to origin)),
        ).first { it.id == controlId }
    val safeW = canvasWidthPx.coerceAtLeast(1f)
    val safeH = canvasHeightPx.coerceAtLeast(1f)
    val halfSizePx = spec.baseSizeDp * densityScale / 2f
    val halfW = halfSizePx.coerceAtMost(safeW / 2f)
    val halfH = halfSizePx.coerceAtMost(safeH / 2f)
    val occupied =
        cutouts +
            specs
                .filter { it.id != controlId }
                .map {
                    resolveHudControlBounds(
                        spec = it,
                        override = settings.controlOverrides[it.id],
                        canvasWidthPx = safeW,
                        canvasHeightPx = safeH,
                        densityScale = densityScale,
                        hideScreenshotGlobally = hideScreenshotGlobally,
                        beanShoulderButtons = beanShoulderButtons,
                        hudStyle = hudStyle,
                    )
                }
                .filter { it.visible }
                .map { Rect(it.leftPx, it.topPx, it.leftPx + it.widthPx, it.topPx + it.heightPx) }
    val gameScreen =
        viewport?.let {
            Rect(
                left = it.xFraction * safeW,
                top = it.yFraction * safeH,
                right = (it.xFraction + it.widthFraction) * safeW,
                bottom = (it.yFraction + it.heightFraction) * safeH,
            )
        }

    fun overlap(
        first: Rect,
        second: Rect,
    ): Float {
        val width = minOf(first.right, second.right) - maxOf(first.left, second.left)
        val height = minOf(first.bottom, second.bottom) - maxOf(first.top, second.top)
        return width.coerceAtLeast(0f) * height.coerceAtLeast(0f) / (4f * halfW * halfH)
    }

    val columns = (0..FREE_POSITION_STEPS).map { halfW + (safeW - 2f * halfW) * it / FREE_POSITION_STEPS }
    val rows = (0..FREE_POSITION_STEPS).map { halfH + (safeH - 2f * halfH) * it / FREE_POSITION_STEPS }
    val (x, y) =
        rows
            .flatMap { y -> columns.map { x -> x to y } }
            .minBy { (x, y) ->
                val area = Rect(x - halfW, y - halfH, x + halfW, y + halfH)
                val distance =
                    abs(x / safeW - spec.defaultXFraction) + abs(y / safeH - spec.defaultYFraction)
                occupied.sumOf { overlap(area, it).toDouble() } * 100.0 +
                    (gameScreen?.let { overlap(area, it) } ?: 0f) * 10.0 +
                    distance
            }
    return (x / safeW).coerceIn(0.04f, 0.96f) to (y / safeH).coerceIn(0.04f, 0.96f)
}

@Composable
fun hudLayoutDirection(controllerId: TouchControllerID): LayoutDirection =
    if (isJavaController(controllerId)) LayoutDirection.Ltr else LocalLayoutDirection.current

@Composable
fun PadKitScope.CustomHudOverlay(
    modifier: Modifier = Modifier,
    controllerId: TouchControllerID,
    settings: TouchControllerSettingsManager.Settings,
    isEditorMode: Boolean = false,
    showHiddenInEditor: Boolean = true,
    showFpsCounter: Boolean = LocalFpsCounterEnabled.current,
    includeRewind: Boolean = true,
    includeQuickState: Boolean = true,
) {
    val baseTheme = LocalLemuroidPadTheme.current
    val psxLeftJoystick = LocalPsxLeftJoystick.current
    val swapThreeDsDpadJoystick = LocalSwapThreeDsDpadJoystick.current
    val specs =
        remember(
            controllerId,
            settings.rotation,
            settings.ungroupDpad,
            settings.ungroupFaceButtons,
            settings.ungroupSecondaryDpad,
            settings.ungroupKeypad,
            settings.comboButtons,
            HudControlIds.addedQuickStateIds(settings),
            showFpsCounter,
            includeRewind,
            includeQuickState,
            psxLeftJoystick,
            swapThreeDsDpadJoystick,
        ) {
            getHudControlSpecs(
                controllerId,
                settings,
                includeFpsCounter = showFpsCounter,
                includeRewind = includeRewind,
                includeQuickState = includeQuickState,
                psxLeftJoystick = psxLeftJoystick,
                swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
            )
        }
    val density = LocalDensity.current
    val isKeypadVisible = LocalKeypadVisible.current
    val keypadToggleHidden =
        settings.controlOverrides[HudControlIds.BTN_KEYPAD_TOGGLE]?.visible == false
    val shouldRenderKeypad = isEditorMode || keypadToggleHidden || isKeypadVisible
    val isRewindEnabled = LocalRewindEnabled.current
    val hideScreenshotGlobally = LocalHideScreenshotButton.current
    val beanShoulderButtons = LocalBeanShoulderButtons.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        specs.forEach { spec ->
            key(spec.id) {
                val resolved =
                    resolveHudControlBounds(
                        spec = spec,
                        override = settings.controlOverrides[spec.id],
                        canvasWidthPx = widthPx,
                        canvasHeightPx = heightPx,
                        densityScale = density.density,
                        hideScreenshotGlobally = hideScreenshotGlobally,
                        beanShoulderButtons = beanShoulderButtons,
                        hudStyle = baseTheme.style,
                    )

                val visibleForGameplay =
                    when {
                        HudControlIds.isKeypadControlId(spec.id) -> resolved.visible && shouldRenderKeypad
                        spec.id == HudControlIds.BTN_REWIND -> resolved.visible && isRewindEnabled
                        else -> resolved.visible
                    }

                if (visibleForGameplay || (isEditorMode && showHiddenInEditor)) {
                    val effectiveControlOpacity =
                        (resolved.opacityOverride ?: baseTheme.opacity).coerceIn(
                            TouchControllerSettingsManager.MIN_OPACITY,
                            TouchControllerSettingsManager.MAX_OPACITY,
                        )
                    val controlTheme =
                        remember(effectiveControlOpacity, baseTheme.style) {
                            LemuroidPadTheme(effectiveControlOpacity, baseTheme.style)
                        }
                    CompositionLocalProvider(LocalLemuroidPadTheme provides controlTheme) {
                        Box(
                            modifier =
                                Modifier
                                    .offset {
                                        IntOffset(
                                            resolved.leftPx.roundToInt(),
                                            resolved.topPx.roundToInt(),
                                        )
                                    }
                                    .size(resolved.widthDp, resolved.heightDp)
                                    .then(
                                        if (!isEditorMode && visibleForGameplay && spec.id != HudControlIds.FPS_COUNTER) {
                                            Modifier.trackHudBounds(spec.id)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .alpha(if (resolved.visible) 1f else 0.28f),
                            contentAlignment = Alignment.Center,
                        ) {
                            spec.content(this@CustomHudOverlay)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PadKitScope.RewindHudButton(
    modifier: Modifier = Modifier,
    active: Boolean,
) {
    LemuroidControlButton(
        modifier = modifier.trackHudBounds(HudControlIds.BTN_REWIND),
        id = Id.Key(KeyEvent.KEYCODE_MEDIA_REWIND),
        icon = R.drawable.button_rewind,
        active = active,
    )
}

@Composable
fun FpsCounterHudBadge(
    fps: Int,
    modifier: Modifier = Modifier,
    opacity: Float = 0.85f,
    style: HudVisualStyle = HudVisualStyle.DEFAULT,
) {
    val clampedOpacity = opacity.coerceIn(0.05f, 1.0f)
    val bgColor =
        when (style) {
            HudVisualStyle.OUTLINE -> Color(0xFF0B0E14).copy(alpha = 0.42f * clampedOpacity)
            HudVisualStyle.GLASS -> Color(0xFF10151F).copy(alpha = 0.56f * clampedOpacity)
            HudVisualStyle.FLAT -> Color.Black.copy(alpha = 0.28f * clampedOpacity)
            HudVisualStyle.DEFAULT -> Color(0xFF0A0D12).copy(alpha = 0.68f * clampedOpacity)
        }
    val borderColor =
        when (style) {
            HudVisualStyle.OUTLINE -> Color.White.copy(alpha = 0.72f * clampedOpacity)
            HudVisualStyle.GLASS -> Color.White.copy(alpha = 0.42f * clampedOpacity)
            HudVisualStyle.FLAT -> Color(0xFFE8E8E8).copy(alpha = 0.90f * clampedOpacity)
            HudVisualStyle.DEFAULT -> Color.White.copy(alpha = 0.24f * clampedOpacity)
        }
    val textColor = Color.White.copy(alpha = (0.35f + 0.65f * clampedOpacity).coerceAtMost(1f))
    val displayText = if (fps > 0) "$fps FPS" else "-- FPS"

    BoxWithConstraints(
        modifier =
            modifier
                .clip(RoundedCornerShape(999.dp))
                .background(bgColor)
                .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(999.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val hDp = maxHeight.value.coerceAtLeast(14f)
        val fontSizeSp = (hDp * 0.50f).coerceIn(8f, 28f).sp
        Text(
            text = displayText,
            color = textColor,
            fontSize = fontSizeSp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = (hDp * 0.14f).coerceIn(2f, 8f).dp),
        )
    }
}
