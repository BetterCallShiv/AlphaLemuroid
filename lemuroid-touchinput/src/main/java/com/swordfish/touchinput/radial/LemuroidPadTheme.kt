package com.swordfish.touchinput.radial

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.DefaultShadowColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import gg.padkit.ids.Id
import kotlinx.serialization.Serializable

@Serializable
enum class HudVisualStyle {
    DEFAULT,
    OUTLINE,
    GLASS,
    FLAT,
    ;

    companion object {
        fun parse(raw: String?): HudVisualStyle {
            return when (raw?.trim()?.lowercase()) {
                "outline" -> OUTLINE
                "glass" -> GLASS
                "flat" -> FLAT
                else -> DEFAULT
            }
        }
    }
}

@Immutable
data class LemuroidPadTheme(
    val opacity: Float = 1.0f,
    val style: HudVisualStyle = HudVisualStyle.DEFAULT,
) {
    private val effectiveOpacity = opacity.coerceIn(0f, 1f)
    val isOutline: Boolean = style == HudVisualStyle.OUTLINE
    val isGlass: Boolean = style == HudVisualStyle.GLASS
    val isFlat: Boolean = style == HudVisualStyle.FLAT
    val isOutlineOrGlass: Boolean = isOutline || isGlass
    private val isStyled: Boolean = isOutline || isGlass || isFlat

    private fun gray(
        luminosity: Float,
        baseOpacity: Float,
    ): Color {
        return Color(luminosity, luminosity, luminosity, baseOpacity * effectiveOpacity)
    }

    private fun tint(
        r: Float,
        g: Float,
        b: Float,
        baseOpacity: Float,
    ): Color {
        return Color(r, g, b, baseOpacity * effectiveOpacity)
    }

    private fun shadow(baseOpacity: Float): Color {
        return if (isStyled) {
            Color.Transparent
        } else {
            DefaultShadowColor.copy(alpha = baseOpacity * effectiveOpacity)
        }
    }

    val foregroundPadding: Dp = if (isStyled) 4.dp else 8.dp
    val padding: Dp = if (isStyled) 3.dp else 4.dp

    private val icons =
        when (style) {
            HudVisualStyle.DEFAULT -> gray(0.0f, 0.50f)
            HudVisualStyle.OUTLINE -> gray(0.84f, 0.88f)
            HudVisualStyle.GLASS -> gray(1.0f, 0.94f)
            HudVisualStyle.FLAT -> gray(0.93f, 0.95f)
        }
    private val iconsPressed =
        when (style) {
            HudVisualStyle.DEFAULT -> gray(1.0f, 0.50f)
            HudVisualStyle.OUTLINE -> gray(0.96f, 0.98f)
            HudVisualStyle.GLASS -> gray(1.0f, 1.0f)
            HudVisualStyle.FLAT -> gray(0.13f, 0.98f)
        }

    private val level3Fill =
        when (style) {
            HudVisualStyle.DEFAULT -> gray(1.0f, 0.50f)
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> Color.Transparent
            HudVisualStyle.FLAT -> gray(0.0f, 0.24f)
        }
    private val level3FillPressed =
        when (style) {
            HudVisualStyle.DEFAULT -> gray(0.0f, 0.50f)
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> gray(0.82f, 0.22f)
            HudVisualStyle.FLAT -> gray(1.0f, 0.92f)
        }
    val level3Shadow = shadow(0.05f)
    val level3ShadowWidth = if (isStyled) 0.dp else 4.dp
    private val level3Border =
        when (style) {
            HudVisualStyle.DEFAULT -> Color.Transparent
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> gray(0.76f, 0.62f)
            HudVisualStyle.FLAT -> gray(0.91f, 0.90f)
        }
    private val level3BorderPressed =
        when (style) {
            HudVisualStyle.DEFAULT -> Color.Transparent
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> gray(0.95f, 0.90f)
            HudVisualStyle.FLAT -> gray(0.14f, 0.92f)
        }
    val level3BorderWidth: Dp =
        when (style) {
            HudVisualStyle.DEFAULT -> 0.dp
            HudVisualStyle.OUTLINE -> 1.5.dp
            HudVisualStyle.GLASS -> 1.0.dp
            HudVisualStyle.FLAT -> 2.0.dp
        }

    private val level2Fill =
        when (style) {
            HudVisualStyle.DEFAULT -> gray(1.0f, 0.125f)
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> Color.Transparent
            HudVisualStyle.FLAT -> gray(0.0f, 0.22f)
        }
    private val level2FillPressed =
        when (style) {
            HudVisualStyle.DEFAULT -> gray(0.0f, 0.125f)
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> gray(0.82f, 0.20f)
            HudVisualStyle.FLAT -> gray(1.0f, 0.34f)
        }
    val level2Shadow = shadow(0.05f)
    val level2ShadowWidth = if (isStyled) 0.dp else 4.dp
    private val level2Border =
        when (style) {
            HudVisualStyle.DEFAULT -> Color.Transparent
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> gray(0.72f, 0.28f)
            HudVisualStyle.FLAT -> gray(0.91f, 0.72f)
        }
    private val level2BorderPressed =
        when (style) {
            HudVisualStyle.DEFAULT -> Color.Transparent
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> gray(0.90f, 0.64f)
            HudVisualStyle.FLAT -> gray(1.0f, 0.94f)
        }
    val level2BorderWidth: Dp =
        when (style) {
            HudVisualStyle.DEFAULT -> 0.dp
            HudVisualStyle.OUTLINE -> 1.dp
            HudVisualStyle.GLASS -> 0.85.dp
            HudVisualStyle.FLAT -> 1.6.dp
        }

    val level1Fill =
        when (style) {
            HudVisualStyle.DEFAULT -> gray(1.0f, 0.10f)
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> Color.Transparent
            HudVisualStyle.FLAT -> gray(0.0f, 0.14f)
        }
    val level1Shadow = shadow(0.10f)
    val level1ShadowWidth = if (isStyled) 0.dp else 4.dp
    val level1Border =
        when (style) {
            HudVisualStyle.DEFAULT -> Color.Transparent
            HudVisualStyle.OUTLINE, HudVisualStyle.GLASS -> gray(0.72f, 0.26f)
            HudVisualStyle.FLAT -> gray(0.91f, 0.82f)
        }
    val level1BorderWidth: Dp =
        when (style) {
            HudVisualStyle.DEFAULT -> 0.dp
            HudVisualStyle.OUTLINE -> 1.dp
            HudVisualStyle.GLASS -> 0.85.dp
            HudVisualStyle.FLAT -> 1.8.dp
        }

    val level0CornerRadius = 0.dp
    val level0Fill = if (isStyled) Color.Transparent else gray(1.0f, 0.05f)
    val level0Shadow = shadow(0.10f)
    val level0ShadowWidth = if (isStyled) 0.dp else 2.dp

    val flatDpadBorderWidth: Dp = 1.8.dp
    val analogRangeFill: Color = gray(0.0f, 0.14f)
    val analogRangeBorder: Color = gray(0.91f, 0.90f)
    val analogRangeBorderWidth: Dp = 2.0.dp

    fun analogCapFill(pressed: Boolean): Color {
        return if (pressed) gray(0.34f, 0.88f) else gray(0.22f, 0.58f)
    }

    fun analogCapBorder(pressed: Boolean): Color {
        return if (pressed) gray(1.0f, 0.98f) else gray(0.91f, 0.90f)
    }

    fun analogCapBorderWidth(pressed: Boolean): Dp {
        return if (pressed) 2.2.dp else 1.8.dp
    }

    fun backgroundFillGradient(): List<Pair<Float, Color>>? {
        if (!isGlass) return null
        return listOf(
            0.0f to tint(0.14f, 0.16f, 0.20f, 0.30f),
            0.55f to tint(0.06f, 0.07f, 0.09f, 0.24f),
            1.0f to tint(0.10f, 0.12f, 0.15f, 0.28f),
        )
    }

    fun backgroundBorderGradient(): List<Pair<Float, Color>>? {
        if (!isGlass) return null
        return listOf(
            0.0f to gray(1.0f, 0.34f),
            0.28f to gray(0.95f, 0.10f),
            0.55f to gray(0.92f, 0.06f),
            0.80f to gray(0.95f, 0.10f),
            1.0f to gray(1.0f, 0.22f),
        )
    }

    fun compositeFillGradient(pressed: Boolean): List<Pair<Float, Color>>? {
        if (!isGlass) return null
        return if (pressed) {
            listOf(
                0.0f to gray(1.0f, 0.34f),
                0.5f to gray(0.95f, 0.22f),
                1.0f to gray(1.0f, 0.28f),
            )
        } else {
            listOf(
                0.0f to tint(0.16f, 0.18f, 0.22f, 0.42f),
                0.5f to tint(0.08f, 0.09f, 0.12f, 0.34f),
                1.0f to tint(0.13f, 0.15f, 0.18f, 0.38f),
            )
        }
    }

    fun compositeBorderGradient(pressed: Boolean): List<Pair<Float, Color>>? {
        if (!isGlass) return null
        return if (pressed) {
            listOf(
                0.0f to gray(1.0f, 0.90f),
                0.5f to gray(0.96f, 0.56f),
                1.0f to gray(1.0f, 0.78f),
            )
        } else {
            listOf(
                0.0f to gray(1.0f, 0.36f),
                0.28f to gray(0.95f, 0.10f),
                0.55f to gray(0.92f, 0.07f),
                0.80f to gray(0.95f, 0.12f),
                1.0f to gray(1.0f, 0.24f),
            )
        }
    }

    fun foregroundFillGradient(pressed: Boolean): List<Pair<Float, Color>>? {
        if (!isGlass) return null
        return if (pressed) {
            listOf(
                0.0f to gray(1.0f, 0.42f),
                0.5f to gray(0.95f, 0.26f),
                1.0f to gray(1.0f, 0.34f),
            )
        } else {
            listOf(
                0.0f to tint(0.24f, 0.26f, 0.31f, 0.54f),
                0.45f to tint(0.10f, 0.11f, 0.14f, 0.44f),
                1.0f to tint(0.17f, 0.19f, 0.23f, 0.48f),
            )
        }
    }

    fun foregroundBorderGradient(pressed: Boolean): List<Pair<Float, Color>>? {
        if (!isGlass) return null
        return if (pressed) {
            listOf(
                0.0f to gray(1.0f, 0.98f),
                0.5f to gray(0.98f, 0.72f),
                1.0f to gray(1.0f, 0.90f),
            )
        } else {
            listOf(
                0.0f to gray(1.0f, 0.88f),
                0.24f to gray(0.96f, 0.24f),
                0.52f to gray(0.92f, 0.12f),
                0.76f to gray(0.96f, 0.26f),
                1.0f to gray(1.0f, 0.62f),
            )
        }
    }

    fun foregroundSpecularTint(pressed: Boolean): Color {
        if (!isGlass) return Color.Transparent
        return if (pressed) gray(1.0f, 0.42f) else gray(1.0f, 0.26f)
    }

    fun compositeFill(pressed: Boolean): Color {
        return if (pressed) {
            level2FillPressed
        } else {
            level2Fill
        }
    }

    fun compositeBorder(pressed: Boolean): Color {
        return if (pressed) {
            level2BorderPressed
        } else {
            level2Border
        }
    }

    fun foregroundFill(pressed: Boolean): Color {
        return if (pressed) {
            level3FillPressed
        } else {
            level3Fill
        }
    }

    fun foregroundBorder(pressed: Boolean): Color {
        return if (pressed) {
            level3BorderPressed
        } else {
            level3Border
        }
    }

    fun icons(pressed: Boolean): Color {
        return if (pressed) {
            iconsPressed
        } else {
            icons
        }
    }
}

val LocalLemuroidPadTheme =
    compositionLocalOf<LemuroidPadTheme> {
        error("LemuroidPadTheme is missing")
    }

val LocalFastForwardEnabled = compositionLocalOf { false }

val LocalSlowMotionLabel = compositionLocalOf<String?> { null }

val LocalRewindEnabled = compositionLocalOf { false }

val LocalRewindActive = compositionLocalOf { false }

val LocalKeypadVisible = compositionLocalOf { false }

val LocalActiveComboIds = compositionLocalOf<Set<String>> { emptySet() }

val LocalComboPressedKeys = compositionLocalOf<Set<Id.Key>> { emptySet() }

val LocalLatchedKeys = compositionLocalOf<Set<Id.Key>> { emptySet() }

val LocalLatchHoldProgress = compositionLocalOf<Map<Id.Key, Float>> { emptyMap() }

data class AnalogLockVisualState(
    val progress: Float = 0f,
    val lockedOffset: Offset? = null,
)

val LocalAnalogLockStates =
    compositionLocalOf<Map<Id.ContinuousDirection, AnalogLockVisualState>> { emptyMap() }

val LocalLatchHapticEnabled = compositionLocalOf { false }

val LocalFpsCounterEnabled = compositionLocalOf { false }

val LocalCurrentFps = compositionLocalOf { 0 }

val LocalHideScreenshotButton = compositionLocalOf { false }

val LocalPsxLeftJoystick = compositionLocalOf { false }

val LocalSwapThreeDsDpadJoystick = compositionLocalOf { false }

val LocalBeanShoulderButtons = compositionLocalOf { false }
