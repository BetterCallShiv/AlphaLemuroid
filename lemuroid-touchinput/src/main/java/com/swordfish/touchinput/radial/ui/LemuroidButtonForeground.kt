package com.swordfish.touchinput.radial.ui

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.common.compose.textUnit
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme

@Composable
fun LemuroidButtonForeground(
    modifier: Modifier = Modifier,
    pressed: State<Boolean>,
    label: (@Composable BoxWithConstraintsScope.() -> Unit),
    icon: (@Composable BoxWithConstraintsScope.() -> Unit),
) {
    val theme = LocalLemuroidPadTheme.current
    val isPressed = pressed.value

    GlassSurface(
        modifier = modifier.fillMaxSize().padding(theme.foregroundPadding),
        fillColor = theme.foregroundFill(isPressed),
        fillGradient = theme.foregroundFillGradient(isPressed),
        shadowColor = theme.level3Shadow,
        shadowWidth = theme.level3ShadowWidth,
        borderColor = theme.foregroundBorder(isPressed),
        borderGradient = theme.foregroundBorderGradient(isPressed),
        borderWidth = theme.level3BorderWidth,
        specularTint = theme.foregroundSpecularTint(isPressed),
        content = {
            icon()
            label()
        },
    )
}

@Composable
fun LemuroidButtonForeground(
    modifier: Modifier = Modifier,
    pressed: State<Boolean>,
    label: String? = null,
    icon: Int? = null,
    imageVector: ImageVector? = null,
    iconScale: Float = 0.5f,
    labelScale: Float = 1.0f,
) {
    LemuroidButtonForeground(
        modifier = modifier,
        pressed = pressed,
        label = { LemuroidButtonForegroundLabel(label, labelScale, pressed) },
        icon = { LemuroidButtonForegroundIcon(icon, imageVector, iconScale, pressed) },
    )
}

@Composable
private fun BoxWithConstraintsScope.LemuroidButtonForegroundIcon(
    icon: Int?,
    imageVector: ImageVector?,
    scale: Float,
    pressedState: State<Boolean>,
) {
    val tint = LocalLemuroidPadTheme.current.icons(pressedState.value)
    val iconModifier = Modifier.size(maxWidth * scale, maxHeight * scale)
    when {
        icon != null -> {
            Icon(
                modifier = iconModifier,
                painter = painterResource(icon),
                contentDescription = "",
                tint = tint,
            )
        }
        imageVector != null -> {
            Icon(
                modifier = iconModifier,
                imageVector = imageVector,
                contentDescription = "",
                tint = tint,
            )
        }
    }
}

@Composable
private fun BoxWithConstraintsScope.LemuroidButtonForegroundLabel(
    label: String?,
    scale: Float,
    pressedState: State<Boolean>,
) {
    if (label == null) return
    val lines = label.split('\n')
    val maxLineLen = lines.maxOf { it.length }.coerceAtLeast(1)
    val fontSize =
        if (lines.size > 1) {
            minOf(
                maxHeight * 0.30f * scale,
                maxWidth * 0.72f / (maxLineLen * 0.66f) * scale,
            )
        } else {
            minOf(
                maxHeight * 0.5f * scale,
                maxWidth * 0.80f / (maxLineLen * 0.66f) * scale,
            )
        }
    val fontSizeSp = fontSize.textUnit()
    Text(
        modifier = Modifier.wrapContentSize(),
        textAlign = TextAlign.Center,
        fontWeight = FontWeight.Bold,
        text = label,
        color = LocalLemuroidPadTheme.current.icons(pressedState.value),
        fontSize = fontSizeSp,
        lineHeight = fontSizeSp * 1.05f,
        maxLines = lines.size,
        softWrap = false,
    )
}
