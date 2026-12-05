package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LemuroidPadTheme
import com.swordfish.touchinput.radial.LocalKeypadVisible
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.LocalRewindEnabled
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.HudControlSpec
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.getHudControlSpecs
import com.swordfish.touchinput.radial.settings.trackHudBounds
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlin.math.roundToInt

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

fun resolveHudControlBounds(
    spec: HudControlSpec,
    override: TouchControllerSettingsManager.HudControlOverride?,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
): HudControlPixelBounds {
    val safeW = canvasWidthPx.coerceAtLeast(1f)
    val safeH = canvasHeightPx.coerceAtLeast(1f)
    val scale =
        (override?.scale ?: 1.0f).coerceIn(
            TouchControllerSettingsManager.MIN_CUSTOM_CONTROL_SCALE,
            TouchControllerSettingsManager.MAX_CUSTOM_CONTROL_SCALE,
        )
    val sizeDpVal = spec.baseSizeDp * scale
    val widthDpVal = sizeDpVal * spec.widthAspect
    val heightDpVal = sizeDpVal * spec.heightAspect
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
        visible = if (spec.canHide) (override?.visible ?: true) else true,
        opacityOverride = controlOpacityOverride,
    )
}

@Composable
fun PadKitScope.CustomHudOverlay(
    modifier: Modifier = Modifier,
    controllerId: TouchControllerID,
    settings: TouchControllerSettingsManager.Settings,
    isEditorMode: Boolean = false,
    showHiddenInEditor: Boolean = true,
) {
    val baseTheme = LocalLemuroidPadTheme.current
    val specs =
        remember(
            controllerId,
            settings.rotation,
            settings.ungroupDpad,
            settings.ungroupFaceButtons,
            settings.ungroupSecondaryDpad,
            settings.comboButtons,
        ) {
            getHudControlSpecs(controllerId, settings)
        }
    val density = LocalDensity.current
    val isKeypadVisible = LocalKeypadVisible.current
    val keypadToggleHidden =
        settings.controlOverrides[HudControlIds.BTN_KEYPAD_TOGGLE]?.visible == false
    val shouldRenderKeypad = isEditorMode || keypadToggleHidden || isKeypadVisible
    val isRewindEnabled = LocalRewindEnabled.current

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
