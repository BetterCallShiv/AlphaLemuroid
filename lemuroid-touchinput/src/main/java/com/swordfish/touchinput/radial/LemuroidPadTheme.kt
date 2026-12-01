package com.swordfish.touchinput.radial

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.DefaultShadowColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class LemuroidPadTheme(val opacity: Float = 1.0f) {
    private val effectiveOpacity = opacity.coerceIn(0f, 1f)

    private fun gray(
        luminosity: Float,
        baseOpacity: Float,
    ): Color {
        return Color(luminosity, luminosity, luminosity, baseOpacity * effectiveOpacity)
    }

    private fun shadow(baseOpacity: Float): Color {
        return DefaultShadowColor.copy(alpha = baseOpacity * effectiveOpacity)
    }

    val foregroundPadding: Dp = 8.dp
    val padding: Dp = 4.dp

    private val icons = gray(0.0f, 0.50f)
    private val iconsPressed = gray(1.0f, 0.50f)

    private val level3Fill = gray(1.0f, 0.50f)
    private val level3FillPressed = gray(0.0f, 0.50f)
    val level3Shadow = shadow(0.05f)
    val level3ShadowWidth = 4.dp

    private val level2Fill = gray(1.0f, 0.125f)
    private val level2FillPressed = gray(0.0f, 0.125f)
    val level2Shadow = shadow(0.05f)
    val level2ShadowWidth = 4.dp

    val level1Fill = gray(1.0f, 0.10f)
    val level1Shadow = shadow(0.10f)
    val level1ShadowWidth = 4.dp

    val level0CornerRadius = 0.dp
    val level0Fill = gray(1.0f, 0.05f)
    val level0Shadow = shadow(0.10f)
    val level0ShadowWidth = 2.dp

    fun compositeFill(pressed: Boolean): Color {
        return if (pressed) {
            level2FillPressed
        } else {
            level2Fill
        }
    }

    fun foregroundFill(pressed: Boolean): Color {
        return if (pressed) {
            level3FillPressed
        } else {
            level3Fill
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
