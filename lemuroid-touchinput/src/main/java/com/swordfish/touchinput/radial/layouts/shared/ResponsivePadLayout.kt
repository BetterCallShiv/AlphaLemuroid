package com.swordfish.touchinput.radial.layouts.shared

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager

internal data class ResponsivePadDimensions(
    val buttonSize: Dp,
    val primarySize: Dp,
    val rowWidth: Dp,
    val normScale: Float,
)

@Composable
internal fun rememberNormalizedPadScale(scale: Float): Float =
    remember(scale) {
        val raw =
            lerp(
                TouchControllerSettingsManager.MIN_SCALE,
                TouchControllerSettingsManager.MAX_SCALE,
                scale,
            )
        val defaultRaw =
            lerp(
                TouchControllerSettingsManager.MIN_SCALE,
                TouchControllerSettingsManager.MAX_SCALE,
                TouchControllerSettingsManager.DEFAULT_SCALE,
            )
        raw / defaultRaw
    }

@Composable
internal fun ResponsivePadContainer(
    modifier: Modifier,
    settings: TouchControllerSettingsManager.Settings,
    horizontalSide: Int,
    desiredRowWidthDp: Dp,
    desiredPrimarySizeDp: Dp = 156.dp,
    desiredButtonSizeDp: Dp = 48.dp,
    extraBottomPaddingDp: Dp = 16.dp,
    maxButtonsInRow: Int = 3,
    isCenterFullWidthPortrait: Boolean = false,
    content: @Composable (ResponsivePadDimensions) -> Unit,
) {
    val normScale = rememberNormalizedPadScale(settings.scale)
    val themePadding = LocalLemuroidPadTheme.current.padding
    val leftMargin = if (horizontalSide < 0) TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX else 0.dp
    val rightMargin = if (horizontalSide > 0) TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX else 0.dp
    val bottomMargin = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY + extraBottomPaddingDp * normScale

    BoxWithConstraints(
        modifier =
            modifier
                .absolutePadding(left = leftMargin, right = rightMargin, bottom = bottomMargin)
                .padding(themePadding),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val isPortraitCenter = isCenterFullWidthPortrait && constraints.hasBoundedWidth && maxWidth <= maxHeight
        val boundedHalfWidth =
            when {
                !constraints.hasBoundedWidth -> null
                isPortraitCenter -> maxWidth / 2f
                else -> maxWidth
            }

        val desiredRowWidth = desiredRowWidthDp * normScale
        val effectiveRowWidth =
            if (boundedHalfWidth != null) {
                minOf(desiredRowWidth, (boundedHalfWidth - 4.dp).coerceAtLeast(110.dp))
            } else {
                desiredRowWidth
            }

        val minGap = 6.dp
        val maxCircleForRow = ((effectiveRowWidth - minGap * (maxButtonsInRow - 1)) / maxButtonsInRow).coerceAtLeast(32.dp)
        val effectiveButtonSize = minOf(desiredButtonSizeDp * normScale, maxCircleForRow)
        val effectivePrimarySize =
            if (boundedHalfWidth != null) {
                minOf(desiredPrimarySizeDp * normScale, boundedHalfWidth)
            } else {
                desiredPrimarySizeDp * normScale
            }

        content(
            ResponsivePadDimensions(
                buttonSize = effectiveButtonSize,
                primarySize = effectivePrimarySize,
                rowWidth = effectiveRowWidth,
                normScale = normScale,
            ),
        )
    }
}
