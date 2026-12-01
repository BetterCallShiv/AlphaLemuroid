package com.swordfish.touchinput.radial.layouts.shared

import android.content.res.Configuration
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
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

internal data class PortraitSplitDimensions(
    val buttonSize: Dp,
    val primarySize: Dp,
    val bottomOffset: Dp,
    val topGap: Dp,
    val totalHeight: Dp,
)

@Composable
internal fun rememberIsPortraitScreen(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.orientation != Configuration.ORIENTATION_LANDSCAPE &&
        configuration.screenWidthDp <= configuration.screenHeightDp
}

@Composable
internal fun rememberPortraitSplitDimensions(
    settings: TouchControllerSettingsManager.Settings,
    halfWidthDp: Dp,
    basePrimaryDp: Float = 170f,
    baseButtonDp: Float = 60f,
): PortraitSplitDimensions {
    val normScale = rememberNormalizedPadScale(settings.scale)
    val configuration = LocalConfiguration.current
    val screenW = (halfWidthDp.value * 2f).coerceAtLeast(configuration.screenWidthDp.toFloat())
    val screenH = configuration.screenHeightDp.toFloat().coerceAtLeast(320f)
    val buttonSize = minOf(baseButtonDp * normScale, screenW * 0.175f).coerceAtLeast(36f).dp
    val primarySize = minOf(basePrimaryDp * normScale, (halfWidthDp.value - 10f).coerceAtLeast(100f)).dp
    val bottomInset = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY
    val bottomClearance = (screenH * 0.078f).coerceIn(28f, 68f).dp * normScale
    val bottomOffset = bottomInset + bottomClearance
    val topGap = (screenH * 0.033f).coerceIn(14f, 29f).dp * normScale
    val totalHeight = bottomOffset + primarySize + topGap + buttonSize
    return PortraitSplitDimensions(
        buttonSize = buttonSize,
        primarySize = primarySize,
        bottomOffset = bottomOffset,
        topGap = topGap,
        totalHeight = totalHeight,
    )
}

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
    val bottomMargin =
        TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY + extraBottomPaddingDp * normScale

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
        val maxCircleForRow =
            ((effectiveRowWidth - minGap * (maxButtonsInRow - 1)) / maxButtonsInRow).coerceAtLeast(32.dp)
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
